package io.github.jvmmw.lua;

import io.github.jvmmw.save.LuaInputWindowDecoder;
import io.github.sosgames.engine.lua.LuaOutput;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saved-timer re-arm + pending-event redelivery (Batch BG) over
 * {@link LuaGameHost#restoreDecoded}. Upstream semantics pinned here:
 * timers carry absolute times re-queued verbatim on load and fired
 * when the clock reaches them, earliest first
 * (scriptscontainer.cpp:581-612,745-762 @ f4bec41), only while
 * unpaused (luamanagerimp.cpp:252-258 @ f4bec41); events split
 * global/local on the unset destination (luaevents.cpp:89-98,
 * formid.hpp:15 @ f4bec41).
 */
class LuaTimerRestoreTest {

    @Test
    void remainingTimeMath() {
        // 105 - 100 = 5 seconds remaining.
        assertEquals(5.0, LuaGameHost.remainingTime(105.0, 100.0), 1e-9);
        // Overdue by 5 (100 - 105 = -5) clamps to 0: fires next update.
        assertEquals(0.0, LuaGameHost.remainingTime(100.0, 105.0), 1e-9);
        // Exactly due: 100 - 100 = 0.
        assertEquals(0.0, LuaGameHost.remainingTime(100.0, 100.0), 1e-9);
        assertTrue(Double.isNaN(LuaGameHost.remainingTime(Double.NaN, 0.0)));
        assertTrue(Double.isNaN(LuaGameHost.remainingTime(1.0, Double.POSITIVE_INFINITY)));
    }

    @Test
    void simulationTimerFiresAtAbsoluteTimeNotBefore() {
        LuaGameHost game = hostWith(Map.of());
        game.loadScript("timers.lua", """
                fired = -1
                function onTimer(arg) fired = arg end
                """);
        AtomicReference<Double> sim = new AtomicReference<>(100.0);
        game.setSimulationTimeSupplier(sim::get);

        LuaGameHost.RestoreResult restored = game.restoreDecoded(result(
                List.of(group("timers.lua", timer(0, 105.0, "onTimer", 7L, true))), List.of()), null);
        assertEquals(1, restored.timersRearmed());
        assertEquals(0, restored.timersSkipped());
        assertEquals(1, game.pendingTimers().size());

        game.update(0.016f);
        // Clock at 100, timer at 105: not fired yet, still -1.
        assertEquals(-1L, ((Number) game.script("timers.lua").get("fired")).longValue());

        sim.set(105.0);
        game.update(0.016f);
        // Clock reached the absolute time 105: fired with saved arg 7.
        assertEquals(7L, ((Number) game.script("timers.lua").get("fired")).longValue());
        assertEquals(0, game.pendingTimers().size());
        game.dispose();
    }

    @Test
    void overdueTimerFiresOnNextUnpausedUpdateOnly() {
        LuaGameHost game = hostWith(Map.of());
        var script = game.loadScript("timers.lua", """
                fired = 0
                function onTimer(arg) fired = fired + 1 end
                """);
        game.setSimulationTimeSupplier(() -> 100.0);
        game.restoreDecoded(result(
                List.of(group("timers.lua", timer(0, 40.0, "onTimer", null, true))), List.of()), null);
        // Restore itself never fires, even though 40 < 100 is overdue.
        assertEquals(0L, num(script, "fired"));

        game.update(0.016f, true);
        // Paused: timers do not process (luamanagerimp.cpp:252 @ f4bec41).
        assertEquals(0L, num(script, "fired"));

        game.update(0.016f);
        // First unpaused update fires the overdue timer exactly once.
        assertEquals(1L, num(script, "fired"));
        game.dispose();
    }

    @Test
    void heldSimulationSlotDrivesTimersAfterLoadAll() {
        LuaGameHost game = hostWith(Map.of());
        game.loadScript("timers.lua", """
                fired = 0
                function onTimer(arg) fired = fired + 1 end
                """);
        // loadAll consumes the _simulationTime slot into the held clock.
        game.loadAll(Map.of("_simulationTime", 50.0));

        // One group carries both timers (a second group for the same
        // script would replace the first, by design).
        game.restoreTimers(null, List.of(group("timers.lua",
                timer(0, 40.0, "onTimer", null, true),
                timer(0, 60.0, "onTimer", null, true))));
        game.update(0.016f);
        // Held clock 50: the 40 timer is overdue and fired, the 60 waits.
        assertEquals(1L, ((Number) game.script("timers.lua").get("fired")).longValue());
        assertEquals(1, game.pendingTimers().size());

        // A live supplier now wins over the held slot.
        game.setSimulationTimeSupplier(() -> 60.0);
        game.update(0.016f);
        assertEquals(2L, ((Number) game.script("timers.lua").get("fired")).longValue());
        assertEquals(0, game.pendingTimers().size());
        game.dispose();
    }

    @Test
    void gameTimerHeldWithoutSupplierThenFires() {
        LuaGameHost game = hostWith(Map.of());
        game.loadScript("timers.lua", """
                fired = 0
                function onTimer(arg) fired = fired + 1 end
                """);
        game.restoreTimers(null, List.of(group("timers.lua", timer(1, 10.0, "onTimer", null, true))));
        game.update(0.016f);
        // No game clock source: held pending, never fired early.
        assertEquals(0L, ((Number) game.script("timers.lua").get("fired")).longValue());
        assertEquals(1, game.pendingTimers().size());
        assertTrue(game.pendingTimers().get(0).isGameTime());

        AtomicReference<Double> gameTime = new AtomicReference<>(9.0);
        game.setGameTimeSupplier(gameTime::get);
        game.update(0.016f);
        // Game clock 9 < 10: still waiting.
        assertEquals(0L, ((Number) game.script("timers.lua").get("fired")).longValue());
        gameTime.set(10.0);
        game.update(0.016f);
        // Game clock reached 10: fired once.
        assertEquals(1L, ((Number) game.script("timers.lua").get("fired")).longValue());
        game.dispose();
    }

    @Test
    void malformedTimersSkippedRawTypeReadsAsSimulation() {
        LuaGameHost game = hostWith(Map.of());
        var script = game.loadScript("timers.lua", """
                fired = 0
                function onTimer(arg) fired = fired + 1 end
                """);
        game.setSimulationTimeSupplier(() -> 100.0);

        LuaGameHost.RestoreResult restored = game.restoreTimers(null, List.of(group("timers.lua",
                timer(0, 1.0, "onTimer", null, false),                    // malformed argument
                timer(0, 1.0, "  ", null, true),                          // blank callback
                timer(0, Double.NaN, "onTimer", null, true),             // non-finite time
                timer(7, 1.0, "onTimer", null, true))));                 // raw type: else-branch = simulation
        // 1 rearmed (the raw-type timer), 3 skipped.
        assertEquals(1, restored.timersRearmed());
        assertEquals(3, restored.timersSkipped());

        game.update(0.016f);
        // The simulation-read timer was overdue at clock 100 and fired once.
        assertEquals(1L, num(script, "fired"));
        game.dispose();
    }

    @Test
    void absentAndUninitializedAreNoOps() {
        LuaGameHost cold = new LuaGameHost(List.of());
        cold.setOutput(LuaOutput.discard());
        // Before init: zero counts, no throw, mirroring loadAll.
        assertEquals(new LuaGameHost.RestoreResult(0, 0, 0, 0), cold.restoreDecoded(
                result(List.of(group("x.lua", timer(0, 1.0, "cb", null, true))), List.of()), null));
        assertEquals(0, cold.pendingTimers().size());

        LuaGameHost game = hostWith(Map.of());
        assertEquals(new LuaGameHost.RestoreResult(0, 0, 0, 0), game.restoreDecoded(null, null));
        assertEquals(new LuaGameHost.RestoreResult(0, 0, 0, 0),
                game.restoreDecoded(result(List.of(), List.of()), null));
        assertEquals(new LuaGameHost.RestoreResult(0, 0, 0, 0),
                game.restoreTimers("obj", null));
        game.update(0.016f); // no throw, nothing pending
        assertEquals(0, game.pendingTimers().size());
        game.dispose();
        cold.dispose();
    }

    @Test
    void secondRestoreIsIdempotent() {
        LuaGameHost game = hostWith(Map.of("timers.lua", """
                fired = 0
                hits = 0
                function onTimer(arg) fired = fired + 1 end
                return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                """));
        game.loadGlobalScripts(List.of("timers.lua"));
        game.setSimulationTimeSupplier(() -> 100.0);
        LuaInputWindowDecoder.Result decoded = result(
                List.of(group("timers.lua", timer(0, 1.0, "onTimer", null, true))),
                List.of(event("Ping", false, 0, 0, null, true)));

        game.restoreDecoded(decoded, null);
        game.restoreDecoded(decoded, null);
        // Replacement, not duplication: still exactly 1 pending timer.
        assertEquals(1, game.pendingTimers().size());

        game.update(0.016f);
        // One fire and one delivery, not two.
        assertEquals(1L, ((Number) game.script("timers.lua").get("fired")).longValue());
        assertEquals(1L, ((Number) game.script("timers.lua").get("hits")).longValue());
        game.dispose();
    }

    @Test
    void globalAndLocalEventsRedeliveredFailOpenPerEvent() {
        LuaGameHost game = hostWith(Map.of(
                "g.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """,
                "local.lua", """
                        hits = 0
                        return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                        """));
        game.loadGlobalScripts(List.of("g.lua"));
        game.attachLocalScripts("obj1", 5, List.of(entry("local.lua")));

        LuaInputWindowDecoder.Result decoded = result(List.of(), List.of(
                // Present FRMR but unset (0,-1): the upstream global marker.
                event("Ping", true, 0, -1, null, true),
                // Absent FRMR: also global.
                event("Ping", false, 0, 0, null, true),
                // Set destination resolving to obj1: local delivery.
                event("Ping", true, 5, 0, null, true),
                // Set destination resolving nowhere: skipped.
                event("Ping", true, 9, 0, null, true),
                // Malformed payload: skipped, never delivered as nil.
                event("Ping", false, 0, 0, null, false)));
        LuaGameHost.RestoreResult restored = game.restoreDecoded(decoded,
                (index, contentFile) -> index == 5 ? "obj1" : null);
        // 3 delivered (2 global + 1 local), 2 skipped (unresolved + malformed).
        assertEquals(3, restored.eventsDelivered());
        assertEquals(2, restored.eventsSkipped());

        game.update(0.016f);
        assertEquals(2L, ((Number) game.script("g.lua").get("hits")).longValue());
        String localName = "local/" + "6f626a31" + "/local.lua"; // hex("obj1")
        assertEquals(1L, ((Number) game.script(localName).get("hits")).longValue());
        game.dispose();
    }

    @Test
    void playerDestinationRoutesToPlayerQueue() {
        LuaGameHost game = hostWith(Map.of("player.lua", """
                hits = 0
                return { eventHandlers = { Ping = function(data) hits = hits + 1 end } }
                """));
        LuaScriptsConfig config = LuaScriptsConfig.parse("PLAYER: player.lua\n");
        game.attachPlayerScripts("player", 7, config.autostart(LuaScriptsConfig.Flag.PLAYER));

        LuaGameHost.RestoreResult restored = game.restoreEvents(
                List.of(event("Ping", true, 3, 0, null, true)),
                (index, contentFile) -> "player");
        assertEquals(1, restored.eventsDelivered());

        game.update(0.016f);
        assertEquals(1L, ((Number) game.script("player/player.lua").get("hits")).longValue());
        game.dispose();
    }

    @Test
    void localTimerRearmsUnderObjectKey() {
        LuaGameHost game = hostWith(Map.of("local.lua", """
                fired = -1
                function onTimer(arg) fired = arg end
                """));
        game.attachLocalScripts("obj1", 5, List.of(entry("local.lua")));
        game.setSimulationTimeSupplier(() -> 100.0);

        LuaGameHost.RestoreResult restored = game.restoreTimers("obj1",
                List.of(group("local.lua", timer(0, 1.0, "onTimer", 3L, true))));
        assertEquals(1, restored.timersRearmed());
        assertEquals("obj1", game.pendingTimers().get(0).objectKey());

        game.update(0.016f);
        String localName = "local/" + "6f626a31" + "/local.lua"; // hex("obj1")
        assertEquals(3L, ((Number) game.script(localName).get("fired")).longValue());
        game.dispose();
    }

    @Test
    void missingScriptAndThrowingCallbackFailOpen() {
        LuaGameHost game = hostWith(Map.of());
        var script = game.loadScript("timers.lua", """
                fired = 0
                function boom(arg) error("bang") end
                function onTimer(arg) fired = fired + 1 end
                """);
        game.setSimulationTimeSupplier(() -> 100.0);
        game.restoreDecoded(result(List.of(
                group("ghost.lua", timer(0, 1.0, "onTimer", null, true)),
                group("timers.lua",
                        timer(0, 1.0, "boom", null, true),
                        timer(0, 2.0, "onTimer", null, true))), List.of()), null);

        game.update(0.016f); // must not throw
        // Ghost dropped silently; boom failed logged; onTimer still fired.
        assertEquals(1L, num(script, "fired"));
        assertEquals(1, game.errorCount());
        assertEquals(0, game.pendingTimers().size());
        game.dispose();
    }

    @Test
    void noGameAndDisposeClearPendingTimers() {
        LuaGameHost game = hostWith(Map.of());
        game.loadScript("timers.lua", "function onTimer(arg) end");
        game.setSimulationTimeSupplier(() -> 0.0);
        game.restoreTimers(null, List.of(group("timers.lua", timer(0, 1000.0, "onTimer", null, true))));
        assertEquals(1, game.pendingTimers().size());
        game.noGame();
        assertEquals(0, game.pendingTimers().size());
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

    private static LuaInputWindowDecoder.DecodedTimer timer(int type, double time,
            String callback, Object argument, boolean decoded) {
        return new LuaInputWindowDecoder.DecodedTimer(type, time, callback, argument, decoded);
    }

    private static LuaInputWindowDecoder.TimerGroup group(String path,
            LuaInputWindowDecoder.DecodedTimer... timers) {
        return new LuaInputWindowDecoder.TimerGroup(path, List.of(timers));
    }

    private static LuaInputWindowDecoder.DecodedEvent event(String name, boolean hasDestRef,
            int index, int contentFile, Object data, boolean decoded) {
        return new LuaInputWindowDecoder.DecodedEvent(name, hasDestRef, index, contentFile, data, decoded);
    }

    private static LuaInputWindowDecoder.Result result(
            List<LuaInputWindowDecoder.TimerGroup> timers,
            List<LuaInputWindowDecoder.DecodedEvent> events) {
        return new LuaInputWindowDecoder.Result(Map.of("global", Map.of()), timers, events,
                false, 0.0, false, 0, 0, 0, 0, 0, 0);
    }

    private static long num(io.github.sosgames.engine.lua.LuaScript script, String global) {
        return ((Number) script.get(global)).longValue();
    }
}
