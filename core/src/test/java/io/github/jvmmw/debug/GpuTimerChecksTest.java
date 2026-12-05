package io.github.jvmmw.debug;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which headless commands turn gpuTimers on. The test task itself does not. */
class GpuTimerChecksTest {
    @Test
    void gpuTimersDefaultIsOff() {
        assertFalse(DebugVars.gpuTimers);
    }

    @Test
    void glTimersAndProfileSectionsTurnTheFlagOn() {
        assertEquals("true", GpuTimerChecks.systemProperty("engine gl.timers", null, null));
        assertEquals("true", GpuTimerChecks.systemProperty("engine profile.sections", null, null));
    }

    @Test
    void otherCommandsLeaveTheFlagUnset() {
        assertNull(GpuTimerChecks.systemProperty("engine debug.vars", null, null));
        assertNull(GpuTimerChecks.systemProperty("engine help", null, null));
        assertNull(GpuTimerChecks.systemProperty("nif meshes/x.nif", null, null));
        assertNull(GpuTimerChecks.systemProperty("", null, null));
    }

    @Test
    void callerPropertyAndEnvAreKept() {
        assertEquals("false", GpuTimerChecks.systemProperty("engine gl.timers", "false", null));
        assertEquals("0", GpuTimerChecks.systemProperty("engine profile.sections", " 0 ", null));
        assertNull(GpuTimerChecks.systemProperty("engine gl.timers", null, "0"));
        assertNull(GpuTimerChecks.systemProperty("engine gl.timers", "false", "1"));
        assertFalse(GpuTimerChecks.wantsTimers("engine debug.vars"));
        assertTrue(GpuTimerChecks.wantsTimers("gl.timers"));
    }
}
