package io.github.jvmmw.actor;

import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure spelleffects and summoning decisions: protections, AI gates, lock math. */
class SpellEffectsTest {
    private static EffectInstance landed(int effectId, float rolled) {
        EffectInstance instance = new EffectInstance();
        instance.effectId = effectId;
        instance.lastRolled = rolled;
        instance.appliedOnceDone = true;
        return instance;
    }

    // spelleffects.cpp:332-336 @ f4bec41: gates need a temporary spell
    // from someone else; reflect also needs the caster and no
    // unreflectable bit on the kind.
    @Test
    void protectionGates() {
        assertTrue(SpellEffects.canReflect(false, true, 0, false, 10f, true));
        assertFalse(SpellEffects.canReflect(false, true, MagicRules.FLAG_UNREFLECTABLE, false, 10f, true));
        assertFalse(SpellEffects.canReflect(false, true, 0, true, 10f, true));
        assertFalse(SpellEffects.canReflect(true, true, 0, false, 10f, true));
        assertFalse(SpellEffects.canReflect(false, false, 0, false, 10f, true));
        assertFalse(SpellEffects.canReflect(false, true, 0, false, 0f, true));
        assertFalse(SpellEffects.canReflect(false, true, 0, false, 10f, false));

        assertTrue(SpellEffects.canAbsorb(false, true, false, 10f));
        assertFalse(SpellEffects.canAbsorb(false, true, true, 10f));
        assertFalse(SpellEffects.canAbsorb(true, true, false, 10f));
    }

    // spelleffects.cpp:340-362 @ f4bec41: applied instances roll in
    // order, 60 misses reflect 50, then 70 meets absorption 80.
    @Test
    void protectionRollsInListOrder() {
        EffectInstance unlanded = landed(MagicRules.EFFECT_REFLECT, 100f);
        unlanded.appliedOnceDone = false;
        List<EffectInstance> active = List.of(
            unlanded,
            landed(MagicRules.EFFECT_REFLECT, 50f),
            landed(MagicRules.EFFECT_SPELL_ABSORPTION, 80f));
        int[] rolls = {60, 70};
        int[] next = {0};
        SpellEffects.Protection outcome = SpellEffects.protectionOutcome(active, true, true,
            () -> rolls[next[0]++]);
        assertEquals(SpellEffects.Protection.ABSORBED, outcome);
        assertEquals(2, next[0]); // the unlanded reflect never rolled

        int[] fifty = {50};
        assertEquals(SpellEffects.Protection.APPLIED,
            SpellEffects.protectionOutcome(active, true, true, () -> 90));
        assertEquals(SpellEffects.Protection.REFLECTED,
            SpellEffects.protectionOutcome(active, true, true, () -> fifty[0] - 1));
        assertEquals(SpellEffects.Protection.APPLIED,
            SpellEffects.protectionOutcome(active, false, false, () -> 0));
        assertEquals(41, SpellEffects.absorbedMagickaGain(41), 0.0001f);
    }

    // spelleffects.cpp:59-63 @ f4bec41: player is immune; creature-kind
    // effects need creature targets, humanoid-kind need NPCs. The int
    // modifier truncates toward zero: (int) -3.5 == -3.
    @Test
    void aiSettingGateAndTruncation() {
        assertFalse(SpellEffects.aiSettingApplies(true, true, false));
        assertTrue(SpellEffects.aiSettingApplies(false, true, false));
        assertFalse(SpellEffects.aiSettingApplies(false, true, true));
        assertTrue(SpellEffects.aiSettingApplies(false, false, true));
        assertEquals(2, SpellEffects.aiSettingModifier(5, -2.7f));
        assertEquals(-3, SpellEffects.aiSettingModifier(-3, -0.5f));
    }

