package io.github.jvmmw.mwscript;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless pins for the dormant {@link MwScriptLuaStateExecutor} over a real
 * engine-lua {@code LuaHost} (pure-Java luaj, no natives). Off path (Lua
 * gate off, or no bridge script for the program id) must decline and reach
 * the legacy runner with identical instances and untouched locals; on path
 * (bridge script defining {@code onMwScriptTick}) must claim the tick and
 * write back only the returned numeric locals, in declaration order
 * (mwscriptbindings.cpp:148-199 @ f4bec41 data-only bridge shape).
 */
class MwScriptLuaStateExecutorTest {

    /** {@link MwContext} stub backed by real typed arrays sized from the declarations. */
    static final class FakeContext implements MwContext {
        final short[] shorts;
        final int[] longs;
        final float[] floats;

        FakeContext(Locals.Declarations declarations) {
            shorts = new short[declarations.get('s').size()];
            longs = new int[declarations.get('l').size()];
            floats = new float[declarations.get('f').size()];
        }

        @Override public String getTarget() { return ""; }
        @Override public int getLocalShort(int index) { return shorts[index]; }
        @Override public int getLocalLong(int index) { return longs[index]; }
        @Override public float getLocalFloat(int index) { return floats[index]; }
        @Override public void setLocalShort(int index, int value) { shorts[index] = (short) value; }
        @Override public void setLocalLong(int index, int value) { longs[index] = value; }
        @Override public void setLocalFloat(int index, float value) { floats[index] = value; }
        @Override public void messageBox(String message, List<String> buttons) { }
        @Override public void report(String message) { }
        @Override public int getGlobalShort(String name) { return 0; }
        @Override public int getGlobalLong(String name) { return 0; }
        @Override public float getGlobalFloat(String name) { return 0f; }
        @Override public void setGlobalShort(String name, int value) { }
        @Override public void setGlobalLong(String name, int value) { }
        @Override public void setGlobalFloat(String name, float value) { }
        @Override public List<String> getGlobals() { return List.of(); }
        @Override public char getGlobalType(String name) { return ' '; }
        @Override public String getActionBinding(String action) { return null; }
        @Override public String getActorName() { return null; }
        @Override public String getNPCRace() { return null; }
        @Override public String getNPCClass() { return null; }
        @Override public String getNPCFaction() { return null; }
        @Override public String getNPCRank() { return null; }
        @Override public String getPCName() { return null; }
        @Override public String getPCRace() { return null; }
        @Override public String getPCClass() { return null; }
        @Override public String getPCRank() { return null; }
        @Override public String getPCNextRank() { return null; }
        @Override public int getPCBounty() { return 0; }
        @Override public String getCurrentCellName() { return null; }
        @Override public int getMemberShort(String id, String name, boolean global) { return 0; }
        @Override public int getMemberLong(String id, String name, boolean global) { return 0; }
        @Override public float getMemberFloat(String id, String name, boolean global) { return 0f; }
        @Override public void setMemberShort(String id, String name, int value, boolean global) { }
        @Override public void setMemberLong(String id, String name, int value, boolean global) { }
        @Override public void setMemberFloat(String id, String name, float value, boolean global) { }
    }

    /** Counting legacy runner standing in for {@code interpreter::run}. */
    static final class CountingLegacy implements MwScriptManager.ProgramRunner {
        int calls;
        MwProgram lastProgram;
        MwContext lastContext;

        @Override
        public void run(MwProgram program, MwContext context) {
            calls++;
            lastProgram = program;
            lastContext = context;
        }
    }

    private static LuaHost luaHost() {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        return host;
    }

    private static Locals.Declarations declarations() {
        Locals.Declarations declarations = new Locals.Declarations();
        declarations.declare('s', "x");
        declarations.declare('l', "n");
        declarations.declare('f', "f");
        return declarations;
    }

    private static MwProgram program() {
        return new MwProgram("testscript", new int[] { 1 }, new int[0], new float[0],
            new String[0], declarations());
    }

    /** Context preloaded by hand: x (short) = 7, n (long) = 42, f (float) = 1.5. */
    private static FakeContext context() {
        FakeContext context = new FakeContext(declarations());
        context.shorts[0] = 7;
        context.longs[0] = 42;
        context.floats[0] = 1.5f;
        return context;
    }

    private static void assertLocals(FakeContext context, int x, int n, float f) {
        assertEquals(x, context.shorts[0]);
        assertEquals(n, context.longs[0]);
        assertEquals(f, context.floats[0], 0.0);
    }

