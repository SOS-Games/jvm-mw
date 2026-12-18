package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Soul-gem prefix rule, Azura identity, and filled-gem checks. */
class SoulGemUseTest {
    @Test
    void soulGemPrefixRuleIsCaseInsensitive() {
        // misc.cpp:260-263 @ f4bec41: RefId startsWith("misc_soulgem");
        // RefId matching ignores case, ESM ids keep their case.
        assertTrue(SoulGemUse.isSoulGemId("misc_soulgem_petty_01"));
        assertTrue(SoulGemUse.isSoulGemId("Misc_SoulGem_Azura"));
        assertTrue(SoulGemUse.isSoulGemId("misc_soulgem")); // exact prefix
        assertFalse(SoulGemUse.isSoulGemId("misc_soulge")); // one char short
        assertFalse(SoulGemUse.isSoulGemId("soulgem"));
        assertFalse(SoulGemUse.isSoulGemId("gold_001"));
        assertFalse(SoulGemUse.isSoulGemId(""));
        assertFalse(SoulGemUse.isSoulGemId(null));
    }

    @Test
    void azuraStarIdentity() {
        // recharge.cpp:101-104 and enchanting.cpp:77-79 @ f4bec41:
        // stringRefId("Misc_SoulGem_Azura") compared to the base id.
        assertEquals("misc_soulgem_azura", SoulGemUse.AZURA_STAR_ID);
        assertTrue(SoulGemUse.isAzuraStarId("misc_soulgem_azura"));
        assertTrue(SoulGemUse.isAzuraStarId("Misc_SoulGem_Azura"));
        assertFalse(SoulGemUse.isAzuraStarId("misc_soulgem_grand_01"));
        assertFalse(SoulGemUse.isAzuraStarId(null));

        ItemInstance azura = new ItemInstance("misc_soulgem_azura", null);
        assertTrue(SoulGemUse.isAzuraStar(azura));
        ItemInstance grand = new ItemInstance("misc_soulgem_grand_01", null);
        assertFalse(SoulGemUse.isAzuraStar(grand));
        assertFalse(SoulGemUse.isAzuraStar(null));
    }

    @Test
    void filledGemNeedsSoulAndCreature() {
        // actionsoulgem.cpp:35-46 @ f4bec41: empty soul refuses before
        // the creature search; both must pass to show the dialog.
        ItemInstance gem = new ItemInstance("misc_soulgem_petty_01", null);
        assertFalse(SoulGemUse.soulPresent(gem)); // soul defaults ""
        assertFalse(SoulGemUse.filledGem(gem, true));
        gem.soul = "scamp";
        assertTrue(SoulGemUse.soulPresent(gem));
        assertFalse(SoulGemUse.filledGem(gem, false)); // creature missing
        assertTrue(SoulGemUse.filledGem(gem, true));
        assertFalse(SoulGemUse.soulPresent(null));
        assertFalse(SoulGemUse.filledGem(null, true));
    }

    @Test
    void gemChargeIsCreatureSoulValue() {
        // enchanting.cpp:307-319 / recharge.cpp:66-69 @ f4bec41: the
        // caller-supplied creature soul (NPDT mSoul) is the charge;
        // a grand-soul creature worth 500 carries 500.
        assertEquals(500, SoulGemUse.gemCharge(500));
        assertEquals(0, SoulGemUse.gemCharge(0));
    }
}
