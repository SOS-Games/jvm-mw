package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;
import io.github.sosgames.engine.ui.WindowChrome;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JournalWindowScreen border-resize adoption: MW_Window border
 * hover (WindowChrome.zoneAt through MwCursors.cursorForZone,
 * openmw_windows.skin.xml @ f4bec41) and drag resize through
 * WindowChrome.resizeListener proposals applied with the packed
 * size as floor and the stage as ceiling, re-applied after
 * packFit in onResize. Item-drag suppression follows the
 * DragAndDrop drop_ground precedence.
 */
class JournalResizeAdoptionTest {

    @BeforeAll
    static void initGdx() {
        UiTestSupport.initGdx();
    }

    private static JournalWindowScreen journalShown(Skin skin) {
        JournalModel model = new JournalModel(
            List.of(new JournalModel.StampedEntry("mwtest", "info1", 3, 5, 12, "Do the thing.")),
            List.of(new JournalModel.QuestInfo("mwtest", "Test Quest", false, Set.of("info1"))),
            List.of(), List.of(), name -> name, form -> form);
        BookTypeset.Colour black = new BookTypeset.Colour(0f, 0f, 0f);
        JournalBooks books = new JournalBooks(model, false, 16, UiScreensTest.FAKE, UiScreensTest.FAKE,
            "DefaultFont",
            new JournalBooks.LinkColours(black, black, black, black, black, black),
            month -> "Month" + month, "Day");
        JournalWindowScreen journal = new JournalWindowScreen(skin, UiTestSupport.mockPanel(),
            UiTestSupport.mockThinPanel(), null, BookWindowScreen.SoundHook.NO_OP, true);
        journal.setListener(() -> { });
        journal.open(books, model, false);
        UiTestSupport.layout(journal);
        return journal;
    }

    private static Actor window(JournalWindowScreen journal) {
        return UiTestSupport.windowOf(journal);
    }

    // Border hover decision at the laid-out window size: left
    // edge hresize, bottom edge vresize, top-left corner
    // dresize, top-right corner dresize2, centre null.
    @Test
    void hoverCursorAtBorderZones() {
        JournalWindowScreen journal = journalShown(UiTestSupport.testSkin());
        Actor win = window(journal);
        float w = win.getWidth();
        float h = win.getHeight();
        assertTrue(w > 100f && h > 100f, "laid out window: " + w + "x" + h);

        assertEquals("hresize", journal.hoverCursorAt(4f, h / 2f, false));
        assertEquals("vresize", journal.hoverCursorAt(w / 2f, 4f, false));
        assertEquals("dresize", journal.hoverCursorAt(4f, h - 4f, false));
        assertEquals("dresize2", journal.hoverCursorAt(w - 4f, h - 4f, false));
        assertNull(journal.hoverCursorAt(w / 2f, h / 2f, false));
    }

    // Suppression: with the item-drag supplier on, hover maps
    // to null (drop_ground keeps the pointer) and an engine
    // resize proposal changes nothing; off again, the same
    // proposal grows the window. Null supplier rejected.
    @Test
    void hoverAndResizeSuppressedWhileItemDragActive() {
        JournalWindowScreen journal = journalShown(UiTestSupport.testSkin());
        Actor win = window(journal);
        float w = win.getWidth();
        float h = win.getHeight();

        assertNull(journal.hoverCursorAt(4f, h / 2f, true));

        AtomicBoolean dragging = new AtomicBoolean(true);
        journal.setItemDragActiveSupplier(dragging::get);
        journal.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w, win.getWidth(), 0.01f);

        dragging.set(false);
        journal.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w + 80f, win.getWidth(), 0.01f);

        assertThrows(NullPointerException.class,
                () -> journal.setItemDragActiveSupplier(null));
    }

    // Grow-only adoption: a proposal 80px wider than packed is
    // accepted, and onResize (packFit + recenter) keeps the
    // grown size instead of packing back, still on-stage.
    @Test
    void applyResizeGrowsAndSurvivesOnResize() {
        JournalWindowScreen journal = journalShown(UiTestSupport.testSkin());
        Actor win = window(journal);
        float w = win.getWidth();
        float h = win.getHeight();

        journal.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w + 80f, win.getWidth(), 0.01f);

        journal.onResize(1280f, 720f);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
        assertEquals(h, win.getHeight(), 0.01f);
        assertTrue(win.getX() >= 0f && win.getX() + win.getWidth() <= 1280f + 0.01f,
                "on stage at x=" + win.getX());
    }

    // Clamps: a proposal below the packed design size stays at
    // packed (the fixed-width spread cannot shrink), and a
    // proposal past the stage caps at the stage (1280x720).
    @Test
    void applyResizeClampsToPackedFloorAndStage() {
        JournalWindowScreen journal = journalShown(UiTestSupport.testSkin());
        Actor win = window(journal);
        float w = win.getWidth();
        float h = win.getHeight();

        journal.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w - 50f, h - 50f);
        assertEquals(w, win.getWidth(), 0.01f);
        assertEquals(h, win.getHeight(), 0.01f);

        journal.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, 0f, 0f, 5000f, 5000f);
        assertEquals(1280f, win.getWidth(), 0.01f);
        assertEquals(720f, win.getHeight(), 0.01f);
    }
}
