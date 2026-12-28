package io.github.jvmmw.nif;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NiFlipController retention (controller.cpp:144-159,446-457 @
 * f4bec41): the NiTimeController base and the single-interpolator
 * link join the flip fields the consumer needs. At VER_MW the
 * interpolator link is not read (gated >= 10.1.0.104,
 * controller.cpp:157-158), so it retains as -1 and byte consumption
 * matches the old skipTimeController walk exactly — proven by the
 * trailing NiNode staying aligned.
 */
class FlipControllerRetentionTest {

    private static void sizedString(ByteBuffer buf, String value) {
        byte[] raw = value.getBytes(StandardCharsets.ISO_8859_1);
        buf.putInt(raw.length);
        buf.put(raw);
    }

    private static void indexList(ByteBuffer buf, int... indices) {
        buf.putInt(indices.length);
        for (int index : indices) {
            buf.putInt(index);
        }
    }

    private static void avObjectBody(ByteBuffer buf, String name) {
        sizedString(buf, name);
        buf.putInt(-1); // extra
        buf.putInt(-1); // controller
        buf.putShort((short) 0); // flags (u16)
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // translation
        for (int i = 0; i < 9; i++) {
            buf.putFloat(i % 4 == 0 ? 1f : 0f); // rotation
        }
        buf.putFloat(1f); // scale
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // velocity
        indexList(buf); // properties
        buf.putInt(0); // has bounding volume (i32 bool at VER_MW)
    }

    private static void flipBody(ByteBuffer buf, int next, int flags, float frequency, float phase,
            float timeStart, float timeStop, int target, int texSlot, float flipStart, float delta,
            int... sources) {
        buf.putInt(next);
        buf.putShort((short) flags);
        buf.putFloat(frequency).putFloat(phase).putFloat(timeStart).putFloat(timeStop);
        buf.putInt(target);
        buf.putInt(texSlot);
        buf.putFloat(flipStart).putFloat(delta);
        indexList(buf, sources);
    }

    @Test
    void retainsTimeControllerChainAndFlipFields() {
        ByteBuffer buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(3);
        sizedString(buf, "NiFlipController");
        // flags 0x18: active (0x8) set, extrapolation bits 0 (Cycle).
        flipBody(buf, 1, 0x18, 1.5f, 0.25f, 0.5f, 9.5f, 7, 3, 1.25f, 0.5f, 10, 11);
        sizedString(buf, "NiFlipController");
        // flags 0x10: active bit clear.
        flipBody(buf, -1, 0x10, 1f, 0f, 0f, 2f, -1, 0, 0f, 0.25f, 12);
        sizedString(buf, "NiNode");
        avObjectBody(buf, "after-flip");
        indexList(buf); // children
        indexList(buf); // effects
        buf.putInt(1); // roots
        buf.putInt(2);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);

        NifFile parsed = NifFile.parse(data, "flip-test.nif");
        NifFile.FlipControllerStub flip = (NifFile.FlipControllerStub) parsed.records.get(0);
        assertEquals("NiFlipController", flip.recordName);
        assertEquals(1, flip.next);
        assertEquals(0x18, flip.flags);
        assertEquals(1.5f, flip.frequency, 1e-6f);
        assertEquals(0.25f, flip.phase, 1e-6f);
        assertEquals(0.5f, flip.timeStart, 1e-6f);
        assertEquals(9.5f, flip.timeStop, 1e-6f);
        assertEquals(7, flip.target);
        assertFalse(flip.managerControlled);
        assertEquals(-1, flip.interpolator);
        assertEquals(3, flip.texSlot);
        assertEquals(1.25f, flip.flipStart, 1e-6f);
        assertEquals(0.5f, flip.delta, 1e-6f);
        assertEquals(java.util.List.of(10, 11), flip.sources);
        assertTrue(flip.isActive());

        NifFile.FlipControllerStub second = (NifFile.FlipControllerStub) parsed.records.get(1);
        assertEquals(-1, second.next);
        assertEquals(0.25f, second.delta, 1e-6f);
        assertEquals(java.util.List.of(12), second.sources);
        assertFalse(second.isActive());

        // Byte-identical consumption: the trailing record parses.
        assertEquals("after-flip", ((NiAvObject) parsed.records.get(2)).name);
    }
}
