/*
 * MWScript-on-Lua bridge-script discovery (new Java-only rules file; not a port).
 * Upstream citations are to the read-only pin @ f4bec41.
 */
package io.github.jvmmw.mwscript;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import io.github.jvmmw.lua.LuaScriptSource;
import io.github.jvmmw.lua.LuaScriptsConfig;

/**
 * Config-backed {@link MwScriptLuaBridgeLoader.SourceProvider}: discovers
 * bridge scripts from the already-parsed {@code .omwscripts} configuration
 * instead of an integrator-invented map.
 *
 * <p><b>Honest scope.</b> There is no upstream bridge-script concept to
 * port: upstream MWScript/Lua contact is data-only locals exposure
 * ({@code MWScriptRef::getLocals}, mwscriptbindings.cpp:27-33 @ f4bec41),
 * and no {@code onMwScriptTick} handler or {@code mwscript/} script
 * directory exists upstream @ f4bec41. The {@code mwscript/<id>} host
 * script name is already defined by
 * {@link MwScriptLuaStateExecutor#scriptNameFor(String)}; this class adds
 * only the file/config naming that feeds it. A bridge chunk still has to
 * define {@link MwScriptLuaStateExecutor#HANDLER} to claim a tick (see
 * {@link MwScriptLuaBridgeLoader}).
 *
 * <p><b>Convention.</b> A bridge entry is a {@code .omwscripts} line
 * {@code CUSTOM: mwscript/<id>.lua} — a single path component under
 * {@code mwscript/}, carrying exactly the CUSTOM flag and no record-type
 * tags (parsed by {@link LuaScriptsConfig}, configuration.cpp:228-284
 * and :64-95 @ f4bec41, over the same {@code LuaScriptSource} the app
 * already discovers configs through). CUSTOM is upstream's on-demand,
 * non-autostart tag (objectbindings.cpp:401-408 @ f4bec41: only CUSTOM
 * scripts may be added dynamically), so a bridge entry is listed in the
 * config without being autostarted by {@code LuaGameHost.loadConfigured}
 * (LOAD/MENU/GLOBAL) or attached as PLAYER/local scripts — the chunk is
 * loaded exactly once, by the bridge loader under {@code mwscript/<id>}.
 * Entries with any autostart flag or type tag, entries outside
 * {@code mwscript/} (including nested {@code mwscript/sub/<id>.lua}),
 * and CUSTOM entries for ordinary scripts are not bridges and never
 * resolve here; a loose VFS file at {@code mwscript/<id>.lua} with no
 * config entry does not resolve either — the config is the source of
 * truth, exactly as for {@code loadConfigured}. Source bytes are read
 * through the existing {@link LuaScriptSource} at the normalized entry
 * path (missing file returns {@code null}, as in
 * scriptscontainer.hpp:130-134 @ f4bec41).
 *
 * <p><b>Ids.</b> Entry paths and lookup ids are normalized the way
 * {@link LuaScriptsConfig#normalize(String)} normalizes paths
 * (lowercase, forward slashes), so ids are lowercase single components —
 * matching the ESM script-store keys {@code EsmScriptStore.scriptIds()}
 * returns. {@link #discoveredIds()} returns them in config order.
 *
 * <p><b>Fail open.</b> A {@code null} or throwing config supplier, a
 * {@code null} config, a {@code null} or throwing source, and
 * null/blank/slashed/unknown ids all yield {@code null} /
 * an empty list and never throw, so the legacy interpreter path is
 * untouched. Nothing is cached: the supplier is consulted on every
 * call, so an integrator may pass a live {@code () -> luaConfig} field
 * supplier and see a rediscovered config without rebuilding the
 * provider (stateless, hence safe to share).
 *
 * <p><b>Wiring (integrator).</b> {@code JvmMwApp} currently builds the
 * loader with an {@code id -> null} provider before
 * {@code discoverLuaConfigTimed()} runs; replace that provider with
 * this discovery over the live config/source fields, then call
 * {@code mwLuaBridgeLoader.loadAll(discovery.discoveredIds())} after
 * the config is discovered (or on config rediscovery). Gated off, the
 * loader is {@code null} and this provider is never consulted — the
 * byte-identical off path.
 */
