package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DialogueJournal/DialogueQuest/DialogueTopic against hand-built
 * dials (journalimp.cpp, quest.cpp, topic.cpp, journalentry.cpp
 * @ f4bec41). Journal indices ride the DATA union word, carried
 * by EsmDialInfo.disposition (loadinfo.hpp:41-45).
 */
class DialogueJournalTest {
    private static final DialogueDefines.Context ALDRED = new DialogueDefines.Context() {
        @Override
        public String getActorName() {
            return "Aldred";
        }
    };

    private static EsmDialInfo info(String id, String response, int unionWord, int questStatus) {
        EsmDialInfo info = new EsmDialInfo();
        info.id = id;
        info.response = response;
        info.disposition = unionWord;
        info.questStatus = questStatus;
        return info;
    }

    private static EsmDial dial(String id, int type, EsmDialInfo... infos) {
        EsmDial dial = new EsmDial();
        dial.id = id;
        dial.type = type;
        dial.infos.addAll(List.of(infos));
        return dial;
    }

    private static Map<String, EsmDial> dials() {
        Map<String, EsmDial> dials = new LinkedHashMap<>();
        dials.put("testquest", dial("TestQuest", EsmDial.TYPE_JOURNAL,
            info("started", "Started.", 0, EsmDialInfo.QS_NONE),
            info("progress", "Progress %name.", 1, EsmDialInfo.QS_NONE),
            info("done", "Done.", 2, EsmDialInfo.QS_FINISHED),
            info("again", "Again.", 3, EsmDialInfo.QS_RESTART),
            info("blank", "", 4, EsmDialInfo.QS_NONE),
            info("neginfo", "Negative.", -1, EsmDialInfo.QS_NONE),
            info("nameinfo", "Test Quest", -1, EsmDialInfo.QS_NAME)));
        dials.put("testquest2", dial("TestQuest2", EsmDial.TYPE_JOURNAL,
            info("started2", "Started two.", 0, EsmDialInfo.QS_NONE),
            info("done2", "Done two.", 2, EsmDialInfo.QS_FINISHED),
            info("nameinfo2", "Test Quest", -1, EsmDialInfo.QS_NAME)));
        dials.put("emptyquest", dial("EmptyQuest", EsmDial.TYPE_JOURNAL,
            info("lone", "Lone.", 0, EsmDialInfo.QS_NONE)));
        dials.put("about balmora", dial("About Balmora", EsmDial.TYPE_TOPIC,
            info("tbalmora", "Balmora for %name.", 0, EsmDialInfo.QS_NONE),
            info("tmarket", "The market.", 0, EsmDialInfo.QS_NONE)));
        return dials;
    }

    private static final class Fixture {
        final Map<String, EsmDial> dials = dials();
        final List<String> messages = new ArrayList<>();
        final DialogueJournal journal = new DialogueJournal(dials, messages::add, () -> 10, () -> 3, () -> 15);
    }

