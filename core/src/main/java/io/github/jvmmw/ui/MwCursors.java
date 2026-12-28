package io.github.jvmmw.ui;

import io.github.jvmmw.resource.TestData;
import io.github.sosgames.engine.gl.DdsDecode;
import io.github.sosgames.engine.gl.DdsImage;
import io.github.sosgames.engine.gl.DdsParser;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Cursor;
import com.badlogic.gdx.graphics.Pixmap;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hardware mouse cursors from the Morrowind data textures, per
 * OpenMW's pointer resources: openmw_pointer.xml defines arrow
 * (textures/tx_cursor.dds, hotspot 7 0), the resize pointers over
 * tx_cursormove.dds, and drop_ground (textures/cursor_drop_ground.dds,
 * hotspot 0 24), all 32x32; windowmanagerimp.cpp:2440-2466
 * (createCursors) hands them to the SDL cursor manager with Uint8
 * hotspots. This port creates the same set through libGDX and sets
 * the arrow at install. The drop_ground pointer shows for the whole
 * item drag (upstream switches per drop validity at hud.cpp:226-238;
 * no can-place query exists here yet). Missing data keeps the
 * default system cursor.
 *
 * <p>Resize pointers: upstream's hover source is the {@code MW_Window}
 * skin family (openmw_windows.skin.xml @ f4bec41) — its border
 * {@code Action} widgets carry {@code Pointer} properties (TB_L/TB_R
 * hresize, TB_T/TB_B vresize, corners and their expanded strips
 * dresize/dresize2), and MyGUI's Window widget resizes when they are
 * dragged. This port has no edge-resize drag yet (the engine
 * WindowChrome drag listener only moves windows, and UiWindow draws
 * the frame as one background with no border actors), so no hover is
 * wired: showing a resize pointer here would promise a resize that
 * cannot happen. {@link #resizeCursorAt} encodes the upstream
 * edge/corner mapping purely, ready for the hover wiring that must
 * land together with edge-resize dragging — and must not override
 * the drop_ground pointer while an item drag is active.
 */
public final class MwCursors {
    private static final int SIZE = 32;
    private static final Map<String, Cursor> CURSORS = new LinkedHashMap<>();
    private static boolean installed;

    private MwCursors() {
    }

    /** Creates every pointer variant and sets the arrow. Safe to call once. */
    public static synchronized void install() {
        if (installed || Gdx.graphics == null) {
            return;
        }
        installed = true;
        try {
            Pixmap arrow = decode("textures/tx_cursor.dds");
            Pixmap move = decode("textures/tx_cursormove.dds");
            Pixmap drop = decode("textures/cursor_drop_ground.dds");
            put("arrow", arrow, 0, 7, 0);
            put("hresize", move, 0, 16, 14);
            put("vresize", rotate(move, 90), 90, 17, 16);
            put("dresize", rotate(move, -45), -45, 17, 15);
            put("dresize2", rotate(move, 45), 45, 15, 15);
            put("drop_ground", drop, 0, 0, 24);
            arrow.dispose();
            move.dispose();
            drop.dispose();
        } catch (Exception e) {
            CURSORS.clear();
            if (Gdx.app != null) {
                Gdx.app.log("JVM-MW", "custom cursors unavailable (" + e.getMessage()
                    + "), using the system cursor");
            }
            return;
        }
        set("arrow");
    }

    /** Sets a named pointer when installed; otherwise keeps the current cursor. */
    public static synchronized void set(String name) {
        Cursor cursor = CURSORS.get(name);
        if (cursor != null && Gdx.graphics != null) {
            Gdx.graphics.setCursor(cursor);
        }
    }

    public static synchronized boolean isInstalled() {
        return !CURSORS.isEmpty();
    }

    // MW_Window border geometry (openmw_windows.skin.xml @ f4bec41):
    // outer border Action widgets are 4px, the inner ring sits at
    // inset 4 with 4px width, so both rings span the outer 8px;
    // corner widgets are 4x4 with expanded strips 10px further
    // along each edge, so corner zones reach 14px along an edge.
    private static final float EDGE = 8f;
    private static final float CORNER = 14f;

    /**
     * Upstream resize-pointer hover mapping for an MW_Window border,
     * in window-local scene2d coords (origin bottom-left, y up):
     * left/right edges hresize, top/bottom vresize, corners
     * dresize (top-left, bottom-right) or dresize2 (top-right,
     * bottom-left) per the TB_* Pointer properties. Returns null
     * outside the border zones (keep the current pointer) and for
     * points outside the window. Pure; installs nothing.
     */
    public static String resizeCursorAt(float localX, float localY, float width, float height) {
        if (width <= 0f || height <= 0f
                || localX < 0f || localX > width || localY < 0f || localY > height) {
            return null;
        }
        boolean nearLeft = localX < EDGE;
        boolean nearRight = localX > width - EDGE;
        boolean nearBottom = localY < EDGE;
        boolean nearTop = localY > height - EDGE;
        boolean cornerLeft = localX < CORNER;
        boolean cornerRight = localX > width - CORNER;
        boolean cornerBottom = localY < CORNER;
        boolean cornerTop = localY > height - CORNER;
        if ((nearTop && cornerLeft) || (nearLeft && cornerTop)) {
            return "dresize";
        }
        if ((nearTop && cornerRight) || (nearRight && cornerTop)) {
            return "dresize2";
        }
        if ((nearBottom && cornerLeft) || (nearLeft && cornerBottom)) {
            return "dresize2";
        }
        if ((nearBottom && cornerRight) || (nearRight && cornerBottom)) {
            return "dresize";
        }
        if (nearLeft || nearRight) {
            return "hresize";
        }
        if (nearTop || nearBottom) {
            return "vresize";
        }
        return null;
    }

    private static void put(String name, Pixmap pixmap, int rotation, int hotspotX, int hotspotY) {
        Pixmap sized = rotation == 0 ? fit(pixmap) : pixmap;
        CURSORS.put(name, Gdx.graphics.newCursor(sized,
            (int) (hotspotX & 0xFF), (int) (hotspotY & 0xFF)));
        if (sized != pixmap) {
            sized.dispose();
        } else if (rotation != 0) {
            pixmap.dispose();
        }
    }

    /** First mip decoded to a Pixmap, cropped/padded to the 32x32 pointer size. */
    private static Pixmap decode(String vfsPath) throws Exception {
        DdsImage image = DdsParser.parse(TestData.readBytes(vfsPath), "cursor");
        byte[] rgba = DdsDecode.decodeRgba(image);
        Pixmap out = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        Pixmap src = new Pixmap(image.width, image.height, Pixmap.Format.RGBA8888);
        src.getPixels().put(rgba, 0, rgba.length);
        src.getPixels().rewind();
        out.drawPixmap(src, 0, 0, 0, 0, Math.min(SIZE, image.width), Math.min(SIZE, image.height));
        src.dispose();
        return out;
    }

    private static Pixmap fit(Pixmap pixmap) {
        if (pixmap.getWidth() == SIZE && pixmap.getHeight() == SIZE) {
            return pixmap;
        }
        Pixmap out = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        out.drawPixmap(pixmap, 0, 0, 0, 0, Math.min(SIZE, pixmap.getWidth()), Math.min(SIZE, pixmap.getHeight()));
        return out;
    }

    /** Nearest-neighbour rotation of the 32x32 square about its centre. */
    private static Pixmap rotate(Pixmap src, int degrees) {
        Pixmap out = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        double rad = Math.toRadians(-degrees);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        ByteBuffer pixels = out.getPixels();
        double cx = (SIZE - 1) / 2.0;
        double cy = (SIZE - 1) / 2.0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x - cx;
                double dy = y - cy;
                int sx = (int) Math.round(dx * cos - dy * sin + cx);
                int sy = (int) Math.round(dx * sin + dy * cos + cy);
                if (sx >= 0 && sx < SIZE && sy >= 0 && sy < SIZE) {
                    int rgba = src.getPixel(sx, sy);
                    int at = (y * SIZE + x) * 4;
                    pixels.put(at, (byte) (rgba >>> 24));
                    pixels.put(at + 1, (byte) (rgba >>> 16));
                    pixels.put(at + 2, (byte) (rgba >>> 8));
                    pixels.put(at + 3, (byte) rgba);
                }
            }
        }
        return out;
    }
}
