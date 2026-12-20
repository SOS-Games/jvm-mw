package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScript;
import io.github.sosgames.engine.lua.LuaScriptException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Game-side Lua host: mirrors OpenMW's LuaManager lifecycle
 * (apps/openmw/mwlua/luamanagerimp.cpp @ f4bec41) over the engine
 * {@link LuaHost}. One host, one thread (the engine host's rule).
 *
 * <p>OpenMW splits scripts into load/global/local/menu containers with separate
 * package sets. This wrapper owns the global container only: binding slices
 * register through {@link LuaBindingPackage}, global scripts are loaded by
 * path through a {@link LuaScriptSource}, and the frame hooks forward
 * {@code onUpdate}/{@code onFrame} to every loaded script. Local and menu
 * containers are SKIPPED until slices land for them (no player/object script
 * containers exist in jvm-mw yet).
 *
 * <p>Parent wiring (not done here): add the engine-lua dependency to
 * core/build.gradle and call {@link #init()}, {@link #update(float)} /
 * {@link #synchronizedUpdate(float)}, {@link #dispose()} from the app loop.
 */
public final class LuaGameHost {
    private static final Logger LOG = Logger.getLogger(LuaGameHost.class.getName());

    // OpenMW files/settings-default.cfg:1206 @ f4bec41 (instruction limit per call = 100000000),
    // applied in luamanagerimp.cpp:68-76 @ f4bec41 (createLuaStateSettings)
    public static final long OPENMW_INSTRUCTION_LIMIT_PER_CALL = 100_000_000L;

    private final List<LuaBindingPackage> bindingPackages;
    private final long instructionLimitPerCall;
    private final List<String> globalScriptNames = new ArrayList<>();
    private final List<String> missingScripts = new ArrayList<>();
    private final List<String> loadFailures = new ArrayList<>();

    private LuaHost host;
    private LuaScriptSource scriptSource;
    private boolean initialized;
    private boolean disposed;
    private boolean globalScriptsStarted;
    private boolean pendingNewGame;

    // OpenMW luamanagerimp.cpp:78-90 @ f4bec41 (LuaState is a member, created with the manager;
    // packages are only registered later, in initPreLoad/initPostLoad)
    public LuaGameHost(List<LuaBindingPackage> bindingPackages) {
        this(bindingPackages, OPENMW_INSTRUCTION_LIMIT_PER_CALL);
    }

    public LuaGameHost(List<LuaBindingPackage> bindingPackages, long instructionLimitPerCall) {
        if (instructionLimitPerCall < 1) {
            throw new IllegalArgumentException("instructionLimitPerCall must be >= 1");
        }
        this.bindingPackages = bindingPackages == null ? List.of() : List.copyOf(bindingPackages);
        this.instructionLimitPerCall = instructionLimitPerCall;
        this.host = new LuaHost();
        this.host.setInstructionLimit(instructionLimitPerCall);
    }

    /** Source for global scripts by path, and the engine resolver for {@code require}. Set before {@link #init()}. */
    public synchronized void setScriptSource(LuaScriptSource scriptSource) {
        this.scriptSource = scriptSource;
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
            host.setResolver(source::read);
        }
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

    /** Paths from {@link #loadGlobalScripts(List)} that had no source. */
    public synchronized List<String> missingScripts() {
        return List.copyOf(missingScripts);
    }

    /** {@code name: message} for global scripts that failed to compile or run at load. */
    public synchronized List<String> loadFailures() {
        return List.copyOf(loadFailures);
    }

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
            String source = scriptSource == null ? null : scriptSource.read(path);
            if (source == null) {
                missingScripts.add(path);
                continue;
            }
            try {
                LuaScript script = host.load(path, source);
                globalScriptNames.add(script.name());
                loaded++;
            } catch (LuaScriptException ex) {
                loadFailures.add(path + ": " + ex.getMessage());
            }
        }
        return loaded;
    }

    /** Load one script from inline source (tests, console snippets). */
    public synchronized LuaScript loadScript(String name, String source) {
        requireInitialized();
        LuaScript script = host.load(name, source);
        globalScriptNames.add(script.name());
        return script;
    }

    // OpenMW luamanagerimp.cpp:214-280 @ f4bec41 (update); the game-not-started early
    // return is luamanagerimp.cpp:219-220. There is no player pointer here yet, so
    // "not initialized or disposed" takes that branch's place.
    public synchronized void update(float dt) {
        update(dt, false);
    }

    // OpenMW luamanagerimp.cpp:252-258, 271-276 @ f4bec41 (timers pause; handlers get 0 when paused)
    public synchronized void update(float dt, boolean paused) {
        if (!initialized || disposed) {
            return;
        }
        // OpenMW scriptscontainer.hpp:141-143 @ f4bec41 (update calls onUpdate for every script)
        callAll("onUpdate", paused ? 0f : dt);
    }

    // OpenMW luamanagerimp.cpp:307-310 @ f4bec41 (synchronizedUpdate) and
    // luamanagerimp.cpp:314-320 @ f4bec41 (pending onNewGame runs at its start);
    // onFrame handlers: menuscripts.hpp:35 @ f4bec41.
    public synchronized void synchronizedUpdate(float dt) {
        if (!initialized || disposed) {
            return;
        }
        if (pendingNewGame) {
            pendingNewGame = false;
            // OpenMW globalscripts.hpp:30,49 @ f4bec41 (newGameStarted calls the onNewGame handlers)
            callAll("onNewGame");
        }
        callAll("onFrame", dt);
    }

    // OpenMW luamanagerimp.cpp:436-443 @ f4bec41 (newGameStarted only queues the flag here;
    // the handler runs in synchronizedUpdate so scripts can still move the player first)
    public synchronized void newGameStarted() {
        pendingNewGame = true;
        globalScriptsStarted = true;
    }

    // OpenMW luamanagerimp.cpp:445-452 @ f4bec41 (gameLoaded marks global scripts started;
    // per-script onLoad runs through loadScripts below, as in ScriptsContainer::load)
    public synchronized void gameLoaded() {
        globalScriptsStarted = true;
    }

    // OpenMW luamanagerimp.cpp:454-459 @ f4bec41 (gameEnded: scripts stay loaded; only the
    // menu state-change notification exists there, and there are no menu scripts here)
    public synchronized void gameEnded() {
        // No-op by design, see OpenMW reference above.
    }

    // OpenMW luamanagerimp.cpp:461-465 @ f4bec41 (noGame calls clear()).
    // SKIPPED part: OpenMW clear() (luamanagerimp.cpp:385-415) also unloads every script;
    // the engine LuaHost has no unload API, so scripts stay loaded and the host stays
    // usable. Only the lifecycle flags reset.
    public synchronized void noGame() {
        pendingNewGame = false;
        globalScriptsStarted = false;
    }

    // OpenMW scriptscontainer.cpp:442-453 @ f4bec41 (onSave per script; a failure is logged
    // for that script and the save continues with the rest)
    public synchronized Map<String, Object> saveScripts() {
        Map<String, Object> saved = new LinkedHashMap<>();
        if (!initialized || disposed) {
            return saved;
        }
        LuaScriptException first = null;
        for (String name : globalScriptNames) {
            LuaScript script = host.script(name);
            if (script == null) {
                continue;
            }
            try {
                List<Object> values = script.call("onSave");
                saved.put(name, values.isEmpty() ? null : values.get(0));
            } catch (LuaScriptException ex) {
                if (first == null) {
                    first = ex;
                }
                LOG.log(Level.SEVERE, name + " onSave failed", ex);
            }
        }
        if (first != null) {
            throw first;
        }
        return saved;
    }

    // OpenMW scriptscontainer.cpp:461-528 @ f4bec41 (ScriptsContainer::load calls onLoad
    // with the saved state; scripts without saved data are skipped)
    public synchronized void loadScripts(Map<String, Object> saved) {
        if (!initialized || disposed || saved == null || saved.isEmpty()) {
            return;
        }
        LuaScriptException first = null;
        for (String name : globalScriptNames) {
            if (!saved.containsKey(name)) {
                continue;
            }
            LuaScript script = host.script(name);
            if (script == null) {
                continue;
            }
            try {
                script.call("onLoad", saved.get(name));
            } catch (LuaScriptException ex) {
                if (first == null) {
                    first = ex;
                }
                LOG.log(Level.SEVERE, name + " onLoad failed", ex);
            }
        }
        if (first != null) {
            throw first;
        }
    }

    // No OpenMW counterpart: LuaManager lives for the whole process (luamanagerimp.hpp:42
    // destructor only clears Lua UI settings). The engine host has no close(), so dispose
    // drops the reference and stops all forwarding.
    public synchronized void dispose() {
        disposed = true;
        initialized = false;
        pendingNewGame = false;
        globalScriptsStarted = false;
        host = null;
    }

    // OpenMW scriptscontainer.hpp:248-263 @ f4bec41 (callEngineHandlers: per-handler
    // try/catch, log and continue with the next script). The engine host already notes
    // each failure on its LuaScript (status/errors/lastError) before throwing; this
    // wrapper keeps that surface by rethrowing the first failure after every script ran.
    private void callAll(String handler, Object... args) {
        LuaScriptException first = null;
        for (String name : globalScriptNames) {
            LuaScript script = host.script(name);
            if (script == null) {
                continue;
            }
            try {
                script.call(handler, args);
            } catch (LuaScriptException ex) {
                if (first == null) {
                    first = ex;
                }
                LOG.log(Level.SEVERE, name + " " + handler + " failed", ex);
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private void requireInitialized() {
        if (!initialized || disposed || host == null) {
            throw new IllegalStateException("LuaGameHost not initialized (or already disposed)");
        }
    }
}
