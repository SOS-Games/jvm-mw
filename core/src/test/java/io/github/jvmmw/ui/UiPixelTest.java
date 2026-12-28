package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.Divider;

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
 *   gradlew :lwjgl3:run --args="ui spells 3" (spell list alone)
 *   gradlew :lwjgl3:run --args="ui map 3" (map window alone)
 * One run captures every screen above (normal, black, dialogue, journal,
 * barter, character, book, inventory, pieces, spells, map) by cycling:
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
        // Black fill at 0.84 alpha over the clear colour (pure black
        // in the black variant), so no hue ordering holds any more.
        assertTrue(r < 40 && g < 40 && b < 70,
            "expected dark fill at " + x + "," + y + " got " + r + "," + g + "," + b);
    }

    private static void assertAtLeast(String what, int counted, double threshold) {
        assertTrue(counted > threshold,
            what + ": counted " + counted + " gold px, expected more than " + threshold);
    }

    private static void assertLessSaturated(String what, BufferedImage img,
        int x0, int y0, int x1, int y1) {
        assertLessSaturated(what, img, x0, y0, x1, y1, 0);
    }

    private static void assertLessSaturated(String what, BufferedImage img,
        int x0, int y0, int x1, int y1, int maxBad) {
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
        assertTrue(bad <= maxBad, what + ": " + bad + " oversaturated px (texture garbage?)");
    }

    private static int brightCount(BufferedImage img, int x0, int x1, int y0, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 255;
                int g = (rgb >> 8) & 255;
                int b = rgb & 255;
                if (r + g + b > 180) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int darkCount(BufferedImage img, int x0, int x1, int y0, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 255;
                int g = (rgb >> 8) & 255;
                int b = rgb & 255;
                if (r < 90 && g < 90 && b < 90) {
                    n++;
                }
            }
        }
        return n;
    }

    private static void assertPreview(BufferedImage img, double goldFactor) {
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());

        // Window interior is the translucent black fill (0.84 alpha
        // over the clear colour).
        assertDark(img, 400, 345);

        // Loot pane sits at the container fraction (.49,.54,.39,.38):
        // image x392-703, y324-551. Bands cover its edges, title rule,
        // item grid, and bottom buttons. Measured gold counts sit
        // well above these thresholds.
        assertAtLeast("loot top border", goldCount(img, 392, 702, 324, 340), 250 * goldFactor);
        assertAtLeast("loot bottom border", goldCount(img, 392, 702, 536, 552), 280 * goldFactor);
        assertAtLeast("loot left border", goldCount(img, 390, 406, 340, 536), 220 * goldFactor);
        // Border bands hold only tan beads and dark fill: saturated pink,
        // green, or blue noise there means a texture upload read garbage.
        assertLessSaturated("loot top border", img, 392, 324, 702, 339);
        assertLessSaturated("loot bottom border", img, 392, 536, 702, 551);
        // No saturation assert on the left edge: the first item-icon
        // column (saturated red default icon) starts inside that band.

        // Title lettering plus the tiled divider rule below it.
        assertAtLeast("loot title/divider", goldCount(img, 400, 695, 331, 376), 400 * goldFactor);

        // Item cells (icons) inside the grid.
        assertAtLeast("loot items", brightCount(img, 405, 695, 376, 520), 2500 * goldFactor);

        // Take All and Close at the bottom.
        assertAtLeast("bottom buttons", goldCount(img, 548, 703, 500, 535), 200 * goldFactor);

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
     * sits at the dialogue fraction (.15,.5,.7,.45) anchor, spanning
     * image x120-767, y207-599 (content taller than the rect at this
     * size, so the bottom clamps to the screen edge). Bands cover
     * the top border, the history text (bottom-left), the topic
     * column, and the Goodbye row; thresholds sit near half the
     * measured counts (1130, 236, 1312, 795).
     */
    @Test
    void dialoguePreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-dialogue.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("dialogue top border", goldCount(img, 110, 770, 205, 235), 500);
        assertAtLeast("dialogue history", goldCount(img, 110, 520, 480, 595), 110);
        assertAtLeast("dialogue topics", goldCount(img, 520, 770, 340, 470), 600);
        assertAtLeast("dialogue goodbye row", goldCount(img, 520, 770, 540, 595), 350);
        assertLessSaturated("dialogue top border", img, 110, 205, 770, 220);
    }

    /**
     * Journal-only capture ("ui journal" launcher mode): the pane
     * spans image x170-672, y39-458. Bands cover the title, the
     * entry list, and the Close row; thresholds sit well under
     * the measured counts.
     */
    @Test
    void journalPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-journal.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("journal top/title", goldCount(img, 170, 680, 40, 80), 400);
        assertAtLeast("journal entries", goldCount(img, 170, 680, 80, 330), 500);
        assertAtLeast("journal close row", goldCount(img, 170, 680, 440, 480), 400);
        assertLessSaturated("journal top border", img, 170, 39, 680, 55);
    }

    /**
     * Barter-only capture ("ui barter" launcher mode): the window
     * sits at the barter fraction (.6,.27,.38,.63) anchor, spanning
     * image x232-799, y150-599 (content wider and taller than the
     * rect at this size, so the right and bottom edges clamp to the
     * screen). Bands cover the top border, the stock and your-goods
     * rows, the buy and sell piles, and the Offer and Cancel
     * buttons; thresholds sit near half the measured counts (1444,
     * 2525, 2133, 2920, 1578).
     */
    @Test
    void barterPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-barter.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("barter top border", goldCount(img, 230, 799, 148, 175), 700);
        assertAtLeast("barter stock rows", goldCount(img, 230, 510, 180, 330), 1200);
        assertAtLeast("barter your rows", goldCount(img, 510, 799, 180, 330), 1000);
        assertAtLeast("barter piles", goldCount(img, 230, 799, 400, 520), 1400);
        assertAtLeast("barter offer row", goldCount(img, 230, 799, 545, 599), 700);
        assertLessSaturated("barter top border", img, 230, 150, 799, 165);
    }

    /**
     * Character-only capture ("ui character" launcher mode): the sheet
     * sits at the stats fraction (.015,.015,.4275,.45): image
     * x12-353, y0-278 (the caption plate clips at the top edge).
     * Bands cover the top border, caption plate, stats body, and
     * bottom border; there is no Close row (OpenMW has none here).
     * The saturation assert uses the bottom border: the caption
     * plate art overlapping the top border carries saturated reds.
     */
    @Test
    void characterPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-character.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("character top border", goldCount(img, 12, 352, 9, 25), 280);
        assertAtLeast("character title plate", goldCount(img, 120, 240, 0, 25), 180);
        assertAtLeast("character stats", goldCount(img, 12, 352, 30, 260), 2000);
        assertAtLeast("character bottom border", goldCount(img, 12, 352, 264, 280), 220);
        assertLessSaturated("character bottom border", img, 12, 264, 352, 278);
    }

    /**
     * Book-only capture ("ui book" launcher mode): the parchment page
     * spans roughly x210-697, y31-452. Tan parchment matches the gold
     * predicate, so border/title bands count it too; body text is
     * black on parchment, asserted by dark-pixel count instead.
     */
    @Test
    void bookPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-book.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("book top border", goldCount(img, 230, 640, 40, 62), 2000);
        assertAtLeast("book title", goldCount(img, 330, 500, 45, 75), 500);
        assertAtLeast("book body text (dark)", darkCount(img, 250, 440, 85, 290), 400);
        assertAtLeast("book close row", goldCount(img, 230, 640, 415, 457), 100);
    }

    /**
     * Inventory-only capture ("ui inventory" launcher mode): the pane
     * sits at the inventory fraction (.015,.54,.45,.38): window image
     * x12-372, y324-551, caption plate above at y314, and the search
     * field overflows the right edge to about x420 at this size.
     * Bands cover the top border, caption plate, filter tabs, and
     * item grid; there is no Close row.
     */
    @Test
    void inventoryPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-inventory.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("inventory top border", goldCount(img, 12, 370, 324, 340), 380);
        assertAtLeast("inventory title plate", goldCount(img, 130, 245, 310, 332), 200);
        assertAtLeast("inventory tabs", goldCount(img, 100, 385, 335, 368), 600);
        assertAtLeast("inventory items", brightCount(img, 110, 360, 375, 535), 3000);
        assertAtLeast("inventory bottom border", goldCount(img, 12, 370, 536, 552), 290);
        // Bounded, not zero: since the three-strip top bar the
        // band also covers saturated gold strip/caption art
        // (about a fifth of its pixels); decode garbage would
        // saturate most of the band.
        assertLessSaturated("inventory top border", img, 12, 324, 370, 339, 1500);
    }

    /**
     * Spells-only capture ("ui spells" launcher mode): the window
     * sits at the spells fraction (.63,.39,.36,.51): image
     * x504-791, y223-538 (caption plate reaches y223). Bands cover
     * the right border, caption plate ("None" with no selection),
     * and the bottom Filter/Delete row.
     */
    @Test
    void spellsPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-spells.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("spells right border", goldCount(img, 782, 792, 240, 530), 280);
        assertAtLeast("spells title plate", goldCount(img, 600, 700, 218, 244), 150);
        assertAtLeast("spells bottom row", goldCount(img, 504, 792, 510, 542), 380);
        assertLessSaturated("spells right border", img, 782, 240, 791, 530);
    }

    /**
     * Map-only capture ("ui map" launcher mode): the window sits at
     * the map fraction (.63,.015,.36,.37): image x504-791, y0-230
     * (the caption plate half-clips at the top edge). Bands cover
     * the top and right borders and the World button corner.
     */
    @Test
    void mapPreviewPixels() throws Exception {
        BufferedImage img = loadCapture("ui-map.png");
        assertEquals(800, img.getWidth());
        assertEquals(600, img.getHeight());
        assertAtLeast("map top border", goldCount(img, 504, 792, 9, 25), 190);
        assertAtLeast("map right border", goldCount(img, 782, 792, 15, 225), 200);
        assertAtLeast("map world button", goldCount(img, 700, 792, 190, 230), 200);
        assertLessSaturated("map top border", img, 504, 9, 791, 24);
    }
}
