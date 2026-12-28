package io.github.jvmmw.save;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch-next10 slice 3: faction ranks in the v5 save tail.
 *
 * <p>Upstream anchor @ f4bec41: components/esm3/npcstats.cpp
 * (NPCStats::write writes FARA when the player is in a faction;
 * readState restores member ranks). The Java v5 tail is one
 * count+sorted-entries section after the v4 player-reputation
 * int, so v1-v4 bodies stay byte-identical prefixes. Hand-built
 * legacy bodies follow ActorReputationsSaveTest's style
 * (unmodified): serialize, drop the tail bytes, stamp the older
 * version at byte 7 (magic 0-3, version int 4-7 big-endian).
 * Limitation: negative restored ranks are stored raw (matching
 * upstream readState), so 300 survives the round trip.
 */
class FactionRankSaveTest {

    private static SaveFormat.Header header(String description, int level) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(level)
                .playerCellName("Balmora")
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static SaveSnapshot snapshot(Map<String, Integer> ranks) {
        return SaveSnapshot.builder(header("FactionRanks", 3))
                .playerReputation(17)
                .factionRanks(ranks)
                .build();
    }

    @Test
    void v5RoundTripIsByteStable() throws IOException {
        Map<String, Integer> ranks = Map.of(
            "fighters guild", 2,
            "mages guild", 0,
            "thieves guild", 7);
        byte[] bytes = SaveFormat.serialize(snapshot(ranks));
        assertEquals(21, bytes[7]);
        SaveSnapshot restored = SaveFormat.deserialize(bytes);
        assertEquals(ranks, restored.factionRanks());
        assertEquals(17, restored.playerReputation());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(restored)));
    }

    @Test
    void v4BodyDefaultsToEmptyRanks() throws IOException {
        // Drop the v5 tail (count 4 + entries (4+14+4) + (4+11+4) = 45)
        // plus the empty v6 tails (reps count 4 + expelled count 4 +
        // enabled count 4), the empty v7-v17 tails, the empty v18
        // remainder tail (16) and the empty v19 tail (8) to reach
        // the v4 body end.
        Map<String, Integer> ranks = Map.of("fighters guild", 2, "mages guild", 0);
        byte[] v5 = SaveFormat.serialize(snapshot(ranks));
        byte[] v4 = Arrays.copyOf(v5, v5.length - 81);
        v4[7] = 4;
        SaveSnapshot restored = SaveFormat.deserialize(v4);
        assertEquals(Map.of(), restored.factionRanks());
        assertEquals(17, restored.playerReputation());
    }

    @Test
    void emptyRanksSurviveV4Stamp() throws IOException {
        byte[] v5 = SaveFormat.serialize(snapshot(Map.of()));
        byte[] v4 = Arrays.copyOf(v5, v5.length - 28);
        v4[7] = 4;
        assertEquals(Map.of(), SaveFormat.deserialize(v4).factionRanks());
    }

    @Test
    void negativeAndLargeRanksRoundTripRaw() throws IOException {
        Map<String, Integer> ranks = Map.of("a guild", -3, "b guild", 300);
        SaveSnapshot restored = SaveFormat.deserialize(SaveFormat.serialize(snapshot(ranks)));
        assertEquals(ranks, restored.factionRanks());
    }

    @Test
    void currentVersionIsTen() {
        // v8 landed in batch-next13 (placed locks by cell); pins
        // below still read v5 tails.
        assertEquals(21, SaveFormat.CURRENT_FORMAT_VERSION);
        assertEquals(1, SaveFormat.MIN_FORMAT_VERSION);
    }
}
