package io.github.jvmmw.ui;

import io.github.jvmmw.resource.TestData;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The UI font from the player's own data files, through the VFS.
 * Tries the known font file names, extracts the font and its page
 * images to a temp folder (BitmapFont resolves pages by file name),
 * and falls back to the libGDX default font when nothing loads.
 * The fallback is logged once; a bad font file never stops startup.
 */
public final class GameFonts {
    private static final String[] CANDIDATES = {
        "fonts/font_1.fnt",
        "font_1.fnt",
        "fonts/Font 1.fnt",
        "Font 1.fnt",
        "fonts/font1.fnt",
        "font1.fnt"
    };
    private static final String[] PAGE_EXTENSIONS = {".png", ".tga", ".bmp", ".jpg", ".dds"};

    private GameFonts() {
    }

    public static BitmapFont loadDefault() {
        BitmapFont magic = tryMagicCards();
        if (magic != null) {
            return magic;
        }
        for (String candidate : CANDIDATES) {
            BitmapFont font = tryLoad(candidate);
            if (font != null) {
                return bigger(font, 16);
            }
        }
        logFallback();
        return bigger(new BitmapFont(), 15);
    }

    /**
     * The registry DefaultFont as a skin font, scaled to the GUI
     * font size (guiFontSize / fileFontSize, so ink tracks the
     * measurer scale). Null when the registry has no such font or
     * its atlas cannot be read; callers fall back to
     * {@link #loadDefault()}.
     */
    public static BitmapFont loadDefault(FontRegistry fonts, FontRegistry.ByteReader reader, int guiFontSize) {
        return loadNamed(fonts, reader, fonts.defaultFontName(), guiFontSize);
    }

    /** One named registry font as a skin font; null when unavailable. */
    public static BitmapFont loadNamed(FontRegistry fonts, FontRegistry.ByteReader reader,
                                       String fontName, int guiFontSize) {
        try {
            RetainedFont retained = fonts.get(fontName);
            if (retained == null) {
                return null;
            }
            MwFont.Parsed parsed = retained.parsed();
            String texPath = "fonts/" + parsed.texName.toLowerCase(java.util.Locale.ROOT) + ".tex";
            byte[] tex = reader.read(texPath);
            BitmapFont font = MwFont.build(parsed, tex, fonts.fontEncoding());
            if (parsed.fontSize > 0) {
                font.getData().setScale(guiFontSize / parsed.fontSize);
            }
            try {
                Gdx.app.log("JVM-MW", "ui font from registry: " + fontName);
            } catch (RuntimeException e) {
                // No app yet (headless): stay quiet.
            }
            return font;
        } catch (Exception e) {
            return null;
        }
    }

    /** Two points larger than the given native size. */
    private static BitmapFont bigger(BitmapFont font, int baseSize) {
        if (baseSize > 0) {
            font.getData().setScale((baseSize + 2f) / baseSize);
        }
        return font;
    }

    /** The real Morrowind menu font (Magic Cards) from the player's data. */
    private static BitmapFont tryMagicCards() {
        try {
            byte[] fnt = TestData.readBytes("fonts/magic_cards_regular.fnt");
            MwFont.Parsed parsed = MwFont.parse(fnt);
            String texPath = "fonts/" + parsed.texName.toLowerCase(java.util.Locale.ROOT) + ".tex";
            byte[] tex = TestData.readBytes(texPath);
            BitmapFont font = MwFont.build(fnt, tex);
            int baseSize = Math.round(parsed.fontSize);
            if (baseSize > 0) {
                font.getData().setScale((baseSize + 2f) / baseSize);
            }
            Gdx.app.log("JVM-MW", "ui font from data: Magic Cards");
            return font;
        } catch (Exception e) {
            return null;
        }
    }

    private static BitmapFont tryLoad(String vfsPath) {
        try {
            byte[] fnt = TestData.readBytes(vfsPath);
            Path dir = Files.createTempDirectory("jvmmw-ui-font-");
            String base = vfsPath.substring(vfsPath.lastIndexOf('/') + 1);
            String stem = base.endsWith(".fnt") ? base.substring(0, base.length() - 4) : base;
            String dirPrefix = vfsPath.substring(0, vfsPath.lastIndexOf('/') + 1);
            for (String ext : PAGE_EXTENSIONS) {
                try {
                    byte[] page = TestData.readBytes(dirPrefix + stem + ext);
                    Files.write(dir.resolve(stem + ext), page);
                } catch (IOException e) {
                    // Not every extension exists; the .fnt names the real pages.
                }
            }
            Path fntPath = dir.resolve(base);
            Files.write(fntPath, fnt);
            BitmapFont font = new BitmapFont(new FileHandle(fntPath.toFile()));
            Gdx.app.log("JVM-MW", "ui font from data: " + vfsPath);
            return font;
        } catch (Exception e) {
            return null;
        }
    }

    private static void logFallback() {
        try {
            Gdx.app.log("JVM-MW", "ui font: no game font loaded, using default font");
        } catch (RuntimeException e) {
            // No app yet (headless): stay quiet.
        }
    }
}
