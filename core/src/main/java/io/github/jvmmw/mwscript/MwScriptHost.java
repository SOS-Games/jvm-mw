/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Objects;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmScript;

/**
 * Host wiring for the MWScript VM (apps/openmw/mwscript/scriptmanagerimp.cpp:27-37,
 * 39-85, 155-201 @ f4bec41): one place that builds the compiler context, the
 * keyword registry, the opcode-populated {@link Interpreter}, and the
 * {@link MwScriptManager} cache over an {@link EsmFile}, with {@link MwGlobalsStore}
 * as the global-variable store.
 *
 * <p>DIFFERS-by-design: upstream reaches the World, WindowManager and ESMStore
 * through Environment singletons; Java injects them (same precedent as
 * {@link InterpreterContextImpl}). The compiler context mirrors
 * apps/openmw/mwscript/compilercontext.cpp:43-94 @ f4bec41 with the injected
 * seams substituted: globals through {@link MwGlobalsStore}, member scripts
 * through {@link InterpreterContextImpl.World} plus the manager's locals, ids
 * through the {@code EsmFile} maps. {@code canDeclareLocals} is always the
 * full-compile answer (upstream Type_Full, compilercontext.cpp:43-46).
 *
 * <p>Two-phase init: the compiler context needs the manager (member types,
 * declaration lookup) and the manager needs the compiler, so both hold a slot
 * filled immediately after manager construction, before {@link #create} returns.
 * No script can compile before that fill. Per-reference {@link Locals} are cached
 * by handle identity; {@link #forgetRef} evicts.
 */
public final class MwScriptHost {

    /**
     * Compile-time environment (compilercontext.cpp:38-94 @ f4bec41 over the
     * injected seams). DIFFERS: {@code isId} upstream searches 21 per-type
     * stores (compilercontext.cpp:79-94); Java checks the four EsmFile maps
     * that hold those records (scripts, objects, npcs, creatures). Member
     * resolution upstream builds a ManualRef and asks the class for its script
     * (compilercontext.cpp:64-67); here World.resolveExplicit/scriptOf answer.
     * An unresolved reference reads (' ', true) instead of failing the lookup.
     */
    private static final class HostCompilerContext implements CompilerContext {

        private final KeywordRegistry mRegistry;
        private final MwGlobalsStore mGlobals;
        private final EsmFile mEsmFile;
        private final InterpreterContextImpl.World mWorld;
        private final MwScriptManager[] mManagerSlot;
        private final boolean mCanDeclareLocals;

        HostCompilerContext(KeywordRegistry registry, MwGlobalsStore globals, EsmFile esmFile,
                            InterpreterContextImpl.World world, MwScriptManager[] managerSlot) {
            this(registry, globals, esmFile, world, managerSlot, true);
        }

        HostCompilerContext(KeywordRegistry registry, MwGlobalsStore globals, EsmFile esmFile,
                            InterpreterContextImpl.World world, MwScriptManager[] managerSlot,
                            boolean canDeclareLocals) {
            mRegistry = registry;
            mGlobals = globals;
            mEsmFile = esmFile;
            mWorld = world;
            mManagerSlot = managerSlot;
            mCanDeclareLocals = canDeclareLocals;
        }

        // OpenMW apps/openmw/mwscript/compilercontext.cpp:43-46 @ f4bec41 (Type_Full)
        @Override
        public boolean canDeclareLocals() {
            return mCanDeclareLocals;
        }

        // OpenMW components/compiler/context.hpp:29-31 @ f4bec41
        @Override
        public KeywordRegistry getExtensions() {
            return mRegistry;
        }

        // OpenMW apps/openmw/mwscript/compilercontext.cpp:48-51 @ f4bec41
        @Override
        public char getGlobalType(String name) {
            return mGlobals.getGlobalType(name);
        }

        // OpenMW apps/openmw/mwscript/compilercontext.cpp:53-77 @ f4bec41
        @Override
        public MemberType getMemberType(String name, String id) {
            String scriptId;
            boolean reference;
            EsmScript scriptRecord = mEsmFile.scripts.get(id.toLowerCase(Locale.ROOT));
            if (scriptRecord != null) {
                scriptId = scriptRecord.lowerId();
                reference = false;
            } else {
                reference = true;
                Object ptr = mWorld == null ? null : mWorld.resolveExplicit(id, false);
                scriptId = ptr == null ? null : mWorld.scriptOf(ptr);
            }
            char type = ' ';
            MwScriptManager manager = mManagerSlot[0];
            if (scriptId != null && !scriptId.isEmpty() && manager != null) {
                type = manager.getLocals(scriptId).getType(name.toLowerCase(Locale.ROOT));
            }
            return new MemberType(type, reference);
        }

        // OpenMW apps/openmw/mwscript/compilercontext.cpp:79-94 @ f4bec41 (four collapsed maps — DIFFERS above)
        @Override
        public boolean isId(String id) {
            String key = id.toLowerCase(Locale.ROOT);
            return mEsmFile.scripts.containsKey(key)
                || mEsmFile.objects.containsKey(key)
                || mEsmFile.npcs.containsKey(key)
                || mEsmFile.creatures.containsKey(key);
        }
    }

    private final MwScriptManager mManager;
    private final Interpreter mInterpreter;
    private final MwGlobalsStore mGlobals;
    private final EsmScriptStore mScriptStore;
    private final InterpreterContextImpl.Messages mMessages;
    private final InterpreterContextImpl.World mWorld;
    private final InterpreterContextImpl.Activation mActivation;
    private final InterpreterContextImpl.DeclarationsLookup mDeclLookup;
    private final Locals.Source mLocalsSource;
    private final CompilerContext mDialogueContext;
    private final IdentityHashMap<Object, Locals> mRefLocals = new IdentityHashMap<>();

