package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmScript;

/** MwScriptHost wiring: compile/run through the real compiler+interpreter (scriptmanagerimp.cpp @ f4bec41). */
class MwScriptHostTest {

    static final class FakeWorld implements InterpreterContextImpl.World {
        final Map<String, Object> byId = new HashMap<>();
        final Map<Object, String> ids = new IdentityHashMap<>();
        final Map<Object, String> scripts = new IdentityHashMap<>();
        final Map<Object, Locals> memberLocals = new IdentityHashMap<>();

        void register(Object ref, String id, String scriptId) {
            byId.put(id, ref);
            ids.put(ref, id);
            scripts.put(ref, scriptId);
        }

        @Override public Object resolveExplicit(String id, boolean activeOnly) { return byId.get(id); }
        @Override public String idOf(Object ptr) { return ids.get(ptr); }
        @Override public String scriptOf(Object ptr) { return scripts.get(ptr); }
        @Override public Locals memberLocals(Object ptr) { return memberLocals.get(ptr); }
        @Override public String getActionBinding(String action) { return null; }
        @Override public String getActorName(Object ptr) { return null; }
        @Override public String getNPCRace(Object ptr) { return null; }
        @Override public String getNPCClass(Object ptr) { return null; }
        @Override public String getNPCFaction(Object ptr) { return null; }
        @Override public String getNPCRank(Object ptr) { return null; }
        @Override public String getPCName() { return null; }
        @Override public String getPCRace() { return null; }
        @Override public String getPCClass() { return null; }
        @Override public String getPCRank(Object ptr) { return null; }
        @Override public String getPCNextRank(Object ptr) { return null; }
        @Override public int getPCBounty() { return 0; }
        @Override public String getCurrentCellName() { return null; }
    }

    static final class FakeMessages implements InterpreterContextImpl.Messages {
        final List<String> boxes = new ArrayList<>();
        final List<String> reports = new ArrayList<>();

        @Override public void messageBox(String message, List<String> buttons) { boxes.add(message); }
        @Override public void report(String message) { reports.add(message); }
    }

    static final class CapturingChoice implements DialogueExtensions.Callbacks {
        final List<String> choices = new ArrayList<>();

        @Override public void addChoice(String question, int choice) {
            choices.add(question + "=" + choice);
        }
    }

    private static void addScript(EsmFile esm, String id, String text) {
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = text;
        esm.scripts.put(script.lowerId(), script);
    }

    private static MwScriptHost host(EsmFile esm, MwGlobalsStore globals,
                                     InterpreterContextImpl.World world,
                                     Extensions.Callbacks callbacks) {
        return MwScriptHost.create(esm, globals, callbacks, world,
            (ptr, actor) -> null, new FakeMessages(), null);
    }

    @Test
    void framedAndBodyOnlyScriptsCompileAndRun() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nset x to 5\nEnd\n");
        addScript(esm, "bodyonly", "short x\nset x to 6\n");
        FakeWorld world = new FakeWorld();
        Object framedRef = new Object();
        Object bodyRef = new Object();
        world.register(framedRef, "framedref", "framed");
        world.register(bodyRef, "bodyref", "bodyonly");
        MwGlobalsStore globals = new MwGlobalsStore(Map.of(), Map.of());
        MwScriptHost host = host(esm, globals, world, null);

        assertSame(globals, host.globals());
        assertTrue(host.manager() != null && host.interpreter() != null);
        assertTrue(host.scriptStore().exists("framed"));
        assertTrue(host.manager().compile("framed"));
        assertTrue(host.manager().compile("bodyonly"));

        Locals framedLocals = host.localsForRef(framedRef);
        assertTrue(host.manager().run("framed", host.contextFor(framedLocals, framedRef)));
        assertEquals(5, framedLocals.mShorts[0]);

