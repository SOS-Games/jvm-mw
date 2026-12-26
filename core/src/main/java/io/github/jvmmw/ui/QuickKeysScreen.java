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

import io.github.jvmmw.actor.QuickKeys;

/**
 * Ten quickkey slots (slot 9, key 0, is hand-to-hand by default) over the
 * {@code actor/QuickKeys} model. Assign-item opens the
 * integrator's inventory picker; assign-magic opens
 * {@link MagicSelectionScreen}; this screen only reports.
 */
// OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (QuickKeysMenu)
public final class QuickKeysScreen extends UiScreen {
    public interface Listener {
        /** Assign an item to this slot (integrator opens the item picker). */
        void onAssignItemRequest(int slot);

        /** Assign a spell to this slot (integrator opens MagicSelectionScreen). */
        void onAssignMagicRequest(int slot);

        /** Unassign this slot. */
        void onUnassign(int slot);

        /** Close pressed. */
        void onCloseRequest();
    }

    private static final int SLOTS = QuickKeys.SLOT_COUNT;

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private Listener listener;
    private QuickKeys quickKeys;

    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (QuickKeysMenu ctor)
    public QuickKeysScreen(Skin skin, Drawable background, Drawable divider) {
        super("quickkeys", new Group());
        this.skin = skin;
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

        window.add(new Label("Quick Keys", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(380f).height(320f).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the slots backed by this model. */
    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (QuickKeysMenu::update equivalent)
    public void show(QuickKeys quickKeys) {
        this.quickKeys = quickKeys;
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    private void rebuild() {
        rows.clear();
        if (quickKeys == null) {
            rows.add(new Label("No quick keys", skin)).align(Align.left).row();
            return;
        }
        for (int slot = 0; slot < SLOTS; slot++) {
            final int index = slot;
            rows.add(new Label(slotCaption(quickKeys, slot), skin)).align(Align.left).expandX();
            rows.add(smallButton("Item", () -> {
                if (listener != null) {
                    listener.onAssignItemRequest(index);
                }
            })).padRight(4f);
            rows.add(smallButton("Magic", () -> {
                if (listener != null) {
                    listener.onAssignMagicRequest(index);
                }
            })).padRight(4f);
            rows.add(smallButton("Clear", () -> {
                quickKeys.unassign(index);
                if (listener != null) {
                    listener.onUnassign(index);
                }
                rebuild();
            })).row();
        }
    }

    private TextButton smallButton(String caption, Runnable action) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    /** Slot row caption; pure helper for headless tests. */
    public static String slotCaption(QuickKeys keys, int slot) {
        String key = slot == QuickKeys.SLOT_COUNT - 1 ? "0" : Integer.toString(QuickKeys.keyNumber(slot));
        String name = keys.nameAt(slot);
        return key + ": " + (name == null || name.isEmpty() ? "(empty)" : name);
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
