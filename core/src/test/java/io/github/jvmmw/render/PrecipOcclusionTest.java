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
 * Spawn-time precip occlusion (CPU equivalent of the depth-map
 * pass in precipitationocclusion.cpp:123-152 @ f4bec41):
 * predicate boundary, occluder seams, and emitter behaviour
 * driven headless like RainEmitterTest/WeatherParticlesTest.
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
}
