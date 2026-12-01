package io.github.jvmmw.debug;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.utils.BufferUtils;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.IntBuffer;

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
 */
public final class GpuPassTimer {
    /** Core in GL 3.3. libGDX’s GL30 constants stop before it. */
    private static final int GL_TIMESTAMP = 0x8E28;
    private static final int SLOTS = 4;
    /** Do not touch a query younger than this. Polling a fresh one can stall. */
    private static final int MIN_AGE = 3;
    /** A stamp still pending this long is discarded so it cannot hide a later frame. */
    private static final int DROP_AGE = 8;

    private final int[][] startId = new int[SLOTS][FrameProfiler.SECTION_COUNT];
    private final int[][] endId = new int[SLOTS][FrameProfiler.SECTION_COUNT];
    private final boolean[][] issued = new boolean[SLOTS][FrameProfiler.SECTION_COUNT];
    private final boolean[] slotLive = new boolean[SLOTS];
    private final int[] serial = new int[SLOTS];
    private MethodHandle queryCounter;
    private MethodHandle queryAvailable;
    private MethodHandle queryResult;
    private boolean allocated;
    private boolean failed;
    private boolean wasOn;
    private int write = -1;
    private int open = -1;
    private int frameId;
    private boolean haveWater;
    private final float[] waterMs = new float[FrameProfiler.SECTION_COUNT];

    public void beginFrame(FrameProfiler profiler) {
        boolean on = DebugVars.gpuTimers;
        if (!on) {
            if (wasOn) {
                abandon();
            }
            wasOn = false;
            write = -1;
            haveWater = false;
            if (profiler != null) {
                profiler.setGpuEnabled(false);
                profiler.setGpuWaterFrame(false);
            }
            return;
        }
        wasOn = true;
        if (failed) {
            write = -1;
            if (profiler != null) {
                profiler.setGpuEnabled(false);
            }
            return;
        }
        if (!allocated && !failed) {
            allocated = init();
            failed = !allocated;
        }
        if (!allocated) {
            write = -1;
            if (profiler != null) {
                profiler.setGpuEnabled(false);
            }
            return;
        }
        if (profiler != null) {
            profiler.setGpuEnabled(true);
        }
        frameId++;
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
        if (failed || write < 0 || !DebugVars.gpuTimers || startId[write][section] == 0 || open >= 0) {
            return;
        }
        if (!stamp(startId[write][section])) {
            return;
        }
        open = section;
    }

