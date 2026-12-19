package io.github.jvmmw.esm;

import java.util.Map;

/**
 * A quest in progress or completed: the heard journal entries
 * plus the current stage index and finished flag. Literal port
 * of OpenMW quest.cpp @ f4bec41 (types in quest.hpp). The Lua
 * {@code questUpdated} notifications (quest.cpp:55, :86) have no
 * Java counterpart and are dropped. The QuestState save
 * constructor and {@code write} (:28-33, :97-102) stay SKIPPED:
 * Java has no ESM save writer for them to feed.
 *
 * <p>The journal index reads the DATA union word
 * (loadinfo.hpp:41-45), carried by EsmDialInfo.disposition, and
 * the quest status reads EsmDialInfo.questStatus, which EsmFile
 * does not parse yet (see that field's wiring note).
 */
public class DialogueQuest extends DialogueTopic {
    private int index;
    private boolean finished;

    // OpenMW quest.cpp:14-19 @ f4bec41.
    public DialogueQuest() {
        super();
    }

    // OpenMW quest.cpp:21-26 @ f4bec41.
    public DialogueQuest(Map<String, EsmDial> dials, String topic) {
        super(dials, topic);
    }

    // OpenMW quest.cpp:35-45 @ f4bec41: first QS_Name response,
    // or empty when the dialogue has none.
    @Override
    public String getName() {
        EsmDial dial = dials == null ? null : dials.get(topic);
        if (dial != null) {
            for (EsmDialInfo info : dial.infos) {
                if (info.questStatus == EsmDialInfo.QS_NAME) {
                    return info.response == null ? "" : info.response;
                }
            }
        }
        return "";
    }

    // OpenMW quest.cpp:47-50 @ f4bec41.
    public int getIndex() {
        return index;
    }

    // OpenMW quest.cpp:52-57 @ f4bec41 (Lua notify dropped, above).
    public void setIndex(int index) {
        this.index = index;
    }

    // OpenMW quest.cpp:59-62 @ f4bec41.
    public boolean isFinished() {
        return finished;
    }

    // OpenMW quest.cpp:64-67 @ f4bec41.
    public void setFinished(boolean finished) {
        this.finished = finished;
    }

    // OpenMW quest.cpp:69-95 @ f4bec41. The finished flag and the
    // upward-only index advance happen before the redundant-entry
    // scan, so a duplicate entry still applies them.
    @Override
    public boolean addEntry(DialogueJournalEntry entry) {
        EsmDial dial = dials == null ? null : dials.get(lower(entry.topic));
        EsmDialInfo info = null;
        if (dial != null) {
            for (EsmDialInfo candidate : dial.infos) {
                if (ciEqual(candidate.id, entry.infoId)) {
                    info = candidate;
                    break;
                }
            }
        }
        if (info == null || info.disposition == -1) {
            throw new IllegalStateException("unknown journal entry for topic " + topic);
        }

        if (info.questStatus == EsmDialInfo.QS_FINISHED
                || info.questStatus == EsmDialInfo.QS_RESTART) {
            finished = info.questStatus == EsmDialInfo.QS_FINISHED;
        }

        if (info.disposition > index) {
            index = info.disposition;
        }

        for (DialogueJournalEntry.Entry heard : entries) {
            if (ciEqual(heard.infoId, entry.infoId)) {
                return info.questStatus == EsmDialInfo.QS_RESTART;
            }
        }

        entries.add(new DialogueJournalEntry.Entry(entry)); // slicing, as upstream
        return info.questStatus == EsmDialInfo.QS_RESTART;
    }
}
