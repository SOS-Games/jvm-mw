package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowMaximizeGesture;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.sosgames.engine.ui.PinState;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import io.github.jvmmw.actor.DetectMarksRules;
import io.github.jvmmw.actor.PlayerMarkedPosition;
import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.GlobalMapImage;
import io.github.jvmmw.esm.MapFog;
import io.github.jvmmw.esm.MapMath;
import io.github.jvmmw.settings.MapSettings;

/**
 * World/local map window (MapWindow, mwgui/mapwindow.cpp @ f4bec41):
 * the local view shows per-cell pictures with fog, door markers,
 * custom markers, detect-effect marks, the Mark-spell position, and the player arrow; the
 * world view shows the terrain-color island with explored stamps. The Local/World
 * toggle switches modes; zooming past a bound hands over to the
 * other mode (onMapZoomed). A double-click on a plotted custom
 * marker (or on empty local map) goes to the listener for note
 * editing. There is no close button; Esc/the UI stack closes.
 */
public final class MapScreen extends UiScreen {
    public interface Listener {
        /** A custom marker was double-clicked on the map. */
        void onEditMarker(CustomMarkers.Marker marker);

        /**
         * Double-click on empty local map, in the local view's
         * actor coords. The integrator converts through its view
         * offset and opens the note editor for a new marker
         * (onMapDoubleClicked, mwgui/mapwindow.cpp:909-940 @ f4bec41);
         * default is a no-op.
         */
        default void onMapDoubleClicked(float localX, float localY) {
        }

        /** Close requested via Esc/stack (no button in the layout). */
        void onCloseRequest();
    }

    /** One door to plot, in world (TES) coordinates. */
    public record DoorWorld(String name, float worldX, float worldY) {
    }

    /**
     * One detect-effect mark to plot (LocalMapBase::addDetectionMarkers,
     * mwgui/mapwindow.cpp:550-585 @ f4bec41): world position plus the
     * detect kind. {@link #iconTexture()} names the upstream 8px
     * marker texture for the kind (mapwindow.cpp:559-570 @ f4bec41);
     * null kind yields the empty view upstream leaves for unknown
     * types.
     */
    public record DetectedMark(float worldX, float worldY, DetectMarksRules.Kind kind) {
        /** Convert a rules mark (worldimp.cpp listDetectedReferences @ f4bec41) for plotting. */
        public static DetectedMark of(DetectMarksRules.Mark mark) {
            return mark == null ? null : new DetectedMark(mark.worldX(), mark.worldY(), mark.kind());
        }

        /** Upstream marker texture path for this kind (mapwindow.cpp:561-570 @ f4bec41). */
        public String iconTexture() {
            if (kind == null) {
                return "";
            }
            return switch (kind) {
                case CREATURE -> "textures\\detect_animal_icon.dds";
                case KEY -> "textures\\detect_key_icon.dds";
                case ENCHANTMENT -> "textures\\detect_enchantment_icon.dds";
            };
        }
    }

    /**
     * The Mark-spell position to plot (LocalMapBase::updateMagicMarkers
     * marked half, mwgui/mapwindow.cpp:737-752 @ f4bec41): world
     * position only; the cell/worldspace gate stays with
     * {@link PlayerMarkedPosition#shouldPlot} and the integrator's
     * {@link #setMarkedPosition} descriptor.
     */
    public record MarkedMark(float worldX, float worldY) {
        /** Convert a marked position (Player::getMarkedPosition @ f4bec41) for plotting. */
        public static MarkedMark of(PlayerMarkedPosition.MarkedPosition marked) {
            return marked == null ? null : new MarkedMark(marked.x(), marked.y());
        }

        /** Upstream marker texture path (mapwindow.cpp:748 @ f4bec41). */
        public String iconTexture() {
            return PlayerMarkedPosition.ICON_TEXTURE;
        }
    }

