package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import io.github.jvmmw.debug.DebugVars;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Pooled spell-hit particle bursts (batch-next28 slice 1).
 *
 * <p>Upstream spell hits spawn NIF instances whose
 * NiParticleSystemController modifiers drive emission
 * (spellcasting.cpp:559-592 @ f4bec41); Java cannot play those
 * emitters yet, so v1 is a bounded substitute: a pooled burst at
 * the already-computed hit point, with the upstream emitter
 * mathematics applied literally (ParticleShooter,
 * GrowFadeAffector, gravity magic 1.6, auto-rate). Burst
 * life/size/speed kinds are provisional Java constants (upstream
 * values live in uninspected VFX NIF assets), never MGEF-derived.
 * Rotation is omitted: upstream leaves NiParticleRotation unused
 * (nifloader.cpp:1212-1215 @ f4bec41). The pool core is GL-free;
 * meshes and scene nodes are created lazily on attach/spawn in a
 * GL context, so headless tests drive spawn/step without GL.
 */
public final class ParticleBursts {

    public static final int BURST_SLOTS = 16;
    public static final int PARTS_PER_BURST = 24;
    private static final int TOTAL = BURST_SLOTS * PARTS_PER_BURST;

    // Provisional v1 kind constants (see class doc).
    private static final float HIT_LIFE = 0.35f;
    private static final float HIT_LIFE_VAR = 0.1f;
    private static final float HIT_SIZE = 10f;
    private static final float SPEED_MIN = 40f;
    private static final float SPEED_MAX = 140f;
    private static final float GROW_TIME = 0.05f;
    private static final float FADE_TIME = 0.15f;

    /** std::numeric_limits&lt;float&gt;::epsilon() (particle.cpp:215-216 @ f4bec41). */
    public static final float LIFE_EPSILON = 1.1920929E-7f;

    /** Element glow tints, identical values to ProjectilePool's table. */
    private static final float[][] ELEMENT_COLORS = {
        {1.0f, 0.42f, 0.08f},
        {0.45f, 0.85f, 1.0f},
        {0.62f, 0.55f, 1.0f},
        {0.35f, 1.0f, 0.35f},
        {0.75f, 0.85f, 1.0f},
        {0.45f, 0.45f, 0.45f},
    };

    private final float[] px = new float[TOTAL];
    private final float[] py = new float[TOTAL];
    private final float[] pz = new float[TOTAL];
    private final float[] vx = new float[TOTAL];
    private final float[] vy = new float[TOTAL];
    private final float[] vz = new float[TOTAL];
    private final float[] age = new float[TOTAL];
    private final float[] life = new float[TOTAL];
    private final float[] baseSize = new float[TOTAL];
    private final boolean[] slotActive = new boolean[BURST_SLOTS];
    private final float[] slotAge = new float[BURST_SLOTS];
    private int nextSlot;
    private final Random rng = new Random(1234L);

    private SceneNode root;
    private SceneNode[] nodes;
    private MeshGpu[] elementMeshes;
    private final Map<Integer, MeshGpu> tintMeshes = new HashMap<>();
    private final Matrix4 tmpMat = new Matrix4();

    // ---- Pure upstream emitter math (particle.cpp/nifloader.cpp) ----

    // OpenMW components/nifosg/particle.cpp:211 @ f4bec41
    public static float shooterSpeed(float min, float max, float roll) {
        return min + (max - min) * roll;
    }

    // OpenMW components/nifosg/particle.cpp:203-209 @ f4bec41:
    // dir = Quat(vdir,Y) * Quat(hdir,Z) * (0,0,1), angles in radians,
    // hdir/vdir centred on the base angles with (2*roll-1) spread.
    public static void coneDirection(float hAngle, float vAngle, float hSpread,
                                     float vSpread, float rollH, float rollV,
                                     float[] out) {
        float hdir = hAngle + hSpread * (2f * rollH - 1f);
        float vdir = vAngle + vSpread * (2f * rollV - 1f);
        Vector3 dir = new Vector3(0f, 0f, 1f);
        dir.mul(new Matrix4().idt()
            .rotate(new Vector3(0f, 1f, 0f), (float) Math.toDegrees(vdir))
            .rotate(new Vector3(0f, 0f, 1f), (float) Math.toDegrees(hdir)));
        out[0] = dir.x;
        out[1] = dir.y;
        out[2] = dir.z;
    }

