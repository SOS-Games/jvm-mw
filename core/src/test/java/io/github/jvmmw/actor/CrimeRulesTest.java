package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CrimeRules tables pinned against mechanicsmanagerimp.cpp
 * @ f4bec41 with the vanilla GMST values probed from Morrowind.esm.
 */
class CrimeRulesTest {

    @Test
    void bountyTable() {
        // :1317-1332: theft scales with arg (min 1), fixed others.
        assertEquals(1, CrimeRules.bountyFor(CrimeRules.THEFT, 0));
        assertEquals(17, CrimeRules.bountyFor(CrimeRules.THEFT, 17));
        assertEquals(1000, CrimeRules.bountyFor(CrimeRules.MURDER, 0));
        assertEquals(40, CrimeRules.bountyFor(CrimeRules.ASSAULT, 0));
        assertEquals(5, CrimeRules.bountyFor(CrimeRules.TRESPASSING, 0));
        assertEquals(5, CrimeRules.bountyFor(CrimeRules.SLEEPING_IN_OWNED_BED, 0));
        assertEquals(25, CrimeRules.bountyFor(CrimeRules.PICKPOCKET, 0));
        assertEquals(77, CrimeRules.bountyFor(99, 77));
    }

    @Test
    void dispAndFightTables() {
        // :1334-1358 disp, :1495-1518 fight (assault names literal).
        assertEquals(-50f, CrimeRules.dispFor(CrimeRules.ASSAULT, 0), 0f);
        assertEquals(50f, CrimeRules.fightFor(CrimeRules.ASSAULT, 0), 0f);
        assertEquals(-10f, CrimeRules.dispVictimFor(CrimeRules.ASSAULT, 0), 0f);
        assertEquals(100f, CrimeRules.fightVictimFor(CrimeRules.ASSAULT, 0), 0f);
        assertEquals(100f, CrimeRules.fightVictimFor(CrimeRules.PICKPOCKET, 0), 0f);
        assertEquals(150f, CrimeRules.fightFor(CrimeRules.THEFT, 3), 0f);
        assertEquals(-18.5f, CrimeRules.dispFor(CrimeRules.THEFT, 37), 0f);
        assertEquals(0, CrimeRules.addBounty(30, -50));
    }

    @Test
    void seenAndReportedGates() {
        CrimeRules.WitnessSnap murderNeighbour = new CrimeRules.WitnessSnap(
            true, false, false, 100, false, false, 50, 30, 500f);
        assertTrue(CrimeRules.crimeSeen(CrimeRules.MURDER, false,
            List.of(murderNeighbour)));
        CrimeRules.WitnessSnap blindVictim = new CrimeRules.WitnessSnap(
            false, true, false, 0, false, false, 50, 30, 500f);
        assertFalse(CrimeRules.crimeSeen(CrimeRules.THEFT, false,
            List.of(blindVictim)));
        assertTrue(CrimeRules.reported(List.of(murderNeighbour)));
        CrimeRules.WitnessSnap alarm99 = new CrimeRules.WitnessSnap(
            true, false, false, 99, true, true, 50, 30, 100f);
        assertFalse(CrimeRules.reported(List.of(alarm99)));
    }

    @Test
    void canReportExcludesPlayer() {
        assertFalse(CrimeRules.canReportCrime(true, true, false, false, false, false));
        assertTrue(CrimeRules.canReportCrime(false, true, false, false, false, false));
        assertFalse(CrimeRules.canReportCrime(false, false, false, false, false, false));
    }

    @Test
    void guardReactionThresholds() {
        // actors.cpp:1154-1169: threshold 1000, multiplier 10.
        assertEquals(CrimeRules.GuardReaction.NONE,
            CrimeRules.guardReaction(999, true));
        assertEquals(CrimeRules.GuardReaction.PURSUE,
            CrimeRules.guardReaction(1000, true));
        assertEquals(CrimeRules.GuardReaction.PURSUE,
            CrimeRules.guardReaction(9999, true));
        assertEquals(CrimeRules.GuardReaction.COMBAT,
            CrimeRules.guardReaction(10000, true));
        assertEquals(CrimeRules.GuardReaction.NONE,
            CrimeRules.guardReaction(5000, false));
    }

    @Test
    void dialogueGlobalsRows() {
        // worldimp.cpp:3456-3471, float32 truncations recomputed:
        // (int)(333*0.5f)=166, (int)(333*0.9f)=299.
        assertArrayEquals(new int[] {0, 1, 166, 299, 0},
            CrimeRules.dialogueGlobals(333, 200));
        assertArrayEquals(new int[] {1, 1, 166, 299, 1},
            CrimeRules.dialogueGlobals(333, 333));
        assertArrayEquals(new int[] {0, 1, 500, 900, 0},
            CrimeRules.dialogueGlobals(1000, 500));
        assertArrayEquals(new int[] {0, 1, 50, 90, 0},
            CrimeRules.dialogueGlobals(100, 50));
        assertArrayEquals(new int[] {0, 0, 1, 1, 0},
            CrimeRules.dialogueGlobals(1, 0));
        assertArrayEquals(new int[] {1, 1, 0, 0, 1},
            CrimeRules.dialogueGlobals(0, 0));
    }

