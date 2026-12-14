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
}
