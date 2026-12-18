package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Alchemy pure rules: shared-effect listing, apparatus quality
 * adjustment, brew quantification, readiness, and brew counts.
 * Ported from mwmechanics/alchemy.cpp. Ingredient slots are
 * {@link EsmObject} records (null = empty slot); tool qualities
 * arrive as a float[4] by apparatus type (NaN = empty slot),
 * since Java parses no AADT type or quality yet.
 */
public final class AlchemyRules {
    /** Apparatus types (loadappa.hpp:27-33 @ f4bec41). */
    public static final int TOOL_MORTAR_PESTLE = 0;
    public static final int TOOL_ALEMBIC = 1;
    public static final int TOOL_CALCINATOR = 2;
    public static final int TOOL_RETORT = 3;
    public static final int TOOL_COUNT = 4;

    /** Ingredient effect slots per record (alchemy.cpp:30 @ f4bec41). */
    public static final int EFFECTS_PER_INGREDIENT = 4;

    /** Vanilla GMST fPotionStrengthMult (alchemy.cpp:161-166 @ f4bec41). */
    public static final float POTION_STRENGTH_MULT = 0.5f;
    /** Vanilla GMST fPotionT1MagMult (alchemy.cpp:184-188 @ f4bec41). */
    public static final float POTION_T1_MAG_MULT = 1.5f;
    /** Vanilla GMST fPotionT1DurMult (alchemy.cpp:193-197 @ f4bec41). */
    public static final float POTION_T1_DUR_MULT = 0.5f;
    /** Vanilla GMST fWortChanceValue (alchemy.cpp:518-524 @ f4bec41). */
    public static final float WORT_CHANCE_VALUE = 15f;

    /** Create readiness outcomes (alchemy.hpp Result @ f4bec41). */
    public enum Result {
        SUCCESS, NO_MORTAR_AND_PESTLE, LESS_THAN_TWO_INGREDIENTS, NO_NAME, NO_EFFECTS, RANDOM_FAILURE
    }

    /** One shared effect: effect index plus its skill or attribute id. */
    public record EffectKey(int effectId, int arg) {
    }

    /** Quantified brew output: effect lines and the potion value. */
    public record Brew(List<EsmEffect> effects, int value) {
    }

    private AlchemyRules() {
    }

    /** Empty tool slot quality array slot (NaN marks no tool). */
    public static float[] emptyTools() {
        float[] tools = new float[TOOL_COUNT];
        java.util.Arrays.fill(tools, Float.NaN);
        return tools;
    }

    private static boolean toolPresent(float[] tools, int type) {
        return tools != null && type >= 0 && type < tools.length && !Float.isNaN(tools[type]);
    }

    private static float toolQuality(float[] tools, int type) {
        return toolPresent(tools, type) ? tools[type] : 0f;
    }

    /**
     * Effect key of one ingredient slot. OpenMW alchemy.cpp:32-40
     * @ f4bec41 (toKey): empty effect slot gives no key; the skill
     * id wins over the attribute id when both are set. Null when
     * the ingredient or the effect slot is empty (-1 in Java).
     */
    public static EffectKey toKey(EsmObject ingredient, int i) {
        if (ingredient == null || i < 0 || i >= EFFECTS_PER_INGREDIENT) {
            return null;
        }
        int effectId = ingredient.ingredientEffects[i];
        if (effectId < 0) {
            return null;
        }
        int arg = ingredient.ingredientSkills[i];
        if (arg < 0) {
            arg = ingredient.ingredientAttributes[i];
        }
        return new EffectKey(effectId, arg);
    }

