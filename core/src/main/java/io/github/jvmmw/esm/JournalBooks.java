package io.github.jvmmw.esm;

import java.util.function.Function;

/**
 * Journal, topic, quest and index book builders over
 * {@link BookTypeset}. Literal port of OpenMW journalbooks.cpp
 * @ f4bec41 (functors :13-146, builders :151-318; the header
 * colour is journalbooks.hpp:13).
 *
 * <p>OpenMW reads the GUI font size, text colours, month names
 * and the sDay string from settings and the window manager.
 * Those arrive here as constructor parameters. Hot-style
 * interactive ids are topic pointers upstream; Java uses the
 * topic id's hash code (journal index letters keep their
 * Unicode code point ids, as upstream).
 */
public final class JournalBooks {
    /** journalbooks.hpp:13 @ f4bec41. */
    public static final BookTypeset.Colour JOURNAL_HEADER_COLOUR = new BookTypeset.Colour(0.60f, 0.00f, 0.00f);
    private static final BookTypeset.Colour BLACK = new BookTypeset.Colour(0, 0, 0);

    /** TextColours journal link/topic colours (journalbooks.cpp:38, :252). */
    public record LinkColours(BookTypeset.Colour journalLink, BookTypeset.Colour journalLinkOver,
                              BookTypeset.Colour journalLinkPressed, BookTypeset.Colour journalTopic,
                              BookTypeset.Colour journalTopicOver, BookTypeset.Colour journalTopicPressed) {
    }

    private final JournalModel model;
    private final boolean russian;
    private final int guiFontSize;
    private final BookTypeset.Measurer measurer;
    private final BookTypeset.FontResolver fontResolver;
    private final String defaultFontName;
    private final LinkColours colours;
    private final Function<Integer, String> monthNamer;
    private final String dayTag;
    private int indexPagesCount;

    // OpenMW journalbooks.cpp:158-163 @ f4bec41 (JournalBooks
    // ctor stores model and encoding; the rest are the settings
    // and window-manager inputs above).
    public JournalBooks(JournalModel model, boolean russian, int guiFontSize,
                        BookTypeset.Measurer measurer, BookTypeset.FontResolver fontResolver,
                        String defaultFontName, LinkColours colours,
                        Function<Integer, String> monthNamer, String dayTag) {
        this.model = model;
        this.russian = russian;
        this.guiFontSize = guiFontSize;
        this.measurer = measurer;
        this.fontResolver = fontResolver;
        this.defaultFontName = defaultFontName;
        this.colours = colours;
        this.monthNamer = monthNamer;
        this.dayTag = dayTag;
    }

    public int indexPagesCount() {
        return indexPagesCount;
    }

    // OpenMW journalbooks.cpp:314-318 @ f4bec41
    // (createTypesetter uses a 240x320 page).
    private BookTypeset.Typesetter createTypesetter() {
        return BookTypeset.create(240, 320, measurer, fontResolver, defaultFontName);
    }

    // OpenMW journalbooks.cpp:151-156 @ f4bec41
    // (getCyrillicIndexPageCount): small fonts split the alphabet
    // 2x15, large fonts 3x10.
    public static int getCyrillicIndexPageCount(int fontSize) {
        return fontSize < 18 ? 2 : 3;
    }

    // OpenMW journalbooks.cpp:165-177 @ f4bec41
    // (createEmptyJournalBook). The "gone though" wording is
    // upstream's, kept literally.
    public BookTypeset.TypesetBook createEmptyJournalBook() {
        BookTypeset.Typesetter typesetter = createTypesetter();
        BookTypeset.Style header = typesetter.createStyle("", JOURNAL_HEADER_COLOUR);
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        typesetter.write(header, "You have no journal entries!");
        typesetter.lineBreak();
        typesetter.write(body, "You should have gone though the starting quest and got an initial quest.");
        return typesetter.complete();
    }

    // OpenMW journalbooks.cpp:179-189 @ f4bec41 (createJournalBook).
    public BookTypeset.TypesetBook createJournalBook() {
        BookTypeset.Typesetter typesetter = createTypesetter();
        BookTypeset.Style header = typesetter.createStyle("", JOURNAL_HEADER_COLOUR);
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        model.visitJournalEntries("", entry -> addJournalEntry(typesetter, body, header, true, entry));
        return typesetter.complete();
    }

    // OpenMW journalbooks.cpp:191-205 @ f4bec41 (createTopicBook).
    public BookTypeset.TypesetBook createTopicBook(String topicId) {
        BookTypeset.Typesetter typesetter = createTypesetter();
        BookTypeset.Style header = typesetter.createStyle("", JOURNAL_HEADER_COLOUR);
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        model.visitTopicName(topicId, topicName -> {
            typesetter.write(header, topicName);
            typesetter.sectionBreak();
        });
        BookTypeset.Content contentId = typesetter.addContent(", \"");
        model.visitTopicEntries(topicId, entry -> addTopicEntry(typesetter, body, contentId, entry));
        return typesetter.complete();
    }

