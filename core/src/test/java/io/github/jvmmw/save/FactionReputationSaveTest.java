package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next11 slice 1: faction reputations and expelled factions
 * in the v6 save tails.
 *
 * <p>Java anchors: SaveFormat.java:41 (CURRENT_FORMAT_VERSION,
 * 5 today, 6 after the shared bump), :478-482 (v5 faction-rank
 * tail the new tails append after), :586-593 (v5 gated read the
 * v6 reads mirror); SaveSnapshot.java:76 (factionRanks component
 * the new components append after), :151 (compact-constructor
 * copy), :196 and :245-247 (builder field and setter), :249-257
 * (build args).
 *
 * <p>Expected post-parent-edit APIs pinned here:
 * SaveSnapshot.Builder.factionReputations(Map&lt;String,Integer&gt;)
 * and .expelledFactions(Set&lt;String&gt;), with matching record
 * accessors factionReputations() / expelledFactions(). Wire order
 * is fixed by the batch contract: v6a reputation map (count +
 * sorted string/int entries, rep==0 entries omitted on write),
 * then v6b expelled list (count + sorted strings, after the v5
 * tail at SaveFormat.java:482), then v6c placed-enabled (slice 3,
 * empty in these fixtures: one 4-byte zero count). Reads gate on
 * version &gt;= 6, so v1-v5 bodies stay byte-identical prefixes
 * and load with empty rep/expelled. The rep==0 omission mirrors
 * upstream FARE omit (esm3/npcstats.cpp:93 @ f4bec41 per
 * contract). Limitation: an in-memory rep==0 entry therefore does
 * not round-trip - asserted on purpose below, unlike ranks which
 * keep raw values (FactionRankSaveTest). This file targets the
 * post-parent-edit v6 wiring and does not compile until it lands.
 */
class FactionReputationSaveTest {

    private static SaveFormat.Header header(String description, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(level)
                .playerCellName("Balmora")
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static SaveSnapshot snapshot(Map<String, Integer> ranks,
                                         Map<String, Integer> reputations,
                                         Set<String> expelled) {
        return SaveSnapshot.builder(header("FactionReputations", 3))
                .playerReputation(17)
                .factionRanks(ranks)
                .factionReputations(reputations)
                .expelledFactions(expelled)
                .build();
    }

    @Test
    void v6RoundTripIsByteStable() throws IOException {
        Map<String, Integer> ranks = Map.of("fighters guild", 2);
        Map<String, Integer> reputations = Map.of(
            "fighters guild", 35,
            "thieves guild", -7,
            "mages guild", 300);
        Set<String> expelled = Set.of("thieves guild", "fighters guild");
        byte[] bytes = SaveFormat.serialize(snapshot(ranks, reputations, expelled));
        assertEquals(20, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(ranks, restored.factionRanks());
        assertEquals(reputations, restored.factionReputations());
        assertEquals(expelled, restored.expelledFactions());
        assertEquals(17, restored.playerReputation());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    @Test
    void reputationZeroEntriesOmittedOnWrite() throws IOException {
        // v6a skips rep==0 entries (FARE omit): the count excludes
        // them, so only the nonzero entry comes back.
        Map<String, Integer> reputations = Map.of(
            "fighters guild", 0,
            "mages guild", 12);
        SaveSnapshot restored = SaveFormat.deserialize(
            SaveFormat.serialize(snapshot(Map.of(), reputations, Set.of())));
        assertEquals(Map.of("mages guild", 12), restored.factionReputations());
        assertEquals(Set.of(), restored.expelledFactions());
    }

    @Test
    void v5BodyDefaultsToEmptyRepAndExpelled() throws IOException {
        // Drop all three v6 tails and stamp v5, following
        // FactionRankSaveTest's hand-built legacy style (magic
        // 0-3, version int 4-7 big-endian, byte 7 is its low byte):
        // v6a rep map: count (4) + one entry ("fighters guild"
        // 14 chars: 4-byte prefix + 14 + 4 value bytes) = 26;
        // v6b expelled: count (4) + one entry ("thieves guild"
        // 13 chars: 4 + 13) = 21; v6c placed-enabled (slice 3,
        // empty): count (4) = 4; plus the empty v7-v19 tails
        // (incl. v18 16 and v19 8). Total drop 26 + 21 + 4 = 51
        // plus those empty tails.
        // The v5 rank tail stays, so ranks read back intact.
        Map<String, Integer> ranks = Map.of("fighters guild", 2, "mages guild", 0);
        Map<String, Integer> reputations = Map.of("fighters guild", 10);
        Set<String> expelled = Set.of("thieves guild");
        byte[] v6 = SaveFormat.serialize(snapshot(ranks, reputations, expelled));
        byte[] v5 = Arrays.copyOf(v6, v6.length - 75);
        v5[7] = 5;
        SaveSnapshot restored = SaveFormat.deserialize(v5);
        assertEquals(ranks, restored.factionRanks());
        assertEquals(Map.of(), restored.factionReputations());
        assertEquals(Set.of(), restored.expelledFactions());
        assertEquals(17, restored.playerReputation());
    }

    @Test
    void emptyV6TailsTruncateToV5() throws IOException {
        // Empty tails are three 4-byte zero counts (rep map,
        // expelled list, placed-enabled): drop 12 bytes and stamp
        // v5; ranks still read back, rep/expelled default empty.
        Map<String, Integer> ranks = Map.of("fighters guild", 2);
        byte[] v6 = SaveFormat.serialize(snapshot(ranks, Map.of(), Set.of()));
        byte[] v5 = Arrays.copyOf(v6, v6.length - 36);
        v5[7] = 5;
        SaveSnapshot restored = SaveFormat.deserialize(v5);
        assertEquals(ranks, restored.factionRanks());
        assertEquals(Map.of(), restored.factionReputations());
        assertEquals(Set.of(), restored.expelledFactions());
    }

    @Test
    void currentVersionIsTen() {
        assertEquals(20, SaveFormat.CURRENT_FORMAT_VERSION);
        assertEquals(1, SaveFormat.MIN_FORMAT_VERSION);
    }
}
