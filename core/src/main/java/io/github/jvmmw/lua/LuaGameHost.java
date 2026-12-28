package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.save.LuaInputWindowDecoder;
import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScript;
import io.github.sosgames.engine.lua.LuaScriptException;
import io.github.sosgames.engine.lua.ScriptLoadStats;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Game-side Lua host: mirrors OpenMW's LuaManager lifecycle
 * (apps/openmw/mwlua/luamanagerimp.cpp @ f4bec41) over the engine
 * {@link LuaHost}. One host, one thread (the engine host's rule).
 *
 * <p>Script containers mirror upstream: LOAD (onContentFilesLoaded),
 * GLOBAL, MENU, LOCAL (per object) and PLAYER (one object). The app
 * supplies autostart entries from {@link LuaScriptsConfig}
 * ({@code .omwscripts}), attaches local scripts per placed object and
 * player scripts to the player, and forwards engine happenings through
 * the {@code objectAdded}/{@code actorDied}/... methods. Handlers come
 * from each script's returned registration table
 * (scriptscontainer.cpp:127-187 @ f4bec41); plain global functions are
 * still honoured by the engine dispatch. Per-handler failures are logged
 * and counted, never thrown into the game loop
 * (scriptscontainer.hpp:248-263 @ f4bec41).</p>
 *
 * <p>DIFFERS: the engine has one module registry for all containers, so
 * package sets are the union for every kind instead of per-kind sets
 * (luabindings.cpp:31-99 @ f4bec41). onFrame still reaches global
 * scripts (upstream: MENU/PLAYER only).</p>
 *
 * <p>Saved serializable timers and pending events from an omwsave
 * import re-enter through {@link #restoreDecoded} (Batch BG): the
 * engine exposes no timer API, so timers are held host-side as
 * absolute-time specs and fired by callback name from {@link #update}
 * (upstream {@code scriptscontainer.cpp:581-612,745-762 @ f4bec41}),
 * and events are redelivered through the {@code send*Event} queues
 * ({@code luaevents.cpp:89-98 @ f4bec41}). Live {@code openmw.async}
 * timer creation stays unimplemented (see {@link AsyncBindings}).</p>
 */
public final class LuaGameHost {
    private static final Logger LOG = Logger.getLogger(LuaGameHost.class.getName());

    // Scripts that fail the same way every frame (missing API calls in
    // onFrame/onUpdate) used to dump a full traceback per dispatch.
    // Log the first failure of each kind in full, then a count.
    private final java.util.Map<String, java.util.concurrent.atomic.AtomicInteger> scriptFailureCounts =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger distinctFailuresFull =
            new java.util.concurrent.atomic.AtomicInteger();

    private void logScriptFailure(String what, LuaScriptException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage();
        String firstLine = message.lines().findFirst().orElse("");
        String key = what + "|" + firstLine;
        int count = scriptFailureCounts
                .computeIfAbsent(key, ignored -> new java.util.concurrent.atomic.AtomicInteger())
                .incrementAndGet();
        if (count == 1) {
            // Full tracebacks only for the first few distinct failures;
            // a cell attach can produce over a thousand distinct ones.
            if (distinctFailuresFull.incrementAndGet() <= 20) {
                LOG.log(Level.SEVERE, what + " failed", ex);
            } else {
                LOG.log(Level.SEVERE, what + " failed: " + firstLine);
            }
        } else if (count % 1000 == 0) {
            LOG.log(Level.SEVERE, "suppressed " + count + " repeated failures: "
                    + what + " (" + firstLine + ")");
        }
    }

    // OpenMW files/settings-default.cfg:1206 @ f4bec41 (instruction limit per call = 100000000),
    // applied in luamanagerimp.cpp:68-76 @ f4bec41 (createLuaStateSettings)
    public static final long OPENMW_INSTRUCTION_LIMIT_PER_CALL = 100_000_000L;

    /** Builds the per-script {@code openmw.self} module (localscripts.cpp @ f4bec41). */
    @FunctionalInterface
    public interface SelfFactory {
        LuaApiModule create(String objectKey, long handle, boolean player);
    }

    private record EngineEvent(Kind kind, String objectKey, String actorKey) {
        enum Kind { ON_ACTIVE, ON_INACTIVE, ON_ACTIVATE, ON_NEW_EXTERIOR, ON_PLAYER_ADDED }
    }

    private record QueuedEvent(String name, Object data) {
    }

    private final List<LuaBindingPackage> bindingPackages;
    private final long instructionLimitPerCall;
    private final LuaRuntimeContext context;
    private final List<String> missingScripts = new ArrayList<>();
    private final List<String> loadFailures = new ArrayList<>();

    private final LinkedHashMap<String, LuaScript> globalScripts = new LinkedHashMap<>();
    private final LinkedHashMap<String, LuaScript> loadScripts = new LinkedHashMap<>();
    private final LinkedHashMap<String, LuaScript> menuScripts = new LinkedHashMap<>();
    private final LinkedHashMap<String, LuaScript> playerScripts = new LinkedHashMap<>();
    private final LinkedHashMap<String, LinkedHashMap<String, LuaScript>> localScripts = new LinkedHashMap<>();
    private final LinkedHashMap<String, Map<String, Object>> pendingLocalStates = new LinkedHashMap<>();
    private final List<EngineEvent> engineEvents = new ArrayList<>();
    private final List<QueuedEvent> pendingGlobalEvents = new ArrayList<>();
    private final Map<String, List<QueuedEvent>> pendingLocalEvents = new LinkedHashMap<>();
    private final List<QueuedEvent> pendingPlayerEvents = new ArrayList<>();
    private final List<QueuedEvent> pendingMenuEvents = new ArrayList<>();

    // Batch BC slot consumers. Upstream writes both scalars in LUAM
    // (luamanagerimp.cpp:732-733 @ f4bec41) and consumes them on load
    // (:748-754): sim time into the clock, last-generated ref into the
    // world model (refusing a content-file ref). Keys mirror
    // save.LuaStateSection (package-private there); values are held so
    // loaded slots survive a native re-save even with no seam wired.
    static final String KEY_SIMULATION_TIME = "_simulationTime";
    static final String KEY_LAST_GENERATED_REF = "_lastGeneratedRef";

    private DoubleConsumer simulationTimeSetter;
    private DoubleSupplier simulationTimeSupplier;
    private Consumer<ItemRefNum> lastGeneratedRefSeeder;
    private Supplier<ItemRefNum> lastGeneratedRefSupplier;
    private boolean heldHasSimulationTime;
    private double heldSimulationTime;
    private boolean heldHasLastGeneratedRef;
    private ItemRefNum heldLastGeneratedRef;

    // Batch BG saved-timer re-arm + event redelivery. The engine host
    // exposes no timer API (LuaHost/LuaScript have no timer surface and
    // Lua functions cannot cross into Java), so serializable timers are
    // held host-side as absolute-time specs (upstream ESM::LuaTimer,
    // luascripts.hpp:75-87 @ f4bec41) and fired by callback name from
    // update(), mirroring ScriptsContainer queues
    // (scriptscontainer.cpp:745-762 @ f4bec41). restoredQueuedEvents
    // tracks, by identity, the still-queued events a restore enqueued
    // so a second restore replaces rather than duplicates them
    // (upstream LuaEvents::load clears its batches first,
    // luaevents.cpp:75 @ f4bec41).
    private DoubleSupplier gameTimeSupplier;
    private final List<PendingTimer> pendingTimers = new ArrayList<>();
    private final List<QueuedEvent> restoredQueuedEvents = new ArrayList<>();

    private LuaHost host;
    private final LuaStageStats stageStats = new LuaStageStats();
    private boolean pendingProfiler;
    private LuaScriptSource scriptSource;
    private SelfFactory selfFactory;
    private boolean initialized;
    private boolean disposed;
    private boolean globalScriptsStarted;
    private boolean pendingNewGame;
    private int errorCount;

    // OpenMW luamanagerimp.cpp:78-90 @ f4bec41 (LuaState is a member, created with the manager;
    // packages are only registered later, in initPreLoad/initPostLoad)
    public LuaGameHost(List<LuaBindingPackage> bindingPackages) {
        this(new LuaRuntimeContext(), bindingPackages, OPENMW_INSTRUCTION_LIMIT_PER_CALL);
    }

    public LuaGameHost(LuaRuntimeContext context, List<LuaBindingPackage> bindingPackages) {
        this(context, bindingPackages, OPENMW_INSTRUCTION_LIMIT_PER_CALL);
    }

    public LuaGameHost(List<LuaBindingPackage> bindingPackages, long instructionLimitPerCall) {
        this(new LuaRuntimeContext(), bindingPackages, instructionLimitPerCall);
    }

    public LuaGameHost(LuaRuntimeContext context, List<LuaBindingPackage> bindingPackages,
            long instructionLimitPerCall) {
        if (instructionLimitPerCall < 1) {
            throw new IllegalArgumentException("instructionLimitPerCall must be >= 1");
        }
        this.context = context == null ? new LuaRuntimeContext() : context;
        this.bindingPackages = bindingPackages == null ? List.of() : List.copyOf(bindingPackages);
        this.instructionLimitPerCall = instructionLimitPerCall;
        this.host = new LuaHost();
        this.host.setInstructionLimit(instructionLimitPerCall);
    }

    /** Shared dispatch context (set around every script call by this host). */
    public LuaRuntimeContext context() {
        return context;
    }

    /** Source for scripts by path, and the engine resolver for {@code require}. Set before {@link #init()}. */
    public synchronized void setScriptSource(LuaScriptSource scriptSource) {
        this.scriptSource = scriptSource;
    }

    /** OpenMW lifecycle stage counters (config, kinds, types, require, active objects). */
    public LuaStageStats stageStats() {
        return stageStats;
    }

    /** Engine load statistics (null before init). */
    public ScriptLoadStats loadStats() {
        return host == null ? null : host.loadStats();
    }

    /** Heavy per-call Lua profiler on/off (default off; applied at init if set early). */
    public synchronized void setProfilerEnabled(boolean enabled) {
        pendingProfiler = enabled;
        if (host != null) {
            host.setProfilerEnabled(enabled);
        }
    }

    public synchronized boolean isProfilerEnabled() {
        return host != null ? host.isProfilerEnabled() : pendingProfiler;
    }

    /** Per-script {@code openmw.self} builder for local/player scripts. Set before loading them. */
    public synchronized void setSelfFactory(SelfFactory selfFactory) {
        this.selfFactory = selfFactory;
    }

    /**
     * Simulation-clock restore seam (integrator-owned): receives the
     * finite {@code _simulationTime} slot from {@link #loadAll}
     * (upstream {@code luamanagerimp.cpp:750 @ f4bec41}). Null (the
     * default) leaves the clock untouched; the slot is still held for
     * {@link #saveAll}. E.g. {@code host.setSimulationTimeSetter(luaCore::setSimulationTime)}
     * with a {@code CoreSeam} that overrides {@code setSimulationTime}.
     */
    public synchronized void setSimulationTimeSetter(DoubleConsumer setter) {
        this.simulationTimeSetter = setter;
    }

    /**
     * Live simulation-clock supplier for {@link #saveAll} (upstream
     * write at {@code luamanagerimp.cpp:732 @ f4bec41}); when set, its
     * finite value wins over the held slot. Null falls back to held.
     */
    public synchronized void setSimulationTimeSupplier(DoubleSupplier supplier) {
        this.simulationTimeSupplier = supplier;
    }

    /**
     * Live game-clock supplier for re-armed GAME_TIME timers (upstream
     * {@code getGameTime()} at {@code luamanagerimp.cpp:254-257
     * @ f4bec41}). Null (the default) leaves game timers held pending:
     * with no known clock their remaining time is unknowable, so they
     * never fire rather than firing early. Mirrors
     * {@link #setSimulationTimeSupplier}; there is no held game-time
     * slot (upstream saves none in LUAM).
     */
    public synchronized void setGameTimeSupplier(DoubleSupplier supplier) {
        this.gameTimeSupplier = supplier;
    }

    /**
     * Last-generated-ref seed seam (integrator-owned): receives the
     * validated {@code _lastGeneratedRef} slot from {@link #loadAll}
     * (upstream {@code luamanagerimp.cpp:752-754 @ f4bec41}; a ref with
     * a content file is refused and never reaches this consumer). This
     * host owns no generator: the integrator seeds its own, e.g.
     * {@link LuaRefNumGeneratorHolder} via
     * {@link #setLastGeneratedRefGenerator(LuaRefNumGeneratorHolder)}.
     * Null (the default) only preserves the slot for {@link #saveAll}.
     */
    public synchronized void setLastGeneratedRefSeeder(Consumer<ItemRefNum> seeder) {
        this.lastGeneratedRefSeeder = seeder;
    }

    /**
     * Live last-generated-ref supplier for {@link #saveAll} (upstream
     * write at {@code luamanagerimp.cpp:733 @ f4bec41}); a non-null
     * value without a content file wins over the held slot. Null (or an
     * invalid live value) falls back to held.
     */
    public synchronized void setLastGeneratedRefSupplier(Supplier<ItemRefNum> supplier) {
        this.lastGeneratedRefSupplier = supplier;
    }

    /**
     * Register an app-owned {@link LuaRefNumGeneratorHolder} as
     * both ref seams at once: {@code holder::seed} as the
     * {@link #setLastGeneratedRefSeeder} consumer and
     * {@code holder::lastAssigned} as the
     * {@link #setLastGeneratedRefSupplier} supplier, mirroring
     * upstream's single world-model counter
     * ({@code PtrRegistry::mLastGenerated}, ptrregistry.hpp:73
     * @ f4bec41; written at luamanagerimp.cpp:733, restored at
     * :752-754 @ f4bec41). This method owns both slots: a later
     * seeder/supplier setter replaces its half, and {@code null}
     * clears both (the held slot still replays on {@link #saveAll},
     * so unwiring stays fail-open and byte-identical to the
     * pre-holder shape). The holder is confined to the main
     * thread; mint through it (or {@code holder.generator()}) on
     * that thread.
     */
    public synchronized void setLastGeneratedRefGenerator(LuaRefNumGeneratorHolder holder) {
        if (holder == null) {
            lastGeneratedRefSeeder = null;
            lastGeneratedRefSupplier = null;
        } else {
            lastGeneratedRefSeeder = holder::seed;
            lastGeneratedRefSupplier = holder::lastAssigned;
        }
    }

    public synchronized void setOutput(LuaOutput output) {
        if (host != null) {
            host.setOutput(output);
        }
    }

    // OpenMW luamanagerimp.cpp:107-125 @ f4bec41 (initPreLoad: common + load packages)
    // and luamanagerimp.cpp:154-162 @ f4bec41 (initPostLoad: global packages).
    // Here both steps collapse into one init because the engine host has a single
    // module registry; each binding slice registers via LuaBindingPackage.
    public synchronized void init() {
        if (disposed) {
            throw new IllegalStateException("LuaGameHost already disposed");
        }
        if (initialized) {
            throw new IllegalStateException("LuaGameHost already initialized");
        }
        if (scriptSource != null) {
            LuaScriptSource source = scriptSource;
            host.setResolver(path -> {
                long readStart = System.nanoTime();
                String text = source.read(path);
                stageStats.noteRequire(path, System.nanoTime() - readStart);
                return text;
            });
        }
        host.setProfilerEnabled(pendingProfiler);
        for (LuaBindingPackage bindingPackage : bindingPackages) {
            bindingPackage.register(host);
        }
        initialized = true;
    }

    public synchronized boolean initialized() {
        return initialized;
    }

    /** The engine host, or {@code null} after {@link #dispose()}. */
    public synchronized LuaHost host() {
        return host;
    }

    public synchronized LuaScript script(String name) {
        return host == null ? null : host.script(name);
    }

    /** Paths from script loading that had no source. */
    public synchronized List<String> missingScripts() {
        return List.copyOf(missingScripts);
    }

    /** {@code name: message} for scripts that failed to compile or run at load. */
    public synchronized List<String> loadFailures() {
        return List.copyOf(loadFailures);
    }

    /** Handler failures logged since init (upstream logs per failure and continues). */
    public synchronized int errorCount() {
        return errorCount;
    }

    public synchronized int globalScriptCount() {
        return globalScripts.size();
    }

    public synchronized int localScriptObjectCount() {
        return localScripts.size();
    }

    public synchronized int localScriptCount() {
        int count = 0;
        for (Map<String, LuaScript> byPath : localScripts.values()) {
            count += byPath.size();
        }
        return count;
    }

    // ---------------------------------------------------------------- loading

    // OpenMW scriptscontainer.hpp:130-134 @ f4bec41 (addCustomScript returns false when the
    // file is not found or has syntax errors; the remaining scripts still start).
    // Returns the number of scripts actually loaded.
    public synchronized int loadGlobalScripts(List<String> paths) {
        requireInitialized();
        int loaded = 0;
        if (paths == null) {
            return 0;
        }
        for (String path : paths) {
            if (loadInto(globalScripts, path, LuaRuntimeContext.Kind.GLOBAL, path, null, 0, false)) {
                loaded++;
            }
        }
        return loaded;
    }

    /** Load one script from inline source into the global container (tests, console snippets). */
    public synchronized LuaScript loadScript(String name, String source) {
        requireInitialized();
        context.set(LuaRuntimeContext.Kind.GLOBAL, name, null, 0);
        try {
            LuaScript script = host.load(name, source);
            globalScripts.put(name, script);
            return script;
        } finally {
            context.clear();
        }
    }

    /**
     * Autostart LOAD, MENU and GLOBAL entries from a parsed config
     * (luamanagerimp.cpp:127-177 @ f4bec41). LOAD scripts fire
     * onContentFilesLoaded once all of them are in. PLAYER and local
     * entries attach later through {@link #attachPlayerScripts} /
     * {@link #attachLocalScripts}. Returns scripts loaded.
     */
    public synchronized int loadConfigured(LuaScriptsConfig config) {
        requireInitialized();
        if (config == null) {
            return 0;
        }
        int loaded = 0;
        List<LuaScript> loads = new ArrayList<>();
        for (LuaScriptsConfig.Entry entry : config.autostart(LuaScriptsConfig.Flag.LOAD)) {
            LuaScript script = loadOne(loadScripts, entry.path(), LuaRuntimeContext.Kind.LOAD,
                    "load/" + entry.path(), null, 0, false);
            if (script != null) {
                loads.add(script);
                loaded++;
            }
        }
        for (LuaScript script : loads) {
            callEngine(script, LuaRuntimeContext.Kind.LOAD, null, 0, "onContentFilesLoaded");
        }
        for (LuaScriptsConfig.Entry entry : config.autostart(LuaScriptsConfig.Flag.MENU)) {
            if (loadOne(menuScripts, entry.path(), LuaRuntimeContext.Kind.MENU,
                    "menu/" + entry.path(), null, 0, false) != null) {
                loaded++;
            }
        }
        for (LuaScriptsConfig.Entry entry : config.autostart(LuaScriptsConfig.Flag.GLOBAL)) {
            if (loadOne(globalScripts, entry.path(), LuaRuntimeContext.Kind.GLOBAL,
                    entry.path(), null, 0, false) != null) {
                loaded++;
            }
        }
        return loaded;
    }

    /**
     * Attach local scripts to one object (luamanagerimp.cpp:628-646
     * objectAddedToScene @ f4bec41), firing onInit with no init data
     * (text configs carry none). Restores pending saved state when the
     * object was loaded from a save first (scriptscontainer.cpp:461-528).
     * Returns scripts newly loaded.
     */
    public synchronized int attachLocalScripts(String objectKey, long handle,
            List<LuaScriptsConfig.Entry> entries) {
        return attachLocalScripts(objectKey, handle, entries, null);
    }

    /** As {@link #attachLocalScripts(String, long, List)} with the record type tag for stage stats. */
    public synchronized int attachLocalScripts(String objectKey, long handle,
            List<LuaScriptsConfig.Entry> entries, String typeTag) {
        requireInitialized();
        if (objectKey == null || entries == null || entries.isEmpty()) {
            return 0;
        }
        LinkedHashMap<String, LuaScript> byPath =
                localScripts.computeIfAbsent(objectKey, key -> new LinkedHashMap<>());
        int loaded = 0;
        for (LuaScriptsConfig.Entry entry : entries) {
            String name = "local/" + hex(objectKey) + "/" + entry.path();
            LuaScript script = loadOne(byPath, entry.path(), LuaRuntimeContext.Kind.LOCAL,
                    name, objectKey, handle, false);
            if (script != null) {
                loaded++;
                restorePendingState(objectKey, entry.path(), script);
            }
        }
        stageStats.noteLocalType(typeTag, loaded);
        return loaded;
    }

    /** Attach PLAYER scripts to the player object (luamanagerimp.cpp:417-434 @ f4bec41). */
    public synchronized int attachPlayerScripts(String playerKey, long handle,
            List<LuaScriptsConfig.Entry> entries) {
        requireInitialized();
        if (entries == null) {
            return 0;
        }
        int loaded = 0;
        for (LuaScriptsConfig.Entry entry : entries) {
            LuaScript script = loadOne(playerScripts, entry.path(), LuaRuntimeContext.Kind.PLAYER,
                    "player/" + entry.path(), playerKey, handle, true);
            if (script != null) {
                loaded++;
                restorePendingState(playerKey, entry.path(), script);
            }
        }
        return loaded;
    }

    /** True when the object currently has local scripts attached. */
    public synchronized boolean hasLocalScripts(String objectKey) {
        Map<String, LuaScript> byPath = localScripts.get(objectKey);
        return byPath != null && !byPath.isEmpty();
    }

    /** True when this exact script path is attached to the object (ObjectBindings.hasScript). */
    public synchronized boolean hasLocalScript(String objectKey, String path) {
        Map<String, LuaScript> byPath = localScripts.get(objectKey);
        return byPath != null && byPath.containsKey(path);
    }

    /** Detach one local script: unload its env and forget it (ObjectBindings.removeScript). */
    public synchronized boolean removeLocalScript(String objectKey, String path) {
        Map<String, LuaScript> byPath = localScripts.get(objectKey);
        if (byPath == null) {
            return false;
        }
        LuaScript script = byPath.remove(path);
        if (script == null) {
            return false;
        }
        try {
            host.reload(script.name(), "");
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "removing " + script.name() + " failed", ex);
        }
        if (byPath.isEmpty()) {
            localScripts.remove(objectKey);
        }
        return true;
    }

    // ---------------------------------------------------------------- engine events (queued, drained in update)

    // OpenMW luamanagerimp.cpp:628-661 @ f4bec41 (objectAdded/objectRemoved queue OnActive/OnInactive).
    public synchronized void objectAdded(String objectKey) {
        if (objectKey != null && hasLocalScripts(objectKey)) {
            stageStats.noteObjectActive(objectKey);
            engineEvents.add(new EngineEvent(EngineEvent.Kind.ON_ACTIVE, objectKey, null));
        }
    }

    /** OnInactive fires only when the object is still in the world model (upstream condition). */
    public synchronized void objectRemoved(String objectKey, boolean stillInWorld) {
        if (objectKey != null && stillInWorld && hasLocalScripts(objectKey)) {
            stageStats.noteObjectInactive(objectKey);
            engineEvents.add(new EngineEvent(EngineEvent.Kind.ON_INACTIVE, objectKey, null));
        }
    }

    /** Stage snapshot for mw.lua.scripts and the startup summary. */
    public LuaStageStats.Snapshot stageSnapshot() {
        return stageStats.snapshot(localScriptObjectCount());
    }

    // OpenMW luamanagerimp.cpp:87-90 @ f4bec41 (objectActivated -> OnActivate).
    public synchronized void objectActivated(String objectKey, String actorKey) {
        engineEvents.add(new EngineEvent(EngineEvent.Kind.ON_ACTIVATE, objectKey, actorKey));
    }

    // OpenMW luamanagerimp.cpp:105-108 @ f4bec41 (exteriorCreated -> OnNewExterior).
    public synchronized void newExterior() {
        engineEvents.add(new EngineEvent(EngineEvent.Kind.ON_NEW_EXTERIOR, null, null));
    }

    // OpenMW luamanagerimp.cpp:417-434 @ f4bec41 (setupPlayer -> onPlayerAdded).
    public synchronized void playerAdded() {
        engineEvents.add(new EngineEvent(EngineEvent.Kind.ON_PLAYER_ADDED, null, null));
    }

    // OpenMW luamanagerimp.cpp:482-487 @ f4bec41 (actorDied -> local "Died" event; scripts stay).
    public synchronized void actorDied(String objectKey) {
        if (objectKey != null) {
            pendingLocalEvents.computeIfAbsent(objectKey, key -> new ArrayList<>())
                    .add(new QueuedEvent("Died", Map.of("object", objectKey)));
        }
    }

    // OpenMW luamanagerimp.cpp:585-626 @ f4bec41 (onHit -> local "Hit" event).
    // DIFFERS: event data carries object keys, not live object tables.
    public synchronized void onHit(String targetKey, String attackerKey) {
        if (targetKey != null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("object", targetKey);
            data.put("attacker", attackerKey);
            data.put("successfulHit", true);
            pendingLocalEvents.computeIfAbsent(targetKey, key -> new ArrayList<>())
                    .add(new QueuedEvent("Hit", data));
        }
    }

    // ---------------------------------------------------------------- lua events (queued, drained in update)

    // OpenMW luaevents.hpp:37-60 @ f4bec41 (sendGlobalEvent/sendLocalEvent batches).
    public synchronized void sendGlobalEvent(String eventName, Object eventData) {
        if (eventName != null) {
            pendingGlobalEvents.add(new QueuedEvent(eventName, eventData));
        }
    }

    public synchronized void sendLocalEvent(String objectKey, String eventName, Object eventData) {
        if (objectKey != null && eventName != null) {
            pendingLocalEvents.computeIfAbsent(objectKey, key -> new ArrayList<>())
                    .add(new QueuedEvent(eventName, eventData));
        }
    }

    public synchronized void sendPlayerEvent(String eventName, Object eventData) {
        if (eventName != null) {
            pendingPlayerEvents.add(new QueuedEvent(eventName, eventData));
        }
    }

    // OpenMW player.cpp:420-423 @ f4bec41 (sendMenuEvent -> menu scripts).
    public synchronized void sendMenuEvent(String eventName, Object eventData) {
        if (eventName != null) {
            pendingMenuEvents.add(new QueuedEvent(eventName, eventData));
        }
    }

    // ---------------------------------------------------------------- frame hooks

    // OpenMW luamanagerimp.cpp:214-280 @ f4bec41 (update drains events, then onUpdate per container).
    // Timers (ScriptsContainer::updateTimers) pause with the world; onUpdate gets 0 when paused
    // (luamanagerimp.cpp:252-258 @ f4bec41).
    public synchronized void update(float dt) {
        update(dt, false);
    }

    public synchronized void update(float dt, boolean paused) {
        if (!initialized || disposed) {
            return;
        }
        drainEngineEvents();
        drainLuaEvents();
        // Upstream processes timers only while unpaused
        // (luamanagerimp.cpp:252-258 @ f4bec41), before onUpdate.
        // DIFFERS: upstream fires timers before event handlers; this
        // host keeps its existing drain order and fires after.
        if (!paused) {
            processTimers();
        }
        float handlerDt = paused ? 0f : dt;
        for (LuaScript script : List.copyOf(globalScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0, "onUpdate", handlerDt);
        }
        for (Map.Entry<String, LinkedHashMap<String, LuaScript>> entry : List.copyOf(localScripts.entrySet())) {
            for (LuaScript script : List.copyOf(entry.getValue().values())) {
                callEngine(script, LuaRuntimeContext.Kind.LOCAL, entry.getKey(), selfHandleOf(script), "onUpdate", handlerDt);
            }
        }
        for (LuaScript script : List.copyOf(playerScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.PLAYER, playerKeyOf(), selfHandleOf(script), "onUpdate", handlerDt);
        }
        for (LuaScript script : List.copyOf(menuScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.MENU, null, 0, "onUpdate", handlerDt);
        }
    }

    // OpenMW luamanagerimp.cpp:307-346 @ f4bec41 (synchronizedUpdate: pending onNewGame at its
    // start, then onFrame for MENU/PLAYER). DIFFERS: globals also receive onFrame (legacy).
    public synchronized void synchronizedUpdate(float dt) {
        if (!initialized || disposed) {
            return;
        }
        if (pendingNewGame) {
            pendingNewGame = false;
            for (LuaScript script : List.copyOf(globalScripts.values())) {
                callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0, "onNewGame");
            }
        }
        for (LuaScript script : List.copyOf(menuScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.MENU, null, 0, "onFrame", dt);
        }
        for (LuaScript script : List.copyOf(playerScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.PLAYER, playerKeyOf(), selfHandleOf(script), "onFrame", dt);
        }
        for (LuaScript script : List.copyOf(globalScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0, "onFrame", dt);
        }
    }

    // OpenMW luamanagerimp.cpp:436-443 @ f4bec41 (newGameStarted only queues the flag here;
    // the handler runs in synchronizedUpdate so scripts can still move the player first)
    public synchronized void newGameStarted() {
        pendingNewGame = true;
        globalScriptsStarted = true;
    }

    // OpenMW luamanagerimp.cpp:445-452 @ f4bec41 (gameLoaded marks global scripts started;
    // per-script onLoad runs through loadAll below, as in ScriptsContainer::load).
    public synchronized void gameLoaded() {
        globalScriptsStarted = true;
        for (LuaScript script : List.copyOf(menuScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.MENU, null, 0, "onStateChanged", "gameLoaded");
        }
    }

    // OpenMW luamanagerimp.cpp:454-459 @ f4bec41 (gameEnded: menu state-change notification).
    public synchronized void gameEnded() {
        for (LuaScript script : List.copyOf(menuScripts.values())) {
            callEngine(script, LuaRuntimeContext.Kind.MENU, null, 0, "onStateChanged", "gameEnded");
        }
    }

    // OpenMW luamanagerimp.cpp:461-465 @ f4bec41 (noGame calls clear(): unload every script).
    // The engine host has no unload API; reloading an empty chunk drops the env,
    // its handlers, and its published interface.
    public synchronized void noGame() {
        pendingNewGame = false;
        globalScriptsStarted = false;
        engineEvents.clear();
        pendingGlobalEvents.clear();
        pendingLocalEvents.clear();
        pendingPlayerEvents.clear();
        pendingMenuEvents.clear();
        pendingLocalStates.clear();
        pendingTimers.clear();
        restoredQueuedEvents.clear();
        heldHasSimulationTime = false;
        heldHasLastGeneratedRef = false;
        heldLastGeneratedRef = null;
        unloadAll(globalScripts);
        unloadAll(loadScripts);
        unloadAll(menuScripts);
        unloadAll(playerScripts);
        for (LinkedHashMap<String, LuaScript> byPath : localScripts.values()) {
            unloadAll(byPath);
        }
        globalScripts.clear();
        loadScripts.clear();
        menuScripts.clear();
        playerScripts.clear();
        localScripts.clear();
    }

    // ---------------------------------------------------------------- saved timers + events (Batch BG)

    /**
     * One re-armed serializable timer: an absolute-time spec mirroring
     * upstream {@code ESM::LuaTimer} ({@code luascripts.hpp:75-87
     * @ f4bec41}: type 0 simulation / 1 game, absolute {@code mTime},
     * callback name, serialized argument — here the decoder's native
     * argument value, {@code null} for a nil argument). Any raw type
     * other than 1 reads as simulation, mirroring the load
     * else-branch ({@code scriptscontainer.cpp:598-601 @ f4bec41}).
     * {@code objectKey} is {@code null} for the global container.
     */
    public record PendingTimer(String objectKey, String scriptPath, int type,
                               double time, String callbackName, Object argument) {
        public PendingTimer {
            scriptPath = scriptPath == null ? "" : scriptPath;
            callbackName = callbackName == null ? "" : callbackName;
        }

        /** True for GAME_TIME timers; every other raw type is simulation time. */
        public boolean isGameTime() {
            return type == 1;
        }
    }

    /**
     * Resolves a saved local event's destination RefNum to the object
     * key {@link #sendLocalEvent} queues under (integrator-owned: the
     * host has no RefNum-to-object map). Return {@code null} (or throw)
     * to skip that event fail-open. The returned player key routes to
     * the player queue instead of a local queue.
     */
    @FunctionalInterface
    public interface DestResolver {
        String resolve(int destRefIndex, int destRefContentFile);
    }

    /** Outcome of a restore call: counts of re-armed/queued vs skipped entries. */
    public record RestoreResult(int timersRearmed, int timersSkipped,
                                int eventsDelivered, int eventsSkipped) {
    }

    /** Remaining seconds until an absolute timer time; 0 when overdue, NaN when either input is non-finite. */
    public static double remainingTime(double absoluteTime, double now) {
        if (!Double.isFinite(absoluteTime) || !Double.isFinite(now)) {
            return Double.NaN;
        }
        return Math.max(0.0, absoluteTime - now);
    }

    /** Upstream {@code FormId::isSet} ({@code formid.hpp:15 @ f4bec41}): the unset global marker is (0, -1). */
    static boolean destIsSet(int index, int contentFile) {
        return index != 0 || contentFile != -1;
    }

    /**
     * Re-arm the decoded global timers and redeliver the decoded
     * pending events from an omwsave import (the integrator seam in
     * {@link LuaInputWindowDecoder.Result}). Call AFTER
     * {@link #loadAll} so the {@code _simulationTime} slot has been
     * consumed into the held clock. Timers are queued host-side by
     * absolute time (never fired during restore) and fire by callback
     * name from {@link #update} once their clock reaches the saved
     * time — upstream re-queues the verbatim absolute {@code mTime}
     * ({@code scriptscontainer.cpp:581-612 @ f4bec41}) and fires while
     * {@code front.mTime <= time} ({@code :745-762}); overdue timers
     * therefore fire on the next unpaused update. Events go through
     * the same queues {@link #sendGlobalEvent} /
     * {@link #sendLocalEvent} feed: a destination that
     * {@link #destIsSet} reads as unset (or an absent FRMR) is global
     * ({@code luaevents.cpp:89-98 @ f4bec41}), otherwise the resolver
     * maps the RefNum to an object key. Fail-open per entry: a timer
     * with a malformed argument ({@code decoded=false}), blank
     * callback, or non-finite time is skipped (upstream drops timers
     * whose argument fails to deserialize,
     * {@code scriptscontainer.cpp:589-606 @ f4bec41}); an event with a
     * malformed payload is skipped rather than delivered with a
     * fabricated nil (DIFFERS: upstream re-queues the raw bytes,
     * {@code luaevents.cpp:81-98 @ f4bec41}, but the native decode
     * already failed so no honest payload remains). A second restore
     * replaces the first restore's still-pending timers per script
     * and still-queued events instead of duplicating them. Absent
     * input (null result, uninitialized or disposed host) is a no-op
     * with zero counts, mirroring {@link #loadAll}.
     */
    public synchronized RestoreResult restoreDecoded(LuaInputWindowDecoder.Result decoded,
                                                     DestResolver destResolver) {
        if (!initialized || disposed || decoded == null) {
            return new RestoreResult(0, 0, 0, 0);
        }
        int rearmed = 0;
        int timersSkipped = 0;
        for (LuaInputWindowDecoder.TimerGroup group : decoded.timers()) {
            int[] counts = rearmGroup(null, group);
            rearmed += counts[0];
            timersSkipped += counts[1];
        }
        int[] events = restoreEventsInternal(decoded.events(), destResolver);
        return new RestoreResult(rearmed, timersSkipped, events[0], events[1]);
    }

    /**
     * Re-arm decoded timers for one container: {@code null}/blank
     * {@code objectKey} is the global container, any other key is a
     * local/player object key (the integrator extracts these groups
     * from the per-ref decoder, keyed by its object key). Replaces
     * that script's still-pending timers; see {@link #restoreDecoded}
     * for the per-timer fail-open rules.
     */
    public synchronized RestoreResult restoreTimers(String objectKey,
            List<LuaInputWindowDecoder.TimerGroup> groups) {
        if (!initialized || disposed || groups == null) {
            return new RestoreResult(0, 0, 0, 0);
        }
        String key = objectKey == null || objectKey.isBlank() ? null : objectKey;
        int rearmed = 0;
        int skipped = 0;
        for (LuaInputWindowDecoder.TimerGroup group : groups) {
            int[] counts = rearmGroup(key, group);
            rearmed += counts[0];
            skipped += counts[1];
        }
        return new RestoreResult(rearmed, skipped, 0, 0);
    }

    /**
     * Redeliver decoded pending events through the
     * {@code send*Event} queues; see {@link #restoreDecoded} for the
     * destination and fail-open rules. A destination resolving to the
     * player key is queued as a player event (upstream delivers
     * player-addressed locals through the player container).
     */
    public synchronized RestoreResult restoreEvents(
            List<LuaInputWindowDecoder.DecodedEvent> events, DestResolver destResolver) {
        if (!initialized || disposed) {
            return new RestoreResult(0, 0, 0, 0);
        }
        int[] counts = restoreEventsInternal(events, destResolver);
        return new RestoreResult(0, 0, counts[0], counts[1]);
    }

    /** Snapshot of the re-armed timers still awaiting their absolute time, in re-arm order. */
    public synchronized List<PendingTimer> pendingTimers() {
        return List.copyOf(pendingTimers);
    }

    // Replace-before-add per (container, script path) is what makes a
    // second restore idempotent. Validation mirrors the load path:
    // malformed argument drops the timer (scriptscontainer.cpp:589-606
    // @ f4bec41); blank callback can never resolve (the lookup at
    // :727-730 @ f4bec41); non-finite absolute times never compare
    // sensibly against a clock.
    private int[] rearmGroup(String objectKey, LuaInputWindowDecoder.TimerGroup group) {
        String path = group == null ? "" : group.scriptPath();
        List<LuaInputWindowDecoder.DecodedTimer> timers = group == null ? List.of() : group.timers();
        pendingTimers.removeIf(pending -> Objects.equals(pending.objectKey(), objectKey)
                && pending.scriptPath().equals(path));
        int rearmed = 0;
        int skipped = 0;
        if (path.isBlank()) {
            return new int[] {0, timers.size()};
        }
        for (LuaInputWindowDecoder.DecodedTimer timer : timers) {
            if (timer == null || !timer.decoded()
                    || timer.callbackName() == null || timer.callbackName().isBlank()
                    || !Double.isFinite(timer.time())) {
                skipped++;
                continue;
            }
            pendingTimers.add(new PendingTimer(objectKey, path, timer.type(), timer.time(),
                    timer.callbackName(), timer.argument()));
            rearmed++;
        }
        return new int[] {rearmed, skipped};
    }

    private int[] restoreEventsInternal(List<LuaInputWindowDecoder.DecodedEvent> events,
                                        DestResolver destResolver) {
        purgeRestoredQueuedEvents();
        int delivered = 0;
        int skipped = 0;
        if (events == null) {
            return new int[] {0, 0};
        }
        for (LuaInputWindowDecoder.DecodedEvent event : events) {
            if (event == null || !event.decoded()
                    || event.name() == null || event.name().isBlank()) {
                skipped++;
                continue;
            }
            boolean local = event.hasDestRef()
                    && destIsSet(event.destRefIndex(), event.destRefContentFile());
            if (!local) {
                QueuedEvent queued = new QueuedEvent(event.name(), event.data());
                pendingGlobalEvents.add(queued);
                restoredQueuedEvents.add(queued);
                delivered++;
                continue;
            }
            String key = null;
            if (destResolver != null) {
                try {
                    key = destResolver.resolve(event.destRefIndex(), event.destRefContentFile());
                } catch (RuntimeException ex) {
                    LOG.log(Level.WARNING, "event destination resolver failed for "
                            + event.name(), ex);
                }
            }
            if (key == null || key.isBlank()) {
                skipped++;
                continue;
            }
            QueuedEvent queued = new QueuedEvent(event.name(), event.data());
            if (key.equals(playerKeyOf())) {
                pendingPlayerEvents.add(queued);
            } else {
                pendingLocalEvents.computeIfAbsent(key, k -> new ArrayList<>()).add(queued);
            }
            restoredQueuedEvents.add(queued);
            delivered++;
        }
        return new int[] {delivered, skipped};
    }

    // A repeated restore replaces the previous restore's undrained
    // events (the LuaEvents::load clear(), luaevents.cpp:75 @ f4bec41);
    // events already drained by update() are gone and a re-restore
    // redelivers them, exactly as a second upstream load would.
    private void purgeRestoredQueuedEvents() {
        for (QueuedEvent queued : restoredQueuedEvents) {
            removeIdentity(pendingGlobalEvents, queued);
            removeIdentity(pendingPlayerEvents, queued);
            removeIdentity(pendingMenuEvents, queued);
            for (List<QueuedEvent> bucket : pendingLocalEvents.values()) {
                removeIdentity(bucket, queued);
            }
        }
        restoredQueuedEvents.clear();
    }

    private static void removeIdentity(List<?> list, Object target) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i) == target) {
                list.remove(i);
            }
        }
    }

    // Live supplier wins; the held _simulationTime slot is the sim
    // fallback (loadAll consumes it before restore). No clock source
    // reads as unknown (null): its timers stay pending and never fire
    // early. A throwing/non-finite supplier fails open to the fallback.
    private Double simulationNow() {
        if (simulationTimeSupplier != null) {
            try {
                double value = simulationTimeSupplier.getAsDouble();
                if (Double.isFinite(value)) {
                    return value;
                }
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "simulation-time supplier failed; timers held", ex);
            }
        }
        return heldHasSimulationTime ? heldSimulationTime : null;
    }

    private Double gameNow() {
        if (gameTimeSupplier != null) {
            try {
                double value = gameTimeSupplier.getAsDouble();
                if (Double.isFinite(value)) {
                    return value;
                }
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "game-time supplier failed; timers held", ex);
            }
        }
        return null;
    }

    // Upstream fires every timer whose absolute time the clock has
    // reached, earliest first (scriptscontainer.cpp:745-762 @ f4bec41).
    // With no pending timers this reads no clock and changes nothing.
    private void processTimers() {
        if (pendingTimers.isEmpty()) {
            return;
        }
        boolean needSimulation = false;
        boolean needGame = false;
        for (PendingTimer pending : pendingTimers) {
            if (pending.isGameTime()) {
                needGame = true;
            } else {
                needSimulation = true;
            }
        }
        Double simNow = needSimulation ? simulationNow() : null;
        Double gameNow = needGame ? gameNow() : null;
        List<PendingTimer> due = new ArrayList<>();
        for (PendingTimer pending : pendingTimers) {
            Double now = pending.isGameTime() ? gameNow : simNow;
            if (now != null && pending.time() <= now) {
                due.add(pending);
            }
        }
        if (due.isEmpty()) {
            return;
        }
        due.sort(Comparator.comparingDouble(PendingTimer::time));
        for (PendingTimer pending : due) {
            removeIdentity(pendingTimers, pending);
        }
        for (PendingTimer pending : due) {
            fireTimer(pending);
        }
    }

    // Serializable timers resolve their callback by registered name
    // (scriptscontainer.cpp:724-730 @ f4bec41); here the engine
    // dispatch honours a same-named engine handler or global function.
    // A missing script/callback is logged and dropped, never thrown
    // into the frame (per-script isolation, as everywhere in this host).
    private void fireTimer(PendingTimer pending) {
        String key = pending.objectKey();
        LuaScript script = null;
        LuaRuntimeContext.Kind kind = LuaRuntimeContext.Kind.GLOBAL;
        if (key == null) {
            script = globalScripts.get(pending.scriptPath());
        } else {
            kind = key.equals(playerKeyOf()) ? LuaRuntimeContext.Kind.PLAYER
                    : LuaRuntimeContext.Kind.LOCAL;
            if (kind == LuaRuntimeContext.Kind.PLAYER) {
                script = playerScripts.get(pending.scriptPath());
            }
            if (script == null) {
                LinkedHashMap<String, LuaScript> byPath = localScripts.get(key);
                if (byPath != null) {
                    script = byPath.get(pending.scriptPath());
                    if (kind == LuaRuntimeContext.Kind.PLAYER) {
                        kind = LuaRuntimeContext.Kind.LOCAL;
                    }
                }
            }
        }
        if (script == null) {
            LOG.log(Level.WARNING, "saved timer dropped, script not loaded: "
                    + pending.scriptPath() + " -> " + pending.callbackName());
            return;
        }
        if (!script.has(pending.callbackName())) {
            LOG.log(Level.WARNING, "saved timer callback not found: "
                    + script.name() + " -> " + pending.callbackName());
        }
        context.set(kind, script.name(), key, selfHandleOf(script));
        try {
            script.call(pending.callbackName(), pending.argument());
        } catch (LuaScriptException ex) {
            errorCount++;
            logScriptFailure(script.name() + " timer " + pending.callbackName(), ex);
        } finally {
            context.clear();
        }
    }

    // ---------------------------------------------------------------- save / load

    // OpenMW scriptscontainer.cpp:442-453 @ f4bec41 (onSave per script; a failure is logged
    // for that script and the save continues with the rest).
    public synchronized Map<String, Object> saveScripts() {
        Map<String, Object> saved = new LinkedHashMap<>();
        if (!initialized || disposed) {
            return saved;
        }
        for (Map.Entry<String, LuaScript> entry : globalScripts.entrySet()) {
            Object state = callSave(entry.getValue(), LuaRuntimeContext.Kind.GLOBAL, null, 0);
            saved.put(entry.getKey(), state);
        }
        return saved;
    }

    // OpenMW scriptscontainer.cpp:461-528 @ f4bec41 (load calls onLoad with the saved state;
    // scripts without saved data are skipped).
    public synchronized void loadScripts(Map<String, Object> saved) {
        if (!initialized || disposed || saved == null || saved.isEmpty()) {
            return;
        }
        for (Map.Entry<String, LuaScript> entry : globalScripts.entrySet()) {
            if (saved.containsKey(entry.getKey())) {
                callLoad(entry.getValue(), LuaRuntimeContext.Kind.GLOBAL, null, 0, saved.get(entry.getKey()));
            }
        }
    }

    /**
     * Full Lua state for a save: {@code {"global": {path: state}, "local": {objectKey: {path: state}}}}.
     * Player scripts save under their object key (upstream per-object mLuaScripts);
     * menu scripts are intentionally unsaved (luamanagerimp.cpp @ f4bec41).
     * Slot keys ({@code _simulationTime}/{@code _lastGeneratedRef}, upstream
     * LUAM scalars) are appended only when a live seam supplier yields a
     * valid value or a loaded slot is held; with neither, the map is
     * exactly the pre-slot {@code global}/{@code local} shape.
     */
    public synchronized Map<String, Object> saveAll() {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> globals = new LinkedHashMap<>();
        for (Map.Entry<String, LuaScript> entry : globalScripts.entrySet()) {
            globals.put(entry.getKey(), callSave(entry.getValue(), LuaRuntimeContext.Kind.GLOBAL, null, 0));
        }
        out.put("global", globals);
        Map<String, Object> locals = new LinkedHashMap<>();
        for (Map.Entry<String, LinkedHashMap<String, LuaScript>> entry : localScripts.entrySet()) {
            Map<String, Object> states = new LinkedHashMap<>();
            for (Map.Entry<String, LuaScript> script : entry.getValue().entrySet()) {
                states.put(script.getKey(), callSave(script.getValue(),
                        LuaRuntimeContext.Kind.LOCAL, entry.getKey(), selfHandleOf(script.getValue())));
            }
            if (!states.isEmpty()) {
                locals.put(entry.getKey(), states);
            }
        }
        for (Map.Entry<String, LuaScript> entry : playerScripts.entrySet()) {
            String key = playerKeyOf();
            @SuppressWarnings("unchecked")
            Map<String, Object> states = (Map<String, Object>) locals.computeIfAbsent(key, k -> new LinkedHashMap<>());
            states.put(entry.getKey(), callSave(entry.getValue(),
                    LuaRuntimeContext.Kind.PLAYER, key, selfHandleOf(entry.getValue())));
        }
        out.put("local", locals);
        emitSlots(out);
        return out;
    }

    // Live seam value wins over the held slot per slot (upstream writes
    // the live clock/generator at luamanagerimp.cpp:732-733 @ f4bec41);
    // a throwing/invalid supplier fails open to held, then to absent.
    private void emitSlots(Map<String, Object> out) {
        Double liveTime = null;
        if (simulationTimeSupplier != null) {
            try {
                double value = simulationTimeSupplier.getAsDouble();
                if (Double.isFinite(value)) {
                    liveTime = value;
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "simulation-time supplier failed; using held slot", e);
            }
        }
        if (liveTime != null) {
            out.put(KEY_SIMULATION_TIME, liveTime);
        } else if (heldHasSimulationTime) {
            out.put(KEY_SIMULATION_TIME, heldSimulationTime);
        }

        ItemRefNum liveRef = null;
        if (lastGeneratedRefSupplier != null) {
            try {
                ItemRefNum value = lastGeneratedRefSupplier.get();
                if (value != null && !value.hasContentFile()) {
                    liveRef = value;
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "last-generated-ref supplier failed; using held slot", e);
            }
        }
        ItemRefNum emitRef = liveRef != null ? liveRef
                : heldHasLastGeneratedRef ? heldLastGeneratedRef : null;
        if (emitRef != null) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("index", (long) emitRef.index);
            ref.put("contentFile", (long) emitRef.contentFile);
            out.put(KEY_LAST_GENERATED_REF, ref);
        }
    }

    /**
     * Restore state from {@link #saveAll()}. Local entries whose objects have
     * no scripts attached yet stay pending and fire onLoad when the object
     * attaches its scripts (upstream lazy load, scriptscontainer.cpp:530-618).
     * Slot siblings are consumed first, fail-open per slot (upstream
     * {@code luamanagerimp.cpp:748-754 @ f4bec41}): a finite
     * {@code _simulationTime} is held and offered to the registered clock
     * setter; a valid {@code _lastGeneratedRef} (no content file) is held
     * and offered to the registered seeder. Absent slots clear any held
     * value from an earlier restore.
     */
    @SuppressWarnings("unchecked")
    public synchronized void loadAll(Map<String, Object> saved) {
        if (!initialized || disposed || saved == null || saved.isEmpty()) {
            return;
        }
        consumeSlots(saved);
        Object globalsRaw = saved.get("global");
        if (globalsRaw instanceof Map) {
            loadScripts((Map<String, Object>) globalsRaw);
        }
        Object localsRaw = saved.get("local");
        if (localsRaw instanceof Map) {
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) localsRaw).entrySet()) {
                if (!(entry.getValue() instanceof Map)) {
                    continue;
                }
                Map<String, Object> states = (Map<String, Object>) entry.getValue();
                LinkedHashMap<String, LuaScript> byPath = localScripts.get(entry.getKey());
                boolean isPlayerKey = entry.getKey().equals(playerKeyOf());
                for (Map.Entry<String, Object> state : states.entrySet()) {
                    LuaScript script = null;
                    LuaRuntimeContext.Kind kind = LuaRuntimeContext.Kind.LOCAL;
                    if (byPath != null) {
                        script = byPath.get(state.getKey());
                    }
                    if (script == null && isPlayerKey) {
                        script = playerScripts.get(state.getKey());
                        kind = LuaRuntimeContext.Kind.PLAYER;
                    }
                    if (script != null) {
                        callLoad(script, kind, entry.getKey(), selfHandleOf(script), state.getValue());
                    } else {
                        pendingLocalStates.computeIfAbsent(entry.getKey(), k -> new LinkedHashMap<>())
                                .put(state.getKey(), state.getValue());
                    }
                }
            }
        }
    }

    // Fail-open per slot, mirroring save.LuaStateSection.slotsOf: a
    // missing/mistyped/non-finite/out-of-range value reads as absent
    // for that slot only. Seam failures are logged, never thrown into
    // the load path (host rule: per-script failures never escape).
    private void consumeSlots(Map<String, Object> saved) {
        heldHasSimulationTime = false;
        heldHasLastGeneratedRef = false;
        heldLastGeneratedRef = null;
        if (saved.get(KEY_SIMULATION_TIME) instanceof Number number
                && Double.isFinite(number.doubleValue())) {
            heldHasSimulationTime = true;
            heldSimulationTime = number.doubleValue();
            if (simulationTimeSetter != null) {
                try {
                    simulationTimeSetter.accept(heldSimulationTime);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "simulation-time slot setter failed", e);
                }
            }
        }
        if (saved.get(KEY_LAST_GENERATED_REF) instanceof Map<?, ?> ref) {
            Integer index = slotAsInt(ref.get("index"));
            Integer contentFile = slotAsInt(ref.get("contentFile"));
            if (index != null && contentFile != null) {
                ItemRefNum last = new ItemRefNum(index, contentFile);
                // luamanagerimp.cpp:752-754 @ f4bec41 refuses a generated
                // ref with a content file; fail-open here = seed/hold
                // nothing for this slot, sibling slot unaffected.
                if (!last.hasContentFile()) {
                    heldHasLastGeneratedRef = true;
                    heldLastGeneratedRef = last;
                    if (lastGeneratedRefSeeder != null) {
                        try {
                            lastGeneratedRefSeeder.accept(last);
                        } catch (RuntimeException e) {
                            LOG.log(Level.WARNING, "last-generated-ref seeder failed", e);
                        }
                    }
                }
            }
        }
    }

    /** Integral {@code Number} within int range, else null (mirrors LuaStateSection.asInt). */
    private static Integer slotAsInt(Object value) {
        if (!(value instanceof Byte || value instanceof Short
                || value instanceof Integer || value instanceof Long)) {
            return null;
        }
        long number = ((Number) value).longValue();
        return number < Integer.MIN_VALUE || number > Integer.MAX_VALUE
            ? null : (int) number;
    }

    // No OpenMW counterpart: LuaManager lives for the whole process (luamanagerimp.hpp:42
    // destructor only clears Lua UI settings). The engine host has no close(), so dispose
    // drops the reference and stops all forwarding.
    public synchronized void dispose() {
        disposed = true;
        initialized = false;
        pendingNewGame = false;
        globalScriptsStarted = false;
        pendingTimers.clear();
        restoredQueuedEvents.clear();
        host = null;
    }

    // ---------------------------------------------------------------- internals

    private LuaScript loadOne(Map<String, LuaScript> container, String path,
            LuaRuntimeContext.Kind kind, String scriptName, String objectKey, long handle, boolean player) {
        if (container.containsKey(path)) {
            return null;
        }
        // Prototype cache hit: skip the source read entirely and let the
        // engine run the compiled chunk (loadOne passes source=null).
        boolean cached = host != null && host.hasCompiled(path);
        String source = null;
        if (!cached) {
            long readStart = System.nanoTime();
            source = scriptSource == null ? null : scriptSource.read(path);
            if (host != null) {
                host.loadStats().noteRead(path, System.nanoTime() - readStart);
            }
            if (source == null) {
                missingScripts.add(path);
                return null;
            }
        }
        LuaScript script = loadChunk(kind, scriptName, path, source, objectKey, handle, player);
        if (script == null) {
            return null;
        }
        stageStats.noteLoaded(kind, path);
        container.put(path, script);
        callEngine(script, kind, objectKey, handle, "onInit", (Object) null);
        return script;
    }

    private boolean loadInto(Map<String, LuaScript> container, String path,
            LuaRuntimeContext.Kind kind, String scriptName, String objectKey, long handle, boolean player) {
        return loadOne(container, path, kind, scriptName, objectKey, handle, player) != null;
    }

    private LuaScript loadChunk(LuaRuntimeContext.Kind kind, String scriptName, String path, String source,
            String objectKey, long handle, boolean player) {
        context.set(kind, scriptName, objectKey, handle);
        try {
            LuaScript script;
            if (selfFactory != null && (kind == LuaRuntimeContext.Kind.LOCAL || kind == LuaRuntimeContext.Kind.PLAYER)) {
                LuaApiModule selfModule = selfFactory.create(objectKey, handle, player);
                script = selfModule == null
                        ? host.load(scriptName, path, source, List.of())
                        : host.load(scriptName, path, source, List.of(selfModule));
            } else {
                script = host.load(scriptName, path, source, List.of());
            }
            rememberSelfHandle(script, objectKey, handle);
            return script;
        } catch (LuaScriptException ex) {
            loadFailures.add(scriptName + ": " + ex.getMessage());
            errorCount++;
            return null;
        } finally {
            context.clear();
        }
    }

    private void restorePendingState(String objectKey, String path, LuaScript script) {
        Map<String, Object> states = pendingLocalStates.get(objectKey);
        if (states != null && states.containsKey(path)) {
            Object state = states.remove(path);
            LuaRuntimeContext.Kind kind = playerScripts.containsValue(script)
                    ? LuaRuntimeContext.Kind.PLAYER : LuaRuntimeContext.Kind.LOCAL;
            callLoad(script, kind, objectKey, selfHandleOf(script), state);
        }
    }

    private Object callSave(LuaScript script, LuaRuntimeContext.Kind kind, String objectKey, long handle) {
        context.set(kind, script.name(), objectKey, handle);
        try {
            List<Object> values = script.call("onSave");
            return values.isEmpty() ? null : values.get(0);
        } catch (LuaScriptException ex) {
            errorCount++;
            logScriptFailure(script.name() + " onSave", ex);
            return null;
        } finally {
            context.clear();
        }
    }

    private void callLoad(LuaScript script, LuaRuntimeContext.Kind kind, String objectKey, long handle, Object state) {
        context.set(kind, script.name(), objectKey, handle);
        try {
            script.call("onLoad", state);
        } catch (LuaScriptException ex) {
            errorCount++;
            logScriptFailure(script.name() + " onLoad", ex);
        } finally {
            context.clear();
        }
    }

    // OpenMW scriptscontainer.hpp:248-263 @ f4bec41 (callEngineHandlers: per-handler
    // try/catch, log and continue with the next script; never throws to the loop).
    private void callEngine(LuaScript script, LuaRuntimeContext.Kind kind, String objectKey, long handle,
            String handler, Object... args) {
        context.set(kind, script.name(), objectKey, handle);
        try {
            script.call(handler, args);
        } catch (LuaScriptException ex) {
            errorCount++;
            logScriptFailure(script.name() + " " + handler, ex);
        } finally {
            context.clear();
        }
    }

    private void drainEngineEvents() {
        if (engineEvents.isEmpty()) {
            return;
        }
        List<EngineEvent> drained = new ArrayList<>(engineEvents);
        engineEvents.clear();
        for (EngineEvent event : drained) {
            switch (event.kind()) {
                case ON_ACTIVE -> {
                    LinkedHashMap<String, LuaScript> byPath = localScripts.get(event.objectKey());
                    if (byPath != null) {
                        for (LuaScript script : byPath.values()) {
                            callEngine(script, LuaRuntimeContext.Kind.LOCAL, event.objectKey(),
                                    selfHandleOf(script), "onActive");
                        }
                    }
                }
                case ON_INACTIVE -> {
                    LinkedHashMap<String, LuaScript> byPath = localScripts.get(event.objectKey());
                    if (byPath != null) {
                        for (LuaScript script : byPath.values()) {
                            callEngine(script, LuaRuntimeContext.Kind.LOCAL, event.objectKey(),
                                    selfHandleOf(script), "onInactive");
                        }
                    }
                }
                case ON_ACTIVATE -> {
                    for (LuaScript script : globalScripts.values()) {
                        callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0,
                                "onActivate", event.objectKey(), event.actorKey());
                    }
                    LinkedHashMap<String, LuaScript> byPath = localScripts.get(event.objectKey());
                    if (byPath != null) {
                        for (LuaScript script : byPath.values()) {
                            callEngine(script, LuaRuntimeContext.Kind.LOCAL, event.objectKey(),
                                    selfHandleOf(script), "onActivated", event.objectKey(), event.actorKey());
                        }
                    }
                }
                case ON_NEW_EXTERIOR -> {
                    for (LuaScript script : globalScripts.values()) {
                        callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0, "onNewExterior");
                    }
                }
                case ON_PLAYER_ADDED -> {
                    for (LuaScript script : globalScripts.values()) {
                        callEngine(script, LuaRuntimeContext.Kind.GLOBAL, null, 0, "onPlayerAdded");
                    }
                }
            }
        }
    }

    private void drainLuaEvents() {
        if (!pendingGlobalEvents.isEmpty()) {
            List<QueuedEvent> drained = new ArrayList<>(pendingGlobalEvents);
            pendingGlobalEvents.clear();
            for (QueuedEvent event : drained) {
                deliverEvent(new ArrayList<>(globalScripts.entrySet()), LuaRuntimeContext.Kind.GLOBAL,
                        null, event);
            }
        }
        if (!pendingLocalEvents.isEmpty()) {
            Map<String, List<QueuedEvent>> drained = new LinkedHashMap<>(pendingLocalEvents);
            pendingLocalEvents.clear();
            for (Map.Entry<String, List<QueuedEvent>> entry : drained.entrySet()) {
                LinkedHashMap<String, LuaScript> byPath = localScripts.get(entry.getKey());
                if (byPath == null) {
                    continue;
                }
                List<Map.Entry<String, LuaScript>> scripts = new ArrayList<>(byPath.entrySet());
                for (QueuedEvent event : entry.getValue()) {
                    deliverEvent(scripts, LuaRuntimeContext.Kind.LOCAL, entry.getKey(), event);
                }
            }
        }
        if (!pendingPlayerEvents.isEmpty()) {
            List<QueuedEvent> drained = new ArrayList<>(pendingPlayerEvents);
            pendingPlayerEvents.clear();
            for (QueuedEvent event : drained) {
                deliverEvent(new ArrayList<>(playerScripts.entrySet()), LuaRuntimeContext.Kind.PLAYER,
                        playerKeyOf(), event);
            }
        }
        if (!pendingMenuEvents.isEmpty()) {
            List<QueuedEvent> drained = new ArrayList<>(pendingMenuEvents);
            pendingMenuEvents.clear();
            for (QueuedEvent event : drained) {
                deliverEvent(new ArrayList<>(menuScripts.entrySet()), LuaRuntimeContext.Kind.MENU,
                        null, event);
            }
        }
    }

    // OpenMW scriptscontainer.cpp:350-384 @ f4bec41 (event handlers run in reverse
    // order; returning false stops the chain).
    private void deliverEvent(List<Map.Entry<String, LuaScript>> scripts,
            LuaRuntimeContext.Kind kind, String objectKey, QueuedEvent event) {
        for (int i = scripts.size() - 1; i >= 0; i--) {
            LuaScript script = scripts.get(i).getValue();
            if (!script.hasEvent(event.name())) {
                continue;
            }
            context.set(kind, script.name(), objectKey, selfHandleOf(script));
            try {
                List<Object> result = script.callEvent(event.name(), event.data());
                if (!result.isEmpty() && Boolean.FALSE.equals(result.get(0))) {
                    return;
                }
            } catch (LuaScriptException ex) {
                errorCount++;
                logScriptFailure(script.name() + " event " + event.name(), ex);
            } finally {
                context.clear();
            }
        }
    }

    private void unloadAll(Map<String, LuaScript> container) {
        for (LuaScript script : container.values()) {
            try {
                host.reload(script.name(), "");
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "unloading " + script.name() + " failed", ex);
            }
        }
    }

    // Self handle/key bookkeeping: the engine LuaScript has no tag slot, so the
    // host remembers which object each local/player script belongs to.
    private final Map<String, Long> selfHandleByScript = new LinkedHashMap<>();
    private final Map<String, String> selfKeyByScript = new LinkedHashMap<>();
    private String playerKey = "player";

    private void rememberSelfHandle(LuaScript script, String objectKey, long handle) {
        if (objectKey != null) {
            selfHandleByScript.put(script.name(), handle);
            selfKeyByScript.put(script.name(), objectKey);
        }
    }

    private long selfHandleOf(LuaScript script) {
        Long handle = selfHandleByScript.get(script.name());
        return handle == null ? 0 : handle;
    }

    private String playerKeyOf() {
        return playerKey;
    }

    /** Object key under which player scripts save (app passes the registry player key). */
    public synchronized void setPlayerKey(String playerKey) {
        this.playerKey = playerKey == null ? "player" : playerKey;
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

    private void requireInitialized() {
        if (!initialized || disposed || host == null) {
            throw new IllegalStateException("LuaGameHost not initialized (or already disposed)");
        }
    }
}
