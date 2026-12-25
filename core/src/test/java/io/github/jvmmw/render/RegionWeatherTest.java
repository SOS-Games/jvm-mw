package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Region picks and expiry (batch next30 slice 4), hand-computed from
 * apps/openmw/mwworld/weather.cpp:309-357, 980-986, 1123-1142,
 * 758-770 @ f4bec41: roll 1..100 cumulative with Clear fallback,
 * shared 20 h expiry, teleport snap.
 */
class RegionWeatherTest {

    private static int[] chances(int clear, int cloudy, int overcast) {
        int[] c = new int[10];
        c[0] = clear;
        c[1] = cloudy;
        c[3] = overcast;
        return c;
    }

    @Test
    void pickCumulativeBoundaries() {
        // [70,20,0,10]: roll 70 -> 0, 71 -> 1, 90 -> 1, 91 -> 3, 100 -> 3.
        int[] c = chances(70, 20, 10);
        assertEquals(0, RegionWeather.pick(c, 1));
        assertEquals(0, RegionWeather.pick(c, 70));
        assertEquals(1, RegionWeather.pick(c, 71));
        assertEquals(1, RegionWeather.pick(c, 90));
        assertEquals(3, RegionWeather.pick(c, 91));
        assertEquals(3, RegionWeather.pick(c, 100));
    }

    @Test
    void pickFallsBackToClearWhenSumIsNot100() {
        // Sum 90: roll 95 covers nothing -> Clear (weather.cpp:355-356).
        assertEquals(0, RegionWeather.pick(chances(70, 20, 0), 95));
    }

    @Test
    void setChancesRepicksOnlyWhenUnsupported() {
        RegionWeather region = new RegionWeather(chances(70, 20, 10), new Random(42));
        region.setWeather(WeatherState.OVERCAST);
        // Overcast still supported (10): pick kept.
        region.setChances(chances(60, 20, 20));
        assertEquals(WeatherState.OVERCAST, region.storedWeather());
        // Overcast now 0: re-pick. Random(42) first roll: nextInt(100)
        // sequence from seed 42 starts 30 -> roll 31 -> Clear bucket.
        region.setChances(chances(90, 10, 0));
        assertEquals(WeatherState.CLEAR, region.storedWeather());
    }

    @Test
    void expiryRerollsAfterTwentyGameHours() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(9));
        WeatherRegions regions = new WeatherRegions(state, new Random(9), 20f);
        regions.seed(Map.of("Bitter Coast", chances(0, 0, 100)));
        regions.onPlayerRegion("bitter coast");
        assertTrue(state.inTransition());
        state.update(1000f);
        assertEquals(WeatherState.OVERCAST, state.current());
        // 19.9 h: no expiry, no new transition.
        regions.advanceGameHours(19.9f);
        assertFalse(state.inTransition());
        // +0.2 h crosses 20 (float residue leaves ~1e-4 at exactly
        // 20.0): expire + re-pick queues Overcast again (a no-op
        // transition upstream too), timer restarts near 20.
        regions.advanceGameHours(0.2f);
        assertEquals(WeatherState.OVERCAST, state.current());
        assertTrue(regions.updateTimerHours() > 19f && regions.updateTimerHours() <= 20.001f,
                "timer " + regions.updateTimerHours());
    }

    @Test
    void teleportSnapsWithoutTransition() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(11));
        WeatherRegions regions = new WeatherRegions(state, new Random(11), 20f);
        regions.seed(Map.of(
                "ascadian isles", chances(100, 0, 0),
                "bitter coast", chances(0, 0, 100)));
        regions.onPlayerRegion("ascadian isles");
        state.update(1000f);
        assertEquals(WeatherState.CLEAR, state.current());
        regions.playerTeleported("Bitter Coast");
        assertEquals(WeatherState.OVERCAST, state.current());
        assertFalse(state.inTransition());
        assertEquals(-1, state.next());
        assertEquals("bitter coast", regions.currentRegion());
    }

    @Test
    void changeWeatherAndModRegionFollowCurrentRegion() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(13));
        WeatherRegions regions = new WeatherRegions(state, new Random(13), 20f);
        regions.seed(Map.of("west gash", chances(100, 0, 0)));
        regions.onPlayerRegion("west gash");
        state.update(1000f);
        // Script change on the current region starts a transition.
        regions.changeWeather("West Gash", WeatherState.RAIN);
        assertEquals(WeatherState.RAIN, state.next());
        // Unknown region and out-of-range id are ignored.
        regions.changeWeather("nowhere", WeatherState.SNOW);
        regions.changeWeather("west gash", 99);
        assertEquals(WeatherState.RAIN, state.next());
        // ModRegion dropping Rain support re-picks (Random(13) first
        // roll 24 -> roll 25 -> Clear bucket of [100,...]) and queues.
        regions.modRegion("west gash", List.of(100, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertEquals(WeatherState.CLEAR, state.queued());
    }

    // Slice E: region chances are already ten wide (RegionData WEAT
    // bytes 0..9), so a 100-weight region must pick its type at every
    // roll, including through the WeatherRegions queue path.
    @Test
    void pickCanProduceEverySliceEType() {
        int[] sliceE = {WeatherState.CLOUDY, WeatherState.FOGGY, WeatherState.ASHSTORM,
            WeatherState.BLIGHT, WeatherState.SNOW, WeatherState.BLIZZARD};
        for (int w : sliceE) {
            int[] c = new int[10];
            c[w] = 100;
            assertEquals(w, RegionWeather.pick(c, 1));
            assertEquals(w, RegionWeather.pick(c, 50));
            assertEquals(w, RegionWeather.pick(c, 100));
        }
    }

    @Test
    void regionRollQueuesSliceEWeather() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(23));
        WeatherRegions regions = new WeatherRegions(state, new Random(23), 20f);
        int[] snowOnly = new int[10];
        snowOnly[WeatherState.SNOW] = 100;
        int[] blightOnly = new int[10];
        blightOnly[WeatherState.BLIGHT] = 100;
        regions.seed(Map.of("velothi mountains", snowOnly, "molag mar", blightOnly));
        regions.onPlayerRegion("Velothi Mountains");
        assertEquals(WeatherState.SNOW, state.next());
        regions.playerTeleported("Molag Mar");
        assertEquals(WeatherState.BLIGHT, state.current());
        assertFalse(state.inTransition());
    }

    @Test
    void snapshotRestoreRoundTrip() {
        WeatherState state = new WeatherState(WeatherTable.fromFallback(), new Random(17));
        WeatherRegions regions = new WeatherRegions(state, new Random(17), 20f);
        regions.seed(Map.of("molag mar", chances(50, 0, 50)));
        regions.onPlayerRegion("molag mar");
        List<WeatherRegions.Entry> snap = regions.snapshot();
        WeatherRegions restored = new WeatherRegions(state, new Random(17), 20f);
        restored.restore("molag mar", 7.5f, snap);
        assertEquals("molag mar", restored.currentRegion());
        assertEquals(7.5f, restored.updateTimerHours(), 1e-6f);
        assertEquals(1, restored.regionCount());
        assertTrue(restored.knowsRegion("Molag Mar"));
    }
}
