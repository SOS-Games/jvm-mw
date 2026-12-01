package io.github.jvmmw.debug;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.utils.BufferUtils;

import java.nio.IntBuffer;

/**
 * GPU time for each drawing pass, for the F4 overlay and F3 Dump.
 * Two query objects per pass so a frame can start the next measurement
 * without waiting on the one still on the GPU. A result is read only when
 * the driver says it is ready. If both slots are still busy, that frame
 * is not timed and the last sample stays. Missing timer support leaves
 * the CPU numbers alone.
 */
public final class GpuPassTimer {
    /** Core in GL 3.3. libGDX’s GL30 constants stop before it. */
    private static final int GL_TIME_ELAPSED = 0x88BF;

    private final int[][] query = new int[2][FrameProfiler.SECTION_COUNT];
    private final boolean[][] issued = new boolean[2][FrameProfiler.SECTION_COUNT];
    private final boolean[] slotLive = new boolean[2];
    private final int[] serial = new int[2];
    private final IntBuffer readBuf = BufferUtils.newIntBuffer(1);
    private boolean supported;
    private int write = -1;
    private int open = -1;
    private int nextSerial = 1;

    public GpuPassTimer() {
        supported = probe();
        if (!supported) {
            return;
        }
        IntBuffer ids = BufferUtils.newIntBuffer(FrameProfiler.GPU_SECTIONS.length * 2);
        Gdx.gl30.glGenQueries(FrameProfiler.GPU_SECTIONS.length * 2, ids);
        ids.position(0);
        int k = 0;
        boolean idsOk = true;
        for (int slot = 0; slot < 2; slot++) {
            for (int section : FrameProfiler.GPU_SECTIONS) {
                int id = ids.get(k++);
                query[slot][section] = id;
                if (id == 0) {
                    idsOk = false;
                }
            }
        }
        if (!idsOk || Gdx.gl.glGetError() != GL20.GL_NO_ERROR) {
            drainErrors();
            supported = true;
            dispose();
            drainErrors();
            Gdx.app.log("GpuPassTimer", "timer queries unavailable");
        }
    }

    public boolean supported() {
        return supported;
    }

    /** Pull any finished samples, then pick a free slot for this frame. */
    public void beginFrame(FrameProfiler profiler) {
        if (!supported) {
            if (profiler != null) {
                profiler.setGpuEnabled(false);
            }
            write = -1;
            return;
        }
        if (profiler != null) {
            profiler.setGpuEnabled(true);
        }
        harvest(profiler);
        write = -1;
        for (int slot = 0; slot < 2; slot++) {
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
        if (write < 0 || query[write][section] == 0 || open >= 0) {
            return;
        }
        Gdx.gl30.glBeginQuery(GL_TIME_ELAPSED, query[write][section]);
        open = section;
    }

    public void end(int section) {
        if (open != section) {
            return;
        }
        Gdx.gl30.glEndQuery(GL_TIME_ELAPSED);
        issued[write][section] = true;
        open = -1;
    }

    /** Close this frame’s slot. A pass that was not begun stays at 0 ms. */
    public void finishFrame() {
        if (open >= 0 && write >= 0) {
            Gdx.gl30.glEndQuery(GL_TIME_ELAPSED);
            issued[write][open] = true;
            open = -1;
        }
        if (write >= 0) {
            slotLive[write] = true;
            serial[write] = nextSerial++;
            write = -1;
        }
    }

    public void dispose() {
        if (!supported || Gdx.gl30 == null) {
            return;
        }
        IntBuffer ids = BufferUtils.newIntBuffer(FrameProfiler.GPU_SECTIONS.length * 2);
        for (int slot = 0; slot < 2; slot++) {
            for (int section : FrameProfiler.GPU_SECTIONS) {
                int id = query[slot][section];
                if (id != 0) {
                    ids.put(id);
                }
            }
        }
        int n = ids.position();
        if (n > 0) {
            ids.flip();
            Gdx.gl30.glDeleteQueries(n, ids);
        }
        supported = false;
    }

    private void harvest(FrameProfiler profiler) {
        for (int n = 0; n < 2; n++) {
            int slot = oldestLive();
            if (slot < 0 || !ready(slot)) {
                return;
            }
            publish(slot, profiler);
        }
    }

    private int oldestLive() {
        int best = -1;
        for (int slot = 0; slot < 2; slot++) {
            if (!slotLive[slot]) {
                continue;
            }
            if (best < 0 || serial[slot] < serial[best]) {
                best = slot;
            }
        }
        return best;
    }

    private boolean ready(int slot) {
        for (int section : FrameProfiler.GPU_SECTIONS) {
            if (!issued[slot][section]) {
                continue;
            }
            readBuf.position(0);
            readBuf.limit(1);
            Gdx.gl30.glGetQueryObjectuiv(query[slot][section], GL30.GL_QUERY_RESULT_AVAILABLE, readBuf);
            if (readBuf.get(0) == 0) {
                return false;
            }
        }
        return true;
    }

    private void publish(int slot, FrameProfiler profiler) {
        for (int section : FrameProfiler.GPU_SECTIONS) {
            float ms = 0f;
            if (issued[slot][section]) {
                readBuf.position(0);
                readBuf.limit(1);
                Gdx.gl30.glGetQueryObjectuiv(query[slot][section], GL30.GL_QUERY_RESULT, readBuf);
                ms = (readBuf.get(0) & 0xFFFFFFFFL) / 1_000_000f;
                issued[slot][section] = false;
            }
            if (profiler != null) {
                profiler.setGpuMs(section, ms);
            }
        }
        slotLive[slot] = false;
    }

    private static boolean probe() {
        if (Gdx.gl30 == null || Gdx.graphics == null) {
            return false;
        }
        GLVersion ver = Gdx.graphics.getGLVersion();
        if (ver == null || !ver.isVersionEqualToOrHigher(3, 3)) {
            Gdx.app.log("GpuPassTimer", "timer queries need GL 3.3");
            return false;
        }
        IntBuffer one = BufferUtils.newIntBuffer(1);
        Gdx.gl30.glGenQueries(1, one);
        int id = one.get(0);
        if (id == 0) {
            Gdx.app.log("GpuPassTimer", "timer queries unavailable");
            return false;
        }
        drainErrors();
        int err = GL20.GL_NO_ERROR;
        Gdx.gl30.glBeginQuery(GL_TIME_ELAPSED, id);
        err = Gdx.gl.glGetError();
        if (err == GL20.GL_NO_ERROR) {
            Gdx.gl30.glEndQuery(GL_TIME_ELAPSED);
            int endErr = Gdx.gl.glGetError();
            if (endErr != GL20.GL_NO_ERROR) {
                err = endErr;
            }
        }
        one.position(0);
        one.limit(1);
        one.put(0, id);
        one.position(0);
        Gdx.gl30.glDeleteQueries(1, one);
        drainErrors();
        if (err != GL20.GL_NO_ERROR) {
            Gdx.app.log("GpuPassTimer", "timer queries unavailable (" + err + ")");
            return false;
        }
        return true;
    }

    private static void drainErrors() {
        for (int i = 0; i < 8; i++) {
            if (Gdx.gl.glGetError() == GL20.GL_NO_ERROR) {
                return;
            }
        }
    }
}
