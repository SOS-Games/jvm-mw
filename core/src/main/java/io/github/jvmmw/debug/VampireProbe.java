package io.github.jvmmw.debug;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Live player vampire readout and toggle for the engine console
 * (player.vampire). Bound by JvmMwApp once the game runs; unbound
 * headless, where the command only reports.
 */
public final class VampireProbe {

    public record Snapshot(boolean vampire, int clan) {
    }

    private static volatile Supplier<Snapshot> supplier;
    private static volatile BiConsumer<Boolean, Integer> setter;

    private VampireProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier, BiConsumer<Boolean, Integer> setter) {
        VampireProbe.supplier = supplier;
        VampireProbe.setter = setter;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }

    public static void setVampire(boolean on, int clan) {
        BiConsumer<Boolean, Integer> current = setter;
        if (current != null) {
            current.accept(on, clan);
        }
    }
}
