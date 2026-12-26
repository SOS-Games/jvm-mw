package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Touch-strike flag truth table (actiontrap.cpp:28-33 +
 * spellcasting.cpp:174 @ f4bec41). The player-on-actor row pins the
 * pre-existing hardcoded touchStrike flags (NpcMannequin.java:6217-6227);
 * the trap rows pin the non-player branches spellStrike already uses
 * (NpcMannequin.java:6125-6142), spellHitPlayer (6170-6172) and
 * trapExplodeAt (6195-6200).
 */
class TrapTouchRulesTest {

    @Test
    void playerTouchOnActorKeepsPlayerStrikeFlagsUnchanged() {
        // castByPlayer (spellcasting.cpp:174 @ f4bec41): caster is the player.
        // Player is the caster, so splash excludes them (spellcasting.cpp:115-116);
        // direct victim takes playerStruckMe + hostile (NpcMannequin.java:6132-6137).
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.PLAYER, false);
        assertTrue(d.byPlayer());
        assertFalse(d.includePlayer());
        assertTrue(d.setsPlayerStruckMe());
        assertTrue(d.marksHostile());
        assertFalse(d.hasActorCaster());
        assertTrue(d.wirePlayerProtections());
        assertTrue(d.absorbRestorePending());
        assertEquals("player", d.casterRef());
        assertTrue(d.playerCrimeHit());
        assertEquals(TrapTouchRules.CasterKind.PLAYER, d.casterKind());
        assertFalse(d.targetIsPlayer());
    }

    @Test
    void trapTouchOnPlayerIsNeverAPlayerStrike() {
        // ActionTrap in-range arm (actiontrap.cpp:30-32 @ f4bec41): caster is
        // the trap source (non-actor), target is the activator player, so
        // castByPlayer is false and the player is the excluded direct
        // target in splash (spellcasting.cpp:118-119; NpcMannequin.java:6170-6172).
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, true);
        assertFalse(d.byPlayer());
        assertFalse(d.includePlayer());
        assertFalse(d.setsPlayerStruckMe());
        assertFalse(d.marksHostile());
        assertFalse(d.hasActorCaster());
        assertFalse(d.wirePlayerProtections());
        assertFalse(d.absorbRestorePending());
        assertEquals("", d.casterRef());
        assertFalse(d.playerCrimeHit());
        assertEquals(TrapTouchRules.CasterKind.TRAP_SOURCE, d.casterKind());
        assertTrue(d.targetIsPlayer());
    }

    @Test
    void trapTouchOnActorSplashesBystanderPlayerWithoutBlamingThem() {
        // Non-actor caster, actor direct target: caster and target are the
        // only splash exclusions (spellcasting.cpp:115-119 @ f4bec41), so a
        // bystander player in radius is included (trapExplodeAt,
        // NpcMannequin.java:6195-6200); no actor caster means no
        // retaliate-on-caster branch (NpcMannequin.java:6138-6142).
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, false);
        assertFalse(d.byPlayer());
        assertTrue(d.includePlayer());
        assertFalse(d.setsPlayerStruckMe());
        assertFalse(d.marksHostile());
        assertFalse(d.hasActorCaster());
        assertFalse(d.wirePlayerProtections());
        assertFalse(d.absorbRestorePending());
        assertEquals("", d.casterRef());
        assertFalse(d.playerCrimeHit());
    }

    @Test
    void actorTouchOnActorRetaliatesOnCasterNotPlayer() {
        // spellStrike non-player branch (NpcMannequin.java:6125-6142):
        // plain delivery, bystander player splashed, retaliation aims
        // at the actor caster instead of setting playerStruckMe.
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.ACTOR, false);
        assertFalse(d.byPlayer());
        assertTrue(d.includePlayer());
        assertFalse(d.setsPlayerStruckMe());
        assertFalse(d.marksHostile());
        assertTrue(d.hasActorCaster());
        assertFalse(d.wirePlayerProtections());
        assertFalse(d.absorbRestorePending());
        assertEquals("", d.casterRef());
        assertFalse(d.playerCrimeHit());
    }

    @Test
    void actorTouchOnPlayerExcludesPlayerAsDirectTarget() {
        // spellHitPlayer shape (NpcMannequin.java:6166-6172): direct lines
        // land on the player list, splash neither re-hits the target nor
        // attributes the strike to the player.
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.ACTOR, true);
        assertFalse(d.byPlayer());
        assertFalse(d.includePlayer());
        assertFalse(d.setsPlayerStruckMe());
        assertFalse(d.marksHostile());
        assertTrue(d.hasActorCaster());
        assertFalse(d.wirePlayerProtections());
        assertFalse(d.absorbRestorePending());
        assertEquals("", d.casterRef());
        assertFalse(d.playerCrimeHit());
    }

    @Test
    void playerTouchOnSelfExcludesCasterFromSplash() {
        // Degenerate self-touch: caster exclusion (spellcasting.cpp:115-116
        // @ f4bec41) keeps the player out of their own splash, and there
        // is no actor victim to strike, wire protections for, or blame.
        TrapTouchRules.Decision d = TrapTouchRules.decide(TrapTouchRules.CasterKind.PLAYER, true);
        assertTrue(d.byPlayer());
        assertFalse(d.includePlayer());
        assertFalse(d.setsPlayerStruckMe());
        assertFalse(d.marksHostile());
        assertFalse(d.hasActorCaster());
        assertFalse(d.wirePlayerProtections());
        assertFalse(d.absorbRestorePending());
        assertEquals("", d.casterRef());
        assertFalse(d.playerCrimeHit());
    }

    @Test
    void trapTouchNeverReusesPlayerStrikeFlags() {
        // Regression pin for the trap-flag defect: every player-strike
        // input differs between the player touch and both trap touches.
        TrapTouchRules.Decision player = TrapTouchRules.decide(TrapTouchRules.CasterKind.PLAYER, false);
        for (boolean targetIsPlayer : new boolean[] {false, true}) {
            TrapTouchRules.Decision trap = TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, targetIsPlayer);
            assertFalse(trap.byPlayer());
            assertFalse(trap.setsPlayerStruckMe());
            assertFalse(trap.marksHostile());
            assertFalse(trap.wirePlayerProtections());
            assertFalse(trap.absorbRestorePending());
            assertFalse(trap.playerCrimeHit());
            assertEquals("", trap.casterRef());
            assertFalse(player.casterRef().equals(trap.casterRef()));
        }
    }

    // ---- decideTrapTouch: ActionTrap target selection ----
    // Upstream (actiontrap.cpp:20-33 @ f4bec41): in-range activator is
    // the target (CastSpell(mTrapSource, actor), :30); only a player
    // activating beyond the base distance targets the trap source
    // itself (:20-24). Touch lines inflict on that target
    // (spellcasting.cpp:439 @ f4bec41). Flags are the pinned
    // decide(TRAP_SOURCE, targetIsPlayer) rows above.

    @Test
    void playerInRangeTrapTouchTargetsActivatorPlayer() {
        TrapTouchRules.TrapTouch t = TrapTouchRules.decideTrapTouch(true, false);
        assertTrue(t.activatorIsPlayer());
        assertFalse(t.beyondRange());
        assertEquals(TrapTouchRules.TargetKind.ACTIVATOR, t.targetKind());
        // Same flags as trapTouchOnPlayerIsNeverAPlayerStrike above.
        assertEquals(TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, true), t.flags());
        assertTrue(t.flags().targetIsPlayer());
        assertFalse(t.flags().byPlayer());
        assertFalse(t.flags().includePlayer());
        assertFalse(t.flags().setsPlayerStruckMe());
        assertFalse(t.flags().marksHostile());
    }

    @Test
    void playerBeyondRangeTrapTouchTargetsTrapSource() {
        TrapTouchRules.TrapTouch t = TrapTouchRules.decideTrapTouch(true, true);
        assertTrue(t.activatorIsPlayer());
        assertTrue(t.beyondRange());
        assertEquals(TrapTouchRules.TargetKind.TRAP_SOURCE, t.targetKind());
        // Non-actor self target: direct lines drop, a bystander player
        // stays splash-eligible around the trap (trapExplodeAt shape).
        assertEquals(TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, false), t.flags());
        assertFalse(t.flags().targetIsPlayer());
        assertFalse(t.flags().byPlayer());
        assertTrue(t.flags().includePlayer());
        assertFalse(t.flags().hasActorCaster());
    }

    @Test
    void actorInRangeTrapTouchTargetsActivatorActor() {
        TrapTouchRules.TrapTouch t = TrapTouchRules.decideTrapTouch(false, false);
        assertFalse(t.activatorIsPlayer());
        assertFalse(t.beyondRange());
        assertEquals(TrapTouchRules.TargetKind.ACTIVATOR, t.targetKind());
        assertEquals(TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, false), t.flags());
        assertFalse(t.flags().targetIsPlayer());
        assertTrue(t.flags().includePlayer());
    }

    @Test
    void actorBeyondRangeStillTargetsActivatorNotTrapSource() {
        // The self branch requires actor == player (actiontrap.cpp:20
        // @ f4bec41); an NPC activator past the base distance still
        // takes the else arm (:28-33) with the actor as target. This
        // pins the regression: routing on beyondRange alone sent
        // NPC-triggered traps to the self sink (and player-triggered
        // touch lines to whatever actor stood in the look arc).
        TrapTouchRules.TrapTouch t = TrapTouchRules.decideTrapTouch(false, true);
        assertFalse(t.activatorIsPlayer());
        assertTrue(t.beyondRange());
        assertEquals(TrapTouchRules.TargetKind.ACTIVATOR, t.targetKind());
        assertEquals(TrapTouchRules.decide(TrapTouchRules.CasterKind.TRAP_SOURCE, false), t.flags());
    }

    @Test
    void trapTouchIsNeverByPlayerInAnyActivationShape() {
        for (boolean activatorIsPlayer : new boolean[] {false, true}) {
            for (boolean beyondRange : new boolean[] {false, true}) {
                TrapTouchRules.TrapTouch t =
                    TrapTouchRules.decideTrapTouch(activatorIsPlayer, beyondRange);
                assertFalse(t.flags().byPlayer());
                assertFalse(t.flags().setsPlayerStruckMe());
                assertFalse(t.flags().marksHostile());
                assertFalse(t.flags().playerCrimeHit());
                assertEquals("", t.flags().casterRef());
                assertFalse(t.flags().hasActorCaster());
            }
        }
    }

    @Test
    void nullCasterKindIsRejected() {
        assertThrows(NullPointerException.class, () -> TrapTouchRules.decide(null, false));
    }
}
