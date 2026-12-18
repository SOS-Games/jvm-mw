package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TimeAdvancer ticker: accumulation, catch-up, interrupt, reset, stop. */
class TimeAdvancerTest {
    private static final class Recorder implements TimeAdvancer.Listener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onProgressChanged(int currentHour, int totalHours) {
            events.add("progress " + currentHour + "/" + totalHours);
        }

        @Override
        public void onInterrupted() {
            events.add("interrupted");
        }

        @Override
        public void onFinished() {
            events.add("finished");
        }
    }

    // timeadvancer.cpp:35-63 @ f4bec41: 1/60s per hour; dt accumulates
    // in mRemainingTime. 0.01 < 1/60 (0.016667), so the second frame
    // crosses the first step.
    @Test
    void fractionalAccumulation() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(2);
        advancer.onFrame(0.01f);
        assertEquals(List.of(), recorder.events);
        assertTrue(advancer.isRunning());
        advancer.onFrame(0.01f);
        assertEquals(List.of("progress 1/2"), recorder.events);
        assertEquals(1, advancer.getCurHour());
    }

    // One large frame catches up every whole step, then finishes
    // when the counter passes the hour total (:54-62).
    @Test
    void multiHourCatchUp() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(3);
        advancer.onFrame(0.1f);
        assertEquals(List.of("progress 1/3", "progress 2/3", "progress 3/3", "finished"),
            recorder.events);
        assertFalse(advancer.isRunning());
        assertEquals(3, advancer.getHours());
    }

    // timeadvancer.cpp:40-45: the interrupt hour stops the ticker
    // before more time is consumed, with no finish event.
    @Test
    void interruptStops() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(5, 2);
        advancer.onFrame(TimeAdvancer.PROGRESS_STEP_DELAY);
        advancer.onFrame(TimeAdvancer.PROGRESS_STEP_DELAY);
        assertEquals(List.of("progress 1/5", "progress 2/5"), recorder.events);
        advancer.onFrame(0.001f);
        assertEquals(List.of("progress 1/5", "progress 2/5", "interrupted"), recorder.events);
        assertFalse(advancer.isRunning());
        advancer.onFrame(1f);
        assertEquals(3, recorder.events.size());
    }

    @Test
    void interruptAtZeroFiresImmediately() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(3, 0);
        advancer.onFrame(0.001f);
        assertEquals(List.of("interrupted"), recorder.events);
    }

    // timeadvancer.cpp:20-28 @ f4bec41: run resets the hour counter.
    @Test
    void runResets() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(2);
        advancer.onFrame(TimeAdvancer.PROGRESS_STEP_DELAY);
        assertEquals(1, advancer.getCurHour());
        advancer.run(5);
        assertEquals(0, advancer.getCurHour());
        assertEquals(5, advancer.getHours());
        assertTrue(advancer.isRunning());
        advancer.onFrame(TimeAdvancer.PROGRESS_STEP_DELAY);
        assertEquals(List.of("progress 1/2", "progress 1/5"), recorder.events);
    }

    // timeadvancer.cpp:30-33 @ f4bec41: stop halts all callbacks.
    @Test
    void stopHalts() {
        Recorder recorder = new Recorder();
        TimeAdvancer advancer = new TimeAdvancer();
        advancer.addListener(recorder);
        advancer.run(4);
        advancer.stop();
        advancer.onFrame(1f);
        assertEquals(List.of(), recorder.events);
        assertFalse(advancer.isRunning());
    }
}
