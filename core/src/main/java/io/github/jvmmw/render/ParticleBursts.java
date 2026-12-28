package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.nif.NiGravity;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Pooled spell-hit particle bursts (batch-next28 slice 1).
 *
 * <p>Upstream spell hits spawn NIF instances whose
 * NiParticleSystemController modifiers drive emission
 * (spellcasting.cpp:559-592 @ f4bec41). The parser now retains
 * those emitters, so a burst can be spawned from retained
 * emitter data ({@link #spawnFromEmitter}, or {@link #bindEmitter}
 * for the existing {@link #spawnBurst} call sites): counts,
 * lifetime, speed, size, cone angles, emitter-box jitter and
 * GrowFade/gravity modifiers are derived from the definition
 * exactly as upstream builds its shooter/counter/placer in
 * nifloader.cpp:1296-1335 @ f4bec41 (ParticleShooter math in
 * particle.cpp:203-217 @ f4bec41), with no emitter data bound
 * the provisional Java constants below remain the fallback,
 * unchanged. Retained NiParticleBomb modifiers on the bound
 * definition play as timed force windows in {@link #step}
 * (particle.cpp:384-425 @ f4bec41; window from
 * nifloader.cpp:1198-1200 @ f4bec41, epoch = burst spawn);
 * definitions without bombs step exactly as before. Planar/
 * spherical collider specs bounce the same way (mapped into
 * pool space per slot at spawn; bounce-only, upstream
 * nifloader.cpp:1219-1235 and particle.cpp:646-739 @ f4bec41;
 * spawn/die-on-collision are never played upstream), and
 * slots without colliders step byte-identically. Burst
 * life/size/speed kinds were provisional
 * because upstream values lived in uninspected VFX NIF assets;
 * they are never MGEF-derived. Rotation is omitted: upstream
 * leaves NiParticleRotation unused (nifloader.cpp:1212-1215
 * @ f4bec41). The pool core is GL-free; meshes and scene nodes
 * are created lazily on attach/spawn in a GL context, so
 * headless tests drive spawn/step without GL.
 *
 * <p>Definitions are {@link NifParticleRules.Definition} (the
 * one shared emitter definition; {@link NifParticleRules#bind}
 * resolves chain/gravity/materials from a parsed hit NIF).
 * Initial-state particles from controller ParticleInfo lists
 * (nifloader.cpp:1238-1294 @ f4bec41) are
 * {@link NifParticlePlayer}'s remainder (ambient scene
 * emitters), not this pool's.
 *
 * <p>Draw: upstream NIF particle systems never override the
 * osgParticle default billboard alignment (handleParticleSystem
 * in nifloader.cpp:1366-1466 @ f4bec41 sets no alignment, unlike
 * the rain/ripple FIXED systems at sky.cpp:384 and
 * ripplesimulation.cpp:113 @ f4bec41), size from the template
 * range at nifloader.cpp:1401-1402 @ f4bec41, textured via the
 * drawable properties at nifloader.cpp:1438-1440 @ f4bec41. So a
 * spawn whose definition resolved a texture at bind (external
 * {@link NifParticleRules.Definition#texturePath}, else decoded
 * embedded pixel data) draws a
 * unit quad with full UVs, tint in the vertex colour (the
 * emission shader multiplies texture by it), oriented per frame
 * to the camera basis from {@link #setCameraForward}; no
 * texture (or none resolved) keeps the tinted octahedron,
 * byte-identical to before.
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




    // Provisional constants packaged as a definition, so the
    // unbound fallback spawns through the same code path with
    // numerically identical parameters.
    private static final NifParticleRules.Definition PROVISIONAL = provisional();

    private static NifParticleRules.Definition provisional() {
        NifParticleRules.Definition def = NifParticleRules.point(
            autoRate(PARTS_PER_BURST, HIT_LIFE, HIT_LIFE_VAR), HIT_LIFE, HIT_LIFE_VAR,
            HIT_SIZE, SPEED_MIN, SPEED_MAX, 1f, 1f, 1f, 1f);
        def.growTime = GROW_TIME;
        def.fadeTime = FADE_TIME;
        def.burstCount = PARTS_PER_BURST;
        return def;
    }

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
    private final NifParticleRules.Definition[] slotEmitters =
        new NifParticleRules.Definition[BURST_SLOTS];
    private int nextSlot;
    private NifParticleRules.Definition boundEmitter;
    private final Random rng = new Random(1234L);
    private final float[] scratchDv = new float[3];
    private final float[] scratchPos = new float[3];
    private final float[] scratchVel = new float[3];
    // Per-slot collider geometry mapped into pool space at spawn
    // (parallel to slotEmitters; a null row = no colliders on
    // that slot, so step pays nothing for it).
    private final float[][][] slotPlanarPos = new float[BURST_SLOTS][][];
    private final float[][][] slotPlanarNormal = new float[BURST_SLOTS][][];
    private final float[][][] slotPlanarX = new float[BURST_SLOTS][][];
    private final float[][][] slotPlanarY = new float[BURST_SLOTS][][];
    private final float[][][] slotSphericalCenter = new float[BURST_SLOTS][][];

    private SceneNode root;
    private SceneNode[] nodes;
    private MeshGpu[] elementMeshes;
    private final Map<Integer, MeshGpu> tintMeshes = new HashMap<>();
    private final Map<String, MeshGpu> billboardMeshes = new HashMap<>();
    /** Octahedron fallback meshes carrying a flip swap, keyed by flipCacheKey + tint. */
    private final Map<String, MeshGpu> flipOctaMeshes = new HashMap<>();
    private final boolean[] billboard = new boolean[TOTAL];
    private final Matrix4 tmpMat = new Matrix4();
    private final float[] billboardScratch = new float[16];
    // Camera basis (right/up/normal), GL space; valid only when
    // hasBillboardBasis (set via setCameraForward).
    private final float[] camBasis = new float[9];
    private boolean hasBillboardBasis;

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

    /**
     * Spherical billboard basis (right, up, normal) for a camera
     * looking along {@code fwd} with the given up hint, all in the
     * caller's space: normal = -fwd (the quad's +Z faces the
     * camera), right = upHint x normal, up = normal x right,
     * each normalised. A zero forward defaults to (0,0,-1); a
     * forward parallel to the up hint (or a zero hint) falls back
     * to the X axis (Y when the normal is near X), so the basis
     * stays orthonormal. {@code out} receives 9 floats:
     * right(3), up(3), normal(3).
     */
    public static void billboardBasis(float fwdX, float fwdY, float fwdZ,
                                      float upX, float upY, float upZ, float[] out) {
        float fl = (float) Math.sqrt(fwdX * fwdX + fwdY * fwdY + fwdZ * fwdZ);
        float nx;
        float ny;
        float nz;
        if (fl > 1e-6f) {
            nx = -fwdX / fl;
            ny = -fwdY / fl;
            nz = -fwdZ / fl;
        } else {
            nx = 0f;
            ny = 0f;
            nz = 1f;
        }
        float rx = upY * nz - upZ * ny;
        float ry = upZ * nx - upX * nz;
        float rz = upX * ny - upY * nx;
        float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rl > 1e-6f) {
            rx /= rl;
            ry /= rl;
            rz /= rl;
        } else {
            float ax = 1f;
            float ay = 0f;
            float az = 0f;
            if (Math.abs(nx) > 0.9f) {
                ax = 0f;
                ay = 1f;
            }
            rx = ay * nz - az * ny;
            ry = az * nx - ax * nz;
            rz = ax * ny - ay * nx;
            rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (rl > 1e-6f) {
                rx /= rl;
                ry /= rl;
                rz /= rl;
            } else {
                rx = 1f;
                ry = 0f;
                rz = 0f;
            }
        }
        out[0] = rx;
        out[1] = ry;
        out[2] = rz;
        out[3] = ny * rz - nz * ry;
        out[4] = nz * rx - nx * rz;
        out[5] = nx * ry - ny * rx;
        out[6] = nx;
        out[7] = ny;
        out[8] = nz;
    }

    /** Column-major 4x4 (LibGDX val layout) from a billboard basis: columns right/up/normal scaled by {@code size}, translation (x,y,z). */
    public static void billboardMatrix(float[] basis9, float size,
                                       float x, float y, float z, float[] out) {
        java.util.Arrays.fill(out, 0f);
        out[0] = basis9[0] * size;
        out[1] = basis9[1] * size;
        out[2] = basis9[2] * size;
        out[4] = basis9[3] * size;
        out[5] = basis9[4] * size;
        out[6] = basis9[5] * size;
        out[8] = basis9[6] * size;
        out[9] = basis9[7] * size;
        out[10] = basis9[8] * size;
        out[12] = x;
        out[13] = y;
        out[14] = z;
        out[15] = 1f;
    }

    /**
     * Sets the camera forward/up (GL space, the space particle
     * positions live in) that billboard particles face in
     * {@link #step}; call once per frame before stepping. Without
     * it, textured bursts keep the quad's axis-aligned pose.
     */
    public void setCameraForward(float fwdX, float fwdY, float fwdZ,
                                 float upX, float upY, float upZ) {
        billboardBasis(fwdX, fwdY, fwdZ, upX, upY, upZ, camBasis);
        hasBillboardBasis = true;
    }

    // OpenMW components/nifosg/particle.cpp:314-347 @ f4bec41 (magic
    // 1.6 at :316): force * dt * 1.6 * exp(-decay * dist).
    public static float gravityStep(float force, float decay, float dist, float dt) {
        return (float) (force * dt * 1.6 * Math.exp(-decay * dist));
    }

    // ---- Pool ----

    /** Binds the emitter definition used by {@link #spawnBurst} (null: provisional constants). */
    public void bindEmitter(NifParticleRules.Definition definition) {
        boundEmitter = definition;
    }

    /** The definition bound for {@link #spawnBurst}, or null when unbound. */
    public NifParticleRules.Definition boundEmitter() {
        return boundEmitter;
    }

    /**
     * Emits one burst at a GL point. Tint {@code 0,0,0} falls back
     * to the element table (ProjectilePool colours). Reuses the
     * oldest slot round-robin, mirroring spawnFlash slot reuse.
     * Uses the {@link #bindEmitter bound} definition when one is
     * bound, otherwise the provisional constants, unchanged.
     */
    public void spawnBurst(float px0, float py0, float pz0, int element,
                           float tintR, float tintG, float tintB, float size) {
        spawnFromEmitter(boundEmitter != null ? boundEmitter : PROVISIONAL,
            px0, py0, pz0, null, element, tintR, tintG, tintB, size);
    }

    /**
     * Emits one burst from retained emitter data at a GL world
     * origin with the emitter node's world orientation
     * ({@code null} = identity). Counts (clamped to the slot),
     * lifetime, speed range, cone angles, emitter-box jitter,
     * size and GrowFade/gravity all come from {@code definition};
     * a null definition falls back to the provisional constants.
     * Tint {@code 0,0,0} falls back to the element table, and a
     * non-positive {@code size} falls back to the definition's
     * initial size (then HIT_SIZE), exactly as spawnBurst did.
     */
    public void spawnFromEmitter(NifParticleRules.Definition definition,
                                 float px0, float py0, float pz0, Quaternion orientation,
                                 int element, float tintR, float tintG, float tintB,
                                 float size) {
        if (!DebugVars.particles) {
            return;
        }
        NifParticleRules.Definition def = definition != null ? definition : PROVISIONAL;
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
        float burstSize = size > 0f ? size
            : def.initialSize > 0f ? def.initialSize : HIT_SIZE;
        int count = def.burstCount > 0
            ? Math.min(def.burstCount, PARTS_PER_BURST) : PARTS_PER_BURST;
        int slot = nextSlot;
        nextSlot = (nextSlot + 1) % BURST_SLOTS;
        slotActive[slot] = true;
        slotAge[slot] = 0f;
        slotEmitters[slot] = def;
        mapSlotColliders(slot, def, px0, py0, pz0, orientation);
        int base = slot * PARTS_PER_BURST;
        float[] dir = new float[3];
        Vector3 offset = new Vector3();
        Vector3 rotated = new Vector3();
        boolean jitter = def.halfExtents[0] != 0f
            || def.halfExtents[1] != 0f || def.halfExtents[2] != 0f;
        for (int i = 0; i < PARTS_PER_BURST; i++) {
            int p = base + i;
            if (i >= count) {
                age[p] = 0f;
                life[p] = 0f;
                continue;
            }
            coneDirection(def.planarAngle, def.declination,
                def.planarAngleVariation, def.declinationVariation,
                rng.nextFloat(), rng.nextFloat(), dir);
            float speed = shooterSpeed(def.speedMin, def.speedMax, rng.nextFloat());
            float ox = px0;
            float oy = py0;
            float oz = pz0;
            if (jitter) {
                // BoxPlacer extents +/-dim/2 (nifloader.cpp:1330-1334
                // @ f4bec41), rotated by the emitter orientation.
                offset.set((rng.nextFloat() * 2f - 1f) * def.halfExtents[0],
                    (rng.nextFloat() * 2f - 1f) * def.halfExtents[1],
                    (rng.nextFloat() * 2f - 1f) * def.halfExtents[2]);
                if (orientation != null) {
                    offset.mul(orientation);
                }
                ox += offset.x;
                oy += offset.y;
                oz += offset.z;
            }
            if (orientation != null) {
                rotated.set(dir[0], dir[1], dir[2]).mul(orientation);
                dir[0] = rotated.x;
                dir[1] = rotated.y;
                dir[2] = rotated.z;
            }
            px[p] = ox;
            py[p] = oy;
            pz[p] = oz;
            vx[p] = dir[0] * speed;
            vy[p] = dir[1] * speed;
            vz[p] = dir[2] * speed;
            age[p] = 0f;
            life[p] = burstLifetime(def.lifetime, def.lifetimeVariation, rng.nextFloat());
            baseSize[p] = burstSize;
            if (nodes != null) {
                assignMesh(p, def, kind, r, g, b);
            }
        }
    }

    /** {@link #spawnFromEmitter} with identity orientation. */
    public void spawnFromEmitter(NifParticleRules.Definition definition,
                                 float px0, float py0, float pz0,
                                 int element, float tintR, float tintG, float tintB,
                                 float size) {
        spawnFromEmitter(definition, px0, py0, pz0, null, element, tintR, tintG, tintB, size);
    }

    private void mapSlotColliders(int slot, NifParticleRules.Definition def,
                                  float ox, float oy, float oz, Quaternion orientation) {
        Vector3 v = new Vector3();
        int np = def.planarColliders.size();
        if (np == 0) {
            slotPlanarPos[slot] = null;
            slotPlanarNormal[slot] = null;
            slotPlanarX[slot] = null;
            slotPlanarY[slot] = null;
        } else {
            slotPlanarPos[slot] = new float[np][3];
            slotPlanarNormal[slot] = new float[np][3];
            slotPlanarX[slot] = new float[np][3];
            slotPlanarY[slot] = new float[np][3];
            for (int i = 0; i < np; i++) {
                NifParticleRules.PlanarColliderSpec spec = def.planarColliders.get(i);
                rotateInto(spec.position, v, orientation);
                slotPlanarPos[slot][i][0] = ox + v.x;
                slotPlanarPos[slot][i][1] = oy + v.y;
                slotPlanarPos[slot][i][2] = oz + v.z;
                rotateInto(spec.planeNormal, v, orientation);
                slotPlanarNormal[slot][i][0] = v.x;
                slotPlanarNormal[slot][i][1] = v.y;
                slotPlanarNormal[slot][i][2] = v.z;
                rotateInto(spec.xVector, v, orientation);
                slotPlanarX[slot][i][0] = v.x;
                slotPlanarX[slot][i][1] = v.y;
                slotPlanarX[slot][i][2] = v.z;
                rotateInto(spec.yVector, v, orientation);
                slotPlanarY[slot][i][0] = v.x;
                slotPlanarY[slot][i][1] = v.y;
                slotPlanarY[slot][i][2] = v.z;
            }
        }
        int ns = def.sphericalColliders.size();
        if (ns == 0) {
            slotSphericalCenter[slot] = null;
        } else {
            slotSphericalCenter[slot] = new float[ns][3];
            for (int i = 0; i < ns; i++) {
                NifParticleRules.SphericalColliderSpec spec = def.sphericalColliders.get(i);
                rotateInto(spec.center, v, orientation);
                slotSphericalCenter[slot][i][0] = ox + v.x;
                slotSphericalCenter[slot][i][1] = oy + v.y;
                slotSphericalCenter[slot][i][2] = oz + v.z;
            }
        }
    }

    private static void rotateInto(float[] in, Vector3 out, Quaternion orientation) {
        out.set(in[0], in[1], in[2]);
        if (orientation != null) {
            out.mul(orientation);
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
            NifParticleRules.Definition def = slotEmitters[slot];
            NifParticleRules.GravitySpec grav = def != null && !def.gravities.isEmpty()
                ? def.gravities.get(0) : null;
            boolean hasGravity = grav != null;
            // Wind gravity points along the normalized modifier
            // direction (particle.cpp:310-311 @ f4bec41).
            float gdx = 0f;
            float gdy = 0f;
            float gdz = 0f;
            if (hasGravity && grav.type == NiGravity.FORCE_WIND) {
                float len = (float) Math.sqrt(
                    grav.direction[0] * grav.direction[0]
                        + grav.direction[1] * grav.direction[1]
                        + grav.direction[2] * grav.direction[2]);
                if (len > 1e-6f) {
                    gdx = grav.direction[0] / len;
                    gdy = grav.direction[1] / len;
                    gdz = grav.direction[2] / len;
                }
            }
            boolean anyLive = false;
            for (int i = 0; i < PARTS_PER_BURST; i++) {
                int p = base + i;
                age[p] += dt;
                if (age[p] < life[p]) {
                    anyLive = true;
                    if (hasGravity) {
                        // GravityAffector (particle.cpp:314-347
                        // @ f4bec41): wind decays with distance
                        // to the gravity plane, point gravity
                        // pulls toward its position.
                        if (grav.type == NiGravity.FORCE_POINT) {
                            float ux = grav.position[0] - px[p];
                            float uy = grav.position[1] - py[p];
                            float uz = grav.position[2] - pz[p];
                            float dist = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
                            if (dist > 1e-6f) {
                                float dvp = gravityStep(grav.force,
                                    grav.decay, dist, dt);
                                vx[p] += ux / dist * dvp;
                                vy[p] += uy / dist * dvp;
                                vz[p] += uz / dist * dvp;
                            }
                        } else {
                            float planeDist = Math.abs(
                                (px[p] - grav.position[0]) * gdx
                                    + (py[p] - grav.position[1]) * gdy
                                    + (pz[p] - grav.position[2]) * gdz);
                            float dvw = gravityStep(grav.force,
                                grav.decay, planeDist, dt);
                            vx[p] += gdx * dvw;
                            vy[p] += gdy * dvw;
                            vz[p] += gdz * dvw;
                        }
                    } else {
                        vy[p] -= dv;
                    }
                    if (def != null && !def.bombs.isEmpty()) {
                        // ParticleBomb windows (nifloader.cpp:1198-1200
                        // @ f4bec41): force applies only while the
                        // burst age is inside [startTime,
                        // startTime+duration). Spec position/direction
                        // share the gravity specs' pool space above.
                        for (NifParticleRules.BombSpec bomb : def.bombs) {
                            if (slotAge[slot] >= bomb.startTime
                                    && slotAge[slot] < bomb.startTime + bomb.duration) {
                                NifParticleRules.bombDeltaVel(bomb.decayType,
                                    bomb.symmetryType, bomb.range, bomb.strength,
                                    bomb.position[0], bomb.position[1], bomb.position[2],
                                    bomb.direction[0], bomb.direction[1], bomb.direction[2],
                                    px[p], py[p], pz[p], dt, scratchDv);
                                vx[p] += scratchDv[0];
                                vy[p] += scratchDv[1];
                                vz[p] += scratchDv[2];
                            }
                        }
                    }
                    float prevX = px[p];
                    float prevY = py[p];
                    float prevZ = pz[p];
                    px[p] += vx[p] * dt;
                    py[p] += vy[p] * dt;
                    pz[p] += vz[p] * dt;
                    if (slotPlanarPos[slot] != null || slotSphericalCenter[slot] != null) {
                        // Collider bounce (particle.cpp:646-739 @
                        // f4bec41): reflect * bounceFactor, push
                        // back to the contact point/surface.
                        scratchPos[0] = px[p];
                        scratchPos[1] = py[p];
                        scratchPos[2] = pz[p];
                        scratchVel[0] = vx[p];
                        scratchVel[1] = vy[p];
                        scratchVel[2] = vz[p];
                        boolean hit = false;
                        if (slotPlanarPos[slot] != null) {
                            for (int c = 0; c < def.planarColliders.size(); c++) {
                                NifParticleRules.PlanarColliderSpec spec = def.planarColliders.get(c);
                                hit |= NifParticleRules.applyPlanarCollider(spec.bounceFactor,
                                    slotPlanarNormal[slot][c][0], slotPlanarNormal[slot][c][1], slotPlanarNormal[slot][c][2],
                                    slotPlanarPos[slot][c][0], slotPlanarPos[slot][c][1], slotPlanarPos[slot][c][2],
                                    slotPlanarX[slot][c][0], slotPlanarX[slot][c][1], slotPlanarX[slot][c][2],
                                    slotPlanarY[slot][c][0], slotPlanarY[slot][c][1], slotPlanarY[slot][c][2],
                                    spec.extents[0], spec.extents[1],
                                    prevX, prevY, prevZ, scratchPos, scratchVel);
                            }
                        }
                        if (slotSphericalCenter[slot] != null) {
                            for (int c = 0; c < def.sphericalColliders.size(); c++) {
                                NifParticleRules.SphericalColliderSpec spec = def.sphericalColliders.get(c);
                                hit |= NifParticleRules.applySphericalCollider(spec.bounceFactor,
                                    slotSphericalCenter[slot][c][0], slotSphericalCenter[slot][c][1], slotSphericalCenter[slot][c][2],
                                    spec.radius, prevX, prevY, prevZ, dt, scratchPos, scratchVel);
                            }
                        }
                        if (hit) {
                            px[p] = scratchPos[0];
                            py[p] = scratchPos[1];
                            pz[p] = scratchPos[2];
                            vx[p] = scratchVel[0];
                            vy[p] = scratchVel[1];
                            vz[p] = scratchVel[2];
                        }
                    }
                }
                updateNode(p);
            }
            if (!anyLive) {
                slotActive[slot] = false;
            }
        }
    }

    /** Pool-space velocity of particle {@code p} (slot * PARTS_PER_BURST + index). */
    public void velocity(int p, float[] out) {
        out[0] = vx[p];
        out[1] = vy[p];
        out[2] = vz[p];
    }

    /** Pool-space position of particle {@code p} (slot * PARTS_PER_BURST + index). */
    public void position(int p, float[] out) {
        out[0] = px[p];
        out[1] = py[p];
        out[2] = pz[p];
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
            slotEmitters[s] = null;
            slotPlanarPos[s] = null;
            slotPlanarNormal[s] = null;
            slotPlanarX[s] = null;
            slotPlanarY[s] = null;
            slotSphericalCenter[s] = null;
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

    private void assignMesh(int p, NifParticleRules.Definition def, int kind,
                            float r, float g, float b) {
        SceneNode node = nodes[p];
        String texPath = def != null && def.texturePath != null ? def.texturePath : "";
        int tex = !texPath.isEmpty() ? GpuCache.texture(texPath) : 0;
        String texKey = texPath;
        if (tex == 0 && def != null) {
            // Embedded fallback before the procedural mesh (external
            // wins above, per NifSceneBuilder.resolveSource / upstream
            // handleSourceTexture, nifloader.cpp:567-575 @ f4bec41).
            tex = NifParticleRules.embeddedTextureId(def);
            if (tex != 0) {
                texKey = NifParticleRules.embeddedCacheKey(def);
            }
        }
        MeshGpu mesh;
        if (tex != 0) {
            mesh = billboardMeshFor(texKey, tex, def.alphaBlend, r, g, b, def);
            billboard[p] = true;
        } else if (def != null && def.flip != null) {
            // Flip-only texturing (nifloader.cpp:2080 @ f4bec41): no
            // base texture resolved, but the retained flip sources
            // still swap the diffuse on this fallback mesh.
            mesh = flipOctaMeshFor(def, r, g, b);
            billboard[p] = false;
        } else {
            mesh = meshFor(kind, r, g, b);
            billboard[p] = false;
        }
        node.meshes.clear();
        node.meshes.add(new MeshInstance(mesh));
    }

    private MeshGpu billboardMeshFor(String texKey, int tex, boolean alphaBlend,
                                     float r, float g, float b,
                                     NifParticleRules.Definition def) {
        int tintKey = ((Math.round(r * 32f) & 63) << 12) | ((Math.round(g * 32f) & 63) << 6)
            | (Math.round(b * 32f) & 63);
        // "" when the definition carries no flip: pre-flip keys and
        // meshes are unchanged; flip-carrying defs never share a
        // cached mesh with a differently-flipping one.
        String key = texKey + '\n' + tintKey + '\n' + (alphaBlend ? 1 : 0)
            + '\n' + NifParticleRules.flipCacheKey(def);
        MeshGpu mesh = billboardMeshes.get(key);
        if (mesh == null) {
            mesh = billboardMesh(r, g, b, tex, alphaBlend);
            NifParticleRules.attachFlip(mesh, def);
            billboardMeshes.put(key, mesh);
        }
        return mesh;
    }

    /** Flip-carrying octahedron fallback (see assignMesh): shared per flip + tint, flip fields set once at build. */
    private MeshGpu flipOctaMeshFor(NifParticleRules.Definition def, float r, float g, float b) {
        int tintKey = ((Math.round(r * 32f) & 63) << 12) | ((Math.round(g * 32f) & 63) << 6)
            | (Math.round(b * 32f) & 63);
        String key = NifParticleRules.flipCacheKey(def) + '\n' + tintKey;
        MeshGpu mesh = flipOctaMeshes.get(key);
        if (mesh == null) {
            mesh = octaMesh(r, g, b);
            NifParticleRules.attachFlip(mesh, def);
            flipOctaMeshes.put(key, mesh);
        }
        return mesh;
    }

    // Unit quad in the XY plane facing +Z with full UVs, in the
    // shipped glow style (additive or normal-alpha blending per
    // the definition's retained alpha hint, as in
    // NifParticlePlayer.octaMesh). The emission shader multiplies
    // the sampled texture by the vertex-colour tint.
    private MeshGpu billboardMesh(float r, float g, float b, int tex, boolean alphaBlend) {
        float[][] pts = {{-0.5f, -0.5f, 0f}, {0.5f, -0.5f, 0f},
            {0.5f, 0.5f, 0f}, {-0.5f, 0.5f, 0f}};
        float[][] uvs = {{0f, 0f}, {1f, 0f}, {1f, 1f}, {0f, 1f}};
        int[][] tris = {{0, 1, 2}, {0, 2, 3}};
        float[] v = new float[pts.length * MeshGpu.STRIDE_FLOATS];
        for (int i = 0; i < pts.length; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            // Layout POSITION_NORMAL_UV_COLOR: pos3, normal3, uv2, color4 (MeshGpu.LAYOUT).
            v[o] = pts[i][0];
            v[o + 1] = pts[i][1];
            v[o + 2] = pts[i][2];
            v[o + 5] = 1f;
            v[o + 6] = uvs[i][0];
            v[o + 7] = uvs[i][1];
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
        mesh.blendDst = alphaBlend ? GL20.GL_ONE_MINUS_SRC_ALPHA : GL20.GL_ONE;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.noSorter = true;
        return mesh;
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
            NifParticleRules.Definition def = slotEmitters[p / PARTS_PER_BURST];
            float grow = def != null ? def.growTime : GROW_TIME;
            float fade = def != null ? def.fadeTime : FADE_TIME;
            float size = growFadeSize(baseSize[p], age[p], life[p], grow, fade);
            if (billboard[p] && hasBillboardBasis) {
                billboardMatrix(camBasis, size, px[p], py[p], pz[p], billboardScratch);
                System.arraycopy(billboardScratch, 0, tmpMat.val, 0, 16);
            } else {
                tmpMat.idt().translate(px[p], py[p], pz[p]).scale(size, size, size);
            }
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
