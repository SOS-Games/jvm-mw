package io.github.jvmmw.debug;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bucket counters behind the F3 breakdown lines. No GL. */
class FrameProfilerTest {
    @Test
    void bucketsSplitTrianglesDrawsAndCulls() {
        FrameProfiler profiler = new FrameProfiler();
        profiler.beginFrame();
        profiler.addDraw(1, 300, false);
        profiler.addDraw(0, 600, true);
        profiler.addDraw(2, 90, false);
        profiler.addDraw(0, 30, false);
        profiler.setRtt(true);
        profiler.addDraw(0, 300, false);
        profiler.setRtt(false);
        profiler.addCulled();
        profiler.addCulledFrustum();
        profiler.addCulledHorizon();
        profiler.addCulledChunk();
        profiler.endFrame();

        assertEquals(4, profiler.lastDraws);
        assertEquals(1, profiler.lastDrawsRtt);
        assertEquals(100, profiler.lastTrisTerrain);
        assertEquals(210, profiler.lastTrisOpaque);
        assertEquals(30, profiler.lastTrisAlpha);
        assertEquals(200, profiler.lastTrisFar);
        assertEquals(100, profiler.lastTrisRtt);
        assertEquals(1, profiler.lastDrawsCulled);
        assertEquals(1, profiler.lastCulledFrustum);
        assertEquals(1, profiler.lastCulledHorizon);
        assertEquals(1, profiler.lastCulledChunks);
        assertEquals(0, profiler.lastCulledFeature);
        // One real frame elapsed; p95 is that frame's time and never negative.
        assertTrue(profiler.frameP95Ms >= 0f);
        assertTrue(profiler.frameP95Ms <= profiler.frameMaxMs + 0.001f);
    }

    @Test
    void dumpShowsPacingPassTotalsWorstAndJvm() throws InterruptedException {
        FrameProfiler profiler = new FrameProfiler();
        StringBuilder fresh = new StringBuilder();
        profiler.appendDump(fresh);
        assertTrue(fresh.toString().contains("frameMedMs=0.0"));
        assertTrue(fresh.toString().contains("hitches33=0"));
        assertTrue(fresh.toString().contains("worstFrameMs=0.0"));

        profiler.setGpuEnabled(true);
        profiler.setGpuMs(FrameProfiler.SKY, 1.5f);
        profiler.beginFrame();
        profiler.begin(FrameProfiler.UPDATE);
        Thread.sleep(50L);
        profiler.end(FrameProfiler.UPDATE);
        profiler.endFrame();

        assertTrue(profiler.worstFrameMs >= 40f);
        assertTrue(profiler.sectionMs(FrameProfiler.UPDATE) >= 40f);
        StringBuilder slow = new StringBuilder();
        profiler.appendDump(slow);
        String slowText = slow.toString();
        assertTrue(slowText.contains("hitches33=1"));
        assertTrue(slowText.contains("frameLastMs="));
        assertTrue(slowText.contains("passUpdateMs="));
        assertTrue(slowText.contains("passRenderMs="));
        assertTrue(slowText.contains("worst.update="));
        assertTrue(slowText.contains("gpuTotalMs=1.5"));
        assertTrue(slowText.contains("jvmGcColl="));
        assertTrue(slowText.contains("jvmHeapUsedMB="));

        profiler.resetWindow();
        assertEquals(0f, profiler.worstFrameMs);
        profiler.beginFrame();
        profiler.endFrame();
        StringBuilder settled = new StringBuilder();
        profiler.appendDump(settled);
        assertTrue(settled.toString().contains("frameMedMs=16.7"));
        assertTrue(settled.toString().contains("hitches33=0"));
        assertTrue(profiler.worstFrameMs > 0f);
    }

    // Batch next25 Slice 4 append. Parent wiring under test
    // (post-edit API, failure until it lands is expected):
    // FrameProfiler.groundcoverInstances / groundcoverChunks fields
    // beside landTiles, appended on the appendDump meshes line after
    // landTiles=. Loaded-count semantics (fillSceneCounts), not
    // beginFrame/endFrame last* counters. This file lives in debug/
    // (contract Slice 4 Tests says render/; re-located by content).
    @Test
    void dumpShowsGroundcoverCounts() {
        FrameProfiler profiler = new FrameProfiler();
        StringBuilder fresh = new StringBuilder();
        profiler.appendDump(fresh);
        assertTrue(fresh.toString().contains("groundcover=0 groundcoverChunks=0"),
            fresh.toString());

        profiler.groundcoverInstances = 123;
        profiler.groundcoverChunks = 4;
        StringBuilder loaded = new StringBuilder();
        profiler.appendDump(loaded);
        assertTrue(loaded.toString().contains("groundcover=123 groundcoverChunks=4"),
            loaded.toString());
    }

    @Test
    void profilerRowsNameEverySection() {
        FrameProfiler profiler = new FrameProfiler();
        profiler.beginFrame();
        profiler.endFrame();
        java.util.List<String> rows = profiler.profilerRows();
        assertEquals(11, rows.size());
        assertTrue(rows.get(0).contains("fps"), rows.toString());
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("update cpu")), rows.toString());
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("hud cpu")), rows.toString());
    }
}
