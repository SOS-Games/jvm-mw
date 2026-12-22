package io.github.jvmmw.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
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
import com.badlogic.gdx.utils.viewport.Viewport;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.GlobalMapImage;
import io.github.jvmmw.esm.MapMath;

/**
 * World-map actor: the terrain-color base picture with the
 * explored-cells overlay stamped over it (mwrender/globalmap.cpp
 * @ f4bec41), visited-location and aggregated custom markers,
 * and the player arrow, inside a pannable/zoomable canvas
 * (MapWindow GlobalMap, mwgui/mapwindow.cpp:1019-1354 @ f4bec41).
 * Pictures are row-major ARGB, row 0 north, fed by the
 * integrator; the overlay texture rebuilds only when its version
 * changes.
 */
public final class GlobalMapView extends Group {
    /** One visited (named, explored) location marker. */
    public record VisitedMarker(String name, int cellX, int cellY) {
    }

    /** Zoom hit a bound; the screen switches modes (onMapZoomed, mapwindow.cpp:963-999 @ f4bec41). */
    public interface ZoomLimitListener {
        void onZoomLimit(boolean zoomingIn);
    }

    private final Skin skin;
    private final Group canvas = new Group();
    private final Image baseImage;
    private final Image overlayImage;
    private final Label playerArrow;
    private final List<Actor> markerActors = new ArrayList<>();
    private Texture baseTexture;
    private Texture overlayTexture;
    private int[] baseSource;
    private int[] overlaySource;
    private int overlayBuiltVersion = Integer.MIN_VALUE;
    private GlobalMapImage.Bounds bounds;
    private List<VisitedMarker> visited = List.of();
    private Map<Long, Integer> customCounts = Map.of();
    private float zoom = 1f;
    private boolean allowZooming;
    private ZoomLimitListener zoomLimitListener;
    private Runnable zoomListener;
    private int viewOffsetX;
    private int viewOffsetY;
    private float dragLastX;
    private float dragLastY;
    private boolean dragging;
    private int arrowX;
    private int arrowY;
    private final Vector2 tmpA = new Vector2();
    private final Vector2 tmpB = new Vector2();
    private final Rectangle scissorRect = new Rectangle();