    @Test
    void gatedOffIsNullAndDispatchNeverTouchesLua() {
        LuaHost host = luaHost();
        // Bridge script that would record any claim in its own global.
        host.load(MwScriptLuaStateExecutor.scriptNameFor("testscript"), """
            function onMwScriptTick(locals)
              ticks = (ticks or 0) + 1
              return locals
            end
            """);
        assertNull(MwScriptLuaStateExecutor.gated(false, () -> host));

        CountingLegacy legacy = new CountingLegacy();
        MwProgram program = program();
        FakeContext context = context();
        MwScriptLuaStateExecutor executor = new MwScriptLuaStateExecutor(host);

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.route(false, true), executor, legacy, program, context);

        assertTrue(ran);
        assertEquals(1, legacy.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
        assertNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("testscript")).get("ticks"));
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void gatedOnWithoutBridgeScriptDeclinesUntouched() {
        LuaHost host = luaHost();
        MwScriptLuaStateExecutor executor = MwScriptLuaStateExecutor.gated(true, () -> host);
        assertNotNull(executor);

        FakeContext context = context();
        assertFalse(executor.tryRun(program(), context));
        assertLocals(context, 7, 42, 1.5f);

        // Through dispatch, the decline falls through to legacy unchanged.
        CountingLegacy legacy = new CountingLegacy();
        MwProgram program = program();
        assertTrue(MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, executor, legacy, program, context));
        assertEquals(1, legacy.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void bridgeScriptWithoutHandlerDeclines() {
        LuaHost host = luaHost();
        host.load(MwScriptLuaStateExecutor.scriptNameFor("testscript"), """
            function somethingElse(locals)
              return locals
            end
            """);
        FakeContext context = context();

        assertFalse(new MwScriptLuaStateExecutor(host).tryRun(program(), context));
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void bridgeHandlerClaimsTickAndWritesBackReturnedLocals() {
        LuaHost host = luaHost();
        host.load(MwScriptLuaStateExecutor.scriptNameFor("testscript"), """
            function onMwScriptTick(locals)
              return { x = locals.x + 1, n = locals.n * 2, f = locals.f + 0.5, zzz = 99 }
            end
            """);
        CountingLegacy legacy = new CountingLegacy();
        FakeContext context = context();

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, new MwScriptLuaStateExecutor(host),
            legacy, program(), context);

        // Hand-computed from the snapshot: x = 7+1, n = 42*2, f = 1.5+0.5;
        // unknown name zzz ignored, legacy runner skipped.
        assertTrue(ran);
        assertEquals(0, legacy.calls);
        assertLocals(context, 8, 84, 2.0f);
    }

    @Test
    void handlerMutatingItsSnapshotCopyWritesNothingBack() {
        LuaHost host = luaHost();
        host.load(MwScriptLuaStateExecutor.scriptNameFor("testscript"), """
            function onMwScriptTick(locals)
              locals.x = 123
            end
            """);
        FakeContext context = context();

        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program(), context));
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void handlerErrorDeclinesUntouchedAndLegacyRuns() {
        LuaHost host = luaHost();
        host.load(MwScriptLuaStateExecutor.scriptNameFor("testscript"), """
            function onMwScriptTick(locals)
              error("boom")
            end
            """);
        MwScriptLuaStateExecutor executor = new MwScriptLuaStateExecutor(host);
        FakeContext context = context();

        assertFalse(executor.tryRun(program(), context));
        assertLocals(context, 7, 42, 1.5f);

        CountingLegacy legacy = new CountingLegacy();
        MwProgram program = program();
        assertTrue(MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, executor, legacy, program, context));
        assertEquals(1, legacy.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void nullHostAndNullInputsDecline() {
        MwProgram program = program();
        FakeContext context = context();

        assertFalse(new MwScriptLuaStateExecutor((LuaHost) null).tryRun(program, context));
        assertFalse(new MwScriptLuaStateExecutor(luaHost()).tryRun(null, context));
        assertFalse(new MwScriptLuaStateExecutor(luaHost()).tryRun(program, null));
        assertLocals(context, 7, 42, 1.5f);

        assertEquals("mwscript/testscript",
            MwScriptLuaStateExecutor.scriptNameFor("testscript"));
        assertNull(MwScriptLuaStateExecutor.scriptNameFor(null));
        assertNull(MwScriptLuaStateExecutor.scriptNameFor("  "));
    }
}
