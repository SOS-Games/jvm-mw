package io.github.jvmmw.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Calendar clock math, by hand from OpenMW mwworld @ f4bec41. */
class CalendarClockTest {

    // apps/openmw_tests/mwworld/testtimestamp.cpp:11-17 (upstream default (0,0)).
    @Test
    void zeroAddKeepsZero() {
        TimeStamp timeStamp = new TimeStamp(0f, 0);
        timeStamp.addTo(0);
        assertEquals(0, timeStamp.getDay());
        assertEquals(0f, timeStamp.getHour(), 0.0001f);
    }

    // testtimestamp.cpp:19-26: nextafter(24.0, 0.0) stays in day 0, hour < 24, float-equal to 24.
    @Test
    void doubleNextAfter24StaysInDayZero() {
        TimeStamp timeStamp = new TimeStamp(0f, 0);
        timeStamp.addTo(Math.nextAfter(24.0, 0.0));
        assertEquals(0, timeStamp.getDay());
        assertTrue(timeStamp.getHour() < 24);
        assertEquals(24f, timeStamp.getHour(), 1e-4f);
    }

    // testtimestamp.cpp:28-35: nextafter(24.0f, 0.0f) likewise.
    @Test
    void floatNextAfter24StaysInDayZero() {
        TimeStamp timeStamp = new TimeStamp(0f, 0);
        timeStamp.addTo(Math.nextAfter(24.0f, 0.0f));
        assertEquals(0, timeStamp.getDay());
        assertTrue(timeStamp.getHour() < 24);
        assertEquals(24f, timeStamp.getHour(), 1e-4f);
    }

    // testtimestamp.cpp:37-43: 24*42 = 1008 hours = 42 days, remainder 0.
    @Test
    void addsDaysForEach24Hours() {
        TimeStamp timeStamp = new TimeStamp(0f, 0);
        timeStamp.addTo(24.0 * 42);
        assertEquals(42, timeStamp.getDay());
        assertEquals(0f, timeStamp.getHour(), 0.0001f);
    }

    // testtimestamp.cpp:45-51: 24*42+13 = 42 days, remainder 13.
    @Test
    void addsDaysAndRemainderHours() {
        TimeStamp timeStamp = new TimeStamp(0f, 0);
        timeStamp.addTo(24.0 * 42 + 13.0);
        assertEquals(42, timeStamp.getDay());
        assertEquals(13f, timeStamp.getHour(), 0.0001f);
    }

    // testtimestamp.cpp:53-59: (13,42) += 65; 13+65=78, 78/24=3 days rem 6, 42+3=45.
    @Test
    void accumulatesExistingValue() {
        TimeStamp timeStamp = new TimeStamp(13f, 42);
        timeStamp.addTo(24.0 * 2 + 17.0);
        assertEquals(45, timeStamp.getDay());
        assertEquals(6f, timeStamp.getHour(), 0.0001f);
    }

    // testtimestamp.cpp:61-65: negative add throws (runtime_error -> IllegalArgumentException).
    @Test
    void negativeAddThrows() {
        TimeStamp timeStamp = new TimeStamp(13f, 42);
        assertThrows(IllegalArgumentException.class, () -> timeStamp.addTo(-1));
    }

