package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UseRules record-kind checks. Application itself lives in MagicRules and EffectInstances. */
class UseRulesTest {
    @Test
    void useEligibilityByRecord() {
        EsmObject potion = new EsmObject();
        potion.rec = "ALCH";
        EsmObject herb = new EsmObject();
        herb.rec = "INGR";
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
