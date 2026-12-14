package io.github.jvmmw.ui;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Morrowind .fnt parsing from synthetic bytes. */
class MwFontParseTest {
    private static byte[] syntheticFont() {
        ByteBuffer buf = ByteBuffer.allocate(296 + 256 * 56).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(16f);
        buf.putInt(1);
        buf.putInt(1);
        byte[] name = "Magic_Cards_Regular_0_Lod_A".getBytes(StandardCharsets.ISO_8859_1);
        buf.put(name);
        buf.position(296);
        // Glyph 'A' (65): u1, tl, tr, bl, br, width, height, kerningL, kerningR, ascent.
        buf.position(296 + 65 * 56);
        buf.putFloat(0f);
        buf.putFloat(0f).putFloat(0.34375f);
        buf.putFloat(0.046875f).putFloat(0.34375f);
        buf.putFloat(0f).putFloat(0.39453125f);
        buf.putFloat(0.046875f).putFloat(0.39453125f);
        buf.putFloat(12f).putFloat(13f);
        buf.putFloat(0f).putFloat(-1f);
        buf.putFloat(14f);
        return buf.array();
    }

    @Test
    void headerAndGlyphParse() {
        MwFont.Parsed parsed = MwFont.parse(syntheticFont());
        assertEquals(16f, parsed.fontSize);
        assertEquals("Magic_Cards_Regular_0_Lod_A", parsed.texName);
        assertEquals(256, parsed.glyphs.size());
        MwFont.GlyphRec a = parsed.glyphs.get(65);
        assertEquals(0f, a.tlx);
        assertEquals(0.34375f, a.tly);
        assertEquals(0.046875f, a.trx);
        assertEquals(0.39453125f, a.bly);
        assertEquals(12f, a.width);
        assertEquals(13f, a.height);
        assertEquals(-1f, a.kerningRight);
        assertEquals(14f, a.ascent);
    }
}
