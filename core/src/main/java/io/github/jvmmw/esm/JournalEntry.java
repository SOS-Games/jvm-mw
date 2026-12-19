package io.github.jvmmw.esm;

/**
 * One appended journal record: the quest, the stage reached, the entry
 * text, and the in-game date stamp taken when the entry was recorded
 * (journalviewmodel timestamp, journalviewmodel.cpp:196-212 @ f4bec41).
 * Stamps are zero on entries recorded before stamping existed.
 */
public final class JournalEntry {
    public final String questId;
    public final int stage;
    public final String text;
    /** INFO id that produced this entry; empty when unknown. */
    public final String infoId;
    /** Day of the month (1-31) at recording time. */
    public final int dayOfMonth;
    /** Month index (0-11) at recording time. */
    public final int month;
    /** Absolute day count at recording time. */
    public final int day;
    /** Speaking actor for topic entries (StampedTopicEntry source); empty for quest entries. */
    public final String actorName;

    public JournalEntry(String questId, int stage, String text) {
        this(questId, stage, text, "", 0, 0, 0, "");
    }

    public JournalEntry(String questId, int stage, String text, String infoId,
                        int dayOfMonth, int month, int day) {
        this(questId, stage, text, infoId, dayOfMonth, month, day, "");
    }

    public JournalEntry(String questId, int stage, String text, String infoId,
                        int dayOfMonth, int month, int day, String actorName) {
        this.questId = questId;
        this.stage = stage;
        this.text = text;
        this.infoId = infoId;
        this.dayOfMonth = dayOfMonth;
        this.month = month;
        this.day = day;
        this.actorName = actorName == null ? "" : actorName;
    }
}
