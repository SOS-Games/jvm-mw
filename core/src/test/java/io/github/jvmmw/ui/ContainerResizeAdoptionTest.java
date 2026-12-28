package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;
import io.github.sosgames.engine.ui.WindowChrome;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ContainerWindow border-resize adoption, mirroring
 * CharacterResizeAdoptionTest/SpellResizeAdoptionTest:
 * MW_Window border hover (WindowChrome.zoneAt through
 * MwCursors.cursorForZone, openmw_windows.skin.xml MW_Window
 * @ f4bec41) and drag resize through WindowChrome.resizeListener
 * proposals applied with the onResize design minimum (436x300
 * item view plus the fixed rows) as floor and the stage as
 * ceiling, re-applied in onResize. The item grid fills the
 * frame and derives its rows/columns from its size (ItemView
 * Left Top Stretch, openmw_container_window.layout:9
 * @ f4bec41), so it uses the grown frame. Item-drag suppression
 * follows the DragAndDrop drop_ground precedence; accepted
 * sizes persist through the same WindowRectStore the move drag
 * uses. The capture guard keeps border presses apart from the
 * window's bubble-phase move gesture, and UiWindow.frame's
 * border-hit policy lets stage hits land on border strips no
 * descendant covers.
 */
class ContainerResizeAdoptionTest {

    private static ItemModel.ItemStack stack(String id) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = id;
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, 1, false);
    }

    private static ContainerWindow containerShown(Skin skin) {
        ContainerWindow screen = new ContainerWindow(skin, UiTestSupport.mockPanel(),
            UiTestSupport.mockThinPanel(), null, null, null);
        screen.setListener(new ContainerWindow.Listener() {
            @Override
            public void onCloseRequest() {
            }

            @Override
            public void onPaneClosed() {
            }

            @Override
            public void onTakeItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onDragItem(ItemModel.ItemStack stack, int count) {
            }

            @Override
            public void onTakeAll() {
            }

            @Override
            public void onDisposeCorpse() {
            }
        });
        screen.show("Barrel", List.of(stack("item_a"), stack("item_b")),
            ContainerWindow.Mode.Loot, false);
        UiTestSupport.layout(screen);
        return screen;
    }

    private static Actor window(ContainerWindow screen) {
        return UiTestSupport.windowOf(screen);
    }

    // Border hover decision at the laid-out window size: left
    // edge hresize, bottom edge vresize, top-left corner
    // dresize, top-right corner dresize2, centre null.
    @Test
    void hoverCursorAtBorderZones() {
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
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
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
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
    // item grid widens into the grown frame, and onResize keeps
    // the grown size instead of packing back, still on-stage.
    @Test
    void applyResizeGrowsGridAndSurvivesOnResize() {
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();
        ItemView gridBefore = screen.getItemView();
        float gridW = gridBefore.getWidth();
        assertTrue(gridW > 100f, "laid out grid: " + gridW);

        screen.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, win.getX(), win.getY(), w + 80f, h + 40f);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
        assertEquals(h + 40f, win.getHeight(), 0.01f);
        assertTrue(gridBefore.getWidth() > gridW + 40f,
                "grid widens into grown frame: " + gridW + " -> " + gridBefore.getWidth());

        screen.onResize(1280f, 720f);
        assertEquals(w + 80f, win.getWidth(), 0.01f);
        assertEquals(h + 40f, win.getHeight(), 0.01f);
        assertTrue(win.getX() >= 0f && win.getX() + win.getWidth() <= 1280f + 0.01f,
                "on stage at x=" + win.getX());
        assertTrue(win.getY() >= 0f && win.getY() + win.getHeight() <= 720f + 0.01f,
                "on stage at y=" + win.getY());
    }

    // Clamps: a proposal below the design minimum (436px item
    // view plus insets; 300px item view plus caption/fixed rows)
    // floors at that minimum, the laid-out size is accepted
    // again exactly (the floor is the design minimum, not the
    // grown size), and a proposal past the stage caps at the
    // stage (1280x720).
    @Test
    void applyResizeClampsToDesignFloorAndStage() {
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();

        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), 10f, 10f);
        assertTrue(win.getWidth() <= w, "width shrinks toward the design minimum: "
                + win.getWidth() + " <= " + w);
        assertTrue(win.getWidth() >= 436f, "width floor keeps the design grid: "
                + win.getWidth());
        assertTrue(win.getHeight() <= h, "height shrinks toward the design minimum: "
                + win.getHeight() + " <= " + h);
        assertTrue(win.getHeight() > 300f, "height floor keeps caption plus design grid: "
                + win.getHeight());

        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w, h);
        assertEquals(w, win.getWidth(), 0.01f);
        assertEquals(h, win.getHeight(), 0.01f);

        screen.applyResize(WindowChrome.Edge.BOTTOM_RIGHT, 0f, 0f, 5000f, 5000f);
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
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        screen.setSettingsStore(store);
        Actor win = window(screen);
        float w = win.getWidth();
        float h = win.getHeight();

        screen.applyResize(WindowChrome.Edge.RIGHT, win.getX(), win.getY(), w + 80f, h + 40f);

        WindowRectSettings.WindowSettings loaded =
                WindowRectSettings.load(store, WindowRectSettings.Window.CONTAINER);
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
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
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
        ContainerWindow screen = containerShown(UiTestSupport.testSkin());
        SettingsStore store = new SettingsStore(SettingsCatalog.slice1());
        screen.setSettingsStore(store);
        Actor win = window(screen);
        Stage stage = win.getStage();
        primeViewport(stage);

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