    /**
     * Local-map feed from the integrator. {@code grid} is
     * {minX, minY, maxX, maxY} exterior, or MapFog.interiorGrid()
     * for interiors; player cell/normalized coords are already
     * decomposed for the active space. {@code detected} carries the
     * current detect-effect marks (empty when none are active);
     * {@link #setDetectedMarks(List)} overrides it between feeds.
     */
    public record LocalData(int[] grid, List<LocalMapView.CellImage> cells,
                            List<CustomMarkers.Marker> markers, List<DoorWorld> doors,
                            int playerCellX, int playerCellY, float nx, float ny,
                            float arrowRotationDeg, boolean interior,
                            List<DetectedMark> detected) {
        /** Feed without detect marks; existing integrator sites keep compiling. */
        public LocalData(int[] grid, List<LocalMapView.CellImage> cells,
                         List<CustomMarkers.Marker> markers, List<DoorWorld> doors,
                         int playerCellX, int playerCellY, float nx, float ny,
                         float arrowRotationDeg, boolean interior) {
            this(grid, cells, markers, doors, playerCellX, playerCellY, nx, ny,
                arrowRotationDeg, interior, List.of());
        }
    }

    /** Global-map feed from the integrator. */
    public record GlobalData(GlobalMapImage.Bounds bounds, int[] base, int[] overlay, int overlayVersion,
                             float worldX, float worldY, float arrowRotationDeg,
                             List<GlobalMapView.VisitedMarker> visited,
                             Map<Long, Integer> customCounts) {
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
    // Resize floor: relayout's 40px canvas floor plus the client
    // insets (8px sides/bottom, 28px caption strip), so the canvas
    // never drops below its design minimum (layout MinSize 40 40,
    // openmw_map_window.layout:5 @ f4bec41).
    private static final float MIN_WINDOW_W = 40f + 2f * CLIENT_X;
    private static final float MIN_WINDOW_H = 40f + CLIENT_X + 28f;

    private final Table window;
    private final Group content;
    private final LocalMapView localView;
    private final GlobalMapView globalView;
    private LocalData lastLocal;
    // Detected-marks override from setDetectedMarks; null = plot the
    // marks carried by the last LocalData feed.
    private List<DetectedMark> detectedOverride;
    // Marked-position override from setMarkedPosition: the marked
    // position plus the active-cell descriptor its worldspace gate
    // compares against (mapwindow.cpp:740-741 @ f4bec41).
    private PlayerMarkedPosition.MarkedPosition markedOverride;
    private String markedActiveCellId;
    private String markedActiveWorldSpaceId;
    private boolean markedActiveInterior;
    private GlobalData lastGlobal;
    private MapFog mapFog;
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
    private float lastCenterWorldX = Float.NaN;
    private float lastCenterWorldY = Float.NaN;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // JournalWindowScreen: hover maps zones via MwCursors.cursorForZone,
    // drag proposals apply through applyResize. Suppressed while an
    // item drag is active (drop_ground precedence, DragAndDrop.java:109):
    // the integrator wires the supplier to DragAndDrop.isOnDragAndDrop;
    // unwired, hover and resize behave as if no item drag is active.
    private BooleanSupplier itemDragActive = () -> false;
    // User-resized window size (0 = tracked-rect size). onResize
    // re-applies it, clamped [design floor, stage], unless the
    // maximized rect wins.
    private float userW;
    private float userH;
    private float lastStageW;
    private float lastStageH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // Retained so border resizes persist through the same store the
    // move drag uses (bound in setSettingsStore).
    private WindowRectStore rectStore;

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

    // OpenMW mwgui/mapwindow.cpp:816-870 @ f4bec41 (LocalMap/GlobalMap
    // widgets, WorldButton caption = other mode at :838, EventBoxLocal
    // double-click at :853, wheel gated on allowZooming at :844-855).
    private MapScreen(Skin skin, Drawable background, Drawable plateBackground,
            Drawable pinUpArt, Drawable pinDownArt, Ctor ctor) {
        super("map", new Group());
        this.pinUpArt = pinUpArt;
        this.pinDownArt = pinDownArt;
        // Hand-built frame (not UiWindow.frame): windowTable carries
        // the same border-hit policy, so uncovered border strips
        // (left edge, outer panel ring) reach the resize/hover
        // listeners; interior pass-through is unchanged.
        window = UiWindow.windowTable(skin);
        window.setBackground(background);
        window.align(Align.topLeft);
        window.setSize(WINDOW_W, WINDOW_H);
        localView = new LocalMapView(skin);
        localView.setSize(MAP_W, MAP_H);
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
        globalView = new GlobalMapView(skin);
        globalView.setSize(MAP_W, MAP_H);
        globalView.setTouchable(Touchable.enabled);
        // Zoom bound hand-overs (onMapZoomed, mapwindow.cpp:963-999
        // @ f4bec41): local zoom-out past the fit switches to the
        // global map at zoom 4; global zoom-in past 4 switches back
        // to the local map at its minimum zoom. The other two
        // bounds just stop (upstream returns without switching).
        localView.setZoomLimitListener(zoomingIn -> {
            if (!zoomingIn) {
                globalView.setZoom(4f);
                setWorldMode(true);
            }
        });
        localView.setZoomListener(this::refreshLocal);
        globalView.setZoomLimitListener(zoomingIn -> {
            if (zoomingIn) {
                setWorldMode(false);
                refreshLocal();
                localView.centerView();
            }
        });
        globalView.setZoomListener(this::refreshGlobal);
        globalView.setVisible(false);
        modeButton = new TextButton("World", skin);
        modeButton.setSize(BUTTON_W, BUTTON_H);
        modeButton.setPosition(BUTTON_X, BUTTON_Y);
        modeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW mwgui/mapwindow.cpp:1253-1265 @ f4bec41
                // (onWorldButtonClicked: flip mode, caption = other mode).
                setWorldMode(!worldMode);
            }
        });

        Group content = new Group();
        this.content = content;
        content.setPosition(CLIENT_X, CLIENT_Y);
        content.setSize(MAP_W, MAP_H);
        content.addActor(localView);
        content.addActor(globalView);
        content.addActor(modeButton);
        window.addActor(content);

        // Caption row: first row of the window table, between
        // the panel top border and the map canvas (28px strip,
        // openmw_map_window.layout @ f4bec41).
        Table captionBar = new Table(skin);
        captionBar.setBackground(plateBackground);
        Cell<?> captionCell = window.add(captionBar).fillX().height(28f).align(Align.left);
        window.row();

        titlePlate = new TitlePlate(skin, plateBackground);
        // Pin button rides the caption row at the right
        // (windowpinnablebase.cpp @ f4bec41).
        pinButton = new Image(pinUpArt);
        pinButton.setSize(19f, 19f);
        pinButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                // Left button only toggles (windowpinnablebase.cpp:17-30 @ f4bec41).
                if (pinState.onPinButtonPressed(event.getButton() == 0)) {
                    refreshPinSkin();
                }
            }
        });
        UiWindow.captionCells(captionBar, captionCell, titlePlate, pinButton);
        captionCell.height(Math.max(28f, titlePlate.getPrefHeight()));
        ((Group) root()).addActor(window);
        attachResizeAndHover();
        root().setVisible(false);
    }

    /** Map category settings (allow zooming default off, widget size, initial mode). */
    public void setMapSettings(MapSettings settings) {
        if (settings == null) {
            return;
        }
        localView.setBaseWidgetSize(settings.localMapWidgetSize());
        localView.setGlobalMapCellSize(settings.globalMapCellSize());
        localView.setAllowZooming(settings.allowZooming());
        globalView.setAllowZooming(settings.allowZooming());
        setWorldMode(settings.global());
    }

    /** Interior decomposition source (worldToInteriorMapPosition). */
    public void setMapFog(MapFog fog) {
        this.mapFog = fog;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * JournalWindowScreen: wire to {@code dragAndDrop::isOnDragAndDrop}.
     * While it reports an active item drag, border hover sets no
     * resize cursor and border drags propose no resize.
     */
    public void setItemDragActiveSupplier(BooleanSupplier itemDragActive) {
        this.itemDragActive = Objects.requireNonNull(itemDragActive, "itemDragActive");
    }

    private float stageW() {
        var stage = window.getStage();
        return stage != null ? stage.getWidth() : lastStageW;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : lastStageH;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // Like the inventory window, this window also carries bubble
    // gestures in setSettingsStore (move drag, maximize, hidden
    // toggle), and one border press must not start two gestures:
    // the resize listener and the guard are capture listeners, in
    // that order, so a border press records the resize grab and
    // then stops before the bubble phase. Interior presses pass
    // through untouched; border double-clicks no longer reach the
    // bubble-phase maximize/hidden gestures (8px strip only).
    private void attachResizeAndHover() {
        window.addCaptureListener(WindowChrome.resizeListener(window,
                () -> MIN_WINDOW_W, () -> MIN_WINDOW_H,
                this::stageW, this::stageH, this::applyResize));
        window.addCaptureListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (button != 0 || itemDragActive.getAsBoolean()) {
                    return false;
                }
                if (WindowChrome.zoneAt(x, y, window.getWidth(), window.getHeight())
                        == WindowChrome.Edge.NONE) {
                    return false;
                }
                event.stop();
                return true;
            }
        });
        window.addListener(new InputListener() {
            @Override
            public boolean mouseMoved(InputEvent event, float x, float y) {
                boolean dragging = itemDragActive.getAsBoolean();
                if (dragging) {
                    hoverCursor = null;
                    return false;
                }
                String name = hoverCursorAt(x, y, false);
                if (name != null) {
                    MwCursors.set(name);
                    hoverCursor = name;
                } else if (hoverCursor != null) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
                return false;
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer,
                             com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && hoverCursor != null && !itemDragActive.getAsBoolean()) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
            }
        });
    }

    /**
     * Pure hover decision for a window-local point: the resize
     * pointer name for the border zone there, or null in the
     * interior and while an item drag is active (drop_ground
     * precedence). Uses the window's current size.
     */
    String hoverCursorAt(float localX, float localY, boolean dragActive) {
        return MwCursors.cursorForZone(
                WindowChrome.zoneAt(localX, localY, window.getWidth(), window.getHeight()),
                dragActive);
    }

    // Applies one engine resize proposal. The design floor (40px
    // canvas plus client insets) is the bottom and the stage the
    // ceiling. relayout runs first so the map canvas and the World
    // button corner follow the frame (upstream's anchored layout
    // stretches the ScrollViews, openmw_map_window.layout:8,19;
    // MinSize 40 40 at :5). The accepted rect persists through the
    // same WindowRectStore the move drag uses, and the cached
    // winSettings follow it, so the next onResize loads the grown
    // rect instead of snapping back. Ignored while an item drag is
    // active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, MIN_WINDOW_W, sw);
        float ch = clampUserSize(h, MIN_WINDOW_H, sh);
        userW = cw;
        userH = ch;
        relayout(cw, ch);
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        window.validate();
        persistResizeRect(sw, sh);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("map", fractions);
        if (winSettings != null) {
            winSettings = new io.github.jvmmw.settings.WindowRectSettings.WindowSettings(
                    new io.github.jvmmw.settings.WindowRectSettings.WindowRect(
                            fractions.x(), fractions.y(), fractions.w(), fractions.h()),
                    winSettings.maximized(), false);
        }
    }

    private static float clampUserSize(float proposed, float floor, float stage) {
        float f = Math.min(Math.max(0f, floor), stage);
        return Math.min(stage, Math.max(proposed, f));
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

    /** The embedded local-map actor. */
    public LocalMapView localView() {
        return localView;
    }

    /** The embedded global-map actor. */
    public GlobalMapView globalView() {
        return globalView;
    }

    /**
     * Window caption (region or cell name).
     * OpenMW mwgui/mapwindow.cpp:1083-1086 @ f4bec41 (setCellName).
     */
    public void setTitleText(String text) {
        titlePlate.setText(text);
    }

    /**
     * Replace the plotted detect marks without a new local-map feed
     * (upstream rebuilds them on a 0.25s timer,
     * mapwindow.cpp:595-601,726-735 @ f4bec41). The override wins
     * over the last feed's {@code detected} list until replaced;
     * null restores the feed-carried marks.
     */
    public void setDetectedMarks(List<DetectedMark> marks) {
        detectedOverride = marks;
        refreshLocal();
    }

    /** Clear plotted detect marks; call when the detect effects end. */
    public void clearDetectedMarks() {
        detectedOverride = List.of();
        refreshLocal();
    }

    /** Marks currently plotted (override wins over the feed), as a copy. */
    public List<DetectedMark> detectedMarks() {
        List<DetectedMark> marks = effectiveDetected();
        return marks == null ? List.of() : List.copyOf(marks);
    }

    /**
     * Set the Mark-spell position to plot, with the active cell it is
     * gated against (LocalMapBase::updateMagicMarkers marked half,
     * mapwindow.cpp:737-752 @ f4bec41): the marker plots only when
     * {@link PlayerMarkedPosition#shouldPlot} passes for the active
     * cell's worldspace. A null {@code marked} clears the marker.
     */
    public void setMarkedPosition(PlayerMarkedPosition.MarkedPosition marked,
                                  String activeCellId, String activeWorldSpaceId, boolean activeInterior) {
        markedOverride = marked;
        markedActiveCellId = activeCellId;
        markedActiveWorldSpaceId = activeWorldSpaceId;
        markedActiveInterior = activeInterior;
        refreshLocal();
    }

    /** Clear the plotted marked position (no Mark cast yet, or the mark was dropped). */
    public void clearMarkedPosition() {
        markedOverride = null;
        refreshLocal();
    }

    /** Marked position currently held for plotting, or null when none is set. */
    public PlayerMarkedPosition.MarkedPosition markedPosition() {
        return markedOverride;
    }

    /**
     * The mark that would plot now: the held position when its
     * worldspace gate passes for the active cell, else null. Pure
     * plotting decision for tests; the on-map pixel additionally
     * requires the position inside the fed grid.
     */
    public MarkedMark markedMark() {
        if (markedOverride == null
            || !PlayerMarkedPosition.shouldPlot(markedOverride, markedActiveCellId,
                markedActiveWorldSpaceId, markedActiveInterior)) {
            return null;
        }
        return MarkedMark.of(markedOverride);
    }

    private List<DetectedMark> effectiveDetected() {
        if (detectedOverride != null) {
            return detectedOverride;
        }
        return lastLocal == null ? null : lastLocal.detected();
    }

    /** Feed the local map (replaces the old setMapData grid feed). */
    public void setLocalData(LocalData data) {
        lastLocal = data;
        refreshLocal();
        if (data != null) {
            maybeCenterLocal(data);
        }
    }

    /** Feed the global map. */
    public void setGlobalData(GlobalData data) {
        lastGlobal = data;
        refreshGlobal();
    }

    // setPlayerPos recenters whenever the player moved
    // (mapwindow.cpp:525-530 @ f4bec41); panning while standing
    // still sticks, walking recenters.
    private void maybeCenterLocal(LocalData data) {
        float worldX = (data.playerCellX() + data.nx()) * MapMath.CELL_SIZE_IN_UNITS;
        float worldY = (data.playerCellY() + 1f - data.ny()) * MapMath.CELL_SIZE_IN_UNITS;
        if (Float.isNaN(lastCenterWorldX)
            || (worldX - lastCenterWorldX) * (worldX - lastCenterWorldX)
                + (worldY - lastCenterWorldY) * (worldY - lastCenterWorldY) > 0.001f) {
            lastCenterWorldX = worldX;
            lastCenterWorldY = worldY;
            localView.centerView();
        }
    }

    /** Show the window in the current mode with the last fed data. */
    public void show() {
        root().setVisible(true);
        lastCenterWorldX = Float.NaN;
        if (worldMode) {
            refreshGlobal();
            globalView.centerView();
        } else {
            refreshLocal();
            localView.centerView();
        }
    }

    /** Mode caption; pure helper for headless tests. */
    public static String modeCaption(boolean worldMode, float zoom) {
        return (worldMode ? "World" : "Local") + "  x" + Math.round(zoom * 100f) + "%";
    }

    public boolean isWorldMode() {
        return worldMode;
    }

    /** Switch Local/World visibility and caption (onWorldButtonClicked). */
    public void setWorldMode(boolean global) {
        worldMode = global;
        globalView.setVisible(global);
        localView.setVisible(!global);
        modeButton.setText(global ? "Local" : "World");
        if (global) {
            refreshGlobal();
        } else {
            refreshLocal();
        }
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    private void refreshLocal() {
        LocalData data = lastLocal;
        if (data == null || data.grid() == null) {
            return;
        }
        int cellPixels = localView.widgetPixels();
        List<LocalMapView.PlottedMarker> plotted = new ArrayList<>();
        if (data.markers() != null) {
            for (CustomMarkers.Marker marker : data.markers()) {
                if (marker == null) {
                    continue;
                }
                int[] pixel = plotWorld(data, marker.worldX(), marker.worldY(), cellPixels);
                if (pixel != null) {
                    plotted.add(new LocalMapView.PlottedMarker(
                        marker.note() == null ? "" : marker.note(), pixel[0], pixel[1], marker));
                }
            }
        }
        List<LocalMapView.DoorPlotted> doors = new ArrayList<>();
        if (data.doors() != null) {
            for (DoorWorld door : data.doors()) {
                if (door == null) {
                    continue;
                }
                int[] pixel = plotWorld(data, door.worldX(), door.worldY(), cellPixels);
                if (pixel != null) {
                    doors.add(new LocalMapView.DoorPlotted(
                        door.name() == null ? "" : door.name(), pixel[0], pixel[1]));
                }
            }
        }
        // Detect marks plot through the door-marker idiom (8px,
        // non-interactive, mapwindow.cpp:578-582 @ f4bec41) with the
        // kind carried for the per-kind glyph (mapwindow.cpp:558-570).
        List<DetectedMark> detected = effectiveDetected();
        if (detected != null) {
            for (DetectedMark mark : detected) {
                if (mark == null || mark.kind() == null) {
                    continue;
                }
                int[] pixel = plotWorld(data, mark.worldX(), mark.worldY(), cellPixels);
                if (pixel != null) {
                    doors.add(new LocalMapView.DoorPlotted(
                        detectLabel(mark.kind()), pixel[0], pixel[1], mark.kind()));
                }
            }
        }
        // Marked position (mapwindow.cpp:737-752 @ f4bec41): plots
        // only when its cell's worldspace matches the active cell's,
        // through the same grid gate as the other markers.
        List<LocalMapView.MarkedPlotted> markedPlotted = new ArrayList<>();
        MarkedMark markedMark = markedMark();
        if (markedMark != null) {
            int[] pixel = plotWorld(data, markedMark.worldX(), markedMark.worldY(), cellPixels);
            if (pixel != null) {
                markedPlotted.add(new LocalMapView.MarkedPlotted(pixel[0], pixel[1]));
            }
        }
        localView.show(data.grid(), data.cells(), plotted, doors, markedPlotted,
            data.playerCellX(), data.playerCellY(), data.nx(), data.ny(), data.arrowRotationDeg());
    }

    // Plotted-name token per detect kind (MagicRules EFFECT_NAMES @ f4bec41).
    private static String detectLabel(DetectMarksRules.Kind kind) {
        return switch (kind) {
            case CREATURE -> "DetectAnimal";
            case KEY -> "DetectKey";
            case ENCHANTMENT -> "DetectEnchantment";
        };
    }

    // World -> canvas pixel for one marker/door, or null outside the grid.
    private int[] plotWorld(LocalData data, float worldX, float worldY, int cellPixels) {
        int[] grid = data.grid();
        if (data.interior()) {
            if (mapFog == null || !mapFog.hasInteriorLayout()) {
                return null;
            }
            float[] decomposed = mapFog.worldToInteriorMapPosition(worldX, worldY);
            int segX = (int) decomposed[2];
            int segY = (int) decomposed[3];
            // Interior grid is {-1,-1,segsX,segsY}: segments run
            // 0..segsX-1 by 0..segsY-1.
            if (segX < 0 || segY < 0 || segX >= grid[2] || segY >= grid[3]) {
                return null;
            }
            return MapMath.getPosition(segX, segY, decomposed[0], decomposed[1],
                grid[0], grid[3], cellPixels);
        }
        int mx = (int) Math.floor(worldX / MapMath.CELL_SIZE_IN_UNITS);
        int my = (int) Math.floor(worldY / MapMath.CELL_SIZE_IN_UNITS);
        if (mx < grid[0] || mx > grid[2] || my < grid[1] || my > grid[3]) {
            return null;
        }
        MapMath.MarkerPosition pos = MapMath.exteriorMarkerPosition(worldX, worldY, grid[0], grid[1], cellPixels);
        return new int[] {pos.pixelX(), pos.pixelY()};
    }

    private void refreshGlobal() {
        GlobalData data = lastGlobal;
        if (data == null || data.bounds() == null) {
            return;
        }
        globalView.show(data.bounds(), data.base(), data.overlay(), data.overlayVersion(),
            data.worldX(), data.worldY(), data.arrowRotationDeg(), data.visited(), data.customCounts());
    }

    /** Release map textures (scene dispose). */
    public void disposeTextures() {
        localView.disposeTextures();
        globalView.disposeTextures();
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
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.MAP);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "map",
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
     * view, settings-default.cfg:706-710) anchors the position.
     * The map canvas is a leaf (nothing inside can stretch it),
     * so it keeps an exact size derived from the rect; the
     * outer window size derives from the canvas plus frame
     * insets instead of taking the rect size directly. Stage
     * size arrives in design units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float canvasW = Math.max(40f, rect[2] - 2f * CLIENT_X);
        float canvasH = Math.max(40f, rect[3] - CLIENT_X - 28f);
        float winW = canvasW + 2f * CLIENT_X;
        float winH = canvasH + CLIENT_X + 28f;
        // Border-resize adoption: a user-grown size (applyResize)
        // overrides the tracked-rect size so relayout keeps the
        // grown canvas; a maximized tracked rect still wins
        // (mirrors InventoryWindow.onResize). Without a settings
        // store the tracked rect alone would snap the window back.
        boolean maximized = winSettings != null && winSettings.isMaximized();
        if (!maximized && (userW > 0f || userH > 0f)) {
            if (userW > 0f) {
                winW = clampUserSize(userW, MIN_WINDOW_W, stageWidth);
            }
            if (userH > 0f) {
                winH = clampUserSize(userH, MIN_WINDOW_H, stageHeight);
            }
        }
        window.setSize(winW, winH);
        window.setPosition(
            Math.max(0f, Math.min(rect[0], stageWidth - winW)),
            Math.max(0f, Math.min(rect[1], stageHeight - winH)));
        relayout(winW, winH);
    }

    // Client area at the given window size: 8px sides/bottom, 28px
    // caption strip on top (openmw_map_window.layout @ f4bec41);
    // the World toggle keeps its bottom-right corner.
    private void relayout(float w, float h) {
        float contentW = Math.max(40f, w - 2f * CLIENT_X);
        float contentH = Math.max(40f, h - CLIENT_X - 28f);
        content.setSize(contentW, contentH);
        localView.setSize(contentW, contentH);
        globalView.setSize(contentW, contentH);
        modeButton.setPosition(contentW - BUTTON_W - 10f, 9f);
        refreshLocal();
        refreshGlobal();
    }
}
