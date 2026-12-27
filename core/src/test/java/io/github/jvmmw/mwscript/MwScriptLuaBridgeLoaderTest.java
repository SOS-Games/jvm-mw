package io.github.jvmmw.mwscript;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless pins for {@link MwScriptLuaBridgeLoader} over a real engine-lua
 * {@code LuaHost} (pure-Java luaj, no natives): a loaded chunk defining
 * {@code onMwScriptTick} makes {@link MwScriptLuaStateExecutor} claim and
 * write back; missing source / null or throwing host / bad chunk fail open
 * per script and leave the legacy path untouched; re-load is idempotent
 * and a failed re-load keeps the last good bridge.
 */
class MwScriptLuaBridgeLoaderTest {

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

    static final class CountingLegacy implements MwScriptManager.ProgramRunner {
        int calls;
        @Override public void run(MwProgram program, MwContext context) { calls++; }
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

    private static MwProgram program(String id) {
        return new MwProgram(id, new int[] { 1 }, new int[0], new float[0],
            new String[0], declarations());
    }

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

    private static final String PLUS_ONE = """
        function onMwScriptTick(locals)
          return { x = locals.x + 1, n = locals.n * 2, f = locals.f + 0.5 }
        end
        """;

    @Test
    void loadedBridgeMakesExecutorClaimAndWriteBack() {
        LuaHost host = luaHost();
        Map<String, String> sources = Map.of("testscript", PLUS_ONE);
        MwScriptLuaBridgeLoader loader =
            new MwScriptLuaBridgeLoader(() -> host, sources::get);

        assertTrue(loader.load("testscript"));
        assertTrue(loader.hasSource("testscript"));
        assertNotNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("testscript")));

        CountingLegacy legacy = new CountingLegacy();
        FakeContext context = context();
        boolean ran = MwScriptLuaDispatch.dispatch(MwScriptLuaDispatch.Route.LUA_STATE,
            new MwScriptLuaStateExecutor(host), legacy, program("testscript"), context);

        assertTrue(ran);
        assertEquals(0, legacy.calls);
        assertLocals(context, 8, 84, 2.0f);
    }

    @Test
    void missingSourceFailsOpenAndLegacyRunsUntouched() {
        LuaHost host = luaHost();
        MwScriptLuaBridgeLoader loader =
            new MwScriptLuaBridgeLoader(() -> host, id -> null);

        assertFalse(loader.load("testscript"));
        assertFalse(loader.hasSource("testscript"));
        assertNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("testscript")));

        CountingLegacy legacy = new CountingLegacy();
        FakeContext context = context();
        assertTrue(MwScriptLuaDispatch.dispatch(MwScriptLuaDispatch.Route.LUA_STATE,
            new MwScriptLuaStateExecutor(host), legacy, program("testscript"), context));
        assertEquals(1, legacy.calls);
        assertLocals(context, 7, 42, 1.5f);
    }

    @Test
    void nullHostNullSupplierAndGatedOffAreNoOps() {
        Map<String, String> sources = Map.of("testscript", PLUS_ONE);

        assertNull(MwScriptLuaBridgeLoader.gated(false, () -> luaHost(), sources::get));
        assertNotNull(MwScriptLuaBridgeLoader.gated(true, () -> luaHost(), sources::get));

        MwScriptLuaBridgeLoader nullSupplier =
            new MwScriptLuaBridgeLoader((java.util.function.Supplier<LuaHost>) null, sources::get);
        assertFalse(nullSupplier.load("testscript"));
        assertEquals(0, nullSupplier.loadAll(List.of("testscript")));

        MwScriptLuaBridgeLoader nullHost =
            new MwScriptLuaBridgeLoader((LuaHost) null, sources::get);
        assertFalse(nullHost.load("testscript"));

        MwScriptLuaBridgeLoader disposing = new MwScriptLuaBridgeLoader(() -> null, sources::get);
        assertFalse(disposing.load("testscript"));
        assertFalse(disposing.load(null));
        assertFalse(disposing.load("  "));
        assertEquals(0, disposing.loadAll(null));
    }

    @Test
    void throwingSupplierAndProviderFailOpen() {
        Map<String, String> sources = Map.of("testscript", PLUS_ONE);
        LuaHost host = luaHost();

        MwScriptLuaBridgeLoader badSupplier = new MwScriptLuaBridgeLoader(
            () -> { throw new IllegalStateException("disposed"); }, sources::get);
        assertFalse(badSupplier.load("testscript"));

        MwScriptLuaBridgeLoader badProvider = new MwScriptLuaBridgeLoader(
            () -> host, id -> { throw new IllegalStateException("io"); });
        assertFalse(badProvider.load("testscript"));
        assertFalse(badProvider.hasSource("testscript"));
        assertNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("testscript")));
    }

    @Test
    void badChunkIsIsolatedPerScript() {
        LuaHost host = luaHost();
        Map<String, String> sources = Map.of(
            "badscript", "function onMwScriptTick(locals)\n  return {\n",
            "testscript", PLUS_ONE);
        MwScriptLuaBridgeLoader loader =
            new MwScriptLuaBridgeLoader(() -> host, sources::get);

        assertEquals(1, loader.loadAll(List.of("badscript", "testscript", "unknown")));
        assertNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("badscript")));

        FakeContext good = context();
        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), good));
        assertLocals(good, 8, 84, 2.0f);

        FakeContext bad = context();
        assertFalse(new MwScriptLuaStateExecutor(host).tryRun(program("badscript"), bad));
        assertLocals(bad, 7, 42, 1.5f);
    }

    @Test
    void reloadIsIdempotentAndChangedSourceTakesEffect() {
        LuaHost host = luaHost();
        AtomicReference<String> current = new AtomicReference<>(PLUS_ONE);
        MwScriptLuaBridgeLoader loader =
            new MwScriptLuaBridgeLoader(() -> host, id -> current.get());

        assertTrue(loader.load("testscript"));
        assertTrue(loader.load("testscript"));
        assertEquals(1, loader.loadAll(List.of("testscript")));

        FakeContext first = context();
        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), first));
        assertLocals(first, 8, 84, 2.0f);

        current.set("""
            function onMwScriptTick(locals)
              return { x = locals.x + 10 }
            end
            """);
        assertTrue(loader.load("testscript"));

        FakeContext second = context();
        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), second));
        assertLocals(second, 17, 42, 1.5f);
    }

    @Test
    void failedReloadKeepsLastGoodBridge() {
        LuaHost host = luaHost();
        AtomicReference<String> current = new AtomicReference<>(PLUS_ONE);
        MwScriptLuaBridgeLoader loader =
            new MwScriptLuaBridgeLoader(() -> host, id -> current.get());

        assertTrue(loader.load("testscript"));

        current.set("this is ((( not lua");
        assertFalse(loader.load("testscript"));

        FakeContext context = context();
        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), context));
        assertLocals(context, 8, 84, 2.0f);
    }

    @Test
    void chunkWithoutHandlerLoadsButExecutorStillDeclines() {
        LuaHost host = luaHost();
        MwScriptLuaBridgeLoader loader = new MwScriptLuaBridgeLoader(() -> host,
            id -> "function somethingElse(locals) return locals end");

        assertTrue(loader.load("testscript"));

        FakeContext context = context();
        assertFalse(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), context));
        assertLocals(context, 7, 42, 1.5f);
    }
}
