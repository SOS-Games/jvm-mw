package io.github.jvmmw.render;

/**
 * Weather transition state (apps/openmw/mwworld/weather.cpp:1156-1230
 * @ f4bec41): current/next/queued indices with a real-seconds factor
 * that starts at 1.0 when a transition begins and counts down by the
 * next weather's Transition_Delta. {@link #blendFactor()} is
 * {@code 1 - factor}: 0 shows the current weather, 1 the next. Types
 * are vector indices in addWeather order (weather.cpp:655-667
 * @ f4bec41); there is no enum upstream.
 */
public final class WeatherState {
    public static final int CLEAR = 0;
    public static final int CLOUDY = 1;
    public static final int FOGGY = 2;
    public static final int OVERCAST = 3;
    public static final int RAIN = 4;
    public static final int THUNDERSTORM = 5;
    public static final int ASHSTORM = 6;
    public static final int BLIGHT = 7;
    public static final int SNOW = 8;
    public static final int BLIZZARD = 9;
    public static final int WEATHER_COUNT = 10;

    public static final String[] NAMES = {
        "Clear", "Cloudy", "Foggy", "Overcast", "Rain",
        "Thunderstorm", "Ashstorm", "Blight", "Snow", "Blizzard"};

    private final WeatherTable table;
    private int current = CLEAR;
    private int next = -1;
    private int queued = -1;
    /** 1 at transition start, 0 when fully on the next weather (idle: 0). */
    private float factor;
    private final java.util.Random rng;
    /** Per-weather flash envelopes (upstream mFlashBrightness per Weather). */
    private final Thunder[] thunders = new Thunder[WEATHER_COUNT];
    private java.util.function.Consumer<String> thunderListener;
    private float currentWind;
    private float nextWind;
    private float windSpeed;
    private float flash;

    public WeatherState(WeatherTable table) {
        this(table, new java.util.Random());
    }

    public WeatherState(WeatherTable table, java.util.Random rng) {
        this.table = table;
        this.rng = rng;
        for (int i = 0; i < WEATHER_COUNT; i++) {
            thunders[i] = new Thunder(table.row(i));
        }
    }

    /** Shared roll source (upstream world prng); region picks draw from it too. */
    public java.util.Random rng() {
        return rng;
    }

    /** Thunder sound hook: receives the striking weather's sound record id. */
    public void setThunderListener(java.util.function.Consumer<String> listener) {
        this.thunderListener = listener;
    }

    /** Summed flash term of the last {@link #updateThunder} call. */
    public float flash() {
        return flash;
    }