    private MwScriptHost(MwScriptManager manager, Interpreter interpreter, MwGlobalsStore globals,
                         EsmScriptStore scriptStore, InterpreterContextImpl.Messages messages,
                         InterpreterContextImpl.World world, InterpreterContextImpl.Activation activation,
                         InterpreterContextImpl.DeclarationsLookup declLookup, Locals.Source localsSource,
                         CompilerContext dialogueContext) {
        mManager = manager;
        mInterpreter = interpreter;
        mGlobals = globals;
        mScriptStore = scriptStore;
        mMessages = messages;
        mWorld = world;
        mActivation = activation;
        mDeclLookup = declLookup;
        mLocalsSource = localsSource;
        mDialogueContext = dialogueContext;
    }

    /**
     * Builds registry, compiler context, compiler, interpreter (opcodes
     * installed), and manager, in that order. Null callbacks install the
     * no-op defaults; null world/messages/activation/errorSink keep the
     * {@link InterpreterContextImpl} fallbacks.
     */
    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:27-37 @ f4bec41 (ctor installs opcodes into mInterpreter)
    public static MwScriptHost create(EsmFile esmFile, MwGlobalsStore globals,
                                      Extensions.Callbacks callbacks,
                                      InterpreterContextImpl.World world,
                                      InterpreterContextImpl.Activation activation,
                                      InterpreterContextImpl.Messages messages,
                                      MwScriptManager.ErrorSink errorSink) {
        Objects.requireNonNull(esmFile, "esmFile");
        Objects.requireNonNull(globals, "globals");
        KeywordRegistry registry = MwKeywords.create();
        MwScriptManager[] managerSlot = new MwScriptManager[1];
        CompilerContext context = new HostCompilerContext(registry, globals, esmFile, world, managerSlot);
        CompilerContext dialogueContext = new HostCompilerContext(registry, globals, esmFile, world,
            managerSlot, false);
        MwCompiler compiler = new MwCompiler(context);
        Interpreter interpreter = new Interpreter();
        Extensions.installOpcodes(interpreter, false,
            callbacks == null ? new Extensions.Callbacks() : callbacks);
        EsmScriptStore scriptStore = new EsmScriptStore(esmFile);
        InterpreterContextImpl.DeclarationsLookup declLookup = id -> {
            MwScriptManager manager = managerSlot[0];
            if (manager == null) {
                throw new IllegalStateException("script manager not available in this context");
            }
            return manager.getLocals(id);
        };
        MwScriptManager manager = new MwScriptManager(scriptStore, compiler, interpreter::run, errorSink,
            desc -> new InterpreterContextImpl(desc, globals, messages, world, activation, declLookup));
        managerSlot[0] = manager;
        return new MwScriptHost(manager, interpreter, globals, scriptStore, messages, world, activation,
            declLookup, scriptStore.localsSource(manager), dialogueContext);
    }

    /**
     * BNAM compile context: same seams as the full-compile context but
     * result scripts may not declare locals
     * (compilercontext.cpp:43-46 dialogue variant @ f4bec41).
     */
    public CompilerContext dialogueCompilerContext() {
        return mDialogueContext;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:27-37 @ f4bec41 (the wired manager)
    public MwScriptManager manager() {
        return mManager;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:34 @ f4bec41 (mInterpreter with opcodes installed)
    public Interpreter interpreter() {
        return mInterpreter;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:247-251 @ f4bec41 (the injected global store)
    public MwGlobalsStore globals() {
        return mGlobals;
    }

    // OpenMW apps/openmw/mwscript/scriptmanagerimp.cpp:44 @ f4bec41 (the ESMStore-backed script reads)
    public EsmScriptStore scriptStore() {
        return mScriptStore;
    }

    /**
     * Execution context for one reference run. Argument order is the locals+ref
     * ctor order (interpretercontext.cpp:117-121 @ f4bec41); the global-scripts
     * registry is attached so global member access resolves
     * (interpretercontext.cpp:47-63 @ f4bec41).
     */
    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:117-121 @ f4bec41
    public InterpreterContextImpl contextFor(Locals locals, Object ref) {
        InterpreterContextImpl context = new InterpreterContextImpl(locals, ref, mGlobals, mMessages,
            mWorld, mActivation, mDeclLookup);
        context.setGlobalScripts(mManager.getGlobalScripts());
        return context;
    }

    /**
     * The reference's configured locals, cached by identity: the attached
     * script comes from World.scriptOf (Class::getScript,
     * interpretercontext.cpp:57 @ f4bec41) and configuration clones a
     * registered global script's arrays when one exists
     * (locals.cpp:32-60 @ f4bec41). Null world or script throws
     * {@link IllegalStateException}, never a silent empty locals.
     */
    // OpenMW apps/openmw/mwscript/locals.cpp:32-60 @ f4bec41
    public Locals localsForRef(Object ref) {
        if (ref == null) {
            throw new IllegalArgumentException("ref must not be null");
        }
        Locals cached = mRefLocals.get(ref);
        if (cached != null) {
            return cached;
        }
        if (mWorld == null) {
            throw new IllegalStateException("world not available in this context");
        }
        String scriptId = mWorld.scriptOf(ref);
        if (scriptId == null || scriptId.isEmpty()) {
            throw new IllegalStateException("reference has no attached script");
        }
        Locals locals = new Locals(mLocalsSource);
        locals.configure(scriptId, mManager.getLocals(scriptId));
        mRefLocals.put(ref, locals);
        return locals;
    }

    /** Evicts the cached locals for ref (next {@link #localsForRef} reconfigures fresh). */
    public void forgetRef(Object ref) {
        mRefLocals.remove(ref);
    }
}
