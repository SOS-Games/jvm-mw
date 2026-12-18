package io.github.jvmmw.ui;

import io.github.jvmmw.esm.TextEncoding;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Retained named bitmap fonts: DefaultFont and ScrollFont plus
 * their "Journalbook " aliases, loaded from the VFS the way
 * OpenMW's FontLoader loads them
 * (components/fontloader/fontloader.cpp:247-294 @ f4bec41).
 * Bitmap fonts register under both the plain id and
 * "Journalbook &lt;id&gt;" with identical metrics
 * (fontloader.cpp:693-699 @ f4bec41), so lookup strips the
 * prefix and answers for both names.
 *
 * <p>The Fallback file stems (Fonts_Font_0, Fonts_Font_2 at
 * fontloader.cpp:253-254) have no Java store yet; they arrive
 * as parameters to {@link #loadFonts}, and the TrueType
 * fallback stems MysticCards/DemonicLetters follow
 * fontloader.cpp:261-268. The .fnt/.tex pair is read through
 * the injected {@link ByteReader} (resource/TestData.java:103
 * readBytes in production). Building the libGDX skin fonts
 * from the retained parses is the integrator's MwFont/GameFonts
 * step; this class retains metrics only and builds no BMFont.
 */
public final class FontRegistry {
    /** VFS byte source for font files (TestData.readBytes). */
    @FunctionalInterface
    public interface ByteReader {
        byte[] read(String vfsPath) throws IOException;
    }

    private static final String JOURNALBOOK_PREFIX = "Journalbook ";
    private static final String DEFAULT_FONT_ID = "DefaultFont";
    private static final String SCROLL_FONT_ID = "ScrollFont";

    private final TextEncoding fontEncoding;
    private final Map<String, RetainedFont> fonts = new HashMap<>();

    public FontRegistry(TextEncoding fontEncoding) {
        this.fontEncoding = fontEncoding;
    }

    // OpenMW fontloader.cpp:235-238 @ f4bec41 (FontLoader ctor
    // maps WINDOWS_1252 data to CP437 font files).
    public static FontRegistry forDataEncoding(TextEncoding dataEncoding) {
        return new FontRegistry(dataEncoding.fontEncoding());
    }

    public TextEncoding fontEncoding() {
        return fontEncoding;
    }

    // OpenMW fontloader.cpp:249-251 and :730-736 @ f4bec41:
    // the default font id is "DefaultFont" (also the TextStyle
    // default at mwgui/formatting.hpp:17).
    public String defaultFontName() {
        return DEFAULT_FONT_ID;
    }

    // OpenMW fontloader.cpp:693-699 @ f4bec41: the same parsed
    // font registers under its id and under "Journalbook "+id.
    public void register(String fontId, RetainedFont font) {
        fonts.put(fontId, font);
        fonts.put(JOURNALBOOK_PREFIX + fontId, font);
    }

    public void registerParsed(String fontId, MwFont.Parsed parsed) {
        register(fontId, new RetainedFont(parsed, fontEncoding));
    }

    // "Journalbook X" and plain "X" resolve to the same retained
    // font (fontloader.cpp:693-699 @ f4bec41).
    public RetainedFont get(String fontName) {
        if (fontName == null) {
            return null;
        }
        RetainedFont font = fonts.get(fontName);
        if (font == null && fontName.startsWith(JOURNALBOOK_PREFIX)) {
            font = fonts.get(fontName.substring(JOURNALBOOK_PREFIX.length()));
        }
        return font;
    }

    public boolean exists(String fontName) {
        return get(fontName) != null;
    }

    // OpenMW fontloader.cpp:247-269 @ f4bec41 (loadFonts): the
    // Fallback stems first, then the TrueType fallbacks when a
    // font did not load and the stem was not already the
    // fallback name. MonoFont (DejaVuLGCSansMono, :259) is a
    // TrueType font and stays out of this bitmap registry.
    public void loadFonts(ByteReader reader, String defaultFontStem, String scrollFontStem) {
        loadFont(DEFAULT_FONT_ID, defaultFontStem, reader);
        loadFont(SCROLL_FONT_ID, scrollFontStem, reader);
        if (!exists(DEFAULT_FONT_ID) && !defaultFontStem.equalsIgnoreCase("MysticCards")) {
            loadFont(DEFAULT_FONT_ID, "MysticCards", reader);
        }
        if (!exists(SCROLL_FONT_ID) && !scrollFontStem.equalsIgnoreCase("DemonicLetters")) {
            loadFont(SCROLL_FONT_ID, "DemonicLetters", reader);
        }
    }

    // OpenMW fontloader.cpp:271-294 @ f4bec41 (loadFont): prefer
    // fonts/&lt;stem&gt;.fnt, whose atlas is fonts/&lt;texName&gt;.tex
    // with the name from the .fnt header (:442-449). The .omwfont
    // TrueType branch (:284-291, loadTrueTypeFont :296-386) is
    // not ported in this chunk. Unlike upstream, which only
    // logs a missing .fnt (:293), a missing .tex still throws
    // through the reader, matching mVFS-&gt;get at :449.
    // Returns true when the font registered.
    public boolean loadFont(String fontId, String fileStem, ByteReader reader) {
        byte[] fntBytes;
        try {
            fntBytes = reader.read("fonts/" + fileStem + ".fnt");
        } catch (IOException e) {
            System.err.println("Font '" + fileStem + "' is not found.");
            return false;
        }
        MwFont.Parsed parsed = MwFont.parse(fntBytes);
        String texPath = "fonts/" + parsed.texName.toLowerCase(Locale.ROOT) + ".tex";
        try {
            reader.read(texPath);
        } catch (IOException e) {
            throw new IllegalStateException("Font atlas not found: " + texPath, e);
        }
        registerParsed(fontId, parsed);
        return true;
    }
}
