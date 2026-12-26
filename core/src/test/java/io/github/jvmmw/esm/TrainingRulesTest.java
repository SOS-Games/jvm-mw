package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Best-3 stable selection, player-base pricing, and both refusal branches. */
class TrainingRulesTest {
    @Test
    void bestThreeIsStableInSkillOrder() {
        // values [10,50,50,50,20]: first three slots fill 10,50,50; the third 50
        // replaces the 10 (strictly greater), keeping tie order 1,2,3; 20 loses.
        assertEquals(List.of(1, 2, 3), TrainingRules.bestSkills(new float[]{10f, 50f, 50f, 50f, 20f}));
        // equal fourth skill never displaces the lowest (strict less-than test).
        assertEquals(List.of(0, 1, 2), TrainingRules.bestSkills(new float[]{50f, 50f, 50f, 50f}));
        // fewer than three skills: all of them, value order.
        assertEquals(List.of(1, 0), TrainingRules.bestSkills(new float[]{10f, 80f}));
        assertEquals(List.of(), TrainingRules.bestSkills(new float[0]));
    }

    @Test
    void priceUsesPlayerBaseWithDisplayFloor() {
        // (int)(10 * iTrainingMod 10) = 100; (int)(10.5 * 10) = 105.
        assertEquals(100, TrainingRules.displayPrice(10f));
        assertEquals(105, TrainingRules.basePrice(10.5f));
        // display floors at 1; the click-time base price does not.
        assertEquals(1, TrainingRules.displayPrice(0f));
        assertEquals(0, TrainingRules.basePrice(0f));
    }

    @Test
    void refusalsInClickOrder() {
        // gold first (silent in OpenMW): price 100 over gold 50.
        assertEquals(TrainingRules.Refusal.NO_GOLD,
            TrainingRules.refusal(100, 50, 80f, 10f, 50f));
        // trainer at or under player base refuses.
        assertEquals(TrainingRules.Refusal.TRAINER_NOT_BETTER,
            TrainingRules.refusal(10, 100, 50f, 50f, 90f));
        // player base at or over the governing attribute refuses.
        assertEquals(TrainingRules.Refusal.AT_GOVERNING_ATTRIBUTE,
            TrainingRules.refusal(10, 100, 80f, 50f, 50f));
        assertEquals(TrainingRules.Refusal.OK,
            TrainingRules.refusal(10, 100, 80f, 40f, 50f));
    }

    @Test
    void gmstOverridesWinAndNullFallsBackToVanilla() {
        // Resolver: override wins, null reads vanilla iTrainingMod 10.
        assertEquals(10, TrainingRules.trainingMod(null));
        assertEquals(25, TrainingRules.trainingMod(25));
        assertEquals(10, TrainingRules.Gmsts.VANILLA.trainingMod());
        // Vanilla unchanged: (int)(10*10) = 100, (int)(10.5*10) = 105.
        assertEquals(100, TrainingRules.basePrice(10f));
        assertEquals(105, TrainingRules.basePrice(10.5f));
        assertEquals(100, TrainingRules.basePrice((Integer) null, 10f));
        assertEquals(100, TrainingRules.basePrice(TrainingRules.Gmsts.VANILLA, 10f));
        assertEquals(100, TrainingRules.basePrice((TrainingRules.Gmsts) null, 10f));
        assertEquals(100, TrainingRules.displayPrice((Integer) null, 10f));
        // Override 25: (int)(10*25) = 250, (int)(10.5*25) = 262.
        assertEquals(250, TrainingRules.basePrice(Integer.valueOf(25), 10f));
        assertEquals(250, TrainingRules.basePrice(new TrainingRules.Gmsts(25), 10f));
        assertEquals(262, TrainingRules.displayPrice(Integer.valueOf(25), 10.5f));
        assertEquals(262, TrainingRules.displayPrice(new TrainingRules.Gmsts(25), 10.5f));
        assertEquals(100, TrainingRules.displayPrice((TrainingRules.Gmsts) null, 10f));
        // Zero override: base price 0, display price floors at 1.
        assertEquals(0, TrainingRules.basePrice(Integer.valueOf(0), 10f));
        assertEquals(1, TrainingRules.displayPrice(Integer.valueOf(0), 10f));
    }
}
