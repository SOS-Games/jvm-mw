package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmRace;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * First-person pure seams (npcanimation.cpp, actorutil.cpp,
 * weapontype.cpp @ f4bec41): skeleton paths, weapon attach bone,
 * worn candidate choice, and FP skin selection.
 */
class FirstPersonAvatarTest {

    private static EsmNpc npc(boolean female) {
        EsmNpc npc = new EsmNpc();
        npc.race = "TestRace";
        npc.flags = female ? EsmNpc.FLAG_FEMALE : 0;
        return npc;
    }

    private static EsmBodyPart skin(String id, String race, int part, boolean female,
                                    boolean firstPerson, String model) {
        EsmBodyPart body = new EsmBodyPart();
        body.id = id;
        body.race = race;
        body.part = part;
        body.type = EsmBodyPart.MT_SKIN;
        body.flags = female ? EsmBodyPart.BPF_FEMALE : 0;
        body.model = model;
        if (firstPerson) {
            body.id = id + ".1st";
        }
        return body;
    }

    @Test
    void skeletonPaths() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        Map<String, EsmRace> races = new LinkedHashMap<>();
        EsmRace beast = new EsmRace();
        beast.flags = EsmRace.FLAG_BEAST;
        races.put("beastrace", beast);
        cell.races = races;

        assertEquals("meshes/xbase_anim.1st.nif",
            NpcMannequin.firstPersonSkeletonPath(npc(false), cell));
        assertEquals("meshes/base_anim_female.1st.nif",
            NpcMannequin.firstPersonSkeletonPath(npc(true), cell));
        EsmNpc beastNpc = npc(false);
        beastNpc.race = "BeastRace";
        assertEquals("meshes/base_animkna.1st.nif",
            NpcMannequin.firstPersonSkeletonPath(beastNpc, cell));
    }

    @Test
    void weaponAttachBoneRows() {
        assertEquals("Weapon Bone Left", NpcMannequin.weaponAttachBone(9));
        assertEquals("Weapon Bone", NpcMannequin.weaponAttachBone(10));
        assertEquals("Weapon Bone", NpcMannequin.weaponAttachBone(11));
        assertEquals("Weapon Bone", NpcMannequin.weaponAttachBone(1));
    }

    @Test
    void wornCandidateRows() {
        Map<String, EsmBodyPart> bodies = new LinkedHashMap<>();
        bodies.put("shirt.1st", skin("shirt", "TestRace", EsmBodyPart.MP_CHEST,
            false, true, "m"));
        assertEquals("shirt.1st", NpcMannequin.firstPersonWornCandidate(
            "shirt", NpcMannequin.PRT_CUIRASS, bodies));
        assertNull(NpcMannequin.firstPersonWornCandidate(
            "pants", NpcMannequin.PRT_CUIRASS, bodies));
        assertEquals("shirt", NpcMannequin.firstPersonWornCandidate(
            "shirt", NpcMannequin.PRT_RHAND, Map.of()));
        assertNull(NpcMannequin.firstPersonWornCandidate(
            "", NpcMannequin.PRT_RHAND, bodies));
        assertNull(NpcMannequin.firstPersonWornCandidate(
            null, NpcMannequin.PRT_RHAND, bodies));
    }

    @Test
    void firstPersonSkinSelection() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        Map<String, EsmBodyPart> bodies = new LinkedHashMap<>();
        EsmBodyPart chest3p = skin("chest_m", "TestRace", EsmBodyPart.MP_CHEST,
            false, false, "chest.nif");
        EsmBodyPart chest1st = skin("chest_m", "TestRace", EsmBodyPart.MP_CHEST,
            false, true, "chest1st.nif");
        EsmBodyPart fore3p = skin("fore_m", "TestRace", EsmBodyPart.MP_FOREARM,
            false, false, "fore.nif");
        bodies.put("chest_m", chest3p);
        bodies.put("chest_m.1st", chest1st);
        bodies.put("fore_m", fore3p);
        cell.bodies = bodies;

        EsmBodyPart[] fp = NpcMannequin.racialSkin(npc(false), cell, true);
        assertSame(chest1st, fp[NpcMannequin.PRT_CUIRASS]);
        assertSame(fore3p, fp[NpcMannequin.PRT_RFOREARM]);
        assertNull(fp[NpcMannequin.PRT_RUPPERARM]);

        EsmBodyPart[] tp = NpcMannequin.racialSkin(npc(false), cell, false);
        assertSame(chest3p, tp[NpcMannequin.PRT_CUIRASS]);
        assertSame(fore3p, tp[NpcMannequin.PRT_RFOREARM]);
    }

    @Test
    void firstPersonFlagDefaultsOffAndCloneCarries() {
        SceneNode root = new SceneNode();
        assertFalse(root.firstPerson);
        root.firstPerson = true;
        SceneNode child = new SceneNode();
        child.firstPerson = true;
        root.addChild(child);

        SceneNode clone = NpcMannequin.cloneTree(root);
        assertTrue(clone.firstPerson);
        assertEquals(1, clone.children.size());
        assertTrue(clone.children.get(0).firstPerson);
        assertSame(clone, clone.children.get(0).parent);

        SceneNode plain = new SceneNode();
        plain.addChild(new SceneNode());
        SceneNode plainClone = NpcMannequin.cloneTree(plain);
        assertFalse(plainClone.firstPerson);
        assertFalse(plainClone.children.get(0).firstPerson);
    }
}