    // spelleffects.cpp:537, 574-576, 612-613 @ f4bec41.
    @Test
    void commandTurnAndCharmGates() {
        assertTrue(SpellEffects.commandSucceeds(10f, 10));
        assertFalse(SpellEffects.commandSucceeds(9.99f, 10));
        assertTrue(SpellEffects.turnUndeadApplies(false, true));
        assertFalse(SpellEffects.turnUndeadApplies(true, true));
        assertFalse(SpellEffects.turnUndeadApplies(false, false));
        assertTrue(SpellEffects.charmApplies(true));
        assertFalse(SpellEffects.charmApplies(false));
    }

    // spelleffects.cpp:1267 (lock below roll) and 1292 (open at roll) @ f4bec41.
    @Test
    void lockOpenBoundaries() {
        assertTrue(SpellEffects.lockRaises(9, 10));
        assertFalse(SpellEffects.lockRaises(10, 10));
        assertTrue(SpellEffects.openSucceeds(10, 10));
        assertFalse(SpellEffects.openSucceeds(11, 10));
    }

    // spelleffects.cpp:155-159 @ f4bec41: charge 10 loses (int) 3.7 == 3;
    // the remainder keeps the fraction, floored: -1.2 - (-2) == 0.8.
    @Test
    void disintegrateMath() {
        assertEquals(7, SpellEffects.disintegratedCharge(10, 3.7f));
        assertEquals(0, SpellEffects.disintegratedCharge(2, 3.7f));
        assertEquals(0.7f, SpellEffects.disintegrateRemainder(3.7f), 0.001f);
        assertEquals(0.8f, SpellEffects.disintegrateRemainder(-1.2f), 0.001f);
        assertEquals("CarriedLeft", SpellEffects.DISINTEGRATE_ARMOR_SLOTS[0]);
        assertEquals(9, SpellEffects.DISINTEGRATE_ARMOR_SLOTS.length);
    }

    // spelleffects.cpp:1034-1042 @ f4bec41: clamp(30.5, 0, 10) == 10.
    @Test
    void nightEyeDelta() {
        assertEquals(10, SpellEffects.nightEyeBaseDelta(-30.5f, -10));
        assertEquals(0, SpellEffects.nightEyeBaseDelta(-30.5f, 5));
        assertEquals(0, SpellEffects.nightEyeBaseDelta(10f, -10));
    }

    // spelleffects.cpp:969-974 @ f4bec41; summoning.cpp:97-106 @ f4bec41.
    @Test
    void removalPredicatesAndSummonKeys() {
        assertTrue(SpellEffects.teleportEffectRemoves(true));
        assertFalse(SpellEffects.teleportEffectRemoves(false));
        assertTrue(SpellEffects.levitateRemoves(false));
        assertFalse(SpellEffects.levitateRemoves(true));

        Map<String, String> gmsts = Map.of("smagicscampid", "scamp", "sMagicCreature01ID", "wolf_root");
        assertEquals("scamp", SpellEffects.summonedCreatureId(MagicRules.EFFECT_SUMMON_SCAMP, gmsts));
        assertEquals("wolf_root", SpellEffects.summonedCreatureId(MagicRules.EFFECT_SUMMON_WOLF, gmsts));
        assertEquals("", SpellEffects.summonedCreatureId(MagicRules.EFFECT_FIRE_DAMAGE, gmsts));
        assertEquals("", SpellEffects.summonedCreatureId(MagicRules.EFFECT_SUMMON_DAEDROTH, gmsts));
    }

    // spelleffects.cpp:394-409, 654-668 @ f4bec41.
    @Test
    void boundItemKeys() {
        assertEquals("sMagicBoundDaggerID", SpellEffects.boundGmstKey(MagicRules.EFFECT_BOUND_DAGGER));
        assertNull(SpellEffects.boundGmstKey(MagicRules.EFFECT_BOUND_GLOVES));
        assertTrue(SpellEffects.isBoundGloves(MagicRules.EFFECT_BOUND_GLOVES));
        assertFalse(SpellEffects.isBoundGloves(MagicRules.EFFECT_BOUND_DAGGER));
    }
}
