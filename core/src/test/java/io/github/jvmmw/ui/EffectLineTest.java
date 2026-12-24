package io.github.jvmmw.ui;

import io.github.jvmmw.esm.EffectDisplayText;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.MagicRules;


import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Golden strings hand-built from widgets.cpp:363-481 branch by
 * branch. Fake GMST values are single tokens so each appended
 * piece is visible: " 5 points" = ' '+min+' '+spoints, etc.
 */
class EffectLineTest {

    private static final EffectLineData.Strings STRINGS = new EffectLineData.Strings(
            "ABSORB", "DAMAGE", "DRAIN", "FORTIFY", "RESTORE",
            "point", "points", "%", "feet", "level", "levels", "to",
            "second", "seconds", "xINT", "for", "on", "self", "touch", "target");

    private static EffectLineData.Params params(int magnMin, int magnMax, int range, int duration, int area) {
        return new EffectLineData.Params(
                MagicRules.EFFECT_FIRE_DAMAGE, 0, 0, magnMin, magnMax, range, duration, area,
                false, false, false, true);
    }

    private static EffectLineData.MagicEffectInfo info(int displayType) {
        return new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_FIRE_DAMAGE, "Fire Damage", 0, displayType, null, null);
    }

    private static String compose(EffectLineData.Params params, EffectLineData.MagicEffectInfo info) {
        return EffectLine.compose(params, info, STRINGS);
    }

    @Test
    void unknownEffectIsQuestionMark() {
        EffectLineData.Params unknown = new EffectLineData.Params(
                MagicRules.EFFECT_FIRE_DAMAGE, 0, 0, 5, 5, EffectLine.RANGE_SELF, 60, 0,
                false, false, false, false);
        assertEquals("?", compose(unknown, info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void pointsPluralAndDurationAndRange() {
        // "Fire Damage" + " 5 points" (abs(5)!=1 -> plural) + " for 60 seconds" (60!=1) + " on self".
        String line = compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_POINTS));
        assertEquals("Fire Damage 5 points for 60 seconds on self", line);
    }

    @Test
    void pointsSingularAtPlusAndMinusOne() {
        // min==max && abs(min)==1 -> singular point; duration 1 -> " second".
        assertEquals("Fire Damage 1 point for 1 second on target",
                compose(params(1, 1, EffectLine.RANGE_TARGET, 1, 0), info(EffectDisplayText.MDT_POINTS)));
        assertEquals("Fire Damage -1 point for 1 second on touch",
                compose(params(-1, -1, EffectLine.RANGE_TOUCH, 1, 0), info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void magnitudeRangeJoinsWithTo() {
        // min!=max: " 2" + " to " + "5" + plural (min!=max so never singular).
        assertEquals("Fire Damage 2 to 5 points for 60 seconds on self",
                compose(params(2, 5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_POINTS)));
        // Zero min still shows when max!=0 (outer guard is min||max).
        assertEquals("Fire Damage 0 to 5 points for 60 seconds on self",
                compose(params(0, 5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void percentageAppendsWithoutSpace() {
        // MDT_Percentage: spellLine += pct directly (widgets.cpp:416-417) -> " 10%".
        assertEquals("Fire Damage 10% for 60 seconds on self",
                compose(params(10, 10, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_PERCENTAGE)));
        assertEquals("Fire Damage 10 to 20% for 60 seconds on self",
                compose(params(10, 20, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_PERCENTAGE)));
    }

    @Test
    void feetAndLevelUnits() {
        // Feet: " 100 feet"; Level singular at 1, plural for ranges starting at 1.
        assertEquals("Fire Damage 100 feet for 60 seconds on self",
                compose(params(100, 100, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_FEET)));
        assertEquals("Fire Damage 1 level for 60 seconds on self",
                compose(params(1, 1, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_LEVEL)));
        assertEquals("Fire Damage 1 to 3 levels for 60 seconds on self",
                compose(params(1, 3, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_LEVEL)));
        assertEquals("Fire Damage -1 level for 60 seconds on self",
                compose(params(-1, -1, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_LEVEL)));
    }

    @Test
    void timesIntFormatsTenthsWithOneDecimal() {
        // 15/10=1.5 -> " 1.5" + sXTimesINT "xINT" (no space before unit, widgets.cpp:403-406).
        assertEquals("Fire Damage 1.5xINT for 60 seconds on self",
                compose(params(15, 15, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_TIMES_INT)));
        // Range: " 1.5" + " to " + "2.5" + "xINT" (25/10=2.5).
        assertEquals("Fire Damage 1.5 to 2.5xINT for 60 seconds on self",
                compose(params(15, 25, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_TIMES_INT)));
        // Negative: -5/10=-0.5 -> " -0.5xINT".
        assertEquals("Fire Damage -0.5xINT for 60 seconds on self",
                compose(params(-5, -5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_TIMES_INT)));
    }

    @Test
    void noneAndZeroAndSuppressedMagnitudesAddNothing() {
        // MDT_None: guard passes but suffix branch returns "".
        assertEquals("Fire Damage for 60 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_NONE)));
        // Both zero: outer (min||max) guard skips the block entirely.
        assertEquals("Fire Damage for 60 seconds on self",
                compose(params(0, 0, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_POINTS)));
        // noMagnitude suppresses even nonzero magnitudes (widgets.cpp:395).
        EffectLineData.Params suppressed = new EffectLineData.Params(
                MagicRules.EFFECT_FIRE_DAMAGE, 0, 0, 5, 5, EffectLine.RANGE_SELF, 60, 0,
                false, false, true, true);
        assertEquals("Fire Damage for 60 seconds on self",
                compose(suppressed, info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void durationFloorsAtOneUnlessAppliedOnce() {
        // No AppliedOnce: duration=max(1,0)=1 -> " for 1 second" (widgets.cpp:445-453).
        assertEquals("Fire Damage 5 points for 1 second on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 0, 0), info(EffectDisplayText.MDT_POINTS)));
        // Defaults duration -1 floors to 1 the same way.
        assertEquals("Fire Damage 5 points for 1 second on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, -1, 0), info(EffectDisplayText.MDT_POINTS)));
        // AppliedOnce keeps 0, and 0 suppresses the duration text.
        EffectLineData.MagicEffectInfo appliedOnce = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_FIRE_DAMAGE, "Fire Damage", MagicRules.FLAG_APPLIED_ONCE,
                EffectDisplayText.MDT_POINTS, null, null);
        assertEquals("Fire Damage 5 points on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 0, 0), appliedOnce));
        // AppliedOnce with positive duration still prints it.
        assertEquals("Fire Damage 5 points for 5 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 5, 0), appliedOnce));
    }

    @Test
    void noDurationFlagSuppressesDurationText() {
        EffectLineData.MagicEffectInfo noDuration = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_FIRE_DAMAGE, "Fire Damage", MagicRules.FLAG_NO_DURATION,
                EffectDisplayText.MDT_POINTS, null, null);
        assertEquals("Fire Damage 5 points on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), noDuration));
    }

    @Test
    void constantEffectsSuppressDurationAreaAndTarget() {
        // isConstant skips the whole duration/area/target block (widgets.cpp:442-474).
        EffectLineData.Params constant = new EffectLineData.Params(
                MagicRules.EFFECT_FIRE_DAMAGE, 0, 0, 5, 5, EffectLine.RANGE_TARGET, 60, 10,
                false, true, false, true);
        assertEquals("Fire Damage 5 points", compose(constant, info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void areaUsesLiteralTagsBetweenDurationAndTarget() {
        // '" #{sin} " + area + " #{sfootarea}"' stays unresolved tags (widgets.cpp:458).
        assertEquals("Fire Damage 5 points for 60 seconds #{sin} 10 #{sfootarea} on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 10), info(EffectDisplayText.MDT_POINTS)));
        // Area 0 adds nothing.
        assertEquals("Fire Damage 5 points for 60 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void noTargetAndUnknownRangeVariants() {
        // noTarget (potions) drops " on <range>" entirely (widgets.cpp:462).
        EffectLineData.Params potion = new EffectLineData.Params(
                MagicRules.EFFECT_FIRE_DAMAGE, 0, 0, 5, 5, EffectLine.RANGE_SELF, 60, 0,
                true, false, false, true);
        assertEquals("Fire Damage 5 points for 60 seconds",
                compose(potion, info(EffectDisplayText.MDT_POINTS)));
        // Range -1: " on " is appended, then no if-branch matches (literal trailing space).
        assertEquals("Fire Damage 5 points for 60 seconds on ",
                compose(params(5, 5, -1, 60, 0), info(EffectDisplayText.MDT_POINTS)));
    }

    @Test
    void skillAndAttributeVerbsReplaceEffectName() {
        // DrainSkill+TargetSkill: verb "DRAIN" + " " + skill name (magiceffects.cpp:194,205-208).
        EffectLineData.MagicEffectInfo drainSkill = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_DRAIN_SKILL, "Drain Skill", EffectLine.FLAG_TARGET_SKILL,
                EffectDisplayText.MDT_POINTS, "Destruction", null);
        assertEquals("DRAIN Destruction 5 points for 60 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), drainSkill));
        // FortifyAttribute+TargetAttribute: "FORTIFY" + " " + attribute name.
        EffectLineData.MagicEffectInfo fortifyAttribute = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_FORTIFY_ATTRIBUTE, "Fortify Attribute", EffectLine.FLAG_TARGET_ATTRIBUTE,
                EffectDisplayText.MDT_POINTS, null, "Strength");
        assertEquals("FORTIFY Strength 5 points for 60 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), fortifyAttribute));
    }

    @Test
    void unmatchedVerbAndEmptyVerbFallBackToEffectName() {
        // DrainHealth is in no verb pair: name kept, then " "+skill appended (cpp:202-208).
        EffectLineData.MagicEffectInfo drainHealth = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_DRAIN_HEALTH, "Drain Health", EffectLine.FLAG_TARGET_SKILL,
                EffectDisplayText.MDT_POINTS, "Alchemy", null);
        assertEquals("Drain Health Alchemy 5 points for 60 seconds on self",
                compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), drainHealth));
        // Empty sDrain (null -> "") leaves spellLine empty, so the name fallback fires (cpp:202-203).
        EffectLineData.Strings noDrain = new EffectLineData.Strings(
                "ABSORB", "DAMAGE", null, "FORTIFY", "RESTORE",
                "point", "points", "%", "feet", "level", "levels", "to",
                "second", "seconds", "xINT", "for", "on", "self", "touch", "target");
        EffectLineData.MagicEffectInfo drainSkill = new EffectLineData.MagicEffectInfo(
                MagicRules.EFFECT_DRAIN_SKILL, "Drain Skill", EffectLine.FLAG_TARGET_SKILL,
                EffectDisplayText.MDT_POINTS, "Destruction", null);
        assertEquals("Drain Skill Destruction 5 points for 60 seconds on self",
                EffectLine.compose(params(5, 5, EffectLine.RANGE_SELF, 60, 0), drainSkill, noDrain));
    }

    @Test
    void defaultsMirrorCppConstructor() {
        // widgets.hpp:44-48: magnitudes/range/duration -1, area 0, known true.
        EffectLineData.Params defaults = EffectLineData.Params.defaults();
        assertEquals(-1, defaults.magnMin());
        assertEquals(-1, defaults.magnMax());
        assertEquals(-1, defaults.range());
        assertEquals(-1, defaults.duration());
        assertEquals(0, defaults.area());
        assertTrue(defaults.known());
        assertFalse(defaults.noTarget());
        assertFalse(defaults.isConstant());
        assertFalse(defaults.noMagnitude());
    }

    @Test
    void effectListFromEsmCopiesFieldsInOrder() {
        // EsmEffect ctor: (effectId, skill, attribute, range, area, duration, magnMin, magnMax).
        EsmEffect first = new EsmEffect(MagicRules.EFFECT_FIRE_DAMAGE, 3, 0, 0, 0, 60, 5, 9);
        EsmEffect second = new EsmEffect(MagicRules.EFFECT_FORTIFY_ATTRIBUTE, 0, 7, 2, 10, 1, 1, 1);
        List<EffectLineData.Params> result = EffectLine.effectListFromEsm(List.of(first, second));
        assertEquals(2, result.size());
        EffectLineData.Params a = result.get(0);
        assertEquals(MagicRules.EFFECT_FIRE_DAMAGE, a.effectId());
        assertEquals(3, a.skill());
        assertEquals(0, a.attribute());
        assertEquals(5, a.magnMin());
        assertEquals(9, a.magnMax());
        assertEquals(0, a.range());
        assertEquals(60, a.duration());
        assertEquals(0, a.area());
        assertTrue(a.known());
        assertFalse(a.isConstant());
        EffectLineData.Params b = result.get(1);
        assertEquals(7, b.attribute());
        assertEquals(2, b.range());
        assertEquals(10, b.area());
        assertEquals(1, b.duration());
        assertEquals(1, b.magnMin());
        assertEquals(1, b.magnMax());
        assertEquals(0, EffectLine.effectListFromEsm(null).size());
    }
}
