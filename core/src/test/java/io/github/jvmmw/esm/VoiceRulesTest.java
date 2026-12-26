package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Voice/greeting resolution against the upstream rules (@ f4bec41):
 * the voice key is the selected INFO's stored SNAM filename
 * (loadinfo.cpp:61-63), chosen by the actor/race/gender-filtered
 * INFO search (filter.cpp:86-160), never synthesized from the actor;
 * say() plays it positionally at the actor head
 * (dialoguemanagerimp.cpp:657-658, soundmanagerimp.cpp:316-334)
 * over the voice GMST ranges (soundmanagerimp.cpp:205-214), with
 * the player voice flattened to 2D (:219-227, :329). Hand-computed
 * ranges below use voice defaults 100/1000 at multipliers 1/1
 * unless a case says otherwise: min 100, max 1000, so distance 100
 * is unity, 200 is 0.5, 250 is 0.4, and past 1000 is silent.
 */
class VoiceRulesTest {

    private static EsmDialInfo infoWithSound(String sound) {
        EsmDialInfo info = new EsmDialInfo();
        info.sound = sound;
        return info;
    }

    private static VoiceRules.VoicePlay npcVoice(String path, double actorX, double actorY) {
        return VoiceRules.resolvePositionalVoice(path, false,
            0, 0, 0, 1, 0, actorX, actorY, 0, 100f, 1000f, 1f, 1f);
    }

    @Test
    void voiceSoundPathReturnsRawSnamOrEmpty() {
        // The stored filename, raw: path correction happens once at
        // playback, as DialogueManager's "arrives raw" contract says.
        assertEquals("Vo\\hello.wav", VoiceRules.voiceSoundPath(infoWithSound("Vo\\hello.wav")));
        assertEquals("", VoiceRules.voiceSoundPath(infoWithSound("")));
        assertEquals("", VoiceRules.voiceSoundPath(infoWithSound(null)));
        assertEquals("", VoiceRules.voiceSoundPath(null));
    }

    @Test
    void voiceRangeDecodingMirrorsPlayVoiceGmsts() {
        // soundmanagerimp.cpp:213-214: min = max(default*mult, 1),
        // max = max(default*mult, min).
        assertEquals(100f, VoiceRules.voiceMinDistance(100f, 1f), 1e-6);
        assertEquals(200f, VoiceRules.voiceMinDistance(100f, 2f), 1e-6);
        assertEquals(1f, VoiceRules.voiceMinDistance(0.5f, 1f), 1e-6);
        assertEquals(1f, VoiceRules.voiceMinDistance(100f, 0f), 1e-6);
        assertEquals(1000f, VoiceRules.voiceMaxDistance(1000f, 1f, 100f), 1e-6);
        assertEquals(500f, VoiceRules.voiceMaxDistance(1000f, 0.5f, 100f), 1e-6);
        assertEquals(100f, VoiceRules.voiceMaxDistance(50f, 1f, 100f), 1e-6);

        // Non-finite GMST inputs sanitize to the unity zone only,
        // where upstream's std::max has no defined answer.
        assertEquals(1f, VoiceRules.voiceMinDistance(Float.NaN, 1f), 1e-6);
        assertEquals(100f, VoiceRules.voiceMaxDistance(Float.NaN, 1f, 100f), 1e-6);
        assertEquals(100f, VoiceRules.voiceMaxDistance(Float.POSITIVE_INFINITY, 1f, 100f), 1e-6);
    }