    // duration.hpp:16-20: 49.5/24 = 2 days (trunc), 49.5%24 = 1.5; negative throws.
    @Test
    void durationSplitsDaysAndHours() {
        Duration duration = Duration.fromHours(49.5);
        assertEquals(2, duration.getDays());
        assertEquals(1.5f, duration.getHours(), 0.0001f);
        assertEquals(23.999998f, Duration.MAX_FLOAT_HOUR, 1e-4f);
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class, () -> Duration.fromHours(-1));
        assertEquals("Negative hours is not supported Duration", e.getMessage());
    }

    // timestamp.cpp:17-18: hour 24 and -1 are out of [0,24).
    @Test
    void ctorRejectsHour24AndNegative() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class, () -> new TimeStamp(24f, 0));
        assertEquals("invalid time stamp hour: 24.0", e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new TimeStamp(-1f, 0));
    }

    // timestamp.cpp:120-124 assigns WITHOUT validation, so ESM hour 25 is kept.
    @Test
    void esmCtorDoesNotValidateAndRoundTrips() {
        TimeStamp.EsmTimeStamp esm = new TimeStamp.EsmTimeStamp();
        esm.mHour = 25f;
        esm.mDay = 7;
        TimeStamp timeStamp = new TimeStamp(esm);
        assertEquals(25f, timeStamp.getHour(), 0.0001f);
        assertEquals(7, timeStamp.getDay());
        TimeStamp.EsmTimeStamp back = timeStamp.toEsm();
        assertEquals(25f, back.mHour, 0.0001f);
        assertEquals(7, back.mDay);
    }

    // timestamp.cpp:44-63,80-88: equality, ordering, and both plus orders copy.
    @Test
    void equalsCompareAndPlusCopies() {
        TimeStamp stamp = new TimeStamp(13f, 42);
        assertEquals(stamp, new TimeStamp(13f, 42));
        assertEquals(stamp.hashCode(), new TimeStamp(13f, 42).hashCode());
        assertTrue(stamp.compareTo(new TimeStamp(6f, 45)) < 0);
        assertTrue(stamp.compareTo(stamp) == 0);
        // (13,42) + 65 = (6,45) as in accumulatesExistingValue; original unchanged.
        assertEquals(new TimeStamp(6f, 45), TimeStamp.plus(stamp, 65));
        assertEquals(new TimeStamp(6f, 45), TimeStamp.plus(65, stamp));
        assertEquals(new TimeStamp(13f, 42), stamp);
    }

    // timestamp.cpp:90-110: (6,45)-(13,42): days 3, borrow 24-13+6=17, days 2 -> 17+48=65.
    @Test
    void minusBorrowsADayAndReverses() {
        TimeStamp left = new TimeStamp(6f, 45);
        TimeStamp right = new TimeStamp(13f, 42);
        assertEquals(65.0, TimeStamp.minus(left, right), 0.001);
        assertEquals(-65.0, TimeStamp.minus(right, left), 0.001);
        assertEquals(0.0, TimeStamp.minus(left, left), 0.001);
    }

    // datetimemanager.cpp:146-160: 13+30=43 -> Duration 1d h19 -> setDay(16), daysPassed 42+1=43.
    // getGameTime (hpp:28): (43*24+19)*3600 = 1051*3600 = 3783600.
    @Test
    void setupThenAdvanceTime30() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        manager.advanceTime(30);
        assertEquals(19f, manager.getGameHour(), 0.0001f);
        assertEquals(43, manager.getDaysPassed());
        assertEquals(16, manager.getDay());
        assertEquals(0, manager.getMonth());
        assertEquals(427, manager.getYear());
        assertEquals(30f, manager.getGameTimeScale(), 0.0001f);
        assertEquals(3783600.0, manager.getGameTime(), 0.001);
    }

    // datetimemanager.cpp:79-106: Jan has 31 days, so day 32 -> 32-31=1 in month 1.
    // Dec (month 11) has 31 days, so day 32 -> month 0, day 1, year+1.
    @Test
    void day32RollsMonthAndYear() {
        DateTimeManager january = new DateTimeManager();
        january.setup(13f, 42, 15, 0, 427, 30f);
        january.updateGlobalInt(DateTimeManager.S_DAY, 32);
        assertEquals(1, january.getMonth());
        assertEquals(1, january.getDay());

        DateTimeManager december = new DateTimeManager();
        december.setup(13f, 42, 31, 11, 427, 30f);
        december.updateGlobalInt(DateTimeManager.S_DAY, 32);
        assertEquals(0, december.getMonth());
        assertEquals(1, december.getDay());
        assertEquals(428, december.getYear());
    }

    // datetimemanager.cpp:128-144: Feb has 28 days, so day 31 clamps to 28.
    // Month 25: years 25/12=2, month 25%12=1, year+2, day clamped to 28.
    @Test
    void monthClampsDayAndYears() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 31, 0, 427, 30f);
        manager.updateGlobalInt(DateTimeManager.S_MONTH, 1);
        assertEquals(1, manager.getMonth());
        assertEquals(28, manager.getDay());
        assertEquals(427, manager.getYear());

        DateTimeManager rolled = new DateTimeManager();
        rolled.setup(13f, 42, 31, 0, 427, 30f);
        rolled.updateGlobalInt(DateTimeManager.S_MONTH, 25);
        assertEquals(1, rolled.getMonth());
        assertEquals(28, rolled.getDay());
        assertEquals(429, rolled.getYear());
    }

    // datetimemanager.cpp:146-160: total 13-100=-87; setHour clamps to 0 (:68-69);
    // (int)(-87/24) = -3 (trunc), not > 0, so daysPassed stays 42 and the date is untouched.
    @Test
    void advanceTimeNegativeClampsHourOnly() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        manager.advanceTime(-100);
        assertEquals(0f, manager.getGameHour(), 0.0001f);
        assertEquals(42, manager.getDaysPassed());
        assertEquals(15, manager.getDay());
        assertEquals(0, manager.getMonth());
        assertEquals(427, manager.getYear());
    }

    // datetimemanager.cpp:192-194: (int)32.9f = 32 (trunc), then as January day 32 -> Feb day 1.
    @Test
    void floatDayTruncatesTowardZero() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        manager.updateGlobalFloat(DateTimeManager.S_DAY, 32.9f);
        assertEquals(1, manager.getMonth());
        assertEquals(1, manager.getDay());
    }

    // datetimemanager.cpp:186-240: unknown names fall through every branch (no-op).
    @Test
    void updateGlobalUnknownNameIsNoOp() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        manager.updateGlobalInt("nosuchglobal", 99);
        manager.updateGlobalFloat("nosuchglobal", 99f);
        assertEquals(13f, manager.getGameHour(), 0.0001f);
        assertEquals(42, manager.getDaysPassed());
        assertEquals(15, manager.getDay());
        assertEquals(0, manager.getMonth());
        assertEquals(427, manager.getYear());
    }

    // datetimemanager.hpp:46, cpp:248-253: tags form a set; unpause erases only if found.
    @Test
    void pauseAndUnpauseTags() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 0, 427, 30f);
        manager.pause("menu");
        manager.pause("console");
        manager.pause("menu");
        assertEquals(2, manager.getPausedTags().size());
        assertTrue(manager.getPausedTags().contains("menu"));
        manager.unpause("menu");
        assertEquals(1, manager.getPausedTags().size());
        manager.unpause("menu");
        assertEquals(1, manager.getPausedTags().size());
        manager.setup(13f, 42, 15, 0, 427, 30f);
        assertTrue(manager.getPausedTags().isEmpty());
    }

    // datetimemanager.cpp:108-111,118-126: both stamps mirror the setup fields.
    @Test
    void timeStampAndEpochMirrorFields() {
        DateTimeManager manager = new DateTimeManager();
        manager.setup(13f, 42, 15, 3, 427, 30f);
        TimeStamp stamp = manager.getTimeStamp();
        assertEquals(13f, stamp.getHour(), 0.0001f);
        assertEquals(42, stamp.getDay());
        DateTimeManager.EpochTimeStamp epoch = manager.getEpochTimeStamp();
        assertEquals(13f, epoch.mGameHour, 0.0001f);
        assertEquals(15, epoch.mDay);
        assertEquals(3, epoch.mMonth);
        assertEquals(427, epoch.mYear);
    }

    // datetimemanager.cpp:242-246 (minus the SoundManager call) and hpp:33-38 setters/getters.
    @Test
    void simulationClocksClampAndStore() {
        DateTimeManager manager = new DateTimeManager();
        manager.setSimulationTimeScale(-5f);
        assertEquals(0f, manager.getSimulationTimeScale(), 0.0001f);
        manager.setSimulationTimeScale(2.5f);
        assertEquals(2.5f, manager.getSimulationTimeScale(), 0.0001f);
        manager.setSimulationTime(12.5);
        manager.setRenderingSimulationTime(3.25);
        assertEquals(12.5, manager.getSimulationTime(), 0.001);
        assertEquals(3.25, manager.getRenderingSimulationTime(), 0.001);
    }
}
