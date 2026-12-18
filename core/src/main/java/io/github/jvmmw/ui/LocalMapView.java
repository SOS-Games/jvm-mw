package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

import java.util.List;

import io.github.jvmmw.esm.MapMath;

/**
 * Shared local-map actor: cell-canvas grid with marker labels
 * and a player arrow. Cell imagery and fog state are
 * integrator-supplied; geometry delegates to {@code MapMath}.
 * Also mounts as the HUD minimap once wired.
 */
// OpenMW mwgui/mapwindow.cpp @ f4bec41 (LocalMapBase rendering half)
public final class LocalMapView extends Group {
    /** One plotted marker command (integrator translates doors/detection/custom). */
    public record PlottedMarker(String caption, int pixelX, int pixelY) {
    }

    private final Skin skin;
    private final Table canvas;
    private final Label playerArrow;
    private final java.util.List<Label> markerLabels = new java.util.ArrayList<>();
    private int[] grid = {0, 0, 0, 0};
    private int cellPixels = 24;

    public LocalMapView(Skin skin) {
        this.skin = skin;
        canvas = new Table(skin);
        playerArrow = new Label("^", skin);
        addActor(canvas);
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
