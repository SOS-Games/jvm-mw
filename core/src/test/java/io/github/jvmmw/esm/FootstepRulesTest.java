package io.github.jvmmw.esm;

import io.github.jvmmw.nif.KfFile;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Footstep resolution against the upstream rules (@ f4bec41):
 * {@code soundgen:} text-key parsing with optional volume/pitch
 * tokens (character.cpp:1025-1048), NPC ground-condition and boots
 * weight-class selection (npc.cpp:71-85, 1184-1241), creature
 * SOUND_GEN tiers (creature.cpp:621-676, 710-750), NPC landing ids
 * (character.cpp:2276-2288), and the positional gain curve over the
 * SOUN row ranges. There is no terrain-material input anywhere:
 * the surface inputs are the ground-condition flags. Boots weights
 * are hand-computed from SkillRules: boots class weight 20, light
 * at or below 20*0.5986213+0.0005 = 11.9725, medium at or below
 * 20*0.9+0.0005 = 18.0005, heavy above.
 */
class FootstepRulesTest {

    private static EsmObject boots(float weight) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.id = "test boots";
        obj.armorType = EsmObject.ARMO_BOOTS;
        obj.weight = weight;
        return obj;
    }

    private static String npc(String name, boolean flying, boolean swimming, boolean waterSurface,
                              boolean onGround, boolean werewolf, boolean stanceRun,
                              boolean weaponTypeNone, EsmObject boots) {
        return FootstepRules.resolveNpcSound(name, flying, swimming, waterSurface, onGround,
            werewolf, stanceRun, weaponTypeNone, boots);
    }

    /** Grounded, dry, human, barefoot unless boots say otherwise. */
    private static String grounded(String name, EsmObject boots) {
        return npc(name, false, false, false, true, false, false, true, boots);
    }

    @Test
    void parseSoundGenKeyReadsNameVolumePitch() {
        FootstepRules.SoundGenKey plain = FootstepRules.parseSoundGenKey("soundgen: left");
        assertEquals("left", plain.name());
        assertEquals(1.0f, plain.volume(), 1e-6);
        assertEquals(1.0f, plain.pitch(), 1e-6);
        assertFalse(plain.silent());

        FootstepRules.SoundGenKey modded = FootstepRules.parseSoundGenKey("soundgen: right 0.5 1.2");
        assertEquals("right", modded.name());
        assertEquals(0.5f, modded.volume(), 1e-6);
        assertEquals(1.2f, modded.pitch(), 1e-6);

        // Unparseable volume falls back to 1 (toNumeric default);
        // the pitch token still parses. Extra tokens are ignored.
        FootstepRules.SoundGenKey gap = FootstepRules.parseSoundGenKey("soundgen: left bogus 2");
        assertEquals(1.0f, gap.volume(), 1e-6);
        assertEquals(2.0f, gap.pitch(), 1e-6);
        FootstepRules.SoundGenKey extra = FootstepRules.parseSoundGenKey("soundgen: moan 0.1 0.9 trailing");
        assertEquals("moan", extra.name());
        assertEquals(0.1f, extra.volume(), 1e-6);
        assertEquals(0.9f, extra.pitch(), 1e-6);

        FootstepRules.SoundGenKey volumeOnly = FootstepRules.parseSoundGenKey("soundgen: left 0.25");
        assertEquals(0.25f, volumeOnly.volume(), 1e-6);
        assertEquals(1.0f, volumeOnly.pitch(), 1e-6);
    }

    @Test
    void parseSoundGenKeyRejectsNonSoundgenKeys() {
        assertTrue(FootstepRules.parseSoundGenKey("sound: some sound").silent());
        assertTrue(FootstepRules.parseSoundGenKey("walkforward: start").silent());
        assertTrue(FootstepRules.parseSoundGenKey("soundgen:left").silent());
        assertTrue(FootstepRules.parseSoundGenKey("soundgen: ").silent());
        assertTrue(FootstepRules.parseSoundGenKey("").silent());
        assertTrue(FootstepRules.parseSoundGenKey(null).silent());
    }

    @Test
    void crossedSoundGenKeysFiresWindowLikeKfSoundDispatch() {
        List<KfFile.TextKey> keys = List.of(
            new KfFile.TextKey(0.1f, "soundgen: left"),
            new KfFile.TextKey(0.2f, "walkforward: start"),
            new KfFile.TextKey(0.3f, "soundgen: right 0.5"),
            new KfFile.TextKey(0.4f, "sound: bow loose"));
        // (from, to]: the stride at exactly `from` already fired last step.
        List<FootstepRules.SoundGenKey> crossed = FootstepRules.crossedSoundGenKeys(keys, 0.1f, 0.35f);
        assertEquals(1, crossed.size());
        assertEquals("right", crossed.get(0).name());
        assertEquals(0.5f, crossed.get(0).volume(), 1e-6);

        List<FootstepRules.SoundGenKey> first = FootstepRules.crossedSoundGenKeys(keys, 0.05f, 0.1f);
        assertEquals(1, first.size());
        assertEquals("left", first.get(0).name());

        assertTrue(FootstepRules.crossedSoundGenKeys(keys, 0.2f, 0.2f).isEmpty());
        assertTrue(FootstepRules.crossedSoundGenKeys(keys, 0.3f, 0.1f).isEmpty());
        assertTrue(FootstepRules.crossedSoundGenKeys(null, 0f, 1f).isEmpty());
    }

    @Test
    void npcBareAndBootsWeightClassesOnGround() {
        // No boots slot (or a non-armor piece there) plays bare.
        assertEquals("FootBareLeft", grounded("left", null));
        assertEquals("FootBareRight", grounded("right", null));
        EsmObject clothShoes = boots(3f);
        clothShoes.rec = "CLOT";
        assertEquals("FootBareLeft", grounded("left", clothShoes));

        // Boots class weight 20: 5 <= 11.9725 light, 15 <= 18.0005
        // medium, 25 heavy (SkillRules.armorSkill thresholds).
        assertEquals("footLightLeft", grounded("left", boots(5f)));
        assertEquals("footLightRight", grounded("right", boots(5f)));
        assertEquals("FootMedLeft", grounded("left", boots(15f)));
        assertEquals("FootMedRight", grounded("right", boots(15f)));
        assertEquals("footHeavyLeft", grounded("left", boots(25f)));
        assertEquals("footHeavyRight", grounded("right", boots(25f)));

        // An armor piece the weight table cannot classify reads
        // unarmored in SkillRules and falls through upstream's
        // missing else branch: silence, not bare.
        EsmObject oddBoots = boots(5f);
        oddBoots.armorType = -1;
        assertEquals("", grounded("left", oddBoots));
    }

    @Test
    void npcGroundConditionPriorityFlyingSwimmingWaterGround() {
        // Priority is upstream's if-order (npc.cpp:1189-1196): flying
        // silences, then swimming, then water surface, then ground.
        assertEquals("", npc("left", true, false, false, true, false, false, true, null));
        assertEquals("", npc("left", true, false, true, true, false, false, true, null));
        assertEquals("Swim Left", npc("left", false, true, false, false, false, false, true, null));
        assertEquals("Swim Right", npc("right", false, true, false, true, false, false, true, boots(25f)));
        assertEquals("FootWaterLeft", npc("left", false, false, true, true, false, false, true, null));
        assertEquals("FootWaterRight", npc("right", false, false, true, false, false, false, true, null));
        // Airborne off water: no branch fires.
        assertEquals("", npc("left", false, false, false, false, false, false, true, null));
        assertEquals("", npc("right", false, false, false, false, false, false, true, boots(5f)));
    }

    @Test
    void npcWerewolfRunUnarmedIsSilentOnGround() {
        // npc.cpp:1198-1204: the transformed runner uses WolfRun.
        assertEquals("", npc("left", false, false, false, true, true, true, true, null));
        assertEquals("FootBareLeft", npc("left", false, false, false, true, true, true, false, null));
        assertEquals("FootBareLeft", npc("left", false, false, false, true, true, false, true, null));
        assertEquals("FootBareLeft", npc("left", false, false, false, true, false, true, true, null));
        // The swim and water branches return before the werewolf check.
        assertEquals("Swim Left", npc("left", false, true, false, false, true, true, true, null));
        assertEquals("FootWaterLeft", npc("left", false, false, true, true, true, true, true, null));
    }

    @Test
    void npcNonFootNamesAndUnknownNamesAreSilent() {
        assertEquals("Swim Left", grounded("swimleft", null));
        assertEquals("Swim Right", grounded("swimright", boots(25f)));
        // swimleft plays even while flying: no flying check on that path.
        assertEquals("Swim Left", npc("swimleft", true, false, false, false, false, false, true, null));
        // Morrowind ignores land soundgen for NPCs (npc.cpp:1223-1239).
        assertEquals("", grounded("land", null));
        assertEquals("", grounded("moan", null));
        assertEquals("", grounded("roar", null));
        assertEquals("", grounded("scream", null));
        assertEquals("", grounded("bogus", null));
        assertEquals("", grounded("Left", null));
        assertEquals("", grounded(null, null));
    }

    @Test
    void npcLandingSoundWaterGroundOrSilent() {
        assertEquals("DefaultLand", FootstepRules.landingSound(true, false, true));
        assertEquals("DefaultLandWater", FootstepRules.landingSound(true, true, true));
        assertEquals("DefaultLandWater", FootstepRules.landingSound(true, true, false));
        assertEquals("", FootstepRules.landingSound(true, false, false));
        assertEquals("", FootstepRules.landingSound(false, false, true));
        assertEquals("", FootstepRules.landingSound(false, true, true));
    }

    @Test
    void creatureFootstepResolvesSoundGenTiersByGroundCondition() {
        List<CombatSoundRules.SoundGen> gens = List.of(
            new CombatSoundRules.SoundGen("r1", "rat", CombatSoundRules.SNDG_LEFT_FOOT, "rat step"),
            new CombatSoundRules.SoundGen("r2", "rat", CombatSoundRules.SNDG_SWIM_LEFT, "rat swim"),
            new CombatSoundRules.SoundGen("r3", "", CombatSoundRules.SNDG_LEFT_FOOT, "any step"));
        // Own-creature tier wins on the ground; swim type on water.
        assertEquals("rat step", FootstepRules.resolveCreatureSound(gens, "rat", null, "left",
            false, false, true, new Random(1L)));
        assertEquals("rat swim", FootstepRules.resolveCreatureSound(gens, "rat", null, "left",
            false, true, false, new Random(2L)));
        // Airborne and flying strides are silent (no type).
        assertEquals("", FootstepRules.resolveCreatureSound(gens, "rat", null, "left",
            false, false, false, new Random(3L)));
        assertEquals("", FootstepRules.resolveCreatureSound(gens, "rat", null, "left",
            true, false, true, new Random(4L)));
        // Unknown creature falls to the empty-creature tier.
        assertEquals("any step", FootstepRules.resolveCreatureSound(gens, "wolf", null, "left",
            false, false, true, new Random(5L)));
        // Explicit swimleft names map to the swim type unconditionally.
        assertEquals("rat swim", FootstepRules.resolveCreatureSound(gens, "rat", null, "swimleft",
            true, false, false, new Random(6L)));
        assertEquals("", FootstepRules.resolveCreatureSound(gens, "rat", null, "bogus",
            false, false, true, new Random(7L)));
    }

    private static Map<String, EsmSound> soundsWithBareStep() {
        EsmSound row = new EsmSound();
        row.id = "FootBareLeft";
        row.sound = "fx/bare.wav";
        row.minRange = 10;
        row.maxRange = 100;
        Map<String, EsmSound> map = new LinkedHashMap<>();
        map.put("footbareleft", row);
        return map;
    }

    private static CombatSoundRules.PositionalPlay npcPlay(FootstepRules.SoundGenKey key,
                                                           double actorX, double actorY,
                                                           Map<String, EsmSound> sounds) {
        return FootstepRules.resolvePositionalNpc(key, false, false, false, true,
            false, false, true, null, sounds,
            0, 0, 0, 1, 0, actorX, actorY, 0, 10f, 100f);
    }

    @Test
    void positionalNpcGainFollowsDistanceAndKeyVolume() {
        Map<String, EsmSound> sounds = soundsWithBareStep();
        FootstepRules.SoundGenKey key = new FootstepRules.SoundGenKey("left", 1.0f, 1.2f);
        // At the row min distance 10: unity. At 20: 10/20 = 0.5.
        // Past max 100: silent (id kept, gain 0, nothing audible).
        CombatSoundRules.PositionalPlay near = npcPlay(key, 10, 0, sounds);
        assertEquals("FootBareLeft", near.soundId());
        assertEquals(1.0f, near.gain(), 1e-6);
        assertEquals(1.2f, near.pitch(), 1e-6);
        assertTrue(near.audible());
        assertEquals(0.5f, npcPlay(key, 20, 0, sounds).gain(), 1e-6);
        CombatSoundRules.PositionalPlay far = npcPlay(key, 150, 0, sounds);
        assertEquals("FootBareLeft", far.soundId());
        assertEquals(0.0f, far.gain(), 1e-6);
        assertFalse(far.audible());

        // Key volume scales the gain and clamps at 1 upstream of
        // playback: 0.5 at distance 20 is 0.25; a token of 2 at the
        // listener's feet is unity, not louder.
        FootstepRules.SoundGenKey soft = new FootstepRules.SoundGenKey("left", 0.5f, 1.0f);
        assertEquals(0.25f, npcPlay(soft, 20, 0, sounds).gain(), 1e-6);
        FootstepRules.SoundGenKey loud = new FootstepRules.SoundGenKey("left", 2.0f, 1.0f);
        assertEquals(1.0f, npcPlay(loud, 0, 0, sounds).gain(), 1e-6);

        // Pan: facing +x, a source at -y is hard right (+1).
        assertEquals(1.0f, npcPlay(key, 0, -30, sounds).pan(), 1e-6);
        assertEquals(0.0f, npcPlay(key, 0, 0, sounds).pan(), 1e-6);
    }

    @Test
    void positionalNpcSilentCasesStaySilent() {
        Map<String, EsmSound> sounds = soundsWithBareStep();
        CombatSoundRules.PositionalPlay flying = FootstepRules.resolvePositionalNpc(
            new FootstepRules.SoundGenKey("left", 1.0f, 0.8f), true, false, false, true,
            false, false, true, null, sounds, 0, 0, 0, 1, 0, 5, 0, 0, 10f, 100f);
        assertEquals("", flying.soundId());
        assertEquals(0.0f, flying.gain(), 1e-6);
        assertEquals(0.8f, flying.pitch(), 1e-6);
        assertFalse(flying.audible());

        CombatSoundRules.PositionalPlay noKey = npcPlay(null, 5, 0, sounds);
        assertEquals("", noKey.soundId());
        assertEquals(1.0f, noKey.pitch(), 1e-6);

        // A missing SOUN row still resolves the id (playback no-ops
        // on the lookup); ranges decode from the passed defaults.
        CombatSoundRules.PositionalPlay rowless = npcPlay(
            new FootstepRules.SoundGenKey("left", 1.0f, 1.0f), 20, 0, Map.of());
        assertEquals("FootBareLeft", rowless.soundId());
        assertEquals(0.5f, rowless.gain(), 1e-6);
        assertTrue(rowless.audible());
    }
}
