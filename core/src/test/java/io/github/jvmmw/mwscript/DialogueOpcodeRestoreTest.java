package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.DialogueDefines;
import io.github.jvmmw.esm.DialogueFilter;
import io.github.jvmmw.esm.DialogueJournal;
import io.github.jvmmw.esm.DialogueManager;
import io.github.jvmmw.esm.DialogueScripts;
import io.github.jvmmw.esm.EsmDial;
import io.github.jvmmw.esm.EsmDialCondition;
import io.github.jvmmw.esm.EsmDialInfo;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.FactionReactionStore;

/**
 * Stage-2 dialogue opcode restore (batch_next6 dialogue-stage2):
 * single-channel Choice and run-to-completion follow-up scripts.
 * OpenMW: dialoguemanagerimp.cpp:464-509 (questionAnswered clears
 * choice state at :481-483, then executeScript at :497; no resume),
 * dialoguemanagerimp.cpp:511-515 (addChoice appends, execution
 * continues), dialoguemanagerimp.cpp:199-269 (compile + run),
 * dialogueextensions.cpp:137-158 (OpChoice -> addChoice).
 *
 * <p>Written against the post-parent-edit shape: ScriptRunner.resume,
 * resumeScript and applyScriptResult deleted (DialogueManager.java
 * :71-75,:143-153,:801-830 pre-edit), and the app dialogue bridge
 * reduced to the single manager channel (JvmMwApp.java:5279-5285
 * pre-edit dual-write). The bridges below are test-local mirrors of
 * that parent wiring (pattern: DialogueScriptRunnerTest ChoiceBridge).
 * Restored container/stats/dialogue callbacks mirror the parent plan:
 * container player-only via ScriptEffects (JvmMwApp.java:4987-4994),
 * stats gated on the current speaker, dialogue topicExists /
 * journal-index / clearInfoActor routed to existing manager/journal
 * methods. Deferred ForceGreeting/Reputation/SameFaction/FillJournal
 * stay default (SKIPPED).
 */
class DialogueOpcodeRestoreTest {

    // ---- fakes (mirroring DialogueManagerTest / DialogueScriptRunnerTest) ----

    private static final class FakeConditions implements DialogueFilter.Conditions {
        int derived = 50;
        boolean detected;
        Map<String, EsmDial> dials = Map.of();
        @Override public String actorId() { return "Aldred"; }
        @Override public int derivedDisposition() { return derived; }
        @Override public boolean detected() { return detected; }
        @Override public EsmDial findDialogue(String id) { return dials.get(id); }
    }

    private static final class FakeActor implements DialogueManager.ActorState {
        int base = 50;
        boolean dead;
        boolean talked;
        int derivedMinusCharm;
        final FakeConditions conditions = new FakeConditions();
        @Override public String actorId() { return "Aldred"; }
        @Override public boolean isDead() { return dead; }
        @Override public boolean hasTalkedToPlayer() { return talked; }
        @Override public void markTalkedToPlayer() { talked = true; }
        @Override public int getBaseDisposition() { return base; }
        @Override public void setBaseDisposition(int value) { base = value; }
        @Override public DialogueFilter.Conditions conditions() { return conditions; }
        @Override public int derivedMinusCharm() { return derivedMinusCharm; }
        @Override public DialogueDefines.Context definesContext() {
            return new DialogueDefines.Context() {
                @Override public String getActorName() { return "Aldred"; }
            };
        }
    }

    private static final class FakeJournal implements DialogueManager.JournalSink {
        final Set<String> entries = new LinkedHashSet<>();
        final List<String> added = new ArrayList<>();
        final List<String> removedLast = new ArrayList<>();
        @Override public boolean hasJournalEntry(String topicId, String infoId) {
            return entries.contains(topicId + "|" + infoId);
        }
        @Override public void addTopic(String topicId, String infoId) {
            entries.add(topicId + "|" + infoId);
            added.add(topicId + "|" + infoId);
        }
        @Override public void removeLastAddedTopicResponse(String topicId, String actorName) {
            removedLast.add(topicId + "|" + actorName);
        }
    }

