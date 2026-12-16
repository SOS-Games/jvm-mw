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
}
