package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** God-mode arm of the cast chance (spellutil.cpp:267-303 @ f4bec41). */
class MagicGodModeTest {
    private static EsmSpell spell(int type) {
        EsmSpell spell = new EsmSpell();
        spell.id = "test spell";
        spell.type = type;
        spell.effects.add(new EsmEffect(14, -1, -1, 0, 0, 10, 5, 15));
        return spell;
    }

    private static EsmMagicEffect[] byIndex() {
        EsmMagicEffect fire = new EsmMagicEffect();
        fire.index = 14;
        fire.id = "E14";
        fire.school = 2;
        fire.baseCost = 3.0f;
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[14] = fire;
        return byIndex;
    }

    private static double chance(EsmSpell spell, boolean godMode, double silence, boolean powerReady) {
        return MagicRules.uncappedCastChance(spell, byIndex(), MagicRules.schoolSkills(new int[27]),
            40, 40, 1.0, 0, silence, 100, true, powerReady, godMode);
    }

    // spellutil.cpp:277-284 @ f4bec41: the power gate answers first,
    // then god mode returns 100 ahead of silence.
    @Test
    void godModeReturnsHundredAfterPowerGate() {
        assertEquals(100.0, chance(spell(EsmSpell.TYPE_SPELL), true, 50, true), 0.0001);
        assertEquals(0.0, chance(spell(EsmSpell.TYPE_SPELL), false, 50, true), 0.0001);
        assertEquals(0.0, chance(spell(EsmSpell.TYPE_POWER), true, 0, false), 0.0001);
        assertEquals(100.0, chance(spell(EsmSpell.TYPE_POWER), true, 0, true), 0.0001);
    }

    // The pre-existing overload delegates with god mode off.
    @Test
    void legacyOverloadKeepsSilenceZero() {
        double chance = MagicRules.uncappedCastChance(spell(EsmSpell.TYPE_SPELL), byIndex(),
            MagicRules.schoolSkills(new int[27]), 40, 40, 1.0, 0, 50, 100, true, true);
        assertEquals(0.0, chance, 0.0001);
    }
}
