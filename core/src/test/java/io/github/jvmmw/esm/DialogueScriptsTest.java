package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Synthetic BNAM result scripts run through DialogueScripts. */
class DialogueScriptsTest {
    private static final class RecordingSink implements DialogueScripts.Sink {
        final List<String> journals = new ArrayList<>();
        final List<Integer> modDispositions = new ArrayList<>();
        final List<Integer> setDispositions = new ArrayList<>();
        final List<String> adds = new ArrayList<>();
        final List<String> removes = new ArrayList<>();
        final Map<String, Float> setGlobals = new LinkedHashMap<>();
        final Set<String> knownGlobals = new HashSet<>();

        RecordingSink(String... globals) {
            for (String global : globals) {
                knownGlobals.add(global.toLowerCase(Locale.ROOT));
            }
        }

        @Override
        public void journal(String questId, int stage) {
            journals.add(questId + ":" + stage);
        }

        @Override
        public void modDisposition(int delta) {
            modDispositions.add(delta);
        }

        @Override
        public void setDisposition(int value) {
            setDispositions.add(value);
        }

        @Override
        public void addItem(String itemId, int count) {
            adds.add(itemId + ":" + count);
        }

        @Override
        public void removeItem(String itemId, int count) {
            removes.add(itemId + ":" + count);
        }

        @Override
        public void setGlobal(String name, float value) {
            setGlobals.put(name, value);
        }

        @Override
        public boolean isGlobal(String name) {
            return knownGlobals.contains(name.toLowerCase(Locale.ROOT));
        }

        final List<String> addedTopics = new ArrayList<>();
        boolean goodbyeCalled;

        @Override
        public void goodbye() {
            goodbyeCalled = true;
        }

        @Override
        public void addTopic(String topic) {
            addedTopics.add(topic);
        }

        boolean untouched() {
            return journals.isEmpty() && modDispositions.isEmpty()
                && setDispositions.isEmpty() && adds.isEmpty()
                && removes.isEmpty() && setGlobals.isEmpty()
                && addedTopics.isEmpty() && !goodbyeCalled;
        }
    }

    @Test
    void journalForwardOnlyIsAppSideNotExecutor() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal X 10\nJournal X 5", "Sul-Matuul", sink);
        assertEquals(2, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertEquals(List.of("X:10", "X:5"), sink.journals);
    }

