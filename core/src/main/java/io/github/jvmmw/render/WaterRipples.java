/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleSupplier;

/**
 * Water ripple impulses and emitters, in OpenMW world axes (x, y plane,
 * z up); the parent converts to GL when it uploads.
 *
 * <p>Two paths share {@link #emitRipple(float, float, float)}: the GPU
 * wave simulation (ripples.cpp), fed per simulation tick through
 * {@link Sink} and read back by the parent via
 * {@link #packShaderImpulses(float[], int)} for the water shader, and the
 * legacy particle sprites (ripplesimulation.cpp), pooled headlessly with
 * the same size/alpha/lifetime template. Both are pure logic here: no GL.
 * The parent calls {@link #updateState(double, float, float)} and
 * {@link #update(float)} per frame and reads the uniform/particle arrays.
 */
public final class WaterRipples {

    // OpenMW apps/openmw/mwrender/ripples.hpp:49-51 @ f4bec41
    public static final int RTT_SIZE = 1024;
    public static final float WORLD_SCALE_FACTOR = 2.5f;
    public static final int MAX_POSITIONS = 100;

    /**
     * Fragment-shader impulse cap (the {@code u_actorRipples} array size in
     * {@code ForwardRenderer.WATER_FRAG}; keep the two in step). Upstream
     * feeds up to {@link #MAX_POSITIONS} impulses into its RTT wave sim
     * (ripples.hpp:49-51 @ f4bec41); the shader loop reads at most this
     * many of the last tick's impulses, first ones first.
     */
    public static final int SHADER_IMPULSE_CAP = 32;

    /**
     * Rain ripple detail default and maximum (settings-default.cfg:676-678
     * {@code rain ripple detail = 1} @ f4bec41; sanitizer clamp 0..2,
     * components/settings/categories/water.hpp:25 @ f4bec41). Upstream
     * injects the value as the compile-time {@code @rainRippleDetail}
     * define (mwrender/water.cpp:683-684 @ f4bec41); here it is a runtime
     * uniform ({@code u_rainRippleDetail} in ForwardRenderer.WATER_FRAG)
     * so the gate can change live, and this clamp is the sanitizer.
     * Placement: like {@link #packShaderImpulses}, this is shader-input
     * contract kept in step with the GLSL by the parent, so it lives here.
     */
    public static final int RAIN_RIPPLE_DETAIL_DEFAULT = 1;
    public static final int RAIN_RIPPLE_DETAIL_MAX = 2;

    /** Sanitizer clamp 0..2 (water.hpp:25 @ f4bec41). */
    public static int clampRainRippleDetail(int detail) {
        return Math.max(0, Math.min(detail, RAIN_RIPPLE_DETAIL_MAX));
    }

    /**
     * Dense layers on: clamped detail {@code == 2}, mirroring
     * {@code #if @rainRippleDetail == 2} (rain_ripples.glsl:116 @ f4bec41).
     */
    public static boolean rainRippleDense(int detail) {
        return clampRainRippleDetail(detail) == RAIN_RIPPLE_DETAIL_MAX;
    }

    /**
     * {@code rainCombined} layer count (rain_ripples.glsl:111-122 @ f4bec41):
     * the base two layers (plain {@code rain(uv, time)} plus the
     * {@code complex_mult(uv, (0.4, 0.7)) + (1.2, 3.0)} layer) at every
     * detail, plus the three dense layers at detail 2
     * ({@code uv * 0.75 + (3.7, 18.9)}, {@code uv * 0.9 + (5.7, 30.1)},
     * {@code uv * 1.0 + (10.5, 5.7)}). DIFFERS: detail 0 here still uses
     * the detail-1 normal-mapped layers — upstream detail 0 is ring-only
     * (rain_ripples.glsl:72-81,102-104 @ f4bec41), which this port never
     * implemented; only the detail-2 addition is mirrored.
     */
    public static int rainLayerCount(int detail) {
        return rainRippleDense(detail) ? 5 : 2;
    }

