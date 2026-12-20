package io.github.jvmmw.world;

import io.github.jvmmw.render.ClearCycle;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CalendarGlobals bridge, hand-computed from datetimemanager.cpp:53-64/:146-160 @ f4bec41. */
class CalendarGlobalsTest {

    // cpp:53-64 with no key anywhere: defaults (13f, 0, 1, 0, 0, 30f).
    @Test
    void setupFromEmptyMapsUsesDefaults() {
        DateTimeManager manager = new DateTimeManager();
        DateTimeManager out = CalendarGlobals.setupFrom(manager, Map.of(), Map.of());
        assertSame(manager, out);
        assertEquals(new CalendarGlobals.Snapshot(13f, 0, 1, 0, 0, 30f), CalendarGlobals.Snapshot.defaults());
        assertEquals(13f, manager.getGameHour(), 0.0001f);
        assertEquals(0, manager.getDaysPassed());
        assertEquals(1, manager.getDay());
        assertEquals(0, manager.getMonth());
        assertEquals(0, manager.getYear());
        assertEquals(30f, manager.getGameTimeScale(), 0.0001f);

        // Null maps read as empty.
        DateTimeManager fromNulls = CalendarGlobals.setupFrom(new DateTimeManager(), null, null);
        assertEquals(13f, fromNulls.getGameHour(), 0.0001f);
        assertEquals(30f, fromNulls.getGameTimeScale(), 0.0001f);
    }

    // cpp:53-64: ESM supplies every key; an overlay entry wins per key only.
    @Test
    void setupFromEsmThenOverlayWinsPerKey() {
        Map<String, Float> esm = new HashMap<>();
        esm.put(DateTimeManager.S_GAME_HOUR, 9f);
        esm.put(DateTimeManager.S_DAYS_PASSED, 5f);
        esm.put(DateTimeManager.S_DAY, 3f);
        esm.put(DateTimeManager.S_MONTH, 2f);
        esm.put(DateTimeManager.S_YEAR, 400f);
        esm.put(DateTimeManager.S_TIME_SCALE, 25f);

        DateTimeManager fromEsm = CalendarGlobals.setupFrom(new DateTimeManager(), Map.of(), esm);
        assertEquals(9f, fromEsm.getGameHour(), 0.0001f);
        assertEquals(5, fromEsm.getDaysPassed());
        assertEquals(3, fromEsm.getDay());
        assertEquals(2, fromEsm.getMonth());
        assertEquals(400, fromEsm.getYear());
        assertEquals(25f, fromEsm.getGameTimeScale(), 0.0001f);

        DateTimeManager fromOverlay = CalendarGlobals.setupFrom(new DateTimeManager(),
                Map.of(DateTimeManager.S_GAME_HOUR, 20f), esm);
        assertEquals(20f, fromOverlay.getGameHour(), 0.0001f);
        assertEquals(5, fromOverlay.getDaysPassed());
        assertEquals(3, fromOverlay.getDay());
        assertEquals(2, fromOverlay.getMonth());
        assertEquals(400, fromOverlay.getYear());
        assertEquals(25f, fromOverlay.getGameTimeScale(), 0.0001f);
    }

    // cpp:146-160: 13+30=43 -> Duration 1d h19 -> setDay(16), daysPassed 42+1=43
    // (mirror CalendarClockTest setupThenAdvanceTime30); write-back puts all 6 keys.
    @Test
    void advanceThirtyHoursWritesAllSixGlobals() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        Map<String, Float> globals = new HashMap<>();

        CalendarGlobals.advance(manager, new ClearCycle(), globals, 30.0);

