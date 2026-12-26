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
        // Werewolf race takes the wolf first-person skin ahead of
        // beast and sex (actorutil.cpp:23-24 @ f4bec41), even with a
        // beast-flagged race record and a female record.
        EsmRace werewolf = new EsmRace();
        werewolf.flags = EsmRace.FLAG_BEAST;
        races.put("werewolf", werewolf);
        EsmNpc wolfNpc = npc(true);
        wolfNpc.race = "Werewolf";
        assertEquals("meshes/wolf/skin.1st.nif",
            NpcMannequin.firstPersonSkeletonPath(wolfNpc, cell));
    }

    // Werewolf third-person skeleton and head/hair parts
    // (actorutil.cpp:12-13, npcanimation.cpp:468-469 @ f4bec41;
    // wolfskin meshes/wolf/skin.nif, settings-default.cfg:1111):
    // the werewolf race record takes the wolf skin ahead of the
    // beast skeleton, head/hair resolve by bodypart id, and absent
    // parts or cells select nothing so the caller keeps the
    // record head/hair.
    @Test
    void werewolfSkeletonAndPartMeshes() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        Map<String, EsmRace> races = new LinkedHashMap<>();
        EsmRace werewolf = new EsmRace();
        werewolf.flags = EsmRace.FLAG_BEAST;
        races.put("werewolf", werewolf);
        cell.races = races;
        EsmNpc wolfNpc = npc(false);
        wolfNpc.race = "werewolf";
        assertEquals("meshes/wolf/skin.nif",
            NpcMannequin.defaultSkeletonPath(wolfNpc, cell));

        Map<String, EsmBodyPart> bodies = new LinkedHashMap<>();
        EsmBodyPart head = new EsmBodyPart();
        head.id = "WerewolfHead";
        head.model = "wolf/head.nif";
        bodies.put("werewolfhead", head);
        cell.bodies = bodies;
        assertEquals("meshes/wolf/head.nif", NpcMannequin.werewolfHeadMesh(cell));
        assertEquals("", NpcMannequin.werewolfHairMesh(cell));
        assertEquals("", NpcMannequin.werewolfHeadMesh(null));
        EsmFile.LoadedCell noBodies = new EsmFile.LoadedCell();
        noBodies.bodies = null;
        assertEquals("", NpcMannequin.werewolfHeadMesh(noBodies));
        assertEquals("", NpcMannequin.werewolfHairMesh(noBodies));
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

    private static EsmBodyPart vampPart(String id, String race, int part, int type,
                                        boolean female, String model) {
        EsmBodyPart body = new EsmBodyPart();
        body.id = id;
        body.race = race;
        body.part = part;
        body.type = type;
        body.vampire = 1;
        body.flags = female ? EsmBodyPart.BPF_FEMALE : 0;
        body.model = model;
        return body;
    }

    // Vampire head pick (npcanimation.cpp:63-78 @ f4bec41): only the
    // vampire-flagged skin head part of the record race and sex
    // counts; normal heads, clothing parts, and non-head parts are
    // skipped, and a race with no vampire head selects nothing so
    // the caller keeps the normal head mesh.
    @Test
    void vampireHeadMeshSelection() {
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        Map<String, EsmBodyPart> bodies = new LinkedHashMap<>();
        EsmBodyPart normal = skin("b_n_head_m", "nord", EsmBodyPart.MP_HEAD,
            false, false, "heads/nord_m.nif");
        bodies.put(normal.id.toLowerCase(java.util.Locale.ROOT), normal);
        EsmBodyPart clothing = vampPart("b_n_head_vc", "nord", EsmBodyPart.MP_HEAD,
            EsmBodyPart.MT_CLOTHING, false, "heads/nord_vc.nif");
        bodies.put(clothing.id, clothing);
        EsmBodyPart chest = vampPart("b_n_chest_v", "nord", EsmBodyPart.MP_CHEST,
            EsmBodyPart.MT_SKIN, false, "heads/nord_chest_v.nif");
        bodies.put(chest.id, chest);
        EsmBodyPart nordMale = vampPart("b_n_head_vm", "nord", EsmBodyPart.MP_HEAD,
            EsmBodyPart.MT_SKIN, false, "heads/Nord_VM.nif");
        bodies.put(nordMale.id, nordMale);
        EsmBodyPart nordFemale = vampPart("b_n_head_vf", "nord", EsmBodyPart.MP_HEAD,
            EsmBodyPart.MT_SKIN, true, "heads/nord_vf.nif");
        bodies.put(nordFemale.id, nordFemale);
        EsmBodyPart dunmerMale = vampPart("b_d_head_vm", "dunmer", EsmBodyPart.MP_HEAD,
            EsmBodyPart.MT_SKIN, false, "heads/dunmer_vm.nif");
        bodies.put(dunmerMale.id, dunmerMale);
        cell.bodies = bodies;

        EsmNpc nordUpper = npc(false);
        nordUpper.race = "NORD";
        assertEquals("meshes/heads/nord_vm.nif", NpcMannequin.vampireHeadMesh(cell, nordUpper));
        EsmNpc nordFemaleNpc = npc(true);
        nordFemaleNpc.race = "nord";
        assertEquals("meshes/heads/nord_vf.nif",
            NpcMannequin.vampireHeadMesh(cell, nordFemaleNpc));
        EsmNpc dunmerNpc = npc(false);
        dunmerNpc.race = "Dunmer";
        assertEquals("meshes/heads/dunmer_vm.nif",
            NpcMannequin.vampireHeadMesh(cell, dunmerNpc));
        EsmNpc orcNpc = npc(false);
        orcNpc.race = "orc";
        assertEquals("", NpcMannequin.vampireHeadMesh(cell, orcNpc));
        assertEquals("", NpcMannequin.vampireHeadMesh(null, nordUpper));
        assertEquals("", NpcMannequin.vampireHeadMesh(cell, null));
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
