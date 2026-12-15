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

import java.util.List;

/**
 * Loot pane: one container's contents as rows, each with a Take button,
 * plus Take All and Close. The app owns the container and the taking;
 * this screen only shows row labels and reports clicks. Labels are pushed
 * in on open and after each take (rebuild on take only, never per frame).
 */
public final class LootScreen extends UiScreen {
    public interface Listener {
        void onTake(int index);
        void onTakeAll();
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();
        /** This screen left the stack, by button or Esc. */
        void onPaneClosed();
    }

    private static final float WIDTH = 460f;
    private static final float LIST_HEIGHT = 300f;

    private final Table window;
    private final Table rows;
    private final Label title;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public LootScreen(Skin skin, Drawable background, Drawable divider) {
        super("loot", new Group());
        window = new Table(skin);
        window.setBackground(background);
        title = new Label("", skin, "title");
        rows = new Table(skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton takeAll = new TextButton("Take All", skin);
        takeAll.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onTakeAll();
                }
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

        Table buttons = new Table();
        buttons.add(takeAll).padRight(8f);
        buttons.add(close);

        window.add(title).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(list).width(WIDTH - 24f).height(LIST_HEIGHT).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    @Override
    public void onExit() {
        if (listener != null) {
            listener.onPaneClosed();
        }
    }

    /** Show one container's contents. Row order matches the container list. */
    public void show(String heading, List<String> labels, Skin skin) {
        title.setText(heading);
        rows.clear();
        if (labels.isEmpty()) {
            rows.add(new Label("Empty", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < labels.size(); i++) {
                final int index = i;
                TextButton take = new TextButton("Take", skin);
                take.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onTake(index);
                        }
                    }
                });
                rows.add(new Label(labels.get(i), skin)).align(Align.left).expandX();
                rows.add(take).padLeft(8f).row();
            }
        }
        window.pack();
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
