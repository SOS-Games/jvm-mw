package io.github.jvmmw.lua;

import io.github.jvmmw.luasvc.LuaLiveAdapters;
import io.github.jvmmw.luasvc.LuaSectionStores;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bundled OpenMW built-in scripts (core resources lua-builtin/,
 * S7) load through the real package set and register their settings
 * interface. Scripts whose parity is not done yet (combat/local,
 * music/music, playerskillhandlers, esmfallbacks, settings/menu)
 * are shipped but not autostarted; native Java ports cover them.
 */
class LuaBuiltinScriptsTest {

    private static String resource(String path) {
        try (InputStream in = LuaBuiltinScriptsTest.class.getResourceAsStream("/lua-builtin/" + path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    @Test
    void builtinScriptsLoadAndRegisterSettings() {
        LuaGameHost game = new LuaGameHost(List.of(
                new CoreBindings(),
                new SettingsBindings(LuaSectionStores.globalStore(), LuaSectionStores.playerStore(),
                        SettingsBindings.Mode.PLAYER),
                new UiBindings(),
                new UtilBindings(),
                new ObjectBindings(),
                new PlayerBindings(),
                new CellBindings(),
                new WorldBindings(),
                new AnimationBindings(),
                new MagicBindings(),
                new InputBindings(),
                new NearbyBindings(),
                new TypesBindings(),
                new AmbientBindings(),
                new CameraBindings(),
                new ContentBindings(),
                new MarkupBindings(),
                new DebugBindings(),
                new PostprocessingBindings(),
                new VfsBindings(),
                new InterfacesBindings(),
                new MenuBindings(),
                new AsyncBindings()));
        game.setScriptSource(LuaBuiltinScriptsTest::resource);
        game.setSelfFactory((key, handle, isPlayer) -> LuaLiveAdapters.selfModule(null,
                new ObjectBindings.Callbacks() { },
                isPlayer ? new PlayerBindings.Callbacks() { } : null, key, handle, isPlayer));
        game.setPlayerKey("player");
        game.init();
        String configText = resource("builtin.omwscripts");
        LuaScriptsConfig config = LuaScriptsConfig.parse(configText);
        int loaded = game.loadConfigured(config);
        game.attachPlayerScripts("player", 7,
                config.autostart(LuaScriptsConfig.Flag.PLAYER));
        // loadConfigured counts LOAD+MENU+GLOBAL; the PLAYER script attaches separately.
        assertEquals(3, loaded, () -> "load failures: " + game.loadFailures()
                + " missing: " + game.missingScripts());
        assertTrue(game.loadFailures().isEmpty(), () -> game.loadFailures().toString());
        assertEquals(3, game.globalScriptCount());
        assertTrue(game.host().hasInterface("Settings"));
        game.update(0.016f);
        game.synchronizedUpdate(0.016f);
        assertEquals(0, game.errorCount(), () -> "handler errors: " + game.errorCount());
    }
}
