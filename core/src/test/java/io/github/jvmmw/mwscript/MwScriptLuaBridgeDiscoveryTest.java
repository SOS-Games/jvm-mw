package io.github.jvmmw.mwscript;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.lua.LuaScriptSource;
import io.github.jvmmw.lua.LuaScriptsConfig;
import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless pins for {@link MwScriptLuaBridgeDiscovery} over fake
 * {@code .omwscripts} texts and a map-backed {@link LuaScriptSource}:
 * only {@code CUSTOM: mwscript/<id>.lua} entries resolve, ids are
 * normalized, and every absent/throwing backing fails open. The
 * integration test drives the real {@link MwScriptLuaBridgeLoader} +
 * {@link MwScriptLuaStateExecutor} over a real engine-lua host.
 */
class MwScriptLuaBridgeDiscoveryTest {

    private static final String PLUS_ONE = """
        function onMwScriptTick(locals)
          return { x = locals.x + 1, n = locals.n * 2, f = locals.f + 0.5 }
        end
        """;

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

    @Test
    void bridgeEntryResolvesDiscoveredAndClaimsTick() {
        LuaScriptsConfig config = LuaScriptsConfig.parse("""
            GLOBAL: scripts/omw/settings/global.lua
            CUSTOM: mwscript/testscript.lua
            """);
        Map<String, String> files = Map.of(
            "mwscript/testscript.lua", PLUS_ONE,
            "scripts/omw/settings/global.lua", "return {}");
        MwScriptLuaBridgeDiscovery discovery =
            new MwScriptLuaBridgeDiscovery(() -> config, files::get);

        assertEquals(List.of("testscript"), discovery.discoveredIds());
        assertEquals(PLUS_ONE, discovery.sourceFor("testscript"));
        assertNull(discovery.sourceFor("global"));

        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        assertNull(MwScriptLuaBridgeLoader.gated(false, () -> host, discovery));
        MwScriptLuaBridgeLoader loader = new MwScriptLuaBridgeLoader(() -> host, discovery);
        assertEquals(1, loader.loadAll(discovery.discoveredIds()));
        assertNotNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("testscript")));

        FakeContext context = new FakeContext(declarations());
        context.shorts[0] = 7;
        context.longs[0] = 42;
        context.floats[0] = 1.5f;
        assertTrue(new MwScriptLuaStateExecutor(host).tryRun(program("testscript"), context));
        assertEquals(8, context.shorts[0]);
        assertEquals(84, context.longs[0]);
        assertEquals(2.0f, context.floats[0], 0.0);
    }

    @Test
    void nonBridgeEntriesAreIgnoredEvenWhenTheirFilesExist() {
        LuaScriptsConfig config = LuaScriptsConfig.parse("""
            GLOBAL: mwscript/globalbridge.lua
            CUSTOM: scripts/notbridge.lua
            CUSTOM: mwscript/sub/deep.lua
            NPC,CUSTOM: mwscript/typedbridge.lua
            CUSTOM,PLAYER: mwscript/playerbridge.lua
            : mwscript/noflagbridge.lua
            CUSTOM: mwscript/realbridge.lua
            """);
        Map<String, String> files = Map.of(
            "mwscript/globalbridge.lua", PLUS_ONE,
            "scripts/notbridge.lua", PLUS_ONE,
            "mwscript/sub/deep.lua", PLUS_ONE,
            "mwscript/typedbridge.lua", PLUS_ONE,
            "mwscript/playerbridge.lua", PLUS_ONE,
            "mwscript/noflagbridge.lua", PLUS_ONE,
            "mwscript/realbridge.lua", PLUS_ONE);
        MwScriptLuaBridgeDiscovery discovery = new MwScriptLuaBridgeDiscovery(config, files::get);

        assertEquals(List.of("realbridge"), discovery.discoveredIds());
        assertEquals(PLUS_ONE, discovery.sourceFor("realbridge"));
        assertNull(discovery.sourceFor("globalbridge"));
        assertNull(discovery.sourceFor("notbridge"));
        assertNull(discovery.sourceFor("deep"));
        assertNull(discovery.sourceFor("sub/deep"));
        assertNull(discovery.sourceFor("typedbridge"));
        assertNull(discovery.sourceFor("playerbridge"));
        assertNull(discovery.sourceFor("noflagbridge"));
    }

    @Test
    void absentConfigAndSourceFailOpen() {
        Map<String, String> files = Map.of("mwscript/testscript.lua", PLUS_ONE);
        LuaScriptsConfig config = LuaScriptsConfig.parse("CUSTOM: mwscript/testscript.lua\n");

        MwScriptLuaBridgeDiscovery noBacking = new MwScriptLuaBridgeDiscovery(
            (java.util.function.Supplier<LuaScriptsConfig>) null, null);
        assertEquals(List.of(), noBacking.discoveredIds());
        assertNull(noBacking.sourceFor("testscript"));

        MwScriptLuaBridgeDiscovery nullConfig =
            new MwScriptLuaBridgeDiscovery(() -> null, files::get);
        assertEquals(List.of(), nullConfig.discoveredIds());
        assertNull(nullConfig.sourceFor("testscript"));

        MwScriptLuaBridgeDiscovery emptyConfig =
            new MwScriptLuaBridgeDiscovery(LuaScriptsConfig.empty(), files::get);
        assertEquals(List.of(), emptyConfig.discoveredIds());
        assertNull(emptyConfig.sourceFor("testscript"));

        MwScriptLuaBridgeDiscovery throwingSupplier = new MwScriptLuaBridgeDiscovery(
            () -> { throw new IllegalStateException("rediscovery failed"); }, files::get);
        assertEquals(List.of(), throwingSupplier.discoveredIds());
        assertNull(throwingSupplier.sourceFor("testscript"));

        // Config-derived listing survives a missing/throwing source; text lookup declines.
        MwScriptLuaBridgeDiscovery nullSource = new MwScriptLuaBridgeDiscovery(config, null);
        assertEquals(List.of("testscript"), nullSource.discoveredIds());
        assertNull(nullSource.sourceFor("testscript"));

        MwScriptLuaBridgeDiscovery throwingSource = new MwScriptLuaBridgeDiscovery(config,
            path -> { throw new IllegalStateException("io failed"); });
        assertEquals(List.of("testscript"), throwingSource.discoveredIds());
        assertNull(throwingSource.sourceFor("testscript"));

        MwScriptLuaBridgeDiscovery discovery = new MwScriptLuaBridgeDiscovery(config, files::get);
        assertNull(discovery.sourceFor(null));
        assertNull(discovery.sourceFor("  "));
        assertNull(discovery.sourceFor("a/b"));
        assertNull(discovery.sourceFor("unknown"));
    }

    @Test
    void looseFileWithoutConfigEntryDoesNotResolve() {
        Map<String, String> files = Map.of("mwscript/ghost.lua", PLUS_ONE);
        MwScriptLuaBridgeDiscovery discovery =
            new MwScriptLuaBridgeDiscovery(LuaScriptsConfig.empty(), files::get);

        assertEquals(List.of(), discovery.discoveredIds());
        assertNull(discovery.sourceFor("ghost"));
    }

    @Test
    void entryWithMissingFileIsDiscoveredButDeclinesInLoader() {
        LuaScriptsConfig config = LuaScriptsConfig.parse("CUSTOM: mwscript/missing.lua\n");
        MwScriptLuaBridgeDiscovery discovery =
            new MwScriptLuaBridgeDiscovery(config, path -> null);

        assertEquals(List.of("missing"), discovery.discoveredIds());
        assertNull(discovery.sourceFor("missing"));

        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        MwScriptLuaBridgeLoader loader = new MwScriptLuaBridgeLoader(() -> host, discovery);
        assertEquals(0, loader.loadAll(discovery.discoveredIds()));
        assertNull(host.script(MwScriptLuaStateExecutor.scriptNameFor("missing")));
    }

    @Test
    void caseInsensitivePathAndIdResolveToNormalizedId() {
        LuaScriptsConfig config = LuaScriptsConfig.parse("CUSTOM: MWScriPT/TestScript.LUA\n");
        Map<String, String> files = Map.of("mwscript/testscript.lua", PLUS_ONE);
        MwScriptLuaBridgeDiscovery discovery = new MwScriptLuaBridgeDiscovery(config, files::get);

        assertEquals(List.of("testscript"), discovery.discoveredIds());
        assertEquals(PLUS_ONE, discovery.sourceFor("TestScript"));
        assertEquals(PLUS_ONE, discovery.sourceFor("TESTSCRIPT"));
    }

    @Test
    void liveSupplierSeesRediscoveredConfig() {
        AtomicReference<LuaScriptsConfig> current =
            new AtomicReference<>(LuaScriptsConfig.empty());
        Map<String, String> files = Map.of("mwscript/testscript.lua", PLUS_ONE);
        MwScriptLuaBridgeDiscovery discovery =
            new MwScriptLuaBridgeDiscovery(current::get, files::get);

        assertEquals(List.of(), discovery.discoveredIds());
        assertNull(discovery.sourceFor("testscript"));

        current.set(LuaScriptsConfig.parse("CUSTOM: mwscript/testscript.lua\n"));
        assertEquals(List.of("testscript"), discovery.discoveredIds());
        assertEquals(PLUS_ONE, discovery.sourceFor("testscript"));
    }
}
