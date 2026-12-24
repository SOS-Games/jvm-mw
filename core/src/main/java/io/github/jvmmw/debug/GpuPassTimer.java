package io.github.jvmmw.debug;

import io.github.sosgames.engine.gl.GpuPassTimerHost;

/**
 * Adapter from FrameProfiler sections to the engine-gl pass
 * timer host. Off unless debug.gpuTimers is set, because a
 * timer query around the first pass was stalling the CPU in
 * Seyda Neen. The host is constructed lazily by the renderer
 * on the first enabled frame, so with timers off nothing
 * binds for gl.timers and no queries allocate.
 */
public final class GpuPassTimer {

    private static final String[] LABELS = {
        "rttRefract", "rttReflect", "sky", "terrain", "opaque", "water", "alpha"
    };

    private FrameProfiler profiler;
    private final GpuPassTimerHost host = new GpuPassTimerHost(
            LABELS, 0, new GpuPassTimerHost.Listener() {
                @Override
                public void onGpuMs(int section, float ms) {
                    if (profiler != null) {
                        profiler.setGpuMs(hostSection(section), ms);
                    }
                }

                @Override
                public void onGpuWaterFrame(boolean water) {
                    if (profiler != null) {
                        profiler.setGpuWaterFrame(water);
                    }
                }

                @Override
                public void onEnabled(boolean on) {
                    if (profiler != null) {
                        profiler.setGpuEnabled(on);
                    }
                }
            });

    public void beginFrame(FrameProfiler profiler) {
        this.profiler = profiler;
        host.beginFrame(DebugVars.gpuTimers);
    }

    public void begin(int section) {
        if (!DebugVars.gpuTimers) {
            return;
        }
        int hostSection = hostSectionOf(section);
        if (hostSection >= 0) {
            host.begin(hostSection);
        }
    }

    public void end(int section) {
        int hostSection = hostSectionOf(section);
        if (hostSection >= 0) {
            host.end(hostSection);
        }
    }

    /** Close this frame's slot. A pass that was not stamped stays at 0 ms. */
    public void finishFrame() {
        host.finishFrame();
    }

    public void dispose() {
        host.dispose();
    }

    private static int hostSection(int section) {
        return FrameProfiler.GPU_SECTIONS[section];
    }

    private static int hostSectionOf(int section) {
        for (int i = 0; i < FrameProfiler.GPU_SECTIONS.length; i++) {
            if (FrameProfiler.GPU_SECTIONS[i] == section) {
                return i;
            }
        }
        return -1;
    }
}
