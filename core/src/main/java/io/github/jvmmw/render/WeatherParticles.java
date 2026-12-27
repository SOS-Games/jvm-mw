package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import io.github.jvmmw.debug.DebugVars;

import java.util.Random;

/**
 * Ashstorm / Blight / Blizzard weather particles (slice H).
 *
 * <p>Upstream spawns the weather's whole particle-effect NIF
 * (ashcloud / blightcloud / blizzard) as an instance under
 * {@code mParticleNode}, a {@code PositionAttitudeTransform}
 * child of the camera-relative sky root
 * (sky.cpp:265,692-700 @ f4bec41), so the emitter rides the
 * camera. The effect hard-switches at the next weather's
 * Rain_Threshold with precipitation alpha ramping across it
 * (weather.cpp:1376-1412 @ f4bec41), and the node's particles
 * take that alpha (sky.cpp:705,723 @ f4bec41). When the effect
 * model changes the old instance is removed; an empty effect
 * removes the particle node entirely (sky.cpp:666-689 @ f4bec41).
 * Disabling the sky (interior) clears the current effect so it
 * respawns fresh on return (sky.cpp:588-592 @ f4bec41).
 *
 * <p>The parser now retains the NIF emitters, so a weather
 * effect can be bound emitter-driven ({@link #bindEmitter}
 * per effect, definitions built by
 * {@link NifParticleRules#bind} on the effect NIF):
 * emission rate (the upstream counter rate,
 * nifloader.cpp:1306-1313 @ f4bec41), life, size, shooter
 * speed and emitter-box extents then come from the retained
 * data, with the provisional Java constants as the per-effect
 * fallback when nothing is bound for that effect. This
 * remains the bounded substitute in the {@link ParticleBursts}
 * mould: dedicated pooled storage (the 16 one-shot burst
 * slots and the rain streaks are never touched), soft white
 * quads billboarded to the camera, tinted from the row's
 * fog-day colour. What
 * upstream does that this keeps: effect selection
 * from the precip row (already threshold-switched by
 * WeatherState), alpha from the same precipitation alpha,
 * cleanup on any effect change or inactive frame, and storm
 * drift direction — ash and blight blow away from Red
 * Mountain (25000, 70000) (weather.cpp:48-61 @ f4bec41);
 * blizzard uses the default direction (0,1,0)
 * (weather.cpp:139-143 @ f4bec41). What differs when
 * unbound: emission rate, life, size and speed are
 * provisional Java constants (the upstream values live
 * inside the NIF emitters; the Weather cfg blocks carry no
 * diameter/count keys for these weathers — weather.cpp:
 * 150-191 @ f4bec41), quads wrap in
 * the (1024,1024,800) box upstream reserves for weather
 * particle systems (sky.cpp:711 @ f4bec41; upstream attaches
 * that wrap only to rain and snow, the ash-family NIF boxes
 * do the containing there), and drift replaces the upstream
 * node rotation (sky.cpp:536-544 @ f4bec41). Snow is not
 * handled here: it stays on the slow {@link RainEmitter}
 * streaks (slice E).
 */
public final class WeatherParticles {

    /** Pool cap: covers the fastest kind (blizzard rate x life). */
    public static final int MAX_PARTICLES = 1200;
    /** Per-frame dt cap, matching RainEmitter. */
    public static final float DT_CAP = 0.2f;
    /** Camera box ranges (sky.cpp:711 @ f4bec41). */
    public static final float BOX_X = 1024f;
    public static final float BOX_Y = 1024f;
    public static final float BOX_Z = 800f;
    /** Red Mountain position (weather.cpp:56 @ f4bec41). */
    public static final float RED_MOUNTAIN_X = 25000f;
    public static final float RED_MOUNTAIN_Y = 70000f;

    public static final String EFFECT_ASH = "meshes/ashcloud.nif";
    public static final String EFFECT_BLIGHT = "meshes/blightcloud.nif";
    public static final String EFFECT_BLIZZARD = "meshes/blizzard.nif";

