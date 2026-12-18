package io.github.jvmmw.ui;

import io.github.jvmmw.esm.TextEncoding;

import java.util.HashMap;
import java.util.Map;

/**
 * One parsed Morrowind bitmap font retained by name, with its
 * Unicode code point map built the way OpenMW's FontLoader builds
 * the MyGUI "Codes" of a bitmap font
 * (components/fontloader/fontloader.cpp:408-700 @ f4bec41):
 * a primary code per .fnt glyph index through getUnicode
 * (:203-215 and :638-639), fallback codes for characters the
 * font encoding cannot show (:520-629), and zero-size codes for
 * omitted characters (:539, :554, :557, :572, :668-679).
 * DefaultHeight is the .fnt fontSize (:496-498 @ f4bec41).
 *
 * <p>Glyph metrics stay raw floats here. The rounded integers
 * MwFont.build writes into the libGDX BMFont are rendering-only
 * and must never feed measurement; the advance contract is
 * mwgui/bookpage.cpp:17-30 and :601-613 @ f4bec41 (see
 * {@link #advance(int, int)}).
 *
 * <p>MyGUI's FontCodeType values (MyGUI_FontData.h, external to
 * the OpenMW tree): Selected 0xFFFFFFFC, SelectedBack
 * 0xFFFFFFFD, Cursor 0xFFFFFFFE, NotDefined 0xFFFFFFFF. As Java
 * ints those bit patterns are negative; they are map keys only
 * and never text code points.
 */
public final class RetainedFont {
    // OpenMW fontloader.cpp:669-670 with MyGUI FontCodeType.
    public static final int FONT_CODE_SELECTED = 0xFFFFFFFC;
    public static final int FONT_CODE_SELECTED_BACK = 0xFFFFFFFD;
    // OpenMW fontloader.cpp:626 (additional.emplace(124, Cursor)).
    public static final int FONT_CODE_CURSOR = 0xFFFFFFFE;
    // OpenMW fontloader.cpp:629 (additional.emplace(95, NotDefined)).
    public static final int FONT_CODE_NOT_DEFINED = 0xFFFFFFFF;

    /** Raw .fnt glyph metrics for one glyph index. */
    public static final class Glyph {
        public final int index;
        public final float width;
        public final float height;
        public final float kerningLeft;
        public final float kerningRight;
        public final float ascent;

        Glyph(int index, float width, float height, float kerningLeft, float kerningRight, float ascent) {
            this.index = index;
            this.width = width;
            this.height = height;
            this.kerningLeft = kerningLeft;
            this.kerningRight = kerningRight;
            this.ascent = ascent;
        }

        // OpenMW fontloader.cpp:642-645 @ f4bec41: advance is
        // width + kerningRight, with 0 replaced by FLT_MIN
        // (std::numeric_limits<float>::min(), the smallest
        // positive normal) when the glyph width is nonzero.
        // Java Float.MIN_VALUE is a denormal and the wrong
        // constant here.
        public float rawAdvance() {
            float advance = width + kerningRight;
            if (advance == 0.0f && width != 0.0f) {
                advance = 1.17549435e-38f;
            }
            return advance;
        }
    }

    private static final Glyph ZERO_GLYPH = new Glyph(-1, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);

    private final MwFont.Parsed parsed;
    private final TextEncoding encoding;
    private final float defaultHeight;
    private final Map<Integer, Glyph> byCodePoint = new HashMap<>();

    // OpenMW fontloader.cpp:631-679 @ f4bec41 (primary codes,
    // fallback codes, then omitted codes, in creation order;
    // later codes overwrite earlier ones for the same index,
    // which is what makes the omitted list effective).
    public RetainedFont(MwFont.Parsed parsed, TextEncoding fontEncoding) {
        this.parsed = parsed;
        this.encoding = fontEncoding;
        this.defaultHeight = parsed.fontSize;
        Glyph[] byIndex = new Glyph[256];
        for (MwFont.GlyphRec rec : parsed.glyphs) {
            Glyph glyph = new Glyph(rec.index, rec.width, rec.height,
                    rec.kerningLeft, rec.kerningRight, rec.ascent);
            byIndex[rec.index & 0xFF] = glyph;
            byCodePoint.put(getUnicode(rec.index, fontEncoding), glyph);
        }
        for (int[] fallback : ADDITIONAL) {
            byCodePoint.put(fallback[1], byIndex[fallback[0]]);
        }
        int[] omitted = {
            0x2022, 0x00A4, 0x00A7, 0x00B6,
            FONT_CODE_SELECTED, FONT_CODE_SELECTED_BACK
        };
        for (int codePoint : omitted) {
            byCodePoint.put(codePoint, ZERO_GLYPH);
        }
    }

