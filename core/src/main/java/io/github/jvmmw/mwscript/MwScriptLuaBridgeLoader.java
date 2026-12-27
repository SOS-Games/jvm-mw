/*
 * MWScript-on-Lua bridge-script loader (new Java-only rules file; not a port).
 * Upstream citations are to the read-only pin @ f4bec41.
 */
package io.github.jvmmw.mwscript;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.github.sosgames.engine.lua.LuaHost;

/**
 * Loads bridge scripts for {@link MwScriptLuaStateExecutor} into the engine
 * {@link LuaHost} it claims ticks through.
 *
 * <p><b>Honest scope.</b> There is no upstream bridge-script concept to
 * port: upstream MWScript/Lua contact is data-only locals exposure
 * ({@code MWScriptRef::getLocals}, mwscriptbindings.cpp:27-33 @ f4bec41),
 * and MWScript ticks execute on the C++ interpreter, never on a Lua VM
 * state. The {@code mwscript/<id>} script name, the
 * {@code onMwScriptTick} handler, and this loader are new Java-only
 * contract (see {@link MwScriptLuaStateExecutor}). This loader invents no
 * transpiler: it takes Lua source for a program id from an
 * integrator-supplied {@link SourceProvider} and runs it through the real
 * {@code LuaHost.load} under
 * {@link MwScriptLuaStateExecutor#scriptNameFor(String)}, so the host
 * script the executor looks up is exactly the script loaded here. Which
 * ids have bridges (bundled/generated sources today: none in-tree) is the
 * integrator's decision; the provider returning {@code null} means "no
 * bridge for this id" and keeps that program on the legacy interpreter.
 *
 * <p><b>Fail-open per script.</b> A missing source, a {@code null} or
 * throwing host supplier, a throwing provider, or a chunk that fails to
 * compile/run declines that one script ({@code false}) and never blocks
 * other scripts or boot. First loads go through {@code LuaHost.load}
 * (a failed chunk registers no script); re-loads of a changed source go
 * through {@code LuaHost.reload}, which keeps the previous environment
 * when the new chunk fails, so a bad update leaves the last good bridge
 * claiming ticks. Re-loading the identical source is a no-op success.
 * A successful load does not by itself guarantee a claim: the executor
 * additionally requires the chunk to define
 * {@link MwScriptLuaStateExecutor#HANDLER}.
 *
 * <p><b>Wiring.</b> Construct after {@code LuaGameHost.init()} has
 * registered bindings (JvmMwApp.java:8272 area) with the same host
 * supplier the executor uses
 * ({@code () -> luaHost == null ? null : luaHost.host()},
 * JvmMwApp.java:10048-10049), then {@link #loadAll} the discovered ids
 * before the first MWScript tick. {@code LuaHost} is one-threaded;
 * call from the thread that owns the host (the game thread, as with
 * {@code LuaGameHost}). {@link #gated} mirrors the executor gate: Lua
 * off yields a {@code null} loader, the byte-identical off path.
 */
public final class MwScriptLuaBridgeLoader {

    private static final Logger LOG = Logger.getLogger(MwScriptLuaBridgeLoader.class.getName());

    /**
     * Integrator-supplied bridge source lookup: Lua source for one
     * MWScript program id, or {@code null} when no bridge exists for it
     * (the program then keeps declining in
     * {@link MwScriptLuaStateExecutor}, i.e. runs on the legacy
     * interpreter). Implementations should be cheap and side-effect free;
     * a throwing provider is treated as "no source" for that id.
     */
    @FunctionalInterface
    public interface SourceProvider {
        String sourceFor(String scriptId);
    }

    private final Supplier<LuaHost> mHost;
    private final SourceProvider mSources;
    private LuaHost mTrackedHost;
    private final Map<String, String> mLoadedSources = new LinkedHashMap<>();

    /** Loader over a fixed host; a {@code null} host or provider makes every load a no-op decline. */
    public MwScriptLuaBridgeLoader(LuaHost host, SourceProvider sources) {
        this(() -> host, sources);
    }

    /**
     * Loader over a live host supplier (for example
     * {@code () -> luaHost == null ? null : luaHost.host()}, which
     * answers {@code null} after dispose). A {@code null} supplier or a
     * supplier answering {@code null} declines every load; a
     * {@code null} provider serves no sources.
     */
    public MwScriptLuaBridgeLoader(Supplier<LuaHost> host, SourceProvider sources) {
        mHost = host == null ? () -> null : host;
        mSources = sources == null ? id -> null : sources;
    }

    /**
     * Gated construction: {@code luaEnabled == false} yields {@code null}
     * (the byte-identical off path; nothing loads bridge scripts);
     * otherwise a loader over {@code host} (which may still answer
     * {@code null} and decline every load).
     */
    public static MwScriptLuaBridgeLoader gated(boolean luaEnabled, Supplier<LuaHost> host,
            SourceProvider sources) {
        return luaEnabled ? new MwScriptLuaBridgeLoader(host, sources) : null;
    }

    /**
     * Loads (or idempotently re-loads) the bridge script for one program
     * id. Returns {@code true} when the host holds this loader's last
     * successfully loaded source for the id afterwards. {@code false} —
     * with no host mutation beyond what {@code LuaHost} itself guarantees
     * — for a null/blank id, no host, no/blank source, or a chunk that
     * fails; on a failed re-load the previous bridge stays in place.
     */
    public synchronized boolean load(String scriptId) {
        String name = MwScriptLuaStateExecutor.scriptNameFor(scriptId);
        if (name == null) {
            return false;
        }
        LuaHost host;
        String source;
        try {
            host = mHost.get();
            source = host == null ? null : mSources.sourceFor(scriptId);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "mwscript bridge source lookup failed for " + scriptId, e);
            return false;
        }
        if (host == null || source == null || source.isBlank()) {
            return false;
        }
        if (host != mTrackedHost) {
            mTrackedHost = host;
            mLoadedSources.clear();
        }
        if (source.equals(mLoadedSources.get(name))) {
            return true;
        }
        try {
            if (host.script(name) == null) {
                host.load(name, source);
            } else {
                host.reload(name, source);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "mwscript bridge load failed for " + scriptId, e);
            return false;
        }
        mLoadedSources.put(name, source);
        return true;
    }

    /**
     * Loads every id in {@code scriptIds}, isolating failures per script.
     * Returns the number of ids {@link #load} accepted. A {@code null}
     * iterable loads nothing.
     */
    public synchronized int loadAll(Iterable<String> scriptIds) {
        if (scriptIds == null) {
            return 0;
        }
        int loaded = 0;
        for (String scriptId : scriptIds) {
            if (load(scriptId)) {
                loaded++;
            }
        }
        return loaded;
    }

    /** True when the provider serves {@code scriptId} non-blank source; diagnostic only. */
    public boolean hasSource(String scriptId) {
        if (scriptId == null) {
            return false;
        }
        try {
            String source = mSources.sourceFor(scriptId);
            return source != null && !source.isBlank();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
