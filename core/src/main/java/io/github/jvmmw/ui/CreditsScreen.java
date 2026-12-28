package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Credits text screen behind the main-menu Credits button.
 * Upstream plays the credits video (mw_credits.bik,
 * mwgui/mainmenu.cpp:169-170 @ f4bec41); video playback is not
 * supported yet, so this text screen stands in until the video
 * widget lands. Presentational shell only: the text is fixed
 * and Close pops the screen through {@link Listener}.
 */
public final class CreditsScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();
    }

    /** Screen body. Kept factual: no invented names. */
    public static final String CREDITS_TEXT =
        "MORROWIND\n"
        + "Original game by Bethesda Softworks.\n\n"
        + "jvm-mw\n"
        + "A fan-made reimplementation of the Morrowind engine, written in Java. "
        + "This program is not affiliated with Bethesda Softworks.\n\n"
        + "Reference engine: OpenMW, the open-source reimplementation this "
        + "project ports from screen by screen.\n\n"
        + "In the original game this button plays the credits video "
        + "(mw_credits.bik). That video plays when your install has it; "
        + "this text screen is the fallback when it does not.";

    private final Table window;
    private Listener listener;

    public CreditsScreen(Skin skin, Drawable background, Drawable divider) {
        super("credits", new Group());
        window = new Table(skin);
        window.setBackground(background);

        Label body = new Label(CREDITS_TEXT, skin);
        body.setWrap(true);
        Table bodyBox = new Table(skin);
        bodyBox.add(body).width(540f).align(Align.topLeft);

        ScrollPane scroll = new ScrollPane(bodyBox, skin);
        scroll.setFadeScrollBars(false);
        scroll.setScrollingDisabled(true, false);
        hoverScrollFocus(scroll);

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
        buttons.add(close);

        window.add(new Label("Credits", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(scroll).width(560f).height(320f).padBottom(6f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Shows the window (scroll back to the top). */
    public void open() {
        onEnter();
    }

    /** Alias for {@link #open()} (preview seating calls show()). */
    public void show() {
        open();
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
