package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import io.github.jvmmw.actor.TimeAdvancer;

/**
 * Rest/wait picker: date-time line, 1..24 hour slider,
 * until-healed button, and a progress bar while time runs.
 * Per-hour rest effects, the game clock, canRest flags, and
 * the level-up trigger stay with the integrator; this screen
 * reports the chosen hours and ticks a {@link TimeAdvancer}.
 */
// OpenMW mwgui/waitdialog.cpp @ f4bec41 (WaitDialog)
public final class WaitDialogScreen extends UiScreen {
    public interface Listener {
        /** Begin waiting for the chosen hours. */
        void onWait(int hours);

        /** Until-healed pressed; the integrator computes the hours. */
        void onWaitUntilHealed();

        /** The advancer finished the chosen span. */
        void onFinished();

        /** The advancer was interrupted (sleep disturbance). */
        void onInterrupted();

        /** One hour elapsed (rest + clock advance, waitdialog.cpp:261-262 @ f4bec41). */
        default void onHourTick(int currentHour, int totalHours) {
        }
    }

    private final Table window;
    private final Label dateLabel;
    private final Label hoursLabel;
    private final Slider hourSlider;
    private final ProgressBar progress;
    private final TextButton waitButton;
    private final TextButton healedButton;
    private final TimeAdvancer advancer = new TimeAdvancer();
    private Listener listener;
    private int chosenHours = 1;

    // OpenMW mwgui/waitdialog.cpp @ f4bec41 (WaitDialog ctor; slider 1..24)
    public WaitDialogScreen(Skin skin, Drawable background, Drawable divider) {
        super("wait", new Group());
        window = new Table(skin);
        window.setBackground(background);
        dateLabel = new Label("", skin);
        hoursLabel = new Label("1 hour", skin);
        hourSlider = new Slider(1f, 24f, 1f, false, skin);
        progress = new ProgressBar(0f, 1f, 0.01f, false, skin);
        progress.setVisible(false);
        hourSlider.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                chosenHours = (int) hourSlider.getValue();
                hoursLabel.setText(hoursCaption(chosenHours));
            }
        });

        waitButton = new TextButton("Wait", skin);
        waitButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW waitdialog.cpp:189-195 @ f4bec41: the listener runs
                // first (it owns the autosave and the startWaiting call), so
                // the advancer never starts before notification — same shape
                // as the until-healed button below.
                if (listener != null) {
                    listener.onWait(chosenHours);
                }
            }
        });
        healedButton = new TextButton("Wait until healed", skin);
        healedButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onWaitUntilHealed();
                }
            }
        });

        Table buttons = new Table();
        buttons.add(waitButton).padRight(8f);
        buttons.add(healedButton);

        window.add(new Label("Rest / Wait", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(dateLabel).align(Align.center).padBottom(6f).row();
        window.add(hourSlider).width(240f).padBottom(4f).row();
        window.add(hoursLabel).align(Align.center).padBottom(8f).row();
        window.add(progress).width(240f).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);

        advancer.addListener(new TimeAdvancer.Listener() {
            @Override
            public void onProgressChanged(int currentHour, int totalHours) {
                if (listener != null) {
                    listener.onHourTick(currentHour, totalHours);
                }
                progress.setRange(0f, Math.max(1, totalHours));
                progress.setValue(currentHour);
            }

            @Override
            public void onInterrupted() {
                progress.setVisible(false);
                if (listener != null) {
                    listener.onInterrupted();
                }
            }

            @Override
            public void onFinished() {
                progress.setVisible(false);
                if (listener != null) {
                    listener.onFinished();
                }
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the picker with the current calendar line (integrator-formatted). */
    public void show(String dateTimeText) {
        dateLabel.setText(dateTimeText == null ? "" : dateTimeText);
        hourSlider.setValue(1f);
        chosenHours = 1;
        hoursLabel.setText(hoursCaption(1));
        progress.setVisible(false);
        window.pack();
        root().setVisible(true);
    }

    /** Start the ticker for {@code hours} (interrupt hour -1 = never). */
    public void startWaiting(int hours) {
        startWaiting(hours, -1);
    }

    /** Start the ticker with an explicit interrupt hour (waitdialog.cpp:204-229 @ f4bec41). */
    public void startWaiting(int hours, int interruptAt) {
        int span = Math.max(1, hours);
        progress.setRange(0f, span);
        progress.setValue(0f);
        progress.setVisible(true);
        advancer.run(span, interruptAt);
    }

    /** True while an interrupt hour is armed (WaitDialog::wakeUp, waitdialog.cpp:387-395 @ f4bec41). */
    public boolean interruptArmed() {
        return advancer.isRunning() && advancer.getInterruptAt() >= 0;
    }

    /** Fires the armed interrupt (script WakeUpPc while interrupted sleeping). */
    public void fireInterrupted() {
        advancer.fireInterrupted();
    }

    /** Stop the ticker without finishing (death mid-wait, waitdialog.cpp:265-266 @ f4bec41). */
    public void stopWaiting() {
        advancer.stop();
        progress.setVisible(false);
    }

    /** Until-healed visibility (hidden when already full, waitdialog.cpp:301 @ f4bec41). */
    public void setHealedButtonVisible(boolean visible) {
        healedButton.setVisible(visible);
    }

    /** Slider caption; pure helper for headless tests. */
    public static String hoursCaption(int hours) {
        return hours == 1 ? "1 hour" : hours + " hours";
    }

    @Override
    public void onFrame(float dt) {
        advancer.onFrame(dt);
    }

    /** Wait runs to completion in OpenMW; Esc cannot pop it mid-run. */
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
