package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmRace;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Race/sex body selection and absent-data fallback for the player avatar. */
class PlayerBodyRulesTest {

    private static PlayerIdentity identity(String raceId, boolean female, String headId, String hairId) {
        PlayerIdentity identity = new PlayerIdentity();
        identity.raceId = raceId;
        identity.female = female;
        identity.headId = headId;
        identity.hairId = hairId;
        return identity;
    }

    private static EsmBodyPart part(String id, String race, int part, boolean female) {
        EsmBodyPart body = new EsmBodyPart();
        body.id = id;
        body.race = race;
        body.model = "meshes/" + id + ".nif";
        body.part = part;
        body.type = EsmBodyPart.MT_SKIN;
        body.flags = female ? EsmBodyPart.BPF_FEMALE : 0;
        return body;
    }

    // Absent data selects nothing, so the builder keeps today's
    // heuristic template pick (mechanicsmanagerimp.cpp:426-447
    // @ f4bec41 writes a race before any identity build happens).
    @Test
    void absentIdentityFallsBack() {
        assertFalse(PlayerBodyRules.useIdentity(null));
        assertFalse(PlayerBodyRules.useIdentity(identity(null, false, "", "")));
        assertFalse(PlayerBodyRules.useIdentity(identity("", true, "head", "hair")));
        assertNull(PlayerBodyRules.select(null));
        assertNull(PlayerBodyRules.select(identity("", false, "", "")));
        assertEquals("", PlayerBodyRules.cloneKey((PlayerBodyRules.Selection) null));
        assertEquals("", PlayerBodyRules.cloneKey(identity(null, false, "", "")));
    }

    // A chosen race gates the identity path; sex/head/hair ride
    // along normalized (race lowercased, null ids emptied).
    @Test
    void chosenIdentitySelects() {
        PlayerIdentity identity = identity("Nord", true, "HeadNordF", null);
        assertTrue(PlayerBodyRules.useIdentity(identity));
        PlayerBodyRules.Selection selection = PlayerBodyRules.select(identity);
        assertEquals("nord", selection.raceId());
        assertTrue(selection.female());
        assertEquals("HeadNordF", selection.headId());
        assertEquals("", selection.hairId());
    }

    // The clone key is the (race, flags) pair upstream caches body
    // parts under (npcanimation.cpp:1158-1173 @ f4bec41), extended
    // with head/hair: same body keys alike across id casing, any
    // chosen-field change keys differently.
    @Test
    void cloneKeyNormalizesAndDistinguishes() {
        String base = PlayerBodyRules.cloneKey(identity("Dunmer", false, "HeadA", "HairA"));
        assertEquals(base, PlayerBodyRules.cloneKey(identity("dunmer", false, "heada", "haira")));
        assertFalse(base.equals(PlayerBodyRules.cloneKey(identity("dunmer", true, "HeadA", "HairA"))));
        assertFalse(base.equals(PlayerBodyRules.cloneKey(identity("dunmer", false, "HeadB", "HairA"))));
        assertFalse(base.equals(PlayerBodyRules.cloneKey(identity("dunmer", false, "HeadA", "HairB"))));
        assertFalse(base.equals(PlayerBodyRules.cloneKey(identity("nord", false, "HeadA", "HairA"))));
        assertEquals("dunmer|male|heada|haira", base);
        // Directly built selections key alike: race lowercased here
        // too, and null fields read as unchosen instead of throwing.
        assertEquals(base, PlayerBodyRules.cloneKey(
            new PlayerBodyRules.Selection("DUNMER", false, "HEADA", "HAIRA")));
        assertEquals("|male||", PlayerBodyRules.cloneKey(
            new PlayerBodyRules.Selection(null, false, null, null)));
    }

    // Unchosen head/hair keep the fallback template's ids, the
    // precedence setPlayerRace applies when writing the record
    // (mechanicsmanagerimp.cpp:436-437 @ f4bec41).
    @Test
    void chosenPartIdFallsBack() {
        assertEquals("chosen", PlayerBodyRules.chosenPartId("chosen", "fallback"));
        assertEquals("fallback", PlayerBodyRules.chosenPartId("", "fallback"));
        assertEquals("fallback", PlayerBodyRules.chosenPartId(null, "fallback"));
        assertEquals("", PlayerBodyRules.chosenPartId(null, null));
    }

