package io.github.jvmmw.ui;

import io.github.sosgames.engine.core.WindowRect;
import io.github.sosgames.engine.ui.UiTestSupport;
import io.github.sosgames.engine.ui.WindowChrome;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    // Same open path with the settings store bound before open,
    // so the show-restore runs through open/layout (onResize).
    private static JournalWindowScreen journalShown(Skin skin, SettingsStore store) {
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
        journal.setSettingsStore(store);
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

    // No journal keys in a fresh store: the journal adapter loads
    // null (upstream defines no journal rect/default), unlike the
    // sibling tracked-window adapters. A direct save/load cycle
    // round-trips the fractions exactly.
    @Test
    void journalRectAbsentLoadsNullAndRoundTrips() {
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        WindowRectStore journalStore = WindowRectStore.forJournal(store);
        assertNull(journalStore.load("journal"), "no saved journal rect yet");

        WindowRect rect = new WindowRect(0.1f, 0.2f, 0.5f, 0.6f);
        journalStore.save("journal", rect);
        assertEquals(rect, journalStore.load("journal"));
        assertTrue(!store.getBool("journal maximized", "Windows"),
                "regular save clears maximized, as saveRegular does");
    }

    // Persistence: with a settings store bound, an accepted resize
    // writes the regular rect fractions through the journal
    // WindowRectStore, the same record shape siblings persist.
    @Test
    void applyResizePersistsJournalRect() {
        JournalWindowScreen journal = journalShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        journal.setSettingsStore(store);
        store.setBool("journal maximized", "Windows", true);
        Actor win = window(journal);
        float w = win.getWidth();
        float h = win.getHeight();

        journal.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h + 40f);

        WindowRect loaded = WindowRectStore.forJournal(store).load("journal");
        assertNotNull(loaded, "resize persisted a journal rect");
        assertEquals((w + 80f) / 1280f, loaded.w(), 1e-4f);
        assertEquals((h + 40f) / 720f, loaded.h(), 1e-4f);
        assertEquals(win.getX() / 1280f, loaded.x(), 1e-4f);
        assertEquals((720f - win.getY() - (h + 40f)) / 720f, loaded.y(), 1e-4f);
        assertTrue(!store.getBool("journal maximized", "Windows"),
                "resize clears maximized, as a sibling resize does");
    }

    // Restore on show: a second journal bound to the same store
    // before open comes up at the saved grown size and position
    // (fraction round-trip tolerance 1px), not recentered at the
    // packed size. Containment clamps still hold on-stage.
    @Test
    void savedRectRestoresOnShow() {
        Skin skin = UiTestSupport.testSkin();
        JournalWindowScreen first = journalShown(skin);
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        first.setSettingsStore(store);
        Actor firstWin = window(first);
        float w = firstWin.getWidth();
        float h = firstWin.getHeight();
        float x = firstWin.getX();
        float y = firstWin.getY();
        first.applyResize(WindowChrome.Edge.RIGHT, x, y, w + 80f, h + 40f);

        JournalWindowScreen second = journalShown(skin, store);
        Actor win = window(second);
        assertEquals(w + 80f, win.getWidth(), 1f);
        assertEquals(h + 40f, win.getHeight(), 1f);
        assertEquals(x, win.getX(), 1f);
        assertEquals(y, win.getY(), 1f);
        assertTrue(win.getX() >= 0f && win.getX() + win.getWidth() <= 1280f + 1f,
                "on stage at x=" + win.getX());
        assertTrue(win.getY() >= 0f && win.getY() + win.getHeight() <= 720f + 1f,
                "on stage at y=" + win.getY());
    }
}
