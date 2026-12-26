package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmRace;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActorHullRulesTest {
    private static final float EPS = 0.001f;

    private static EsmRace race(float maleHeight, float femaleHeight, float maleWeight, float femaleWeight) {
        EsmRace race = new EsmRace();
        race.maleHeight = maleHeight;
        race.femaleHeight = femaleHeight;
        race.maleWeight = maleWeight;
        race.femaleWeight = femaleWeight;
        return race;
    }

    private static EsmNpc npc(boolean female) {
        EsmNpc npc = new EsmNpc();
        npc.flags = female ? EsmNpc.FLAG_FEMALE : 0;
        return npc;
    }

    @Test
    void shapePickMirrorsUpstreamNearSquareCentered() {
        assertEquals(ActorHullRules.Shape.CYLINDER, ActorHullRules.shapeFor(15f, 15f, 0f, 0f));
        assertEquals(ActorHullRules.Shape.CYLINDER, ActorHullRules.shapeFor(16f, 15f, 0f, 0f));
        assertEquals(ActorHullRules.Shape.BOX, ActorHullRules.shapeFor(17f, 15f, 0f, 0f));
        assertEquals(ActorHullRules.Shape.BOX, ActorHullRules.shapeFor(15f, 15f, 1f, 0f));
        assertEquals(ActorHullRules.Shape.BOX, ActorHullRules.shapeFor(15f, 0f, 0f, 0f));
    }

    @Test
    void meshExtentsBecomeCylinderWithUniformScale() {
        ActorHullRules.Hull hull = ActorHullRules.fromMesh(ActorHullRules.Kind.NPC,
            15f, 15f, 64f, 0f, 0f, 2f, false);
        assertEquals(ActorHullRules.Shape.CYLINDER, hull.shape());
        assertEquals(ActorHullRules.Source.MESH_EXTENTS, hull.source());
        assertEquals(30f, hull.radius(), EPS);
        assertEquals(256f, hull.height(), EPS);
        assertEquals(128f, hull.halfZ(), EPS);
    }

    @Test
    void meshExtentsWideFootprintStaysBox() {
        ActorHullRules.Hull hull = ActorHullRules.fromMesh(ActorHullRules.Kind.CREATURE,
            10f, 40f, 20f, 0f, 0f, 1f, false);
        assertEquals(ActorHullRules.Shape.BOX, hull.shape());
        assertEquals(10f, hull.halfX(), EPS);
        assertEquals(40f, hull.halfY(), EPS);
        assertEquals(40f, hull.radius(), EPS);
        assertEquals(40f, hull.height(), EPS);
    }

    @Test
    void meshExtentsRejectMissingData() {
        assertNull(ActorHullRules.fromMesh(ActorHullRules.Kind.NPC, 0f, 15f, 64f, 0f, 0f, 1f, false));
        assertNull(ActorHullRules.fromMesh(ActorHullRules.Kind.NPC, Float.NaN, 15f, 64f, 0f, 0f, 1f, false));
        assertNull(ActorHullRules.fromMesh(null, 15f, 15f, 64f, 0f, 0f, 1f, false));
    }

    @Test
    void npcRecordHullScalesBySexRaceValues() {
        EsmRace race = race(1.1f, 0.9f, 1.2f, 1.0f);
        ActorHullRules.Hull male = ActorHullRules.forNpc(npc(false), race, 1f);
        assertEquals(ActorHullRules.Kind.NPC, male.kind());
        assertEquals(ActorHullRules.Source.RECORD_FALLBACK, male.source());
        assertEquals(ActorHullRules.Shape.CYLINDER, male.shape());
        assertEquals(36f, male.radius(), EPS);
        assertEquals(140.8f, male.height(), EPS);

        ActorHullRules.Hull female = ActorHullRules.forNpc(npc(true), race, 2f);
        assertEquals(60f, female.radius(), EPS);
        assertEquals(230.4f, female.height(), EPS);
    }

    @Test
    void npcRecordHullFallsBackToBaseHull() {
        ActorHullRules.Hull hull = ActorHullRules.forNpc(npc(false), null, 0f);
        assertEquals(ActorHullRules.BASE_RADIUS, hull.radius(), EPS);
        assertEquals(ActorHullRules.BASE_HEIGHT, hull.height(), EPS);
        assertFalse(hull.beast());

        // Zero race numbers read as 1, like the record defaults.
        ActorHullRules.Hull zero = ActorHullRules.forNpc(npc(true), race(0f, 0f, 0f, 0f), 1f);
        assertEquals(ActorHullRules.BASE_RADIUS, zero.radius(), EPS);
        assertEquals(ActorHullRules.BASE_HEIGHT, zero.height(), EPS);
    }

    @Test
    void beastRaceFlagsHullButKeepsCylinder() {
        EsmRace race = race(1f, 1f, 1f, 1f);
        race.flags = EsmRace.FLAG_BEAST;
        ActorHullRules.Hull hull = ActorHullRules.forNpc(npc(false), race, 1f);
        assertTrue(hull.beast());
        assertEquals(ActorHullRules.Shape.CYLINDER, hull.shape());
    }

    @Test
    void playerHullUsesIdentitySex() {
        EsmRace race = race(1.1f, 0.9f, 1.2f, 1.0f);
        PlayerIdentity identity = new PlayerIdentity();
        identity.female = true;
        ActorHullRules.Hull hull = ActorHullRules.forPlayer(identity, race, 1f);
        assertEquals(ActorHullRules.Kind.PLAYER, hull.kind());
        assertEquals(30f, hull.radius(), EPS);
        assertEquals(115.2f, hull.height(), EPS);

        ActorHullRules.Hull bare = ActorHullRules.forPlayer(null, null, 1f);
        assertEquals(ActorHullRules.BASE_RADIUS, bare.radius(), EPS);
        assertEquals(ActorHullRules.BASE_HEIGHT, bare.height(), EPS);
    }

    @Test
    void creatureMeshHullScalesByRefAndCreatureScale() {
        EsmCreature creature = new EsmCreature();
        creature.scale = 2f;
        ActorHullRules.Hull hull = ActorHullRules.forCreature(creature, 1.5f,
            new float[] {10f, 10f, 20f}, null);
        assertEquals(ActorHullRules.Kind.CREATURE, hull.kind());
        assertEquals(ActorHullRules.Source.MESH_EXTENTS, hull.source());
        assertEquals(30f, hull.radius(), EPS);
        assertEquals(120f, hull.height(), EPS);
    }

    @Test
    void creatureWithoutMeshUsesUniformRecordHull() {
        EsmCreature creature = new EsmCreature();
        creature.scale = 0.5f;
        ActorHullRules.Hull hull = ActorHullRules.forCreature(creature, 1f, null, null);
        assertEquals(ActorHullRules.Source.RECORD_FALLBACK, hull.source());
        assertEquals(15f, hull.radius(), EPS);
        assertEquals(64f, hull.height(), EPS);

        // Bad mesh extents fall back instead of vanishing.
        ActorHullRules.Hull badMesh = ActorHullRules.forCreature(creature, 1f,
            new float[] {0f, 0f, 0f}, null);
        assertEquals(ActorHullRules.Source.RECORD_FALLBACK, badMesh.source());
        assertEquals(15f, badMesh.radius(), EPS);
    }

    @Test
    void meshCenterOffsetsScaleIntoHull() {
        // Box footprint (ratio 10/40), center (5, -8) at scale 2:
        // extents double and so do the offsets (actor.cpp:175-178 @ f4bec41).
        ActorHullRules.Hull hull = ActorHullRules.fromMesh(ActorHullRules.Kind.CREATURE,
            10f, 40f, 20f, 5f, -8f, 2f, false);
        assertEquals(ActorHullRules.Shape.BOX, hull.shape());
        assertEquals(20f, hull.halfX(), EPS);
        assertEquals(80f, hull.halfY(), EPS);
        assertEquals(10f, hull.centerX(), EPS);
        assertEquals(-16f, hull.centerY(), EPS);

        // An invalid scale reads as 1 for the center too.
        ActorHullRules.Hull unscaled = ActorHullRules.fromMesh(ActorHullRules.Kind.CREATURE,
            10f, 40f, 20f, 5f, -8f, 0f, false);
        assertEquals(5f, unscaled.centerX(), EPS);
        assertEquals(-8f, unscaled.centerY(), EPS);
    }

    @Test
    void offCenterNearSquareStaysBoxAndKeepsCenter() {
        ActorHullRules.Hull hull = ActorHullRules.fromMesh(ActorHullRules.Kind.NPC,
            15f, 15f, 64f, 1f, 0f, 1f, false);
        assertEquals(ActorHullRules.Shape.BOX, hull.shape());
        assertEquals(1f, hull.centerX(), EPS);
        assertEquals(0f, hull.centerY(), EPS);
    }

    @Test
    void centeredAndRecordHullsCarryZeroCenter() {
        // Zero-center regression: centered mesh and every record
        // fallback pose exactly as before this field existed.
        ActorHullRules.Hull mesh = ActorHullRules.fromMesh(ActorHullRules.Kind.NPC,
            15f, 15f, 64f, 0f, 0f, 2f, false);
        assertEquals(ActorHullRules.Shape.CYLINDER, mesh.shape());
        assertEquals(0f, mesh.centerX(), EPS);
        assertEquals(0f, mesh.centerY(), EPS);

        ActorHullRules.Hull npc = ActorHullRules.forNpc(npc(false), race(1.1f, 0.9f, 1.2f, 1.0f), 1f);
        assertEquals(0f, npc.centerX(), EPS);
        assertEquals(0f, npc.centerY(), EPS);

        EsmCreature creature = new EsmCreature();
        creature.scale = 0.5f;
        ActorHullRules.Hull fallback = ActorHullRules.forCreature(creature, 1f, null, null);
        assertEquals(0f, fallback.centerX(), EPS);
        assertEquals(0f, fallback.centerY(), EPS);
    }

    @Test
    void creatureMeshCenterScalesByRefAndCreatureScale() {
        // Uniform scale 1.5 * 2 = 3 over the mesh center (2, -3).
        EsmCreature creature = new EsmCreature();
        creature.scale = 2f;
        ActorHullRules.Hull hull = ActorHullRules.forCreature(creature, 1.5f,
            new float[] {10f, 40f, 20f}, new float[] {2f, -3f});
        assertEquals(ActorHullRules.Source.MESH_EXTENTS, hull.source());
        assertEquals(ActorHullRules.Shape.BOX, hull.shape());
        assertEquals(30f, hull.halfX(), EPS);
        assertEquals(6f, hull.centerX(), EPS);
        assertEquals(-9f, hull.centerY(), EPS);
    }

    @Test
    void nonFiniteCenterStaysBoxAndSanitizesToZero() {
        // The pick reads the raw center (NaN never equals zero, so
        // the near-square footprint stays a box); the stored offset
        // drops the NaN component but keeps the finite one.
        ActorHullRules.Hull hull = ActorHullRules.fromMesh(ActorHullRules.Kind.NPC,
            15f, 15f, 64f, Float.NaN, 5f, 1f, false);
        assertEquals(ActorHullRules.Shape.BOX, hull.shape());
        assertEquals(0f, hull.centerX(), EPS);
        assertEquals(5f, hull.centerY(), EPS);
    }
}
