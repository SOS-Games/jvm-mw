package io.github.jvmmw.ui;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;

import io.github.jvmmw.esm.TextEncoding;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Morrowind bitmap fonts (.fnt + .tex), read the way OpenMW reads them:
 * a float size, two one-valued ints, a 284-byte atlas name, then 256
 * glyphs of 14 floats. The atlas is white ink carried in alpha. The
 * parsed glyphs are written out as a libGDX BMFont .fnt plus PNG page,
 * which BitmapFont then loads through its well-tested path.
 */
public final class MwFont {
    /** One glyph: UV corners are fractions of the atlas, the rest are pixels. */
    public static final class GlyphRec {
        public int index;
        public float tlx;
        public float tly;
        public float trx;
        public float bly;
        public float width;
        public float height;
        public float kerningLeft;
        public float kerningRight;
        public float ascent;
    }

    public static final class Parsed {
        public float fontSize;
        public String texName = "";
        public final List<GlyphRec> glyphs = new ArrayList<>(256);
    }

    private MwFont() {
    }

    public static Parsed parse(byte[] fntBytes) {
        ByteBuffer buf = ByteBuffer.wrap(fntBytes).order(ByteOrder.LITTLE_ENDIAN);
        Parsed parsed = new Parsed();
        parsed.fontSize = buf.getFloat();
        // OpenMW fontloader.cpp:417-430 @ f4bec41 reads two
        // one-valued header ints; warn (do not throw) when they
        // differ, so an odd-but-readable font still loads.
        int headerOne = buf.getInt();
        int headerTwo = buf.getInt();
        if (headerOne != 1 || headerTwo != 1) {
            System.err.println("MwFont: header ints are " + headerOne + ", " + headerTwo
                + " (expected 1, 1); continuing");
        }
        byte[] name = new byte[284];
        buf.get(name);
        int end = 0;
        while (end < name.length && name[end] != 0) {
            end++;
        }
        parsed.texName = new String(name, 0, end, StandardCharsets.ISO_8859_1).trim();
        for (int i = 0; i < 256; i++) {
            GlyphRec g = new GlyphRec();
            g.index = i;
            buf.getFloat(); // unused
            g.tlx = buf.getFloat();
            g.tly = buf.getFloat();
            g.trx = buf.getFloat();
            buf.getFloat(); // top_right.y matches top_left.y
            buf.getFloat(); // bottom_left.x matches top_left.x
            g.bly = buf.getFloat();
            buf.getFloat(); // bottom_right.x matches top_right.x
            buf.getFloat(); // bottom_right.y matches bottom_left.y
            g.width = buf.getFloat();
            g.height = buf.getFloat();
            g.kerningLeft = buf.getFloat();
            g.kerningRight = buf.getFloat();
            g.ascent = buf.getFloat();
            parsed.glyphs.add(g);
        }
        return parsed;
    }

    /**
     * Build a BitmapFont from .fnt and .tex bytes (CP437 font
     * encoding, the WINDOWS_1252 data default). Writes temp files
     * for libGDX.
     */
    public static BitmapFont build(byte[] fntBytes, byte[] texBytes) throws IOException {
        return build(parse(fntBytes), texBytes, TextEncoding.CP437);
    }

