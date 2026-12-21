package io.github.jvmmw.esm;

import io.github.jvmmw.esm.BookTypeset.Colour;
import io.github.jvmmw.esm.BookTypeset.Line;
import io.github.jvmmw.esm.BookTypeset.Run;
import io.github.jvmmw.esm.BookTypeset.Section;
import io.github.jvmmw.esm.BookTypeset.TypesetBook;
import io.github.jvmmw.esm.JournalModel.JournalEntryView;
import io.github.jvmmw.esm.JournalModel.QuestInfo;
import io.github.jvmmw.esm.JournalModel.Span;
import io.github.jvmmw.esm.JournalModel.StampedEntry;
import io.github.jvmmw.esm.JournalModel.TopicEntryRecord;
import io.github.jvmmw.esm.JournalModel.TopicEntryView;
import io.github.jvmmw.esm.JournalModel.TopicInfo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** JournalModel visits, timestamps, spans, navigation and indexes. */
class JournalModelTest {
    private static JournalModel model(List<StampedEntry> entries, List<QuestInfo> quests,
                                      List<TopicInfo> topics, List<TopicEntryRecord> topicEntries) {
        return new JournalModel(entries, quests, topics, topicEntries,
                name -> name, s -> s);
    }

    private static JournalModel emptyModel() {
        return model(List.of(), List.of(), List.of(), List.of());
    }

    // journalviewmodel.cpp:155-185 @ f4bec41: dedupe ci by name
    // (first wins), skip empty names, finished if ANY same-name
    // quest finished ("Main Quest" via q2), activeOnly drops it.
    @Test
    void questNamesDedupeFinishedActiveOnly() {
        JournalModel model = model(List.of(), List.of(
                new QuestInfo("q1", "Main Quest", false, Set.of()),
                new QuestInfo("q2", "main quest", true, Set.of()),
                new QuestInfo("q3", "", false, Set.of()),
                new QuestInfo("q4", "Side", false, Set.of())), List.of(), List.of());
        List<String> names = new ArrayList<>();
        List<Boolean> finished = new ArrayList<>();
        model.visitQuestNames(false, (name, fin) -> {
            names.add(name);
            finished.add(fin);
        });
        assertEquals(List.of("Main Quest", "Side"), names);
        assertEquals(List.of(true, false), finished);

        List<String> active = new ArrayList<>();
        model.visitQuestNames(true, (name, fin) -> active.add(name));
        assertEquals(List.of("Side"), active);
    }

    // journalviewmodel.cpp:215-251 @ f4bec41: entries are matched
    // by quest topic id + info id under a same-named quest (ci),
    // merging same-name quests; "C" has an info id its quest
    // does not list and "D" belongs to an unnamed-other quest.
    @Test
    void journalEntriesFilteredByQuestName() {
        JournalModel model = model(List.of(
                new StampedEntry("q1", "i1", 1, 1, 1, "A"),
                new StampedEntry("q2", "i2", 1, 1, 1, "B"),
                new StampedEntry("q2", "ix", 1, 1, 1, "C"),
                new StampedEntry("q9", "i1", 1, 1, 1, "D")), List.of(
                new QuestInfo("q1", "Main Quest", false, Set.of("i1")),
                new QuestInfo("q2", "main quest", false, Set.of("i2"))), List.of(), List.of());
        List<String> texts = new ArrayList<>();
        model.visitJournalEntries("MAIN QUEST", entry -> texts.add(entry.body()));
        assertEquals(List.of("A", "B"), texts);

        List<String> all = new ArrayList<>();
        model.visitJournalEntries("", entry -> all.add(entry.body()));
        assertEquals(List.of("A", "B", "C", "D"), all);
        assertFalse(model.isEmpty());
        assertTrue(emptyModel().isEmpty());
    }

