package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Container lifecycle over {@link LuaGameHost}: idiomatic return-table
 * scripts in every container, queued engine/lua events, saved-state
 * restore, and per-handler error isolation
 * (luamanagerimp.cpp @ f4bec41).
 */
class LuaContainersTest {

    private static LuaGameHost hostWith(Map<String, String> files) {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setScriptSource(files::get);
        game.init();
        return game;
    }

    private static LuaScriptsConfig.Entry entry(String path, LuaScriptsConfig.Flag... flags) {
        return new LuaScriptsConfig.Entry(path, flags.length == 0
                ? java.util.Set.of() : java.util.EnumSet.copyOf(List.of(flags)), java.util.Set.of());
    }

    @Test
    void idiomaticGlobalModTicks() {
        LuaGameHost game = hostWith(Map.of("mod.lua", """
                local n = 0
                return { engineHandlers = {
                  onUpdate = function(dt) n = n + 1 end,
                  onGet = function() return n end,
                } }
                """));
        assertEquals(1, game.loadGlobalScripts(List.of("mod.lua")));
        game.update(0.016f);
        game.update(0.016f);
        Object n = game.script("mod.lua").call("onGet").get(0);
        assertEquals(2L, ((Number) n).longValue());
    }

    @Test
    void configParsingRules() {
        // configuration.cpp:228-284 + :64-95 @ f4bec41.
        LuaScriptsConfig config = LuaScriptsConfig.parse("""
                # comment
                GLOBAL: scripts/omw/cellhandlers.lua
                MENU,PLAYER: scripts/omw/mwui/init.lua
                NPC,CUSTOM: scripts/omw/combat/local.lua
                """);
        assertEquals(3, config.entries().size());
        assertEquals(1, config.autostart(LuaScriptsConfig.Flag.GLOBAL).size());
        assertEquals(1, config.localForType("npc").size());
        // Last occurrence wins for a repeated path.
        LuaScriptsConfig dup = LuaScriptsConfig.parse("GLOBAL: a.lua\nGLOBAL: A.lua\n");
        assertEquals(1, dup.entries().size());
    }

