package io.github.jvmmw.debug;

import io.github.sosgames.engine.core.FrameProbe;
import io.github.sosgames.engine.core.FrameTimingCore;
import io.github.sosgames.engine.core.SectionProfiler;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.Locale;

/**
 * How long each part of the frame took, plus draw counts, for F3 Dump and
 * the F4 overlay. Wait until n=60 before treating fps as settled.
 * Drawing passes also keep a GPU time when the driver can measure one.
 * The overlay prints that as cpu/gpu milliseconds. The GPU half stays on
 * the latest finished frame that drew the water cameras. Dump also carries
 * pacing counts, update/render pass totals, the worst finished frame since
 * the last load, and JVM GC/heap totals at dump time.
 */
public final class FrameProfiler {
    public static final int WALK_STEP = 0;
    public static final int UPDATE = 1;
    public static final int RTT_REFRACT = 2;
    public static final int RTT_REFLECT = 3;
    public static final int SKY = 4;
    public static final int TERRAIN = 5;
    public static final int OPAQUE = 6;
    public static final int WATER = 7;
    public static final int ALPHA = 8;
    public static final int HUD = 9;
    public static final int FRAME = 10;
    public static final int SECTION_COUNT = 11;
    private static final String[] NAMES = {
        "walkStep", "update", "rttRefract", "rttReflect", "sky", "terrain", "opaque", "water", "alpha", "hud"
    };
    /** Every section name including the frame total. Defined once here and fed to the timing core and the cumulative profiler bridge. */
    private static final String[] SECTION_NAMES = {
        "walkStep", "update", "rttRefract", "rttReflect", "sky", "terrain", "opaque", "water", "alpha", "hud", "frame"
    };
    private final FrameTimingCore core = new FrameTimingCore(SECTION_NAMES, FRAME);

    public FrameProfiler() {
        FrameProbe.bind(core);
    }
    /** Passes that submit draws. GPU times line up with these CPU sections. */
    public static final int[] GPU_SECTIONS = {
        RTT_REFRACT, RTT_REFLECT, SKY, TERRAIN, OPAQUE, WATER, ALPHA
    };


    private int draws;
    private int tris;
    private int drawsTerrain;
    private int drawsOpaque;
    private int drawsAlpha;
    private int drawsRtt;
    private int drawsCulled;
    private int trisTerrain;
    private int trisOpaque;
    private int trisAlpha;
    private int trisFar;
    private int trisRtt;
    private int drawsGroundcover;
    private int trisGroundcover;
    private int drawsBatches;
    private int coveredSkipped;
    private int culledFrustum;
    private int culledFeature;
    private int culledHorizon;
    private int culledChunks;
    private boolean rtt;

    public int lastDraws;
    public int lastTris;
    public int lastDrawsTerrain;
    public int lastDrawsOpaque;
    public int lastDrawsAlpha;
    public int lastDrawsRtt;
    public int lastDrawsCulled;
    public int lastTrisTerrain;
    public int lastTrisOpaque;
    public int lastTrisAlpha;
    public int lastTrisFar;
    public int lastTrisRtt;
    public int lastGroundcoverDraws;
    public int lastGroundcoverTris;
    public int lastBatchDraws;
    public int lastCoveredSkipped;
    public int lastCulledFrustum;
    public int lastCulledFeature;
    public int lastCulledHorizon;
    public int lastCulledChunks;
    /** 95th percentile frame time over the sample window, milliseconds. */
    public float frameP95Ms;
    /** Slowest finished frame since {@link #resetWindow}, milliseconds. */
    public float worstFrameMs;
    public int meshes;
    public int placed;
    public int npc;
    public int crea;
    public int lights;
    public int landTiles;
    public int groundcoverInstances;
    public int groundcoverChunks;
    public int texGpu;
    public int nifGpu;
    public float fps;
    public float frameMs;
    public float frameMaxMs;
    public float walkParseMs;
    public float walkGpuMs;
    public float walkSwapMs;
    public boolean hadWalk;
    private final float[] gpuMs = new float[SECTION_COUNT];
    private boolean gpuOn;
    /** True once a finished frame drew the refraction and reflection passes. */
    private boolean gpuWaterFrame;

    public void beginFrame() {
        core.beginFrame();
        draws = 0;
        tris = 0;
        drawsTerrain = 0;
        drawsOpaque = 0;
        drawsAlpha = 0;
        drawsRtt = 0;
        drawsCulled = 0;
        trisTerrain = 0;
        trisOpaque = 0;
        trisAlpha = 0;
        trisFar = 0;
        trisRtt = 0;
        drawsGroundcover = 0;
        trisGroundcover = 0;
        drawsBatches = 0;
        coveredSkipped = 0;
        culledFrustum = 0;
        culledFeature = 0;
        culledHorizon = 0;
        culledChunks = 0;
        rtt = false;
        PerfTrace.beginFrame();
    }

