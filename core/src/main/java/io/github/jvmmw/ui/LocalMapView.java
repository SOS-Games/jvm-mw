package io.github.jvmmw.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapMath;

/**
 * Local-map actor: one picture per cell segment with its fog
 * overlay, door and custom markers, and the rotating player
 * arrow, inside a pannable/zoomable canvas (LocalMapBase,
 * mwgui/mapwindow.cpp @ f4bec41). Cell imagery and fog grids are
 * integrator-supplied; plotting geometry delegates to MapMath.
 * The canvas is scissored to the view rect because the widget
 * cell size (settings local map widget size, default 512) makes
 * the canvas larger than the window.
 */
public final class LocalMapView extends Group {
    /**
     * One plotted custom marker (mapwindow.cpp:335-376 @ f4bec41,
     * 16px widgets). Door markers use {@link DoorPlotted} instead.
     */
    public record PlottedMarker(String caption, int pixelX, int pixelY,
                                CustomMarkers.Marker customMarker) {
        public PlottedMarker(String caption, int pixelX, int pixelY) {
            this(caption, pixelX, pixelY, null);
        }
    }

    /**
     * One exterior/interior door marker (mapwindow.cpp:295-312, 664-724
     * @ f4bec41, 8px). A non-null {@code detectKind} plots the per-kind
     * detect glyph instead (mapwindow.cpp:558-583 @ f4bec41).
     */
    public record DoorPlotted(String name, int pixelX, int pixelY,
                              io.github.jvmmw.actor.DetectMarksRules.Kind detectKind) {
        public DoorPlotted(String name, int pixelX, int pixelY) {
            this(name, pixelX, pixelY, null);
        }
    }

    /**
     * The Mark-spell plotted position (mapwindow.cpp:743-751 @ f4bec41,
     * 8px, no mouse focus), in canvas pixels at the current widget size.
     */
    public record MarkedPlotted(int pixelX, int pixelY) {
    }

    /**
     * One cell segment picture plus its fog grid (null fog = no
     * fog state yet, drawn opaque black like upstream's missing
     * fog texture). {@code argb} is square, row 0 at the north
     * edge; {@code fogAlpha} is 32x32 row-major, row 0 north.
     */
    public record CellImage(int cellX, int cellY, int[] argb, int resolution, byte[] fogAlpha) {
    }

    /**
     * Double-click routing: a plotted custom marker being edited
     * (mapwindow.cpp:1408-1415 @ f4bec41) or an empty-map
     * double-click for a new note (:853 EventBoxLocal, :909-940).
     */
    public interface MarkerListener {
        /** Double-click landed on/near a plotted marker. */
        void onMarkerDoubleClicked(PlottedMarker marker);

        /** Double-click on empty map, in view-actor coords. */
        void onMapDoubleClicked(float localX, float localY);
    }

    /** Zoom hit a bound; the screen switches modes (onMapZoomed, mapwindow.cpp:963-999 @ f4bec41). */
    public interface ZoomLimitListener {
        /** @param zoomingIn wheel direction toward zoom-in */
        void onZoomLimit(boolean zoomingIn);
    }

    // Half the 16px custom-marker widget (mapwindow.cpp:348 @ f4bec41).
    private static final float MARKER_HIT_RADIUS = 8f;

