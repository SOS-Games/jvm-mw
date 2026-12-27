/*
 * Dormant MWScript-on-Lua dispatch seam (new Java-only rules file; not a port).
 * Upstream citations are to the read-only pin @ f4bec41.
 */
package io.github.jvmmw.mwscript;

import java.util.Objects;

/**
 * Dormant seam for the "MWScript flow rolls into the Lua era" migration:
 * decides, per MWScript tick, whether the compiled program runs on the
 * legacy interpreter or is offered first to a Lua VM-state executor.
 *
 * <p><b>Premise check (upstream @ f4bec41): MWScript does not execute on
 * Lua VM states, today or upstream.</b> {@code ScriptManager::run} executes
 * through the C++ interpreter ({@code mInterpreter.run}, scriptmanagerimp.cpp:87-127,
 * esp. line 112); the whole {@code mwscript/} tree references the Lua manager
 * only for notifications (interpretercontext.cpp:444 {@code objectActivated},
 * miscextensions.cpp:1754 {@code reloadAllScripts},
 * transformationextensions.cpp:442,499 {@code objectTeleported}). Lua VM
 * states ({@code LuaUtil::LuaState}, components/lua/luastate.hpp:122,220,
 * one {@code sol::state} owned by the Lua manager at luamanagerimp.cpp:79 and
 * handed to each scripts container at scriptscontainer.cpp:31) execute
 * {@code .omwscripts} Lua code only. The one real MWScript/Lua bridge is
 * data-only: Lua bindings expose live MWScript locals
 * (mwscriptbindings.cpp:22-48, 97-199; locals live on RefData/GlobalScripts,
 * mwscriptbindings.cpp:27-33), never execution.
 *
 * <p><b>Java today mirrors that split.</b> MWScript ticks run
 * {@code MwScriptHost -> MwScriptManager -> Interpreter}
 * (MwScriptHost.java:434-490); Lua runs separately through
 * {@code LuaGameHost} over the single engine {@code LuaHost}
 * (LuaGameHost.java:18-38, one registry DIFFERS note), gated off by default
 * ({@code DebugVars.lua}, DebugVars.java:305-308; gate at JvmMwApp.java:1443-1447).
 *
 * <p>This class is therefore <b>dormant</b>: nothing calls it yet. One
 * executor now exists ({@link MwScriptLuaStateExecutor}, over the engine-lua
 * {@code LuaHost}), but it is constructed nowhere and claims a tick only
 * when a bridge script for that program id defines its handler, so with
 * today's honest inputs ({@code luaExecutorPresent == false}, or a present
 * executor with no bridge script loaded) {@link #route}/{@link #dispatch}
 * yield {@link Route#INTERPRETER} behavior and run the legacy runner with
 * the exact program/context instances handed in, so wiring it in changes
 * no behavior. An executor may claim ticks only
 * by returning {@code true} from {@link LuaStateExecutor#tryRun}; declining
 * or throwing falls through to the legacy runner unchanged.
 */
public final class MwScriptLuaDispatch {

    /** Where one validated MWScript tick executes. */
    public enum Route {
        /** Legacy C++-interpreter analogue: {@code Interpreter::run}
         *  (scriptmanagerimp.cpp:112 @ f4bec41) via {@link MwScriptManager.ProgramRunner}. */
        INTERPRETER,
        /** Reserved for a Lua VM-state executor
         *  ({@code LuaUtil::LuaState}, components/lua/luastate.hpp:122 @ f4bec41).
         *  {@link MwScriptLuaStateExecutor} is the dormant implementation;
         *  see class javadoc. */
        LUA_STATE
    }

