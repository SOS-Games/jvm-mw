package io.github.jvmmw.ui;

import io.github.jvmmw.actor.PlayerMarkedPosition;
import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.graphics.Texture;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * MapScreen marked-position plotting (updateMagicMarkers marked half,
 * mapwindow.cpp:737-752 @ f4bec41): the smark plots inside the fed
 * grid only when the marked cell's worldspace matches the active
 * cell's, and clears with the mark.
 */
class MapScreenMarkedTest {
    private static final PlayerMarkedPosition.MarkedPosition EXTERIOR_MARK =
        new PlayerMarkedPosition.MarkedPosition(100f, 200f, 0f, 0f, "exterior cell", "", false);

    private static MapScreen exteriorScreen() {
        UiTestSupport.initGdx();
        MapScreen screen = new MapScreen(UiTestSupport.testSkin(), null, null);
        screen.setLocalData(new MapScreen.LocalData(new int[] {-1, -1, 1, 1},
            List.of(), List.of(), List.of(), 0, 0, 0.5f, 0.5f, 0f, false));
        return screen;
    }

    @Test
    void markedMarkConversionAndIcon() {
        MapScreen.MarkedMark mark = MapScreen.MarkedMark.of(EXTERIOR_MARK);
        assertNotNull(mark);
        assertEquals(100f, mark.worldX(), 0f);
        assertEquals(200f, mark.worldY(), 0f);
        assertEquals("textures\\menu_map_smark.dds", mark.iconTexture());
        assertEquals(PlayerMarkedPosition.ICON_TEXTURE, mark.iconTexture());
        assertNull(MapScreen.MarkedMark.of(null));
    }

    @Test
    void plotsWhenWorldspaceMatches() {
        MapScreen screen = exteriorScreen();
        assertEquals(0, screen.localView().markedPlotted().size());
        assertNull(screen.markedMark());
        screen.setMarkedPosition(EXTERIOR_MARK, "other exterior cell", "", false);
        assertEquals(EXTERIOR_MARK, screen.markedPosition());
        assertNotNull(screen.markedMark());
        assertEquals(1, screen.localView().markedPlotted().size());
        LocalMapView.MarkedPlotted plotted = screen.localView().markedPlotted().get(0);
        // Same canvas pixel the shared exterior marker plotting gives (MapMath).
        io.github.jvmmw.esm.MapMath.MarkerPosition expected =
            io.github.jvmmw.esm.MapMath.exteriorMarkerPosition(100f, 200f, -1, -1,
                screen.localView().widgetPixels());
        assertEquals(expected.pixelX(), plotted.pixelX());
        assertEquals(expected.pixelY(), plotted.pixelY());
    }

    @Test
    void hiddenWhenWorldspaceDiffersAndClears() {
        MapScreen screen = exteriorScreen();
        // Different parent worldspace: held, but never plotted (mapwindow.cpp:741).
        screen.setMarkedPosition(EXTERIOR_MARK, "cell", "Tribunal", false);
        assertEquals(EXTERIOR_MARK, screen.markedPosition());
        assertNull(screen.markedMark());
        assertEquals(0, screen.localView().markedPlotted().size());
        // Interior active cell against an exterior mark: no plot either.
        screen.setMarkedPosition(EXTERIOR_MARK, "Balmora, Crown Office", "", true);
        assertNull(screen.markedMark());
        assertEquals(0, screen.localView().markedPlotted().size());
        // Same worldspace plots again; clearing drops it.
        screen.setMarkedPosition(EXTERIOR_MARK, "cell", "", false);
        assertEquals(1, screen.localView().markedPlotted().size());
        screen.clearMarkedPosition();
        assertNull(screen.markedPosition());
        assertNull(screen.markedMark());
        assertEquals(0, screen.localView().markedPlotted().size());
        // A null set clears too.
        screen.setMarkedPosition(EXTERIOR_MARK, "cell", "", false);
        screen.setMarkedPosition(null, "cell", "", false);
        assertNull(screen.markedMark());
        assertEquals(0, screen.localView().markedPlotted().size());
    }

    @Test
    void outsideFedGridDoesNotPlot() {
        MapScreen screen = exteriorScreen();
        PlayerMarkedPosition.MarkedPosition far =
            new PlayerMarkedPosition.MarkedPosition(100_000f, 100_000f, 0f, 0f, "cell", "", false);
        screen.setMarkedPosition(far, "cell", "", false);
        // The worldspace gate passes, but the pixel is outside the fed grid.
        assertNotNull(screen.markedMark());
        assertEquals(0, screen.localView().markedPlotted().size());
    }

    @Test
    void markedFallbackGlyphIs8x8() {
        UiTestSupport.initGdx();
        Texture texture = LocalMapView.makeMarkedTexture();
        try {
            assertEquals(8, texture.getWidth());
            assertEquals(8, texture.getHeight());
        } finally {
            texture.dispose();
        }
    }
}
