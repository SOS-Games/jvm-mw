package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActorHullPairRulesTest {
    private static final float EPS = 0.01f;

    private static ActorHullRules.Hull cyl(ActorHullRules.Kind kind, float radius) {
        return new ActorHullRules.Hull(kind, ActorHullRules.Shape.CYLINDER,
            ActorHullRules.Source.MESH_EXTENTS, false, radius, 128f, radius, radius, 64f, 0f, 0f);
    }

    private static ActorHullRules.Hull box(ActorHullRules.Kind kind, float halfX, float halfY) {
        return new ActorHullRules.Hull(kind, ActorHullRules.Shape.BOX,
            ActorHullRules.Source.MESH_EXTENTS, false, Math.max(halfX, halfY), 128f, halfX, halfY, 64f, 0f, 0f);
    }

    private static ActorHullRules.Hull npcCyl() {
        return cyl(ActorHullRules.Kind.NPC, 30f);
    }

    @Test
    void pairGateCollidesNpcAndCreatureOnly() {
        assertTrue(ActorHullPairRules.pairCollides(npcCyl(), npcCyl()));
        assertTrue(ActorHullPairRules.pairCollides(npcCyl(), cyl(ActorHullRules.Kind.CREATURE, 20f)));
        assertTrue(ActorHullPairRules.pairCollides(box(ActorHullRules.Kind.CREATURE, 10f, 40f), npcCyl()));
        assertFalse(ActorHullPairRules.pairCollides(null, npcCyl()));
        assertFalse(ActorHullPairRules.pairCollides(npcCyl(), null));
        assertFalse(ActorHullPairRules.pairCollides(cyl(ActorHullRules.Kind.PLAYER, 30f), npcCyl()));
        assertFalse(ActorHullPairRules.pairCollides(npcCyl(), cyl(ActorHullRules.Kind.PLAYER, 30f)));
        assertFalse(ActorHullPairRules.pairCollides(cyl(ActorHullRules.Kind.NPC, 0f), npcCyl()));
        ActorHullRules.Hull nanHeight = new ActorHullRules.Hull(ActorHullRules.Kind.NPC,
            ActorHullRules.Shape.CYLINDER, ActorHullRules.Source.MESH_EXTENTS, false,
            30f, Float.NaN, 30f, 30f, 64f, 0f, 0f);
        assertFalse(ActorHullPairRules.pairCollides(nanHeight, npcCyl()));
    }

    @Test
    void overlapTestsEveryShapePair() {
        // Cylinder-cylinder: touching at r1+r2 is not overlapping.
        assertTrue(ActorHullPairRules.footprintsOverlap(npcCyl(), 0f, 0f, 0f, npcCyl(), 59f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(npcCyl(), 0f, 0f, 0f, npcCyl(), 60f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(npcCyl(), 0f, 0f, 0f, npcCyl(), 61f, 0f, 0f));
        // Box-box: both axes must strictly overlap.
        assertTrue(ActorHullPairRules.footprintsOverlap(box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 10f, 10f), 19f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 10f, 10f), 20f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 10f, 10f), 19f, 20f, 0f));
        // Cylinder-box: closest box point 9 away overlaps r10; 10 away only touches.
        assertTrue(ActorHullPairRules.footprintsOverlap(cyl(ActorHullRules.Kind.NPC, 10f), 0f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 20f, 20f), 29f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(cyl(ActorHullRules.Kind.NPC, 10f), 0f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 20f, 20f), 30f, 0f, 0f));
        // Box-cylinder, swapped roles.
        assertTrue(ActorHullPairRules.footprintsOverlap(box(ActorHullRules.Kind.CREATURE, 20f, 20f), 29f, 0f, 0f,
            cyl(ActorHullRules.Kind.NPC, 10f), 0f, 0f, 0f));
        // Z ranges [0,128) and [128,...) are disjoint even when XY overlaps.
        assertFalse(ActorHullPairRules.footprintsOverlap(npcCyl(), 0f, 0f, 0f, npcCyl(), 10f, 0f, 128f));
        assertTrue(ActorHullPairRules.footprintsOverlap(npcCyl(), 0f, 0f, 0f, npcCyl(), 10f, 0f, 127f));
        assertFalse(ActorHullPairRules.footprintsOverlap(npcCyl(), Float.NaN, 0f, 0f, npcCyl(), 10f, 0f, 0f));
        assertFalse(ActorHullPairRules.footprintsOverlap(
            cyl(ActorHullRules.Kind.PLAYER, 30f), 0f, 0f, 0f, npcCyl(), 10f, 0f, 0f));
    }

    @Test
    void headOnCylindersStopMarginBeforeContact() {
        // Contact at x=40 (centers 60 apart for r30+r30), back off 0.2.
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            npcCyl(), 0f, 0f, 50f, 0f, 0f,
            cyl(ActorHullRules.Kind.CREATURE, 30f), 100f, 0f, 0f);
        assertEquals(39.8f, r.x(), EPS);
        assertEquals(0f, r.y(), EPS);
        assertTrue(r.blocked());
        assertFalse(r.slid());
    }

    @Test
    void headOnBoxesStopMarginBeforeContact() {
        // Contact at x=30 (centers 20 apart for half 10+10), back off 0.2.
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 35f, 0f, 0f,
            box(ActorHullRules.Kind.CREATURE, 10f, 10f), 50f, 0f, 0f);
        assertEquals(29.8f, r.x(), EPS);
        assertEquals(0f, r.y(), EPS);
        assertTrue(r.blocked());
        assertFalse(r.slid());
    }

    @Test
    void cylinderSlidesAlongBoxFace() {
        // Path (50t, 25t) against box x[40,80] y[-20,20] with r10:
        // first touch at t=0.6, point (30, 15), normal (-1, 0).
        // Remaining (20, 10) sheds its x part; slide (0, 10) from the
        // backed-off stop (30, 15) - 0.2*(0.8944, 0.4472).
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            cyl(ActorHullRules.Kind.NPC, 10f), 0f, 0f, 50f, 25f, 0f,
            box(ActorHullRules.Kind.CREATURE, 20f, 20f), 60f, 0f, 0f);
        assertEquals(29.82f, r.x(), EPS);
        assertEquals(24.91f, r.y(), EPS);
        assertFalse(r.blocked());
        assertTrue(r.slid());
    }

    @Test
    void boxSlidesAroundCylinderCorner() {
        // Path (50t, 15t), mover box half 10, other cylinder r10 at
        // (60, 0). Past t=2/3 the closest rect point is the corner
        // (50t+10, 15t-10); touch solves (50-50t)^2 + (15t-10)^2 =
        // 100, i.e. 109t^2 - 212t + 100 = 0, t = 0.80431. Contact
        // center (40.22, 12.06), corner-offset normal
        // (-0.978, 0.206). Remaining (9.78, 2.94) sheds its normal
        // part, leaving (1.01, 4.79); slide starts at the contact
        // backed off 0.2 along the step.
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 50f, 15f, 0f,
            cyl(ActorHullRules.Kind.CREATURE, 10f), 60f, 0f, 0f);
        assertEquals(41.03f, r.x(), EPS);
        assertEquals(16.79f, r.y(), EPS);
        assertFalse(r.blocked());
        assertTrue(r.slid());
    }

    @Test
    void boxSlidesAlongBoxFace() {
        // Path (35t, 10t) against box half 10 at (50, 0): first
        // touch at t=6/7, point (30, 60/7), x-face normal (-1, 0).
        // Remaining (5, 10/7) sheds its x part; slide (0, 10/7)
        // from the backed-off stop (30, 60/7) - 0.2*step direction.
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            box(ActorHullRules.Kind.NPC, 10f, 10f), 0f, 0f, 35f, 10f, 0f,
            box(ActorHullRules.Kind.CREATURE, 10f, 10f), 50f, 0f, 0f);
        assertEquals(29.81f, r.x(), EPS);
        assertEquals(9.95f, r.y(), EPS);
        assertFalse(r.blocked());
        assertTrue(r.slid());
    }

    @Test
    void clearAndTouchingDestinationsPassThrough() {
        ActorHullPairRules.ResolvedMove clear = ActorHullPairRules.resolveMove(
            npcCyl(), 0f, 0f, 30f, 0f, 0f, npcCyl(), 100f, 0f, 0f);
        assertEquals(30f, clear.x(), EPS);
        assertFalse(clear.blocked());
        assertFalse(clear.slid());

        // Destination exactly touching (centers 60 apart) still passes.
        ActorHullPairRules.ResolvedMove touching = ActorHullPairRules.resolveMove(
            npcCyl(), 0f, 0f, 40f, 0f, 0f, npcCyl(), 100f, 0f, 0f);
        assertEquals(40f, touching.x(), EPS);
        assertFalse(touching.blocked());
        assertFalse(touching.slid());
    }

    @Test
    void alreadyOverlappingPassesThrough() {
        // Start is already inside the other hull (centers 20 apart):
        // the pair is ignored, the mover walks out on its own.
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            npcCyl(), 80f, 0f, 85f, 0f, 0f, npcCyl(), 100f, 0f, 0f);
        assertEquals(85f, r.x(), EPS);
        assertFalse(r.blocked());
        assertFalse(r.slid());
    }

    @Test
    void differentHeightsPassThrough() {
        ActorHullPairRules.ResolvedMove r = ActorHullPairRules.resolveMove(
            npcCyl(), 0f, 0f, 50f, 0f, 0f, npcCyl(), 100f, 0f, 128f);
        assertEquals(50f, r.x(), EPS);
        assertFalse(r.blocked());
        assertFalse(r.slid());
    }

    @Test
    void unusablePairsPassThrough() {
        ActorHullRules.Hull npc = npcCyl();
        ActorHullPairRules.ResolvedMove nullOther = ActorHullPairRules.resolveMove(
            npc, 0f, 0f, 50f, 0f, 0f, null, 100f, 0f, 0f);
        assertEquals(50f, nullOther.x(), EPS);
        assertFalse(nullOther.blocked());

        ActorHullPairRules.ResolvedMove playerOther = ActorHullPairRules.resolveMove(
            npc, 0f, 0f, 50f, 0f, 0f, cyl(ActorHullRules.Kind.PLAYER, 30f), 100f, 0f, 0f);
        assertEquals(50f, playerOther.x(), EPS);
        assertFalse(playerOther.blocked());

        ActorHullPairRules.ResolvedMove zeroStep = ActorHullPairRules.resolveMove(
            npc, 0f, 0f, 0f, 0f, 0f, npc, 100f, 0f, 0f);
        assertEquals(0f, zeroStep.x(), EPS);
        assertFalse(zeroStep.blocked());
        assertFalse(zeroStep.slid());

        ActorHullPairRules.ResolvedMove nanDest = ActorHullPairRules.resolveMove(
            npc, 0f, 0f, Float.NaN, 0f, 0f, npc, 100f, 0f, 0f);
        assertTrue(Float.isNaN(nanDest.x()));
        assertFalse(nanDest.blocked());
    }
}
