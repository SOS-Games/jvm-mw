package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.DialogueScripts;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmScript;

/**
 * DialogueScriptRunner on a headless host (pattern: MwScriptHostTest):
 * fresh compile with actor declarations, run to completion, Choice
 * captured without pausing (dialoguemanagerimp.cpp:199-269, 511-515
 * @ f4bec41). The dialogue context stub mirrors the host context with
 * canDeclareLocals=false (compilercontext.cpp:43-46 @ f4bec41).
 */
class DialogueScriptRunnerTest {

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

    /** Parent-bridge stand-in: forwards OpChoice to the current sink (production forwards into the dialogue manager). */
    static final class ChoiceBridge implements DialogueExtensions.Callbacks {
        DialogueScripts.Sink sink;

        @Override
        public void addChoice(String question, int choice) {
            if (sink != null) {
                sink.addChoice(question, choice);
            }
        }
    }

    static final class RecordingSink implements DialogueScripts.Sink {
        final List<String> journals = new ArrayList<>();
        final List<DialogueScripts.Choice> choices = new ArrayList<>();

        @Override public void addChoice(String text, int choiceId) {
            choices.add(new DialogueScripts.Choice(text, choiceId));
        }

        @Override public void journal(String questId, int stage) { journals.add(questId + "=" + stage); }
        @Override public void modDisposition(int delta) { }
        @Override public void setDisposition(int value) { }
        @Override public void addItem(String itemId, int count) { }
        @Override public void removeItem(String itemId, int count) { }
        @Override public void setGlobal(String name, float value) { }
        @Override public boolean isGlobal(String name) { return false; }
    }

    /** Dialogue compiler context: host shape with canDeclareLocals=false. */
    static final class DialogueContext implements CompilerContext {
        final KeywordRegistry registry = MwKeywords.create();
        MwScriptHost host;
        EsmFile esm;
        MwGlobalsStore globals;
        FakeWorld world;

        @Override public boolean canDeclareLocals() { return false; }
        @Override public KeywordRegistry getExtensions() { return registry; }
        @Override public char getGlobalType(String name) { return globals.getGlobalType(name); }

        @Override
        public MemberType getMemberType(String name, String id) {
            String key = id.toLowerCase(Locale.ROOT);
            boolean reference;
            String scriptId;
            if (esm.scripts.containsKey(key)) {
                scriptId = key;
                reference = false;
            } else {
                reference = true;
                Object ptr = world.resolveExplicit(id, false);
                scriptId = ptr == null ? null : world.scriptOf(ptr);
            }
            char type = ' ';
            if (scriptId != null && !scriptId.isEmpty() && host != null) {
                type = host.manager().getLocals(scriptId).getType(name.toLowerCase(Locale.ROOT));
            }
            return new MemberType(type, reference);
        }

        @Override
        public boolean isId(String id) {
            String key = id.toLowerCase(Locale.ROOT);
            return esm.scripts.containsKey(key) || esm.objects.containsKey(key)
                || esm.npcs.containsKey(key) || esm.creatures.containsKey(key);
        }
    }

    private static void addScript(EsmFile esm, String id, String text) {
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = text;
        esm.scripts.put(script.lowerId(), script);
    }

    private record Fixture(EsmFile esm, FakeWorld world, MwGlobalsStore globals,
                           MwScriptHost host, DialogueScriptRunner runner, ChoiceBridge bridge) {
    }

    private static Fixture fixture() {
        EsmFile esm = new EsmFile();
        FakeWorld world = new FakeWorld();
        MwGlobalsStore globals =
            new MwGlobalsStore(Map.of("counter", 41.0f), Map.of("counter", 'l'));
        ChoiceBridge bridge = new ChoiceBridge();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.dialogue = bridge;
        MwScriptHost host = MwScriptHost.create(esm, globals, callbacks, world, null, null, null);
        DialogueContext context = new DialogueContext();
        context.host = host;
        context.esm = esm;
        context.globals = globals;
        context.world = world;
        DialogueScriptRunner runner = new DialogueScriptRunner(host, world, context);
        return new Fixture(esm, world, globals, host, runner, bridge);
    }

