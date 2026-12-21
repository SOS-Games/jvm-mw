package io.github.jvmmw.world;

import io.github.jvmmw.render.ClearCycle;

import java.util.Map;

/**
 * Bridge between {@link DateTimeManager} (the calendar clock) and the
 * script-globals maps ({@code Map<String, Float>} keyed by the lowercase
 * {@code DateTimeManager.S_*} names), plus the render-side
 * {@link ClearCycle} hour sync.
 *
 * <p>Upstream {@code DateTimeManager::setup} reads the six globals and
 * {@code advanceTime} writes five of them back
 * ({@code apps/openmw/mwworld/datetimemanager.cpp:53-64,146-160} @ f4bec41);
 * this class performs the same reads/writes against plain maps because no
 * ported {@code Globals} class exists.
 *
 * <p>DIFFERS (disclosed): {@link #writeToMap} also persists {@code timescale}.
 * Upstream persists it through {@code setGameTimeScale ->
 * World::setGlobalFloat} ({@code datetimemanager.cpp:113-116} @ f4bec41) and
 * the Java save header has no timescale field, so the script-globals map is
 * its only persistence here.
 */
public final class CalendarGlobals {

    private CalendarGlobals() {
    }

    /** The six calendar values, in upstream setup read order. */
    public record Snapshot(float gameHour, int daysPassed, int day, int month, int year, float timeScale) {

        // OpenMW apps/openmw/mwworld/datetimemanager.hpp:64-74 @ f4bec41
        public static Snapshot of(DateTimeManager m) {
            return new Snapshot(m.getGameHour(), m.getDaysPassed(), m.getDay(), m.getMonth(), m.getYear(),
                    m.getGameTimeScale());
        }

        // OpenMW apps/openmw/mwworld/datetimemanager.cpp:53-64 @ f4bec41
        public static Snapshot defaults() {
            return new Snapshot(ClearCycle.DEFAULT_HOUR, 0, 1, 0, 0, 30f);
        }
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:53-64 @ f4bec41
    public static DateTimeManager setupFrom(DateTimeManager out, Map<String, Float> overlay,
            Map<String, Float> esmDefaults) {
        return setupFrom(out, overlay, esmDefaults, null);
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:53-64 @ f4bec41
    public static DateTimeManager setupFrom(DateTimeManager out, Map<String, Float> overlay,
            Map<String, Float> esmDefaults, Snapshot headerFallbackOrNull) {
        Snapshot defaults = Snapshot.defaults();

        Float gameHour = valueOrNull(overlay, esmDefaults, DateTimeManager.S_GAME_HOUR);
        Float daysPassed = valueOrNull(overlay, esmDefaults, DateTimeManager.S_DAYS_PASSED);
        Float day = valueOrNull(overlay, esmDefaults, DateTimeManager.S_DAY);
        Float month = valueOrNull(overlay, esmDefaults, DateTimeManager.S_MONTH);
        Float year = valueOrNull(overlay, esmDefaults, DateTimeManager.S_YEAR);
        Float timeScale = valueOrNull(overlay, esmDefaults, DateTimeManager.S_TIME_SCALE);

        out.setup(gameHour != null ? gameHour : headerFallbackOrNull != null
                        ? headerFallbackOrNull.gameHour() : defaults.gameHour(),
                daysPassed != null ? (int) daysPassed.floatValue() : headerFallbackOrNull != null
                        ? headerFallbackOrNull.daysPassed() : defaults.daysPassed(),
                day != null ? (int) day.floatValue() : headerFallbackOrNull != null
                        ? headerFallbackOrNull.day() : defaults.day(),
                month != null ? (int) month.floatValue() : headerFallbackOrNull != null
                        ? headerFallbackOrNull.month() : defaults.month(),
                year != null ? (int) year.floatValue() : headerFallbackOrNull != null
                        ? headerFallbackOrNull.year() : defaults.year(),
                timeScale != null ? timeScale : headerFallbackOrNull != null
                        ? headerFallbackOrNull.timeScale() : defaults.timeScale());
        return out;
    }

    private static Float valueOrNull(Map<String, Float> overlay, Map<String, Float> esmDefaults, String key) {
        if (overlay != null) {
            Float value = overlay.get(key);
            if (value != null) {
                return value;
            }
        }
        if (esmDefaults != null) {
            return esmDefaults.get(key);
        }
        return null;
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:155-159 @ f4bec41
    public static void writeToMap(DateTimeManager m, Map<String, Float> target) {
        if (target == null) {
            return;
        }
        target.put(DateTimeManager.S_GAME_HOUR, m.getGameHour());
        target.put(DateTimeManager.S_DAYS_PASSED, (float) m.getDaysPassed());
        target.put(DateTimeManager.S_DAY, (float) m.getDay());
        target.put(DateTimeManager.S_MONTH, (float) m.getMonth());
        target.put(DateTimeManager.S_YEAR, (float) m.getYear());
        // DIFFERS: upstream persists timescale via setGameTimeScale (:113-116).
        target.put(DateTimeManager.S_TIME_SCALE, m.getGameTimeScale());
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:146-160 @ f4bec41
    public static void advance(DateTimeManager m, ClearCycle cycle, Map<String, Float> globals, double hours) {
        if (m != null) {
            m.advanceTime(hours);
            if (cycle != null) {
                if (hours > 0) {
                    cycle.hoursPassed += (float) hours;
                }
                cycle.hour = m.getGameHour();
                cycle.day = m.getDaysPassed();
            }
            writeToMap(m, globals);
        } else if (cycle != null) {
            cycle.advance((float) hours);
        }
    }

    // OpenMW apps/openmw/mwworld/datetimemanager.cpp:146-160 @ f4bec41
    public static void tick(DateTimeManager m, ClearCycle cycle, Map<String, Float> globals, float dt) {
        if (cycle == null || !cycle.playing) {
            return;
        }
        advance(m, cycle, globals, dt * ClearCycle.PLAY_HOURS_PER_SEC);
    }

    // OpenMW apps/openmw/mwworld/globals.hpp:41-46 @ f4bec41
    public static boolean isCalendarKey(String lowerName) {
        return DateTimeManager.S_GAME_HOUR.equals(lowerName)
                || DateTimeManager.S_DAYS_PASSED.equals(lowerName)
                || DateTimeManager.S_DAY.equals(lowerName)
                || DateTimeManager.S_MONTH.equals(lowerName)
                || DateTimeManager.S_YEAR.equals(lowerName)
                || DateTimeManager.S_TIME_SCALE.equals(lowerName);
    }
}