    /** dialogueEffects stand-in (JvmMwApp.java:4980-5015 pre-edit shape). */
    private static final class RecordingEffects implements DialogueManager.ScriptEffects {
        final List<String> journals = new ArrayList<>();
        final List<String> addedItems = new ArrayList<>();
        final List<String> removedItems = new ArrayList<>();
        final Map<String, Float> globals = new HashMap<>();
        @Override public void setJournalStage(String questId, int stage) {
            journals.add(questId + "=" + stage);
        }
        @Override public void addItem(String itemId, int count) {
            addedItems.add(itemId + "=" + count);
        }
        @Override public void removeItem(String itemId, int count) {
            removedItems.add(itemId + "=" + count);
        }
        @Override public void setGlobal(String name, float value) {
            globals.put(name.toLowerCase(Locale.ROOT), value);
        }
        @Override public boolean isGlobal(String name) {
            return globals.containsKey(name.toLowerCase(Locale.ROOT));
        }
    }

    private static final class RecordingSink implements DialogueManager.ResponseSink {
        final List<String> titles = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        @Override public void addResponse(String title, String text, boolean needMargin) {
            titles.add(title);
            texts.add(text);
        }
    }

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

    /**
     * Test-local mirror of the parent dialogue bridge (post-edit
     * JvmMwApp initMwScriptHost): exactly one Choice channel into the
     * manager, journal entry onto ScriptEffects, topicExists via
     * searchDialogue (DialogueManager.java:347-349), journal index via
     * DialogueJournal (DialogueJournal.java:143-151), clearInfoActor
     * via the manager (DialogueManager.java:701-706).
     */
    static final class DialogueBridge implements DialogueExtensions.Callbacks {
        DialogueManager manager;
        final DialogueJournal journal;
        final RecordingEffects effects;

        DialogueBridge(DialogueJournal journal, RecordingEffects effects) {
            this.journal = journal;
            this.effects = effects;
        }

        // OpenMW dialogueextensions.cpp:137-158 @ f4bec41: OpChoice calls
        // dialogue->addChoice per pair; dialoguemanagerimp.cpp:511-515 appends.
        @Override public void addChoice(String question, int choice) {
            if (manager != null) {
                manager.addChoice(question, choice);
            }
        }

        @Override public void goodbye() {
            if (manager != null) {
                manager.goodbye();
            }
        }

        @Override public void addTopic(String topic) {
            if (manager != null) {
                manager.addTopic(topic);
            }
        }

        @Override public void addJournalEntry(String quest, String actorId, int index) {
            effects.setJournalStage(quest, index);
        }

        // OpenMW dialogueextensions.cpp:118-135 @ f4bec41: ESM store search gate.
        @Override public boolean topicExists(String topic) {
            return manager != null && manager.searchDialogue(topic) != null;
        }

        // OpenMW dialogueextensions.cpp:56-83 @ f4bec41 (journalimp indices).
        @Override public int getJournalIndex(String quest) {
            return journal.getJournalIndex(quest);
        }

        @Override public void setJournalIndex(String quest, int index) {
            journal.setJournalIndex(quest, index);
        }

        // OpenMW dialogueextensions.cpp:306-316 @ f4bec41.
        @Override public void clearInfoActor(String id) {
            if (manager != null) {
                manager.clearInfoActor(id);
            }
        }
    }

    /**
     * Mirror of the parent container restore: player-only parity via
     * ScriptEffects (JvmMwApp.java:4987-4994 pre-edit). Non-player
     * holders drop (NPC inventory store deferred in the contract).
     * OpenMW: containerextensions.cpp:84-184 (OpAddItem store writes).
     */
    static final class ContainerBridge implements ContainerExtensions.Callbacks {
        final RecordingEffects effects;

        ContainerBridge(RecordingEffects effects) {
            this.effects = effects;
        }