    // OpenMW journalbooks.cpp:207-220 @ f4bec41 (createQuestBook).
    public BookTypeset.TypesetBook createQuestBook(String questName) {
        BookTypeset.Typesetter typesetter = createTypesetter();
        BookTypeset.Style header = typesetter.createStyle("", JOURNAL_HEADER_COLOUR);
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        typesetter.write(header, questName);
        typesetter.sectionBreak();
        model.visitJournalEntries(questName, entry -> addJournalEntry(typesetter, body, header, false, entry));
        return typesetter.complete();
    }

    // OpenMW journalbooks.cpp:222-230 @ f4bec41
    // (createTopicIndexBook).
    public BookTypeset.TypesetBook createTopicIndexBook() {
        BookTypeset.Typesetter typesetter = russian ? createCyrillicJournalIndex() : createLatinJournalIndex();
        return typesetter.complete();
    }

    // OpenMW journalbooks.cpp:232-265 @ f4bec41
    // (createLatinJournalIndex): always two columns of 13.
    private BookTypeset.Typesetter createLatinJournalIndex() {
        BookTypeset.Typesetter typesetter = BookTypeset.create(92, 260, measurer, fontResolver, defaultFontName);
        typesetter.setSectionAlignment(BookTypeset.Alignment.ALIGN_CENTER);
        indexPagesCount = 2;
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        for (int i = 0; i < 26; ++i) {
            char ch = (char) ('A' + i);
            String buffer = "( " + ch + " )";
            BookTypeset.Style style = typesetter.createHotStyle(body,
                    colours.journalTopic(), colours.journalTopicOver(), colours.journalTopicPressed(), ch);
            if (i == 13) {
                typesetter.sectionBreak();
            }
            typesetter.write(style, buffer);
            typesetter.lineBreak();
        }
        return typesetter;
    }

    // OpenMW journalbooks.cpp:267-312 @ f4bec41
    // (createCyrillicJournalIndex). Letters run U+0410..U+042F;
    // indices 26 (U+042A) and 28 (U+042C) are skipped because no
    // word starts with them, advancing the alphabet regardless.
    private BookTypeset.Typesetter createCyrillicJournalIndex() {
        BookTypeset.Typesetter typesetter = BookTypeset.create(92, 260, measurer, fontResolver, defaultFontName);
        typesetter.setSectionAlignment(BookTypeset.Alignment.ALIGN_CENTER);
        BookTypeset.Style body = typesetter.createStyle("", BLACK);
        indexPagesCount = getCyrillicIndexPageCount(guiFontSize);
        int sectionBreak = 30 / indexPagesCount;
        int ch = 0x0410;
        for (int i = 0; i < 32; ++i) {
            String buffer = "( " + (char) ch + " )";
            BookTypeset.Style style = typesetter.createHotStyle(body,
                    colours.journalTopic(), colours.journalTopicOver(), colours.journalTopicPressed(), ch);
            ch++;
            if (i == 26 || i == 28) {
                continue;
            }
            if (i % sectionBreak == 0) {
                typesetter.sectionBreak();
            }
            typesetter.write(style, buffer);
            typesetter.lineBreak();
        }
        return typesetter;
    }

    // OpenMW journalbooks.cpp:25-43 @ f4bec41 (AddSpan).
    private void addSpan(BookTypeset.Typesetter typesetter, BookTypeset.Style bodyStyle, JournalModel.Span span) {
        BookTypeset.Style style = bodyStyle;
        if (span.topicId() != null) {
            style = typesetter.createHotStyle(bodyStyle,
                    colours.journalLink(), colours.journalLinkOver(), colours.journalLinkPressed(),
                    span.topicId().hashCode());
        }
        typesetter.write(style, span.begin(), span.end());
    }

    // OpenMW journalbooks.cpp:45-62 @ f4bec41 (AddEntry).
    private void addEntry(BookTypeset.Typesetter typesetter, BookTypeset.Style bodyStyle,
                          JournalModel.EntryView entry) {
        typesetter.addContent(entry.body());
        entry.visitSpans(span -> addSpan(typesetter, bodyStyle, span));
    }

    // OpenMW journalbooks.cpp:64-89 @ f4bec41 (AddJournalEntry).
    private void addJournalEntry(BookTypeset.Typesetter typesetter, BookTypeset.Style bodyStyle,
                                 BookTypeset.Style headerStyle, boolean addHeader,
                                 JournalModel.JournalEntryView entry) {
        if (addHeader) {
            typesetter.write(headerStyle, entry.timestamp(monthNamer, dayTag));
            typesetter.lineBreak();
        }
        addEntry(typesetter, bodyStyle, entry);
        typesetter.sectionBreak(30);
    }

    // OpenMW journalbooks.cpp:91-117 @ f4bec41 (AddTopicEntry).
    // Writes source, the ", \"" begin quote (content chars 0-3),
    // the body, then the end quote (chars 2-3) of the same
    // content block.
    private void addTopicEntry(BookTypeset.Typesetter typesetter, BookTypeset.Style bodyStyle,
                               BookTypeset.Content contentId, JournalModel.TopicEntryView entry) {
        typesetter.write(bodyStyle, entry.source());
        typesetter.write(bodyStyle, 0, 3);
        addEntry(typesetter, bodyStyle, entry);
        typesetter.selectContent(contentId);
        typesetter.write(bodyStyle, 2, 3);
        typesetter.sectionBreak(30);
    }
}