    // journalviewmodel.cpp:259-274 @ f4bec41: first code point
    // compared Unicode-lowered: 'a' matches "Ashlander" and
    // "ashfall" in list order; U+00E1 matches U+00C1-led "Ábcd".
    @Test
    void topicNamesStartingWith() {
        JournalModel model = model(List.of(), List.of(), List.of(
                new TopicInfo("ashlander", "Ashlander"),
                new TopicInfo("ashfall", "ashfall"),
                new TopicInfo("dwemer", "Dwemer"),
                new TopicInfo("abcd", "\u00C1bcd")), List.of());
        List<String> aNames = new ArrayList<>();
        model.visitTopicNamesStartingWith('a', aNames::add);
        assertEquals(List.of("Ashlander", "ashfall"), aNames);
        List<String> accented = new ArrayList<>();
        model.visitTopicNamesStartingWith('\u00E1', accented::add);
        assertEquals(List.of("\u00C1bcd"), accented);
    }

    // journalviewmodel.cpp:196-212 @ f4bec41: dayOfMonth, month
    // name, then "(sDay day)": 12 + Month5 + (Day 3).
    @Test
    void timestampFormat() {
        JournalModel model = model(List.of(
                new StampedEntry("q1", "i1", 3, 5, 12, "text")), List.of(), List.of(), List.of());
        List<JournalEntryView> views = new ArrayList<>();
        model.visitJournalEntries("", views::add);
        assertEquals("12 Month5 (Day 3)", views.get(0).timestamp(m -> "Month" + m, "Day"));
    }

    // journalviewmodel.cpp:95-152 @ f4bec41: explicit link text
    // is substituted and spans visit plain/topic alternating in
    // body coordinates. "ask @Ashlander# now" -> body
    // "ask Ashlander now" (17 chars): spans (null,0,4),
    // (ashlander,4,13), (null,13,17). Implicit keyword keeps the
    // matched text: "an ashlander tale" spans (null,0,3),
    // (ashlander,3,12), (null,12,17).
    @Test
    void spanVisitingOrder() {
        JournalModel model = model(List.of(
                new StampedEntry("q1", "i1", 1, 1, 1, "ask @Ashlander# now"),
                new StampedEntry("q1", "i2", 1, 1, 1, "an ashlander tale")),
                List.of(), List.of(new TopicInfo("ashlander", "Ashlander")), List.of());
        List<JournalEntryView> views = new ArrayList<>();
        model.visitJournalEntries("", views::add);
        assertEquals("ask Ashlander now", views.get(0).body());
        assertEquals(List.of(
                new Span(null, 0, 4),
                new Span("ashlander", 4, 13),
                new Span(null, 13, 17)), views.get(0).spans());
        assertEquals(List.of(
                new Span(null, 0, 3),
                new Span("ashlander", 3, 12),
                new Span(null, 12, 17)), views.get(1).spans());
    }

    // journalwindow.cpp:733-765 @ f4bec41 (moveSelectedIndex),
    // Latin 26 selections in 13-row columns.
    @Test
    void moveSelectedIndexWrapMath() {
        // Up from a column top wraps to the column bottom.
        assertEquals(12, JournalModel.moveSelectedIndex(0, -1, 13, false));
        assertEquals(25, JournalModel.moveSelectedIndex(13, -1, 13, false));
        assertEquals(4, JournalModel.moveSelectedIndex(5, -1, 13, false));
        // Down from a column bottom wraps to the column top.
        assertEquals(0, JournalModel.moveSelectedIndex(12, 1, 13, false));
        assertEquals(6, JournalModel.moveSelectedIndex(5, 1, 13, false));
        assertEquals(14, JournalModel.moveSelectedIndex(13, 1, 13, false));
        // Horizontal offsets wrap over all 26: (20+13)%26 = 7,
        // (2-13+26)%26 = 15.
        assertEquals(13, JournalModel.moveSelectedIndex(0, 13, 13, false));
        assertEquals(7, JournalModel.moveSelectedIndex(20, 13, 13, false));
        assertEquals(15, JournalModel.moveSelectedIndex(2, -13, 13, false));
        // Cyrillic: 30 selections, 15-row columns.
        assertEquals(14, JournalModel.moveSelectedIndex(0, -1, 15, true));
        assertEquals(15, JournalModel.moveSelectedIndex(29, 1, 15, true));
    }