    private static final int KIND_NONE = 0;
    private static final int KIND_ASH = 1;
    private static final int KIND_BLIGHT = 2;
    private static final int KIND_BLIZZARD = 3;

    // Provisional v1 kind constants (see class doc): rate/s,
    // life base/variation, quad size, drift base, sink, alpha.
    private static final float[] KIND_RATE = {0f, 110f, 150f, 280f};
    private static final float[] KIND_LIFE = {0f, 4f, 4f, 3f};
    private static final float[] KIND_LIFE_VAR = {0f, 1.5f, 1.5f, 1f};
    private static final float[] KIND_SIZE = {0f, 7f, 9f, 11f};
    private static final float[] KIND_DRIFT = {0f, 25f, 35f, 80f};
    private static final float[] KIND_SINK = {0f, 6f, 4f, 55f};
    private static final float[] KIND_ALPHA = {0f, 0.5f, 0.55f, 0.75f};


    private final float[] px = new float[MAX_PARTICLES];
    private final float[] py = new float[MAX_PARTICLES];
    private final float[] pz = new float[MAX_PARTICLES];
    private final float[] vx = new float[MAX_PARTICLES];
    private final float[] vy = new float[MAX_PARTICLES];
    private final float[] vz = new float[MAX_PARTICLES];
    private final float[] age = new float[MAX_PARTICLES];
    private final float[] life = new float[MAX_PARTICLES];
    private final float[] size = new float[MAX_PARTICLES];
    private final float[] verts = new float[MAX_PARTICLES * 4 * MeshGpu.STRIDE_FLOATS];
    private final Random rng;

    private int nextSlot;
    private float emitAcc;
    private float prevCamX;
    private float prevCamY;
    private float prevCamZ;
    private boolean hasPrevCam;
    private int liveCount;
    private String currentEffect = "";
    private int currentKind = KIND_NONE;
    private float tintR;
    private float tintG;
    private float tintB;
    // Scratch (no per-frame allocation); storm dir for this step.
    private final float[] stormScratch = new float[3];
    private float stormX;
    private float stormY;
    private final NifParticleRules.Definition[] boundByKind =
        new NifParticleRules.Definition[4];
    private NifParticleRules.Definition activeDef;
    private PrecipOccluder occluder;
    // Live-retest stamps (column + frame of the last test, visible
    // or occluded) and the round-robin budget; only consulted with
    // an occluder. Hidden particles keep falling and ageing
    // (upstream discards fragments, not particles) and re-emerge
    // on a later visible retest; liveCount counts visible ones only.
    private final long[] retestCell = new long[MAX_PARTICLES];
    private final int[] retestFrame = new int[MAX_PARTICLES];
    private final boolean[] hidden = new boolean[MAX_PARTICLES];
    private final PrecipOccluder.Retester retester = new PrecipOccluder.Retester();
    private int frame;

    private SceneNode node;
    private MeshGpu mesh;

    public WeatherParticles() {
        this(new Random());
    }

    public WeatherParticles(Random rng) {
        this.rng = rng;
    }

    /** The scene node (created lazily), or null before first attach. */
    public SceneNode node() {
        return node;
    }

    public int liveCount() {
        return liveCount;
    }

    /** Model name of the effect currently maintained ("" when none). */
    public String activeEffect() {
        return currentEffect;
    }

    /**
     * Binds retained emitter data for one weather effect
     * (ashcloud / blightcloud / blizzard model names); while
     * bound, that effect's rate, life, size, shooter speed and
     * emitter-box extents come from {@code definition} instead
     * of the provisional kind constants. A null definition (or
     * never binding) restores the provisional fallback for
     * that effect. Bindings are per effect, so an effect
     * switch never inherits another effect's data.
     *
     * @throws IllegalArgumentException for an unrecognized effect name
     */
    public void bindEmitter(String effect, NifParticleRules.Definition definition) {
        int kind = kindOf(effect);
        if (kind == KIND_NONE) {
            throw new IllegalArgumentException("Unknown weather particle effect: " + effect);
        }
        boundByKind[kind] = definition;
    }