    public void endFrame() {
        core.endFrame();
        syncTimingFields();
        lastDraws = draws;
        lastTris = tris;
        lastDrawsTerrain = drawsTerrain;
        lastDrawsOpaque = drawsOpaque;
        lastDrawsAlpha = drawsAlpha;
        lastDrawsRtt = drawsRtt;
        lastDrawsCulled = drawsCulled;
        lastTrisTerrain = trisTerrain;
        lastTrisOpaque = trisOpaque;
        lastTrisAlpha = trisAlpha;
        lastTrisFar = trisFar;
        lastTrisRtt = trisRtt;
        lastGroundcoverDraws = drawsGroundcover;
        lastGroundcoverTris = trisGroundcover;
        lastBatchDraws = drawsBatches;
        lastCoveredSkipped = coveredSkipped;
        lastCulledFrustum = culledFrustum;
        lastCulledFeature = culledFeature;
        lastCulledHorizon = culledHorizon;
        lastCulledChunks = culledChunks;
        for (int i = 0; i < NAMES.length; i++) {
            PerfTrace.add(NAMES[i], core.lastSectionNs(i));
        }
        PerfTrace.sealFrame();
        // After the frame clock is stored, so the overlay and Dump text do not change.
        SectionProfiler profiler = SectionProfiler.shared();
        for (int i = 0; i < NAMES.length; i++) {
            profiler.record(NAMES[i], core.lastSectionNs(i));
        }
        profiler.record("frame", core.lastSectionNs(FRAME));
    }

    /** Forget the loading-screen samples and show 60 fps until real frames replace them. */
    public void resetWindow() {
        core.resetWindow();
        syncTimingFields();
    }

    private void syncTimingFields() {
        fps = core.fps();
        frameMs = core.frameMs();
        frameMaxMs = core.frameMaxMs();
        frameP95Ms = core.frameP95Ms();
        worstFrameMs = core.worstFrameMs();
    }

    public void begin(int section) {
        core.begin(section);
    }

    public void end(int section) {
        core.end(section);
    }

    public void setRtt(boolean drawingRtt) {
        rtt = drawingRtt;
    }

    /** {@code meshPass}: 1 terrain, 0 opaque, 2 alpha, {@code -1} water surface. */
    public void addDraw(int meshPass, int indexCount, boolean farChunk) {
        int triangles = indexCount / 3;
        if (rtt) {
            drawsRtt++;
            trisRtt += triangles;
            return;
        }
        draws++;
        tris += triangles;
        if (farChunk) {
            trisFar += triangles;
        }
        if (meshPass == 1) {
            drawsTerrain++;
            trisTerrain += triangles;
        } else if (meshPass == 2) {
            drawsAlpha++;
            trisAlpha += triangles;
        } else if (meshPass == 0) {
            drawsOpaque++;
            trisOpaque += triangles;
        }
    }

    /** One merged groundcover draw; RTT draws keep their own counters only. */
    public void addGroundcoverDraw(int indexCount) {
        if (!rtt) {
            drawsGroundcover++;
            trisGroundcover += indexCount / 3;
        }
    }

    /** One placed-static instanced batch draw (main pass only). */
    public void addBatchDraw() {
        if (!rtt) {
            drawsBatches++;
        }
    }

    /** One covered instance skipped in main collect (drawn by its batch instead). */
    public void addCoveredSkip() {
        if (!rtt) {
            coveredSkipped++;
        }
    }

    public void addCulled() {
        drawsCulled++;
    }

    /** Bulk adders for parallel collect workers (merged on the frame thread). */
    public void addCulledCount(int n) {
        drawsCulled += n;
    }

    public void addCulledFrustumCount(int n) {
        culledFrustum += n;
    }

    public void addCulledFeatureCount(int n) {
        culledFeature += n;
    }

    public void addCulledHorizonCount(int n) {
        culledHorizon += n;
    }

    public void addCulledChunkCount(int n) {
        culledChunks += n;
    }

    public void addCoveredSkipCount(int n) {
        if (!rtt) {
            coveredSkipped += n;
        }
    }

    /** Mesh culled by the camera frustum. */
    public void addCulledFrustum() {
        culledFrustum++;
    }

    /** Mesh culled as sub-pixel or beyond view distance. */
    public void addCulledFeature() {
        culledFeature++;
    }

    /** Mesh culled by the terrain horizon test. */
    public void addCulledHorizon() {
        culledHorizon++;
    }

    /** Whole chunk culled before its meshes were tested (not counted in drawsCulled). */
    public void addCulledChunk() {
        culledChunks++;
    }

