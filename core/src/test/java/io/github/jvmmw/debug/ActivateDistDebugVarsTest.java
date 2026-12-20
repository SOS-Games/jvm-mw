package io.github.jvmmw.debug;

import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Batch next14 slice 3 (Area D2) — the {@code DebugVars} half of the
 * {@code activate-dist} override knob. Drives the real shared engine
 * console ({@code io.github.sosgames.engine.core.DebugVars.shared()})
 * and the real {@code EngineConsole.run("debug.vars")} listing over
 * the real {@link DebugVars} statics, precedent
 * {@code EngineConsoleTest.java:54-87} (same {@code shared.set} calls,
 * same capture/restore-in-{@code finally} shape, same listing check).
 * Headless: no window, no GL, no scene.
 *
 * <p>Parent wiring under test (post-edit API, failure until it lands
 * is expected): {@code public static float activateDist =
 * f("activateDist", -1f)} mirroring the {@code merchantGold} absent
 * sentinel (field {@code DebugVars.java:71} current body; writer
 * {@code writeMerchantGold} {@code :234-243}: finite-only parse via
 * {@code Float.isFinite}, then {@code Math.max(-1f, v)}, junk keeps
 * the current value; register {@code :189}; dump {@code :364}).
 * {@code writeActivateDist} copies that shape;
 * {@code registerEngine} adds
 * {@code shared.register("activateDist", () -> Float.toString(activateDist),
 * DebugVars::writeActivateDist)} beside {@code :189};
 * {@code appendDump} ({@code :352-385}) appends {@code activateDist=}.
 * Semantics: −1/absent → GMST {@code iMaxActivateDist} logic in
 * {@code DoorSwing.maxActivateDistance(float, Object)} (sibling suite
 * {@code ActivateDistOverrideTest}); &ge; 0 wins, 0 legal (nothing in
 * range). Reads are per-pick with no caching, so a console set here
 * applies on the next E press.
 *
 * <p>Upstream anchors @ f4bec41: the knob is CLI-only upstream — int
 * default −1 ({@code apps/openmw/options.cpp:93} "activation distance
 * override", verified) → {@code setActivationDistanceOverride}
 * ({@code apps/openmw/main.cpp:157}) → {@code World} override
 * {@code >= 0} wins over the GMST int, 0 included
 * ({@code apps/openmw/mwworld/worldimp.cpp:883-891}, override test at
 * {@code :885-886}). {@code DebugVars} (property/env/local.properties
 * at class load, {@code DebugVars.java:403-433}, plus this console) is
 * the faithful Java analog; deliberately no {@code SettingsCatalog}
 * entry and no startup-arg flag in this slice (contract).
 *
 * <p>Stated limitations / deferred halves: static-init property/env
 * parsing ({@code -Djvmmw.debug.activateDist=500}) happens once at
 * class load and has no in-process precedent — setting the property
 * after load changes nothing here; that half (and the in-game range
 * checks: 500 stretches, 50 shrinks, 0 disables, unset leaves GMST
 * behavior incl. modded 256 untouched) is the GL/launcher close-out
 * in the contract, not exercised by this suite. The field is shared
 * static state: every mutating test captures {@code before} and
 * restores it in {@code finally}, then asserts restoration, mirroring
 * {@code EngineConsoleTest.java:58-87}.
 */
class ActivateDistDebugVarsTest {

    @Test
    void activateDistListsOnDebugVarsAndDump() {
        // EngineConsoleTest.java:54-57 precedent: the debug.vars listing
        // is built from the shared registry registerEngine() feeds
        // (EngineConsole.execute calls registerEngine(), EngineConsole.java:53-57).
        Json.Arr vars = exec("debug.vars").arr("vars");
        assertTrue(names(vars).contains("activateDist"));

        // appendDump (DebugVars.java:352-385) carries the knob beside
        // merchantGold (:364 in the current body).
        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains("activateDist="), dump.toString());
    }

    @Test
    void writerAcceptsValuesAndClampsBelowMinusOne() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.activateDist;
        try {
            shared.set("activateDist", "500");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
            // 0 is legal (nothing in range), matching override >= 0 upstream.
            shared.set("activateDist", "0");
            assertEquals(0f, DebugVars.activateDist, 1e-6f);
            // Below the absent sentinel: clamped to -1, never stored raw
            // (writeMerchantGold shape, DebugVars.java:238 Math.max(-1f, v)).
            shared.set("activateDist", "-9");
            assertEquals(-1f, DebugVars.activateDist, 1e-6f);
            shared.set("activateDist", "-1");
            assertEquals(-1f, DebugVars.activateDist, 1e-6f);
            // Fractional values parse and store as-is.
            shared.set("activateDist", "256.5");
            assertEquals(256.5f, DebugVars.activateDist, 1e-6f);
        } finally {
            shared.set("activateDist", Float.toString(before));
        }
        assertEquals(before, DebugVars.activateDist, 1e-6f);
    }

    @Test
    void writerIgnoresJunkAndNonFiniteValues() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.activateDist;
        try {
            shared.set("activateDist", "500");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
            // Unparseable input keeps the current value (catch-and-keep,
            // DebugVars.java:239-241 shape).
            shared.set("activateDist", "junk");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
            // Parseable but non-finite input is rejected by the isFinite
            // guard (DebugVars.java:237 shape): NaN/Infinity never stored.
            shared.set("activateDist", "NaN");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
            shared.set("activateDist", "Infinity");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
            shared.set("activateDist", "-Infinity");
            assertEquals(500f, DebugVars.activateDist, 1e-6f);
        } finally {
            shared.set("activateDist", Float.toString(before));
        }
        assertEquals(before, DebugVars.activateDist, 1e-6f);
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
