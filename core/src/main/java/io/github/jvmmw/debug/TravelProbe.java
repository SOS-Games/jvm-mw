package io.github.jvmmw.debug;

import java.util.List;
import java.util.function.Supplier;

/**
 * Live travel-service readout for the engine console
 * (player.travel): the talking actor's priced destinations
 * ({@code label|price|hours} rows), whether the merchant cell
 * is interior (flat fare, no clock), and the player's gold.
 * Bound by JvmMwApp once the game runs; unbound headless.
 */
public final class TravelProbe {

    public record Snapshot(boolean merchantInterior, int playerGold, List<String> entries) {
    }

    private static volatile Supplier<Snapshot> supplier;

    private TravelProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier) {
        TravelProbe.supplier = supplier;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }
}