    // Same-gender skins win for both sexes; a female body with no
    // female part takes the male part, never the reverse
    // (npcanimation.cpp:1255-1278 @ f4bec41 male fallback, split
    // at :1276-1278). Order does not matter: the male part listed
    // first must still lose to the later female part.
    @Test
    void racialSkinsGenderPreferenceAndFallback() {
        List<EsmBodyPart> bodies = List.of(
            part("b_n_chest_m", "nord", EsmBodyPart.MP_CHEST, false),
            part("b_n_chest_f", "nord", EsmBodyPart.MP_CHEST, true),
            part("b_n_neck_m", "Nord", EsmBodyPart.MP_NECK, false));
        Map<Integer, EsmBodyPart> female = PlayerBodyRules.racialSkins(bodies, "nord", true);
        assertEquals("b_n_chest_f", female.get(EsmBodyPart.MP_CHEST).id);
        assertEquals("b_n_neck_m", female.get(EsmBodyPart.MP_NECK).id);
        Map<Integer, EsmBodyPart> male = PlayerBodyRules.racialSkins(bodies, "NORD", false);
        assertEquals("b_n_chest_m", male.get(EsmBodyPart.MP_CHEST).id);
        assertEquals("b_n_neck_m", male.get(EsmBodyPart.MP_NECK).id);
    }

    // Only playable skin parts of the chosen race count, and
    // first-person, vampire, head, and hair parts never enter the
    // skin map (npcanimation.cpp:1200-1253 @ f4bec41 skips
    // not-playable/non-skin/wrong-view; head/hair ride the record
    // at :473-488). Race compares case-insensitively.
    @Test
    void racialSkinsFilters() {
        EsmBodyPart notPlayable = part("b_n_groin_np", "nord", EsmBodyPart.MP_GROIN, false);
        notPlayable.flags |= EsmBodyPart.BPF_NOT_PLAYABLE;
        EsmBodyPart clothing = part("b_n_hand_c", "nord", EsmBodyPart.MP_HAND, false);
        clothing.type = EsmBodyPart.MT_CLOTHING;
        EsmBodyPart firstPerson = part("b_n_wrist_m1st", "nord", EsmBodyPart.MP_WRIST, false);
        EsmBodyPart vampire = part("b_n_foot_v", "nord", EsmBodyPart.MP_FOOT, false);
        vampire.vampire = 1;
        EsmBodyPart otherRace = part("b_d_ankle_m", "dunmer", EsmBodyPart.MP_ANKLE, false);
        List<EsmBodyPart> bodies = List.of(
            part("b_n_head_m", "nord", EsmBodyPart.MP_HEAD, false),
            part("b_n_hair_m", "nord", EsmBodyPart.MP_HAIR, false),
            notPlayable, clothing, firstPerson, vampire, otherRace,
            part("b_n_knee_m", "nord", EsmBodyPart.MP_KNEE, false));
        Map<Integer, EsmBodyPart> skins = PlayerBodyRules.racialSkins(bodies, "nord", false);
        assertEquals(1, skins.size());
        assertEquals("b_n_knee_m", skins.get(EsmBodyPart.MP_KNEE).id);
        assertTrue(PlayerBodyRules.racialSkins(null, "nord", false).isEmpty());
        assertTrue(PlayerBodyRules.racialSkins(bodies, null, false).isEmpty());
        assertTrue(PlayerBodyRules.racialSkins(bodies, "", false).isEmpty());
        assertTrue(PlayerBodyRules.racialSkins(List.of(), "nord", false).isEmpty());
    }

    // Skeleton family: beast races ignore sex, other races split
    // by sex, a missing race record splits by sex alone (the
    // default skeleton pick the mannequin ships).
    @Test
    void skeletonKinds() {
        EsmRace beast = new EsmRace();
        beast.flags = EsmRace.FLAG_BEAST;
        EsmRace plain = new EsmRace();
        assertEquals(PlayerBodyRules.SkeletonKind.BEAST, PlayerBodyRules.skeletonKind(beast, true));
        assertEquals(PlayerBodyRules.SkeletonKind.BEAST, PlayerBodyRules.skeletonKind(beast, false));
        assertEquals(PlayerBodyRules.SkeletonKind.FEMALE, PlayerBodyRules.skeletonKind(plain, true));
        assertEquals(PlayerBodyRules.SkeletonKind.MALE, PlayerBodyRules.skeletonKind(plain, false));
        assertEquals(PlayerBodyRules.SkeletonKind.FEMALE, PlayerBodyRules.skeletonKind(null, true));
        assertEquals(PlayerBodyRules.SkeletonKind.MALE, PlayerBodyRules.skeletonKind(null, false));
        assertEquals("meshes/base_animkna.nif",
            PlayerBodyRules.skeletonBasePath(PlayerBodyRules.SkeletonKind.BEAST));
        assertEquals("meshes/base_anim_female.nif",
            PlayerBodyRules.skeletonBasePath(PlayerBodyRules.SkeletonKind.FEMALE));
        assertEquals("meshes/base_anim.nif",
            PlayerBodyRules.skeletonBasePath(PlayerBodyRules.SkeletonKind.MALE));
        assertEquals("meshes/base_anim.nif", PlayerBodyRules.skeletonBasePath(null));
    }
}
