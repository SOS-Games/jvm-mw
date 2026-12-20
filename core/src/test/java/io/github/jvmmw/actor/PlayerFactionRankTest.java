package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next10 slice 3 (scope F): player faction ranks on PlayerStats.
 *
 * <p>Upstream anchors @ f4bec41: mwmechanics/npcstats.cpp:91-98
 * (getFactionRank returns -1 when absent), :100-105 (joinFaction
 * inserts 0 only when absent), :107-124 (setFactionRank: member
 * only, rank &lt; 0 erases, else walk down while the rank name at
 * the requested rank is empty), :150-153 (isInFaction). Java
 * anchors: PlayerStats.java:76 (reputation field the ranks map
 * lands beside), :187-189 (restoreReputation assigns unclamped,
 * mirrored by restoreFactionRanks); StatsExtensions.java:399-401
 * (interface default getPlayerFactionRank, parent-fixed 0 -&gt; -1;
 * the unknown-rank -1 pin below covers the PlayerStats side).
 *
 * <p>Limitations (batch-next10 contract, slice 3): the rank-name
 * predicate replaces upstream's ESMStore lookup, so rank 9 with
 * only four modeled names lands on 3; upstream setFactionRank
 * with a negative rank also erases the expelled entry, but scope
 * F has no expelled set yet; per-faction reputation state and
 * derived-disposition rank inputs stay deferred; the save v5
 * round-trip lives in FactionRankSaveTest, not here. This file
 * targets the post-parent-edit PlayerStats API and does not
 * compile until that wiring lands.
 */
class PlayerFactionRankTest {

    // Modeled rank names: indices 0..3, empty means no name there.
    private static final String[] RANK_NAMES = {"", "Recruit", "", "Veteran"};

    private static final IntPredicate RANK_NAME_EXISTS =
        rank -> rank >= 0 && rank < RANK_NAMES.length && !RANK_NAMES[rank].isEmpty();

    @Test
    void unknownFactionRankIsMinusOne() {
        // npcstats.cpp:91-98 @ f4bec41: absent reads -1, not 0.
        PlayerStats stats = new PlayerStats();
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertFalse(stats.isInFaction("fighters guild"));
    }

    @Test
    void joinFactionInsertsRankZeroOnce() {
        // npcstats.cpp:100-105 @ f4bec41: insert 0 only when absent.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        assertEquals(0, stats.getFactionRank("fighters guild"));
        assertTrue(stats.isInFaction("fighters guild"));
        stats.setFactionRank("fighters guild", 1, RANK_NAME_EXISTS);
        assertEquals(1, stats.getFactionRank("fighters guild"));
        stats.joinFaction("fighters guild");
        assertEquals(1, stats.getFactionRank("fighters guild"));
    }

    @Test
    void setFactionRankWalksDownToNamedRank() {
        // Requested 2 is unnamed, so the walk lands on 1 ("Recruit").
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        stats.setFactionRank("fighters guild", 2, RANK_NAME_EXISTS);
        assertEquals(1, stats.getFactionRank("fighters guild"));
    }

    @Test
    void setFactionRankAboveLastNamedLandsOnHighestNamed() {
        // Ranks 9..4 have no modeled name, so 9 lands on 3 ("Veteran").
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        stats.setFactionRank("fighters guild", 9, RANK_NAME_EXISTS);
        assertEquals(3, stats.getFactionRank("fighters guild"));
    }

    @Test
    void rankZeroAssignableDespiteEmptyName() {
        // npcstats.cpp:119-122 @ f4bec41: the walk stops at 0 even
        // though rank 0's name is empty here.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        stats.setFactionRank("fighters guild", 3, RANK_NAME_EXISTS);
        assertEquals(3, stats.getFactionRank("fighters guild"));
        stats.setFactionRank("fighters guild", 0, RANK_NAME_EXISTS);
        assertEquals(0, stats.getFactionRank("fighters guild"));
        assertTrue(stats.isInFaction("fighters guild"));
    }

    @Test
    void setFactionRankNegativeErasesMembership() {
        // npcstats.cpp:113-116 @ f4bec41: rank &lt; 0 erases the entry.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        stats.setFactionRank("fighters guild", 1, RANK_NAME_EXISTS);
        assertEquals(1, stats.getFactionRank("fighters guild"));
        stats.setFactionRank("fighters guild", -1, RANK_NAME_EXISTS);
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertFalse(stats.isInFaction("fighters guild"));
    }

    @Test
    void setFactionRankOnNonMemberIsNoOp() {
        // npcstats.cpp:109-110 @ f4bec41: no entry, no assignment.
        PlayerStats stats = new PlayerStats();
        stats.setFactionRank("fighters guild", 2, RANK_NAME_EXISTS);
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertFalse(stats.isInFaction("fighters guild"));
        stats.setFactionRank("fighters guild", -1, RANK_NAME_EXISTS);
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertFalse(stats.isInFaction("fighters guild"));
    }

    @Test
    void factionIdsAreStoredLowercased() {
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("Fighters Guild");
        assertEquals(0, stats.getFactionRank("fighters guild"));
        assertEquals(0, stats.getFactionRank("FIGHTERS GUILD"));
        assertTrue(stats.isInFaction("Fighters Guild"));
        stats.setFactionRank("Fighters GUILD", 1, RANK_NAME_EXISTS);
        assertEquals(1, stats.getFactionRank("fighters guild"));
    }

    @Test
    void restoreFactionRanksReplacesAndDoesNotClamp() {
        // Mirrors restoreReputation (PlayerStats.java:187-189):
        // save-load restore replaces the map and assigns raw values.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("thieves guild");
        stats.restoreFactionRanks(Map.of("fighters guild", 300, "mages guild", 2));
        assertEquals(300, stats.getFactionRank("fighters guild"));
        assertEquals(2, stats.getFactionRank("mages guild"));
        assertEquals(-1, stats.getFactionRank("thieves guild"));
        assertFalse(stats.isInFaction("thieves guild"));
    }
}
