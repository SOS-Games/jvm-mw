package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScale;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;

import io.github.jvmmw.settings.SettingsCatalog;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;
import io.github.jvmmw.settings.WindowRectSettings.Window;
import io.github.sosgames.engine.core.WindowRect;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * WindowChrome hand-computed cases from OpenMW @ f4bec41:
 * clampWindowCoordinates (windowbase.cpp:107-133), fraction write
 * (windowmanagerimp.cpp:1980-1983) via saveRegular (:1985).
 * No OpenMW unit test covers the clamp, so expectations are
 * arithmetic from the C++ bodies, shown per case.
 */
class WindowChromeTest {

    @BeforeAll
    static void initGdx() {
        UiTestSupport.initGdx();
    }

    private static SettingsStore newStore() {
        return new SettingsStore(SettingsCatalog.slice1());
    }

    // a. All four edges (view 800x600, window 200x150):
    // left edge: max(0, -50) = 0 (:118); right edge: 700+200 > 800
    // -> 800-200 = 600 (:122-123); bottom edge: max(0, -30) = 0
    // (:119); top edge: 500+150 > 600 -> 600-150 = 450 (:125-126).
    // Interior positions pass through: 100+200 <= 800, 100+150 <= 600.
    @Test
    void clampAtAllFourEdges() {
        assertEquals(0f, WindowChrome.clampX(-50f, 200f, 800f), 0f);
        assertEquals(600f, WindowChrome.clampX(700f, 200f, 800f), 0f);
        assertEquals(0f, WindowChrome.clampY(-30f, 150f, 600f), 0f);
        assertEquals(450f, WindowChrome.clampY(500f, 150f, 600f), 0f);
        assertEquals(100f, WindowChrome.clampX(100f, 200f, 800f), 0f);
        assertEquals(100f, WindowChrome.clampY(100f, 150f, 600f), 0f);
    }

    // b. Oversize window: width clamps to the view first (:120,
    // std::clamp(900, 0, 800) = 800), then 50+800 > 800 pins the
    // origin at 800-800 = 0. Negative size clamps to 0 (:120),
    // so only the max(0, x) rule applies: max(0, -5) = 0.
    // Non-positive view is the Java guard: always 0.
    @Test
    void clampOversizeAndGuards() {
        assertEquals(0f, WindowChrome.clampX(50f, 900f, 800f), 0f);
        assertEquals(0f, WindowChrome.clampY(50f, 700f, 600f), 0f);
        assertEquals(0f, WindowChrome.clampX(-5f, -10f, 800f), 0f);
        assertEquals(0f, WindowChrome.clampX(50f, 200f, 0f), 0f);
        assertEquals(0f, WindowChrome.clampY(50f, 150f, -1f), 0f);
    }