    /** The definition bound for an effect, or null when unbound/unrecognized. */
    public NifParticleRules.Definition boundEmitter(String effect) {
        int kind = kindOf(effect);
        return kind == KIND_NONE ? null : boundByKind[kind];
    }

    /**
     * Spawn-time occlusion test ({@link PrecipOccluder}); null
     * (the default) never occludes and keeps the exact
     * pre-occlusion spawn/RNG path. With an occluder, live
     * particles are also retested on entering a new column (or
     * periodically in-column) under a per-frame budget, and
     * occluded particles are hidden (not killed): they keep
     * falling and a later visible retest shows the same particle
     * again — the CPU mirror of upstream's per-frame depth
     * discard. Clearing the occluder unhides every particle.
     * Retests draw no RNG, so the visible path matches the null
     * path exactly.
     */
    public void setOccluder(PrecipOccluder occluder) {
        if (occluder == null && this.occluder != null) {
            java.util.Arrays.fill(hidden, false);
        }
        this.occluder = occluder;
    }

    /** The spawn-time occluder, or null when never occluded. */
    public PrecipOccluder occluder() {
        return occluder;
    }

    /** Fail-open spawn test: no occluder (or a throwing one) never hides. */
    private boolean occludedSpawn(float x, float y, float z) {
        if (occluder == null) {
            return false;
        }
        try {
            return occluder.occluded(x, y, z);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Hangs the particle node under the scene root (TES space, identity local). */
    public void attach(SceneNode root) {
        if (root == null) {
            return;
        }
        if (node == null) {
            node = new SceneNode();
            node.name = "weather-particles";
            node.actor = true;
        }
        if (node.parent != root) {
            node.removeFromParent();
            root.addChild(node);
        }
    }

    private static int kindOf(String effect) {
        if (effect == null || effect.isEmpty()) {
            return KIND_NONE;
        }
        if (effect.contains("ashcloud")) {
            return KIND_ASH;
        }
        if (effect.contains("blightcloud")) {
            return KIND_BLIGHT;
        }
        if (effect.contains("blizzard")) {
            return KIND_BLIZZARD;
        }
        return KIND_NONE;
    }

    /**
     * Weather-particle model for a precip row (weather.cpp:664-667
     * @ f4bec41): ashcloud / blightcloud / blizzard select their
     * models; snow returns "" (it rides the rain streaks, slice E)
     * and every other weather carries no particle effect upstream.
     */
    public static String effectFor(WeatherTable.Row row) {
        if (row == null) {
            return "";
        }
        String effect = row.particleEffect;
        return kindOf(effect) != KIND_NONE && effect != null ? effect : "";
    }

    /** Weather-particle model for a weather index (selection seam for tests/tools). */
    public static String effectForWeather(WeatherTable table, int weather) {
        return table == null ? "" : effectFor(table.row(weather));
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:48-61,139-143 @ f4bec41,
    // in TES axes (x, y, z-up). Ash/blight blow away from Red
    // Mountain; everything else (blizzard here) uses (0,1,0).
    public static float[] stormDirection(String effect, float camX, float camY, float[] out) {
        int kind = kindOf(effect);
        if (kind == KIND_ASH || kind == KIND_BLIGHT) {
            float dx = camX - RED_MOUNTAIN_X;
            float dy = camY - RED_MOUNTAIN_Y;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 1e-6f) {
                out[0] = dx / len;
                out[1] = dy / len;
                out[2] = 0f;
                return out;
            }
        }
        out[0] = 0f;
        out[1] = 1f;
        out[2] = 0f;
        return out;
    }

    /**
     * Advances the emitter. Camera and forward are TES coordinates
     * (x, y, z-up), the same seam as RainEmitter.step. Inactive
     * (interior, underwater, particles toggled off, no precip)
     * kills every particle and respawns fresh on return.
     */
    public void step(float dt, float camX, float camY, float camZ,
                     float fwdX, float fwdY, float fwdZ,
                     WeatherTable.Row row, float precipAlpha, float windSpeed,
                     boolean active) {
        String desired = effectFor(row);
        if (!active || desired.isEmpty() || precipAlpha <= 0f || dt <= 0f || !DebugVars.particles) {
            killAll();
            currentEffect = "";
            currentKind = KIND_NONE;
            activeDef = null;
            hasPrevCam = false;
            emitAcc = 0f;
            if (node != null) {
                node.visible = false;
            }
            return;
        }
        if (!desired.equals(currentEffect)) {
            // Effect change (incl. first spawn): old particles die
            // with the old instance, as upstream removes it
            // (sky.cpp:671-676 @ f4bec41).
            killAll();
            currentEffect = desired;
            currentKind = kindOf(desired);
            hasPrevCam = false;
            emitAcc = 0f;
            float[][][] colors = row.colors;
            if (colors != null && colors.length > 1 && colors[1] != null
                    && colors[1].length > 1 && colors[1][1] != null && colors[1][1].length > 2) {
                tintR = colors[1][1][0];
                tintG = colors[1][1][1];
                tintB = colors[1][1][2];
            }
        }
        frame++;
        float stepDt = Math.min(dt, DT_CAP);
        float[] storm = stormDirection(currentEffect, camX, camY, stormScratch);
        stormX = storm[0];
        stormY = storm[1];
        activeDef = boundByKind[currentKind];

        // Emitter-driven parameters win per field where the
        // retained data carries them; everything else keeps
        // the provisional kind constants (the sink included:
        // weather gravity affectors are the player's remainder).
        boolean useDef = activeDef != null && activeDef.rate > 0f;
        float rate = useDef ? activeDef.rate : KIND_RATE[currentKind];
        boolean useLife = activeDef != null && activeDef.lifetime > 0f;
        float lifeBase = useLife ? activeDef.lifetime : KIND_LIFE[currentKind];
        float lifeVar = useLife ? activeDef.lifetimeVariation : KIND_LIFE_VAR[currentKind];
        boolean useSize = activeDef != null && activeDef.initialSize > 0f;
        float sizeBase = useSize ? activeDef.initialSize : KIND_SIZE[currentKind];
        boolean useSpeed = activeDef != null && activeDef.speedMax > 0f;
        float rangeX = BOX_X;
        float rangeY = BOX_Y;
        float rangeZ = BOX_Z;
        if (activeDef != null) {
            if (activeDef.halfExtents[0] > 0f) {
                rangeX = activeDef.halfExtents[0] * 2f;
            }
            if (activeDef.halfExtents[1] > 0f) {
                rangeY = activeDef.halfExtents[1] * 2f;
            }
            if (activeDef.halfExtents[2] > 0f) {
                rangeZ = activeDef.halfExtents[2] * 2f;
            }
        }

        emitAcc += rate * stepDt;
        int spawn = (int) emitAcc;
        emitAcc -= spawn;
        float driftBase = KIND_DRIFT[currentKind] + Math.max(0f, windSpeed);
        for (int i = 0; i < spawn; i++) {
            // Position draws first, in today's order; an occluded
            // spawn stops there (no ring slot, none of the
            // velocity/life/size draws), so the null/visible path
            // keeps the exact pre-occlusion RNG sequence.
            float sx = camX + (rng.nextFloat() - 0.5f) * rangeX;
            float sy = camY + (rng.nextFloat() - 0.5f) * rangeY;
            float sz = camZ + (rng.nextFloat() - 0.5f) * rangeZ;
            if (occludedSpawn(sx, sy, sz)) {
                continue;
            }
            int s = nextSlot;
            nextSlot = (nextSlot + 1) % MAX_PARTICLES;
            px[s] = sx;
            py[s] = sy;
            pz[s] = sz;
            float speed;
            if (useSpeed) {
                speed = ParticleBursts.shooterSpeed(activeDef.speedMin,
                        activeDef.speedMax, rng.nextFloat())
                    + Math.max(0f, windSpeed);
            } else {
                speed = driftBase * (0.65f + 0.7f * rng.nextFloat());
            }
            vx[s] = stormX * speed + (rng.nextFloat() - 0.5f) * speed * 0.35f;
            vy[s] = stormY * speed + (rng.nextFloat() - 0.5f) * speed * 0.35f;
            vz[s] = -KIND_SINK[currentKind] * (0.5f + rng.nextFloat())
                    + (rng.nextFloat() - 0.5f) * 8f;
            age[s] = 0f;
            life[s] = ParticleBursts.burstLifetime(lifeBase, lifeVar, rng.nextFloat());
            size[s] = sizeBase * (0.6f + 0.7f * rng.nextFloat());
            hidden[s] = false;
            retestCell[s] = PrecipOccluder.cellKey(sx, sy);
            retestFrame[s] = frame;
        }

        float dx = hasPrevCam ? camX - prevCamX : 0f;
        float dy = hasPrevCam ? camY - prevCamY : 0f;
        float dz = hasPrevCam ? camZ - prevCamZ : 0f;
        liveCount = 0;
        for (int s = 0; s < MAX_PARTICLES; s++) {
            if (age[s] >= life[s]) {
                continue;
            }
            if (!hidden[s]) {
                liveCount++;
            }
            age[s] += stepDt;
            float x = px[s] + vx[s] * stepDt - dx;
            float y = py[s] + vy[s] * stepDt - dy;
            float z = pz[s] + vz[s] * stepDt - dz;
            px[s] = camX + RainEmitter.wrapRelative(x - camX, BOX_X / 2f, BOX_X);
            py[s] = camY + RainEmitter.wrapRelative(y - camY, BOX_Y / 2f, BOX_Y);
            pz[s] = camZ + RainEmitter.wrapRelative(z - camZ, BOX_Z / 2f, BOX_Z);
        }
        prevCamX = camX;
        prevCamY = camY;
        prevCamZ = camZ;
        hasPrevCam = true;

        // Live retest (CPU mirror of the per-frame depth discard):
        // particles that drifted/wrapped under a roof are hidden
        // here instead of falling visibly through it, and hidden
        // particles a later retest finds uncovered become visible
        // again. Fail-open throughout via occludedSpawn; skipped
        // entirely with no occluder, which keeps the gate-off path
        // byte-identical.
        if (occluder != null) {
            retester.beginFrame(MAX_PARTICLES);
            int s;
            while ((s = retester.nextCandidate()) >= 0) {
                if (age[s] >= life[s]) {
                    continue;
                }
                if (!PrecipOccluder.retestDue(retestCell[s], retestFrame[s], px[s], py[s], frame)) {
                    continue;
                }
                retester.admit();
                if (occludedSpawn(px[s], py[s], pz[s])) {
                    if (!hidden[s]) {
                        hidden[s] = true;
                        liveCount--;
                    }
                } else if (hidden[s]) {
                    hidden[s] = false;
                    liveCount++;
                }
                retestCell[s] = PrecipOccluder.cellKey(px[s], py[s]);
                retestFrame[s] = frame;
            }
            retester.endFrame();
        }

        rebuildMesh(precipAlpha, fwdX, fwdY, fwdZ, camX, camY, camZ);
    }

    private void killAll() {
        for (int s = 0; s < MAX_PARTICLES; s++) {
            age[s] = life[s];
            hidden[s] = false;
        }
        liveCount = 0;
    }

    private void rebuildMesh(float precipAlpha, float fwdX, float fwdY, float fwdZ,
                             float camX, float camY, float camZ) {
        if (Gdx.gl == null) {
            return;
        }
        // Spherical billboard axes from the view forward (TES):
        // right = fwd x up(0,0,1) in the horizontal plane,
        // up2 = right x fwd. Looking straight up/down falls
        // back to right = +X.
        float fLen = (float) Math.sqrt(fwdX * fwdX + fwdY * fwdY + fwdZ * fwdZ);
        float fx = 0f;
        float fy = 1f;
        float fz = 0f;
        if (fLen > 1e-6f) {
            fx = fwdX / fLen;
            fy = fwdY / fLen;
            fz = fwdZ / fLen;
        }
        float rx = fy;
        float ry = -fx;
        float rLen = (float) Math.sqrt(rx * rx + ry * ry);
        if (rLen > 1e-6f) {
            rx /= rLen;
            ry /= rLen;
        } else {
            rx = 1f;
            ry = 0f;
        }
        float ux = ry * fz;
        float uy = -rx * fz;
        float uz = rx * fy - ry * fx;

        float kindAlpha = activeDef != null && activeDef.initialColor[3] > 0f
            ? activeDef.initialColor[3] : KIND_ALPHA[currentKind];
        int out = 0;
        for (int s = 0; s < MAX_PARTICLES; s++) {
            if (age[s] >= life[s] || hidden[s]) {
                continue;
            }
            float growT = activeDef != null ? activeDef.growTime : life[s] * 0.12f;
            float fadeT = activeDef != null ? activeDef.fadeTime : life[s] * 0.3f;
            float grown = ParticleBursts.growFadeSize(size[s], age[s], life[s], growT, fadeT);
            float half = grown * 0.5f;
            float alpha = precipAlpha * kindAlpha
                    * Math.min(1f, grown / Math.max(1e-6f, size[s]));
            float cx = px[s];
            float cy = py[s];
            float cz = pz[s];
            putVert(out++, cx - rx * half - ux * half, cy - ry * half - uy * half,
                    cz - uz * half, alpha);
            putVert(out++, cx + rx * half - ux * half, cy + ry * half - uy * half,
                    cz - uz * half, alpha);
            putVert(out++, cx + rx * half + ux * half, cy + ry * half + uy * half,
                    cz + uz * half, alpha);
            putVert(out++, cx - rx * half + ux * half, cy - ry * half + uy * half,
                    cz + uz * half, alpha);
        }
        // Degenerate remainder at the camera (zero area, keeps bounds local).
        for (int s = liveCount; s < MAX_PARTICLES; s++) {
            for (int v = 0; v < 4; v++) {
                putVert(out++, camX, camY, camZ, 0f);
            }
        }
        ensureMesh();
        if (mesh == null) {
            return;
        }
        mesh.updateVertices(verts);
        if (node != null) {
            node.boundAround(camX, camY, camZ, 900f);
            node.visible = liveCount > 0;
            node.moved = true;
        }
    }

    private void putVert(int vertex, float x, float y, float z, float alpha) {
        int o = vertex * MeshGpu.STRIDE_FLOATS;
        verts[o] = x;
        verts[o + 1] = y;
        verts[o + 2] = z;
        verts[o + 5] = 1f;
        int c = o + MeshGpu.COLOR_OFFSET;
        verts[c] = tintR;
        verts[c + 1] = tintG;
        verts[c + 2] = tintB;
        verts[c + 3] = alpha;
    }

    private void ensureMesh() {
        if (mesh != null || node == null) {
            return;
        }
        short[] idx = new short[MAX_PARTICLES * 6];
        for (int s = 0; s < MAX_PARTICLES; s++) {
            int b = s * 4;
            int o = s * 6;
            idx[o] = (short) b;
            idx[o + 1] = (short) (b + 1);
            idx[o + 2] = (short) (b + 2);
            idx[o + 3] = (short) b;
            idx[o + 4] = (short) (b + 2);
            idx[o + 5] = (short) (b + 3);
        }
        mesh = new MeshGpu(new float[MAX_PARTICLES * 4 * MeshGpu.STRIDE_FLOATS], idx, true);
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
        mesh.blendDst = GL20.GL_ONE_MINUS_SRC_ALPHA;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.noSorter = true;
        node.meshes.clear();
        node.meshes.add(new MeshInstance(mesh));
    }

    public void dispose() {
        if (mesh != null) {
            mesh.dispose();
            mesh = null;
        }
        if (node != null) {
            node.removeFromParent();
            node = null;
        }
    }
}
