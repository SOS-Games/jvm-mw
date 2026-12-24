package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.UiStack;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.LevelUpRules;
import io.github.jvmmw.esm.SkillRules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Level-up finish flow (slice levelup-wiring): the OK handler applies
 * the spent attribute bases first and only then levels the player, so
 * the health gain reads the post-increase Endurance base
 * (levelupdialog.cpp:241-265 @ f4bec41; npcstats.cpp:222-244 @ f4bec41).
 * The screen itself never pops; the listener removes the mode
 * (levelupdialog.cpp:263 @ f4bec41 removeGuiMode(GM_Levelup)).
 */
class LevelUpFlowTest {

    // Stored ESM order: Strength 0, Agility 3, Endurance 5.
    private static final int STRENGTH = 0;
    private static final int AGILITY = 3;
    private static final int ENDURANCE = PlayerStats.ATTRIBUTE_ENDURANCE;

    private static int[] flatBases() {
        int[] bases = new int[8];
        Arrays.fill(bases, 40);
        return bases;
    }

    private static int[] multipliers() {
        int[] multipliers = new int[8];
        multipliers[STRENGTH] = 3;
        multipliers[AGILITY] = 2;
        multipliers[ENDURANCE] = 5;
        return multipliers;
    }

    // levelupdialog.cpp:250-261 @ f4bec41: bases are raised (cap 100)
    // before pcStats.levelUp(); npcstats.cpp:231-240 @ f4bec41 reads
    // the Endurance base inside levelUp(), so spending Endurance
    // first pays health on the increased value (40+5 -> +4.5, not +4.0).
    @Test
    void applyBasesThenLevelUpUsesPostIncreaseEndurance() {
        int[] applied = LevelUpRules.appliedBases(flatBases(), multipliers(),
            List.of(ENDURANCE, STRENGTH, AGILITY));
        assertNotNull(applied);
        assertEquals(45, applied[ENDURANCE]);
        assertEquals(43, applied[STRENGTH]);
        assertEquals(42, applied[AGILITY]);

        PlayerStats stats = PlayerStats.person();
        assertEquals(40, stats.attribute(ENDURANCE));
        stats.restoreSkillIncreases(List.of(0, 0, 0, 0, 0, 5, 0, 0), null);
        stats.setLevelProgress(SkillRules.LEVEL_UP_TOTAL);
        ActorVitals vitals = ActorVitals.person();

        stats.applyBases(applied, null);
        assertEquals(45, stats.attribute(ENDURANCE));
        stats.levelUp(vitals);

        assertEquals(2, stats.level());
        // npcstats.cpp:226-229 @ f4bec41: progress pays iLevelUpTotal, counters clear.
        assertEquals(0, stats.levelProgress());
        assertEquals(0, stats.skillIncreasesForAttribute(ENDURANCE));
        // npcstats.cpp:237-240 @ f4bec41: gain is 10% of the current (raised) Endurance base.
        assertEquals(100f + 45 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.baseHealth, 0.0001f);
        assertEquals(100f + 45 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.health, 0.0001f);
    }

    // Foil: levelupdialog.cpp:261 @ f4bec41 calls levelUp() only after
    // the base loop at :251-259. Reversing the two calls banks the
    // health gain on the old Endurance base (40 -> +4.0), which is
    // the divergence the order above exists to prevent.
    @Test
    void levelUpBeforeApplyBasesUsesOldEndurance() {
        int[] applied = LevelUpRules.appliedBases(flatBases(), multipliers(),
            List.of(ENDURANCE, STRENGTH, AGILITY));
        assertNotNull(applied);

        PlayerStats stats = PlayerStats.person();
        stats.setLevelProgress(SkillRules.LEVEL_UP_TOTAL);
        ActorVitals vitals = ActorVitals.person();

        stats.levelUp(vitals);
        stats.applyBases(applied, null);

        assertEquals(2, stats.level());
        assertEquals(45, stats.attribute(ENDURANCE));
        assertEquals(100f + 40 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.baseHealth, 0.0001f);
        assertEquals(100f + 40 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.health, 0.0001f);
    }

    // Screen half of the same order: OK reports the spent attributes
    // and applied bases without popping (LevelUpScreen holds no stack);
    // the listener then applies bases, levels up, and removes the
    // levelup mode (levelupdialog.cpp:261-263 @ f4bec41).
    // waitdialog.cpp:286-288 @ f4bec41 is the gate that pushes the
    // mode in game; here show()+push() stand in for it.
    @Test
    void screenOkAppliesBasesThenLevelsAndRemovesLevelupMode() {
        Skin skin = UiTestSupport.testSkin();
        UiStack stack = new UiStack(new Group(), new Group());
        LevelUpScreen screen = new LevelUpScreen(skin, null, null);

        PlayerStats stats = PlayerStats.person();
        stats.setLevelProgress(SkillRules.LEVEL_UP_TOTAL);
        ActorVitals vitals = ActorVitals.person();

        AtomicInteger okCount = new AtomicInteger();
        AtomicReference<List<Integer>> seenSpent = new AtomicReference<>();
        AtomicReference<int[]> seenApplied = new AtomicReference<>();
        screen.setListener((spent, appliedBases) -> {
            okCount.incrementAndGet();
            seenSpent.set(spent);
            seenApplied.set(appliedBases);
            stats.applyBases(appliedBases, null);
            stats.levelUp(vitals);
            stack.removeMode("levelup");
        });

        screen.show(PlayerStats.ATTRIBUTE_NAMES, stats.attributes.clone(), multipliers());
        stack.push(screen);
        assertTrue(stack.containsMode("levelup"));
        assertSame(screen, stack.topScreen());

        clickAttribute(screen, "Endurance:");
        clickAttribute(screen, "Strength:");
        clickAttribute(screen, "Agility:");

        TextButton ok = UiTestSupport.button(screen.root(), "OK");
        assertFalse(ok.isDisabled());
        UiTestSupport.click(ok);

        assertEquals(1, okCount.get());
        assertEquals(List.of(ENDURANCE, STRENGTH, AGILITY), seenSpent.get());
        int[] expected = flatBases();
        expected[ENDURANCE] = 45;
        expected[STRENGTH] = 43;
        expected[AGILITY] = 42;
        assertArrayEquals(expected, seenApplied.get());
        assertEquals(45, stats.attribute(ENDURANCE));
        assertEquals(2, stats.level());
        assertEquals(0, stats.levelProgress());
        assertEquals(100f + 45 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.baseHealth, 0.0001f);
        assertEquals(100f + 45 * SkillRules.LEVEL_UP_HEALTH_END_MULT, vitals.health, 0.0001f);
        assertFalse(stack.containsMode("levelup"));
        assertNull(stack.topScreen());
        assertFalse(stack.modalOpen());
    }

    // Rows rebuild on every toggle, so each click re-finds its button.
    private static void clickAttribute(LevelUpScreen screen, String captionPrefix) {
        TextButton found = null;
        for (TextButton candidate : UiTestSupport.findAll(screen.root(), TextButton.class)) {
            if (String.valueOf(candidate.getText()).startsWith(captionPrefix)) {
                found = candidate;
                break;
            }
        }
        assertNotNull(found, "no attribute button starting with '" + captionPrefix + "'");
        UiTestSupport.click(found);
    }
}