    @Test
    void jailDaysRows() {
        assertEquals(1, CrimeRules.jailDays(0));
        assertEquals(1, CrimeRules.jailDays(99));
        assertEquals(1, CrimeRules.jailDays(100));
        assertEquals(1, CrimeRules.jailDays(199));
        assertEquals(2, CrimeRules.jailDays(200));
        assertEquals(2, CrimeRules.jailDays(250));
        assertEquals(10, CrimeRules.jailDays(1000));
    }

    @Test
    void fightTermRows() {
        // :1437-1447: assault victim fight 100, rating 30.
        float term50 = CrimeRules.fightTerm(CrimeRules.ASSAULT, 50f, 100f, true, 50,
            0f, 0f, 30);
        assertEquals(50f, term50, 0f);
        assertFalse(30 + term50 >= 100);
        float term100 = CrimeRules.fightTerm(CrimeRules.ASSAULT, 50f, 100f, true, 100,
            0f, 0f, 30);
        assertEquals(70f, term100, 0f);
        assertTrue(30 + term100 >= 100);
        assertEquals(1.0f, CrimeRules.alarmTermFor(CrimeRules.PICKPOCKET, true, 0), 0f);
        assertEquals(0f, CrimeRules.alarmTermFor(CrimeRules.PICKPOCKET, false, 100), 0f);
    }

    private static CrimeRules.WitnessSnap snap(boolean canReport, boolean victim,
                                               boolean guard, int alarm, boolean los,
                                               boolean awareness) {
        return new CrimeRules.WitnessSnap(canReport, victim, guard, alarm, los,
            awareness, 50, 30, 300f);
    }

    @Test
    void reportOutcomeRows() {
        // Unseen theft: no LOS, no awareness -> no bounty.
        CrimeRules.ReportOutcome unseen = CrimeRules.reportOutcome(
            CrimeRules.THEFT, 25, false, false, false,
            List.of(snap(false, true, false, 0, false, false)));
        assertFalse(unseen.seen());
        assertEquals(0, unseen.bountyDelta());

        // Seen theft, alarm0 witness: say thief, no report, no bounty.
        CrimeRules.ReportOutcome seenOnly = CrimeRules.reportOutcome(
            CrimeRules.THEFT, 25, false, false, false,
            List.of(snap(true, false, false, 0, true, true)));
        assertTrue(seenOnly.seen());
        assertFalse(seenOnly.reported());
        assertEquals(0, seenOnly.bountyDelta());
        assertTrue(seenOnly.sayThief());

        // Seen theft, alarm100 guard: reported, bounty = arg.
        CrimeRules.ReportOutcome reported = CrimeRules.reportOutcome(
            CrimeRules.THEFT, 25, false, false, false,
            List.of(snap(true, false, true, 100, true, true)));
        assertTrue(reported.reported());
        assertEquals(25, reported.bountyDelta());

        // Murder: no LOS neighbour still sees and reports.
        CrimeRules.ReportOutcome murder = CrimeRules.reportOutcome(
            CrimeRules.MURDER, 0, false, false, false,
            List.of(snap(false, true, false, 0, false, false),
                    snap(true, false, false, 100, false, false)));
        assertTrue(murder.seen());
        assertEquals(1000, murder.bountyDelta());

        // Unseen assault, guard victim not in pursuit: REPORT fallback.
        CrimeRules.ReportOutcome guardFallback = CrimeRules.reportOutcome(
            CrimeRules.ASSAULT, 0, false, true, false,
            List.of(snap(true, false, false, 0, false, false)));
        assertFalse(guardFallback.seen());
        assertEquals(CrimeRules.AssaultFallback.REPORT, guardFallback.assaultFallback());

        // Unseen assault, civilian victim: COMBAT fallback, no bounty.
        // (Victim absent from the witness list, else the forced
        // victimAware assault arm would make the crime seen.)
        CrimeRules.ReportOutcome combatFallback = CrimeRules.reportOutcome(
            CrimeRules.ASSAULT, 0, false, false, false,
            List.of(snap(true, false, false, 0, false, false)));
        assertEquals(CrimeRules.AssaultFallback.COMBAT, combatFallback.assaultFallback());
        assertEquals(0, combatFallback.bountyDelta());
    }

