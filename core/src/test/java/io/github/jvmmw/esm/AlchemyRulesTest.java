package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Alchemy shared effects, apparatus tiers, brew counts, and readiness. */
class AlchemyRulesTest {
    private static EsmObject ingredient(String id, float weight, int... effects) {
        EsmObject obj = new EsmObject();
        obj.rec = "INGR";
        obj.id = id;
        obj.weight = weight;
        for (int i = 0; i < 4; i++) {
            obj.ingredientEffects[i] = i < effects.length ? effects[i] : -1;
            obj.ingredientSkills[i] = -1;
            obj.ingredientAttributes[i] = -1;
        }
        return obj;
    }

    private static EsmMagicEffect mgef(int index, float baseCost, int flags) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.baseCost = baseCost;
        mgef.flags = flags;
        return mgef;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    @Test
    void sharedEffectsAndSlotRules() {
        EsmObject a = ingredient("ing_a", 2f, 14, 15);
        EsmObject b = ingredient("ing_b", 4f, 15, 16);
        EsmObject b2 = ingredient("ing_c", 1f, 15, 16);
        // 15 is shared by all three; 16 by the b pair (alchemy.cpp:58-86 pairs).
        assertEquals(List.of(new AlchemyRules.EffectKey(15, -1), new AlchemyRules.EffectKey(16, -1)),
            AlchemyRules.listEffects(List.of(a, b, b2)));
        assertEquals(List.of(), AlchemyRules.listEffects(List.of(a)));
        assertEquals(2, AlchemyRules.countIngredients(java.util.Arrays.asList(a, null, b, null)));
        // first free slot; duplicate id and full slots refuse.
        assertEquals(1, AlchemyRules.addIngredientSlot(java.util.Arrays.asList(a, null, null, null), b));
        assertEquals(-1, AlchemyRules.addIngredientSlot(java.util.Arrays.asList(a, null, null, null), a));
        assertEquals(-1, AlchemyRules.addIngredientSlot(List.of(a, b, b2, a), ingredient("ing_d", 1f, 14)));
        // average weight (2 + 4) / 2 = 3.
        assertEquals(3f, AlchemyRules.averageIngredientWeight(List.of(a, b)), 0.0001f);
    }

    @Test
    void apparatusTiersAdjustValues() {
        float[] tools = AlchemyRules.emptyTools();
        tools[AlchemyRules.TOOL_RETORT] = 2f;
        // positive, retort only: quality = tool quality 2 -> add.
        assertEquals(12f, AlchemyRules.applyTools(0, 10f, tools), 0.0001f);
        // harmful uses the alembic: quality = 1 + 1 = 2 -> divide.
        float[] alembic = AlchemyRules.emptyTools();
        alembic[AlchemyRules.TOOL_ALEMBIC] = 1f;
        assertEquals(5f, AlchemyRules.applyTools(MagicRules.FLAG_HARMFUL, 10f, alembic), 0.0001f);
        // retort + calcinator, magnitude and duration: 2*1 + 2 = 4 -> add.
        float[] both = AlchemyRules.emptyTools();
        both[AlchemyRules.TOOL_RETORT] = 1f;
        both[AlchemyRules.TOOL_CALCINATOR] = 2f;
        assertEquals(14f, AlchemyRules.applyTools(0, 10f, both), 0.0001f);
        // calcinator only with no magnitude: quality = 3 + 0.5 -> add.
        float[] calc = AlchemyRules.emptyTools();
        calc[AlchemyRules.TOOL_CALCINATOR] = 3f;
        assertEquals(13.5f, AlchemyRules.applyTools(MagicRules.FLAG_NO_MAGNITUDE, 10f, calc), 0.0001f);
        // no tools: unchanged.
        assertEquals(10f, AlchemyRules.applyTools(0, 10f, AlchemyRules.emptyTools()), 0.0001f);
    }

