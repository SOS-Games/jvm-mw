package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.DialogueFilter;
import io.github.jvmmw.esm.EsmDial;
import io.github.jvmmw.esm.EsmDialCondition;
import io.github.jvmmw.esm.EsmDialInfo;

/**
 * Batch-next9 slice 2 (D scope R): player reputation minimum.
 *
 * <p>Upstream anchors @ f4bec41: npcstats.cpp:315-324 (get/set,
 * clamp [0,255]); esm3/npcstats.cpp:78-113 (REPU persisted);
 * esm3/npcstats.cpp:505 (readState assigns unclamped);
 * dialogueextensions.cpp:201-239 (Mod/Set/GetReputation; the
 * player is an ordinary Ptr, no special case).
 *
 * <p>Limitation: the JvmMwApp bridge/sheet wiring is app-class
 * code and not headless-tested; pins here cover the PlayerStats
 * and DialogueFilter-conditions halves. The save v4 round-trip
 * lives in SaveFormatTest (parent-updated). The fake shape is
 * copied from DialogueFilterTest's Fake (not modified), with
 * playerReputation() delegating to a real PlayerStats.
 */
class PlayerReputationTest {

    /** Copied DialogueFilterTest.Fake shape + live reputation. */
    private static final class Fake implements DialogueFilter.Conditions {
        boolean creature;
        String actorId = "Aldred";
        String actorRace = "Nord";
        String actorClass = "Warrior";
        String actorFaction = "Fighters Guild";
        int actorRank = 3;
        int genderCode = 1;
        int derived = 50;
        String playerCell = "Balmora";
        Map<String, Integer> ranks = Map.of();
        Map<String, EsmDial> dials = Map.of();
        boolean hasScript;
        char localType = ' ';
        final PlayerStats player = new PlayerStats();

        @Override public boolean isCreature() { return creature; }
        @Override public String actorId() { return actorId; }
        @Override public String actorRace() { return actorRace; }
        @Override public String actorClass() { return actorClass; }
        @Override public String actorFaction() { return actorFaction; }
        @Override public int actorRank() { return actorRank; }
        @Override public int actorGenderCode() { return genderCode; }
        @Override public int derivedDisposition() { return derived; }
        @Override public String playerCellName() { return playerCell; }
        @Override public Map<String, Integer> playerFactionRanks() { return ranks; }
        @Override public EsmDial findDialogue(String id) { return dials.get(id); }
        @Override public boolean actorHasScript() { return hasScript; }
        @Override public char actorLocalType(String name) { return localType; }
        // npcstats.cpp:320-324 @ f4bec41.
        @Override public int playerReputation() { return player.getReputation(); }
    }

    private static EsmDialInfo info(String id) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.response = "hello";
        return info;
    }

    private static EsmDialCondition condition(int function, char comparison,
                                              String variable, float value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = function;
        condition.comparison = comparison;
        condition.variable = variable;
        condition.value = value;
        return condition;
    }

    @Test
    void reputationDefaultsToZero() {
        assertEquals(0, new PlayerStats().getReputation());
    }

    @Test
    void setReputationClampsToByteRange() {
        // npcstats.cpp:320-324 @ f4bec41: capped in original engine.
        PlayerStats stats = new PlayerStats();
        stats.setReputation(-1);
        assertEquals(0, stats.getReputation());
        stats.setReputation(300);
        assertEquals(255, stats.getReputation());
        stats.setReputation(42);
        assertEquals(42, stats.getReputation());
        stats.setReputation(0);
        assertEquals(0, stats.getReputation());
        stats.setReputation(255);
        assertEquals(255, stats.getReputation());
    }

    @Test
    void restoreReputationRoundTripsSavedValueUnclamped() {
        // readState assigns mReputation raw (npcstats.cpp:505
        // @ f4bec41), so the restore setter must not clamp.
        PlayerStats stats = new PlayerStats();
        stats.restoreReputation(200);
        assertEquals(200, stats.getReputation());
        stats.restoreReputation(300);
        assertEquals(300, stats.getReputation());
        stats.restoreReputation(-5);
        assertEquals(-5, stats.getReputation());
    }

    @Test
    void pcReputationConditionReadsLivePlayerStats() {
        // Function_PcReputation (DialogueFilter.java:387-388):
        // '>=' ('3') 50 passes exactly at 50 and fails at 49,
        // driven by the real PlayerStats behind the fake.
        EsmDialInfo info = info("rep-gated");
        info.conditions.add(condition(5, '3', "", 50));
        Fake fake = new Fake();
        DialogueFilter filter = new DialogueFilter(fake, -1, false);
        fake.player.setReputation(49);
        assertFalse(filter.testSelectStructs(info));
        fake.player.setReputation(50);
        assertTrue(filter.testSelectStructs(info));
        fake.player.setReputation(200);
        assertTrue(filter.testSelectStructs(info));
        // Equality leg ('0'): exactly the preset value passes.
        EsmDialInfo eq = info("rep-eq");
        eq.conditions.add(condition(5, '0', "", 200));
        assertTrue(filter.testSelectStructs(eq));
        fake.player.setReputation(199);
        assertFalse(filter.testSelectStructs(eq));
    }
}
