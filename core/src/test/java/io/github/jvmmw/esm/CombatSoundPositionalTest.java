package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Positional combat plays against the upstream 3D rules
 * (@ f4bec41): {@code playSound3D(ptr, ...)} at the actor
 * (character.cpp:3052, combat.cpp:144-148, 516, 522), the
 * player-local 2D flattening at zero distance
 * (soundmanagerimp.cpp:532-542), the SOUN range decode
 * (soundbuffer.cpp:182-193), and the OpenAL inverse-distance
 * curve at rolloff 1 capped at the max distance with upstream's
 * fade-to-zero cull (openaloutput.cpp:1150-1152,
 * soundmanagerimp.cpp:65-66, 915-919). Ranged swings stay silent
 * (character.cpp:1259-1268).
 */
class CombatSoundPositionalTest {

    private static EsmObject weapon(int weaponType) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = "test weapon";
        obj.weaponType = weaponType;
        return obj;
    }

    private static EsmSound soundRow(String id, int minRange, int maxRange) {
        EsmSound sound = new EsmSound();
        sound.id = id;
        sound.sound = "fx/test.wav";
        sound.minRange = minRange;
        sound.maxRange = maxRange;
        return sound;
    }

    private static Map<String, EsmSound> sounds(EsmSound... rows) {
        Map<String, EsmSound> map = new LinkedHashMap<>();
        for (EsmSound row : rows) {
            map.put(row.id.toLowerCase(java.util.Locale.ROOT), row);
        }
        return map;
    }

    private static CombatSoundRules.PositionalPlay positional(
            EsmObject weapon, CombatSoundRules.Kind kind, Map<String, EsmSound> sounds,
            double listenerX, double listenerY, double listenerZ,
            double fwdX, double fwdY, double actorX, double actorY, double actorZ) {
        return CombatSoundRules.resolvePositional(weapon, kind, false, false, false, null, sounds,
            new Random(7L), listenerX, listenerY, listenerZ, fwdX, fwdY, actorX, actorY, actorZ,
            1.0f, 1.0f, 10f, 100f);
    }

    @Test
    void zeroDistanceIsUnityGainAndCentered() {
        // soundmanagerimp.cpp:532-542: the player's own copy plays
        // 2D at full volume; the mannequin sources at the player
        // (victim/blocker) land here.
        Map<String, EsmSound> map = sounds(soundRow("Weapon Swish", 10, 100));
        CombatSoundRules.PositionalPlay play = positional(weapon(1), CombatSoundRules.Kind.SWING, map,
            5, 5, 5, 0, 1, 5, 5, 5);
        assertEquals("Weapon Swish", play.soundId());
        assertEquals(1.0f, play.gain(), 1e-6);
        assertEquals(0f, play.pan(), 1e-6);
        assertTrue(play.audible());
    }

    @Test
    void distanceCurveEndpointsAndBeyondRangeSilence() {
        // openaloutput.cpp:1150-1152 (inverse, rolloff 1) capped
        // by the fade-to-zero max-distance cull
        // (soundmanagerimp.cpp:65-66).
        assertEquals(1.0f, CombatSoundRules.distanceGain(0.0, 10f, 100f), 1e-6);
        assertEquals(1.0f, CombatSoundRules.distanceGain(10.0, 10f, 100f), 1e-6);
        assertEquals(0.5f, CombatSoundRules.distanceGain(20.0, 10f, 100f), 1e-6);
        assertEquals(0.1f, CombatSoundRules.distanceGain(100.0, 10f, 100f), 1e-6);
        assertEquals(0.0f, CombatSoundRules.distanceGain(100.01, 10f, 100f), 1e-6);
        assertEquals(0.0f, CombatSoundRules.distanceGain(10000.0, 10f, 100f), 1e-6);
        // Degenerate ranges step from full to silent at the min.
        assertEquals(1.0f, CombatSoundRules.distanceGain(10.0, 10f, 10f), 1e-6);
        assertEquals(0.0f, CombatSoundRules.distanceGain(10.01, 10f, 10f), 1e-6);
        // Monotonic non-increasing across the audible band.
        float prev = 1.0f;
        for (double d = 10.0; d <= 100.0; d += 5.0) {
            float gain = CombatSoundRules.distanceGain(d, 10f, 100f);
            assertTrue(gain <= prev, "gain rose at " + d);
            prev = gain;
        }
        assertEquals(1.0f, CombatSoundRules.distanceGain(Double.NaN, 10f, 100f), 1e-6);
    }

    @Test
    void rangeDecodeUsesBytesThenGmStDefaults() {
        // soundbuffer.cpp:182-193: raw bytes, both-zero falls to
        // the GMST defaults, min clamped to 1, max never below min.
        EsmSound row = soundRow("Weapon Swish", 20, 80);
        assertEquals(20f, CombatSoundRules.decodedMinDistance(row, 10f), 1e-6);
        assertEquals(80f, CombatSoundRules.decodedMaxDistance(row, 100f, 20f), 1e-6);
        EsmSound unset = soundRow("Weapon Swish", 0, 0);
        assertEquals(10f, CombatSoundRules.decodedMinDistance(unset, 10f), 1e-6);
        assertEquals(100f, CombatSoundRules.decodedMaxDistance(unset, 100f, 10f), 1e-6);
        assertEquals(1f, CombatSoundRules.decodedMinDistance(unset, 0f), 1e-6);
        EsmSound inverted = soundRow("Weapon Swish", 50, 30);
        assertEquals(50f, CombatSoundRules.decodedMaxDistance(inverted, 100f, 50f), 1e-6);
        assertEquals(10f, CombatSoundRules.decodedMinDistance(null, 10f), 1e-6);
        assertEquals(100f, CombatSoundRules.decodedMaxDistance(null, 100f, 10f), 1e-6);
    }

    @Test
    void positionalGainFollowsTheSoundRowRanges() {
        Map<String, EsmSound> map = sounds(soundRow("Weapon Swish", 10, 100));
        // 20 units north: half gain, centered (ahead of +Y facing).
        CombatSoundRules.PositionalPlay near = positional(weapon(1), CombatSoundRules.Kind.SWING, map,
            0, 0, 0, 0, 1, 0, 20, 0);
        assertEquals(0.5f, near.gain(), 1e-6);
        assertEquals(0f, near.pan(), 1e-6);
        // Past the row max: same id, zero gain, not audible.
        CombatSoundRules.PositionalPlay far = positional(weapon(1), CombatSoundRules.Kind.SWING, map,
            0, 0, 0, 0, 1, 0, 200, 0);
        assertEquals("Weapon Swish", far.soundId());
        assertEquals(0f, far.gain(), 1e-6);
        assertFalse(far.audible());
        // Z counts toward the 3D distance (soundmanagerimp.cpp:527-528).
        CombatSoundRules.PositionalPlay above = positional(weapon(1), CombatSoundRules.Kind.SWING, map,
            0, 0, 0, 0, 1, 0, 0, 20);
        assertEquals(0.5f, above.gain(), 1e-6);
    }

    @Test
    void panTracksListenerRight() {
        // Facing +Y (north), right is +X: east pans hard right,
        // west hard left, ahead and behind stay centered.
        assertEquals(1.0f, CombatSoundRules.panFor(0, 0, 0, 1, 30, 0), 1e-6);
        assertEquals(-1.0f, CombatSoundRules.panFor(0, 0, 0, 1, -30, 0), 1e-6);
        assertEquals(0f, CombatSoundRules.panFor(0, 0, 0, 1, 0, 30), 1e-6);
        assertEquals(0f, CombatSoundRules.panFor(0, 0, 0, 1, 0, -30), 1e-6);
        // Diagonal ahead-right splits the pan.
        assertEquals(0.7071f, CombatSoundRules.panFor(0, 0, 0, 1, 10, 10), 1e-3);
        // Degenerate facing or coincident source centers.
        assertEquals(0f, CombatSoundRules.panFor(0, 0, 0, 0, 30, 0), 1e-6);
        assertEquals(0f, CombatSoundRules.panFor(5, 5, 0, 1, 5, 5), 1e-6);
        // Facing +X (east), right is -Y.
        assertEquals(1.0f, CombatSoundRules.panFor(0, 0, 1, 0, 0, -30), 1e-6);
        assertEquals(-1.0f, CombatSoundRules.panFor(0, 0, 1, 0, 0, 30), 1e-6);
    }

    @Test
    void bowSwingStaysSilentThrownSwings() {
        // character.cpp:1259-1268: Ranged never swishes; Thrown does.
        Map<String, EsmSound> map = sounds(soundRow("Weapon Swish", 10, 100));
        CombatSoundRules.PositionalPlay bow = positional(weapon(9), CombatSoundRules.Kind.SWING, map,
            0, 0, 0, 0, 1, 0, 20, 0);
        assertEquals("", bow.soundId());
        assertEquals(0f, bow.gain(), 1e-6);
        assertFalse(bow.audible());
        CombatSoundRules.PositionalPlay thrown = positional(weapon(11), CombatSoundRules.Kind.SWING, map,
            0, 0, 0, 0, 1, 0, 20, 0);
        assertEquals("Weapon Swish", thrown.soundId());
        assertEquals(0.5f, thrown.gain(), 1e-6);
    }

    @Test
    void volumeAndPitchPassThrough() {
        // character.cpp:3038-3039 volume/pitch ride the play
        // unchanged beside the distance factor.
        Map<String, EsmSound> map = sounds(soundRow("Weapon Swish", 10, 100));
        CombatSoundRules.PositionalPlay play = CombatSoundRules.resolvePositional(weapon(1),
            CombatSoundRules.Kind.SWING, false, false, false, null, map, new Random(3L),
            0, 0, 0, 0, 1, 0, 20, 0,
            CombatSoundRules.swingVolume(1.0), CombatSoundRules.swingPitch(1.0), 10f, 100f);
        assertEquals(0.5f, play.gain(), 1e-6);
        assertEquals(1.15f, play.pitch(), 1e-6);
        // A landed weapon hit resolves silent upstream at any range.
        CombatSoundRules.PositionalPlay hit = positional(weapon(1), CombatSoundRules.Kind.HIT, map,
            0, 0, 0, 0, 1, 0, 1, 0);
        assertEquals("", hit.soundId());
        assertFalse(hit.audible());
    }
}