    /**
     * Simple-water fallback alpha. Upstream {@code [Water] shader = false}
     * (settings-default.cfg:665 @ f4bec41; water.hpp:21 @ f4bec41) draws
     * the plane with an unlit transparent material at Fallback
     * {@code Water_World_Alpha} (files/openmw.cfg:37, 0.75 @ f4bec41;
     * waterutil.cpp:74 @ f4bec41). This port's only water is the full
     * {@code WATER_FRAG} shader, so the fallback is a Java-side lever;
     * placement follows {@link #rainLayerCount}: shader-input contract
     * kept in step with the GLSL by the parent.
     */
    public static final float SIMPLE_WATER_ALPHA = 0.75f;

    /**
     * Flat simple-water base colour, mirroring {@code WATER_COLOR} in
     * {@code ForwardRenderer.WATER_FRAG} (upstream water.frag tint).
     */
    public static final float SIMPLE_WATER_R = 0.090195f;
    public static final float SIMPLE_WATER_G = 0.115685f;
    public static final float SIMPLE_WATER_B = 0.12745f;

    /**
     * Fallback gate decision, read live from {@code DebugVars.simpleWater}
     * at {@code drawWater}. Off (default) keeps the full shader path
     * exactly; compile failure there also fails open to it.
     */
    public static boolean useSimpleWater(boolean simpleWater) {
        return simpleWater;
    }

    /**
     * Flat simple-water RGB for one draw: the base colour scaled by the
     * ambient length, mirroring {@code sunFade = length(u_ambientLight)}
     * then {@code WATER_COLOR * sunFade} in the full fragment shader.
     * Writes nothing for a null or short buffer; a non-finite ambient
     * length (corrupt lighting) reads as no light, matching the NaN-out
     * convention of {@link #feetInWater}.
     */
    public static void simpleWaterRgb(float ambientR, float ambientG, float ambientB, float[] out) {
        if (out == null || out.length < 3) {
            return;
        }
        float len = (float) Math.sqrt(ambientR * ambientR + ambientG * ambientG + ambientB * ambientB);
        if (!Float.isFinite(len)) {
            len = 0f;
        }
        out[0] = SIMPLE_WATER_R * len;
        out[1] = SIMPLE_WATER_G * len;
        out[2] = SIMPLE_WATER_B * len;
    }

    // OpenMW apps/openmw/mwrender/ripples.cpp:150-151 @ f4bec41
    public static final double UPDATE_FREQUENCY = 60.0;
    public static final double UPDATE_PERIOD = 1.0 / UPDATE_FREQUENCY;

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:122,121,109 @ f4bec41
    // Fallback defaults from files/openmw.cfg:45-49 (Water_RippleLifetime 3.0,
    // Water_RippleRotSpeed 0.5, Water_MaxNumberRipples 75, frame count 4).
    public static final int DEFAULT_MAX_NUMBER_RIPPLES = 75;
    public static final float DEFAULT_RIPPLE_LIFETIME = 3.0f;
    public static final float DEFAULT_RIPPLE_ROT_SPEED = 0.5f;
    public static final int DEFAULT_RIPPLE_FRAME_COUNT = 4;

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:118-120 @ f4bec41
    public static final float PARTICLE_SIZE_MIN = 15f;
    public static final float PARTICLE_SIZE_MAX = 180f;
    public static final float PARTICLE_COLOR_ALPHA = 0.7f;

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:241 @ f4bec41
    public static final float PARTICLE_RIPPLE_SIZE_IN_UNITS = 12f;
    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:237 @ f4bec41
    public static final float WATER_HEIGHT_EPSILON = 20f;
    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:175,178 @ f4bec41
    public static final float EMITTER_MOVE_DISTANCE = 10f;
    public static final float EMITTER_TIMER_SECONDS = 1.5f;

    /**
     * Shader-input touchpoint (ripples.cpp:175-188 uniforms): receives the
     * transformed impulse positions and player offset once per simulation
     * tick. The default discards; the parent binds the water shader here.
     */
    public interface Sink {
        void upload(int positionCount, float offsetX, float offsetY, float[] positions);

        Sink NOOP = (positionCount, offsetX, offsetY, positions) -> {
        };
    }