    @Test
    void stampsTextAndAdvancesIndex() {
        // journalimp.cpp:96-115: stamped entry appended, stage 1.
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 1, ALDRED);
        assertEquals(1, f.journal.getJournalIndex("testquest"));
        assertEquals(1, f.journal.getEntries().size());
        DialogueJournalEntry.StampedJournalEntry entry = f.journal.getEntries().get(0);
        assertEquals("testquest", entry.topic);
        assertEquals("progress", entry.infoId);
        assertEquals("Progress Aldred.", entry.getText());
        assertEquals(10, entry.day);
        assertEquals(3, entry.month);
        assertEquals(15, entry.dayOfMonth);
        assertEquals("", entry.actorName);
        assertEquals(List.of("#{sJournalEntry}"), f.messages);
        DialogueQuest quest = f.journal.getQuestOrNull("testquest");
        assertEquals(1, quest.size());
        assertEquals("progress", quest.get(0).infoId);
        assertFalse(quest.isFinished());
    }

    @Test
    void duplicateAddEntryBumpsIndexWithMessageButDoesNotAppend() {
        // journalimp.cpp:85-94: heard entry returns early; only a
        // higher pending index re-messages via setJournalIndex.
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 1, ALDRED);
        f.journal.addEntry("testquest", 1, ALDRED);
        assertEquals(1, f.journal.getEntries().size());
        assertEquals(1, f.messages.size());
        f.journal.setJournalIndex("testquest", 0);
        f.journal.addEntry("testquest", 1, ALDRED);
        assertEquals(1, f.journal.getJournalIndex("testquest"));
        assertEquals(1, f.journal.getEntries().size());
        assertEquals(2, f.messages.size());
    }

    @Test
    void lowerIndexNewEntryStillAppends() {
        // The dedup key is (topic, infoId), not the stage number:
        // a lower-index new entry still appends its text while the
        // quest index stays at the higher stage (quest.cpp:83-87
        // advances upward only).
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 2, ALDRED);
        f.journal.addEntry("testquest", 1, ALDRED);
        assertEquals(2, f.journal.getEntries().size());
        assertEquals(2, f.journal.getJournalIndex("testquest"));
        assertTrue(f.journal.getQuestOrNull("testquest").isFinished());
        assertEquals(2, f.journal.getQuestOrNull("testquest").size());
    }

    @Test
    void restartRestartsOtherFinishedSameNameQuests() {
        // journalimp.cpp:99-108: a QS_Restart return un-finishes
        // every finished quest sharing the name ("Test Quest").
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 2, ALDRED);
        f.journal.addEntry("testquest2", 2, ALDRED);
        assertTrue(f.journal.getQuestOrNull("testquest").isFinished());
        assertTrue(f.journal.getQuestOrNull("testquest2").isFinished());
        f.journal.addEntry("testquest", 3, ALDRED);
        assertFalse(f.journal.getQuestOrNull("testquest").isFinished());
        assertFalse(f.journal.getQuestOrNull("testquest2").isFinished());
        assertEquals(3, f.journal.getEntries().size());
        assertEquals(3, f.messages.size());
    }

    @Test
    void blankTextEntryAdvancesQuestWithoutJournalAppendOrMessage() {
        // journalimp.cpp:110-115: empty text is not shown in the
        // journal, but the quest entry and index still landed.
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 4, ALDRED);
        assertEquals(4, f.journal.getJournalIndex("testquest"));
        assertTrue(f.journal.getEntries().isEmpty());
        assertTrue(f.messages.isEmpty());
        assertEquals(1, f.journal.getQuestOrNull("testquest").size());
        assertEquals("blank", f.journal.getQuestOrNull("testquest").get(0).infoId);
    }

    @Test
    void unknownJournalIndexThrows() {
        // journalentry.cpp:87-99: no INFO carries index 99.
        Fixture f = new Fixture();
        assertThrows(IllegalStateException.class, () -> f.journal.addEntry("testquest", 99, ALDRED));
        assertThrows(IllegalStateException.class,
            () -> DialogueJournalEntry.idFromIndex(f.dials, "testquest", 99));
        assertThrows(IllegalStateException.class,
            () -> DialogueJournalEntry.idFromIndex(f.dials, "missing", 0));
    }

    @Test
    void questAddEntryUnknownOrNegativeIndexThrows() {
        // quest.cpp:77-78: unknown info, or union word -1, throws.
        Fixture f = new Fixture();
        DialogueQuest quest = f.journal.getOrStartQuest("testquest");
        assertThrows(IllegalStateException.class,
            () -> quest.addEntry(new DialogueJournalEntry("testquest", "bogus", "x", "")));
        assertThrows(IllegalStateException.class,
            () -> quest.addEntry(new DialogueJournalEntry("testquest", "neginfo", "Negative.", "")));
    }

    @Test
    void questNameComesFromFirstNameInfo() {
        // quest.cpp:35-45.
        Fixture f = new Fixture();
        assertEquals("Test Quest", f.journal.getOrStartQuest("testquest").getName());
        f.journal.addEntry("emptyquest", 0, ALDRED);
        assertEquals("", f.journal.getQuestOrNull("emptyquest").getName());
    }

    @Test
    void addTopicDefinesDedupsAndRemoveLastIsCaseSensitive() {
        // topic.cpp:17-31 dedup; journalimp.cpp:125-142 topic
        // recording and erase-on-empty. The actor-name compare in
        // removeLastAddedResponse is std::string equality (exact).
        Fixture f = new Fixture();
        f.journal.addTopic("about balmora", "tbalmora", "Aldred", ALDRED);
        f.journal.addTopic("about balmora", "tbalmora", "Aldred", ALDRED);
        DialogueTopic topic = f.journal.getTopics().get("about balmora");
        assertEquals(1, topic.size());
        assertEquals("Balmora for Aldred.", topic.get(0).text);
        assertEquals("Aldred", topic.get(0).actorName);
        f.journal.removeLastAddedTopicResponse("about balmora", "aldred");
        assertEquals(1, f.journal.getTopics().get("about balmora").size());
        f.journal.removeLastAddedTopicResponse("about balmora", "Aldred");
        assertFalse(f.journal.getTopics().containsKey("about balmora"));
    }

    @Test
    void topicMismatchThrowsButInsertEntryAllowsDuplicates() {
        // topic.cpp:19-20 mismatch throw vs :33-36 unchecked insert.
        Fixture f = new Fixture();
        DialogueTopic topic = new DialogueTopic(f.dials, "about balmora");
        assertEquals("about balmora", topic.getTopic());
        assertEquals("About Balmora", topic.getName());
        DialogueJournalEntry foreign =
            new DialogueJournalEntry(f.dials, "testquest", "started", ALDRED);
        assertThrows(IllegalStateException.class, () -> topic.addEntry(foreign));
        DialogueJournalEntry own =
            new DialogueJournalEntry(f.dials, "about balmora", "tmarket", ALDRED);
        topic.insertEntry(own);
        topic.insertEntry(own);
        assertEquals(2, topic.size());
        DialogueTopic empty = new DialogueTopic();
        assertEquals("", empty.getTopic());
        assertEquals("", empty.getName());
        assertEquals(0, empty.size());
    }

    @Test
    void isThereAndIndexDefaults() {
        // journalimp.cpp:56-70 existence probe; :144-152 index 0
        // for a quest that was never started.
        Fixture f = new Fixture();
        assertTrue(f.journal.isThere("testquest"));
        assertTrue(f.journal.isThere("testquest", "progress"));
        assertFalse(f.journal.isThere("testquest", "nope"));
        assertFalse(f.journal.isThere("missing"));
        assertFalse(f.journal.isThere("missing", "progress"));
        assertEquals(0, f.journal.getJournalIndex("testquest"));
        assertNull(f.journal.getQuestOrNull("testquest"));
    }

    @Test
    void countSavedGameRecordsArithmetic() {
        // journalimp.cpp:154-167: quests + sum(quest entries) +
        // journal entries + sum(topic entries). Here after one
        // quest entry and one topic entry: 1 + 1 + 1 + 1 = 4.
        Fixture f = new Fixture();
        f.journal.addEntry("testquest", 1, ALDRED);
        f.journal.addTopic("about balmora", "tbalmora", "Aldred", ALDRED);
        assertEquals(4, f.journal.countSavedGameRecords());
        f.journal.clear();
        assertEquals(0, f.journal.countSavedGameRecords());
        assertTrue(f.journal.getEntries().isEmpty());
        assertTrue(f.journal.getQuests().isEmpty());
        assertTrue(f.journal.getTopics().isEmpty());
        assertEquals(0, f.journal.getJournalIndex("testquest"));
    }

    @Test
    void entryCtorUnknownInfoOrTopicThrows() {
        // journalentry.cpp:42: unknown info ID for the topic.
        Fixture f = new Fixture();
        assertThrows(IllegalStateException.class,
            () -> new DialogueJournalEntry(f.dials, "about balmora", "nope", ALDRED));
        assertThrows(IllegalStateException.class,
            () -> new DialogueJournalEntry(f.dials, "missing", "nope", ALDRED));
    }
}
