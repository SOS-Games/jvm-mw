package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Spellmaking pure rules: known-effect collection, effect editor
 * defaults and range cycling, spell cost and price, and the buy
 * validation order. Ported from the mwgui spell creation bodies;
 * see the per-method references. Inputs Java cannot supply (the
 * player spell list, the barter offer) arrive as parameters.
 */
public final class SpellMakingRules {
    /** Magic effect flag bits (loadmgef.hpp:31-61 @ f4bec41). */
    public static final int FLAG_TARGET_SKILL = 0x1;
    public static final int FLAG_TARGET_ATTRIBUTE = 0x2;
    public static final int FLAG_CAST_SELF = 0x40;
    public static final int FLAG_CAST_TOUCH = 0x80;
    public static final int FLAG_CAST_TARGET = 0x100;
    public static final int FLAG_ALLOW_SPELLMAKING = 0x200;
    public static final int FLAG_ALLOW_ENCHANTING = 0x400;

    /** EffectEditorBase modes (spellcreationdialog.hpp Type @ f4bec41). */
    public static final int MODE_SPELLMAKING = 0;
    public static final int MODE_ENCHANTING = 1;

    /** Hard cap on used effects (spellcreationdialog.cpp:885 @ f4bec41). */
    public static final int MAX_EFFECTS = 8;

    /**
     * Vanilla GMST fSpellMakingValueMult value, used at
     * spellcreationdialog.cpp:724-726 @ f4bec41 (shipped value
     * 7.0f, defaultgmsts.cpp:1812 @ f4bec41). Fallback when the
     * caller supplies no loaded GMST value.
     */
    public static final float SPELL_MAKING_VALUE_MULT = 7f;

    /**
     * Vanilla GMST fSpellValueMult value, used at
     * spellbuyingwindow.cpp:56-58 @ f4bec41 (shipped value 10.0f,
     * defaultgmsts.cpp:1814 @ f4bec41). Fallback when the caller
     * supplies no loaded GMST value.
     */
    public static final float SPELL_VALUE_MULT = 10f;

    /**
     * The two spell price GMSTs, supplied live by the integrator
     * from the loaded cell GMSTs (spellcreationdialog.cpp:724,
     * spellbuyingwindow.cpp:58 @ f4bec41). {@link #VANILLA}
     * carries the shipped Morrowind.esm values and backs the
     * legacy no-override overloads.
     */
    public record Gmsts(float spellMakingValueMult, float spellValueMult) {
        public static final Gmsts VANILLA =
            new Gmsts(SPELL_MAKING_VALUE_MULT, SPELL_VALUE_MULT);
    }

    /** Loaded fSpellMakingValueMult, else the vanilla value. */
    public static float spellMakingValueMult(Float gmstValue) {
        return gmstValue == null ? SPELL_MAKING_VALUE_MULT : gmstValue;
    }

    /** Loaded fSpellValueMult, else the vanilla value. */
    public static float spellValueMult(Float gmstValue) {
        return gmstValue == null ? SPELL_VALUE_MULT : gmstValue;
    }

    /** Buy validation outcomes in onBuyButtonClicked order. */
    public enum BuyRefusal {
        NO_EFFECTS, NO_NAME, ZERO_COST, NO_GOLD, OK
    }

    /** Add-effect check outcomes in onAvailableEffectClicked order. */
    public enum AddRefusal {
        OK, LIMIT_REACHED, NO_ALLOWED_RANGE, NEEDS_SKILL_PICK, NEEDS_ATTRIBUTE_PICK, DUPLICATE
    }

    private SpellMakingRules() {
    }

    // OpenMW spellcreationdialog.cpp:38-41 @ f4bec41 (sortMagicEffects:
    // plain name less-than, byte order).
    public static int compareByName(EsmMagicEffect a, EsmMagicEffect b) {
        return displayName(a).compareTo(displayName(b));
    }

    /** Display name of an effect row: its record name, else the table name. */
    public static String displayName(EsmMagicEffect mgef) {
        if (mgef == null) {
            return "";
        }
        if (mgef.id != null && !mgef.id.isEmpty()) {
            return mgef.id;
        }
        String name = MagicRules.effectName(mgef.index);
        return name == null ? "" : name;
    }

