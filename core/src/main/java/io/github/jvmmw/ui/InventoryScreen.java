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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Inventory pane: what the player has taken, grouped by item with counts.
 * Rows carry Equip, Unequip, Use, and Read buttons where the rules allow.
 * The app pushes fresh rows in each time it opens; this screen only shows
 * them and reports button clicks. One unit acts at a time.
 */
public final class InventoryScreen extends UiScreen {
    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();

        /** Equip one unit of the item into its slot. */
        void onEquip(String itemId);

        /** Unequip one worn unit of the item. */
        void onUnequip(String itemId);

        /** Use (drink or eat) one unit of the item. */
        void onUse(String itemId);

        /** Open the read pane for one copy of the book. */
        void onRead(String itemId);
    }

    /** One grouped inventory row: label plus the actions the rules allow. */
    public static final class Row {
        public final String itemId;
        public final String label;
        /** Units of this item currently worn, for the marker text. */
        public final int wornUnits;
        public final boolean canEquip;
        public final boolean canUse;
        public final boolean canRead;

        public Row(String itemId, String label, int wornUnits, boolean canEquip, boolean canUse, boolean canRead) {
            this.itemId = itemId;
            this.label = label;
            this.wornUnits = wornUnits;
            this.canEquip = canEquip;
            this.canUse = canUse;
            this.canRead = canRead;
        }
    }

    private static final float WIDTH = 460f;
    private static final float LIST_HEIGHT = 300f;

    private final Table window;
    private final Table rows;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public InventoryScreen(Skin skin, Drawable background, Drawable divider) {
        super("inventory", new Group());
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);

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

        window.add(new Label("Inventory", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(list).width(WIDTH - 24f).height(LIST_HEIGHT).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the grouped rows with their action buttons. Rebuilt on open and after each action. */
    public void show(List<Row> items, Skin skin) {
        rows.clear();
        if (items.isEmpty()) {
            rows.add(new Label("Nothing carried yet", skin)).align(Align.left).row();
        } else {
            for (Row item : items) {
                String text = item.label + (item.wornUnits > 0 ? " (worn)" : "");
                rows.add(new Label(text, skin)).align(Align.left).expandX();
                if (item.wornUnits > 0) {
                    rows.add(actionButton("Unequip", skin, () -> {
                        if (listener != null) {
                            listener.onUnequip(item.itemId);
                        }
                    })).padLeft(6f);
                } else if (item.canEquip) {
                    rows.add(actionButton("Equip", skin, () -> {
                        if (listener != null) {
                            listener.onEquip(item.itemId);
                        }
                    })).padLeft(6f);
                }
                if (item.canUse) {
                    rows.add(actionButton("Use", skin, () -> {
                        if (listener != null) {
                            listener.onUse(item.itemId);
                        }
                    })).padLeft(6f);
                }
                if (item.canRead) {
                    rows.add(actionButton("Read", skin, () -> {
                        if (listener != null) {
                            listener.onRead(item.itemId);
                        }
                    })).padLeft(6f);
                }
                rows.row();
            }
        }
        window.pack();
    }

    private TextButton actionButton(String text, Skin skin, Runnable action) {
        TextButton button = new TextButton(text, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }

    /**
     * Group raw item ids into display labels, first-seen order kept.
     * One entry per unit goes in; "Name x3" comes out.
     */
    public static List<String> summarize(List<String> ids, Function<String, String> nameOf) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String id : ids) {
            counts.merge(id, 1, Integer::sum);
        }
        List<String> labels = new ArrayList<>(counts.size());
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            String name = nameOf.apply(entry.getKey());
            int n = entry.getValue();
            labels.add(n > 1 ? name + " x" + n : name);
        }
        return labels;
    }
}
