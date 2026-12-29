package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;
import io.github.sosgames.engine.ui.WindowChrome;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.math.Vector2;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * InventoryWindow border-resize adoption, mirroring
 * JournalResizeAdoptionTest: MW_Window border hover
 * (WindowChrome.zoneAt through MwCursors.cursorForZone,
 * openmw_windows.skin.xml @ f4bec41) and drag resize through
 * WindowChrome.resizeListener proposals applied with the
 * onResize minimum width / design height as floor and the
 * stage as ceiling, re-applied through relayout in onResize so
 * the panes and item grid grow into the frame (upstream
 * inventorywindow.cpp:161-168, :249-254 @ f4bec41). Item-drag
 * suppression follows the DragAndDrop drop_ground precedence;
 * accepted sizes persist through the same WindowRectStore the
 * move drag uses.
 */
class InventoryResizeAdoptionTest {

    private static ItemModel.ItemStack stack(String id) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, 1, false);
    }

    private static InventoryWindow inventoryShown(Skin skin) {
        InventoryWindow window = new InventoryWindow(skin, null, null, null);
        UiTestSupport.layout(window);
        return window;
    }

    private static Actor window(InventoryWindow inventory) {
        return UiTestSupport.windowOf(inventory);
    }

    // Border hover decision at the laid-out window size: left
    // edge hresize, bottom edge vresize, top-left corner
    // dresize, top-right corner dresize2, centre null.
    @Test
    void hoverCursorAtBorderZones() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();
        assertTrue(w > 100f && h > 100f, "laid out window: " + w + "x" + h);

        assertEquals("hresize", inventory.hoverCursorAt(4f, h / 2f, false));
        assertEquals("vresize", inventory.hoverCursorAt(w / 2f, 4f, false));
        assertEquals("dresize", inventory.hoverCursorAt(4f, h - 4f, false));
        assertEquals("dresize2", inventory.hoverCursorAt(w - 4f, h - 4f, false));
        assertNull(inventory.hoverCursorAt(w / 2f, h / 2f, false));
    }

    // Suppression: with the item-drag supplier on, hover maps
    // to null (drop_ground keeps the pointer) and an engine
    // resize proposal changes nothing; off again, the same
    // proposal grows the window. Null supplier rejected.
    @Test
    void hoverAndResizeSuppressedWhileItemDragActive() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();

        assertNull(inventory.hoverCursorAt(4f, h / 2f, true));

        AtomicBoolean dragging = new AtomicBoolean(true);
        inventory.setItemDragActiveSupplier(dragging::get);
        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w, win.getWidth(), 0.01f);

        dragging.set(false);
        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w + 80f, win.getWidth(), 0.01f);

        assertThrows(NullPointerException.class,
                () -> inventory.setItemDragActiveSupplier(null));
    }

    // The unwired default supplier reads the bound DragAndDrop:
    // a live item drag suppresses the proposal, finishing the
    // drag lets the same proposal through.
    @Test
    void resizeSuppressedDuringRealItemDrag() {
        Skin skin = UiTestSupport.testSkin();
        DragAndDrop dragAndDrop = new DragAndDrop();
        InventoryWindow inventory = new InventoryWindow(skin, null, null, dragAndDrop);
        UiTestSupport.layout(inventory);
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();

        dragAndDrop.startDrag(stack("sword"), 1, inventory, inventory.getItemView(),
                null, null, skin, false);
        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w, win.getWidth(), 0.01f);

        dragAndDrop.finish();
        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
    }

    // Grow adoption: a proposal 120x90 larger than packed is
    // accepted, the item grid grows into it (relayout), and
    // onResize keeps the grown size instead of packing back to
    // the tracked rect, still on-stage.
    @Test
    void applyResizeGrowsGridAndSurvivesOnResize() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();
        ItemView view = inventory.getItemView();
        float viewW = view.getWidth();
        float viewH = view.getHeight();

        inventory.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, win.getX(), win.getY(), w + 120f, h + 90f);
        assertEquals(w + 120f, win.getWidth(), 0.01f);
        assertEquals(h + 90f, win.getHeight(), 0.01f);
        assertTrue(view.getWidth() > viewW + 60f,
                "grid widens into grown frame: " + viewW + " -> " + view.getWidth());
        assertTrue(view.getHeight() > viewH + 40f,
                "grid tallens into grown frame: " + viewH + " -> " + view.getHeight());

        inventory.onResize(1280f, 720f);
        assertEquals(w + 120f, win.getWidth(), 0.01f);
        assertEquals(h + 90f, win.getHeight(), 0.01f);
        assertTrue(win.getX() >= 0f && win.getX() + win.getWidth() <= 1280f + 0.01f,
                "on stage at x=" + win.getX());
        assertTrue(win.getY() >= 0f && win.getY() + win.getHeight() <= 720f + 0.01f,
                "on stage at y=" + win.getY());
    }

    // The floor is the design minimum, not the grown size: after
    // growing, a shrink proposal back to the packed size is
    // accepted again (a packed-pref floor would pin the window
    // at the grown size).
    @Test
    void applyResizeCanShrinkBackBelowGrownSize() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();

        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 200f, h);
        assertEquals(w + 200f, win.getWidth(), 0.01f);

        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w, h);
        assertEquals(w, win.getWidth(), 0.01f);
        assertEquals(h, win.getHeight(), 0.01f);
    }

    // Clamps: a proposal below the design minimum floors at the
    // design height (300, the layout root height) and a proposal
    // past the stage caps at the stage (1280x720).
    @Test
    void applyResizeClampsToDesignFloorAndStage() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        Actor win = window(inventory);
        float w = win.getWidth();

        inventory.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), 10f, 10f);
        assertEquals(300f, win.getHeight(), 0.01f);
        assertTrue(win.getWidth() < w, "width shrinks toward the filter-row minimum: "
                + win.getWidth() + " < " + w);
        assertTrue(win.getWidth() >= 400f, "width floor stays usable: " + win.getWidth());

        inventory.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, 0f, 0f, 5000f, 5000f);
        assertEquals(1280f, win.getWidth(), 0.01f);
        assertEquals(720f, win.getHeight(), 0.01f);
    }

    // Persistence: with a settings store bound (the move-drag
    // site), an accepted resize writes the regular rect
    // fractions through WindowRectStore and loads back as the
    // grown rect, maximized cleared — the same record a move
    // drag persists on release.
    @Test
    void applyResizePersistsRegularRect() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        inventory.setSettingsStore(store);
        Actor win = window(inventory);
        float w = win.getWidth();
        float h = win.getHeight();
        float x = win.getX();
        float y = win.getY();

        inventory.applyResize(WindowChrome.Edge.RIGHT, x, y, w + 80f, h + 40f);

        WindowRectSettings.WindowSettings loaded =
                WindowRectSettings.load(store, WindowRectSettings.Window.INVENTORY);
        WindowRectSettings.WindowRect regular = loaded.regular();
        assertEquals((w + 80f) / 1280f, regular.w(), 1e-4f);
        assertEquals((h + 40f) / 720f, regular.h(), 1e-4f);
        assertEquals(x / 1280f, regular.x(), 1e-4f);
        assertEquals((720f - y - (h + 40f)) / 720f, regular.y(), 1e-4f);
        assertTrue(!loaded.isMaximized(), "resize clears maximized, as a move does");
    }

    // Stage input, move drag attached (settings store bound): a
    // press in the top-right border zone drags the corner out
    // without moving the window, while only a title-strip press
    // moves the window (interior presses belong to children such
    // as item drags). The capture guard must keep the gestures
    // apart. Press points sit where a descendant is hittable
    // (the window is childrenOnly, so border strips no child
    // covers never reach the window — the same coverage limit
    // as the journal adoption).
    @Test
    void borderDragResizesWithoutMovingTitleDragMoves() {
        InventoryWindow inventory = inventoryShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        inventory.setSettingsStore(store);
        Actor win = window(inventory);
        Stage stage = win.getStage();
        primeViewport(stage);

        float w = win.getWidth();
        float h = win.getHeight();
        float x = win.getX();
        float y = win.getY();

        // Top-right corner press (pin-button area, hittable),
        // drag +80x/+40y: grows, position unchanged.
        touchDown(stage, x + w - 6f, y + h - 6f);
        touchDragged(stage, x + w - 6f + 80f, y + h - 6f + 40f);
        touchUp(stage, x + w - 6f + 80f, y + h - 6f + 40f);
        assertEquals(w + 80f, win.getWidth(), 1f);
        assertEquals(h + 40f, win.getHeight(), 1f);
        assertEquals(x, win.getX(), 1f);
        assertEquals(y, win.getY(), 1f);

        // Interior press (window centre, over the item grid),
        // drag +30x: the window does NOT move (item drags own it).
        float w2 = win.getWidth();
        float x2 = win.getX();
        float y2 = win.getY();
        float pressX = x2 + w2 / 2f;
        float pressY = y2 + win.getHeight() / 2f;
        touchDown(stage, pressX, pressY);
        touchDragged(stage, pressX + 30f, pressY);
        touchUp(stage, pressX + 30f, pressY);
        assertEquals(w2, win.getWidth(), 1f);
        assertEquals(x2, win.getX(), 1f);

        // Title-strip press (over the title plate), drag +30x: the
        // window moves, size unchanged.
        float pressTx = x2 + w2 - 16f;
        float pressTy = y2 + win.getHeight() - 14f;
        stage.act(0.016f);
        touchDown(stage, pressTx, pressTy);
        touchDragged(stage, pressTx + 30f, pressTy);
        touchUp(stage, pressTx + 30f, pressTy);
        assertEquals(w2, win.getWidth(), 1f);
        assertEquals(x2 + 30f, win.getX(), 1f);
    }

    // The headless Stage constructor resizes its viewport from the
    // (zero-sized) headless graphics; resize properly so project
    // and unproject round-trip (InventoryInteractionTest pattern).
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
