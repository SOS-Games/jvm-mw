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

        void onSave();

        void onOptions();

        void onCredits();

        void onExit();

        /** Return to the running game (in-game menu only). */
        void onReturn();
    }

    private VideoWidget backgroundVideo;
    private final Table window;
    private Listener listener;
    private final Skin skin;
    private final Drawable divider;
    private Runnable dataFilesAction;
    private boolean inGame;
    private boolean loadAvailable = true;

    // OpenMW mwgui/mainmenu.cpp @ f4bec41 (MainMenu ctor; button
    // set by state at mainmenu.cpp:297-322: Return/Save only while
    // running, Load only when saves exist, Credits only pre-game).
    public MainMenuScreen(Skin skin, Drawable background, Drawable divider) {
        super("mainmenu", new Group());
        this.skin = skin;
        this.divider = divider;
        window = new Table(skin);
        window.setBackground(background);
        rebuildButtons();
        window.pack();
        ((Group) root()).addActor(window);
    }

    private void rebuildButtons() {
        window.clearChildren();
        window.add(new Label("Morrowind", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(10f).row();
        }
        if (inGame) {
            window.add(menuButton(skin, "Return", () -> {
                if (listener != null) {
                    listener.onReturn();
                }
            })).align(Align.center).padBottom(6f).row();
        }
        window.add(menuButton(skin, "New", () -> {
            if (listener != null) {
                listener.onNewGame();
            }
        })).align(Align.center).padBottom(6f).row();
        if (inGame) {
            window.add(menuButton(skin, "Save", () -> {
                if (listener != null) {
                    listener.onSave();
                }
            })).align(Align.center).padBottom(6f).row();
        }
        if (loadAvailable) {
            window.add(menuButton(skin, "Load", () -> {
                if (listener != null) {
                    listener.onLoad();
                }
            })).align(Align.center).padBottom(6f).row();
        }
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
        if (!inGame) {
            window.add(menuButton(skin, "Credits", () -> {
                if (listener != null) {
                    listener.onCredits();
                }
            })).align(Align.center).padBottom(6f).row();
        }
        window.add(menuButton(skin, "Exit", () -> {
            if (listener != null) {
                listener.onExit();
            }
        })).align(Align.center);
    }

    /**
     * Running-game state (upstream State_Running): Return and Save
     * appear, Credits disappears. Set by the integrator before
     * pushing the menu in game; boot menu keeps the default false.
     */
    public void setInGame(boolean inGame) {
        this.inGame = inGame;
        rebuildButtons();
        window.pack();
    }

    public boolean isInGame() {
        return inGame;
    }

    /** Load button visibility (upstream hides it with no saves). */
    public void setLoadAvailable(boolean loadAvailable) {
        this.loadAvailable = loadAvailable;
        rebuildButtons();
        window.pack();
    }

    /** Visible button captions in column order (headless tests). */
    public java.util.List<String> visibleCaptions() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (com.badlogic.gdx.scenes.scene2d.Actor child : window.getChildren()) {
            if (child instanceof TextButton button) {
                out.add(button.getText().toString());
            }
        }
        return out;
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

    /** Screen-local action for the Data Files button (load order). */
    public void setDataFilesAction(Runnable action) {
        this.dataFilesAction = action;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Boot-menu (pre-game) captions in column order; pure helper. */
    public static String[] captions() {
        return new String[] {"New", "Load", "Options", "Data Files", "Credits", "Exit"};
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /** Looping fullscreen background video behind the menu window. */
    public void setBackgroundVideo(byte[] bikBytes) {
        if (bikBytes == null) {
            return;
        }
        backgroundVideo = new VideoWidget();
        backgroundVideo.setVideo(bikBytes, true);
        backgroundVideo.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
        ((Group) root()).addActor(backgroundVideo);
        window.setZIndex(1);
        if (root().getStage() != null) {
            backgroundVideo.setBounds(0, 0, root().getStage().getWidth(), root().getStage().getHeight());
        }
    }

    /** Freezes the background video on its first frame (preview captures). */
    public void freezeBackgroundVideo() {
        if (backgroundVideo != null) {
            backgroundVideo.setPlaying(false);
        }
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        if (backgroundVideo != null) {
            backgroundVideo.setBounds(0, 0, stageWidth, stageHeight);
        }
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
