package io.github.jvmmw.debug;

import io.github.sosgames.engine.core.SectionProfiler;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.Arrays;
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
    private static final int WINDOW = 60;
    private static final String[] NAMES = {
        "walkStep", "update", "rttRefract", "rttReflect", "sky", "terrain", "opaque", "water", "alpha", "hud"
    };
    /** Passes that submit draws. GPU times line up with these CPU sections. */
    public static final int[] GPU_SECTIONS = {
        RTT_REFRACT, RTT_REFLECT, SKY, TERRAIN, OPAQUE, WATER, ALPHA
    };

    private final long[] sectionStart = new long[SECTION_COUNT];
    private final long[] sectionNs = new long[SECTION_COUNT];
    private final long[] lastSectionNs = new long[SECTION_COUNT];
    private final float[] frameHist = new float[WINDOW];
    private int histIndex;
    private int histCount;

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
    public int lastCulledFrustum;
    public int lastCulledFeature;
    public int lastCulledHorizon;
    public int lastCulledChunks;
    /** 95th percentile frame time over the sample window, milliseconds. */
    public float frameP95Ms;
    private final float[] histScratch = new float[WINDOW];
    /** Slowest finished frame since {@link #resetWindow}, milliseconds. */
    public float worstFrameMs;
    private final float[] worstSectionMs = new float[SECTION_COUNT];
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
        Arrays.fill(sectionNs, 0L);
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
        culledFrustum = 0;
        culledFeature = 0;
        culledHorizon = 0;
        culledChunks = 0;
        rtt = false;
        PerfTrace.beginFrame();
        begin(FRAME);
    }

    public void endFrame() {
        end(FRAME);
        System.arraycopy(sectionNs, 0, lastSectionNs, 0, SECTION_COUNT);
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
        lastCulledFrustum = culledFrustum;
        lastCulledFeature = culledFeature;
        lastCulledHorizon = culledHorizon;
        lastCulledChunks = culledChunks;
        float nowMs = sectionNs[FRAME] / 1_000_000f;
        if (nowMs > worstFrameMs) {
            worstFrameMs = nowMs;
            for (int i = 0; i < SECTION_COUNT; i++) {
                worstSectionMs[i] = sectionNs[i] / 1_000_000f;
            }
        }
        frameHist[histIndex] = nowMs;
        histIndex = (histIndex + 1) % WINDOW;
        if (histCount < WINDOW) {
            histCount++;
        }
        float sum = 0f;
        float max = 0f;
        for (int i = 0; i < histCount; i++) {
            sum += frameHist[i];
            if (frameHist[i] > max) {
                max = frameHist[i];
            }
        }
        frameMs = sum / histCount;
        frameMaxMs = max;
        fps = frameMs > 0.01f ? 1000f / frameMs : 0f;
        System.arraycopy(frameHist, 0, histScratch, 0, histCount);
        Arrays.sort(histScratch, 0, histCount);
        frameP95Ms = histScratch[Math.min(histCount - 1, (int) (histCount * 0.95f))];
        for (int i = 0; i < NAMES.length; i++) {
            PerfTrace.add(NAMES[i], lastSectionNs[i]);
        }
        PerfTrace.sealFrame();
        // After the frame clock is stored, so the overlay and Dump text do not change.
        SectionProfiler profiler = SectionProfiler.shared();
        for (int i = 0; i < NAMES.length; i++) {
            profiler.record(NAMES[i], sectionNs[i]);
        }
        profiler.record("frame", sectionNs[FRAME]);
    }

    /** Forget the loading-screen samples and show 60 fps until real frames replace them. */
    public void resetWindow() {
        float frame = 1000f / 60f;
        for (int i = 0; i < WINDOW; i++) {
            frameHist[i] = frame;
        }
        histCount = WINDOW;
        histIndex = 0;
        frameMs = frame;
        frameMaxMs = frame;
        fps = 60f;
        worstFrameMs = 0f;
        Arrays.fill(worstSectionMs, 0f);
    }

    public void begin(int section) {
        sectionStart[section] = System.nanoTime();
    }

    public void end(int section) {
        sectionNs[section] += System.nanoTime() - sectionStart[section];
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

    public void addCulled() {
        drawsCulled++;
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
        return lastSectionNs[section] / 1_000_000f;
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

    public String hudText() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "%.0f fps  %.1f ms  max %.1f  n=%d%n",
            fps, frameMs, frameMaxMs, histCount));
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
            fps, frameMs, frameMaxMs, frameP95Ms, histCount, sectionMs(FRAME), frameMedianMs(), hitchCount33()));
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
                .append(String.format(Locale.US, "%.1f", worstSectionMs[i]));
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
        int hitches = 0;
        for (int i = 0; i < histCount; i++) {
            if (frameHist[i] > 33.0f) {
                hitches++;
            }
        }
        return hitches;
    }

    /** Median window frame, milliseconds. Cold sort into the reused scratch. */
    private float frameMedianMs() {
        if (histCount == 0) {
            return 0f;
        }
        System.arraycopy(frameHist, 0, histScratch, 0, histCount);
        Arrays.sort(histScratch, 0, histCount);
        int mid = histCount / 2;
        if ((histCount & 1) == 1) {
            return histScratch[mid];
        }
        return (histScratch[mid - 1] + histScratch[mid]) * 0.5f;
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
        int best = UPDATE;
        long bestNs = -1L;
        for (int i = 0; i < NAMES.length; i++) {
            if (lastSectionNs[i] > bestNs) {
                bestNs = lastSectionNs[i];
                best = i;
            }
        }
        return best;
    }
}
