package io.github.jvmmw.debug;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Live dialogue state for the engine console (player.dialogue):
 * known-topic count and sample, the live weather code the
 * dialogue filter reads, player race/gender identity, and
 * faction ranks. Bound by JvmMwApp once the game runs; unbound
 * headless, where the command only reports zeroes.
 */
public final class DialogueProbe {

    public record Snapshot(int knownTopicCount, List<String> knownTopicsSample, int weather,
                           String playerRace, boolean playerFemale, Map<String, Integer> factionRanks) {
    }

    private static volatile Supplier<Snapshot> supplier;

    private DialogueProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier) {
        DialogueProbe.supplier = supplier;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }
}