    @Test
    void choiceRegistersAndPostChoiceLinesRunBeforeAnyAnswer() {
        Fixture f = fixture();
        Object speaker = new Object();
        f.world().register(speaker, "speaker", null);
        String script = "choice \"hello\" 3 \"bye\" 4\nset counter to counter + 1\n";

        RecordingSink sink = new RecordingSink();
        f.bridge().sink = sink;
        DialogueScripts.Result result = f.runner().run(script, "speaker", sink);

        // dialoguemanagerimp.cpp:511-515: addChoice appends, interpreter keeps running.
        assertEquals(1, result.executed);
        assertEquals(2, sink.choices.size());
        assertEquals("hello", sink.choices.get(0).text);
        assertEquals(3, sink.choices.get(0).id);
        assertEquals("bye", sink.choices.get(1).text);
        assertEquals(4, sink.choices.get(1).id);
        // Post-Choice line already ran, before any answer: 41 + 1 = 42.
        assertEquals(42, f.globals().getInt("counter"));

        // Per-run capture: a second run does not accumulate choices.
        RecordingSink sink2 = new RecordingSink();
        f.bridge().sink = sink2;
        DialogueScripts.Result again = f.runner().run(script, "speaker", sink2);
        assertEquals(2, sink2.choices.size());
        // 42 + 1 = 43.
        assertEquals(43, f.globals().getInt("counter"));
    }

    @Test
    void scriptlessBnamCompilesWithEmptyDeclarationsGlobalAndMemberAccess() {
        Fixture f = fixture();
        addScript(f.esm(), "ownerscript", "Begin ownerscript\nlong score\nEnd\n");
        EsmNpc someone = new EsmNpc();
        someone.id = "someone";
        f.esm().npcs.put("someone", someone);
        Object owner = new Object();
        Object speaker = new Object();
        f.world().register(owner, "someone", "ownerscript");
        f.world().register(speaker, "speaker", null);
        f.world().memberLocals.put(owner, f.host().localsForRef(owner));

        // Scriptless speaker: declarations empty, so only the global
        // (counter) and the explicit member (someone.score) resolve.
        String script = "set someone.score to 7\nset counter to counter + 1\n";
        DialogueScripts.Result result = f.runner().run(script, "speaker", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(7, f.world().memberLocals.get(owner).mLongs[0]);
        // 41 + 1 = 42.
        assertEquals(42, f.globals().getInt("counter"));
    }

    @Test
    void actorScriptDeclarationsAndLocalsAreUsed() {
        Fixture f = fixture();
        addScript(f.esm(), "actorscript", "Begin actorscript\nshort mood\nEnd\n");
        Object speaker = new Object();
        f.world().register(speaker, "speaker", "actorscript");

        // mood resolves only through the actor script's declarations
        // (dialoguemanagerimp.cpp:216-222); with empty declarations this
        // compile would fail and the Result would be empty.
        DialogueScripts.Result result =
            f.runner().run("set mood to 9\n", "speaker", new RecordingSink());

        assertEquals(1, result.executed);
        // Identity-cached RefData locals: the runner wrote into this instance.
        assertEquals(9, f.host().localsForRef(speaker).mShorts[0]);
    }

    @Test
    void compileFailureSkipsTheWholeScript() {
        Fixture f = fixture();
        Object speaker = new Object();
        f.world().register(speaker, "speaker", null);

        // Dialogue context cannot declare locals (compilercontext.cpp:43-46):
        // `short x` is a compile error, so nothing runs at all (all-or-nothing).
        String script = "short x\nset counter to 5\n";
        RecordingSink sink = new RecordingSink();
        f.bridge().sink = sink;
        DialogueScripts.Result result = f.runner().run(script, "speaker", sink);

        assertEquals(0, result.executed);
        assertTrue(sink.choices.isEmpty());
        // Unchanged: still the seeded 41, never 5.
        assertEquals(41, f.globals().getInt("counter"));
    }


    @Test
    void nullHostOrWorldOrContextFallsBackToDialogueScripts() {
        Fixture f = fixture();
        String script = "Player->Journal \"quest1\" 3\n";

        RecordingSink sink1 = new RecordingSink();
        DialogueScripts.Result r1 =
            new DialogueScriptRunner(null, f.world(), null).run(script, "speaker", sink1);
        assertEquals(List.of("quest1=3"), sink1.journals);
        assertEquals(1, r1.executed);

        RecordingSink sink2 = new RecordingSink();
        new DialogueScriptRunner(f.host(), null, null).run(script, "speaker", sink2);
        assertEquals(List.of("quest1=3"), sink2.journals);

        RecordingSink sink3 = new RecordingSink();
        new DialogueScriptRunner(f.host(), f.world(), null).run(script, "speaker", sink3);
        assertEquals(List.of("quest1=3"), sink3.journals);
    }
}