    // c. Fraction round-trip through UiScale.fractionRect.
    // Pixels (bottom-origin) 200,150,400x300 in 800x600:
    // fx = 200/800 = 0.25; fy = (600-150-300)/600 = 150/600 = 0.25;
    // fw = 400/800 = 0.5; fh = 300/600 = 0.5. Back: w = (int)(0.5*800)
    // = 400, h = (int)(0.5*600) = 300, left = (int)(0.25*800) = 200,
    // top = (int)(0.25*600) = 150, yBottom = 600-150-300 = 150.
    @Test
    void fractionRoundTrip() {
        WindowRect f = WindowChrome.toFractions(200f, 150f, 400f, 300f, 800f, 600f);
        assertEquals(0.25f, f.x(), 1e-6f);
        assertEquals(0.25f, f.y(), 1e-6f);
        assertEquals(0.5f, f.w(), 1e-6f);
        assertEquals(0.5f, f.h(), 1e-6f);
        float[] px = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(f.x(), f.y(), f.w(), f.h()), 800f, 600f);
        assertEquals(200f, px[0], 0f);
        assertEquals(150f, px[1], 0f);
        assertEquals(400f, px[2], 0f);
        assertEquals(300f, px[3], 0f);
    }

    // d. Y flip: bottom-origin py=0 (window hug the bottom) gives
    // fy = (600-0-150)/600 = 450/600 = 0.75 (near the MyGUI bottom,
    // since MyGUI y counts from the top); py=450 -> fy =
    // (600-450-150)/600 = 0. Zero view throws (Java guard).
    @Test
    void toFractionsFlipsYAndRejectsZeroView() {
        assertEquals(0.75f,
                WindowChrome.toFractions(0f, 0f, 200f, 150f, 800f, 600f).y(), 1e-6f);
        assertEquals(0f,
                WindowChrome.toFractions(0f, 450f, 200f, 150f, 800f, 600f).y(), 1e-6f);
        assertThrows(IllegalArgumentException.class,
                () -> WindowChrome.toFractions(0f, 0f, 200f, 150f, 0f, 600f));
        assertThrows(IllegalArgumentException.class,
                () -> WindowChrome.toFractions(0f, 0f, 200f, 150f, 800f, 0f));
    }

    private static InputEvent event(float stageX, float stageY) {
        InputEvent event = new InputEvent();
        event.setStageX(stageX);
        event.setStageY(stageY);
        return event;
    }

    // e. Full drag (view 800x600, window 200x150 at 100,100):
    // grab at (130,220) -> offset (130-100, 220-100) = (30,120);
    // drag to (230,270) -> (230-30, 270-120) = (200,150), inside
    // the view (200+200 <= 800, 150+150 <= 600) so no clamp.
    // Release persists (:1980-1985): fx = 200/800 = 0.25,
    // fy = (600-150-150)/600 = 0.5, fw = 200/800 = 0.25,
    // fh = 150/600 = 0.25, and the pre-set maximized=true clears.
    @Test
    void dragMovesClampsAndPersistsOnRelease() {
        SettingsStore store = newStore();
        store.setBool("map maximized", "Windows", true);
        Group window = new Group();
        window.setSize(200f, 150f);
        window.setPosition(100f, 100f);
        InputListener listener = WindowChrome.dragListener(window, new WindowRectStore(store, Window.MAP), "map",
                () -> 800f, () -> 600f);

        assertTrue(listener.touchDown(event(130f, 220f), 130f, 220f, 0, 0));
        listener.touchDragged(event(230f, 270f), 230f, 270f, 0);
        assertEquals(200f, window.getX(), 0f);
        assertEquals(150f, window.getY(), 0f);
        // Not persisted until release.
        assertNull(store.getUserString("map x", "Windows"));
        listener.touchUp(event(230f, 270f), 230f, 270f, 0, 0);
        assertEquals("0.25", store.getUserString("map x", "Windows"));
        assertEquals("0.5", store.getUserString("map y", "Windows"));
        assertEquals("0.25", store.getUserString("map w", "Windows"));
        assertEquals("0.25", store.getUserString("map h", "Windows"));
        assertEquals("false", store.getUserString("map maximized", "Windows"));
    }

    // f. Drag past the corner clamps live (:1975): grab offset
    // (30,120) as in e; pointer (2000,2000) -> raw (1970,1880) ->
    // clamped to (800-200, 600-150) = (600,450). Release persists
    // the clamped rect: fx = 600/800 = 0.75,
    // fy = (600-450-150)/600 = 0, fw = 0.25, fh = 0.25.
    @Test
    void dragPastCornerClampsLiveAndPersistsClamped() {
        SettingsStore store = newStore();
        Group window = new Group();
        window.setSize(200f, 150f);
        window.setPosition(100f, 100f);
        InputListener listener = WindowChrome.dragListener(window, new WindowRectStore(store, Window.MAP), "map",  () -> 800f, () -> 600f);

        assertTrue(listener.touchDown(event(130f, 220f), 130f, 220f, 0, 0));
        listener.touchDragged(event(2000f, 2000f), 2000f, 2000f, 0);
        assertEquals(600f, window.getX(), 0f);
        assertEquals(450f, window.getY(), 0f);
        listener.touchUp(event(2000f, 2000f), 2000f, 2000f, 0, 0);
        assertEquals("0.75", store.getUserString("map x", "Windows"));
        assertEquals("0.0", store.getUserString("map y", "Windows"));
        assertEquals("0.25", store.getUserString("map w", "Windows"));
        assertEquals("0.25", store.getUserString("map h", "Windows"));
    }

    // g. Pointer discipline: right-button press (button 1) starts
    // no drag; a second pointer's moves/releases are ignored while
    // pointer 0 drags; null store moves the window but persists
    // nothing (saveRegular defaults-only no-op).
    @Test
    void dragIgnoresOtherPointerAndNullStorePersistsNothing() {
        Group window = new Group();
        window.setSize(200f, 150f);
        window.setPosition(100f, 100f);
        InputListener listener = WindowChrome.dragListener(window, null, "map",  () -> 800f, () -> 600f);

        assertFalse(listener.touchDown(event(130f, 220f), 130f, 220f, 0, 1));
        listener.touchDragged(event(230f, 270f), 230f, 270f, 0);
        assertEquals(100f, window.getX(), 0f);

        assertTrue(listener.touchDown(event(130f, 220f), 130f, 220f, 0, 0));
        listener.touchDragged(event(500f, 500f), 500f, 500f, 1);
        assertEquals(100f, window.getX(), 0f);
        listener.touchUp(event(500f, 500f), 500f, 500f, 1, 0);
        listener.touchDragged(event(230f, 270f), 230f, 270f, 0);
        assertEquals(200f, window.getX(), 0f);
        assertEquals(150f, window.getY(), 0f);
        listener.touchUp(event(230f, 270f), 230f, 270f, 0, 0);
    }

    // h. Plain click (press + release, no move): upstream fires
    // no coord change, so nothing persists and a maximized
    // window stays maximized (:1962-1986 trigger is the change,
    // not the release).
    @Test
    void plainClickWithoutMovePersistsNothing() {
        SettingsStore store = newStore();
        store.setBool("map maximized", "Windows", true);
        Group window = new Group();
        window.setSize(200f, 150f);
        window.setPosition(100f, 100f);
        InputListener listener = WindowChrome.dragListener(window, new WindowRectStore(store, Window.MAP), "map",  () -> 800f, () -> 600f);

        assertTrue(listener.touchDown(event(130f, 220f), 130f, 220f, 0, 0));
        listener.touchUp(event(130f, 220f), 130f, 220f, 0, 0);
        assertNull(store.getUserString("map x", "Windows"));
        assertEquals("true", store.getUserString("map maximized", "Windows"));
    }
}