    public void addWalkGpuNs(long nanos) {
        walkGpuMs += nanos / 1_000_000f;
        hadWalk = true;
    }

    public void setWalkParseNs(long nanos) {
        walkParseMs = nanos / 1_000_000f;
        hadWalk = true;
    }

    public void setWalkSwapNs(long nanos) {
        walkSwapMs = nanos / 1_000_000f;
        hadWalk = true;
    }

    public void resetWalk() {
        walkParseMs = 0f;
        walkGpuMs = 0f;
        walkSwapMs = 0f;
    }

    public float sectionMs(int section) {
        return core.sectionMs(section);
    }

    /** Latest finished GPU sample for a drawing pass, in milliseconds. */
    public void setGpuMs(int section, float ms) {
        gpuMs[section] = ms;
    }

    public void setGpuEnabled(boolean on) {
        gpuOn = on;
    }

    /** The gpu line is from a frame that drew the water cameras. */
    public void setGpuWaterFrame(boolean water) {
        gpuWaterFrame = water;
    }

    public String fattestName() {
        return NAMES[fattestIndex()];
    }

    /**
     * One row per section for the debug window Profiler tab:
     * name, latest CPU ms, and GPU ms when timers are on. Cold
     * path read at refresh time only, never per frame.
     */
    public java.util.List<String> profilerRows() {
        java.util.List<String> rows = new java.util.ArrayList<>();
        rows.add(String.format(Locale.US, "fps %.1f frame %.1fms draws %d",
            fps, sectionMs(FRAME), lastDraws));
        for (int i = 0; i < NAMES.length; i++) {
            if (gpuOn) {
                rows.add(String.format(Locale.US, "%s cpu %.2f gpu %.2f", NAMES[i], sectionMs(i), gpuMs[i]));
            } else {
                rows.add(String.format(Locale.US, "%s cpu %.2f", NAMES[i], sectionMs(i)));
            }
        }
        return rows;
    }

