package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Werewolf state and stats swap on the player pools.
 *
 * <p>Upstream anchors @ f4bec41: mwmechanics/npcstats.cpp:378-403
 * (isWerewolf flag; setWerewolf no-ops on the same value and resets
 * the kill count only when turning werewolf; addWerewolfKill bumps
 * it), mwworld/player.cpp:67-99 (saveStats snapshots modified
 * values; restoreStats clears damage then replays the snapshot as
 * modifier over base; health divides by fWereWolfHealth),
 * player.cpp:101-127 (setWerewolfStats: health times
 * fWereWolfHealth, each attribute and skill re-based with damage
 * and modifier cleared, then modifier set to the werewolf value
 * minus base; Acrobatics skipped), mechanicsmanagerimp.cpp:2036-2044
 * (applyWerewolfAcrobatics does the same for Acrobatics alone),
 * mwworld/store.cpp:41-47 (absent GMST reads 0), store.cpp:876-933
 * and :957-1000 (the fWerewolf* GMST name tables, including the
 * "Intellegence" and "Merchantile" spellings).
 */
class WerewolfStatsTest {

    // Stored-order Acrobatics slot (loadskil.cpp sSkills order):
    // Block 0, Armorer 1, MediumArmor 2, HeavyArmor 3, BluntWeapon 4,
    // LongBlade 5, Axe 6, Spear 7, Athletics 8, Enchant 9,
    // Destruction 10, Alteration 11, Illusion 12, Conjuration 13,
    // Mysticism 14, Restoration 15, Alchemy 16, Unarmored 17,
    // Security 18, Sneak 19, Acrobatics 20.
    private static final int ACROBATICS = 20;
    private static final int HAND_TO_HAND = 26;

    @Test
    void flagAndKillSemantics() {
        // npcstats.cpp:378-403 @ f4bec41.
        ActorStats stats = ActorStats.empty(true);
        assertFalse(stats.isWerewolf());
        assertEquals(0, stats.getWerewolfKills());

        stats.setWerewolf(true);
        assertTrue(stats.isWerewolf());
        stats.addWerewolfKill();
        stats.addWerewolfKill();
        assertEquals(2, stats.getWerewolfKills());

        // Same value again: no-op, kills survive (:385-386).
        stats.setWerewolf(true);
        assertEquals(2, stats.getWerewolfKills());

        // Turning back keeps the count; only turning werewolf resets (:388-391).
        stats.setWerewolf(false);
        assertFalse(stats.isWerewolf());
        assertEquals(2, stats.getWerewolfKills());
        stats.setWerewolf(true);
        assertEquals(0, stats.getWerewolfKills());
    }

    @Test
    void playerStatsDelegateToPool() {
        PlayerStats stats = PlayerStats.person();
        assertFalse(stats.isWerewolf());
        stats.setWerewolf(true);
        assertTrue(stats.isWerewolf());
        stats.addWerewolfKill();
        assertEquals(1, stats.getWerewolfKills());
    }

    @Test
    void setWerewolfStatsAppliesValuesSkipsAcrobatics() {
        // player.cpp:101-127 @ f4bec41, hand values:
        // health 100 * 2.0 = 200 (setHealth on the multiplied base);
        // Strength base 40, werewolf 120 -> modifier 80, reads 120;
        // Intelligence base 40, werewolf 10 -> modifier -30 becomes
        // damage 30 (stat.cpp:149-158), reads 10;
        // HandToHand base 5, werewolf 80 -> reads 80;
        // Acrobatics untouched at 5.
        PlayerStats stats = PlayerStats.person();
        ActorVitals vitals = ActorVitals.person();
        float[] attributeValues = {120f, 10f, 40f, 40f, 60f, 40f, 40f, 40f};
        float[] skillValues = new float[27];
        java.util.Arrays.fill(skillValues, 50f);
        skillValues[HAND_TO_HAND] = 80f;
        skillValues[ACROBATICS] = 99f;

        stats.setWerewolfStats(vitals, attributeValues, skillValues, 2.0f);

        assertEquals(200f, vitals.health, 0.001f);
        assertEquals(120, stats.attribute(0));
        assertEquals(10, stats.attribute(1));
        assertEquals(30f, stats.stats().attributes[1].getDamage(), 0.001f);
        assertEquals(80, stats.skill(HAND_TO_HAND));
        assertEquals(5, stats.skill(ACROBATICS));
    }

