package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Seen responses for one topic: the heard-info list behind the
 * journal topics book. Literal port of OpenMW topic.cpp @ f4bec41
 * (types in topic.hpp). Entries are stored sliced to
 * {@link DialogueJournalEntry.Entry}, as upstream. The dials map
 * (lowercase id keys) stands in for the ESM store lookups.
 */
public class DialogueTopic {
    protected final Map<String, EsmDial> dials;
    protected String topic = "";
    protected String name = "";
    protected final List<DialogueJournalEntry.Entry> entries = new ArrayList<>();

    // OpenMW topic.cpp:9 @ f4bec41.
    public DialogueTopic() {
        this.dials = null;
    }

    // OpenMW topic.cpp:11-15 @ f4bec41: the name is the dialogue
    // string id (EsmDial.id as parsed). A missing dialogue throws
    // where OpenMW dereferences the store find.
    public DialogueTopic(Map<String, EsmDial> dials, String topic) {
        this.dials = dials;
        this.topic = lower(topic);
        EsmDial dial = dials == null ? null : dials.get(lower(topic));
        if (dial == null) {
            throw new IllegalStateException("unknown topic " + topic);
        }
        this.name = dial.id == null ? "" : dial.id;
    }

    // OpenMW topic.cpp:17-31 @ f4bec41. Note both exits return
    // false; only DialogueQuest.addEntry ever returns true.
    public boolean addEntry(DialogueJournalEntry entry) {
        if (!ciEqual(entry.topic, topic)) {
            throw new IllegalStateException("topic does not match: " + topic);
        }
        // bail out if we already have heard this
        for (DialogueJournalEntry.Entry heard : entries) {
            if (ciEqual(heard.infoId, entry.infoId)) {
                return false;
            }
        }
        entries.add(new DialogueJournalEntry.Entry(entry)); // slicing, as upstream
        return false;
    }

    // OpenMW topic.cpp:33-36 @ f4bec41 (save-load insert: no
    // redundant check and no topic match check).
    public void insertEntry(DialogueJournalEntry entry) {
        entries.add(new DialogueJournalEntry.Entry(entry));
    }

    // OpenMW topic.cpp:38-41 @ f4bec41.
    public String getTopic() {
        return topic;
    }

    // OpenMW topic.cpp:43-46 @ f4bec41.
    public String getName() {
        return name;
    }

    // OpenMW topic.cpp:58-68 @ f4bec41. The actor-name compare is
    // std::string equality: exact and case-sensitive, last match
    // wins.
    public void removeLastAddedResponse(String actorName) {
        String target = actorName == null ? "" : actorName;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).actorName.equals(target)) {
                entries.remove(i);
                return;
            }
        }
    }

    // OpenMW topic.hpp:57 @ f4bec41 (size).
    public int size() {
        return entries.size();
    }

    // OpenMW topic.hpp:59 @ f4bec41 (operator[]).
    public DialogueJournalEntry.Entry get(int index) {
        return entries.get(index);
    }

    /** Journal emptiness test (begin == end upstream). */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Heard entries in order (unmodifiable view). */
    public List<DialogueJournalEntry.Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    protected static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    protected static boolean ciEqual(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        return a.equalsIgnoreCase(b);
    }
}
