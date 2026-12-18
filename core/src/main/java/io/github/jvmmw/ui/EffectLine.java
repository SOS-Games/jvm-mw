package io.github.jvmmw.ui;

import io.github.jvmmw.esm.EffectDisplayText;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.List;

/**
 * Canonical spell-effect line composer (MWSpellEffect text).
 * Inputs arrive as records: effect params, magic-effect info
 * (name, flags, MDT display type, skill/attribute names) and
 * resolved GMST strings. Null GMST strings read as empty,
 * matching getGameSettingString(id, {}) fallbacks. Icon and
 * width handling stay with the widget; the unknown-effect
 * branch returns "?" here.
 */
public final class EffectLine {

    /** ENAM range values (components/esm/defs.hpp:25-29 @ f4bec41). */
    public static final int RANGE_SELF = 0;
    public static final int RANGE_TOUCH = 1;
    public static final int RANGE_TARGET = 2;

    /** MGEF flags not named in MagicRules (components/esm3/loadmgef.hpp:34-36 @ f4bec41). */
    public static final int FLAG_TARGET_SKILL = 0x1;
    public static final int FLAG_TARGET_ATTRIBUTE = 0x2;

    // OpenMW mwgui/widgets.hpp:37-66 @ f4bec41
    /** SpellEffectParams mirror. -1 magn/range/duration means unavailable; RefIds are effect indices, 0 = none here. */
    public record Params(int effectId, int skill, int attribute, int magnMin, int magnMax, int range,
            int duration, int area, boolean noTarget, boolean isConstant, boolean noMagnitude, boolean known) {
        /** C++ constructor defaults: magnitudes/range/duration -1, area 0, known true, display flags false. */
        public static Params defaults() {
            return new Params(0, 0, 0, -1, -1, -1, -1, 0, false, false, false, true);
        }
    }

    /** Magic-effect inputs for one line: display name, MGEF flags, MDT type (EffectDisplayText.MDT_*), target names (null = no such record). */
    public record MagicEffectInfo(int effectId, String name, int flags, int displayType, String skillName,
            String attributeName) {
    }

    /**
     * Resolved GMST strings, one field per getGameSettingString
     * call: absorb=sAbsorb, damage=sDamage, drain=sDrain,
     * fortify=sFortify, restore=sRestore, point=spoint,
     * points=spoints, percent=spercent, feet=sfeet, level=sLevel,
     * levels=sLevels, to=sTo, second=ssecond, seconds=sseconds,
     * timesInt=sXTimesINT, forMagic=sfor, onWord=sonword,
     * rangeSelf=sRangeSelf, rangeTouch=sRangeTouch,
     * rangeTarget=sRangeTarget. The area words stay literal
     * "#{sin}" / "#{sfootarea}" tags, as in OpenMW.
     */
    public record Strings(String absorb, String damage, String drain, String fortify, String restore,
            String point, String points, String percent, String feet, String level, String levels, String to,
            String second, String seconds, String timesInt, String forMagic, String onWord, String rangeSelf,
            String rangeTouch, String rangeTarget) {
    }

