/*
 * Dormant MWScript-on-Lua bridge executor (new Java-only rules file; not a port).
 * Upstream citations are to the read-only pin @ f4bec41.
 */
package io.github.jvmmw.mwscript;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaScript;

/**
 * Dormant {@link MwScriptLuaDispatch.LuaStateExecutor} over one engine-lua
 * {@link LuaHost} (pure-Java luaj host; {@code LuaHost.load}/
 * {@code LuaScript.call} in engine-lua, consumed live by
 * {@code LuaGameHost} in {@code io.github.jvmmw.lua}).
 *
 * <p><b>Honest scope.</b> This does <b>not</b> execute an {@link MwProgram}'s
 * bytecode on a Lua VM state: no MWScript-to-Lua transpiler exists upstream
 * or here (MWScript ticks run the C++ interpreter,
 * scriptmanagerimp.cpp:112 @ f4bec41; Lua states run {@code .omwscripts}
 * only, and the one MWScript/Lua bridge is data-only locals exposure,
 * mwscriptbindings.cpp:22-48, 97-199 @ f4bec41 — note
 * locals.cpp:9-20 @ f4bec41 is only includes plus
 * {@code Locals::ensure}, not the bridge). What this executor adds is the
 * narrowest true claim mechanism on top of that data-only bridge: a tick is
 * claimed ({@code true}) only when an explicit bridge script for this
 * program id is loaded in the host under {@link #scriptNameFor(String)} and
 * defines {@link #HANDLER}. It then hands the handler a name-to-number
 * snapshot of the live locals (read through the typed {@link MwContext}
 * segment getters, in declaration order, mirroring the upstream
 * {@code variables} index/pairs reads at mwscriptbindings.cpp:148-210
 * @ f4bec41) and writes back the numeric entries of the table it returns
 * (mirroring {@code new_index} at mwscriptbindings.cpp:171-196 @ f4bec41,
 * with DIFFERS below). The bridge script — not this class — owns whatever
 * the tick does beyond locals.
 *
 * <p><b>Dormant by construction.</b> Nothing constructs this executor in
 * the app today, and even a constructed executor declines every tick that
 * has no bridge script, so the legacy interpreter path is untouched
 * (see {@link MwScriptLuaDispatch#dispatch}: decline falls through with
 * the identical program/context). Construction is expected to stay gated
 * on {@code DebugVars.lua} (off by default,
 * {@code jvmmw.debug.lua}; DebugVars.java:305-308); {@link #gated} encodes
 * exactly that shape (Lua off yields a {@code null} executor, the
 * byte-identical off path) and must not be bypassed by flipping defaults.
 *
 * <p><b>Failure rule.</b> Snapshot reads and the handler call happen
 * before any write-back, so a failure there (context locals unavailable,
 * non-finite local crossing into Lua, Lua handler error) declines with
 * the context untouched and the legacy runner re-runs cleanly. Once the
 * handler returns successfully the tick is claimed: write-back failures
 * are not swallowed into a decline, because declining would re-run the
 * tick on the interpreter after the handler already acted.
 *
 * <p>DIFFERS (invented Java bridge contract, no upstream counterpart): the
 * host script name prefix and the {@code onMwScriptTick} handler name are
 * new. Upstream {@code new_index} throws on an unknown variable
 * (mwscriptbindings.cpp:171-181 @ f4bec41); write-back here silently
 * ignores unknown names, non-number values, and missing names, matching
 * {@link Locals#setVar} (Locals.java:264-286) and
 * {@link MwScriptLuaDispatch.LocalsBridge}. Handler registration via
 * {@code engineHandlers} is not consulted for the claim check because
 * engine-lua exposes no public "has engine handler" query
 * ({@code LuaScript.has} covers globals only); plain global functions are
 * the bridge contract.
 */
public final class MwScriptLuaStateExecutor implements MwScriptLuaDispatch.LuaStateExecutor {

    /** Host script-name prefix: bridge for program {@code id} loads as {@code mwscript/<id>} ({@link #scriptNameFor}). */
    public static final String SCRIPT_NAME_PREFIX = "mwscript/";

    /** Global handler a bridge script must define to claim a tick: {@code function onMwScriptTick(locals) ... end}. */
    public static final String HANDLER = "onMwScriptTick";

