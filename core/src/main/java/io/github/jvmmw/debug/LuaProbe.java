package io.github.jvmmw.debug;

import java.util.List;
import java.util.function.Supplier;

/**
 * Live Lua host readout for the engine console (mw.lua.scripts).
 * Bound by JvmMwApp once the Lua host exists; unbound headless.
 */
public final class LuaProbe {

    public record Snapshot(int globalScripts, int localObjects, int localScripts,
                           int errorCount, List<String> missingScripts,
                           List<String> loadFailures) {
    }

    private static volatile Supplier<Snapshot> supplier;

    private LuaProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier) {
        LuaProbe.supplier = supplier;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }
}
