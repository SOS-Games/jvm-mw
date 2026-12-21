package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmScript;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.mwscript.InterpreterContextImpl.MissingImplicitRefError;
import io.github.jvmmw.mwscript.Locals.Declarations;

/** ScriptManager segments, GlobalScripts registry, interpreter context, and ref resolution. */
class MwScriptManagerTest {

    // ---- fakes -------------------------------------------------------------

    static final class FakeStore implements MwScriptManager.ScriptStore {
        final Map<String, String> texts = new LinkedHashMap<>();
        List<String> startup = List.of();

        @Override
        public boolean exists(String id) {
            return texts.containsKey(id);
        }

        @Override
        public String textOf(String id) {
            return texts.get(id);
        }

        @Override
        public List<String> scriptIds() {
            return new ArrayList<>(texts.keySet());
        }

        @Override
        public List<String> startupScriptIds() {
            return startup;
        }
    }

    static final class FakeCompiler implements MwScriptManager.Compiler {
        int compileCalls;
        int quickCalls;
        final Map<String, Integer> compileCallsByName = new HashMap<>();

        static Declarations parse(String text) {
            Declarations declarations = new Declarations();
            if (text == null) {
                return declarations;
            }
            for (String rawLine : text.split("\n")) {
                String line = rawLine.trim().toLowerCase();
                if (line.startsWith("short ")) {
                    declarations.declare('s', line.substring(6).trim().split("\\s")[0]);
                } else if (line.startsWith("long ")) {
                    declarations.declare('l', line.substring(5).trim().split("\\s")[0]);
                } else if (line.startsWith("float ")) {
                    declarations.declare('f', line.substring(6).trim().split("\\s")[0]);
                }
            }
            return declarations;
        }

        @Override
        public MwScriptManager.CompiledScript compile(String name, String text) {
            compileCalls++;
            compileCallsByName.merge(name, 1, Integer::sum);
            if (text != null && text.contains("FAILCOMPILE")) {
                return null;
            }
            MwProgram program = new MwProgram();
            // Blank text compiles to an empty program; anything else gets one instruction.
            program.instructions = text == null || text.isBlank() ? new int[0] : new int[] {1};
            program.strings = new String[] {name};
            return new MwScriptManager.CompiledScript(program, parse(text));
        }

        @Override
        public Declarations quickLocals(String name, String text) {
            quickCalls++;
            return parse(text);
        }
    }

    static final class FakeRunner implements MwScriptManager.ProgramRunner {
        int calls;
        RuntimeException failWith;
        boolean setShortFirst;

        @Override
        public void run(MwProgram program, MwContext context) {
            calls++;
            if (setShortFirst) {
                context.setLocalShort(0, 42);
            }
            if (failWith != null) {
                RuntimeException failure = failWith;
                failWith = null;
                throw failure;
            }
        }
    }

    static final class FakeGlobals implements InterpreterContextImpl.Globals {
        final Map<String, Integer> ints = new HashMap<>();
        final Map<String, Float> floats = new HashMap<>();
        final Map<String, Character> types = new HashMap<>();

        @Override
        public int getInt(String name) {
            return ints.getOrDefault(name, 0);
        }

        @Override
        public float getFloat(String name) {
            return floats.getOrDefault(name, 0.0f);
        }

        @Override
        public void setInt(String name, int value) {
            ints.put(name, value);
        }

        @Override
        public void setFloat(String name, float value) {
            floats.put(name, value);
        }

        @Override
        public List<String> getGlobals() {
            return new ArrayList<>(ints.keySet());
        }

        @Override
        public char getGlobalType(String name) {
            return types.getOrDefault(name, ' ');
        }
    }

    static final class FakeMessages implements InterpreterContextImpl.Messages {
        final List<String> boxes = new ArrayList<>();
        final List<List<String>> buttons = new ArrayList<>();
        final List<String> reports = new ArrayList<>();

        @Override
        public void messageBox(String message, List<String> btns) {
            boxes.add(message);
            buttons.add(btns);
        }

        @Override
        public void report(String message) {
            reports.add(message);
        }
    }

