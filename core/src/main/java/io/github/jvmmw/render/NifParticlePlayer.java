package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiParticlesData;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Playback core for one retained NIF particle system: binds a
 * {@link NifParticleRules.Definition} (from
 * {@link NifParticleRules#bind} on a parsed NiParticleNode, from
 * {@link NifParticleRules#fromController}, or built directly via
 * {@link NifParticleRules#point} by a migrating bursts/weather
 * caller), anchors it with {@link #spawn}, advances it with
 * {@link #update}, and draws through the shared path — pooled
 * SceneNodes with small tinted octahedron meshes under a holder,
 * the {@link ParticleBursts} pattern (additive glow style, meshes
 * and nodes created lazily on attach in a GL context, so headless
 * tests drive spawn/update without GL). Continuous emission uses
 * the RainEmitter accumulator + round-robin slot pattern.
 *
 * <p>Space: {@code spawn} takes an origin and a row-major 3x3
 * basis (local -&gt; caller space); {@code follow} refreshes that
 * anchor when the host placement animates. Fresh spawns are placed by the
 * box placer and shot by the cone in local space, then mapped
 * through origin+basis; gravity specs are mapped the same way
 * once per spawn (upstream caches world pos/dir per operator,
 * particle.cpp:307-311 @ f4bec41) and integrated in caller space.
 * Stored particles from the controller/data records are seeded at
 * spawn (handleParticleInitialState, nifloader.cpp:1256-1288
 * @ f4bec41) when the definition carries them.
 *
 * <p>Provisional Java caps (no upstream field exists): pool size
 * falls back to 256 when the quota is unknown, and is clamped to
 * 8192 so a corrupt quota cannot allocate unbounded arrays.
 * Texture: when the definition resolved a texture path (or decoded
 * embedded pixel data, external first as in
 * NifSceneBuilder.resolveSource) the mesh samples it, but the
 * octahedron carries no billboard UVs this
 * slice (upstream draws textured quads), so it reads as a tint.
 */
public final class NifParticlePlayer {

    /** Row-major identity basis (local space = caller space). */
    public static final float[] IDENTITY_BASIS = {1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f};
    /** Provisional pool cap when the definition quota is unknown (no upstream field). */
    public static final int DEFAULT_CAPACITY = 256;
    /** Provisional allocation ceiling on the retained quota (no upstream field). */
    public static final int MAX_CAPACITY = 8192;

    private final NifParticleRules.Definition def;
    private final int capacity;
    private final Random rng;

    private final float[] px;
    private final float[] py;
    private final float[] pz;
    private final float[] vx;
    private final float[] vy;
    private final float[] vz;
    private final float[] age;
    private final float[] life;
    private final float[] baseSize;

    private int nextSlot;
    private float emitAcc;
    private boolean spawned;
    private final float[] origin = new float[3];
    private final float[] basis = new float[9];
    // Gravity specs mapped into caller space at spawn (parallel to def.gravities).
    private float[][] gravityPos = new float[0][];
    private float[][] gravityDir = new float[0][];
    // Bomb specs mapped into caller space at spawn (parallel to def.bombs).
    private float[][] bombPos = new float[0][];
    private float[][] bombDir = new float[0][];
    // Collider geometry mapped into caller space at spawn (parallel to
    // def.planarColliders / def.sphericalColliders; bounce-only,
    // particle.cpp:646-739 @ f4bec41). Empty when the definition
    // carries no colliders, so the update loop stays byte-identical.
    private float[][] planarPos = new float[0][];
    private float[][] planarNormal = new float[0][];
    private float[][] planarX = new float[0][];
    private float[][] planarY = new float[0][];
    private float[][] sphericalCenter = new float[0][];
    private final float[] scratchPos = new float[3];
    private final float[] scratchVel = new float[3];
    /** Seconds since spawn; gates bomb windows (spawn epoch, as in ParticleBursts). */
    private float elapsedSinceSpawn;

    private SceneNode root;
    private SceneNode[] nodes;
    private final Map<Integer, MeshGpu> tintMeshes = new HashMap<>();
    /** Last quantized tint key per slot (-1 = none); gates mid-life recolour. */
    private final int[] tintKeys;
    private final Matrix4 tmpMat = new Matrix4();
    private final float[] scratchDir = new float[3];
    private final float[] scratchOff = new float[3];
    private final float[] scratchCol = new float[4];
    private final float[] scratchDv = new float[3];
    private final float[] seedLocal = new float[3];

    public NifParticlePlayer(NifParticleRules.Definition def) {
        this(def, new Random());
    }

    public NifParticlePlayer(NifParticleRules.Definition def, Random rng) {
        if (def == null) {
            throw new IllegalArgumentException("definition == null");
        }
        this.def = def;
        this.rng = rng == null ? new Random() : rng;
        int cap = def.quota > 0 ? def.quota : DEFAULT_CAPACITY;
        capacity = Math.max(1, Math.min(MAX_CAPACITY, cap));
        px = new float[capacity];
        py = new float[capacity];
        pz = new float[capacity];
        vx = new float[capacity];
        vy = new float[capacity];
        vz = new float[capacity];
        age = new float[capacity];
        life = new float[capacity];
        baseSize = new float[capacity];
        tintKeys = new int[capacity];
        java.util.Arrays.fill(tintKeys, -1);
        for (int i = 0; i < capacity; i++) {
            life[i] = 0f;
        }
        System.arraycopy(IDENTITY_BASIS, 0, basis, 0, 9);
    }

    /** The definition this player plays (migration hand-off seam). */
    public NifParticleRules.Definition definition() {
        return def;
    }

    public int capacity() {
        return capacity;
    }

    public int liveCount() {
        int live = 0;
        for (int i = 0; i < capacity; i++) {
            if (life[i] > 0f && age[i] < life[i]) {
                live++;
            }
        }
        return live;
    }

    /** Caller-space position of a slot (also spawner-local reads for dead slots). */
    public void position(int slot, float[] out) {
        out[0] = px[slot];
        out[1] = py[slot];
        out[2] = pz[slot];
    }

    public void velocity(int slot, float[] out) {
        out[0] = vx[slot];
        out[1] = vy[slot];
        out[2] = vz[slot];
    }

    public float age(int slot) {
        return age[slot];
    }

    public float life(int slot) {
        return life[slot];
    }

    /** Current drawn size: base size through the grow/fade curve (particle.cpp:246-254 @ f4bec41). */
    public float size(int slot) {
        return NifParticleRules.growFadeSize(baseSize[slot], age[slot], life[slot],
            def.growTime, def.fadeTime);
    }

    /**
     * Anchors the emitter at an origin under a basis (row-major
     * local -&gt; caller), maps the gravity specs, and seeds the
     * stored initial particles when retained
     * (nifloader.cpp:1256-1288 @ f4bec41): up to the data active
     * count, skipping lifespan &lt;= 0 and out-of-range codes, size
     * scaled by the data size entry when present. Re-spawning
     * re-seeds and restarts emission from a clean accumulator.
     */
    public void spawn(float ox, float oy, float oz, float[] basis9) {
        setAnchor(ox, oy, oz, basis9);
        spawned = true;
        emitAcc = 0f;
        elapsedSinceSpawn = 0f;
        nextSlot = 0;
        killAll();
        mapGravities();
        mapBombs();
        mapColliders();
        seedStored();
    }

    private void setAnchor(float ox, float oy, float oz, float[] basis9) {
        origin[0] = ox;
        origin[1] = oy;
        origin[2] = oz;
        if (basis9 != null && basis9.length >= 9) {
            System.arraycopy(basis9, 0, basis, 0, 9);
        } else {
            System.arraycopy(IDENTITY_BASIS, 0, basis, 0, 9);
        }
    }

    /**
     * Re-anchors emission at a moved host pose without touching
     * live particles: upstream re-places the emitter from the
     * node's current world matrix on every emitParticles call
     * (particle.cpp:470-471,563 @ f4bec41) while spawned particles
     * integrate in absolute (world) space (nifloader.cpp:1451-1459
     * @ f4bec41) with no emitter-velocity inheritance (the shooter
     * sets dir*speed only, particle.cpp:211-212 @ f4bec41). Gravity,
     * bomb and collider specs are remapped with the anchor, mirroring the
     * per-operate world caches in beginOperate (particle.cpp:302-312,370-382
     * @ f4bec41). No-op before {@link #spawn} or when the anchor is
     * unchanged, so static placements pay nothing.
     */
    public void follow(float ox, float oy, float oz, float[] basis9) {
        if (!spawned) {
            return;
        }
        if (ox == origin[0] && oy == origin[1] && oz == origin[2]
                && sameBasis(basis9)) {
            return;
        }
        setAnchor(ox, oy, oz, basis9);
        mapGravities();
        mapBombs();
        mapColliders();
    }

    private boolean sameBasis(float[] basis9) {
        float[] other = basis9 != null && basis9.length >= 9 ? basis9 : IDENTITY_BASIS;
        for (int i = 0; i < 9; i++) {
            if (other[i] != basis[i]) {
                return false;
            }
        }
        return true;
    }

    /** Current emission anchor origin (caller space). */
    public void anchorOrigin(float[] out) {
        out[0] = origin[0];
        out[1] = origin[1];
        out[2] = origin[2];
    }

    /** Current emission anchor basis, row-major (local -&gt; caller). */
    public void anchorBasis(float[] out) {
        System.arraycopy(basis, 0, out, 0, 9);
    }

    private void mapGravities() {
        int n = def.gravities.size();
        gravityPos = new float[n][3];
        gravityDir = new float[n][3];
        for (int i = 0; i < n; i++) {
            NifParticleRules.GravitySpec spec = def.gravities.get(i);
            applyBasis(spec.position, gravityPos[i]);
            gravityPos[i][0] += origin[0];
            gravityPos[i][1] += origin[1];
            gravityPos[i][2] += origin[2];
            applyBasis(spec.direction, gravityDir[i]);
        }
    }

    private void mapBombs() {
        int n = def.bombs.size();
        bombPos = new float[n][3];
        bombDir = new float[n][3];
        for (int i = 0; i < n; i++) {
            NifParticleRules.BombSpec spec = def.bombs.get(i);
            applyBasis(spec.position, bombPos[i]);
            bombPos[i][0] += origin[0];
            bombPos[i][1] += origin[1];
            bombPos[i][2] += origin[2];
            applyBasis(spec.direction, bombDir[i]);
        }
    }

    private void mapColliders() {
        int np = def.planarColliders.size();
        planarPos = new float[np][3];
        planarNormal = new float[np][3];
        planarX = new float[np][3];
        planarY = new float[np][3];
        for (int i = 0; i < np; i++) {
            NifParticleRules.PlanarColliderSpec spec = def.planarColliders.get(i);
            applyBasis(spec.position, planarPos[i]);
            planarPos[i][0] += origin[0];
            planarPos[i][1] += origin[1];
            planarPos[i][2] += origin[2];
            applyBasis(spec.planeNormal, planarNormal[i]);
            applyBasis(spec.xVector, planarX[i]);
            applyBasis(spec.yVector, planarY[i]);
        }
        int ns = def.sphericalColliders.size();
        sphericalCenter = new float[ns][3];
        for (int i = 0; i < ns; i++) {
            NifParticleRules.SphericalColliderSpec spec = def.sphericalColliders.get(i);
            applyBasis(spec.center, sphericalCenter[i]);
            sphericalCenter[i][0] += origin[0];
            sphericalCenter[i][1] += origin[1];
            sphericalCenter[i][2] += origin[2];
        }
    }

    private void seedStored() {
        if (def.storedParticles == null || def.particlesData == null) {
            return;
        }
        NiParticlesData data = def.particlesData;
        // Pin order (nifloader.cpp:1258-1266 @ f4bec41): the active-count
        // break counts examined entries, skipped ones included.
        int seeded = 0;
        for (int i = 0; i < def.storedParticles.size() && i < data.activeCount
                && seeded < capacity; i++) {
            NiParticleSystemController.ParticleInfo particle = def.storedParticles.get(i);
            if (particle.lifespan <= 0f || particle.code < 0
                    || particle.code * 3 + 2 >= data.vertices.length) {
                continue;
            }
            int slot = nextSlot;
            nextSlot = (nextSlot + 1) % capacity;
            seedLocal[0] = data.vertices[particle.code * 3];
            seedLocal[1] = data.vertices[particle.code * 3 + 1];
            seedLocal[2] = data.vertices[particle.code * 3 + 2];
            applyBasis(seedLocal, scratchOff);
            px[slot] = origin[0] + scratchOff[0];
            py[slot] = origin[1] + scratchOff[1];
            pz[slot] = origin[2] + scratchOff[2];
            applyBasis(particle.velocity, scratchOff);
            vx[slot] = scratchOff[0];
            vy[slot] = scratchOff[1];
            vz[slot] = scratchOff[2];
            age[slot] = Math.max(0f, particle.age);
            life[slot] = particle.lifespan;
            float size = def.initialSize;
            if (particle.code < data.sizes.length) {
                size *= data.sizes[particle.code];
            }
            baseSize[slot] = size;
            seeded++;
            if (nodes != null) {
                assignMesh(slot);
            }
        }
    }

    /** One-shot emission of {@code count} fresh particles at the current anchor (burst migration seam). */
    public void emitBurst(int count) {
        if (!spawned || count <= 0 || !DebugVars.particles) {
            return;
        }
        for (int i = 0; i < count; i++) {
            spawnFresh();
        }
    }

    private void spawnFresh() {
        int slot = nextSlot;
        nextSlot = (nextSlot + 1) % capacity;
        NifParticleRules.boxOffset(def, rng, scratchOff);
        applyBasis(scratchOff, scratchDir);
        px[slot] = origin[0] + scratchDir[0];
        py[slot] = origin[1] + scratchDir[1];
        pz[slot] = origin[2] + scratchDir[2];
        NifParticleRules.coneDirection(def.planarAngle, def.declination,
            def.planarAngleVariation, def.declinationVariation,
            rng.nextFloat(), rng.nextFloat(), scratchDir);
        float speed = NifParticleRules.shooterSpeed(def.speedMin, def.speedMax, rng.nextFloat());
        applyBasis(scratchDir, scratchOff);
        vx[slot] = scratchOff[0] * speed;
        vy[slot] = scratchOff[1] * speed;
        vz[slot] = scratchOff[2] * speed;
        age[slot] = 0f;
        life[slot] = NifParticleRules.burstLifetime(def.lifetime, def.lifetimeVariation, rng.nextFloat());
        baseSize[slot] = def.initialSize;
        if (nodes != null) {
            assignMesh(slot);
        }
    }

    /**
     * Advances emission, gravity and integration one frame.
     * Emission is gated by the particles debug toggle (existing
     * particles keep integrating, ParticleBursts.step pattern);
     * dead particles park hidden under the holder.
     */
    public void update(float dt) {
        if (dt <= 0f || !spawned) {
            return;
        }
        elapsedSinceSpawn += dt;
        if (DebugVars.particles && def.rate > 0f) {
            emitAcc += def.rate * dt;
            int spawn = (int) emitAcc;
            emitAcc -= spawn;
            for (int i = 0; i < spawn; i++) {
                spawnFresh();
            }
        }
        for (int slot = 0; slot < capacity; slot++) {
            if (life[slot] <= 0f || age[slot] >= life[slot]) {
                continue;
            }
            age[slot] += dt;
            for (int g = 0; g < def.gravities.size(); g++) {
                NifParticleRules.GravitySpec spec = def.gravities.get(g);
                NifParticleRules.gravityDeltaVel(spec.force, spec.type, spec.decay,
                    gravityPos[g][0], gravityPos[g][1], gravityPos[g][2],
                    gravityDir[g][0], gravityDir[g][1], gravityDir[g][2],
                    px[slot], py[slot], pz[slot], dt, scratchDv);
                vx[slot] += scratchDv[0];
                vy[slot] += scratchDv[1];
                vz[slot] += scratchDv[2];
            }
            for (int b = 0; b < def.bombs.size(); b++) {
                NifParticleRules.BombSpec spec = def.bombs.get(b);
                if (elapsedSinceSpawn >= spec.startTime
                        && elapsedSinceSpawn < spec.startTime + spec.duration) {
                    NifParticleRules.bombDeltaVel(spec.decayType, spec.symmetryType,
                        spec.range, spec.strength,
                        bombPos[b][0], bombPos[b][1], bombPos[b][2],
                        bombDir[b][0], bombDir[b][1], bombDir[b][2],
                        px[slot], py[slot], pz[slot], dt, scratchDv);
                    vx[slot] += scratchDv[0];
                    vy[slot] += scratchDv[1];
                    vz[slot] += scratchDv[2];
                }
            }
            float prevX = px[slot];
            float prevY = py[slot];
            float prevZ = pz[slot];
            px[slot] += vx[slot] * dt;
            py[slot] += vy[slot] * dt;
            pz[slot] += vz[slot] * dt;
            if (!def.planarColliders.isEmpty() || !def.sphericalColliders.isEmpty()) {
                // Collider bounce (particle.cpp:646-739 @ f4bec41):
                // reflect * bounceFactor and push back to the
                // contact point/surface. No colliders: skipped
                // entirely, trajectories byte-identical.
                scratchPos[0] = px[slot];
                scratchPos[1] = py[slot];
                scratchPos[2] = pz[slot];
                scratchVel[0] = vx[slot];
                scratchVel[1] = vy[slot];
                scratchVel[2] = vz[slot];
                boolean hit = false;
                for (int c = 0; c < def.planarColliders.size(); c++) {
                    NifParticleRules.PlanarColliderSpec spec = def.planarColliders.get(c);
                    hit |= NifParticleRules.applyPlanarCollider(spec.bounceFactor,
                        planarNormal[c][0], planarNormal[c][1], planarNormal[c][2],
                        planarPos[c][0], planarPos[c][1], planarPos[c][2],
                        planarX[c][0], planarX[c][1], planarX[c][2],
                        planarY[c][0], planarY[c][1], planarY[c][2],
                        spec.extents[0], spec.extents[1],
                        prevX, prevY, prevZ, scratchPos, scratchVel);
                }
                for (int c = 0; c < def.sphericalColliders.size(); c++) {
                    NifParticleRules.SphericalColliderSpec spec = def.sphericalColliders.get(c);
                    hit |= NifParticleRules.applySphericalCollider(spec.bounceFactor,
                        sphericalCenter[c][0], sphericalCenter[c][1], sphericalCenter[c][2],
                        spec.radius, prevX, prevY, prevZ, dt, scratchPos, scratchVel);
                }
                if (hit) {
                    px[slot] = scratchPos[0];
                    py[slot] = scratchPos[1];
                    pz[slot] = scratchPos[2];
                    vx[slot] = scratchVel[0];
                    vy[slot] = scratchVel[1];
                    vz[slot] = scratchVel[2];
                }
            }
        }
        if (nodes != null && (def.colorKeys != null
                || (def.colorKeyTimes != null && def.colorKeyTimes.length > 0))) {
            // Mid-life recolour (ParticleColorAffector operate,
            // particle.cpp:269-279 @ f4bec41): re-tint only when the
            // quantized colour actually changed (meshFor key steps).
            for (int slot = 0; slot < capacity; slot++) {
                if (life[slot] <= 0f || age[slot] >= life[slot]) {
                    continue;
                }
                NifParticleRules.colorAt(def, age[slot], life[slot], scratchCol);
                if (tintKeyOf(scratchCol) != tintKeys[slot]) {
                    assignMesh(slot);
                }
            }
        }
        if (nodes != null) {
            for (int slot = 0; slot < capacity; slot++) {
                updateNode(slot);
            }
        }
    }

    /** Deactivates every particle (cell rebuild pattern, ParticleBursts.clear). */
    public void clear() {
        killAll();
        if (nodes != null) {
            for (int slot = 0; slot < capacity; slot++) {
                updateNode(slot);
            }
        }
    }

    private void killAll() {
        for (int i = 0; i < capacity; i++) {
            life[i] = 0f;
            age[i] = 0f;
        }
    }

    private void applyBasis(float[] local, float[] out) {
        float x = local[0];
        float y = local[1];
        float z = local[2];
        out[0] = basis[0] * x + basis[1] * y + basis[2] * z;
        out[1] = basis[3] * x + basis[4] * y + basis[5] * z;
        out[2] = basis[6] * x + basis[7] * y + basis[8] * z;
    }

    // ---- Shared draw path (ParticleBursts pattern) ----

    /** The particle root node, or null before first attach. */
    public SceneNode node() {
        return root;
    }

    /**
     * Hangs the particle nodes under the caller's holder (same
     * inverse-root pose ParticleBursts uses, so particle locals
     * are plain caller-space poses). Creates meshes/nodes lazily;
     * safe to call per cell build, and re-assigns live meshes.
     */
    public void attach(SceneNode holder) {
        if (holder == null || Gdx.gl == null) {
            return;
        }
        if (root == null) {
            root = new SceneNode();
            root.name = "nif-particles";
            root.actor = true;
            nodes = new SceneNode[capacity];
            for (int i = 0; i < capacity; i++) {
                SceneNode node = new SceneNode();
                node.name = "particle";
                node.visible = false;
                nodes[i] = node;
                root.addChild(node);
            }
        }
        if (root.parent != null) {
            root.removeFromParent();
        }
        holder.addChild(root);
        for (int i = 0; i < capacity; i++) {
            if (life[i] > 0f && age[i] < life[i]) {
                assignMesh(i);
                updateNode(i);
            }
        }
    }

    private void assignMesh(int slot) {
        NifParticleRules.colorAt(def, age[slot], life[slot], scratchCol);
        SceneNode node = nodes[slot];
        node.meshes.clear();
        node.meshes.add(new MeshInstance(meshFor(scratchCol)));
        tintKeys[slot] = tintKeyOf(scratchCol);
    }

    private static int tintKeyOf(float[] color) {
        return ((Math.round(color[0] * 32f) & 63) << 12)
            | ((Math.round(color[1] * 32f) & 63) << 6)
            | (Math.round(color[2] * 32f) & 63);
    }

    private MeshGpu meshFor(float[] color) {
        int key = tintKeyOf(color);
        MeshGpu mesh = tintMeshes.get(key);
        if (mesh == null) {
            mesh = octaMesh(color);
            tintMeshes.put(key, mesh);
        }
        return mesh;
    }

    // Unit octahedron in the shipped glow-flash style: emission
    // colour, depth-test on, depth-write off, cull off (copied from
    // ParticleBursts.octaMesh; blending follows the retained alpha
    // property, defaulting to additive glow).
    private MeshGpu octaMesh(float[] color) {
        float[][] pts = {{0f, 0f, -1f}, {0f, 0f, 1f}, {1f, 0f, 0f},
            {-1f, 0f, 0f}, {0f, 1f, 0f}, {0f, -1f, 0f}};
        int[][] tris = {
            {0, 2, 4}, {0, 4, 3}, {0, 3, 5}, {0, 5, 2},
            {1, 4, 2}, {1, 3, 4}, {1, 5, 3}, {1, 2, 5},
        };
        float[] v = new float[pts.length * MeshGpu.STRIDE_FLOATS];
        for (int i = 0; i < pts.length; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            v[o] = pts[i][0];
            v[o + 1] = pts[i][1];
            v[o + 2] = pts[i][2];
            v[o + 5] = 1f;
            int c = o + MeshGpu.COLOR_OFFSET;
            v[c] = color[0];
            v[c + 1] = color[1];
            v[c + 2] = color[2];
            v[c + 3] = color[3];
        }
        short[] idx = new short[tris.length * 3];
        for (int i = 0; i < tris.length; i++) {
            for (int j = 0; j < 3; j++) {
                idx[i * 3 + j] = (short) tris[i][j];
            }
        }
        MeshGpu mesh = new MeshGpu(v, idx);
        int tex = GpuCache.whiteId();
        boolean resolved = false;
        if (!def.texturePath.isEmpty()) {
            int resolvedTex = GpuCache.texture(def.texturePath);
            if (resolvedTex != 0) {
                tex = resolvedTex;
                resolved = true;
            }
        }
        if (!resolved) {
            // Embedded fallback before white (external wins above,
            // per NifSceneBuilder.resolveSource / upstream
            // handleSourceTexture, nifloader.cpp:567-575 @ f4bec41).
            int embedded = NifParticleRules.embeddedTextureId(def);
            if (embedded != 0) {
                tex = embedded;
            }
        }
        mesh.baseTex = tex;
        mesh.darkTex = tex;
        mesh.detailTex = tex;
        mesh.glowTex = tex;
        mesh.textureId = tex;
        mesh.colorMode = MeshGpu.COLOR_EMISSION;
        mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 0f;
        mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 0f;
        mesh.alphaBlend = true;
        mesh.blendSrc = GL20.GL_SRC_ALPHA;
        mesh.blendDst = def.alphaBlend ? GL20.GL_ONE_MINUS_SRC_ALPHA : GL20.GL_ONE;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.noSorter = true;
        // NiFlipController retained at bind (nifloader.cpp:1162-1164
        // @ f4bec41, via applyNodeProperties :788): swap baseTex per
        // frame from the retained sources; absent flip is a no-op.
        NifParticleRules.attachFlip(mesh, def);
        return mesh;
    }

    private void updateNode(int slot) {
        SceneNode node = nodes[slot];
        if (life[slot] > 0f && age[slot] < life[slot]) {
            float size = size(slot);
            tmpMat.idt().translate(px[slot], py[slot], pz[slot]).scale(size, size, size);
            node.local.set(tmpMat);
            node.visible = size > 0f;
            if (node.visible) {
                node.boundAround(px[slot], py[slot], pz[slot], Math.max(1f, size));
            }
        } else {
            node.visible = false;
        }
        node.moved = true;
    }

    public void dispose() {
        for (MeshGpu mesh : tintMeshes.values()) {
            mesh.dispose();
        }
        tintMeshes.clear();
        if (root != null) {
            root.removeFromParent();
            root = null;
            nodes = null;
        }
    }
}
