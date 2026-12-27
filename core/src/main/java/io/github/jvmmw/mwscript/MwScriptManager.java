/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiled-script cache and segment model (apps/openmw/mwscript/scriptmanagerimp.hpp:38-85,
 * scriptmanagerimp.cpp:27-211 @ f4bec41; interface apps/openmw/mwbase/scriptmanager.hpp:30-62
 * @ f4bec41).
 *
 * <p>OpenMW compiles through Compiler::Scanner/FileParser, executes through
 * Interpreter::Interpreter, and reads texts from the ESMStore; Java takes
 * those as injected callbacks ({@link Compiler}, {@link ProgramRunner},
 * {@link ScriptStore}; wiring: the compiler/interpreter ports and the ESM
 * store supply them). {@code getExtensions} has no Java counterpart yet and
 * is not ported. Locals come from the compiled segment first, then the
 * quick-parsed {@code mOtherLocals} segment (scriptmanagerimp.cpp:155-201
 * @ f4bec41).
 */
public final class MwScriptManager implements GlobalScripts.ScriptRunner {

    /** Script texts by id (ESMStore get&lt;Script&gt;, scriptmanagerimp.cpp:44,144,171 @ f4bec41). */
    public interface ScriptStore {
        boolean exists(String id);

        String textOf(String id);

        List<String> scriptIds();

        List<String> startupScriptIds();
    }

    /**
     * One compiled script (scriptmanagerimp.hpp:46-57 @ f4bec41).
     * {@code mInactive} holds target ids whose execution threw.
     */
    public static final class CompiledScript {
        public final MwProgram mProgram;
        public final Locals.Declarations mLocals;
        public final Set<String> mInactive = new HashSet<>();

        public CompiledScript(MwProgram program, Locals.Declarations locals) {
            mProgram = program;
            mLocals = locals;
        }
    }

    /** Compiler callback: returns null on compile failure (already reported), throws on unexpected errors. */
    public interface Compiler {
        CompiledScript compile(String name, String text);

        /** Quick declaration-only parse (Compiler::QuickFileParser, scriptmanagerimp.cpp:178-179 @ f4bec41). */
        Locals.Declarations quickLocals(String name, String text);
    }

    /** Interpreter callback (Interpreter::Interpreter::run, scriptmanagerimp.cpp:112 @ f4bec41). */
    public interface ProgramRunner {
        void run(MwProgram program, MwContext context);
    }

    /** Builds the context for a global script run (globalscripts.cpp:180 @ f4bec41). */
    public interface ContextFactory {
        MwContext create(GlobalScripts.GlobalScriptDesc desc);
    }

    /** DebugLog sink; null means silent. */
    public interface ErrorSink {
        void error(String message);
    }

    /** compileAll tally (scriptmanagerimp.cpp:139-153 @ f4bec41). */
    public record CompileAllResult(int count, int success) {
    }

    private final ScriptStore mStore;
    private final Compiler mCompiler;
    private final ProgramRunner mProgramRunner;
    private final ErrorSink mErrorSink;
    private final ContextFactory mContextFactory;

    private final Map<String, CompiledScript> mScripts = new HashMap<>();
    private final GlobalScripts mGlobalScripts;
    private final Map<String, Locals.Declarations> mOtherLocals = new HashMap<>();
    /** Dormant Lua dispatch (Batch AU wiring); null supplier = INTERPRETER. */
    private java.util.function.Supplier<MwScriptLuaDispatch.Route> mLuaRouteSupplier;
    private MwScriptLuaDispatch.LuaStateExecutor mLuaExecutor;

