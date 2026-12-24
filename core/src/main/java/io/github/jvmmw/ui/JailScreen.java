package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import io.github.jvmmw.actor.TimeAdvancer;

/**
 * Jail progress display over a {@link TimeAdvancer}. The fade
 * and the prisonmarker teleport stay with the integrator; this
 * screen only shows the sentence clock and reports completion.
 */
// OpenMW mwgui/jailscreen.cpp @ f4bec41 (JailScreen)
public final class JailScreen extends UiScreen {
    public interface Listener {
        /** The sentence elapsed. */
        void onFinished();
    }

    private final Table window;
    private final Label captionLabel;
    private final ProgressBar progress;
    private final TimeAdvancer advancer = new TimeAdvancer();
    private Listener listener;

    // OpenMW mwgui/jailscreen.cpp @ f4bec41 (JailScreen ctor)
    public JailScreen(Skin skin, Drawable background, Drawable divider) {
        super("jail", new Group());
        window = new Table(skin);
        window.setBackground(background);
        captionLabel = new Label("", skin);
        progress = new ProgressBar(0f, 1f, 0.01f, false, skin);

        window.add(new Label("Jail", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(captionLabel).align(Align.center).padBottom(8f).row();
        window.add(progress).width(240f);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);

        advancer.addListener(new TimeAdvancer.Listener() {
            @Override
            public void onProgressChanged(int currentHour, int totalHours) {
                progress.setRange(0f, Math.max(1, totalHours));
                progress.setValue(currentHour);
                captionLabel.setText(progressCaption(currentHour, totalHours));
            }

            @Override
            public void onFinished() {
                if (listener != null) {
                    listener.onFinished();
                }
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the screen and start serving a sentence of {@code hours}. */
    // OpenMW mwgui/jailscreen.cpp @ f4bec41 (run)
    public void run(int hours) {
        int span = Math.max(1, hours);
        progress.setRange(0f, span);
        progress.setValue(0f);
        captionLabel.setText(progressCaption(0, span));
        advancer.run(span);
        window.pack();
        root().setVisible(true);
    }

    /** Sentence caption; pure helper for headless tests. */
    public static String progressCaption(int currentHour, int totalHours) {
        int days = totalHours / 24;
        if (days > 0) {
            return "Day " + (currentHour / 24 + 1) + " of " + days;
        }
        return "Hour " + currentHour + " of " + totalHours;
    }

    @Override
    public void onFrame(float dt) {
        advancer.onFrame(dt);
    }

    /** A served sentence cannot be popped early. */
    @Override
    public boolean canExit() {
        return !advancer.isRunning();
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