    private EffectLine() {
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    // OpenMW mwgui/widgets.cpp:363-481 @ f4bec41 (MWSpellEffect::updateWidgets text composition)
    /**
     * Builds the spell line. Unknown effects read "?". OpenMW
     * also writes the floored duration back into its params;
     * this pure composer keeps the floor local (output-equal).
     */
    public static String compose(Params params, MagicEffectInfo effect, Strings strings) {
        if (!params.known()) {
            return "?";
        }
        String spellLine = magicEffectString(effect, strings);
        if ((params.magnMin() != 0 || params.magnMax() != 0) && !params.noMagnitude()) {
            spellLine += magnitudeSuffix(params, effect, strings);
        }
        if (!params.isConstant()) {
            int duration = params.duration();
            if ((effect.flags() & MagicRules.FLAG_APPLIED_ONCE) == 0) {
                duration = Math.max(1, duration);
            }
            String sec = " " + nz(strings.second());
            String secs = " " + nz(strings.seconds());
            if (duration > 0 && (effect.flags() & MagicRules.FLAG_NO_DURATION) == 0) {
                spellLine += ' ';
                spellLine += nz(strings.forMagic());
                spellLine += ' ' + Integer.toString(duration) + (duration == 1 ? sec : secs);
            }
            if (params.area() > 0) {
                spellLine += " #{sin} " + params.area() + " #{sfootarea}";
            }
            if (!params.noTarget()) {
                spellLine += ' ';
                spellLine += nz(strings.onWord());
                spellLine += ' ';
                if (params.range() == RANGE_SELF) {
                    spellLine += nz(strings.rangeSelf());
                } else if (params.range() == RANGE_TOUCH) {
                    spellLine += nz(strings.rangeTouch());
                } else if (params.range() == RANGE_TARGET) {
                    spellLine += nz(strings.rangeTarget());
                }
            }
        }
        return spellLine;
    }

    // OpenMW mwmechanics/magiceffects.cpp:178-216 @ f4bec41 (getMagicEffectString)
    /**
     * Verb + effect name + target name. Skill/attribute pointers
     * map to non-null names in Java (an empty name still counts
     * as present, trailing space and all). An empty verb result
     * falls back to the effect name, as in OpenMW.
     */
    private static String magicEffectString(MagicEffectInfo effect, Strings strings) {
        boolean targetsSkill = (effect.flags() & FLAG_TARGET_SKILL) != 0 && effect.skillName() != null;
        boolean targetsAttribute = (effect.flags() & FLAG_TARGET_ATTRIBUTE) != 0 && effect.attributeName() != null;
        String spellLine = "";
        if (targetsSkill || targetsAttribute) {
            int id = effect.effectId();
            if (id == MagicRules.EFFECT_ABSORB_ATTRIBUTE || id == MagicRules.EFFECT_ABSORB_SKILL) {
                spellLine = nz(strings.absorb());
            } else if (id == MagicRules.EFFECT_DAMAGE_ATTRIBUTE || id == MagicRules.EFFECT_DAMAGE_SKILL) {
                spellLine = nz(strings.damage());
            } else if (id == MagicRules.EFFECT_DRAIN_ATTRIBUTE || id == MagicRules.EFFECT_DRAIN_SKILL) {
                spellLine = nz(strings.drain());
            } else if (id == MagicRules.EFFECT_FORTIFY_ATTRIBUTE || id == MagicRules.EFFECT_FORTIFY_SKILL) {
                spellLine = nz(strings.fortify());
            } else if (id == MagicRules.EFFECT_RESTORE_ATTRIBUTE || id == MagicRules.EFFECT_RESTORE_SKILL) {
                spellLine = nz(strings.restore());
            }
        }
        if (spellLine.isEmpty()) {
            spellLine = nz(effect.name());
        }
        if (targetsSkill) {
            spellLine += ' ';
            spellLine += effect.skillName();
        } else if (targetsAttribute) {
            spellLine += ' ';
            spellLine += effect.attributeName();
        }
        return spellLine;
    }

    // OpenMW mwgui/widgets.cpp:395-440 @ f4bec41 (magnitude block of updateWidgets)
    /**
     * Range magnitude suffix including its leading space.
     * TimesInt numbers delegate to EffectDisplayText
     * (formatMagnitude prints " " + value/10 with one decimal,
     * identical to the widgets formatter); the range join and
     * unit wording stay here because the spell helper formats
     * single tooltip values (": N", magnitude>1 plurality) with
     * no range form, so delegating the rest would change the
     * widgets strings. The final else is the OpenMW Points
     * branch, reached by any other display type value.
     */
    private static String magnitudeSuffix(Params params, MagicEffectInfo effect, Strings strings) {
        int displayType = effect.displayType();
        String to = " " + nz(strings.to()) + " ";
        if (displayType == EffectDisplayText.MDT_TIMES_INT) {
            StringBuilder result = new StringBuilder();
            result.append(EffectDisplayText.formatMagnitude(params.magnMin(), displayType));
            if (params.magnMin() != params.magnMax()) {
                result.append(to);
                result.append(EffectDisplayText.formatMagnitude(params.magnMax(), displayType).substring(1));
            }
            result.append(nz(strings.timesInt()));
            return result.toString();
        }
        if (displayType == EffectDisplayText.MDT_NONE) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        result.append(' ').append(params.magnMin());
        if (params.magnMin() != params.magnMax()) {
            result.append(to).append(params.magnMax());
        }
        if (displayType == EffectDisplayText.MDT_PERCENTAGE) {
            result.append(nz(strings.percent()));
        } else if (displayType == EffectDisplayText.MDT_FEET) {
            result.append(' ');
            result.append(nz(strings.feet()));
        } else if (displayType == EffectDisplayText.MDT_LEVEL) {
            result.append(' ');
            if (params.magnMin() == params.magnMax() && Math.abs(params.magnMin()) == 1) {
                result.append(nz(strings.level()));
            } else {
                result.append(nz(strings.levels()));
            }
        } else {
            result.append(' ');
            if (params.magnMin() == params.magnMax() && Math.abs(params.magnMin()) == 1) {
                result.append(nz(strings.point()));
            } else {
                result.append(nz(strings.points()));
            }
        }
        return result.toString();
    }

    // OpenMW mwgui/widgets.cpp:329-346 @ f4bec41 (MWEffectList::effectListFromESM)
    /**
     * Copies ESM effect fields into params in list order
     * (C++ indexes are ignored). Display flags take constructor
     * defaults. Null input gives an empty list here; OpenMW
     * dereferences its pointer.
     */
    public static List<Params> effectListFromEsm(List<EsmEffect> effects) {
        List<Params> result = new ArrayList<>();
        if (effects == null) {
            return result;
        }
        for (EsmEffect effectInfo : effects) {
            Params params = new Params(
                    effectInfo.effectId,
                    effectInfo.skill,
                    effectInfo.attribute,
                    effectInfo.magnMin,
                    effectInfo.magnMax,
                    effectInfo.range,
                    effectInfo.duration,
                    effectInfo.area,
                    false,
                    false,
                    false,
                    true);
            result.add(params);
        }
        return result;
    }
}
