package io.github.jvmmw.lua;

import io.github.jvmmw.save.LuaInputWindowDecoder;
import io.github.jvmmw.save.RefLuaScriptsDecoder;
import io.github.sosgames.engine.lua.LuaOutput;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Addressed-event destination resolution (Batch BI W2) over the
 * decoded per-ref holder. Upstream pins: destination remap is a
 * content-file map lookup with miss-keeps-verbatim
 * (luaevents.cpp:91-93 @ f4bec41), generated refs (negative content
 * file) never carry one (formid.hpp:18 @ f4bec41), and the unset
 * marker (0,-1) is global, never local (formid.hpp:19).
 */
class LuaDestResolverTest {

    private static final RefLuaScriptsDecoder.DecodedRef CRATE =
            new RefLuaScriptsDecoder.DecodedRef("I:abode", "9:crate01:1.0, 2.0, 3.0",
                    9, 1, "crate01", List.of());
    private static final RefLuaScriptsDecoder.DecodedRef PLAYER =
            new RefLuaScriptsDecoder.DecodedRef("PLAY", "12:player:0.0, 0.0, 0.0",
                    12, 0, "player", List.of());
    private static final RefLuaScriptsDecoder.DecodedRef SPAWNED =
            new RefLuaScriptsDecoder.DecodedRef("e:-1,2", "77:scamp:0.0, 0.0, 0.0",
                    77, -1, "scamp", List.of());

    @Test
    void knownRefResolvesToPipeObjectKey() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE, PLAYER, SPAWNED));
        assertEquals(3, resolver.size());
        // Pipe form (LuaHandleRegistry.refKeyOf), the key the host
        // attaches local scripts under.
        assertEquals("I:abode|9:crate01:1.0, 2.0, 3.0", resolver.resolve(9, 1));
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));
        // Spawned/generated ref (content file -1) stays verbatim.
        assertEquals("e:-1,2|77:scamp:0.0, 0.0, 0.0", resolver.resolve(77, -1));
    }

    @Test
    void unknownAndUnsetResolveToNull() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(List.of(CRATE));
        assertNull(resolver.resolve(999, 1));   // unknown index
        assertNull(resolver.resolve(9, 2));     // known index, wrong content file
        assertNull(resolver.resolve(0, -1));    // unset global marker
        assertNull(resolver.resolve(77, -1));   // generated but not in holder
    }

    @Test
    void playerDestResolvesToPlayerKey() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE, PLAYER));
        // "player" is the key the host routes to the player queue
        // (LuaGameHost.playerKeyOf; app sets it at JvmMwApp:8553).
        assertEquals("player", resolver.resolve(12, 0));
    }

    @Test
    void contentFileOrderMismatchResolvesNothing() {
        // Registry in save order (content file 1); map says save 1
        // is current 3 (e.g. an esp moved). With the map, only
        // current-order destinations resolve.
        LuaDestResolver current = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE), Map.of(1, 3));
        assertEquals(CRATE.objectKey(), current.resolve(9, 3));
        // Save-order destination against the mapped registry: the
        // mismatch the integrator must not wire.
        assertNull(current.resolve(9, 1));

        // And the reverse pairing (unmapped registry, remapped
        // destination) misses the same way.
        LuaDestResolver verbatim = LuaDestResolver.fromDecodedRefs(List.of(CRATE));
        assertEquals(CRATE.objectKey(), verbatim.resolve(9, 1));
        assertNull(verbatim.resolve(9, 3));
    }

    @Test
    void remapMissKeepsSavedContentFileAndGeneratedUntouched() {
        // Upstream miss-keeps-verbatim (luaevents.cpp:91-93): a
        // content file absent from the map stays callable as saved.
        var odd = new RefLuaScriptsDecoder.DecodedRef("e:0,0", "5:odd:0.0, 0.0, 0.0",
                5, 7, "odd", List.of());
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                List.of(odd, SPAWNED), Map.of(1, 3));
        assertEquals(odd.objectKey(), resolver.resolve(5, 7));
        // Generated refs never translate, even with a map present.
        assertEquals(SPAWNED.objectKey(), resolver.resolve(77, -1));
        assertNull(resolver.resolve(77, 3));
    }

    @Test
    void absentInputAndDuplicatesFailOpen() {
        assertEquals(0, LuaDestResolver.fromDecodedRefs(null).size());
        assertNull(LuaDestResolver.fromDecodedRefs(null).resolve(9, 1));
        assertNull(LuaDestResolver.fromDecodedRefs(List.of()).resolve(9, 1));
        // Null map is the identity overload.
        assertEquals(CRATE.objectKey(),
                LuaDestResolver.fromDecodedRefs(List.of(CRATE), null).resolve(9, 1));

        // Duplicate RefNum: first holder entry wins.
        var dupe = new RefLuaScriptsDecoder.DecodedRef("e:5,5", "9:crate01:1.0, 2.0, 3.0",
                9, 1, "crate01", List.of());
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(List.of(CRATE, dupe));
        assertEquals(1, resolver.size());
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));

        // Null entries are skipped, never thrown on.
        LuaDestResolver withNull = LuaDestResolver.fromDecodedRefs(
                java.util.Arrays.asList(CRATE, null));
        assertEquals(1, withNull.size());
        assertEquals(CRATE.objectKey(), withNull.resolve(9, 1));
    }

    @Test
    void restoreEventsDeliversKnownSkipsUnknownAndRoutesPlayer() {
        LuaGameHost game = hostWith(Map.of(
                "local.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """,
                "player.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """));
        String crateKey = CRATE.objectKey();
        game.attachLocalScripts(crateKey, 5, List.of(entry("local.lua")));
        LuaScriptsConfig config = LuaScriptsConfig.parse("PLAYER: player.lua\n");
        game.attachPlayerScripts("player", 7, config.autostart(LuaScriptsConfig.Flag.PLAYER));

        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE, PLAYER));
        LuaGameHost.RestoreResult restored = game.restoreEvents(List.of(
                event("Ping", 9, 1),      // crate: local delivery
                event("Ping", 12, 0),     // player: player queue
                event("Ping", 999, 1)),   // unknown: skipped + counted
                resolver);
        assertEquals(2, restored.eventsDelivered());
        assertEquals(1, restored.eventsSkipped());

        game.update(0.016f);
        String localName = "local/" + hex(crateKey) + "/local.lua";
        assertEquals(1L, ((Number) game.script(localName).get("hits")).longValue());
        assertEquals(1L, ((Number) game.script("player/player.lua").get("hits")).longValue());
        game.dispose();
    }

    // ------------------------------------------------------------ helpers

    private static LuaGameHost hostWith(Map<String, String> files) {
        LuaGameHost game = new LuaGameHost(List.of());
        game.setOutput(LuaOutput.discard());
        game.setScriptSource(files::get);
        game.init();
        return game;
    }

    private static LuaScriptsConfig.Entry entry(String path) {
        return new LuaScriptsConfig.Entry(path, java.util.Set.of(), java.util.Set.of());
    }

    private static LuaInputWindowDecoder.DecodedEvent event(String name, int index,
            int contentFile) {
        return new LuaInputWindowDecoder.DecodedEvent(name, true, index, contentFile,
                null, true);
    }

    private static String hex(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16));
            out.append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }
}