    @Test
    void brewQuantificationAndGates() {
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2f, 0));
        float[] tools = AlchemyRules.emptyTools();
        tools[AlchemyRules.TOOL_MORTAR_PESTLE] = 1f;
        // factor = 50 + 0.1*40 + 0.1*20 = 56; x = 56 * 1 * 0.5 = 28; value = (int)(28*2) = 56.
        // magnitude = 28 / fPotionT1MagMult(1.5) / baseCost 2 = 9.33 -> 9;
        // duration = 28 / fPotionT1DurMult(0.5) / 2 = 28, no other apparatus.
        AlchemyRules.Brew brew = AlchemyRules.computeBrew(List.of(a, b), tools, 50f, 40f, 20f, byIndex);
        assertEquals(56, brew.value());
        assertEquals(1, brew.effects().size());
        assertEquals(9, brew.effects().get(0).magnMin);
        assertEquals(28, brew.effects().get(0).duration);
        // no mortar: empty brew, value 0.
        AlchemyRules.Brew noMortar = AlchemyRules.computeBrew(List.of(a, b), AlchemyRules.emptyTools(),
            50f, 40f, 20f, byIndex);
        assertEquals(0, noMortar.effects().size());
        assertEquals(0, noMortar.value());
        // fewer than two ingredients: empty brew.
        assertEquals(0, AlchemyRules.computeBrew(List.of(a), tools, 50f, 40f, 20f, byIndex).effects().size());
    }

    @Test
    void readinessOrderAndBrewCount() {
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        EsmObject c = ingredient("ing_c", 1f, 15);
        float[] tools = AlchemyRules.emptyTools();
        tools[AlchemyRules.TOOL_MORTAR_PESTLE] = 1f;
        List<AlchemyRules.EffectKey> shared = AlchemyRules.listEffects(List.of(a, b));
        // mortar gate first, then ingredient count, then name, then effects.
        assertEquals(AlchemyRules.Result.NO_MORTAR_AND_PESTLE,
            AlchemyRules.readyStatus(List.of(a), AlchemyRules.emptyTools(), "", List.of()));
        assertEquals(AlchemyRules.Result.LESS_THAN_TWO_INGREDIENTS,
            AlchemyRules.readyStatus(List.of(a), tools, "", List.of()));
        assertEquals(AlchemyRules.Result.NO_NAME,
            AlchemyRules.readyStatus(List.of(a, b), tools, "", shared));
        assertEquals(AlchemyRules.Result.NO_EFFECTS,
            AlchemyRules.readyStatus(List.of(a, c), tools, "Potion", List.of()));
        assertEquals(AlchemyRules.Result.SUCCESS,
            AlchemyRules.readyStatus(List.of(a, b), tools, "Potion", shared));
        // scarcest slotted ingredient limits the brew: min(3, 5, 2) = 2.
        assertEquals(2, AlchemyRules.countPotionsToBrew(AlchemyRules.Result.SUCCESS,
            java.util.Arrays.asList(3, 5, null, 2)));
        assertEquals(0, AlchemyRules.countPotionsToBrew(AlchemyRules.Result.NO_NAME,
            java.util.Arrays.asList(3, 5)));
        // brew roll: factor 50 succeeds at roll 50, fails at 51.
        assertTrue(AlchemyRules.brewSucceeds(50f, 50));
        assertFalse(AlchemyRules.brewSucceeds(50f, 51));
        // alchemy.cpp:343-345: factor = Alchemy + 0.1*Intelligence + 0.1*Luck,
        // so skill 50, intelligence 40, luck 30 gives 50 + 4 + 3 = 57.
        assertEquals(57f, AlchemyRules.alchemyFactor(50f, 40f, 30f), 0.0001f);
        // suggested name comes from the first shared effect.
        assertEquals("Fire Damage", AlchemyRules.suggestPotionName(shared, id -> "Fire Damage"));
        assertEquals("", AlchemyRules.suggestPotionName(List.of(), id -> "Fire Damage"));
    }

    @Test
    void wortThresholdsRevealIngredientEffects() {
        // thresholds 15/30/45/60 by slot index.
        assertTrue(AlchemyRules.knownEffect(0, 15f));
        assertFalse(AlchemyRules.knownEffect(0, 14f));
        assertTrue(AlchemyRules.knownEffect(2, 30f));
        assertFalse(AlchemyRules.knownEffect(2, 29f));
        EsmObject ing = ingredient("ing_a", 1f, 14, 15, 16, 17);
        // skill 15 reveals slot 0 only; skill 60 reveals all four.
        assertEquals(List.of(14), AlchemyRules.revealedEffectIds(ing, 15f));
        assertEquals(List.of(14, 15, 16, 17), AlchemyRules.revealedEffectIds(ing, 60f));
        assertEquals(List.of(), AlchemyRules.revealedEffectIds(ing, 14f));
    }
}
