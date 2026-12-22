package io.github.jvmmw.debug;

import java.util.function.Supplier;

/**
 * Live crafting-state readout for the engine console
 * (player.crafting): the skill values, progress, and derived
 * roll terms the brew, repair, recharge, and self-enchant
 * rolls read. Bound by JvmMwApp once the game runs; unbound
 * headless, where the command only reports zeroes.
 */
public final class CraftingProbe {

    public record Snapshot(int alchemy, int enchant, int armorer, int acrobatics, double alchemyProgress,
                           double enchantProgress, double armorerProgress, double acrobaticsProgress,
                           int strength, int intelligence, int luck, double fatigueTerm,
                           double alchemyFactor, double repairChanceX) {
    }

    private static volatile Supplier<Snapshot> supplier;

    private CraftingProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier) {
        CraftingProbe.supplier = supplier;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }
}
