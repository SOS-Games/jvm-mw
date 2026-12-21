package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Witness disposition branches, clamps, crime-id assignment, and
 * paid-calm arithmetic (mechanicsmanagerimp.cpp:1340-1513,
 * actors.cpp:1176-1196 @ f4bec41).
 */
class CrimeRulesWitnessTest {

    @Test
    void theftModClampArithmetic() {
        // Theft witness alarm50, dispTerm -50: raw (int)(-50*0.5f) = -25,
        // clamped to [-30, 70] at curDisp 30 -> -25 (MOD).
        CrimeRules.DispMod mod = CrimeRules.dispositionModifier(
            CrimeRules.THEFT, false, false, 50, -50f);
        assertEquals(CrimeRules.DispBranch.MOD, mod.branch());
        assertEquals(-25, mod.rawMod());
        assertEquals(-25, CrimeRules.clampDisposition(30, mod.rawMod()));

        // Theft arg37 alarm100: dispTerm -18.5f, raw truncates toward
        // zero to -18 (not -19).
        CrimeRules.DispMod mod37 = CrimeRules.dispositionModifier(
            CrimeRules.THEFT, false, false, 100,
            CrimeRules.dispFor(CrimeRules.THEFT, 37));
        assertEquals(-18, mod37.rawMod());
    }

    @Test
    void permanentClampArithmetic() {
        // Assault victim non-guard, dispVictim -10f at curDisp 5:
        // clamped to [-5, 95] -> -5 applied to base.
        CrimeRules.DispMod mod = CrimeRules.dispositionModifier(
            CrimeRules.ASSAULT, true, false, 0,
            CrimeRules.dispVictimFor(CrimeRules.ASSAULT, 0));
        assertEquals(CrimeRules.DispBranch.PERMANENT, mod.branch());
        assertEquals(-5, CrimeRules.clampDisposition(5, mod.rawMod()));

        // Pickpocket victim alarm0: PERMANENT (int)-25.
        CrimeRules.DispMod pick = CrimeRules.dispositionModifier(
            CrimeRules.PICKPOCKET, true, false, 0,
            CrimeRules.dispVictimFor(CrimeRules.PICKPOCKET, 0));
        assertEquals(CrimeRules.DispBranch.PERMANENT, pick.branch());
        assertEquals(-25, pick.rawMod());

        // Pickpocket guard alarm100: MOD (int)-25, not permanent.
        CrimeRules.DispMod pickGuard = CrimeRules.dispositionModifier(
            CrimeRules.PICKPOCKET, false, true, 100,
            CrimeRules.dispFor(CrimeRules.PICKPOCKET, 0));
        assertEquals(CrimeRules.DispBranch.MOD, pickGuard.branch());
        assertEquals(-25, pickGuard.rawMod());
    }

    @Test
    void murderTrespassSleepNoDisposition() {
        for (int type : new int[] {CrimeRules.MURDER, CrimeRules.TRESPASSING,
                CrimeRules.SLEEPING_IN_OWNED_BED}) {
            CrimeRules.DispMod mod = CrimeRules.dispositionModifier(
                type, false, false, 100, CrimeRules.dispFor(type, 0));
            assertEquals(CrimeRules.DispBranch.NONE, mod.branch());
            assertEquals(0, mod.rawMod());
        }
    }

    @Test
    void witnessCalmedRows() {
        assertFalse(CrimeRules.witnessCalmed(5, 4));
        assertTrue(CrimeRules.witnessCalmed(5, 5));
        assertFalse(CrimeRules.witnessCalmed(-1, 5));
        assertTrue(CrimeRules.witnessCalmed(0, 0));
    }

    private static CrimeRules.WitnessSnap snap(boolean canReport, boolean victim,
                                               boolean guard, int alarm, boolean los,
                                               int rating) {
        return new CrimeRules.WitnessSnap(canReport, victim, guard, alarm, los, los,
            50, rating, 1000f);
    }

    @Test
    void crimeIdAssignmentMatrix() {
        // Guard alarm100 -> assign (calmApplies via guard arm).
        CrimeRules.ReportOutcome guard = CrimeRules.reportOutcome(
            CrimeRules.THEFT, 10, false, false, false,
            List.of(snap(true, false, true, 100, true, 0)));
        assertTrue(guard.witnesses().get(0).calmApplies());

        // Fight-engaged -> assign.
        CrimeRules.ReportOutcome engaged = CrimeRules.reportOutcome(
            CrimeRules.ASSAULT, 0, true, false, false,
            List.of(snap(false, true, false, 100, true, 30)));
        assertTrue(engaged.witnesses().get(0).engages());
        assertTrue(engaged.witnesses().get(0).calmApplies());

        // Disp-applied only (theft MOD raw -1, fight term 55 < 100
        // at rating 0 with far distance bias) -> assign.
        CrimeRules.ReportOutcome dispOnly = CrimeRules.reportOutcome(
            CrimeRules.THEFT, 4, false, false, false,
            List.of(new CrimeRules.WitnessSnap(true, false, false, 50, true, true,
                100, 0, 20000f)));
        assertFalse(dispOnly.witnesses().get(0).engages());
        assertTrue(dispOnly.witnesses().get(0).calmApplies());

        // Murder neighbour, disp NONE, no engage -> no assign.
        CrimeRules.ReportOutcome murderNeighbour = CrimeRules.reportOutcome(
            CrimeRules.MURDER, 0, false, false, false,
            List.of(snap(true, false, false, 0, true, 0)));
        assertEquals(CrimeRules.DispBranch.NONE,
            murderNeighbour.witnesses().get(0).branch());
        assertFalse(murderNeighbour.witnesses().get(0).engages());
        assertFalse(murderNeighbour.witnesses().get(0).calmApplies());

        // Assault victim -> assign.
        CrimeRules.ReportOutcome victim = CrimeRules.reportOutcome(
            CrimeRules.ASSAULT, 0, true, false, false,
            List.of(snap(false, true, false, 0, true, 0)));
        assertTrue(victim.witnesses().get(0).calmApplies());
    }

    @Test
    void calmClearingArithmetic() {
        // Entry {crimeId 5, mod -25} at paid 5 calms; permanent base
        // passes through untouched (clamp of 0 stays 0).
        assertTrue(CrimeRules.witnessCalmed(5, 5));
        assertEquals(0, CrimeRules.clampDisposition(40, 0));
        assertEquals(40, 40 + CrimeRules.clampDisposition(40, 0));
    }
}
