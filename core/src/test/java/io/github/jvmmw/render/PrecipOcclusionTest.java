package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Precip occlusion (CPU equivalent of the depth-map pass in
 * precipitationocclusion.cpp:123-152 @ f4bec41): predicate
 * boundary, occluder seams, emitter behaviour driven headless
 * like RainEmitterTest/WeatherParticlesTest, and the live
 * retest (column-change / interval due-ness, round-robin budget,
 * mid-flight hide/unhide) mirroring upstream's per-frame discard
 * (sky.cpp:575, objects.frag:120 @ f4bec41).
 */
class PrecipOcclusionTest {

    private static final float FAR = 1_000_000f;

    /** Hides every spawn: terrain far above any spawn z. */
    private static PrecipOccluder hideAll() {
        return new PrecipOccluder((x, y) -> FAR, (x, y, from) -> Float.NaN);
    }

    /** Never hides: terrain far below, no ray hit. */
    private static PrecipOccluder visibleAll() {
        return new PrecipOccluder((x, y) -> -FAR, (x, y, from) -> Float.NaN);
    }

    @Test
    void rulesOccludeOnlyAboveByMoreThanEps() {
        float z = 1000f;
        // Either layer above hides; below/equal never does.
        assertTrue(PrecipOcclusionRules.occluded(z + 1f, Float.NaN, z));
        assertTrue(PrecipOcclusionRules.occluded(Float.NaN, z + 1f, z));
        assertFalse(PrecipOcclusionRules.occluded(z - 1f, z - 1f, z));
        assertFalse(PrecipOcclusionRules.occluded(z, z, z));
        // Boundary: exactly z + EPS is visible, one ulp above hides.
        float edge = z + PrecipOcclusionRules.EPS;
        assertFalse(PrecipOcclusionRules.occluded(edge, edge, z), "at eps boundary");
        assertTrue(PrecipOcclusionRules.occluded(Math.nextUp(edge), Float.NaN, z), "past eps");
        assertFalse(PrecipOcclusionRules.occluded(z + PrecipOcclusionRules.EPS * 0.5f, Float.NaN, z));
    }

    @Test
    void rulesIgnoreMissingLayersAndFailOpen() {
        float z = 1000f;
        assertFalse(PrecipOcclusionRules.occluded(Float.NaN, Float.NaN, z));
        // Only finite layers count, per the predicate contract.
        assertFalse(PrecipOcclusionRules.occluded(Float.POSITIVE_INFINITY, Float.NaN, z));
        assertFalse(PrecipOcclusionRules.occluded(Float.NaN, Float.NEGATIVE_INFINITY, z));
        assertTrue(PrecipOcclusionRules.occluded(FAR, Float.NaN, z));
        assertFalse(PrecipOcclusionRules.occluded(FAR, FAR, Float.NaN), "NaN z fails open");
    }

    @Test
    void occluderCombinesLayersAndCastsFromZPlusRange() {
        float[] fromSeen = {Float.NaN};
        PrecipOccluder terrainOnly = new PrecipOccluder((x, y) -> 2000f,
                (x, y, from) -> {
                    fromSeen[0] = from;
                    return Float.NaN;
                });
        assertTrue(terrainOnly.occluded(10f, 20f, 1000f));
        assertEquals(1000f + PrecipOccluder.DEFAULT_RANGE, fromSeen[0], 1e-3f);

        PrecipOccluder rayOnly = new PrecipOccluder((x, y) -> Float.NaN, (x, y, from) -> 1500f);
        assertTrue(rayOnly.occluded(0f, 0f, 1000f));
        assertFalse(rayOnly.occluded(0f, 0f, 2000f), "ray hit below spawn stays visible");

        PrecipOccluder shortRange = new PrecipOccluder((x, y) -> Float.NaN,
                (x, y, from) -> {
                    fromSeen[0] = from;
                    return Float.NaN;
                }, 100f);
        assertFalse(shortRange.occluded(0f, 0f, 1000f));
        assertEquals(1100f, fromSeen[0], 1e-3f);
        assertEquals(100f, shortRange.range(), 1e-6f);
    }

