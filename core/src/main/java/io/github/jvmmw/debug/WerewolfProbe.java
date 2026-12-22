package io.github.jvmmw.debug;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Live player werewolf readout and toggle for the engine console
 * (player.werewolf). Bound by JvmMwApp once the game runs; unbound
 * headless, where the command only reports.
 */
public final class WerewolfProbe {

    public record Snapshot(boolean werewolf, int kills) {
    }

    private static volatile Supplier<Snapshot> supplier;
    private static volatile Consumer<Boolean> setter;

    private WerewolfProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier, Consumer<Boolean> setter) {
        WerewolfProbe.supplier = supplier;
        WerewolfProbe.setter = setter;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }

    public static void setWerewolf(boolean werewolf) {
        Consumer<Boolean> current = setter;
        if (current != null) {
            current.accept(werewolf);
        }
    }
}
