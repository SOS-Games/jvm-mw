package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.MagicRules;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed checks for the CombatRules ports of aicombat.cpp,
 * aicombataction.cpp, and combat.cpp @ f4bec41 (no OpenMW unit
 * tests cover these functions). Arithmetic is shown per case.
 */
class CombatSliceTest {
    private static CombatRules.Fighter fighter() {
        CombatRules.Fighter f = new CombatRules.Fighter();
        f.skill = 50;
        f.agility = 50;
        f.luck = 50;
        f.fatigueTerm = 1.25;
        f.hasWeapon = true;
        return f;
    }

    @Test
    void hitAttemptMatchesTargetNeedsSetRefNum() {
        // aicombat.cpp:40-44: set and equal, or false.
        assertTrue(CombatRules.hitAttemptMatchesTarget(true, 42, 42));
        assertFalse(CombatRules.hitAttemptMatchesTarget(true, 42, 43));
        assertFalse(CombatRules.hitAttemptMatchesTarget(false, 0, 0));
    }

    @Test
    void hitAttemptForcesFleeOnlyForPlayerSideExchange() {
        // aicombat.cpp:199-201: player-side target and either direction matched.
        assertTrue(CombatRules.hitAttemptForcesFlee(true, true, false));
        assertTrue(CombatRules.hitAttemptForcesFlee(true, false, true));
        assertFalse(CombatRules.hitAttemptForcesFlee(true, false, false));
        assertFalse(CombatRules.hitAttemptForcesFlee(false, true, true));
    }

    @Test
    void attackWindUpContinuesUntilStrengthCrosses() {
        // aicombat.cpp:686-695: !ready && sample < strength && sample != -1.
        assertTrue(CombatRules.attackWindUpContinues(false, 0.5f, 0.8f));
        assertFalse(CombatRules.attackWindUpContinues(true, 0.5f, 0.8f));
        assertFalse(CombatRules.attackWindUpContinues(false, -1f, 0.8f));
        assertFalse(CombatRules.attackWindUpContinues(false, 0.9f, 0.8f));
        assertFalse(CombatRules.attackWindUpContinues(false, 0.8f, 0.8f));
    }

    @Test
    void actionCooldownConstantsMatchHeader() {
        // aicombataction.hpp:30,63,80.
        assertEquals(3.0f, CombatRules.ACTION_FLEE_COOLDOWN_SECONDS, 0.0f);
        assertEquals(0.75f, CombatRules.ACTION_ENCHANTED_ITEM_COOLDOWN_SECONDS, 0.0f);
        assertEquals(0.75f, CombatRules.ACTION_POTION_COOLDOWN_SECONDS, 0.0f);
    }

    @Test
    void weaponCombatRangeBareHandsAndClasses() {
        // aicombataction.cpp:120-153. Bare hands: 0.7460938 * 128 = 95.5000064.
        CombatRules.WeaponCombatRange fists = CombatRules.weaponCombatRange(false, -1, 0f);
        assertEquals(95.5f, fists.range, 0.001f);
        assertFalse(fists.ranged);
        // Non-melee classes stand at fProjectileMaxSpeed flat: 3000, ranged.
        CombatRules.WeaponCombatRange bow = CombatRules.weaponCombatRange(true, 9, 1.0f);
        assertEquals(3000f, bow.range, 0.0f);
        assertTrue(bow.ranged);
        CombatRules.WeaponCombatRange thrown = CombatRules.weaponCombatRange(true, 11, 1.0f);
        assertEquals(3000f, thrown.range, 0.0f);
        assertTrue(thrown.ranged);
        // Melee: reach 1.2 * 128 = 153.6, not ranged.
        CombatRules.WeaponCombatRange sword = CombatRules.weaponCombatRange(true, 0, 1.2f);
        assertEquals(153.6f, sword.range, 0.001f);
        assertFalse(sword.ranged);
    }