    @Test
    void occluderFailsOpenOnThrowingSuppliersAndNoWorld() {
        PrecipOccluder badTerrain = new PrecipOccluder(
                (x, y) -> {
                    throw new IllegalStateException("boom");
                }, (x, y, from) -> FAR);
        assertFalse(badTerrain.occluded(0f, 0f, 1000f));
        PrecipOccluder badRay = new PrecipOccluder((x, y) -> -FAR,
                (x, y, from) -> {
                    throw new IllegalStateException("boom");
                });
        assertFalse(badRay.occluded(0f, 0f, 1000f));
        // No lands + no live Bullet world at far-away coords: visible.
        assertFalse(new PrecipOccluder().occluded(500000f, 500000f, 1000f));
        assertFalse(PrecipOccluder.fromLands(List.of()).occluded(0f, 0f, 1000f));
    }

    @Test
    void landHeightAtTesInterpolatesAndMissesOutside() {
        LandRecord land = new LandRecord();
        land.gridX = 0;
        land.gridY = 0;
        for (int y = 0; y < LandRecord.SIZE; y++) {
            for (int x = 0; x < LandRecord.SIZE; x++) {
                land.heights[x + y * LandRecord.SIZE] = 100f + 2f * x + 3f * y;
            }
        }
        Map<Long, LandRecord> byGrid = LandMesh.indexLands(List.of(land));
        assertEquals(100f, LandMesh.heightAtTes(byGrid, 0f, 0f), 1e-3f);
        // fx=32, fy=10 exactly on samples: 100 + 64 + 30.
        assertEquals(194f, LandMesh.heightAtTes(byGrid, 4096f, 1280f), 1e-3f);
        // Half a step east interpolates linearly.
        assertEquals(195f, LandMesh.heightAtTes(byGrid, 4160f, 1280f), 1e-3f);
        assertTrue(Float.isNaN(LandMesh.heightAtTes(byGrid, 8192f, 0f)), "next tile missing");
        assertTrue(Float.isNaN(LandMesh.heightAtTes(byGrid, -1f, 0f)), "west tile missing");
        assertTrue(Float.isNaN(LandMesh.heightAtTes(null, 0f, 0f)));
        assertTrue(Float.isNaN(LandMesh.heightAtTes(byGrid, Float.NaN, 0f)));

        // The per-cell factory occludes below its terrain.
        PrecipOccluder cell = PrecipOccluder.fromLands(List.of(land));
        assertTrue(cell.occluded(4096f, 1280f, 100f), "spawn under terrain");
        PrecipOccluder noRay = new PrecipOccluder(
                (x, y) -> LandMesh.heightAtTes(byGrid, x, y), (x, y, from) -> Float.NaN);
        assertFalse(noRay.occluded(4096f, 1280f, 500f), "spawn above terrain");
    }

    private static void stepRain(RainEmitter emitter, WeatherTable.Row rain, int frames) {
        for (int i = 0; i < frames; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
        }
    }