    @Test
    void goodbyeAndAddTopicReachSink() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "AddTopic \"my papers\"\nGoodbye", "Sellus Gravius", sink);
        assertEquals(2, result.executed);
        assertEquals(List.of("my papers"), sink.addedTopics);
        assertTrue(sink.goodbyeCalled);
    }

    @Test
    void quotedQuestIdWithSpaces() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal \"My Quest\" 30", "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(List.of("My Quest:30"), sink.journals);
    }

    @Test
    void modDispositionUntargetedAndSpeakerTargeted() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "ModDisposition 15\n"
                + "Sul-Matuul->ModDisposition 5\n"
                + "\"Sul-Matuul\"->ModDisposition -3",
            "Sul-Matuul", sink);
        assertEquals(3, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(List.of(15, 5, -3), sink.modDispositions);
    }

    @Test
    void modDispositionOtherTargetIgnored() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "\"Other Guy\"->ModDisposition 15", "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(1, result.ignored);
        assertTrue(sink.modDispositions.isEmpty());
    }

    @Test
    void playerTargetedDispositionIgnored() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Player->ModDisposition 15", "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(1, result.ignored);
        assertTrue(sink.modDispositions.isEmpty());
    }

    @Test
    void setDispositionSpeakerQuotedTarget() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "\"Sul-Matuul\"->SetDisposition 50", "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(List.of(50), sink.setDispositions);
    }

    @Test
    void playerAddRemoveItemQuotedAndBare() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Player->AddItem \"Gold_001\" 500\n"
                + "Player-> RemoveItem \"bk_talostreason\" 1\n"
                + "Player->AddItem dagger 2",
            "Sul-Matuul", sink);
        assertEquals(3, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(List.of("Gold_001:500", "dagger:2"), sink.adds);
        assertEquals(List.of("bk_talostreason:1"), sink.removes);
    }

    @Test
    void untargetedAddItemIgnored() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "AddItem \"Gold_001\" 500", "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(1, result.ignored);
        assertTrue(sink.adds.isEmpty());
    }

    @Test
    void missingCountDefaults1() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Player->AddItem \"Gold_001\"", "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(List.of("Gold_001:1"), sink.adds);
    }

    @Test
    void setGlobalKnownVsUnknownName() {
        RecordingSink sink = new RecordingSink("myvar");
        DialogueScripts.Result result = DialogueScripts.run(
            "Set myvar to 2.5\n"
                + "Set unknownvar to 1\n"
                + "Set myvar 3",
            "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(2, result.ignored);
        assertEquals(2.5f, sink.setGlobals.get("myvar"));
        assertEquals(1, sink.setGlobals.size());
    }

    @Test
    void flowStopsScript() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal A 10\n"
                + "Choice \"Yes.\" 1 \"No.\" 2\n"
                + "Journal B 20\n"
                + "ModDisposition 5",
            "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertEquals(List.of("A:10"), sink.journals);
        assertTrue(sink.modDispositions.isEmpty());
        assertEquals(2, result.pendingChoices.size());
        assertEquals("Yes.", result.pendingChoices.get(0).text);
        assertEquals(1, result.pendingChoices.get(0).id);
        assertEquals("No.", result.pendingChoices.get(1).text);
        assertEquals(2, result.pendingChoices.get(1).id);
        assertEquals(2, result.remainingLines.size());
        assertEquals("Journal B 20", result.remainingLines.get(0));
        assertEquals("ModDisposition 5", result.remainingLines.get(1));
    }

    @Test
    void ifLineStopsToo() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal A 10\n"
                + "if ( Choice == 1 )\n"
                + "Journal B 20\n"
                + "endif",
            "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(3, result.skippedFlow);
        assertEquals(List.of("A:10"), sink.journals);
    }

    @Test
    void commentsAndBlankLinesNotCounted() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "\n  \n; a comment\nJournal X 10\n"
                + "   ; indented comment\n\nModDisposition 5\n",
            "Sul-Matuul", sink);
        assertEquals(2, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertEquals(List.of("X:10"), sink.journals);
        assertEquals(List.of(5), sink.modDispositions);
    }

    @Test
    void caseInsensitivity() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "JOURNAL X 10\n"
                + "moddisposition 5\n"
                + "PLAYER->ADDITEM \"Gold_001\" 2",
            "Sul-Matuul", sink);
        assertEquals(3, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(List.of("X:10"), sink.journals);
        assertEquals(List.of(5), sink.modDispositions);
        assertEquals(List.of("Gold_001:2"), sink.adds);
    }

    @Test
    void malformedJournalIgnored() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Journal X\nJournal Y notanumber\nJournal Z 30",
            "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(2, result.ignored);
        assertEquals(List.of("Z:30"), sink.journals);
    }

    @Test
    void emptyScriptZeroed() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "", "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertTrue(sink.untouched());
    }

    @Test
    void nullScriptZeroed() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            null, "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(0, result.ignored);
        assertEquals(0, result.skippedFlow);
        assertTrue(sink.untouched());
    }

    @Test
    void resumeYesBranchRunsJournal() {
        RecordingSink sink = new RecordingSink();
        List<String> lines = List.of(
            "if ( Choice == 1 )",
            "Journal QuestX 50",
            "elseif ( Choice == 2 )",
            "Journal QuestX 60",
            "endif",
            "ModDisposition 5");
        DialogueScripts.Result result = DialogueScripts.resume(
            lines, 1, "Sul-Matuul", sink);
        assertEquals(List.of("QuestX:50"), sink.journals);
        assertEquals(List.of(5), sink.modDispositions);
        assertEquals(2, result.executed);
        assertEquals(1, result.skippedFlow);
        assertTrue(result.pendingChoices.isEmpty());
        assertTrue(result.remainingLines.isEmpty());
    }

    @Test
    void resumeNoBranch() {
        RecordingSink sink = new RecordingSink();
        List<String> lines = List.of(
            "if ( Choice == 1 )",
            "Journal QuestX 50",
            "elseif ( Choice == 2 )",
            "Journal QuestX 60",
            "endif",
            "ModDisposition 5");
        DialogueScripts.Result result = DialogueScripts.resume(
            lines, 2, "Sul-Matuul", sink);
        assertEquals(List.of("QuestX:60"), sink.journals);
        assertEquals(List.of(5), sink.modDispositions);
        assertEquals(2, result.executed);
        assertEquals(1, result.skippedFlow);
    }

    @Test
    void resumeElseBranch() {
        RecordingSink sink = new RecordingSink();
        List<String> lines = List.of(
            "if ( Choice == 1 )",
            "ModDisposition 10",
            "else",
            "ModDisposition -3",
            "endif");
        DialogueScripts.Result result = DialogueScripts.resume(
            lines, 2, "Sul-Matuul", sink);
        assertTrue(sink.setDispositions.isEmpty());
        assertEquals(List.of(-3), sink.modDispositions);
        assertEquals(1, result.executed);
        assertEquals(1, result.skippedFlow);
    }

    @Test
    void resumeUnsupportedConditionStops() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.resume(
            List.of("if ( SomeVar == 1 )", "Journal A 10"),
            1, "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(2, result.skippedFlow);
        assertTrue(sink.untouched());
        assertTrue(result.pendingChoices.isEmpty());
    }

    @Test
    void runPausesAtChoiceEvenWithFollowingIfs() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Choice \"Yes.\" 1 \"No.\" 2\n"
                + "if ( Choice == 1 )\n"
                + "Journal A 10\n"
                + "elseif ( Choice == 2 )\n"
                + "Journal B 20\n"
                + "endif",
            "Sul-Matuul", sink);
        assertEquals(0, result.executed);
        assertEquals(0, result.skippedFlow);
        assertEquals(2, result.pendingChoices.size());
        assertEquals("Yes.", result.pendingChoices.get(0).text);
        assertEquals(1, result.pendingChoices.get(0).id);
        assertEquals("No.", result.pendingChoices.get(1).text);
        assertEquals(2, result.pendingChoices.get(1).id);
        assertTrue(sink.untouched());
        assertEquals("if ( Choice == 1 )", result.remainingLines.get(0));
        assertEquals(5, result.remainingLines.size());
    }

    @Test
    void choiceInsideInactiveBranchDoesNotPause() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.resume(
            List.of(
                "if ( Choice == 2 )",
                "Choice \"Yes.\" 1 \"No.\" 2",
                "endif",
                "ModDisposition 7"),
            1, "Sul-Matuul", sink);
        assertTrue(result.pendingChoices.isEmpty());
        assertTrue(result.remainingLines.isEmpty());
        assertEquals(List.of(7), sink.modDispositions);
        assertEquals(1, result.executed);
        assertTrue(result.skippedFlow >= 1);
    }

    @Test
    void malformedChoiceFallsBackToSkippedFlow() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.run(
            "Choice \"OnlyText\"", "Sul-Matuul", sink);
        assertTrue(result.pendingChoices.isEmpty());
        assertTrue(result.remainingLines.isEmpty());
        assertEquals(1, result.skippedFlow);
        assertEquals(0, result.executed);
        assertTrue(sink.untouched());
    }

    @Test
    void secondChoicePausesAgain() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result result = DialogueScripts.resume(
            List.of(
                "Journal A 10",
                "Choice \"Yes.\" 1 \"No.\" 2",
                "Journal B 20"),
            1, "Sul-Matuul", sink);
        assertEquals(1, result.executed);
        assertEquals(List.of("A:10"), sink.journals);
        assertEquals(2, result.pendingChoices.size());
        assertEquals("Yes.", result.pendingChoices.get(0).text);
        assertEquals(1, result.pendingChoices.get(0).id);
        assertEquals("No.", result.pendingChoices.get(1).text);
        assertEquals(2, result.pendingChoices.get(1).id);
        assertEquals(List.of("Journal B 20"), result.remainingLines);
    }

    @Test
    void resumeNullOrEmptyZeroed() {
        RecordingSink sink = new RecordingSink();
        DialogueScripts.Result nullResult = DialogueScripts.resume(
            null, 1, "Sul-Matuul", sink);
        assertEquals(0, nullResult.executed);
        assertEquals(0, nullResult.ignored);
        assertEquals(0, nullResult.skippedFlow);
        assertTrue(nullResult.pendingChoices.isEmpty());
        assertTrue(nullResult.remainingLines.isEmpty());
        DialogueScripts.Result emptyResult = DialogueScripts.resume(
            List.of(), 1, "Sul-Matuul", sink);
        assertEquals(0, emptyResult.executed);
        assertEquals(0, emptyResult.skippedFlow);
        assertTrue(sink.untouched());
    }
}
