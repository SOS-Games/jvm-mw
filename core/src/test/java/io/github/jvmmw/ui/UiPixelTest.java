package io.github.jvmmw.ui;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pixel checks on UI preview captures in uitest/, produced by the "ui"
 * launcher mode at exactly 800x600:
 *   gradlew :lwjgl3:run --args="ui 3"          (normal background)
 *   gradlew :lwjgl3:run --args="ui black 3"    (pure black: stretched
 *                                               texture extents show up)
 *   gradlew :lwjgl3:run --args="ui dialogue 3" (dialogue pane alone)
 *   gradlew :lwjgl3:run --args="ui journal 3"  (journal pane alone)
 *   gradlew :lwjgl3:run --args="ui barter 3"   (barter window alone)
 *   gradlew :lwjgl3:run --args="ui character 3" (character sheet alone)
 *   gradlew :lwjgl3:run --args="ui book 3"     (book read pane alone)
 *   gradlew :lwjgl3:run --args="ui inventory 3" (inventory pane alone)
 * One run captures every screen above (normal, black, dialogue, journal,
 * barter, character, book, inventory, pieces) by cycling through them:
 *   gradlew :lwjgl3:run --args="ui all"
 * Bands are image coordinates (row 0 at the top). Thresholds sit at
 * roughly half the measured counts so pattern changes do not flake,
 * while a missing border, scrollbar, or button still fails loudly.
 * Captures found in build/ are copied into uitest/ so the appearance
 * can be checked after the test run.
 */
class UiPixelTest {
    private static BufferedImage loadCapture(String fileName) throws Exception {
        Path[] candidates = {
            Path.of("uitest/" + fileName),
            Path.of("../uitest/" + fileName),
            Path.of("build/" + fileName),
            Path.of("../build/" + fileName),
            Path.of("jvm-mw/uitest/" + fileName),
            Path.of("jvm-mw/build/" + fileName)
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                Path out = Path.of("uitest/" + fileName);
                if (!p.normalize().endsWith(out.normalize()) && !Files.exists(out)) {
                    Files.createDirectories(Path.of("uitest"));
                    Files.copy(p, out, StandardCopyOption.REPLACE_EXISTING);
                }
                return ImageIO.read(p.toFile());
            }
        }
        Assumptions.abort("no " + fileName + " found; run the ui preview first");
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

    private static void assertAtLeast(String what, int counted, double threshold) {
        assertTrue(counted > threshold,
            what + ": counted " + counted + " gold px, expected more than " + threshold);
    }

