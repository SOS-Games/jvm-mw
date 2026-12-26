package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ambient mix resolution against the upstream rules (@ f4bec41):
 * weather loop ids and the threshold dip-switch
 * (weather.cpp:204-218, 1269-1271, 1376-1406), the interior stop
 * (weather.cpp:815-822), region chance picks and interval rolls
 * (regionsoundselector.cpp:18-41), the underwater loop
 * (soundmanagerimp.cpp:1058-1063), and the near-water volume
 * (watersoundupdater.cpp:18-71). Random picks are pinned by
 * membership over seeded rolls, never by one exact roll, except
 * at chance 0/100 where the outcome is roll-independent.
 */
class AmbientMixRulesTest {

    private static final float EPS = 1e-6f;

    private static AmbientMixRules.LoopIds cur() {
        return new AmbientMixRules.LoopIds("ambCur", "rainCur");
    }

    private static AmbientMixRules.LoopIds nxt() {
        return new AmbientMixRules.LoopIds("ambNext", "rainNext");
    }

    @Test
    void normalizeFollowsWeatherCtor() {
        // weather.cpp:215-218: "None" ambient is silence.
        assertEquals(new AmbientMixRules.LoopIds("", "Rain"),
            AmbientMixRules.normalizeLoopIds("None", "Rain", true));
        // weather.cpp:207-212: unset rain under precip defaults to "rain".
        assertEquals(new AmbientMixRules.LoopIds("", "rain"),
            AmbientMixRules.normalizeLoopIds(null, null, true));
        assertEquals(new AmbientMixRules.LoopIds("amb", "rain"),
            AmbientMixRules.normalizeLoopIds("amb", "", true));
        // No precip: no rain voice whatever the key says.
        assertEquals(new AmbientMixRules.LoopIds("amb", ""),
            AmbientMixRules.normalizeLoopIds("amb", "Rain", false));
        assertEquals(new AmbientMixRules.LoopIds("amb", ""),
            AmbientMixRules.normalizeLoopIds("amb", "None", true));
        // Verbatim values (files/openmw.cfg:495 carries a leading-space
        // Blizzard id upstream): kept as-is, misses lookup, stays silent.
        assertEquals(" Blizzard",
            AmbientMixRules.normalizeLoopIds(" Blizzard", null, false).ambientId());
    }

    @Test
    void steadyWeatherPlaysCurrentLoopsAtFullVolume() {
        // calculateResult weather.cpp:1269-1271.
        AmbientMixRules.WeatherDecision d =
            AmbientMixRules.weatherLoops(true, cur(), null, 0.7f, 0.6f);
        assertEquals("ambCur", d.ambientId());
        assertEquals("rainCur", d.rainId());
        assertEquals(1f, d.volume(), EPS);
    }

    @Test
    void interiorStopsBothWeatherLoops() {
        // stopSounds weather.cpp:815-822.
        AmbientMixRules.WeatherDecision d =
            AmbientMixRules.weatherLoops(false, cur(), null, 0f, 0.6f);
        assertEquals("", d.ambientId());
        assertEquals("", d.rainId());
        assertEquals(0f, d.volume(), EPS);
    }

    @Test
    void transitionDipsToSilenceAtThresholdThenSwitches() {
        // calculateTransitionResult weather.cpp:1376-1406 with
        // blend = 1 - mTransitionFactor (weather.cpp:1243).
        AmbientMixRules.WeatherDecision at0 =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0f, 0.6f);
        assertEquals("ambCur", at0.ambientId());
        assertEquals(1f, at0.volume(), EPS);

