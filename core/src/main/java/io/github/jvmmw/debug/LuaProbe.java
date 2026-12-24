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
                           List<String> loadFailures,
                           io.github.jvmmw.lua.LuaStageStats.Snapshot stages,
                           long uniqueScripts, long instances,
                           long cacheHits, long cacheMisses,
                           List<String> slowestStartup) {
        /** Pre-stage-stats shape (tests, early boot). */
        public Snapshot(int globalScripts, int localObjects, int localScripts,
                        int errorCount, List<String> missingScripts, List<String> loadFailures) {
            this(globalScripts, localObjects, localScripts, errorCount, missingScripts,
                    loadFailures, null, 0, 0, 0, 0, List.of());
        }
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