    // journalwindow.cpp:253-260, :667-702 @ f4bec41: last page
    // stepped back to even; next needs page+2 < count; prev
    // needs page >= 2.
    @Test
    void pageNavigationBounds() {
        assertEquals(4, JournalModel.lastPageStart(5));
        assertEquals(2, JournalModel.lastPageStart(4));
        assertEquals(0, JournalModel.lastPageStart(1));
        assertEquals(0, JournalModel.lastPageStart(0));
        assertEquals(2, JournalModel.nextPage(0, 5));
        assertEquals(4, JournalModel.nextPage(4, 5));
        assertEquals(2, JournalModel.nextPage(2, 4));
        assertEquals(0, JournalModel.prevPage(2));
        assertEquals(1, JournalModel.prevPage(3));
        assertEquals(1, JournalModel.prevPage(1));
        assertTrue(JournalModel.nextPageVisible(3));
        assertFalse(JournalModel.nextPageVisible(2));
        assertTrue(JournalModel.prevPageVisible(2));
        assertFalse(JournalModel.prevPageVisible(0));
    }

    // journalbooks.cpp:151-156 @ f4bec41: fontSize < 18 -> 2.
    @Test
    void cyrillicIndexPageCount() {
        assertEquals(2, JournalBooks.getCyrillicIndexPageCount(17));
        assertEquals(3, JournalBooks.getCyrillicIndexPageCount(18));
    }

    private static JournalBooks journalBooks(boolean russian, int fontSize, JournalModel model) {
        BookTypeset.Measurer measurer = new BookTypeset.Measurer() {
            @Override
            public int advance(String font, int codePoint) {
                return 10;
            }

            @Override
            public int fontHeight(String font) {
                return 16;
            }
        };
        Colour black = new Colour(0, 0, 0);
        return new JournalBooks(model, russian, fontSize, measurer, name -> true, "DefaultFont",
                new JournalBooks.LinkColours(black, black, black, black, black, black),
                m -> "Month" + m, "Day");
    }

    private static List<String> allRunTexts(TypesetBook book) {
        List<String> texts = new ArrayList<>();
        for (Section section : book.sections()) {
            for (Line line : section.lines) {
                for (Run run : line.runs) {
                    texts.add(run.text());
                }
            }
        }
        return texts;
    }

    // journalbooks.cpp:232-265 @ f4bec41: 26 letters, section
    // break before index 13 ('N'): two sections of 13 lines.
    @Test
    void latinIndexLetters() {
        JournalBooks books = journalBooks(false, 16, emptyModel());
        TypesetBook book = books.createTopicIndexBook();
        assertEquals(2, books.indexPagesCount());
        List<String> texts = allRunTexts(book);
        assertEquals(26, texts.size());
        assertEquals("( A )", texts.get(0));
        assertEquals("( N )", texts.get(13));
        assertEquals("( Z )", texts.get(25));
        assertEquals(2, book.sections().size());
        assertEquals(13, book.sections().get(0).lines.size());
        assertEquals(13, book.sections().get(1).lines.size());
    }