    @Test
    void rainOccluderHidingEverythingSpawnsNothing() {
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(7));
        PrecipOccluder occluder = hideAll();
        emitter.setOccluder(occluder);
        assertSame(occluder, emitter.occluder());
        for (int i = 0; i < 20; i++) {
            stepRain(emitter, rain, 1);
            assertEquals(0, emitter.liveCount(), "frame " + i);
        }
        // Clearing the occluder restores today's behaviour.
        emitter.setOccluder(null);
        assertNull(emitter.occluder());
        stepRain(emitter, rain, 1);
        assertTrue(emitter.liveCount() > 0, "respawns after clearing " + emitter.liveCount());
    }

    @Test
    void rainNullAndAlwaysVisibleMatchExactly() {
        // Same seed, null vs never-occluding: identical live counts
        // frame by frame pins the unoccluded RNG/slot path.
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter plain = new RainEmitter(new Random(7));
        RainEmitter tested = new RainEmitter(new Random(7));
        tested.setOccluder(visibleAll());
        for (int i = 0; i < 60; i++) {
            stepRain(plain, rain, 1);
            stepRain(tested, rain, 1);
            assertEquals(plain.liveCount(), tested.liveCount(), "frame " + i);
        }
        assertTrue(plain.liveCount() > 0);
    }

    @Test
    void rainOccluderHidesOnlyOccludedSpawns() {
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter full = new RainEmitter(new Random(7));
        RainEmitter half = new RainEmitter(new Random(7));
        // Hide spawns east of the camera column only.
        half.setOccluder(new PrecipOccluder((x, y) -> x > 0f ? FAR : Float.NaN,
                (x, y, from) -> Float.NaN));
        stepRain(full, rain, 1);
        stepRain(half, rain, 1);
        assertTrue(half.liveCount() > 0, "west spawns survive " + half.liveCount());
        assertTrue(half.liveCount() < full.liveCount(),
                "east spawns hidden half=" + half.liveCount() + " full=" + full.liveCount());
    }

    private static void stepAsh(WeatherParticles emitter, WeatherTable.Row ash, int frames) {
        for (int i = 0; i < frames; i++) {
            emitter.step(0.05f, 0f, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
        }
    }

    @Test
    void weatherParticlesOccluderHidingEverythingSpawnsNothing() {
        WeatherTable.Row ash = WeatherTable.fromFallback().row(WeatherState.ASHSTORM);
        WeatherParticles emitter = new WeatherParticles(new Random(7));
        PrecipOccluder occluder = hideAll();
        emitter.setOccluder(occluder);
        assertSame(occluder, emitter.occluder());
        stepAsh(emitter, ash, 20);
        assertEquals(0, emitter.liveCount());
        // Selection is untouched: the effect is still maintained.
        assertEquals("meshes/ashcloud.nif", emitter.activeEffect());
        emitter.setOccluder(null);
        stepAsh(emitter, ash, 1);
        assertTrue(emitter.liveCount() > 0, "respawns after clearing " + emitter.liveCount());
    }

    @Test
    void weatherParticlesNullAndAlwaysVisibleMatchExactly() {
        WeatherTable.Row ash = WeatherTable.fromFallback().row(WeatherState.ASHSTORM);
        WeatherParticles plain = new WeatherParticles(new Random(7));
        WeatherParticles tested = new WeatherParticles(new Random(7));
        tested.setOccluder(visibleAll());
        for (int i = 0; i < 40; i++) {
            stepAsh(plain, ash, 1);
            stepAsh(tested, ash, 1);
            assertEquals(plain.liveCount(), tested.liveCount(), "frame " + i);
        }
        assertTrue(plain.liveCount() > 0);
    }

    @Test
    void weatherParticlesOccluderHidesOnlyOccludedSpawns() {
        WeatherTable.Row ash = WeatherTable.fromFallback().row(WeatherState.ASHSTORM);
        WeatherParticles full = new WeatherParticles(new Random(7));
        WeatherParticles half = new WeatherParticles(new Random(7));
        half.setOccluder(new PrecipOccluder((x, y) -> x > 0f ? FAR : Float.NaN,
                (x, y, from) -> Float.NaN));
        stepAsh(full, ash, 1);
        stepAsh(half, ash, 1);
        assertTrue(half.liveCount() > 0, "west spawns survive " + half.liveCount());
        assertTrue(half.liveCount() < full.liveCount(),
                "east spawns hidden half=" + half.liveCount() + " full=" + full.liveCount());
    }

    // ---- Live retest (Batch AF W2) ----

    @Test
    void retestCellKeysFloorByColumn() {
        // 256-unit columns, floored (negatives round down, not toward 0).
        assertEquals(0L, PrecipOccluder.cellKey(0f, 0f));
        assertEquals(0L, PrecipOccluder.cellKey(255f, 255f));
        assertEquals(1L << 32, PrecipOccluder.cellKey(256f, 0f));
        assertEquals(0xFFFFFFFFL, PrecipOccluder.cellKey(0f, -256f));
        assertEquals(-1L << 32, PrecipOccluder.cellKey(-256f, 0f));
        assertEquals(-1L, PrecipOccluder.cellKey(-256f, -256f));
        // -1 floors into column -1, with -256: not truncating cast.
        assertEquals(PrecipOccluder.cellKey(-256f, 0f), PrecipOccluder.cellKey(-1f, 0f));
        assertTrue(PrecipOccluder.cellKey(-1f, 0f) != PrecipOccluder.cellKey(0f, 0f));
    }

    @Test
    void retestDueOnColumnChangeOrInterval() {
        long home = PrecipOccluder.cellKey(10f, 10f);
        assertEquals(0L, home);
        assertFalse(PrecipOccluder.retestDue(home, 100, 10f, 10f, 100));
        assertFalse(PrecipOccluder.retestDue(home, 100, 200f, 10f, 129), "29 frames in-column");
        assertTrue(PrecipOccluder.retestDue(home, 100, 10f, 10f, 130), "30 frames in-column");
        assertTrue(PrecipOccluder.retestDue(home, 100, 300f, 10f, 100), "east column");
        assertTrue(PrecipOccluder.retestDue(home, 100, 10f, -300f, 100), "south column");
        assertTrue(PrecipOccluder.retestDue(home, 100, -10f, 10f, 100), "west column (floored)");
    }

    @Test
    void retesterBudgetCapsAndRoundRobins() {
        assertEquals(192, PrecipOccluder.RETEST_BUDGET_PER_FRAME);
        assertEquals(30, PrecipOccluder.RETEST_INTERVAL_FRAMES);
        PrecipOccluder.Retester r = new PrecipOccluder.Retester(2);
        // Frame 1: budget admits slots 0,1 then stops mid-sweep.
        r.beginFrame(5);
        assertEquals(0, r.nextCandidate());
        r.admit();
        assertEquals(1, r.nextCandidate());
        r.admit();
        assertEquals(-1, r.nextCandidate(), "budget spent");
        assertEquals(2, r.examined());
        r.endFrame();
        // Frame 2 resumes at slot 2, admits 2,3.
        r.beginFrame(5);
        assertEquals(2, r.nextCandidate());
        r.admit();
        assertEquals(3, r.nextCandidate());
        r.admit();
        assertEquals(-1, r.nextCandidate());
        r.endFrame();
        // Frame 3 examines all five (no admits) and wraps the cursor.
        r.beginFrame(5);
        assertEquals(4, r.nextCandidate());
        assertEquals(0, r.nextCandidate());
        assertEquals(1, r.nextCandidate());
        assertEquals(2, r.nextCandidate());
        assertEquals(3, r.nextCandidate());
        assertEquals(-1, r.nextCandidate(), "full sweep examined");
        assertEquals(5, r.examined());
        r.endFrame();
        r.beginFrame(5);
        assertEquals(4, r.nextCandidate(), "cursor wrapped past end");
        r.endFrame();
        // Default budget admits exactly the constant per frame.
        PrecipOccluder.Retester def = new PrecipOccluder.Retester();
        def.beginFrame(300);
        int admitted = 0;
        int slot;
        while ((slot = def.nextCandidate()) >= 0) {
            def.admit();
            admitted++;
        }
        assertEquals(PrecipOccluder.RETEST_BUDGET_PER_FRAME, admitted);
        assertEquals(PrecipOccluder.RETEST_BUDGET_PER_FRAME, def.admitted());
        def.endFrame();
        // No sweep begun / empty pool fails safe.
        assertEquals(-1, new PrecipOccluder.Retester(1).nextCandidate());
        PrecipOccluder.Retester empty = new PrecipOccluder.Retester(1);
        empty.beginFrame(0);
        assertEquals(-1, empty.nextCandidate());
        empty.endFrame();
    }

    private static void stepRainAt(RainEmitter emitter, WeatherTable.Row rain, float camX) {
        emitter.step(0.05f, camX, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
    }

    @Test
    void rainRetestHidesDropsThatWrapUnderRoof() {
        // Hidden east of x=10000. Frame 1 spawns west (visible); the
        // camera teleport wraps the live drops into hidden columns,
        // where the column-change retest hides them (64 drops, inside
        // one frame's budget). Null/visible twins keep matching.
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter plain = new RainEmitter(new Random(7));
        RainEmitter visible = new RainEmitter(new Random(7));
        visible.setOccluder(visibleAll());
        RainEmitter eastHidden = new RainEmitter(new Random(7));
        eastHidden.setOccluder(new PrecipOccluder((x, y) -> x > 10000f ? FAR : -FAR,
                (x, y, from) -> Float.NaN));
        stepRainAt(plain, rain, 0f);
        stepRainAt(visible, rain, 0f);
        stepRainAt(eastHidden, rain, 0f);
        assertEquals(plain.liveCount(), visible.liveCount());
        assertEquals(plain.liveCount(), eastHidden.liveCount(), "spawn frame unaffected");
        assertTrue(plain.liveCount() > 0);
        stepRainAt(plain, rain, 20000f);
        stepRainAt(visible, rain, 20000f);
        stepRainAt(eastHidden, rain, 20000f);
        assertEquals(plain.liveCount(), visible.liveCount(), "visible retest keeps drops");
        assertTrue(plain.liveCount() > 0, "null twin survives teleport " + plain.liveCount());
        assertEquals(0, eastHidden.liveCount(), "wrapped-under-roof drops retest-hidden");
    }

    @Test
    void rainRetestFailsOpenOnThrowingOccluder() {
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter plain = new RainEmitter(new Random(7));
        RainEmitter broken = new RainEmitter(new Random(7));
        broken.setOccluder(new PrecipOccluder((x, y) -> {
            throw new IllegalStateException("boom");
        }, (x, y, from) -> {
            throw new IllegalStateException("boom");
        }));
        stepRainAt(plain, rain, 0f);
        stepRainAt(broken, rain, 0f);
        stepRainAt(plain, rain, 20000f);
        stepRainAt(broken, rain, 20000f);
        assertEquals(plain.liveCount(), broken.liveCount(), "throwing occluder never kills");
        assertTrue(broken.liveCount() > 0);
    }

    private static void stepAshAt(WeatherParticles emitter, WeatherTable.Row ash, float camX) {
        emitter.step(0.05f, camX, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
    }

    @Test
    void weatherRetestHidesParticlesThatWrapUnderRoof() {
        WeatherTable.Row ash = WeatherTable.fromFallback().row(WeatherState.ASHSTORM);
        WeatherParticles plain = new WeatherParticles(new Random(7));
        WeatherParticles visible = new WeatherParticles(new Random(7));
        visible.setOccluder(visibleAll());
        WeatherParticles eastHidden = new WeatherParticles(new Random(7));
        eastHidden.setOccluder(new PrecipOccluder((x, y) -> x > 10000f ? FAR : -FAR,
                (x, y, from) -> Float.NaN));
        stepAshAt(plain, ash, 0f);
        stepAshAt(visible, ash, 0f);
        stepAshAt(eastHidden, ash, 0f);
        assertEquals(plain.liveCount(), visible.liveCount());
        assertEquals(plain.liveCount(), eastHidden.liveCount(), "spawn frame unaffected");
        assertTrue(plain.liveCount() > 0);
        stepAshAt(plain, ash, 20000f);
        stepAshAt(visible, ash, 20000f);
        stepAshAt(eastHidden, ash, 20000f);
        assertEquals(plain.liveCount(), visible.liveCount(), "visible retest keeps particles");
        assertTrue(plain.liveCount() > 0);
        assertEquals(0, eastHidden.liveCount(), "wrapped-under-roof particles retest-hidden");
    }

    // ---- Covered -> uncovered flips (hide, never kill) ----

    private static void stepRainDtAt(RainEmitter emitter, WeatherTable.Row rain, float dt, float camX) {
        emitter.step(dt, camX, 0f, 1000f, 0f, 1f, 0f, rain, 1f, 0f, 575f, true);
    }

    @Test
    void rainHiddenDropsReemergeWhenUncoveredWithoutRespawn() {
        // Tiny-dt frames after the spawn frame: ageing/emission are
        // negligible, so any live drop later is a frame-1 drop that
        // was hidden under the east roof and retested visible on
        // the trip back west — the same drop, not a respawn.
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(7));
        emitter.setOccluder(new PrecipOccluder((x, y) -> x > 10000f ? FAR : -FAR,
                (x, y, from) -> Float.NaN));
        stepRain(emitter, rain, 1);
        int spawned = emitter.liveCount();
        assertTrue(spawned > 0, "spawn frame visible " + spawned);
        stepRainDtAt(emitter, rain, 0.001f, 20000f);
        assertEquals(0, emitter.liveCount(), "wrapped east, retest-hidden");
        stepRainDtAt(emitter, rain, 0.001f, 20000f);
        assertEquals(0, emitter.liveCount(), "still covered east");
        stepRainDtAt(emitter, rain, 0.001f, 0f);
        assertTrue(emitter.liveCount() >= spawned,
                "covered->uncovered re-emerges the same drops: "
                        + emitter.liveCount() + " >= " + spawned);
    }

    @Test
    void rainClearingOccluderUnhidesHiddenDrops() {
        // Gate-off path: dropping the occluder mid-hide makes the
        // hidden drops visible again (fail-open), exactly the null
        // emitter's spawn/movement behaviour.
        WeatherTable.Row rain = WeatherTable.fromFallback().row(WeatherState.RAIN);
        RainEmitter emitter = new RainEmitter(new Random(7));
        emitter.setOccluder(new PrecipOccluder((x, y) -> x > 10000f ? FAR : -FAR,
                (x, y, from) -> Float.NaN));
        stepRain(emitter, rain, 1);
        int spawned = emitter.liveCount();
        assertTrue(spawned > 0);
        stepRainDtAt(emitter, rain, 0.001f, 20000f);
        assertEquals(0, emitter.liveCount(), "hidden east");
        emitter.setOccluder(null);
        stepRainDtAt(emitter, rain, 0.001f, 20000f);
        assertTrue(emitter.liveCount() >= spawned,
                "gate-off unhides: " + emitter.liveCount() + " >= " + spawned);
    }

    private static void stepAshDtAt(WeatherParticles emitter, WeatherTable.Row ash, float dt, float camX) {
        emitter.step(dt, camX, 0f, 1000f, 0f, 1f, 0f, ash, 1f, 10f, true);
    }

    @Test
    void weatherHiddenParticlesReemergeWhenUncovered() {
        // In-column cover: the roof flips on over a stationary
        // camera, the 30-frame interval retest hides the spawn
        // frame's particles, and uncovering plus a column change
        // (tiny dt, so emission/ageing stay negligible) retests
        // the same particles visible.
        WeatherTable.Row ash = WeatherTable.fromFallback().row(WeatherState.ASHSTORM);
        WeatherParticles emitter = new WeatherParticles(new Random(7));
        float[] roof = {-FAR};
        emitter.setOccluder(new PrecipOccluder((x, y) -> roof[0],
                (x, y, from) -> Float.NaN));
        stepAsh(emitter, ash, 1);
        int spawned = emitter.liveCount();
        assertTrue(spawned > 0, "spawn frame visible " + spawned);
        roof[0] = FAR;
        for (int i = 0; i < 35; i++) {
            stepAshDtAt(emitter, ash, 0.001f, 0f);
        }
        assertEquals(0, emitter.liveCount(), "interval retest hid everything under the roof");
        roof[0] = -FAR;
        stepAshDtAt(emitter, ash, 0.001f, 10000f);
        assertTrue(emitter.liveCount() >= spawned,
                "covered->uncovered re-emerges the same particles: "
                        + emitter.liveCount() + " >= " + spawned);
    }
}
