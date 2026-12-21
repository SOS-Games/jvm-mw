package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Journal view model over plain records. Port of
 * JournalViewModelImpl from OpenMW journalviewmodel.cpp @ f4bec41
 * (interface in journalviewmodel.hpp), plus the pure
 * journal-window navigation math from journalwindow.cpp
 * (moveSelectedIndex :733-765, page bounds in onOpen :253-260 and
 * notifyNextPage/notifyPrevPage :667-702, visibility in
 * updateShowingPages :385-388) as static helpers.
 *
 * <p>OpenMW reads journal entries, quest names and translation
 * keywords from the journal and window manager. Those inputs
 * arrive here as constructor records and the injected
 * {@link KeywordProvider} / topic-standard-form function; the
 * integrator supplies them from ESM data once the parses exist.
 * Entry views are recreated per visit, as in OpenMW, and lazily
 * substitute topic display names on first use.
 */
public final class JournalModel {
    /** A stamped journal entry (MWDialogue::StampedJournalEntry). */
    public record StampedEntry(String questId, String infoId, int day, int month, int dayOfMonth, String text) {
    }

    /** A quest log header: its DIAL id, display name and info ids. */
    public record QuestInfo(String id, String name, boolean finished, Set<String> entryInfoIds) {
    }

    /** A dialogue topic the player has heard of. */
    public record TopicInfo(String id, String name) {
    }

    /** One recorded line of topic dialogue (source = speaker). */
    public record TopicEntryRecord(String topicId, String source, String text) {
    }

    /** Translation::Storage::topicKeyword stand-in. */
    public interface KeywordProvider {
        String topicKeyword(String topicName);
    }

    /**
     * One visited text span (journalviewmodel.hpp:36-39). A null
     * topicId is plain text, the Topic* null of OpenMW.
     */
    public record Span(String topicId, int begin, int end) {
    }

    private final List<StampedEntry> entries;
    private final List<QuestInfo> quests;
    private final List<TopicInfo> topics;
    private final List<TopicEntryRecord> topicEntries;
    private final KeywordProvider keywordProvider;
    private final Function<String, String> topicStandardForm;

    private boolean keywordSearchLoaded;
    private final DialogueKeywords keywordSearch = new DialogueKeywords();
    private final Map<String, TopicInfo> topicsByLowerName = new LinkedHashMap<>();

    public JournalModel(List<StampedEntry> entries, List<QuestInfo> quests, List<TopicInfo> topics,
                        List<TopicEntryRecord> topicEntries, KeywordProvider keywordProvider,
                        Function<String, String> topicStandardForm) {
        this.entries = List.copyOf(entries);
        this.quests = List.copyOf(quests);
        this.topics = List.copyOf(topics);
        this.topicEntries = List.copyOf(topicEntries);
        this.keywordProvider = keywordProvider;
        this.topicStandardForm = topicStandardForm;
    }

    // OpenMW journalviewmodel.cpp:34 @ f4bec41 (empty hook).
    public void load() {
    }

    // OpenMW journalviewmodel.cpp:36-41 @ f4bec41.
    public void unload() {
        keywordSearch.clear();
        topicsByLowerName.clear();
        keywordSearchLoaded = false;
    }

    // OpenMW journalviewmodel.cpp:43-60 @ f4bec41.
    void ensureKeyWordSearchLoaded() {
        if (!keywordSearchLoaded) {
            for (TopicInfo topic : topics) {
                String topicId = BookTextParser.lowerAscii(topic.name());
                topicsByLowerName.put(topicId, topic);
                keywordSearch.seed(keywordProvider.topicKeyword(topic.name()), topicId);
            }
            keywordSearchLoaded = true;
        }
    }

    // OpenMW journalviewmodel.cpp:62-67 @ f4bec41.
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * journalviewmodel.cpp:69-153 @ f4bec41 (BaseEntry). The
     * substituted body and its topic tokens are built lazily.
     */
    public abstract static class EntryView {
        protected final JournalModel model;
        protected final String rawText;

        private boolean loaded;
        private String bodyText;
        private final List<Token> tokens = new ArrayList<>();

        private record Token(TopicInfo topic, int begin, int end) {
        }

        EntryView(JournalModel model, String rawText) {
            this.model = model;
            this.rawText = rawText;
        }

        // OpenMW journalviewmodel.cpp:95-129 @ f4bec41
        // (ensureLoaded), via DialogueKeywords.substitute.
        void ensureLoaded() {
            if (!loaded) {
                model.ensureKeyWordSearchLoaded();
                List<DialogueKeywords.Match> matches =
                        model.keywordSearch.parseHyperText(rawText, model.topicStandardForm);
                DialogueKeywords.Substitution substitution =
                        DialogueKeywords.substitute(rawText, matches);
                bodyText = substitution.body();
                tokens.clear();
                for (DialogueKeywords.Token token : substitution.tokens()) {
                    TopicInfo topic = model.topicsByLowerName.get(token.topicId());
                    if (topic != null) {
                        tokens.add(new Token(topic, token.begin(), token.end()));
                    }
                }
                loaded = true;
            }
        }

