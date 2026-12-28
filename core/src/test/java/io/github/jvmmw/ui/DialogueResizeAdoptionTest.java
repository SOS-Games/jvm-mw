package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;
import io.github.sosgames.engine.ui.WindowChrome;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DialogueWindowScreen border-resize adoption, mirroring
 * SpellResizeAdoptionTest: MW_Window border hover
 * (WindowChrome.zoneAt through MwCursors.cursorForZone,
 * openmw_windows.skin.xml @ f4bec41) and drag resize through
 * WindowChrome.resizeListener proposals applied with the
 * 380x230 MinSize floor (openmw_dialogue_window.layout:5
 * @ f4bec41) and the stage as ceiling, re-applied in onResize.
 * The dialogue half mirrors upstream onWindowResize
 * (dialogue.cpp:381-390 @ f4bec41): a real resize re-typesets
 * the history at the stretched pane width (History Stretch,
 * layout:7-12; typeset at mHistory->getWidth(),
 * dialogue.cpp:662-663 @ f4bec41) and the topics list takes
 * the grown height (TopicsList VStretch, layout:26
 * @ f4bec41). Item-drag suppression follows the DragAndDrop
 * drop_ground precedence; accepted sizes persist through the
 * same WindowRectStore the move drag uses (the DIALOGUE
 * tracked window). The capture guard keeps border presses
 * apart from the window's bubble-phase move gesture, and
 * UiWindow.frame's border-hit policy lets stage hits land on
 * border strips no descendant covers.
 */
class DialogueResizeAdoptionTest {

    private static DialogueWindowScreen dialogueShown(Skin skin) {
        DialogueWindowScreen screen = new DialogueWindowScreen(skin,
            UiTestSupport.mockPanel(), null, null, null,
            UiScreensTest.FAKE, UiScreensTest.FAKE, "DefaultFont", null);
        screen.openConversation("Sellus Gravius",
            new DialogueWindowScreen.ActorServices(
                DialogueWindowScreen.NPC_ALL_ITEMS, true, false, false),
            "", "");
        screen.addResponse("Greeting",
            "alpha bravo charlie delta echo foxtrot golf hotel india juliet "
            + "kilo lima alpha bravo charlie delta echo foxtrot golf hotel "
            + "india juliet kilo lima alpha bravo charlie delta echo foxtrot "
            + "golf hotel india juliet kilo lima alpha bravo charlie delta "
            + "echo foxtrot golf hotel india juliet kilo lima");
        UiTestSupport.layout(screen);
        return screen;
    }

    private static Actor window(DialogueWindowScreen screen) {
        return UiTestSupport.windowOf(screen);
    }

    private static List<ScrollPane> scrollPanesOf(DialogueWindowScreen screen) {
        List<ScrollPane> panes = new ArrayList<>();
        for (Actor actor : UiTestSupport.all(screen.root())) {
            if (actor instanceof ScrollPane pane) {
                panes.add(pane);
            }
        }
        return panes;
    }

    // The history pane wraps the typeset Group; the topics pane
    // wraps the topics Table.
    private static ScrollPane historyPaneOf(DialogueWindowScreen screen) {
        for (ScrollPane pane : scrollPanesOf(screen)) {
            if (pane.getWidget() instanceof Group) {
                return pane;
            }
        }
        return null;
    }

    private static ScrollPane topicsPaneOf(DialogueWindowScreen screen) {
        for (ScrollPane pane : scrollPanesOf(screen)) {
            if (pane.getWidget() instanceof Table) {
                return pane;
            }
        }
        return null;
    }

    private static Group historyGroupOf(DialogueWindowScreen screen) {
        ScrollPane pane = historyPaneOf(screen);
        assertNotNull(pane, "history scroll pane present");
        return (Group) pane.getWidget();
    }

    // Border hover decision at the laid-out window size: left
    // edge hresize, bottom edge vresize, top-left corner
    // dresize, top-right corner dresize2, centre null.
    @Test
    void hoverCursorAtBorderZones() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();
        assertTrue(w > 100f && h > 100f, "laid out window: " + w + "x" + h);

