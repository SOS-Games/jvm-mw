package io.github.jvmmw.ui;

import io.github.jvmmw.resource.TestData;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dumps the original menu textures from the game archive to uitest/textures/
 * as enlarged PNGs for visual corruption checks, and asserts each decodes
 * with its expected size and real ink (not blank, not uniform noise).
 * Dimensions measured from the shipped files.
 */
class MenuTexturesDumpTest {
    /** texture stem -> expected {width, height} */
    private static final Map<String, int[]> EXPECTED = new LinkedHashMap<>();

    static {
        EXPECTED.put("menu_thin_border_top", new int[] {512, 2});
        EXPECTED.put("menu_thin_border_bottom", new int[] {512, 2});
        EXPECTED.put("menu_thin_border_left", new int[] {2, 512});
        EXPECTED.put("menu_thin_border_right", new int[] {2, 512});
        EXPECTED.put("menu_thick_border_top", new int[] {512, 4});
        EXPECTED.put("menu_thick_border_bottom", new int[] {512, 4});
        EXPECTED.put("menu_thick_border_left", new int[] {4, 512});
        EXPECTED.put("menu_thick_border_right", new int[] {4, 512});
        EXPECTED.put("menu_button_frame_top", new int[] {128, 4});
        EXPECTED.put("menu_button_frame_bottom", new int[] {128, 4});
        EXPECTED.put("menu_button_frame_left", new int[] {4, 16});
        EXPECTED.put("menu_button_frame_right", new int[] {4, 16});
        EXPECTED.put("menu_rightbuttonup_center", new int[] {16, 16});
        EXPECTED.put("menu_rightbuttondown_center", new int[] {16, 16});
        EXPECTED.put("menu_divider", new int[] {32, 2});
        EXPECTED.put("menu_scroll_vertbar_vert", new int[] {2, 512});
        EXPECTED.put("menu_scroll_scroller_middle", new int[] {16, 16});
        EXPECTED.put("menu_scroll_scroller_top", new int[] {16, 2});
        EXPECTED.put("menu_scroll_scroller_bottom", new int[] {16, 2});
        EXPECTED.put("tx_menu_8x8black", new int[] {16, 16});
        EXPECTED.put("menu_bar_red", new int[] {16, 16});
        EXPECTED.put("menu_bar_blue", new int[] {16, 16});
        EXPECTED.put("menu_bar_green", new int[] {16, 16});
    }

    private static int leInt(byte[] data, int off) {
        return (data[off] & 0xFF) | ((data[off + 1] & 0xFF) << 8)
            | ((data[off + 2] & 0xFF) << 16) | ((data[off + 3] & 0xFF) << 24);
    }

    /** Nearest-neighbour upscale so thin strips are visible in a viewer. */
    private static BufferedImage scaled(byte[] rgba, int w, int h) {
        int sx = Math.max(1, Math.min(8, 512 / Math.max(1, w)));
        int sy = Math.max(sx, Math.min(64, 64 / Math.max(1, h)));
        BufferedImage out = new BufferedImage(w * sx, h * sy, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int s = 8 + ((y / sy) * w + (x / sx)) * 4;
                int argb = ((rgba[s + 3] & 0xFF) << 24) | ((rgba[s] & 0xFF) << 16)
                    | ((rgba[s + 1] & 0xFF) << 8) | (rgba[s + 2] & 0xFF);
                out.setRGB(x, y, argb);
            }
        }
        return out;
    }

    @Test
    void dumpOriginalTextures() throws Exception {
        Path outDir = Path.of("uitest/textures");
        if (!Files.isDirectory(outDir.getParent())) {
            // Tests may run from core/; fall back to the repo-level uitest/.
            outDir = Path.of("../uitest/textures");
        }
        Files.createDirectories(outDir);
        for (Map.Entry<String, int[]> entry : EXPECTED.entrySet()) {
            String stem = entry.getKey();
            byte[] dds;
            try {
                dds = TestData.readBytes("textures/" + stem + ".dds");
            } catch (Exception e) {
                Assumptions.abort("game data unavailable: " + e.getMessage());
                return;
            }
            byte[] rgba = MenuTextures.decodeDds(dds);
            int w = leInt(rgba, 0);
            int h = leInt(rgba, 4);
            assertEquals(entry.getValue()[0], w, stem + " width");
            assertEquals(entry.getValue()[1], h, stem + " height");
            assertEquals(8 + w * h * 4, rgba.length, stem + " pixel bytes");

            // Real ink: some pixels opaque, and not one flat color.
            int opaque = 0;
            int first = 0;
            boolean varied = false;
            for (int i = 8; i + 3 < rgba.length; i += 4) {
                if ((rgba[i + 3] & 0xFF) > 0) {
                    opaque++;
                }
                int v = rgba[i] & 0xFF;
                if (opaque == 1) {
                    first = v;
                } else if (v != first) {
                    varied = true;
                }
            }
            assertTrue(opaque > 0, stem + " has no ink");
            assertTrue(opaque >= w * h / 20, stem + " nearly all transparent: " + opaque);
            assertTrue(varied, stem + " is a single flat color");

            BufferedImage image = scaled(rgba, w, h);
            assertTrue(ImageIO.write(image, "png", outDir.resolve(stem + ".png").toFile()),
                stem + " png write accepted a writer");
        }
    }
}
