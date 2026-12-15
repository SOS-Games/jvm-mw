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

import io.github.jvmmw.esm.JournalEntry;

import java.util.List;

/**
 * Journal pane: appended journal entries as scrolling blocks, each with
 * a quest and stage header above its text, plus Close. The app owns the
 * journal state; this screen only shows entries. Entries are pushed in
 * on open (rebuild on show only, never per frame).
 */
public final class JournalScreen extends UiScreen {
    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();
    }

    private static final float LIST_WIDTH = 420f;
    private static final float LIST_HEIGHT = 300f;

    private final Table window;
    private final Table rows;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public JournalScreen(Skin skin, Drawable background, Drawable divider) {
        super("journal", new Group());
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

        window.add(new Label("Journal", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(list).width(LIST_WIDTH).height(LIST_HEIGHT).padBottom(8f).row();
        window.add(close).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the journal entries in list order. Rebuilt on open only. */
    public void show(List<JournalEntry> entries, Skin skin) {
        rows.clear();
        if (entries.isEmpty()) {
            rows.add(new Label("No journal entries yet.", skin)).align(Align.left).expandX().row();
        } else {
            for (JournalEntry entry : entries) {
                boolean hasText = entry.text != null && !entry.text.isEmpty();
                Label header = new Label(entry.questId + " (stage " + entry.stage + ")", skin);
                rows.add(header).align(Align.left).expandX().padBottom(hasText ? 2f : 8f).row();
                if (hasText) {
                    Label body = new Label(entry.text, skin);
                    body.setWrap(true);
                    // Explicit cell width (minus the scrollbar): a wrapping
                    // label alone reports only its longest word as preferred
                    // width, which collapses the column to a few characters.
                    rows.add(body).width(LIST_WIDTH - 18f).align(Align.left).padBottom(8f).row();
                }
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