    public GlobalMapView(Skin skin) {
        this.skin = skin;
        baseImage = new Image();
        overlayImage = new Image();
        playerArrow = new Label("^", skin);
        playerArrow.setAlignment(Align.center);
        canvas.addActor(baseImage);
        canvas.addActor(overlayImage);
        canvas.addActor(playerArrow);
        addActor(canvas);
        setTouchable(Touchable.enabled);
        // Drag pan always connected; wheel zoom only with
        // allowZooming (mapwindow.cpp:840-855 @ f4bec41). No
        // double-click handler exists on the global map.
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (pointer != 0 || button != 0) {
                    return false;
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
                if (!allowZooming || bounds == null) {
                    return false;
                }
                int rel = amountY < 0 ? 1 : -1;
                float speedDiff = MapMath.zoomFactor(rel);
                boolean zoomIn = speedDiff > 1f;
                float nextZoom = zoom * speedDiff;
                if (zoomIn && nextZoom > 4f) {
                    if (zoomLimitListener != null) {
                        zoomLimitListener.onZoomLimit(true);
                    }
                    return true;
                }
                if (!zoomIn && nextZoom < minZoom()) {
                    if (zoomLimitListener != null) {
                        zoomLimitListener.onZoomLimit(false);
                    }
                    return true;
                }
                zoom = nextZoom;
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
        if (ScissorStack.pushScissors(scissorRect)) {
            super.draw(batch, parentAlpha);
            ScissorStack.popScissors();
        }
    }

    public void setZoomLimitListener(ZoomLimitListener listener) {
        this.zoomLimitListener = listener;
    }

    /** Runs after every successful zoom step (screen re-plots markers). */
    public void setZoomListener(Runnable listener) {
        this.zoomListener = listener;
    }

    public void setAllowZooming(boolean allowZooming) {
        this.allowZooming = allowZooming;
    }

    public float zoom() {
        return zoom;
    }

    /** Set zoom directly (mode-switch hand-off), clamped to [minZoom, 4]. */
    public void setZoom(float value) {
        zoom = Math.max(minZoom(), Math.min(4f, value));
        relayout();
    }

    /** Smallest zoom showing the whole map (onMapZoomed, mapwindow.cpp:957-959 @ f4bec41). */
    public float minZoom() {
        if (bounds == null) {
            return 1f;
        }
        return Math.min(getWidth() / (float) bounds.width(), getHeight() / (float) bounds.height());
    }

    public int[] viewOffset() {
        return new int[] {viewOffsetX, viewOffsetY};
    }

    public void setViewOffset(int offsetX, int offsetY) {
        viewOffsetX = offsetX;
        viewOffsetY = offsetY;
        canvas.setPosition(offsetX, offsetY);
    }

    /** Center the view on the player arrow (MapWindow::centerView, mapwindow.cpp:1308-1317 @ f4bec41). */
    public void centerView() {
        int cx = (int) (getWidth() * 0.5f);
        int cy = (int) (getHeight() * 0.5f);
        setViewOffset(cx - (arrowX + 8), cy - (arrowY + 8));
    }

    /**
     * Feed pictures and markers. {@code overlayVersion} bumps when
     * explored stamps change; the overlay texture rebuilds only
     * then. {@code customCounts} maps packed cell key to marker
     * count for aggregation (updateGlobalMap, mapwindow.cpp:1032-1037).
     */
    public void show(GlobalMapImage.Bounds newBounds, int[] baseArgb, int[] overlayArgb, int overlayVersion,
                     float worldX, float worldY, float arrowRotationDeg,
                     List<VisitedMarker> visitedMarkers, Map<Long, Integer> customCountsByCell) {
        this.bounds = newBounds;
        this.visited = visitedMarkers == null ? List.of() : List.copyOf(visitedMarkers);
        this.customCounts = customCountsByCell == null ? Map.of() : Map.copyOf(customCountsByCell);
        if (baseArgb != null && baseSource != baseArgb) {
            if (baseTexture != null) {
                baseTexture.dispose();
            }
            baseTexture = textureFromArgb(baseArgb, newBounds.width(), newBounds.height());
            baseSource = baseArgb;
            baseImage.setDrawable(new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                new com.badlogic.gdx.graphics.g2d.TextureRegion(baseTexture)));
        }
        if (overlayArgb != null && overlayVersion != overlayBuiltVersion) {
            if (overlayTexture != null) {
                overlayTexture.dispose();
            }
            overlayTexture = textureFromArgb(overlayArgb, newBounds.width(), newBounds.height());
            overlayBuiltVersion = overlayVersion;
            overlaySource = overlayArgb;
            overlayImage.setDrawable(new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                new com.badlogic.gdx.graphics.g2d.TextureRegion(overlayTexture)));
        }
        float[] point = MapMath.worldPosToGlobalMapImageSpace(worldX, worldY, zoom,
            newBounds.minX(), newBounds.minY(), newBounds.maxX(), newBounds.maxY(),
            newBounds.width(), newBounds.height());
        arrowX = (int) point[0] - 8;
        arrowY = (int) point[1] - 8;
        playerArrow.setPosition(arrowX, arrowY);
        playerArrow.setOrigin(Align.center);
        playerArrow.setRotation(arrowRotationDeg);
        relayoutImages();
        rebuildMarkers();
        canvas.setPosition(viewOffsetX, viewOffsetY);
    }

    private void relayoutImages() {
        if (bounds == null) {
            return;
        }
        int w = (int) (bounds.width() * zoom);
        int h = (int) (bounds.height() * zoom);
        baseImage.setBounds(0, 0, w, h);
        overlayImage.setBounds(0, 0, w, h);
        baseImage.setTouchable(Touchable.disabled);
        overlayImage.setTouchable(Touchable.disabled);
    }

    private void relayout() {
        relayoutImages();
        if (bounds == null) {
            return;
        }
        // Arrow and markers re-plot at the new zoom; the screen
        // re-feeds world position through show() via its listener.
        rebuildMarkers();
    }

    private void rebuildMarkers() {
        for (Actor actor : markerActors) {
            actor.remove();
        }
        markerActors.clear();
        if (bounds == null) {
            return;
        }
        // Visited locations: dot + name at the cell centre
        // (createMarkerCoords weight 0, mapwindow.cpp:1088-1098).
        for (VisitedMarker marker : visited) {
            int[] rect = MapMath.createMarkerCoords(marker.cellX(), marker.cellY(), 0, zoom,
                bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY(), bounds.width(), bounds.height());
            if (rect[3] < 6) {
                continue;
            }
            Label label = new Label(marker.name(), skin);
            label.setPosition(rect[0], rect[1]);
            label.setTouchable(Touchable.disabled);
            canvas.addActor(label);
            markerActors.add(label);
        }
        // Aggregated custom markers per cell (updateGlobalMap).
        for (Map.Entry<Long, Integer> entry : customCounts.entrySet()) {
            int gx = (int) (entry.getKey() >> 32);
            int gy = (int) (long) entry.getKey();
            int[] rect = MapMath.createMarkerCoords(gx, gy, entry.getValue(), zoom,
                bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY(), bounds.width(), bounds.height());
            if (rect[3] < 6) {
                continue;
            }
            Label dot = new Label("o", skin);
            dot.setPosition(rect[0], rect[1]);
            dot.setTouchable(Touchable.disabled);
            canvas.addActor(dot);
            markerActors.add(dot);
        }
        playerArrow.toFront();
    }

    public GlobalMapImage.Bounds bounds() {
        return bounds;
    }

    static Texture textureFromArgb(int[] argb, int width, int height) {
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        ByteBuffer px = pixmap.getPixels();
        for (int i = 0; i < width * height; i++) {
            int c = argb[i];
            px.put((byte) (c >>> 16));
            px.put((byte) (c >>> 8));
            px.put((byte) c);
            px.put((byte) (c >>> 24));
        }
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    /** Release every texture this view created. */
    public void disposeTextures() {
        if (baseTexture != null) {
            baseTexture.dispose();
            baseTexture = null;
            baseSource = null;
        }
        if (overlayTexture != null) {
            overlayTexture.dispose();
            overlayTexture = null;
            overlaySource = null;
            overlayBuiltVersion = Integer.MIN_VALUE;
        }
    }
}
