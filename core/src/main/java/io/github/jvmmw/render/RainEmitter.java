package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;

import java.util.Random;

/**
 * Persistent rain streaks (batch next30 slice 2), modelled on
 * OpenMW's procedural rain (apps/openmw/mwrender/sky.cpp:374-461,
 * 604-621 @ f4bec41) rather than the vanilla 20-drop NIF
 * (sky.cpp:424-427 @ f4bec41). Dedicated storage: the 16 one-shot
 * {@link ParticleBursts} slots are never touched. Drops live in a
 * box around the camera (TES coordinates, under the scene root),
 * fall with the RainShooter velocity, wrap around the camera, and
 * die after the 1 s template life (sky.cpp:409-412 @ f4bec41).
 * One dynamic mesh, one node: node.actor skips the reflection pass.
 */
public final class RainEmitter {
    /** Rain template life (sky.cpp:412 @ f4bec41). */
    public static final float LIFE = 1f;
    /** Per-frame dt cap (skyutil.cpp dt cap via contract @ f4bec41). */
    public static final float DT_CAP = 0.2f;
    /**
     * Pool covers the fastest emission: Thunderstorm
     * 650/5*20 = 2600/s at 1 s life (openmw.cfg Rain blocks @ f4bec41).
     * Snow peaks lower: 750/6*20 = 2500/s (openmw.cfg Snow block).
     */
    public static final int MAX_DROPS = 2600;
    private static final float HALF_WIDTH = 1.1f;
    private static final float HALF_HEIGHT = 8f;

    private final float[] px = new float[MAX_DROPS];
    private final float[] py = new float[MAX_DROPS];
    private final float[] pz = new float[MAX_DROPS];
    private final float[] age = new float[MAX_DROPS];
    private final float[] verts = new float[MAX_DROPS * 4 * MeshGpu.STRIDE_FLOATS];
    private final Random rng;
    private int nextSlot;
    private float emitAcc;
    private float prevCamX;
    private float prevCamY;
    private float prevCamZ;
    private boolean hasPrevCam;
    private int liveCount;
    private PrecipOccluder occluder;
    // Live-retest stamps (column + frame of the last test, visible
    // or occluded) and the round-robin budget; only consulted with
    // an occluder. Hidden drops keep falling and ageing (upstream
    // discards fragments, not particles) and re-emerge on a later
    // visible retest; liveCount counts visible drops only.
    private final long[] retestCell = new long[MAX_DROPS];
    private final int[] retestFrame = new int[MAX_DROPS];
    private final boolean[] hidden = new boolean[MAX_DROPS];
    private final PrecipOccluder.Retester retester = new PrecipOccluder.Retester();
    private int frame;

    private SceneNode node;
    private MeshGpu mesh;

    public RainEmitter() {
        this(new Random());
    }

    public RainEmitter(Random rng) {
        this.rng = rng;
        java.util.Arrays.fill(age, LIFE + 1f);
    }

    /** The rain scene node (created lazily), or null before first attach. */
    public SceneNode node() {
        return node;
    }

    public int liveCount() {
        return liveCount;
    }

    /**
     * Spawn-time occlusion test ({@link PrecipOccluder}); null
     * (the default) never occludes and keeps the exact
     * pre-occlusion spawn/RNG path. With an occluder, live drops
     * are also retested on entering a new column (or periodically
     * in-column) under a per-frame budget, and occluded drops are
     * hidden (not killed): they keep falling and a later visible
     * retest shows the same drop again — the CPU mirror of
     * upstream's per-frame depth discard. Clearing the occluder
     * unhides every drop. Retests draw no RNG, so the visible
     * path matches the null path exactly.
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

    /** Hangs the rain node under the scene root (TES space, identity local). */
    public void attach(SceneNode root) {
        if (root == null) {
            return;
        }
        if (node == null) {
            node = new SceneNode();
            node.name = "rain";
            node.actor = true;
        }
        if (node.parent != root) {
            node.removeFromParent();
            root.addChild(node);
        }
    }

    // OpenMW apps/openmw/mwrender/sky.cpp:608-610 @ f4bec41
    public static float[] rainVelocity(float windSpeed, float gravity, float[] out) {
        float angle = -((float) Math.atan(windSpeed / 50f));
        out[0] = 0f;
        out[1] = gravity * (float) Math.sin(angle);
        out[2] = -gravity / (float) Math.cos(angle);
        return out;
    }