    /** Blended wind speed of the last {@link #stepWind} call. */
    public float windSpeed() {
        return windSpeed;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:772-786 @ f4bec41
    private float calculateWindSpeed(int weatherId, float speed) {
        WeatherTable.Row row = table.row(weatherId);
        float targetSpeed = Math.min(8f * row.windSpeed, 70f);
        if (speed == 0f) {
            speed = targetSpeed;
        }
        float multiplier = row.usingPrecip ? 0.5f : 1f;
        float updated = (rng.nextFloat() - 0.5f) * multiplier * targetSpeed + speed;
        if (updated > 0.5f * targetSpeed && updated < 2f * targetSpeed) {
            speed = updated;
        }
        return speed;
    }

    /** One wind-walk step (upstream inside calculateResult/TransitionResult). */
    public void stepWind() {
        if (next < 0) {
            currentWind = calculateWindSpeed(current, currentWind);
            windSpeed = currentWind;
        } else {
            currentWind = calculateWindSpeed(current, currentWind);
            nextWind = calculateWindSpeed(next, nextWind);
            float blend = blendFactor();
            windSpeed = currentWind + (nextWind - currentWind) * blend;
        }
    }

    /**
     * Runs thunder for both transition participants and sums the
     * flashes (weather.cpp:1234-1254 @ f4bec41). Ratios: current runs
     * at the transition factor, next at 1-factor; idle runs at 1.
     */
    public float updateThunder(float elapsedSeconds) {
        if (next < 0) {
            flash = thunders[current].update(elapsedSeconds, 1f, rng, d -> strikeSound(current, d));
        } else {
            float cur = thunders[current].update(elapsedSeconds, factor, rng, d -> strikeSound(current, d));
            float nxt = thunders[next].update(elapsedSeconds, 1f - factor, rng, d -> strikeSound(next, d));
            flash = cur + nxt;
        }
        return flash;
    }

    private void strikeSound(int weather, int distance) {
        if (thunderListener == null) {
            return;
        }
        String[] ids = table.row(weather).thunderSoundIds;
        if (distance >= 0 && distance < ids.length) {
            thunderListener.accept(ids[distance]);
        }
    }

    /**
     * Precipitation amount (weather.cpp:1272 idle, 1376-1412
     * transition @ f4bec41): hard parameter switch at the next
     * weather's Rain_Threshold (0.5 when unset), alpha ramps across it.
     */
    public float precipitationAlpha() {
        if (next < 0) {
            return 1f;
        }
        float threshold = table.row(next).rainThreshold;
        if (threshold <= 0f) {
            threshold = 0.5f;
        }
        if (factor < threshold) {
            return 1f - factor / threshold;
        }
        return (factor - threshold) / (1f - threshold);
    }

    /** Weather supplying the precipitation parameters right now. */
    public int precipSource() {
        if (next < 0) {
            return current;
        }
        float threshold = table.row(next).rainThreshold;
        if (threshold <= 0f) {
            threshold = 0.5f;
        }
        return factor < threshold ? current : next;
    }

    public WeatherTable table() {
        return table;
    }

    public int current() {
        return current;
    }

    public int next() {
        return next;
    }

    public int queued() {
        return queued;
    }

    public float factor() {
        return factor;
    }

    public boolean inTransition() {
        return next >= 0;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:1201-1207 @ f4bec41
    public void forceWeather(int target) {
        current = clamp(target);
        next = -1;
        queued = -1;
        factor = 0f;
    }

    // OpenMW apps/openmw/mwworld/weather.cpp:1214-1230 @ f4bec41
    public void queueWeather(int target) {
        target = clamp(target);
        if (next < 0) {
            if (target != current) {
                next = target;
                factor = 1f;
            }
        } else if (target != next) {
            queued = target;
        }
    }

    /**
     * Advances the transition by real seconds
     * (weather.cpp:1160-1182 @ f4bec41, leftover carried into a queued
     * transition). Returns true when a promotion happened.
     */
    public boolean update(float realSeconds) {
        if (next < 0 || realSeconds <= 0f) {
            return false;
        }
        boolean promoted = false;
        float remaining = realSeconds;
        while (next >= 0 && remaining > 0f) {
            float delta = table.transitionDelta(next);
            if (delta <= 0f) {
                delta = 0.015f;
            }
            float need = factor / delta;
            if (remaining < need) {
                factor -= remaining * delta;
                remaining = 0f;
            } else {
                remaining -= need;
                current = next;
                next = queued;
                queued = -1;
                factor = next >= 0 ? 1f : 0f;
                promoted = true;
            }
        }
        return promoted;
    }

    /** 0 = fully current weather, 1 = fully next (1 while idle). */
    public float blendFactor() {
        return next >= 0 ? 1f - factor : 1f;
    }

    /**
     * Clouds blend faster than the rest (weather.cpp:228-232,1353
     * @ f4bec41): transition factor over the next weather's
     * Clouds_Maximum_Percent, clamped to 1.
     */
    public float cloudBlend() {
        int to = next >= 0 ? next : current;
        float max = table.cloudsMaximum(to);
        float blend = blendFactor();
        if (max <= 0f) {
            return blend;
        }
        return Math.min(1f, blend / max);
    }

    /**
     * Fast-forward (weather.cpp:1184-1198 @ f4bec41): the queued
     * weather wins, else the next; both slots clear. Used after
     * wait/rest/travel time jumps.
     */
    public void fastForward() {
        if (queued >= 0) {
            current = queued;
        } else if (next >= 0) {
            current = next;
        }
        next = -1;
        queued = -1;
        factor = 0f;
    }

    /** Save/load restore (batch next30 slice 4, save v11). */
    public void restoreState(int currentWeather, int nextWeather, int queuedWeather, float factorValue) {
        current = clamp(currentWeather);
        next = nextWeather < 0 ? -1 : clamp(nextWeather);
        queued = queuedWeather < 0 ? -1 : clamp(queuedWeather);
        factor = factorValue;
    }

    public void setThunderFlash(int weather, float value) {
        if (weather >= 0 && weather < WEATHER_COUNT) {
            thunders[weather].setFlash(value);
        }
    }

    public float thunderFlash(int weather) {
        return weather >= 0 && weather < WEATHER_COUNT ? thunders[weather].flash() : 0f;
    }

    public void setWindState(float currentWalk, float nextWalk) {
        currentWind = currentWalk;
        nextWind = nextWalk;
        windSpeed = currentWalk;
    }

    public float currentWindWalk() {
        return currentWind;
    }

    public float nextWindWalk() {
        return nextWind;
    }

    private static int clamp(int weather) {
        return Math.max(0, Math.min(WEATHER_COUNT - 1, weather));
    }
}
