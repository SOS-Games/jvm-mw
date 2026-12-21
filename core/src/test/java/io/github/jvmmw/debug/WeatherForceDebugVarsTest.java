package io.github.jvmmw.debug;

import io.github.sosgames.engine.console.Json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Debug weather force (batch next30 slice 1): {@code weatherForce}
 * lists on the shared debug console, clamps to [-1, 9] (auto plus the
 * ten weather indices), and keeps its value on junk input. Mirrors
 * {@code ReflectionDistanceDebugVarsTest}; capture/restore in finally.
 */
class WeatherForceDebugVarsTest {

    @Test
    void weatherForceListsOnDebugVarsAndDump() {
        Json.Arr vars = exec("debug.vars").arr("vars");
        assertTrue(names(vars).contains("weatherForce"));

        StringBuilder dump = new StringBuilder();
        DebugVars.appendDump(dump);
        assertTrue(dump.toString().contains("weatherForce="), dump.toString());
    }

    @Test
    void writerAcceptsValuesAndClamps() {
        io.github.sosgames.engine.core.DebugVars shared =
            io.github.sosgames.engine.core.DebugVars.shared();
        int before = DebugVars.weatherForce;
        try {
            shared.set("weatherForce", "3");
            assertEquals(3, DebugVars.weatherForce);
            shared.set("weatherForce", "99");
            assertEquals(9, DebugVars.weatherForce);
            shared.set("weatherForce", "-5");
            assertEquals(-1, DebugVars.weatherForce);
            shared.set("weatherForce", "junk");
            assertEquals(-1, DebugVars.weatherForce);
            shared.set("weatherForce", "2.5");
            assertEquals(-1, DebugVars.weatherForce);
        } finally {
            shared.set("weatherForce", Integer.toString(before));
        }
        assertEquals(before, DebugVars.weatherForce);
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
