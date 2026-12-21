package io.github.jvmmw.debug;

import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Long-view speed knob: {@code reflectionDistance} (DebugVars) caps how
 * far land draws in the water-mirror pass. Mirrors
 * {@code ActivateDistDebugVarsTest} (shared engine console, real
 * statics, capture/restore in finally). Clamp [4096, 163840] matches
 * {@code exteriorViewDistance}; junk and non-finite input keep the
 * current value. Headless: no window, no GL.
 */
class ReflectionDistanceDebugVarsTest {

    @Test
    void reflectionDistanceListsOnDebugVarsAndDump() {
        Json.Arr vars = exec("debug.vars").arr("vars");
        assertTrue(names(vars).contains("reflectionDistance"));

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains("reflectionDistance="), dump.toString());
    }

    @Test
    void writerAcceptsValuesAndClamps() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        float before = DebugVars.reflectionDistance;
        try {
            shared.set("reflectionDistance", "24576");
            assertEquals(24576f, DebugVars.reflectionDistance, 1e-6f);
            shared.set("reflectionDistance", "100");
            assertEquals(4096f, DebugVars.reflectionDistance, 1e-6f);
            shared.set("reflectionDistance", "999999");
            assertEquals(163840f, DebugVars.reflectionDistance, 1e-6f);
            shared.set("reflectionDistance", "junk");
            assertEquals(163840f, DebugVars.reflectionDistance, 1e-6f);
            shared.set("reflectionDistance", "NaN");
            assertEquals(163840f, DebugVars.reflectionDistance, 1e-6f);
            shared.set("reflectionDistance", "Infinity");
            assertEquals(163840f, DebugVars.reflectionDistance, 1e-6f);
        } finally {
            shared.set("reflectionDistance", Float.toString(before));
        }
        assertEquals(before, DebugVars.reflectionDistance, 1e-6f);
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