    /** World queries the emitter update needs; all default to not-in-water. */
    public interface World {
        default boolean isUnderwater(Object ptr, float x, float y, float z) {
            return false;
        }

        default boolean isSubmerged(Object ptr) {
            return false;
        }

        default boolean isWalkingOnWater(Object ptr) {
            return false;
        }

        default Object playerPtr() {
            return null;
        }

        default Object cellOf(Object ptr) {
            return null;
        }

        default boolean isInCell(Object ptr) {
            return false;
        }

        /** Writes world x/y/z of ptr into out[0..2]; default leaves zeros. */
        default void positionOf(Object ptr, float[] out) {
            out[0] = 0f;
            out[1] = 0f;
            out[2] = 0f;
        }

        World NONE = new World() {
        };
    }

    /** One actor trailing ripples (ripplesimulation.hpp:34-41). Identity is the ptr token. */
    public static final class Emitter {
        public Object ptr;
        public final float[] lastEmitPosition = new float[3];
        public float scale;
        public float force;
        public float timer;

        private Emitter(Object ptr, float scale, float force) {
            this.ptr = ptr;
            this.scale = scale;
            this.force = force;
            this.timer = 0f;
        }
    }

    /** One pooled particle sprite (ripplesimulation.cpp:117-122 template). */
    public static final class Particle {
        public float x;
        public float y;
        public float z;
        public float angle;
        public float size;
        public float age;
        public boolean alive;

        private Particle() {
        }
    }

    private final int maxNumberRipples;
    private final float rippleLifetime;
    private final float rippleRotSpeed;
    private final DoubleSupplier rollProbability;

    private Sink sink = Sink.NOOP;
    private World world = World.NONE;

    // RipplesSurface pending impulses (ripples.hpp:68-69).
    private final float[][] pending = new float[MAX_POSITIONS][3];
    private int positionCount;
    private boolean paused;

    // Tick accumulator (ripples.hpp:85-86).
    private double lastSimulationTime;
    private double remainingWaveTime;

    // Player cell tracking in scaled units (ripples.hpp:73-74).
    private float currentPlayerX;
    private float currentPlayerY;
    private float lastPlayerX;
    private float lastPlayerY;

    // Last computed shader uniforms (ripples.cpp:175-188); read by the parent.
    private final float[] uniformPositions = new float[MAX_POSITIONS * 3];
    private int uniformPositionCount;
    private float uniformOffsetX;
    private float uniformOffsetY;
    private boolean activeThisUpdate;
    private double lastTicks;

    private final List<Emitter> emitters = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private float waterHeight;

    public WaterRipples() {
        this(DEFAULT_MAX_NUMBER_RIPPLES, DEFAULT_RIPPLE_LIFETIME, DEFAULT_RIPPLE_ROT_SPEED, null);
    }

    public WaterRipples(int maxNumberRipples, float rippleLifetime, float rippleRotSpeed,
                        DoubleSupplier rollProbability) {
        this.maxNumberRipples = maxNumberRipples;
        this.rippleLifetime = rippleLifetime;
        this.rippleRotSpeed = rippleRotSpeed;
        if (rollProbability != null) {
            this.rollProbability = rollProbability;
        } else {
            Random rng = new Random();
            // Misc::Rng::rollProbability: uniform [0, 1) (rng.cpp:44-47).
            this.rollProbability = rng::nextDouble;
        }
    }

    /** Wire the shader-input sink; also switches emitRipple to the surface path. */
    public void setSink(Sink sink) {
        this.sink = sink != null ? sink : Sink.NOOP;
    }

    public boolean surfaceMode() {
        return sink != Sink.NOOP;
    }

    public void setWorld(World world) {
        this.world = world != null ? world : World.NONE;
    }

    // OpenMW apps/openmw/mwrender/ripples.hpp:43 @ f4bec41
    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    /**
     * Queue one impulse (x, y, size-in-cell-units). Positions reset every
     * simulation tick; when the buffer is full the ripple is dropped.
     */
    // OpenMW apps/openmw/mwrender/ripples.cpp:288-299 @ f4bec41
    public void emit(float x, float y, float sizeInCellUnits) {
        if (positionCount >= MAX_POSITIONS) {
            return;
        }
        pending[positionCount][0] = x;
        pending[positionCount][1] = y;
        pending[positionCount][2] = sizeInCellUnits;
        positionCount++;
    }