    @Test
    void configRejectsBadLines() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> LuaScriptsConfig.parse("GLOBAL no-colon.lua\n"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> LuaScriptsConfig.parse("GLOBAL: notlua.txt\n"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> LuaScriptsConfig.parse("WAT: a.lua\n"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> LuaScriptsConfig.parse("GLOBAL: a.lua\nNPC: a.lua\n"));
    }

    @Test
    void localScriptsAttachAndReceiveEvents() {
        LuaGameHost game = hostWith(Map.of("local.lua", """
                local log = {}
                return {
                  engineHandlers = {
                    onActive = function() log[#log + 1] = "active" end,
                    onUpdate = function(dt) log[#log + 1] = "tick" end,
                  },
                  eventHandlers = {
                    Died = function(data) log[#log + 1] = "died:" .. data.object end,
                  },
                  interfaceName = "Probe",
                  interface = { log = function() return log end },
                }
                """));
        int loaded = game.attachLocalScripts("cellA|1:rat", 42, List.of(entry("local.lua", LuaScriptsConfig.Flag.CUSTOM)));
        assertEquals(1, loaded);
        game.objectAdded("cellA|1:rat");
        game.actorDied("cellA|1:rat");
        game.update(0.016f);
        LuaHost host = game.host();
        assertTrue(host.hasInterface("Probe"));
        assertTrue(game.hasLocalScripts("cellA|1:rat"));
    }

    @Test
    void eventFalseStopsChainInReverseOrder() {
        LuaGameHost game = hostWith(Map.of(
                "a.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function() hits = hits + 1 end } }
                        """,
                "b.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function() hits = hits + 1; return false end } }
                        """));
        game.loadGlobalScripts(List.of("a.lua", "b.lua"));
        game.sendGlobalEvent("Ping", null);
        game.update(0.016f);
        // b registered later, so it runs first and stops a from seeing the event.
        assertEquals(1L, ((Number) game.script("b.lua").get("hits")).longValue());
        assertEquals(0L, ((Number) game.script("a.lua").get("hits")).longValue());
    }

    @Test
    void menuGetsStateChangedAndPlayerGetsEvents() {
        LuaGameHost game = hostWith(Map.of(
                "menu.lua", """
                        states = {}
                        return { engineHandlers = {
                          onStateChanged = function(s) states[#states + 1] = s end } }
                        """,
                "player.lua", """
                        pings = 0
                        return { eventHandlers = { Ping = function() pings = pings + 1 end } }
                        """));
        LuaScriptsConfig config = LuaScriptsConfig.parse("MENU: menu.lua\nPLAYER: player.lua\n");
        game.loadConfigured(config);
        game.attachPlayerScripts("player", 7, config.autostart(LuaScriptsConfig.Flag.PLAYER));
        game.gameLoaded();
        game.sendPlayerEvent("Ping", null);
        game.update(0.016f);
        assertEquals("gameLoaded", game.script("menu/menu.lua").get("states") instanceof List<?> list
                && !list.isEmpty() ? list.get(0) : null);
        assertEquals(1L, ((Number) game.script("player/player.lua").get("pings")).longValue());
    }

    @Test
    void handlerErrorIsLoggedAndOthersStillRun() {
        LuaGameHost game = hostWith(Map.of(
                "bad.lua", "return { engineHandlers = { onUpdate = function() error('boom') end } }",
                "good.lua", """
                        ticks = 0
                        return { engineHandlers = { onUpdate = function() ticks = ticks + 1 end } }
                        """));
        game.loadGlobalScripts(List.of("bad.lua", "good.lua"));
        game.update(0.016f);
        game.update(0.016f);
        assertEquals(2L, ((Number) game.script("good.lua").get("ticks")).longValue());
        assertEquals(2, game.errorCount());
    }

    @Test
    void savedLocalStateRestoresOnAttach() {
        LuaGameHost game = hostWith(Map.of("local.lua", """
                local n = 0
                return { engineHandlers = {
                  onSave = function() return n end,
                  onLoad = function(state) n = state end,
                  onBump = function() n = n + 1 end,
                  onGet = function() return n end,
                } }
                """));
        game.attachLocalScripts("obj1", 5, List.of(entry("local.lua", LuaScriptsConfig.Flag.CUSTOM)));
        String name = "local/" + "6f626a31" + "/local.lua"; // hex("obj1")
        game.script(name).call("onBump");
        Map<String, Object> saved = game.saveAll();
        // Fresh host: loadAll before attach keeps the state pending.
        LuaGameHost game2 = hostWith(Map.of("local.lua", """
                local n = 0
                return { engineHandlers = {
                  onLoad = function(state) n = state end,
                  onGet = function() return n end,
                } }
                """));
        game2.loadAll(saved);
        game2.attachLocalScripts("obj1", 5, List.of(entry("local.lua", LuaScriptsConfig.Flag.CUSTOM)));
        assertEquals(1L, ((Number) game2.script(name).call("onGet").get(0)).longValue());
    }

    @Test
    void noGameUnloadsScripts() {
        LuaGameHost game = hostWith(Map.of("mod.lua", """
                ticks = 0
                return { engineHandlers = { onUpdate = function() ticks = ticks + 1 end } }
                """));
        game.loadGlobalScripts(List.of("mod.lua"));
        game.update(0.016f);
        game.noGame();
        game.update(0.016f);
        assertEquals(0, game.globalScriptCount());
        // The env was replaced with an empty chunk: the counter global is gone.
        assertEquals(null, game.script("mod.lua").get("ticks"));
    }

    @Test
    void loadScriptsFireOnContentFilesLoaded() {
        LuaGameHost game = hostWith(Map.of("load.lua", """
                ready = false
                return { engineHandlers = { onContentFilesLoaded = function() ready = true end } }
                """));
        game.loadConfigured(LuaScriptsConfig.parse("LOAD: load.lua\n"));
        assertEquals(Boolean.TRUE, game.script("load/load.lua").get("ready"));
        assertFalse(game.loadFailures().toString().contains("load.lua"));
    }
}