    // OpenMW fontloader.cpp:203-215 @ f4bec41 (getUnicode): the
    // Polish WINDOWS_1250 remap (mapUtf8Char, :125-198) applies
    // before the encoding table, for every other encoding the
    // byte goes straight through the table. Composing the single
    // byte through ToUTF8 and utf8ToUnicode (:72-122) yields the
    // same code point as the table lookup.
    static int getUnicode(int unsignedByte, TextEncoding encoding) {
        int b = unsignedByte & 0xFF;
        if (encoding == TextEncoding.WINDOWS_1250) {
            b = TextEncoding.mapUtf8Char(b);
        }
        return encoding.unicodeForByte(b);
    }

    /** The glyph for a code point, or null when the font has none. */
    public Glyph glyphFor(int codePoint) {
        return byCodePoint.get(codePoint);
    }

    public boolean hasGlyph(int codePoint) {
        return byCodePoint.containsKey(codePoint);
    }

    /** .fnt fontSize (fontloader.cpp:496-498 @ f4bec41). */
    public float defaultHeight() {
        return defaultHeight;
    }

    /** The font encoding these glyphs were mapped through. */
    public TextEncoding encoding() {
        return encoding;
    }

    /** The retained parse, for the skin BMFont build (integrator). */
    public MwFont.Parsed parsed() {
        return parsed;
    }

    // OpenMW mwgui/bookpage.cpp:17-30 @ f4bec41 (getGlyphInfo
    // divides advance and bearingX by scale = defaultHeight /
    // guiFontSize, per field, in float) with the use at
    // bookpage.cpp:601-613 (int)(advance + bearingX), truncating
    // toward zero per glyph. A missing glyph contributes 0
    // (the empty optional at :20-21).
    public int advance(int codePoint, int guiFontSize) {
        Glyph glyph = byCodePoint.get(codePoint);
        if (glyph == null) {
            return 0;
        }
        float scale = defaultHeight / (float) guiFontSize;
        return (int) (glyph.rawAdvance() / scale + glyph.kerningLeft / scale);
    }

    /** Fallback (glyph index, code point) pairs for the BMFont build. */
    public static int[][] fallbackCodes() {
        return ADDITIONAL;
    }

    /** Printable omitted code points (zero-size upstream), for the BMFont build. */
    public static int[] omittedCodes() {
        return new int[] {0x2022, 0x00A4, 0x00A7, 0x00B6};
    }

    // OpenMW fontloader.cpp:520-629 @ f4bec41: additional.emplace
    // pairs (font glyph index, fallback Unicode code point). The
    // omitted.push_back calls interleaved in that range are in
    // the ctor's omitted list above.
    private static final int[][] ADDITIONAL = {
        {44, 0x201A}, {44, 0x201E}, {46, 0x2026}, {43, 0x2020},
        {216, 0x2021}, {94, 0x02C6}, {37, 0x2030}, {83, 0x0160},
        {60, 0x2039}, {79, 0x0152}, {90, 0x017D}, {39, 0x2018},
        {39, 0x2019}, {34, 0x201C}, {34, 0x201D}, {45, 0x2013},
        {45, 0x2014}, {126, 0x02DC}, {84, 0x2122}, {115, 0x0161},
        {62, 0x203A}, {111, 0x0153}, {122, 0x017E}, {89, 0x0178},
        {221, 0x00A6}, {34, 0x00A8}, {99, 0x00A9}, {45, 0x00AD},
        {114, 0x00AE}, {95, 0x00AF}, {51, 0x00B3}, {39, 0x00B4},
        {44, 0x00B8}, {49, 0x00B9}, {65, 0x00C0}, {65, 0x00C1},
        {65, 0x00C2}, {65, 0x00C3}, {69, 0x00C8}, {69, 0x00CA},
        {69, 0x00CB}, {73, 0x00CC}, {73, 0x00CD}, {73, 0x00CE},
        {73, 0x00CF}, {68, 0x00D0}, {79, 0x00D2}, {79, 0x00D3},
        {79, 0x00D4}, {79, 0x00D5}, {120, 0x00D7}, {79, 0x00D8},
        {85, 0x00D9}, {85, 0x00DA}, {85, 0x00DB}, {89, 0x00DD},
        {97, 0x00E3}, {100, 0x00F0}, {111, 0x00F5}, {111, 0x00F8},
        {121, 0x00FD}, {69, 0x0401}, {137, 0x0451},
        {124, FONT_CODE_CURSOR}, {95, FONT_CODE_NOT_DEFINED},
    };
}
