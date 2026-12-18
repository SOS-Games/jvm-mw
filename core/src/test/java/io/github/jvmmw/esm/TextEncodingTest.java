package io.github.jvmmw.esm;

import io.github.jvmmw.ui.FontRegistry;
import io.github.jvmmw.ui.MwFont;
import io.github.jvmmw.ui.MwFontMeasurer;
import io.github.jvmmw.ui.RetainedFont;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TextEncoding decode tables and the RetainedFont/MwFontMeasurer
 * advance math of the measurer chunk, with hand-computed values
 * from the OpenMW code (arithmetic shown per case). Font
 * measurer tests live here because this chunk's only listed
 * test file is TextEncodingTest.
 */
class TextEncodingTest {
    // OpenMW toutf8.cpp:361-372 @ f4bec41.
    @Test
    void calculateEncodingNames() {
        assertEquals(TextEncoding.WINDOWS_1250, TextEncoding.calculateEncoding("win1250"));
        assertEquals(TextEncoding.WINDOWS_1251, TextEncoding.calculateEncoding("win1251"));
        assertEquals(TextEncoding.WINDOWS_1252, TextEncoding.calculateEncoding("win1252"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> TextEncoding.calculateEncoding("koi8"));
        assertEquals("Unknown encoding 'koi8', see openmw --help for available options.", e.getMessage());
        // OpenMW toutf8.cpp:374-385 @ f4bec41.
        assertEquals("Using default (English) font encoding.", TextEncoding.encodingUsingMessage("win1252"));
    }

    // OpenMW fontloader.cpp:235-238 @ f4bec41: WINDOWS_1252 data
    // uses CP437 font files; other encodings keep their own.
    @Test
    void fontEncodingRemaps1252ToCp437() {
        assertEquals(TextEncoding.CP437, TextEncoding.WINDOWS_1252.fontEncoding());
        assertEquals(TextEncoding.WINDOWS_1251, TextEncoding.WINDOWS_1251.fontEncoding());
        assertEquals(TextEncoding.WINDOWS_1250, TextEncoding.WINDOWS_1250.fontEncoding());
    }

    // Tables from components/toutf8/tablesgen.hpp @ f4bec41:
    // windows_1252[0xE9] = U+00E9, [0x80] = U+20AC, and the
    // undefined byte 0x81 carries the table's space fallback.
    @Test
    void decodeWindows1252() {
        assertEquals("é", TextEncoding.WINDOWS_1252.decode(new byte[] {(byte) 0xE9}));
        assertEquals("€", TextEncoding.WINDOWS_1252.decode(new byte[] {(byte) 0x80}));
        assertEquals(" ", TextEncoding.WINDOWS_1252.decode(new byte[] {(byte) 0x81}));
    }

    // windows_1251[0xC0] = U+0410 (capital A), [0xB8] = U+0451 (io).
    @Test
    void decodeWindows1251() {
        assertEquals("А", TextEncoding.WINDOWS_1251.decode(new byte[] {(byte) 0xC0}));
        assertEquals("ё", TextEncoding.WINDOWS_1251.decode(new byte[] {(byte) 0xB8}));
    }

    // windows_1250[0x8A] = U+0160 (S with caron), [0xB9] = U+0105.
    // cp437[0x80] = U+00C7 (C cedilla), [0xFF] = U+00A0.
    @Test
    void decodeWindows1250AndCp437() {
        assertEquals("Š", TextEncoding.WINDOWS_1250.decode(new byte[] {(byte) 0x8A}));
        assertEquals("ą", TextEncoding.WINDOWS_1250.decode(new byte[] {(byte) 0xB9}));
        assertEquals("Ç", TextEncoding.CP437.decode(new byte[] {(byte) 0x80}));
        assertEquals("\u00A0", TextEncoding.CP437.decode(new byte[] {(byte) 0xFF}));
    }

    // OpenMW toutf8.cpp:105-141 @ f4bec41 (getUtf8): ASCII passes
    // through (:221-225) and conversion stops at the first NUL.
    @Test
    void decodeAsciiAndNulStop() {
        assertEquals("abc", TextEncoding.WINDOWS_1252.decode(new byte[] {'a', 'b', 'c'}));
        assertEquals("a", TextEncoding.WINDOWS_1252.decode(new byte[] {'a', 0, 'b'}));
        assertEquals("", TextEncoding.WINDOWS_1252.decode(new byte[] {0, 'b'}));
    }

    // OpenMW fontloader.cpp:125-198 @ f4bec41 (mapUtf8Char).
    @Test
    void mapUtf8CharPolishHack() {
        assertEquals(0xC6, TextEncoding.mapUtf8Char(0x80));
        assertEquals(0x9C, TextEncoding.mapUtf8Char(0x81));
        assertEquals(0x00, TextEncoding.mapUtf8Char(0x8A));
        assertEquals(0x00, TextEncoding.mapUtf8Char(0xA4));
        assertEquals(0x41, TextEncoding.mapUtf8Char(0x41));
    }

    private static MwFont.Parsed syntheticParsed(float fontSize) {
        MwFont.Parsed parsed = new MwFont.Parsed();
        parsed.fontSize = fontSize;
        for (int i = 0; i < 256; i++) {
            MwFont.GlyphRec g = new MwFont.GlyphRec();
            g.index = i;
            g.width = 8.0f;
            g.height = 8.0f;
            g.kerningLeft = 0.0f;
            g.kerningRight = 0.0f;
            g.ascent = 8.0f;
            parsed.glyphs.add(g);
        }
        return parsed;
    }

    private static void setGlyph(MwFont.Parsed parsed, int index, float width, float kerningRight, float kerningLeft) {
        MwFont.GlyphRec g = parsed.glyphs.get(index);
        g.width = width;
        g.kerningRight = kerningRight;
        g.kerningLeft = kerningLeft;
    }

    // Advance contract (bookpage.cpp:17-30, :601-613 @ f4bec41):
    // scale = defaultHeight/guiFontSize = 14/16 = 0.875.
    // 'A' (65): rawAdvance = 10+2 = 12, bearing 1:
    //   (int)(12/0.875 + 1/0.875) = (int)(13.7142857 + 1.1428571)
    //   = (int)14.8571428 = 14.
    // 'B' (66): rawAdvance = 5-8 = -3, bearing 0:
    //   (int)(-3/0.875) = (int)(-3.4285714) = -3 (trunc toward zero).
    @Test
    void advanceScalesAndTruncatesPerGlyph() {
        MwFont.Parsed parsed = syntheticParsed(14.0f);
        setGlyph(parsed, 65, 10.0f, 2.0f, 1.0f);
        setGlyph(parsed, 66, 5.0f, -8.0f, 0.0f);
        RetainedFont font = new RetainedFont(parsed, TextEncoding.CP437);
        assertEquals(14, font.advance('A', 16));
        assertEquals(-3, font.advance('B', 16));
        // Missing glyph: empty optional upstream, contribution 0.
        assertEquals(0, font.advance(0x4E2D, 16));
    }

    // OpenMW fontloader.cpp:642-645 @ f4bec41: rawAdvance 0 with
    // nonzero width becomes FLT_MIN (1.17549435e-38f); width 0
    // keeps a true 0.
    @Test
    void rawAdvanceFltMinGuard() {
        MwFont.Parsed parsed = syntheticParsed(14.0f);
        setGlyph(parsed, 67, 3.0f, -3.0f, 0.0f);
        setGlyph(parsed, 68, 0.0f, 0.0f, 0.0f);
        RetainedFont font = new RetainedFont(parsed, TextEncoding.CP437);
        assertEquals(1.17549435e-38f, font.glyphFor('C').rawAdvance());
        assertEquals(0.0f, font.glyphFor('D').rawAdvance());
    }

    // Fallback codes (fontloader.cpp:537 @ f4bec41): U+2019 maps
    // to glyph 39 (apostrophe). Glyph 39: rawAdvance 4, bearing 0,
    // scale 0.875: (int)(4/0.875) = (int)4.5714286 = 4, the same
    // as the primary apostrophe.
    // Omitted codes (fontloader.cpp:539, :668-679): U+2022 and
    // Selected exist as zero-size glyphs with advance 0.
    @Test
    void fallbackAndOmittedGlyphs() {
        MwFont.Parsed parsed = syntheticParsed(14.0f);
        setGlyph(parsed, 39, 4.0f, 0.0f, 0.0f);
        RetainedFont font = new RetainedFont(parsed, TextEncoding.CP437);
        assertEquals(4, font.advance('\'', 16));
        assertEquals(4, font.advance(0x2019, 16));
        assertNotNull(font.glyphFor(0x2022));
        assertEquals(0, font.advance(0x2022, 16));
        assertEquals(0, font.advance(RetainedFont.FONT_CODE_SELECTED, 16));
    }

    // Polish getUnicode (fontloader.cpp:203-215 @ f4bec41): byte
    // 0x8A remaps to 0x00, so code point 0 holds a glyph; byte
    // 0x80 remaps to 0xC6, decoded by WINDOWS_1250 to U+0106.
    // All synthetic glyphs: rawAdvance 8, bearing 0, scale
    // 14/16 = 0.875: (int)(8/0.875) = (int)9.1428571 = 9.
    @Test
    void polishFontEncodingRemap() {
        RetainedFont font = new RetainedFont(syntheticParsed(14.0f), TextEncoding.WINDOWS_1250);
        assertTrue(font.hasGlyph(0));
        assertEquals(9, font.advance(0, 16));
        assertTrue(font.hasGlyph(0x0106));
        assertEquals(9, font.advance(0x0106, 16));
    }

    private static MwFontMeasurer measurer(FontRegistry registry, int[] fontSizeHolder) {
        return new MwFontMeasurer(registry, () -> fontSizeHolder[0], path -> false);
    }

    private static FontRegistry registryWithDefault() {
        FontRegistry registry = new FontRegistry(TextEncoding.CP437);
        registry.registerParsed("DefaultFont", syntheticParsed(16.0f));
        return registry;
    }

    // gui font size clamp (gui.hpp:22 @ f4bec41: 12-18). Line
    // pitch is mFontSize for every font (bookpage.cpp:634).
    @Test
    void guiFontSizeClampedAndPitchUniform() {
        int[] holder = {16};
        MwFontMeasurer measurer = measurer(registryWithDefault(), holder);
        assertEquals(16, measurer.fontHeight("DefaultFont"));
        assertEquals(16, measurer.fontHeight("AnythingElse"));
        assertEquals(16, measurer.lineHeight());
        holder[0] = 99;
        assertEquals(18, measurer.fontHeight("DefaultFont"));
        holder[0] = 3;
        assertEquals(12, measurer.fontHeight("DefaultFont"));
    }

    // Live supplier: scale = defaultHeight/guiFontSize. Font
    // size 16, glyph advance 8, bearing 0.
    // gui 16: scale 1.0, (int)(8/1.0) = 8.
    // gui 14 on a 14pt font: scale 1.0, still 8 via measurer
    // font below; here gui 7 clamps to 12 on the 14pt font:
    // scale 14/12 = 1.1666667, (int)(8/1.1666667) = (int)6.8571428 = 6.
    @Test
    void advanceReadsLiveGuiFontSize() {
        int[] holder = {16};
        MwFontMeasurer measurer = measurer(registryWithDefault(), holder);
        assertEquals(8, measurer.advance("DefaultFont", 'a'));
        assertEquals(8, measurer.advance("Journalbook DefaultFont", 'a'));
        assertEquals(0, measurer.advance("ScrollFont", 'a'));

        FontRegistry small = new FontRegistry(TextEncoding.CP437);
        small.registerParsed("DefaultFont", syntheticParsed(14.0f));
        int[] smallHolder = {14};
        MwFontMeasurer smallMeasurer = measurer(small, smallHolder);
        assertEquals(8, smallMeasurer.advance("DefaultFont", 'a'));
        smallHolder[0] = 7;
        assertEquals(6, smallMeasurer.advance("DefaultFont", 'a'));
    }

    // OpenMW fontloader.cpp:730-736 @ f4bec41 (getFontForFace)
    // and FontResolver through the registry (bookpage.cpp:368).
    @Test
    void fontForFaceAndExists() {
        MwFontMeasurer measurer = measurer(registryWithDefault(), new int[] {16});
        assertEquals("ScrollFont", measurer.fontForFace("daedric"));
        assertEquals("ScrollFont", measurer.fontForFace("DAEDRIC"));
        assertEquals("DefaultFont", measurer.fontForFace("anything"));
        assertTrue(measurer.exists("DefaultFont"));
        assertTrue(measurer.exists("Journalbook DefaultFont"));
        assertFalse(measurer.exists("ScrollFont"));
    }

    // Wrap over advance sums at scale 1 (8/char, space 8):
    // "aa"=16, space 8, "bb"=16: total 40 fits width 40 exactly
    // (<=), wraps at 39. Height = lines * 16.
    @Test
    void lineWidthsAndTextHeightWrap() {
        MwFontMeasurer measurer = measurer(registryWithDefault(), new int[] {16});
        assertArrayEquals(new int[] {40}, measurer.lineWidths("aa bb", "DefaultFont", 40));
        assertArrayEquals(new int[] {16, 16}, measurer.lineWidths("aa bb", "DefaultFont", 39));
        assertEquals(32, measurer.textHeight("aa bb", "DefaultFont", 39));
        assertArrayEquals(new int[] {16, 0, 16}, measurer.lineWidths("aa\n\nbb", "DefaultFont", 100));
    }

    // Minimal .fnt in MwFont.parse layout: float fontSize, two
    // ints, 284-byte atlas name, 256 glyphs of 14 floats with
    // width at float 9 and kerningRight at float 12.
    private static byte[] syntheticFntBytes() {
        ByteBuffer buf = ByteBuffer.allocate(4 + 4 + 4 + 284 + 256 * 14 * 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.putFloat(16.0f);
        buf.putInt(1);
        buf.putInt(1);
        byte[] name = new byte[284];
        byte[] stem = "magic_cards_regular".getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(stem, 0, name, 0, stem.length);
        buf.put(name);
        for (int i = 0; i < 256; i++) {
            for (int f = 0; f < 14; f++) {
                buf.putFloat(f == 9 ? 8.0f : 0.0f);
            }
        }
        return buf.array();
    }

    // OpenMW fontloader.cpp:271-294 @ f4bec41 (loadFont):
    // fonts/&lt;stem&gt;.fnt plus the atlas named in its header.
    // Scale 16/16 = 1, glyph 'a' advances (int)(8/1 + 0/1) = 8.
    @Test
    void loadFontFromReader() {
        Map<String, byte[]> files = new HashMap<>();
        files.put("fonts/magic_cards_regular.fnt", syntheticFntBytes());
        files.put("fonts/magic_cards_regular.tex", new byte[8]);
        FontRegistry.ByteReader reader = path -> {
            byte[] bytes = files.get(path);
            if (bytes == null) {
                throw new IOException("Not in VFS: " + path);
            }
            return bytes;
        };
        FontRegistry registry = new FontRegistry(TextEncoding.CP437);
        assertTrue(registry.loadFont("DefaultFont", "magic_cards_regular", reader));
        assertTrue(registry.exists("Journalbook DefaultFont"));
        MwFontMeasurer measurer = measurer(registry, new int[] {16});
        assertEquals(8, measurer.advance("DefaultFont", 'a'));
        assertFalse(registry.loadFont("ScrollFont", "missing_stem", reader));
    }

    private static MwFontMeasurer bookartMeasurer(Set<String> existing) {
        return new MwFontMeasurer(registryWithDefault(), () -> 16, existing::contains);
    }

    // OpenMW resourcehelpers.cpp:81-131 and :156-178 @ f4bec41.
    @Test
    void correctBookartPathCases() {
        // No top-level directory: prefixed with bookart/, .tga
        // becomes .dds and exists.
        assertEquals("bookart/pic.dds",
                bookartMeasurer(Set.of("bookart/pic.dds")).correctBookartPath("pic.tga", 50, 50));
        // textures/ component kept first; the bookart/ fallback
        // by filename (resourcehelpers.cpp:118) wins.
        assertEquals("bookart/pic.dds",
                bookartMeasurer(Set.of("bookart/pic.dds")).correctBookartPath("textures/pic.tga", 50, 50));
        // Nothing exists at the plain name: the _width_height
        // retry (:169-175) finds this file.
        assertEquals("bookart/pic_20_30.dds",
                bookartMeasurer(Set.of("bookart/pic_20_30.dds")).correctBookartPath("pic.tga", 20, 30));
        // The shared exists(String) serves font names and paths.
        MwFontMeasurer measurer = bookartMeasurer(Set.of("bookart/pic.dds"));
        assertTrue(measurer.exists("bookart/pic.dds"));
        assertTrue(measurer.exists("DefaultFont"));
        assertFalse(measurer.exists("bookart/other.dds"));
    }

    // End to end through the existing typesetter seams: page
    // width 39, glyphs 8 wide at scale 1, space 8. "aa" = 16;
    // +" bb" takes it to 40 > 39, so "bb" wraps to line 2.
    // Two lines at pitch 16: book size {16, 32}, one page.
    @Test
    void typesetterRunsWithRealMeasurer() {
        FontRegistry registry = registryWithDefault();
        MwFontMeasurer measurer = measurer(registry, new int[] {16});
        BookTypeset.Typesetter typesetter = BookTypeset.create(39, 1000, measurer, measurer, registry.defaultFontName());
        BookTypeset.Style style = typesetter.createStyle("", new BookTypeset.Colour(0, 0, 0));
        typesetter.write(style, "aa bb");
        BookTypeset.TypesetBook book = typesetter.complete();
        java.util.List<String> texts = new java.util.ArrayList<>();
        for (BookTypeset.Section section : book.sections()) {
            for (BookTypeset.Line line : section.lines) {
                for (BookTypeset.Run run : line.runs) {
                    texts.add(run.text());
                }
            }
        }
        assertEquals(java.util.List.of("aa", "bb"), texts);
        assertArrayEquals(new int[] {16, 32}, book.getSize());
        assertEquals(1, book.pageCount());
    }
}

