package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * The player's journal: quest stage entries, topic responses and
 * the quest index map. Literal port of the in-memory half of
 * OpenMW journalimp.cpp @ f4bec41 (types in journalimp.hpp).
 * {@code write} and {@code readRecord} (:169-256) stay SKIPPED:
 * Java has no ESM save writer or reader for the JOUR/QUES records.
 *
 * <p>Seams standing in for OpenMW globals: the dials map
 * (lowercase id keys) for the ESM store, the messageBox consumer
 * for the {@code #{sJournalEntry}} window message, and the three
 * date suppliers for the sDaysPassed/sMonth/sDay globals read by
 * StampedJournalEntry.makeFromQuest (journalentry.cpp:136-138).
 * A null defines context is the empty actor. The Lua quest
 * notifications inside DialogueQuest have no Java counterpart.
 */
public final class DialogueJournal {
    private final Map<String, EsmDial> dials;
    private final Consumer<String> messageBox;
    private final IntSupplier daysPassed;
    private final IntSupplier month;
    private final IntSupplier dayOfMonth;

    private final Map<String, DialogueQuest> quests = new LinkedHashMap<>();
    private final Map<String, DialogueTopic> topics = new LinkedHashMap<>();
    private final List<DialogueJournalEntry.StampedJournalEntry> journal = new ArrayList<>();

    public DialogueJournal(Map<String, EsmDial> dials, Consumer<String> messageBox,
                           IntSupplier daysPassed, IntSupplier month, IntSupplier dayOfMonth) {
        this.dials = dials;
        this.messageBox = messageBox != null ? messageBox : text -> {
        };
        this.daysPassed = daysPassed != null ? daysPassed : () -> 0;
        this.month = month != null ? month : () -> 0;
        this.dayOfMonth = dayOfMonth != null ? dayOfMonth : () -> 0;
    }

    // OpenMW journalimp.cpp:21-29 @ f4bec41.
    public DialogueQuest getOrStartQuest(String id) {
        String key = lower(id);
        DialogueQuest quest = quests.get(key);
        if (quest == null) {
            quest = new DialogueQuest(dials, key);
            quests.put(key, quest);
        }
        return quest;
    }

    // OpenMW journalimp.cpp:31-40 @ f4bec41.
    public DialogueQuest getQuestOrNull(String id) {
        return quests.get(lower(id));
    }

    // OpenMW journalimp.cpp:42-54 @ f4bec41.
    private DialogueTopic getTopic(String id) {
        String key = lower(id);
        DialogueTopic topic = topics.get(key);
        if (topic == null) {
            topic = new DialogueTopic(dials, key);
            topics.put(key, topic);
        }
        return topic;
    }

    // OpenMW journalimp.cpp:56-70 @ f4bec41. A null or empty
    // infoId is the empty RefId default: the dialogue existing is
    // enough.
    public boolean isThere(String topicId, String infoId) {
        EsmDial dial = dials == null ? null : dials.get(lower(topicId));
        if (dial != null) {
            if (infoId == null || infoId.isEmpty()) {
                return true;
            }
            for (EsmDialInfo info : dial.infos) {
                if (ciEqual(info.id, infoId)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isThere(String topicId) {
        return isThere(topicId, null);
    }

    // OpenMW journalimp.cpp:74-79 @ f4bec41.
    public void clear() {
        journal.clear();
        quests.clear();
        topics.clear();
    }

    // OpenMW journalimp.cpp:81-116 @ f4bec41. The actor arrives as
    // its defines context (null = no actor); the entry's actor
    // name stays empty exactly as upstream.
    public void addEntry(String id, int index, DialogueDefines.Context definesContext) {
        // bail out if we already have heard this...
        String infoId = DialogueJournalEntry.idFromIndex(dials, id, index);
        for (DialogueJournalEntry.StampedJournalEntry entry : journal) {
            if (ciEqual(entry.topic, id) && ciEqual(entry.infoId, infoId)) {
                if (getJournalIndex(id) < index) {
                    setJournalIndex(id, index);
                    messageBox.accept("#{sJournalEntry}");
                }
                return;
            }
        }

        DialogueJournalEntry.StampedJournalEntry entry =
            DialogueJournalEntry.StampedJournalEntry.makeFromQuest(dials, id, index, definesContext,
                daysPassed.getAsInt(), month.getAsInt(), dayOfMonth.getAsInt());

        DialogueQuest quest = getOrStartQuest(id);
        if (quest.addEntry(entry)) { // slicing on purpose, as upstream
            // Restart all "other" quests with the same name as well
            String name = quest.getName();
            for (DialogueQuest other : quests.values()) {
                if (other.isFinished() && ciEqualAscii(other.getName(), name)) {
                    other.setFinished(false);
                }
            }
        }

        // there is no need to show empty entries in journal
        if (!entry.getText().isEmpty()) {
            journal.add(entry);
            messageBox.accept("#{sJournalEntry}");
        }
    }

    // OpenMW journalimp.cpp:118-123 @ f4bec41.
    public void setJournalIndex(String id, int index) {
        getOrStartQuest(id).setIndex(index);
    }

    // OpenMW journalimp.cpp:144-152 @ f4bec41.
    public int getJournalIndex(String id) {
        DialogueQuest quest = quests.get(lower(id));
        return quest == null ? 0 : quest.getIndex();
    }

    // OpenMW journalimp.cpp:125-132 @ f4bec41. topicId must be
    // lowercase upstream; Java lowercases defensively.
    public void addTopic(String topicId, String infoId, String actorName,
                         DialogueDefines.Context definesContext) {
        DialogueTopic topic = getTopic(topicId);
        DialogueJournalEntry entry = new DialogueJournalEntry(dials, topicId, infoId, definesContext);
        entry.actorName = actorName == null ? "" : actorName;
        topic.addEntry(entry);
    }

    public void addTopic(String topicId, String infoId, DialogueDefines.Context definesContext) {
        addTopic(topicId, infoId, "", definesContext);
    }

    // OpenMW journalimp.cpp:134-142 @ f4bec41.
    public void removeLastAddedTopicResponse(String topicId, String actorName) {
        DialogueTopic topic = getTopic(topicId);
        topic.removeLastAddedResponse(actorName);
        if (topic.isEmpty()) {
            topics.remove(lower(topicId)); // all responses removed -> remove topic
        }
    }

    // OpenMW journalimp.hpp:50-54 @ f4bec41 (const containers;
    // Java hands out unmodifiable views).
    public List<DialogueJournalEntry.StampedJournalEntry> getEntries() {
        return Collections.unmodifiableList(journal);
    }

    public Map<String, DialogueTopic> getTopics() {
        return Collections.unmodifiableMap(topics);
    }

    public Map<String, DialogueQuest> getQuests() {
        return Collections.unmodifiableMap(quests);
    }

    // OpenMW journalimp.cpp:154-167 @ f4bec41.
    public int countSavedGameRecords() {
        int count = quests.size();
        for (DialogueQuest quest : quests.values()) {
            count += quest.size();
        }
        count += journal.size();
        for (DialogueTopic topic : topics.values()) {
            count += topic.size();
        }
        return count;
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static boolean ciEqual(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        return a.equalsIgnoreCase(b);
    }

    // Misc::StringUtils::ciEqual (algorithm.hpp) @ f4bec41 over
    // ASCII lowering (lower.hpp), as in DialogueKeywords.
    private static boolean ciEqualAscii(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        if (a.length() != b.length()) {
            return false;
        }
        for (int i = 0; i < a.length(); i++) {
            if (BookTextParser.lowerAscii(a.charAt(i)) != BookTextParser.lowerAscii(b.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
