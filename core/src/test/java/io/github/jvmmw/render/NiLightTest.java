package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiLight;
import io.github.jvmmw.nif.NiPointLight;
import io.github.jvmmw.nif.NiSpotLight;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifStream;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NiLight family parse rows.
 *
 * <p>Upstream anchors @ f4bec41: components/nif/effect.hpp:33-65
 * (NiDynamicEffect, NiLight, NiPointLight, NiSpotLight layout);
 * components/nif/effect.cpp:9-52 (read order: NiAVObject body, then
 * affected-node list, dimmer, ambient/diffuse/specular, attenuation
 * triple, spot angles); components/nif/niffile.cpp:226-229
 * (NiAmbientLight and NiDirectionalLight construct plain NiLight).
 *
 * <p>At VER_MW the switch-state bool is not read (version < 10.1.0.106)
 * and the spot inner angle is not read (version < 20.2.0.5), so the
 * streams below write exactly the Morrowind layout. A trailing NiNode
 * record proves the byte consumption stays aligned.
 */
class NiLightTest {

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

    /** NiAVObject body (no bounding volume), as in NiSwitchNodeTest. */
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

    /** NiDynamicEffect tail at VER_MW: affected count + indices (effect.cpp:21-22). */
    private static void lightTail(ByteBuffer buf) {
        buf.putInt(2); // affected node count
        buf.putInt(7).putInt(9);
        buf.putFloat(1.5f); // dimmer (effect.cpp:29)
        buf.putFloat(0.1f).putFloat(0.2f).putFloat(0.3f); // ambient
        buf.putFloat(1f).putFloat(0f).putFloat(0f); // diffuse
        buf.putFloat(0.5f).putFloat(0.5f).putFloat(0.5f); // specular
    }

    private static NifFile finish(ByteBuffer buf) {
        buf.putInt(1); // roots
        buf.putInt(0);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return NifFile.parse(data, "light-test.nif");
    }

    private static ByteBuffer startStream(int records) {
        ByteBuffer buf = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(records);
        return buf;
    }

    private static void afterNode(ByteBuffer buf) {
        sizedString(buf, "NiNode");
        avObjectBody(buf, "after");
        indexList(buf); // children
        indexList(buf); // effects
    }

    @Test
    void parsePointLightReadsAllFieldsAndStaysAligned() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiPointLight");
        avObjectBody(buf, "lamp");
        lightTail(buf);
        buf.putFloat(0.25f).putFloat(0.5f).putFloat(0.75f); // attenuation triple
        afterNode(buf);
        NifFile parsed = finish(buf);

        NiPointLight pl = (NiPointLight) parsed.records.get(0);
        assertEquals("lamp", pl.name);
        assertEquals(List.of(7, 9), pl.affectedNodes);
        assertTrue(pl.switchState);
        assertEquals(1.5f, pl.dimmer, 1e-6f);
        assertArrayEquals(new float[] {0.1f, 0.2f, 0.3f}, pl.ambient, 1e-6f);
        assertArrayEquals(new float[] {1f, 0f, 0f}, pl.diffuse, 1e-6f);
        assertArrayEquals(new float[] {0.5f, 0.5f, 0.5f}, pl.specular, 1e-6f);
        assertEquals(0.25f, pl.constantAttenuation, 1e-6f);
        assertEquals(0.5f, pl.linearAttenuation, 1e-6f);
        assertEquals(0.75f, pl.quadraticAttenuation, 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseSpotLightReadsOuterAngleAndExponentOnly() {
        // At VER_MW the inner angle is not stored (effect.cpp:48-49
        // gate is version >= 20.2.0.5), so exponent follows outer
        // directly; the trailing record proves the alignment.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiSpotLight");
        avObjectBody(buf, "spot");
        lightTail(buf);
        buf.putFloat(0.25f).putFloat(0.5f).putFloat(0.75f); // attenuation triple
        buf.putFloat(0.9f); // outerSpotAngle
        buf.putFloat(2f); // exponent
        afterNode(buf);
        NifFile parsed = finish(buf);

        NiSpotLight sl = (NiSpotLight) parsed.records.get(0);
        assertEquals(0.9f, sl.outerSpotAngle, 1e-6f);
        assertEquals(0f, sl.innerSpotAngle, 1e-6f);
        assertEquals(2f, sl.exponent, 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseAmbientAndDirectionalConstructPlainLight() {
        // niffile.cpp:226-227 @ f4bec41: both names build NiLight, so
        // no attenuation floats follow the colors.
        for (String recName : new String[] {"NiAmbientLight", "NiDirectionalLight"}) {
            ByteBuffer buf = startStream(2);
            sizedString(buf, recName);
            avObjectBody(buf, "plain");
            lightTail(buf);
            afterNode(buf);
            NifFile parsed = finish(buf);

            NiLight light = (NiLight) parsed.records.get(0);
            assertFalse(light instanceof NiPointLight, recName);
            assertEquals(1.5f, light.dimmer, 1e-6f);
            assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
        }
    }
}
