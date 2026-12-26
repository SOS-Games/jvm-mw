package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterRipplesTest {
    private static final double PERIOD = 1.0 / 60.0;

    /** Records sink uploads; presence also selects surface mode. */
    private static final class RecordingSink implements WaterRipples.Sink {
        int calls;
        int lastCount;
        float lastOffsetX;
        float lastOffsetY;

        @Override
        public void upload(int positionCount, float offsetX, float offsetY, float[] positions) {
            calls++;
            lastCount = positionCount;
            lastOffsetX = offsetX;
            lastOffsetY = offsetY;
        }
    }

    /** Stub world: flags plus one position per ptr token. */
    private static final class StubWorld implements WaterRipples.World {
        boolean underwater;
        boolean submerged;
        boolean walking;
        Object player;
        final java.util.Map<Object, float[]> positions = new java.util.IdentityHashMap<>();
        final java.util.Map<Object, Object> cells = new java.util.IdentityHashMap<>();

        @Override
        public boolean isUnderwater(Object ptr, float x, float y, float z) {
            return underwater;
        }

        @Override
        public boolean isSubmerged(Object ptr) {
            return submerged;
        }

        @Override
        public boolean isWalkingOnWater(Object ptr) {
            return walking;
        }

        @Override
        public Object playerPtr() {
            return player;
        }

        @Override
        public Object cellOf(Object ptr) {
            return cells.get(ptr);
        }

        @Override
        public boolean isInCell(Object ptr) {
            return cells.containsKey(ptr);
        }

        @Override
        public void positionOf(Object ptr, float[] out) {
            float[] p = positions.get(ptr);
            if (p != null) {
                out[0] = p[0];
                out[1] = p[1];
                out[2] = p[2];
            }
        }
    }

    @Test
    void emitDropsBeyondBuffer() {
        // ripples.cpp:291-294: count >= 100 returns without wrapping.
        WaterRipples ripples = new WaterRipples();
        for (int i = 0; i < 101; i++) {
            ripples.emit(i, i, 12f);
        }
        assertEquals(100, ripples.pendingCount());
    }

    @Test
    void tickTransformsPositionsAroundPlayer() {
        // Player at (25,-25): current = (floor(25/2.5), floor(-25/2.5)) = (10,-10);
        // last starts (0,0) so offset = (10,-10) (ripples.cpp:170-176).
        // Impulse (25,50,12): x' = (25 - 10*2.5 + 1280)/2.5 = 1280/2.5 = 512
        //                     y' = (50 - (-10)*2.5 + 1280)/2.5 = 1355/2.5 = 542
        //                     z' = 12/2.5 = 4.8   (the whole vec3 is divided, cpp:185)
        // 1280 = 1024 * 2.5 / 2 (halfExtent, cpp:184).
        WaterRipples ripples = new WaterRipples();
        RecordingSink sink = new RecordingSink();
        ripples.setSink(sink);
        ripples.updateState(0, 25f, -25f);
        assertFalse(ripples.activeThisUpdate(), "no elapsed time, no tick");

        ripples.emit(25f, 50f, 12f);
        ripples.updateState(PERIOD, 25f, -25f);
        assertTrue(ripples.activeThisUpdate());
        assertEquals(1, ripples.uniformPositionCount());
        assertEquals(512f, ripples.uniformPositions()[0], 1e-4f);
        assertEquals(542f, ripples.uniformPositions()[1], 1e-4f);
        assertEquals(4.8f, ripples.uniformPositions()[2], 1e-4f);
        assertEquals(10f, ripples.uniformOffsetX(), 0f);
        assertEquals(-10f, ripples.uniformOffsetY(), 0f);
        assertEquals(0, ripples.pendingCount(), "tick consumes pending impulses");
        assertEquals(1, sink.calls);
        assertEquals(10f, sink.lastOffsetX, 0f);
    }

    @Test
    void subTickFramesAccumulate() {
        // Half-period frames: floor(0.5) = 0 ticks first, then the
        // accumulated 1/60 reaches floor(1.0) = 1 tick (ripples.cpp:157-165).
        WaterRipples ripples = new WaterRipples();
        ripples.updateState(0, 0, 0);
        ripples.emit(0, 0, 12f);
        ripples.updateState(PERIOD / 2, 0, 0);
        assertFalse(ripples.activeThisUpdate());
        assertEquals(1, ripples.pendingCount());
        ripples.updateState(PERIOD, 0, 0);
        assertTrue(ripples.activeThisUpdate());
        assertEquals(0, ripples.pendingCount());
        // Impulse at world origin, player cell (0,0): (0+1280)/2.5 = 512 both axes.
        assertEquals(512f, ripples.uniformPositions()[0], 1e-3f);
        assertEquals(512f, ripples.uniformPositions()[1], 1e-3f);
    }

    @Test
    void negativePlayerCellFloorsDown() {
        // floor(-1/2.5) = floor(-0.4) = -1 (not truncation toward zero).
        WaterRipples ripples = new WaterRipples();
        ripples.updateState(0, -1f, -1f);
        ripples.updateState(PERIOD, -1f, -1f);
        assertEquals(-1f, ripples.uniformOffsetX(), 0f);
        assertEquals(-1f, ripples.uniformOffsetY(), 0f);
    }

    @Test
    void pausedKeepsPendingAndFreezesClock() {
        // ripples.cpp:145-148: paused returns before touching the clock,
        // so pending impulses survive and no time accumulates.
        WaterRipples ripples = new WaterRipples();
        ripples.updateState(0, 0, 0);
        ripples.setPaused(true);
        ripples.emit(10, 10, 12f);
        ripples.updateState(10 * PERIOD, 0, 0);
        assertFalse(ripples.activeThisUpdate());
        assertEquals(1, ripples.pendingCount());
        ripples.setPaused(false);
        ripples.updateState(10 * PERIOD + PERIOD, 0, 0);
        assertTrue(ripples.activeThisUpdate(), "paused span counts once unpaused (stale stamp)");
        assertEquals(1, ripples.uniformPositionCount());
    }

    @Test
    void particleEmitterTimersAndMoves() {
        // ripplesimulation.cpp:150-183, particle mode:
        // timer starts 0 -> first update emits, timer = 1.5, last = pos.
        // Next update at same spot: timer 1.4 > 0, dist 0 -> no emit.
        // Moving 11 units (> 10) emits again despite the timer.
        // Leaving the water resets timer to 0 -> immediate emit on return.
        WaterRipples ripples = new WaterRipples(75, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(100f);
        StubWorld world = new StubWorld();
        world.underwater = true;
        ripples.setWorld(world);
        Object actor = new Object();
        world.positions.put(actor, new float[]{0, 0, 100});
        ripples.addEmitter(actor);

        ripples.update(0.1f);
        assertEquals(1, ripples.aliveCount());
        assertEquals(1.5f, ripples.emitters().get(0).timer, 1e-6f);

        ripples.update(0.1f);
        assertEquals(1, ripples.aliveCount(), "timer 1.4, dist 0: no emit");

        world.positions.put(actor, new float[]{11, 0, 100});
        ripples.update(0.1f);
        assertEquals(2, ripples.aliveCount(), "11 > 10: emits despite timer");

        world.underwater = false;
        ripples.update(0.1f);
        assertEquals(0f, ripples.emitters().get(0).timer, 0f);
        world.underwater = true;
        ripples.update(0.1f);
        assertEquals(3, ripples.aliveCount(), "reset timer emits immediately");
    }

    @Test
    void surfaceEmitterEmitsContinuously() {
        // ripplesimulation.cpp:168-174: with Ripples present, emitRipple
        // runs every frame (continuous impulse keeps the wave alive).
        WaterRipples ripples = new WaterRipples();
        ripples.setSink(new RecordingSink());
        ripples.setWaterHeight(100f);
        StubWorld world = new StubWorld();
        world.walking = true;
        ripples.setWorld(world);
        Object actor = new Object();
        world.positions.put(actor, new float[]{500, 500, 100});
        ripples.addEmitter(actor);

        ripples.update(0.016f);
        ripples.update(0.016f);
        assertEquals(2, ripples.pendingCount());
        assertEquals(0, ripples.aliveCount());
        // Stored impulse is (x, y, 12): z of the call is the size (cpp:242).
        ripples.updateState(0, 0, 0);
        ripples.updateState(PERIOD, 0, 0);
        assertEquals(12f / 2.5f, ripples.uniformPositions()[2], 1e-4f);
    }

    @Test
    void emitRippleHeightGate() {
        // |pos.z - waterHeight| < 20 required (cpp:237); 20 itself fails.
        WaterRipples ripples = new WaterRipples(75, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(100f);
        ripples.emitRipple(0, 0, 119f);
        assertEquals(1, ripples.aliveCount());
        ripples.emitRipple(10, 0, 120f);
        assertEquals(1, ripples.aliveCount(), "exactly 20 away is rejected");
        ripples.emitRipple(20, 0, 80f);
        assertEquals(1, ripples.aliveCount(), "exactly 20 below is also rejected");
    }

    @Test
    void particleCapRecyclesOldest() {
        // Cap check is alive > max before creating (cpp:250): with max 2 the
        // third spawn still creates (2 > 2 false); the fourth recycles the
        // oldest alive slot (cpp:255-257) so the alive count stays 3.
        WaterRipples ripples = new WaterRipples(2, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(0f);
        ripples.emitRipple(1, 0, 0);
        ripples.update(0.1f); // ages pass 1: age 0.1
        ripples.emitRipple(2, 0, 0);
        ripples.update(0.1f); // pass 1: 0.2, pass 2: 0.1
        ripples.emitRipple(3, 0, 0);
        assertEquals(3, ripples.aliveCount());
        ripples.emitRipple(4, 0, 0);
        assertEquals(3, ripples.aliveCount(), "oldest recycled, not grown");
        boolean sawFour = ripples.particles().stream().anyMatch(p -> p.alive && p.x == 4f);
        assertTrue(sawFour);
        boolean sawOneAlive = ripples.particles().stream().anyMatch(p -> p.alive && p.x == 1f);
        assertFalse(sawOneAlive, "the x=1 particle was the oldest and got recycled");
    }

    @Test
    void particleAngleAlphaAndLifetime() {
        // Angle: roll 0.25 -> 0.25*2PI - PI = -PI/2 (cpp:261).
        // Size roll is the same stub: 15 + 0.25*(180-15) = 56.25 (template cpp:118).
        // Alpha: 1 - age/lifetime; age 1.5 of 3.0 -> 0.5 (cpp:120 range 1->0).
        // Death at age >= lifetime 3.0 (cpp:122).
        WaterRipples ripples = new WaterRipples(75, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(0f);
        ripples.emitRipple(0, 0, 0);
        WaterRipples.Particle particle = ripples.particles().get(0);
        assertEquals(-Math.PI / 2, particle.angle, 1e-5);
        assertEquals(56.25f, particle.size, 1e-4f);
        assertEquals(1f, ripples.particleAlpha(particle), 1e-6f);

        ripples.update(1.5f);
        assertEquals(0.5f, ripples.particleAlpha(particle), 1e-5f);
        assertTrue(particle.alive);
        ripples.update(1.5f);
        assertFalse(particle.alive, "age 3.0 >= lifetime 3.0");
        assertEquals(0, ripples.aliveCount());
    }

    @Test
    void oldestAliveSearch() {
        // ripplesimulation.cpp:84-101: max age wins, dead skipped, -1 if none.
        WaterRipples ripples = new WaterRipples(75, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(0f);
        ripples.emitRipple(0, 0, 0);
        ripples.emitRipple(1, 0, 0);
        ripples.emitRipple(2, 0, 0);
        ripples.particles().get(0).age = 1f;
        ripples.particles().get(1).age = 2.5f;
        ripples.particles().get(2).age = 2f;
        assertEquals(1, WaterRipples.findOldestParticleAlive(ripples.particles()));
        ripples.clear();
        assertEquals(-1, WaterRipples.findOldestParticleAlive(ripples.particles()));
        assertEquals(0, ripples.aliveCount());
    }

    @Test
    void zeroMaxRipplesRejectsParticles() {
        // cpp:246-247: mMaxNumberRipples <= 0 returns before spawning.
        WaterRipples ripples = new WaterRipples(0, 3f, 0.5f, () -> 0.25);
        ripples.setWaterHeight(0f);
        ripples.emitRipple(0, 0, 0);
        assertEquals(0, ripples.aliveCount());
    }

    @Test
    void feetInWaterGate() {
        // Direct-feed gate: strictly below the plane only; NaN reads out.
        assertTrue(WaterRipples.feetInWater(99f, 100f));
        assertFalse(WaterRipples.feetInWater(100f, 100f));
        assertFalse(WaterRipples.feetInWater(101f, 100f));
        assertFalse(WaterRipples.feetInWater(Float.NaN, 100f));
    }

    @Test
    void directActorFeedTicksThroughSink() {
        // Renderer feed path, pure part: wading actor (feet 90 under a
        // 100 plane) emits one 12-unit surface impulse that ticks into
        // shader space; a deep actor (feet 70, 30 below) passes the
        // feet gate but emitRipple's 20-unit epsilon rejects it
        // (ripplesimulation.cpp:237 @ f4bec41).
        WaterRipples ripples = new WaterRipples();
        RecordingSink sink = new RecordingSink();
        ripples.setSink(sink);
        ripples.setWaterHeight(100f);

        assertTrue(WaterRipples.feetInWater(90f, 100f));
        ripples.emitRipple(10f, 20f, 90f);
        assertEquals(1, ripples.pendingCount());

        assertTrue(WaterRipples.feetInWater(70f, 100f));
        ripples.emitRipple(30f, 40f, 70f);
        assertEquals(1, ripples.pendingCount(), "30 below the plane: epsilon rejects");

        ripples.updateState(0, 0, 0);
        ripples.updateState(PERIOD, 0, 0);
        assertTrue(ripples.activeThisUpdate());
        assertEquals(1, ripples.uniformPositionCount());
        assertEquals(12f / 2.5f, ripples.uniformPositions()[2], 1e-4f);
        assertEquals(1, sink.calls);
    }

    @Test
    void emitterManagementMatchesCppOrder() {
        // removeEmitter/updateEmitterPtr touch only the first match (cpp:200-219);
        // removeCell skips the player and emitters outside the cell (cpp:226).
        WaterRipples ripples = new WaterRipples();
        StubWorld world = new StubWorld();
        Object player = new Object();
        Object npc = new Object();
        Object cellA = new Object();
        Object cellB = new Object();
        world.player = player;
        world.cells.put(player, cellA);
        world.cells.put(npc, cellA);
        ripples.setWorld(world);
        ripples.addEmitter(player);
        ripples.addEmitter(npc);
        ripples.addEmitter(npc);

        Object npcMoved = new Object();
        world.cells.put(npcMoved, cellA);
        assertTrue(ripples.updateEmitterPtr(npc, npcMoved));
        assertEquals(3, ripples.emitterCount());

        Object npc2 = new Object();
        world.cells.put(npc2, cellB);
        ripples.updateEmitterPtr(ripples.emitters().get(2).ptr, npc2);

        assertTrue(ripples.removeCell(cellA));
        assertEquals(2, ripples.emitterCount(), "player in cellA is exempt, cellB kept");
        assertSame(player, ripples.emitters().get(0).ptr);
        assertSame(npc2, ripples.emitters().get(1).ptr);

        assertTrue(ripples.removeEmitter(npc2));
        assertFalse(ripples.removeEmitter(npc2));
        assertEquals(1, ripples.emitterCount());
    }

    @Test
    void packShaderImpulsesInvertsTickTransform() {
        // Inverse of tickTransformsPositionsAroundPlayer: the tick parked
        // (512, 542, 4.8) for world impulse (25, 50, 12) at player cell
        // (10, -10); packing must hand back the world triple unchanged:
        // x = 512*2.5 - 1280 + 10*2.5 = 25, y = 542*2.5 - 1280 - 25 = 50,
        // size = 4.8*2.5 = 12.
        WaterRipples ripples = new WaterRipples();
        ripples.setSink(new RecordingSink());
        ripples.updateState(0, 25f, -25f);
        ripples.emit(25f, 50f, 12f);
        ripples.updateState(PERIOD, 25f, -25f);

        float[] out = new float[9];
        assertEquals(1, ripples.packShaderImpulses(out, 32));
        assertEquals(25f, out[0], 1e-4f);
        assertEquals(50f, out[1], 1e-4f);
        assertEquals(12f, out[2], 1e-4f);
    }

    @Test
    void packShaderImpulsesRoundTripsNegativeCell() {
        // Player (-1,-1): cell (-1,-1). Impulse (0,0,12) parks at
        // x' = (0 + 2.5 + 1280)/2.5 = 513; packing: 513*2.5 - 1280 - 2.5 = 0.
        WaterRipples ripples = new WaterRipples();
        ripples.setSink(new RecordingSink());
        ripples.updateState(0, -1f, -1f);
        ripples.emit(0f, 0f, 12f);
        ripples.updateState(PERIOD, -1f, -1f);
        assertEquals(513f, ripples.uniformPositions()[0], 1e-4f);

        float[] out = new float[3];
        assertEquals(1, ripples.packShaderImpulses(out, 32));
        assertEquals(0f, out[0], 1e-4f);
        assertEquals(0f, out[1], 1e-4f);
        assertEquals(12f, out[2], 1e-4f);
    }

    @Test
    void packShaderImpulsesClampsAndFailsOpen() {
        // No tick yet, null buffer, and non-positive caps all pack nothing.
        WaterRipples ripples = new WaterRipples();
        ripples.setSink(new RecordingSink());
        assertEquals(0, ripples.packShaderImpulses(new float[96], 32), "no tick yet");

        ripples.updateState(0, 0, 0);
        for (int i = 0; i < 3; i++) {
            ripples.emit(i, i, 12f);
        }
        ripples.updateState(PERIOD, 0, 0);
        assertEquals(0, ripples.packShaderImpulses(null, 32));
        assertEquals(0, ripples.packShaderImpulses(new float[96], 0));
        assertEquals(0, ripples.packShaderImpulses(new float[96], -1));
        // Buffer-bound: a 2-triple buffer takes the first two impulses.
        assertEquals(2, ripples.packShaderImpulses(new float[6], 100));
        // Caller-bound: maxCount wins over the parked count.
        assertEquals(1, ripples.packShaderImpulses(new float[96], 1));

        // A full 100-impulse tick packs only SHADER_IMPULSE_CAP triples,
        // however large the caller's buffer and cap are.
        WaterRipples full = new WaterRipples();
        full.setSink(new RecordingSink());
        full.updateState(0, 0, 0);
        for (int i = 0; i < 100; i++) {
            full.emit(i, i, 12f);
        }
        full.updateState(PERIOD, 0, 0);
        assertEquals(100, full.uniformPositionCount());
        assertEquals(WaterRipples.SHADER_IMPULSE_CAP,
                full.packShaderImpulses(new float[300], 1000));
    }

    @Test
    void packShaderImpulsesHoldsLastTickBetweenTicks() {
        // Sub-tick frames land no tick, so the parked impulses (and their
        // packed world triples) survive unchanged until the next tick.
        WaterRipples ripples = new WaterRipples();
        ripples.setSink(new RecordingSink());
        ripples.updateState(0, 0, 0);
        ripples.emit(10f, 20f, 12f);
        ripples.updateState(PERIOD, 0, 0);
        assertTrue(ripples.activeThisUpdate());

        ripples.updateState(PERIOD + PERIOD / 2, 0, 0);
        assertFalse(ripples.activeThisUpdate());
        float[] out = new float[3];
        assertEquals(1, ripples.packShaderImpulses(out, 32));
        assertEquals(10f, out[0], 1e-4f);
        assertEquals(20f, out[1], 1e-4f);
    }

    @Test
    void clampRainRippleDetailMatchesSanitizer() {
        // water.hpp:25 @ f4bec41: makeClampSanitizerInt(0, 2);
        // settings-default.cfg:678 @ f4bec41: default 1.
        assertEquals(1, WaterRipples.RAIN_RIPPLE_DETAIL_DEFAULT);
        assertEquals(2, WaterRipples.RAIN_RIPPLE_DETAIL_MAX);
        assertEquals(0, WaterRipples.clampRainRippleDetail(-5));
        assertEquals(0, WaterRipples.clampRainRippleDetail(0));
        assertEquals(1, WaterRipples.clampRainRippleDetail(1));
        assertEquals(2, WaterRipples.clampRainRippleDetail(2));
        assertEquals(2, WaterRipples.clampRainRippleDetail(99));
        assertEquals(0, WaterRipples.clampRainRippleDetail(Integer.MIN_VALUE));
        assertEquals(2, WaterRipples.clampRainRippleDetail(Integer.MAX_VALUE));
    }

    @Test
    void rainRippleDenseOnlyAtClampedDetail2() {
        // rain_ripples.glsl:116 @ f4bec41: #if @rainRippleDetail == 2,
        // on the sanitizer-clamped value (water.cpp:683-684 @ f4bec41).
        assertFalse(WaterRipples.rainRippleDense(0));
        assertFalse(WaterRipples.rainRippleDense(1));
        assertTrue(WaterRipples.rainRippleDense(2));
        assertFalse(WaterRipples.rainRippleDense(-1));
        assertTrue(WaterRipples.rainRippleDense(3), "clamps to 2 before the == 2 gate");
    }

    @Test
    void rainLayerCountTwoBasePlusThreeDense() {
        // rainCombined (rain_ripples.glsl:111-122 @ f4bec41): base
        // rain(uv, time) + rain(complex_mult(uv, (0.4, 0.7)) + (1.2, 3.0));
        // detail 2 adds uv*0.75+(3.7,18.9), uv*0.9+(5.7,30.1),
        // uv*1.0+(10.5,5.7) at :117-119. Hand counts: 2+0=2, 2+3=5.
        assertEquals(2, WaterRipples.rainLayerCount(0));
        assertEquals(2, WaterRipples.rainLayerCount(1), "default detail 1 unchanged");
        assertEquals(5, WaterRipples.rainLayerCount(2));
        assertEquals(5, WaterRipples.rainLayerCount(99), "clamped to dense");
        assertEquals(2, WaterRipples.rainLayerCount(-99), "clamped to base");
    }

    @Test
    void waterFragMirrorsUpstreamDetail2Layers() {
        // GLSL is not compiled headless; pin the mirrored source instead.
        // Base two layers stay (detail-1 behavior), dense three sit
        // behind the == 2 gate (rain_ripples.glsl:116-119 @ f4bec41).
        String frag = ForwardRenderer.WATER_FRAG;
        assertTrue(frag.contains("uniform int u_rainRippleDetail;"));
        assertTrue(frag.contains("rainLayer(uv, time)"));
        assertTrue(frag.contains(
                "rainLayer(complexMult(uv, vec2(0.4, 0.7)) + vec2(1.2, 3.0), time)"));
        assertTrue(frag.contains("if (u_rainRippleDetail == 2)"));
        assertTrue(frag.contains("rainLayer(uv * 0.75 + vec2(3.7, 18.9), time)"));
        assertTrue(frag.contains("rainLayer(uv * 0.9 + vec2(5.7, 30.1), time)"));
        assertTrue(frag.contains("rainLayer(uv * 1.0 + vec2(10.5, 5.7), time)"));
        // Actor path untouched by this change.
        assertTrue(frag.contains("actorRing(u_actorRipples[i], float(i), waterTimer)"));
    }

    @Test
    void simpleWaterGateMirrorsFlagAndAlpha() {
        // [Water] shader = false upstream (settings-default.cfg:665,
        // water.hpp:21 @ f4bec41) -> simple material at Fallback
        // Water_World_Alpha (files/openmw.cfg:37 @ f4bec41).
        assertFalse(WaterRipples.useSimpleWater(false), "default keeps full shader");
        assertTrue(WaterRipples.useSimpleWater(true));
        assertEquals(0.75f, WaterRipples.SIMPLE_WATER_ALPHA, 0f);
    }

    @Test
    void simpleWaterRgbScalesBaseColourByAmbientLength() {
        // Full shader: waterColor = WATER_COLOR * length(u_ambientLight)
        // (WATER_FRAG sunFade). Hand counts on the WATER_COLOR triple
        // (0.090195, 0.115685, 0.12745):
        //  ambient (1,0,0): length 1 -> base unchanged.
        float[] out = new float[3];
        WaterRipples.simpleWaterRgb(1f, 0f, 0f, out);
        assertEquals(0.090195f, out[0], 1e-6f);
        assertEquals(0.115685f, out[1], 1e-6f);
        assertEquals(0.12745f, out[2], 1e-6f);

        //  ambient (0.3,0.4,0): length sqrt(0.09+0.16) = 0.5 -> halves:
        //  0.090195/2 = 0.0450975, 0.115685/2 = 0.0578425, 0.12745/2 = 0.063725.
        WaterRipples.simpleWaterRgb(0.3f, 0.4f, 0f, out);
        assertEquals(0.0450975f, out[0], 1e-6f);
        assertEquals(0.0578425f, out[1], 1e-6f);
        assertEquals(0.063725f, out[2], 1e-6f);

        //  ambient (0,0,0): length 0 -> black (night water).
        WaterRipples.simpleWaterRgb(0f, 0f, 0f, out);
        assertEquals(0f, out[0], 0f);
        assertEquals(0f, out[1], 0f);
        assertEquals(0f, out[2], 0f);
    }

    @Test
    void simpleWaterRgbFailsOpenOnBadBuffersAndNaN() {
        // Null/short buffers write nothing and never throw.
        WaterRipples.simpleWaterRgb(1f, 1f, 1f, null);
        float[] shortOut = {7f, 8f};
        WaterRipples.simpleWaterRgb(1f, 0f, 0f, shortOut);
        assertEquals(7f, shortOut[0], 0f);
        assertEquals(8f, shortOut[1], 0f);

        // NaN ambient reads as no light (feetInWater convention).
        float[] out = {1f, 1f, 1f};
        WaterRipples.simpleWaterRgb(Float.NaN, 0f, 0f, out);
        assertEquals(0f, out[0], 0f);
        assertEquals(0f, out[1], 0f);
        assertEquals(0f, out[2], 0f);
    }

    @Test
    void simpleWaterShadersMirrorFogContract() {
        // GLSL is not compiled headless; pin the mirrored source instead.
        // Vertex: WATER_VERT attribute locations + view-Z out.
        String vert = ForwardRenderer.SIMPLE_WATER_VERT;
        assertTrue(vert.contains("layout(location = 0) in vec3 a_pos;"));
        assertTrue(vert.contains("layout(location = 3) in vec4 a_color;"));
        assertTrue(vert.contains("v_viewZ = (u_view * world).z;"));
        // Fragment: flat colour in, WATER_FRAG fog tail out, no RTT maps.
        String frag = ForwardRenderer.SIMPLE_WATER_FRAG;
        assertTrue(frag.contains("uniform vec4 u_simpleColor;"));
        assertTrue(frag.contains("uniform vec3 u_fogColor;"));
        assertTrue(frag.contains("rgb = mix(rgb, u_fogColor, fogValue);"));
        assertTrue(frag.contains("frag = vec4(rgb, u_simpleColor.a);"));
        assertFalse(frag.contains("u_reflectionMap"), "fallback reads no reflection RTT");
        assertFalse(frag.contains("u_normalMap"), "fallback reads no normal map");
        // Full path untouched by this change.
        assertTrue(ForwardRenderer.WATER_FRAG.contains("uniform int u_rainRippleDetail;"));
    }
}