    /**
     * Lua VM-state MWScript executor seam (see {@link MwScriptLuaStateExecutor}
     * for the dormant implementation). Returns {@code true} when the
     * program ran on a Lua state (legacy runner skipped), {@code false} to
     * decline and fall through. Implementations must not throw for ordinary
     * declines; a {@link RuntimeException} is caught by {@link #dispatch}
     * and also falls through (upstream Lua handler failures are logged and
     * counted, never thrown into the game loop, scriptscontainer.hpp:248-263
     * @ f4bec41). The script id is {@code program.id} (MwProgram.java:22).
     */
    @FunctionalInterface
    public interface LuaStateExecutor {
        boolean tryRun(MwProgram program, MwContext context);
    }

    /**
     * Data-only locals bridge mirroring upstream
     * {@code openmw.world.mwscript} variables (mwscriptbindings.cpp:45-48,
     * 148-199 @ f4bec41): name/index read-write plus size over the live
     * storage. Storage stays in {@link Locals} (the RefData/GlobalScripts
     * analogue, mwscriptbindings.cpp:27-33); values are never copied onto a
     * Lua VM state. DIFFERS: upstream {@code new_index} throws on an unknown
     * variable (mwscriptbindings.cpp:171-181); this bridge returns
     * {@code false}, matching {@link Locals#setVar} (Locals.java:264-286).
     */
    public interface LocalsBridge {
        /** Value as double; {@code 0.0} for an unknown variable (Locals.java:297-315). */
        double get(String scriptId, String var);

        /** {@code false} when the variable does not exist (Locals.java:264-286). */
        boolean set(String scriptId, String var, double value);

        /** Total declared locals (mwscriptbindings.cpp:148-149 {@code __len__}). */
        int size(String scriptId);
    }

    private MwScriptLuaDispatch() {
    }

    /**
     * Route rules, hand-derived from the premise check above: Lua off always
     * stays on the interpreter; Lua on stays on the interpreter until a real
     * Lua-state executor is supplied; only {@code (true, true)} routes to
     * {@link Route#LUA_STATE}.
     */
    public static Route route(boolean luaEnabled, boolean luaExecutorPresent) {
        return luaEnabled && luaExecutorPresent ? Route.LUA_STATE : Route.INTERPRETER;
    }

    /**
     * Runs one already-validated MWScript tick. Null program/context runs
     * nothing and returns {@code false} (fail-open into the frame loop,
     * mirroring MwScriptHost.java:429-452). A null route means
     * {@link Route#INTERPRETER}. On the Lua route a non-null executor gets
     * first claim; acceptance skips the legacy runner, decline/failure
     * falls through with the identical program/context instances. Returns
     * {@code true} when either path ran the program, {@code false} when
     * nothing ran (null inputs, or Lua route declined with no legacy runner).
     * Legacy exceptions propagate to the caller, exactly as
     * {@link MwScriptManager.ProgramRunner} exceptions reach
     * {@code MwScriptManager.run} today (MwScriptManager.java:177-186).
     */
    public static boolean dispatch(Route route, LuaStateExecutor luaExecutor,
                                   MwScriptManager.ProgramRunner legacy,
                                   MwProgram program, MwContext context) {
        if (program == null || context == null) {
            return false;
        }
        if (route == Route.LUA_STATE && luaExecutor != null) {
            try {
                if (luaExecutor.tryRun(program, context)) {
                    return true;
                }
            } catch (RuntimeException declined) {
                // Fall through to the legacy runner with untouched inputs.
            }
        }
        if (legacy == null) {
            return false;
        }
        legacy.run(program, context);
        return true;
    }

    /** Live {@link LocalsBridge} over one locals storage (no copying). */
    public static LocalsBridge overLocals(Locals locals) {
        Objects.requireNonNull(locals, "locals");
        return new LocalsBridge() {
            @Override
            public double get(String scriptId, String var) {
                return locals.getVarAsDouble(scriptId, var);
            }

            @Override
            public boolean set(String scriptId, String var, double value) {
                return locals.setVar(scriptId, var, value);
            }

            @Override
            public int size(String scriptId) {
                return locals.getSize(scriptId);
            }
        };
    }
}
