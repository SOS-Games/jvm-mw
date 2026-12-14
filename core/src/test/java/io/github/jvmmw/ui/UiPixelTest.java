package io.github.jvmmw.ui;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pixel checks on the UI preview capture (build/ui-preview.png), produced
 * by the "ui" launcher mode at exactly 800x600. Run it first:
 * gradlew :lwjgl3:run --args="ui 3"
 * Bands below are image coordinates (row 0 at the top). Thresholds sit at
 * roughly half the measured counts so pattern changes do not flake, while
 * a missing border, scrollbar, or button still fails loudly.
 */
class UiPixelTest {
    private static BufferedImage loadPreview() throws Exception {
        Path[] candidates = {
            Path.of("build/ui-preview.png"),
            Path.of("../build/ui-preview.png"),
            Path.of("jvm-mw/build/ui-preview.png")
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                return ImageIO.read(p.toFile());
            }
        }
        Assumptions.abort("no ui-preview.png found; run gradlew :lwjgl3:run --args=\"ui 3\" first");
        return null;
    }

    private static boolean gold(BufferedImage img, int x, int y) {
        int rgb = img.getRGB(x, y);
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        return r > 140 && g > 100 && r > b + 25;
    }

    private static int goldCount(BufferedImage img, int x0, int x1, int y0, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (gold(img, x, y)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static void assertDark(BufferedImage img, int x, int y) {
        int rgb = img.getRGB(x, y);
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        assertTrue(r < 40 && g < 40 && b < 70 && b > r,
            "expected dark navy at " + x + "," + y + " got " + r + "," + g + "," + b);
    }

    @Test
    void previewPixels() throws Exception {
        BufferedImage img = loadPreview();
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());

        // Window interiors are the translucent dark blue fill.
        assertDark(img, 250, 250);
        assertDark(img, 700, 500);

        // Loot pane border: gold beads along top, bottom, and left edges.
        assertTrue(goldCount(img, 30, 488, 52, 62) > 40, "loot top border missing");
        assertTrue(goldCount(img, 30, 488, 408, 418) > 10, "loot bottom border missing");
        assertTrue(goldCount(img, 28, 38, 60, 410) > 10, "loot left border missing");

        // Title lettering plus the tiled divider rule below it.
        assertTrue(goldCount(img, 40, 480, 58, 100) > 150, "loot title/divider missing");
        assertTrue(goldCount(img, 40, 480, 84, 96) > 100, "loot divider missing");

        // Textured scrollbar along the list's right edge.
        assertTrue(goldCount(img, 468, 490, 100, 350) > 100, "scrollbar missing");

        // Take buttons down the right side, Take All and Close at the bottom.
        assertTrue(goldCount(img, 410, 465, 100, 350) > 800, "take buttons missing");
        assertTrue(goldCount(img, 150, 360, 380, 418) > 150, "bottom buttons missing");

        // Character pane border and title.
        assertTrue(goldCount(img, 600, 790, 408, 418) > 15, "character top border missing");
        assertTrue(goldCount(img, 650, 750, 420, 445) > 50, "character title missing");
    }
}
