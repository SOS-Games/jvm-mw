package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.mwscript.DialogueScriptRunner;

/**
 * Slice A (batch-next8): fallback BNAM tier-1 — a Choice line emits
 * its options live and execution runs to completion; there is no
 * pause and no resume of the prior BNAM.
 *
 * <p>OpenMW: dialoguemanagerimp.cpp:464-509 @ f4bec41
 * (questionAnswered re-filters, clears choice state at :481-483,
 * then executeScript at :497 runs the follow-up INFO to completion),
 * dialoguemanagerimp.cpp:511-515 @ f4bec41 (addChoice appends and
 * sets in-choice; execution continues, no pause),
 * dialoguemanagerimp.cpp:253-269 @ f4bec41 (executeScript compiles
 * at :255 and runs the interpreter once at :262),
 * dialogueextensions.cpp:137-158 @ f4bec41 (OpChoice pops each
 * text/id pair, default id 1, into addChoice at :155, then the VM
 * continues to the next opcode).
 *
 * <p>Parent-owned wiring (NOT done in this file): in
 * DialogueScripts.java the choice arm only — delete the
 * remainingLines population (pre-edit :239-240) and change
 * {@code return result;} (pre-edit :250) to {@code break;}, updating
 * the stale comment (pre-edit :241-244) and Result javadoc
 * (pre-edit :77-80). pendingChoices population, the sink loop, the
 * malformed-Choice return, and the inactive-branch break are kept.
 * These tests are written against that post-parent-edit shape, so
 * A1, A2, B, and the C1 pre-answer timing fail against the pre-edit
 * pause behavior by design (they are the tier-1 discriminator).
 * The three existing-test rewrites named in the contract
 * (DialogueScriptsTest flowStopsScript,
 * runPausesAtChoiceEvenWithFollowingIfs, secondChoicePausesAgain)
 * are parent work and are not duplicated here.
 *
 * <p>Every production method exercised here exists today and is
 * called for real: DialogueScripts.run/resume,
 * DialogueScriptRunner.run (all-null fallback only — see the B
 * tests), and DialogueManager with a null scripts argument (the
 * DEFAULT_SCRIPTS fallback). No production API is invented; the
 * fakes below are test-local duplicates of the private nested
 * fakes in DialogueManagerTest because those originals are not
 * reusable from this file.
 *
 * <p>Deferred (not pinned here): deleting resume()/evaluateCondition
 * or the Result pendingChoices/remainingLines fields (later tier;
 * resume tests below pin current resume semantics only),
 * malformed-Choice all-or-nothing compile divergence, and whether
 * real ESM BNAM data relies on same-script Choice == branches.
 */
class DialogueScriptsTier1Test {

    // ---- DialogueScripts sink: ONE ordered events list plus raw choices ----

    private static final class RecordingSink implements DialogueScripts.Sink {
        final List<String> events = new ArrayList<>();
        final List<String> journals = new ArrayList<>();
        final List<Integer> modDispositions = new ArrayList<>();
        final List<DialogueScripts.Choice> choices = new ArrayList<>();

        @Override
        public void journal(String questId, int stage) {
            journals.add(questId + ":" + stage);
            events.add("journal:" + questId + ":" + stage);
        }

        @Override
        public void modDisposition(int delta) {
            modDispositions.add(delta);
            events.add("modDisp:" + delta);
        }

        @Override public void setDisposition(int value) { }
        @Override public void addItem(String itemId, int count) { }
        @Override public void removeItem(String itemId, int count) { }
        @Override public void setGlobal(String name, float value) { }
        @Override public boolean isGlobal(String name) { return false; }

        // OpenMW dialoguemanagerimp.cpp:511-515 @ f4bec41.
        @Override
        public void addChoice(String text, int choiceId) {
            choices.add(new DialogueScripts.Choice(text, choiceId));
            events.add("choice:" + text + ":" + choiceId);
        }
    }

    private static void assertPending(DialogueScripts.Result result,
                                      String... expectedTextId) {
        assertEquals(expectedTextId.length, result.pendingChoices.size());
        for (int i = 0; i < expectedTextId.length; i++) {
            String[] parts = expectedTextId[i].split(":", 2);
            assertEquals(parts[0], result.pendingChoices.get(i).text);
            assertEquals(Integer.parseInt(parts[1]),
                result.pendingChoices.get(i).id);
        }
    }

    private static void assertSinkChoices(RecordingSink sink,
                                          String... expectedTextId) {
        assertEquals(expectedTextId.length, sink.choices.size());
        for (int i = 0; i < expectedTextId.length; i++) {
            String[] parts = expectedTextId[i].split(":", 2);
            assertEquals(parts[0], sink.choices.get(i).text);
            assertEquals(Integer.parseInt(parts[1]),
                sink.choices.get(i).id);
        }
    }

