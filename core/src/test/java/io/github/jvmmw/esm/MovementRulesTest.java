package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** OpenMW movement formulas (npc.cpp, creature.cpp, class.cpp @ f4bec41) at vanilla GMSTs. */
class MovementRulesTest {
    // class.cpp:479-496: zero weight reads 0; weight over zero capacity reads just over 1.
    @Test
    void normalizedEncumbranceCases() {
        assertEquals(0f, MovementRules.normalizedEncumbrance(0, 0), 1e-9);
        assertEquals(1.000001f, MovementRules.normalizedEncumbrance(50, 0), 1e-9);
        assertEquals(0.5f, MovementRules.normalizedEncumbrance(100, 200), 1e-9);
        assertEquals(200f, MovementRules.capacity(40), 1e-9);
    }

    // actor.cpp:50-58: inventory minus Feather plus Burden, floored at 0.
    // 100 - 30 + 10 = 80; 100 - 150 + 0 floors to 0; burden alone adds.
    @Test
    void encumbranceCases() {
        assertEquals(80f, MovementRules.encumbrance(100, 30, 10), 1e-9);
        assertEquals(0f, MovementRules.encumbrance(100, 150, 0), 1e-9);
        assertEquals(25f, MovementRules.encumbrance(0, 0, 25), 1e-9);
        // Over capacity (250 over Strength 40 capacity 200) stops an NPC.
        float enc = MovementRules.normalizedEncumbrance(250, MovementRules.capacity(40));
        assertEquals(0f, MovementRules.npcMaxSpeed(40, 0, enc, false, false, false, 0, 0, false, false, false), 1e-9);
    }

    // npc.cpp:1431-1437: 100 + 0.01*40*100 = 140, encumbrance cuts 0.3 per point.
    @Test
    void npcWalkSpeedMath() {
        assertEquals(140f, MovementRules.npcWalkSpeed(40, 0f, false), 1e-6);
        assertEquals(119f, MovementRules.npcWalkSpeed(40, 0.5f, false), 1e-6);
        assertEquals(98f, MovementRules.npcWalkSpeed(40, 1f, false), 1e-6);
        assertEquals(200f, MovementRules.npcWalkSpeed(100, 0f, false), 1e-6);
        assertEquals(105f, MovementRules.npcWalkSpeed(40, 0f, true), 1e-6);
    }

    // npc.cpp:1445-1447: walk * (0.01 * athletics * 1 + 1.75).
    @Test
    void npcRunSpeedMath() {
        assertEquals(259f, MovementRules.npcRunSpeed(140f, 10), 1e-6);
        assertEquals(245f, MovementRules.npcRunSpeed(140f, 0), 1e-6);
    }

    // actor.hpp:31-33: base * (1 + 0.01*swift) * (0.5 + 0.01*athletics*0.1).
    @Test
    void swimSpeedMath() {
        assertEquals(71.4f, MovementRules.swimSpeed(140f, 0f, 10), 1e-4);
        assertEquals(142.8f, MovementRules.swimSpeed(140f, 100f, 10), 1e-4);
    }

    // npc.cpp:940-946: 0.01*(40+0)=0.4 -> 5 + 0.4*295 = 123, encumbrance cut applies.
    @Test
    void flySpeedMath() {
        assertEquals(123f, MovementRules.flySpeed(40, 0f, 0f), 1e-3);
        assertEquals(300f, MovementRules.flySpeed(40, 60f, 0f), 1e-6);
        assertEquals(86.1f, MovementRules.flySpeed(40, 0f, 1f), 1e-4);
    }

    // creature.cpp:904-906: 5 + 0.01*speed*295; run equals walk.
    @Test
    void creatureSpeedMath() {
        assertEquals(123f, MovementRules.creatureWalkSpeed(40), 1e-3);
        assertEquals(5f, MovementRules.creatureWalkSpeed(0), 1e-6);
        assertEquals(300f, MovementRules.creatureWalkSpeed(100), 1e-6);
    }

