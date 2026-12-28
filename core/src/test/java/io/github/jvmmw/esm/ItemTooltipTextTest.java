package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.ItemTooltipText.BuildInputs;
import io.github.jvmmw.esm.ItemTooltipText.CellRefInfo;
import io.github.jvmmw.esm.ItemTooltipText.Position;
import io.github.jvmmw.esm.ItemTooltipText.StolenEntry;
import io.github.jvmmw.esm.ItemTooltipText.ToolTipInfo;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tooltip float trim, zero suppression, soul/cellref strings, duration, position. */
class ItemTooltipTextTest {
    private static EsmObject obj(String rec, String name) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        obj.id = name.toLowerCase();
        obj.name = name;
        return obj;
    }

    private static BuildInputs inputs(String icon, String soulId, String soulName,
                                      boolean gold, boolean key) {
        return new BuildInputs(icon, soulId, soulName, -1f, false, null, "",
            gold, key, false, 0, 0, "", null, -1f, -1);
    }

    @Test
    void floatTrimToString() {
        // format %.2f then trim zeros and dot (tooltips.cpp:644-653):
        // 1.00 -> "1", 2.50 -> "2.5", 10.00 -> "10", 0.25 stays "0.25".
        assertEquals("1", ItemTooltipText.toString(1.0f));
        assertEquals("2.5", ItemTooltipText.toString(2.5f));
        assertEquals("10", ItemTooltipText.toString(10.0f));
        assertEquals("0.25", ItemTooltipText.toString(0.25f));
        assertEquals("0", ItemTooltipText.toString(0.0f));
        assertEquals("3.14", ItemTooltipText.toString(3.14159f));
        assertEquals("42", ItemTooltipText.toString(42));
        assertEquals("-7", ItemTooltipText.toString(-7));
    }

    @Test
    void zeroSuppressionForWeightPercentValueMisc() {
        // Each builder returns "" at zero/empty (tooltips.cpp:660-686).
        assertEquals("", ItemTooltipText.getWeightString(0f, "#{sWeight}"));
        assertEquals("\n#{sWeight}: 2.5", ItemTooltipText.getWeightString(2.5f, "#{sWeight}"));
        assertEquals("", ItemTooltipText.getPercentString(0f, "Speed"));
        // 0.5 * 100 = 50.0 -> "50" + "%" (tooltips.cpp:671).
        assertEquals("\nSpeed: 50%", ItemTooltipText.getPercentString(0.5f, "Speed"));
        assertEquals("", ItemTooltipText.getValueString(0, "#{sValue}"));
        assertEquals("\n#{sValue}: 150", ItemTooltipText.getValueString(150, "#{sValue}"));
        assertEquals("", ItemTooltipText.getMiscString("", "Owner"));
        assertEquals("\nOwner: Marta", ItemTooltipText.getMiscString("Marta", "Owner"));
    }

    @Test
    void countStringSuppressesOnlyOne() {
        // getCountString (tooltips.cpp:688-693): 1 -> "", else " (N)".
        assertEquals("", ItemTooltipText.getCountString(1));
        assertEquals(" (5)", ItemTooltipText.getCountString(5));
        assertEquals(" (0)", ItemTooltipText.getCountString(0));
    }

    @Test
    void soulStringForms() {
        // (tooltips.cpp:695-707): no soul "", creature missing "",
        // nameless creature prints its id, named prints the name.
        assertEquals("", ItemTooltipText.getSoulString("", "Golden Saint"));
        assertEquals("", ItemTooltipText.getSoulString("gem", null));
        assertEquals(" (scamp)", ItemTooltipText.getSoulString("scamp", ""));
        assertEquals(" (Golden Saint)", ItemTooltipText.getSoulString("gem", "Golden Saint"));
    }

    @Test
    void cellRefStringAssembly() {
        // Order: Owner, Owner Faction + Rank, Stolen lines, Global
        // (tooltips.cpp:709-746).
        CellRefInfo full = new CellRefInfo("Marta", "fighters guild", "Fighters Guild",
            3, "Associate", List.of(new StolenEntry("orcan_01", 2)), "some_global");
        assertEquals("\nOwner: Marta"
            + "\nOwner Faction: Fighters Guild"
            + "\nRank: Associate"
            + "\nStolen 2 from orcan_01"
            + "\nGlobal: some_global", ItemTooltipText.getCellRefString(full));

        // Nameless faction falls back to its id; nameless rank 0 prints
        // nothing (getValueString suppresses 0); legacy stolen entry has
        // no count (tooltips.cpp:720-742).
        CellRefInfo legacy = new CellRefInfo("", "fighters guild", "", 0, "",
            List.of(new StolenEntry("orcan_01", Integer.MAX_VALUE)), "");
        assertEquals("\nOwner Faction: fighters guild\nStolen from orcan_01",
            ItemTooltipText.getCellRefString(legacy));

        // Numeric rank above zero prints through getValueString.
        CellRefInfo ranked = new CellRefInfo("", "f", "", 4, "", List.of(), "");
        assertEquals("\nOwner Faction: f\nRank: 4", ItemTooltipText.getCellRefString(ranked));
        assertEquals("", ItemTooltipText.getCellRefString(null));
    }

    @Test
    void durationLadderTwoLargestUnits() {
        // Ladder constants 60 / 3600 / 86400 / 2592000 (30d) / 31536000 (365d)
        // (tooltips.cpp:761-803). Sub-second always reads 0 seconds.
        assertEquals("T: 0 seconds", ItemTooltipText.getDurationString(0.5f, "T"));
        assertEquals("T: 45 seconds", ItemTooltipText.getDurationString(45f, "T"));
        // 3661 = 1h + 61s: hours 1 (unit 1), minutes 1, seconds 1.
        assertEquals("T: 1 hour 1 minute 1 second",
            ItemTooltipText.getDurationString(3661f, "T"));
        // 90061 = 1d + 3600s + 61s: days 1, hours 1 -> units 2 stops the ladder.
        assertEquals("T: 1 day 1 hour", ItemTooltipText.getDurationString(90061f, "T"));
        // 2592000 = exactly 1 month (30 days): months 1, all remainders 0.
        assertEquals("T: 1 month", ItemTooltipText.getDurationString(2592000f, "T"));
        // 31536000 + 2592000: 1 year + 1 month -> units 2.
        assertEquals("T: 1 year 1 month", ItemTooltipText.getDurationString(34128000f, "T"));
    }

    @Test
    void positionOffsetClampAndFlip() {
        // position (tooltips.cpp:321-336): top = y + 32; left shift
        // (400/800 * 50) = 25; 75+50 <= 800 and 132+40 <= 600: no clamp.
        assertEquals(new Position(75, 132),
            ItemTooltipText.position(100, 100, 50, 40, 800, 600, 400, 100));
        // Right edge: left 765, 765+50 > 800 -> left = 800-50 = 750.
        assertEquals(new Position(750, 132),
            ItemTooltipText.position(790, 100, 50, 40, 800, 600, 400, 100));
        // Bottom flip: top 580+32 = 612, 612+40 > 600 -> top = 580-40-8 = 532.
        assertEquals(new Position(75, 532),
            ItemTooltipText.position(100, 580, 50, 40, 800, 600, 400, 580));
        // Mouse at x=0 shifts nothing.
        assertEquals(new Position(100, 132),
            ItemTooltipText.position(100, 100, 50, 40, 800, 600, 0, 100));
    }

    @Test
    void toolTipInfoDefaults() {
        // Ctor (tooltips.hpp:21-28): imageSize 32, charge -1, wordWrap on.
        ToolTipInfo info = new ToolTipInfo();
        assertEquals(32, info.imageSize);
        assertEquals(-1, info.remainingEnchantCharge);
        assertTrue(info.wordWrap);
        assertFalse(info.isPotion);
        assertFalse(info.isIngredient);
        assertEquals("", info.caption);
        assertTrue(info.effects.isEmpty());
        assertTrue(info.notes.isEmpty());
    }

    @Test
    void enchantCastLines() {
        // (tooltips.cpp:429-437).
        assertEquals("\n#{sItemCastOnce}", ItemTooltipText.enchantCastLine(EsmEnchantment.CAST_ONCE));
        assertEquals("\n#{sItemCastWhenStrikes}",
            ItemTooltipText.enchantCastLine(EsmEnchantment.WHEN_STRIKES));
        assertEquals("\n#{sItemCastWhenUsed}", ItemTooltipText.enchantCastLine(EsmEnchantment.WHEN_USED));
        assertEquals("\n#{sItemCastConstant}",
            ItemTooltipText.enchantCastLine(EsmEnchantment.CONSTANT_EFFECT));
        assertEquals("", ItemTooltipText.enchantCastLine(99));
    }

    @Test
    void buildTextMiscCaptionSoulAndValueGates() {
        // misc.cpp:151-160: caption name + count + soul; value line
        // suppressed for gold and keys; weight via getWeightString.
        EsmObject gem = obj("MISC", "Soul Gem");
        gem.weight = 0f;
        gem.value = 5000;
        ToolTipInfo info = ItemTooltipText.buildText(gem, 1,
            inputs("icons\\gem.dds", "golden saint", "", false, false));
        assertEquals("Soul Gem (golden saint)", info.caption); // nameless soul prints id
        assertEquals("\n#{sValue}: 5000", info.text); // weight 0 suppressed
        assertEquals("icons\\gem.dds", info.icon);

        ToolTipInfo gold = ItemTooltipText.buildText(gem, 5, inputs("", "", null, true, false));
        assertEquals("Soul Gem (5)", gold.caption);
        assertEquals("", gold.text); // gold: value line suppressed, weight 0

        ToolTipInfo key = ItemTooltipText.buildText(gem, 1, inputs("", "", null, false, true));
        assertEquals("", key.text); // key: value line suppressed
    }

    @Test
    void buildTextPotionEffectsAndWeightQuirk() {
        // potion.cpp:100-110: weight prints directly (even 0), effects
        // copied, isPotion set.
        EsmObject potion = obj("ALCH", "Potion");
        potion.weight = 0f;
        potion.value = 25;
        potion.effects.add(new EsmEffect(0, -1, -1, 0, 0, 10, 5, 5));
        ToolTipInfo info = ItemTooltipText.buildText(potion, 3, BuildInputs.EMPTY);
        assertEquals("Potion (3)", info.caption);
        assertEquals("\n#{sWeight}: 0\n#{sValue}: 25", info.text);
        assertTrue(info.isPotion);
        assertEquals(1, info.effects.size());
    }

    @Test
    void buildTextEnchantAndFullHelpExtra() {
        // Enchant id + truncated remaining charge (armor.cpp:284-286);
        // full-help extra = cellRef + script (misc.cpp:162-166).
        EsmObject helm = obj("ARMO", "Helm");
        helm.armorHealth = 200;
        helm.enchantId = "ench_helm";
        BuildInputs in = new BuildInputs("", "", null, 42.9f, true,
            new CellRefInfo("Marta", "", "", -1, "", List.of(), ""), "helm_script",
            false, false, true, 150, 12, "#{sHeavy}", List.of(), 100f, EsmEnchantment.WHEN_STRIKES);
        ToolTipInfo info = ItemTooltipText.buildText(helm, 1, in);
        assertEquals("ench_helm", info.enchant);
        assertEquals(42, info.remainingEnchantCharge); // (int) 42.9 truncates
        assertEquals(100, info.maxEnchantCharge);
        assertEquals(EsmEnchantment.WHEN_STRIKES, info.enchantType);
        assertEquals("\n#{sArmorRating}: 12"
            + "\n#{sCondition}: 150/200"
            + "\n#{sWeight}: 0 (#{sHeavy})", info.text);
        assertEquals("\nOwner: Marta\nScript: helm_script", info.extra);
    }

    @Test
    void fullHelpToggle() {
        // mFullHelp starts false (tooltips.cpp:44); toggle flips and returns.
        ItemTooltipText tips = new ItemTooltipText();
        assertFalse(tips.getFullHelp());
        assertTrue(tips.toggleFullHelp());
        assertTrue(tips.getFullHelp());
        assertFalse(tips.toggleFullHelp());
    }
}
