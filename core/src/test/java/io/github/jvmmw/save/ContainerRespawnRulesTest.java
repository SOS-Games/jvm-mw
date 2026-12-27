package io.github.jvmmw.save;

import io.github.jvmmw.esm.EsmObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch BD W1: pure container-respawn decisions
 * ({@link ContainerRespawnRules}) over BA's live stamp. Due
 * reads must agree with {@link CellStateRemainderSection}
 * boundary for boundary (720h/month, strict {@code >}); the
 * reset plan is the template verbatim for respawn-flagged
 * containers only; absent/unseeded/null reads no-op fail-open.
 */
class ContainerRespawnRulesTest {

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

    private static EsmObject.ContItem item(String id, int count) {
        return new EsmObject.ContItem(id, count);
    }

    @Test
    void dueBoundariesAgreeWithAy() {
        CellRespawnState state = new CellRespawnState();
        state.seed("I:vault", vault());
        float[] hours = {0f, 1.5f, 7.5f, 7.6f, 23.9f};
        int[] days = {1000, 1234, 1235, 1264, 1324, 99999};
        int[] months = {0, 1, 4};
        for (float hour : hours) {
            for (int day : days) {
                for (int m : months) {
                    boolean ay = CellStateRemainderSection.respawnDue(vault(), hour, day, m);
                    assertEquals(ay,
                        ContainerRespawnRules.shouldRespawn(state, "I:vault", hour, day, m),
                        "hour=" + hour + " day=" + day + " months=" + m);
                    assertEquals(ay,
                        ContainerRespawnRules.shouldRespawn(state, "I:vault", vault(), hour, day, m),
                        "fallback hour=" + hour + " day=" + day + " months=" + m);
                    assertEquals(ay,
                        ContainerRespawnRules.shouldRespawn(
                            state, "I:vault", remainders(vault()), hour, day, m),
                        "remainders hour=" + hour + " day=" + day + " months=" + m);
                }
            }
        }
        // Strict >: exactly 720h at 1 month is not due.
        assertFalse(ContainerRespawnRules.shouldRespawn(state, "I:vault", 7.5f, 1264, 1));
        assertTrue(ContainerRespawnRules.shouldRespawn(state, "I:vault", 7.6f, 1264, 1));
    }