    private static void assertLessSaturated(String what, BufferedImage img,
        int x0, int y0, int x1, int y1) {
        int bad = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 255;
                int g = (rgb >> 8) & 255;
                int b = rgb & 255;
                int spread = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                if (spread > 130) {
                    bad++;
                }
            }
        }
        assertEquals(0, bad, what + ": " + bad + " oversaturated px (texture garbage?)");
    }

    private static void assertPreview(BufferedImage img, double goldFactor) {
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());

        // Window interior is the translucent dark blue fill.
        assertDark(img, 250, 250);

        // Loot pane border: gold beads along top, bottom, and left edges.
        assertAtLeast("loot top border", goldCount(img, 30, 488, 52, 62), 40 * goldFactor);
        assertAtLeast("loot bottom border", goldCount(img, 30, 488, 408, 418), 10 * goldFactor);
        assertAtLeast("loot left border", goldCount(img, 28, 38, 60, 410), 10 * goldFactor);
        // Border bands hold only tan beads and dark fill: saturated pink,
        // green, or blue noise there means a texture upload read garbage.
        assertLessSaturated("loot top border", img, 30, 52, 488, 62);
        assertLessSaturated("loot bottom border", img, 30, 408, 488, 418);
        assertLessSaturated("loot left border", img, 28, 60, 38, 410);

        // Title lettering plus the tiled divider rule below it.
        assertAtLeast("loot title/divider", goldCount(img, 40, 480, 58, 100), 150 * goldFactor);
        assertAtLeast("loot divider", goldCount(img, 40, 480, 84, 96), 100 * goldFactor);

        // Textured scrollbar along the list's right edge.
        assertAtLeast("scrollbar", goldCount(img, 468, 490, 100, 350), 100 * goldFactor);

        // Take buttons down the right side, Take All and Close at the bottom.
        assertAtLeast("take buttons", goldCount(img, 410, 465, 100, 350), 800 * goldFactor);
        assertAtLeast("bottom buttons", goldCount(img, 150, 360, 380, 418), 150 * goldFactor);

    }

    @Test
    void previewPixels() throws Exception {
        assertPreview(loadCapture("ui-preview.png"), 1.0);
    }

    /** Black background: same layout, gold counts soften with the backdrop. */
    @Test
    void blackPreviewPixels() throws Exception {
        assertPreview(loadCapture("ui-black.png"), 0.6);
    }

    /**
     * Dialogue-only capture ("ui dialogue" launcher mode): the pane
     * sits centered like OpenMW's dialogue window, image x roughly
     * 117-683, top border near y100. Bands cover the top border,
     * the history text, the topic column, and the Goodbye row;
     * thresholds sit well under the measured counts.
     */
    @Test
    void dialoguePreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-dialogue.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("dialogue top border", goldCount(img, 117, 683, 100, 124), 200);
        assertAtLeast("dialogue history", goldCount(img, 117, 683, 150, 249), 500);
        assertAtLeast("dialogue topics", goldCount(img, 117, 683, 300, 399), 400);
        assertAtLeast("dialogue goodbye row", goldCount(img, 117, 683, 475, 499), 300);
        assertLessSaturated("dialogue top border", img, 117, 100, 683, 124);
    }

    /**
     * Journal-only capture ("ui journal" launcher mode): the pane
     * sits near center, image x roughly 170-630, top border near
     * y50. Bands cover the title, the entry list, and the Close
     * row; thresholds sit well under the measured counts.
     */
    @Test
    void journalPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-journal.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("journal top/title", goldCount(img, 150, 650, 50, 99), 400);
        assertAtLeast("journal entries", goldCount(img, 150, 650, 150, 349), 800);
        assertAtLeast("journal close row", goldCount(img, 150, 650, 450, 474), 300);
        assertLessSaturated("journal top border", img, 150, 50, 650, 74);
    }

    /**
     * Barter-only capture ("ui barter" launcher mode): the window
     * sits near center, image x roughly 80-669, top border near
     * y40, bottom border near y507. Bands cover the top border,
     * the stock and your-goods rows, the buy and sell piles, and
     * the Offer and Cancel buttons; thresholds sit well under
     * the measured counts (top border alone holds about 2680
     * gold pixels in its 8 px band).
     */
    @Test
    void barterPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-barter.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("barter top border", goldCount(img, 80, 669, 26, 50), 1000);
        assertAtLeast("barter stock rows", goldCount(img, 80, 374, 86, 249), 800);
        assertAtLeast("barter your rows", goldCount(img, 375, 669, 86, 249), 500);
        assertAtLeast("barter piles", goldCount(img, 80, 669, 286, 399), 400);
        assertAtLeast("barter offer row", goldCount(img, 80, 669, 460, 507), 300);
        assertLessSaturated("barter top border", img, 80, 26, 669, 41);
    }

    /**
     * Character-only capture ("ui character" launcher mode): the sheet
     * window spans roughly x158-655, y64-589 (top-origin) and fits its
     * stats without a scrollbar at the sample size. Top border alone
     * holds about 2228 gold pixels in its 8 px band.
     */
    @Test
    void characterPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-character.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("character top border", goldCount(img, 158, 655, 64, 88), 1000);
        assertAtLeast("character title", goldCount(img, 300, 520, 73, 103), 50);
        assertAtLeast("character stats", goldCount(img, 190, 620, 180, 480), 300);
        assertAtLeast("character close row", goldCount(img, 158, 655, 540, 589), 200);
        assertLessSaturated("character top border", img, 158, 64, 655, 79);
    }

    /**
     * Book-only capture ("ui book" launcher mode): the read pane spans
     * roughly x170-627, y32-457. Top border alone holds about 2032
     * gold pixels in its 8 px band.
     */
    @Test
    void bookPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-book.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("book top border", goldCount(img, 170, 627, 32, 56), 1000);
        assertAtLeast("book title", goldCount(img, 300, 520, 41, 71), 50);
        assertAtLeast("book text", goldCount(img, 190, 600, 140, 320), 100);
        assertAtLeast("book close row", goldCount(img, 170, 627, 415, 457), 100);
        assertLessSaturated("book top border", img, 170, 32, 627, 47);
    }

    /**
     * Inventory-only capture ("ui inventory" launcher mode): the pane
     * spans roughly x170-643, y52-457, with action buttons down the
     * right side. Top border alone holds about 2108 gold pixels in
     * its 8 px band.
     */
    @Test
    void inventoryPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-inventory.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("inventory top border", goldCount(img, 170, 643, 52, 76), 1000);
        assertAtLeast("inventory buttons", goldCount(img, 500, 643, 140, 350), 400);
        assertAtLeast("inventory close row", goldCount(img, 170, 643, 415, 457), 100);
        assertLessSaturated("inventory top border", img, 170, 52, 643, 67);
    }
}