        assertEquals("hresize", screen.hoverCursorAt(4f, h / 2f, false));
        assertEquals("vresize", screen.hoverCursorAt(w / 2f, 4f, false));
        assertEquals("dresize", screen.hoverCursorAt(4f, h - 4f, false));
        assertEquals("dresize2", screen.hoverCursorAt(w - 4f, h - 4f, false));
        assertNull(screen.hoverCursorAt(w / 2f, h / 2f, false));
    }

    // Suppression: with the item-drag supplier on, hover maps
    // to null (drop_ground keeps the pointer) and an engine
    // resize proposal changes nothing; off again, the same
    // proposal grows the window. Null supplier rejected.
    @Test
    void hoverAndResizeSuppressedWhileItemDragActive() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();

        assertNull(screen.hoverCursorAt(4f, h / 2f, true));

        AtomicBoolean dragging = new AtomicBoolean(true);
        screen.setItemDragActiveSupplier(dragging::get);
        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w, win.getWidth(), 0.01f);

        dragging.set(false);
        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w + 80f, win.getWidth(), 0.01f);

        assertThrows(NullPointerException.class,
                () -> screen.setItemDragActiveSupplier(null));
    }

    // Grow adoption: a proposal 80x40 larger is accepted, the
    // history re-typesets wider (its group widens by the delta
    // and the same words take fewer lines, so it shortens), the
    // topics pane gains the height, and onResize keeps the
    // grown size instead of packing back, still on-stage.
    @Test
    void applyResizeGrowsAndRetypesetsHistoryAndSurvivesOnResize() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();
        Group history = historyGroupOf(screen);
        ScrollPane topics = topicsPaneOf(screen);
        assertNotNull(topics, "topics scroll pane present");
        float typesW = history.getWidth();
        float typesH = history.getHeight();
        float topicsH = topics.getHeight();
        assertEquals(382f, typesW, 0.01f, "packed typeset width");

        screen.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, win.getX(), win.getY(), w + 80f, h + 40f);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
        assertEquals(h + 40f, win.getHeight(), 0.01f);
        assertEquals(typesW + 80f, history.getWidth(), 0.01f,
                "history re-typesets at the wider pane width");
        assertTrue(history.getHeight() < typesH,
                "same words, fewer lines: " + typesH + " -> " + history.getHeight());
        assertEquals(topicsH + 40f, topics.getHeight(), 0.01f,
                "topics list uses the grown height");

        screen.onResize(1280f, 720f);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
        assertEquals(h + 40f, win.getHeight(), 0.01f);
        assertEquals(typesW + 80f, history.getWidth(), 0.01f,
                "re-typeset width survives onResize");
        assertTrue(win.getX() >= 0f && win.getX() + win.getWidth() <= 1280f + 0.01f,
                "on stage at x=" + win.getX());
        assertTrue(win.getY() >= 0f && win.getY() + win.getHeight() <= 720f + 0.01f,
                "on stage at y=" + win.getY());
    }

    // Clamps: a proposal below the MinSize floor (380x230,
    // openmw_dialogue_window.layout:5 @ f4bec41) floors there,
    // and a proposal past the stage caps at the stage
    // (1280x720).
    @Test
    void applyResizeClampsToMinSizeFloorAndStage() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        Actor win = window(screen);

        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), 10f, 10f);
        assertEquals(380f, win.getWidth(), 0.01f);
        assertEquals(230f, win.getHeight(), 0.01f);

        screen.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, 0f, 0f, 5000f, 5000f);
        assertEquals(1280f, win.getWidth(), 0.01f);
        assertEquals(720f, win.getHeight(), 0.01f);
    }

    // Persistence: with a settings store bound (the move-drag
    // site), an accepted resize writes the regular rect
    // fractions through WindowRectStore and loads back as the
    // grown rect, maximized cleared — the same record a move
    // drag persists on release, under the DIALOGUE key.
    @Test
    void applyResizePersistsRegularRect() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        screen.setSettingsStore(store);
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();

        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h + 40f);

        WindowRectSettings.WindowSettings loaded =
                WindowRectSettings.load(store, WindowRectSettings.Window.DIALOGUE);
        WindowRectSettings.WindowRect regular = loaded.regular();
        assertEquals((w + 80f) / 1280f, regular.w(), 1e-4f);
        assertEquals((h + 40f) / 720f, regular.h(), 1e-4f);
        assertEquals(win.getX() / 1280f, regular.x(), 1e-4f);
        assertEquals((720f - win.getY() - (h + 40f)) / 720f, regular.y(), 1e-4f);
        assertTrue(!loaded.isMaximized(), "resize clears maximized, as a move does");
    }

    // Hit coverage: UiWindow.frame's border-hit policy, so
    // stage hits on the left edge and the top edge (strips no
    // descendant covers inside the panel insets) land on the
    // window itself, while a covered interior point still hits
    // a descendant.
    @Test
    void borderHitCoverageAtLeftAndTopEdges() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        Stage stage = win.getStage();
        assertEquals(Touchable.childrenOnly, win.getTouchable(),
            "childrenOnly retained; border policy lives in hit()");

        float w = win.getWidth();
        float h = win.getHeight();
        assertSame(win, stage.hit(win.getX() + 2f, win.getY() + h / 2f, true),
            "left edge strip hits window");
        assertSame(win, stage.hit(win.getX() + w / 2f, win.getY() + h - 2f, true),
            "top edge strip hits window");
        assertNotSame(win, stage.hit(win.getX() + w / 2f, win.getY() + h / 2f, true),
            "covered interior still hits a descendant");
    }

    // Stage input, move drag attached (settings store bound): a
    // press on the uncovered left strip drags the left edge out
    // (width grows, right edge fixed) instead of moving the
    // window — the capture guard keeps resize and move apart,
    // and the border-hit frame makes the strip hittable.
    @Test
    void borderDragResizesFromUncoveredLeftEdge() {
        DialogueWindowScreen screen = dialogueShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        screen.setSettingsStore(store);
        Actor win = window(screen);
        Stage stage = win.getStage();
        primeViewport(stage);
        // The tracked fraction anchors the window right of the
        // left stage edge; move it right so a 40px leftward
        // border drag stays on-stage.
        screen.placeWindow(200f, win.getY());

        float w = win.getWidth();
        float h = win.getHeight();
        float x = win.getX();
        float y = win.getY();

        touchDown(stage, x + 2f, y + h / 2f);
        touchDragged(stage, x + 2f - 40f, y + h / 2f);
        touchUp(stage, x + 2f - 40f, y + h / 2f);
        assertEquals(w + 40f, win.getWidth(), 1f);
        assertEquals(x - 40f, win.getX(), 1f);
        assertEquals(h, win.getHeight(), 1f);
        assertEquals(y, win.getY(), 1f);
    }

    // The headless Stage constructor resizes its viewport from the
    // (zero-sized) headless graphics; resize properly so project
    // and unproject round-trip (MapResizeAdoptionTest pattern).
    private static void primeViewport(Stage stage) {
        stage.getViewport().update((int) UiTestSupport.STAGE_W, (int) UiTestSupport.STAGE_H, true);
    }

    // Stage input takes device pixels (y down); flip Y back.
    private static Vector2 screenCoords(Stage stage, float x, float y) {
        Vector2 p = stage.getViewport().project(new Vector2(x, y));
        return new Vector2(p.x, stage.getViewport().getScreenHeight() - p.y);
    }

    private static void touchDown(Stage stage, float x, float y) {
        Vector2 s = screenCoords(stage, x, y);
        stage.touchDown((int) s.x, (int) s.y, 0, 0);
    }

    private static void touchUp(Stage stage, float x, float y) {
        Vector2 s = screenCoords(stage, x, y);
        stage.touchUp((int) s.x, (int) s.y, 0, 0);
    }

    private static void touchDragged(Stage stage, float x, float y) {
        Vector2 s = screenCoords(stage, x, y);
        stage.touchDragged((int) s.x, (int) s.y, 0);
    }
}
