package io.github.jvmmw.esm;

import io.github.jvmmw.ui.PersuasionScreen;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DialogueManager conversation flow (dialoguemanagerimp.cpp
 * @ f4bec41) against fake actor/journal/persuasion seams. Result
 * scripts run through the real DialogueScripts subset.
 */
class DialogueManagerTest {
    private static final class FakeConditions implements DialogueFilter.Conditions {
        int derived = 50;
        boolean detected;
        int bounty;
        boolean creature;
        String id = "Aldred";
        Map<String, EsmDial> dials = Map.of();
        @Override public boolean isCreature() { return creature; }
        @Override public String actorId() { return id; }
        @Override public int derivedDisposition() { return derived; }
        @Override public boolean detected() { return detected; }
        @Override public int playerBounty() { return bounty; }
        @Override public EsmDial findDialogue(String id) { return dials.get(id); }
    }

    private static final class FakeActor implements DialogueManager.ActorState {
        int base = 50;
        boolean dead;
        boolean talked;
        boolean npc = true;
        String id = "Aldred";
        int derivedMinusCharm;
        final FakeConditions conditions = new FakeConditions();
        @Override public String actorId() { return id; }
        @Override public boolean isNpc() { return npc; }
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
        @Override public boolean hasJournalEntry(String topicId, String infoId) {
            return entries.contains(topicId + "|" + infoId);
        }
        @Override public void addTopic(String topicId, String infoId) {
            entries.add(topicId + "|" + infoId);
            added.add(topicId + "|" + infoId);
        }
        @Override public void removeLastAddedTopicResponse(String topicId, String actorName) { }
    }

    private static final class RecordingSink implements DialogueManager.ResponseSink {
        final List<String> titles = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        @Override public void addResponse(String title, String text, boolean needMargin) {
            titles.add(title);
            texts.add(text);
        }
    }

