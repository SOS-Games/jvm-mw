package io.github.jvmmw.render;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Regional weather table (apps/openmw/mwworld/weather.cpp:607-675,
 * 740-802, 1123-1154 @ f4bec41): one {@link RegionWeather} per REGN,
 * a shared game-hour expiry timer (Weather_Hours_Between_Weather_
 * Changes, default 20), smooth transitions on region change while
 * walking, and an instant snap on teleport. Keys are lowercase
 * region ids; the empty string means no current region.
 */
public final class WeatherRegions {
    public static final float DEFAULT_HOURS_BETWEEN = 20f;

    /** Save snapshot entry (batch next30 slice 4, save v11). */
    public record Entry(String id, int weather, int[] chances) {
    }

    private final WeatherState weather;
    private final Random rng;
    private final float hoursBetween;
    private final Map<String, RegionWeather> regions = new LinkedHashMap<>();
    private String currentRegion = "";
    private final Map<String, String> sleepLists = new LinkedHashMap<>();
    private float updateTimerHours;
    private float timePassedHours;

    public WeatherRegions(WeatherState weather, Random rng, float hoursBetween) {
        this.weather = weather;
        this.rng = rng;
        this.hoursBetween = hoursBetween > 0f ? hoursBetween : DEFAULT_HOURS_BETWEEN;
        this.updateTimerHours = this.hoursBetween;
    }

    private static String key(String regionId) {
        return regionId == null ? "" : regionId.toLowerCase(Locale.ROOT);
    }

    /** Adds any missing regions (ESM chances); existing state wins. */
    public void seed(Map<String, int[]> chancesByRegion) {
        if (chancesByRegion == null) {
            return;
        }
        for (Map.Entry<String, int[]> e : chancesByRegion.entrySet()) {
            regions.putIfAbsent(key(e.getKey()), new RegionWeather(e.getValue(), rng));
        }
    }

    /** Adds region sleep-list ids (BNAM); existing entries win. */
    public void seedSleepLists(Map<String, String> sleepListByRegion) {
        if (sleepListByRegion == null) {
            return;
        }
        for (Map.Entry<String, String> e : sleepListByRegion.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                sleepLists.putIfAbsent(key(e.getKey()), e.getValue());
            }
        }
    }

    /** Sleep creature-list id for a region, or "" when it has none. */
    public String sleepListFor(String regionId) {
        String list = sleepLists.get(key(regionId));
        return list == null ? "" : list;
    }

    public boolean knowsRegion(String regionId) {
        return regions.containsKey(key(regionId));
    }

    public String currentRegion() {
        return currentRegion;
    }

    public float updateTimerHours() {
        return updateTimerHours;
    }

    public int regionCount() {
        return regions.size();
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:1110-1121 @ f4bec41
    private void regionalWeatherChanged(String regionKey) {
        if (regionKey.equals(currentRegion)) {
            RegionWeather region = regions.get(regionKey);
            if (region != null) {
                weather.queueWeather(region.getWeather());
            }
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:718-736 @ f4bec41
    public void changeWeather(String regionId, int weatherId) {
        if (weatherId < 0 || weatherId >= WeatherState.WEATHER_COUNT) {
            return;
        }
        String k = key(regionId);
        RegionWeather region = regions.get(k);
        if (region != null) {
            region.setWeather(weatherId);
            regionalWeatherChanged(k);
        }
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:740-756 @ f4bec41
    public void modRegion(String regionId, List<Integer> chances) {
        String k = key(regionId);
        RegionWeather region = regions.get(k);
        if (region != null) {
            region.setChances(chances);
            regionalWeatherChanged(k);
        }
    }

    /**
     * Walking region change (weather.cpp:1144-1154 + 795-802 @
     * f4bec41): tracks the player's region and queues its weather.
     * Unknown or empty regions only update the tracked key.
     */
    public void onPlayerRegion(String regionId) {
        String k = key(regionId);
        if (!k.isEmpty() && !k.equals(currentRegion)) {
            currentRegion = k;
            RegionWeather region = regions.get(k);
            if (region != null) {
                weather.queueWeather(region.getWeather());
            }
        }
    }

    /** Sets the tracked region without touching weather (save load). */
    public void setCurrentRegionQuiet(String regionId) {
        currentRegion = key(regionId);
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:758-770 @ f4bec41
    public void playerTeleported(String regionId) {
        String k = key(regionId);
        RegionWeather region = regions.get(k);
        if (region != null && !k.equals(currentRegion)) {
            currentRegion = k;
            weather.forceWeather(region.getWeather());
        }
    }

    /**
     * Game-clock advance (weather.cpp:980-986, 1123-1142 @ f4bec41):
     * accumulates passed hours, expires every region together when
     * the shared timer runs out, then queues the current region's
     * fresh pick. One expiry step per call, as upstream.
     */
    public void advanceGameHours(float hours) {
        if (hours > 0f) {
            timePassedHours += hours;
        }
        updateTimerHours -= timePassedHours;
        timePassedHours = 0f;
        if (updateTimerHours <= 0f) {
            for (RegionWeather region : regions.values()) {
                region.setWeather(RegionWeather.INVALID);
            }
            updateTimerHours += hoursBetween;
            RegionWeather current = regions.get(currentRegion);
            if (current != null) {
                weather.queueWeather(current.getWeather());
            }
        }
    }

    /** Save snapshot rows, in seed order. */
    public List<Entry> snapshot() {
        List<Entry> out = new ArrayList<>(regions.size());
        for (Map.Entry<String, RegionWeather> e : regions.entrySet()) {
            RegionWeather r = e.getValue();
            out.add(new Entry(e.getKey(), r.storedWeather(), r.chances()));
        }
        return out;
    }

    /** Restores a save snapshot wholesale (replaces seeded regions). */
    public void restore(String restoredRegion, float timerHours, List<Entry> entries) {
        regions.clear();
        if (entries != null) {
            for (Entry e : entries) {
                regions.put(key(e.id()), new RegionWeather(e.weather(), e.chances(), rng));
            }
        }
        currentRegion = key(restoredRegion);
        updateTimerHours = timerHours;
        timePassedHours = 0f;
    }
}
