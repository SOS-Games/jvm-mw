package io.github.jvmmw.esm;

import java.util.Locale;
import java.util.Map;

/**
 * Journal entry records: which INFO was heard, its define-fixed
 * text, and who said it. Literal port of OpenMW journalentry.cpp
 * @ f4bec41 (types in journalentry.hpp): {@link Entry} is the
 * sliced storage Entry, this top-level class is JournalEntry
 * (Entry plus topic), and {@link StampedJournalEntry} adds the
 * calendar stamp. The ESM save/load record constructors and
 * {@code write} methods (journalentry.cpp:45-62, :70-80, :117-131)
 * stay SKIPPED: Java has no ESM save writer for them to feed. The
 * plain four-field constructor stands in for the load path.
 *
 * <p>The pre-existing {@code JournalEntry} display record is
 * untouched; it snapshots stamped entries for the journal UI,
 * while this class is the manager-side record DialogueJournal
 * stores. Dial lookups arrive through the dials map (lowercase
 * id keys, as in EsmFile.dials) standing in for the ESM store,
 * and the actor's defines context stands in for the interpreter
 * context; a null context is the empty actor of
 * journalentry.cpp:30.
 */
public class DialogueJournalEntry {
    /** Sliced Entry storage (journalentry.hpp:21-37 @ f4bec41). */
    public static class Entry {
        public final String infoId;
        public String text;
        public String actorName;

        public Entry(String infoId, String text, String actorName) {
            this.infoId = infoId == null ? "" : infoId;
            this.text = text == null ? "" : text;
            this.actorName = actorName == null ? "" : actorName;
        }

        /** Slicing copy, as in the Topic/Quest push_back calls. */
        public Entry(DialogueJournalEntry source) {
            this(source.infoId, source.text, source.actorName);
        }

        // OpenMW journalentry.cpp:52-55 @ f4bec41.
        public String getText() {
            return text;
        }
    }

    private static final DialogueDefines.Context EMPTY_CONTEXT = new DialogueDefines.Context() {
    };

    public final String topic;
    public final String infoId;
    public String text;
    public String actorName;

    // OpenMW journalentry.cpp:64-68 (via Entry :19-43) @ f4bec41.
    // A missing dialogue falls through to the same unknown-info
    // throw OpenMW raises after its store find.
    public DialogueJournalEntry(Map<String, EsmDial> dials, String topic, String infoId,
                                DialogueDefines.Context definesContext) {
        this.topic = lower(topic);
        this.infoId = infoId == null ? "" : infoId;
        EsmDial dial = dials == null ? null : dials.get(lower(topic));
        if (dial != null) {
            for (EsmDialInfo info : dial.infos) {
                if (ciEqual(info.id, infoId)) {
                    this.text = fixDefines(info.response, definesContext);
                    this.actorName = "";
                    return;
                }
            }
        }
        throw new IllegalStateException("unknown info ID " + infoId + " for topic " + topic);
    }

    /** Direct record (save-load stand-in; see class note). */
    public DialogueJournalEntry(String topic, String infoId, String text, String actorName) {
        this.topic = lower(topic);
        this.infoId = infoId == null ? "" : infoId;
        this.text = text == null ? "" : text;
        this.actorName = actorName == null ? "" : actorName;
    }

    // OpenMW journalentry.cpp:52-55 @ f4bec41.
    public String getText() {
        return text;
    }

    // OpenMW journalentry.cpp:82-85 @ f4bec41 (empty actor).
    public static DialogueJournalEntry makeFromQuest(Map<String, EsmDial> dials, String topic, int index,
                                                     DialogueDefines.Context definesContext) {
        return new DialogueJournalEntry(dials, topic, idFromIndex(dials, topic, index), definesContext);
    }

    // OpenMW journalentry.cpp:87-99 @ f4bec41. The journal index
    // reads the DATA union word (loadinfo.hpp:41-45: mJournalIndex
    // shares storage with mDisposition), which EsmFile stores in
    // EsmDialInfo.disposition.
    public static String idFromIndex(Map<String, EsmDial> dials, String topic, int index) {
        EsmDial dial = dials == null ? null : dials.get(lower(topic));
        if (dial != null) {
            for (EsmDialInfo info : dial.infos) {
                if (info.disposition == index) {
                    return info.id == null ? "" : info.id;
                }
            }
        }
        throw new IllegalStateException("unknown journal index for topic " + topic);
    }

    /** StampedJournalEntry (journalentry.hpp:60-76 @ f4bec41). */
    public static final class StampedJournalEntry extends DialogueJournalEntry {
        public final int day;
        public final int month;
        public final int dayOfMonth;

        // OpenMW journalentry.cpp:108-115 @ f4bec41.
        public StampedJournalEntry(Map<String, EsmDial> dials, String topic, String infoId,
                                   int day, int month, int dayOfMonth,
                                   DialogueDefines.Context definesContext) {
            super(dials, topic, infoId, definesContext);
            this.day = day;
            this.month = month;
            this.dayOfMonth = dayOfMonth;
        }

        /** Direct record (save-load stand-in; see class note). */
        public StampedJournalEntry(String topic, String infoId, String text, String actorName,
                                   int day, int month, int dayOfMonth) {
            super(topic, infoId, text, actorName);
            this.day = day;
            this.month = month;
            this.dayOfMonth = dayOfMonth;
        }

        // OpenMW journalentry.cpp:133-141 @ f4bec41. The caller
        // supplies the sDaysPassed, sMonth and sDay global readings
        // in this order (day, month, dayOfMonth).
        public static StampedJournalEntry makeFromQuest(Map<String, EsmDial> dials, String topic, int index,
                                                        DialogueDefines.Context definesContext,
                                                        int day, int month, int dayOfMonth) {
            return new StampedJournalEntry(dials, topic, idFromIndex(dials, topic, index),
                day, month, dayOfMonth, definesContext);
        }
    }

    private static String fixDefines(String response, DialogueDefines.Context definesContext) {
        return DialogueDefines.fixDefinesDialog(response == null ? "" : response,
            definesContext == null ? EMPTY_CONTEXT : definesContext);
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static boolean ciEqual(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        return a.equalsIgnoreCase(b);
    }
}
