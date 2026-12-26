package io.github.jvmmw.mwscript;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hand-computed pins for the dormant MWScript-on-Lua dispatch seam
 * ({@link MwScriptLuaDispatch}). Off-path (Lua disabled, or no Lua-state
 * executor exists — the only honest state today, upstream
 * scriptmanagerimp.cpp:112 @ f4bec41) must reach the legacy runner exactly
 * once with identical instances; the on-path may claim a tick only through
 * an accepting {@link MwScriptLuaDispatch.LuaStateExecutor}.
 */
class MwScriptLuaDispatchTest {

    /** Counting legacy runner standing in for {@code interpreter::run}. */
    static final class CountingLegacy implements MwScriptManager.ProgramRunner {
        int calls;
        MwProgram lastProgram;
        MwContext lastContext;

        @Override
        public void run(MwProgram program, MwContext context) {
            calls++;
            lastProgram = program;
            lastContext = context;
        }
    }

    /** Counting Lua-state executor fake with a preset verdict. */
    static final class CountingLua implements MwScriptLuaDispatch.LuaStateExecutor {
        int calls;
        boolean verdict;
        boolean explode;

        CountingLua(boolean verdict) {
            this.verdict = verdict;
        }

        @Override
        public boolean tryRun(MwProgram program, MwContext context) {
            calls++;
            if (explode) {
                throw new IllegalStateException("lua state unavailable");
            }
            return verdict;
        }
    }

    /** Minimal {@link MwContext} stub: every method returns its zero value. */
    private static MwContext fakeContext() {
        return (MwContext) Proxy.newProxyInstance(
            MwScriptLuaDispatchTest.class.getClassLoader(),
            new Class<?>[] { MwContext.class },
            (proxy, method, args) -> {
                Class<?> type = method.getReturnType();
                if (type == boolean.class) {
                    return false;
                }
                if (type == int.class) {
                    return 0;
                }
                if (type == float.class) {
                    return 0f;
                }
                if (type == char.class) {
                    return ' ';
                }
                if (List.class.isAssignableFrom(type)) {
                    return List.of();
                }
                return null;
            });
    }

    private static MwProgram program() {
        return new MwProgram("testscript", new int[] { 1 }, new int[0], new float[0],
            new String[0], new Locals.Declarations());
    }

    @Test
    void routeMatrixMatchesUpstreamEvidence() {
        // (luaEnabled, executorPresent): only (true, true) may leave the interpreter.
        assertEquals(MwScriptLuaDispatch.Route.INTERPRETER,
            MwScriptLuaDispatch.route(false, false));
        assertEquals(MwScriptLuaDispatch.Route.INTERPRETER,
            MwScriptLuaDispatch.route(false, true));
        assertEquals(MwScriptLuaDispatch.Route.INTERPRETER,
            MwScriptLuaDispatch.route(true, false));
        assertEquals(MwScriptLuaDispatch.Route.LUA_STATE,
            MwScriptLuaDispatch.route(true, true));
    }

    @Test
    void luaOffDispatchIsByteIdenticalLegacyPath() {
        CountingLegacy legacy = new CountingLegacy();
        CountingLua lua = new CountingLua(true);
        MwProgram program = program();
        MwContext context = fakeContext();

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.INTERPRETER, lua, legacy, program, context);

        assertTrue(ran);
        assertEquals(1, legacy.calls);
        assertEquals(0, lua.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
    }

    @Test
    void luaOnWithoutExecutorStaysOnInterpreter() {
        CountingLegacy legacy = new CountingLegacy();
        MwProgram program = program();
        MwContext context = fakeContext();

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.route(true, false), null, legacy, program, context);

        assertTrue(ran);
        assertEquals(1, legacy.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
    }

    @Test
    void luaOnExecutorAcceptsSkipsLegacy() {
        CountingLegacy legacy = new CountingLegacy();
        CountingLua lua = new CountingLua(true);

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, lua, legacy, program(), fakeContext());

        assertTrue(ran);
        assertEquals(1, lua.calls);
        assertEquals(0, legacy.calls);
    }

    @Test
    void luaOnExecutorDeclinesFallsThroughUnchanged() {
        CountingLegacy legacy = new CountingLegacy();
        CountingLua lua = new CountingLua(false);
        MwProgram program = program();
        MwContext context = fakeContext();

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, lua, legacy, program, context);

        assertTrue(ran);
        assertEquals(1, lua.calls);
        assertEquals(1, legacy.calls);
        assertSame(program, legacy.lastProgram);
        assertSame(context, legacy.lastContext);
    }

    @Test
    void luaExecutorFailureFallsThroughToLegacy() {
        CountingLegacy legacy = new CountingLegacy();
        CountingLua lua = new CountingLua(true);
        lua.explode = true;

        boolean ran = MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, lua, legacy, program(), fakeContext());

        assertTrue(ran);
        assertEquals(1, lua.calls);
        assertEquals(1, legacy.calls);
    }

    @Test
    void nullRouteMeansInterpreterAndNullInputsRunNothing() {
        CountingLegacy legacy = new CountingLegacy();
        CountingLua lua = new CountingLua(true);
        MwProgram program = program();
        MwContext context = fakeContext();

        assertTrue(MwScriptLuaDispatch.dispatch(null, lua, legacy, program, context));
        assertEquals(1, legacy.calls);
        assertEquals(0, lua.calls);

        assertFalse(MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, lua, legacy, null, context));
        assertFalse(MwScriptLuaDispatch.dispatch(
            MwScriptLuaDispatch.Route.LUA_STATE, lua, legacy, program, null));
        assertEquals(1, legacy.calls);
        assertEquals(0, lua.calls);
    }

    @Test
    void localsBridgeDelegatesToLiveStorage() {
        Locals.Declarations declarations = new Locals.Declarations();
        declarations.declare('s', "x");
        declarations.declare('l', "n");
        declarations.declare('f', "f");
        Locals.Source source = new Locals.Source() {
            @Override
            public Locals.Declarations declarationsFor(String scriptId) {
                return declarations;
            }

            @Override
            public Locals globalLocalsFor(String scriptId) {
                return null;
            }
        };
        Locals locals = new Locals(source);
        locals.configure("testscript", declarations);
        MwScriptLuaDispatch.LocalsBridge bridge = MwScriptLuaDispatch.overLocals(locals);

        // Hand-computed: x (short) = 7, n (long) = 42, f (float) untouched = 0, size = 3.
        assertTrue(bridge.set("testscript", "x", 7.0));
        assertTrue(bridge.set("testscript", "n", 42.0));
        assertEquals(7.0, bridge.get("testscript", "x"), 0.0);
        assertEquals(42.0, bridge.get("testscript", "n"), 0.0);
        assertEquals(0.0, bridge.get("testscript", "f"), 0.0);
        assertEquals(3, bridge.size("testscript"));
        assertEquals(7, locals.mShorts[0]);
        assertEquals(42, locals.mLongs[0]);

        // Unknown variable: read 0.0, write refused (Locals.java:264-315).
        assertEquals(0.0, bridge.get("testscript", "zzz"), 0.0);
        assertFalse(bridge.set("testscript", "zzz", 1.0));

        assertThrows(NullPointerException.class, () -> MwScriptLuaDispatch.overLocals(null));
    }
}