    // journalbooks.cpp:267-312 @ f4bec41: 32 letters U+0410..
    // U+042F with indices 26 (U+042A) and 28 (U+042C) skipped:
    // 30 runs, no Ъ/Ь. Font 17 -> 2 columns, breaks every
    // 30/2=15 indices; font 18 -> 3 columns, every 10.
    @Test
    void cyrillicIndexLettersAndSkips() {
        JournalBooks small = journalBooks(true, 17, emptyModel());
        TypesetBook smallBook = small.createTopicIndexBook();
        assertEquals(2, small.indexPagesCount());
        List<String> texts = allRunTexts(smallBook);
        assertEquals(30, texts.size());
        assertEquals("( \u0410 )", texts.get(0));
        assertEquals("( \u042F )", texts.get(29));
        assertTrue(texts.stream().noneMatch(t -> t.contains("\u042A")));
        assertTrue(texts.stream().noneMatch(t -> t.contains("\u042C")));

        JournalBooks large = journalBooks(true, 18, emptyModel());
        TypesetBook largeBook = large.createTopicIndexBook();
        assertEquals(3, large.indexPagesCount());
        assertEquals(30, allRunTexts(largeBook).size());
    }

    private static List<String> sectionRunTexts(Section section) {
        List<String> texts = new ArrayList<>();
        for (Line line : section.lines) {
            for (Run run : line.runs) {
                texts.add(run.text());
            }
        }
        return texts;
    }

    private static String joinedLineTexts(Line line) {
        StringBuilder joined = new StringBuilder();
        for (Run run : line.runs) {
            joined.append(run.text());
        }
        return joined.toString();
    }

    // journalbooks.cpp:91-117 @ f4bec41 (AddTopicEntry): each
    // entry renders source, the ", \"" begin quote, the body
    // with hot topic spans, and the '"' end quote. The quote's
    // comma, space and quote merge into one run
    // (bookpage.cpp:713 run merging).
    @Test
    void topicBookQuoting() {
        JournalModel model = model(List.of(), List.of(),
                List.of(new TopicInfo("ashlander", "Ashlander")),
                List.of(new TopicEntryRecord("ashlander", "Moon-and-Star", "hello ashlander")));
        JournalBooks books = journalBooks(false, 16, model);
        TypesetBook book = books.createTopicBook("ashlander");
        assertEquals(2, book.sections().size());
        assertEquals(List.of("Ashlander"), sectionRunTexts(book.sections().get(0)));
        List<String> bodyTexts = sectionRunTexts(book.sections().get(1)).stream()
                .filter(t -> !t.isBlank())
                .toList();
        assertEquals(List.of("Moon-and-Star", ", \"", "hello", "ashlander", "\""), bodyTexts);
        List<TopicEntryView> views = new ArrayList<>();
        model.visitTopicEntries("ashlander", views::add);
        assertEquals("Moon-and-Star", views.get(0).source());
    }

    // journalbooks.cpp:64-89 @ f4bec41 (AddJournalEntry with
    // header): timestamp line, body line, 30px section break.
    @Test
    void journalBookHeaders() {
        JournalModel model = model(List.of(
                new StampedEntry("q1", "i1", 3, 5, 12, "first entry"),
                new StampedEntry("q1", "i2", 4, 5, 13, "second")), List.of(), List.of(), List.of());
        JournalBooks books = journalBooks(false, 16, model);
        TypesetBook book = books.createJournalBook();
        assertEquals(2, book.sections().size());
        Section first = book.sections().get(0);
        assertEquals("12 Month5 (Day 3)", joinedLineTexts(first.lines.get(0)));
        assertEquals("first entry", joinedLineTexts(first.lines.get(1)));
        assertEquals("13 Month5 (Day 4)", joinedLineTexts(book.sections().get(1).lines.get(0)));
    }

    // journalbooks.cpp:165-177 @ f4bec41 (createEmptyJournalBook),
    // including upstream's "gone though" wording. At advance 10
    // per char on the 240px page the header wraps after "journal"
    // (190 + 10 + 80 > 240), the body after "gone" (200 + 10 + 60
    // > 240), after "starting" (190 + 10 + 50 > 240) and after
    // "initial" (240 + 10 + 60 > 240): six lines in all.
    @Test
    void emptyJournalBook() {
        JournalBooks books = journalBooks(false, 16, emptyModel());
        TypesetBook book = books.createEmptyJournalBook();
        Section section = book.sections().get(0);
        assertEquals(6, section.lines.size());
        assertEquals("You have no journal", joinedLineTexts(section.lines.get(0)));
        assertEquals("entries!", joinedLineTexts(section.lines.get(1)));
        assertEquals("You should have gone", joinedLineTexts(section.lines.get(2)));
        assertEquals("though the starting", joinedLineTexts(section.lines.get(3)));
        assertEquals("quest and got an initial", joinedLineTexts(section.lines.get(4)));
        assertEquals("quest.", joinedLineTexts(section.lines.get(5)));
    }

