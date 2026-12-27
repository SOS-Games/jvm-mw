/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import io.github.jvmmw.esm.CellRef;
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
 * by {@link #refKey} (identity upstream, the stable takeKey for cell refs here,
 * cell-qualified when the caller supplies a cell key); {@link #forgetRef} evicts.
 * Per-frame ticks ({@link #runAttachedScript}, {@link #runItemScript},
 * {@link #tickGlobalScripts}) respect the scripts-enabled / paused+main-menu
 * gate (engine.cpp:239-255 @ f4bec41); see {@link #canTickScripts()}.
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
    // Keyed by refKey: takeKey strings for cell refs, the handle itself otherwise.
    private final Map<Object, Locals> mRefLocals = new HashMap<>();
    // Script id each cached locals was configured for (save snapshots key on it).
    private final Map<Object, String> mRefScriptIds = new HashMap<>();
    // Tick gate (engine.cpp:246-255 @ f4bec41): scripts-enabled defaults on
    // (worldimp.cpp:196 @ f4bec41); paused/main-menu default off.
    private boolean mScriptsEnabled = true;
    private boolean mPaused;
    private boolean mMainMenuOpen;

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
        return create(esmFile, globals, callbacks, world, activation, messages, errorSink,
            null, null);
    }

    public static MwScriptHost create(EsmFile esmFile, MwGlobalsStore globals,
                                      Extensions.Callbacks callbacks,
                                      InterpreterContextImpl.World world,
                                      InterpreterContextImpl.Activation activation,
                                      InterpreterContextImpl.Messages messages,
                                      MwScriptManager.ErrorSink errorSink,
                                      java.util.function.Supplier<MwScriptLuaDispatch.Route> luaRoute,
                                      MwScriptLuaDispatch.LuaStateExecutor luaExecutor) {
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
        manager.setLuaDispatch(luaRoute, luaExecutor);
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
    /**
     * Cache key for one reference's locals. Upstream keys on the persistent
     * Ptr/RefData identity (ptr.hpp:73-77, refdata.hpp:48 @ f4bec41): each
     * cell's store owns its Ptrs, so identical takeKeys in different cells
     * never share a RefData (engine.cpp:185 @ f4bec41). Java rebuilds CellRef
     * objects on every cell load, so a cell ref keys on its stable takeKey
     * (frmr:refId:startPos, CellRef.java:85-89) — the same key the save
     * layers use. Callers that know the owning cell pass a {@code cellKey}
     * (see {@link #localsForRef(Object, String)}); with no cell key two
     * placements with identical takeKeys in different cells still share
     * locals (DIFFERS, legacy path). Other handles (player identity, item
     * units) key by themselves regardless of {@code cellKey}.
     */
    static Object refKey(Object ref) {
        return refKey(ref, null);
    }

    static Object refKey(Object ref, String cellKey) {
        if (!(ref instanceof CellRef cellRef)) {
            return ref;
        }
        String takeKey = cellRef.takeKey();
        return cellKey == null || cellKey.isEmpty() ? takeKey : cellKey + "#" + takeKey;
    }

    // OpenMW apps/openmw/mwscript/locals.cpp:32-60 @ f4bec41
    public Locals localsForRef(Object ref) {
        return localsForRef(ref, null);
    }

    /**
     * Cell-qualified form of {@link #localsForRef(Object)}: a non-empty
     * {@code cellKey} (stable cell identity string chosen by the caller, e.g.
     * interior name or exterior grid) scopes a cell ref's locals to that cell,
     * mirroring upstream per-cell-store Ptr identity (ptr.hpp:73-77 @ f4bec41).
     * Null/empty {@code cellKey} keeps the legacy bare-takeKey entry, so
     * restored save rows keyed by bare takeKey still resolve on that path.
     * Non-cell-ref handles ignore {@code cellKey}.
     */
    public Locals localsForRef(Object ref, String cellKey) {
        if (ref == null) {
            throw new IllegalArgumentException("ref must not be null");
        }
        Object key = refKey(ref, cellKey);
        Locals cached = mRefLocals.get(key);
        if (cached != null) {
            // A cached entry configured for another script (the world now
            // reports a different attached script for this key) must not be
            // handed out: its arrays are sized for the old declarations.
            // Null world / empty script cannot validate, so keep the entry
            // (restore-before-load relies on that).
            if (mWorld != null) {
                String current = mWorld.scriptOf(ref);
                if (current != null && !current.isEmpty() && !current.equals(mRefScriptIds.get(key))) {
                    mRefLocals.remove(key);
                    mRefScriptIds.remove(key);
                    cached = null;
                }
            }
            if (cached != null) {
                return cached;
            }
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
        mRefLocals.put(key, locals);
        mRefScriptIds.put(key, scriptId);
        return locals;
    }

    /**
     * Configured locals for one container-held item unit, cached by the
     * unit itself (upstream item Ptrs carry Class::getScript through their
     * record, localscripts.cpp:57-62 @ f4bec41; the app resolves the script
     * id and passes it here because {@link #localsForRef} keys on
     * World.scriptOf, which answers only for cell refs). Each unit gets its
     * own instance (D3); {@link #forgetRef} evicts.
     */
    public Locals localsForItemUnit(Object unit, String scriptId) {
        if (unit == null) {
            throw new IllegalArgumentException("unit must not be null");
        }
        if (scriptId == null || scriptId.isEmpty()) {
            throw new IllegalStateException("item has no attached script");
        }
        Object key = refKey(unit);
        Locals cached = mRefLocals.get(key);
        if (cached != null && scriptId.equals(mRefScriptIds.get(key))) {
            return cached;
        }
        // Cache miss, or a unit now asked under a different script: configure
        // fresh for scriptId (arrays sized by its declarations).
        Locals locals = new Locals(mLocalsSource);
        locals.configure(scriptId, mManager.getLocals(scriptId));
        mRefLocals.put(key, locals);
        mRefScriptIds.put(key, scriptId);
        return locals;
    }

    /**
     * Scripts-enabled switch (worldimp.cpp:2758-2767 @ f4bec41,
     * {@code toggleScripts}/{@code getScriptsEnabled}; defaults on,
     * worldimp.cpp:196 @ f4bec41). While disabled, per-frame ticks
     * ({@link #runAttachedScript}, {@link #runItemScript},
     * {@link #tickGlobalScripts}) are skipped (engine.cpp:248-255 @ f4bec41);
     * locals lookup itself is not gated.
     */
    public void setScriptsEnabled(boolean enabled) {
        mScriptsEnabled = enabled;
    }

    public boolean isScriptsEnabled() {
        return mScriptsEnabled;
    }

    /**
     * Paused state mirrored from the app calendar
     * (datetimemanager.cpp:255-261 @ f4bec41). Paused alone does not stop
     * script ticks upstream — engine.cpp:246-248 @ f4bec41 still runs them
     * outside the main menu; it only suppresses time advance
     * (engine.cpp:260-265 @ f4bec41).
     */
    public void setPaused(boolean paused) {
        mPaused = paused;
    }

    public boolean isPaused() {
        return mPaused;
    }

    /**
     * Main-menu visibility mirrored from the app
     * (engine.cpp:246 {@code GM_MainMenu} @ f4bec41). Only together with
     * {@link #setPaused(boolean) paused} does it suppress script ticks.
     */
    public void setMainMenuOpen(boolean open) {
        mMainMenuOpen = open;
    }

    public boolean isMainMenuOpen() {
        return mMainMenuOpen;
    }

    /**
     * Tick predicate (engine.cpp:246-255 @ f4bec41): ticks run unless
     * scripts are disabled, or the game is paused with the main menu open.
     * Note paused alone (menus/console closed) still ticks upstream; a
     * blanket paused-blocks-ticks gate would diverge from that pin.
     */
    public boolean canTickScripts() {
        return mScriptsEnabled && !(mPaused && mMainMenuOpen);
    }

    /**
     * One per-frame tick of the attached script for ref (engine.cpp:177-188
     * {@code executeLocalScripts} @ f4bec41, one {@code ScriptManager::run}
     * per registered Ptr with that Ptr's RefData locals). Fail-open: a null
     * ref, no world, no attached script, a missing script record, or a
     * failed run returns false instead of throwing into the frame loop;
     * script errors are already logged and deactivated by
     * {@link MwScriptManager#run} (scriptmanagerimp.cpp:87-127 @ f4bec41).
     * The strict {@link #localsForRef} contract is unchanged for callers
     * that resolve locals themselves. Skipped (false) while
     * {@link #canTickScripts()} is false.
     */
    public boolean runAttachedScript(Object ref) {
        return runAttachedScript(ref, null);
    }

    /** Cell-qualified form of {@link #runAttachedScript(Object)}; see {@link #localsForRef(Object, String)}. */
    public boolean runAttachedScript(Object ref, String cellKey) {
        if (ref == null || mWorld == null || !canTickScripts()) {
            return false;
        }
        String scriptId;
        try {
            scriptId = mWorld.scriptOf(ref);
        } catch (RuntimeException e) {
            return false;
        }
        if (scriptId == null || scriptId.isEmpty()) {
            return false;
        }
        try {
            return mManager.run(scriptId, contextFor(localsForRef(ref, cellKey), ref));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * One per-frame tick of a held item unit's script (localscripts.cpp:39-67
     * container-item registration @ f4bec41; engine.cpp:185-186 run @
     * f4bec41). Holder-agnostic: the caller feeds units from any holder
     * (placed container, actor inventory, player inventory); each unit
     * keeps its own locals via {@link #localsForItemUnit}. Fail-open like
     * {@link #runAttachedScript}: null/blank/missing script returns false,
     * as does a tick while {@link #canTickScripts()} is false.
     */
    public boolean runItemScript(Object unit, String scriptId) {
        if (unit == null || scriptId == null || scriptId.isEmpty() || !canTickScripts()) {
            return false;
        }
        try {
            return mManager.run(scriptId, contextFor(localsForItemUnit(unit, scriptId), unit));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * One gated pass of the started global scripts (engine.cpp:253-254
     * {@code getGlobalScripts().run()} @ f4bec41). Returns false without
     * running while {@link #canTickScripts()} is false; fail-open false on
     * a runtime failure (the manager already logs script errors).
     */
    public boolean tickGlobalScripts() {
        if (!canTickScripts()) {
            return false;
        }
        try {
            mManager.runGlobalScripts();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** One takeKey-keyed locals snapshot row (save v10 tail). */
    public record RefLocalsEntry(String key, String scriptId, Locals.SavedLocals locals) {
    }

    /**
     * Snapshot of every takeKey-keyed (cell-ref) locals entry, sorted by
     * key for stable save bytes. Keys are the bare takeKey, or the
     * cell-qualified {@code cellKey#takeKey} for entries cached through
     * {@link #localsForRef(Object, String)}; {@link #restoreRefLocals}
     * stores keys verbatim either way. Identity-keyed entries (item units) are
     * not persistable and are skipped (locals.cpp:130-181 @ f4bec41 shape).
     */
    public java.util.List<RefLocalsEntry> snapshotRefLocals() {
        java.util.List<RefLocalsEntry> out = new java.util.ArrayList<>();
        for (java.util.Map.Entry<Object, Locals> entry : mRefLocals.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                continue;
            }
            String scriptId = mRefScriptIds.get(key);
            if (scriptId == null) {
                continue;
            }
            Locals.SavedLocals saved = new Locals.SavedLocals();
            if (entry.getValue().write(saved, scriptId)) {
                out.add(new RefLocalsEntry(key, scriptId, saved));
            }
        }
        out.sort(java.util.Comparator.comparing(RefLocalsEntry::key));
        return out;
    }

    /**
     * Restores one takeKey-keyed entry: configure (zero/clone-global,
     * locals.cpp:32-60 @ f4bec41) then read saved values by name
     * (locals.cpp:183-251 @ f4bec41). The entry sits in the cache until
     * its ref runs, so restore works before the cell loads.
     */
    public void restoreRefLocals(String key, String scriptId, Locals.SavedLocals saved) {
        Locals locals = new Locals(mLocalsSource);
        locals.configure(scriptId, mManager.getLocals(scriptId));
        locals.read(saved, scriptId);
        mRefLocals.put(key, locals);
        mRefScriptIds.put(key, scriptId);
    }

    /** Drops every cached ref locals (save-load replacement). */
    public void clearRefLocals() {
        mRefLocals.clear();
        mRefScriptIds.clear();
    }

    /** Evicts the cached locals for ref (next {@link #localsForRef} reconfigures fresh). */
    public void forgetRef(Object ref) {
        forgetRef(ref, null);
    }

    /** Cell-qualified form of {@link #forgetRef(Object)}; evicts only that cell's entry. */
    public void forgetRef(Object ref, String cellKey) {
        Object key = refKey(ref, cellKey);
        mRefLocals.remove(key);
        mRefScriptIds.remove(key);
    }

    /** Late-binds targeted-global resolution (globalscripts.cpp:123-126 @ f4bec41). */
    public void setGlobalScriptPtrResolver(GlobalScripts.PtrResolver resolver) {
        mManager.setGlobalScriptPtrResolver(resolver);
    }
}