    // OpenMW apps/openmw/mwrender/sky.cpp:429,618 @ f4bec41
    public static float emissionRate(WeatherTable.Row row) {
        return row.maxRaindrops / row.rainEntranceSpeed * 20f;
    }

    // OpenMW apps/openmw/mwrender/sky.cpp:86-89 @ f4bec41 (relative form)
    public static float wrapRelative(float rel, float half, float range) {
        if (rel < -half) {
            return half + (rel - half) % range;
        }
        if (rel > half) {
            return (rel + half) % range - half;
        }
        return rel;
    }

    /**
     * Advances the emitter. Camera and forward are TES coordinates
     * (x, y, z-up). Inactive (interior, underwater, no precip) hides
     * every drop and respawns fresh on return.
     */
    public void step(float dt, float camX, float camY, float camZ,
                     float fwdX, float fwdY, float fwdZ,
                     WeatherTable.Row row, float precipAlpha, float windSpeed, float gravity,
                     boolean active) {
        if (!active || row == null || !row.usingPrecip || precipAlpha <= 0f || dt <= 0f) {
            liveCount = 0;
            hasPrevCam = false;
            if (node != null) {
                node.visible = false;
            }
            return;
        }
        frame++;
        float stepDt = Math.min(dt, DT_CAP);
        float rangeX = row.rainDiameter;
        float rangeY = row.rainDiameter;
        float rangeZ = (row.rainMinHeight + row.rainMaxHeight) / 2f;

        // Box placer around the camera (sky.cpp:417-421 @ f4bec41).
        emitAcc += emissionRate(row) * stepDt;
        int spawn = (int) emitAcc;
        emitAcc -= spawn;
        for (int i = 0; i < spawn; i++) {
            // Draw the position exactly as before, then test it:
            // an occluded spawn consumes no ring slot and the
            // null/visible path keeps today's RNG sequence.
            float sx = camX + (rng.nextFloat() - 0.5f) * rangeX;
            float sy = camY + (rng.nextFloat() - 0.5f) * rangeY;
            float sz = camZ + (rng.nextFloat() - 0.5f) * rangeZ;
            if (occludedSpawn(sx, sy, sz)) {
                continue;
            }
            int s = nextSlot;
            nextSlot = (nextSlot + 1) % MAX_DROPS;
            px[s] = sx;
            py[s] = sy;
            pz[s] = sz;
            age[s] = 0f;
            hidden[s] = false;
            retestCell[s] = PrecipOccluder.cellKey(sx, sy);
            retestFrame[s] = frame;
        }

        // Per-row fall scale: Snow drifts at Weather_Snow_Gravity_Scale
        // (.1, files/openmw.cfg:262 @ f4bec41); rain rows carry 1.
        float scale = row.precipGravityScale > 0f ? row.precipGravityScale : 1f;
        float[] vel = rainVelocity(windSpeed, gravity * scale, new float[3]);
        float dx = hasPrevCam ? camX - prevCamX : 0f;
        float dy = hasPrevCam ? camY - prevCamY : 0f;
        float dz = hasPrevCam ? camZ - prevCamZ : 0f;
        liveCount = 0;
        for (int s = 0; s < MAX_DROPS; s++) {
            if (age[s] > LIFE) {
                continue;
            }
            if (!hidden[s]) {
                liveCount++;
            }
            age[s] += stepDt;
            float x = px[s] + vel[0] * stepDt - dx;
            float y = py[s] + vel[1] * stepDt - dy;
            float z = pz[s] + vel[2] * stepDt - dz;
            x = camX + wrapRelative(x - camX, rangeX / 2f, rangeX);
            y = camY + wrapRelative(y - camY, rangeY / 2f, rangeY);
            z = camZ + wrapRelative(z - camZ, rangeZ / 2f, rangeZ);
            px[s] = x;
            py[s] = y;
            pz[s] = z;
        }
        prevCamX = camX;
        prevCamY = camY;
        prevCamZ = camZ;
        hasPrevCam = true;

        // Live retest (CPU mirror of the per-frame depth discard):
        // drops that drifted/wrapped under a roof are hidden here
        // instead of falling visibly through it, and hidden drops a
        // later retest finds uncovered become visible again. Fail-
        // open throughout via occludedSpawn; skipped entirely with
        // no occluder, which keeps the gate-off path byte-identical.
        if (occluder != null) {
            retester.beginFrame(MAX_DROPS);
            int s;
            while ((s = retester.nextCandidate()) >= 0) {
                if (age[s] > LIFE) {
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

        rebuildMesh(row, precipAlpha, vel, fwdX, fwdY, fwdZ, camX, camY, camZ);
    }

    private void rebuildMesh(WeatherTable.Row row, float precipAlpha, float[] vel,
                             float fwdX, float fwdY, float fwdZ, float camX, float camY, float camZ) {
        if (Gdx.gl == null) {
            return;
        }
        // Cylindrical billboard around the fall axis.
        float vLen = (float) Math.sqrt(vel[0] * vel[0] + vel[1] * vel[1] + vel[2] * vel[2]);
        float ax = 1f;
        float ay = 0f;
        float az = 0f;
        float vx = 0f;
        float vy = 0f;
        float vz = -1f;
        if (vLen > 1e-6f) {
            vx = vel[0] / vLen;
            vy = vel[1] / vLen;
            vz = vel[2] / vLen;
            ax = vy * fwdZ - vz * fwdY;
            ay = vz * fwdX - vx * fwdZ;
            az = vx * fwdY - vy * fwdX;
            float aLen = (float) Math.sqrt(ax * ax + ay * ay + az * az);
            if (aLen > 1e-6f) {
                ax /= aLen;
                ay /= aLen;
                az /= aLen;
            } else {
                ax = 1f;
                ay = 0f;
                az = 0f;
            }
        }
        int out = 0;
        for (int s = 0; s < MAX_DROPS; s++) {
            if (age[s] > LIFE || hidden[s]) {
                continue;
            }
            float cx = px[s];
            float cy = py[s];
            float cz = pz[s];
            putVert(out++, cx - ax * HALF_WIDTH + vx * HALF_HEIGHT, cy - ay * HALF_WIDTH + vy * HALF_HEIGHT,
                    cz - az * HALF_WIDTH + vz * HALF_HEIGHT, 0.12f);
            putVert(out++, cx + ax * HALF_WIDTH + vx * HALF_HEIGHT, cy + ay * HALF_WIDTH + vy * HALF_HEIGHT,
                    cz + az * HALF_WIDTH + vz * HALF_HEIGHT, 0.12f);
            putVert(out++, cx + ax * HALF_WIDTH - vx * HALF_HEIGHT, cy + ay * HALF_WIDTH - vy * HALF_HEIGHT,
                    cz + az * HALF_WIDTH - vz * HALF_HEIGHT, 0.85f);
            putVert(out++, cx - ax * HALF_WIDTH - vx * HALF_HEIGHT, cy - ay * HALF_WIDTH - vy * HALF_HEIGHT,
                    cz - az * HALF_WIDTH - vz * HALF_HEIGHT, 0.85f);
        }
        // Degenerate remainder at the camera (zero area, keeps bounds local).
        for (int s = liveCount; s < MAX_DROPS; s++) {
            for (int v = 0; v < 4; v++) {
                putVert(out++, camX, camY, camZ, 0f);
            }
        }
        ensureMesh();
        mesh.matAlpha = precipAlpha * 0.6f;
        mesh.updateVertices(verts);
        if (node != null) {
            float radius = Math.max(row.rainDiameter, (row.rainMinHeight + row.rainMaxHeight) / 2f) * 0.75f + 50f;
            node.boundAround(camX, camY, camZ, radius);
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
        verts[o + 8] = 0.72f;
        verts[o + 9] = 0.80f;
        verts[o + 10] = 0.90f;
        verts[o + 11] = alpha;
    }

    private void ensureMesh() {
        if (mesh != null || node == null) {
            return;
        }
        short[] idx = new short[MAX_DROPS * 6];
        for (int s = 0; s < MAX_DROPS; s++) {
            int b = s * 4;
            int o = s * 6;
            idx[o] = (short) b;
            idx[o + 1] = (short) (b + 1);
            idx[o + 2] = (short) (b + 2);
            idx[o + 3] = (short) b;
            idx[o + 4] = (short) (b + 2);
            idx[o + 5] = (short) (b + 3);
        }
        mesh = new MeshGpu(new float[MAX_DROPS * 4 * MeshGpu.STRIDE_FLOATS], idx, true);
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