    // OpenMW dialoguemanagerimp.cpp:464-509 @ f4bec41,
    // dialoguemanagerimp.cpp:511-515 @ f4bec41,
    // dialogueextensions.cpp:137-158 @ f4bec41.
    @Test
    void a1ChoiceDoesNotStopFollowingLines() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal A 10\n"
                + "Choice \"Yes.\" 1 \"No.\" 2\n"
                + "Journal B 20\n"
                + "ModDisposition 5",
            "Sul-Matuul", sink);
        assertEquals(List.of(
            "journal:A:10",
            "choice:Yes.:1",
            "choice:No.:2",
            "journal:B:20",
            "modDisp:5"), sink.events);
        assertEquals(3, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertPending(result, "Yes.:1", "No.:2");
        assertSinkChoices(sink, "Yes.:1", "No.:2");
        assertTrue(result.remainingLines.isEmpty());
    }

    // OpenMW dialoguemanagerimp.cpp:511-515 @ f4bec41,
    // dialogueextensions.cpp:137-158 @ f4bec41.
    @Test
    void a2SecondChoiceAlsoDoesNotStopScript() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Choice \"One\" 1\n"
                + "Journal A 10\n"
                + "Choice \"Two\" 2 \"Three\" 3\n"
                + "ModDisposition -3",
            "Sul-Matuul", sink);
        assertEquals(List.of(
            "choice:One:1",
            "journal:A:10",
            "choice:Two:2",
            "choice:Three:3",
            "modDisp:-3"), sink.events);
        assertEquals(2, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertPending(result, "One:1", "Two:2", "Three:3");
        assertSinkChoices(sink, "One:1", "Two:2", "Three:3");
        assertTrue(result.remainingLines.isEmpty());
    }

    // OpenMW dialoguemanagerimp.cpp:253-269 @ f4bec41: run() has no
    // Choice value, so a following if stops the fallback script
    // (DialogueScripts.java if arm, pre-edit :166-169: 1 + lines
    // after it). Documents that run() never evaluates same-BNAM
    // Choice == branches; the VM path has no such variable either
    // (dialoguemanagerimp.cpp:464-509 @ f4bec41).
    @Test
    void a3RunStopsAtIfAfterChoice() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Choice \"Yes.\" 1 \"No.\" 2\n"
                + "if ( Choice == 1 )\n"
                + "Journal A 10\n"
                + "endif",
            "Sul-Matuul", sink);
        assertSinkChoices(sink, "Yes.:1", "No.:2");
        assertEquals(0, result.executed);
        assertEquals(3, result.skippedFlow);
        assertTrue(sink.journals.isEmpty());
        assertPending(result, "Yes.:1", "No.:2");
        assertTrue(result.remainingLines.isEmpty());
    }

    // OpenMW dialoguemanagerimp.cpp:464-509 @ f4bec41: resume() is
    // the pre-tier fallback pause machinery (kept this tier); an
    // inactive-branch Choice emits nothing and does not stop the
    // lines after endif. Pins current resume semantics only.
    @Test
    void a4ResumeInactiveBranchChoiceDoesNotEmit() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.resume(
            List.of(
                "if ( Choice == 2 )",
                "Choice \"Yes.\" 1 \"No.\" 2",
                "endif",
                "ModDisposition 7"),
            1, "Sul-Matuul", sink);
        assertTrue(sink.choices.isEmpty());
        assertEquals(1, result.executed);
        assertEquals(1, result.skippedFlow);
        assertEquals(List.of(7), sink.modDispositions);
        assertTrue(result.pendingChoices.isEmpty());
        assertTrue(result.remainingLines.isEmpty());
    }

    // ---- B: DialogueScriptRunner null fallback (real production path) ----
    // OpenMW dialoguemanagerimp.cpp:253-269 @ f4bec41.
    // DialogueScriptRunner.run falls back to DialogueScripts.run
    // when host, world, or dialogue context is null; the fallback
    // calls the sink's addChoice directly (unlike the VM bridge
    // recordChoice -> pending). Only the all-null permutations are
    // pinned here: the non-null doubles in DialogueScriptRunnerTest
    // (FakeWorld/host/context fixture, package io.github.jvmmw.mwscript)
    // are package-private and are not reused or reinvented in this
    // esm-package file. The (null,world,null), (host,null,null),
    // and (host,world,null) permutations for a journal script are
    // already covered by DialogueScriptRunnerTest
    // nullHostOrWorldOrContextFallsBackToDialogueScripts.

    @Test
    void bNullRunnerFallbackMatchesA1() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result =
            new DialogueScriptRunner(null, null, null).run(
                "Journal A 10\n"
                    + "Choice \"Yes.\" 1 \"No.\" 2\n"
                    + "Journal B 20\n"
                    + "ModDisposition 5",
                "Sul-Matuul", sink);
        assertEquals(List.of(
            "journal:A:10",
            "choice:Yes.:1",
            "choice:No.:2",
            "journal:B:20",
            "modDisp:5"), sink.events);
        assertEquals(3, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertPending(result, "Yes.:1", "No.:2");
        assertSinkChoices(sink, "Yes.:1", "No.:2");
        assertTrue(result.remainingLines.isEmpty());
    }

    @Test
    void bNullRunnerFallbackAbbreviatedChoiceThenJournal() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result =
            new DialogueScriptRunner(null, null, null).run(
                "Choice \"One\" 1\nJournal A 10",
                "Sul-Matuul", sink);
        assertSinkChoices(sink, "One:1");
        assertEquals(List.of("A:10"), sink.journals);
        assertEquals(List.of("choice:One:1", "journal:A:10"), sink.events);
        assertEquals(1, result.executed);
        assertPending(result, "One:1");
        assertTrue(result.remainingLines.isEmpty());
    }

    // ---- C1: DialogueManager default fallback ----
    // Test-local duplicates of the DialogueManagerTest fakes
    // (private nested there; minimal copies, same shapes).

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
        @Override public boolean hasJournalEntry(String topicId, String infoId) {
            return entries.contains(topicId + "|" + infoId);
        }
        @Override public void addTopic(String topicId, String infoId) {
            entries.add(topicId + "|" + infoId);
            added.add(topicId + "|" + infoId);
        }
        @Override public void removeLastAddedTopicResponse(String topicId, String actorName) { }
    }

    private static final class RecordingResponseSink implements DialogueManager.ResponseSink {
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
            map.put(dial.id.toLowerCase(Locale.ROOT), dial);
        }
        return map;
    }

    private static DialogueManager manager(Map<String, EsmDial> dials, FakeJournal journal,
                                           FakePersuasion persuasion) {
        Map<String, String> gmsts = Map.of(
            "sServiceRefusal", "Service Refusal",
            "sBribeSuccess", "Your bribe is appreciated");
        // scripts == null installs DialogueManager.DEFAULT_SCRIPTS,
        // which delegates to DialogueScripts.run with this manager
        // as the Sink (addChoice / modDisposition live on it).
        return new DialogueManager(dials, new FactionReactionStore(Map.of()),
            null, null, null, gmsts::get, null, null, journal, persuasion,
            () -> 0, () -> true, null);
    }

    private static EsmDialCondition choiceCondition(int value) {
        EsmDialCondition condition = new EsmDialCondition();
        condition.function = 50;
        condition.comparison = '0';
        condition.value = value;
        return condition;
    }

    private static EsmDial greetingDial(String response) {
        return dial("Greeting", EsmDial.TYPE_GREETING, info("greetingInfo", response));
    }

    // OpenMW dialoguemanagerimp.cpp:464-509 @ f4bec41,
    // dialoguemanagerimp.cpp:511-515 @ f4bec41,
    // dialoguemanagerimp.cpp:253-269 @ f4bec41.
    // Tier-1 discriminator: the first BNAM is
    // Choice ... \n ModDisposition 5, so the +5 lands BEFORE the
    // answer (base 55 pre-answer; pre-fix pause left it at 50).
    // questionAnswered then re-searches with Choice == 1, shows
    // followOne, and runs its ModDisposition 5 exactly once more
    // (base 60; a double-apply of either script would show here).
    @Test
    void c1ManagerDefaultFallbackRunsPastChoicePreAnswer() {
        EsmDialInfo followOne = info("followOne", "You picked one");
        followOne.conditions.add(choiceCondition(1));
        followOne.resultScript = "ModDisposition 5";
        EsmDialInfo followTwo = info("followTwo", "You picked two");
        followTwo.conditions.add(choiceCondition(2));
        EsmDialInfo first = info("first", "Pick one");
        first.resultScript = "Choice \"One\" 1 \"Two\" 2\nModDisposition 5";
        Map<String, EsmDial> dials = dialMap(
            greetingDial("Hello"),
            dial("topic1", EsmDial.TYPE_TOPIC, followOne, followTwo, first));
        FakeActor actor = new FakeActor();
        FakeJournal journal = new FakeJournal();
        DialogueManager manager = manager(dials, journal, new FakePersuasion());
        RecordingResponseSink sink = new RecordingResponseSink();
        assertTrue(manager.startDialogue(actor, sink));

        manager.keywordSelected("topic1", sink);
        assertTrue(manager.inChoice());
        assertEquals(2, manager.choices().size());
        assertEquals("One", manager.choices().get(0).text());
        assertEquals(1, manager.choices().get(0).id());
        assertEquals("Two", manager.choices().get(1).text());
        assertEquals(2, manager.choices().get(1).id());
        // Pre-answer timing pin: tier-1 runs past Choice in the
        // SAME executeScript call, so base is already 55 here.
        assertEquals(55, actor.base);
        assertEquals(2, sink.texts.size());
        assertEquals("Pick one", sink.texts.get(1));

        manager.questionAnswered(1, sink);
        assertEquals("You picked one", sink.texts.get(sink.texts.size() - 1));
        assertEquals(60, actor.base);
        assertFalse(manager.inChoice());
        assertTrue(manager.choices().isEmpty());
        assertTrue(journal.added.contains("topic1|followOne"));
    }
}
