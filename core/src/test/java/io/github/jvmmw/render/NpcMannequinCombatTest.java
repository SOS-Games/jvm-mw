package io.github.jvmmw.render;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.nif.KfFile;

import java.util.List;
import java.util.Map;
import java.util.Random;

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

    // spellcasting.cpp:95-97 @ f4bec41: splash radius is area times
    // ceil(units-per-foot)=22, so area 10 reaches 220 tes units:
    // (220,0,0) is on the edge, (221,0,0) is out, (100,200,100) has
    // squared length 60000 > 48400, (100,100,50) has 22500 < 48400.
    @Test
    void splashRangeBoundary() {
        assertEquals(220f, NpcMannequin.splashRadius(10), 0.0001f);
        assertTrue(NpcMannequin.inSplashRange(220f, 0f, 0f, 10));
        assertFalse(NpcMannequin.inSplashRange(221f, 0f, 0f, 10));
        assertFalse(NpcMannequin.inSplashRange(100f, 200f, 100f, 10));
        assertTrue(NpcMannequin.inSplashRange(100f, 100f, 50f, 10));
        assertTrue(NpcMannequin.inSplashRange(0f, 0f, 0f, 0));
        assertFalse(NpcMannequin.inSplashRange(1f, 0f, 0f, 0));
    }

    // aicombat.cpp:491 rotateActorOnAxis epsilons: 0.5 degrees ranged,
    // 3 degrees melee (the Java turnToward eps split).
    @Test
    void turnEpsilonSplit() {
        assertEquals(Math.toRadians(0.5), NpcMannequin.TURN_EPS, 1e-6);
        assertEquals(Math.toRadians(3.0), NpcMannequin.TURN_EPS_MELEE, 1e-6);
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

    /** A sustained hit loop must not keep restarting the flinch: the pose
     *  locks only while the flagged hit clip is still playing. */
    @Test
    void hitPoseLocksOnlyWhileFlinchPlays() {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        assertFalse(NpcMannequin.hitPoseLocked(actor));
        KfFile.IdleLoop flinch = new KfFile.IdleLoop();
        flinch.startTime = 10f;
        flinch.stopTime = 11f;
        flinch.time = 10.2f;
        actor.idle = flinch;
        actor.hitClip = true;
        assertTrue(NpcMannequin.hitPoseLocked(actor));
        flinch.time = 11f;
        assertFalse(NpcMannequin.hitPoseLocked(actor));
        actor.hitClip = false;
        flinch.time = 10.2f;
        assertFalse(NpcMannequin.hitPoseLocked(actor));
        actor.idle = null;
        actor.hitClip = true;
        assertFalse(NpcMannequin.hitPoseLocked(actor));
    }

    /** Enemy reach is the weapon stat times fCombatDistance, nothing added:
     *  the old code also added the 256-unit culling bound, so swings
     *  landed from several body lengths away. Bare hands use the NPC
     *  hand-to-hand factor (128 * 0.7460938 = 95.5, combat.cpp:597-599). */
    @Test
    void actorReachIsWeaponStatTimesCombatDistance() {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        assertEquals(95.5, NpcMannequin.actorReach(actor), 0.001);
        actor.weaponObj = new EsmObject();
        actor.weaponObj.weaponReach = 1.5f;
        assertEquals(192.0, NpcMannequin.actorReach(actor), 0.001);
        actor.creature = true;
        // combat.cpp:592-596 checks the weapon first, any kind.
        assertEquals(192.0, NpcMannequin.actorReach(actor), 0.001);
        actor.weaponObj = null;
        assertEquals(128.0, NpcMannequin.actorReach(actor), 0.001);
    }

    /** After a movement cancel clears specialIdle, a finished one-shot must
     *  hand over to a base clip; left stale, its time runs into the death,
     *  knockdown, and swim groups that follow it in the file. */
    @Test
    void finishedOneShotNeedsBaseClip() {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        assertFalse(NpcMannequin.needsBaseClip(actor));
        KfFile.IdleLoop hit = new KfFile.IdleLoop();
        hit.startTime = 100f;
        hit.stopTime = 101f;
        hit.loopStart = 100f;
        hit.loopStop = Float.MAX_VALUE;
        hit.time = 100.5f;
        actor.idle = hit;
        assertFalse(NpcMannequin.needsBaseClip(actor));
        hit.time = 101f;
        assertTrue(NpcMannequin.needsBaseClip(actor));
        actor.specialIdle = true;
        assertFalse(NpcMannequin.needsBaseClip(actor));
        actor.specialIdle = false;
        hit.loopStop = 101f;
        assertFalse(NpcMannequin.needsBaseClip(actor));
    }

    /** Seeded actor store: gold folds to gold_001, corpse projection drops
     *  gold, and two sword entries wear independently (Phase 8 per-unit). */
    @Test
    void seededStoreFoldsGoldAndWearsPerUnit() {
        EsmObject sword = new EsmObject();
        sword.id = "iron sword";
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.weaponHealth = 100;
        EsmObject gold = new EsmObject();
        gold.id = "gold_005";
        gold.rec = "MISC";
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.objects = Map.of("iron sword", sword, "gold_005", gold);
        cell.levi = Map.of();
        cell.enchants = Map.of();
        EsmNpc npc = new EsmNpc();
        npc.id = "guard";
        npc.inventory.add("iron sword");
        npc.inventory.add("gold_005");
        npc.inventoryCounts.put("iron sword", 2);
        npc.inventoryCounts.put("gold_005", 3);
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        NpcMannequin.seedActorStore(actor.store,
            NpcMannequin.resolveInventory(npc, cell, new Random(1)), npc, cell);
        actor.storeSeeded = true;
        assertEquals(2, actor.store.count("iron sword"));
        assertEquals(3, actor.store.count("gold_001"));
        assertEquals(0, actor.store.count("gold_005"));
        List<EsmObject.ContItem> loot = NpcMannequin.corpseContents(actor);
        assertEquals(1, loot.size());
        assertEquals("iron sword", loot.get(0).item);
        assertEquals(2, loot.get(0).count);
        ItemUnit first = actor.store.search("iron sword");
        first.setCharge(7);
        actor.store.add(new ItemUnit("iron sword", sword, 1), 1, null);
        assertEquals(7, first.getCharge());
        int fresh = 0;
        for (ItemUnit entry : actor.store.liveEntries()) {
            if (entry.recordId.equals("iron sword") && entry.getCharge() == -1) {
                fresh++;
            }
        }
        assertEquals(1, fresh);
    }

    /** Re-dressing uses the worn set exactly: unequipping starter clothing
     *  must not bring it back from the template outfit. */
    @Test
    void avatarDressingIsExactlyTheWornSet() {
        assertEquals(List.of("common shirt", "iron cuirass"),
            NpcMannequin.avatarDressingIds(List.of("Common Shirt", "iron cuirass", "IRON CUIRASS")));
        assertEquals(List.of(), NpcMannequin.avatarDressingIds(List.of()));
        assertEquals(List.of(), NpcMannequin.avatarDressingIds(null));
    }

    // Aggro disposition pull (mechanicsmanagerimp.cpp:1864-1909 @
    // f4bec41): the wired callback replaces the inline derived math.
    // Distance 0 gives fight-distance bias 20 - 0 = 20; fight 85.
    // Callback 0: bias (50-0)*0.2 = 10, 85+20+10 = 115 >= 100, aggressive.
    // Callback 100: bias (50-100)*0.2 = -10, 85+20-10 = 95, not aggressive.
    @Test
    void actorIsAggressiveUsesDerivedDispositionCallback() {
        EsmNpc rec = new EsmNpc();
        rec.aiFight = 85;
        rec.disposition = 50;
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(null, null, Map.of());
        actor.npcRecord = rec;
        NpcMannequin m = new NpcMannequin(null);
        m.setDerivedDispositionFn(n -> 0);
        assertTrue(m.actorIsAggressive(actor, 0f));
        m.setDerivedDispositionFn(n -> 100);
        assertFalse(m.actorIsAggressive(actor, 0f));
    }

    // Null callback falls back to the inline neutral-terms call:
    // derived = 50 + 0.5*(personality 40 - 50) = 45, bias
    // (50-45)*0.2 = 1.0, 85+20+1 = 106 >= 100, aggressive.
    @Test
    void actorIsAggressiveNullCallbackFallsBackToInlineMath() {
        EsmNpc rec = new EsmNpc();
        rec.aiFight = 85;
        rec.disposition = 50;
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(null, null, Map.of());
        actor.npcRecord = rec;
        NpcMannequin m = new NpcMannequin(null);
        assertTrue(m.actorIsAggressive(actor, 0f));
    }

    // Creatures never consult the callback: fight comes from the
    // creature record (AIDT) and there is no disposition bias. An
    // explicit AIDT fight of 0 stays passive: distance bias 20 alone
    // cannot reach 100. (No-AIDT records default to fight 90 upstream,
    // loadcrea.cpp:30-31 @ f4bec41.)
    @Test
    void actorIsAggressiveCreatureIgnoresCallback() {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(null, null, Map.of());
        actor.creature = true;
        actor.creaRecord = new io.github.jvmmw.esm.EsmCreature();
        actor.creaRecord.aiFight = 0;
        actor.creaRecord.hasAidData = true;
        NpcMannequin m = new NpcMannequin(null);
        m.setDerivedDispositionFn(n -> 0);
        assertFalse(m.actorIsAggressive(actor, 0f));
    }
}
