package io.github.jvmmw.debug;

import io.github.sosgames.engine.gl.GlProbe;
import io.github.sosgames.engine.gl.GpuTimer;

/**
 * GPU time for each drawing pass, for the F4 overlay and F3 Dump.
 * Off unless debug.gpuTimers is set, because a timer query around the
 * first pass was stalling the CPU in Seyda Neen.
 *
 * When on, each pass gets two GPU timestamps. Four frames of those are
 * kept so a slow frame is never reused and never waited on. The scan
 * picks the newest frame whose stamps are ready, once it is at least
 * three frames old. A frame that drew the water cameras is the one the
 * overlay keeps, until a newer look at the water replaces it.
 *
 * The stamp pairs are slots on an engine-gl timer. gl.timers reads the
 * ready prefix and the drop count. A stamp that never lands is discarded,
 * not stored as 0 ns.
 */
public final class GpuPassTimer {
    private static final int SLOTS = 4;
    /** Do not touch a query younger than this. Polling a fresh one can stall. */
    private static final int MIN_AGE = 3;
    /** A stamp still pending this long is discarded so it cannot hide a later frame. */
    private static final int DROP_AGE = 8;
    /** In-flight frames plus a kept prefix for gl.timers. */
    private static final int RING = SLOTS * FrameProfiler.GPU_SECTIONS.length * 2;
    /** One frame of pass names stays readable after the rest is polled away. */
    private static final int KEEP = FrameProfiler.GPU_SECTIONS.length;

    private final LwjglTimestampQueries queries = new LwjglTimestampQueries(RING);
    private final GpuTimer timer = new GpuTimer(RING, queries);
    private final int[][] ringSlot = new int[SLOTS][FrameProfiler.SECTION_COUNT];
    private final boolean[][] issued = new boolean[SLOTS][FrameProfiler.SECTION_COUNT];
    private final boolean[] slotLive = new boolean[SLOTS];
    private final int[] serial = new int[SLOTS];
    private final long[] oneNs = new long[1];
    private final String[] oneLabel = new String[1];
    private boolean allocated;
    private boolean failed;
    private boolean wasOn;
    private boolean parked;
    private int write = -1;
    private int open = -1;
    private int frameId;
    private boolean haveWater;
    private final float[] waterMs = new float[FrameProfiler.SECTION_COUNT];

    public GpuPassTimer() {
        for (int slot = 0; slot < SLOTS; slot++) {
            for (int section = 0; section < FrameProfiler.SECTION_COUNT; section++) {
                ringSlot[slot][section] = -1;
            }
        }
        GlProbe.bind(timer.ring());
    }