public final class MwScriptLuaBridgeDiscovery implements MwScriptLuaBridgeLoader.SourceProvider {

    private static final String LUA_SUFFIX = ".lua";

    private final Supplier<LuaScriptsConfig> mConfig;
    private final LuaScriptSource mSource;

    /**
     * Discovery over a live config supplier (for example
     * {@code () -> luaConfig}); consulted on every lookup. A {@code null}
     * supplier behaves as "no config"; a {@code null} source resolves
     * ids from the config but serves no text.
     */
    public MwScriptLuaBridgeDiscovery(Supplier<LuaScriptsConfig> config, LuaScriptSource source) {
        mConfig = config == null ? () -> null : config;
        mSource = source;
    }

    /** Discovery over one fixed config snapshot; a {@code null} config resolves nothing. */
    public MwScriptLuaBridgeDiscovery(LuaScriptsConfig config, LuaScriptSource source) {
        this(() -> config, source);
    }

    /**
     * Bridge source for one MWScript program id: the text of its
     * {@code CUSTOM: mwscript/<id>.lua} config entry, or {@code null}
     * when the id has no bridge entry, the entry's file is absent, or
     * any backing supplier/source fails. The id is normalized
     * (trimmed, lowercased); a {@code null}/blank id or one containing
     * a path separator resolves nothing.
     */
    @Override
    public String sourceFor(String scriptId) {
        String id = normalizeScriptId(scriptId);
        if (id == null || mSource == null) {
            return null;
        }
        String path = bridgePathsById().get(id);
        if (path == null) {
            return null;
        }
        try {
            return mSource.read(path);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Bridge script ids found in the current config, in config order,
     * for {@code MwScriptLuaBridgeLoader.loadAll}. Purely
     * config-derived (no source reads): an entry whose file is missing
     * is listed and simply declines in {@code loadAll}.
     */
    public List<String> discoveredIds() {
        return List.copyOf(bridgePathsById().keySet());
    }

    /** Normalized bridge id -> normalized entry path, in config order; empty when no config. */
    private Map<String, String> bridgePathsById() {
        LuaScriptsConfig config;
        try {
            config = mConfig.get();
        } catch (RuntimeException e) {
            return Map.of();
        }
        if (config == null) {
            return Map.of();
        }
        List<LuaScriptsConfig.Entry> entries = config.entries();
        if (entries == null) {
            return Map.of();
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (LuaScriptsConfig.Entry entry : entries) {
            String id = bridgeIdOf(entry);
            if (id != null) {
                out.putIfAbsent(id, LuaScriptsConfig.normalize(entry.path()));
            }
        }
        return out;
    }

    /**
     * The bridge id for one config entry, or {@code null} when the
     * entry is not a bridge: exactly the CUSTOM flag, no autostart
     * flags, no type tags, path {@code mwscript/<id>.lua} with a single
     * non-empty id component (see class javadoc).
     */
    private static String bridgeIdOf(LuaScriptsConfig.Entry entry) {
        if (entry == null || entry.flags() == null || !entry.flags().contains(LuaScriptsConfig.Flag.CUSTOM)) {
            return null;
        }
        if (entry.flags().contains(LuaScriptsConfig.Flag.GLOBAL)
                || entry.flags().contains(LuaScriptsConfig.Flag.LOAD)
                || entry.flags().contains(LuaScriptsConfig.Flag.MENU)
                || entry.flags().contains(LuaScriptsConfig.Flag.PLAYER)) {
            return null;
        }
        if (entry.types() != null && !entry.types().isEmpty()) {
            return null;
        }
        String path = LuaScriptsConfig.normalize(entry.path());
        String prefix = MwScriptLuaStateExecutor.SCRIPT_NAME_PREFIX;
        if (!path.startsWith(prefix) || !path.endsWith(LUA_SUFFIX)) {
            return null;
        }
        String id = path.substring(prefix.length(), path.length() - LUA_SUFFIX.length());
        return id.isEmpty() || id.contains("/") ? null : id;
    }

    /** Lookup-id normalization: trimmed, lowercased, separator-free; {@code null} when unusable. */
    private static String normalizeScriptId(String scriptId) {
        if (scriptId == null) {
            return null;
        }
        String id = scriptId.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        return id.isEmpty() || id.contains("/") ? null : id;
    }
}