    public String hudText() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "%.0f fps  %.1f ms  max %.1f  n=%d%n",
            fps, frameMs, frameMaxMs, core.sampleCount()));
        sb.append("draws ").append(lastDraws).append("  rtt ").append(lastDrawsRtt)
            .append("  cull ").append(lastDrawsCulled).append('\n');
        sb.append("tex ").append(texGpu).append("  nif ").append(nifGpu).append('\n');
        sb.append("fat ").append(fattestName()).append(' ')
            .append(String.format(Locale.US, "%.1f", sectionMs(fattestIndex())));
        if (gpuOn) {
            sb.append('\n').append(gpuPair(RTT_REFRACT, "refract"))
                .append("  ").append(gpuPair(RTT_REFLECT, "reflect"));
            sb.append('\n').append(gpuPair(SKY, "sky"))
                .append("  ").append(gpuPair(TERRAIN, "terrain"))
                .append("  ").append(gpuPair(OPAQUE, "opaque"));
            sb.append('\n').append(gpuPair(WATER, "water"))
                .append("  ").append(gpuPair(ALPHA, "alpha"));
        }
        String slow = PerfTrace.hudLine();
        if (!slow.isEmpty()) {
            sb.append('\n').append(slow);
        }
        if (hadWalk) {
            sb.append('\n').append(String.format(Locale.US, "walk gpu %.0f  parse %.0f  swap %.0f",
                walkGpuMs, walkParseMs, walkSwapMs));
        }
        return sb.toString();
    }

    public void appendDump(StringBuilder sb) {
        sb.append(String.format(Locale.US, "fps=%.1f frameMs=%.1f frameMaxMs=%.1f frameP95Ms=%.1f fpsSamples=%d frameLastMs=%.1f frameMedMs=%.1f hitches33=%d%n",
            fps, frameMs, frameMaxMs, frameP95Ms, core.sampleCount(), sectionMs(FRAME), frameMedianMs(), hitchCount33()));
        sb.append("ms");
        for (int i = 0; i < NAMES.length; i++) {
            if (i > 0) {
                sb.append(" ms");
            }
            sb.append('.').append(NAMES[i]).append('=').append(String.format(Locale.US, "%.1f", sectionMs(i)));
        }
        sb.append('\n');
        float passUpdate = sectionMs(WALK_STEP) + sectionMs(UPDATE);
        float passRender = 0f;
        for (int section : GPU_SECTIONS) {
            passRender += sectionMs(section);
        }
        float passHud = sectionMs(HUD);
        float passUntimed = sectionMs(FRAME) - (passUpdate + passRender + passHud);
        if (passUntimed < 0f) {
            passUntimed = 0f;
        }
        sb.append(String.format(Locale.US, "passUpdateMs=%.1f passRenderMs=%.1f passHudMs=%.1f passUntimedMs=%.1f%n",
            passUpdate, passRender, passHud, passUntimed));
        sb.append("worstFrameMs=").append(String.format(Locale.US, "%.1f", worstFrameMs));
        for (int i = 0; i < NAMES.length; i++) {
            sb.append(" worst.").append(NAMES[i]).append('=')
                .append(String.format(Locale.US, "%.1f", core.worstSectionMs(i)));
        }
        sb.append('\n');
        if (gpuOn) {
            sb.append("gpu");
            boolean firstGpu = true;
            for (int section : GPU_SECTIONS) {
                if (!firstGpu) {
                    sb.append(" gpu");
                }
                firstGpu = false;
                sb.append('.').append(NAMES[section]).append('=')
                    .append(String.format(Locale.US, "%.1f", gpuMs[section]));
            }
            sb.append(" gpu.water=").append(gpuWaterFrame ? 1 : 0);
            float gpuTotal = 0f;
            for (int section : GPU_SECTIONS) {
                gpuTotal += gpuMs[section];
            }
            sb.append(" gpuTotalMs=").append(String.format(Locale.US, "%.1f", gpuTotal));
            sb.append('\n');
        } else {
            sb.append("gpu=off\n");
        }
        sb.append("draws=").append(lastDraws)
            .append(" tris=").append(lastTris)
            .append(" draws.terrain=").append(lastDrawsTerrain)
            .append(" draws.opaque=").append(lastDrawsOpaque)
            .append(" draws.alpha=").append(lastDrawsAlpha)
            .append(" draws.rtt=").append(lastDrawsRtt)
            .append(" drawsCulled=").append(lastDrawsCulled)
            .append(" instanced=").append(lastBatchDraws)
            .append(" covered=").append(lastCoveredSkipped)
            .append('\n');
        sb.append("tris.terrain=").append(lastTrisTerrain)
            .append(" tris.opaque=").append(lastTrisOpaque)
            .append(" tris.alpha=").append(lastTrisAlpha)
            .append(" tris.far=").append(lastTrisFar)
            .append(" tris.rtt=").append(lastTrisRtt)
            .append(" culled.frustum=").append(lastCulledFrustum)
            .append(" culled.feature=").append(lastCulledFeature)
            .append(" culled.horizon=").append(lastCulledHorizon)
            .append(" culled.chunks=").append(lastCulledChunks)
            .append('\n');
        sb.append("meshes=").append(meshes)
            .append(" placed=").append(placed)
            .append(" npc=").append(npc)
            .append(" crea=").append(crea)
            .append(" lights=").append(lights)
            .append(" landTiles=").append(landTiles)
            .append(" groundcover=").append(groundcoverInstances)
            .append(" groundcoverChunks=").append(groundcoverChunks)
            .append(" texGpu=").append(texGpu)
            .append(" nifGpu=").append(nifGpu)
            .append('\n');
        if (hadWalk) {
            sb.append(String.format(Locale.US, "walkParseMs=%.0f walkGpuMs=%.0f walkSwapMs=%.0f%n",
                walkParseMs, walkGpuMs, walkSwapMs));
        }
        PerfTrace.appendDump(sb);
        appendJvmDump(sb);
    }

    /** Window frames over 33 ms. Cold scan of the ring; no per-frame cost. */
    private int hitchCount33() {
        return core.hitchCount33();
    }

    /** Median window frame, milliseconds. Cold sort into the reused scratch. */
    private float frameMedianMs() {
        return core.medianMs();
    }

    /** JVM GC totals and heap at dump time. MXBeans are read here only, never per frame. */
    private static void appendJvmDump(StringBuilder sb) {
        long collections = 0L;
        long gcTimeMs = 0L;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            long count = gc.getCollectionCount();
            long time = gc.getCollectionTime();
            if (count > 0L) {
                collections += count;
            }
            if (time > 0L) {
                gcTimeMs += time;
            }
        }
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        sb.append("jvmGcColl=").append(collections)
            .append(" jvmGcTimeMs=").append(gcTimeMs)
            .append(" jvmHeapUsedMB=").append(String.format(Locale.US, "%.1f", heap.getUsed() / 1048576.0))
            .append(" jvmHeapMaxMB=");
        long heapMax = heap.getMax();
        if (heapMax < 0L) {
            sb.append("-1");
        } else {
            sb.append(String.format(Locale.US, "%.1f", heapMax / 1048576.0));
        }
        sb.append('\n');
    }

    private String gpuPair(int section, String name) {
        return name + String.format(Locale.US, " %.1f/%.1f", sectionMs(section), gpuMs[section]);
    }

    private int fattestIndex() {
        return core.fattestIndex();
    }
}
