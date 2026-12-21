package io.github.jvmmw.render;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * One region's weather roll (apps/openmw/mwworld/weather.cpp:290-357
 * @ f4bec41): ten chances, a lazily picked weather (-1 = unset,
 * upstream invalidWeatherID), cumulative 1..100 pick with Clear
 * fallback when the chances do not sum to 100.
 */
public final class RegionWeather {
    public static final int INVALID = -1;

    private final Random rng;
    private int weather = INVALID;
    private int[] chances;

    public RegionWeather(int[] chances, Random rng) {
        this.chances = copy(chances);
        this.rng = rng;
    }

    public RegionWeather(int weather, int[] chances, Random rng) {
        this.weather = weather;
        this.chances = copy(chances);
        this.rng = rng;
    }

    private static int[] copy(int[] chances) {
        int[] out = new int[WeatherState.WEATHER_COUNT];
        if (chances != null) {
            System.arraycopy(chances, 0, out, 0, Math.min(chances.length, out.length));
        }
        return out;
    }

    public int[] chances() {
        return Arrays.copyOf(chances, chances.length);
    }

    /** Raw stored weather, INVALID when unset (expiry writes this). */
    public int storedWeather() {
        return weather;
    }

    public void setWeather(int weatherId) {
        weather = weatherId;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:309-318 @ f4bec41
    public void setChances(int[] newChances) {
        chances = copy(newChances);
        if (weather < 0 || weather >= chances.length || chances[weather] == 0) {
            chooseNewWeather();
        }
    }

    public void setChances(List<Integer> newChances) {
        int[] folded = new int[WeatherState.WEATHER_COUNT];
        if (newChances != null) {
            for (int i = 0; i < Math.min(newChances.size(), folded.length); i++) {
                int v = newChances.get(i) == null ? 0 : newChances.get(i);
                folded[i] = Math.max(0, Math.min(100, v));
            }
        }
        setChances(folded);
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:325-335 @ f4bec41
    public int getWeather() {
        if (weather == INVALID) {
            chooseNewWeather();
        }
        return weather;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:337-357 @ f4bec41
    public void chooseNewWeather() {
        weather = pick(chances, rng.nextInt(100) + 1);
    }

    /** Cumulative pick for a 1..100 roll; Clear when chances do not cover it. */
    public static int pick(int[] chances, int roll) {
        int sum = 0;
        for (int i = 0; i < chances.length; i++) {
            sum += chances[i];
            if (roll <= sum) {
                return i;
            }
        }
        return WeatherState.CLEAR;
    }
}