    // OpenMW components/nifosg/particle.cpp:215-216 @ f4bec41:
    // variation is ADDED (not ±half), floored at float epsilon.
    public static float burstLifetime(float lifeBase, float lifeVar, float roll) {
        return Math.max(LIFE_EPSILON, lifeBase + lifeVar * roll);
    }

    // OpenMW components/nifosg/nifloader.cpp:1307-1313 @ f4bec41
    public static float autoRate(int count, float lifetime, float lifeVar) {
        if (lifetime + lifeVar == 0f) {
            return 0f;
        }
        return count / (lifetime + lifeVar / 2f);
    }

    // OpenMW components/nifosg/particle.cpp:246-254 @ f4bec41
    public static float growFadeSize(float base, float age, float life,
                                     float growTime, float fadeTime) {
        float size = base;
        if (age < growTime && growTime != 0f) {
            size *= age / growTime;
        }
        if (life - age < fadeTime && fadeTime != 0f) {
            size *= (life - age) / fadeTime;
        }
        return size;
    }

    // OpenMW components/nifosg/particle.cpp:314-347 @ f4bec41 (magic
    // 1.6 at :316): force * dt * 1.6 * exp(-decay * dist).
    public static float gravityStep(float force, float decay, float dist, float dt) {
        return (float) (force * dt * 1.6 * Math.exp(-decay * dist));
    }

    // ---- Pool ----

    /**
     * Emits one burst at a GL point. Tint {@code 0,0,0} falls back
     * to the element table (ProjectilePool colours). Reuses the
     * oldest slot round-robin, mirroring spawnFlash slot reuse.
     */
    public void spawnBurst(float px0, float py0, float pz0, int element,
                           float tintR, float tintG, float tintB, float size) {
        if (!DebugVars.particles) {
            return;
        }
        int kind = element >= 0 && element < ELEMENT_COLORS.length
            ? element : ELEMENT_COLORS.length - 1;
        float r = tintR;
        float g = tintG;
        float b = tintB;
        if (r == 0f && g == 0f && b == 0f) {
            r = ELEMENT_COLORS[kind][0];
            g = ELEMENT_COLORS[kind][1];
            b = ELEMENT_COLORS[kind][2];
        }
        float burstSize = size > 0f ? size : HIT_SIZE;
        int slot = nextSlot;
        nextSlot = (nextSlot + 1) % BURST_SLOTS;
        slotActive[slot] = true;
        slotAge[slot] = 0f;
        int base = slot * PARTS_PER_BURST;
        float[] dir = new float[3];
        for (int i = 0; i < PARTS_PER_BURST; i++) {
            int p = base + i;
            // Full-sphere v1 cone: horizontal spread PI around the
            // circle, vertical spread PI/2 around the horizon
            // (provisional Java kind; upstream angles live in the
            // uninspected VFX NIF assets).
            coneDirection(0f, 0f, (float) Math.PI, (float) (Math.PI / 2), rng.nextFloat(),
                rng.nextFloat(), dir);
            float speed = shooterSpeed(SPEED_MIN, SPEED_MAX, rng.nextFloat());
            px[p] = px0;
            py[p] = py0;
            pz[p] = pz0;
            vx[p] = dir[0] * speed;
            vy[p] = dir[1] * speed;
            vz[p] = dir[2] * speed;
            age[p] = 0f;
            life[p] = burstLifetime(HIT_LIFE, HIT_LIFE_VAR, rng.nextFloat());
            baseSize[p] = burstSize;
            if (nodes != null) {
                assignMesh(p, kind, r, g, b);
            }
        }
    }

    /** Advance all bursts one frame; dead particles park at zero scale. */
    public void step(float dt) {
        if (dt <= 0f) {
            return;
        }
        // Force pre-divided by the 1.6 magic so net fall matches the
        // shared projectile gravity.
        float dv = gravityStep(
            (float) (io.github.jvmmw.esm.CombatRules.PROJECTILE_GRAVITY / 1.6), 0f, 0f, dt);
        for (int slot = 0; slot < BURST_SLOTS; slot++) {
            if (!slotActive[slot]) {
                continue;
            }
            slotAge[slot] += dt;
            int base = slot * PARTS_PER_BURST;
            boolean anyLive = false;
            for (int i = 0; i < PARTS_PER_BURST; i++) {
                int p = base + i;
                age[p] += dt;
                if (age[p] < life[p]) {
                    anyLive = true;
                    vy[p] -= dv;
                    px[p] += vx[p] * dt;
                    py[p] += vy[p] * dt;
                    pz[p] += vz[p] * dt;
                }
                updateNode(p);
            }
            if (!anyLive) {
                slotActive[slot] = false;
            }
        }
    }

