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
    void luaScriptNamesDoNotCollideWithEngineLua() {
        // mw counts command lives at mw.lua.scripts; engine-lua owns
        // lua.scripts. Both names in one registry must not throw.
        Json.Obj mw = exec("mw.lua.scripts");
        assertFalse(mw.bool("bound"));
        io.github.sosgames.engine.console.CommandRegistry registry =
                new io.github.sosgames.engine.console.CommandRegistry();
        new io.github.sosgames.engine.lua.LuaConsoleModule().register(registry);
        registry.register(new io.github.sosgames.engine.console.Command() {
            @Override
            public String name() {
                return "mw.lua.scripts";
            }

            @Override
            public String description() {
                return "stub";
            }

            @Override
            public io.github.sosgames.engine.console.CommandResult execute(java.util.List<String> args) {
                return io.github.sosgames.engine.console.CommandResult.ok(Json.obj());
            }
        });
        assertTrue(registry.execute("lua.scripts").ok());
        assertTrue(registry.execute("mw.lua.scripts").ok());
    }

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
        assertTrue(names(commands).contains("mw.lua.scripts"));
        assertTrue(names(commands).contains("ui.screens"));
        assertTrue(names(commands).contains("ui.layout"));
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

    // The menu sliders reach the renderer through this registry:
    // a radius/fade write must land on the DebugVars fields the
    // SSAO uniforms upload, clamped to the internal ceilings.
    @Test
    void ssaoRadiusAndFadeWritesLandClamped() {
        io.github.sosgames.engine.core.DebugVars shared = io.github.sosgames.engine.core.DebugVars.shared();
        float beforeRadius = DebugVars.ssaoRadius;
        float beforeFade = DebugVars.ssaoFade;
        try {
            shared.set("ssaoRadius", "240");
            assertEquals(240f, DebugVars.ssaoRadius);
            shared.set("ssaoRadius", "99999");
            assertEquals(DebugVars.ssaoRadiusMax, DebugVars.ssaoRadius);
            shared.set("ssaoRadius", "10");
            assertEquals(10f, DebugVars.ssaoRadius);
            shared.set("ssaoFade", "6");
            assertEquals(6f, DebugVars.ssaoFade);
            shared.set("ssaoFade", "99");
            assertEquals(io.github.jvmmw.render.SsaoRules.MAX_FADE, DebugVars.ssaoFade);
            shared.set("ssaoFade", "0.25");
            assertEquals(io.github.jvmmw.render.SsaoRules.MIN_FADE, DebugVars.ssaoFade);
        } finally {
            shared.set("ssaoRadius", Float.toString(beforeRadius));
            shared.set("ssaoFade", Float.toString(beforeFade));
        }
        assertEquals(beforeRadius, DebugVars.ssaoRadius);
        assertEquals(beforeFade, DebugVars.ssaoFade);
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

    // Batch next25 Slice 4 (settings/counts) appends. Parent wiring
    // under test (post-edit API, failure until it lands is expected):
    // DebugVars.groundcover / groundcoverDensity /
    // groundcoverRenderingDistance (defaults false / 1.0 / 6144.0,
    // settings-default.cfg:1155-1180 @ f4bec41) registered writable
    // in registerEngine(); writers copy writeShadows (bool overwrite)
    // / writeMusicVolume (finite-only, clamp [0,1]) /
    // writeMerchantGold (finite-only, Math.max(0f,v), no upper clamp);
    // appendDump carries all three. groundcover.stats mirrors
    // GlConsoleModule unbound zeros but enabled/density/
    // renderingDistance still read the DebugVars statics; the bound
    // shape reads GroundcoverProbe.bind(Snapshot) counts.
    // Static-init -D/env/local.properties parsing has no in-process
    // precedent (ActivateDistDebugVarsTest limitation) and stays the
    // GL-manual close-out, not exercised here.
    @Test
    void groundcoverDensityClampsAndIgnoresBadValues() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.groundcoverDensity;
        try {
            shared.set("groundcoverDensity", "0.5");
            assertEquals(0.5f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "2");
            assertEquals(1f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "-1");
            assertEquals(0f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "0.5");
            shared.set("groundcoverDensity", "junk");
            assertEquals(0.5f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "NaN");
            assertEquals(0.5f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "Infinity");
            assertEquals(0.5f, DebugVars.groundcoverDensity, 1e-6f);
            shared.set("groundcoverDensity", "-Infinity");
            assertEquals(0.5f, DebugVars.groundcoverDensity, 1e-6f);
        } finally {
            shared.set("groundcoverDensity", Float.toString(before));
        }
        assertEquals(before, DebugVars.groundcoverDensity, 1e-6f);
    }

    @Test
    void groundcoverRenderingDistanceFloorsAtZeroWithoutAnUpperClamp() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.groundcoverRenderingDistance;
        try {
            shared.set("groundcoverRenderingDistance", "8192");
            assertEquals(8192f, DebugVars.groundcoverRenderingDistance, 1e-6f);
            shared.set("groundcoverRenderingDistance", "-5");
            assertEquals(0f, DebugVars.groundcoverRenderingDistance, 1e-6f);
            shared.set("groundcoverRenderingDistance", "999999");
            assertEquals(999999f, DebugVars.groundcoverRenderingDistance, 1e-6f);
            shared.set("groundcoverRenderingDistance", "junk");
            assertEquals(999999f, DebugVars.groundcoverRenderingDistance, 1e-6f);
            shared.set("groundcoverRenderingDistance", "NaN");
            assertEquals(999999f, DebugVars.groundcoverRenderingDistance, 1e-6f);
            shared.set("groundcoverRenderingDistance", "Infinity");
            assertEquals(999999f, DebugVars.groundcoverRenderingDistance, 1e-6f);
        } finally {
            shared.set("groundcoverRenderingDistance", Float.toString(before));
        }
        assertEquals(before, DebugVars.groundcoverRenderingDistance, 1e-6f);
    }

    @Test
    void groundcoverEnabledOverwritesOnEveryWrite() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        boolean before = DebugVars.groundcover;
        try {
            shared.set("groundcover", "1");
            assertTrue(DebugVars.groundcover);
            shared.set("groundcover", "true");
            assertTrue(DebugVars.groundcover);
            shared.set("groundcover", "0");
            assertFalse(DebugVars.groundcover);
            shared.set("groundcover", "junk");
            assertFalse(DebugVars.groundcover);
        } finally {
            shared.set("groundcover", before ? "1" : "0");
        }
        assertEquals(before, DebugVars.groundcover);
    }

    @Test
    void groundcoverVarsListAndDump() {
        Json.Arr vars = exec("debug.vars").arr("vars");
        String listed = names(vars);
        assertTrue(listed.contains("groundcover\n"), listed);
        assertTrue(listed.contains("groundcoverDensity"), listed);
        assertTrue(listed.contains("groundcoverRenderingDistance"), listed);

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains("groundcover="), dump.toString());
        assertTrue(dump.toString().contains("groundcoverDensity="), dump.toString());
        assertTrue(dump.toString().contains("groundcoverRenderingDistance="), dump.toString());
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

    @Test
    void groundcoverStatsStayUnboundHeadlessly() {
        GroundcoverProbe.clear();
        Json.Obj data = exec("groundcover.stats");
        assertFalse(data.bool("bound"));
        assertEquals(0, data.lng("instances"));
        assertEquals(0, data.lng("chunks"));
        assertEquals(0, data.lng("draws"));
        assertEquals(0, data.lng("tris"));
        // Unbound still reports the DebugVars statics (contract D).
        assertEquals(DebugVars.groundcover, enabledOf(data));
        assertEquals((double) DebugVars.groundcoverDensity, num(data, "density"), 1e-6);
        assertEquals((double) DebugVars.groundcoverRenderingDistance,
            num(data, "renderingDistance"), 1e-6);
    }

    @Test
    void groundcoverStatsReportsTheBoundProbe() {
        try {
            GroundcoverProbe.bind(new GroundcoverProbe.Snapshot(123, 4, 5, 678));
            Json.Obj data = exec("groundcover.stats");
            assertTrue(data.bool("bound"));
            assertEquals(123, data.lng("instances"));
            assertEquals(4, data.lng("chunks"));
            assertEquals(5, data.lng("draws"));
            assertEquals(678, data.lng("tris"));
        } finally {
            GroundcoverProbe.clear();
        }
        assertFalse(exec("groundcover.stats").bool("bound"));
    }

    @Test
    void groundcoverStatsIsListedInHelp() {
        assertTrue(names(exec("help").arr("commands")).contains("groundcover.stats"));
        assertTrue(DebugCli.help().contains("groundcover.stats"));
    }

    private static double num(Json.Obj data, String key) {
        return ((Json.Num) data.get(key)).asDouble();
    }

    private static boolean enabledOf(Json.Obj data) {
        Json.Value value = data.get("enabled");
        if (value instanceof Json.Bool bool) {
            return bool.value();
        }
        if (value instanceof Json.Num num) {
            return num.asLong() != 0;
        }
        throw new AssertionError("enabled is neither bool nor number: " + value);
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
