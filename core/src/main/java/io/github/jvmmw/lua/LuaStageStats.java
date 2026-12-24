package io.github.jvmmw.lua;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * OpenMW lifecycle stage counts for Lua startup: parsed config entries by
 * flag, loaded instances and unique paths per container kind, LOCAL
 * instances by record type tag, {@code require()} reads, and active versus
 * inactive local-script objects. Cheap counters only; timers are load-time
 * nanosecond reads, nothing per frame.
 */
public final class LuaStageStats {

    public record StageSnapshot(long instances, int uniquePaths) {
    }

    public record Snapshot(long configMs, Map<String, Long> configByFlag,
                           Map<String, StageSnapshot> stages,
                           Map<String, Long> localByType,
                           long requireReads, int requireUniquePaths, long requireReadNs,
                           int activeLocalObjects, int inactiveLocalObjects) {
    }

    private long configMs;
    private final Map<String, Long> configByFlag = new LinkedHashMap<>();
    private final Map<LuaRuntimeContext.Kind, Long> instancesByKind =
            new EnumMap<>(LuaRuntimeContext.Kind.class);
    private final Map<LuaRuntimeContext.Kind, Set<String>> uniqueByKind =
            new EnumMap<>(LuaRuntimeContext.Kind.class);
    private final Map<String, Long> localByType = new LinkedHashMap<>();
    private final Set<String> requirePaths = new HashSet<>();
    private long requireReads;
    private long requireReadNs;
    private final Set<String> activeObjects = new HashSet<>();

    /** Latest parsed config: parse time and entry counts by flag. */
    public void noteConfig(LuaScriptsConfig config, long parseNanos) {
        configMs = Math.max(0, parseNanos) / 1_000_000L;
        configByFlag.clear();
        if (config == null) {
            return;
        }
        for (LuaScriptsConfig.Entry entry : config.entries()) {
            for (LuaScriptsConfig.Flag flag : LuaScriptsConfig.Flag.values()) {
                boolean present = switch (flag) {
                    case GLOBAL -> entry.isGlobal();
                    case CUSTOM -> entry.isCustom();
                    case PLAYER -> entry.isPlayer();
                    case MENU -> entry.isMenu();
                    case LOAD -> entry.isLoad();
                };
                if (present) {
                    configByFlag.merge(flag.name(), 1L, Long::sum);
                }
            }
            if (!entry.types().isEmpty()) {
                configByFlag.merge("TYPED", 1L, Long::sum);
            }
        }
    }

    public void noteLoaded(LuaRuntimeContext.Kind kind, String path) {
        instancesByKind.merge(kind, 1L, Long::sum);
        uniqueByKind.computeIfAbsent(kind, ignored -> new HashSet<>()).add(path);
    }

    public void noteLocalType(String typeTag, long loadedCount) {
        if (typeTag != null && !typeTag.isBlank() && loadedCount > 0) {
            localByType.merge(typeTag, loadedCount, Long::sum);
        }
    }

    public void noteRequire(String path, long readNanos) {
        requireReads++;
        requireReadNs += Math.max(0, readNanos);
        if (path != null) {
            requirePaths.add(path);
        }
    }

    public void noteObjectActive(String objectKey) {
        if (objectKey != null) {
            activeObjects.add(objectKey);
        }
    }

    public void noteObjectInactive(String objectKey) {
        if (objectKey != null) {
            activeObjects.remove(objectKey);
        }
    }

    public boolean isObjectActive(String objectKey) {
        return objectKey != null && activeObjects.contains(objectKey);
    }

    public Snapshot snapshot(int attachedLocalObjects) {
        Map<String, StageSnapshot> stages = new LinkedHashMap<>();
        for (LuaRuntimeContext.Kind kind : LuaRuntimeContext.Kind.values()) {
            stages.put(kind.name(),
                    new StageSnapshot(instancesByKind.getOrDefault(kind, 0L),
                            uniqueByKind.getOrDefault(kind, Set.of()).size()));
        }
        int active = 0;
        for (String key : activeObjects) {
            if (key != null) {
                active++;
            }
        }
        int inactive = Math.max(0, attachedLocalObjects - active);
        return new Snapshot(configMs, Map.copyOf(configByFlag), Map.copyOf(stages),
                Map.copyOf(localByType), requireReads, requirePaths.size(), requireReadNs,
                active, inactive);
    }
}
