package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Player critical-strike sound gates (npc.cpp:677-687, combat.cpp:277-288 @ f4bec41). */
class NpcMannequinCriticalTest {

    @Test
    void meleeCritNeedsLandedUnawareHit() {
        assertTrue(NpcMannequin.isCriticalStrike(true, true));
        assertFalse(NpcMannequin.isCriticalStrike(false, true));
        assertFalse(NpcMannequin.isCriticalStrike(true, false));
        assertFalse(NpcMannequin.isCriticalStrike(false, false));
    }

    @Test
    void meleeCritHealthDamageMirrorsHealthdmg() {
        // Weapon hits always carry healthdmg (npc.cpp:658).
        assertTrue(NpcMannequin.criticalHealthDamage(true, false, false, false));
        // Bare hands: paralyzed or knocked-down victim (combat.cpp:482).
        assertFalse(NpcMannequin.criticalHealthDamage(false, false, false, false));
        assertTrue(NpcMannequin.criticalHealthDamage(false, true, false, false));
        assertTrue(NpcMannequin.criticalHealthDamage(false, false, true, false));
        // Werewolf attacker forces healthdmg (combat.cpp:497-499).
        assertTrue(NpcMannequin.criticalHealthDamage(false, false, false, true));
    }

    @Test
    void rangedCritNeedsLandedUnawareStandingVictim() {
        assertTrue(NpcMannequin.isRangedCriticalStrike(true, true, false));
        assertFalse(NpcMannequin.isRangedCriticalStrike(false, true, false));
        assertFalse(NpcMannequin.isRangedCriticalStrike(true, false, false));
        // Knocked-down victims take the KO multiplier silently (combat.cpp:285-287).
        assertFalse(NpcMannequin.isRangedCriticalStrike(true, true, true));
    }
}