        AmbientMixRules.WeatherDecision mid =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0.3f, 0.6f);
        assertEquals("ambCur", mid.ambientId());
        assertEquals("rainCur", mid.rainId());
        assertEquals(0.5f, mid.volume(), EPS); // 1 - 0.3/0.6

        AmbientMixRules.WeatherDecision atThreshold =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0.6f, 0.6f);
        assertEquals("ambNext", atThreshold.ambientId());
        assertEquals(0f, atThreshold.volume(), EPS); // (0.6-0.6)/(1-0.6)

        AmbientMixRules.WeatherDecision late =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0.8f, 0.6f);
        assertEquals("ambNext", late.ambientId());
        assertEquals("rainNext", late.rainId());
        assertEquals(0.5f, late.volume(), EPS); // (0.8-0.6)/(1-0.6)

        AmbientMixRules.WeatherDecision done =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 1f, 0.6f);
        assertEquals("ambNext", done.ambientId());
        assertEquals(1f, done.volume(), EPS);
    }

    @Test
    void unsetThresholdFallsBackToHalf() {
        // weather.cpp:1377-1378.
        AmbientMixRules.WeatherDecision d =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0.25f, 0f);
        assertEquals("ambCur", d.ambientId());
        assertEquals(0.5f, d.volume(), EPS); // 1 - 0.25/0.5
        AmbientMixRules.WeatherDecision nan =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 0.25f, Float.NaN);
        assertEquals(0.5f, nan.volume(), EPS);
    }

    @Test
    void weatherFailOpens() {
        // NaN blend reads as the steady current decision.
        AmbientMixRules.WeatherDecision nanBlend =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), Float.NaN, 0.6f);
        assertEquals("ambCur", nanBlend.ambientId());
        assertEquals(1f, nanBlend.volume(), EPS);
        // No current weather at all: silence, no throw.
        AmbientMixRules.WeatherDecision noCur =
            AmbientMixRules.weatherLoops(true, null, nxt(), 0.5f, 0.6f);
        assertEquals("", noCur.ambientId());
        assertEquals(0f, noCur.volume(), EPS);
        // Null ids inside a row read as silence for that voice.
        AmbientMixRules.WeatherDecision nullIds = AmbientMixRules.weatherLoops(true,
            new AmbientMixRules.LoopIds(null, null), null, 0f, 0.6f);
        assertEquals("", nullIds.ambientId());
        assertEquals("", nullIds.rainId());
        // Threshold of 1: the next branch would divide by zero
        // upstream; fail open to silence at full blend.
        AmbientMixRules.WeatherDecision thrOne =
            AmbientMixRules.weatherLoops(true, cur(), nxt(), 1f, 1f);
        assertEquals("ambNext", thrOne.ambientId());
        assertEquals(0f, thrOne.volume(), EPS);
    }

    @Test
    void regionPickHonoursChanceInOrder() {
        // regionsoundselector.cpp:35-39: first passing row wins.
        List<AmbientMixRules.SoundRef> sure = List.of(
            new AmbientMixRules.SoundRef("a", 100));
        for (long seed = 1; seed <= 3; seed++) {
            assertEquals("a", AmbientMixRules.pickRegionSound(sure, new Random(seed)));
        }
        List<AmbientMixRules.SoundRef> second = List.of(
            new AmbientMixRules.SoundRef("a", 0),
            new AmbientMixRules.SoundRef("b", 100));
        assertEquals("b", AmbientMixRules.pickRegionSound(second, new Random(7L)));
        // Chance 0 never passes (roll0to99 < 0 is false).
        assertEquals("", AmbientMixRules.pickRegionSound(
            List.of(new AmbientMixRules.SoundRef("a", 0)), new Random(7L)));
        // A winning row with an empty id returns empty as-is and
        // stops the scan (the pick is returned verbatim upstream).
        assertEquals("", AmbientMixRules.pickRegionSound(List.of(
            new AmbientMixRules.SoundRef("", 100),
            new AmbientMixRules.SoundRef("b", 100)), new Random(7L)));
        assertEquals("", AmbientMixRules.pickRegionSound(null, new Random(7L)));
        assertEquals("", AmbientMixRules.pickRegionSound(List.of(), new Random(7L)));
    }

    @Test
    void regionPickMidChanceStaysInRows() {
        List<AmbientMixRules.SoundRef> rows = List.of(
            new AmbientMixRules.SoundRef("a", 50),
            new AmbientMixRules.SoundRef("b", 100));
        Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < 200; seed++) {
            seen.add(AmbientMixRules.pickRegionSound(rows, new Random(seed)));
        }
        assertTrue(seen.stream().allMatch(s -> s.equals("a") || s.equals("b")));
        // Rolls at or over 50 reach the certain second row.
        assertTrue(seen.contains("b"));
    }

    @Test
    void envDelayRollsBetweenBounds() {
        // regionsoundselector.cpp:25-26.
        assertEquals(2f, AmbientMixRules.nextEnvDelay(2f, 2f, new Random(1L)), EPS);
        assertEquals(3f, AmbientMixRules.nextEnvDelay(1f, 5f, null), EPS);
        // Non-finite bounds fall back to the cfg defaults 1..5.
        assertEquals(3f, AmbientMixRules.nextEnvDelay(Float.NaN, Float.NaN, null), EPS);
        for (long seed = 0; seed < 200; seed++) {
            float d = AmbientMixRules.nextEnvDelay(1f, 5f, new Random(seed));
            assertTrue(d >= 1f && d < 5f, "delay " + d + " out of [1,5)");
        }
    }

    @Test
    void underwaterLoopOnlyWhenUnderwater() {
        // soundmanagerimp.cpp:1060-1063.
        assertEquals("Underwater", AmbientMixRules.underwaterLoop(true));
        assertEquals("", AmbientMixRules.underwaterLoop(false));
    }

    @Test
    void nearWaterGridFractionDoubles() {
        // watersoundupdater.cpp:46-64: points*2/(points*points).
        AmbientMixRules.NearWater half = AmbientMixRules.nearWater(
            true, false, true, 0f, 16, 8, 512f, 1024f, "Water Layer", "Water Layer");
        assertEquals(0.5f, half.volume(), EPS); // 16*2/64
        AmbientMixRules.NearWater full = AmbientMixRules.nearWater(
            true, false, true, 0f, 32, 8, 512f, 1024f, "in", "out");
        assertEquals(1f, full.volume(), EPS);
        assertEquals("out", full.soundId());
        // Over-full grids clamp at 1 (watersoundupdater.cpp:23).
        AmbientMixRules.NearWater over = AmbientMixRules.nearWater(
            true, false, true, 0f, 48, 8, 512f, 1024f, "in", "out");
        assertEquals(1f, over.volume(), EPS); // 48*2/64 = 1.5 clamped
    }

    @Test
    void nearWaterLinearFalloffAndGates() {
        // Single sample point: linear in the tolerance gap
        // (watersoundupdater.cpp:43-44).
        AmbientMixRules.NearWater lin = AmbientMixRules.nearWater(
            true, false, true, 256f, 0, 1, 512f, 1024f, "in", "out");
        assertEquals(0.75f, lin.volume(), EPS); // (1024-256)/1024
        // At or past the tolerance: silent.
        assertEquals(0f, AmbientMixRules.nearWater(
            true, false, true, 1024f, 0, 1, 512f, 1024f, "in", "out").volume(), EPS);
        // Interior uses the indoor tolerance and id
        // (watersoundupdater.cpp:22, 67-68).
        AmbientMixRules.NearWater indoor = AmbientMixRules.nearWater(
            false, false, true, 128f, 0, 8, 512f, 1024f, "in", "out");
        assertEquals("in", indoor.soundId());
        assertEquals(0.75f, indoor.volume(), EPS); // (512-128)/512
        assertEquals(0f, AmbientMixRules.nearWater(
            false, false, true, 512f, 0, 8, 512f, 1024f, "in", "out").volume(), EPS);
        // No cell water: silent (watersoundupdater.cpp:35-36).
        assertEquals(0f, AmbientMixRules.nearWater(
            true, false, false, 0f, 8, 8, 512f, 1024f, "in", "out").volume(), EPS);
        // NaN distance fails open to silence off-water.
        assertEquals(0f, AmbientMixRules.nearWater(
            true, false, true, Float.NaN, 8, 8, 512f, 1024f, "in", "out").volume(), EPS);
    }

    @Test
    void nearWaterDefaultsMatchOpenMwCfg() {
        // files/openmw.cfg:51-52, 55-56 @ f4bec41.
        assertEquals(1000, AmbientMixRules.DEFAULT_NEAR_WATER_RADIUS);
        assertEquals(8, AmbientMixRules.DEFAULT_NEAR_WATER_POINTS);
        assertEquals(512f, AmbientMixRules.DEFAULT_NEAR_WATER_INDOOR_TOLERANCE, EPS);
        assertEquals(1024f, AmbientMixRules.DEFAULT_NEAR_WATER_OUTDOOR_TOLERANCE, EPS);
    }

    @Test
    void nearWaterDistIsAbsoluteWaterLevelGap() {
        // watersoundupdater.cpp:39: abs(waterLevel - pos.z()).
        assertEquals(60f, AmbientMixRules.nearWaterDist(100f, 40f), EPS);
        assertEquals(60f, AmbientMixRules.nearWaterDist(40f, 100f), EPS);
        assertEquals(0f, AmbientMixRules.nearWaterDist(-10f, -10f), EPS);
        // Non-finite propagates; nearWater fail-opens on it.
        assertTrue(Float.isNaN(AmbientMixRules.nearWaterDist(Float.NaN, 0f)));
        assertTrue(Float.isNaN(AmbientMixRules.nearWaterDist(0f, Float.NaN)));
    }

    @Test
    void countSubmergedPointsSamplesRadiusGrid() {
        // watersoundupdater.cpp:46-62: step = radius*2/(points-1),
        // grid listener +/- radius, height < 0 counts. Listener
        // (1000, 2000), radius 100, points 3: step 100, xs and ys
        // at -100/0/+100 offsets.
        // Height = tesX - 1000: only the x=900 column is below 0,
        // 3 samples (one per y).
        assertEquals(3, AmbientMixRules.countSubmergedPoints(
            1000f, 2000f, 100f, 3, (x, y) -> x - 1000f));
        // Height = tesY - 2000: only the y=1900 row, 3 samples.
        assertEquals(3, AmbientMixRules.countSubmergedPoints(
            1000f, 2000f, 100f, 3, (x, y) -> y - 2000f));
        // All below / none below / exactly zero (strict < 0).
        assertEquals(9, AmbientMixRules.countSubmergedPoints(
            1000f, 2000f, 100f, 3, (x, y) -> -1f));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            1000f, 2000f, 100f, 3, (x, y) -> 1f));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            1000f, 2000f, 100f, 3, (x, y) -> 0f));
        // Radius 0 collapses every sample onto the listener.
        assertEquals(16, AmbientMixRules.countSubmergedPoints(
            5f, 6f, 0f, 4, (x, y) -> -5f));
    }

    @Test
    void countSubmergedPointsGuardsAndMissingLand() {
        AmbientMixRules.TerrainHeightAt submerged = (x, y) -> -1f;
        // points <= 1 never reaches the grid upstream (:43-44).
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 100f, 1, submerged));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 100f, 0, submerged));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 100f, -2, submerged));
        // Null sampler and non-finite geometry fail open to 0.
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 100f, 3, null));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            Float.NaN, 0f, 100f, 3, submerged));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, Float.POSITIVE_INFINITY, 100f, 3, submerged));
        assertEquals(0, AmbientMixRules.countSubmergedPoints(
            0f, 0f, Float.NaN, 3, submerged));
        // Missing land: upstream Storage::getHeightAt returns
        // DEFAULT_HEIGHT -2048 (storage.cpp:576, loadland.hpp:77
        // @ f4bec41), below zero, so it counts; the indexed-land
        // sampler here returns NaN for missing land, which counts
        // the same way. Points 2, radius 10 around (0, 0): the
        // y=-10 row is NaN (2 samples), the y=+10 row is dry.
        assertEquals(2, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 10f, 2, (x, y) -> y < 0f ? Float.NaN : 5f));
        assertEquals(4, AmbientMixRules.countSubmergedPoints(
            0f, 0f, 10f, 2, (x, y) -> Float.NaN));
    }

    @Test
    void sampledGridFeedsNearWaterVolume() {
        // Default cfg shape: radius 1000, points 8, step 2000/7.
        // Height = tesX around listener x=0: grid xs are
        // -1000, -714.3, -428.6, -142.9, +142.9, ... so 4 of 8
        // columns are below 0: 32 of 64 points submerged.
        int half = AmbientMixRules.countSubmergedPoints(
            0f, 0f, AmbientMixRules.DEFAULT_NEAR_WATER_RADIUS,
            AmbientMixRules.DEFAULT_NEAR_WATER_POINTS, (x, y) -> x);
        assertEquals(32, half);
        assertEquals(1f, AmbientMixRules.nearWater(
            true, false, true, 0f, half, 8,
            AmbientMixRules.DEFAULT_NEAR_WATER_INDOOR_TOLERANCE,
            AmbientMixRules.DEFAULT_NEAR_WATER_OUTDOOR_TOLERANCE,
            "in", "out").volume(), EPS); // 32*2/64
        // Height = tesX + 500: below 0 only for x < -500, the
        // -1000 and -714.3 columns: 16 of 64 points.
        int quarter = AmbientMixRules.countSubmergedPoints(
            0f, 0f, AmbientMixRules.DEFAULT_NEAR_WATER_RADIUS,
            AmbientMixRules.DEFAULT_NEAR_WATER_POINTS, (x, y) -> x + 500f);
        assertEquals(16, quarter);
        assertEquals(0.5f, AmbientMixRules.nearWater(
            true, false, true, 0f, quarter, 8,
            AmbientMixRules.DEFAULT_NEAR_WATER_INDOOR_TOLERANCE,
            AmbientMixRules.DEFAULT_NEAR_WATER_OUTDOOR_TOLERANCE,
            "in", "out").volume(), EPS); // 16*2/64
    }

    @Test
    void nearWaterUnderwaterIsFullEvenWithoutCellWater() {
        // watersoundupdater.cpp:30-31, checked before hasWater.
        AmbientMixRules.NearWater d = AmbientMixRules.nearWater(
            true, true, false, 9999f, 0, 8, 512f, 1024f, "in", "out");
        assertEquals(1f, d.volume(), EPS);
        assertEquals("out", d.soundId());
    }
}
