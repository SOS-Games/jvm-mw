package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NPC-dealt when-strikes enchantments (combat.cpp:49-69, npc.cpp:695,
 * combat.cpp:292 and spellcasting.cpp:354-365 @ f4bec41): only a
 * WhenStrikes enchantment on an enchanted weapon fires on a strike,
 * melee self lines stay with the attacker, and projectile self
 * lines go to the victim.
 */
class WeaponStrikeEnchantmentTest {
    private static EsmEffect line(int range, int magnMin, int magnMax) {
        return new EsmEffect(0, -1, -1, range, 0, 30, magnMin, magnMax);
    }

    private static EsmEnchantment enchant(int type, EsmEffect... lines) {
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.id = "test_ench";
        enchantment.type = type;
        enchantment.effects.addAll(List.of(lines));
        return enchantment;
    }

    private static EsmObject weapon(String enchantId) {
        EsmObject weapon = new EsmObject();
        weapon.id = "npc_sword";
        weapon.enchantId = enchantId;
        return weapon;
    }

    @Test
    void npcWeaponWhenStrikesResolvesVictimLines() {
        EsmEffect touch = line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15);
        EsmEffect target = line(MagicRules.EFFECT_RANGE_TARGET, 1, 4);
        EsmEffect self = line(MagicRules.EFFECT_RANGE_SELF, 2, 6);
        EsmEnchantment enchantment = enchant(EsmEnchantment.WHEN_STRIKES, touch, target, self);

        WeaponStrikeEnchantment.Resolution resolution =
            WeaponStrikeEnchantment.resolve(weapon("test_ench"), enchantment);

        assertTrue(resolution.fires);
        assertEquals(List.of(touch, target), resolution.victimLines);
        assertEquals(List.of(self), resolution.selfLines);
    }

    @Test
    void unenchantedWeaponResolvesNothing() {
        EsmEnchantment enchantment = enchant(EsmEnchantment.WHEN_STRIKES,
            line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15));

        assertFalse(WeaponStrikeEnchantment.resolve(weapon(""), enchantment).fires);
        assertTrue(WeaponStrikeEnchantment.resolve(weapon(""), enchantment).victimLines.isEmpty());
        assertTrue(WeaponStrikeEnchantment.resolve(weapon(""), enchantment).selfLines.isEmpty());
        assertFalse(WeaponStrikeEnchantment.resolve((EsmObject) null, enchantment).fires);
        assertFalse(WeaponStrikeEnchantment.resolve(weapon("test_ench"), (EsmEnchantment) null).fires);
        assertFalse(WeaponStrikeEnchantment.resolve(weapon("missing_ench"),
            Map.of("other_ench", enchantment)).fires);
    }

    @Test
    void castOnUseAndConstantEnchantmentsDoNotFireOnStrike() {
        EsmEffect touch = line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15);
        for (int type : new int[] {EsmEnchantment.WHEN_USED, EsmEnchantment.CONSTANT_EFFECT,
            EsmEnchantment.CAST_ONCE}) {
            WeaponStrikeEnchantment.Resolution resolution =
                WeaponStrikeEnchantment.resolve(weapon("test_ench"), enchant(type, touch));
            assertFalse(resolution.fires, "type " + type);
            assertTrue(resolution.victimLines.isEmpty(), "type " + type);
            assertTrue(resolution.selfLines.isEmpty(), "type " + type);
        }
    }

    @Test
    void projectileSelfLinesGoToVictim() {
        EsmEffect self = line(MagicRules.EFFECT_RANGE_SELF, 2, 6);
        EsmEffect touch = line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15);
        EsmEnchantment enchantment = enchant(EsmEnchantment.WHEN_STRIKES, self, touch);

        WeaponStrikeEnchantment.Resolution resolution =
            WeaponStrikeEnchantment.resolve(weapon("test_ench"), enchantment, true);

        assertTrue(resolution.fires);
        assertEquals(List.of(self, touch), resolution.victimLines);
        assertTrue(resolution.selfLines.isEmpty());
    }

    @Test
    void meleePartitionMatchesPlayerPathFilters() {
        // The player and NPC strike sites deliver through one helper
        // with a non-self filter for the victim and a self filter for
        // the attacker; the resolver must hand that helper the same
        // lines, magnitudes untouched, for a melee blow.
        EsmEffect self = line(MagicRules.EFFECT_RANGE_SELF, 2, 6);
        EsmEffect touch = line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15);
        EsmEffect target = line(MagicRules.EFFECT_RANGE_TARGET, 1, 4);
        List<EsmEffect> effects = List.of(self, touch, target);
        EsmEnchantment enchantment = enchant(EsmEnchantment.WHEN_STRIKES, effects.toArray(new EsmEffect[0]));

        WeaponStrikeEnchantment.Resolution resolution =
            WeaponStrikeEnchantment.resolve(weapon("test_ench"), enchantment);

        List<EsmEffect> filteredVictim = new ArrayList<>();
        List<EsmEffect> filteredSelf = new ArrayList<>();
        for (EsmEffect line : effects) {
            if (line.range != MagicRules.EFFECT_RANGE_SELF) {
                filteredVictim.add(line);
            } else {
                filteredSelf.add(line);
            }
        }
        assertEquals(filteredVictim, resolution.victimLines);
        assertEquals(filteredSelf, resolution.selfLines);
        for (int i = 0; i < filteredVictim.size(); i++) {
            assertSame(filteredVictim.get(i), resolution.victimLines.get(i));
        }
        assertSame(filteredSelf.get(0), resolution.selfLines.get(0));
        assertEquals(5, resolution.victimLines.get(0).magnMin);
        assertEquals(15, resolution.victimLines.get(0).magnMax);
    }

    @Test
    void mapLookupUsesWeaponEnchantId() {
        EsmEffect touch = line(MagicRules.EFFECT_RANGE_TOUCH, 5, 15);
        EsmEnchantment enchantment = enchant(EsmEnchantment.WHEN_STRIKES, touch);

        WeaponStrikeEnchantment.Resolution resolution = WeaponStrikeEnchantment.resolve(
            weapon("Test_Ench"), Map.of("test_ench", enchantment));

        assertTrue(resolution.fires);
        assertEquals(List.of(touch), resolution.victimLines);
    }
}