    /** Pending (not yet ticked) impulse count; exposed for tests/debug. */
    public int pendingCount() {
        return positionCount;
    }

    /**
     * Advance the 60 Hz wave tick and, when a tick lands, transform the
     * pending impulses into shader space around the player.
     * Player position is world x/y; simulationTime is the frame stamp time.
     */
    // OpenMW apps/openmw/mwrender/ripples.cpp:143-191 @ f4bec41
    public void updateState(double simulationTime, float playerWorldX, float playerWorldY) {
        activeThisUpdate = false;
        lastTicks = 0;
        if (paused) {
            return;
        }
        double frameDuration = simulationTime - lastSimulationTime;
        lastSimulationTime = simulationTime;

        remainingWaveTime += frameDuration;
        double ticks = Math.floor(remainingWaveTime * UPDATE_FREQUENCY);
        remainingWaveTime -= ticks * UPDATE_PERIOD;
        lastTicks = ticks;

        if (ticks == 0) {
            return;
        }

        currentPlayerX = (float) Math.floor(playerWorldX / WORLD_SCALE_FACTOR);
        currentPlayerY = (float) Math.floor(playerWorldY / WORLD_SCALE_FACTOR);
        float offsetX = currentPlayerX - lastPlayerX;
        float offsetY = currentPlayerY - lastPlayerY;
        lastPlayerX = currentPlayerX;
        lastPlayerY = currentPlayerY;

        uniformPositionCount = positionCount;
        uniformOffsetX = offsetX;
        uniformOffsetY = offsetY;
        float halfExtent = RTT_SIZE * WORLD_SCALE_FACTOR / 2;
        for (int i = 0; i < positionCount; i++) {
            float px = pending[i][0] - currentPlayerX * WORLD_SCALE_FACTOR + halfExtent;
            float py = pending[i][1] - currentPlayerY * WORLD_SCALE_FACTOR + halfExtent;
            float pz = pending[i][2];
            uniformPositions[i * 3] = px / WORLD_SCALE_FACTOR;
            uniformPositions[i * 3 + 1] = py / WORLD_SCALE_FACTOR;
            uniformPositions[i * 3 + 2] = pz / WORLD_SCALE_FACTOR;
        }
        positionCount = 0;
        activeThisUpdate = true;
        sink.upload(uniformPositionCount, uniformOffsetX, uniformOffsetY, uniformPositions);
    }

    /** True when the last updateState landed a simulation tick. */
    public boolean activeThisUpdate() {
        return activeThisUpdate;
    }

    /** Whole ticks accumulated by the last updateState (0 when paused or sub-tick). */
    public double lastTicks() {
        return lastTicks;
    }

    public int uniformPositionCount() {
        return uniformPositionCount;
    }

    public float uniformOffsetX() {
        return uniformOffsetX;
    }

    public float uniformOffsetY() {
        return uniformOffsetY;
    }

    /** Transformed impulse xyz triples of the last tick (length MAX_POSITIONS*3). */
    public float[] uniformPositions() {
        return uniformPositions;
    }

