package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Main-menu button column (new/load/options/exit/credits)
 * over a static background. The BIK MenuVideo background is
 * SKIPPED (no decoder); the integrator mounts background art.
 */
// OpenMW mwgui/mainmenu.cpp @ f4bec41 (MainMenu minus MenuVideo)
public final class MainMenuScreen extends UiScreen {
    public interface Listener {
        void onNewGame();

        void onLoad();

        void onOptions();

        void onCredits();

        void onExit();
    }

    private final Table window;
    private Listener listener;

    // OpenMW mwgui/mainmenu.cpp @ f4bec41 (MainMenu ctor)
    public MainMenuScreen(Skin skin, Drawable background, Drawable divider) {
        super("mainmenu", new Group());
        window = new Table(skin);
        window.setBackground(background);

        window.add(new Label("Morrowind", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(10f).row();
        }
        window.add(menuButton(skin, "New", () -> {
            if (listener != null) {
                listener.onNewGame();
            }
        })).align(Align.center).padBottom(6f).row();
        window.add(menuButton(skin, "Load", () -> {
            if (listener != null) {
                listener.onLoad();
            }
        })).align(Align.center).padBottom(6f).row();
        window.add(menuButton(skin, "Options", () -> {
            if (listener != null) {
                listener.onOptions();
            }
        })).align(Align.center).padBottom(6f).row();
        window.add(menuButton(skin, "Data Files", () -> {
            if (dataFilesAction != null) {
                dataFilesAction.run();
            }
        })).align(Align.center).padBottom(6f).row();
        window.add(menuButton(skin, "Credits", () -> {
            if (listener != null) {
                listener.onCredits();
            }
        })).align(Align.center).padBottom(6f).row();
        window.add(menuButton(skin, "Exit", () -> {
            if (listener != null) {
                listener.onExit();
            }
        })).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    private TextButton menuButton(Skin skin, String caption, Runnable action) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    private Runnable dataFilesAction;

    /** Screen-local action for the Data Files button (load order). */
    public void setDataFilesAction(Runnable action) {
        this.dataFilesAction = action;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Button captions in column order; pure helper for headless tests. */
    public static String[] captions() {
        return new String[] {"New", "Load", "Options", "Data Files", "Credits", "Exit"};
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