    public int liveParticleCount() {
        int live = 0;
        for (int p = 0; p < TOTAL; p++) {
            if (age[p] < life[p] && life[p] > 0f) {
                live++;
            }
        }
        return live;
    }

    /** Deactivates every burst (cell rebuild). */
    public void clear() {
        for (int s = 0; s < BURST_SLOTS; s++) {
            slotActive[s] = false;
            slotAge[s] = 0f;
        }
        for (int p = 0; p < TOTAL; p++) {
            age[p] = 0f;
            life[p] = 0f;
            updateNode(p);
        }
    }

    /**
     * Hangs the particle nodes under the projectile holder (same
     * inverse-root pose, so particle locals are plain GL poses).
     * Creates meshes/nodes lazily; safe to call per cell build.
     */
    public void attach(SceneNode holder) {
        if (holder == null || Gdx.gl == null) {
            return;
        }
        if (root == null) {
            root = new SceneNode();
            root.name = "particles";
            root.actor = true;
            nodes = new SceneNode[TOTAL];
            for (int p = 0; p < TOTAL; p++) {
                SceneNode node = new SceneNode();
                node.name = "particle";
                node.visible = false;
                nodes[p] = node;
                root.addChild(node);
            }
        }
        if (root.parent != null) {
            root.removeFromParent();
        }
        holder.addChild(root);
    }

    private void assignMesh(int p, int kind, float r, float g, float b) {
        SceneNode node = nodes[p];
        MeshGpu mesh = meshFor(kind, r, g, b);
        node.meshes.clear();
        node.meshes.add(new MeshInstance(mesh));
    }

    private MeshGpu meshFor(int kind, float r, float g, float b) {
        float[] ec = ELEMENT_COLORS[kind];
        boolean elementTint = Math.abs(r - ec[0]) < 0.004f
            && Math.abs(g - ec[1]) < 0.004f && Math.abs(b - ec[2]) < 0.004f;
        if (elementTint) {
            if (elementMeshes == null) {
                elementMeshes = new MeshGpu[ELEMENT_COLORS.length];
            }
            if (elementMeshes[kind] == null) {
                elementMeshes[kind] = octaMesh(r, g, b);
            }
            return elementMeshes[kind];
        }
        int key = ((Math.round(r * 32f) & 63) << 12) | ((Math.round(g * 32f) & 63) << 6)
            | (Math.round(b * 32f) & 63);
        MeshGpu mesh = tintMeshes.get(key);
        if (mesh == null) {
            mesh = octaMesh(r, g, b);
            tintMeshes.put(key, mesh);
        }
        return mesh;
    }

    // Unit octahedron in the shipped glow-flash style: additive
    // emission, depth-test on, depth-write off, cull off.
    private MeshGpu octaMesh(float r, float g, float b) {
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
            v[o + 8] = r;
            v[o + 9] = g;
            v[o + 10] = b;
            v[o + 11] = 1f;
        }
        short[] idx = new short[tris.length * 3];
        for (int i = 0; i < tris.length; i++) {
            for (int j = 0; j < 3; j++) {
                idx[i * 3 + j] = (short) tris[i][j];
            }
        }
        MeshGpu mesh = new MeshGpu(v, idx);
        int white = GpuCache.whiteId();
        mesh.baseTex = white;
        mesh.darkTex = white;
        mesh.detailTex = white;
        mesh.glowTex = white;
        mesh.textureId = white;
        mesh.colorMode = MeshGpu.COLOR_EMISSION;
        mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 0f;
        mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 0f;
        mesh.alphaBlend = true;
        mesh.blendSrc = GL20.GL_SRC_ALPHA;
        mesh.blendDst = GL20.GL_ONE;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.noSorter = true;
        return mesh;
    }

    private void updateNode(int p) {
        if (nodes == null) {
            return;
        }
        SceneNode node = nodes[p];
        if (age[p] < life[p] && life[p] > 0f) {
            float size = growFadeSize(baseSize[p], age[p], life[p], GROW_TIME, FADE_TIME);
            tmpMat.idt().translate(px[p], py[p], pz[p]).scale(size, size, size);
            node.local.set(tmpMat);
            node.visible = size > 0f;
            if (node.visible) {
                node.boundAround(px[p], py[p], pz[p], Math.max(1f, size));
            }
        } else {
            node.visible = false;
        }
        node.moved = true;
    }
}