    @Test
    void spellRangeTypesDriveCombatRange() {
        // aicombataction.cpp:26-48,61-85. Touch: 128. Else 128*max(2,0.7460938)*4 = 1024.
        assertEquals(128f, CombatRules.suggestCombatRange(MagicRules.RANGE_TOUCH), 0.0f);
        assertEquals(1024f, CombatRules.suggestCombatRange(MagicRules.RANGE_TARGET), 0.0f);
        assertEquals(1024f, CombatRules.suggestCombatRange(0), 0.0f);
        // isRanged: Target or Self bits only.
        assertTrue(CombatRules.spellCombatRangeIsRanged(MagicRules.RANGE_TARGET));
        assertTrue(CombatRules.spellCombatRangeIsRanged(MagicRules.RANGE_SELF));
        assertFalse(CombatRules.spellCombatRangeIsRanged(MagicRules.RANGE_TOUCH));
        assertFalse(CombatRules.spellCombatRangeIsRanged(0));
    }

    @Test
    void bestActionRatingScansCategoriesStrictly() {
        // aicombataction.cpp:251-299: enchanted, weapons, spells; strictly greater wins.
        assertEquals(0f, CombatRules.bestActionRating(true,
            new float[] {10f}, new float[] {20f}, new float[] {15f}), 0.0f);
        assertEquals(20f, CombatRules.bestActionRating(false,
            new float[] {10f}, new float[] {5f, 20f}, new float[] {15f}), 0.0f);
        assertEquals(7f, CombatRules.bestActionRating(false,
            null, new float[] {3f}, new float[] {7f}), 0.0f);
        assertEquals(0f, CombatRules.bestActionRating(false, null, null, null), 0.0f);
        assertEquals(10f, CombatRules.bestActionRating(false,
            new float[] {10f}, new float[] {10f}, new float[] {10f}), 0.0f);
    }

    @Test
    void handToHandHealthDamageWerewolfAlways() {
        // combat.cpp:482,497-499.
        assertTrue(CombatRules.handToHandHealthDamage(true, false, false));
        assertTrue(CombatRules.handToHandHealthDamage(false, true, false));
        assertTrue(CombatRules.handToHandHealthDamage(false, false, true));
        assertFalse(CombatRules.handToHandHealthDamage(false, false, false));
    }

    @Test
    void handToHandDamageStrengthAndWerewolfTerms() {
        // combat.cpp:478-508. Base at skill 50, swing 0.5: 50*(0.1+0.4*0.5) = 15.
        // Factor 2, non-werewolf, strength 40: 15 * (40/40) = 15.
        assertEquals(15.0, CombatRules.handToHandDamage(50, 40, 0.5,
            false, false, false, 2, 2.0), 1e-9);
        // Factor 0: strength ignored, still 15 at strength 80.
        assertEquals(15.0, CombatRules.handToHandDamage(50, 80, 0.5,
            false, false, false, 0, 2.0), 1e-9);
        // Paralyzed victim: healthdmg tenth: 15 * 0.1 = 1.5.
        assertEquals(1.5, CombatRules.handToHandDamage(50, 40, 0.5,
            true, false, false, 2, 2.0), 1e-9);
        // Werewolf factor 1: 15 * (80/40) * claw 2 * 0.1 = 6.
        assertEquals(6.0, CombatRules.handToHandDamage(50, 80, 0.5,
            false, false, true, 1, 2.0), 1e-9);
        // Werewolf factor 2: no strength term: 15 * 2 * 0.1 = 3.
        assertEquals(3.0, CombatRules.handToHandDamage(50, 80, 0.5,
            false, false, true, 2, 2.0), 1e-9);
    }

