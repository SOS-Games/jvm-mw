package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Splash wallpaper + caption + progress overlay. OSG copyback
 * and pacing are skipped; the integrator mounts this on the
 * existing isLoading() gate and drives {@link #setProgress}.
 */
// OpenMW mwgui/loadingscreen.cpp @ f4bec41 (LoadingScreen)
public final class LoadingScreen extends UiScreen {
    private final Table window;
    private final Label captionLabel;
    private final ProgressBar progress;

    // OpenMW mwgui/loadingscreen.cpp @ f4bec41 (LoadingScreen ctor)
    public LoadingScreen(Skin skin, Drawable background, Drawable divider) {
        super("loading", new Group());
        window = new Table(skin);
        window.setBackground(background);
        captionLabel = new Label("", skin);
        progress = new ProgressBar(0f, 1f, 0.01f, false, skin);

        window.add(new Label("Loading", skin, "title")).align(Align.center).padBottom(8f).row();
        window.add(captionLabel).align(Align.center).padBottom(8f).row();
        window.add(progress).width(320f);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    /** Show the overlay with an initial caption. */
    // OpenMW mwgui/loadingscreen.cpp @ f4bec41 (showLoadingScreen equivalent)
    public void show(String caption) {
        setProgress(0f, caption);
        root().setVisible(true);
    }

    /** Update the bar (clamped 0..1) and caption. */
    public void setProgress(float fraction, String caption) {
        progress.setValue(clampFraction(fraction));
        captionLabel.setText(caption == null ? "" : caption);
    }

    /** Hide the overlay. */
    public void hide() {
        root().setVisible(false);
    }

    /** Clamp a progress fraction to 0..1 (NaN counts as 0); pure helper for tests. */
    public static float clampFraction(float fraction) {
        if (Float.isNaN(fraction)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, fraction));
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