    public void beginFrame(FrameProfiler profiler) {
        boolean on = DebugVars.gpuTimers;
        if (!on) {
            if (wasOn) {
                abandon();
            }
            wasOn = false;
            parked = false;
            write = -1;
            haveWater = false;
            if (profiler != null) {
                profiler.setGpuEnabled(false);
                profiler.setGpuWaterFrame(false);
            }
            return;
        }
        wasOn = true;
        if (failed || queries.failed()) {
            failed = true;
            write = -1;
            if (!parked) {
                abandon();
                parked = true;
            }
            if (profiler != null) {
                profiler.setGpuEnabled(false);
            }
            return;
        }
        parked = false;
        if (!allocated) {
            allocated = queries.init();
            failed = !allocated;
            if (!allocated) {
                write = -1;
                if (profiler != null) {
                    profiler.setGpuEnabled(false);
                }
                return;
            }
        }
        if (profiler != null) {
            profiler.setGpuEnabled(true);
        }
        frameId++;
        queries.note(frameId);
        timer.frame(frameId);
        harvest(profiler);
        write = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!slotLive[slot]) {
                write = slot;
                break;
            }
        }
        if (write >= 0) {
            for (int section : FrameProfiler.GPU_SECTIONS) {
                issued[write][section] = false;
            }
        }
    }

    public void begin(int section) {
        if (failed || write < 0 || !DebugVars.gpuTimers || !queries.ready() || open >= 0) {
            return;
        }
        int idx = timer.tryBegin(gpuName(section));
        if (idx < 0) {
            return;
        }
        ringSlot[write][section] = idx;
        if (queries.failed()) {
            failed = true;
            discardRing(write, section);
            return;
        }
        open = section;
    }

    public void end(int section) {
        if (open != section || write < 0) {
            return;
        }
        open = -1;
        int idx = ringSlot[write][section];
        if (idx < 0) {
            return;
        }
        timer.end(idx);
        if (queries.failed()) {
            failed = true;
            discardRing(write, section);
            return;
        }
        issued[write][section] = true;
    }

    /** Close this frame’s slot. A pass that was not stamped stays at 0 ms. */
    public void finishFrame() {
        if (open >= 0) {
            open = -1;
        }
        if (write < 0) {
            return;
        }
        boolean any = false;
        for (int section : FrameProfiler.GPU_SECTIONS) {
            if (issued[write][section]) {
                any = true;
            } else {
                dropUnread(write, section);
            }
        }
        if (any) {
            slotLive[write] = true;
            serial[write] = frameId;
        }
        write = -1;
        settleRing();
    }

    public void dispose() {
        if (allocated && com.badlogic.gdx.Gdx.gl30 != null) {
            queries.dispose();
        }
        allocated = false;
        if (GlProbe.ring() == timer.ring()) {
            GlProbe.bind(null);
        }
    }

    /** Drop in-flight slots without reading them, so turning timers off cannot stall. */
    private void abandon() {
        for (int slot = 0; slot < SLOTS; slot++) {
            slotLive[slot] = false;
            for (int section : FrameProfiler.GPU_SECTIONS) {
                dropUnread(slot, section);
                issued[slot][section] = false;
            }
        }
        write = -1;
        open = -1;
        settleRing();
    }

    /**
     * Among frames old enough to touch, use the newest one that is ready.
     * A ready frame that drew the water cameras wins over a newer frame
     * that did not, so a glance at the harbor stays on the overlay.
     */
    private void harvest(FrameProfiler profiler) {
        int chosen = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!readyToRead(slot)) {
                continue;
            }
            boolean water = issued[slot][FrameProfiler.RTT_REFRACT];
            boolean chosenWater = chosen >= 0 && issued[chosen][FrameProfiler.RTT_REFRACT];
            if (chosen < 0 || (water && !chosenWater) || (water == chosenWater && serial[slot] > serial[chosen])) {
                chosen = slot;
            }
        }
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!slotLive[slot] || slot == chosen) {
                continue;
            }
            int age = frameId - serial[slot];
            if (chosen >= 0 && serial[slot] > serial[chosen]) {
                if (age >= DROP_AGE && !resultsReady(slot)) {
                    retire(slot);
                }
                continue;
            }
            if (age < MIN_AGE) {
                continue;
            }
            if (chosen < 0) {
                if (age >= DROP_AGE) {
                    retire(slot);
                }
                continue;
            }
            if (resultsReady(slot)) {
                release(slot);
            } else {
                retire(slot);
            }
        }
        if (chosen >= 0) {
            publish(chosen, profiler);
        }
        settleRing();
    }

    private boolean readyToRead(int slot) {
        return slotLive[slot] && frameId - serial[slot] >= MIN_AGE && resultsReady(slot);
    }

    private boolean resultsReady(int slot) {
        for (int section : FrameProfiler.GPU_SECTIONS) {
            if (!issued[slot][section]) {
                continue;
            }
            int idx = ringSlot[slot][section];
            if (idx < 0 || !queries.available(idx)) {
                return false;
            }
        }
        return true;
    }

    private void publish(int slot, FrameProfiler profiler) {
        boolean water = issued[slot][FrameProfiler.RTT_REFRACT];
        for (int section : FrameProfiler.GPU_SECTIONS) {
            float ms = 0f;
            if (issued[slot][section]) {
                int idx = ringSlot[slot][section];
                long delta = idx >= 0 ? timer.resolve(idx) : -1L;
                if (delta < 0L) {
                    delta = 0L;
                }
                ms = delta / 1_000_000f;
            }
            if (water) {
                waterMs[section] = ms;
            } else if (!haveWater && profiler != null) {
                profiler.setGpuMs(section, ms);
            }
        }
        if (queries.failed()) {
            failed = true;
        }
        if (water) {
            haveWater = true;
            if (profiler != null) {
                for (int section : FrameProfiler.GPU_SECTIONS) {
                    profiler.setGpuMs(section, waterMs[section]);
                }
            }
        }
        if (profiler != null) {
            profiler.setGpuWaterFrame(haveWater);
        }
        release(slot);
    }

    private void release(int slot) {
        slotLive[slot] = false;
        for (int section : FrameProfiler.GPU_SECTIONS) {
            discardRing(slot, section);
            issued[slot][section] = false;
        }
    }

    /** Drop a stamp that never became ready. New query ids so the slot can be used again. */
    private void retire(int slot) {
        for (int section : FrameProfiler.GPU_SECTIONS) {
            int idx = ringSlot[slot][section];
            if (idx >= 0) {
                queries.recycle(idx);
            }
        }
        release(slot);
    }

    /**
     * A ready query is stored as a real sample. One that is still on the GPU
     * is discarded and counted, not stored as 0 ns.
     */
    private void discardRing(int slot, int section) {
        int idx = ringSlot[slot][section];
        ringSlot[slot][section] = -1;
        if (idx < 0 || !timer.ring().awaiting(idx)) {
            return;
        }
        if (timer.resolve(idx) < 0L) {
            timer.discard(idx);
        }
    }

    /** Free a slot without asking the driver, so turning timers off cannot stall. */
    private void dropUnread(int slot, int section) {
        int idx = ringSlot[slot][section];
        ringSlot[slot][section] = -1;
        if (idx >= 0 && timer.ring().awaiting(idx)) {
            timer.discard(idx);
        }
    }

    private void settleRing() {
        while (timer.ring().readyCount() > KEEP) {
            timer.ring().poll(oneNs, oneLabel);
        }
    }

    private static String gpuName(int section) {
        return switch (section) {
            case FrameProfiler.RTT_REFRACT -> "rttRefract";
            case FrameProfiler.RTT_REFLECT -> "rttReflect";
            case FrameProfiler.SKY -> "sky";
            case FrameProfiler.TERRAIN -> "terrain";
            case FrameProfiler.OPAQUE -> "opaque";
            case FrameProfiler.WATER -> "water";
            case FrameProfiler.ALPHA -> "alpha";
            default -> "pass";
        };
    }
}
