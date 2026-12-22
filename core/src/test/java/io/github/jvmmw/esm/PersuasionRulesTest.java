package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persuasion rolls (mechanicsmanagerimp.cpp:57-86, :608-755 @ f4bec41).
 * Symmetric fixtures: persTerm = 50/5 = 10, luckTerm = 50/10 = 5,
 * repTerm = 0, levelTerm = 1*5 = 5, fatigue 1, so every rating pair
 * is equal and d = 1 at disposition 50, giving target1 = target2 = 50.
 */
class PersuasionRulesTest {
    private static PersuasionRules.Result roll(PersuasionRules.Type type, int disposition, int die) {
        return PersuasionRules.getPersuasionDispositionChange(
            type,
            50, 50, 0, 1f, 1, 50, 50, 50, 50,
            50, 50, 0, 1f, 1, 50, 50,
            disposition, die);
    }

    @Test
    void ratingsSymmetric() {
        // rating1 = (0+5+10+50)*1 = 65; npc rating2 = (5+0+5+10+50)*1 = 70;
        // player rating2 = 65 + 5 = 70; rating3 = (50+5+10)*1 = 65 (player
        // omits repTerm, npc adds 0 either way here).
        PersuasionRules.Ratings npc = PersuasionRules.getPersuasionRatings(50, 50, 0, 1f, 1, 50, 50, false);
        PersuasionRules.Ratings player = PersuasionRules.getPersuasionRatings(50, 50, 0, 1f, 1, 50, 50, true);
        assertEquals(65f, npc.rating1(), 0.001f);
        assertEquals(70f, npc.rating2(), 0.001f);
        assertEquals(65f, npc.rating3(), 0.001f);
        assertEquals(npc, player);
    }

    @Test
    void ratingsAsymmetricFatigueAndPlayerLevelTerm() {
        // persTerm 10, luckTerm 5, repTerm 10*1 = 10, levelTerm 2*5 = 10, fatigue 0.5.
        // rating1 = (10+5+10+40)*0.5 = 32.5.
        // npc rating2 = (10+10+5+10+40)*0.5 = 37.5; player rating2 = 32.5+10 = 42.5.
        // npc rating3 = (30+10+5+10)*0.5 = 27.5; player rating3 = (30+5+10)*0.5 = 22.5.
        PersuasionRules.Ratings npc = PersuasionRules.getPersuasionRatings(50, 50, 10, 0.5f, 2, 40, 30, false);
        PersuasionRules.Ratings player = PersuasionRules.getPersuasionRatings(50, 50, 10, 0.5f, 2, 40, 30, true);
        assertEquals(37.5f, npc.rating2(), 0.001f);
        assertEquals(27.5f, npc.rating3(), 0.001f);
        assertEquals(42.5f, player.rating2(), 0.001f);
        assertEquals(22.5f, player.rating3(), 0.001f);
    }

    @Test
    void admireSuccessFloorsAtMinimumChange() {
        // target1 = 50, roll 20: c = floor(0.3*(50-20)) = floor(9) = 9;
        // x = max(10, 9) = 10; temp = 10*1 = 10; perm = 10/1 = 10.
        PersuasionRules.Result result = roll(PersuasionRules.Type.ADMIRE, 50, 20);
        assertTrue(result.success());
        assertEquals(10, result.tempChange());
        assertEquals(10, result.permChange());
        assertEquals(50, result.fleeSetting());
        assertEquals(50, result.fightSetting());
    }

    @Test
    void admireFailure() {
        // roll 61 > 50: c = floor(0.3*(50-61)) = floor(-3.3) = -4; x = -4.
        PersuasionRules.Result result = roll(PersuasionRules.Type.ADMIRE, 50, 61);
        assertFalse(result.success());
        assertEquals(-4, result.tempChange());
        assertEquals(-4, result.permChange());
    }

    @Test
    void admireClampAtFullDispositionZeroesChanges() {
        // disposition 100: d = 1 - 0.02*50 = 0, target1 = 0 -> max(5, 0) = 5.
        // roll 0 succeeds; c = floor(0.3*5) = 1; x = max(10, 1) = 10;
        // temp clamped to 100-100 = 0; perm = 0/1 = 0.
        PersuasionRules.Result result = roll(PersuasionRules.Type.ADMIRE, 100, 0);
        assertTrue(result.success());
        assertEquals(0, result.tempChange());
        assertEquals(0, result.permChange());
    }

