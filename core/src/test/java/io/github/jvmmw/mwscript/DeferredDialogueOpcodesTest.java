package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.DialogueScripts;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmNpc;

/**
 * Slice A of batch_next7 (deferred dialogue opcodes): FillJournal,
 * ForceGreeting, Reputation (mod/set/get) and SameFaction.
 *
 * <p>Upstream anchors @ f4bec41: FillJournal
 * apps/openmw/mwscript/dialogueextensions.cpp:85-116 (journal rows skip
 * QS_Name at :102; topic rows addTopic per info then one manager
 * addTopic after the inner loop at :110-112); ForceGreeting :160-190
 * (silent return when disabled :168-169; non-actor report
 * 'forcegreeting works only for actors' :171-177; werewolf gate
 * :179-186; pushGuiMode at :188); OpModReputation :201-213,
 * OpSetReputation :215-227, OpGetReputation :229-239, OpSameFaction
 * :241-253 (push of player isInFaction of the target primary faction).
 *
 * <p>Production wiring is parent-owned (batch_next7_contract.md Slice A
 * parent list: the 12 inert callbacks in DialogueExtensions.java:98-139
 * get real overrides inside the JvmMwApp dialogue-anon callbacks). This
 * file pins the already-real opcode classes headlessly through the
 * MirrorBridge below, a test-local mirror of that parent wiring
 * (pattern: DialogueOpcodeRestoreTest DialogueBridge :174-228,
 * MwDialogueExtensionsTest FakeDialogue :16-39). Nothing here claims
 * production wiring exists today.
 *
 * <p>Deliberately not faked (contract deferred list): player faction
 * membership (no such state exists anywhere; playerInFaction stays
 * inert false), werewolf state (playerIsWerewolf stays false), and the
 * isEnabled backing (test-local enabled set only).
 */
class DeferredDialogueOpcodesTest {

    private static String lower(String id) {
        return id.toLowerCase(Locale.ROOT);
    }

    /**
     * Test-local mirror of the parent Slice A bridge: live reputation
     * map and primary-faction map seeded from fixture EsmNpc records
     * (EsmNpc.reputation EsmNpc.java:35, EsmNpc.factionId :27), recording
     * lists for the journal/topic/dialogue callbacks, and an ordered
     * call log for the ForceGreeting guard sequence. playerInFaction
     * records its argument but always returns false: no player
     * faction-membership state exists (AppWorld faction getters are
     * BLOCKED-null), so only the argument plumbing is pinned.
     * playerIsWerewolf likewise stays false.
     */
    private static final class MirrorBridge implements DialogueExtensions.Callbacks {
        final Map<String, Integer> reputations = new HashMap<>();
        final Map<String, String> primaryFactions = new HashMap<>();
        final Set<String> enabledIds = new HashSet<>();
        final Set<String> actorIds = new HashSet<>();
        final Map<String, String> scriptByActor = new HashMap<>();
        final Map<String, Set<String>> varsByScript = new HashMap<>();
        final List<DialogueExtensions.FillDialogue> dialogues = new ArrayList<>();
        final List<String> calls = new ArrayList<>();
        final List<String> journalEntries = new ArrayList<>();
        final List<String> journalTopics = new ArrayList<>();
        final List<String> topicsAdded = new ArrayList<>();
        final List<String> dialoguesStarted = new ArrayList<>();
        final List<String> primaryFactionQueries = new ArrayList<>();
        String lastPlayerInFactionArg;

        // OpenMW dialogueextensions.cpp:85-116 @ f4bec41 (OpFillJournal).
        @Override public List<DialogueExtensions.FillDialogue> getDialogues() {
            return dialogues;
        }

        @Override public void addJournalEntry(String quest, String actorId, int index) {
            String rec = quest + "|" + actorId + "|" + index;
            journalEntries.add(rec);
            calls.add("addJournalEntry:" + rec);
        }

        @Override public void addJournalTopic(String dialogueId, String infoId, String actorId) {
            String rec = dialogueId + "|" + infoId + "|" + actorId;
            journalTopics.add(rec);
            calls.add("addJournalTopic:" + rec);
        }

        @Override public void addTopic(String topic) {
            topicsAdded.add(topic);
            calls.add("addTopic:" + topic);
        }

        // OpenMW dialogueextensions.cpp:160-190 @ f4bec41 (OpForceGreeting guards).
        @Override public boolean isEnabled(String id) {
            calls.add("isEnabled:" + id);
            return enabledIds.contains(lower(id));
        }

        @Override public boolean isActor(String id) {
            calls.add("isActor:" + id);
            return actorIds.contains(lower(id));
        }

