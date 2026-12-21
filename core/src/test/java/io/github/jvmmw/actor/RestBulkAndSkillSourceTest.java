package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmSkill;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch next31 slices 2-4 + 7, hand-computed from
 * actors.cpp:843-911 (bulk restore), stat.cpp:69-91 (setCurrent),
 * waitdialog.cpp:213-225 (interrupt roll), npcstats.cpp:222-244
 * (levelUp), playerskillhandlers.lua:70-116 (trainer/book raises).
 */
class RestBulkAndSkillSourceTest {

    @Test
    void restoreBulkScalesByHours() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 50f;
        vitals.magicka = 50f;
        vitals.fatigue = 10f;
        // END 40 -> health 4/h; INT 50 x1 -> magicka 50/h; fatigue:
        // x=(0.0001+0)*(1*40)=0.004 -> 14.4/h. Five hours:
        // health 70, magicka capped 100, fatigue 82.
        RestRules.restoreBulk(vitals, 40f, 50f, 1f, 0f, 0.0001f, 0f, 1f, true, 5f, 5.0);
        assertEquals(70f, vitals.health, 1e-4f);
        assertEquals(100f, vitals.magicka, 1e-4f);
        assertEquals(82f, vitals.fatigue, 1e-3f);
    }

    @Test
    void restoreBulkPreservesAboveMaximumPools() {
        ActorVitals vitals = ActorVitals.person();
        vitals.health = 120f;
        vitals.magicka = 120f;
        RestRules.restoreBulk(vitals, 40f, 50f, 1f, 0f, 0f, 0f, 0f, true, 5f, 5.0);
        assertEquals(120f, vitals.health, 1e-4f);
        assertEquals(120f, vitals.magicka, 1e-4f);
    }

    @Test
    void setCurrentSemantics() {
        ActorVitals vitals = ActorVitals.person();
        // Increase past the maximum caps at the maximum.
        vitals.health = 50f;
        vitals.setCurrentHealth(150f);
        assertEquals(100f, vitals.health, 1e-4f);
        // Already above the maximum: preserved.
        vitals.health = 120f;
        vitals.setCurrentHealth(130f);
        assertEquals(120f, vitals.health, 1e-4f);
        // Decrease to a positive value applies; to zero floors at zero.
        vitals.setCurrentHealth(50f);
        assertEquals(50f, vitals.health, 1e-4f);
        vitals.setCurrentHealth(-5f);
        assertEquals(0f, vitals.health, 1e-4f);
    }

    @Test
    void stuntedBulkHours() {
        // 3600 s remaining at ts 1 over a 24 h rest: 24 - 1 = 23.
        assertEquals(23.0, StuntedMagickaDuration.magickaRestoreHoursBulk(1f, 3600f, 1.0, 24.0), 1e-9);
        assertEquals(0.0, StuntedMagickaDuration.magickaRestoreHoursBulk(1f, -1f, 1.0, 24.0), 1e-9);
        assertEquals(24.0, StuntedMagickaDuration.magickaRestoreHoursBulk(0f, 3600f, 1.0, 24.0), 1e-9);
        // ts 0 reads as 1 (actors.cpp:872-873).
        assertEquals(23.0, StuntedMagickaDuration.magickaRestoreHoursBulk(1f, 3600f, 0.0, 24.0), 1e-9);
    }

    @Test
    void interruptRollVanillaNumbers() {
        // fSleepRandMod 0.25, fSleepRestMod 0.3 (defaultgmsts @ f4bec41):
        // 24 h, roll 0..5 wakes (x < 6), int(0.3*24)=7 remaining -> at 17.
        assertEquals(17, RestRules.interruptAtFor(24, 0, 0.25f, 0.3f, true));
        assertEquals(17, RestRules.interruptAtFor(24, 5, 0.25f, 0.3f, true));
        assertEquals(-1, RestRules.interruptAtFor(24, 6, 0.25f, 0.3f, true));
        // Short sleeps never wake: int(0.3*1)=0 guard.
        assertEquals(-1, RestRules.interruptAtFor(1, 0, 0.25f, 0.3f, true));
        assertEquals(-1, RestRules.interruptAtFor(3, 0, 0.25f, 0.3f, true));
    }

    @Test
    void timeAdvancerFireInterrupted() {
        TimeAdvancer advancer = new TimeAdvancer();
        AtomicInteger interrupted = new AtomicInteger();
        advancer.addListener(new TimeAdvancer.Listener() {
            @Override public void onInterrupted() { interrupted.incrementAndGet(); }
        });
        advancer.run(24, 17);
        assertEquals(17, advancer.getInterruptAt());
        advancer.fireInterrupted();
        assertEquals(1, interrupted.get());
        assertFalse(advancer.isRunning());
        // Second fire is a no-op once stopped.
        advancer.fireInterrupted();
        assertEquals(1, interrupted.get());
    }

    private static EsmSkill skill() {
        EsmSkill skill = new EsmSkill();
        skill.index = 5;
        skill.attribute = 0;
        skill.specialization = 0;
        skill.useValue[0] = 6.25f;
        return skill;
    }

    @Test
    void trainerRaiseKeepsUseProgressUsageResets() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 9);
        assertFalse(stats.skillUsed(5, skill(), 0, 1f, false, false, false));
        assertEquals(0.5f, stats.stats().skills[5].getProgress(), 1e-4f);
        // Trainer raise (resetProgress=false): skill +1, counters +1,
        // use-progress untouched (playerskillhandlers.lua:115).
        assertTrue(stats.skillLevelUpFromSource(5, skill(), true, false, false));
        assertEquals(10, stats.skill(5));
        assertEquals(0.5f, stats.stats().skills[5].getProgress(), 1e-4f);
        assertEquals(1, stats.levelProgress());
        assertEquals(1, stats.skillIncreasesForAttribute(0));
        assertEquals(1, stats.skillIncreasesForSpecialization(0));
        // Misc book raise adds no level progress, still counts attributes.
        assertTrue(stats.skillLevelUpFromSource(5, skill(), false, false, false));
        assertEquals(11, stats.skill(5));
        assertEquals(1, stats.levelProgress());
        assertEquals(2, stats.skillIncreasesForAttribute(0));
    }

    @Test
    void skillRaiseRefusesAtCap() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(5, 100);
        assertFalse(stats.skillLevelUpFromSource(5, skill(), true, false, false));
        assertEquals(100, stats.skill(5));
        assertEquals(0, stats.levelProgress());
    }

    @Test
    void levelUpPaysGmStTotalAndGainsEnduranceHealth() {
        PlayerStats stats = PlayerStats.person();
        stats.setAttribute(PlayerStats.ATTRIBUTE_ENDURANCE, 60);
        stats.setLevelProgress(25);
        ActorVitals vitals = ActorVitals.person();
        stats.levelUp(vitals, 10);
        assertEquals(15, stats.levelProgress());
        assertEquals(2, stats.level());
        // gain 60 * 0.1 = 6 on base and current (npcstats.cpp:237-240).
        assertEquals(106f, vitals.baseHealth, 1e-4f);
        assertEquals(106f, vitals.health, 1e-4f);
    }

    @Test
    void usedBooksFlagAndRestore() {
        PlayerStats stats = PlayerStats.person();
        assertFalse(stats.hasBeenUsed("BookSkillLongBlade1"));
        stats.flagAsUsed("BookSkillLongBlade1");
        assertTrue(stats.hasBeenUsed("bookskilllongblade1"));
        List<String> snapshot = stats.usedBooksSnapshot();
        assertEquals(List.of("bookskilllongblade1"), snapshot);
        PlayerStats restored = PlayerStats.person();
        restored.restoreUsedBooks(snapshot);
        assertTrue(restored.hasBeenUsed("BookSkillLongBlade1"));
        restored.restoreUsedBooks(List.of());
        assertFalse(restored.hasBeenUsed("BookSkillLongBlade1"));
    }
}
