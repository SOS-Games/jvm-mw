package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapMath;

/**
 * World/local map window over {@link LocalMapView}: marker imagery,
 * the player arrow, and fog are integrator inputs drawn by the
 * embedded local view; the Local/World toggle switches modes; a
 * double-click on a plotted custom marker (or on empty map) is
 * handed to the listener for note editing. There is no close
 * button in the OpenMW layout; Esc/the UI stack closes.
 */
// OpenMW mwgui/mapwindow.cpp:788-870 @ f4bec41 (MapWindow ctor)
public final class MapScreen extends UiScreen {
    public interface Listener {
        /** A custom marker was double-clicked on the map. */
        void onEditMarker(CustomMarkers.Marker marker);

        /**
         * Double-click on empty map: local pixel coords in
         * {@link LocalMapView} plotted space. The integrator converts
         * to a world position/cell and opens the note editor for a
         * new marker (OpenMW onMapDoubleClicked,
         * mwgui/mapwindow.cpp:909-940 @ f4bec41); default is a no-op.
         */
        default void onMapDoubleClicked(float localX, float localY) {
        }

        /** Close requested via Esc/stack (no button in the layout). */
        void onCloseRequest();
    }

    // OpenMW openmw_map_window.layout:4 @ f4bec41 (_Main window).
    private static final float WINDOW_W = 300f;
    private static final float WINDOW_H = 300f;
    // OpenMW openmw_map_window.layout:8,19 @ f4bec41 (LocalMap and
    // GlobalMap ScrollViews, filling the Client area).
    private static final float MAP_W = 284f;
    private static final float MAP_H = 264f;
    // OpenMW files/data/mygui/openmw_windows.skin.xml:733 @ f4bec41
    // (MW_Window_Pinnable Client offset 8 28 in the 256px skin: 8px
    // side/bottom margins, 28px top caption strip).
    private static final float CLIENT_X = 8f;
    private static final float CLIENT_Y = 8f;
    // OpenMW openmw_map_window.layout:32 @ f4bec41 (WorldButton
    // 213 233 61x22, Bottom Right in the 284x264 Client; MyGUI y is
    // down from the Client top, so scene2d y = 264 - 233 - 22 = 9).
    private static final float BUTTON_W = 61f;
    private static final float BUTTON_H = 22f;
    private static final float BUTTON_X = 213f;
    private static final float BUTTON_Y = MAP_H - 233f - BUTTON_H;

    private final Table window;
    private final Group content;
    private final LocalMapView localView;
    // Last map data fed via setMapData, for relayout on resize.
    private int[] lastGrid;
    private int lastGx;
    private int lastGy;
    private float lastNx;
    private float lastNy;
    private int lastTiles = -1;
    private final TitlePlate titlePlate;
    private final TextButton modeButton;
    private final PinState pinState = new PinState();
    private final Image pinButton;
    private final Drawable pinUpArt;
    private final Drawable pinDownArt;
    private Runnable pinToggleCallback;
    private Runnable hiddenToggleCallback;
    private Listener listener;
    private boolean worldMode;
    private float zoom = 1f;
    private List<CustomMarkers.Marker> markers = List.of();

    /**
     * @param background window frame drawable (MenuTextures.panel())
     * @param divider kept for call-site compatibility; the map layout
     *                has no divider widget, so it is not drawn
     */
    // Tag so the private layout ctor below does not clash with the
    // public (Skin, Drawable, Drawable) signature.
    private enum Ctor {
        LAYOUT
    }

    public MapScreen(Skin skin, Drawable background, Drawable divider) {
        this(skin, background, null, null, null, Ctor.LAYOUT);
    }

    /**
     * Layout ctor: frame and caption plate from the loaded menu
     * textures (null-safe: a null {@code textures} falls back to a
     * bare frame and a plateless caption).
     */
    public MapScreen(Skin skin, MenuTextures textures) {
        this(skin, textures == null ? null : textures.panel(),
            textures == null ? null : textures.titlePlate(),
            textures == null ? null : textures.pinUp(),
            textures == null ? null : textures.pinDown(), Ctor.LAYOUT);
    }

