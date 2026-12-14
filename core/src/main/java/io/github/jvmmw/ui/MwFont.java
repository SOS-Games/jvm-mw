package io.github.jvmmw.ui;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.BitmapFont;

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
        buf.getInt();
        buf.getInt();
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

    /** Build a BitmapFont from .fnt and .tex bytes. Writes temp files for libGDX. */
    public static BitmapFont build(byte[] fntBytes, byte[] texBytes) throws IOException {
        Parsed parsed = parse(fntBytes);
        ByteBuffer tex = ByteBuffer.wrap(texBytes).order(ByteOrder.LITTLE_ENDIAN);
        int width = tex.getInt();
        int height = tex.getInt();
        if (width <= 0 || height <= 0 || texBytes.length < 8 + width * height * 4) {
            throw new IOException("Bad font atlas size " + width + "x" + height);
        }
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.getPixels().put(texBytes, 8, width * height * 4);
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
        List<String> charLines = new ArrayList<>(224);
        for (GlyphRec g : parsed.glyphs) {
            if (g.index < 32) {
                continue;
            }
            int x = Math.round(g.tlx * width);
            int y = Math.round(g.tly * height);
            int w = Math.round(g.trx * width) - x;
            int h = Math.round(g.bly * height) - y;
            int advance = Math.round(g.width + g.kerningRight);
            if (w <= 0 || h <= 0) {
                if (g.index != 32) {
                    continue;
                }
                // Space: no ink, advance only, parked on a transparent pixel.
                x = 0;
                y = 0;
                w = 1;
                h = 1;
                advance = Math.max(1, advance);
            }
            if (advance == 0 && g.width != 0f) {
                advance = 1;
            }
            int yoffset = Math.round(parsed.fontSize - g.ascent);
            charLines.add("char id=" + g.index + " x=" + x + " y=" + y
                + " width=" + w + " height=" + h
                + " xoffset=" + Math.round(g.kerningLeft) + " yoffset=" + yoffset
                + " xadvance=" + advance + " page=0 chnl=15");
        }
        fnt.append("chars count=").append(charLines.size()).append('\n');
        for (String line : charLines) {
            fnt.append(line).append('\n');
        }
        Path fntPath = dir.resolve("mwfont.fnt");
        Files.writeString(fntPath, fnt.toString(), StandardCharsets.UTF_8);
        return new BitmapFont(new FileHandle(fntPath.toFile()));
    }
}