    // ---- Batch next23 Slice 3: JournalModel.spreadStarts ----
    // Parent edit 1 adds exactly:
    //   public static java.util.List<Integer> spreadStarts(int pageCount)
    // returning even starts 0,2,4,... < pageCount (empty list for
    // pageCount <= 0). Written against that contract before the
    // parent edit lands; these rows do not compile until it does.
    // Upstream analogue: journalwindow.cpp:253-260 (fast-forward
    // to last even spread), :667-684 notifyNextPage (page += 2 iff
    // page + 2 < pageCount :676), :686-702 notifyPrevPage
    // (page -= 2 iff page >= 2 :694), :363-413 updateShowingPages
    // (relPages = pageCount - page :373; next iff relPages > 2
    // :385, prev iff page > 0 :387) @ f4bec41. No upstream
    // function enumerates spread starts; the list is the
    // even-step closure of those rules.
    // GL-only (not pinned here): parchment fit, gutter shadow,
    // button art states, Cyrillic 3-column case, real-measurer
    // pagination. Regression parent-run only (untouched):
    // UiScreensTest.journalShowsQuestAndClose,
    // UiScreensTest.journalTopicsOpenEntry.
    // Convention pc <= 0: spreadStarts is [] (no last element)
    // while lastPageStart returns 0 (pageCount <= 0 branch;
    // OpenMW underflows to size_t max there, journalwindow.cpp
    // :257). Last-element parity below is therefore stated for
    // pc >= 1 only; pc == 0 is asserted empty separately and
    // never forced to last == 0.

    @Test
    void spreadStartsPageCounts() {
        // Rule: evens s with 0 <= s < pageCount, step 2.
        // Size = (pageCount + 1) / 2 for pageCount > 0.
        assertEquals(List.<Integer>of(), JournalModel.spreadStarts(0));
        assertEquals(List.of(0), JournalModel.spreadStarts(1));
        assertEquals(List.of(0), JournalModel.spreadStarts(2));
        assertEquals(List.of(0, 2), JournalModel.spreadStarts(3));
        assertEquals(List.of(0, 2), JournalModel.spreadStarts(4));
        assertEquals(List.of(0, 2, 4), JournalModel.spreadStarts(5));
        assertEquals(List.of(0, 2, 4), JournalModel.spreadStarts(6));
        assertEquals(List.of(0, 2, 4, 6), JournalModel.spreadStarts(7));
        assertEquals(List.<Integer>of(), JournalModel.spreadStarts(-1));
        assertEquals(List.<Integer>of(), JournalModel.spreadStarts(-3));
        // Index selection: starts[i] == 2 * i for every i.
        // pc=7 above: i=0->0, 1->2, 2->4, 3->6.
        List<Integer> seven = JournalModel.spreadStarts(7);
        for (int i = 0; i < seven.size(); i++) {
            assertEquals(Integer.valueOf(2 * i), seven.get(i));
        }
    }

