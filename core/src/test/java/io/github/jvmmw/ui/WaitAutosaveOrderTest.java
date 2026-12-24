package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wait-start ordering contract (batch-next6 slice wait-autosave-order).
 *
 * <p>OpenMW {@code mwgui/waitdialog.cpp:189-195 @ f4bec41}: the single
 * {@code startWaiting} entry autosaves first ({@code quickSave("Autosave")}
 * at {@code :191-192}, gated on {@code mAutosave}) before fade/progress;
 * the hour ticker only starts later in {@code onFrame} ({@code :315-328},
 * {@code run} at {@code :327}). Autosave therefore belongs before the
 * advancer starts and never in the per-hour tick
 * ({@code onWaitingProgressChanged} {@code rest(1)} + {@code advanceTime(1)}
 * at {@code :258-262}); the finish gate at {@code :276-290} saves nothing.
 *
 * <p>Java seam: the screen's wait button must notify its listener before
 * {@code startWaiting} runs the advancer (mirroring the healed button,
 * which notifies only), so the integrator can autosave inside {@code onWait}
 * ahead of ticking. The {@code "Autosave"} by-name save itself is wired by
 * the parent in {@code JvmMwApp} ({@code onWait}/{@code onWaitUntilHealed},
 * before {@code waitDialog.startWaiting}, gated on the {@code autosave}
 * bool in section {@code Saves}); it is not headless-observable here.
 */
class WaitAutosaveOrderTest {

    // OpenMW mwgui/waitdialog.cpp:191-192 @ f4bec41: exact autosave name,
    // kept separate from the "Quick Save" pool (JvmMwApp.java:3953).
    static final String AUTOSAVE_NAME = "Autosave";

    @Test
    void waitNotifiesListenerBeforeAdvancerStarts() {
        Skin skin = UiTestSupport.testSkin();
        final WaitDialogScreen screen = new WaitDialogScreen(skin, null, null);
        AtomicInteger notifiedHours = new AtomicInteger(-1);
        AtomicBoolean runningAtNotify = new AtomicBoolean(true);
        AtomicBoolean progressVisibleAtNotify = new AtomicBoolean(true);
        screen.setListener(new WaitDialogScreen.Listener() {
            @Override
            public void onWait(int hours) {
                notifiedHours.set(hours);
                // canExit() is !advancer.isRunning() (WaitDialogScreen.java:188-192):
                // the advancer must not have started yet at notification time.
                runningAtNotify.set(!screen.canExit());
                // The hour Slider IS a ProgressBar in libGDX; the wait
                // progress bar is the non-Slider one.
                ProgressBar progressBar = null;
                for (ProgressBar bar : UiTestSupport.findAll(screen.root(), ProgressBar.class)) {
                    if (!(bar instanceof com.badlogic.gdx.scenes.scene2d.ui.Slider)) {
                        progressBar = bar;
                    }
                }
                progressVisibleAtNotify.set(progressBar != null && progressBar.isVisible());
            }

            @Override
            public void onWaitUntilHealed() {
            }

            @Override
            public void onFinished() {
            }

            @Override
            public void onInterrupted() {
            }
        });
        screen.show("1/1/1 0:00"); // resets chosenHours to 1 (WaitDialogScreen.java:143-151)
        UiTestSupport.layout(screen);

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Wait"));

        assertEquals(1, notifiedHours.get(), "wait: listener not notified with chosen hours");
        assertFalse(runningAtNotify.get(),
            "wait: advancer started before listener.onWait (autosave must precede ticking)");
        assertFalse(progressVisibleAtNotify.get(),
            "wait: progress shown before listener.onWait (startWaiting ran first)");
    }

    @Test
    void healedPathNotifiesListenerOnly() {
        Skin skin = UiTestSupport.testSkin();
        WaitDialogScreen screen = new WaitDialogScreen(skin, null, null);
        AtomicBoolean healedNotified = new AtomicBoolean(false);
        AtomicBoolean waitNotified = new AtomicBoolean(false);
        screen.setListener(new WaitDialogScreen.Listener() {
            @Override
            public void onWait(int hours) {
                waitNotified.set(true);
            }

            @Override
            public void onWaitUntilHealed() {
                healedNotified.set(true);
            }

            @Override
            public void onFinished() {
            }

            @Override
            public void onInterrupted() {
            }
        });
        screen.show("1/1/1 0:00");
        UiTestSupport.layout(screen);

        UiTestSupport.click(UiTestSupport.button(screen.root(), "Wait until healed"));

        assertTrue(healedNotified.get(), "healed: listener.onWaitUntilHealed not fired");
        assertFalse(waitNotified.get(), "healed: onWait must not fire on the healed path");
        // The screen never starts the advancer itself here
        // (WaitDialogScreen.java:83-91); JvmMwApp.onWaitUntilHealed owns
        // startWaiting (JvmMwApp.java:5870-5881). A passive listener leaves
        // canExit() true (!advancer.isRunning(), WaitDialogScreen.java:188-192).
        assertTrue(screen.canExit(), "healed: screen started the advancer itself");
    }
}