    @Test
    void absentUnseededAndNullNeverRespawn() {
        CellRespawnState state = new CellRespawnState();
        assertFalse(ContainerRespawnRules.shouldRespawn(null, "I:vault", 0f, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(state, "I:vault", 0f, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(state, "I:vault", Float.NaN, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(
            state, "I:vault", (CellStateRemainders.CellScalars) null, 0f, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(
            state, "I:vault", (CellStateRemainders) null, 0f, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(
            state, "I:vault", scalars("I:vault", false, 0f, 0), 0f, 99999, 0));
        assertFalse(ContainerRespawnRules.shouldRespawn(
            null, "I:vault", remainders(vault()), 7.6f, 1264, 1));
        // Unseeded + caller scalars decide, exactly as BA/AY.
        assertTrue(ContainerRespawnRules.shouldRespawn(state, "I:vault", vault(), 7.6f, 1264, 1));
        assertTrue(ContainerRespawnRules.shouldRespawn(
            state, "I:vault", remainders(vault()), 7.6f, 1264, 1));
        assertFalse(state.isSeeded("I:vault"));
    }

    @Test
    void respawnFlagGate() {
        assertEquals(2, ContainerRespawnRules.CONT_RESPAWN);
        assertTrue(ContainerRespawnRules.isRespawnFlagged(2));
        assertTrue(ContainerRespawnRules.isRespawnFlagged(3));
        assertFalse(ContainerRespawnRules.isRespawnFlagged(0));
        assertFalse(ContainerRespawnRules.isRespawnFlagged(1));
        assertFalse(ContainerRespawnRules.isRespawnFlagged(8));
        EsmObject cont = new EsmObject();
        cont.containerFlags = 2;
        assertTrue(ContainerRespawnRules.isRespawnFlagged(cont));
        cont.containerFlags = 1;
        assertFalse(ContainerRespawnRules.isRespawnFlagged(cont));
        assertFalse(ContainerRespawnRules.isRespawnFlagged((EsmObject) null));
    }

    @Test
    void resetPlanIsTemplateVerbatimCopies() {
        List<EsmObject.ContItem> template = new ArrayList<>(
            List.of(item("gold_001", 50), item("iron_dagger", 1), item("gold_001", 3)));
        List<EsmObject.ContItem> plan = ContainerRespawnRules.resetPlan(template);
        assertEquals(3, plan.size());
        for (int i = 0; i < template.size(); i++) {
            assertEquals(template.get(i).item, plan.get(i).item);
            assertEquals(template.get(i).count, plan.get(i).count);
            assertNotSame(template.get(i), plan.get(i));
        }
        // Later edits to either side do not alias the other.
        template.remove(0);
        assertEquals(3, plan.size());
        // Null template / null entries plan nothing for those rows.
        assertTrue(ContainerRespawnRules.resetPlan(null).isEmpty());
        assertTrue(ContainerRespawnRules.resetPlan(List.of()).isEmpty());
        List<EsmObject.ContItem> withNull = new ArrayList<>();
        withNull.add(item("misc_x", 2));
        withNull.add(null);
        List<EsmObject.ContItem> sparse = ContainerRespawnRules.resetPlan(withNull);
        assertEquals(1, sparse.size());
        assertEquals("misc_x", sparse.get(0).item);
        assertEquals(2, sparse.get(0).count);
    }

    @Test
    void resetPlanForGatesOnFlagOnly() {
        List<EsmObject.ContItem> template = List.of(item("gold_001", 10));
        assertEquals(1, ContainerRespawnRules.resetPlanFor(2, template).size());
        assertEquals(1, ContainerRespawnRules.resetPlanFor(3, template).size());
        assertTrue(ContainerRespawnRules.resetPlanFor(0, template).isEmpty());
        assertTrue(ContainerRespawnRules.resetPlanFor(1, template).isEmpty());
        assertTrue(ContainerRespawnRules.resetPlanFor(2, null).isEmpty());
        EsmObject flagged = new EsmObject();
        flagged.containerFlags = 2;
        assertEquals(1, ContainerRespawnRules.resetPlanFor(flagged, template).size());
        EsmObject organicOnly = new EsmObject();
        organicOnly.containerFlags = 1;
        assertTrue(ContainerRespawnRules.resetPlanFor(organicOnly, template).isEmpty());
        assertTrue(ContainerRespawnRules.resetPlanFor((EsmObject) null, template).isEmpty());
    }

    @Test
    void afterResetStampValueAndApply() {
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            ContainerRespawnRules.afterResetStampValue(7.6f, 1264).orElseThrow());
        assertEquals(new CellRespawnState.Stamp(0f, 0),
            ContainerRespawnRules.afterResetStampValue(0f, 0).orElseThrow());
        for (float bad : new float[] {Float.NaN, Float.POSITIVE_INFINITY, -1f, 24f, 25f}) {
            assertTrue(ContainerRespawnRules.afterResetStampValue(bad, 5).isEmpty(),
                "hour=" + bad);
        }
        CellRespawnState state = new CellRespawnState();
        state.seed("I:vault", vault());
        assertTrue(ContainerRespawnRules.shouldRespawn(state, "I:vault", 7.6f, 1264, 1));
        // Pass runs at the due instant, then stamps: no longer due there.
        assertTrue(ContainerRespawnRules.applyAfterReset(state, "I:vault", 7.6f, 1264));
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            state.lastStamp("I:vault").orElseThrow());
        assertFalse(ContainerRespawnRules.shouldRespawn(state, "I:vault", 7.6f, 1264, 1));
        assertTrue(ContainerRespawnRules.shouldRespawn(state, "I:vault", 7.7f, 1294, 1));
        // Invalid hour / null state store nothing and keep the prior stamp.
        assertFalse(ContainerRespawnRules.applyAfterReset(state, "I:vault", Float.NaN, 9999));
        assertFalse(ContainerRespawnRules.applyAfterReset(null, "I:vault", 1f, 1));
        assertEquals(new CellRespawnState.Stamp(7.6f, 1264),
            state.lastStamp("I:vault").orElseThrow());
        // Unseeded cell: apply creates the stamp (upstream's unconditional assign).
        assertTrue(ContainerRespawnRules.applyAfterReset(state, "I:new", 3.25f, 500));
        assertEquals(new CellRespawnState.Stamp(3.25f, 500),
            state.lastStamp("I:new").orElseThrow());
    }
}
