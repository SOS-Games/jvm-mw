package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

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

import java.util.List;

/**
 * Destination price list over {@code TravelRules} (prices are
 * computed by the integrator and passed in as rows). A row the
 * player cannot afford is disabled. Gold removal, the merchant
 * gold-pool credit, travel hours, and the teleport itself stay
 * with the integrator.
 */
// OpenMW mwgui/travelwindow.cpp @ f4bec41 (TravelWindow)
public final class TravelScreen extends UiScreen {
    /** One destination row: name, offer price, travel hours. */
    public record Destination(String id, String name, int price, int hours) {
    }

    public interface Listener {
        /** Travel to this destination was confirmed. */
        void onTravel(Destination destination);

        /** Close pressed. */
        void onCloseRequest();
    }

    private static final float LIST_HEIGHT = 260f;

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final Label goldLabel;
    private Listener listener;

    // OpenMW mwgui/travelwindow.cpp @ f4bec41 (TravelWindow ctor)
    public TravelScreen(Skin skin, Drawable background, Drawable divider) {
        super("travel", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        goldLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        window.add(new Label("Travel", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(360f).height(LIST_HEIGHT).padBottom(6f).row();
        window.add(goldLabel).align(Align.center).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show destinations; unaffordable rows disable via TravelRules.canAfford. */
    // OpenMW mwgui/travelwindow.cpp @ f4bec41 (addDestination)
    public void show(List<Destination> destinations, int playerGold) {
        rows.clear();
        goldLabel.setText("Gold: " + playerGold);
        for (Destination destination : destinations) {
            TextButton button = new TextButton(destinationLine(destination), skin);
            button.setDisabled(!canAfford(playerGold, destination.price()));
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onTravel(destination);
                    }
                }
            });
            rows.add(button).align(Align.left).fillX().row();
        }
        if (destinations.isEmpty()) {
            rows.add(new Label("No destinations", skin)).align(Align.left).row();
        }
        window.pack();
        root().setVisible(true);
    }

    /** Row caption; pure helper for headless tests. */
    public static String destinationLine(Destination destination) {
        return destination.name() + " - " + destination.price() + " gold ("
            + destination.hours() + "h)";
    }

    /** Delegates to TravelRules.canAfford so the rule stays canonical. */
    public static boolean canAfford(int playerGold, int price) {
        return io.github.jvmmw.esm.TravelRules.canAfford(playerGold, price);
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