    private final Supplier<LuaHost> mHost;

    /** Executor over a fixed host; a {@code null} host declines every tick (dormant construction). */
    public MwScriptLuaStateExecutor(LuaHost host) {
        mHost = () -> host;
    }

    /**
     * Executor over a live host supplier (for example
     * {@code luaGameHost::host}, which answers {@code null} after dispose).
     * A supplier that answers {@code null} declines every tick.
     */
    public MwScriptLuaStateExecutor(Supplier<LuaHost> host) {
        mHost = Objects.requireNonNull(host, "host");
    }

    /**
     * Gated construction: {@code luaEnabled == false} yields {@code null}
     * (the byte-identical interpreter path in
     * {@link MwScriptLuaDispatch#dispatch}); otherwise an executor over
     * {@code host} (which may still be {@code null}, declining every tick).
     * Callers pass the {@code jvmmw.debug.lua} gate value; this method
     * never enables Lua on its own.
     */
    public static MwScriptLuaStateExecutor gated(boolean luaEnabled, Supplier<LuaHost> host) {
        return luaEnabled ? new MwScriptLuaStateExecutor(host) : null;
    }

    /** Host script name an integrator loads a bridge script under for one program id; {@code null} for a null/blank id. */
    public static String scriptNameFor(String scriptId) {
        return scriptId == null || scriptId.isBlank() ? null : SCRIPT_NAME_PREFIX + scriptId;
    }

    /**
     * Claims the tick only when a bridge script for {@code program.id}
     * exists in the host and defines {@link #HANDLER}; see class javadoc
     * for the snapshot/call/write-back phases and failure rule. Reads and
     * writes go through the context's typed segment accessors by declared
     * index ('s' shorts, 'l' longs, 'f' floats, in that order).
     */
    @Override
    public boolean tryRun(MwProgram program, MwContext context) {
        if (program == null || context == null) {
            return false;
        }
        LuaHost host = mHost.get();
        String name = scriptNameFor(program.id);
        if (host == null || name == null) {
            return false;
        }
        LuaScript script = host.script(name);
        if (script == null || !script.has(HANDLER)) {
            return false;
        }

        Locals.Declarations declarations = program.locals == null
            ? new Locals.Declarations() : program.locals;

        // Snapshot phase: reads only. Any failure declines untouched.
        Map<String, Object> snapshot = new LinkedHashMap<>();
        try {
            List<String> shorts = declarations.get('s');
            for (int i = 0; i < shorts.size(); i++) {
                snapshot.put(shorts.get(i), (long) context.getLocalShort(i));
            }
            List<String> longs = declarations.get('l');
            for (int i = 0; i < longs.size(); i++) {
                snapshot.put(longs.get(i), (long) context.getLocalLong(i));
            }
            List<String> floats = declarations.get('f');
            for (int i = 0; i < floats.size(); i++) {
                snapshot.put(floats.get(i), (double) context.getLocalFloat(i));
            }
        } catch (RuntimeException e) {
            return false;
        }

        // Handler phase: the snapshot is a copy crossing into Lua, so a
        // handler mutating its table cannot mutate this context.
        List<Object> returns;
        try {
            returns = script.call(HANDLER, snapshot);
        } catch (RuntimeException e) {
            return false;
        }

        // Write-back phase: tick claimed. Unknown/missing/non-number
        // entries are ignored (DIFFERS in class javadoc).
        if (!returns.isEmpty() && returns.get(0) instanceof Map<?, ?> written) {
            List<String> shorts = declarations.get('s');
            for (int i = 0; i < shorts.size(); i++) {
                if (written.get(shorts.get(i)) instanceof Number value) {
                    context.setLocalShort(i, (short) value.doubleValue());
                }
            }
            List<String> longs = declarations.get('l');
            for (int i = 0; i < longs.size(); i++) {
                if (written.get(longs.get(i)) instanceof Number value) {
                    context.setLocalLong(i, (int) value.doubleValue());
                }
            }
            List<String> floats = declarations.get('f');
            for (int i = 0; i < floats.size(); i++) {
                if (written.get(floats.get(i)) instanceof Number value) {
                    context.setLocalFloat(i, value.floatValue());
                }
            }
        }
        return true;
    }
}
