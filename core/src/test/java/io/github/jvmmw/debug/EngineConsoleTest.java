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
    void timersUnboundUntilAPassTimerExists() {
        GlProbe.bind(null);
        Json.Obj data = exec("gl.timers");
        assertFalse(data.bool("bound"));
        assertEquals(0, data.lng("capacity"));
    }

    @Test
    void passTimerBindsTheRingWithoutGl() {
        GpuPassTimer timer = new GpuPassTimer();
        try {
            Json.Obj data = exec("gl.timers");
            assertTrue(data.bool("bound"));
            assertTrue(data.lng("capacity") > 0);
            assertEquals(0, data.lng("occupied"));
        } finally {
            timer.dispose();
        }
        assertFalse(exec("gl.timers").bool("bound"));
    }

    @Test
    void cliHelpStillListsNifAndEngine() {
        String help = DebugCli.help();
        assertTrue(help.contains("nif"));
        assertTrue(help.contains("engine gl.timers"));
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
