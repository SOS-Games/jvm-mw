package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Death screen shown when the player dies: load a saved game or
 * return to the main menu. The screen cannot be popped back into
 * the dead game ({@link #canExit()} vetoes Esc and programmatic
 * pops; the integrator force-pops it once a load or menu return
 * is under way). Presentational shell only: both exits ride on
 * {@link Listener}.
 */
public final class DeathScreen extends UiScreen {
    public interface Listener {
        /** Load pressed: open the save dialog over this screen. */
        void onLoad();

        /** Main Menu pressed: leave the dead game for the boot menu. */
        void onMainMenu();
    }

    private final Table window;
    private Listener listener;

    public DeathScreen(Skin skin, Drawable background, Drawable divider) {
        super("deathscreen", new Group());
        window = new Table(skin);
        window.setBackground(background);

        TextButton load = new TextButton("Load", skin);
        load.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onLoad();
                }
            }
        });
        TextButton mainMenu = new TextButton("Main Menu", skin);
        mainMenu.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onMainMenu();
                }
            }
        });
        Table buttons = new Table();
        buttons.add(load).padRight(8f);
        buttons.add(mainMenu);

        Label message = new Label("You died. Load a saved game, or return to the main menu.", skin);
        message.setWrap(true);

        window.add(new Label("You died", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(message).width(360f).align(Align.center).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The dead game cannot be resumed by popping this screen. */
    @Override
    public boolean canExit() {
        return false;
    }

    /** Shows the window. */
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