    @Test
    void intimidateMarginalWinDeviation() {
        // target2 = 50, roll 20: r = floor(50-20) = 30;
        // s = floor(30*0.3*1) = 9; flee = 50+max(10,9) = 60;
        // fight = 50+min(-10,-9) = 40; c = -|floor(30*0.3)| = -9;
        // |c| < 10 so x = 10 (OpenMW deviation, :691-692);
        // temp = 10; perm = -int(10/1) = -10.
        PersuasionRules.Result result = roll(PersuasionRules.Type.INTIMIDATE, 50, 20);
        assertTrue(result.success());
        assertEquals(10, result.tempChange());
        assertEquals(-10, result.permChange());
        assertEquals(60, result.fleeSetting());
        assertEquals(40, result.fightSetting());
    }

    @Test
    void intimidateStrongWin() {
        // roll 0: r = 50; s = floor(50*0.3) = 15; flee = 65, fight = 35;
        // c = -15; x = -floor(-15*1) = 15; temp = 15; perm = -15.
        PersuasionRules.Result result = roll(PersuasionRules.Type.INTIMIDATE, 50, 0);
        assertTrue(result.success());
        assertEquals(15, result.tempChange());
        assertEquals(-15, result.permChange());
        assertEquals(65, result.fleeSetting());
        assertEquals(35, result.fightSetting());
    }

    @Test
    void intimidateFailure() {
        // roll 61: r = floor(50-61) = -11, no AI change;
        // c = -|floor(-11*0.3)| = -|-4| = -4; x = floor(-4*1) = -4, y = -4;
        // temp = -4; perm = int(y) = -4.
        PersuasionRules.Result result = roll(PersuasionRules.Type.INTIMIDATE, 50, 61);
        assertFalse(result.success());
        assertEquals(-4, result.tempChange());
        assertEquals(-4, result.permChange());
        assertEquals(50, result.fleeSetting());
        assertEquals(50, result.fightSetting());
    }

    @Test
    void tauntSuccess() {
        // target1 = 50, roll 20: c = |floor(50-20)| = 30;
        // s = 30*0.3*1 = 9; flee = 50+min(-10,-9) = 40;
        // fight = 50+max(10,9) = 60; x = floor(-30*0.3) = -9 -> -10 (min);
        // temp = -10; perm = -10.
        PersuasionRules.Result result = roll(PersuasionRules.Type.TAUNT, 50, 20);
        assertTrue(result.success());
        assertEquals(-10, result.tempChange());
        assertEquals(-10, result.permChange());
        assertEquals(40, result.fleeSetting());
        assertEquals(60, result.fightSetting());
    }

    @Test
    void tauntFailure() {
        // roll 61: c = |floor(50-61)| = 11; x = floor(-11*0.3) = -4.
        PersuasionRules.Result result = roll(PersuasionRules.Type.TAUNT, 50, 61);
        assertFalse(result.success());
        assertEquals(-4, result.tempChange());
        assertEquals(-4, result.permChange());
    }

    @Test
    void bribesUseBribeMods() {
        // Bribe10: target3 = 50 + 35 = 85; roll 20:
        // c = floor((85-20)*0.3) = floor(19.5) = 19; x = max(10,19) = 19.
        PersuasionRules.Result bribe10 = roll(PersuasionRules.Type.BRIBE_10, 50, 20);
        assertTrue(bribe10.success());
        assertEquals(19, bribe10.tempChange());
        assertEquals(19, bribe10.permChange());
        // Bribe100: target3 = 50 + 75 = 125; roll 80:
        // c = floor(45*0.3) = floor(13.5) = 13.
        PersuasionRules.Result bribe100 = roll(PersuasionRules.Type.BRIBE_100, 50, 80);
        assertTrue(bribe100.success());
        assertEquals(13, bribe100.tempChange());
        assertEquals(13, bribe100.permChange());
        // Bribe1000: target3 = 50 + 150 = 200; roll 50:
        // c = floor(150*0.3) = 45; temp 45 fits (50+45 <= 100).
        PersuasionRules.Result bribe1000 = roll(PersuasionRules.Type.BRIBE_1000, 50, 50);
        assertTrue(bribe1000.success());
        assertEquals(45, bribe1000.tempChange());
        assertEquals(45, bribe1000.permChange());
    }

    @Test
    void bribeFailure() {
        // Bribe10 target 85, roll 90: c = floor(-5*0.3) = floor(-1.5) = -2.
        PersuasionRules.Result result = roll(PersuasionRules.Type.BRIBE_10, 50, 90);
        assertFalse(result.success());
        assertEquals(-2, result.tempChange());
        assertEquals(-2, result.permChange());
    }

