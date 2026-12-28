package io.github.jvmmw.lua;

import io.github.jvmmw.save.CellRefScriptLocals;
import io.github.jvmmw.save.CellStateRemainders;
import io.github.jvmmw.save.LuaInputWindowDecoder;
import io.github.jvmmw.save.RefLuaScriptsDecoder;
import io.github.sosgames.engine.lua.LuaOutput;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Addressed-event destination coverage for refs without saved Lua
 * state (Batch W3). Decoded-path rows pin the Batch BI behaviour
 * byte-identically; fallback rows pin the verified upstream rule:
 * {@code load} queues every set destination
 * (luaevents.cpp:89-94 @ f4bec41) and delivery drops only when no
 * live pointer or no runtime scripts exist by then
 * (luaevents.cpp:45-51 @ f4bec41) — never because saved state was
 * absent. No GL is stubbed here, so no {@code Gdx.gl} state is
 * touched.
 */
class LuaDestResolverCoverageTest {

    private static final RefLuaScriptsDecoder.DecodedRef CRATE =
            new RefLuaScriptsDecoder.DecodedRef("I:abode", "9:crate01:1.0, 2.0, 3.0",
                    9, 1, "crate01", List.of());
    private static final RefLuaScriptsDecoder.DecodedRef PLAYER =
            new RefLuaScriptsDecoder.DecodedRef("PLAY", "12:player:0.0, 0.0, 0.0",
                    12, 0, "player", List.of());
    // Stateless refs: no decoded-holder entry exists for these.
    private static final CellStateRemainders.SpawnedRef STATELESS_SPAWNED =
            new CellStateRemainders.SpawnedRef("e:-1,2", "77:scamp:0.0, 0.0, 0.0",
                    77, -1, "scamp", 0f, 0f, 0f, 1);
    private static final CellStateRemainders.MovedBody STATELESS_MOVED =
            new CellStateRemainders.MovedBody("I:old", "I:new", 21, 2, "crate01",
                    "21:crate01:1.0, 0.0, 0.0", 1f, 0f, 0f, 0f, 0f, 0f, 1f, 1);
    private static final CellRefScriptLocals.Entry STATELESS_LOCALS =
            new CellRefScriptLocals.Entry("I:abode", "33:table:0.0, 0.0, 0.0",
                    33, 1, "table", List.of());
    private static final CellRefScriptLocals.Entry PLAYER_LOCALS =
            new CellRefScriptLocals.Entry("PLAY", "12:player:0.0, 0.0, 0.0",
                    12, 0, "player", List.of());
    private static final CellRefScriptLocals.Entry INVENTORY_LOCALS =
            new CellRefScriptLocals.Entry("PLAY", "inv0:iron sword",
                    15, 0, "iron sword", List.of());

    // -------------------------------------------- decoded regression

