package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

import io.github.jvmmw.esm.BarterRules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next11 slice 1: per-faction reputation, expulsion, and the
 * derived-disposition faction-terms selection.
 *
 * <p>Upstream anchors @ f4bec41 (bodies opened): mwmechanics/
 * npcstats.hpp:37-39 (mFactionRank/mExpelled/mFactionReputation),
 * :81-84 (getExpelled/expell/clearExpelled), :116-118 (reputation
 * accessors); npcstats.cpp:113-116 (negative rank also erases the
 * expelled entry), :126-148 (getExpelled, expell insert-if-absent,
 * clearExpelled erases one faction), :155-168 (getFactionReputation
 * absent reads 0; setFactionReputation assigns unconditionally);
 * mechanicsmanagerimp.cpp:507-546 (faction reaction/rank selection),
 * :551 (the (0.5*rank+1)*3*reaction term).
 *
 * <p>Java anchors: PlayerStats.java:82 (factionRanks field the new
 * state lands beside), :187-207 (setFactionRank; the rank &lt; 0 arm
 * at :195-197 gains the expelled erase), :256-265
 * (restoreFactionRanks, mirrored by the new restores);
 * StatsExtensions.java:437-467 (inert callback defaults this slice
 * wires live); BarterRules.java:54-58 and :90 (derivedDisposition
 * and its faction term), constants :35-40.
 *
 * <p>Expected post-parent-edit APIs pinned here:
 * PlayerStats.getFactionReputation(String) -> int,
 * setFactionReputation(String, int), getExpelled(String) -> boolean,
 * expell(String) -> boolean (true only when newly inserted; never
 * prints - the message lives in the JvmMwApp bridge),
 * clearExpelled(String) (one faction, upstream npcstats.cpp:145-148),
 * restoreFactionReputation(Map) and restoreExpelled(Set) replacing
 * raw with lowercased keys; and
 * BarterRules.factionTerms(String npcFaction,
 * Map&lt;String,Integer&gt; ranks, Set&lt;String&gt; expelled,
 * Function&lt;String,Integer&gt; reactionToPlayerFaction) returning a
 * FactionTerms(float reaction, int rank) record.
 *
 * <p>Limitations (batch-next11 contract, slice 1): per-faction
 * reputation never enters derived disposition — the selection below
 * uses reaction + rank + expelled only, and reputation reaches
 * dialogue only through the rank-requirement gate (not headless
 * here). Known DIFFERS: upstream readState drops rep==0 / rank&lt;0
 * entries on load (npcstats.cpp:477-488 @ f4bec41 per contract);
 * Java restores keep the raw-restore convention, so negative values
 * survive in memory below and only rep==0 is omitted at save-write
 * time (FactionReputationSaveTest). The NpcMannequin aggro site
 * stays neutral and is not covered. This file targets the
 * post-parent-edit APIs and does not compile until that wiring
 * lands.
 */
class PlayerFactionReputationTest {

    // Modeled rank names, mirroring PlayerFactionRankTest: indices
    // 0..3, empty means no name there.
    private static final String[] RANK_NAMES = {"", "Recruit", "", "Veteran"};

    private static final IntPredicate RANK_NAME_EXISTS =
        rank -> rank >= 0 && rank < RANK_NAMES.length && !RANK_NAMES[rank].isEmpty();