    private final Skin skin;
    private final Group canvas = new Group();
    private final Label playerArrow;
    private final List<Label> markerLabels = new ArrayList<>();
    private final List<Image> doorImages = new ArrayList<>();
    private final List<Image> markedImages = new ArrayList<>();
    private final Map<Long, Image> cellImages = new HashMap<>();
    private final Map<Long, Texture> cellTextures = new HashMap<>();
    private final Map<Long, int[]> cellTextureSource = new HashMap<>();
    private final Map<Long, Image> fogImages = new HashMap<>();
    private final Map<Long, Texture> fogTextures = new HashMap<>();
    private Texture doorTexture;
    private Texture markedTexture;
    private boolean markedTried;
    private final java.util.EnumMap<io.github.jvmmw.actor.DetectMarksRules.Kind, Texture> detectTextures =
        new java.util.EnumMap<>(io.github.jvmmw.actor.DetectMarksRules.Kind.class);
    private List<PlottedMarker> plotted = List.of();
    private List<DoorPlotted> doors = List.of();
    private List<MarkedPlotted> marked = List.of();
    private MarkerListener markerListener;
    private ZoomLimitListener zoomLimitListener;
    private int tapCount;
    private long lastTapNanos;
    private int[] grid = {0, 0, 0, 0};
    private int baseWidgetSize = 512;
    private float zoom = 1f;
    private boolean allowZooming;
    private boolean fogOfWarEnabled = true;
    private int viewOffsetX;
    private int viewOffsetY;
    private float dragLastX;
    private float dragLastY;
    private boolean dragging;
    private int[] playerPixel = {0, 0};
    private final Vector2 tmpA = new Vector2();
    private final Vector2 tmpB = new Vector2();
    private final Rectangle scissorRect = new Rectangle();
    private Runnable zoomListener;
    private int globalMapCellSize = 18;