        @Override public String getScript(String id) {
            calls.add("getScript:" + id);
            return scriptByActor.getOrDefault(lower(id), "");
        }

        @Override public boolean scriptHasVar(String script, String name) {
            calls.add("scriptHasVar:" + script + ":" + name);
            return varsByScript.getOrDefault(lower(script), Set.of()).contains(lower(name));
        }

        @Override public boolean playerIsWerewolf() {
            calls.add("playerIsWerewolf");
            return false;
        }

        @Override public void startDialogue(String id) {
            dialoguesStarted.add(id);
            calls.add("startDialogue:" + id);
        }

        // OpenMW dialogueextensions.cpp:201-239 @ f4bec41 (reputation opcodes).
        @Override public int getReputation(String id) {
            return reputations.getOrDefault(lower(id), 0);
        }

        @Override public void setReputation(String id, int value) {
            reputations.put(lower(id), value);
        }

        // OpenMW dialogueextensions.cpp:241-253 @ f4bec41 (OpSameFaction).
        // Pinned inert: no player faction-membership state exists today.
        @Override public String getPrimaryFaction(String id) {
            primaryFactionQueries.add(id);
            calls.add("getPrimaryFaction:" + id);
            return primaryFactions.getOrDefault(lower(id), "");
        }

        @Override public boolean playerInFaction(String factionId) {
            lastPlayerInFactionArg = factionId;
            calls.add("playerInFaction:" + factionId);
            return false;
        }
    }

    /** Fixture NPC record; reputation/factionId seed the mirror maps. */
    private static EsmNpc npcRecord(String id, int reputation, String factionId) {
        EsmNpc npc = new EsmNpc();
        npc.id = id;
        npc.reputation = reputation;
        npc.factionId = factionId;
        return npc;
    }

    private static MirrorBridge seededBridge(EsmNpc... npcs) {
        MirrorBridge bridge = new MirrorBridge();
        for (EsmNpc npc : npcs) {
            bridge.reputations.put(lower(npc.id), npc.reputation);
            bridge.primaryFactions.put(lower(npc.id), npc.factionId);
        }
        return bridge;
    }

    /** Standard pair: speaker Aldred (rep 40) and explicit target OtherNpc (rep 10). */
    private static MirrorBridge standardBridge() {
        return seededBridge(
            npcRecord("Aldred", 40, "House Redoran"),
            npcRecord("OtherNpc", 10, "Imperial Legion"));
    }

    private static DialogueExtensions.FillDialogue journalRow(String id, int[] indexes, boolean[] isName) {
        DialogueExtensions.FillDialogue row = new DialogueExtensions.FillDialogue(true, id);
        for (int i = 0; i < indexes.length; i++) {
            row.journalIndexes.add(indexes[i]);
            row.journalIsName.add(isName[i]);
        }
        return row;
    }

    private static DialogueExtensions.FillDialogue topicRow(String id, String... infoIds) {
        DialogueExtensions.FillDialogue row = new DialogueExtensions.FillDialogue(false, id);
        row.knownInfoIds.addAll(List.of(infoIds));
        return row;
    }

    private static ExtensionOpcodeTestSupport.FakeContext contextFor(String target) {
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        context.target = target;
        return context;
    }

    // ---- VM-level fixture (pattern: DialogueScriptRunnerTest:29-152) ----

    private static final class FakeWorld implements InterpreterContextImpl.World {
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

    /** Dialogue compiler context: host shape with canDeclareLocals=false. */
    private static final class DialogueContext implements CompilerContext {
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

    private static final class RecordingSink implements DialogueScripts.Sink {
        @Override public void journal(String questId, int stage) { }
        @Override public void modDisposition(int delta) { }
        @Override public void setDisposition(int value) { }
        @Override public void addItem(String itemId, int count) { }
        @Override public void removeItem(String itemId, int count) { }
        @Override public void setGlobal(String name, float value) { }
        @Override public boolean isGlobal(String name) { return false; }
    }

    private record VmFixture(FakeWorld world, MwGlobalsStore globals,
                             DialogueScriptRunner runner, MirrorBridge bridge) {
    }