    private static Map<String, Integer> ranks(Object... entries) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            result.put((String) entries[i], (Integer) entries[i + 1]);
        }
        return result;
    }

    @Test
    void absentReputationReadsZeroAndNotExpelled() {
        // npcstats.cpp:155-163, :126-129 @ f4bec41.
        PlayerStats stats = new PlayerStats();
        assertEquals(0, stats.getFactionReputation("fighters guild"));
        assertFalse(stats.getExpelled("fighters guild"));
    }

    @Test
    void setFactionReputationIsUnconditionalAndUnclamped() {
        // npcstats.cpp:165-168 @ f4bec41: plain map assignment, no
        // membership check and no clamp. Save-write omission of 0
        // lives in SaveFormat, not here.
        PlayerStats stats = new PlayerStats();
        stats.setFactionReputation("fighters guild", 35);
        assertEquals(35, stats.getFactionReputation("fighters guild"));
        stats.setFactionReputation("fighters guild", -7);
        assertEquals(-7, stats.getFactionReputation("fighters guild"));
        stats.setFactionReputation("thieves guild", 300);
        assertEquals(300, stats.getFactionReputation("thieves guild"));
        assertFalse(stats.isInFaction("fighters guild"));
    }

    @Test
    void reputationAndExpelledKeysAreLowercased() {
        // Mirrors PlayerFactionRankTest.factionIdsAreStoredLowercased.
        PlayerStats stats = new PlayerStats();
        stats.setFactionReputation("Fighters Guild", 12);
        assertEquals(12, stats.getFactionReputation("fighters guild"));
        assertEquals(12, stats.getFactionReputation("FIGHTERS GUILD"));
        assertTrue(stats.expell("Fighters GUILD"));
        assertTrue(stats.getExpelled("fighters guild"));
    }

    @Test
    void expellInsertsOnceAndReportsNewlyInserted() {
        // npcstats.cpp:131-135 @ f4bec41: insert only when absent.
        // The Java bridge needs the newly-inserted flag for its
        // one-time message; PlayerStats itself never prints.
        PlayerStats stats = new PlayerStats();
        assertTrue(stats.expell("fighters guild"));
        assertTrue(stats.getExpelled("fighters guild"));
        assertFalse(stats.expell("fighters guild"));
        assertTrue(stats.getExpelled("fighters guild"));
    }

    @Test
    void expellLeavesRankIntact() {
        // npcstats.cpp:131-143 @ f4bec41: expell inserts into the
        // expelled set only; membership and rank are untouched.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        stats.setFactionRank("fighters guild", 2, RANK_NAME_EXISTS);
        assertEquals(1, stats.getFactionRank("fighters guild"));
        assertTrue(stats.expell("fighters guild"));
        assertEquals(1, stats.getFactionRank("fighters guild"));
        assertTrue(stats.isInFaction("fighters guild"));
        assertTrue(stats.getExpelled("fighters guild"));
    }

    @Test
    void clearExpelledRemovesOnlyThatFaction() {
        // npcstats.cpp:145-148 @ f4bec41: erase one faction id.
        PlayerStats stats = new PlayerStats();
        assertTrue(stats.expell("fighters guild"));
        assertTrue(stats.expell("thieves guild"));
        stats.clearExpelled("fighters guild");
        assertFalse(stats.getExpelled("fighters guild"));
        assertTrue(stats.getExpelled("thieves guild"));
        stats.clearExpelled("fighters guild");
        assertTrue(stats.getExpelled("thieves guild"));
    }

    @Test
    void negativeRankErasesExpelledEntry() {
        // npcstats.cpp:113-116 @ f4bec41: rank < 0 erases both the
        // rank entry and the expelled entry. Closes the divergence
        // noted at PlayerFactionRankTest.java:28-31.
        PlayerStats stats = new PlayerStats();
        stats.joinFaction("fighters guild");
        assertTrue(stats.expell("fighters guild"));
        stats.setFactionRank("fighters guild", -1, RANK_NAME_EXISTS);
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertFalse(stats.isInFaction("fighters guild"));
        assertFalse(stats.getExpelled("fighters guild"));
    }

    @Test
    void negativeRankOnNonMemberLeavesExpelled() {
        // npcstats.cpp:109-116 @ f4bec41: the erase arm runs only
        // when a rank entry exists, so an expelled non-member keeps
        // its expelled entry (expell itself needs no membership).
        PlayerStats stats = new PlayerStats();
        assertTrue(stats.expell("fighters guild"));
        stats.setFactionRank("fighters guild", -1, RANK_NAME_EXISTS);
        assertEquals(-1, stats.getFactionRank("fighters guild"));
        assertTrue(stats.getExpelled("fighters guild"));
    }

    @Test
    void restoreFactionReputationReplacesRawLowercased() {
        // Mirrors restoreFactionRanks (PlayerStats.java:256-265):
        // save-load restore replaces the map, lowercases keys, and
        // assigns raw values (negative survives; upstream readState
        // would drop it - the documented DIFFERS above).
        PlayerStats stats = new PlayerStats();
        stats.setFactionReputation("thieves guild", 9);
        stats.restoreFactionReputation(Map.of("Fighters Guild", -4, "mages guild", 300));
        assertEquals(-4, stats.getFactionReputation("fighters guild"));
        assertEquals(300, stats.getFactionReputation("mages guild"));
        assertEquals(0, stats.getFactionReputation("thieves guild"));
        stats.restoreFactionReputation(null);
        assertEquals(0, stats.getFactionReputation("fighters guild"));
    }

    @Test
    void restoreExpelledReplacesRawLowercased() {
        // Mirrors restoreFactionRanks: replace the whole set with
        // lowercased keys; null clears, like a null ranks map.
        PlayerStats stats = new PlayerStats();
        assertTrue(stats.expell("thieves guild"));
        Set<String> restored = Set.of("Fighters Guild", "mages guild");
        stats.restoreExpelled(restored);
        assertTrue(stats.getExpelled("fighters guild"));
        assertTrue(stats.getExpelled("MAGES GUILD"));
        assertFalse(stats.getExpelled("thieves guild"));
        stats.restoreExpelled(null);
        assertFalse(stats.getExpelled("fighters guild"));
        assertFalse(stats.getExpelled("mages guild"));
    }

    @Test
    void nullFactionArgumentsAreSafe() {
        // Mirrors the null guards on getFactionRank/isInFaction
        // (PlayerStats.java:162-171): reads fall back to absent, and
        // writes are no-ops rather than NullPointerExceptions.
        PlayerStats stats = new PlayerStats();
        assertEquals(0, stats.getFactionReputation(null));
        assertFalse(stats.getExpelled(null));
        stats.setFactionReputation(null, 5);
        assertEquals(0, stats.getFactionReputation("fighters guild"));
        assertFalse(stats.expell(null));
        stats.clearExpelled(null);
        assertFalse(stats.getExpelled("fighters guild"));
    }

    // --- BarterRules faction-terms selection ---
    // mechanicsmanagerimp.cpp:507-546 @ f4bec41 picks the reaction
    // and rank; :551 applies (0.5*rank+1)*3*reaction. Every case
    // below also feeds the pick into derivedDisposition at base 50,
    // personality 50, no other terms, so the expected values are
    // 50 + (0.5*rank+1)*3*reaction truncated toward zero
    // (BarterRules.java:90). The reaction function answers
    // "npc faction reaction toward this player faction", standing
    // in for DialogueManager.getFactionReaction (int,
    // DialogueManager.java:684).

    @Test
    void memberSelfUsesOwnReactionAndRank() {
        // :511-520: player is a non-expelled member, so the npc
        // faction reacts toward itself at the player's rank there.
        // 50 + (0.5*4+1)*3*1 = 59.
        Map<String, Integer> reactions = Map.of("fighters guild", 1);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks("fighters guild", 4), Set.of(),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(1f, terms.reaction(), 0.0f);
        assertEquals(4, terms.rank());
        assertEquals(59, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void expelledMemberStaysNeutral() {
        // :511-521: membership matches but the player is expelled,
        // so neither branch fills reaction/rank — the else-if at
        // :522 needs non-membership. Stays 0/0 even though the self
        // reaction would be 10.
        Map<String, Integer> reactions = Map.of("fighters guild", 10);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks("fighters guild", 4), Set.of("fighters guild"),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(0f, terms.reaction(), 0.0f);
        assertEquals(0, terms.rank());
        assertEquals(50, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void nonMemberPicksMinimumReaction() {
        // :522-540: player is no member of the npc faction, so the
        // lowest reaction over the player's factions wins with that
        // faction's rank. Min is thieves (-2, rank 2):
        // 50 + (0.5*2+1)*3*(-2) = 38.
        Map<String, Integer> reactions = Map.of("thieves guild", -2, "mages guild", 4);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks("thieves guild", 2, "mages guild", 5), Set.of(),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(-2f, terms.reaction(), 0.0f);
        assertEquals(2, terms.rank());
        assertEquals(38, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void nonMemberMinimumBeatsIterationOrder() {
        // Same reactions with the map order flipped: the minimum
        // still wins over the first-visited faction (mages, 4).
        Map<String, Integer> reactions = Map.of("thieves guild", -2, "mages guild", 4);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks("mages guild", 5, "thieves guild", 2), Set.of(),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(-2f, terms.reaction(), 0.0f);
        assertEquals(2, terms.rank());
        assertEquals(38, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void expelledPlayerFactionIsSkipped() {
        // :529-531: expelled player factions are skipped even with
        // the lowest reaction (-10). Only mages (2, rank 5) counts:
        // 50 + (0.5*5+1)*3*2 = 71.
        Map<String, Integer> reactions = Map.of("mages guild", 2, "thieves guild", -10);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks("mages guild", 5, "thieves guild", 2), Set.of("thieves guild"),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(2f, terms.reaction(), 0.0f);
        assertEquals(5, terms.rank());
        assertEquals(71, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void emptyNpcFactionIsNeutral() {
        // :522, :542-546: no primary faction means no faction term,
        // whatever the player belongs to.
        Map<String, Integer> reactions = Map.of("fighters guild", 9);
        var terms = BarterRules.factionTerms("",
            ranks("fighters guild", 4), Set.of(),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(0f, terms.reaction(), 0.0f);
        assertEquals(0, terms.rank());
        assertEquals(50, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }

    @Test
    void noPlayerFactionsIsNeutral() {
        // :524-540 with an empty rank map: the loop never runs, so
        // reaction/rank keep their 0 initial values (:507-508).
        Map<String, Integer> reactions = Map.of("fighters guild", 9);
        var terms = BarterRules.factionTerms("fighters guild",
            ranks(), Set.of(),
            other -> reactions.getOrDefault(other, 0));
        assertEquals(0f, terms.reaction(), 0.0f);
        assertEquals(0, terms.rank());
        assertEquals(50, BarterRules.derivedDisposition(50, 0, false, 50,
            terms.reaction(), terms.rank(), 0, false, false, 0f));
    }
}
