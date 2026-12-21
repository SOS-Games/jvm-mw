package io.github.jvmmw.actor;

import java.util.ArrayList;
import java.util.List;

/**
 * Hour ticker for wait, jail, and travel flows: one hour of game
 * time per 1/60 second of frames, with an optional interrupt hour.
 * Port of OpenMW TimeAdvancer (timeadvancer.cpp @ f4bec41); the
 * MyGUI delegates become the {@link Listener} list.
 */
public final class TimeAdvancer {
    /** timeadvancer.cpp:6 @ f4bec41 (kProgressStepDelay). */
    public static final float PROGRESS_STEP_DELAY = 1.0f / 60.0f;

    /** Progress, interrupt, and finish callbacks (timeadvancer.hpp:24-26 @ f4bec41). */
    public interface Listener {
        // timeadvancer.cpp:54-55 @ f4bec41 (eventProgressChanged).
        default void onProgressChanged(int currentHour, int totalHours) {
        }

        // timeadvancer.cpp:43 @ f4bec41 (eventInterrupted).
        default void onInterrupted() {
        }

        // timeadvancer.cpp:59 @ f4bec41 (eventFinished).
        default void onFinished() {
        }
    }

    private final List<Listener> listeners = new ArrayList<>();
    private boolean running;
    private int curHour;
    private int hours;
    private int interruptAt;
    private float remainingTime;

    // timeadvancer.cpp:11-18 @ f4bec41.
    public TimeAdvancer() {
        running = false;
        curHour = 0;
        hours = 1;
        interruptAt = -1;
        remainingTime = PROGRESS_STEP_DELAY;
    }

    public void addListener(Listener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    // timeadvancer.cpp:20-28 @ f4bec41.
    public void run(int hours, int interruptAt) {
        this.hours = hours;
        this.curHour = 0;
        this.interruptAt = interruptAt;
        this.remainingTime = PROGRESS_STEP_DELAY;
        this.running = true;
    }

    /** timeadvancer.hpp:13 @ f4bec41: interrupt defaults to -1 (never). */
    public void run(int hours) {
        run(hours, -1);
    }

    // timeadvancer.cpp:30-33 @ f4bec41.
    public void stop() {
        running = false;
    }

    // timeadvancer.cpp:35-63 @ f4bec41. The interrupt test runs
    // before time is consumed, so interruptAt 0 fires on the first
    // frame; -1 never matches a non-negative hour counter.
    public void onFrame(float dt) {
        if (!running) {
            return;
        }
        if (curHour == interruptAt) {
            stop();
            for (Listener listener : List.copyOf(listeners)) {
                listener.onInterrupted();
            }
            return;
        }
        remainingTime -= dt;
        while (remainingTime <= 0f) {
            remainingTime += PROGRESS_STEP_DELAY;
            ++curHour;
            if (curHour <= hours) {
                for (Listener listener : List.copyOf(listeners)) {
                    listener.onProgressChanged(curHour, hours);
                }
            } else {
                stop();
                for (Listener listener : List.copyOf(listeners)) {
                    listener.onFinished();
                }
                return;
            }
        }
    }

    /** Armed interrupt hour, or -1 (waitdialog wakeUp check, waitdialog.cpp:387-395 @ f4bec41). */
    public int getInterruptAt() {
        return interruptAt;
    }

    /** Fires the armed interrupt now (WaitDialog::wakeUp path @ f4bec41). */
    public void fireInterrupted() {
        if (!running) {
            return;
        }
        stop();
        for (Listener listener : List.copyOf(listeners)) {
            listener.onInterrupted();
        }
    }

    // timeadvancer.cpp:65-68 @ f4bec41.
    public int getHours() {
        return hours;
    }

    // timeadvancer.cpp:70-73 @ f4bec41.
    public boolean isRunning() {
        return running;
    }

    /** Current hour counter, for progress displays. */
    public int getCurHour() {
        return curHour;
    }
}