    /**
     * Headless runner mirroring DialogueScriptRunnerTest.fixture()
     * (:135-152): real host + runner over the mirror bridge, speaker
     * "Aldred" registered scriptless so BNAM implicit-target opcodes
     * resolve to Aldred. OpenMW: dialoguemanagerimp.cpp:199-269
     * @ f4bec41 (compile fresh, run to completion).
     */
    private static VmFixture vmFixture(MirrorBridge bridge) {
        EsmFile esm = new EsmFile();
        FakeWorld world = new FakeWorld();
        MwGlobalsStore globals =
            new MwGlobalsStore(Map.of("score", 0.0f), Map.of("score", 'l'));
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.dialogue = bridge;
        MwScriptHost host = MwScriptHost.create(esm, globals, callbacks, world, null, null, null);
        DialogueContext context = new DialogueContext();
        context.host = host;
        context.esm = esm;
        context.globals = globals;
        context.world = world;
        DialogueScriptRunner runner = new DialogueScriptRunner(host, world, context);
        world.register(new Object(), "Aldred", null);
        return new VmFixture(world, globals, runner, bridge);
    }

    // ---- VM level: real BNAM through DialogueScriptRunner ----

    @Test
    void modReputationBnamAddsToSpeakerReputation() {
        // OpenMW dialogueextensions.cpp:201-213 @ f4bec41:
        // setReputation(getReputation() + value) on the implicit target.
        MirrorBridge bridge = standardBridge();
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("ModReputation 5\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(45, bridge.getReputation("Aldred"));
        assertEquals(10, bridge.getReputation("OtherNpc"));
    }

    @Test
    void setReputationBnamStoresLiteralValue() {
        // OpenMW dialogueextensions.cpp:215-227 @ f4bec41: literal store.
        MirrorBridge bridge = standardBridge();
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("SetReputation 99\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(99, bridge.getReputation("Aldred"));
        assertEquals(10, bridge.getReputation("OtherNpc"));
    }

    @Test
    void getReputationBnamStoresSpeakerValueInGlobal() {
        // OpenMW dialogueextensions.cpp:229-239 @ f4bec41: push of the
        // implicit target reputation (seeded 40 from the EsmNpc record).
        MirrorBridge bridge = standardBridge();
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("set score to GetReputation\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(40, f.globals().getInt("score"));
    }

    @Test
    void forceGreetingBnamStartsDialogueOnceForEnabledActor() {
        // OpenMW dialogueextensions.cpp:160-190 @ f4bec41: enabled actor
        // passes every guard; scriptless speaker consults no script var,
        // playerIsWerewolf is false, dialogue starts exactly once.
        MirrorBridge bridge = standardBridge();
        bridge.enabledIds.add("aldred");
        bridge.actorIds.add("aldred");
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("ForceGreeting\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(List.of("Aldred"), bridge.dialoguesStarted);
        assertEquals(List.of(
            "isEnabled:Aldred", "isActor:Aldred", "getScript:Aldred",
            "playerIsWerewolf", "startDialogue:Aldred"), bridge.calls);
    }

    @Test
    void fillJournalBnamWalksBridgeRowsInOrder() {
        // OpenMW dialogueextensions.cpp:85-116 @ f4bec41: journal row
        // skips the QS_Name entry; topic row adds per-info journal
        // topics then exactly one manager addTopic.
        MirrorBridge bridge = standardBridge();
        bridge.dialogues.add(journalRow("quest1", new int[] {0, 1, 2}, new boolean[] {true, false, false}));
        bridge.dialogues.add(topicRow("topicA", "infoA1", "infoA2"));
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("FillJournal\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(List.of("quest1|player|1", "quest1|player|2"), bridge.journalEntries);
        assertEquals(List.of("topicA|infoA1|player", "topicA|infoA2|player"), bridge.journalTopics);
        assertEquals(List.of("topicA"), bridge.topicsAdded);
    }

    @Test
    void sameFactionBnamPushesZeroAndQueriesSpeakerFaction() {
        // OpenMW dialogueextensions.cpp:241-253 @ f4bec41: pushes
        // playerInFaction(primaryFaction(speaker)). Membership is
        // unwired (inert false), so the push is 0; the queried faction
        // argument is the truthful half pinned here.
        MirrorBridge bridge = standardBridge();
        VmFixture f = vmFixture(bridge);

        DialogueScripts.Result result =
            f.runner().run("set score to SameFaction\n", "Aldred", new RecordingSink());

        assertEquals(1, result.executed);
        assertEquals(0, f.globals().getInt("score"));
        assertEquals(List.of("Aldred"), bridge.primaryFactionQueries);
        assertEquals("House Redoran", bridge.lastPlayerInFactionArg);
    }

    // ---- Direct opcode level (ExtensionOpcodeTestSupport.runtime) ----

    @Test
    void modReputationImplicitAndExplicitResolveDistinctTargets() {
        // OpenMW dialogueextensions.cpp:201-213 @ f4bec41, install pairs
        // :327-337 (implicit+explicit). Implicit: ctx target only, value
        // pushed. Explicit: popped string-index names the target first
        // (stack bottom..top: value, string index 0).
        MirrorBridge bridge = standardBridge();
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime implicit = ExtensionOpcodeTestSupport.runtime(context);
        implicit.push(5);
        new DialogueExtensions.OpModReputation(false, bridge).execute(implicit);
        assertEquals(45, bridge.getReputation("Aldred"));
        assertEquals(10, bridge.getReputation("OtherNpc"));
        assertEquals(0, implicit.getStackSize());

        MwRuntime explicit = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        explicit.push(7);
        explicit.push(0);
        new DialogueExtensions.OpModReputation(true, bridge).execute(explicit);
        assertEquals(45, bridge.getReputation("Aldred"));
        assertEquals(17, bridge.getReputation("OtherNpc"));
        assertEquals(0, explicit.getStackSize());
    }

    @Test
    void setReputationStoresLiteralImplicitAndExplicit() {
        // OpenMW dialogueextensions.cpp:215-227 @ f4bec41: literal store,
        // no read of the current value.
        MirrorBridge bridge = standardBridge();
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime implicit = ExtensionOpcodeTestSupport.runtime(context);
        implicit.push(99);
        new DialogueExtensions.OpSetReputation(false, bridge).execute(implicit);
        assertEquals(99, bridge.getReputation("Aldred"));
        assertEquals(10, bridge.getReputation("OtherNpc"));
        assertEquals(0, implicit.getStackSize());

        MwRuntime explicit = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        explicit.push(3);
        explicit.push(0);
        new DialogueExtensions.OpSetReputation(true, bridge).execute(explicit);
        assertEquals(99, bridge.getReputation("Aldred"));
        assertEquals(3, bridge.getReputation("OtherNpc"));
        assertEquals(0, explicit.getStackSize());
    }

    @Test
    void getReputationPushesStoredImplicitAndExplicit() {
        // OpenMW dialogueextensions.cpp:229-239 @ f4bec41: push of the
        // resolved target reputation; explicit pops the string index.
        MirrorBridge bridge = standardBridge();
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime implicit = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpGetReputation(false, bridge).execute(implicit);
        assertEquals(1, implicit.getStackSize());
        assertEquals(40, implicit.get(0).intValue);

        MwRuntime explicit = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        explicit.push(0);
        new DialogueExtensions.OpGetReputation(true, bridge).execute(explicit);
        assertEquals(1, explicit.getStackSize());
        assertEquals(10, explicit.get(0).intValue);
    }

    @Test
    void sameFactionQueriesResolvedPrimaryFactionAndPushesInertZero() {
        // OpenMW dialogueextensions.cpp:241-253 @ f4bec41: pushes
        // playerInFaction(getPrimaryFaction(resolved target)). Only the
        // truthful half is pinned: the resolved target's primary
        // faction reaches playerInFaction, which stays inert false
        // (no player faction-membership state exists; not faked here).
        MirrorBridge bridge = standardBridge();
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime implicit = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpSameFaction(false, bridge).execute(implicit);
        assertEquals(1, implicit.getStackSize());
        assertEquals(0, implicit.get(0).intValue);
        assertEquals(List.of("Aldred"), bridge.primaryFactionQueries);
        assertEquals("House Redoran", bridge.lastPlayerInFactionArg);

        MwRuntime explicit = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        explicit.push(0);
        new DialogueExtensions.OpSameFaction(true, bridge).execute(explicit);
        assertEquals(1, explicit.getStackSize());
        assertEquals(0, explicit.get(0).intValue);
        assertEquals(List.of("Aldred", "OtherNpc"), bridge.primaryFactionQueries);
        assertEquals("Imperial Legion", bridge.lastPlayerInFactionArg);
    }

    @Test
    void forceGreetingStopsSilentlyWhenDisabledAndReportsWhenNonActor() {
        // OpenMW dialogueextensions.cpp:160-190 @ f4bec41: disabled
        // returns silently before the actor check (:168-169); non-actor
        // reports via the context and returns (:171-177).
        MirrorBridge bridge = standardBridge();
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime disabled = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpForceGreeting(false, bridge).execute(disabled);
        assertEquals(List.of("isEnabled:Aldred"), bridge.calls);
        assertTrue(bridge.dialoguesStarted.isEmpty());
        assertTrue(context.reports.isEmpty());

        bridge.calls.clear();
        bridge.enabledIds.add("aldred");
        MwRuntime nonActor = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpForceGreeting(false, bridge).execute(nonActor);
        assertEquals(List.of("isEnabled:Aldred", "isActor:Aldred"), bridge.calls);
        assertTrue(bridge.dialoguesStarted.isEmpty());
        assertEquals(1, context.reports.size());
        assertEquals("Warning: \"forcegreeting\" command works only for actors.",
            context.reports.get(0));
    }

    @Test
    void forceGreetingStartsDialogueAfterGuardSequence() {
        // OpenMW dialogueextensions.cpp:179-188 @ f4bec41: script var
        // allowwerewolfforcegreeting is consulted only when getScript
        // is nonempty; playerIsWerewolf stays false (no werewolf state
        // exists); dialogue then starts exactly once.
        MirrorBridge bridge = standardBridge();
        bridge.enabledIds.add("aldred");
        bridge.actorIds.add("aldred");
        bridge.scriptByActor.put("aldred", "aldredscript");
        bridge.varsByScript.put("aldredscript", Set.of("allowwerewolfforcegreeting"));
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime withVar = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpForceGreeting(false, bridge).execute(withVar);
        assertEquals(List.of("Aldred"), bridge.dialoguesStarted);
        assertEquals(List.of(
            "isEnabled:Aldred", "isActor:Aldred", "getScript:Aldred",
            "scriptHasVar:aldredscript:allowwerewolfforcegreeting",
            "playerIsWerewolf", "startDialogue:Aldred"), bridge.calls);

        // Scriptless target: scriptHasVar is never consulted.
        bridge.calls.clear();
        bridge.dialoguesStarted.clear();
        bridge.scriptByActor.clear();
        MwRuntime scriptless = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpForceGreeting(false, bridge).execute(scriptless);
        assertEquals(List.of("Aldred"), bridge.dialoguesStarted);
        assertEquals(List.of(
            "isEnabled:Aldred", "isActor:Aldred", "getScript:Aldred",
            "playerIsWerewolf", "startDialogue:Aldred"), bridge.calls);
    }

    @Test
    void forceGreetingExplicitResolvesPoppedTarget() {
        // OpenMW dialogueextensions.cpp:160-190 + install :327-328
        // @ f4bec41: explicit form pops the string-index target first.
        MirrorBridge bridge = standardBridge();
        bridge.enabledIds.add("othernpc");
        bridge.actorIds.add("othernpc");
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime explicit = ExtensionOpcodeTestSupport.runtime(context, "OtherNpc");
        explicit.push(0);
        new DialogueExtensions.OpForceGreeting(true, bridge).execute(explicit);

        assertEquals(List.of("OtherNpc"), bridge.dialoguesStarted);
        assertEquals(0, explicit.getStackSize());
    }

    @Test
    void fillJournalDirectOpcodeSkipsNameRowsAndAddsTopicsInRowOrder() {
        // OpenMW dialogueextensions.cpp:85-116 @ f4bec41: store-order
        // rows; journal rows skip QS_Name (:102); topic rows call
        // addTopic per info then exactly one dialogueManager addTopic
        // after the inner loop (:110-112); playerPtr fetched once.
        MirrorBridge bridge = standardBridge();
        bridge.dialogues.add(journalRow("quest1", new int[] {0, 1, 2}, new boolean[] {true, false, false}));
        bridge.dialogues.add(topicRow("topicA", "infoA1", "infoA2"));
        bridge.dialogues.add(journalRow("quest2", new int[] {5}, new boolean[] {false}));
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpFillJournal(bridge).execute(runtime);

        assertEquals(0, runtime.getStackSize());
        assertEquals(List.of(
            "addJournalEntry:quest1|player|1",
            "addJournalEntry:quest1|player|2",
            "addJournalTopic:topicA|infoA1|player",
            "addJournalTopic:topicA|infoA2|player",
            "addTopic:topicA",
            "addJournalEntry:quest2|player|5"), bridge.calls);
        assertEquals(List.of("quest1|player|1", "quest1|player|2", "quest2|player|5"),
            bridge.journalEntries);
        assertEquals(List.of("topicA"), bridge.topicsAdded);
    }

    @Test
    void fillJournalTopicRowWithoutInfosStillAddsTopicOnce() {
        // OpenMW dialogueextensions.cpp:106-113 @ f4bec41: the manager
        // addTopic sits after the inner loop, so an info-less topic row
        // still adds its topic exactly once (and no journal topics).
        MirrorBridge bridge = standardBridge();
        bridge.dialogues.add(topicRow("topicEmpty"));
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("Aldred");

        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context);
        new DialogueExtensions.OpFillJournal(bridge).execute(runtime);

        assertEquals(List.of("addTopic:topicEmpty"), bridge.calls);
        assertTrue(bridge.journalTopics.isEmpty());
        assertTrue(bridge.journalEntries.isEmpty());
    }
}