        // OpenMW journalviewmodel.cpp:131-136 @ f4bec41 (body).
        public String body() {
            ensureLoaded();
            return bodyText;
        }

        // OpenMW journalviewmodel.cpp:138-152 @ f4bec41
        // (visitSpans).
        public void visitSpans(Consumer<Span> visitor) {
            ensureLoaded();
            int i = 0;
            for (Token token : tokens) {
                if (i < token.begin()) {
                    visitor.accept(new Span(null, i, token.begin()));
                }
                visitor.accept(new Span(token.topic().id(), token.begin(), token.end()));
                i = token.end();
            }
            if (i < bodyText.length()) {
                visitor.accept(new Span(null, i, bodyText.length()));
            }
        }

        /** All spans in visit order, collected. */
        public List<Span> spans() {
            List<Span> spans = new ArrayList<>();
            visitSpans(spans::add);
            return spans;
        }
    }

    /** journalviewmodel.cpp:187-213 @ f4bec41 (JournalEntryImpl). */
    public static final class JournalEntryView extends EntryView {
        public final StampedEntry entry;
        private String timestampCache = "";

        JournalEntryView(JournalModel model, StampedEntry entry) {
            super(model, entry.text());
            this.entry = entry;
        }

        /**
         * journalviewmodel.cpp:196-212 @ f4bec41. monthNamer
         * stands in for World::getMonthName and dayTag for the
         * sDay GMST string.
         */
        public String timestamp(Function<Integer, String> monthNamer, String dayTag) {
            if (timestampCache.isEmpty()) {
                timestampCache = entry.dayOfMonth() + " "
                        + monthNamer.apply(entry.month()) + " ("
                        + dayTag + " " + entry.day() + ')';
            }
            return timestampCache;
        }
    }

    /** journalviewmodel.cpp:276-288 @ f4bec41 (TopicEntryImpl). */
    public static final class TopicEntryView extends EntryView {
        public final TopicEntryRecord record;

        TopicEntryView(JournalModel model, TopicEntryRecord record) {
            super(model, record.text());
            this.record = record;
        }

        // OpenMW journalviewmodel.cpp:287 @ f4bec41 (source).
        public String source() {
            return record.source();
        }
    }

    // OpenMW journalviewmodel.cpp:155-185 @ f4bec41
    // (visitQuestNames). Quests are identified by name for the
    // journal GUI: ci dedupe keeps the first, a name counts as
    // finished when any same-name quest is finished, and empty
    // names never appear.
    public void visitQuestNames(boolean activeOnly, BiConsumer<String, Boolean> visitor) {
        Set<String> visitedQuests = new HashSet<>();
        for (QuestInfo quest : quests) {
            String questName = quest.name();
            if (questName.isEmpty()) {
                continue;
            }
            if (!visitedQuests.add(BookTextParser.lowerAscii(questName))) {
                continue;
            }
            boolean isFinished = false;
            for (QuestInfo other : quests) {
                if (other.finished() && ciEqualAscii(questName, other.name())) {
                    isFinished = true;
                    break;
                }
            }
            if (activeOnly && isFinished) {
                continue;
            }
            visitor.accept(questName, isFinished);
        }
    }

    // OpenMW journalviewmodel.cpp:215-251 @ f4bec41
    // (visitJournalEntries). With a quest name, an entry matches
    // when its quest topic and info id belong to a same-named
    // quest; the same entry can be visited once per matching
    // quest, as upstream. An empty name visits every entry.
    public void visitJournalEntries(String questName, Consumer<JournalEntryView> visitor) {
        if (!questName.isEmpty()) {
            List<QuestInfo> quests = new ArrayList<>();
            for (QuestInfo quest : this.quests) {
                if (ciEqualAscii(quest.name(), questName)) {
                    quests.add(quest);
                }
            }
            for (StampedEntry journalEntry : entries) {
                for (QuestInfo quest : quests) {
                    if (!ciEqualAscii(quest.id(), journalEntry.questId())) {
                        continue;
                    }
                    if (quest.entryInfoIds() != null && containsCi(quest.entryInfoIds(), journalEntry.infoId())) {
                        visitor.accept(new JournalEntryView(this, journalEntry));
                    }
                }
            }
        } else {
            for (StampedEntry journalEntry : entries) {
                visitor.accept(new JournalEntryView(this, journalEntry));
            }
        }
    }

