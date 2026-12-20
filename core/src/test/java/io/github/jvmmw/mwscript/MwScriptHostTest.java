package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.EsmFile;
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
}