    /** Whether an ingredient carries this key (alchemy.cpp:42-50 @ f4bec41). */
    public static boolean containsEffect(EsmObject ingredient, EffectKey effect) {
        if (effect == null) {
            return false;
        }
        for (int j = 0; j < EFFECTS_PER_INGREDIENT; j++) {
            EffectKey key = toKey(ingredient, j);
            if (effect.equals(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Effects shared by at least two slotted ingredients, in
     * slot-pair order. OpenMW alchemy.cpp:58-86 @ f4bec41
     * (listEffects): outer slot ascending, inner slot ascending,
     * effect slots ascending, duplicates skipped.
     */
    public static List<EffectKey> listEffects(List<EsmObject> slots) {
        List<EffectKey> effects = new ArrayList<>();
        if (slots == null) {
            return effects;
        }
        for (int i = 0; i + 1 < slots.size(); i++) {
            EsmObject first = slots.get(i);
            if (first == null) {
                continue;
            }
            for (int j = i + 1; j < slots.size(); j++) {
                EsmObject second = slots.get(j);
                if (second == null) {
                    continue;
                }
                for (int k = 0; k < EFFECTS_PER_INGREDIENT; k++) {
                    EffectKey key = toKey(first, k);
                    if (key == null || effects.contains(key)) {
                        continue;
                    }
                    if (containsEffect(second, key)) {
                        effects.add(key);
                    }
                }
            }
        }
        return effects;
    }

    /** Number of filled ingredient slots (alchemy.cpp:348-357 @ f4bec41). */
    public static int countIngredients(List<EsmObject> slots) {
        int count = 0;
        if (slots != null) {
            for (EsmObject slot : slots) {
                if (slot != null) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * First free slot for an ingredient, or -1. OpenMW
     * alchemy.cpp:452-476 @ f4bec41 (addIngredient): the first
     * empty slot wins; a duplicate record id anywhere refuses.
     */
    public static int addIngredientSlot(List<EsmObject> slots, EsmObject ingredient) {
        if (slots == null || ingredient == null) {
            return -1;
        }
        int slot = -1;
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i) == null) {
                slot = i;
                break;
            }
        }
        if (slot == -1) {
            return -1;
        }
        for (EsmObject held : slots) {
            if (held != null && ingredient.id != null && ingredient.id.equalsIgnoreCase(held.id)) {
                return -1;
            }
        }
        return slot;
    }

    /**
     * Apparatus quality adjustment of one magnitude or duration.
     * OpenMW alchemy.cpp:88-145 @ f4bec41 (applyTools): the
     * alembic serves harmful effects, the retort the rest; with
     * calcinator and tool both present the qualities blend, with
     * one present its setup applies, with neither nothing
     * changes. Positive results add the quality; harmful
     * division results divide by it.
     */
    public static float applyTools(int flags, float value, float[] tools) {
        boolean magnitude = (flags & MagicRules.FLAG_NO_MAGNITUDE) == 0;
        boolean duration = (flags & MagicRules.FLAG_NO_DURATION) == 0;
        boolean negative = (flags & MagicRules.FLAG_HARMFUL) != 0;
        int tool = negative ? TOOL_ALEMBIC : TOOL_RETORT;

        boolean hasTool = toolPresent(tools, tool);
        boolean hasCalcinator = toolPresent(tools, TOOL_CALCINATOR);
        int setup;
        if (hasTool && hasCalcinator) {
            setup = 1;
        } else if (hasTool) {
            setup = 2;
        } else if (hasCalcinator) {
            setup = 3;
        } else {
            return value;
        }

        float toolQuality = setup == 1 || setup == 2 ? toolQuality(tools, tool) : 0f;
        float calcinatorQuality = setup == 1 || setup == 3 ? toolQuality(tools, TOOL_CALCINATOR) : 0f;

        float quality = 1f;
        switch (setup) {
            case 1:
                quality = negative ? 2 * toolQuality + 3 * calcinatorQuality
                    : (magnitude && duration ? 2 * toolQuality + calcinatorQuality
                        : 2 / 3.0f * (toolQuality + calcinatorQuality) + 0.5f);
                break;
            case 2:
                quality = negative ? 1 + toolQuality : (magnitude && duration ? toolQuality : toolQuality + 0.5f);
                break;
            case 3:
                quality = magnitude && duration ? calcinatorQuality : calcinatorQuality + 0.5f;
                break;
            default:
                break;
        }

        if (setup == 3 || !negative) {
            return value + quality;
        }
        if (quality == 0f) {
            throw new IllegalStateException("invalid derived alchemy apparatus quality");
        }
        return value / quality;
    }

    /** General alchemy factor (alchemy.cpp:339-346 @ f4bec41). */
    public static float alchemyFactor(float alchemySkill, float intelligence, float luck) {
        return alchemySkill + 0.1f * intelligence + 0.1f * luck;
    }

    /** Whether this potion effect index is known at this skill (alchemy.cpp:515-524 @ f4bec41). */
    public static boolean knownEffect(int potionEffectIndex, float alchemySkill) {
        return (potionEffectIndex <= 1 && alchemySkill >= WORT_CHANCE_VALUE)
            || (potionEffectIndex <= 3 && alchemySkill >= WORT_CHANCE_VALUE * 2)
            || (potionEffectIndex <= 5 && alchemySkill >= WORT_CHANCE_VALUE * 3)
            || (potionEffectIndex <= 7 && alchemySkill >= WORT_CHANCE_VALUE * 4);
    }

    /**
     * Ingredient effect ids revealed at this skill, in slot order.
     * OpenMW alchemy.cpp:604-632 @ f4bec41 (effectsDescription):
     * stops at the first index whose wort threshold the skill
     * misses. Returns ids only; the display strings are built by
     * the caller's effect-string code.
     */
    public static List<Integer> revealedEffectIds(EsmObject ingredient, float alchemySkill) {
        List<Integer> revealed = new ArrayList<>();
        if (ingredient == null) {
            return revealed;
        }
        for (int i = 0; i < EFFECTS_PER_INGREDIENT; i++) {
            if (alchemySkill < WORT_CHANCE_VALUE * (i + 1)) {
                break;
            }
            int effectId = ingredient.ingredientEffects[i];
            if (effectId >= 0) {
                revealed.add(effectId);
            }
        }
        return revealed;
    }

    /**
     * Quantified brew for the current slots. OpenMW
     * alchemy.cpp:147-237 @ f4bec41 (updateEffects): fewer than
     * two ingredients or no mortar means no effects and value 0;
     * otherwise x = factor * mortar quality * fPotionStrengthMult,
     * value = (int)(x * iAlchemyMod), and each shared effect gets
     * magnitude x / fPotionT1MagMult / baseCost (1 when the
     * effect has no magnitude) and duration likewise, apparatus
     * adjusted, rounded, and kept only when both stay positive.
     * A non-positive base cost throws, as in OpenMW.
     */
    public static Brew computeBrew(List<EsmObject> slots, float[] tools, float alchemySkill, float intelligence,
                                   float luck, EsmMagicEffect[] byIndex) {
        if (countIngredients(slots) < 2 || !toolPresent(tools, TOOL_MORTAR_PESTLE)) {
            return new Brew(List.of(), 0);
        }
        float x = alchemyFactor(alchemySkill, intelligence, luck);
        x *= toolQuality(tools, TOOL_MORTAR_PESTLE);
        x *= POTION_STRENGTH_MULT;
        int value = (int) (x * MagicRules.ALCHEMY_MOD);

        List<EsmEffect> effects = new ArrayList<>();
        for (EffectKey key : listEffects(slots)) {
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, key.effectId());
            if (mgef == null) {
                continue;
            }
            if (mgef.baseCost <= 0) {
                throw new IllegalArgumentException("invalid base cost for magic effect " + key.effectId());
            }
            float magnitude = (mgef.flags & MagicRules.FLAG_NO_MAGNITUDE) != 0 ? 1.0f
                : (x / POTION_T1_MAG_MULT) / mgef.baseCost;
            float duration = (mgef.flags & MagicRules.FLAG_NO_DURATION) != 0 ? 1.0f
                : (x / POTION_T1_DUR_MULT) / mgef.baseCost;
            if ((mgef.flags & MagicRules.FLAG_NO_MAGNITUDE) == 0) {
                magnitude = applyTools(mgef.flags, magnitude, tools);
            }
            if ((mgef.flags & MagicRules.FLAG_NO_DURATION) == 0) {
                duration = applyTools(mgef.flags, duration, tools);
            }
            duration = Math.round(duration);
            magnitude = Math.round(magnitude);
            if (magnitude > 0 && duration > 0) {
                int skill = -1;
                int attribute = -1;
                if ((mgef.flags & SpellMakingRules.FLAG_TARGET_SKILL) != 0) {
                    skill = key.arg();
                } else if ((mgef.flags & SpellMakingRules.FLAG_TARGET_ATTRIBUTE) != 0) {
                    attribute = key.arg();
                }
                int mag = (int) magnitude;
                int dur = (int) duration;
                effects.add(new EsmEffect(key.effectId(), skill, attribute, 0, 0, dur, mag, mag));
            }
        }
        return new Brew(effects, value);
    }

    /**
     * Create readiness in check order. OpenMW alchemy.cpp:526-541
     * @ f4bec41 (getReadyStatus): mortar, ingredient count, name,
     * shared effects.
     */
    public static Result readyStatus(List<EsmObject> slots, float[] tools, String potionName,
                                     List<EffectKey> effects) {
        if (!toolPresent(tools, TOOL_MORTAR_PESTLE)) {
            return Result.NO_MORTAR_AND_PESTLE;
        }
        if (countIngredients(slots) < 2) {
            return Result.LESS_THAN_TWO_INGREDIENTS;
        }
        if (potionName == null || potionName.isEmpty()) {
            return Result.NO_NAME;
        }
        if (effects == null || effects.isEmpty()) {
            return Result.NO_EFFECTS;
        }
        return Result.SUCCESS;
    }

    /**
     * Potions brewable at once: the scarcest slotted ingredient
     * count, or 0 when not ready. OpenMW alchemy.cpp:359-376
     * @ f4bec41 (countPotionsToBrew). slotCounts aligns with slots;
     * null entries read as empty slots.
     */
    public static int countPotionsToBrew(Result readyStatus, List<Integer> slotCounts) {
        if (readyStatus != Result.SUCCESS) {
            return 0;
        }
        int toBrew = -1;
        if (slotCounts != null) {
            for (Integer count : slotCounts) {
                if (count == null) {
                    continue;
                }
                if ((count > 0 && count < toBrew) || toBrew < 0) {
                    toBrew = count;
                }
            }
        }
        return toBrew;
    }

    /**
     * Whether one brew roll succeeds. OpenMW alchemy.cpp:580-584
     * @ f4bec41 (createSingle): fails when the roll beats the
     * alchemy factor.
     */
    public static boolean brewSucceeds(float alchemyFactor, int roll0to99) {
        return !(alchemyFactor < roll0to99);
    }

    /**
     * Suggested potion name: the first shared effect's text.
     * OpenMW alchemy.cpp:595-602 @ f4bec41 (suggestPotionName)
     * returns the first EffectKey's string; Java has no EffectKey
     * text, so the caller supplies the name lookup.
     */
    public static String suggestPotionName(List<EffectKey> effects, java.util.function.IntFunction<String> nameOf) {
        if (effects == null || effects.isEmpty()) {
            return "";
        }
        String name = nameOf == null ? null : nameOf.apply(effects.get(0).effectId());
        return name == null ? "" : name;
    }

    /**
     * Average ingredient weight for the potion record. OpenMW
     * alchemy.cpp:303-308 @ f4bec41 (addPotion): summed weights
     * over the filled-slot count.
     */
    public static float averageIngredientWeight(List<EsmObject> slots) {
        float weight = 0f;
        int count = 0;
        if (slots != null) {
            for (EsmObject slot : slots) {
                if (slot != null) {
                    weight += slot.weight;
                    count++;
                }
            }
        }
        return count > 0 ? weight / count : 0f;
    }
}
