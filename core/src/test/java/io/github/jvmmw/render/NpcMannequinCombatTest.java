package io.github.jvmmw.render;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmNpc;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Block-arc sign convention: front-left blocks, front-right does not (phase 80). */
class NpcMannequinCombatTest {
    @Test
    void attackAngleAheadRightLeftBehind() {
        // Facing +Y: ahead 0, right (+X) positive, left (-X) negative, behind wraps to 180.
        assertEquals(0.0, NpcMannequin.attackAngleDeg(0, 1, 0, 5), 1e-9);
        assertEquals(90.0, NpcMannequin.attackAngleDeg(0, 1, 5, 0), 1e-9);
        assertEquals(-90.0, NpcMannequin.attackAngleDeg(0, 1, -5, 0), 1e-9);
        assertEquals(180.0, NpcMannequin.attackAngleDeg(0, 1, 0, -5), 1e-9);
        // Facing +X: the left side (+Y) reads negative, the right side (+Y negated) positive.
        assertEquals(-90.0, NpcMannequin.attackAngleDeg(1, 0, 0, 5), 1e-9);
        assertEquals(90.0, NpcMannequin.attackAngleDeg(1, 0, 0, -5), 1e-9);
        // Wrap across the back keeps the sign: facing -Y, a target at -X is +90.
        assertEquals(90.0, NpcMannequin.attackAngleDeg(0, -1, -5, 0), 1e-9);
    }

    @Test
    void frontLeftInsideBlockArcFrontRightOutside() {
        double left60 = NpcMannequin.attackAngleDeg(0, 1, -0.8660254, 0.5);
        double right60 = NpcMannequin.attackAngleDeg(0, 1, 0.8660254, 0.5);
        assertTrue(CombatRules.blockAngleOk(left60));
        assertFalse(CombatRules.blockAngleOk(right60));
    }

    private static EsmNpc npc(String race, boolean female) {
        EsmNpc npc = new EsmNpc();
        npc.race = race;
        if (female) {
            npc.flags |= EsmNpc.FLAG_FEMALE;
        }
        return npc;
    }

    @Test
    void avatarTemplatePrefersHumanMale() {
        EsmNpc femaleImperial = npc("Imperial", true);
        EsmNpc argonianMale = npc("Argonian", false);
        EsmNpc nordMale = npc("Nord", false);
        assertEquals(nordMale, NpcMannequin.pickAvatarTemplate(List.of(femaleImperial, argonianMale, nordMale)));
    }

    @Test
    void avatarTemplateFallsBackToAnyMaleThenAnyone() {
        EsmNpc femaleNord = npc("Nord", true);
        EsmNpc argonianMale = npc("Argonian", false);
        assertEquals(argonianMale, NpcMannequin.pickAvatarTemplate(List.of(femaleNord, argonianMale)));
        assertEquals(femaleNord, NpcMannequin.pickAvatarTemplate(List.of(femaleNord)));
    }
}