    @Test
    void positionalNpcVoiceGainFollowsVoiceRanges() {
        VoiceRules.VoicePlay near = npcVoice("Vo\\hello.wav", 100, 0);
        assertEquals("Vo\\hello.wav", near.path());
        assertEquals(1.0f, near.gain(), 1e-6);
        assertEquals(1.0f, near.pitch(), 1e-6);
        assertTrue(near.audible());
        assertEquals(0.5f, npcVoice("Vo\\hello.wav", 200, 0).gain(), 1e-6);
        assertEquals(0.4f, npcVoice("Vo\\hello.wav", 250, 0).gain(), 1e-6);

        // Past the voice max distance the id stays but nothing sounds.
        VoiceRules.VoicePlay far = npcVoice("Vo\\hello.wav", 1500, 0);
        assertEquals("Vo\\hello.wav", far.path());
        assertEquals(0.0f, far.gain(), 1e-6);
        assertFalse(far.audible());

        // Pan: facing +x, a source at -y is hard right (+1), at +y
        // hard left (-1), on the listener centered (FootstepRules idiom).
        assertEquals(1.0f, npcVoice("Vo\\hello.wav", 0, -30).pan(), 1e-6);
        assertEquals(-1.0f, npcVoice("Vo\\hello.wav", 0, 30).pan(), 1e-6);
        assertEquals(0.0f, npcVoice("Vo\\hello.wav", 0, 0).pan(), 1e-6);
    }

    @Test
    void positionalNpcVoiceRangesFoldGmSTMultipliers() {
        // Min multiplier 2 lifts the min distance to 200: unity at
        // 200, half at 400. Max multiplier 0.5 caps range at 500.
        VoiceRules.VoicePlay atMin = VoiceRules.resolvePositionalVoice("Vo\\x.wav", false,
            0, 0, 0, 1, 0, 200, 0, 0, 100f, 1000f, 2f, 1f);
        assertEquals(1.0f, atMin.gain(), 1e-6);
        VoiceRules.VoicePlay half = VoiceRules.resolvePositionalVoice("Vo\\x.wav", false,
            0, 0, 0, 1, 0, 400, 0, 0, 100f, 1000f, 2f, 1f);
        assertEquals(0.5f, half.gain(), 1e-6);
        VoiceRules.VoicePlay capped = VoiceRules.resolvePositionalVoice("Vo\\x.wav", false,
            0, 0, 0, 1, 0, 600, 0, 0, 100f, 1000f, 1f, 0.5f);
        assertEquals(0.0f, capped.gain(), 1e-6);
        assertFalse(capped.audible());
    }

    @Test
    void playerVoiceFlattensToLocal2d() {
        // soundmanagerimp.cpp:219-227,329: the player's own voice
        // plays 2D — unity gain, centered, at any distance.
        VoiceRules.VoicePlay local = VoiceRules.resolvePositionalVoice("Vo\\hello.wav", true,
            0, 0, 0, 1, 0, 5000, -5000, 0, 100f, 1000f, 1f, 1f);
        assertEquals("Vo\\hello.wav", local.path());
        assertEquals(1.0f, local.gain(), 1e-6);
        assertEquals(0.0f, local.pan(), 1e-6);
        assertEquals(1.0f, local.pitch(), 1e-6);
        assertTrue(local.audible());
    }

    @Test
    void missingVoiceDataFailsOpenSilent() {
        VoiceRules.VoicePlay noPath = npcVoice(null, 10, 0);
        assertEquals("", noPath.path());
        assertEquals(0.0f, noPath.gain(), 1e-6);
        assertEquals(1.0f, noPath.pitch(), 1e-6);
        assertFalse(noPath.audible());
        assertEquals("", npcVoice("", 10, 0).path());

        // The INFO path resolves through voiceSoundPath first.
        VoiceRules.VoicePlay fromInfo = npcVoice(
            VoiceRules.voiceSoundPath(infoWithSound("Vo\\hello.wav")), 200, 0);
        assertEquals("Vo\\hello.wav", fromInfo.path());
        assertEquals(0.5f, fromInfo.gain(), 1e-6);
        assertEquals("", npcVoice(VoiceRules.voiceSoundPath(null), 200, 0).path());
        assertEquals("", npcVoice(VoiceRules.voiceSoundPath(infoWithSound("")), 200, 0).path());

        // A non-finite actor position reads as local (the shared
        // distanceGain fallback), centered by panFor.
        VoiceRules.VoicePlay local = npcVoice("Vo\\hello.wav", Double.NaN, 0);
        assertEquals(1.0f, local.gain(), 1e-6);
        assertEquals(0.0f, local.pan(), 1e-6);
    }
}
