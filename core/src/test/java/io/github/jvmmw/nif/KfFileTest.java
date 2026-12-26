package io.github.jvmmw.nif;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class KfFileTest {

    private static KfFile.TextKey key(float time, String text) {
        return new KfFile.TextKey(time, text);
    }

    /** Weapon group holding chop, slash, and thrust segments back to back, keyed like the real xbase KF. */
    private static List<KfFile.TextKey> weaponKeys() {
        return List.of(
            key(1f, "weapononehand: chop start"),
            key(2f, "weapononehand: chop min attack"),
            key(3f, "weapononehand: chop hit"),
            key(4f, "weapononehand: chop large follow stop"),
            key(5f, "weapononehand: chop small follow stop"),
            key(6f, "weapononehand: slash start"),
            key(7f, "weapononehand: slash small follow stop"),
            key(8f, "weapononehand: thrust start"),
            key(9f, "weapononehand: thrust small follow stop"));
    }

    @Test
    void segmentTakesFirstStopAfterStart() {
        KfFile.IdleLoop chop = KfFile.segment(weaponKeys(), "weapononehand", "chop start",
            "chop small follow stop");
        assertEquals(1f, chop.startTime);
        assertEquals(5f, chop.stopTime);
        assertEquals(1f, chop.loopStart);
        assertEquals(Float.MAX_VALUE, chop.loopStop);
        assertEquals(1f, chop.time);

        KfFile.IdleLoop slash = KfFile.segment(weaponKeys(), "weapononehand", "slash start",
            "slash small follow stop");
        assertEquals(6f, slash.startTime);
        assertEquals(7f, slash.stopTime);
    }

    /** Spellcast group keyed exactly like the shipped xbase_anim.kf (probe-verified times). */
    private static List<KfFile.TextKey> spellcastKeys() {
        return List.of(
            key(289.53333f, "spellcast: self start"),
            key(290.46667f, "spellcast: self release"),
            key(291.53333f, "spellcast: self stop"),
            key(291.6f, "spellcast: target start"),
            key(292.53333f, "spellcast: target release"),
            key(293.6f, "spellcast: target stop"),
            key(293.6667f, "spellcast: touch start"),
            key(294.6f, "spellcast: touch release"),
            key(295.6667f, "spellcast: touch stop"));
    }

    @Test
    void spellcastSegmentsResolveForEveryRange() {
        List<KfFile.TextKey> keys = spellcastKeys();
        KfFile.IdleLoop self = KfFile.segment(keys, "spellcast", "self start", "self release");
        assertEquals(289.53333f, self.startTime, 0.001f);
        assertEquals(290.46667f, self.stopTime, 0.001f);
        KfFile.IdleLoop target = KfFile.segment(keys, "spellcast", "target start", "target release");
        assertEquals(291.6f, target.startTime, 0.001f);
        assertEquals(292.53333f, target.stopTime, 0.001f);
        KfFile.IdleLoop touch = KfFile.segment(keys, "spellcast", "touch start", "touch release");
        assertEquals(293.6667f, touch.startTime, 0.001f);
        assertEquals(294.6f, touch.stopTime, 0.001f);
    }

    /** Bow draw keys at the shipped xbase_anim.kf times (probe-verified). */
    private static List<KfFile.TextKey> bowKeys() {
        return List.of(
            key(309.0f, "bowandarrow: shoot start"),
            key(309.93335f, "bowandarrow: shoot min attack"),
            key(310.46667f, "bowandarrow: shoot release"),
            key(310.93335f, "bowandarrow: shoot follow stop"));
    }

    @Test
    void holdSegmentLoopsAtStopPoseAndNeverFinishes() {
        KfFile.IdleLoop hold = KfFile.holdSegment(bowKeys(), "bowandarrow", "shoot min attack",
            "shoot release");
        assertEquals(309.93335f, hold.startTime, 0.001f);
        assertEquals(309.93335f, hold.time, 0.001f);
        assertEquals(310.46667f - 0.05f, hold.loopStart, 0.001f);
        assertEquals(310.46667f, hold.loopStop, 0.001f);
        assertEquals(Float.MAX_VALUE, hold.stopTime);
        assertNull(KfFile.holdSegment(bowKeys(), "bowandarrow", "shoot max attack", "shoot release"));
    }

    @Test
    void segmentMissingKeysReturnNull() {
        assertNull(KfFile.segment(weaponKeys(), "weapononehand", "spin start", "chop small follow stop"));
        assertNull(KfFile.segment(weaponKeys(), "weapontwohand", "chop start", "chop small follow stop"));
        assertNull(KfFile.segment(weaponKeys(), "weapononehand", "thrust small follow stop", "chop start"));
        assertNull(KfFile.segment(List.of(), "weapononehand", "chop start", "chop small follow stop"));
    }

    // character.cpp:1017-1021 @ f4bec41: a "sound: <id>" key plays
    // the id verbatim at the actor; anything else is not a sound key.
    @Test
    void soundIdForKeyParsesSoundPrefixOnly() {
        assertEquals("bowstring draw", KfFile.soundIdForKey("sound: bowstring draw"));
        assertEquals("AC_sack_open", KfFile.soundIdForKey("Sound: AC_sack_open"));
        assertEquals("padded", KfFile.soundIdForKey("sound:  padded  "));
        // Malformed and unknown keys fail open to silence.
        assertEquals("", KfFile.soundIdForKey(null));
        assertEquals("", KfFile.soundIdForKey(""));
        assertEquals("", KfFile.soundIdForKey("sound:"));
        assertEquals("", KfFile.soundIdForKey("sound: "));
        assertEquals("", KfFile.soundIdForKey("sound:nospace"));
        assertEquals("", KfFile.soundIdForKey("soundgen: left"));
        assertEquals("", KfFile.soundIdForKey("bowandarrow: shoot release"));
        assertEquals("", KfFile.soundIdForKey(" sound: bowstring draw"));
    }

    /** Bow keys at the shipped times plus synthetic sound keys: draw in the draw segment, loose in the release segment. */
    private static List<KfFile.TextKey> bowKeysWithSounds() {
        return List.of(
            key(309.0f, "bowandarrow: shoot start"),
            key(309.2f, "sound: bowstring draw"),
            key(309.93335f, "bowandarrow: shoot min attack"),
            key(310.46667f, "bowandarrow: shoot release"),
            key(310.7f, "sound: bowstring loose"),
            key(310.93335f, "bowandarrow: shoot follow stop"));
    }

    // animation.cpp:1378-1382 @ f4bec41: a step owes every sound
    // key its new time has reached, (from, to] inclusive of the end.
    @Test
    void crossedSoundIdsFollowAdvanceWindow() {
        List<KfFile.TextKey> keys = bowKeysWithSounds();
        assertEquals(List.of("bowstring draw"), KfFile.crossedSoundIds(keys, 309.0f, 309.93335f));
        assertEquals(List.of("bowstring loose"), KfFile.crossedSoundIds(keys, 309.93335f, 310.93335f));
        assertEquals(List.of("bowstring loose"), KfFile.crossedSoundIds(keys, 310.46667f, 310.7f));
        // The from bound is exclusive: a key exactly at it already fired.
        assertEquals(List.of("bowstring loose"), KfFile.crossedSoundIds(keys, 309.2f, 310.7f));
        assertEquals(List.of(), KfFile.crossedSoundIds(keys, 309.0f, 309.0f));
        assertEquals(List.of(), KfFile.crossedSoundIds(keys, 310.0f, 309.0f));
        assertEquals(List.of(), KfFile.crossedSoundIds(List.of(), 309.0f, 311.0f));
        assertEquals(List.of(), KfFile.crossedSoundIds(null, 309.0f, 311.0f));
    }

    // Draw versus loose falls out of the segment window: the draw
    // segment (shoot start..shoot release) holds only the draw
    // key, the release segment (shoot release..shoot follow stop)
    // only the loose key.
    @Test
    void segmentSoundIdsSelectDrawVsLooseByWindow() {
        List<KfFile.TextKey> keys = bowKeysWithSounds();
        assertEquals(List.of("bowstring draw"), KfFile.segmentSoundIds(keys, 309.0f, 310.46667f));
        assertEquals(List.of("bowstring loose"), KfFile.segmentSoundIds(keys, 310.46667f, 310.93335f));
        assertEquals(List.of("bowstring draw", "bowstring loose"),
            KfFile.segmentSoundIds(keys, 309.0f, 310.93335f));
        assertEquals(List.of(), KfFile.segmentSoundIds(keys, 310.93335f, 309.0f));
        assertEquals(List.of(), KfFile.segmentSoundIds(null, 309.0f, 310.93335f));
    }

    @Test
    void noSoundKeysStaySilent() {
        assertEquals(List.of(), KfFile.crossedSoundIds(weaponKeys(), 1f, 9f));
        assertEquals(List.of(), KfFile.segmentSoundIds(weaponKeys(), 1f, 9f));
        assertEquals(List.of(), KfFile.crossedSoundIds(spellcastKeys(), 289.53333f, 295.6667f));
    }

    // Batch Z W1 premise check (probe-verified against shipped
    // testdata): the bow/crossbow release sounds live in the actor
    // KF, not in the weapon NIFs. All 159 meshes/w/*.nif were parsed:
    // the 10 bow/crossbow NIFs carry no NiTextKeyExtraData at all
    // (and no "Sound:" text), while xbase_anim.kf carries these
    // sound keys inside the bowandarrow timeline. Upstream agrees:
    // one AnimSource per group (animation.cpp:923-971 @ f4bec41),
    // runAnimation fires only that source's keys (:1353-1395), and
    // "sound: " plays at the actor (character.cpp:1017-1021).
    private static List<KfFile.TextKey> shippedBowKeys() {
        return List.of(
            key(306.53336f, "sound: crossbowshoot"),
            key(306.73334f, "sound: crossbowpull"),
            key(309.0f, "bowandarrow: shoot start"),
            key(309.73334f, "sound: bowpull"),
            key(310.46667f, "bowandarrow: shoot release"),
            key(310.46667f, "sound: bowshoot"),
            key(310.93335f, "bowandarrow: shoot follow stop"));
    }

    @Test
    void shippedBowSoundsCrossOnKfTimeline() {
        List<KfFile.TextKey> keys = shippedBowKeys();
        // One advance over the whole shoot span crosses pull then shoot.
        assertEquals(List.of("bowpull", "bowshoot"),
            KfFile.crossedSoundIds(keys, 309.0f, 310.93335f));
        // From-exclusive: starting exactly at bowpull owes only bowshoot.
        assertEquals(List.of("bowshoot"),
            KfFile.crossedSoundIds(keys, 309.73334f, 310.46667f));
        // Draw segment window is inclusive of the release boundary key.
        assertEquals(List.of("bowpull", "bowshoot"),
            KfFile.segmentSoundIds(keys, 309.0f, 310.46667f));
        // Crossbow pair crosses in file order on its own KF window.
        assertEquals(List.of("crossbowshoot", "crossbowpull"),
            KfFile.crossedSoundIds(keys, 306.0f, 307.0f));
        assertEquals(List.of(), KfFile.crossedSoundIds(keys, 307.0f, 309.0f));
    }
}
