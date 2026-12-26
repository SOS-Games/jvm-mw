package io.github.jvmmw.actor;

import io.github.jvmmw.esm.AlchemyRules;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Station flow over AlchemyRules: held-apparatus tier resolution,
 * combine planning, per-attempt spend/earn outcomes, and the
 * generated potion inputs.
 */
class AlchemyStationRulesTest {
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

    private static EsmObject apparatus(String id, int type, float quality) {
        EsmObject obj = new EsmObject();
        obj.rec = "APPA";
        obj.id = id;
        obj.apparatusType = type;
        obj.apparatusQuality = quality;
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

    private static float[] mortarTools(float quality) {
        float[] tools = AlchemyRules.emptyTools();
        tools[AlchemyRules.TOOL_MORTAR_PESTLE] = quality;
        return tools;
    }

    // skill 50, intelligence 40, luck 20 with mortar quality 1:
    // factor 56, x = 28, value 56, magnitude 9, duration 28 (see
    // AlchemyRulesTest.brewQuantificationAndGates).
    private static AlchemyStationRules.BrewPlan successPlan() {
        EsmObject a = ingredient("ing_a", 2f, 14);
        EsmObject b = ingredient("ing_b", 4f, 14);
        return AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f), "Potion",
            List.of(3, 2), 5, 50f, 40f, 20f, byIndex(mgef(14, 2f, 0)));
    }

    @Test
    void resolveToolsPicksBestQualityPerType() {
        // alchemy.cpp:396-416 @ f4bec41: highest quality per type wins.
        var resolved = AlchemyStationRules.resolveTools(List.of(
            apparatus("mortar_basic", AlchemyRules.TOOL_MORTAR_PESTLE, 1f),
            apparatus("mortar_grand", AlchemyRules.TOOL_MORTAR_PESTLE, 3f),
            apparatus("mortar_mid", AlchemyRules.TOOL_MORTAR_PESTLE, 2f),
            apparatus("alembic_mid", AlchemyRules.TOOL_ALEMBIC, 2f),
            apparatus("retort_grand", AlchemyRules.TOOL_RETORT, 4f)));
        assertEquals(3f, resolved.qualities()[AlchemyRules.TOOL_MORTAR_PESTLE], 0.0001f);
        assertEquals("mortar_grand", resolved.toolIds()[AlchemyRules.TOOL_MORTAR_PESTLE]);
        assertEquals(2f, resolved.qualities()[AlchemyRules.TOOL_ALEMBIC], 0.0001f);
        assertEquals("alembic_mid", resolved.toolIds()[AlchemyRules.TOOL_ALEMBIC]);
        assertEquals(4f, resolved.qualities()[AlchemyRules.TOOL_RETORT], 0.0001f);
        assertTrue(Float.isNaN(resolved.qualities()[AlchemyRules.TOOL_CALCINATOR]));
        assertNull(resolved.toolIds()[AlchemyRules.TOOL_CALCINATOR]);
        assertNull(resolved.byType()[AlchemyRules.TOOL_CALCINATOR]);
    }

    @Test
    void resolveToolsTieKeepsFirstAndIgnoresNonApparatus() {
        // Equal quality does not replace (only strictly greater,
        // alchemy.cpp:411-413 @ f4bec41); non-APPA records never
        // fill a slot, even with a leftover apparatus type set.
        EsmObject decoy = ingredient("ing_decoy", 1f, 14);
        decoy.apparatusType = AlchemyRules.TOOL_RETORT;
        decoy.apparatusQuality = 99f;
        var resolved = AlchemyStationRules.resolveTools(Arrays.asList(
            apparatus("mortar_first", AlchemyRules.TOOL_MORTAR_PESTLE, 2f),
            null,
            decoy,
            apparatus("mortar_second", AlchemyRules.TOOL_MORTAR_PESTLE, 2f)));
        assertEquals("mortar_first", resolved.toolIds()[AlchemyRules.TOOL_MORTAR_PESTLE]);
        assertTrue(Float.isNaN(resolved.qualities()[AlchemyRules.TOOL_RETORT]));
        assertNull(resolved.toolIds()[AlchemyRules.TOOL_RETORT]);
    }

    @Test
    void resolveToolsPreviousToolWinsOverHigherQuality() {
        // alchemy.cpp:405-409 @ f4bec41: a still-held previous tool
        // keeps its slot against any later, finer candidate.
        String[] previous = new String[AlchemyRules.TOOL_COUNT];
        previous[AlchemyRules.TOOL_MORTAR_PESTLE] = "Mortar_Prev";
        previous[AlchemyRules.TOOL_ALEMBIC] = "alembic_gone";
        var resolved = AlchemyStationRules.resolveTools(List.of(
            apparatus("mortar_grand", AlchemyRules.TOOL_MORTAR_PESTLE, 5f),
            apparatus("mortar_prev", AlchemyRules.TOOL_MORTAR_PESTLE, 1f),
            apparatus("mortar_later", AlchemyRules.TOOL_MORTAR_PESTLE, 9f),
            apparatus("alembic_mid", AlchemyRules.TOOL_ALEMBIC, 2f)), previous);
        assertEquals(1f, resolved.qualities()[AlchemyRules.TOOL_MORTAR_PESTLE], 0.0001f);
        assertEquals("mortar_prev", resolved.toolIds()[AlchemyRules.TOOL_MORTAR_PESTLE]);
        // A previous id no longer held falls back to best quality.
        assertEquals("alembic_mid", resolved.toolIds()[AlchemyRules.TOOL_ALEMBIC]);
    }

    @Test
    void resolveToolsRefusesInvalidTypeAndEmptyHolds() {
        // alchemy.cpp:400-403 @ f4bec41: out-of-range APPA type throws.
        assertThrows(IllegalArgumentException.class, () -> AlchemyStationRules.resolveTools(
            List.of(apparatus("mortar_bad", 4, 1f))));
        assertThrows(IllegalArgumentException.class, () -> AlchemyStationRules.resolveTools(
            List.of(apparatus("mortar_bad", -1, 1f))));
        var empty = AlchemyStationRules.resolveTools(List.of());
        var nullHeld = AlchemyStationRules.resolveTools(null);
        for (int t = 0; t < AlchemyRules.TOOL_COUNT; t++) {
            assertTrue(Float.isNaN(empty.qualities()[t]));
            assertNull(empty.toolIds()[t]);
            assertTrue(Float.isNaN(nullHeld.qualities()[t]));
        }
    }

    @Test
    void planCreateCapsAttemptsAtScarcestIngredient() {
        // alchemywindow.cpp:120-126 @ f4bec41: attempted is the
        // requested count capped by countPotionsToBrew.
        var plan = successPlan();
        assertEquals(AlchemyRules.Result.SUCCESS, plan.ready());
        assertEquals(List.of(new AlchemyRules.EffectKey(14, -1)), plan.sharedEffects());
        assertEquals(56, plan.brew().value());
        assertEquals(1, plan.brew().effects().size());
        assertEquals(9, plan.brew().effects().get(0).magnMin);
        assertEquals(28, plan.brew().effects().get(0).duration);
        assertEquals(2, plan.maxBrewable());
        assertEquals(2, plan.attempted());
        EsmObject a = ingredient("ing_a", 2f, 14);
        EsmObject b = ingredient("ing_b", 4f, 14);
        var one = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f), "Potion",
            List.of(3, 2), 1, 50f, 40f, 20f, byIndex(mgef(14, 2f, 0)));
        assertEquals(1, one.attempted());
        var none = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f), "Potion",
            List.of(3, 2), 0, 50f, 40f, 20f, byIndex(mgef(14, 2f, 0)));
        assertEquals(0, none.attempted());
    }

    @Test
    void planCreateRefusalsAttemptNothing() {
        // getReadyStatus order (alchemy.cpp:526-541 @ f4bec41):
        // mortar, ingredient count, name, shared effects.
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        EsmObject c = ingredient("ing_c", 1f, 15);
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2f, 0), mgef(15, 2f, 0));
        var noMortar = AlchemyStationRules.planCreate(List.of(a, b), AlchemyRules.emptyTools(),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertEquals(AlchemyRules.Result.NO_MORTAR_AND_PESTLE, noMortar.ready());
        assertEquals(0, noMortar.attempted());
        var oneIngredient = AlchemyStationRules.planCreate(List.of(a), mortarTools(1f),
            "Potion", List.of(1), 1, 50f, 40f, 20f, byIndex);
        assertEquals(AlchemyRules.Result.LESS_THAN_TWO_INGREDIENTS, oneIngredient.ready());
        assertEquals(0, oneIngredient.attempted());
        var noName = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f),
            "", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertEquals(AlchemyRules.Result.NO_NAME, noName.ready());
        assertEquals(0, noName.attempted());
        var noEffects = AlchemyStationRules.planCreate(List.of(a, c), mortarTools(1f),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertEquals(AlchemyRules.Result.NO_EFFECTS, noEffects.ready());
        assertEquals(0, noEffects.attempted());
        assertTrue(noEffects.sharedEffects().isEmpty());
    }

    @Test
    void attemptPassCreatesAndTrainsFailOnlySpends() {
        // createSingle (alchemy.cpp:580-592 @ f4bec41): the roll
        // passes at factor == roll; a pass creates and trains, a
        // failure spends the ingredients without either.
        var plan = successPlan();
        var pass = AlchemyStationRules.attempt(plan, 56f, 56);
        assertEquals(AlchemyRules.Result.SUCCESS, pass.result());
        assertTrue(pass.consumeIngredients());
        assertTrue(pass.createPotion());
        assertTrue(pass.gainSkill());
        var fail = AlchemyStationRules.attempt(plan, 56f, 57);
        assertEquals(AlchemyRules.Result.RANDOM_FAILURE, fail.result());
        assertTrue(fail.consumeIngredients());
        assertFalse(fail.createPotion());
        assertFalse(fail.gainSkill());
    }

    @Test
    void attemptRefusalsSpendOnlyNoEffects() {
        // create (alchemy.cpp:548-552 @ f4bec41): NO_EFFECTS
        // removes ingredients; the other refusals spend nothing.
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        EsmObject c = ingredient("ing_c", 1f, 15);
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2f, 0), mgef(15, 2f, 0));
        var noEffects = AlchemyStationRules.planCreate(List.of(a, c), mortarTools(1f),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        var spent = AlchemyStationRules.attempt(noEffects, 56f, 0);
        assertEquals(AlchemyRules.Result.NO_EFFECTS, spent.result());
        assertTrue(spent.consumeIngredients());
        assertFalse(spent.createPotion());
        assertFalse(spent.gainSkill());
        var noMortar = AlchemyStationRules.planCreate(List.of(a, b), AlchemyRules.emptyTools(),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        var kept = AlchemyStationRules.attempt(noMortar, 56f, 0);
        assertEquals(AlchemyRules.Result.NO_MORTAR_AND_PESTLE, kept.result());
        assertFalse(kept.consumeIngredients());
        var noName = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f),
            "", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        var unnamed = AlchemyStationRules.attempt(noName, 56f, 0);
        assertEquals(AlchemyRules.Result.NO_NAME, unnamed.result());
        assertFalse(unnamed.consumeIngredients());
    }

    @Test
    void attemptEmptyQuantifiedBrewFailsBeforeRollAndSpends() {
        // createSingle (alchemy.cpp:573-578 @ f4bec41): effects
        // nullified by insufficient skill fail before any roll.
        // Skill/intelligence/luck 0 with mortar quality 1 makes
        // x = 0, so the shared effect quantifies to zero and drops.
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        var plan = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f), "Potion",
            List.of(2, 2), 2, 0f, 0f, 0f, byIndex(mgef(14, 2f, 0)));
        assertEquals(AlchemyRules.Result.SUCCESS, plan.ready());
        assertEquals(2, plan.attempted());
        assertTrue(plan.brew().effects().isEmpty());
        var attempt = AlchemyStationRules.attempt(plan, 0f, 0);
        assertEquals(AlchemyRules.Result.RANDOM_FAILURE, attempt.result());
        assertTrue(attempt.consumeIngredients());
        assertFalse(attempt.createPotion());
        assertFalse(attempt.gainSkill());
    }

    @Test
    void potionMeshRollsAndRecordInputs() {
        // addPotion (alchemy.cpp:316-323 @ f4bec41): six mesh kinds.
        assertEquals("standard", AlchemyStationRules.potionKindForRoll(0));
        assertEquals("quality", AlchemyStationRules.potionKindForRoll(5));
        assertEquals("m\\misc_potion_standard_01.nif", AlchemyStationRules.potionModelForRoll(0));
        assertEquals("m\\tx_potion_quality_01.dds", AlchemyStationRules.potionIconForRoll(5));
        assertThrows(IllegalArgumentException.class, () -> AlchemyStationRules.potionKindForRoll(-1));
        assertThrows(IllegalArgumentException.class, () -> AlchemyStationRules.potionKindForRoll(6));
        // Weight averages the filled slots (2 + 4) / 2 = 3, value
        // and flags follow addPotion (:303-311 @ f4bec41).
        EsmObject a = ingredient("ing_a", 2f, 14);
        EsmObject b = ingredient("ing_b", 4f, 14);
        var plan = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f), "Potion",
            List.of(1, 1), 1, 50f, 40f, 20f, byIndex(mgef(14, 2f, 0)));
        var inputs = AlchemyStationRules.potionInputs(plan, "Potion", List.of(a, b), 2);
        assertEquals("Potion", inputs.name());
        assertEquals(3f, inputs.weight(), 0.0001f);
        assertEquals(56, inputs.value());
        assertEquals(0, inputs.flags());
        assertEquals(1, inputs.effects().size());
        assertEquals("cheap", AlchemyStationRules.potionKindForRoll(2));
        assertEquals("m\\misc_potion_cheap_01.nif", inputs.model());
        assertEquals("m\\tx_potion_cheap_01.dds", inputs.icon());
    }

    private static EffectInstance effect(int effectId) {
        EffectInstance inst = new EffectInstance();
        inst.effectId = effectId;
        return inst;
    }

    @Test
    void brewBreaksInvisibilityOnlyOnSuccessReadyPlans() {
        // create (alchemy.cpp:548-554 @ f4bec41): SUCCESS readiness
        // breaks invisibility before the attempt loop; every
        // refusal returns first. The purged effect is Invisibility
        // alone (worldimp.cpp:3041-3047 @ f4bec41).
        assertEquals(MagicRules.EFFECT_INVISIBILITY, AlchemyStationRules.BREW_PURGED_EFFECT);
        assertTrue(AlchemyStationRules.brewBreaksInvisibility(successPlan()));
        EsmObject a = ingredient("ing_a", 1f, 14);
        EsmObject b = ingredient("ing_b", 1f, 14);
        EsmObject c = ingredient("ing_c", 1f, 15);
        EsmMagicEffect[] byIndex = byIndex(mgef(14, 2f, 0), mgef(15, 2f, 0));
        var noEffects = AlchemyStationRules.planCreate(List.of(a, c), mortarTools(1f),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertFalse(AlchemyStationRules.brewBreaksInvisibility(noEffects));
        var noMortar = AlchemyStationRules.planCreate(List.of(a, b), AlchemyRules.emptyTools(),
            "Potion", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertFalse(AlchemyStationRules.brewBreaksInvisibility(noMortar));
        var noName = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f),
            "", List.of(1, 1), 1, 50f, 40f, 20f, byIndex);
        assertFalse(AlchemyStationRules.brewBreaksInvisibility(noName));
        // A SUCCESS-ready plan whose quantified brew dropped every
        // effect still breaks invisibility: the break precedes
        // the per-attempt rolls (createSingle, :573-578).
        var emptyBrew = AlchemyStationRules.planCreate(List.of(a, b), mortarTools(1f),
            "Potion", List.of(2, 2), 2, 0f, 0f, 0f, byIndex);
        assertEquals(AlchemyRules.Result.SUCCESS, emptyBrew.ready());
        assertTrue(emptyBrew.brew().effects().isEmpty());
        assertTrue(AlchemyStationRules.brewBreaksInvisibility(emptyBrew));
    }

    @Test
    void removeBrewPurgedEffectsDropsInvisibilityOnly() {
        // Two invisibility instances purge; chameleon (40) and
        // other live effects survive, in order.
        var live = new ArrayList<>(List.of(
            effect(MagicRules.EFFECT_INVISIBILITY),
            effect(MagicRules.EFFECT_CHAMELEON),
            effect(14),
            effect(MagicRules.EFFECT_INVISIBILITY)));
        assertEquals(2, AlchemyStationRules.removeBrewPurgedEffects(live));
        assertEquals(2, live.size());
        assertEquals(MagicRules.EFFECT_CHAMELEON, live.get(0).effectId);
        assertEquals(14, live.get(1).effectId);
        // Nothing left to purge; empty and null lists remove 0.
        assertEquals(0, AlchemyStationRules.removeBrewPurgedEffects(live));
        assertEquals(0, AlchemyStationRules.removeBrewPurgedEffects(new ArrayList<>()));
        assertEquals(0, AlchemyStationRules.removeBrewPurgedEffects(null));
    }
}