        assertEquals(19f, manager.getGameHour(), 0.0001f);
        assertEquals(43, manager.getDaysPassed());
        assertEquals(16, manager.getDay());
        assertEquals(0, manager.getMonth());
        assertEquals(427, manager.getYear());
        assertEquals(19f, globals.get(DateTimeManager.S_GAME_HOUR), 0.0001f);
        assertEquals(43f, globals.get(DateTimeManager.S_DAYS_PASSED), 0.0001f);
        assertEquals(16f, globals.get(DateTimeManager.S_DAY), 0.0001f);
        assertEquals(0f, globals.get(DateTimeManager.S_MONTH), 0.0001f);
        assertEquals(427f, globals.get(DateTimeManager.S_YEAR), 0.0001f);
        assertEquals(30f, globals.get(DateTimeManager.S_TIME_SCALE), 0.0001f);
        assertEquals(6, globals.size());
    }

    // Cycle sync on the same advance: absolute hour from the manager, +30 hoursPassed.
    @Test
    void advanceSyncsCycleHourAndHoursPassed() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        ClearCycle cycle = new ClearCycle();

        CalendarGlobals.advance(manager, cycle, new HashMap<>(), 30.0);

        assertEquals(19f, cycle.hour, 0.0001f);
        assertEquals(30f, cycle.hoursPassed, 0.0001f);
    }

    // cpp:146-160 asymmetry: 0.1-0.25=-0.15; setHour clamps to 0 (:68-69);
    // (int)(-0.15/24)=0, not > 0, so daysPassed is unchanged; hoursPassed untouched.
    @Test
    void negativeAdvanceClampsHourOnly() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(0.1f, 42, 15, 0, 427, 30f);
        ClearCycle cycle = new ClearCycle();
        cycle.hoursPassed = 5f;

        CalendarGlobals.advance(manager, cycle, new HashMap<>(), -0.25);

        assertEquals(0f, manager.getGameHour(), 0.0001f);
        assertEquals(42, manager.getDaysPassed());
        assertEquals(15, manager.getDay());
        assertEquals(0f, cycle.hour, 0.0001f);
        assertEquals(5f, cycle.hoursPassed, 0.0001f);
    }

    // writeToMap -> setupFrom round-trip restores every manager field.
    @Test
    void writeToMapSetupFromRoundTrip() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 3, 427, 30f);
        Map<String, Float> globals = new HashMap<>();
        CalendarGlobals.writeToMap(manager, globals);
        CalendarGlobals.writeToMap(manager, null);

        DateTimeManager restored = CalendarGlobals.setupFrom(new DateTimeManager(), globals, Map.of());

        assertEquals(CalendarGlobals.Snapshot.of(manager), CalendarGlobals.Snapshot.of(restored));
        assertEquals(13f, restored.getGameHour(), 0.0001f);
        assertEquals(42, restored.getDaysPassed());
        assertEquals(15, restored.getDay());
        assertEquals(3, restored.getMonth());
        assertEquals(427, restored.getYear());
        assertEquals(30f, restored.getGameTimeScale(), 0.0001f);
    }

    // Header fallback fills only keys absent from both overlay and ESM.
    @Test
    void headerFallbackUsedOnlyWhenOverlayAndEsmLackKey() {
        CalendarGlobals.Snapshot header = new CalendarGlobals.Snapshot(8f, 11, 12, 3, 500, 44f);
        Map<String, Float> overlay = Map.of(DateTimeManager.S_DAY, 20f);
        Map<String, Float> esm = Map.of(DateTimeManager.S_GAME_HOUR, 7f);

        DateTimeManager manager = CalendarGlobals.setupFrom(new DateTimeManager(), overlay, esm, header);

        assertEquals(7f, manager.getGameHour(), 0.0001f);
        assertEquals(11, manager.getDaysPassed());
        assertEquals(20, manager.getDay());
        assertEquals(3, manager.getMonth());
        assertEquals(500, manager.getYear());
        assertEquals(44f, manager.getGameTimeScale(), 0.0001f);
    }

    // tick: no-op unless playing; playing advances dt*PLAY_HOURS_PER_SEC (1f).
    @Test
    void tickNoOpWhenNotPlayingAdvancesWhenPlaying() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        ClearCycle cycle = new ClearCycle();
        Map<String, Float> globals = new HashMap<>();

        CalendarGlobals.tick(manager, cycle, globals, 2f);
        assertEquals(13f, manager.getGameHour(), 0.0001f);
        assertEquals(13f, cycle.hour, 0.0001f);
        assertEquals(0f, cycle.hoursPassed, 0.0001f);
        assertTrue(globals.isEmpty());

        cycle.playing = true;
        CalendarGlobals.tick(manager, cycle, globals, 2f);
        assertEquals(15f, manager.getGameHour(), 0.0001f);
        assertEquals(15f, cycle.hour, 0.0001f);
        assertEquals(2f, cycle.hoursPassed, 0.0001f);
        assertEquals(15f, globals.get(DateTimeManager.S_GAME_HOUR), 0.0001f);
    }

    // Null manager falls back to the cycle alone (legacy Lua-adapter path).
    @Test
    void advanceWithoutManagerMovesCycleOnly() {
        ClearCycle cycle = new ClearCycle();

        CalendarGlobals.advance(null, cycle, null, 1.5);

        assertEquals(14.5f, cycle.hour, 0.0001f);
        assertEquals(1.5f, cycle.hoursPassed, 0.0001f);
    }

    // globals.hpp:41-46: exactly the six S_* names (already lowercase).
    @Test
    void isCalendarKeyMatchesSixGlobals() {
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_GAME_HOUR));
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_DAYS_PASSED));
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_DAY));
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_MONTH));
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_YEAR));
        assertTrue(CalendarGlobals.isCalendarKey(DateTimeManager.S_TIME_SCALE));
        assertFalse(CalendarGlobals.isCalendarKey("chargenstate"));
        assertFalse(CalendarGlobals.isCalendarKey("GameHour"));
        assertFalse(CalendarGlobals.isCalendarKey(""));
        assertFalse(CalendarGlobals.isCalendarKey(null));
    }
}
