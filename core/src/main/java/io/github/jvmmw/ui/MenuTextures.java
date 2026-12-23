package io.github.jvmmw.ui;

import io.github.jvmmw.resource.TestData;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

/**
 * The original menu frame pieces from Morrowind.bsa, decoded to textures:
 * thin borders for windows, button frames for buttons. Returns null when
 * the data is not there, so the caller keeps the procedural fallback.
 */
public final class MenuTextures {
    private final FrameDrawable panel;
    private final FrameDrawable thinPanel;
    private final FrameDrawable buttonUp;
    private final FrameDrawable buttonDown;
    private final FrameDrawable buttonOver;
    private final com.badlogic.gdx.scenes.scene2d.utils.Drawable divider;
    private final com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollTrack;
    private final com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollKnob;
    private final com.badlogic.gdx.scenes.scene2d.utils.Drawable titlePlate;
    private final com.badlogic.gdx.scenes.scene2d.utils.Drawable bookBackground;
    private final FrameDrawable pinUp;
    private final FrameDrawable pinDown;

    private MenuTextures(FrameDrawable panel, FrameDrawable thinPanel, FrameDrawable buttonUp,
        FrameDrawable buttonDown, FrameDrawable buttonOver,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable divider,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollTrack,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollKnob,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable titlePlate,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable bookBackground,
        FrameDrawable pinUp, FrameDrawable pinDown) {
        this.panel = panel;
        this.thinPanel = thinPanel;
        this.buttonUp = buttonUp;
        this.buttonDown = buttonDown;
        this.buttonOver = buttonOver;
        this.divider = divider;
        this.scrollTrack = scrollTrack;
        this.scrollKnob = scrollKnob;
        this.titlePlate = titlePlate;
        this.bookBackground = bookBackground;
        this.pinUp = pinUp;
        this.pinDown = pinDown;
    }

    /** Thin rule under window titles. */
    public com.badlogic.gdx.scenes.scene2d.utils.Drawable divider() {
        return divider;
    }

    public com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollTrack() {
        return scrollTrack;
    }

    public com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollKnob() {
        return scrollKnob;
    }

    public FrameDrawable panel() {
        return panel;
    }

    /** Thin box border (MW_Box / MW_ItemView): 2px frame over black fill. */
    public FrameDrawable thinPanel() {
        return thinPanel;
    }

    /** Window caption plate background (see TitlePlate); never null when load() succeeds. */
    public com.badlogic.gdx.scenes.scene2d.utils.Drawable titlePlate() {
        return titlePlate;
    }

    /**
     * Book page background (textures\tx_menubook.dds, the parchment
     * spread behind OpenMW's book text, openmw_book.layout:8
     * @ f4bec41), or null when the texture is unavailable.
     */
    public com.badlogic.gdx.scenes.scene2d.utils.Drawable bookBackground() {
        return bookBackground;
    }

    public FrameDrawable buttonUp() {
        return buttonUp;
    }

    public FrameDrawable buttonDown() {
        return buttonDown;
    }

    /** Pin-up button art (menu_rightbuttonup_* pieces; buttonUp fallback). */
    public FrameDrawable pinUp() {
        return pinUp;
    }

    /** Pin-down (pressed) button art (menu_rightbuttondown_* pieces; buttonDown fallback). */
    public FrameDrawable pinDown() {
        return pinDown;
    }

    public FrameDrawable buttonOver() {
        return buttonOver;
    }

