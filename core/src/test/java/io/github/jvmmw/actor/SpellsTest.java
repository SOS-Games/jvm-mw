package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Per-actor spell list semantics (spells.cpp @ f4bec41). */
class SpellsTest {
    private static EsmSpell spell(String id, int type, int... effectIds) {
        EsmSpell spell = new EsmSpell();
        spell.id = id;
        spell.type = type;
        for (int effectId : effectIds) {
            spell.effects.add(new EsmEffect(effectId, -1, -1, 0, 0, 0, 1, 1));
        }
        return spell;
    }

    // spells.cpp:63-94 @ f4bec41: dedup add; removing the selected spell clears it.
    @Test
    void addDedupsAndRemoveClearsSelected() {
        Spells spells = new Spells();
        assertTrue(spells.addSpell("Fireball"));
        assertFalse(spells.addSpell("fireball"));
        assertTrue(spells.hasSpell("FIREBALL"));
        spells.setSelectedSpell("fireball");
        assertFalse(spells.remove("other"));
        assertEquals("fireball", spells.getSelectedSpell());
        assertTrue(spells.remove("Fireball"));
        assertEquals("", spells.getSelectedSpell());
        assertTrue(spells.isEmpty());
    }

    // spells.cpp:160-190 @ f4bec41: purges by spell type; blight purge keeps
    // corprus-carrying spells, corprus purge takes any type with the effect.
    @Test
    void purgesByType() {
        Map<String, EsmSpell> byId = Map.of(
            "common", spell("common", EsmSpell.TYPE_DISEASE),
            "blight", spell("blight", EsmSpell.TYPE_BLIGHT),
            "blightcorp", spell("blightcorp", EsmSpell.TYPE_BLIGHT, MagicRules.EFFECT_CORPRUS),
            "corprusspell", spell("corprusspell", EsmSpell.TYPE_DISEASE, MagicRules.EFFECT_CORPRUS),
            "curse", spell("curse", EsmSpell.TYPE_CURSE),
            "fireball", spell("fireball", EsmSpell.TYPE_SPELL));
        Spells spells = new Spells(byId.keySet());
        assertTrue(spells.hasCommonDisease(byId));
        assertTrue(spells.hasBlightDisease(byId));
        assertEquals(2, spells.purgeCommonDisease(byId)); // common + corprusspell (both ST_Disease)
        assertFalse(spells.hasCommonDisease(byId));
        assertEquals(1, spells.purgeBlightDisease(byId)); // blight only, corprus carrier stays
        assertEquals(1, spells.purgeCorprusDisease(byId)); // blightcorp
        assertEquals(1, spells.purgeCurses(byId));
        assertEquals(java.util.List.of("fireball"), spells.getSpells());
    }

    // spells.cpp:192-209 @ f4bec41: a power is reusable 24 game hours after use.
    @Test
    void powerCooldown24h() {
        Spells spells = new Spells();
        assertTrue(spells.canUsePower("p", 100));
        spells.usePower("p", 100);
        assertFalse(spells.canUsePower("p", 123.9));
        assertTrue(spells.canUsePower("p", 124)); // 100 + 24 <= 124
        spells.usePower("p", 124);
        assertFalse(spells.canUsePower("p", 147));
    }
}