    @Test
    void blockAttemptAllowedGatesInOrder() {
        // combat.cpp:71-96: every gate open blocks; each closed gate refuses.
        assertTrue(CombatRules.blockAttemptAllowed(true, false, false, false, true, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(false, false, false, false, true, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, true, false, false, true, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, false, true, false, true, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, false, false, true, true, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, false, false, false, false, true, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, false, false, false, true, false, true));
        assertFalse(CombatRules.blockAttemptAllowed(true, false, false, false, true, true, false));
    }

    @Test
    void resistsAllNormalWeaponsMessagePredicate() {
        // combat.cpp:205-206: (res - weak)/100 >= 1 and attacker is player.
        assertTrue(CombatRules.resistsAllNormalWeapons(100, 0, true));
        assertTrue(CombatRules.resistsAllNormalWeapons(150, 0, true));
        assertFalse(CombatRules.resistsAllNormalWeapons(100, 100, true));
        assertFalse(CombatRules.resistsAllNormalWeapons(99, 0, true));
        assertFalse(CombatRules.resistsAllNormalWeapons(100, 0, false));
    }

    @Test
    void projectileResistNormalAppliesGate() {
        // combat.cpp:269-271: thrown, or setting, or normal launcher.
        assertTrue(CombatRules.projectileResistNormalApplies(true, false, false));
        assertTrue(CombatRules.projectileResistNormalApplies(false, true, false));
        assertTrue(CombatRules.projectileResistNormalApplies(false, false, true));
        assertFalse(CombatRules.projectileResistNormalApplies(false, false, false));
    }

    @Test
    void resolveRangedReadsAmmoNormalVerdict() {
        // combat.cpp:269-272: 100% resist zeroes a normal projectile's 10 damage;
        // a non-normal projectile keeps it (armor 0: 10 * max(10/10, 0.25) = 10).
        CombatRules.Fighter att = fighter();
        att.weaponFlags = CombatRules.WEAPON_FLAG_MAGICAL;
        CombatRules.Fighter def = fighter();
        def.resistNormalWeapons = 100;
        CombatRules.Strike resisted = CombatRules.resolveRanged(10, att, def, false, false, 0, true, true);
        assertTrue(resisted.hit);
        assertEquals(0.0, resisted.damage, 0.0);
        CombatRules.Strike pierced = CombatRules.resolveRanged(10, att, def, false, false, 0, true, false);
        assertEquals(10.0, pierced.damage, 1e-9);
    }

    @Test
    void scaleDamageForDifficultyBranches() {
        // difficultyscaling.cpp:11-38 with mult 4: difficulty 50 gives term 0.5.
        // Victim player: x = 4*0.5 = 2, damage 10*3 = 30.
        assertEquals(30.0, CombatRules.scaleDamageForDifficulty(10, true, false, 50, 4.0), 1e-4);
        // Attacker player: x = -0.5/4 = -0.125, 10*0.875 = 8.75.
        assertEquals(8.75, CombatRules.scaleDamageForDifficulty(10, false, true, 50, 4.0), 1e-4);
        // Difficulty -50: term -0.5. Victim player x = -0.5/4 = -0.125 gives 8.75.
        assertEquals(8.75, CombatRules.scaleDamageForDifficulty(10, true, false, -50, 4.0), 1e-4);
        // Attacker player: x = 4*0.5 = 2 gives 30.
        assertEquals(30.0, CombatRules.scaleDamageForDifficulty(10, false, true, -50, 4.0), 1e-4);
        // Neither side player, and zero difficulty: untouched.
        assertEquals(10.0, CombatRules.scaleDamageForDifficulty(10, false, false, 50, 4.0), 1e-4);
        assertEquals(10.0, CombatRules.scaleDamageForDifficulty(10, true, false, 0, 4.0), 1e-4);
    }

    @Test
    void elementalShieldDamageScaledGuardAndScale() {
        // combat.cpp:346-408: save term 0, roll 0, resistance 0, so
        // pre-scale = 0.1 * 100 * (1-0) = 10. God-mode guard zeroes it.
        assertEquals(0.0, CombatRules.elementalShieldDamageScaled(100, 0, 0, 0, 100, 100, 0, 0,
            true, true, false, 50, 4.0), 0.0);
        // Recipient is the player (swapped victim), difficulty 50, mult 4: 10*3 = 30.
        assertEquals(30.0, CombatRules.elementalShieldDamageScaled(100, 0, 0, 0, 100, 100, 0, 0,
            false, true, false, 50, 4.0), 1e-4);
        // Neither side player: pre-scale stands.
        assertEquals(10.0, CombatRules.elementalShieldDamageScaled(100, 0, 0, 0, 100, 100, 0, 0,
            false, false, false, 50, 4.0), 1e-4);
    }

    @Test
    void startCombatMoveExistingStrafeRetimes() {
        // aicombat.cpp:553-557: timer = 0.1 + 0.1*0.5 = 0.15, strafe kept, no forward.
        CombatRules.CombatMoveDecision d = CombatRules.startCombatMoveDecision(
            1f, true, false, 0f, 100f, 128f, false, false, false, false, 0.5f, 0f, 0f, 0f);
        assertEquals(1f, d.strafe, 0.0f);
        assertEquals(0f, d.forward, 0.0f);
        assertEquals(0.15f, d.timerSeconds, 1e-6f);
        assertTrue(d.combatMove);
    }

    @Test
    void startCombatMoveDodgeFlankAndRandom() {
        // aicombat.cpp:568-577: angle 1.0 > PI/4 (0.785) gives 0.2s, sign roll 0.3 gives +1.
        CombatRules.CombatMoveDecision flank = CombatRules.startCombatMoveDecision(
            0f, true, false, 1.0f, 100f, 128f, false, false, false, false, 0f, 0.9f, 0f, 0.3f);
        assertEquals(1f, flank.strafe, 0.0f);
        assertEquals(0.2f, flank.timerSeconds, 0.0f);
        assertTrue(flank.combatMove);
        // Angle 0.1, dist 100 <= range 128, chance roll 0.2 < 0.25: timer 0.1+0.1*0 = 0.1, sign roll 0.7 gives -1.
        CombatRules.CombatMoveDecision dodge = CombatRules.startCombatMoveDecision(
            0f, true, false, 0.1f, 100f, 128f, false, false, false, false, 0f, 0.2f, 0f, 0.7f);
        assertEquals(-1f, dodge.strafe, 0.0f);
        assertEquals(0.1f, dodge.timerSeconds, 0.0f);
        assertTrue(dodge.combatMove);
        // Outside target range: no dodge.
        CombatRules.CombatMoveDecision far = CombatRules.startCombatMoveDecision(
            0f, true, false, 0.1f, 200f, 128f, false, false, false, false, 0f, 0.2f, 0f, 0.3f);
        assertEquals(0f, far.strafe, 0.0f);
        assertEquals(0f, far.timerSeconds, 0.0f);
        assertFalse(far.combatMove);
        // Non-bipedal: no dodge even when flanked.
        CombatRules.CombatMoveDecision quad = CombatRules.startCombatMoveDecision(
            0f, false, false, 1.0f, 100f, 128f, false, false, false, false, 0f, 0f, 0f, 0.3f);
        assertFalse(quad.combatMove);
    }

    @Test
    void startCombatMoveDistantBackUpGates() {
        // aicombat.cpp:580-623: forward -1 only when every gate passes.
        CombatRules.CombatMoveDecision back = CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 100f, 128f, false, false, false, false, 0f, 0f, 0f, 0f);
        assertEquals(-1f, back.forward, 0.0f);
        assertEquals(0f, back.strafe, 0.0f);
        // Target ranged: no back-up.
        assertEquals(0f, CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 100f, 128f, true, false, false, false, 0f, 0f, 0f, 0f).forward, 0.0f);
        // Dist 300 > 1.5*128 = 192: no back-up.
        assertEquals(0f, CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 300f, 128f, false, false, false, false, 0f, 0f, 0f, 0f).forward, 0.0f);
        // Underwater, obstacle, cliff behind: no back-up.
        assertEquals(0f, CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 100f, 128f, false, true, false, false, 0f, 0f, 0f, 0f).forward, 0.0f);
        assertEquals(0f, CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 100f, 128f, false, false, true, false, 0f, 0f, 0f, 0f).forward, 0.0f);
        assertEquals(0f, CombatRules.startCombatMoveDecision(
            0f, true, true, 0f, 100f, 128f, false, false, false, true, 0f, 0f, 0f, 0f).forward, 0.0f);
        // Existing strafe and back-up combine (distant branch still runs).
        CombatRules.CombatMoveDecision both = CombatRules.startCombatMoveDecision(
            -1f, true, true, 0f, 100f, 128f, false, false, false, false, 0f, 0f, 0f, 0f);
        assertEquals(-1f, both.strafe, 0.0f);
        assertEquals(-1f, both.forward, 0.0f);
        assertEquals(0.1f, both.timerSeconds, 1e-6f);
        assertTrue(both.combatMove);
    }
}
