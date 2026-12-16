package io.github.jvmmw.esm;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.actor.PlayerStats;

import java.util.List;

/**
 * Using potions and ingredients. Potion restore effects add their
 * midpoint magnitude times duration once, clamped to the base pools
 * and player attributes. Ingredients roll their first effect only,
 * with a fixed small restore amount until effect base costs (MGEF
 * records) land.
 */
public final class UseRules {
    public static final int EFFECT_RESTORE_ATTRIBUTE = 74;
    public static final int EFFECT_RESTORE_HEALTH = 75;
    public static final int EFFECT_RESTORE_MAGICKA = 76;
    public static final int EFFECT_RESTORE_FATIGUE = 77;

    /** Temporary fixed ingredient restore amount until MGEF base costs land. */
    public static final int INGREDIENT_RESTORE_AMOUNT = 5;

    private static final int SKILL_ALCHEMY = 16;
    private static final int ATTRIBUTE_INTELLIGENCE = 1;
    private static final int ATTRIBUTE_LUCK = 7;

    private UseRules() {
    }

    /** Midpoint magnitude times duration (at least one), never negative. */
    public static int restoreAmount(EsmEffect effect) {
        if (effect == null) {
            return 0;
        }
        long midpoint = ((long) effect.magnMin + effect.magnMax) / 2;
        long amount = midpoint * Math.max(1, effect.duration);
        if (amount <= 0) {
            return 0;
        }
        return amount > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) amount;
    }

    /** Applies every restore effect of a potion to the drinker. */
    public static void applyPotion(List<EsmEffect> effects, ActorVitals vitals, PlayerStats stats) {
        if (effects == null) {
            return;
        }
        for (EsmEffect effect : effects) {
            if (effect == null) {
                continue;
            }
            int amount = restoreAmount(effect);
            switch (effect.effectId) {
                case EFFECT_RESTORE_HEALTH -> {
                    if (vitals != null) {
                        vitals.health = Math.min(vitals.baseHealth, vitals.health + amount);
                    }
                }
                case EFFECT_RESTORE_MAGICKA -> {
                    if (vitals != null) {
                        vitals.magicka = Math.min(vitals.baseMagicka, vitals.magicka + amount);
                    }
                }
                case EFFECT_RESTORE_FATIGUE -> {
                    if (vitals != null) {
                        vitals.fatigue = Math.min(vitals.baseFatigue, vitals.fatigue + amount);
                    }
                }
                case EFFECT_RESTORE_ATTRIBUTE -> {
                    if (stats != null) {
                        stats.setAttribute(effect.attribute,
                            stats.attribute(effect.attribute) + amount);
                    }
                }
                default -> {
                    // Other effects do nothing yet.
                }
            }
        }
    }

    public static boolean isPotion(EsmObject obj) {
        return obj != null && "ALCH".equals(obj.rec);
    }

    public static boolean isIngredient(EsmObject obj) {
        return obj != null && "INGR".equals(obj.rec);
    }

    public static boolean isBook(EsmObject obj) {
        return obj != null && "BOOK".equals(obj.rec);
    }

    /** Ingredient success mark: Alchemy + 0.2*Intelligence + 0.1*Luck. */
    public static double rollIngredientChance(PlayerStats stats) {
        if (stats == null) {
            return 0.0;
        }
        return stats.skill(SKILL_ALCHEMY)
            + 0.2 * stats.attribute(ATTRIBUTE_INTELLIGENCE)
            + 0.1 * stats.attribute(ATTRIBUTE_LUCK);
    }

    /** A roll of 0..99 at or under the mark finds the first effect. */
    public static boolean ingredientRollSucceeds(PlayerStats stats, int roll) {
        return roll <= rollIngredientChance(stats);
    }

    /**
     * Applies a successful ingredient's first effect when it is one of
     * the restore effects, for the fixed temporary amount above.
     * Attribute restores use the first ingredient attribute id.
     */
    public static void applyIngredient(EsmObject obj, ActorVitals vitals, PlayerStats stats) {
        if (obj == null || obj.ingredientEffects == null || obj.ingredientEffects.length == 0) {
            return;
        }
        switch (obj.ingredientEffects[0]) {
            case EFFECT_RESTORE_HEALTH -> {
                if (vitals != null) {
                    vitals.health = Math.min(vitals.baseHealth,
                        vitals.health + INGREDIENT_RESTORE_AMOUNT);
                }
            }
            case EFFECT_RESTORE_MAGICKA -> {
                if (vitals != null) {
                    vitals.magicka = Math.min(vitals.baseMagicka,
                        vitals.magicka + INGREDIENT_RESTORE_AMOUNT);
                }
            }
            case EFFECT_RESTORE_FATIGUE -> {
                if (vitals != null) {
                    vitals.fatigue = Math.min(vitals.baseFatigue,
                        vitals.fatigue + INGREDIENT_RESTORE_AMOUNT);
                }
            }
            case EFFECT_RESTORE_ATTRIBUTE -> {
                if (stats != null && obj.ingredientAttributes != null
                    && obj.ingredientAttributes.length > 0) {
                    int attribute = obj.ingredientAttributes[0];
                    stats.setAttribute(attribute,
                        stats.attribute(attribute) + INGREDIENT_RESTORE_AMOUNT);
                }
            }
            default -> {
                // Non-restore first effects do nothing yet.
            }
        }
    }
}
