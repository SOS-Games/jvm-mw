package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.TiledDrawable;

import io.github.sosgames.engine.ui.StripDrawable;

import io.github.sosgames.engine.ui.FrameDrawable;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.resource.TestData;
import io.github.sosgames.engine.gl.DdsDecode;
import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.DdsParser;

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
    /**
     * One book button's three state images (upstream MyGUI states:
     * Normal/idle, Highlighted/over, Pushed/pressed,
     * openmw_book.layout:11-32 @ f4bec41).
     */
    public record BookButtonArt(com.badlogic.gdx.scenes.scene2d.utils.Drawable idle,
                                com.badlogic.gdx.scenes.scene2d.utils.Drawable over,
                                com.badlogic.gdx.scenes.scene2d.utils.Drawable pressed) {
    }

    /**
     * Book window button art per button; a button is null when any
     * of its state textures is unavailable (the screen then keeps
     * its text-button fallback for that button).
     */
    public record BookButtons(BookButtonArt take, BookButtonArt prev, BookButtonArt next,
                              BookButtonArt close) {
    }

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
    private final BookButtons bookButtons;

    private MenuTextures(FrameDrawable panel, FrameDrawable thinPanel, FrameDrawable buttonUp,
        FrameDrawable buttonDown, FrameDrawable buttonOver,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable divider,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollTrack,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable scrollKnob,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable titlePlate,
        com.badlogic.gdx.scenes.scene2d.utils.Drawable bookBackground,
        FrameDrawable pinUp, FrameDrawable pinDown, BookButtons bookButtons) {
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
        this.bookButtons = bookButtons;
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

    /**
     * Book window button art (textures\\tx_menubook_{take,prev,next,close}_{idle,over,pressed}.dds,
     * openmw_book.layout:11-32 @ f4bec41), or null when no button
     * art loaded. Individual buttons may still be null; see
     * {@link BookButtons}.
     */
    public BookButtons bookButtons() {
        return bookButtons;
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
            // Bottom bar: one strip, the same art as the top top
            // strip (not the sheet's bottom row pieces).
            panel.setBottomUsesTopStrip(true);
            // The caption bar is its own row inside the frame
            // (UiWindow.frame), so the panel top border stays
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
            // Book buttons (openmw_book.layout:11-32 @ f4bec41): each
            // button loads independently; a missing state texture
            // drops only that button to the text fallback.
            BookButtons bookButtons;
            try {
                bookButtons = loadBookButtons(cache);
            } catch (Exception buttonsError) {
                bookButtons = null;
            }
            return new MenuTextures(panel, thinPanel, up, down, over, divider, track, knob, titlePlate,
                bookBackground, pinUp, pinDown, bookButtons);
        } catch (Exception e) {
            try {
                Gdx.app.log("JVM-MW", "menu textures unavailable (" + e.getMessage() + "), using drawn panels");
            } catch (RuntimeException ignored) {
                // Headless without an app: stay quiet.
            }
            return null;
        }
    }

    private static BookButtons loadBookButtons(Map<String, TextureRegion> cache) {
        return new BookButtons(
            bookButtonArt(cache, "tx_menubook_take", false),
            bookButtonArt(cache, "tx_menubook_prev", false),
            bookButtonArt(cache, "tx_menubook_next", true),
            bookButtonArt(cache, "tx_menubook_close", false));
    }

    private static BookButtonArt bookButtonArt(Map<String, TextureRegion> cache, String stem,
        boolean cropRightStrip) {
        try {
            TextureRegion idle = piece(cache, stem + "_idle");
            TextureRegion over = piece(cache, stem + "_over");
            TextureRegion pressed = piece(cache, stem + "_pressed");
            if (cropRightStrip) {
                idle = cropNextStrip(idle);
                over = cropNextStrip(over);
                pressed = cropNextStrip(pressed);
            }
            return new BookButtonArt(
                new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(idle),
                new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(over),
                new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(pressed));
        } catch (Exception buttonError) {
            return null;
        }
    }

    /**
     * English NextPageBTN textures carry a 7px garbage strip on the
     * right edge at 64px wide; upstream crops the image to 57px
     * (bookwindow.cpp:61-67 @ f4bec41). Other widths pass through.
     */
    static TextureRegion cropNextStrip(TextureRegion region) {
        if (region.getRegionWidth() == 64) {
            return new TextureRegion(region, 0, 0, 57, region.getRegionHeight());
        }
        return region;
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
        // Nearest magnification: menu art is pixel art drawn through
        // the gui-scale viewport; linear mag blurs every element
        // past 1:1 (upstream rescales fonts by ceil(scale) instead,
        // fontloader.cpp:360 @ f4bec41; nearest is the atlas-side
        // equivalent for fixed-texel art).
        texture.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest,
            com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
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
     * height, through the shared engine-gl CPU decoder (first mip only;
     * pixel-exact against the decoder this replaced, see
     * MenuTexturesDecodeTest).
     */
    static byte[] decodeDds(byte[] data) {
        DdsImage image = DdsParser.parse(data, "menu texture");
        byte[] rgba = DdsDecode.decodeRgba(image);
        byte[] out = new byte[8 + rgba.length];
        ByteBuffer dst = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        dst.putInt(image.width);
        dst.putInt(image.height);
        System.arraycopy(rgba, 0, out, 8, rgba.length);
        return out;
    }

}