    static final class FakeWorld implements InterpreterContextImpl.World {
        final Map<String, Object> byId = new HashMap<>();
        final Map<Object, String> ids = new HashMap<>();
        final Map<Object, String> scripts = new HashMap<>();
        final Map<Object, Locals> memberLocals = new HashMap<>();
        String actionBinding;
        String actorName;
        String npcFaction;
        String pcName;
        String cellName;
        int bounty;

        @Override
        public Object resolveExplicit(String id, boolean activeOnly) {
            return byId.get(id);
        }

        @Override
        public String idOf(Object ptr) {
            return ids.get(ptr);
        }

        @Override
        public String scriptOf(Object ptr) {
            return scripts.get(ptr);
        }

        @Override
        public Locals memberLocals(Object ptr) {
            return memberLocals.get(ptr);
        }

        @Override
        public String getActionBinding(String action) {
            return actionBinding;
        }

        @Override
        public String getActorName(Object ptr) {
            return actorName;
        }

        @Override
        public String getNPCRace(Object ptr) {
            return null;
        }

        @Override
        public String getNPCClass(Object ptr) {
            return null;
        }

        @Override
        public String getNPCFaction(Object ptr) {
            return npcFaction;
        }

        @Override
        public String getNPCRank(Object ptr) {
            return null;
        }

        @Override
        public String getPCName() {
            return pcName;
        }

        @Override
        public String getPCRace() {
            return null;
        }

        @Override
        public String getPCClass() {
            return null;
        }

        @Override
        public String getPCRank(Object ptr) {
            return null;
        }

        @Override
        public String getPCNextRank(Object ptr) {
            return null;
        }

        @Override
        public int getPCBounty() {
            return bounty;
        }

        @Override
        public String getCurrentCellName() {
            return cellName;
        }
    }

    private static Declarations declOf(char type, String name) {
        Declarations declarations = new Declarations();
        declarations.declare(type, name);
        return declarations;
    }

    private static Locals localsOf(Declarations declarations, String scriptId) {
        Locals locals = new Locals(new Locals.Source() {
            @Override
            public Declarations declarationsFor(String id) {
                return declarations;
            }

            @Override
            public Locals globalLocalsFor(String id) {
                return null;
            }
        });
        locals.configure(scriptId, declarations);
        return locals;
    }

    private static InterpreterContextImpl contextOf(Locals locals) {
        return new InterpreterContextImpl(locals, "ptr");
    }

    // ---- MwScriptManager ---------------------------------------------------