    public void end(int section) {
        if (open != section || write < 0) {
            return;
        }
        open = -1;
        if (!stamp(endId[write][section])) {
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
                break;
            }
        }
        if (any) {
            slotLive[write] = true;
            serial[write] = frameId;
        }
        write = -1;
    }

    public void dispose() {
        if (!allocated || Gdx.gl30 == null) {
            allocated = false;
            return;
        }
        IntBuffer ids = BufferUtils.newIntBuffer(FrameProfiler.GPU_SECTIONS.length * SLOTS * 2);
        for (int slot = 0; slot < SLOTS; slot++) {
            for (int section : FrameProfiler.GPU_SECTIONS) {
                if (startId[slot][section] != 0) {
                    ids.put(startId[slot][section]);
                }
                if (endId[slot][section] != 0) {
                    ids.put(endId[slot][section]);
                }
            }
        }
        int n = ids.position();
        if (n > 0) {
            ids.flip();
            Gdx.gl30.glDeleteQueries(n, ids);
        }
        allocated = false;
    }

    /** Drop in-flight slots without reading them, so turning timers off cannot stall. */
    private void abandon() {
        for (int slot = 0; slot < SLOTS; slot++) {
            slotLive[slot] = false;
            for (int section : FrameProfiler.GPU_SECTIONS) {
                issued[slot][section] = false;
            }
        }
        write = -1;
        open = -1;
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
    }

    private boolean readyToRead(int slot) {
        return slotLive[slot] && frameId - serial[slot] >= MIN_AGE && resultsReady(slot);
    }

    private boolean resultsReady(int slot) {
        for (int section : FrameProfiler.GPU_SECTIONS) {
            if (!issued[slot][section]) {
                continue;
            }
            if (!available(startId[slot][section]) || !available(endId[slot][section])) {
                return false;
            }
        }
        return true;
    }

    private boolean available(int id) {
        if (failed) {
            return false;
        }
        try {
            return (int) queryAvailable.invokeExact(id, GL30.GL_QUERY_RESULT_AVAILABLE) != 0;
        } catch (Throwable t) {
            failed = true;
            Gdx.app.log("GpuPassTimer", "timestamp queries stopped");
            return false;
        }
    }

    private void publish(int slot, FrameProfiler profiler) {
        boolean water = issued[slot][FrameProfiler.RTT_REFRACT];
        for (int section : FrameProfiler.GPU_SECTIONS) {
            float ms = 0f;
            if (issued[slot][section]) {
                long start = readTicks(startId[slot][section]);
                long end = readTicks(endId[slot][section]);
                long delta = end - start;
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

    /** Full timestamp. The pass length is end minus start, in nanoseconds. */
    private long readTicks(int id) {
        try {
            return (long) queryResult.invokeExact(id, GL30.GL_QUERY_RESULT);
        } catch (Throwable t) {
            failed = true;
            Gdx.app.log("GpuPassTimer", "timestamp queries stopped");
            return 0L;
        }
    }

    private void release(int slot) {
        slotLive[slot] = false;
        for (int section : FrameProfiler.GPU_SECTIONS) {
            issued[slot][section] = false;
        }
    }

    /** Drop a stamp that never became ready. New query ids so the slot can be used again. */
    private void retire(int slot) {
        int count = FrameProfiler.GPU_SECTIONS.length * 2;
        IntBuffer ids = BufferUtils.newIntBuffer(count);
        for (int section : FrameProfiler.GPU_SECTIONS) {
            if (startId[slot][section] != 0) {
                ids.put(startId[slot][section]);
            }
            if (endId[slot][section] != 0) {
                ids.put(endId[slot][section]);
            }
            startId[slot][section] = 0;
            endId[slot][section] = 0;
            issued[slot][section] = false;
        }
        int n = ids.position();
        if (n > 0 && Gdx.gl30 != null) {
            ids.flip();
            Gdx.gl30.glDeleteQueries(n, ids);
            ids.clear();
            Gdx.gl30.glGenQueries(n, ids);
            ids.position(0);
            for (int section : FrameProfiler.GPU_SECTIONS) {
                if (!ids.hasRemaining()) {
                    break;
                }
                startId[slot][section] = ids.get();
                if (!ids.hasRemaining()) {
                    break;
                }
                endId[slot][section] = ids.get();
            }
        }
        slotLive[slot] = false;
    }

    private boolean init() {
        if (Gdx.gl30 == null || Gdx.graphics == null) {
            return false;
        }
        GLVersion ver = Gdx.graphics.getGLVersion();
        if (ver == null || !ver.isVersionEqualToOrHigher(3, 3)) {
            Gdx.app.log("GpuPassTimer", "timer queries need GL 3.3");
            return false;
        }
        if (!bindCounter()) {
            return false;
        }
        if (!probe()) {
            return false;
        }
        int count = FrameProfiler.GPU_SECTIONS.length * SLOTS * 2;
        IntBuffer ids = BufferUtils.newIntBuffer(count);
        Gdx.gl30.glGenQueries(count, ids);
        ids.position(0);
        boolean idsOk = true;
        for (int slot = 0; slot < SLOTS; slot++) {
            for (int section : FrameProfiler.GPU_SECTIONS) {
                int start = ids.get();
                int end = ids.get();
                startId[slot][section] = start;
                endId[slot][section] = end;
                if (start == 0 || end == 0) {
                    idsOk = false;
                }
            }
        }
        if (!idsOk || Gdx.gl.glGetError() != GL20.GL_NO_ERROR) {
            drainErrors();
            allocated = true;
            dispose();
            drainErrors();
            Gdx.app.log("GpuPassTimer", "timer queries unavailable");
            return false;
        }
        return true;
    }

    private boolean bindCounter() {
        try {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            queryCounter = lookup.findStatic(
                Class.forName("org.lwjgl.opengl.GL33"),
                "glQueryCounter",
                MethodType.methodType(void.class, int.class, int.class));
            queryAvailable = lookup.findStatic(
                Class.forName("org.lwjgl.opengl.GL15"),
                "glGetQueryObjectui",
                MethodType.methodType(int.class, int.class, int.class));
            queryResult = lookup.findStatic(
                Class.forName("org.lwjgl.opengl.GL33"),
                "glGetQueryObjectui64",
                MethodType.methodType(long.class, int.class, int.class));
            return true;
        } catch (ReflectiveOperationException e) {
            Gdx.app.log("GpuPassTimer", "timestamp queries unavailable");
            return false;
        }
    }

    private boolean probe() {
        IntBuffer one = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenQueries(1, one);
        int id = one.get(0);
        if (id == 0) {
            Gdx.app.log("GpuPassTimer", "timer queries unavailable");
            return false;
        }
        drainErrors();
        boolean stamped = stamp(id);
        int err = Gdx.gl.glGetError();
        one.position(0);
        one.limit(1);
        one.put(0, id);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        drainErrors();
        if (!stamped || err != GL20.GL_NO_ERROR) {
            Gdx.app.log("GpuPassTimer", "timer queries unavailable (" + err + ")");
            return false;
        }
        return true;
    }

    private boolean stamp(int id) {
        try {
            queryCounter.invokeExact(id, GL_TIMESTAMP);
            return true;
        } catch (Throwable t) {
            failed = true;
            Gdx.app.log("GpuPassTimer", "timestamp queries stopped");
            return false;
        }
    }

    private static void drainErrors() {
        for (int i = 0; i < 8; i++) {
            if (Gdx.gl.glGetError() == GL20.GL_NO_ERROR) {
                return;
            }
        }
    }
}