    // OpenMW mwgui/mapwindow.cpp:816-860 @ f4bec41 (LocalMap/GlobalMap
    // widgets, WorldButton caption = other mode at :838, EventBoxLocal
    // double-click at :853).
    private MapScreen(Skin skin, Drawable background, Drawable plateBackground,
            Drawable pinUpArt, Drawable pinDownArt, Ctor ctor) {
        super("map", new Group());
        this.pinUpArt = pinUpArt;
        this.pinDownArt = pinDownArt;
        window = new Table(skin);
        window.setBackground(background);
        window.setSize(WINDOW_W, WINDOW_H);
        localView = new LocalMapView(skin);
        localView.setSize(MAP_W, MAP_H);
        // The view itself must be hit-testable across the whole
        // 284x264 map area (the canvas inside it can be smaller), or
        // empty-map double-clicks outside the canvas never arrive.
        localView.setTouchable(Touchable.enabled);
        localView.setMarkerListener(new LocalMapView.MarkerListener() {
            @Override
            public void onMarkerDoubleClicked(LocalMapView.PlottedMarker marker) {
                // OpenMW mwgui/mapwindow.cpp:901-907,1408-1415 @ f4bec41
                // (customMarkerCreated double-click -> edit dialog).
                // Door/detection markers carry no custom marker and
                // have no double-click handler in OpenMW (:1417-1423).
                if (listener != null && marker.customMarker() != null) {
                    listener.onEditMarker(marker.customMarker());
                }
            }

            @Override
            public void onMapDoubleClicked(float localX, float localY) {
                if (listener != null) {
                    listener.onMapDoubleClicked(localX, localY);
                }
            }
        });
        modeButton = new TextButton("World", skin);
        modeButton.setSize(BUTTON_W, BUTTON_H);
        modeButton.setPosition(BUTTON_X, BUTTON_Y);
        modeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW mwgui/mapwindow.cpp:1253-1265 @ f4bec41
                // (onWorldButtonClicked: flip mode, caption = other mode).
                worldMode = !worldMode;
                modeButton.setText(worldMode ? "Local" : "World");
            }
        });

        Group content = new Group();
        this.content = content;
        content.setPosition(CLIENT_X, CLIENT_Y);
        content.setSize(MAP_W, MAP_H);
        content.addActor(localView);
        content.addActor(modeButton);
        window.addActor(content);

        titlePlate = new TitlePlate(skin, plateBackground);
        window.addActor(titlePlate);
        positionTitlePlate();
        // Pin button, sibling of the caption plate at the top-right
        // (windowpinnablebase.cpp @ f4bec41); exact spot in relayout.
        pinButton = new Image(pinUpArt);
        pinButton.setSize(19f, 19f);
        pinButton.setPosition(WINDOW_W - 24f, WINDOW_H - 23f);
        pinButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                // Left button only toggles (windowpinnablebase.cpp:17-30 @ f4bec41).
                if (pinState.onPinButtonPressed(event.getButton() == 0)) {
                    refreshPinSkin();
                }
            }
        });
        window.addActor(pinButton);
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // OpenMW mwgui/windowpinnablebase.cpp:17-36 @ f4bec41 (pin toggle).
    @Override
    public boolean isPinned() {
        return pinState.pinned();
    }

    /** App hook after every pin toggle (flush settings, drop retention when unpinned). */
    public void setPinToggleCallback(Runnable callback) {
        this.pinToggleCallback = callback;
    }

    /** App hook after every hidden toggle (flush settings). */
    public void setHiddenToggleCallback(Runnable callback) {
        this.hiddenToggleCallback = callback;
    }

    private void refreshPinSkin() {
        pinButton.setDrawable(pinState.pinned() ? pinDownArt : pinUpArt);
    }

    /** The embedded local-map actor (also the HUD minimap shape). */
    public LocalMapView localView() {
        return localView;
    }

    /**
     * Window caption (region or cell name).
     * OpenMW mwgui/mapwindow.cpp:1083-1086 @ f4bec41 (setCellName).
     */
    public void setTitleText(String text) {
        titlePlate.setText(text);
        positionTitlePlate();
    }

    /** Center the caption plate on the window's top border. */
    private void positionTitlePlate() {
        float plateW = titlePlate.getPrefWidth();
        float plateH = titlePlate.getPrefHeight();
        titlePlate.setSize(plateW, plateH);
        titlePlate.setPosition((window.getWidth() - plateW) * 0.5f,
            window.getHeight() - plateH * 0.5f);
    }

    /** Show the map with the cell's custom markers. */
    public void show(List<CustomMarkers.Marker> cellMarkers, boolean worldMode) {
        this.markers = cellMarkers == null ? List.of() : new ArrayList<>(cellMarkers);
        this.worldMode = worldMode;
        this.zoom = 1f;
        modeButton.setText(worldMode ? "Local" : "World");
        root().setVisible(true);
        refreshMap();
    }

    /**
     * Feed the local-map grid and player position (replaces direct
     * LocalMapView.show calls so resize can re-plot at the new size).
     * grid is {minX, minY, maxX, maxY} from MapMath.createRect.
     */
    public void setMapData(int[] grid, int gx, int gy, float nx, float ny, int tilesDrawn) {
        lastGrid = grid;
        lastGx = gx;
        lastGy = gy;
        lastNx = nx;
        lastNy = ny;
        lastTiles = tilesDrawn;
        refreshMap();
    }

    // Re-plot markers and redraw the canvas at the current size:
    // cellPixels fits the canvas (the OpenMW canvas fills the client).
    private void refreshMap() {
        if (lastGrid == null) {
            return;
        }
        float cw = localView.getWidth();
        float ch = localView.getHeight();
        int cellPixels = Math.max(4, (int) (Math.min(cw, ch) / 3f));
        List<LocalMapView.PlottedMarker> plotted = new ArrayList<>();
        for (CustomMarkers.Marker marker : markers) {
            if (marker == null) {
                continue;
            }
            int mx = (int) Math.floor(marker.worldX() / MapMath.CELL_SIZE_IN_UNITS);
            int my = (int) Math.floor(marker.worldY() / MapMath.CELL_SIZE_IN_UNITS);
            if (mx < lastGrid[0] || mx > lastGrid[2] || my < lastGrid[1] || my > lastGrid[3]) {
                continue;
            }
            MapMath.MarkerPosition pos = MapMath.exteriorMarkerPosition(
                marker.worldX(), marker.worldY(), lastGrid[0], lastGrid[1], cellPixels);
            plotted.add(new LocalMapView.PlottedMarker(
                marker.note() == null ? "" : marker.note(), pos.pixelX(), pos.pixelY(), marker));
        }
        localView.show(lastGrid, cellPixels, plotted, lastGx, lastGy, lastNx, lastNy, lastTiles);
    }

    /** Custom markers last passed to {@link #show}, as a copy. */
    public List<CustomMarkers.Marker> markers() {
        return List.copyOf(markers);
    }

    /** Mode caption; pure helper for headless tests. */
    public static String modeCaption(boolean worldMode, float zoom) {
        return (worldMode ? "World" : "Local") + "  x" + Math.round(zoom * 100f) + "%";
    }

    public boolean isWorldMode() {
        return worldMode;
    }

    public float zoom() {
        return zoom;
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.MAP);
        // Shift+double-click toggles maximize (windowbase.cpp:65-69 @ f4bec41); attached before the drag listener so tap 2 never starts a drag.
        window.addListener(WindowMaximizeGesture.maximizeListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                winSettings = io.github.jvmmw.settings.WindowRectSettings.toggleMaximized(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.MAP, winSettings);
                if (window.getStage() != null) {
                    onResize(window.getStage().getWidth(), window.getStage().getHeight());
                }
            }));
        // Batch-next21 slice 3: plain double-click toggles [Windows]
        // hidden (windowmanagerimp.cpp:1709-1719 @ f4bec41), attached
        // after maximize and before drag so tap 2 never starts a drag.
        // Batch-next22 slice 2: boot seeding from cfg below mirrors
        // updatePinnedWindows (windowmanagerimp.cpp:2214-2241 @ f4bec41;
        // assignment equals the hidden XOR mShown given the default-false
        // field). The writer stays unconditional (no !pinned gate) so a
        // seeded pinned-hidden pane recovers in-session.
        window.addListener(WindowMaximizeGesture.toggleListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                setHidden(!isHidden());
                io.github.jvmmw.settings.WindowRectSettings.saveHidden(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.MAP, isHidden());
                if (hiddenToggleCallback != null) {
                    hiddenToggleCallback.run();
                }
            }));
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        window.addListener(WindowChrome.dragListener(window,
            io.github.jvmmw.settings.WindowRectSettings.Window.MAP, store, () -> winSettings,
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
        // Pin state from [Windows] (mapwindow.cpp:1267-1272 @ f4bec41):
        // listener first so a restored true also refreshes the skin.
        pinState.setListener(() -> {
            io.github.jvmmw.settings.WindowRectSettings.savePin(store,
                io.github.jvmmw.settings.WindowRectSettings.Window.MAP, pinState.pinned());
            refreshPinSkin();
            if (pinToggleCallback != null) {
                pinToggleCallback.run();
            }
        });
        pinState.setPinned(io.github.jvmmw.settings.WindowRectSettings.loadPin(store,
            io.github.jvmmw.settings.WindowRectSettings.Window.MAP));
        setHidden(io.github.jvmmw.settings.WindowRectSettings.loadHidden(store, io.github.jvmmw.settings.WindowRectSettings.Window.MAP));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.MAP));
    }

    /**
     * Tracked-window placement (mapwindow via trackWindow
     * @ f4bec41): the regular fraction rect (.63,.015,.36,.37 of the
     * view, settings-default.cfg:706-710), clamped on-screen, with
     * the canvas taking the rect. Stage size arrives in design
     * units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        float[] rect = UiScale.fractionRect(windowRect(), stageWidth, stageHeight);
        window.setSize(rect[2], rect[3]);
        window.setPosition(rect[0], rect[1]);
        relayout(rect[2], rect[3]);
        positionTitlePlate();
    }

    // Client area at the given window size: 8px sides/bottom, 28px
    // caption strip on top (openmw_map_window.layout @ f4bec41);
    // the World toggle keeps its bottom-right corner.
    private void relayout(float w, float h) {
        float contentW = Math.max(40f, w - 2f * CLIENT_X);
        float contentH = Math.max(40f, h - CLIENT_X - 28f);
        content.setSize(contentW, contentH);
        localView.setSize(contentW, contentH);
        modeButton.setPosition(contentW - BUTTON_W - 10f, 9f);
        pinButton.setPosition(w - 24f, h - 23f);
        refreshMap();
    }
}
