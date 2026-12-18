package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.CustomMarkers;
import io.github.jvmmw.esm.MapMath;

/**
 * World/local map screen over {@code MapMath} and
 * {@code CustomMarkers}: mode toggle, zoom buttons, player
 * arrow, custom-marker list, and a note-edit request handed to
 * the listener (double-click in OpenMW). Map imagery and fog
 * state are integrator inputs shown through {@link LocalMapView}.
 */
// OpenMW mwgui/mapwindow.cpp @ f4bec41 (MapWindow)
public final class MapScreen extends UiScreen {
    public interface Listener {
        /** A custom marker was double-clicked (or its Edit button pressed). */
        void onEditMarker(CustomMarkers.Marker marker);

        /** Close pressed. */
        void onCloseRequest();
    }

    private final Skin skin;
    private final Table window;
    private final LocalMapView localView;
    private final Label modeLabel;
    private final Table markerRows;
    private Listener listener;
    private boolean worldMode;
    private float zoom = 1f;
    private List<CustomMarkers.Marker> markers = List.of();

    // OpenMW mwgui/mapwindow.cpp @ f4bec41 (MapWindow ctor)
    public MapScreen(Skin skin, Drawable background, Drawable divider) {
        super("map", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        localView = new LocalMapView(skin);
        modeLabel = new Label("Local", skin);
        markerRows = new Table(skin);

        ScrollPane list = new ScrollPane(markerRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton modeButton = new TextButton("World / Local", skin);
        modeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                worldMode = !worldMode;
                modeLabel.setText(worldMode ? "World" : "Local");
            }
        });
        TextButton zoomIn = new TextButton("+", skin);
        zoomIn.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                zoom *= MapMath.zoomFactor(1);
                modeLabel.setText(modeCaption(worldMode, zoom));
            }
        });
        TextButton zoomOut = new TextButton("-", skin);
        zoomOut.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                zoom *= MapMath.zoomFactor(-1);
                modeLabel.setText(modeCaption(worldMode, zoom));
            }
        });
        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        Table controls = new Table();
        controls.add(modeButton).padRight(8f);
        controls.add(zoomOut).padRight(4f);
        controls.add(zoomIn).padRight(8f);
        controls.add(close);

        window.add(new Label("Map", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(localView).width(360f).height(300f).padBottom(6f).row();
        window.add(modeLabel).align(Align.center).padBottom(6f).row();
        window.add(list).width(360f).height(120f).padBottom(8f).row();
        window.add(controls).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The embedded local-map actor (also the HUD minimap shape). */
    public LocalMapView localView() {
        return localView;
    }

    /** Show the map with the cell's custom markers. */
    public void show(List<CustomMarkers.Marker> cellMarkers, boolean worldMode) {
        this.markers = cellMarkers == null ? List.of() : new ArrayList<>(cellMarkers);
        this.worldMode = worldMode;
        this.zoom = 1f;
        modeLabel.setText(modeCaption(worldMode, zoom));
        rebuildMarkers();
        window.pack();
        root().setVisible(true);
    }

    private void rebuildMarkers() {
        markerRows.clear();
        for (CustomMarkers.Marker marker : markers) {
            TextButton button = new TextButton(marker.note() == null ? "" : marker.note(), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onEditMarker(marker);
                    }
                }
            });
            markerRows.add(button).align(Align.left).fillX().row();
        }
        if (markers.isEmpty()) {
            markerRows.add(new Label("No notes", skin)).align(Align.left).row();
        }
    }

    /** Mode/zoom caption; pure helper for headless tests. */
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

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