    public void setLuaDispatch(java.util.function.Supplier<MwScriptLuaDispatch.Route> routeSupplier,
            MwScriptLuaDispatch.LuaStateExecutor executor) {
        mLuaRouteSupplier = routeSupplier;
        mLuaExecutor = executor;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:27-37 @ f4bec41
    // (opcode installation and warnings mode have no Java counterpart yet).
    public MwScriptManager(ScriptStore store, Compiler compiler, ProgramRunner programRunner) {
        this(store, compiler, programRunner, null, null);
    }

    public MwScriptManager(ScriptStore store, Compiler compiler, ProgramRunner programRunner,
                           ErrorSink errorSink, ContextFactory contextFactory) {
        mStore = store;
        mCompiler = compiler;
        mProgramRunner = programRunner;
        mErrorSink = errorSink;
        mContextFactory = contextFactory;
        mGlobalScripts = new GlobalScripts(new GlobalScripts.ScriptSource() {
            @Override
            public boolean scriptExists(String id) {
                return mStore.exists(id);
            }

            @Override
            public Locals.Declarations declarationsFor(String id) {
                return getLocals(id);
            }

            @Override
            public List<String> startupScriptIds() {
                return mStore.startupScriptIds();
            }
        }, null, errorSink == null ? null : errorSink::error);
    }

    private void logError(String message) {
        if (mErrorSink != null) {
            mErrorSink.error(message);
        }
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:39-85 @ f4bec41
    public boolean compile(String name) {
        if (mStore.exists(name)) {
            boolean success = true;
            CompiledScript compiled = null;
            try {
                compiled = mCompiler.compile(name, mStore.textOf(name));
                if (compiled == null) {
                    success = false;
                }
            } catch (RuntimeException error) {
                logError("Error: An exception has been thrown: " + error.getMessage());
                success = false;
            }

            if (!success) {
                logError("Error: script compiling failed: " + name);
            }

            if (success) {
                // emplace: an existing entry wins (scriptmanagerimp.cpp:78)
                mScripts.putIfAbsent(name, compiled);
                return true;
            }
        }

        return false;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:87-127 @ f4bec41
    public boolean run(String name, MwContext interpreterContext) {
        CompiledScript compiled = mScripts.get(name);

        if (compiled == null) {
            if (!compile(name)) {
                // failed -> ignore script from now on.
                mScripts.putIfAbsent(name,
                    new CompiledScript(new MwProgram(), new Locals.Declarations()));
                return false;
            }

            compiled = mScripts.get(name);
        }

        String target = interpreterContext.getTarget();
        if (compiled.mProgram.instructions.length > 0
            && !compiled.mInactive.contains(target)) {
            try {
                MwScriptLuaDispatch.Route route = mLuaRouteSupplier == null
                    ? MwScriptLuaDispatch.Route.INTERPRETER : mLuaRouteSupplier.get();
                if (!MwScriptLuaDispatch.dispatch(route, mLuaExecutor, mProgramRunner,
                        compiled.mProgram, interpreterContext)) {
                    return false;
                }
                return true;
            } catch (InterpreterContextImpl.MissingImplicitRefError e) {
                logError("Execution of script " + name + " failed: " + e.getMessage());
            } catch (RuntimeException e) {
                logError("Execution of script " + name + " failed: " + e.getMessage());

                compiled.mInactive.add(target); // don't execute again.
            }
        }
        return false;
    }

    // GlobalScripts.ScriptRunner (globalscripts.cpp:180-182 @ f4bec41)
    @Override
    public boolean run(String name, GlobalScripts.GlobalScriptDesc desc) {
        MwContext context = mContextFactory == null
            ? new InterpreterContextImpl(desc)
            : mContextFactory.create(desc);
        return run(name, context);
    }

    /** Runs every active global script (globalscripts.cpp:174-185 @ f4bec41). */
    public void runGlobalScripts() {
        mGlobalScripts.run(this);
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:129-137 @ f4bec41
    public void clear() {
        for (CompiledScript script : mScripts.values()) {
            script.mInactive.clear();
        }

        mGlobalScripts.clear();
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:139-153 @ f4bec41
    public CompileAllResult compileAll() {
        int count = 0;
        int success = 0;

        for (String id : mStore.scriptIds()) {
            ++count;

            if (compile(id)) {
                ++success;
            }
        }

        return new CompileAllResult(count, success);
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:155-201 @ f4bec41
    public Locals.Declarations getLocals(String name) {
        CompiledScript compiled = mScripts.get(name);
        if (compiled != null) {
            return compiled.mLocals;
        }

        Locals.Declarations other = mOtherLocals.get(name);
        if (other != null) {
            return other;
        }

        if (mStore.exists(name)) {
            Locals.Declarations locals;
            try {
                locals = mCompiler.quickLocals(name, mStore.textOf(name));
            } catch (RuntimeException error) {
                logError("Error: An exception has been thrown: " + error.getMessage());
                locals = new Locals.Declarations();
            }
            if (locals == null) {
                locals = new Locals.Declarations();
            }

            mOtherLocals.putIfAbsent(name, locals);
            return mOtherLocals.get(name);
        }

        throw new IllegalStateException("script " + name + " does not exist");
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:203-206 @ f4bec41
    public GlobalScripts getGlobalScripts() {
        return mGlobalScripts;
    }

    /** Late-binds targeted-global resolution (globalscripts.cpp:123-126 @ f4bec41). */
    public void setGlobalScriptPtrResolver(GlobalScripts.PtrResolver resolver) {
        mGlobalScripts.setPtrResolver(resolver);
    }
}