    public static MenuTextures load() {
        try {
            Map<String, TextureRegion> cache = new HashMap<>();
            // OpenMW files/data/mygui/openmw_windows.skin.xml:728-733 @ f4bec41
            // (MW_Window_Pinnable): fill is BlackBG stretched over the whole
            // window; BlackBG (same file:5-6) is texture "transparent" tinted
            // #{fontcolour=background}, i.e. black, not the old blue fill.
            // Fill alpha 0.84 is the OpenMW menu transparency default
            // (openmw.cfg "menu transparency" 0.84 @ f4bec41).
            FrameDrawable panel = new FrameDrawable(frame(cache, "menu_thick_border_", null),
                new Color(0f, 0f, 0f, 0.84f));
            // Client margin (same file:733, offset "8 28 240 220" in the 256px
            // design): 8px on left/right/bottom; the 28px top includes the
            // caption strip, which screens reserve via the layout TitlePlate
            // overlaps, so the symmetric padding only carries the 8px sides.
            // No extra padding inside the frame: the outer
            // border sits directly against the caption row
            // (top) and the inner ring (sides/bottom).
            // The stage scales the whole interface from an 800x600 design
            // size (like OpenMW); the border gets a little extra on top.
            panel.setScale(2f);
            // Skin border size (same file:736-753 @ f4bec41): TB_T is 4px tall,
            // TB_L 4px wide, TB_TL corner 4x4, all in design px.
            panel.setBorderThickness(4f);
            // The caption bar is its own row inside the frame
            // (MwWindow.frame), so the panel top border stays
            // the same thickness as the sides (the outer border
            // of the three-row top stack).
            TextureRegion[] buttonPieces = frame(cache, "menu_button_frame_", null);
            FrameDrawable up = new FrameDrawable(buttonPieces, new Color(0.05f, 0.06f, 0.12f, 1f));
            up.setPadding(10f, 6f);
            FrameDrawable down = new FrameDrawable(buttonPieces, new Color(0.03f, 0.04f, 0.09f, 1f));
            down.setPadding(10f, 6f);
            FrameDrawable over = new FrameDrawable(buttonPieces, new Color(0.10f, 0.12f, 0.22f, 1f));
            over.setPadding(10f, 6f);
            // Thin box border for MW_Box (avatar box) and MW_ItemView
            // (scroll pane): button-frame pieces at a 2px border over
            // the window panel's black fill.
            FrameDrawable thinPanel = new FrameDrawable(buttonPieces, new Color(0f, 0f, 0f, 0.84f));
            thinPanel.setBorderThickness(2f);
            // Our TiledDrawable reports the strip's natural size as
            // its minimum, so divider rows take the texture height
            // and the tiles fit exactly.
            com.badlogic.gdx.scenes.scene2d.utils.Drawable divider =
                new TiledDrawable(piece(cache, "menu_divider"));
            com.badlogic.gdx.scenes.scene2d.utils.Drawable track =
                new StripDrawable(piece(cache, "menu_scroll_vertbar_vert"), 14f);
            com.badlogic.gdx.scenes.scene2d.utils.Drawable knob =
                new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                    piece(cache, "menu_scroll_scroller_middle"));
            if (FrameDrawableWhite.region() != null) {
                FrameDrawable.setWhitePixel(FrameDrawableWhite.region());
            }
            // Caption plate. OpenMW files/data/mygui/openmw_windows.skin.xml:434-444
            // @ f4bec41 (HB_ALL, the MW_Caption plate) is built from the
            // menu_head_block_* pieces (same file:374-432). Guarded in its own
            // try/catch: a missing piece must not fail the whole load, so fall
            // back to the button-frame pieces over a black fill (already loaded
            // above, hence this fallback cannot fail on texture grounds).
            com.badlogic.gdx.scenes.scene2d.utils.Drawable titlePlate;
            try {
                titlePlate = new FrameDrawable(
                    frame(cache, "menu_head_block_", "menu_head_block_middle"),
                    new Color(0f, 0f, 0f, 1f));
            } catch (Exception plateError) {
                titlePlate = new FrameDrawable(buttonPieces, new Color(0f, 0f, 0f, 1f));
            }
            // Pin button art (openmw_windows.skin.xml PinUp/PinDown @ f4bec41):
            // menu_rightbuttonup/down_* pieces, guarded like the plate above.
            FrameDrawable pinUp;
            FrameDrawable pinDown;
            try {
                pinUp = new FrameDrawable(
                    frame(cache, "menu_rightbuttonup_", "menu_rightbuttonup_center"),
                    new Color(0.05f, 0.06f, 0.12f, 1f));
                pinDown = new FrameDrawable(
                    frame(cache, "menu_rightbuttondown_", "menu_rightbuttondown_center"),
                    new Color(0.03f, 0.04f, 0.09f, 1f));
            } catch (Exception pinError) {
                pinUp = up;
                pinDown = down;
            }
            Gdx.app.log("JVM-MW", "menu textures from data");
            com.badlogic.gdx.scenes.scene2d.utils.Drawable bookBackground;
            try {
                bookBackground = new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                    region("textures/tx_menubook.dds"));
            } catch (Exception bookError) {
                bookBackground = null;
            }
            return new MenuTextures(panel, thinPanel, up, down, over, divider, track, knob, titlePlate,
                bookBackground, pinUp, pinDown);
        } catch (Exception e) {
            try {
                Gdx.app.log("JVM-MW", "menu textures unavailable (" + e.getMessage() + "), using drawn panels");
            } catch (RuntimeException ignored) {
                // Headless without an app: stay quiet.
            }
            return null;
        }
    }

    /** Eight frame pieces plus a center (null for a flat fill), in 3x3 order. */
    private static TextureRegion[] frame(Map<String, TextureRegion> cache, String prefix,
        String centerStem) throws Exception {
        return new TextureRegion[] {
            piece(cache, prefix + "top_left_corner"),
            piece(cache, prefix + "top"),
            piece(cache, prefix + "top_right_corner"),
            piece(cache, prefix + "left"),
            centerStem == null ? null : piece(cache, centerStem),
            piece(cache, prefix + "right"),
            piece(cache, prefix + "bottom_left_corner"),
            piece(cache, prefix + "bottom"),
            piece(cache, prefix + "bottom_right_corner")
        };
    }

    private static TextureRegion piece(Map<String, TextureRegion> cache, String stem) throws Exception {
        TextureRegion region = cache.get(stem);
        if (region == null) {
            region = region("textures/" + stem + ".dds");
            cache.put(stem, region);
        }
        return region;
    }

    public static TextureRegion region(String vfsPath) throws Exception {
        byte[] rgba = decodeDds(TestData.readBytes(vfsPath));
        int w = ((rgba[3] & 0xFF) << 24) | ((rgba[2] & 0xFF) << 16) | ((rgba[1] & 0xFF) << 8) | (rgba[0] & 0xFF);
        int h = ((rgba[7] & 0xFF) << 24) | ((rgba[6] & 0xFF) << 16) | ((rgba[5] & 0xFF) << 8) | (rgba[4] & 0xFF);
        Pixmap pixmap = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        ByteBuffer pixels = pixmap.getPixels();
        pixels.put(rgba, 8, w * h * 4);
        // The Texture upload reads the pixel buffer from its current
        // position; the put above leaves it at the end, so rewind first.
        pixels.rewind();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return new TextureRegion(texture);
    }

    /** Holder for the shared white pixel so FrameDrawable stays texture-free to construct. */
    private static final class FrameDrawableWhite {
        private static TextureRegion region;

        static TextureRegion region() throws Exception {
            if (region == null) {
                Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
                pixmap.setColor(1f, 1f, 1f, 1f);
                pixmap.fill();
                region = new TextureRegion(new Texture(pixmap));
                pixmap.dispose();
            }
            return region;
        }
    }

    /**
     * Decode one DDS to RGBA bytes prefixed with little-endian width and
     * height. Handles DXT1/3/5 and uncompressed 24/32bpp. First mip only.
     */
    static byte[] decodeDds(byte[] data) {
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt() != 0x20534444 || buf.getInt() != 124) {
            throw new IllegalArgumentException("Not a DDS file");
        }
        buf.getInt();
        int height = buf.getInt();
        int width = buf.getInt();
        buf.position(buf.position() + 12 + 44);
        buf.getInt(); // pixel format size
        int pfFlags = buf.getInt();
        int fourCC = buf.getInt();
        int rgbBits = buf.getInt();
        int rMask = buf.getInt();
        int gMask = buf.getInt();
        int bMask = buf.getInt();
        int aMask = buf.getInt();
        buf.position(128);
        byte[] out = new byte[8 + width * height * 4];
        ByteBuffer dst = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        dst.putInt(width);
        dst.putInt(height);
        byte[] rgba = new byte[width * height * 4];
        if ((pfFlags & 0x4) != 0) {
            decodeDxt(buf, rgba, width, height, fourCC);
        } else {
            decodeRaw(buf, rgba, width, height, rgbBits, rMask, gMask, bMask, aMask);
        }
        System.arraycopy(rgba, 0, out, 8, rgba.length);
        return out;
    }

    private static void decodeRaw(ByteBuffer buf, byte[] rgba, int width, int height,
        int rgbBits, int rMask, int gMask, int bMask, int aMask) {
        int bytes = rgbBits / 8;
        for (int i = 0; i < width * height; i++) {
            int p = 0;
            for (int k = 0; k < bytes; k++) {
                p |= (buf.get() & 0xFF) << (k * 8);
            }
            int o = i * 4;
            rgba[o] = (byte) channel(p, rMask);
            rgba[o + 1] = (byte) channel(p, gMask);
            rgba[o + 2] = (byte) channel(p, bMask);
            rgba[o + 3] = (byte) (aMask == 0 ? 255 : channel(p, aMask));
        }
    }

    private static int channel(int pixel, int mask) {
        if (mask == 0) {
            return 0;
        }
        int shift = Integer.numberOfTrailingZeros(mask);
        int bits = Integer.bitCount(mask);
        int v = (pixel & mask) >>> shift;
        int max = (1 << bits) - 1;
        return max == 0 ? 0 : v * 255 / max;
    }

    private static void decodeDxt(ByteBuffer buf, byte[] rgba, int width, int height, int fourCC) {
        boolean alpha = fourCC != 0x31545844; // not DXT1
        boolean dxt3 = fourCC == 0x33545844;
        int blocksX = (width + 3) / 4;
        int blocksY = (height + 3) / 4;
        for (int by = 0; by < blocksY; by++) {
            for (int bx = 0; bx < blocksX; bx++) {
                if (alpha && !dxt3) {
                    decodeAlphaInterp(buf, rgba, width, height, bx, by);
                } else if (alpha) {
                    decodeAlpha4(buf, rgba, width, height, bx, by);
                }
                int c0 = buf.getShort() & 0xFFFF;
                int c1 = buf.getShort() & 0xFFFF;
                int bits = buf.getInt();
                int[] colors = new int[4];
                colors[0] = rgb565(c0);
                colors[1] = rgb565(c1);
                if (c0 > c1 || alpha) {
                    colors[2] = mix(colors[0], colors[1], 1, 3);
                    colors[3] = mix(colors[0], colors[1], 2, 3);
                } else {
                    colors[2] = mix(colors[0], colors[1], 1, 2);
                    colors[3] = 0x00000000;
                }
                for (int i = 0; i < 16; i++) {
                    int x = bx * 4 + (i & 3);
                    int y = by * 4 + (i >> 2);
                    if (x >= width || y >= height) {
                        continue;
                    }
                    int index = (bits >>> (i * 2)) & 3;
                    int o = (y * width + x) * 4;
                    int col = colors[index];
                    rgba[o] = (byte) (col >>> 16);
                    rgba[o + 1] = (byte) (col >>> 8);
                    rgba[o + 2] = (byte) col;
                    if (alpha) {
                        rgba[o + 3] = (byte) alphaAt(rgba, o);
                    } else {
                        rgba[o + 3] = (byte) (index == 3 && c0 <= c1 ? 0 : 255);
                    }
                }
            }
        }
    }

    // Alpha helpers stash decoded alpha into rgba[o+3] slots as they go.
    private static int alphaAt(byte[] rgba, int offset) {
        return rgba[offset + 3] & 0xFF;
    }

    private static void decodeAlpha4(ByteBuffer buf, byte[] rgba, int width, int height, int bx, int by) {
        long bits = 0;
        for (int i = 0; i < 8; i++) {
            bits |= (long) (buf.get() & 0xFF) << (i * 8);
        }
        for (int i = 0; i < 16; i++) {
            int x = bx * 4 + (i & 3);
            int y = by * 4 + (i >> 2);
            if (x >= width || y >= height) {
                continue;
            }
            int a = (int) ((bits >>> (i * 4)) & 0xF);
            rgba[(y * width + x) * 4 + 3] = (byte) (a * 17);
        }
    }

    private static void decodeAlphaInterp(ByteBuffer buf, byte[] rgba, int width, int height, int bx, int by) {
        int a0 = buf.get() & 0xFF;
        int a1 = buf.get() & 0xFF;
        int[] alphas = new int[8];
        alphas[0] = a0;
        alphas[1] = a1;
        if (a0 > a1) {
            for (int i = 1; i <= 6; i++) {
                alphas[1 + i] = ((7 - i) * a0 + i * a1) / 7;
            }
        } else {
            for (int i = 1; i <= 4; i++) {
                alphas[1 + i] = ((5 - i) * a0 + i * a1) / 5;
            }
            alphas[6] = 0;
            alphas[7] = 255;
        }
        long bits = 0;
        byte[] raw = new byte[6];
        buf.get(raw);
        for (int i = 0; i < 6; i++) {
            bits |= (long) (raw[i] & 0xFF) << (i * 8);
        }
        for (int i = 0; i < 16; i++) {
            int x = bx * 4 + (i & 3);
            int y = by * 4 + (i >> 2);
            if (x >= width || y >= height) {
                continue;
            }
            int index = (int) ((bits >>> (i * 3)) & 7);
            rgba[(y * width + x) * 4 + 3] = (byte) alphas[index];
        }
    }

    private static int rgb565(int c) {
        int r = (c >> 11) & 0x1F;
        int g = (c >> 5) & 0x3F;
        int b = c & 0x1F;
        return ((r * 255 / 31) << 16) | ((g * 255 / 63) << 8) | (b * 255 / 31);
    }

    private static int mix(int a, int b, int num, int den) {
        int r = (((a >> 16) & 0xFF) * (den - num) + ((b >> 16) & 0xFF) * num) / den;
        int g = (((a >> 8) & 0xFF) * (den - num) + ((b >> 8) & 0xFF) * num) / den;
        int bl = ((a & 0xFF) * (den - num) + (b & 0xFF) * num) / den;
        return (r << 16) | (g << 8) | bl;
    }
}
