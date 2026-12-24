package io.github.jvmmw;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.SharedLibraryLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AwtText only touches BufferedImage and Graphics2D, never a window or
 * toolkit peer, so it should also work with no display attached. Phase 94
 * gate: confirm that headlessly before the class can move anywhere.
 */
class AwtTextTest {

    @BeforeAll
    static void natives() {
        new SharedLibraryLoader().load("gdx");
    }

    @Test
    void rendersTextWithInkWithoutADisplay() {
        Pixmap pm = AwtText.render("Loading\nPlease wait", 24);
        try {
            assertTrue(pm.getWidth() > 24, "width " + pm.getWidth());
            assertTrue(pm.getHeight() > 24, "height " + pm.getHeight());
            assertEquals(Pixmap.Format.RGBA8888, pm.getFormat());
            boolean ink = false;
            for (int y = 0; y < pm.getHeight() && !ink; y++) {
                for (int x = 0; x < pm.getWidth(); x++) {
                    int pixel = pm.getPixel(x, y);
                    if ((pixel & 0xff) != 0) {
                        ink = true;
                        break;
                    }
                }
            }
            assertTrue(ink, "expected at least one non-transparent pixel");
        } finally {
            pm.dispose();
        }
    }
}