    @Test
    void compileAllCountsAndSuccesses() {
        FakeStore store = new FakeStore();
        store.texts.put("good1", "short a\n");
        store.texts.put("bad", "FAILCOMPILE\n");
        store.texts.put("good2", "long b\n");
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), new FakeRunner());

        MwScriptManager.CompileAllResult result = manager.compileAll();
        // 3 scripts iterated, 2 compile (scriptmanagerimp.cpp:141-152): {3, 2}.
        assertEquals(3, result.count());
        assertEquals(2, result.success());
        assertFalse(manager.compile("bad"));
        assertFalse(manager.compile("ghost"));
    }

    @Test
    void runCompilesLazilyAndExecutes() {
        FakeStore store = new FakeStore();
        store.texts.put("s1", "short a\nshort b\n");
        FakeRunner runner = new FakeRunner();
        runner.setShortFirst = true;
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), runner);

        Declarations declarations = declOf('s', "a");
        declarations.declare('s', "b");
        Locals locals = localsOf(declarations, "s1");
        assertTrue(manager.run("s1", contextOf(locals)));
        assertEquals(42, locals.mShorts[0]);
        assertEquals(1, runner.calls);
        // Compiled segment now serves getLocals (scriptmanagerimp.cpp:158-162).
        assertTrue(manager.getLocals("s1").search('s', "b"));
    }

    @Test
    void failedCompileIsCachedAndNeverRuns() {
        FakeStore store = new FakeStore();
        store.texts.put("bad", "FAILCOMPILE\n");
        FakeCompiler compiler = new FakeCompiler();
        FakeRunner runner = new FakeRunner();
        List<String> errors = new ArrayList<>();
        MwScriptManager manager = new MwScriptManager(store, compiler, runner, errors::add, null);

        Locals locals = localsOf(declOf('s', "a"), "bad");
        assertFalse(manager.run("bad", contextOf(locals)));
        assertFalse(manager.run("bad", contextOf(locals)));
        // Second run hits the cached empty program: compiler ran once (scriptmanagerimp.cpp:96-99).
        assertEquals(1, compiler.compileCallsByName.getOrDefault("bad", 0));
        assertEquals(0, runner.calls);
        assertTrue(errors.contains("Error: script compiling failed: bad"));
    }

    @Test
    void emptyProgramCompilesButDoesNotRun() {
        FakeStore store = new FakeStore();
        store.texts.put("empty", "");
        FakeRunner runner = new FakeRunner();
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), runner);

        assertTrue(manager.compile("empty"));
        Locals locals = localsOf(new Declarations(), "empty");
        assertFalse(manager.run("empty", contextOf(locals)));
        assertEquals(0, runner.calls);
    }

    @Test
    void exceptionMakesTargetInactiveUntilClear() {
        FakeStore store = new FakeStore();
        store.texts.put("s1", "short a\n");
        FakeRunner runner = new FakeRunner();
        List<String> errors = new ArrayList<>();
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), runner, errors::add, null);
        Locals locals = localsOf(declOf('s', "a"), "s1");

        runner.failWith = new RuntimeException("boom");
        assertFalse(manager.run("s1", contextOf(locals)));
        assertEquals(1, runner.calls);
        assertTrue(errors.contains("Execution of script s1 failed: boom"));

        // Inactive for this target ("ptr" is null-id here -> ""): no re-execution.
        assertFalse(manager.run("s1", contextOf(locals)));
        assertEquals(1, runner.calls);

        manager.clear();
        assertTrue(manager.run("s1", contextOf(locals)));
        assertEquals(2, runner.calls);
    }

    @Test
    void missingImplicitRefDoesNotDeactivate() {
        FakeStore store = new FakeStore();
        store.texts.put("s1", "short a\n");
        FakeRunner runner = new FakeRunner();
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), runner);
        Locals locals = localsOf(declOf('s', "a"), "s1");

        runner.failWith = new MissingImplicitRefError();
        assertFalse(manager.run("s1", contextOf(locals)));
        runner.failWith = new MissingImplicitRefError();
        assertFalse(manager.run("s1", contextOf(locals)));
        // Both attempts reached the runner: MissingImplicitRefError is not added to mInactive.
        assertEquals(2, runner.calls);
    }

    @Test
    void getLocalsQuickParsesThenCachesThenMissingThrows() {
        FakeStore store = new FakeStore();
        store.texts.put("lazy", "long counter\nfloat rate\n");
        FakeCompiler compiler = new FakeCompiler();
        MwScriptManager manager = new MwScriptManager(store, compiler, new FakeRunner());

        Declarations first = manager.getLocals("lazy");
        assertTrue(first.search('l', "counter"));
        assertTrue(first.search('f', "rate"));
        Declarations second = manager.getLocals("lazy");
        assertSame(first, second);
        assertEquals(1, compiler.quickCalls);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
            () -> manager.getLocals("nope"));
        assertEquals("script nope does not exist", thrown.getMessage());
    }

    @Test
    void clearAlsoClearsGlobalScripts() {
        FakeStore store = new FakeStore();
        store.texts.put("main", "short a\n");
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), new FakeRunner());
        manager.getGlobalScripts().addScript("main");
        assertTrue(manager.getGlobalScripts().isRunning("main"));

        manager.clear();
        assertEquals(0, manager.getGlobalScripts().countSavedGameRecords());
        assertFalse(manager.getGlobalScripts().isRunning("main"));
    }

    // ---- GlobalScripts -----------------------------------------------------

    private static FakeStore globalStore() {
        FakeStore store = new FakeStore();
        store.texts.put("main", "short a\n");
        store.texts.put("g1", "long counter\n");
        store.texts.put("boot1", "short x\n");
        store.startup = List.of("boot1", "missing_boot");
        return store;
    }

    private static GlobalScripts.ScriptSource sourceOf(FakeStore store) {
        return new GlobalScripts.ScriptSource() {
            @Override
            public boolean scriptExists(String id) {
                return store.exists(id);
            }

            @Override
            public Locals.Declarations declarationsFor(String id) {
                return FakeCompiler.parse(store.textOf(id));
            }

            @Override
            public List<String> startupScriptIds() {
                return store.startup;
            }
        };
    }

    @Test
    void globalAddRemoveAndRun() {
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()));
        globals.addScript("g1");
        assertTrue(globals.isRunning("g1"));
        globals.addScript("ghost");
        assertFalse(globals.isRunning("ghost"));
        assertEquals(1, globals.countSavedGameRecords());

        List<String> ran = new ArrayList<>();
        globals.run((name, desc) -> {
            ran.add(name);
            return !name.equals("g1");
        });
        // Runner returned false for g1: OpenMW clears mRunning (globalscripts.cpp:181-182).
        assertEquals(List.of("g1"), ran);
        assertFalse(globals.isRunning("g1"));

        globals.removeScript("g1");
        assertFalse(globals.isRunning("g1"));
        globals.addScript("g1");
        assertTrue(globals.isRunning("g1"));

        globals.clear();
        assertEquals(0, globals.countSavedGameRecords());
    }

    @Test
    void globalGetLocalsAutoAddsNotRunning() {
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()));
        Locals locals = globals.getLocals("g1");
        // Auto-added but not set running (globalscripts.cpp:288-303).
        assertFalse(globals.isRunning("g1"));
        assertEquals(1, locals.mLongs.length);
        locals.mLongs[0] = 55;
        assertEquals(55, globals.getLocals("g1").mLongs[0]);
    }

    @Test
    void globalStartupAddsMainAndStartScripts() {
        List<String> errors = new ArrayList<>();
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()), null, errors::add);
        globals.addStartup();
        // "main" + boot1 added running; missing_boot logged and skipped (globalscripts.cpp:192-218).
        assertTrue(globals.isRunning("main"));
        assertTrue(globals.isRunning("boot1"));
        assertFalse(globals.isRunning("missing_boot"));
        assertEquals(2, globals.countSavedGameRecords());
        assertTrue(errors.stream().anyMatch(e -> e.contains("missing_boot")));
    }

    /**
     * addStartup order over the real SSCR-fed store
     * (globalscripts.cpp:192-218 @ f4bec41): 'main' first, then SSCR ids in
     * store order; a missing 'main' logs and skips without throwing
     * (addScript record search, globalscripts.cpp:134-146 @ f4bec41).
     */
    @Test
    void startupIdsAreMainThenSscrInStoreOrder() {
        EsmFile esm = new EsmFile();
        addEsmScript(esm, "main");
        addEsmScript(esm, "boot1");
        addEsmScript(esm, "boot2");
        esm.startupScripts.addAll(List.of("boot1", "boot2"));
        List<String> errors = new ArrayList<>();
        MwScriptManager manager = new MwScriptManager(new EsmScriptStore(esm),
            new FakeCompiler(), new FakeRunner(), errors::add, null);
        manager.getGlobalScripts().addStartup();
        assertEquals(List.of("main", "boot1", "boot2"),
            new ArrayList<>(manager.getGlobalScripts().getScripts().keySet()));
        assertTrue(manager.getGlobalScripts().isRunning("main"));
        assertTrue(manager.getGlobalScripts().isRunning("boot1"));
        assertTrue(manager.getGlobalScripts().isRunning("boot2"));

        EsmFile noMain = new EsmFile();
        addEsmScript(noMain, "boot1");
        noMain.startupScripts.add("boot1");
        List<String> errors2 = new ArrayList<>();
        MwScriptManager manager2 = new MwScriptManager(new EsmScriptStore(noMain),
            new FakeCompiler(), new FakeRunner(), errors2::add, null);
        manager2.getGlobalScripts().addStartup();
        assertEquals(List.of("boot1"),
            new ArrayList<>(manager2.getGlobalScripts().getScripts().keySet()));
        assertTrue(manager2.getGlobalScripts().isRunning("boot1"));
        assertTrue(errors2.stream().anyMatch(e -> e.contains("main")));
    }

    private static void addEsmScript(EsmFile esm, String id) {
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = "short a\n";
        esm.scripts.put(script.lowerId(), script);
    }

    @Test
    void globalReadRecordPendingTargetAndWriteRoundTrip() {
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()));
        GlobalScripts.SavedGlobalScript saved = new GlobalScripts.SavedGlobalScript();
        saved.mId = "g1";
        saved.mRunning = true;
        saved.mTargetId = "target_obj";
        saved.mLocals.mVariables.add(Locals.SavedVariable.ofInt("counter", 1234));

        assertTrue(globals.readRecord("GSCR", saved));
        assertFalse(globals.readRecord("XXXX", saved));
        GlobalScripts.GlobalScriptDesc desc = globals.getScriptIfPresent("g1");
        assertTrue(desc.mRunning);
        // Pending (RefNum, RefId) target: unresolved, id comes from the pair.
        assertFalse(desc.hasResolvedPtr());
        assertNull(desc.getPtrIfPresent());
        assertEquals("target_obj", desc.getId());
        assertEquals(1234, desc.mLocals.mLongs[0]);

        List<GlobalScripts.SavedGlobalScript> written = globals.write();
        assertEquals(1, written.size());
        assertTrue(written.get(0).mRunning);
        assertEquals("target_obj", written.get(0).mTargetId);
        assertEquals(1234, written.get(0).mLocals.mVariables.get(0).getInteger());
    }

    /**
     * 3b: targeted-global save/restore with a wired PtrResolver
     * (globalscripts.cpp:225-286 @ f4bec41). The resolved-ptr branch of
     * write() drops the target when no resolver is bound (D7); with one,
     * id+refnum round-trip and getPtr() re-resolves. A stopped desc keeps
     * its locals; a desc whose declarations fail to configure on restore
     * stays unregistered (readRecord catch, globalscripts.cpp:243-286).
     */
    @Test
    void globalScriptRegistrySurvivesRoundTripWithResolver() {
        Object targetObj = new Object();
        ItemRefNum targetRef = new ItemRefNum(42, 0);
        GlobalScripts.PtrResolver resolver = new GlobalScripts.PtrResolver() {
            @Override public Object getPtrByRefNum(ItemRefNum refNum) {
                return targetRef.equals(refNum) ? targetObj : null;
            }
            @Override public Object searchPtr(String id, boolean activeOnly) {
                return "target_obj".equals(id) ? targetObj : null;
            }
            @Override public boolean isPlayerPtr(Object ptr) {
                return false;
            }
            @Override public String refIdOf(Object ptr) {
                return ptr == targetObj ? "target_obj" : "";
            }
            @Override public ItemRefNum refNumOf(Object ptr) {
                return ptr == targetObj ? targetRef : ItemRefNum.UNSET;
            }
        };

        GlobalScripts source = new GlobalScripts(sourceOf(globalStore()), resolver, null);
        source.addScript("g1", targetObj);
        source.getLocals("g1").mLongs[0] = 777;
        List<GlobalScripts.SavedGlobalScript> written = source.write();
        assertEquals(1, written.size());
        assertTrue(written.get(0).mRunning);
        assertEquals("target_obj", written.get(0).mTargetId);
        assertEquals(targetRef, written.get(0).mTargetRef);

        GlobalScripts restored = new GlobalScripts(sourceOf(globalStore()), resolver, null);
        for (GlobalScripts.SavedGlobalScript saved : written) {
            assertTrue(restored.readRecord("GSCR", saved));
        }
        GlobalScripts.GlobalScriptDesc desc = restored.getScriptIfPresent("g1");
        assertTrue(desc.mRunning);
        assertSame(targetObj, desc.getPtr());
        assertEquals(777, desc.mLocals.mLongs[0]);

        // Stopped descriptors retain locals across the round trip
        // (globalscripts.cpp:156-162 @ f4bec41).
        source.removeScript("g1");
        GlobalScripts restoredStopped = new GlobalScripts(sourceOf(globalStore()), resolver, null);
        for (GlobalScripts.SavedGlobalScript saved : source.write()) {
            assertTrue(restoredStopped.readRecord("GSCR", saved));
        }
        assertFalse(restoredStopped.isRunning("g1"));
        assertEquals(777, restoredStopped.getLocals("g1").mLongs[0]);

        // Configure failure on restore: logged, nothing registered.
        List<String> errors = new ArrayList<>();
        GlobalScripts.ScriptSource badSource = new GlobalScripts.ScriptSource() {
            @Override public boolean scriptExists(String id) {
                return true;
            }
            @Override public Locals.Declarations declarationsFor(String id) {
                throw new IllegalStateException("boom");
            }
            @Override public List<String> startupScriptIds() {
                return List.of();
            }
        };
        GlobalScripts badRegistry = new GlobalScripts(badSource, resolver, errors::add);
        GlobalScripts.SavedGlobalScript badSaved = new GlobalScripts.SavedGlobalScript();
        badSaved.mId = "bad";
        badSaved.mRunning = true;
        assertTrue(badRegistry.readRecord("GSCR", badSaved));
        assertFalse(badRegistry.isRunning("bad"));
        assertNull(badRegistry.getScriptIfPresent("bad"));
        assertTrue(errors.stream().anyMatch(e -> e.contains("bad")));
    }

    @Test
    void globalPtrResolutionCachesAndUpdatePtrsSwaps() {
        Object handle = new Object();
        GlobalScripts.PtrResolver resolver = new GlobalScripts.PtrResolver() {
            @Override
            public Object getPtrByRefNum(ItemRefNum refNum) {
                return null;
            }

            @Override
            public Object searchPtr(String id, boolean activeOnly) {
                return "target_obj".equals(id) ? handle : null;
            }

            @Override
            public boolean isPlayerPtr(Object ptr) {
                return false;
            }

            @Override
            public String refIdOf(Object ptr) {
                return ptr == handle ? "fresh_id" : "";
            }

            @Override
            public ItemRefNum refNumOf(Object ptr) {
                return ItemRefNum.UNSET;
            }
        };
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()), resolver, null);
        GlobalScripts.SavedGlobalScript saved = new GlobalScripts.SavedGlobalScript();
        saved.mId = "g1";
        saved.mRunning = false;
        saved.mTargetId = "target_obj";
        assertTrue(globals.readRecord("GSCR", saved));

        GlobalScripts.GlobalScriptDesc desc = globals.getScriptIfPresent("g1");
        assertSame(handle, desc.getPtr());
        assertTrue(desc.hasResolvedPtr());
        assertEquals("fresh_id", desc.getId());

        Object moved = new Object();
        globals.updatePtrs(handle, moved);
        assertSame(moved, desc.getPtrIfPresent());
    }

    @Test
    void managerRunsGlobalScriptsAndStopsFailingOne() {
        FakeStore store = new FakeStore();
        store.texts.put("g1", "long counter\n");
        store.texts.put("g2", "long counter\n");
        List<String> attempted = new ArrayList<>();
        MwScriptManager.ProgramRunner runner = (program, context) -> {
            attempted.add(program.strings[0]);
            if (program.strings[0].equals("g2")) {
                throw new RuntimeException("g2 boom");
            }
            context.setLocalLong(0, 7);
        };
        MwScriptManager manager = new MwScriptManager(store, new FakeCompiler(), runner, null,
            desc -> new InterpreterContextImpl(desc));
        manager.getGlobalScripts().addScript("g1");
        manager.getGlobalScripts().addScript("g2");

        manager.runGlobalScripts();
        assertEquals(List.of("g1", "g2"), attempted);
        assertTrue(manager.getGlobalScripts().isRunning("g1"));
        assertFalse(manager.getGlobalScripts().isRunning("g2"));
        // g1's desc locals received the runner's write: setLocalLong(0, 7).
        assertEquals(7, manager.getGlobalScripts().getLocals("g1").mLongs[0]);
    }

    // ---- InterpreterContextImpl ---------------------------------------------

    @Test
    void contextLocalsByIndexWithShortCast() {
        Declarations declarations = new Declarations();
        declarations.declare('s', "a");
        declarations.declare('l', "counter");
        declarations.declare('f', "rate");
        Locals locals = localsOf(declarations, "s1");
        InterpreterContextImpl context = contextOf(locals);

        // (short)70000 = 70000 - 65536 = 4464 (int16 wrap, interpretercontext.cpp:174).
        context.setLocalShort(0, 70000);
        assertEquals(4464, context.getLocalShort(0));
        context.setLocalLong(0, -1234567);
        assertEquals(-1234567, context.getLocalLong(0));
        context.setLocalFloat(0, 0.5f);
        assertEquals(0.5f, context.getLocalFloat(0));
    }

    @Test
    void contextLocalsUnavailableThrows() {
        InterpreterContextImpl context = new InterpreterContextImpl(null, "ptr");
        RuntimeException thrown = assertThrows(RuntimeException.class,
            () -> context.getLocalShort(0));
        assertEquals("local variables not available in this context", thrown.getMessage());
    }

    @Test
    void contextGlobalsShareIntStore() {
        FakeGlobals globals = new FakeGlobals();
        InterpreterContextImpl context = new InterpreterContextImpl(
            localsOf(declOf('s', "a"), "s1"), "ptr", globals, null, null, null, null);

        context.setGlobalLong("score", 5);
        // Longs and shorts share the int store (interpretercontext.cpp:208-227).
        assertEquals(5, context.getGlobalShort("score"));
        context.setGlobalFloat("ratio", 1.25f);
        assertEquals(1.25f, context.getGlobalFloat("ratio"));
        globals.types.put("score", 'l');
        assertEquals('l', context.getGlobalType("score"));
        assertTrue(context.getGlobals().contains("score"));
    }

    @Test
    void contextMemberGlobalViaOwnerRegistry() {
        GlobalScripts globals = new GlobalScripts(sourceOf(globalStore()));
        globals.addScript("g1");
        GlobalScripts.GlobalScriptDesc desc = globals.getScriptIfPresent("g1");
        InterpreterContextImpl context = new InterpreterContextImpl(desc, new FakeGlobals(),
            null, null, null, id -> FakeCompiler.parse("long counter\n"));

        context.setMemberLong("g1", "counter", 99, true);
        assertEquals(99, globals.getLocals("g1").mLongs[0]);
        assertEquals(99, context.getMemberLong("g1", "counter", true));

        RuntimeException thrown = assertThrows(RuntimeException.class,
            () -> context.getMemberLong("g1", "nope", true));
        assertEquals("Failed to access long member variable nope in script g1", thrown.getMessage());
    }

    @Test
    void contextMemberAttachedViaWorld() {
        Declarations declarations = declOf('f', "rate");
        Locals attached = localsOf(declarations, "attached");
        Object ptr = new Object();
        FakeWorld world = new FakeWorld();
        world.byId.put("someobj", ptr);
        world.scripts.put(ptr, "attached");
        world.memberLocals.put(ptr, attached);
        InterpreterContextImpl context = new InterpreterContextImpl(attached, ptr,
            null, null, world, null, id -> declarations);

        // Implicit ref (empty id): script resolved from the ptr, floats[0] written.
        context.setMemberFloat("", "rate", 3.5f, false);
        assertEquals(3.5f, attached.mFloats[0]);
        // Explicit id resolves through the world to the same ptr/script.
        context.setMemberFloat("someobj", "rate", 1.25f, false);
        assertEquals(1.25f, context.getMemberFloat("someobj", "rate", false));
    }

    @Test
    void contextMissingImplicitRefThrows() {
        Locals locals = localsOf(declOf('s', "a"), "s1");
        InterpreterContextImpl context = new InterpreterContextImpl(locals, null);
        assertNull(context.getReference(false));
        MissingImplicitRefError thrown = assertThrows(MissingImplicitRefError.class,
            () -> context.getReference(true));
        assertEquals("no implicit reference", thrown.getMessage());
        assertThrows(MissingImplicitRefError.class,
            () -> context.getMemberShort("", "a", false));
    }

    @Test
    void contextGameStateDefaultsWithoutWorld() {
        Locals locals = localsOf(declOf('s', "a"), "s1");
        InterpreterContextImpl context = new InterpreterContextImpl(locals, new Object());
        // OpenMW fallbacks: "%" faction/rank cells, "None" binding, "" names, 0 bounty.
        assertEquals("%", context.getNPCFaction());
        assertEquals("%", context.getNPCRank());
        assertEquals("%", context.getPCRank());
        assertEquals("None", context.getActionBinding("Jump"));
        assertEquals("", context.getPCName());
        assertEquals("", context.getCurrentCellName());
        assertEquals(0, context.getPCBounty());
    }

    @Test
    void contextMessagesDelegate() {
        FakeMessages messages = new FakeMessages();
        Locals locals = localsOf(declOf('s', "a"), "s1");
        InterpreterContextImpl context = new InterpreterContextImpl(
            locals, "ptr", null, messages, null, null, null);
        context.messageBox("Hello", List.of("Ok", "Cancel"));
        context.messageBox("Plain");
        context.report("note");
        assertEquals(List.of("Hello", "Plain"), messages.boxes);
        assertEquals(List.of("Ok", "Cancel"), messages.buttons.get(0));
        assertEquals(List.of(), messages.buttons.get(1));
        assertEquals(List.of("note"), messages.reports);
    }

    @Test
    void contextActivationUpdatesReferenceAndLocals() {
        Declarations declarations = declOf('s', "a");
        Locals localsA = localsOf(declarations, "attached");
        Locals localsB = localsOf(declarations, "attached");
        Object ptrA = new Object();
        Object ptrB = new Object();
        FakeWorld world = new FakeWorld();
        world.memberLocals.put(ptrA, localsA);
        world.memberLocals.put(ptrB, localsB);
        InterpreterContextImpl context = new InterpreterContextImpl(localsA, ptrA,
            null, null, world, (ptr, actor) -> ptrB, null);

        context.executeActivation(ptrA, ptrB);
        assertSame(ptrB, context.getReference(true));
        // Locals followed the moved reference (interpretercontext.cpp:513-514).
        context.setLocalShort(0, 11);
        assertEquals(11, localsB.mShorts[0]);
        assertEquals(0, localsA.mShorts[0]);
    }

    // ---- MwRef ---------------------------------------------------------------

    @Test
    void explicitRefPopsLiteralAndResolves() {
        MwProgram program = new MwProgram();
        program.strings = new String[] {"iron_sword"};
        MwRuntime runtime = new MwRuntime();
        Locals locals = localsOf(declOf('s', "a"), "s1");
        runtime.configure(program, contextOf(locals));
        runtime.push(0);

        List<String> requiredLookups = new ArrayList<>();
        Object handle = MwRef.ExplicitRef.resolve(runtime, new MwRef.ReferenceSource() {
            @Override
            public Object getPtr(String id, boolean activeOnly) {
                requiredLookups.add("getPtr:" + id);
                return "handle:" + id;
            }

            @Override
            public Object searchPtr(String id, boolean activeOnly) {
                requiredLookups.add("searchPtr:" + id);
                return null;
            }
        }, true, false);
        assertEquals("handle:iron_sword", handle);
        assertEquals(List.of("getPtr:iron_sword"), requiredLookups);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void implicitRefUsesContextReference() {
        Object ptr = new Object();
        Locals locals = localsOf(declOf('s', "a"), "s1");
        InterpreterContextImpl context = new InterpreterContextImpl(locals, ptr);
        MwRuntime runtime = new MwRuntime();
        runtime.configure(new MwProgram(), context);
        assertSame(ptr, MwRef.ImplicitRef.resolve(runtime, true, false));
        assertTrue(MwRef.ImplicitRef.implicit);
        assertFalse(MwRef.ExplicitRef.implicit);
    }
}
