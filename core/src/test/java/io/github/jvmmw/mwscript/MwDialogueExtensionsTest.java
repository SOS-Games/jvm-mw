package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dialogue keywords/ids from extensions0.cpp:159-181 and opcodes.hpp:160-185 @ f4bec41. */
class MwDialogueExtensionsTest {

    private static final class FakeDialogue implements DialogueExtensions.Callbacks {
        final Map<String, Integer> journal = new HashMap<>();
        final List<String> choices = new ArrayList<>();
        int reputation = 40;
        boolean throwOnAdd;

        @Override public void addJournalEntry(String quest, String actorId, int index) {
            if (throwOnAdd) {
                throw new RuntimeException("no such index");
            }
            journal.put(quest, index);
        }
        @Override public int getJournalIndex(String quest) {
            return journal.getOrDefault(quest, 0);
        }
        @Override public void setJournalIndex(String quest, int index) {
            journal.put(quest, index);
        }
        @Override public void addChoice(String question, int choice) {
            choices.add(question + "=" + choice);
        }
        @Override public int getReputation(String id) { return reputation; }
        @Override public void setReputation(String id, int value) { reputation = value; }
    }

    private static DialogueExtensions.Keyword keyword(String name) {
        for (DialogueExtensions.Keyword keyword : DialogueExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("cl", keyword("journal").args);
        assertEquals(0x2000133, keyword("journal").code);
        assertEquals(0x200030b, keyword("journal").codeExplicit);
        assertEquals("j/SlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSlSl", keyword("choice").args);
        assertEquals(0x2000a, keyword("choice").code);
        assertEquals(-1, keyword("choice").codeExplicit);
        assertEquals("ccX", keyword("getfactionreaction").args);
        assertEquals(16, DialogueExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        DialogueExtensions.installOpcodes(segment5, segment3);
        assertEquals(22, segment5.size());
        assertEquals(1, segment3.size());
        assertTrue(segment3.containsKey(DialogueExtensions.OPCODE_CHOICE));
    }

    @Test
    void journalFallsBackToSetIndexWhenAddThrows() {
        // dialogueextensions.cpp:44-52: addEntry throws -> setJournalIndex when current < index.
        // Current index 0 (absent), script index 10 -> journal ends at 10.
        FakeDialogue fake = new FakeDialogue();
        fake.throwOnAdd = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "quest1");
        runtime.push(10);
        runtime.push(0);
        new DialogueExtensions.OpJournal(false, fake).execute(runtime);
        assertEquals(10, fake.getJournalIndex("quest1"));
    }

    @Test
    void choiceDefaultsMissingIdToOne() {
        // dialogueextensions.cpp:143-156: pairs of (question[, id]); a trailing question gets choice 1.
        // Stack (bottom..top): id for q1 is pushed before q1? Opcode pops question first, then its id,
        // so push order is: [id2=7, q2, id1=3, q1] with arg0=3 (q1, id1, q2; q2 has no id left).
        FakeDialogue fake = new FakeDialogue();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "q1", "q2");
        runtime.push(7);
        runtime.push(1);
        runtime.push(3);
        runtime.push(0);
        new DialogueExtensions.OpChoice(fake).execute(runtime, 3);
        assertEquals(List.of("q1=3", "q2=1"), fake.choices);
        assertEquals(1, runtime.getStackSize());
        assertEquals(7, runtime.get(0).intValue);
    }

    @Test
    void modReputationAddsToCurrent() {
        // dialogueextensions.cpp:211: setReputation(getReputation() + value) = 40 + 5 = 45.
        FakeDialogue fake = new FakeDialogue();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(5);
        new DialogueExtensions.OpModReputation(false, fake).execute(runtime);
        assertEquals(45, fake.reputation);
    }
}