    public LocalMapView(Skin skin) {
        this.skin = skin;
        playerArrow = new Label("^", skin);
        playerArrow.setAlignment(Align.center);
        canvas.addActor(playerArrow);
        addActor(canvas);
        // Drag pan (onMouseDrag, mapwindow.cpp:1235-1251 @ f4bec41)
        // always connected; wheel zoom only with allowZooming
        // (ctor :844-855). Double-tap counting mirrors libGDX
        // ClickListener's 0.4s interval (InputEvent carries no tap
        // count in 1.14.0): the nearest plotted custom marker
        // within the hit radius wins, else empty-map double-click.
        setTouchable(Touchable.enabled);
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer != 0 || button != 0) {
                    return false;
                }
                long now = TimeUtils.nanoTime();
                if (now - lastTapNanos > 400_000_000L) {
                    tapCount = 0;
                }
                lastTapNanos = now;
                tapCount++;
                if (tapCount >= 2 && markerListener != null) {
                    int hit = nearestMarkerIndex(plotted, x, y, MARKER_HIT_RADIUS);
                    tapCount = 0;
                    if (hit >= 0) {
                        markerListener.onMarkerDoubleClicked(plotted.get(hit));
                    } else {
                        markerListener.onMapDoubleClicked(x, y);
                    }
                    return true;
                }
                dragging = true;
                dragLastX = x;
                dragLastY = y;
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer) {
                if (!dragging || pointer != 0) {
                    return;
                }
                int[] next = MapMath.draggedViewOffset(viewOffsetX, viewOffsetY,
                    (int) dragLastX, (int) dragLastY, (int) x, (int) y);
                dragLastX = x;
                dragLastY = y;
                setViewOffset(next[0], next[1]);
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer == 0) {
                    dragging = false;
                }
            }

            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                if (!allowZooming) {
                    return false;
                }
                // onMapZoomed (mapwindow.cpp:942-1005 @ f4bec41):
                // rel sign to factor, clamp at [minFit, 4], and at the
                // bound hand over to the mode switch.
                int rel = amountY < 0 ? 1 : -1;
                float speedDiff = MapMath.zoomFactor(rel);
                boolean zoomIn = speedDiff > 1f;
                float minZoom = Math.max(minZoom(), 0.01f);
                float nextZoom = zoom * speedDiff;
                if (zoomIn && nextZoom > 4f) {
                    if (zoomLimitListener != null) {
                        zoomLimitListener.onZoomLimit(true);
                    }
                    return true;
                }
                if (!zoomIn && nextZoom < minZoom) {
                    if (zoomLimitListener != null) {
                        zoomLimitListener.onZoomLimit(false);
                    }
                    return true;
                }
                zoom = nextZoom;
                // zoomOnCursor (mapwindow.cpp:1007-1017 @ f4bec41):
                // keep the cursor point fixed across the relayout.
                // x/y arrive in actor coords, matching the view offset.
                int[] next = MapMath.zoomedViewOffset(viewOffsetX, viewOffsetY,
                    (int) x, (int) y, speedDiff);
                relayout();
                setViewOffset(next[0], next[1]);
                if (zoomListener != null) {
                    zoomListener.run();
                }
                return true;
            }
        });
    }

    @Override
    public Actor hit(float x, float y, boolean touchable) {
        if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight()) {
            return null;
        }
        return super.hit(x, y, touchable);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        if (getStage() == null) {
            super.draw(batch, parentAlpha);
            return;
        }
        Viewport viewport = getStage().getViewport();
        Vector2 bl = viewport.toScreenCoordinates(localToStageCoordinates(tmpA.set(0, 0)),
            getStage().getCamera().combined);
        Vector2 tr = viewport.toScreenCoordinates(localToStageCoordinates(tmpB.set(getWidth(), getHeight())),
            getStage().getCamera().combined);
        float sx = Math.min(bl.x, tr.x);
        float syTop = Math.min(bl.y, tr.y);
        float sw = Math.abs(tr.x - bl.x);
        float sh = Math.abs(tr.y - bl.y);
        scissorRect.set(sx, Gdx.graphics.getBackBufferHeight() - syTop - sh, sw, sh);
        if (com.badlogic.gdx.scenes.scene2d.utils.ScissorStack.pushScissors(scissorRect)) {
            super.draw(batch, parentAlpha);
            com.badlogic.gdx.scenes.scene2d.utils.ScissorStack.popScissors();
        }
    }

    public void setMarkerListener(MarkerListener listener) {
        this.markerListener = listener;
    }

    public void setZoomLimitListener(ZoomLimitListener listener) {
        this.zoomLimitListener = listener;
    }

    /** Runs after every successful zoom step (screen re-plots markers at the new size). */
    public void setZoomListener(Runnable listener) {
        this.zoomListener = listener;
    }

    /** Global map cell size for the min-zoom floor (onMapZoomed, mapwindow.cpp:950 @ f4bec41). */
    public void setGlobalMapCellSize(int cellSize) {
        this.globalMapCellSize = Math.max(1, cellSize);
    }

    /** Base cell widget size in px (settings local map widget size, default 512). */
    public void setBaseWidgetSize(int widgetSize) {
        this.baseWidgetSize = Math.max(1, widgetSize);
        relayout();
    }

    public void setAllowZooming(boolean allowZooming) {
        this.allowZooming = allowZooming;
    }

    public void setFogOfWarEnabled(boolean enabled) {
        this.fogOfWarEnabled = enabled;
    }

    public float zoom() {
        return zoom;
    }

    /** Current plotted cell size: base widget size times zoom (getWidgetSize, mapwindow.cpp:510-513). */
    public int widgetPixels() {
        return Math.max(1, Math.round(baseWidgetSize * zoom));
    }

    public int[] viewOffset() {
        return new int[] {viewOffsetX, viewOffsetY};
    }

    public void setViewOffset(int offsetX, int offsetY) {
        viewOffsetX = offsetX;
        viewOffsetY = offsetY;
        canvas.setPosition(offsetX, offsetY);
    }

    /** Center the view on the player (centerView, mapwindow.cpp:314-320 @ f4bec41). */
    public void centerView() {
        int cx = (int) (getWidth() * 0.5f);
        int cy = (int) (getHeight() * 0.5f);
        setViewOffset(cx - (playerPixel[0] + 16), cy - (playerPixel[1] + 16));
    }

    /** Smallest zoom that still shows the whole grid (onMapZoomed min, mapwindow.cpp:949-952 @ f4bec41). */
    public float minZoom() {
        int cellsW = MapMath.rectWidth(grid) + 1;
        int cellsH = MapMath.rectHeight(grid) + 1;
        return Math.max((globalMapCellSize * 4f) / baseWidgetSize,
            Math.max(getWidth() / (baseWidgetSize * (float) cellsW),
                getHeight() / (baseWidgetSize * (float) cellsH)));
    }

    /** Current grid [left, top, right, bottom]; see MapMath.createRect. */
    public int[] grid() {
        return grid.clone();
    }

    /** Markers plotted by the last {@link #show} call, as a copy. */
    public List<PlottedMarker> plottedMarkers() {
        return List.copyOf(plotted);
    }

    /** Marked positions plotted by the last {@link #show} call, as a copy. */
    public List<MarkedPlotted> markedPlotted() {
        return List.copyOf(marked);
    }

    /** Nearest plotted marker within {@code radius}px of (x,y), or -1. Pure helper for tests. */
    public static int nearestMarkerIndex(List<PlottedMarker> markers, float x, float y, float radius) {
        if (markers == null) {
            return -1;
        }
        int best = -1;
        float bestDistSq = 0f;
        float radiusSq = radius * radius;
        for (int i = 0; i < markers.size(); i++) {
            PlottedMarker marker = markers.get(i);
            float dx = x - marker.pixelX();
            float dy = y - marker.pixelY();
            float distSq = dx * dx + dy * dy;
            if (distSq <= radiusSq && (best < 0 || distSq < bestDistSq)) {
                best = i;
                bestDistSq = distSq;
            }
        }
        return best;
    }

    /**
     * Redraw the canvas for a cell grid: pictures from
     * {@code cells} (missing cells stay black), fog overlays when
     * enabled, custom/door markers, and the player arrow at
     * (playerCellX, playerCellY) normalized (nx, ny) rotated by
     * {@code arrowRotationDeg} (scene2d degrees, 0 = north).
     * Marker pixel coords are in canvas space at the current
     * widgetPixels() size; the screen re-plots them on zoom.
     */
    public void show(int[] newGrid, List<CellImage> cells, List<PlottedMarker> markers,
                     List<DoorPlotted> doorMarkers,
                     int playerCellX, int playerCellY, float playerNx, float playerNy,
                     float arrowRotationDeg) {
        show(newGrid, cells, markers, doorMarkers, List.of(),
            playerCellX, playerCellY, playerNx, playerNy, arrowRotationDeg);
    }

    /** {@link #show} plus the Mark-spell plotted positions (mapwindow.cpp:737-752 @ f4bec41). */
    public void show(int[] newGrid, List<CellImage> cells, List<PlottedMarker> markers,
                     List<DoorPlotted> doorMarkers, List<MarkedPlotted> markedPositions,
                     int playerCellX, int playerCellY, float playerNx, float playerNy,
                     float arrowRotationDeg) {
        this.grid = newGrid == null ? this.grid : newGrid.clone();
        this.plotted = markers == null ? List.of() : List.copyOf(markers);
        this.doors = doorMarkers == null ? List.of() : List.copyOf(doorMarkers);
        this.marked = markedPositions == null ? List.of() : List.copyOf(markedPositions);
        this.lastPlayerCellX = playerCellX;
        this.lastPlayerCellY = playerCellY;
        this.lastPlayerNx = playerNx;
        this.lastPlayerNy = playerNy;
        rebuildCells(cells);
        playerPixel = MapMath.getPosition(playerCellX, playerCellY, playerNx, playerNy,
            grid[0], grid[3], widgetPixels());
        playerArrow.setPosition(playerPixel[0] - 8, playerPixel[1] - 8);
        playerArrow.setOrigin(Align.center);
        playerArrow.setRotation(arrowRotationDeg);
        rebuildMarkers();
        canvas.setPosition(viewOffsetX, viewOffsetY);
    }

    /** Rebuild cell widgets after a zoom change (updateLocalMap, mapwindow.cpp:757-785 @ f4bec41). */
    private void relayout() {
        // Cell textures do not change with zoom (the widget scales
        // them); only sizes/positions and marker plots move. The
        // screen re-feeds plotted markers at the new widgetPixels.
        int cellPixels = widgetPixels();
        for (Map.Entry<Long, Image> entry : cellImages.entrySet()) {
            int gx = (int) (entry.getKey() >> 32);
            int gy = (int) (long) entry.getKey();
            int[] pos = MapMath.getPosition(gx, gy, 0f, 0f, grid[0], grid[3], cellPixels);
            entry.getValue().setBounds(pos[0], pos[1], cellPixels, cellPixels);
            Image fog = fogImages.get(entry.getKey());
            if (fog != null) {
                fog.setBounds(pos[0], pos[1], cellPixels, cellPixels);
            }
        }
        playerPixel = MapMath.getPosition(lastPlayerCellX, lastPlayerCellY, lastPlayerNx, lastPlayerNy,
            grid[0], grid[3], cellPixels);
        playerArrow.setPosition(playerPixel[0] - 8, playerPixel[1] - 8);
        rebuildMarkers();
    }

    private int lastPlayerCellX;
    private int lastPlayerCellY;
    private float lastPlayerNx;
    private float lastPlayerNy;

    private void rebuildCells(List<CellImage> cells) {
        // Drop pictures for cells no longer fed.
        java.util.Set<Long> wanted = new java.util.HashSet<>();
        if (cells != null) {
            for (CellImage cell : cells) {
                wanted.add(pack(cell.cellX(), cell.cellY()));
            }
        }
        List<Long> stale = new ArrayList<>();
        for (Long key : cellImages.keySet()) {
            if (!wanted.contains(key)) {
                stale.add(key);
            }
        }
        for (Long key : stale) {
            removeCell(key);
        }
        if (cells == null) {
            return;
        }
        int cellPixels = widgetPixels();
        for (CellImage cell : cells) {
            long key = pack(cell.cellX(), cell.cellY());
            Image image = cellImages.get(key);
            if (image == null || cellTextureSource.get(key) != cell.argb()) {
                Texture old = cellTextures.get(key);
                if (old != null) {
                    old.dispose();
                }
                Texture texture = textureFromArgb(cell.argb(), cell.resolution());
                cellTextures.put(key, texture);
                cellTextureSource.put(key, cell.argb());
                if (image == null) {
                    image = new Image(texture);
                    canvas.addActorAt(0, image);
                    cellImages.put(key, image);
                } else {
                    image.setDrawable(new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                        new com.badlogic.gdx.graphics.g2d.TextureRegion(texture)));
                }
            }
            int[] pos = MapMath.getPosition(cell.cellX(), cell.cellY(), 0f, 0f, grid[0], grid[3], cellPixels);
            image.setBounds(pos[0], pos[1], cellPixels, cellPixels);
            image.setTouchable(Touchable.disabled);
            rebuildFog(key, cell, pos, cellPixels);
        }
    }

    private void rebuildFog(long key, CellImage cell, int[] pos, int cellPixels) {
        Image fog = fogImages.get(key);
        Texture old = fogTextures.remove(key);
        if (old != null) {
            old.dispose();
        }
        if (fog != null) {
            fog.remove();
            fogImages.remove(key);
        }
        if (!fogOfWarEnabled || cell.fogAlpha() == null) {
            return;
        }
        Texture texture = textureFromFog(cell.fogAlpha());
        fogTextures.put(key, texture);
        fog = new Image(texture);
        fog.setBounds(pos[0], pos[1], cellPixels, cellPixels);
        fog.setTouchable(Touchable.disabled);
        canvas.addActor(fog);
        fogImages.put(key, fog);
    }

    private void removeCell(long key) {
        Image image = cellImages.remove(key);
        if (image != null) {
            image.remove();
        }
        Texture texture = cellTextures.remove(key);
        if (texture != null) {
            texture.dispose();
        }
        cellTextureSource.remove(key);
        Image fog = fogImages.remove(key);
        if (fog != null) {
            fog.remove();
        }
        Texture fogTexture = fogTextures.remove(key);
        if (fogTexture != null) {
            fogTexture.dispose();
        }
    }

    private void rebuildMarkers() {
        for (Label label : markerLabels) {
            label.remove();
        }
        markerLabels.clear();
        for (Image door : doorImages) {
            door.remove();
        }
        doorImages.clear();
        for (Image markedImage : markedImages) {
            markedImage.remove();
        }
        markedImages.clear();
        if (doorTexture == null) {
            doorTexture = makeDoorTexture();
        }
        for (DoorPlotted door : doors) {
            Image image = new Image(door.detectKind() == null ? doorTexture : detectTexture(door.detectKind()));
            image.setBounds(door.pixelX() - 4, door.pixelY() - 4, 8, 8);
            image.setTouchable(Touchable.disabled);
            canvas.addActor(image);
            doorImages.add(image);
        }
        // Marked position: 8px, non-interactive (mapwindow.cpp:745-749 @ f4bec41).
        for (MarkedPlotted markedPosition : marked) {
            Image image = new Image(markedTexture());
            image.setBounds(markedPosition.pixelX() - 4, markedPosition.pixelY() - 4, 8, 8);
            image.setTouchable(Touchable.disabled);
            canvas.addActor(image);
            markedImages.add(image);
        }
        for (PlottedMarker marker : plotted) {
            Label label = new Label(marker.caption(), skin);
            label.setPosition(marker.pixelX(), marker.pixelY());
            label.setTouchable(Touchable.disabled);
            markerLabels.add(label);
            canvas.addActor(label);
        }
        // Keep the arrow on top.
        playerArrow.toFront();
    }

    private static Texture makeDoorTexture() {
        Pixmap pixmap = new Pixmap(8, 8, Pixmap.Format.RGBA8888);
        ByteBuffer px = pixmap.getPixels();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int d = Math.abs(x - 3) + Math.abs(y - 3);
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) (d <= 3 ? 255 : 0));
            }
        }
        px.rewind();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    private Texture detectTexture(io.github.jvmmw.actor.DetectMarksRules.Kind kind) {
        Texture texture = detectTextures.get(kind);
        if (texture == null) {
            texture = makeDetectTexture(kind);
            detectTextures.put(kind, texture);
        }
        return texture;
    }

    /**
     * Procedural 8x8 silhouette per detect kind (mapwindow.cpp:561-570
     * @ f4bec41). The upstream glyphs are DDS textures
     * (DetectMarksRules.iconTexture); this view has no DDS loader, so
     * distinct white silhouettes stand in: filled triangle (creature),
     * key bow+shaft+tooth (key), hollow diamond (enchantment).
     */
    private static Texture makeDetectTexture(io.github.jvmmw.actor.DetectMarksRules.Kind kind) {
        Pixmap pixmap = new Pixmap(8, 8, Pixmap.Format.RGBA8888);
        ByteBuffer px = pixmap.getPixels();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                boolean on = switch (kind) {
                    case CREATURE -> Math.abs(x - 3.5) <= y * 0.55 && y >= 1;
                    case KEY -> (x >= 1 && x <= 2 && y >= 1 && y <= 2 && !(x == 1 && y == 1))
                        || (x >= 3 && x <= 4 && y >= 2)
                        || (x >= 5 && x <= 6 && y >= 6);
                    case ENCHANTMENT -> Math.abs(x - 3) + Math.abs(y - 3) == 3 || (x == 3 && y == 3);
                };
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) (on ? 255 : 0));
            }
        }
        px.rewind();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    /**
     * Marked-position glyph (mapwindow.cpp:748 @ f4bec41): the upstream
     * {@code textures\menu_map_smark.dds} through the shared menu DDS
     * path ({@link MenuTextures#region}), loaded once; when the data is
     * unavailable a procedural 8x8 X stands in, the same fallback
     * precedent as the detect glyphs above.
     */
    private Texture markedTexture() {
        if (!markedTried) {
            markedTried = true;
            try {
                markedTexture = MenuTextures.region("textures/menu_map_smark.dds").getTexture();
            } catch (Exception ignored) {
                markedTexture = null;
            }
        }
        if (markedTexture == null) {
            markedTexture = makeMarkedTexture();
        }
        return markedTexture;
    }

    /** Procedural 8x8 fallback for the smark glyph; see {@link #markedTexture()}. */
    static Texture makeMarkedTexture() {
        Pixmap pixmap = new Pixmap(8, 8, Pixmap.Format.RGBA8888);
        ByteBuffer px = pixmap.getPixels();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                boolean on = x >= 1 && x <= 6 && y >= 1 && y <= 6 && (x == y || x + y == 7);
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) 255);
                px.put((byte) (on ? 255 : 0));
            }
        }
        px.rewind();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    /** ARGB square (row 0 north) to a texture. Pixmap is RGBA8888: bytes R,G,B,A. */
    static Texture textureFromArgb(int[] argb, int resolution) {
        Pixmap pixmap = new Pixmap(resolution, resolution, Pixmap.Format.RGBA8888);
        packArgb(pixmap.getPixels(), argb, resolution * resolution);
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    /**
     * Packs ARGB pixels as R,G,B,A bytes and rewinds the buffer: the
     * Texture upload reads from the current position, and the puts
     * above leave it at the end (the driver then reads past the
     * buffer and crashes). Same rule as MenuTextures.
     */
    static void packArgb(ByteBuffer px, int[] argb, int pixels) {
        for (int i = 0; i < pixels; i++) {
            int c = argb[i];
            px.put((byte) (c >>> 16));
            px.put((byte) (c >>> 8));
            px.put((byte) c);
            px.put((byte) (c >>> 24));
        }
        px.rewind();
    }

    /** 32x32 fog alpha to a black-with-alpha texture. */
    static Texture textureFromFog(byte[] alpha) {
        int res = 32;
        Pixmap pixmap = new Pixmap(res, res, Pixmap.Format.RGBA8888);
        ByteBuffer px = pixmap.getPixels();
        for (int i = 0; i < res * res; i++) {
            px.put((byte) 0);
            px.put((byte) 0);
            px.put((byte) 0);
            px.put(i < alpha.length ? alpha[i] : (byte) 0xFF);
        }
        px.rewind();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    private static long pack(int gx, int gy) {
        return ((long) gx << 32) | (gy & 0xFFFFFFFFL);
    }

    /** Release every texture this view created. Call when the screen goes away for good. */
    public void disposeTextures() {
        for (Texture texture : cellTextures.values()) {
            texture.dispose();
        }
        cellTextures.clear();
        cellTextureSource.clear();
        for (Texture texture : fogTextures.values()) {
            texture.dispose();
        }
        fogTextures.clear();
        if (doorTexture != null) {
            doorTexture.dispose();
            doorTexture = null;
        }
        if (markedTexture != null) {
            markedTexture.dispose();
            markedTexture = null;
            markedTried = false;
        }
    }

    /** Align the canvas to the actor origin (preview/HUD placement). */
    public void placeAt(float x, float y) {
        setPosition(x, y);
        setViewOffset(0, 0);
    }

    /** Player-arrow rotation for a world direction (dx = east, dy = north). */
    public static float arrowRotationDeg(float dx, float dy) {
        return (float) -Math.toDegrees(Math.atan2(dx, dy));
    }
}