    @Test
    void spreadStartsLastMatchesLastPageStart() {
        // lastPageStart rule (journalwindow.cpp:257-259): page =
        // pageCount - 1, minus 1 if odd (largest even < pageCount;
        // 0 when pageCount <= 0 in Java).
        // pc: 0->0, 1->0 (0 even), 2->0 (1 odd - 1), 3->2,
        //     4->2 (3 odd - 1), 5->4, 6->4 (5 odd - 1), 7->6.
        // Odd pc leaves a lone last page (relPages = 1 at last:
        // e.g. pc=5, last=4, 5-4=1); even pc fills both pages
        // (relPages = 2: e.g. pc=4, last=2, 4-2=2). Both
        // remainders land on the same last spread start.
        assertEquals(0, JournalModel.lastPageStart(0));
        assertEquals(0, JournalModel.lastPageStart(1));
        assertEquals(0, JournalModel.lastPageStart(2));
        assertEquals(2, JournalModel.lastPageStart(3));
        assertEquals(2, JournalModel.lastPageStart(4));
        assertEquals(4, JournalModel.lastPageStart(5));
        assertEquals(4, JournalModel.lastPageStart(6));
        assertEquals(6, JournalModel.lastPageStart(7));
        for (int pageCount = 1; pageCount <= 7; pageCount++) {
            List<Integer> starts = JournalModel.spreadStarts(pageCount);
            assertEquals(Integer.valueOf(JournalModel.lastPageStart(pageCount)),
                    starts.get(starts.size() - 1));
            // Selecting the last spread by index returns
            // lastPageStart: indexOf(last) == size - 1.
            assertEquals(starts.size() - 1,
                    starts.indexOf(JournalModel.lastPageStart(pageCount)));
        }
        assertEquals(List.<Integer>of(), JournalModel.spreadStarts(0));
    }

    @Test
    void spreadStartsNextPageHopsVisitInOrder() {
        // nextPage rule (journalwindow.cpp:676 in :667-684):
        // page + 2 iff page + 2 < pageCount, else stay. From 0
        // the visited sequence is 0,2,4,... stopping at the
        // largest even < pageCount, i.e. spreadStarts(pageCount).
        // pc=1: 0+2<1 false, stay 0 -> [0]
        // pc=2: 0+2<2 false, stay 0 -> [0]
        // pc=3: 0->2 (2<3), 2+2<3 false -> [0,2]
        // pc=4: 0->2, 2+2<4 false -> [0,2]
        // pc=5: 0->2->4, 4+2<5 false -> [0,2,4]
        // pc=6: 0->2->4, 4+2<6 false -> [0,2,4]
        // pc=7: 0->2->4->6, 6+2<7 false -> [0,2,4,6]
        for (int pageCount = 1; pageCount <= 7; pageCount++) {
            List<Integer> visited = new ArrayList<>();
            visited.add(0);
            for (int hop = 0; hop < 8; hop++) {
                int current = visited.get(visited.size() - 1);
                int next = JournalModel.nextPage(current, pageCount);
                if (next == current) {
                    break;
                }
                visited.add(next);
            }
            assertEquals(JournalModel.spreadStarts(pageCount), visited);
            int last = visited.get(visited.size() - 1);
            assertEquals(last, JournalModel.nextPage(last, pageCount));
            // Reverse index walk: prevPage (page >= 2 -> page - 2,
            // journalwindow.cpp:694 in :686-702) from last visits
            // the same starts in reverse index order down to 0.
            List<Integer> reversed = new ArrayList<>();
            int page = last;
            reversed.add(page);
            for (int hop = 0; hop < 8; hop++) {
                int prev = JournalModel.prevPage(page);
                if (prev == page) {
                    break;
                }
                reversed.add(prev);
                page = prev;
            }
            List<Integer> starts = JournalModel.spreadStarts(pageCount);
            assertEquals(starts.size(), reversed.size());
            for (int i = 0; i < starts.size(); i++) {
                assertEquals(starts.get(starts.size() - 1 - i), reversed.get(i));
            }
            assertEquals(0, page);
        }
        // pc=0: no spreads. nextPage from 0 stays 0, but 0 is not
        // a spread start (empty book; updateShowingPages
        // relPages == 0 branch, journalwindow.cpp:403-407).
        assertEquals(0, JournalModel.nextPage(0, 0));
        assertEquals(List.<Integer>of(), JournalModel.spreadStarts(0));
    }
}