        @Override public boolean itemExists(String item) { return true; }
        @Override public boolean isPlayer(String id) { return "player".equalsIgnoreCase(id); }
        @Override public boolean isActor(String id) {
            return "player".equalsIgnoreCase(id) || "Aldred".equalsIgnoreCase(id);
        }
        @Override public void storeAdd(String holderId, String item, int count) {
            if (isPlayer(holderId)) {
                effects.addItem(item, count);
            }
        }
        @Override public int storeRemove(String holderId, String item, int count) {
            if (isPlayer(holderId)) {
                effects.removeItem(item, count);
                return count;
            }
            return 0;
        }
    }

    /**
     * Mirror of the parent stats restore: disposition reads/writes
     * gated on the current speaker. OpenMW:
     * statsextensions.cpp:741-758 (OpModDisposition NPC gate),
     * :760-774 (OpSetDisposition), :776-789 (OpGetDisposition derived).
     */
    static final class StatsBridge implements StatsExtensions.Callbacks {
        final FakeActor actor;

        StatsBridge(FakeActor actor) {
            this.actor = actor;
        }

        private boolean isSpeaker(String id) {
            return actor.actorId().equalsIgnoreCase(id);
        }

        @Override public boolean isNpc(String id) { return isSpeaker(id); }
        @Override public int getBaseDisposition(String id) { return actor.getBaseDisposition(); }
        @Override public void setBaseDisposition(String id, int value) {
            if (isSpeaker(id)) {
                actor.setBaseDisposition(value);
            }
        }
        @Override public int getDerivedDisposition(String id) {
            return isSpeaker(id) ? actor.conditions().derivedDisposition() : 0;
        }
    }

