package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.TimeUtils;

import java.util.List;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapMath;

/**
 * Shared local-map actor: cell-canvas grid with marker labels
 * and a player arrow. Cell imagery and fog state are
 * integrator-supplied; geometry delegates to {@code MapMath}.
 * Also mounts as the HUD minimap once wired.
 */
// OpenMW mwgui/mapwindow.cpp @ f4bec41 (LocalMapBase rendering half)
public final class LocalMapView extends Group {
    /**
     * One plotted marker command (integrator translates
     * doors/detection/custom). {@code customMarker} is the backing
     * custom marker for custom markers (null for door/detection
     * markers, which have no double-click edit in OpenMW:
     * mwgui/mapwindow.cpp:1417-1423 @ f4bec41); the 3-arg ctor
     * keeps existing call sites compiling.
     */
    // OpenMW mwgui/mapwindow.cpp:335-376 @ f4bec41 (custom marker
    // widgets, 16px at :347-348) and :295-312 (door markers, 8px).
    public record PlottedMarker(String caption, int pixelX, int pixelY,
                                CustomMarkers.Marker customMarker) {
        public PlottedMarker(String caption, int pixelX, int pixelY) {
            this(caption, pixelX, pixelY, null);
        }
    }

    /**
     * Double-click routing: a plotted custom marker being edited
     * (OpenMW mwgui/mapwindow.cpp:1408-1415 @ f4bec41) or an empty-map
     * double-click for a new note (:853 EventBoxLocal, :909-940).
     */
    public interface MarkerListener {
        /** Double-click landed on/near a plotted marker. */
        void onMarkerDoubleClicked(PlottedMarker marker);

        /** Double-click on empty map, in plotted-pixel coords. */
        void onMapDoubleClicked(float localX, float localY);
    }

    // Half the 16px custom-marker widget (mapwindow.cpp:348 @ f4bec41).
    private static final float MARKER_HIT_RADIUS = 8f;

    private final Skin skin;
    private final Table canvas;
    private final Label playerArrow;
    private final java.util.List<Label> markerLabels = new java.util.ArrayList<>();
    private List<PlottedMarker> plotted = List.of();
    private MarkerListener markerListener;
    private int tapCount;
    private long lastTapNanos;
    private int[] grid = {0, 0, 0, 0};
    private int cellPixels = 24;

    public LocalMapView(Skin skin) {
        this.skin = skin;
        canvas = new Table(skin);
        playerArrow = new Label("^", skin);
        addActor(canvas);
        // OpenMW mwgui/mapwindow.cpp:850-855 @ f4bec41: the local
        // EventBox double-click (new note) plus per-custom-marker
        // double-clicks (:1412) both arrive here; the nearest plotted
        // marker within the hit radius wins. Tap counting mirrors
        // libGDX ClickListener's 0.4s consecutive-tap interval
        // (InputEvent carries no tap count in 1.14.0) without
        // consuming single taps. Drag pan and wheel zoom (:842-855)
        // are not ported: this actor has no scroll/zoom surface yet.
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer != 0) {
                    return false;
                }
                long now = TimeUtils.nanoTime();
                if (now - lastTapNanos > 400_000_000L) {
                    tapCount = 0;
                }
                lastTapNanos = now;
                tapCount++;
                if (tapCount < 2) {
                    return false;
                }
                int hit = nearestMarkerIndex(plotted, x, y, MARKER_HIT_RADIUS);
                if (markerListener == null) {
                    return hit >= 0;
                }
                if (hit >= 0) {
                    markerListener.onMarkerDoubleClicked(plotted.get(hit));
                } else {
                    markerListener.onMapDoubleClicked(x, y);
                }
                return true;
            }
        });
    }

    public void setMarkerListener(MarkerListener listener) {
        this.markerListener = listener;
    }

    /** Markers plotted by the last {@link #show} call, as a copy. */
    public List<PlottedMarker> plottedMarkers() {
        return List.copyOf(plotted);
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

    /** Redraw the canvas for a cell grid; {@code tilesDrawn} caps fog-hidden cells. */
    // OpenMW mwgui/mapwindow.cpp @ f4bec41 (LocalMapBase::update)
    public void show(int[] grid, int cellPixels, List<PlottedMarker> markers,
                     int playerCellX, int playerCellY, float playerNx, float playerNy, int tilesDrawn) {
        this.grid = grid;
        this.cellPixels = Math.max(4, cellPixels);
        for (Label label : markerLabels) {
            label.remove();
        }
        markerLabels.clear();
        canvas.clear();
        int[] size = MapMath.canvasSize(grid, this.cellPixels);
        canvas.setSize(size[0], size[1]);
        int width = Math.max(1, MapMath.rectWidth(grid) + 1);
        int height = Math.max(1, MapMath.rectHeight(grid) + 1);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean fogged = tilesDrawn >= 0 && (y * width + x) >= tilesDrawn;
                canvas.add(new Label(fogged ? "?" : " ", skin))
                    .width(this.cellPixels).height(this.cellPixels);
            }
            canvas.row();
        }
        for (PlottedMarker marker : markers) {
            Label label = new Label(marker.caption(), skin);
            label.setPosition(marker.pixelX(), marker.pixelY());
            markerLabels.add(label);
            addActor(label);
        }
        int[] player = MapMath.getPosition(playerCellX, playerCellY, playerNx, playerNy,
            grid[0], grid[3], this.cellPixels);
        playerArrow.setPosition(player[0], player[1]);
        addActor(playerArrow);
        canvas.pack();
        plotted = List.copyOf(markers);
    }

    /** Current grid [centerX, centerY, radius-ish rect]; see MapMath.createRect. */
    public int[] grid() {
        return grid.clone();
    }

    public int cellPixels() {
        return cellPixels;
    }

    /** Player-arrow caption for a heading; pure helper for tests. */
    public static String arrowCaption(float headingDegrees) {
        int sector = Math.floorMod(Math.round(headingDegrees / 45f), 8);
        return new String[]{"^", ">", "v", "<", "^", ">", "v", "<"}[sector];
    }

    /** Align the canvas to the actor origin (preview/HUD placement). */
    public void placeAt(float x, float y) {
        canvas.setPosition(x, y);
        setPosition(x, y);
    }
}