    // npc.cpp:919-960 branch order: helpless and overencumbered zero,
    // levitate, swim (run base when running), run, walk.
    @Test
    void npcMaxSpeedBranches() {
        assertEquals(0f, MovementRules.npcMaxSpeed(40, 10, 0f, false, false, false, 0, 0, true, false, false), 1e-6);
        assertEquals(0f, MovementRules.npcMaxSpeed(40, 10, 1.5f, false, false, false, 0, 0, false, false, false), 1e-6);
        assertEquals(300f, MovementRules.npcMaxSpeed(40, 10, 0f, false, false, false, 60, 0, false, false, false), 1e-6);
        assertEquals(71.4f, MovementRules.npcMaxSpeed(40, 10, 0f, false, false, true, 0, 0, false, false, false), 1e-4);
        assertEquals(132.09f, MovementRules.npcMaxSpeed(40, 10, 0f, false, true, true, 0, 0, false, false, false), 1e-4);
        assertEquals(259f, MovementRules.npcMaxSpeed(40, 10, 0f, false, true, false, 0, 0, false, false, false), 1e-6);
        assertEquals(105f, MovementRules.npcMaxSpeed(40, 10, 0f, true, true, false, 0, 0, false, false, false), 1e-6);
        assertEquals(140f, MovementRules.npcMaxSpeed(40, 10, 0f, false, false, false, 0, 0, false, false, false), 1e-6);
    }

    // creature.cpp:526-560: fly flag forces the fly branch; swim uses walk base.
    @Test
    void creatureMaxSpeedBranches() {
        assertEquals(123f, MovementRules.creatureMaxSpeed(40, 0, 0f, true, false, 0, 0, false, false, false, false), 1e-3);
        assertEquals(123f, MovementRules.creatureMaxSpeed(40, 10, 0f, false, false, 0, 0, true, false, false, false), 1e-3);
    }

    // npc.cpp:962-998 at acrobatics 5: (128 + (5/15)^4) * 1.5 * 1.25 + gravity, over 3.
    @Test
    void npcJumpMath() {
        assertEquals(289.048f, MovementRules.npcJump(5, 0, 0f, 1.25, false, false, false, false), 0.05);
        // Acrobatics 100: capped a at 50, b 50: (128 + (50/15)^4 + 600) * 1.5 * 1.25 + g, over 3.
        assertEquals(741.2f, MovementRules.npcJump(100, 0, 0f, 1.25, false, false, false, false), 0.5);
        // Jump magnitude 10 adds 640 before the encumbrance term.
        assertEquals(689.05f, MovementRules.npcJump(5, 10, 0f, 1.25, false, false, false, false), 0.1);
        // Full encumbrance halves the term base: 0.5 instead of 1.5.
        assertEquals(235.71f, MovementRules.npcJump(5, 0, 1f, 1.25, false, false, false, false), 0.1);
        assertEquals(0f, MovementRules.npcJump(5, 0, 1.1f, 1.25, false, false, false, false), 1e-9);
        assertEquals(0f, MovementRules.npcJump(5, 0, 0f, 1.25, false, true, false, false), 1e-9);
    }

    // character.cpp:281-312 getFallDamage with vanilla GMSTs (min 400,
    // base 0, mult 0.07, acro base 0.25, acro mult 0.01): fall 1000 at
    // Acrobatics 40 gives x=1000-400-60=540, a=0.25+0.6=0.85, so
    // 0.07*540*0.85=32.13. At Acrobatics 0: x=600, a=1.25, so 52.5.
    // A Jump bonus of 100 shaves x to 440: 0.07*440*0.85=26.18.
    @Test
    void fallDamageMath() {
        assertEquals(0f, MovementRules.fallDamage(399f, 40, 0f), 1e-9);
        assertEquals(0f, MovementRules.fallDamage(400f, 100, 0f), 1e-9);
        assertEquals(32.13f, MovementRules.fallDamage(1000f, 40, 0f), 0.001f);
        assertEquals(52.5f, MovementRules.fallDamage(1000f, 0, 0f), 0.001f);
        assertEquals(26.18f, MovementRules.fallDamage(1000f, 40, 100f), 0.001f);
    }

    // character.cpp:2246-2273: real loss scales by (1 - 0.25*fatigueTerm);
    // at fatigueTerm 1.25 fall 1000 Acrobatics 40 loses 32.13*0.6875=22.09,
    // and 32.13 <= 40*1.25=50 trains Acrobatics instead of knocking down.
    @Test
    void fallDamageFatigueScale() {
        float lost = MovementRules.fallDamage(1000f, 40, 0f);
        assertEquals(22.089f, lost * (1.0f - 0.25f * 1.25f), 0.001f);
        assertTrue(lost <= 40 * 1.25f);
    }

    // physicssystem.cpp:80-83: base 5 + min(1, enc) * 0.
    @Test
    void jumpFatigueLossMath() {
        assertEquals(5f, MovementRules.jumpFatigueLoss(0f), 1e-9);
        assertEquals(5f, MovementRules.jumpFatigueLoss(0.5f), 1e-9);
        assertEquals(5f, MovementRules.jumpFatigueLoss(2f), 1e-9);
    }
}