        Locals bodyLocals = host.localsForRef(bodyRef);
        assertTrue(host.manager().run("bodyonly", host.contextFor(bodyLocals, bodyRef)));
        assertEquals(6, bodyLocals.mShorts[0]);
    }

    @Test
    void globalScriptIncrementsGlobal() {
        // Seed counter = 41 ('l'); main runs set counter to counter + 1 -> 42.
        EsmFile esm = new EsmFile();
        addScript(esm, "main", "Begin main\nset counter to counter + 1\nEnd\n");
        MwGlobalsStore globals = new MwGlobalsStore(Map.of("counter", 41.0f), Map.of("counter", 'l'));
        MwScriptHost host = host(esm, globals, null, null);

        host.manager().getGlobalScripts().addStartup();
        host.manager().runGlobalScripts();
        assertEquals(42, globals.getInt("counter"));
        assertEquals(42.0f, globals.getFloat("counter"), 0.0f);
        assertEquals('l', globals.getGlobalType("counter"));
    }

    @Test
    void memberVariableWriteAndReadThroughWorld() {
        EsmFile esm = new EsmFile();
        addScript(esm, "ownerscript", "Begin ownerscript\nlong score\nEnd\n");
        addScript(esm, "writer", "Begin writer\nset someone.score to 7\nEnd\n");
        addScript(esm, "reader", "Begin reader\nlong seen\nset seen to someone.score\nEnd\n");
        // The explicit id must be an ESM record id for the compiler's isId
        // check (compilercontext.cpp:79-94); FakeWorld resolves it at run time.
        EsmNpc someone = new EsmNpc();
        someone.id = "someone";
        esm.npcs.put("someone", someone);
        FakeWorld world = new FakeWorld();
        Object ownerRef = new Object();
        Object writerRef = new Object();
        Object readerRef = new Object();
        world.register(ownerRef, "someone", "ownerscript");
        world.register(writerRef, "writerref", "writer");
        world.register(readerRef, "readerref", "reader");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        world.memberLocals.put(ownerRef, host.localsForRef(ownerRef));

        // Compile resolves someone.score via resolveExplicit+scriptOf (compilercontext.cpp:53-77);
        // member syntax is the dot (S_member), not the arrow (S_ref, explicit instructions).
        // the member stores land in the owner's cached locals (interpretercontext.cpp:47-63).
        assertTrue(host.manager().run("writer",
            host.contextFor(host.localsForRef(writerRef), writerRef)));
        assertEquals(7, world.memberLocals.get(ownerRef).mLongs[0]);

        Locals readerLocals = host.localsForRef(readerRef);
        assertTrue(host.manager().run("reader", host.contextFor(readerLocals, readerRef)));
        assertEquals(7, readerLocals.mLongs[0]);
    }

    @Test
    void choiceReachesDialogueCallback() {
        // choice "hello" 3: junk arg put back, then S/l optional pair -> OpChoice pops ("hello", 3).
        EsmFile esm = new EsmFile();
        addScript(esm, "choicetest", "Begin choicetest\nchoice \"hello\" 3\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object ref = new Object();
        world.register(ref, "choiceref", "choicetest");
        CapturingChoice capture = new CapturingChoice();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.dialogue = capture;
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, callbacks);

        assertTrue(host.manager().run("choicetest",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(List.of("hello=3"), capture.choices);
    }

    @Test
    void localsForRefCachesByIdentityUntilForgotten() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object ref = new Object();
        world.register(ref, "framedref", "framed");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        Locals first = host.localsForRef(ref);
        assertSame(first, host.localsForRef(ref));
        host.forgetRef(ref);
        Locals second = host.localsForRef(ref);
        assertNotSame(first, second);
        assertEquals(1, second.mShorts.length);
    }

    @Test
    void localsForRefFailsLoudlyWithoutWorldOrScript() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        MwScriptHost noWorld = host(esm, new MwGlobalsStore(Map.of(), Map.of()), null, null);
        assertThrows(IllegalStateException.class, () -> noWorld.localsForRef(new Object()));

        FakeWorld world = new FakeWorld();
        Object scriptless = new Object();
        world.register(scriptless, "bare", null);
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        assertThrows(IllegalStateException.class, () -> host.localsForRef(scriptless));
        assertThrows(IllegalArgumentException.class, () -> host.localsForRef(null));
    }

    /**
     * StartScript/StopScript/ScriptRunning through the real opcodes
     * (miscextensions.cpp:180-229 @ f4bec41), with the app-pattern misc
     * callbacks (record-exists gate + string target resolved to a handle,
     * as JvmMwApp wires them). Stop flips mRunning only; restart keeps
     * locals (globalscripts.cpp:156-162,217-220 @ f4bec41).
     */
    @Test
    void startScriptStartsStopsAndRetainsGlobalLocals() {
        EsmFile esm = new EsmFile();
        addScript(esm, "tickerglobal",
            "Begin tickerglobal\nlong ticks\nset ticks to ticks + 1\nEnd\n");
        addScript(esm, "starter", "Begin starter\nStartScript \"tickerglobal\"\nEnd\n");
        addScript(esm, "exstarter",
            "Begin exstarter\ntargetref->StartScript \"tickerglobal\"\nEnd\n");
        addScript(esm, "stopper", "Begin stopper\nStopScript \"tickerglobal\"\nEnd\n");
        addScript(esm, "checker",
            "Begin checker\nlong running\nset running to ScriptRunning \"tickerglobal\"\nEnd\n");
        addScript(esm, "ghoststart",
            "Begin ghoststart\nStartScript \"ghostscript\"\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object runnerRef = new Object();
        world.register(runnerRef, "runnerref", "starter");
        Object exRef = new Object();
        world.register(exRef, "exref", "exstarter");
        Object stopRef = new Object();
        world.register(stopRef, "stopref", "stopper");
        Object checkRef = new Object();
        world.register(checkRef, "checkref", "checker");
        Object ghostRef = new Object();
        world.register(ghostRef, "ghostref", "ghoststart");
        Object targetRef = new Object();
        world.register(targetRef, "targetref", "starter");
        // Bare explicit refs compile only for ids the compiler knows.
        io.github.jvmmw.esm.EsmObject targetObj = new io.github.jvmmw.esm.EsmObject();
        targetObj.id = "targetref";
        esm.objects.put("targetref", targetObj);
        FakeMessages messages = new FakeMessages();
        AtomicReference<MwScriptHost> hostRef = new AtomicReference<>();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.misc = new MiscExtensions.Callbacks() {
            @Override public boolean scriptRecordExists(String name) {
                return hostRef.get().scriptStore().exists(name);
            }
            @Override public void startGlobalScript(String name, String targetId) {
                Object target = targetId == null || targetId.isEmpty() ? null
                    : world.resolveExplicit(targetId, false);
                hostRef.get().manager().getGlobalScripts().addScript(name, target);
            }
            @Override public boolean scriptRunning(String name) {
                return hostRef.get().manager().getGlobalScripts().isRunning(name);
            }
            @Override public void stopGlobalScript(String name) {
                hostRef.get().manager().getGlobalScripts().removeScript(name);
            }
            @Override public String searchPtr(String id) {
                return world.resolveExplicit(id, false) != null ? id : "";
            }
        };
        MwScriptHost host = MwScriptHost.create(esm, new MwGlobalsStore(Map.of(), Map.of()),
            callbacks, world, (ptr, actor) -> null, messages, null);
        hostRef.set(host);
        GlobalScripts globals = host.manager().getGlobalScripts();

        // Implicit start: target is the running script's ref (miscextensions.cpp:186).
        assertTrue(host.manager().run("starter", host.contextFor(host.localsForRef(runnerRef), runnerRef)));
        assertTrue(globals.isRunning("tickerglobal"));
        assertSame(runnerRef, globals.getScriptIfPresent("tickerglobal").getPtrIfPresent());
        host.manager().runGlobalScripts();
        host.manager().runGlobalScripts();
        assertEquals(2, globals.getLocals("tickerglobal").mLongs[0]);

        // ScriptRunning reads 1, StopScript halts without clearing locals.
        assertTrue(host.manager().run("checker", host.contextFor(host.localsForRef(checkRef), checkRef)));
        assertEquals(1, host.localsForRef(checkRef).mLongs[0]);
        assertTrue(host.manager().run("stopper", host.contextFor(host.localsForRef(stopRef), stopRef)));
        assertFalse(globals.isRunning("tickerglobal"));
        host.manager().runGlobalScripts();
        assertEquals(2, globals.getLocals("tickerglobal").mLongs[0]);
        assertTrue(host.manager().run("checker", host.contextFor(host.localsForRef(checkRef), checkRef)));
        assertEquals(0, host.localsForRef(checkRef).mLongs[0]);

        // Explicit start retargets; locals continue (ticks 2 -> 3).
        assertTrue(host.manager().run("exstarter", host.contextFor(host.localsForRef(exRef), exRef)));
        assertTrue(globals.isRunning("tickerglobal"));
        assertSame(targetRef, globals.getScriptIfPresent("tickerglobal").getPtrIfPresent());
        host.manager().runGlobalScripts();
        assertEquals(3, globals.getLocals("tickerglobal").mLongs[0]);

        // Missing record: gate reports and registers nothing (miscextensions.cpp:190-195).
        assertTrue(host.manager().run("ghoststart", host.contextFor(host.localsForRef(ghostRef), ghostRef)));
        assertTrue(messages.reports.stream().anyMatch(m -> m.contains(
            "Failed to start global script 'ghostscript': script record not found")));
        assertFalse(globals.isRunning("ghostscript"));
        assertEquals(1, globals.countSavedGameRecords());
    }

    /**
     * CellChanged is a level read, not a poll-consume
     * (cellextensions.cpp:30-36 @ f4bec41 pushes hasCellChanged(); the flag
     * clears after both script passes, engine.cpp:257 @ f4bec41 — app-side,
     * GL-manual). Hand arithmetic: polls see [1,1,0,1], so hit increments
     * on polls 1, 2 and 4: 1 -> 2 -> 2 -> 3.
     */
    @Test
    void cellChangedReadsLevelFlagUntilCleared() {
        EsmFile esm = new EsmFile();
        addScript(esm, "cellprobe",
            "Begin cellprobe\nshort hit\nif ( CellChanged )\nset hit to hit + 1\nendif\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object ref = new Object();
        world.register(ref, "cellref", "cellprobe");
        boolean[] flag = {false};
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.cell = new CellExtensions.Callbacks() {
            @Override public boolean hasCellChanged() {
                return flag[0];
            }
        };
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, callbacks);
        int[] polls = {1, 1, 0, 1};
        int[] expected = {1, 2, 2, 3};
        for (int i = 0; i < polls.length; i++) {
            flag[0] = polls[i] == 1;
            assertTrue(host.manager().run("cellprobe",
                host.contextFor(host.localsForRef(ref), ref)));
            assertEquals(expected[i], host.localsForRef(ref).mShorts[0], "poll " + i);
        }
    }

    /**
     * Host-seam half of the collection diff (the JvmMwApp loop itself is
     * GL-manual): a ref registered after host creation starts zero-init
     * (locals.cpp:32-60 @ f4bec41); forgetRef restarts it from zero.
     */
    @Test
    void spawnedRefStartsZeroedAndForgottenRefRestarts() {
        EsmFile esm = new EsmFile();
        addScript(esm, "counter",
            "Begin counter\nshort x\nset x to x + 1\nEnd\n");
        FakeWorld world = new FakeWorld();
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        Object spawned = new Object();
        world.register(spawned, "spawnedref", "counter");
        assertEquals(0, host.localsForRef(spawned).mShorts[0]);
        assertTrue(host.manager().run("counter", host.contextFor(host.localsForRef(spawned), spawned)));
        assertEquals(1, host.localsForRef(spawned).mShorts[0]);
        host.forgetRef(spawned);
        assertEquals(0, host.localsForRef(spawned).mShorts[0]);
    }

    /**
     * Cell-ref locals key on takeKey, so a rebuilt CellRef object for the
     * same placement inherits them (upstream RefData persists across cell
     * unload, scene.cpp:417 @ f4bec41); a different start pose does not.
     */
    @Test
    void cellRefLocalsSurviveObjectRebuildByTakeKey() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        FakeWorld world = new FakeWorld();
        CellRef first = cellRef(7, "door1", 1f, 2f, 3f);
        CellRef rebuilt = cellRef(7, "door1", 1f, 2f, 3f);
        CellRef moved = cellRef(7, "door1", 1f, 2f, 4f);
        world.register(first, "door1", "framed");
        world.register(rebuilt, "door1", "framed");
        world.register(moved, "door1", "framed");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        Locals locals = host.localsForRef(first);
        locals.mShorts[0] = 9;
        assertSame(locals, host.localsForRef(rebuilt));
        assertNotSame(locals, host.localsForRef(moved));
        host.forgetRef(rebuilt);
        assertNotSame(locals, host.localsForRef(first));
    }

    private static CellRef cellRef(int frmr, String refId, float x, float y, float z) {
        CellRef ref = new CellRef();
        ref.frmr = frmr;
        ref.refId = refId;
        ref.startPos[0] = x;
        ref.startPos[1] = y;
        ref.startPos[2] = z;
        return ref;
    }

    /**
     * 3a: per-ref locals survive a save/load-shaped round trip through
     * the host snapshot/restore seam (locals.cpp:130-181 write,
     * :183-251 read @ f4bec41). Two refs sharing one base script keep
     * distinct vectors under distinct takeKeys; a ref with no saved
     * entry configures zero-init. Hand values: A=(s3,l400,f2.5),
     * B=(s4,l500,f3.5), C=(0,0,0).
     */
    @Test
    void perRefLocalsSurviveSaveLoadRoundTrip() {
        EsmFile esm = new EsmFile();
        addScript(esm, "timer", "Begin timer\nshort s\nlong l\nfloat f\nEnd\n");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        CellRef refA = cellRef(7, "door1", 1f, 2f, 3f);
        CellRef refB = cellRef(8, "door1", 9f, 9f, 9f);
        CellRef refC = cellRef(9, "door1", 5f, 5f, 5f);
        world.register(refA, "door1", "timer");
        world.register(refB, "door1", "timer");
        world.register(refC, "door1", "timer");
        MwScriptHost host1 = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        Locals a = host1.localsForRef(refA);
        a.mShorts[0] = 3;
        a.mLongs[0] = 400;
        a.mFloats[0] = 2.5f;
        Locals b = host1.localsForRef(refB);
        b.mShorts[0] = 4;
        b.mLongs[0] = 500;
        b.mFloats[0] = 3.5f;

        java.util.List<MwScriptHost.RefLocalsEntry> snapshot = host1.snapshotRefLocals();
        assertEquals(2, snapshot.size());
        assertEquals(refA.takeKey(), snapshot.get(0).key());
        assertEquals(refB.takeKey(), snapshot.get(1).key());

        MwScriptHost host2 = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        host2.clearRefLocals();
        for (MwScriptHost.RefLocalsEntry entry : snapshot) {
            host2.restoreRefLocals(entry.key(), entry.scriptId(), entry.locals());
        }
        Locals restoredA = host2.localsForRef(refA);
        assertEquals(3, restoredA.mShorts[0]);
        assertEquals(400, restoredA.mLongs[0]);
        assertEquals(2.5f, restoredA.mFloats[0], 0.0f);
        Locals restoredB = host2.localsForRef(refB);
        assertEquals(4, restoredB.mShorts[0]);
        assertEquals(500, restoredB.mLongs[0]);
        assertEquals(3.5f, restoredB.mFloats[0], 0.0f);
        Locals fresh = host2.localsForRef(refC);
        assertEquals(0, fresh.mShorts[0]);
        assertEquals(0, fresh.mLongs[0]);
        assertEquals(0.0f, fresh.mFloats[0], 0.0f);
    }

    /**
     * Ported OpenMW compile pins (compile-only upstream,
     * apps/openmw_tests/mwscript/testscripts.cpp:778-782,802-806 @ f4bec41):
     * bare onactivate as a statement, and MessageBox "OnActivate" as a
     * string literal. Slice 1 adds no event dispatch.
     */
    @Test
    void openmwCompileOnlyPins3725And2991() {
        EsmFile esm = new EsmFile();
        addScript(esm, "issue3725",
            "Begin issue3725\n\nonactivate\n\nif onactivate\n    ; do something\nendif\n\nEnd");
        addScript(esm, "issue2991",
            "Begin issue2991\n\nMessageBox \"OnActivate\"\nmessagebox \"messagebox\"\n"
                + "messagebox \"if\"\nmessagebox \"tcl\"\n\nEnd");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), null, null);
        assertTrue(host.manager().compile("issue3725"));
        assertTrue(host.manager().compile("issue2991"));
    }

    /**
     * Per-frame tick surface (engine.cpp:177-188 @ f4bec41: one run per
     * registered Ptr with that Ptr's RefData locals). Hand arithmetic:
     * counter ticks A,B,A,A leave A.x=3 and B.x=1 — same script, per-ref
     * locals stay independent across interleaved frames.
     */
    @Test
    void runAttachedScriptTicksPerRefLocalsIndependently() {
        EsmFile esm = new EsmFile();
        addScript(esm, "counter", "Begin counter\nshort x\nset x to x + 1\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object refA = new Object();
        Object refB = new Object();
        world.register(refA, "refa", "counter");
        world.register(refB, "refb", "counter");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        assertTrue(host.runAttachedScript(refA));
        assertTrue(host.runAttachedScript(refB));
        assertTrue(host.runAttachedScript(refA));
        assertTrue(host.runAttachedScript(refA));
        assertEquals(3, host.localsForRef(refA).mShorts[0]);
        assertEquals(1, host.localsForRef(refB).mShorts[0]);
    }

    /**
     * Held-item tick (localscripts.cpp:39-67 @ f4bec41): each unit ticks
     * its own locals regardless of holder — the host is holder-agnostic,
     * the app feed decides whose units arrive. Hand arithmetic: unit1
     * ticked twice -> 2, sibling unit2 ticked once -> 1.
     */
    @Test
    void runItemScriptTicksEachUnitIndependently() {
        EsmFile esm = new EsmFile();
        addScript(esm, "itemscript", "Begin itemscript\nshort x\nset x to x + 1\nEnd\n");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), new FakeWorld(), null);
        ItemUnit unit1 = new ItemUnit("itemrec", null, 1);
        ItemUnit unit2 = new ItemUnit("itemrec", null, 1);

        assertTrue(host.runItemScript(unit1, "itemscript"));
        assertTrue(host.runItemScript(unit1, "itemscript"));
        assertTrue(host.runItemScript(unit2, "itemscript"));
        assertEquals(2, host.localsForItemUnit(unit1, "itemscript").mShorts[0]);
        assertEquals(1, host.localsForItemUnit(unit2, "itemscript").mShorts[0]);
    }

    /**
     * Fail-open ticks: no script, null handles, and a missing script
     * record return false without throwing (localscripts.cpp:117-118
     * missing-record skip @ f4bec41); neighbouring refs still tick.
     */
    @Test
    void runTicksFailOpenWithoutScriptOrRecord() {
        EsmFile esm = new EsmFile();
        addScript(esm, "counter", "Begin counter\nshort x\nset x to x + 1\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object bare = new Object();
        world.register(bare, "bare", null);
        Object ghostRef = new Object();
        world.register(ghostRef, "ghostref", "ghostscript");
        Object good = new Object();
        world.register(good, "goodref", "counter");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        assertFalse(host.runAttachedScript(null));
        assertFalse(host.runAttachedScript(bare));
        assertFalse(host.runAttachedScript(ghostRef));
        assertFalse(host.runItemScript(null, "counter"));
        assertFalse(host.runItemScript(new ItemUnit("itemrec", null, 1), ""));
        assertFalse(host.runItemScript(new ItemUnit("itemrec", null, 1), "ghostscript"));
        assertTrue(host.runAttachedScript(good));
        assertEquals(1, host.localsForRef(good).mShorts[0]);
    }

    /**
     * A cached entry configured for scripta (short x) must not be handed
     * out once the ref's attached script is scriptb (long y): fresh
     * zero-init sized for scriptb. Same for a unit asked under a new
     * script id. Hand values: old x=5 discarded; new arrays lengths
     * (0 shorts, 1 long), y=0.
     */
    @Test
    void cachedLocalsReconfigureWhenScriptChanges() {
        EsmFile esm = new EsmFile();
        addScript(esm, "scripta", "Begin scripta\nshort x\nEnd\n");
        addScript(esm, "scriptb", "Begin scriptb\nlong y\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object ref = new Object();
        world.register(ref, "swapref", "scripta");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        Locals first = host.localsForRef(ref);
        first.mShorts[0] = 5;
        assertSame(first, host.localsForRef(ref));
        world.register(ref, "swapref", "scriptb");
        Locals swapped = host.localsForRef(ref);
        assertNotSame(first, swapped);
        assertEquals(0, swapped.mShorts.length);
        assertEquals(1, swapped.mLongs.length);
        assertEquals(0, swapped.mLongs[0]);
        assertEquals("scriptb", swapped.getScriptId());

        ItemUnit unit = new ItemUnit("itemrec", null, 1);
        Locals unitFirst = host.localsForItemUnit(unit, "scripta");
        unitFirst.mShorts[0] = 5;
        assertSame(unitFirst, host.localsForItemUnit(unit, "scripta"));
        Locals unitSwapped = host.localsForItemUnit(unit, "scriptb");
        assertNotSame(unitFirst, unitSwapped);
        assertEquals(0, unitSwapped.mShorts.length);
        assertEquals(1, unitSwapped.mLongs.length);
        assertEquals(0, unitSwapped.mLongs[0]);
    }

    /**
     * Cell-qualified keys (ptr.hpp:73-77, engine.cpp:185 @ f4bec41): two
     * placements with identical takeKeys in different cells keep distinct
     * locals when the caller passes a cellKey; the legacy no-cellKey path
     * still shares (documented DIFFERS). Hand values: cellA x=11 ticks to
     * 12, cellB fresh x=0 ticks to 1; forgetRef(ref, cellA) spares cellB.
     */
    @Test
    void cellQualifiedKeysSeparateIdenticalTakeKeysAcrossCells() {
        EsmFile esm = new EsmFile();
        addScript(esm, "counter", "Begin counter\nshort x\nset x to x + 1\nEnd\n");
        FakeWorld world = new FakeWorld();
        CellRef inA = cellRef(7, "door1", 1f, 2f, 3f);
        CellRef inB = cellRef(7, "door1", 1f, 2f, 3f);
        assertEquals(inA.takeKey(), inB.takeKey());
        world.register(inA, "door1", "counter");
        world.register(inB, "door1", "counter");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);

        Locals a = host.localsForRef(inA, "i:CellA");
        a.mShorts[0] = 11;
        Locals b = host.localsForRef(inB, "i:CellB");
        assertNotSame(a, b);
        assertEquals(0, b.mShorts[0]);
        assertSame(a, host.localsForRef(inA, "i:CellA"));
        // Legacy path: bare takeKey entry, distinct from both qualified ones.
        Locals legacy = host.localsForRef(inA);
        assertNotSame(a, legacy);
        assertNotSame(b, legacy);
        assertSame(legacy, host.localsForRef(inB));

        assertTrue(host.runAttachedScript(inA, "i:CellA"));
        assertTrue(host.runAttachedScript(inB, "i:CellB"));
        assertEquals(12, host.localsForRef(inA, "i:CellA").mShorts[0]);
        assertEquals(1, host.localsForRef(inB, "i:CellB").mShorts[0]);

        host.forgetRef(inA, "i:CellA");
        assertEquals(0, host.localsForRef(inA, "i:CellA").mShorts[0]);
        assertEquals(1, host.localsForRef(inB, "i:CellB").mShorts[0]);
    }

    /**
     * Qualified snapshot/restore round trip: keys carry the cell prefix and
     * restore verbatim into a fresh host (locals.cpp:130-251 @ f4bec41);
     * each cell's values land only in its own entry. Hand values:
     * A x=21, B x=22.
     */
    @Test
    void cellQualifiedLocalsSurviveSnapshotRestoreRoundTrip() {
        EsmFile esm = new EsmFile();
        addScript(esm, "framed", "Begin framed\nshort x\nEnd\n");
        FakeWorld world = new FakeWorld();
        CellRef inA = cellRef(7, "door1", 1f, 2f, 3f);
        CellRef inB = cellRef(7, "door1", 1f, 2f, 3f);
        world.register(inA, "door1", "framed");
        world.register(inB, "door1", "framed");
        MwScriptHost host1 = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        host1.localsForRef(inA, "i:CellA").mShorts[0] = 21;
        host1.localsForRef(inB, "i:CellB").mShorts[0] = 22;

        java.util.List<MwScriptHost.RefLocalsEntry> snapshot = host1.snapshotRefLocals();
        assertEquals(2, snapshot.size());
        assertEquals("i:CellA#" + inA.takeKey(), snapshot.get(0).key());
        assertEquals("i:CellB#" + inB.takeKey(), snapshot.get(1).key());

        MwScriptHost host2 = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        for (MwScriptHost.RefLocalsEntry entry : snapshot) {
            host2.restoreRefLocals(entry.key(), entry.scriptId(), entry.locals());
        }
        assertEquals(21, host2.localsForRef(inA, "i:CellA").mShorts[0]);
        assertEquals(22, host2.localsForRef(inB, "i:CellB").mShorts[0]);
        // Bare-key lookup does not see qualified entries (zero-init).
        assertEquals(0, host2.localsForRef(inA).mShorts[0]);
    }

    /**
     * Tick gate (engine.cpp:239-255, worldimp.cpp:2758-2767 @ f4bec41):
     * scripts-disabled blocks every tick (attached, item, global); paused
     * alone does NOT block (upstream correction to the blanket claim);
     * paused + main-menu blocks. Locals lookup stays available throughout.
     * Hand counts: counter x advances only on allowed ticks.
     */
    @Test
    void tickGateBlocksWhenDisabledOrPausedInMainMenuOnly() {
        EsmFile esm = new EsmFile();
        addScript(esm, "counter", "Begin counter\nshort x\nset x to x + 1\nEnd\n");
        addScript(esm, "globaltick", "Begin globaltick\nlong ticks\nset ticks to ticks + 1\nEnd\n");
        addScript(esm, "itemscript", "Begin itemscript\nshort x\nset x to x + 1\nEnd\n");
        FakeWorld world = new FakeWorld();
        Object ref = new Object();
        world.register(ref, "counterref", "counter");
        MwScriptHost host = host(esm, new MwGlobalsStore(Map.of(), Map.of()), world, null);
        host.manager().getGlobalScripts().addScript("globaltick", null);
        ItemUnit unit = new ItemUnit("itemrec", null, 1);

        assertTrue(host.isScriptsEnabled());
        assertTrue(host.canTickScripts());
        assertTrue(host.runAttachedScript(ref));
        assertTrue(host.tickGlobalScripts());
        assertTrue(host.runItemScript(unit, "itemscript"));
        assertEquals(1, host.localsForRef(ref).mShorts[0]);
        assertEquals(1, host.manager().getGlobalScripts().getLocals("globaltick").mLongs[0]);
        assertEquals(1, host.localsForItemUnit(unit, "itemscript").mShorts[0]);

        // Disabled: all ticks skipped, values frozen, locals still readable.
        host.setScriptsEnabled(false);
        assertFalse(host.canTickScripts());
        assertFalse(host.runAttachedScript(ref));
        assertFalse(host.tickGlobalScripts());
        assertFalse(host.runItemScript(unit, "itemscript"));
        assertEquals(1, host.localsForRef(ref).mShorts[0]);
        assertEquals(1, host.manager().getGlobalScripts().getLocals("globaltick").mLongs[0]);
        assertEquals(1, host.localsForItemUnit(unit, "itemscript").mShorts[0]);
        host.setScriptsEnabled(true);

        // Paused alone: ticks still run (engine.cpp:246-248 @ f4bec41).
        host.setPaused(true);
        assertTrue(host.canTickScripts());
        assertTrue(host.runAttachedScript(ref));
        assertEquals(2, host.localsForRef(ref).mShorts[0]);

        // Paused + main menu: ticks blocked (engine.cpp:246 @ f4bec41).
        host.setMainMenuOpen(true);
        assertFalse(host.canTickScripts());
        assertFalse(host.runAttachedScript(ref));
        assertFalse(host.tickGlobalScripts());
        assertFalse(host.runItemScript(unit, "itemscript"));
        assertEquals(2, host.localsForRef(ref).mShorts[0]);
        assertEquals(1, host.manager().getGlobalScripts().getLocals("globaltick").mLongs[0]);

        // Closing the menu (still paused) re-allows ticks.
        host.setMainMenuOpen(false);
        assertTrue(host.canTickScripts());
        host.setPaused(false);
        assertTrue(host.runAttachedScript(ref));
        assertEquals(3, host.localsForRef(ref).mShorts[0]);
    }
}
