package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LuaGameHost lifecycle over the engine LuaHost. The engine host is pure Java
 * (luaj), so these tests run headless with no native library, matching the
 * engine-lua tests (LuaHostTest in jvm-engine/engine-lua).
 */
class LuaGameHostTest {
    @Test
    void initRegistersFakeBindingPackagesOnce() {
        LuaGameHost game = new LuaGameHost(List.of(fakeGamePackage()));
        game.setOutput(LuaOutput.discard());
        game.init();

        LuaScript script = game.loadScript("inline.lua", "total = game.add(2, 3)");
        // 2 + 3 = 5
        assertEquals(5L, ((Number) script.get("total")).longValue());
        assertEquals(1, game.host().scriptCount());
        assertThrows(IllegalStateException.class, game::init);
        game.dispose();
    }

    @Test
    void updateHookFiresWithDt() {
        LuaGameHost game = hostWithNoPackages();
        LuaScript script = game.loadScript("tick.lua", """
                total = 0
                function onUpdate(dt)
                  total = total + dt
                end
                """);

        game.update(1.5f);
        // 0 + 1.5 = 1.5
        assertEquals(1.5, ((Number) script.get("total")).doubleValue(), 1e-9);
        game.update(1.5f);
        // 1.5 + 1.5 = 3.0
        assertEquals(3.0, ((Number) script.get("total")).doubleValue(), 1e-9);

        // Paused passes 0, so the total does not move: 3.0 + 0 = 3.0.
        game.update(1.5f, true);
        assertEquals(3.0, ((Number) script.get("total")).doubleValue(), 1e-9);
        game.dispose();
    }

    @Test
    void missingGlobalScriptFailsSafe() {
        Map<String, String> files = new HashMap<>();
        files.put("present.lua", "total = 40 + 2");
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.setScriptSource(files::get);
        game.init();

        int loaded = game.loadGlobalScripts(List.of("present.lua", "missing.lua"));
        // 1 of the 2 paths exists, so 1 script loads; 40 + 2 = 42.
        assertEquals(1, loaded);
        assertEquals(List.of("missing.lua"), game.missingScripts());
        assertEquals(List.of(), game.loadFailures());
        assertEquals(42L, ((Number) game.script("present.lua").get("total")).longValue());
        assertNull(game.script("missing.lua"));
        game.dispose();
    }

    @Test
    void brokenGlobalScriptIsRecordedNotThrown() {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.setScriptSource(path -> "function (");
        game.init();

        int loaded = game.loadGlobalScripts(List.of("broken.lua"));
        // 0 scripts load; the syntax error is recorded, not thrown.
        assertEquals(0, loaded);
        assertEquals(1, game.loadFailures().size());
        assertTrue(game.loadFailures().get(0).startsWith("broken.lua:"));
        assertEquals(List.of(), game.missingScripts());
        game.dispose();
    }

    @Test
    void newGameIsDeferredToSynchronizedUpdate() {
        LuaGameHost game = hostWithNoPackages();
        LuaScript script = game.loadScript("newgame.lua", """
                count = 0
                function onNewGame()
                  count = count + 1
                end
                """);

        game.newGameStarted();
        // Not fired yet: 0 calls so far.
        assertEquals(0L, ((Number) script.get("count")).longValue());

        game.synchronizedUpdate(0f);
        // 0 + 1 = 1 call.
        assertEquals(1L, ((Number) script.get("count")).longValue());

        // The pending flag is consumed, so a second frame does not fire again: still 1.
        game.synchronizedUpdate(0f);
        assertEquals(1L, ((Number) script.get("count")).longValue());
        game.dispose();
    }

    @Test
    void saveAndLoadRoundTripThroughOnSaveOnLoad() {
        LuaGameHost game = hostWithNoPackages();
        LuaScript script = game.loadScript("persist.lua", """
                loaded = 0
                function onSave()
                  return 7
                end
                function onLoad(state)
                  loaded = state
                end
                """);

        Map<String, Object> saved = game.saveScripts();
        // onSave returns the literal 7.
        assertEquals(7L, ((Number) saved.get("persist.lua")).longValue());

        game.loadScripts(saved);
        // onLoad stored the saved 7 back into the global.
        assertEquals(7L, ((Number) script.get("loaded")).longValue());
        game.dispose();
    }

    @Test
    void updateIsNoOpBeforeInitAndAfterDispose() {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.update(1.0f); // before init: no-op, no throw

        game.init();
        LuaScript script = game.loadScript("tick.lua", """
                total = 0
                function onUpdate(dt)
                  total = total + dt
                end
                """);
        game.dispose();
        assertNull(game.host());
        game.update(1.0f); // after dispose: no-op, no throw
        // 0 initial + no forwarded updates = 0.
        assertEquals(0L, ((Number) script.get("total")).longValue());
    }

    private static LuaBindingPackage fakeGamePackage() {
        // args.number(1) + args.number(2): with (2, 3) the script sees 2 + 3 = 5.
        return host -> host.addModule("game", api -> api.function("add", args -> args.number(1) + args.number(2)));
    }

    private static LuaGameHost hostWithNoPackages() {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.init();
        return game;
    }
}
