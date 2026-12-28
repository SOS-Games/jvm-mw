package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Alternate-frame water reflection (fps-improvement lever 2, second
 * option). Pure cadence rules plus the default-off gate, in the
 * ReflectionSizeRulesTest shape; no GL. Gate-off must render on
 * every frame (byte-identical to the pre-lever mirror). No fps
 * claim: the GL shot protocol in docs/fps-improvement.md is still
 * owed before enabling by default. Upstream @ f4bec41 has no
 * alternate-frame cadence (water.cpp:809-816 renders every visible
 * frame), so no parity is asserted.
 */
class ReflectionCadenceRulesTest {

    @Test
    void gateOffRendersEveryFrameRegardless() {
        // Identity: no combination of parity/validity may skip.
        for (long frame = -2; frame <= 5; frame++) {
            for (boolean valid : new boolean[] {false, true}) {
                for (boolean size : new boolean[] {false, true}) {
                    for (boolean water : new boolean[] {false, true}) {
                        assertTrue(ReflectionCadenceRules.shouldRender(
                                false, frame, valid, size, water),
                            "frame=" + frame + " valid=" + valid
                                + " size=" + size + " water=" + water);
                    }
                }
            }
        }
    }

    @Test
    void gateOnAlternatesRenderSkipRender() {
        // Simulate the renderer's stretch: validity starts false, a
        // render makes the target valid, a skip leaves it valid.
        boolean[] expected = {true, false, true, false, true, false};
        boolean valid = false;
        for (long frame = 0; frame < expected.length; frame++) {
            boolean render = ReflectionCadenceRules.shouldRender(
                true, frame, valid, false, false);
            assertEquals(expected[(int) frame], render, "frame=" + frame);
            if (render) {
                valid = true;
            }
        }
        // Even/odd parity holds for negative counters too.
        assertTrue(ReflectionCadenceRules.shouldRender(true, -2, true, false, false));
        assertFalse(ReflectionCadenceRules.shouldRender(true, -1, true, false, false));
    }

    @Test
    void forcedRefreshOnInvalidResizeAndWaterStateChange() {
        // Odd frames would skip; each forced condition renders anyway.
        assertTrue(ReflectionCadenceRules.shouldRender(true, 1, false, false, false));
        assertTrue(ReflectionCadenceRules.shouldRender(true, 3, true, true, false));
        assertTrue(ReflectionCadenceRules.shouldRender(true, 5, true, false, true));
        assertTrue(ReflectionCadenceRules.shouldRender(true, 7, false, true, true));
        // And even frames still render with nothing forced.
        assertTrue(ReflectionCadenceRules.shouldRender(true, 8, true, false, false));
    }

    @Test
    void quarterToggleReportsAsSizeChangeAndForcesRender() {
        // Interplay with reflectionQuarter: toggling the divisor
        // changes the target dimension, which the renderer reports
        // as sizeChanged, which the cadence rules force-render on.
        int half = ReflectionSizeRules.dimension(1920, false);
        int quarter = ReflectionSizeRules.dimension(1920, true);
        boolean sizeChanged = half != quarter;
        assertTrue(sizeChanged);
        assertTrue(ReflectionCadenceRules.shouldRender(
            true, 1, true, sizeChanged, false));
        // Same size (no toggle, no resize) on a skip frame stays a skip.
        assertFalse(ReflectionCadenceRules.shouldRender(true, 1, true, false, false));
    }

    @Test
    void gateDefaultsOffListsAndRoundTrips() {
        assertFalse(DebugVars.reflectionAlternateFrame);
        Json.Obj root = (Json.Obj) Json.parse(
            io.github.jvmmw.debug.EngineConsole.run("debug.vars"));
        assertTrue(root.bool("ok"), root.toString());
        StringBuilder names = new StringBuilder();
        Json.Arr vars = root.obj("data").arr("vars");
        for (int i = 0; i < vars.size(); i++) {
            names.append(((Json.Obj) vars.get(i)).str("name")).append('\n');
        }
        assertTrue(names.toString().contains("reflectionAlternateFrame"));

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains(" reflectionAlternateFrame=0"), dump.toString());

        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        boolean before = DebugVars.reflectionAlternateFrame;
        try {
            shared.set("reflectionAlternateFrame", "1");
            assertTrue(DebugVars.reflectionAlternateFrame);
            shared.set("reflectionAlternateFrame", "junk");
            assertFalse(DebugVars.reflectionAlternateFrame);
            shared.set("reflectionAlternateFrame", "true");
            assertTrue(DebugVars.reflectionAlternateFrame);
            shared.set("reflectionAlternateFrame", "0");
            assertFalse(DebugVars.reflectionAlternateFrame);
        } finally {
            shared.set("reflectionAlternateFrame", before ? "1" : "0");
        }
        assertEquals(before, DebugVars.reflectionAlternateFrame);
    }
}