    /**
     * Effects known to the player for one editor mode.
     * OpenMW spellcreationdialog.cpp:773-805 @ f4bec41
     * (EffectEditorBase::startEditing): normal spells only, the
     * mode's allow flag required, first occurrence wins, sorted by
     * name. Returns the de-duplicated effect indices in sort order.
     */
    public static List<Integer> knownEffects(List<EsmSpell> knownSpells, EsmMagicEffect[] byIndex, int mode) {
        int required = mode == MODE_ENCHANTING ? FLAG_ALLOW_ENCHANTING : FLAG_ALLOW_SPELLMAKING;
        List<EsmMagicEffect> found = new ArrayList<>();
        if (knownSpells != null) {
            for (EsmSpell spell : knownSpells) {
                if (spell == null || spell.type != EsmSpell.TYPE_SPELL) {
                    continue;
                }
                for (EsmEffect line : spell.effects) {
                    EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, line.effectId);
                    if (mgef == null || (mgef.flags & required) == 0) {
                        continue;
                    }
                    boolean seen = false;
                    for (EsmMagicEffect other : found) {
                        if (other.index == mgef.index) {
                            seen = true;
                            break;
                        }
                    }
                    if (!seen) {
                        found.add(mgef);
                    }
                }
            }
        }
        found.sort(SpellMakingRules::compareByName);
        List<Integer> result = new ArrayList<>(found.size());
        for (EsmMagicEffect mgef : found) {
            result.add(mgef.index);
        }
        return result;
    }

    /** Whether self range is allowed (spellcreationdialog.cpp:127 @ f4bec41). */
    public static boolean allowSelf(EsmMagicEffect mgef, boolean constant) {
        return mgef != null && ((mgef.flags & FLAG_CAST_SELF) != 0 || constant);
    }

    /** Whether touch range is allowed (spellcreationdialog.cpp:128 @ f4bec41). */
    public static boolean allowTouch(EsmMagicEffect mgef, boolean constant) {
        return mgef != null && (mgef.flags & FLAG_CAST_TOUCH) != 0 && !constant;
    }

    /** Whether target range is allowed (spellcreationdialog.cpp:287 @ f4bec41). */
    public static boolean allowTarget(EsmMagicEffect mgef, boolean constant) {
        return mgef != null && (mgef.flags & FLAG_CAST_TARGET) != 0 && !constant;
    }

    /**
     * Next range after one range-button click.
     * OpenMW spellcreationdialog.cpp:278-293 @ f4bec41
     * (onRangeButtonClicked), literally: advance by one, then three
     * sequential single-step skips (a click can skip twice when the
     * next two ranges are both disallowed).
     */
    public static int nextRange(int currentRange, EsmMagicEffect mgef, boolean constant) {
        int range = (currentRange + 1) % 3;
        if (range == MagicRules.EFFECT_RANGE_SELF && !allowSelf(mgef, constant)) {
            range = (range + 1) % 3;
        }
        if (range == MagicRules.EFFECT_RANGE_TOUCH && !allowTouch(mgef, constant)) {
            range = (range + 1) % 3;
        }
        if (range == MagicRules.EFFECT_RANGE_TARGET && !allowTarget(mgef, constant)) {
            range = (range + 1) % 3;
        }
        return range;
    }

    /**
     * Range a fresh line starts at. OpenMW
     * spellcreationdialog.cpp:135-148 @ f4bec41 (newEffect): pick
     * the first allowed range by the self/touch/target fallback,
     * then fire one range-button click, which advances past it.
     */
    public static int defaultRange(EsmMagicEffect mgef, boolean constant) {
        int range = MagicRules.EFFECT_RANGE_SELF;
        if (!allowSelf(mgef, constant)) {
            range = MagicRules.EFFECT_RANGE_TOUCH;
        }
        if (!allowTouch(mgef, constant)) {
            range = MagicRules.EFFECT_RANGE_TARGET;
        }
        return nextRange(range, mgef, constant);
    }

    /**
     * Fresh editor line for an effect. OpenMW
     * spellcreationdialog.cpp:140-145 @ f4bec41 (newEffect):
     * magnitudes 1/1, duration 1, area 0; the skill/attribute ids
     * arrive from the pickers the caller ran (setSkill /
     * setAttribute at :330-340 @ f4bec41).
     */
    public static EsmEffect defaultLine(int effectId, int skill, int attribute,
                                        EsmMagicEffect mgef, boolean constant) {
        return new EsmEffect(effectId, skill, attribute, defaultRange(mgef, constant), 0, 1, 1, 1);
    }

    /** Magnitude box visibility (spellcreationdialog.cpp:239 @ f4bec41). */
    public static boolean showMagnitude(EsmMagicEffect mgef) {
        return mgef == null || (mgef.flags & MagicRules.FLAG_NO_MAGNITUDE) == 0;
    }

    /** Duration box visibility (spellcreationdialog.cpp:245 @ f4bec41). */
    public static boolean showDuration(EsmMagicEffect mgef, boolean constant) {
        return !constant && (mgef == null || (mgef.flags & MagicRules.FLAG_NO_DURATION) == 0);
    }

    /** Area box visibility (spellcreationdialog.cpp:251 @ f4bec41). */
    public static boolean showArea(int range) {
        return range != MagicRules.EFFECT_RANGE_SELF;
    }

    /**
     * Magnitude minimum from a slider position. OpenMW
     * spellcreationdialog.cpp:342-350 @ f4bec41
     * (onMagnitudeMinChanged): value is position + 1, then the
     * maximum check runs again (see clampMagnitudeMax).
     */
    public static int magnitudeMinAt(int sliderPos) {
        return sliderPos + 1;
    }

    /**
     * Magnitude maximum from a slider position, clamped up to the
     * current minimum. OpenMW spellcreationdialog.cpp:352-363
     * @ f4bec41 (onMagnitudeMaxChanged): when pos + 1 is below the
     * minimum, the position resets to minimum - 1.
     */
    public static int clampMagnitudeMax(int sliderPos, int currentMagnMin) {
        int pos = sliderPos;
        if (pos + 1 < Math.abs(currentMagnMin)) {
            pos = currentMagnMin - 1;
        }
        return pos + 1;
    }

    /** Duration from a slider position (spellcreationdialog.cpp:371-376 @ f4bec41). */
    public static int durationAt(int sliderPos) {
        return sliderPos + 1;
    }

    /** Area from a slider position; self range forces 0 (spellcreationdialog.cpp:378-383 @ f4bec41). */
    public static int areaAt(int sliderPos, int range) {
        return range == MagicRules.EFFECT_RANGE_SELF ? 0 : sliderPos;
    }

    /**
     * Whether clicking this available effect may start editing.
     * OpenMW spellcreationdialog.cpp:883-933 @ f4bec41
     * (onAvailableEffectClicked), in order: the 8-effect cap, the
     * no-allowed-range guard, the TargetSkill / TargetAttribute
     * pickers, then the one-type duplicate guard (the duplicate
     * check sits in the plain branch only, as in OpenMW).
     */
    public static AddRefusal checkAdd(List<EsmEffect> used, int effectId, EsmMagicEffect mgef, boolean constant) {
        if (used != null && used.size() >= MAX_EFFECTS) {
            return AddRefusal.LIMIT_REACHED;
        }
        if (!allowSelf(mgef, constant) && !allowTouch(mgef, constant) && !allowTarget(mgef, constant)) {
            return AddRefusal.NO_ALLOWED_RANGE;
        }
        if (mgef != null && (mgef.flags & FLAG_TARGET_SKILL) != 0) {
            return AddRefusal.NEEDS_SKILL_PICK;
        }
        if (mgef != null && (mgef.flags & FLAG_TARGET_ATTRIBUTE) != 0) {
            return AddRefusal.NEEDS_ATTRIBUTE_PICK;
        }
        if (used != null) {
            for (EsmEffect line : used) {
                if (line.effectId == effectId) {
                    return AddRefusal.DUPLICATE;
                }
            }
        }
        return AddRefusal.OK;
    }

    /**
     * Normalized icon path for one effect row: the record's ITEX
     * value (EsmMagicEffect.icon) with backslashes folded to
     * slashes, or empty when the effect carries none. Upstream
     * reads the same field (loadmgef.hpp:95 @ f4bec41, mIcon) for
     * the used-effect rows (widgets.cpp:479-480 @ f4bec41) and the
     * edit dialog (spellcreationdialog.cpp:218-219 @ f4bec41),
     * through ResourceHelpers::correctIconPath
     * (resourcehelpers.cpp:143-146 @ f4bec41). The icons/ prefix
     * and .tga-to-.dds fallback stay with the UI resolver, as in
     * ItemWidget.correctPath; this pure step only normalizes.
     */
    public static String iconPath(EsmMagicEffect mgef) {
        if (mgef == null || mgef.icon == null) {
            return "";
        }
        return mgef.icon.trim().replace('\\', '/');
    }

    /**
     * Cumulative spellmaking cost after each line, in line order:
     * Position i is the running total once line i has been added
     * (and multiplied by 1.5 when line i is target-range), so the
     * last entry equals rawCost. EnchantingRules.effectCosts is
     * the same shape for enchant points. Null or empty input gives
     * an empty list. Upstream shows no per-line figure (only the
     * total at spellcreationdialog.cpp:722 @ f4bec41); this split
     * exists so each row can show its own running cost without
     * changing the total.
     */
    public static List<Float> lineCosts(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        List<Float> costs = new ArrayList<>();
        if (lines != null) {
            float y = 0f;
            for (EsmEffect line : lines) {
                y += Math.max(1f, MagicRules.effectCost(line, MagicRules.mgefAt(byIndex, line.effectId),
                    MagicRules.COST_PLAYER_SPELL));
                if (line.range == MagicRules.EFFECT_RANGE_TARGET) {
                    y *= 1.5f;
                }
                costs.add(y);
            }
        }
        return costs;
    }

    /**
     * Per-line cost contributions: each entry is what that line
     * adds to the running total, so the entries sum to rawCost.
     * A target-range line's contribution includes the 1.5x it
     * applies to earlier lines (see lineCosts); a self or touch
     * line contributes its floored PlayerSpell cost. Null or
     * empty input gives an empty list.
     */
    public static List<Float> lineCostContributions(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        List<Float> contributions = new ArrayList<>();
        float previous = 0f;
        for (float cumulative : lineCosts(lines, byIndex)) {
            contributions.add(cumulative - previous);
            previous = cumulative;
        }
        return contributions;
    }

    /**
     * Raw spellmaking cost total before truncation. OpenMW
     * spellcreationdialog.cpp:704-718 @ f4bec41
     * (notifyEffectsChanged): each line adds max(1, PlayerSpell
     * cost), and a target-range line then multiplies the running
     * total (including earlier lines) by 1.5.
     */
    public static float rawCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        List<Float> costs = lineCosts(lines, byIndex);
        return costs.isEmpty() ? 0f : costs.get(costs.size() - 1);
    }

    /** Displayed magicka cost: the raw total truncated (spellcreationdialog.cpp:718 @ f4bec41). */
    public static int spellCost(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        return (int) rawCost(lines, byIndex);
    }

    /**
     * Spellmaking price before the barter offer, vanilla GMST.
     * OpenMW spellcreationdialog.cpp:726-727 @ f4bec41:
     * max(1, (int)(y * fSpellMakingValueMult)); the caller runs
     * the result through BarterRules.buyPrice.
     */
    public static int price(float rawCost) {
        return price((Float) null, rawCost);
    }

    /**
     * Spellmaking price with the loaded fSpellMakingValueMult;
     * null falls back to the vanilla value (see price(float)).
     */
    public static int price(Float spellMakingValueMult, float rawCost) {
        return Math.max(1, (int) (rawCost * spellMakingValueMult(spellMakingValueMult)));
    }

    /** Spellmaking price with supplied GMSTs; null reads vanilla. */
    public static int price(Gmsts gmsts, float rawCost) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return price(Float.valueOf(g.spellMakingValueMult()), rawCost);
    }

    /** Spellmaking price from effect lines (see price(float)). */
    public static int price(List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        return price(rawCost(lines, byIndex));
    }

    /** Spellmaking price from effect lines with supplied GMSTs. */
    public static int price(Gmsts gmsts, List<EsmEffect> lines, EsmMagicEffect[] byIndex) {
        return price(gmsts, rawCost(lines, byIndex));
    }

    /**
     * Buying-spell price before the barter offer, vanilla GMST.
     * OpenMW spellbuyingwindow.cpp:56-58 @ f4bec41:
     * max(1, (int)(calcSpellCost * fSpellValueMult)).
     */
    public static int buyingPrice(int spellCost) {
        return buyingPrice((Float) null, spellCost);
    }

    /**
     * Buying-spell price with the loaded fSpellValueMult; null
     * falls back to the vanilla value (see buyingPrice(int)).
     */
    public static int buyingPrice(Float spellValueMult, int spellCost) {
        return Math.max(1, (int) (spellCost * spellValueMult(spellValueMult)));
    }

    /** Buying-spell price with supplied GMSTs; null reads vanilla. */
    public static int buyingPrice(Gmsts gmsts, int spellCost) {
        Gmsts g = gmsts == null ? Gmsts.VANILLA : gmsts;
        return buyingPrice(Float.valueOf(g.spellValueMult()), spellCost);
    }

    /**
     * Buy validation in onBuyButtonClicked order. OpenMW
     * spellcreationdialog.cpp:625-653 @ f4bec41: no effects, no
     * name, zero displayed cost, price over gold.
     */
    public static BuyRefusal validateBuy(int effectCount, String name, int displayedCost, int price, int playerGold) {
        if (effectCount <= 0) {
            return BuyRefusal.NO_EFFECTS;
        }
        if (name == null || name.isEmpty()) {
            return BuyRefusal.NO_NAME;
        }
        if (displayedCost == 0) {
            return BuyRefusal.ZERO_COST;
        }
        if (price > playerGold) {
            return BuyRefusal.NO_GOLD;
        }
        return BuyRefusal.OK;
    }
}