    // OpenMW journalviewmodel.cpp:253-257 @ f4bec41
    // (visitTopicName), resolved by topic id here.
    public void visitTopicName(String topicId, Consumer<String> visitor) {
        for (TopicInfo topic : topics) {
            if (ciEqualAscii(topic.id(), topicId)) {
                visitor.accept(topic.name());
                return;
            }
        }
    }

    // OpenMW journalviewmodel.cpp:259-274 @ f4bec41
    // (visitTopicNamesStartingWith). The first code point is
    // Unicode-lowered on both sides; an empty name has first
    // code point 0, as Utf8Stream::peek on an empty stream.
    public void visitTopicNamesStartingWith(int character, Consumer<String> visitor) {
        int wanted = Character.toLowerCase(character);
        for (TopicInfo topic : topics) {
            String name = topic.name();
            int first = name.isEmpty() ? 0 : Character.toLowerCase(name.codePointAt(0));
            if (first != wanted) {
                continue;
            }
            visitor.accept(name);
        }
    }

    // OpenMW journalviewmodel.cpp:290-295 @ f4bec41
    // (visitTopicEntries), selected by topic id here.
    public void visitTopicEntries(String topicId, Consumer<TopicEntryView> visitor) {
        for (TopicEntryRecord entry : topicEntries) {
            if (ciEqualAscii(entry.topicId(), topicId)) {
                visitor.accept(new TopicEntryView(this, entry));
            }
        }
    }

    static boolean ciEqualAscii(String a, String b) {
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

    private static boolean containsCi(Set<String> ids, String id) {
        for (String candidate : ids) {
            if (ciEqualAscii(candidate, id)) {
                return true;
            }
        }
        return false;
    }

    // ---- Journal-window navigation math (journalwindow.cpp) ----

    /**
     * OpenMW journalwindow.cpp:733-765 @ f4bec41
     * (moveSelectedIndex, minus focus redraws). Offsets -1/+1
     * wrap within the current column; any other offset wraps
     * over the whole alphabet (26 Latin letters, 30 Cyrillic
     * selections). Callers keep |offset| within the alphabet, as
     * upstream does with ±indexRowCount.
     */
    public static int moveSelectedIndex(int selectedIndex, int offset, int indexRowCount, boolean cyrillic) {
        if (indexRowCount <= 0) {
            throw new IllegalArgumentException("indexRowCount must be positive");
        }
        int numChars = cyrillic ? 30 : 26;
        int col = selectedIndex / indexRowCount;
        if (offset == -1) {
            if (selectedIndex % indexRowCount == 0) {
                return (col * indexRowCount) + indexRowCount - 1;
            }
            return selectedIndex - 1;
        } else if (offset == 1) {
            if (selectedIndex % indexRowCount == indexRowCount - 1) {
                return col * indexRowCount;
            }
            return selectedIndex + 1;
        } else {
            int adjusted = offset;
            if (adjusted < 0) {
                adjusted += numChars;
            }
            return (selectedIndex + adjusted) % numChars;
        }
    }

    /**
     * Even spread starts {@code 0,2,4,...} below pageCount (batch
     * next23 slice 3): closure of the onOpen fast-forward
     * (journalwindow.cpp:253-260 @ f4bec41) and the ±2 stepping
     * below. Empty for {@code pageCount <= 0}.
     */
    public static List<Integer> spreadStarts(int pageCount) {
        List<Integer> starts = new ArrayList<>();
        for (int page = 0; page < pageCount; page += 2) {
            starts.add(page);
        }
        return starts;
    }

    /**
     * OpenMW journalwindow.cpp:253-260 @ f4bec41 (onOpen
     * fast-forward): last page, stepped back to an even page for
     * the two-page spread. OpenMW underflows this to size_t max
     * for an empty book; Java returns 0 instead.
     */
    public static int lastPageStart(int pageCount) {
        if (pageCount <= 0) {
            return 0;
        }
        int page = pageCount - 1;
        if (page % 2 != 0) {
            page--;
        }
        return page;
    }

    // OpenMW journalwindow.cpp:676 @ f4bec41 (notifyNextPage).
    public static int nextPage(int page, int pageCount) {
        if (page + 2 < pageCount) {
            return page + 2;
        }
        return page;
    }

    // OpenMW journalwindow.cpp:694 @ f4bec41 (notifyPrevPage).
    public static int prevPage(int page) {
        if (page >= 2) {
            return page - 2;
        }
        return page;
    }

    // OpenMW journalwindow.cpp:385 @ f4bec41 (updateShowingPages).
    public static boolean nextPageVisible(int relPages) {
        return relPages > 2;
    }

    // OpenMW journalwindow.cpp:387 @ f4bec41 (updateShowingPages).
    public static boolean prevPageVisible(int page) {
        return page > 0;
    }
}