    // Live GMST reads (mechanicsmanagerimp.cpp constructor reads
    // :94-127, reportCrime :1251-1278 @ f4bec41): modded settings
    // move bounty, radius, thresholds, jail days, and globals.
    private static CrimeRules.Gmsts gmsts(int crimeKilling, float crimeStealing, float alarmRadius,
                                          int crimeThreshold, int crimeThresholdMultiplier,
                                          float crimeGoldDiscountMult, float crimeGoldTurnInMult,
                                          int daysInPrisonMod, float fightDispMult,
                                          int fightDistanceBase, float fightDistanceMultiplier) {
        CrimeRules.Gmsts v = CrimeRules.Gmsts.VANILLA;
        return new CrimeRules.Gmsts(v.crimeTresspass(), v.dispTresspass(), v.crimePickPocket(),
            v.dispPickPocketMod(), v.crimeAttack(), v.dispAttackMod(), v.dispAttacking(),
            crimeKilling, v.dispKilling(), crimeStealing, v.dispStealing(),
            v.fightTresspass(), v.fightPickpocket(), v.fightAttacking(), v.fightAttack(),
            v.fightKilling(), v.fightStealing(), alarmRadius, crimeThreshold,
            crimeThresholdMultiplier, crimeGoldDiscountMult, crimeGoldTurnInMult,
            daysInPrisonMod, fightDispMult, fightDistanceBase, fightDistanceMultiplier);
    }

    private static CrimeRules.Gmsts vanillaWith(int crimeKilling, float crimeStealing, float alarmRadius) {
        return gmsts(crimeKilling, crimeStealing, alarmRadius, 1000, 10, 0.5f, 0.9f, 100, 0.2f, 20, 0.005f);
    }

    @Test
    void gmstBountyAndRadius() {
        CrimeRules.Gmsts g = vanillaWith(500, 2.0f, 1234f);
        assertEquals(500, CrimeRules.bountyFor(g, CrimeRules.MURDER, 0));
        assertEquals(200, CrimeRules.bountyFor(g, CrimeRules.THEFT, 100));
        assertEquals(1234f, CrimeRules.alarmRadius(g), 0f);
        // Legacy signatures keep the vanilla values.
        assertEquals(1000, CrimeRules.bountyFor(CrimeRules.MURDER, 0));
        assertEquals(2000f, CrimeRules.alarmRadius(), 0f);
        assertEquals(2000f, CrimeRules.alarmRadius(CrimeRules.Gmsts.VANILLA), 0f);
    }

    @Test
    void gmstGuardThresholds() {
        CrimeRules.Gmsts g = gmsts(1000, 1.0f, 2000f, 100, 10, 0.5f, 0.9f, 100, 0.2f, 20, 0.005f);
        assertEquals(CrimeRules.GuardReaction.NONE, CrimeRules.guardReaction(g, 99, true));
        assertEquals(CrimeRules.GuardReaction.PURSUE, CrimeRules.guardReaction(g, 100, true));
        assertEquals(CrimeRules.GuardReaction.COMBAT, CrimeRules.guardReaction(g, 1000, true));
        assertEquals(CrimeRules.GuardReaction.NONE, CrimeRules.guardReaction(g, 1000, false));
    }

    @Test
    void gmstTheftReportBounty() {
        // Seen (los+awareness) and reported (alarm 100): delta is
        // arg * fCrimeStealing (2 * 100 = 200; vanilla 100).
        CrimeRules.WitnessSnap witness = new CrimeRules.WitnessSnap(
            true, false, false, 100, true, true, 50, 0, 100f);
        CrimeRules.Gmsts g = vanillaWith(1000, 2.0f, 2000f);
        CrimeRules.ReportOutcome modded = CrimeRules.reportOutcome(g, CrimeRules.THEFT, 100, false,
            false, false, List.of(witness));
        assertTrue(modded.reported());
        assertEquals(200, modded.bountyDelta());
        CrimeRules.ReportOutcome vanilla = CrimeRules.reportOutcome(CrimeRules.THEFT, 100, false,
            false, false, List.of(witness));
        assertEquals(100, vanilla.bountyDelta());
    }

    @Test
    void gmstJailAndDialogueGlobals() {
        CrimeRules.Gmsts g = gmsts(1000, 1.0f, 2000f, 1000, 10, 0.25f, 0.5f, 50, 0.2f, 20, 0.005f);
        assertEquals(2, CrimeRules.jailDays(g, 100));
        assertArrayEquals(new int[]{1, 1, 25, 50, 1}, CrimeRules.dialogueGlobals(g, 100, 1000));
        assertEquals(1, CrimeRules.jailDays(100));
    }

    @Test
    void gmstFightBiases() {
        CrimeRules.Gmsts g = gmsts(1000, 1.0f, 2000f, 1000, 10, 0.5f, 0.9f, 100, 0.5f, 100, 0.01f);
        // (50 - 30) * 0.5 = 10; 100 - 0.01 * 500 = 95.
        assertEquals(10f, CrimeRules.fightDispositionBias(g, 30), 0f);
        assertEquals(95f, CrimeRules.fightDistanceBias(g, 500f), 0f);
    }

    @Test
    void playerStatsCrimeCounters() {
        PlayerStats stats = new PlayerStats();
        assertEquals(0, stats.getCurrentCrimeId());
        assertEquals(1, stats.getNewCrimeId());
        assertEquals(2, stats.getNewCrimeId());
        stats.setBounty(-5);
        assertEquals(-5, stats.getBounty());
        stats.recordCrimeId();
        assertEquals(2, stats.getPaidCrimeId());
        assertEquals(-1, new PlayerStats().getPaidCrimeId());
    }
}
