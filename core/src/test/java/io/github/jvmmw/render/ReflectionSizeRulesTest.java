package io.github.jvmmw.render;

import io.github.jvmmw.debug.DebugVars;
import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Quarter-resolution water reflection (fps-improvement lever 2,
 * first option). Pure sizing rules plus the default-off gate, in the
 * ReflectionHorizonRulesTest shape; no GL. Gate-off dimensions must
 * reproduce the pre-lever {@code Math.max(1, window / 2)} exactly.
 * The alternate-frame option stays unimplemented (see
 * ReflectionSizeRules). No fps claim: the GL shot protocol in
 * docs/fps-improvement.md is still owed before enabling by default.
 */
class ReflectionSizeRulesTest {

    @Test
    void divisorIsHalfByDefaultAndQuarterWhenGated() {
        assertEquals(2, ReflectionSizeRules.DEFAULT_DIVISOR);
        assertEquals(4, ReflectionSizeRules.QUARTER_DIVISOR);
        assertEquals(2, ReflectionSizeRules.divisor(false));
        assertEquals(4, ReflectionSizeRules.divisor(true));
    }

    @Test
    void gateOffMatchesPreLeverHalfSizeExactly() {
        int[] windows = {-3, 0, 1, 2, 3, 4, 5, 7, 640, 1023, 1024, 1280, 1920, 2560};
        for (int window : windows) {
            int preLever = Math.max(1, window / 2);
            assertEquals(preLever, ReflectionSizeRules.dimension(window, false),
                "window=" + window);
        }
    }

    @Test
    void gateOnIsQuarterSizeFlooredAtOne() {
        assertEquals(480, ReflectionSizeRules.dimension(1920, true));
        assertEquals(270, ReflectionSizeRules.dimension(1080, true));
        // Odd sizes integer-divide like the half path; tiny windows floor at 1.
        assertEquals(255, ReflectionSizeRules.dimension(1023, true));
        assertEquals(1, ReflectionSizeRules.dimension(3, true));
        assertEquals(1, ReflectionSizeRules.dimension(1, true));
        assertEquals(1, ReflectionSizeRules.dimension(0, true));
        assertEquals(1, ReflectionSizeRules.dimension(-8, true));
        // Quarter is never larger than half for any window.
        for (int window = 0; window <= 4096; window++) {
            assertTrue(ReflectionSizeRules.dimension(window, true)
                <= ReflectionSizeRules.dimension(window, false), "window=" + window);
        }
    }

    @Test
    void gateDefaultsOffListsAndRoundTrips() {
        assertFalse(DebugVars.reflectionQuarter);
        Json.Obj root = (Json.Obj) Json.parse(
            io.github.jvmmw.debug.EngineConsole.run("debug.vars"));
        assertTrue(root.bool("ok"), root.toString());
        StringBuilder names = new StringBuilder();
        Json.Arr vars = root.obj("data").arr("vars");
        for (int i = 0; i < vars.size(); i++) {
            names.append(((Json.Obj) vars.get(i)).str("name")).append('\n');
        }
        assertTrue(names.toString().contains("reflectionQuarter"));

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains(" reflectionQuarter=0"), dump.toString());

        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        boolean before = DebugVars.reflectionQuarter;
        try {
            shared.set("reflectionQuarter", "1");
            assertTrue(DebugVars.reflectionQuarter);
            shared.set("reflectionQuarter", "junk");
            assertFalse(DebugVars.reflectionQuarter);
            shared.set("reflectionQuarter", "true");
            assertTrue(DebugVars.reflectionQuarter);
            shared.set("reflectionQuarter", "0");
            assertFalse(DebugVars.reflectionQuarter);
        } finally {
            shared.set("reflectionQuarter", before ? "1" : "0");
        }
        assertEquals(before, DebugVars.reflectionQuarter);
    }
}
