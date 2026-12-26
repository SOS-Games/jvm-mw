package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Spellmaking editor rules: known effects, ranges, cost order, prices, validation. */
class SpellMakingRulesTest {
    private static EsmMagicEffect mgef(int index, float baseCost, int flags, String name) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = name;
        mgef.baseCost = baseCost;
        mgef.flags = flags;
        return mgef;
    }

    private static EsmEffect line(int effectId, int range, int area, int duration, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, -1, range, area, duration, magnMin, magnMax);
    }

    private static EsmSpell spell(int type, EsmEffect... lines) {
        EsmSpell spell = new EsmSpell();
        spell.id = "s" + type + lines.length;
        spell.type = type;
        spell.effects.addAll(List.of(lines));
        return spell;
    }

    private static EsmMagicEffect[] byIndex(EsmMagicEffect... rows) {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        for (EsmMagicEffect row : rows) {
            byIndex[row.index] = row;
        }
        return byIndex;
    }

    @Test
    void knownEffectsFiltersByModeAndSortsByName() {
        int allowBoth = SpellMakingRules.FLAG_ALLOW_SPELLMAKING | SpellMakingRules.FLAG_ALLOW_ENCHANTING
            | SpellMakingRules.FLAG_CAST_SELF;
        EsmMagicEffect zed = mgef(14, 3f, allowBoth, "Zed");
        EsmMagicEffect alpha = mgef(15, 3f, allowBoth, "Alpha");
        EsmMagicEffect enchantOnly = mgef(16, 3f, SpellMakingRules.FLAG_ALLOW_ENCHANTING, "Mid");
        EsmMagicEffect[] byIndex = byIndex(zed, alpha, enchantOnly);
        EsmSpell known = spell(EsmSpell.TYPE_SPELL, line(14, 0, 0, 1, 1, 1), line(16, 0, 0, 1, 1, 1));
        EsmSpell again = spell(EsmSpell.TYPE_SPELL, line(15, 0, 0, 1, 1, 1), line(14, 0, 0, 1, 1, 1));
        EsmSpell power = spell(EsmSpell.TYPE_POWER, line(15, 0, 0, 1, 1, 1));
        List<EsmSpell> knownSpells = List.of(known, again, power);
        // spellmaking: 14 (Zed) and 15 (Alpha), deduped, name order Alpha first.
        assertEquals(List.of(15, 14),
            SpellMakingRules.knownEffects(knownSpells, byIndex, SpellMakingRules.MODE_SPELLMAKING));
        // enchanting: 14, 15, 16 sorted Alpha, Mid, Zed.
        assertEquals(List.of(15, 16, 14),
            SpellMakingRules.knownEffects(knownSpells, byIndex, SpellMakingRules.MODE_ENCHANTING));
    }

    @Test
    void rangeCyclingSkipsDisallowedRanges() {
        int selfOnly = SpellMakingRules.FLAG_CAST_SELF;
        int targetOnly = SpellMakingRules.FLAG_CAST_TARGET;
        int allRanges = SpellMakingRules.FLAG_CAST_SELF | SpellMakingRules.FLAG_CAST_TOUCH
            | SpellMakingRules.FLAG_CAST_TARGET;
        // target -> self when only self allowed.
        assertEquals(0, SpellMakingRules.nextRange(2, mgef(1, 1f, selfOnly, "e"), false));
        // self -> touch disallowed -> target when only target allowed.
        assertEquals(2, SpellMakingRules.nextRange(0, mgef(1, 1f, targetOnly, "e"), false));
        // touch -> target when only target allowed.
        assertEquals(2, SpellMakingRules.nextRange(1, mgef(1, 1f, targetOnly, "e"), false));
        // all ranges: plain advance.
        assertEquals(1, SpellMakingRules.nextRange(0, mgef(1, 1f, allRanges, "e"), false));
        // no ranges: touch -> target disallowed -> lands on self (three-if chain).
        assertEquals(0, SpellMakingRules.nextRange(1, mgef(1, 1f, 0, "e"), false));
        // constant effect: touch and target never allowed.
        assertEquals(0, SpellMakingRules.nextRange(2, mgef(1, 1f, allRanges, "e"), true));
    }

    @Test
    void defaultLineUsesFallbackThenOneClick() {
        int allRanges = SpellMakingRules.FLAG_CAST_SELF | SpellMakingRules.FLAG_CAST_TOUCH
            | SpellMakingRules.FLAG_CAST_TARGET;
        // initial self, click advances to touch.
        EsmEffect line = SpellMakingRules.defaultLine(14, -1, -1, mgef(14, 3f, allRanges, "e"), false);
        assertEquals(1, line.range);
        assertEquals(1, line.magnMin);
        assertEquals(1, line.magnMax);
        assertEquals(1, line.duration);
        assertEquals(0, line.area);
        // self only: fallback self, click wraps past target back to self.
        EsmEffect selfLine = SpellMakingRules.defaultLine(14, -1, -1,
            mgef(14, 3f, SpellMakingRules.FLAG_CAST_SELF, "e"), false);
        assertEquals(0, selfLine.range);
        // constant with self allowed: same landing, duration box hidden.
        EsmMagicEffect selfOnly = mgef(14, 3f, SpellMakingRules.FLAG_CAST_SELF, "e");
        assertEquals(0, SpellMakingRules.defaultLine(14, -1, -1, selfOnly, true).range);
        assertEquals(false, SpellMakingRules.showDuration(selfOnly, true));
        assertEquals(true, SpellMakingRules.showDuration(mgef(14, 3f, 0, "e"), false));
        // area box hidden at self range only.
        assertEquals(false, SpellMakingRules.showArea(0));
        assertEquals(true, SpellMakingRules.showArea(2));
    }

    @Test
    void costAccumulatesTargetMultiplierInLineOrder() {
        // PlayerSpell cost, base 3, magn 1/1, dur 1, area 0:
        // x = 0.5*2 = 1; *0.3 = 0.3; *(1+1) = 0.6; +0.05*1*3 = 0.75; *0.5 = 0.375 -> max(1,.) = 1.
        EsmMagicEffect cheap = mgef(14, 3f, 0, "cheap");
        // base 10: x = 1; *1.0 = 1; *2 = 2; +0.05*1*10 = 2.5; *0.5 = 1.25.
        EsmMagicEffect dear = mgef(15, 10f, 0, "dear");
        EsmMagicEffect[] byIndex = byIndex(cheap, dear);
        EsmEffect selfLine = line(14, 0, 0, 1, 1, 1);
        EsmEffect targetLine = line(15, 2, 0, 1, 1, 1);
        // self then target: y = 1 + 1.25 = 2.25, *1.5 = 3.375 -> cost 3, price (int)(3.375*fSpellMakingValueMult 7) = 23.
        assertEquals(3.375f, SpellMakingRules.rawCost(List.of(selfLine, targetLine), byIndex), 0.0001f);
        assertEquals(3, SpellMakingRules.spellCost(List.of(selfLine, targetLine), byIndex));
        assertEquals(23, SpellMakingRules.price(List.of(selfLine, targetLine), byIndex));
        // target then self: y = 1.25*1.5 = 1.875, +1 = 2.875 -> cost 2.
        assertEquals(2, SpellMakingRules.spellCost(List.of(targetLine, selfLine), byIndex));
        // empty: cost 0 (notifyEffectsChanged early-out).
        assertEquals(0, SpellMakingRules.spellCost(List.of(), byIndex));
        // price floors at 1 even for a zero raw cost.
        assertEquals(1, SpellMakingRules.price(0f));
        // buying price: max(1, (int)(15*10)) = 150.
        assertEquals(150, SpellMakingRules.buyingPrice(15));
    }

    @Test
    void addChecksAndMagnitudeClamps() {
        EsmMagicEffect plain = mgef(14, 3f, SpellMakingRules.FLAG_CAST_SELF, "e");
        List<EsmEffect> used = new ArrayList<>();
        used.add(line(14, 0, 0, 1, 1, 1));
        // duplicate plain effect.
        assertEquals(SpellMakingRules.AddRefusal.DUPLICATE,
            SpellMakingRules.checkAdd(used, 14, plain, false));
        // no allowed range.
        assertEquals(SpellMakingRules.AddRefusal.NO_ALLOWED_RANGE,
            SpellMakingRules.checkAdd(List.of(), 15, mgef(15, 3f, 0, "e"), false));
        // target-skill pick comes before the duplicate check.
        int skillFlags = SpellMakingRules.FLAG_CAST_SELF | SpellMakingRules.FLAG_TARGET_SKILL;
        assertEquals(SpellMakingRules.AddRefusal.NEEDS_SKILL_PICK,
            SpellMakingRules.checkAdd(used, 14, mgef(14, 3f, skillFlags, "e"), false));
        // 8-effect cap wins first.
        List<EsmEffect> full = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            full.add(line(20 + i, 0, 0, 1, 1, 1));
        }
        assertEquals(SpellMakingRules.AddRefusal.LIMIT_REACHED,
            SpellMakingRules.checkAdd(full, 14, plain, false));
        // magnitude slider: min = pos+1; max clamps up to min.
        assertEquals(5, SpellMakingRules.magnitudeMinAt(4));
        assertEquals(5, SpellMakingRules.clampMagnitudeMax(0, 5));
        assertEquals(11, SpellMakingRules.clampMagnitudeMax(10, 5));
        assertEquals(3, SpellMakingRules.durationAt(2));
        assertEquals(0, SpellMakingRules.areaAt(7, 0));
        assertEquals(7, SpellMakingRules.areaAt(7, 2));
    }

    @Test
    void buyValidationOrderMatchesOnBuyButtonClicked() {
        // effects, then name, then zero cost, then gold.
        assertEquals(SpellMakingRules.BuyRefusal.NO_EFFECTS,
            SpellMakingRules.validateBuy(0, "", 0, 999, 0));
        assertEquals(SpellMakingRules.BuyRefusal.NO_NAME,
            SpellMakingRules.validateBuy(1, "", 0, 999, 0));
        assertEquals(SpellMakingRules.BuyRefusal.ZERO_COST,
            SpellMakingRules.validateBuy(1, "Name", 0, 999, 0));
        assertEquals(SpellMakingRules.BuyRefusal.NO_GOLD,
            SpellMakingRules.validateBuy(1, "Name", 5, 10, 3));
        assertEquals(SpellMakingRules.BuyRefusal.OK,
            SpellMakingRules.validateBuy(1, "Name", 5, 10, 10));
    }

    @Test
    void gmstOverridesWinAndNullFallsBackToVanilla() {
        // Resolvers: override wins, null reads the vanilla value.
        assertEquals(7f, SpellMakingRules.spellMakingValueMult(null), 0.0001f);
        assertEquals(2f, SpellMakingRules.spellMakingValueMult(2f), 0.0001f);
        assertEquals(10f, SpellMakingRules.spellValueMult(null), 0.0001f);
        assertEquals(3f, SpellMakingRules.spellValueMult(3f), 0.0001f);
        assertEquals(7f, SpellMakingRules.Gmsts.VANILLA.spellMakingValueMult(), 0.0001f);
        assertEquals(10f, SpellMakingRules.Gmsts.VANILLA.spellValueMult(), 0.0001f);
        // Spellmaking price over raw cost 3.375: vanilla (int)(3.375*7) = 23.
        assertEquals(23, SpellMakingRules.price(3.375f));
        assertEquals(23, SpellMakingRules.price((Float) null, 3.375f));
        assertEquals(23, SpellMakingRules.price(SpellMakingRules.Gmsts.VANILLA, 3.375f));
        assertEquals(23, SpellMakingRules.price((SpellMakingRules.Gmsts) null, 3.375f));
        // Override 2: (int)(3.375*2) = 6, by value and by record.
        assertEquals(6, SpellMakingRules.price(Float.valueOf(2f), 3.375f));
        assertEquals(6, SpellMakingRules.price(new SpellMakingRules.Gmsts(2f, 10f), 3.375f));
        // Zero override still floors at 1.
        assertEquals(1, SpellMakingRules.price(Float.valueOf(0f), 3.375f));
        // Buying price over cost 15: vanilla (int)(15*10) = 150.
        assertEquals(150, SpellMakingRules.buyingPrice(15));
        assertEquals(150, SpellMakingRules.buyingPrice((Float) null, 15));
        assertEquals(150, SpellMakingRules.buyingPrice(SpellMakingRules.Gmsts.VANILLA, 15));
        assertEquals(150, SpellMakingRules.buyingPrice((SpellMakingRules.Gmsts) null, 15));
        // Override 2: (int)(15*2) = 30, by value and by record.
        assertEquals(30, SpellMakingRules.buyingPrice(Float.valueOf(2f), 15));
        assertEquals(30, SpellMakingRules.buyingPrice(new SpellMakingRules.Gmsts(7f, 2f), 15));
        assertEquals(1, SpellMakingRules.buyingPrice(Float.valueOf(0f), 15));
    }

    @Test
    void iconPathNormalizesStoredItexAndReadsEmptyForMissing() {
        EsmMagicEffect fire = mgef(14, 3f, 0, "FireDamage");
        fire.icon = "k\\k_fireball.dds";
        // Backslashes fold to slashes; the icons/ prefix is the UI resolver's job.
        assertEquals("k/k_fireball.dds", SpellMakingRules.iconPath(fire));
        EsmMagicEffect slashed = mgef(15, 3f, 0, "ShockDamage");
        slashed.icon = "k/k_shock.dds";
        assertEquals("k/k_shock.dds", SpellMakingRules.iconPath(slashed));
        // Surrounding whitespace is not part of the stored path.
        EsmMagicEffect padded = mgef(16, 3f, 0, "FrostDamage");
        padded.icon = "  k\\k_frost.dds ";
        assertEquals("k/k_frost.dds", SpellMakingRules.iconPath(padded));
        // No stored icon, a null field, and a missing row all read empty.
        assertEquals("", SpellMakingRules.iconPath(mgef(17, 3f, 0, "Plain")));
        EsmMagicEffect nullIcon = mgef(18, 3f, 0, "NullIcon");
        nullIcon.icon = null;
        assertEquals("", SpellMakingRules.iconPath(nullIcon));
        assertEquals("", SpellMakingRules.iconPath(null));
    }

    @Test
    void lineCostsCarryRunningTotalAndContributionsSumToRawCost() {
        // Same hand-computed draft as costAccumulatesTargetMultiplierInLineOrder:
        // cheap (base 3) standalone floored cost 1, dear (base 10) standalone 1.25.
        EsmMagicEffect cheap = mgef(14, 3f, 0, "cheap");
        EsmMagicEffect dear = mgef(15, 10f, 0, "dear");
        EsmMagicEffect[] byIndex = byIndex(cheap, dear);
        EsmEffect selfLine = line(14, 0, 0, 1, 1, 1);
        EsmEffect targetLine = line(15, 2, 0, 1, 1, 1);
        EsmEffect dearSelfLine = line(15, 0, 0, 1, 1, 1);
        // Cumulative: self then target -> [1, (1 + 1.25) * 1.5 = 3.375]; last equals rawCost.
        List<Float> cumulative = SpellMakingRules.lineCosts(List.of(selfLine, targetLine), byIndex);
        assertEquals(2, cumulative.size());
        assertEquals(1f, cumulative.get(0), 0.0001f);
        assertEquals(3.375f, cumulative.get(1), 0.0001f);
        assertEquals(SpellMakingRules.rawCost(List.of(selfLine, targetLine), byIndex),
            cumulative.get(1), 0.0001f);
        // Contributions: [1, 3.375 - 1 = 2.375]; the target line carries its 1.5x on the running total.
        List<Float> contributions = SpellMakingRules.lineCostContributions(List.of(selfLine, targetLine), byIndex);
        assertEquals(2, contributions.size());
        assertEquals(1f, contributions.get(0), 0.0001f);
        assertEquals(2.375f, contributions.get(1), 0.0001f);
        // Target first: cumulative [1.25 * 1.5 = 1.875, 1.875 + 1 = 2.875], contributions [1.875, 1].
        List<Float> targetFirst = SpellMakingRules.lineCosts(List.of(targetLine, selfLine), byIndex);
        assertEquals(1.875f, targetFirst.get(0), 0.0001f);
        assertEquals(2.875f, targetFirst.get(1), 0.0001f);
        List<Float> targetFirstContributions =
            SpellMakingRules.lineCostContributions(List.of(targetLine, selfLine), byIndex);
        assertEquals(1.875f, targetFirstContributions.get(0), 0.0001f);
        assertEquals(1f, targetFirstContributions.get(1), 0.0001f);
        // Multiplier off: the same dear line at self range contributes its bare 1.25.
        assertEquals(1.25f, SpellMakingRules.lineCosts(List.of(dearSelfLine), byIndex).get(0), 0.0001f);
        assertEquals(1.25f, SpellMakingRules.lineCostContributions(List.of(dearSelfLine), byIndex).get(0), 0.0001f);
        // Single target line: multiplier on, contribution 1.25 * 1.5 = 1.875.
        assertEquals(1.875f, SpellMakingRules.lineCostContributions(List.of(targetLine), byIndex).get(0), 0.0001f);
        // Contributions sum back to the raw total in both orders.
        assertEquals(3.375f, SpellMakingRules.lineCostContributions(List.of(selfLine, targetLine), byIndex)
            .stream().reduce(0f, Float::sum), 0.0001f);
        assertEquals(2.875f, SpellMakingRules.lineCostContributions(List.of(targetLine, selfLine), byIndex)
            .stream().reduce(0f, Float::sum), 0.0001f);
        // Null and empty drafts split to empty lists, and the total stays 0.
        assertEquals(List.of(), SpellMakingRules.lineCosts(null, byIndex));
        assertEquals(List.of(), SpellMakingRules.lineCostContributions(List.of(), byIndex));
        assertEquals(0f, SpellMakingRules.rawCost(null, byIndex), 0.0001f);
    }

    @Test
    void gmstPriceFromLinesUsesOverride() {
        // Same draft as costAccumulatesTargetMultiplierInLineOrder: raw 3.375.
        EsmMagicEffect cheap = mgef(14, 3f, 0, "cheap");
        EsmMagicEffect dear = mgef(15, 10f, 0, "dear");
        EsmMagicEffect[] byIndex = byIndex(cheap, dear);
        List<EsmEffect> lines = List.of(line(14, 0, 0, 1, 1, 1), line(15, 2, 0, 1, 1, 1));
        assertEquals(23, SpellMakingRules.price(lines, byIndex));
        assertEquals(6, SpellMakingRules.price(new SpellMakingRules.Gmsts(2f, 10f), lines, byIndex));
        assertEquals(23, SpellMakingRules.price((SpellMakingRules.Gmsts) null, lines, byIndex));
    }
}