    @Test
    void decodedKnownPlayerAndGeneratedResolve() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE, PLAYER));
        assertEquals(2, resolver.size());
        assertEquals("I:abode|9:crate01:1.0, 2.0, 3.0", resolver.resolve(9, 1));
        assertEquals("player", resolver.resolve(12, 0));
    }

    @Test
    void decodedUnknownUnsetAndStatelessResolveToNull() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(List.of(CRATE));
        assertNull(resolver.resolve(999, 1));
        assertNull(resolver.resolve(9, 2));
        assertNull(resolver.resolve(0, -1));
        // Batch BI pinned behaviour: stateless refs skip without
        // fallback rows (the W3 factories below change only this).
        assertNull(resolver.resolve(77, -1));
        assertNull(resolver.resolve(21, 2));
        assertNull(resolver.resolve(33, 1));
    }

    @Test
    void decodedContentFileMapTranslationAndMismatch() {
        LuaDestResolver current = LuaDestResolver.fromDecodedRefs(
                List.of(CRATE), Map.of(1, 3));
        assertEquals(CRATE.objectKey(), current.resolve(9, 3));
        assertNull(current.resolve(9, 1));
        var odd = new RefLuaScriptsDecoder.DecodedRef("e:0,0", "5:odd:0.0, 0.0, 0.0",
                5, 7, "odd", List.of());
        LuaDestResolver miss = LuaDestResolver.fromDecodedRefs(
                List.of(odd), Map.of(1, 3));
        assertEquals(odd.objectKey(), miss.resolve(5, 7)); // miss keeps verbatim
    }

    @Test
    void decodedDuplicatesFirstWinsAndNullsSkipped() {
        assertEquals(0, LuaDestResolver.fromDecodedRefs(null).size());
        assertEquals(CRATE.objectKey(),
                LuaDestResolver.fromDecodedRefs(List.of(CRATE), null).resolve(9, 1));
        var dupe = new RefLuaScriptsDecoder.DecodedRef("e:5,5", "9:crate01:1.0, 2.0, 3.0",
                9, 1, "crate01", List.of());
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefs(
                Arrays.asList(CRATE, dupe, null));
        assertEquals(1, resolver.size());
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));
    }

    // -------------------------------------------- fallback coverage

    @Test
    void statelessSpawnedRefResolvesViaFallback() {
        List<LuaDestResolver.FallbackRef> fallback =
                LuaDestResolver.fallbackFromSpawnedRefs(List.of(STATELESS_SPAWNED));
        assertEquals(1, fallback.size());
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(CRATE), fallback);
        assertEquals(2, resolver.size());
        // Generated refnum (content file -1) stays verbatim.
        assertEquals("e:-1,2|77:scamp:0.0, 0.0, 0.0", resolver.resolve(77, -1));
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));
        assertNull(resolver.resolve(77, 3));
    }

    @Test
    void statelessMovedBodyResolvesToTargetCellKey() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(),
                LuaDestResolver.fallbackFromMovedBodies(List.of(STATELESS_MOVED)));
        assertEquals("I:new|21:crate01:1.0, 0.0, 0.0", resolver.resolve(21, 2));
        assertNull(resolver.resolve(21, 1));
    }

    @Test
    void statelessScriptLocalsResolveIncludingPlayerSelf() {
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(),
                LuaDestResolver.fallbackFromScriptLocals(
                        List.of(STATELESS_LOCALS, PLAYER_LOCALS, INVENTORY_LOCALS)));
        assertEquals("I:abode|33:table:0.0, 0.0, 0.0", resolver.resolve(33, 1));
        // Player-self mirrors DecodedRef.objectKey(): the player key.
        assertEquals("player", resolver.resolve(12, 0));
        // Kept inventory items are not the player-self entry.
        assertEquals("PLAY|inv0:iron sword", resolver.resolve(15, 0));
    }

    @Test
    void decodedPrecedenceOverFallbackAndFallbackDuplicates() {
        var fallbackDupe = new LuaDestResolver.FallbackRef(9, 1, "e:9,9|9:crate01:0.0, 0.0, 0.0");
        var fallbackSecond = new LuaDestResolver.FallbackRef(77, -1, "e:0,0|77:scamp:0.0, 0.0, 0.0");
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(CRATE),
                Arrays.asList(fallbackDupe,
                        new LuaDestResolver.FallbackRef(77, -1, "e:-1,2|77:scamp:0.0, 0.0, 0.0"),
                        fallbackSecond, null,
                        new LuaDestResolver.FallbackRef(55, 3, " ")));
        // Decoded crate wins the shared RefNum; fallback first wins
        // among themselves; blank rows never index.
        assertEquals(CRATE.objectKey(), resolver.resolve(9, 1));
        assertEquals("e:-1,2|77:scamp:0.0, 0.0, 0.0", resolver.resolve(77, -1));
        assertNull(resolver.resolve(55, 3));
        assertEquals(2, resolver.size());
    }

    @Test
    void fallbackContentFileRemapMatchesDecodedRule() {
        List<LuaDestResolver.FallbackRef> fallback = new java.util.ArrayList<>(
                LuaDestResolver.fallbackFromScriptLocals(List.of(STATELESS_LOCALS)));
        fallback.addAll(LuaDestResolver.fallbackFromSpawnedRefs(List.of(STATELESS_SPAWNED)));
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(CRATE), Map.of(1, 3), fallback);
        // Save-order fallback rows translate with the same map.
        assertEquals("I:abode|33:table:0.0, 0.0, 0.0", resolver.resolve(33, 3));
        assertNull(resolver.resolve(33, 1));
        // Generated fallback refs never translate.
        assertEquals("e:-1,2|77:scamp:0.0, 0.0, 0.0", resolver.resolve(77, -1));
        assertNull(resolver.resolve(0, -1));
    }

    @Test
    void fallbackHelpersSkipNullAndBlankIdentity() {
        assertTrue(LuaDestResolver.fallbackFromSpawnedRefs(null).isEmpty());
        assertTrue(LuaDestResolver.fallbackFromMovedBodies(null).isEmpty());
        assertTrue(LuaDestResolver.fallbackFromScriptLocals(null).isEmpty());
        var blankCell = new CellStateRemainders.SpawnedRef("", "1:x:0.0, 0.0, 0.0",
                1, -1, "x", 0f, 0f, 0f, 1);
        assertEquals(1, LuaDestResolver.fallbackFromSpawnedRefs(
                Arrays.asList(STATELESS_SPAWNED, blankCell, null)).size());
        // Null fallback input is exactly the decoded-only resolver.
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(CRATE), null);
        assertEquals(1, resolver.size());
        assertNull(resolver.resolve(77, -1));
    }

    // -------------------------------------------- host delivery

    @Test
    void hostDeliversStatelessEventWhenScriptsAttachedByDrain() {
        LuaGameHost game = hostWith(Map.of(
                "local.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """));
        String spawnedKey = "e:-1,2|77:scamp:0.0, 0.0, 0.0";
        game.attachLocalScripts(spawnedKey, 5, List.of(entry("local.lua")));
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(),
                LuaDestResolver.fallbackFromSpawnedRefs(List.of(STATELESS_SPAWNED)));
        LuaGameHost.RestoreResult restored = game.restoreEvents(List.of(
                event("Ping", 77, -1),   // stateless spawned ref: queued
                event("Ping", 999, 1)),  // unknown ref: skipped + counted
                resolver);
        assertEquals(1, restored.eventsDelivered());
        assertEquals(1, restored.eventsSkipped());
        game.update(0.016f);
        String localName = "local/" + hex(spawnedKey) + "/local.lua";
        assertEquals(1L, ((Number) game.script(localName).get("hits")).longValue());
        game.dispose();
    }

    @Test
    void hostQueuesStatelessEventButDropsAtDrainWithoutScripts() {
        // Upstream delivery rule (luaevents.cpp:45-51): queued at
        // load, dropped at delivery when no scripts are attached.
        // The host drain mirrors the drop; the decoded-only
        // resolver instead skips at restore (Batch BI pin).
        LuaDestResolver withFallback = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(),
                LuaDestResolver.fallbackFromSpawnedRefs(List.of(STATELESS_SPAWNED)));
        LuaGameHost game = hostWith(Map.of("local.lua", "return {}"));
        LuaGameHost.RestoreResult restored = game.restoreEvents(
                List.of(event("Ping", 77, -1)), withFallback);
        assertEquals(1, restored.eventsDelivered());
        assertEquals(0, restored.eventsSkipped());
        game.update(0.016f); // drain drops silently, no handler runs
        game.dispose();

        LuaGameHost bare = hostWith(Map.of("local.lua", "return {}"));
        LuaGameHost.RestoreResult skipped = bare.restoreEvents(
                List.of(event("Ping", 77, -1)),
                LuaDestResolver.fromDecodedRefs(List.of()));
        assertEquals(0, skipped.eventsDelivered());
        assertEquals(1, skipped.eventsSkipped());
        bare.dispose();
    }

    @Test
    void hostRoutesStatelessPlayerFallbackToPlayerQueue() {
        LuaGameHost game = hostWith(Map.of(
                "player.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """));
        LuaScriptsConfig config = LuaScriptsConfig.parse("PLAYER: player.lua\n");
        game.attachPlayerScripts("player", 7,
                config.autostart(LuaScriptsConfig.Flag.PLAYER));
        LuaDestResolver resolver = LuaDestResolver.fromDecodedRefsWithFallback(
                List.of(),
                LuaDestResolver.fallbackFromScriptLocals(List.of(PLAYER_LOCALS)));
        LuaGameHost.RestoreResult restored = game.restoreEvents(
                List.of(event("Ping", 12, 0)), resolver);
        assertEquals(1, restored.eventsDelivered());
        game.update(0.016f);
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
