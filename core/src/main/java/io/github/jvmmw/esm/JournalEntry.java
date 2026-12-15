package io.github.jvmmw.esm;

/** One appended journal record: the quest, the stage reached, and the entry text. */
public final class JournalEntry {
    public final String questId;
    public final int stage;
    public final String text;

    public JournalEntry(String questId, int stage, String text) {
        this.questId = questId;
        this.stage = stage;
        this.text = text;
    }
}