    @Test
    void saveAndRestoreRoundTripThroughWerewolfStats() {
        // player.cpp:67-99 @ f4bec41, hand values:
        // Strength base 40, damage 5, modifier 3 -> modified 38 saved.
        // Werewolf Strength 120. Restore: damage cleared, modifier
        // 38 - 40 = -2 becomes damage 2, modified back to 38.
        // Health: 100 * 2 = 200 on the way in, 100 / 2 = 50 out.
        PlayerStats stats = PlayerStats.person();
        ActorVitals vitals = ActorVitals.person();
        stats.stats().attributes[0].setBase(40f);
        stats.stats().attributes[0].damage(5f);
        stats.stats().attributes[0].setModifier(3f);
        stats.stats().skills[HAND_TO_HAND].setBase(5f);
        stats.stats().skills[HAND_TO_HAND].setModifier(7f);
        assertEquals(38, stats.attribute(0));
        assertEquals(12, stats.skill(HAND_TO_HAND));

        stats.saveStats();
        float[] attributeValues = {120f, 40f, 40f, 40f, 40f, 40f, 40f, 40f};
        float[] skillValues = new float[27];
        java.util.Arrays.fill(skillValues, 50f);
        stats.setWerewolfStats(vitals, attributeValues, skillValues, 2.0f);
        assertEquals(120, stats.attribute(0));

        stats.restoreStats(vitals, 2.0f);
        assertEquals(50f, vitals.health, 0.001f);
        assertEquals(38, stats.attribute(0));
        assertEquals(12, stats.skill(HAND_TO_HAND));
    }

    @Test
    void applyWerewolfAcrobaticsSetsAcrobaticsAlone() {
        // mechanicsmanagerimp.cpp:2036-2044 @ f4bec41: base re-set
        // (damages and modifier cleared), modifier = value - base.
        // Acrobatics base 5, werewolf value 99 -> reads 99.
        PlayerStats stats = PlayerStats.person();
        stats.stats().skills[ACROBATICS].setBase(5f);
        stats.applyWerewolfAcrobatics(99f);
        assertEquals(99, stats.skill(ACROBATICS));
    }

    @Test
    void gmstNameTablesMatchStoreSpellings() {
        // store.cpp:957-1000 (attributes) and :876-933 (skills) @ f4bec41.
        assertEquals(8, WerewolfGmsts.ATTRIBUTE_GMST.length);
        assertEquals(27, WerewolfGmsts.SKILL_GMST.length);
        assertEquals("fWerewolfStrength", WerewolfGmsts.ATTRIBUTE_GMST[0]);
        // Bethesda's spelling, kept literal (store.cpp:969).
        assertEquals("fWerewolfIntellegence", WerewolfGmsts.ATTRIBUTE_GMST[1]);
        assertEquals("fWerewolfLuck", WerewolfGmsts.ATTRIBUTE_GMST[7]);
        assertEquals("fWerewolfBlock", WerewolfGmsts.SKILL_GMST[0]);
        assertEquals("fWerewolfAcrobatics", WerewolfGmsts.SKILL_GMST[ACROBATICS]);
        // The mercantile entry keeps its own misspelling (store.cpp:904).
        assertEquals("fWerewolfMerchantile", WerewolfGmsts.SKILL_GMST[24]);
        assertEquals("fWerewolfHandtohand", WerewolfGmsts.SKILL_GMST[HAND_TO_HAND]);
    }

    @Test
    void gmstResolveAbsentReadsZero() {
        // store.cpp:41-47 @ f4bec41: search miss or wrong type -> 0.
        Map<String, Object> gmsts = new HashMap<>();
        gmsts.put("fwerewolfstrength", 120f);
        gmsts.put("fWerewolfLuck", "not a number");
        assertEquals(120f, WerewolfGmsts.attributeValues(gmsts::get)[0], 0.001f);
        assertEquals(0f, WerewolfGmsts.attributeValues(gmsts::get)[1], 0.001f);
        assertEquals(0f, WerewolfGmsts.attributeValues(gmsts::get)[7], 0.001f);
        assertEquals(0f, WerewolfGmsts.skillValues(gmsts::get)[0], 0.001f);
    }
}
