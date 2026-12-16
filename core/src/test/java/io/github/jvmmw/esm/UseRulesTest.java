package io.github.jvmmw.esm;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.actor.PlayerStats;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UseRules potion restores, attribute clamps, and ingredient rolls. */
class UseRulesTest {
    private static EsmEffect effect(int effectId, int attribute, int duration, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, attribute, 0, 0, duration, magnMin, magnMax);
    }

    private static EsmObject ingredient(int firstEffect) {
        EsmObject obj = new EsmObject();
        obj.rec = "INGR";
        obj.id = "herb";
        obj.ingredientEffects[0] = firstEffect;
        return obj;
    }

    @Test
    void potionHealthRestoreUsesDurationMathAndClamps() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 10f;
        EsmEffect restore = effect(UseRules.EFFECT_RESTORE_HEALTH, -1, 5, 20, 20);
        assertEquals(100, UseRules.restoreAmount(restore));
        UseRules.applyPotion(List.of(restore), vitals, PlayerStats.person());
        assertEquals(vitals.baseHealth, vitals.health, 0.001f);
    }

    @Test
    void potionRestoreBelowPoolAddsFullAmount() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 0f;
        vitals.magicka = 10f;
        vitals.fatigue = 20f;
        UseRules.applyPotion(List.of(
            effect(UseRules.EFFECT_RESTORE_HEALTH, -1, 2, 10, 10),
            effect(UseRules.EFFECT_RESTORE_MAGICKA, -1, 1, 15, 15),
            effect(UseRules.EFFECT_RESTORE_FATIGUE, -1, 3, 5, 5)), vitals, PlayerStats.person());
        assertEquals(20f, vitals.health, 0.001f);
        assertEquals(25f, vitals.magicka, 0.001f);
        assertEquals(35f, vitals.fatigue, 0.001f);
    }

    @Test
    void midpointMagnitudeWithDifferentEnds() {
        EsmEffect restore = effect(UseRules.EFFECT_RESTORE_HEALTH, -1, 2, 10, 21);
        assertEquals(30, UseRules.restoreAmount(restore));
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 0f;
        UseRules.applyPotion(List.of(restore), vitals, null);
        assertEquals(30f, vitals.health, 0.001f);
    }

    @Test
    void restoreAmountEdges() {
        assertEquals(8, UseRules.restoreAmount(effect(75, -1, 0, 7, 9)));
        assertEquals(8, UseRules.restoreAmount(effect(75, -1, -3, 7, 9)));
        assertEquals(0, UseRules.restoreAmount(effect(75, -1, 3, -10, -2)));
        assertEquals(0, UseRules.restoreAmount(null));
    }

    @Test
    void attributeRestoreClampsAtHundred() {
        PlayerStats stats = PlayerStats.person();
        stats.setAttribute(0, 98);
        UseRules.applyPotion(List.of(effect(74, 0, 2, 20, 20)), ActorVitals.person(), stats);
        assertEquals(100, stats.attribute(0));
        UseRules.applyPotion(List.of(effect(74, -1, 2, 20, 20)), null, stats);
        assertEquals(100, stats.attribute(0));
    }

    @Test
    void nonRestoreEffectsDoNothing() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 40f;
        PlayerStats stats = PlayerStats.person();
        UseRules.applyPotion(List.of(effect(0, 0, 5, 50, 50), effect(78, -1, 5, 50, 50)),
            vitals, stats);
        assertEquals(40f, vitals.health, 0.001f);
        assertEquals(40, stats.attribute(0));
        UseRules.applyPotion(null, vitals, stats);
        UseRules.applyPotion(List.of(effect(75, -1, 1, 5, 5)), null, null);
    }

    @Test
    void ingredientChanceEdges() {
        PlayerStats stats = new PlayerStats();
        stats.setSkill(16, 30);
        stats.setAttribute(1, 40);
        stats.setAttribute(7, 40);
        assertEquals(42.0, UseRules.rollIngredientChance(stats), 1e-9);
        assertTrue(UseRules.ingredientRollSucceeds(stats, 42));
        assertFalse(UseRules.ingredientRollSucceeds(stats, 43));
        assertTrue(UseRules.ingredientRollSucceeds(stats, 0));
        assertEquals(0.0, UseRules.rollIngredientChance(null), 0.0);
    }

    @Test
    void ingredientSlotZeroRestoreApplies() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        vitals.magicka = 50f;
        vitals.fatigue = 50f;
        UseRules.applyIngredient(ingredient(UseRules.EFFECT_RESTORE_HEALTH), vitals, null);
        assertEquals(55f, vitals.health, 0.001f);
        UseRules.applyIngredient(ingredient(UseRules.EFFECT_RESTORE_MAGICKA), vitals, null);
        assertEquals(55f, vitals.magicka, 0.001f);
        UseRules.applyIngredient(ingredient(UseRules.EFFECT_RESTORE_FATIGUE), vitals, null);
        assertEquals(55f, vitals.fatigue, 0.001f);
        vitals.health = 98f;
        UseRules.applyIngredient(ingredient(UseRules.EFFECT_RESTORE_HEALTH), vitals, null);
        assertEquals(vitals.baseHealth, vitals.health, 0.001f);
    }

    @Test
    void ingredientAttributeRestoreUsesFirstAttribute() {
        PlayerStats stats = PlayerStats.person();
        stats.setAttribute(0, 40);
        EsmObject herb = ingredient(UseRules.EFFECT_RESTORE_ATTRIBUTE);
        herb.ingredientAttributes[0] = 0;
        UseRules.applyIngredient(herb, null, stats);
        assertEquals(45, stats.attribute(0));
        stats.setAttribute(0, 98);
        UseRules.applyIngredient(herb, null, stats);
        assertEquals(100, stats.attribute(0));
    }

    @Test
    void ingredientSlotZeroNonRestoreDoesNothing() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        PlayerStats stats = PlayerStats.person();
        UseRules.applyIngredient(ingredient(0), vitals, stats);
        UseRules.applyIngredient(ingredient(-1), vitals, stats);
        UseRules.applyIngredient(ingredient(78), vitals, stats);
        UseRules.applyIngredient(null, vitals, stats);
        assertEquals(50f, vitals.health, 0.001f);
    }

    @Test
    void useEligibilityByRecord() {
        EsmObject potion = new EsmObject();
        potion.rec = "ALCH";
        EsmObject herb = ingredient(75);
        EsmObject book = new EsmObject();
        book.rec = "BOOK";
        assertTrue(UseRules.isPotion(potion));
        assertTrue(UseRules.isIngredient(herb));
        assertTrue(UseRules.isBook(book));
        assertFalse(UseRules.isPotion(herb));
        assertFalse(UseRules.isIngredient(potion));
        assertFalse(UseRules.isBook(potion));
        assertFalse(UseRules.isPotion(null));
        assertFalse(UseRules.isIngredient(null));
        assertFalse(UseRules.isBook(null));
    }
}
