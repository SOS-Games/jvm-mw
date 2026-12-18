package io.github.jvmmw.ui;

import io.github.jvmmw.esm.TextEncoding;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** BMFont char-line emission (IT-1) from synthetic parses. No GL needed. */
class MwFontBuildTest {
    private static MwFont.GlyphRec glyph(int index, float tlx, float tly, float trx, float bly,
                                         float width, float kerningRight) {
        MwFont.GlyphRec g = new MwFont.GlyphRec();
        g.index = index;
        g.tlx = tlx;
        g.tly = tly;
        g.trx = trx;
        g.bly = bly;
        g.width = width;
        g.height = (bly - tly) * 100f;
        g.kerningLeft = 0f;
        g.kerningRight = kerningRight;
        g.ascent = 12f;
        return g;
    }

    private static MwFont.Parsed parsedWith(MwFont.GlyphRec... glyphs) {
        MwFont.Parsed parsed = new MwFont.Parsed();
        parsed.fontSize = 16f;
        parsed.glyphs.addAll(List.of(glyphs));
        return parsed;
    }

    private static String lineFor(List<String> lines, String prefix) {
        return lines.stream().filter(l -> l.startsWith(prefix)).findFirst().orElse("");
    }

    @Test
    void primaryIdsAreUnicodeThroughFontEncoding() {
        // 'A' (65) passes through; byte 128 is U+00C7 in CP437
        // (TextEncoding CP437 table, first entry).
        MwFont.Parsed parsed = parsedWith(
            glyph(65, 0f, 0f, 0.5f, 0.5f, 10f, 0f),
            glyph(128, 0f, 0.5f, 0.5f, 1f, 10f, 0f));
        List<String> lines = MwFont.charLines(parsed, 100, 100, TextEncoding.CP437);
        assertTrue(lineFor(lines, "char id=65 ").contains("width=50"), lines.toString());
        assertTrue(lineFor(lines, "char id=199 ").contains("y=50"), lines.toString());
    }

    @Test
    void spaceKeepsFileAdvance() {
        // Space glyph with file advance 0 stays 0 (no invented max).
        MwFont.Parsed parsed = parsedWith(glyph(32, 0f, 0f, 0f, 0f, 0f, 0f));
        List<String> lines = MwFont.charLines(parsed, 100, 100, TextEncoding.CP437);
        String space = lineFor(lines, "char id=32 ");
        assertTrue(space.contains("width=1"), space);
        assertTrue(space.contains("xadvance=0"), space);
    }

    @Test
    void fallbackAndOmittedCodesEmitted() {
        // Glyph 44 backs fallback U+201A (8218); U+2022 (8226) is omitted.
        MwFont.Parsed parsed = parsedWith(glyph(44, 0f, 0f, 0.1f, 0.1f, 4f, 0f));
        List<String> lines = MwFont.charLines(parsed, 100, 100, TextEncoding.CP437);
        assertTrue(lineFor(lines, "char id=8218 ").contains("width=10"), lines.toString());
        String omitted = lineFor(lines, "char id=8226 ");
        assertTrue(omitted.contains("width=0"), omitted);
        assertTrue(omitted.contains("xadvance=0"), omitted);
    }

    @Test
    void oddHeaderIntsWarnOnly() {
        ByteBuffer buf = ByteBuffer.allocate(296 + 256 * 56).order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(16f);
        buf.putInt(2);
        buf.putInt(3);
        MwFont.Parsed parsed = MwFont.parse(buf.array());
        assertEquals(16f, parsed.fontSize);
        assertEquals(256, parsed.glyphs.size());
    }
}