    // Live GMST reads (mechanicsmanagerimp.cpp:63-69, :641-644 @
    // f4bec41): the same rolls with modded setting values.
    private static PersuasionRules.Gmsts gmsts(float personalityMod, float perMinChance,
                                               float perDieRollMult, float perTempMult) {
        PersuasionRules.Gmsts v = PersuasionRules.Gmsts.VANILLA;
        return new PersuasionRules.Gmsts(personalityMod, v.luckMod(), v.reputationMod(), v.levelMod(),
            v.bribe10Mod(), v.bribe100Mod(), v.bribe1000Mod(), perMinChance, v.perMinChange(),
            perDieRollMult, perTempMult);
    }

    private static PersuasionRules.Result rollGmsts(PersuasionRules.Gmsts gmsts, PersuasionRules.Type type,
                                                    float npcPersonality, float npcSpeechcraft,
                                                    float playerPersonality, float playerSpeechcraft, int die) {
        return PersuasionRules.getPersuasionDispositionChange(gmsts, type,
            npcPersonality, 50, 0, 1f, 1, npcSpeechcraft, 50, 50, 50,
            playerPersonality, 50, 0, 1f, 1, playerSpeechcraft, 50,
            50, die);
    }

    @Test
    void personalityModGmStShiftsAdmireTarget() {
        // rating1 diff = persTerm diff; rest symmetric, d = 1.
        // Vanilla /5: 40/5 - 20/5 = 4 -> target 54; roll 57 fails:
        // c = floor(0.3*(54-57)) = floor(-0.9) = -1.
        PersuasionRules.Result vanilla = rollGmsts(PersuasionRules.Gmsts.VANILLA,
            PersuasionRules.Type.ADMIRE, 20, 50, 40, 50, 57);
        assertFalse(vanilla.success());
        assertEquals(-1, vanilla.tempChange());
        // Mod 2: 40/2 - 20/2 = 10 -> target 60; roll 57 succeeds:
        // c = floor(0.9) = 0 -> x = max(10, 0) = 10.
        PersuasionRules.Result modded = rollGmsts(gmsts(2f, 5f, 0.3f, 1f),
            PersuasionRules.Type.ADMIRE, 20, 50, 40, 50, 57);
        assertTrue(modded.success());
        assertEquals(10, modded.tempChange());
        assertEquals(10, modded.permChange());
    }

    @Test
    void dieRollMultAndTempMultGmstsScaleChanges() {
        // Symmetric target 50, roll 0. Vanilla: c = floor(0.3*50) = 15.
        PersuasionRules.Result vanilla = roll(PersuasionRules.Type.ADMIRE, 50, 0);
        assertEquals(15, vanilla.tempChange());
        assertEquals(15, vanilla.permChange());
        // Mult 1, tempMult 2: c = 50, x = 50; temp = 100 clamped to
        // 100-50 = 50; perm = 50/2 = 25.
        PersuasionRules.Result modded = rollGmsts(gmsts(5f, 5f, 1f, 2f),
            PersuasionRules.Type.ADMIRE, 50, 50, 50, 50, 0);
        assertTrue(modded.success());
        assertEquals(50, modded.tempChange());
        assertEquals(25, modded.permChange());
    }

    @Test
    void minChanceGmStFloorsTheTarget() {
        // rating1: npc (0+5+10+90) = 105, player (0+5+10+10) = 35;
        // target = 35-105+50 = -20 -> floored at iPerMinChance.
        // Vanilla floor 5: roll 3 succeeds; c = floor(0.3*2) = 0 ->
        // x = max(10, 0) = 10.
        PersuasionRules.Result vanilla = rollGmsts(PersuasionRules.Gmsts.VANILLA,
            PersuasionRules.Type.ADMIRE, 50, 90, 50, 10, 3);
        assertTrue(vanilla.success());
        assertEquals(10, vanilla.tempChange());
        // Floor 0: target = max(0, -20) = 0, roll 3 fails;
        // c = floor(0.3*(0-3)) = floor(-0.9) = -1.
        PersuasionRules.Result modded = rollGmsts(gmsts(5f, 0f, 0.3f, 1f),
            PersuasionRules.Type.ADMIRE, 50, 90, 50, 10, 3);
        assertFalse(modded.success());
        assertEquals(-1, modded.tempChange());
        assertEquals(-1, modded.permChange());
    }
}
