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

    @Test
    void segmentMissingKeysReturnNull() {
        assertNull(KfFile.segment(weaponKeys(), "weapononehand", "spin start", "chop small follow stop"));
        assertNull(KfFile.segment(weaponKeys(), "weapontwohand", "chop start", "chop small follow stop"));
        assertNull(KfFile.segment(weaponKeys(), "weapononehand", "thrust small follow stop", "chop start"));
        assertNull(KfFile.segment(List.of(), "weapononehand", "chop start", "chop small follow stop"));
    }
}