    /**
     * Pack the last tick's impulses for the water fragment shader as world
     * TES triples (x, y, impulse size in world units): the exact inverse
     * of the {@code updateState} transform (ripples.cpp:184-186 @ f4bec41),
     * using the player cell captured at that tick. Between ticks this
     * re-reads the same parked tick, so a per-draw upload is stable.
     *
     * <p>Writes at most {@code min(uniformPositionCount, maxCount,
     * out.length / 3, SHADER_IMPULSE_CAP)} triples (first ones first) and
     * returns how many were written. A null or short buffer, a
     * non-positive cap, or no tick yet fail-open to 0. DIFFERS from
     * upstream: there the triples seed a persistent wave RTT
     * (mwrender/water.cpp:647 @ f4bec41); here only the latest tick's
     * impulses are visible, phased by shader time.
     */
    public int packShaderImpulses(float[] out, int maxCount) {
        if (out == null) {
            return 0;
        }
        int n = Math.min(uniformPositionCount,
                Math.min(maxCount, Math.min(out.length / 3, SHADER_IMPULSE_CAP)));
        if (n <= 0) {
            return 0;
        }
        float halfExtent = RTT_SIZE * WORLD_SCALE_FACTOR / 2;
        float baseX = currentPlayerX * WORLD_SCALE_FACTOR - halfExtent;
        float baseY = currentPlayerY * WORLD_SCALE_FACTOR - halfExtent;
        for (int i = 0; i < n; i++) {
            out[i * 3] = uniformPositions[i * 3] * WORLD_SCALE_FACTOR + baseX;
            out[i * 3 + 1] = uniformPositions[i * 3 + 1] * WORLD_SCALE_FACTOR + baseY;
            out[i * 3 + 2] = uniformPositions[i * 3 + 2] * WORLD_SCALE_FACTOR;
        }
        return n;
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:266-269 @ f4bec41
    public void setWaterHeight(float height) {
        waterHeight = height;
    }

    public float waterHeight() {
        return waterHeight;
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:187-196 @ f4bec41
    public void addEmitter(Object ptr, float scale, float force) {
        emitters.add(new Emitter(ptr, scale, force));
    }

    public void addEmitter(Object ptr) {
        addEmitter(ptr, 1f, 1f);
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:198-208 @ f4bec41
    public boolean removeEmitter(Object ptr) {
        for (int i = 0; i < emitters.size(); i++) {
            if (emitters.get(i).ptr == ptr) {
                emitters.remove(i);
                return true;
            }
        }
        return false;
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:210-220 @ f4bec41
    public boolean updateEmitterPtr(Object oldPtr, Object newPtr) {
        for (Emitter emitter : emitters) {
            if (emitter.ptr == oldPtr) {
                emitter.ptr = newPtr;
                return true;
            }
        }
        return false;
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:222-233 @ f4bec41
    public boolean removeCell(Object cellStore) {
        Object player = world.playerPtr();
        boolean removed = false;
        for (int i = emitters.size() - 1; i >= 0; i--) {
            Object ptr = emitters.get(i).ptr;
            if (world.isInCell(ptr) && world.cellOf(ptr) == cellStore && ptr != player) {
                emitters.remove(i);
                removed = true;
            }
        }
        return removed;
    }

    public List<Emitter> emitters() {
        return emitters;
    }

    public int emitterCount() {
        return emitters.size();
    }

    /**
     * Per-frame emitter step, then particle aging. dt is seconds since the
     * last frame. In surface mode impulses are emitted continuously; in
     * particle mode only on timer expiry or after moving past 10 units.
     */
    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:145-185 @ f4bec41
    public void update(float dt) {
        float[] current = new float[3];
        for (Emitter emitter : emitters) {
            emitter.timer -= dt;
            Object ptr = emitter.ptr;
            if (ptr == world.playerPtr()) {
                Object fetched = world.playerPtr();
                if (fetched != null) {
                    ptr = fetched;
                    emitter.ptr = fetched;
                }
            }
            world.positionOf(ptr, current);
            float cx = current[0];
            float cy = current[1];
            float cz = current[2];

            boolean shouldEmit = (world.isUnderwater(ptr, cx, cy, cz) && !world.isSubmerged(ptr))
                || world.isWalkingOnWater(ptr);

            if (!shouldEmit) {
                emitter.timer = 0f;
            } else if (surfaceMode()) {
                emitRipple(cx, cy, waterHeight);
            } else if (emitter.timer <= 0f || distance(cx, cy, cz, emitter.lastEmitPosition) > EMITTER_MOVE_DISTANCE) {
                emitter.lastEmitPosition[0] = cx;
                emitter.lastEmitPosition[1] = cy;
                emitter.lastEmitPosition[2] = cz;
                emitter.timer = EMITTER_TIMER_SECONDS;
                emitRipple(cx, cy, waterHeight);
            }
        }
        ageParticles(dt);
    }

    private static float distance(float x, float y, float z, float[] other) {
        float dx = x - other[0];
        float dy = y - other[1];
        float dz = z - other[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Emit one ripple at a world position. Only positions within 20 units
     * of the water height count. Surface mode queues a 12-unit impulse;
     * particle mode spawns/recycles a sprite, capped by maxNumberRipples.
     */
    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:235-264 @ f4bec41
    public void emitRipple(float x, float y, float z) {
        if (Math.abs(z - waterHeight) < WATER_HEIGHT_EPSILON) {
            if (surfaceMode()) {
                emit(x, y, PARTICLE_RIPPLE_SIZE_IN_UNITS);
            } else {
                if (maxNumberRipples <= 0) {
                    return;
                }
                int alive = aliveCount();
                Particle particle;
                if (alive > maxNumberRipples) {
                    int oldest = findOldestParticleAlive(particles);
                    if (oldest != -1) {
                        particle = particles.get(oldest);
                    } else {
                        particle = obtainParticle();
                    }
                } else {
                    particle = obtainParticle();
                }
                particle.x = x;
                particle.y = y;
                particle.z = 0f;
                particle.angle = (float) (rollProbability.getAsDouble() * Math.PI * 2 - Math.PI);
                particle.size = PARTICLE_SIZE_MIN
                    + (float) rollProbability.getAsDouble() * (PARTICLE_SIZE_MAX - PARTICLE_SIZE_MIN);
                particle.age = 0f;
                particle.alive = true;
            }
        }
    }

    /**
     * Actor-in-water gate for direct impulse feeds: feet strictly
     * below the water plane. Upstream decides the same question with
     * world queries — {@code isUnderwater(cell, pos) && !isSubmerged}
     * or walking on water (ripplesimulation.cpp:161-162 @ f4bec41) —
     * which this pure class does not have, so the renderer supplies
     * the feet height and this gate stands in for the two queries
     * (DIFFERS: fully submerged actors and water-walkers are not
     * distinguished; the {@link #emitRipple} 20-unit epsilon still
     * applies on top). NaN feet height reads as out of the water.
     */
    public static boolean feetInWater(float feetZ, float waterHeight) {
        return feetZ < waterHeight;
    }

    private Particle obtainParticle() {
        for (Particle particle : particles) {
            if (!particle.alive) {
                return particle;
            }
        }
        Particle particle = new Particle();
        particles.add(particle);
        return particle;
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:84-101 @ f4bec41
    static int findOldestParticleAlive(List<Particle> pool) {
        int oldest = -1;
        double oldestAge = 0f;
        for (int i = 0; i < pool.size(); i++) {
            Particle particle = pool.get(i);
            if (!particle.alive) {
                continue;
            }
            double age = particle.age;
            if (oldest == -1 || age > oldestAge) {
                oldest = i;
                oldestAge = age;
            }
        }
        return oldest;
    }

    /** Particle step: age, spin by the template angular velocity, die at lifetime. */
    private void ageParticles(float dt) {
        for (Particle particle : particles) {
            if (!particle.alive) {
                continue;
            }
            particle.age += dt;
            particle.angle += rippleRotSpeed * dt;
            if (particle.age >= rippleLifetime) {
                particle.alive = false;
            }
        }
    }

    /** Alpha along the template range (1 at birth to 0 at lifetime), clamped. */
    public float particleAlpha(Particle particle) {
        if (rippleLifetime <= 0f) {
            return 0f;
        }
        float alpha = 1f - particle.age / rippleLifetime;
        if (alpha < 0f) {
            return 0f;
        }
        return Math.min(alpha, 1f);
    }

    // OpenMW apps/openmw/mwrender/ripplesimulation.cpp:271-275 @ f4bec41
    public void clear() {
        for (Particle particle : particles) {
            particle.alive = false;
        }
    }

    public List<Particle> particles() {
        return particles;
    }

    public int aliveCount() {
        int alive = 0;
        for (Particle particle : particles) {
            if (particle.alive) {
                alive++;
            }
        }
        return alive;
    }

    public int maxNumberRipples() {
        return maxNumberRipples;
    }

    public float rippleLifetime() {
        return rippleLifetime;
    }
}