    private static EsmDialInfo info(String id, String response) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.response = response;
        return info;
    }

    private static EsmDial dial(String id, int type, EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = id;
        dial.type = type;
        for (EsmDialInfo info : infos) {
            dial.infos.add(info);
        }
        return dial;
    }

    private static Map<String, EsmDial> dialMap(EsmDial... dials) {
        Map<String, EsmDial> map = new LinkedHashMap<>();
        for (EsmDial dial : dials) {
            map.put(dial.id.toLowerCase(Locale.ROOT), dial);
        }
        return map;
    }

    private static EsmDial greetingDial(String response) {
        return dial("Greeting", EsmDial.TYPE_GREETING, info("greetingInfo", response));
    }

    private static EsmDialCondition choiceCondition(int value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = 50;
        condition.comparison = '0';
        condition.value = value;
        return condition;
    }

    private static DialogueManager lightweightManager(Map<String, EsmDial> dials,
                                                      DialogueManager.ScriptRunner scripts,
                                                      RecordingEffects effects,
                                                      FakeJournal journal) {
        return new DialogueManager(dials, new FactionReactionStore(Map.of()),
            null, null, null, name -> null, scripts, effects, journal,
            null, null, null, null);
    }

    private record VmFixture(FakeWorld world, MwGlobalsStore globals, MwScriptHost host,
                             DialogueScriptRunner runner, DialogueManager manager,
                             FakeActor actor, RecordingEffects effects,
                             FakeJournal journal, DialogueBridge bridge) {
    }

    /** Headless VM host mirroring JvmMwApp initMwScriptHost wiring order. */
    private static VmFixture vmFixture(Map<String, EsmDial> dials) {
        EsmFile esm = new EsmFile();
        FakeWorld world = new FakeWorld();
        MwGlobalsStore globals =
            new MwGlobalsStore(Map.of("counter", 41.0f), Map.of("counter", 'l'));
        RecordingEffects effects = new RecordingEffects();
        FakeActor actor = new FakeActor();
        DialogueBridge bridge = new DialogueBridge(
            new DialogueJournal(dials, null, null, null, null), effects);
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.dialogue = bridge;
        callbacks.container = new ContainerBridge(effects);
        callbacks.stats = new StatsBridge(actor);
        MwScriptHost host = MwScriptHost.create(esm, globals, callbacks, world, null, null, null);
        DialogueScriptRunner runner =
            new DialogueScriptRunner(host, world, host.dialogueCompilerContext());
        FakeJournal journal = new FakeJournal();
        DialogueManager manager = lightweightManager(dials, runner, effects, journal);
        bridge.manager = manager;
        Object speaker = new Object();
        world.register(speaker, "Aldred", null);
        return new VmFixture(world, globals, host, runner, manager, actor, effects, journal, bridge);
    }

    /** topic1 whose BNAM offers Choice 1/2; follow-ups keyed by Choice condition. */
    private static Map<String, EsmDial> choiceDials(String firstScript, String followOneScript) {
        EsmDialInfo followOne = info("followOne", "You picked one");
        followOne.conditions.add(choiceCondition(1));
        followOne.resultScript = followOneScript;
        EsmDialInfo followTwo = info("followTwo", "You picked two");
        followTwo.conditions.add(choiceCondition(2));
        EsmDialInfo first = info("first", "Pick one");
        first.resultScript = firstScript;
        return dialMap(greetingDial("Hello"),
            dial("topic1", EsmDial.TYPE_TOPIC, followOne, followTwo, first));
    }

    @Test
    void addChoiceAppendsExactlyOncePerCall() {
        // OpenMW dialoguemanagerimp.cpp:511-515 @ f4bec41: addChoice sets
        // in-choice and emplaces exactly one entry; no pause, no dedup.
        DialogueManager manager = lightweightManager(
            Map.of(), null, new RecordingEffects(), new FakeJournal());

        manager.addChoice("One", 1);
        assertEquals(1, manager.choices().size());
        assertEquals("One", manager.choices().get(0).text());
        assertEquals(1, manager.choices().get(0).id());
        assertTrue(manager.inChoice());

        manager.addChoice("Two", 2);
        assertEquals(2, manager.choices().size());
        assertEquals("Two", manager.choices().get(1).text());
        assertEquals(2, manager.choices().get(1).id());

        // A repeated call appends again (single channel, one entry per call):
        // the pre-edit dual-write + rebuild must not inflate or drop entries.
        manager.addChoice("One", 1);
        assertEquals(3, manager.choices().size());
    }

    @Test
    void choiceBnamReachesManagerExactlyOnceAndKeepsRunning() {
        // OpenMW dialogueextensions.cpp:137-158 @ f4bec41 (OpChoice ->
        // addChoice per pair) + dialoguemanagerimp.cpp:199-269 (compile,
        // run to completion): the post-Choice line runs before any answer.
        VmFixture f = vmFixture(choiceDials(
            "Choice \"One\" 1 \"Two\" 2\nset counter to counter + 1\n", ""));
        RecordingSink sink = new RecordingSink();
        assertTrue(f.manager().startDialogue(f.actor(), sink));

        f.manager().keywordSelected("topic1", sink);

        assertEquals(List.of("Hello", "Pick one"), sink.texts);
        // Single channel: bridge -> manager.addChoice only. Exactly the two
        // BNAM pairs, in order (no runner-capture rebuild doubling).
        assertEquals(2, f.manager().choices().size());
        assertEquals("One", f.manager().choices().get(0).text());
        assertEquals(1, f.manager().choices().get(0).id());
        assertEquals("Two", f.manager().choices().get(1).text());
        assertEquals(2, f.manager().choices().get(1).id());
        assertTrue(f.manager().inChoice());
        // Execution continued past Choice: 41 + 1 = 42, before any answer.
        assertEquals(42, f.globals().getInt("counter"));
    }

    @Test
    void questionAnsweredRunsFollowUpBnamToCompletion() {
        // OpenMW dialoguemanagerimp.cpp:464-509 @ f4bec41: re-filter by the
        // answer, clear choice state (:481-483), then executeScript (:497)
        // runs the follow-up BNAM to completion; nothing resumes.
        VmFixture f = vmFixture(choiceDials(
            "Choice \"One\" 1 \"Two\" 2\nset counter to counter + 1\n",
            "Journal \"quest1\" 3\nset counter to counter + 1\n"));
        RecordingSink sink = new RecordingSink();
        assertTrue(f.manager().startDialogue(f.actor(), sink));
        f.manager().keywordSelected("topic1", sink);
        assertEquals(2, f.manager().choices().size());

        // Topics stay unclickable during a choice (keywordSelected gate).
        f.manager().keywordSelected("topic1", sink);
        assertEquals(2, sink.texts.size());

        f.manager().questionAnswered(1, sink);

        assertEquals("You picked one", sink.texts.get(2));
        assertFalse(f.manager().inChoice());
        assertTrue(f.manager().choices().isEmpty());
        assertTrue(f.journal().added.contains("topic1|followOne"));
        // Follow-up BNAM effects via the run-only VM runner: journal stage
        // landed on ScriptEffects, counter ran once more (42 + 1 = 43).
        assertEquals(List.of("quest1=3"), f.effects().journals);
        assertEquals(43, f.globals().getInt("counter"));
    }

    /** Run-only ScriptRunner stub (post-edit shape: no resume method). */
    private static final class RunOnlyStub implements DialogueManager.ScriptRunner {
        final List<String> scripts = new ArrayList<>();
        final List<String> speakers = new ArrayList<>();
        DialogueManager manager;
        int choicesDuringRun = -1;

        // OpenMW dialoguemanagerimp.cpp:253-269 @ f4bec41 (executeScript):
        // compile + run to completion; there is no resume entry point.
        @Override
        public DialogueScripts.Result run(String script, String speakerId, DialogueScripts.Sink sink) {
            scripts.add(script);
            speakers.add(speakerId);
            choicesDuringRun = manager == null ? -99 : manager.choices().size();
            return new DialogueScripts.Result();
        }
    }

    @Test
    void questionAnsweredPreClearsChoicesBeforeFollowUpRun() {
        // OpenMW dialoguemanagerimp.cpp:481-483 @ f4bec41 clears
        // mChoice/mIsInChoice/mChoices BEFORE executeScript at :497.
        // Java pre-clear: DialogueManager.java:497-499 (pre-edit lines).
        Map<String, EsmDial> dials = choiceDials("", "ModDisposition 5");
        RunOnlyStub stub = new RunOnlyStub();
        FakeActor actor = new FakeActor();
        FakeJournal journal = new FakeJournal();
        DialogueManager manager = lightweightManager(dials, stub, new RecordingEffects(), journal);
        stub.manager = manager;
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));
        manager.keywordSelected("topic1", sink);
        manager.addChoice("One", 1);
        manager.addChoice("Two", 2);
        assertTrue(stub.scripts.isEmpty());

        manager.questionAnswered(1, sink);

        // Exactly one run-only execution, of the follow-up BNAM, for the speaker.
        assertEquals(List.of("ModDisposition 5"), stub.scripts);
        assertEquals(List.of("Aldred"), stub.speakers);
        // Choice state was already cleared when the follow-up ran.
        assertEquals(0, stub.choicesDuringRun);
        assertEquals("You picked one", sink.texts.get(2));
        assertFalse(manager.inChoice());
        assertTrue(manager.choices().isEmpty());
        assertTrue(journal.added.contains("topic1|followOne"));
    }

    @Test
    void journalIndexOpcodesRoundTripThroughJournal() {
        // OpenMW dialogueextensions.cpp:56-83 @ f4bec41 (set/get journal
        // index on the journal); bridge routes to DialogueJournal
        // (DialogueJournal.java:143-151). The quest topic must exist in the
        // dials: upstream Topic's ctor dereferences the store find
        // (topic.cpp:11-15 @ f4bec41), so an unknown quest cannot open.
        RecordingEffects effects = new RecordingEffects();
        DialogueBridge bridge = new DialogueBridge(
            new DialogueJournal(
                dialMap(dial("quest1", EsmDial.TYPE_TOPIC, info("quest1Info", ""))),
                null, null, null, null), effects);
        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();

        MwRuntime setRuntime = ExtensionOpcodeTestSupport.runtime(context, "quest1");
        setRuntime.push(3);
        setRuntime.push(0);
        new DialogueExtensions.OpSetJournalIndex(bridge).execute(setRuntime);
        assertEquals(0, setRuntime.getStackSize());

        MwRuntime getRuntime = ExtensionOpcodeTestSupport.runtime(context, "quest1");
        getRuntime.push(0);
        new DialogueExtensions.OpGetJournalIndex(bridge).execute(getRuntime);
        assertEquals(3, getRuntime.get(0).intValue);
    }

    @Test
    void addTopicOpcodeGatesOnExistingDialogue() {
        // OpenMW dialogueextensions.cpp:118-135 @ f4bec41: missing topic
        // record reports and returns; existing topic is added to manager.
        Map<String, EsmDial> dials = dialMap(
            dial("stuff", EsmDial.TYPE_TOPIC, info("stuffInfo", "Stuff answer")));
        DialogueBridge bridge = new DialogueBridge(
            new DialogueJournal(dials, null, null, null, null), new RecordingEffects());
        bridge.manager = lightweightManager(dials, null, new RecordingEffects(), new FakeJournal());
        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();

        MwRuntime okRuntime = ExtensionOpcodeTestSupport.runtime(context, "stuff");
        okRuntime.push(0);
        new DialogueExtensions.OpAddTopic(bridge).execute(okRuntime);
        assertTrue(bridge.manager.knowsTopic("stuff"));
        assertTrue(context.reports.isEmpty());

        MwRuntime missingRuntime = ExtensionOpcodeTestSupport.runtime(context, "nope");
        missingRuntime.push(0);
        new DialogueExtensions.OpAddTopic(bridge).execute(missingRuntime);
        assertFalse(bridge.manager.knowsTopic("nope"));
        assertEquals(1, context.reports.size());
        assertTrue(context.reports.get(0).contains("topic record not found"));
    }

    @Test
    void clearInfoActorOpcodeRoutesToManager() {
        // OpenMW dialogueextensions.cpp:306-316 @ f4bec41 ->
        // DialogueManager.clearInfoActor (DialogueManager.java:701-706):
        // matching speaker + open topic removes the last topic response.
        Map<String, EsmDial> dials = choiceDials("", "");
        FakeJournal journal = new FakeJournal();
        DialogueBridge bridge = new DialogueBridge(
            new DialogueJournal(dials, null, null, null, null), new RecordingEffects());
        DialogueManager manager = lightweightManager(dials, null, new RecordingEffects(), journal);
        bridge.manager = manager;
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(new FakeActor(), sink));
        manager.keywordSelected("topic1", sink);

        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();
        context.target = "Aldred";
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpClearInfoActor(false, bridge).execute(runtime);

        assertEquals(List.of("topic1|Aldred"), journal.removedLast);
    }

    @Test
    void deferredOpcodesStayInertByDefault() {
        // SKIPPED per contract (dialogue-stage2 deferred): ForceGreeting,
        // Reputation, SameFaction, FillJournal keep inert defaults.
        // OpenMW: dialogueextensions.cpp:85-116 (FillJournal),
        // :160-190 (ForceGreeting), :201-253 (Reputation), :255-271 (SameFaction).
        DialogueExtensions.Callbacks defaults = new DialogueExtensions.Callbacks() { };
        assertFalse(defaults.topicExists("stuff"));
        assertEquals(0, defaults.getJournalIndex("quest1"));
        assertEquals(0, defaults.getReputation("Aldred"));
        assertFalse(defaults.isEnabled("Aldred"));
        assertTrue(defaults.getDialogues().isEmpty());

        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime forceRuntime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpForceGreeting(false, defaults).execute(forceRuntime);
        assertEquals(0, forceRuntime.getStackSize());

        MwRuntime factionRuntime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpSameFaction(false, defaults).execute(factionRuntime);
        assertEquals(0, factionRuntime.get(0).intValue);

        MwRuntime fillRuntime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpFillJournal(defaults).execute(fillRuntime);
        assertEquals(0, fillRuntime.getStackSize());
    }

    @Test
    void containerOpcodesArePlayerOnlyThroughBridge() {
        // OpenMW containerextensions.cpp:84-184 @ f4bec41 (OpAddItem) and
        // :212-305 (OpRemoveItem): store writes target the resolved holder.
        // Restored Java bridge forwards player holders only (player-only
        // parity via ScriptEffects); speaker-held items drop (deferred).
        RecordingEffects effects = new RecordingEffects();
        ContainerBridge bridge = new ContainerBridge(effects);
        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();
        context.target = "Aldred";

        MwRuntime speakerAdd = ExtensionOpcodeTestSupport.runtime(context, "scroll_001");
        speakerAdd.push(2);
        speakerAdd.push(0);
        new ContainerExtensions.OpAddItem(false, bridge).execute(speakerAdd);
        assertTrue(effects.addedItems.isEmpty());

        MwRuntime playerAdd = ExtensionOpcodeTestSupport.runtime(context, "Player", "scroll_001");
        playerAdd.push(2);
        playerAdd.push(1);
        playerAdd.push(0);
        new ContainerExtensions.OpAddItem(true, bridge).execute(playerAdd);
        assertEquals(List.of("scroll_001=2"), effects.addedItems);

        MwRuntime speakerRemove = ExtensionOpcodeTestSupport.runtime(context, "scroll_001");
        speakerRemove.push(1);
        speakerRemove.push(0);
        new ContainerExtensions.OpRemoveItem(false, bridge).execute(speakerRemove);
        assertTrue(effects.removedItems.isEmpty());

        MwRuntime playerRemove = ExtensionOpcodeTestSupport.runtime(context, "Player", "scroll_001");
        playerRemove.push(1);
        playerRemove.push(1);
        playerRemove.push(0);
        new ContainerExtensions.OpRemoveItem(true, bridge).execute(playerRemove);
        assertEquals(List.of("scroll_001=1"), effects.removedItems);
    }

    @Test
    void dispositionOpcodesGateOnCurrentSpeaker() {
        // OpenMW statsextensions.cpp:741-758 @ f4bec41 (OpModDisposition:
        // NPC-only base +/- value), :760-774 (OpSetDisposition),
        // :776-789 (OpGetDisposition: derived push). Bridge gates every
        // access on the current speaker.
        FakeActor actor = new FakeActor();
        StatsBridge bridge = new StatsBridge(actor);
        ExtensionOpcodeTestSupport.FakeContext context =
            new ExtensionOpcodeTestSupport.FakeContext();
        context.target = "Aldred";

        MwRuntime modRuntime = ExtensionOpcodeTestSupport.runtime(context);
        modRuntime.push(5);
        new StatsExtensions.OpModDisposition(false, bridge).execute(modRuntime);
        assertEquals(55, actor.base);

        MwRuntime otherRuntime = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        otherRuntime.push(5);
        otherRuntime.push(0);
        new StatsExtensions.OpModDisposition(true, bridge).execute(otherRuntime);
        assertEquals(55, actor.base);

        MwRuntime setRuntime = ExtensionOpcodeTestSupport.runtime(context);
        setRuntime.push(70);
        new StatsExtensions.OpSetDisposition(false, bridge).execute(setRuntime);
        assertEquals(70, actor.base);

        MwRuntime getRuntime = ExtensionOpcodeTestSupport.runtime(context);
        new StatsExtensions.OpGetDisposition(false, bridge).execute(getRuntime);
        assertEquals(50, getRuntime.get(0).intValue);
    }
}
