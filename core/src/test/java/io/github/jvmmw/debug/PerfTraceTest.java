package io.github.jvmmw.debug;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PerfTraceTest {

    private static String dump() {
        StringBuilder sb = new StringBuilder();
        PerfTrace.appendDump(sb);
        return sb.toString();
    }

    @Test
    void frameAddSealsIntoTraceFrame() {
        PerfTrace.beginFrame();
        PerfTrace.add("poolFrame", 2_000_000L);
        PerfTrace.add("poolFrame", 1_000_000L);
        PerfTrace.sealFrame();
        assertTrue(dump().contains("traceFrame poolFrame=3"), dump());
    }

    @Test
    void slowSpanStaysVisible() {
        PerfTrace.add("poolSlow", 60_000_000L);
        assertTrue(PerfTrace.hudLine().contains("poolSlow 60ms"), PerfTrace.hudLine());
        String dump = dump();
        assertTrue(dump.contains("traceMax"), dump);
        assertTrue(dump.contains("poolSlow=60"), dump);
        assertTrue(dump.contains("traceSlow"), dump);
    }

    @Test
    void loadSumsCoverLoadKeys() {
        PerfTrace.beginLoad("poolcell");
        PerfTrace.add("load.parse", 1_000_000L);
        PerfTrace.add("load.land", 2_000_000L);
        PerfTrace.finishLoad();
        String dump = dump();
        assertTrue(dump.contains("traceLoad poolcell"), dump);
        assertTrue(dump.contains("sum=3"), dump);
    }

    @Test
    void pooledSpansNestAndSurviveImbalance() {
        PerfTrace.begin("poolOuter");
        PerfTrace.detail("note");
        PerfTrace.begin("poolInner");
        PerfTrace.end();
        PerfTrace.end();
        PerfTrace.end();
        PerfTrace.begin("poolOuterAgain");
        PerfTrace.end();
    }
}
