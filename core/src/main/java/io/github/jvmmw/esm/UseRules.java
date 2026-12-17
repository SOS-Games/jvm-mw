package io.github.jvmmw.esm;

/**
 * Item-use kind checks. Potions and ingredients land as real effects
 * through the spell application path (OpenMW spellcasting.cpp:385-465
 * @ f4bec41); this class only names the record kinds.
 */
public final class UseRules {
    private UseRules() {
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
}
