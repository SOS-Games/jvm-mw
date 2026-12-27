package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BA W3: live per-cell last-respawn state
 * ({@link CellRespawnState}) over the AY rules. Seeded stamps must
 * agree with {@link CellStateRemainderSection#respawnDue}/
 * {@link CellStateRemainderSection#respawnAgeHours} boundary for
 * boundary (720h/month, strict {@code >}); absent/unseeded reads
 * not due fail-open. AY's own rules live in
 * {@link CellStateScalarRulesTest}.
 */
class CellRespawnStateTest {

    private static CellStateRemainders.CellScalars scalars(
            String cellKey, boolean hasRespawn, float respawnHour, int respawnDay) {
        return new CellStateRemainders.CellScalars(cellKey,
            false, 0f, false, 0, hasRespawn, respawnHour, respawnDay,
            false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, List.of());
    }

    private static CellStateRemainders.CellScalars vault() {
        return scalars("I:vault", true, 7.5f, 1234);
    }

    private static CellStateRemainders remainders(CellStateRemainders.CellScalars... cells) {
        return new CellStateRemainders(List.of(), List.of(), List.of(), List.of(cells));
    }

    @Test
    void seedDueStampCycle() {
        CellRespawnState state = new CellRespawnState();
        assertTrue(state.seed("I:vault", vault()));
        assertTrue(state.isSeeded("I:vault"));
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), state.lastStamp("I:vault").orElseThrow());
        // AY boundary: exactly 720h at 1 month is not due; past it is.
        assertFalse(state.isDue("I:vault", 7.5f, 1264, 1));
        assertTrue(state.isDue("I:vault", 7.6f, 1264, 1));
        // Stamp after the respawn pass: no longer due at that instant...
        assertTrue(state.stampNow("I:vault", 7.6f, 1264));
        assertFalse(state.isDue("I:vault", 7.6f, 1264, 1));
        assertFalse(state.isDue("I:vault", 7.6f, 1294, 1));
        // ...and due again one threshold later.
        assertTrue(state.isDue("I:vault", 7.7f, 1294, 1));
    }

    @Test
    void seededDueAgreesWithAyEverywhere() {
        CellRespawnState state = new CellRespawnState();
        state.seed("I:vault", vault());
        float[] hours = {0f, 1.5f, 7.5f, 7.6f, 23.9f};
        int[] days = {1000, 1233, 1234, 1235, 1264, 1324, 99999};
        int[] months = {0, 1, 3};
        for (float hour : hours) {
            for (int day : days) {
                for (int m : months) {
                    assertEquals(
                        CellStateRemainderSection.respawnDue(vault(), hour, day, m),
                        state.isDue("I:vault", hour, day, m),
                        "due hour=" + hour + " day=" + day + " months=" + m);
                }
                assertEquals(
                    CellStateRemainderSection.respawnAgeHours(vault(), hour, day),
                    state.ageHours("I:vault", hour, day));
            }
        }
        // Hour borrow across a day (day 1234 07:30 -> day 1235 01:30 = 18h).
        assertEquals(18.0, state.ageHours("I:vault", 1.5f, 1235).getAsDouble(), 0.0);
        assertEquals(OptionalDouble.empty(), state.ageHours("I:absent", 1.5f, 1235));
    }

    @Test
    void absentAndUnseededAreNeverDue() {
        CellRespawnState state = new CellRespawnState();
        // Unseeded, no fallback scalars: false at every clock/months.
        assertFalse(state.isDue("I:vault", 0f, 99999, 1));
        assertFalse(state.isDue("I:vault", 0f, 99999, 0));
        assertFalse(state.isDue("I:vault", Float.NaN, 99999, 1));
        assertFalse(state.isSeeded("I:vault"));
        assertTrue(state.lastStamp("I:vault").isEmpty());
        // Null / no-RESP seeds store nothing.
        assertFalse(state.seed("I:vault", (CellStateRemainders.CellScalars) null));
        assertFalse(state.seed("I:vault", scalars("I:vault", false, 0f, 0)));
        assertFalse(state.seed("I:vault", (CellStateRemainders) null));
        assertFalse(state.seed("I:vault", remainders(scalars("I:vault", false, 0f, 0))));
        assertFalse(state.isSeeded("I:vault"));
        // Fallback overloads on absent scalars read false too.
        assertFalse(state.isDue("I:vault", (CellStateRemainders.CellScalars) null, 0f, 99999, 0));
        assertFalse(state.isDue("I:vault", (CellStateRemainders) null, 0f, 99999, 0));
        assertFalse(state.isDue("I:vault", remainders(), 0f, 99999, 0));
    }

    @Test
    void reseedWithoutRespawnClearsStamp() {
        CellRespawnState state = new CellRespawnState();
        state.seed("I:vault", vault());
        assertTrue(state.isSeeded("I:vault"));
        assertFalse(state.seed("I:vault", scalars("I:vault", false, 0f, 0)));
        assertFalse(state.isSeeded("I:vault"));
        assertFalse(state.isDue("I:vault", 7.6f, 1264, 1));
        // Re-seed with a fresh stamp replaces it.
        assertTrue(state.seed("I:vault", scalars("I:vault", true, 0f, 2000)));
        assertEquals(new CellRespawnState.Stamp(0f, 2000), state.lastStamp("I:vault").orElseThrow());
    }

    @Test
    void unseededFallsBackSeededWins() {
        CellRespawnState state = new CellRespawnState();
        CellStateRemainders r = remainders(vault());
        // Unseeded: caller's scalars/remainders decide, exactly as AY.
        assertTrue(state.isDue("I:vault", vault(), 7.6f, 1264, 1));
        assertTrue(state.isDue("I:vault", r, 7.6f, 1264, 1));
        assertFalse(state.isDue("I:vault", vault(), 7.5f, 1264, 1));
        assertFalse(state.isDue("I:absent", r, 7.6f, 1264, 1));
        // Consults do not seed.
        assertFalse(state.isSeeded("I:vault"));
        // Seeded: live stamp wins over a contradictory fallback.
        state.seed("I:vault", scalars("I:vault", true, 7.6f, 1264));
        assertFalse(state.isDue("I:vault", vault(), 7.6f, 1264, 1));
        assertFalse(state.isDue("I:vault", r, 7.6f, 1264, 1));
        assertFalse(state.isDue("I:vault", (CellStateRemainders.CellScalars) null, 7.6f, 1264, 1));
    }

    @Test
    void stampNowCreatesAndRejectsInvalidHours() {
        CellRespawnState state = new CellRespawnState();
        assertTrue(state.stampNow("I:new", 3.25f, 500));
        assertTrue(state.isSeeded("I:new"));
        assertEquals(new CellRespawnState.Stamp(3.25f, 500), state.lastStamp("I:new").orElseThrow());
        assertFalse(state.isDue("I:new", 3.25f, 530, 1));
        assertTrue(state.isDue("I:new", 3.26f, 530, 1));
        // Invalid hours store nothing and keep the prior stamp.
        for (float bad : new float[] {Float.NaN, Float.POSITIVE_INFINITY, -1f, 24f, 25f}) {
            assertFalse(state.stampNow("I:new", bad, 999), "hour=" + bad);
            assertEquals(new CellRespawnState.Stamp(3.25f, 500),
                state.lastStamp("I:new").orElseThrow());
        }
        assertFalse(state.stampNow("I:never", Float.NaN, 1));
        assertFalse(state.isSeeded("I:never"));
    }

    @Test
    void cellsAreIndependentAndNullKeyNormalizes() {
        CellRespawnState state = new CellRespawnState();
        state.seed("I:a", scalars("I:a", true, 0f, 100));
        state.seed("E:1,2", scalars("E:1,2", true, 0f, 200));
        assertTrue(state.isDue("I:a", 0f, 131, 1));
        assertFalse(state.isDue("E:1,2", 0f, 131, 1));
        assertTrue(state.stampNow("I:a", 0f, 131));
        assertFalse(state.isDue("I:a", 0f, 131, 1));
        assertEquals(new CellRespawnState.Stamp(0f, 200), state.lastStamp("E:1,2").orElseThrow());
        // Null key reads as "" (scalarsFor convention), for every op.
        assertTrue(state.seed(null, vault()));
        assertTrue(state.isSeeded(""));
        assertTrue(state.isSeeded(null));
        assertTrue(state.isDue(null, 7.6f, 1264, 1));
        assertTrue(state.isDue("", vault(), 7.6f, 1264, 1));
    }

    @Test
    void seedViaRemainders() {
        CellRespawnState state = new CellRespawnState();
        assertTrue(state.seed("I:vault", remainders(vault())));
        assertEquals(new CellRespawnState.Stamp(7.5f, 1234), state.lastStamp("I:vault").orElseThrow());
        assertFalse(state.seed("I:absent", remainders(vault())));
        assertFalse(state.isSeeded("I:absent"));
    }
}