    private static final class FakePersuasion implements DialogueManager.PersuasionStats {
        PersuasionRules.Result result = new PersuasionRules.Result(true, 7, 3, 55, 45);
        final List<Integer> goldTransfers = new ArrayList<>();
        int flee = -1;
        int fight = -1;
        Boolean skillSuccess;
        @Override public PersuasionRules.Result persuade(PersuasionRules.Type type, int roll) { return result; }
        @Override public void setAiSettings(int flee, int fight) { this.flee = flee; this.fight = fight; }
        @Override public void skillUsageSucceeded(boolean success) { skillSuccess = success; }
        @Override public void transferGold(int gold) { goldTransfers.add(gold); }
        @Override public int playerGold() { return 500; }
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
            map.put(dial.id.toLowerCase(java.util.Locale.ROOT), dial);
        }
        return map;
    }

    private static DialogueManager manager(Map<String, EsmDial> dials, FakeJournal journal,
                                           FakePersuasion persuasion) {
        Map<String, String> gmsts = Map.of(
            "sServiceRefusal", "Service Refusal",
            "sBribeSuccess", "Your bribe is appreciated");
        return new DialogueManager(dials, new FactionReactionStore(Map.of()),
            null, null, null, gmsts::get, null, null, journal, persuasion,
            () -> 0, () -> true, null);
    }

    private static EsmDial greetingDial(String response) {
        return dial("Greeting", EsmDial.TYPE_GREETING, info("greetingInfo", response));
    }

    // Creature actor per filter.cpp:84 (type != NPC) and the
    // dialoguemanagerimp.cpp isNpc guards: the integrator must flip
    // both ActorState.isNpc and Conditions.isCreature together.
    private static FakeActor creatureActor(String id) {
        FakeActor actor = new FakeActor();
        actor.npc = false;
        actor.id = id;
        actor.conditions.creature = true;
        actor.conditions.id = id;
        return actor;
    }

    private static EsmDial greetingDial(String id, String response, String actor, int disposition) {
        EsmDialInfo info = info(id, response);
        info.actor = actor;
        info.disposition = disposition;
        return dial("Greeting", EsmDial.TYPE_GREETING, info);
    }

    @Test
    void greetingResponseLearnsOnlyMentionedTopic() {
        // addTopicsFromText (:117-126): topics named in the reply and
        // known to this actor become player-known; others do not.
        EsmDialInfo stuffInfo = info("stuffInfo", "Stuff answer");
        stuffInfo.actor = "Aldred";
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Tell me about stuff please"),
            dial("stuff", EsmDial.TYPE_TOPIC, stuffInfo),
            dial("other", EsmDial.TYPE_TOPIC, info("otherInfo", "Other answer")));
        FakeActor actor = new FakeActor();
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));
        assertEquals("Tell me about stuff please", sink.texts.get(0));
        assertTrue(manager.knowsTopic("stuff"));
        assertFalse(manager.knowsTopic("other"));
        assertEquals(List.of("stuff"), manager.availableTopics());
        // Actor-specific answer and not yet journaled: Specific = 1.
        assertEquals(1, manager.topicFlag("stuff"));
        assertEquals(0, manager.topicFlag("other"));
    }

    @Test
    void exhaustedClearsWhenAnswerLeadsToUnknownTopic() {
        // Unexhaustion pass (:377-395).
        FakeJournal journal = new FakeJournal();
        journal.entries.add("stuff|stuffInfo");
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("stuff", EsmDial.TYPE_TOPIC, info("stuffInfo", "Ask @other#")),
            dial("other", EsmDial.TYPE_TOPIC, info("otherInfo", "Other answer")));
        DialogueManager manager = manager(dials, journal, new FakePersuasion());
        manager.addTopic("stuff");
        assertTrue(manager.startDialogue(new FakeActor(), new RecordingSink()));
        manager.availableTopics();
        assertEquals(0, manager.topicFlag("stuff"));
    }

    @Test
    void exhaustedStaysWhenLeadTopicAlreadyKnown() {
        FakeJournal journal = new FakeJournal();
        journal.entries.add("stuff|stuffInfo");
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("stuff", EsmDial.TYPE_TOPIC, info("stuffInfo", "Ask @other#")),
            dial("other", EsmDial.TYPE_TOPIC, info("otherInfo", "Other answer")));
        DialogueManager manager = manager(dials, journal, new FakePersuasion());
        manager.addTopic("stuff");
        manager.addTopic("other");
        assertTrue(manager.startDialogue(new FakeActor(), new RecordingSink()));
        manager.availableTopics();
        assertEquals(2, manager.topicFlag("stuff"));
    }

    @Test
    void choiceFlowReSearchesSecondResponseAndRunsItsScript() {
        // questionAnswered (:464-509): follow-up INFO text comes from
        // a fresh Choice-filtered search, then its script runs.
        EsmDialInfo followOne = info("followOne", "You picked one");
        followOne.conditions.add(choiceCondition(1));
        followOne.resultScript = "ModDisposition 5";
        EsmDialInfo followTwo = info("followTwo", "You picked two");
        followTwo.conditions.add(choiceCondition(2));
        EsmDialInfo first = info("first", "Pick one");
        first.resultScript = "Choice \"One\" 1 \"Two\" 2";
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("topic1", EsmDial.TYPE_TOPIC, followOne, followTwo, first));
        FakeActor actor = new FakeActor();
        FakeJournal journal = new FakeJournal();
        DialogueManager manager = manager(dials, journal, new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));

        manager.keywordSelected("topic1", sink);
        assertEquals("Pick one", sink.texts.get(1));
        assertTrue(manager.inChoice());
        assertEquals(2, manager.choices().size());
        assertEquals("One", manager.choices().get(0).text());
        assertEquals(2, manager.choices().get(1).id());

        // Topics stay unclickable during a choice (:426).
        manager.keywordSelected("topic1", sink);
        assertEquals(2, sink.texts.size());

        manager.questionAnswered(1, sink);
        assertEquals("You picked one", sink.texts.get(2));
        assertEquals(55, actor.base);
        assertTrue(journal.added.contains("topic1|followOne"));
        assertFalse(manager.inChoice());
        assertTrue(manager.choices().isEmpty());
    }

    private static EsmDialCondition choiceCondition(int value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = 50;
        condition.comparison = '0';
        condition.value = value;
        return condition;
    }

    @Test
    void goodbyeCommitClampsToDerivedMinusCharmRange() {
        // (:441-462): sync original = current = 50, barter +60
        // permanent -> current 110. With zero = 20 the committed
        // base clamps to min(50+60, 100-20) = 80.
        Map<String, EsmDial> dials = dialMap(greetingDial("Hello"));
        FakeActor actor = new FakeActor();
        actor.derivedMinusCharm = 20;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        assertTrue(manager.startDialogue(actor, new RecordingSink()));
        manager.updateOriginalDisposition();
        manager.applyBarterDispositionChange(60);
        assertEquals(60, manager.getPermanentDispositionChange());
        manager.goodbyeSelected();
        assertEquals(80, actor.base);
        assertEquals(0, manager.getCurrentDisposition());
        assertEquals(0, manager.getPermanentDispositionChange());
    }

    @Test
    void goodbyeCommitClampsNegativeEnd() {
        // Sync at 10, barter -50 permanent -> original+perm = -40;
        // zero = 30 clamps the low end to -30.
        Map<String, EsmDial> dials = dialMap(greetingDial("Hello"));
        FakeActor actor = new FakeActor();
        actor.base = 10;
        actor.derivedMinusCharm = 30;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        assertTrue(manager.startDialogue(actor, new RecordingSink()));
        manager.updateOriginalDisposition();
        manager.applyBarterDispositionChange(-50);
        manager.goodbyeSelected();
        assertEquals(-30, actor.base);
    }

    @Test
    void goodbyeWithoutChangesLeavesBaseAlone() {
        Map<String, EsmDial> dials = dialMap(greetingDial("Hello"));
        FakeActor actor = new FakeActor();
        actor.base = 40;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        assertTrue(manager.startDialogue(actor, new RecordingSink()));
        manager.updateOriginalDisposition();
        manager.goodbyeSelected();
        assertEquals(40, actor.base);
    }

    @Test
    void serviceRefusalUsesInvertedDisposition() {
        // checkServiceRefused (:595-623): inverted filter over the
        // "Service Refusal" dialogue, GMST title sServiceRefusal.
        EsmDialInfo refusalInfo = info("refusalInfo", "No service for you");
        refusalInfo.disposition = 80;
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("Service Refusal", EsmDial.TYPE_TOPIC, refusalInfo));
        FakeActor actor = new FakeActor();
        actor.conditions.derived = 30;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));
        assertTrue(manager.checkServiceRefused(sink, DialogueManager.ServiceType.BARTER));
        assertEquals("Service Refusal", sink.titles.get(1));
        assertEquals("No service for you", sink.texts.get(1));
        actor.conditions.derived = 90;
        assertFalse(manager.checkServiceRefused(sink, DialogueManager.ServiceType.BARTER));
        assertEquals(2, sink.texts.size());
    }

    @Test
    void deadActorRefusesDialogue() {
        // startDialogue (:146-148).
        Map<String, EsmDial> dials = dialMap(greetingDial("Hello"));
        FakeActor actor = new FakeActor();
        actor.dead = true;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertFalse(manager.startDialogue(actor, sink));
        assertTrue(sink.texts.isEmpty());
    }

    @Test
    void greetingTextPassesThroughDefines() {
        // fixDefinesDialog applied to the greeting (:185).
        Map<String, EsmDial> dials = dialMap(greetingDial("%Name greets you"));
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(new FakeActor(), sink));
        assertEquals("Aldred greets you", sink.texts.get(0));
    }

    @Test
    void detectedConditionSkipsUndetectedGreeting() {
        // Greeting 1's generic Detected==0 INFO ("Who's there?" with
        // a Goodbye script) sits ahead of actor-specific greetings
        // in file order. With the player detected (awarenessCheck,
        // filter.cpp:660-662) the specific greeting must win and the
        // conversation must not open in goodbye state; undetected,
        // the generic INFO fires exactly as written.
        EsmDialInfo undetected = info("undetectedInfo", "Who's there?");
        undetected.resultScript = "Goodbye";
        EsmDialCondition detectedCond = new EsmDialCondition();
        detectedCond.function = 48; // Function_Detected
        detectedCond.comparison = '0';
        detectedCond.value = 0;
        undetected.conditions.add(detectedCond);
        EsmDialInfo specific = info("specificInfo", "I am %Name.");
        specific.actor = "Aldred";
        Map<String, EsmDial> dials = dialMap(
            dial("Greeting 1", EsmDial.TYPE_GREETING, undetected, specific));

        FakeActor seen = new FakeActor();
        seen.conditions.detected = true;
        DialogueManager seenManager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink seenSink = new RecordingSink();
        assertTrue(seenManager.startDialogue(seen, seenSink));
        assertEquals(List.of("I am Aldred."), seenSink.texts);
        assertFalse(seenManager.isGoodbye());

        FakeActor unseen = new FakeActor();
        unseen.conditions.detected = false;
        DialogueManager unseenManager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink unseenSink = new RecordingSink();
        assertTrue(unseenManager.startDialogue(unseen, unseenSink));
        assertEquals(List.of("Who's there?"), unseenSink.texts);
        assertTrue(unseenManager.isGoodbye());
    }

    @Test
    void persuadeAppliesTempPermAiAndBribeGold() {
        // persuade (:533-581): temp 7 / perm 3 from the fake result,
        // AI settings returned as data, bribe 10 moves on success,
        // result topic executes with its GMST title.
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("Bribe Success", EsmDial.TYPE_PERSUASION, info("bribeInfo", "Pleasure doing business")));
        FakeActor actor = new FakeActor();
        FakePersuasion persuasion = new FakePersuasion();
        DialogueManager manager = manager(dials, new FakeJournal(), persuasion);
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));
        manager.updateOriginalDisposition();
        manager.persuade(PersuasionScreen.Action.BRIBE_10, sink);
        assertEquals(57, actor.base);
        assertEquals(3, manager.getPermanentDispositionChange());
        assertEquals(List.of(10), persuasion.goldTransfers);
        assertEquals(55, persuasion.flee);
        assertEquals(45, persuasion.fight);
        assertEquals(Boolean.TRUE, persuasion.skillSuccess);
        assertEquals("Your bribe is appreciated", sink.titles.get(1));
        assertEquals("Pleasure doing business", sink.texts.get(1));
    }

    // PayFine callback order (miscextensions.cpp:1398-1421 @ f4bec41):
    // [setBounty0, confiscate, recordCrimeId, drawNothing]; the thief
    // variant drops confiscate and draw.
    private static final class RecordingCrime implements
            io.github.jvmmw.mwscript.MiscExtensions.Callbacks {
        final List<String> order = new ArrayList<>();
        @Override public void setPlayerBounty(int value) { order.add("setBounty" + value); }
        @Override public void confiscateStolenItems() { order.add("confiscate"); }
        @Override public void recordCrimeId() { order.add("recordCrimeId"); }
        @Override public void setPlayerDrawStateNothing() { order.add("drawNothing"); }
    }

    @Test
    void payFineOpcodeOrder() {
        RecordingCrime callbacks = new RecordingCrime();
        new io.github.jvmmw.mwscript.MiscExtensions.OpPayFine(callbacks)
            .execute(new io.github.jvmmw.mwscript.MwRuntime());
        assertEquals(List.of("setBounty0", "confiscate", "recordCrimeId", "drawNothing"),
            callbacks.order);

        RecordingCrime thief = new RecordingCrime();
        new io.github.jvmmw.mwscript.MiscExtensions.OpPayFineThief(thief)
            .execute(new io.github.jvmmw.mwscript.MwRuntime());
        assertEquals(List.of("setBounty0", "recordCrimeId"), thief.order);
    }

    // Dialogue crime globals (worldimp.cpp:3445-3472 @ f4bec41),
    // written on startDialogue through the injected suppliers.
    @Test
    void crimeGlobalsWrittenOnDialogueStart() {
        Map<String, Float> globals = new LinkedHashMap<>();
        DialogueManager manager = manager(
            dialMap(greetingDial("Hello")), new FakeJournal(), new FakePersuasion());
        manager.setCrimeGlobals(() -> 1000, () -> 500, globals::put);
        assertTrue(manager.startDialogue(new FakeActor(), new RecordingSink()));
        assertEquals(Map.of(
            "pchascrimegold", 0f,
            "pchasgolddiscount", 1f,
            "crimegolddiscount", 500f,
            "crimegoldturnin", 900f,
            "pchasturnin", 0f), globals);

        Map<String, Float> zero = new LinkedHashMap<>();
        DialogueManager manager2 = manager(
            dialMap(greetingDial("Hello")), new FakeJournal(), new FakePersuasion());
        manager2.setCrimeGlobals(() -> 0, () -> 0, zero::put);
        assertTrue(manager2.startDialogue(new FakeActor(), new RecordingSink()));
        assertEquals(Map.of(
            "pchascrimegold", 1f,
            "pchasgolddiscount", 1f,
            "crimegolddiscount", 0f,
            "crimegoldturnin", 0f,
            "pchasturnin", 1f), zero);
    }

    @Test
    void conditionsPlayerBountyFeedsFilter() {
        FakeConditions conditions = new FakeConditions();
        conditions.bounty = 250;
        assertEquals(250, conditions.playerBounty());
    }

    @Test
    void restoreKnownTopicsFiltersToExistingDials() {
        // OpenMW readRecord (dialoguemanagerimp.cpp:694-696): only
        // topics still in the store come back.
        DialogueManager restored = manager(
            dialMap(dial("Stuff", EsmDial.TYPE_TOPIC, info("i1", "x"))),
            new FakeJournal(), new FakePersuasion());
        restored.restoreKnownTopics(List.of("stuff", "nope", "STUFF"));
        assertTrue(restored.knowsTopic("stuff"));
        assertFalse(restored.knowsTopic("nope"));
        assertEquals(Set.of("stuff"), restored.knownTopics());
    }

    @Test
    void knownTopicsReflectAddTopic() {
        DialogueManager learned = manager(dialMap(), new FakeJournal(), new FakePersuasion());
        learned.addTopic("Meyena");
        assertEquals(Set.of("meyena"), learned.knownTopics());
    }

    // Creature greeting selection (filter.cpp:92-96, :101-102,
    // :221-222 @ f4bec41): a creature matches only INFO rows naming
    // its own id, and the disposition gate always passes.
    // Hand table, creature derived 0: generic (no actor) rejected;
    // own-id row with disposition 90 accepted (an NPC at derived 0
    // would fail 0 >= 90). First match wins after the rejection.
    @Test
    void creatureGreetingPicksActorSpecificInfoPastGenericAndDisposition() {
        EsmDialInfo generic = info("genericInfo", "Generic hello");
        EsmDialInfo own = info("ownInfo", "Creature hello");
        own.actor = "Talker";
        own.disposition = 90;
        Map<String, EsmDial> dials = dialMap(
            dial("Greeting", EsmDial.TYPE_GREETING, generic, own));
        FakeActor actor = creatureActor("Talker");
        actor.conditions.derived = 0;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertTrue(manager.startDialogue(actor, sink));
        assertEquals(List.of("Creature hello"), sink.texts);
        assertTrue(actor.talked);
        assertEquals("Greeting", manager.getLastTopic());
    }

    @Test
    void creatureWithoutActorSpecificGreetingGetsNoResponse() {
        // filter.cpp:92-96: with only a generic greeting row the
        // search finds nothing and startDialogue returns false
        // (dialoguemanagerimp.cpp:196 @ f4bec41).
        Map<String, EsmDial> dials = dialMap(greetingDial("Generic hello"));
        FakeActor actor = creatureActor("Talker");
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        RecordingSink sink = new RecordingSink();
        assertFalse(manager.startDialogue(actor, sink));
        assertTrue(sink.texts.isEmpty());
        assertFalse(actor.talked);
    }

    // Creature disposition never swings (dialoguemanagerimp.cpp:130,
    // :444, :585 @ f4bec41 NPC guards). Hand table against the NPC
    // control goodbyeCommitClampsToDerivedMinusCharmRange (base 50,
    // +60 permanent barter, zero 20 -> committed 80): the same
    // inputs on a creature leave base 50 and the triple at zero.
    @Test
    void creatureDispositionNeverSwings() {
        Map<String, EsmDial> dials = dialMap(
            greetingDial("ownInfo", "Creature hello", "Talker", 0));
        FakeActor actor = creatureActor("Talker");
        actor.derivedMinusCharm = 20;
        DialogueManager manager = manager(dials, new FakeJournal(), new FakePersuasion());
        assertTrue(manager.startDialogue(actor, new RecordingSink()));
        manager.updateOriginalDisposition();
        manager.applyBarterDispositionChange(60);
        assertEquals(0, manager.getCurrentDisposition());
        assertEquals(0, manager.getPermanentDispositionChange());
        assertEquals(50, actor.base);
        manager.goodbyeSelected();
        assertEquals(50, actor.base);
    }

    // Derived disposition reads -1 (bar hidden) for a creature
    // (mwgui/dialogue.cpp:792 @ f4bec41; the calc itself is
    // NPC-only, mechanicsmanagerimp.cpp:486-489), while an NPC
    // conversation still reports the live conditions value.
    @Test
    void creatureDerivedDispositionHiddenWhileNpcShows() {
        Map<String, EsmDial> dials = dialMap(greetingDial("Hello"));
        DialogueManager npcManager = manager(dials, new FakeJournal(), new FakePersuasion());
        assertTrue(npcManager.startDialogue(new FakeActor(), new RecordingSink()));
        assertEquals(50, npcManager.derivedDisposition());

        Map<String, EsmDial> creatureDials = dialMap(
            greetingDial("ownInfo", "Creature hello", "Talker", 0));
        FakeActor creature = creatureActor("Talker");
        creature.conditions.derived = 50;
        DialogueManager creatureManager = manager(
            creatureDials, new FakeJournal(), new FakePersuasion());
        assertTrue(creatureManager.startDialogue(creature, new RecordingSink()));
        assertEquals(-1, creatureManager.derivedDisposition());
    }

    // Service refusal for creatures runs the same Filter::list
    // gates upstream (filter.cpp:747-749 @ f4bec41): testActor
    // first, then testDisposition. Hand table, info disposition
    // 80, creature derived 95: a generic refusal row (no actor)
    // is rejected by testActor (:92-96) before disposition is
    // consulted, so no refusal shows; an own-id refusal row
    // passes testActor and the creature disposition branch
    // (:221-222) accepts it even though the inverted NPC gate
    // would fail at 95 (95 < 80 is false, see
    // serviceRefusalUsesInvertedDisposition).
    @Test
    void creatureServiceRefusalNeedsOwnIdRowThenIgnoresGate() {
        EsmDialInfo genericRefusal = info("refusalInfo", "No service for you");
        genericRefusal.disposition = 80;
        Map<String, EsmDial> genericDials = dialMap(
            greetingDial("ownInfo", "Creature hello", "Talker", 0),
            dial("Service Refusal", EsmDial.TYPE_TOPIC, genericRefusal));
        FakeActor genericActor = creatureActor("Talker");
        genericActor.conditions.derived = 95;
        DialogueManager genericManager = manager(
            genericDials, new FakeJournal(), new FakePersuasion());
        RecordingSink genericSink = new RecordingSink();
        assertTrue(genericManager.startDialogue(genericActor, genericSink));
        assertFalse(genericManager.checkServiceRefused(
            genericSink, DialogueManager.ServiceType.BARTER));
        assertEquals(1, genericSink.texts.size());

        EsmDialInfo ownRefusal = info("refusalInfo", "No service for you");
        ownRefusal.actor = "Talker";
        ownRefusal.disposition = 80;
        Map<String, EsmDial> ownDials = dialMap(
            greetingDial("ownInfo", "Creature hello", "Talker", 0),
            dial("Service Refusal", EsmDial.TYPE_TOPIC, ownRefusal));
        FakeActor ownActor = creatureActor("Talker");
        ownActor.conditions.derived = 95;
        DialogueManager ownManager = manager(
            ownDials, new FakeJournal(), new FakePersuasion());
        RecordingSink ownSink = new RecordingSink();
        assertTrue(ownManager.startDialogue(ownActor, ownSink));
        assertTrue(ownManager.checkServiceRefused(
            ownSink, DialogueManager.ServiceType.BARTER));
        assertEquals("Service Refusal", ownSink.titles.get(1));
        assertEquals("No service for you", ownSink.texts.get(1));
    }
}
