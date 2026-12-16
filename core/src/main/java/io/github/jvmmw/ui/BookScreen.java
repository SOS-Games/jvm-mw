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

/**
 * Book read pane: one title and its text, scrolling, plus Close. The app
 * pushes the text in when a book is read; this screen only shows it.
 */
public final class BookScreen extends UiScreen {
    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();
    }

    private static final float LIST_WIDTH = 420f;
    private static final float LIST_HEIGHT = 320f;

    private final Table window;
    private final Table rows;
    private final Label title;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public BookScreen(Skin skin, Drawable background, Drawable divider) {
        super("book", new Group());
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

        title = new Label("Book", skin, "title");
        window.add(title).align(Align.center).padBottom(2f).row();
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

    /** Show one book. Rebuilt on open only. */
    public void show(String bookTitle, String text, Skin skin) {
        title.setText(bookTitle == null || bookTitle.isEmpty() ? "Book" : bookTitle);
        rows.clear();
        String bodyText = text == null || text.isEmpty() ? "(blank pages)" : text;
        Label body = new Label(bodyText, skin);
        body.setWrap(true);
        // Explicit cell width (minus the scrollbar): a wrapping label alone
        // reports only its longest word as preferred width, which collapses
        // the column to a few characters (same fix as the journal pane).
        rows.add(body).width(LIST_WIDTH - 18f).align(Align.left).row();
        window.pack();
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
