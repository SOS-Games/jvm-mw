package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;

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

    private static EsmEffect effect(int effectId, int range, int magnMin, int magnMax) {
        return new EsmEffect(effectId, -1, -1, range, 0, 0, magnMin, magnMax);
    }

    private static EsmSpell spell(int type, EsmEffect... lines) {
        EsmSpell spell = new EsmSpell();
        spell.type = type;
        spell.effects.addAll(List.of(lines));
        return spell;
    }

    // Build-time vampire decision (npcanimation.cpp:225-235 and
    // :489-491 @ f4bec41): only a permanent spell-store grant with a
    // self-range Vampirism line of positive magnitude counts, so a
    // plain spell, a power, a target-range line, a zero magnitude,
    // and unrelated effects all keep the normal head. Spell ids
    // match the lowercase cell map case-insensitively; unknown ids
    // and the werewolf race never count (werewolf type wins upstream).
    @Test
    void vampireNpcGrantDecision() {
        Map<String, EsmSpell> spells = Map.of(
            "vampire attributes", spell(EsmSpell.TYPE_ABILITY,
                effect(MagicRules.EFFECT_VAMPIRISM, 0, 100, 100)),
            "vampire touch", spell(EsmSpell.TYPE_SPELL,
                effect(MagicRules.EFFECT_VAMPIRISM, 0, 100, 100)),
            "vampire power", spell(EsmSpell.TYPE_POWER,
                effect(MagicRules.EFFECT_VAMPIRISM, 0, 100, 100)),
            "vampire target", spell(EsmSpell.TYPE_ABILITY,
                effect(MagicRules.EFFECT_VAMPIRISM, 2, 100, 100)),
            "vampire zero", spell(EsmSpell.TYPE_ABILITY,
                effect(MagicRules.EFFECT_VAMPIRISM, 0, 0, 0)),
            "sun damage only", spell(EsmSpell.TYPE_ABILITY,
                effect(MagicRules.EFFECT_SUN_DAMAGE, 0, 100, 100)));
        assertTrue(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire attributes"), spells));
        assertTrue(PlayerBodyRules.isVampireNpc("Dunmer",
            List.of("VAMPIRE ATTRIBUTES"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire touch"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire power"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire target"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire zero"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("sun damage only"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire immunities"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("werewolf",
            List.of("vampire attributes"), spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer", null, spells));
        assertFalse(PlayerBodyRules.isVampireNpc("dunmer",
            List.of("vampire attributes"), null));
        assertFalse(PlayerBodyRules.isVampireNpc(null, List.of(), spells));
    }

    // Build-time werewolf decision (npcanimation.cpp:671 @ f4bec41
    // picks race "werewolf" for the werewolf form, and :231-232
    // makes werewolf win over vampire): only the exact werewolf
    // race id, case-insensitively, counts. Null, empty, suffixed,
    // and spaced ids select nothing (fail-open to the normal body),
    // and the werewolf race never counts as vampire either.
    @Test
    void werewolfNpcDecision() {
        assertTrue(PlayerBodyRules.isWerewolfNpc("werewolf"));
        assertTrue(PlayerBodyRules.isWerewolfNpc("Werewolf"));
        assertTrue(PlayerBodyRules.isWerewolfNpc("WEREWOLF"));
        assertFalse(PlayerBodyRules.isWerewolfNpc("nord"));
        assertFalse(PlayerBodyRules.isWerewolfNpc("werewolves"));
        assertFalse(PlayerBodyRules.isWerewolfNpc("werewolf "));
        assertFalse(PlayerBodyRules.isWerewolfNpc(""));
        assertFalse(PlayerBodyRules.isWerewolfNpc(null));
        Map<String, EsmSpell> spells = Map.of(
            "vampire attributes", spell(EsmSpell.TYPE_ABILITY,
                effect(MagicRules.EFFECT_VAMPIRISM, 0, 100, 100)));
        assertFalse(PlayerBodyRules.isVampireNpc("WEREWOLF",
            List.of("vampire attributes"), spells));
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
