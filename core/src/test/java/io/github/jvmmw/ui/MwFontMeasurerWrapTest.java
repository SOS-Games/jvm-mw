package io.github.jvmmw.ui;

import io.github.jvmmw.esm.TextEncoding;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Production wrap (mwgui/formatting.cpp:480-526 @ f4bec41 through
 * RetainedFont advances): line texts and widths come from one
 * greedy pass, so the book screen paints the breaks measurement
 * paginated on. Glyphs are 6px, space 3px, at matching font and
 * GUI sizes (scale 1).
 */
class MwFontMeasurerWrapTest {
    private static MwFontMeasurer measurer() {
        return measurer(14, 14f);
    }

    private static MwFontMeasurer measurer(int guiSize, float fontSize) {
        MwFont.Parsed parsed = new MwFont.Parsed();
        parsed.fontSize = fontSize;
        for (int i = 0; i < 256; i++) {
            MwFont.GlyphRec glyph = new MwFont.GlyphRec();
            glyph.index = i;
            glyph.width = i == ' ' ? 3f : 6f;
            parsed.glyphs.add(glyph);
        }
        FontRegistry fonts = new FontRegistry(TextEncoding.CP437);
        fonts.registerParsed("DefaultFont", parsed);
        return new MwFontMeasurer(fonts, () -> guiSize, path -> false);
    }

    @Test
    void greedyWrapSplitsLinesAndWidthsTogether() {
        MwFontMeasurer measurer = measurer();
        String font = "Journalbook DefaultFont";
        assertEquals(6, measurer.advance(font, 'a'));
        assertEquals(3, measurer.advance(font, ' '));
        // "aa"=12, +" bb"=27 fits 30; +" cc"=42 wraps.
        assertEquals(List.of("aa bb", "cc"), measurer.wrappedLines("aa bb cc", font, 30));
        assertArrayEquals(new int[] {27, 12}, measurer.lineWidths("aa bb cc", font, 30));
        assertEquals(28, measurer.textHeight("aa bb cc", font, 30));
    }

    @Test
    void oversizeWordStaysWholeOnItsOwnLine() {
        MwFontMeasurer measurer = measurer();
        String font = "Journalbook DefaultFont";
        assertEquals(List.of("aaaaaaa", "bb"), measurer.wrappedLines("aaaaaaa bb", font, 30));
        assertArrayEquals(new int[] {42, 12}, measurer.lineWidths("aaaaaaa bb", font, 30));
    }

    @Test
    void paragraphsKeepEmptyLines() {
        MwFontMeasurer measurer = measurer();
        String font = "Journalbook DefaultFont";
        assertEquals(List.of("aa", "", "bb"), measurer.wrappedLines("aa\n\nbb", font, 100));
        assertArrayEquals(new int[] {12, 0, 12}, measurer.lineWidths("aa\n\nbb", font, 100));
        assertEquals(42, measurer.textHeight("aa\n\nbb", font, 100));
    }

    @Test
    void lineCountMatchesHeightPitch() {
        MwFontMeasurer measurer = measurer();
        String font = "Journalbook DefaultFont";
        for (String text : List.of("", "a", "aa bb cc dd ee", "aa\nbb cc", "  lead  trail  ")) {
            List<String> lines = measurer.wrappedLines(text, font, 30);
            assertEquals(lines.size(), measurer.lineWidths(text, font, 30).length, text);
            assertEquals(lines.size() * 14, measurer.textHeight(text, font, 30), text);
        }
    }

    /**
     * Pins the book pitch paper check (TEXT_HEIGHT_EXTRA = 0):
     * upstream EditBox height pitch is mFontSize, via FontWrapper
     * FontHeight (mwgui/formatting.cpp:480-499,505;
     * components/widgets/fontwrapper.hpp:17-21 @ f4bec41), never
     * the .fnt defaultHeight nor HeightLine+2. The retained
     * fontSize stays 14 while the GUI size varies, so every
     * pitch must follow the GUI size alone, identically for the
     * plain and Journalbook names of the same retained font.
     */
    @Test
    void bookPitchEqualsGuiFontSizeForEveryFontAndSize() {
        List<String> pitches = List.of("DefaultFont", "Journalbook DefaultFont", "Journalbook ScrollFont");
        for (int guiSize : new int[] {12, 14, 18}) {
            MwFontMeasurer measurer = measurer(guiSize, 14f);
            assertEquals(guiSize, measurer.lineHeight(), "lineHeight at gui " + guiSize);
            for (String font : pitches) {
                assertEquals(guiSize, measurer.fontHeight(font), font + " at gui " + guiSize);
            }
            assertEquals(measurer.advance("DefaultFont", 'a'),
                measurer.advance("Journalbook DefaultFont", 'a'));
            assertEquals(measurer.advance("DefaultFont", ' '),
                measurer.advance("Journalbook DefaultFont", ' '));
            for (String text : List.of("", "a", "aa bb cc dd ee", "aa\n\nbb")) {
                for (int pageWidth : new int[] {30, 250}) {
                    int lines = measurer.wrappedLines(text, "Journalbook DefaultFont", pageWidth).size();
                    assertEquals(lines * guiSize,
                        measurer.textHeight(text, "Journalbook DefaultFont", pageWidth),
                        text + " @" + pageWidth + " gui " + guiSize);
                }
            }
        }
        assertEquals(18, measurer(99, 14f).lineHeight());
        assertEquals(12, measurer(1, 14f).lineHeight());
    }
}
