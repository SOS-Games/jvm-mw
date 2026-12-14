package io.github.jvmmw.debug;

import io.github.sosgames.engine.console.Json;
import io.github.sosgames.engine.gl.GlProbe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless engine console. No window and no GL context. */
class EngineConsoleTest {
    @Test
    void helpListsTheWiredCommands() {
        Json.Obj data = exec("help");
        Json.Arr commands = data.arr("commands");
        assertTrue(names(commands).contains("help"));
        assertTrue(names(commands).contains("engine.info"));
        assertTrue(names(commands).contains("debug.vars"));
        assertTrue(names(commands).contains("gl.timers"));
        assertTrue(names(commands).contains("profile.sections"));
        assertTrue(names(commands).contains("physics.stats"));
        assertTrue(names(commands).contains("physics.bodies"));
        assertTrue(names(commands).contains("physics.raycast"));
        assertTrue(names(commands).contains("render.passes"));
    }

    @Test
    void renderPassesReportsTheFrameOrderHeadless() {
        Json.Obj data = exec("render.passes");
        assertTrue(data.bool("bound"));
        assertEquals(10, data.lng("count"));
        Json.Arr passes = data.arr("passes");
        assertEquals("shadow", ((Json.Obj) passes.get(0)).str("name"));
        assertEquals("reflection-sky", ((Json.Obj) passes.get(1)).str("name"));
        assertEquals("terrain", ((Json.Obj) passes.get(5)).str("name"));
        assertEquals("water", ((Json.Obj) passes.get(8)).str("name"));
        assertEquals("alpha", ((Json.Obj) passes.get(9)).str("name"));
        // No viewer frame ran in this process, so no pass has selected items.
        assertEquals(0, ((Json.Obj) passes.get(6)).lng("items"));
    }

    @Test
    void engineInfoNamesTheEngine() {
        Json.Obj data = exec("engine.info");
        assertEquals("jvm-engine", data.str("name"));
        assertEquals("0.1.0", data.str("version"));
        assertFalse(data.str("gdx").isBlank());
    }

    @Test
    void debugVarsKeepViewerNamesAndGpuTimersRoundTrips() {
        Json.Arr vars = exec("debug.vars").arr("vars");
        assertTrue(names(vars).contains("wanderSpeed"));
        assertTrue(names(vars).contains("gpuTimers"));
        boolean before = DebugVars.gpuTimers;
        io.github.sosgames.engine.core.DebugVars shared = io.github.sosgames.engine.core.DebugVars.shared();
        try {
            shared.set("gpuTimers", before ? "0" : "1");
            assertEquals(!before, DebugVars.gpuTimers);
            assertThrows(IllegalStateException.class, () -> shared.set("wanderSpeed", "1"));
        } finally {
            shared.set("gpuTimers", before ? "1" : "0");
        }
        assertEquals(before, DebugVars.gpuTimers);
    }

    @Test
    void exteriorViewDistanceClampsAndIgnoresBadValues() {
        io.github.sosgames.engine.core.DebugVars shared = io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.exteriorViewDistance;
        try {
            shared.set("exteriorViewDistance", "40960");
            assertEquals(40960f, DebugVars.exteriorViewDistance);
            shared.set("exteriorViewDistance", "999999");
            assertEquals(163840f, DebugVars.exteriorViewDistance);
            shared.set("exteriorViewDistance", "1");
            assertEquals(4096f, DebugVars.exteriorViewDistance);
            shared.set("exteriorViewDistance", "junk");
            assertEquals(4096f, DebugVars.exteriorViewDistance);
        } finally {
            shared.set("exteriorViewDistance", Float.toString(before));
        }
        assertEquals(before, DebugVars.exteriorViewDistance);
    }

    @Test
    void timersUnboundUntilAPassTimerExists() {
        withGpuTimersOn(() -> {
            GlProbe.bind(null);
            Json.Obj data = exec("gl.timers");
            assertFalse(data.bool("bound"));
            assertEquals(0, data.lng("capacity"));
            assertEquals(0, data.lng("dropped"));
        });
    }

    @Test
    void passTimerBindsTheRingWithoutGl() {
        withGpuTimersOn(() -> {
            GpuPassTimer timer = new GpuPassTimer();
            FrameProfiler profiler = new FrameProfiler();
            try {
                Json.Obj data = exec("gl.timers");
                assertTrue(data.bool("bound"));
                assertTrue(data.lng("capacity") > 0);
                assertEquals(0, data.lng("occupied"));
                timer.beginFrame(profiler);
                timer.begin(FrameProfiler.SKY);
                timer.end(FrameProfiler.SKY);
                timer.finishFrame();
            } finally {
                timer.dispose();
            }
            assertFalse(exec("gl.timers").bool("bound"));
        });
    }

    @Test
    void cliHelpStillListsNifAndEngine() {
        String help = DebugCli.help();
        assertTrue(help.contains("nif"));
        assertTrue(help.contains("engine gl.timers"));
        assertTrue(help.contains("profile.sections"));
    }

    @Test
    void physicsStatsStayUnboundWithoutAWorld() {
        Json.Obj data = exec("physics.stats");
        assertFalse(data.bool("bound"));
        assertEquals(0, data.lng("bodies"));
    }

    @Test
    void profileSectionsPrintsTheSharedProfiler() {
        withGpuTimersOn(() -> {
            Json.Obj data = exec("profile.sections");
            assertEquals(0, data.lng("depth"));
            assertTrue(data.has("sections"));
        });
    }

    /** Timer checks opt in. The value they found is put back, including when the process default is off. */
    private static void withGpuTimersOn(Runnable body) {
        boolean before = DebugVars.gpuTimers;
        io.github.sosgames.engine.core.DebugVars.shared().set("gpuTimers", "1");
        try {
            assertTrue(DebugVars.gpuTimers);
            body.run();
        } finally {
            io.github.sosgames.engine.core.DebugVars.shared().set("gpuTimers", before ? "1" : "0");
            assertEquals(before, DebugVars.gpuTimers);
        }
    }

    private static Json.Obj exec(String line) {
        Json.Obj root = (Json.Obj) Json.parse(EngineConsole.run(line));
        assertTrue(root.bool("ok"), root.toString());
        return root.obj("data");
    }

    private static String names(Json.Arr rows) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size(); i++) {
            sb.append(((Json.Obj) rows.get(i)).str("name")).append('\n');
        }
        return sb.toString();
    }
}
