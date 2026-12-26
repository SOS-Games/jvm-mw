package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creature cast choice: range band ordering, engagement gates, and
 * determinism. Upstream choice is rating-based (aicombataction.cpp
 * :231-240); this pure half keeps only the range ordering plus the
 * suggestCombatRange stand-offs (128 touch, 1024 otherwise).
 */
class CreatureCastTest {
    private static final float REACH = 128f;

    private static EsmSpell spell(String id, int... ranges) {
        EsmSpell spell = new EsmSpell();
        spell.id = id;
        spell.type = EsmSpell.TYPE_SPELL;
        for (int range : ranges) {
            spell.effects.add(new EsmEffect(1, -1, -1, range, 0, 1, 1, 1));
        }
        return spell;
    }

    private static EsmSpell bolt(String id) {
        return spell(id, MagicRules.EFFECT_RANGE_TARGET);
    }

    private static EsmSpell touch(String id) {
        return spell(id, MagicRules.EFFECT_RANGE_TOUCH);
    }

    private static EsmSpell self(String id) {
        return spell(id, MagicRules.EFFECT_RANGE_SELF);
    }

    @Test
    void boltAtRangeChoosesBolt() {
        EsmSpell touchSpell = touch("fire touch");
        EsmSpell boltSpell = bolt("fireball");
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(touchSpell, boltSpell), 500f, REACH, true, true);
        assertSame(boltSpell, decision.spell);
        assertEquals(CreatureCast.Delivery.BOLT, decision.delivery);
        assertEquals(1024f, decision.standoff, 0.0001f);
        assertFalse(decision.meleeBand);
    }

    @Test
    void meleePrefersTouchThenSelfOverBolt() {
        EsmSpell boltSpell = bolt("fireball");
        EsmSpell touchSpell = touch("fire touch");
        EsmSpell selfSpell = self("shield");
        // Touch first in reach, even listed after the bolt.
        CreatureCast.Decision touchFirst = CreatureCast.choose(
            List.of(boltSpell, touchSpell, selfSpell), 100f, REACH, true, true);
        assertSame(touchSpell, touchFirst.spell);
        assertEquals(CreatureCast.Delivery.TOUCH, touchFirst.delivery);
        assertEquals(128f, touchFirst.standoff, 0.0001f);
        assertTrue(touchFirst.meleeBand);
        // Self next in reach when no touch spell is known.
        CreatureCast.Decision selfNext = CreatureCast.choose(
            List.of(boltSpell, selfSpell), 100f, REACH, true, true);
        assertSame(selfSpell, selfNext.spell);
        assertEquals(CreatureCast.Delivery.SELF, selfNext.delivery);
        assertEquals(1024f, selfNext.standoff, 0.0001f);
    }

    @Test
    void rangedPrefersSelfOverTouch() {
        // Self counts as ranged upstream (getCombatRange isRanged), so
        // at distance it beats a touch spell the creature must close for.
        EsmSpell touchSpell = touch("fire touch");
        EsmSpell selfSpell = self("shield");
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(touchSpell, selfSpell), 500f, REACH, true, true);
        assertSame(selfSpell, decision.spell);
        assertEquals(CreatureCast.Delivery.SELF, decision.delivery);
    }

    @Test
    void touchOnlyStillChosenAtRange() {
        // Upstream still selects the touch action and closes to 128;
        // the decision carries that stand-off for the caller.
        EsmSpell touchSpell = touch("fire touch");
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(touchSpell), 500f, REACH, true, true);
        assertSame(touchSpell, decision.spell);
        assertEquals(CreatureCast.Delivery.TOUCH, decision.delivery);
        assertEquals(128f, decision.standoff, 0.0001f);
        assertFalse(decision.meleeBand);
    }

    @Test
    void meleeBoundaryIsInclusive() {
        EsmSpell boltSpell = bolt("fireball");
        EsmSpell touchSpell = touch("fire touch");
        List<EsmSpell> known = List.of(boltSpell, touchSpell);
        // Exactly at reach reads as melee (isInMeleeReach is strict
        // against reach downstream; the choice band takes the touch).
        assertTrue(CreatureCast.isMeleeBand(REACH, REACH));
        assertSame(touchSpell,
            CreatureCast.choose(known, REACH, REACH, true, true).spell);
        assertSame(boltSpell,
            CreatureCast.choose(known, REACH + 1f, REACH, true, true).spell);
        assertFalse(CreatureCast.isMeleeBand(0f, 0f));
    }

    @Test
    void spellLessChoosesNothing() {
        assertNull(CreatureCast.choose(List.of(), 100f, REACH, true, true));
        assertNull(CreatureCast.choose(null, 100f, REACH, true, true));
        // Effect-less and null entries never win.
        assertNull(CreatureCast.choose(List.of(spell("empty")), 100f, REACH, true, true));
        EsmSpell boltSpell = bolt("fireball");
        assertSame(boltSpell, CreatureCast.choose(
            java.util.Arrays.asList(null, spell("empty"), boltSpell), 500f, REACH, true, true).spell);
    }

    @Test
    void deadOrPassiveGated() {
        List<EsmSpell> known = List.of(bolt("fireball"));
        assertNull(CreatureCast.choose(known, 500f, REACH, false, true));
        assertNull(CreatureCast.choose(known, 500f, REACH, true, false));
        assertNull(CreatureCast.choose(known, 100f, REACH, false, false));
    }

    @Test
    void nonSpellTypesSkipped() {
        // rateSpell only ever rates plain spells (spellpriority.cpp:147);
        // abilities and powers in a creature list never become casts.
        EsmSpell ability = bolt("fire ability");
        ability.type = EsmSpell.TYPE_ABILITY;
        EsmSpell power = touch("fire power");
        power.type = EsmSpell.TYPE_POWER;
        assertNull(CreatureCast.choose(List.of(ability, power), 500f, REACH, true, true));
        EsmSpell boltSpell = bolt("fireball");
        assertSame(boltSpell, CreatureCast.choose(
            List.of(ability, boltSpell), 500f, REACH, true, true).spell);
    }

    @Test
    void mixedRangeKeepsPrimaryAndBitfield() {
        EsmSpell mixed = spell("frost shield bolt",
            MagicRules.EFFECT_RANGE_SELF, MagicRules.EFFECT_RANGE_TARGET);
        CreatureCast.Decision boltDecision = CreatureCast.choose(
            List.of(mixed), 500f, REACH, true, true);
        assertEquals(CreatureCast.Delivery.BOLT, boltDecision.delivery);
        assertEquals(MagicRules.RANGE_SELF | MagicRules.RANGE_TARGET, boltDecision.rangeTypes);
        EsmSpell touchSelf = spell("burning guard",
            MagicRules.EFFECT_RANGE_SELF, MagicRules.EFFECT_RANGE_TOUCH);
        CreatureCast.Decision touchDecision = CreatureCast.choose(
            List.of(touchSelf), 100f, REACH, true, true);
        assertEquals(CreatureCast.Delivery.TOUCH, touchDecision.delivery);
        assertEquals(MagicRules.RANGE_SELF | MagicRules.RANGE_TOUCH, touchDecision.rangeTypes);
        // Primary-kind order itself, for direct callers.
        assertEquals(CreatureCast.Delivery.BOLT,
            CreatureCast.primaryDelivery(MagicRules.RANGE_TARGET | MagicRules.RANGE_TOUCH));
        assertNull(CreatureCast.primaryDelivery(0));
    }

    @Test
    void meleeMixedTouchTargetBeatsPureBoltAndSelf() {
        // Band eligibility is bitfield membership (upstream tests range
        // bits, never a primary kind): the mixed spell's touch line
        // puts it in the melee touch bucket ahead of the pure bolt
        // (primary kind Bolt) and pure self, while its reported
        // delivery stays primary Bolt and the Touch bit sets the
        // 128 stand-off.
        EsmSpell boltSpell = bolt("fireball");
        EsmSpell selfSpell = self("shield");
        EsmSpell mixed = spell("searing bolt",
            MagicRules.EFFECT_RANGE_TOUCH, MagicRules.EFFECT_RANGE_TARGET);
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(boltSpell, selfSpell, mixed), 100f, REACH, true, true);
        assertSame(mixed, decision.spell);
        assertEquals(CreatureCast.Delivery.BOLT, decision.delivery);
        assertEquals(MagicRules.RANGE_TOUCH | MagicRules.RANGE_TARGET, decision.rangeTypes);
        assertEquals(128f, decision.standoff, 0.0001f);
        assertTrue(decision.meleeBand);
    }

    @Test
    void rangedMixedTouchSelfBeatsPureTouch() {
        // At range Self outranks Touch, and the mixed spell carries a
        // Self line, so it wins the self bucket over the pure touch
        // spell listed first. Delivery stays primary Touch; the Touch
        // bit still sets the 128 stand-off.
        EsmSpell touchSpell = touch("fire touch");
        EsmSpell mixed = spell("burning guard",
            MagicRules.EFFECT_RANGE_SELF, MagicRules.EFFECT_RANGE_TOUCH);
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(touchSpell, mixed), 500f, REACH, true, true);
        assertSame(mixed, decision.spell);
        assertEquals(CreatureCast.Delivery.TOUCH, decision.delivery);
        assertEquals(MagicRules.RANGE_SELF | MagicRules.RANGE_TOUCH, decision.rangeTypes);
        assertEquals(128f, decision.standoff, 0.0001f);
        assertFalse(decision.meleeBand);
    }

    @Test
    void meleeMixedSelfTargetListedFirstWinsSelfBucket() {
        // No touch line anywhere, so melee falls to the self bucket;
        // bitfield membership puts the mixed spell (listed first) in
        // it ahead of the pure self spell. No Touch bit: 1024 stand-off.
        EsmSpell mixed = spell("frost shield bolt",
            MagicRules.EFFECT_RANGE_SELF, MagicRules.EFFECT_RANGE_TARGET);
        EsmSpell selfSpell = self("shield");
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(mixed, selfSpell), 100f, REACH, true, true);
        assertSame(mixed, decision.spell);
        assertEquals(CreatureCast.Delivery.BOLT, decision.delivery);
        assertEquals(1024f, decision.standoff, 0.0001f);
        assertTrue(decision.meleeBand);
    }

    @Test
    void rangedMixedSelfTargetBeatsPureSelf() {
        // At range the mixed spell's target line wins the bolt bucket
        // over a pure self spell listed first, as before.
        EsmSpell selfSpell = self("shield");
        EsmSpell mixed = spell("frost shield bolt",
            MagicRules.EFFECT_RANGE_SELF, MagicRules.EFFECT_RANGE_TARGET);
        CreatureCast.Decision decision = CreatureCast.choose(
            List.of(selfSpell, mixed), 500f, REACH, true, true);
        assertSame(mixed, decision.spell);
        assertEquals(CreatureCast.Delivery.BOLT, decision.delivery);
        assertEquals(1024f, decision.standoff, 0.0001f);
        assertFalse(decision.meleeBand);
    }

    @Test
    void deterministicFirstWinsWithinKind() {
        EsmSpell first = bolt("fireball a");
        EsmSpell second = bolt("fireball b");
        List<EsmSpell> known = List.of(first, second);
        for (int i = 0; i < 3; i++) {
            assertSame(first, CreatureCast.choose(known, 500f, REACH, true, true).spell);
        }
    }

    @Test
    void recordFormResolvesInFileOrder() {
        EsmSpell boltSpell = bolt("fireball");
        EsmSpell touchSpell = touch("fire touch");
        Map<String, EsmSpell> byId = new HashMap<>();
        byId.put("fireball", boltSpell);
        byId.put("fire touch", touchSpell);
        EsmCreature crea = new EsmCreature();
        crea.id = "daedroth";
        // An unresolvable id between known ones is skipped, order kept.
        crea.spells.addAll(List.of("missing spell", "fire touch", "fireball"));
        CreatureCast.Decision ranged = CreatureCast.choose(
            crea, byId::get, 500f, REACH, true, true);
        assertSame(boltSpell, ranged.spell);
        CreatureCast.Decision melee = CreatureCast.choose(
            crea, byId::get, 100f, REACH, true, true);
        assertSame(touchSpell, melee.spell);
        assertNull(CreatureCast.choose(crea, byId::get, 500f, REACH, false, true));
        assertNull(CreatureCast.choose(null, byId::get, 500f, REACH, true, true));
        assertNull(CreatureCast.choose(crea, null, 500f, REACH, true, true));
    }
}