    /**
     * Build a BitmapFont from a retained parse and .tex bytes.
     * Char ids are Unicode code points through the font encoding
     * (fontloader.cpp:631-679 @ f4bec41), with fallback codes and
     * zero-size omitted codes emitted after the primaries, in
     * upstream creation order. A short atlas warns and pads with
     * transparent pixels instead of throwing.
     */
    public static BitmapFont build(Parsed parsed, byte[] texBytes, TextEncoding fontEncoding) throws IOException {
        if (texBytes.length < 8) {
            throw new IOException("Font atlas too short: " + texBytes.length + " bytes");
        }
        ByteBuffer tex = ByteBuffer.wrap(texBytes).order(ByteOrder.LITTLE_ENDIAN);
        int width = tex.getInt();
        int height = tex.getInt();
        if (width <= 0 || height <= 0) {
            throw new IOException("Bad font atlas size " + width + "x" + height);
        }
        long neededLong = (long) width * height * 4;
        if (neededLong > Integer.MAX_VALUE) {
            throw new IOException("Font atlas too large: " + width + "x" + height);
        }
        int needed = (int) neededLong;
        int available = Math.min(needed, texBytes.length - 8);
        if (available < needed) {
            System.err.println("MwFont: font atlas short (" + available + "/" + needed
                + " bytes); padding with transparent pixels");
        }
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.setColor(0f, 0f, 0f, 0f);
        pixmap.fill();
        pixmap.getPixels().put(texBytes, 8, available);
        Path dir = Files.createTempDirectory("jvmmw-mw-font-");
        try {
            String pageName = "mwfont.png";
            PixmapIO.writePNG(new FileHandle(dir.resolve(pageName).toFile()), pixmap);
        } finally {
            pixmap.dispose();
        }
        StringBuilder fnt = new StringBuilder(8192);
        int base = Math.round(parsed.fontSize);
        int lineHeight = Math.max(base + 1, Math.round(parsed.fontSize * 1.25f));
        fnt.append("info face=\"Morrowind\" size=").append(base)
            .append(" bold=0 italic=0 charset=\"\" unicode=1 stretchH=100 smooth=0 aa=1 padding=0,0,0,0 spacing=0,0 outline=0\n");
        fnt.append("common lineHeight=").append(lineHeight)
            .append(" base=").append(base)
            .append(" scaleW=").append(width).append(" scaleH=").append(height)
            .append(" pages=1 packed=0 alphaChnl=1 redChnl=4 greenChnl=4 blueChnl=4\n");
        fnt.append("page id=0 file=\"mwfont.png\"\n");
        List<String> charLines = charLines(parsed, width, height, fontEncoding);
        fnt.append("chars count=").append(charLines.size()).append('\n');
        for (String line : charLines) {
            fnt.append(line).append('\n');
        }
        Path fntPath = dir.resolve("mwfont.fnt");
        Files.writeString(fntPath, fnt.toString(), StandardCharsets.UTF_8);
        BitmapFont font = new BitmapFont(new FileHandle(fntPath.toFile()));
        // Nearest magnification so glyphs stay crisp when the gui
        // viewport upscales past 1:1 (see MenuTextures.region).
        for (com.badlogic.gdx.graphics.g2d.TextureRegion region : font.getRegions()) {
            if (region.getTexture() != null) {
                region.getTexture().setFilter(
                    com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest,
                    com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
            }
        }
        return font;
    }

    /**
     * The BMFont char lines for a parse (pure; headless-testable).
     * Primary codes come first, then fallback codes (overwriting
     * primaries on duplicates, as in the upstream Codes map),
     * then zero-size omitted codes.
     */
    static List<String> charLines(Parsed parsed, int width, int height, TextEncoding fontEncoding) {
        List<String> lines = new ArrayList<>(260);
        GlyphRec[] byIndex = new GlyphRec[256];
        for (GlyphRec g : parsed.glyphs) {
            byIndex[g.index & 0xFF] = g;
            if (g.index < 32) {
                continue;
            }
            int id = RetainedFont.getUnicode(g.index, fontEncoding);
            lines.add(charLine(id, g, parsed.fontSize, width, height));
        }
        for (int[] fallback : RetainedFont.fallbackCodes()) {
            int codePoint = fallback[1];
            if (codePoint < 0) {
                // FontCodeType cursor/not-defined keys are not text.
                continue;
            }
            GlyphRec g = byIndex[fallback[0] & 0xFF];
            if (g != null) {
                lines.add(charLine(codePoint, g, parsed.fontSize, width, height));
            }
        }
        for (int codePoint : RetainedFont.omittedCodes()) {
            lines.add("char id=" + codePoint + " x=0 y=0 width=0 height=0"
                + " xoffset=0 yoffset=0 xadvance=0 page=0 chnl=15");
        }
        return lines;
    }

    private static String charLine(int id, GlyphRec g, float fontSize, int width, int height) {
        int x = Math.round(g.tlx * width);
        int y = Math.round(g.tly * height);
        int w = Math.round(g.trx * width) - x;
        int h = Math.round(g.bly * height) - y;
        int advance = Math.round(g.width + g.kerningRight);
        if (w <= 0 || h <= 0) {
            // No ink (space-like): keep the file advance, parked on
            // a transparent pixel (fontloader.cpp:668-679 @ f4bec41).
            x = 0;
            y = 0;
            w = 1;
            h = 1;
        }
        if (advance == 0 && g.width != 0f) {
            // Upstream FLT_MIN advance rounds to one pixel here.
            advance = 1;
        }
        int yoffset = Math.round(fontSize - g.ascent);
        return "char id=" + id + " x=" + x + " y=" + y
            + " width=" + w + " height=" + h
            + " xoffset=" + Math.round(g.kerningLeft) + " yoffset=" + yoffset
            + " xadvance=" + advance + " page=0 chnl=15";
    }
}
