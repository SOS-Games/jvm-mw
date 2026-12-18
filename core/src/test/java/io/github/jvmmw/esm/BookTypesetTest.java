package io.github.jvmmw.esm;

import io.github.jvmmw.esm.BookTypeset.Alignment;
import io.github.jvmmw.esm.BookTypeset.Colour;
import io.github.jvmmw.esm.BookTypeset.Line;
import io.github.jvmmw.esm.BookTypeset.Page;
import io.github.jvmmw.esm.BookTypeset.Run;
import io.github.jvmmw.esm.BookTypeset.Section;
import io.github.jvmmw.esm.BookTypeset.Style;
import io.github.jvmmw.esm.BookTypeset.TypesetBook;
import io.github.jvmmw.esm.BookTypeset.Typesetter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Typesetter wrap, styles, sections, alignment, pagination, hit tests. */
class BookTypesetTest {
    // Fake measurer: word glyphs advance 10, spaces 5, line height 16.
    private static final BookTypeset.Measurer MEASURER = new BookTypeset.Measurer() {
        @Override
        public int advance(String font, int codePoint) {
            return codePoint == ' ' ? 5 : 10;
        }

        @Override
        public int fontHeight(String font) {
            return 16;
        }
    };
    private static final BookTypeset.FontResolver FONTS = name -> true;
    private static final String DEFAULT_FONT = "DefaultFont";
    private static final Colour BLACK = new Colour(0, 0, 0);
    private static final Colour RED = new Colour(1, 0, 0);
    private static final Colour BLUE = new Colour(0, 0, 1);

    private static Typesetter typesetter(int pageWidth, int pageHeight) {
        return BookTypeset.create(pageWidth, pageHeight, MEASURER, FONTS, DEFAULT_FONT);
    }

    private static List<String> runTexts(TypesetBook book) {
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

    // add_partial_text wrap (bookpage.cpp:629-676): page width 35.
    // "aa"=20; +space 5 + "bb"=20 -> 45 > 35, so "bb" wraps and the
    // pending space is dropped; likewise "cc" lands on line 3.
    // Each line is 16 tall: height 48, max width 20, one page.
    @Test
    void wrapsWordsAtPageWidth() {
        Typesetter typesetter = typesetter(35, 1000);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "aa bb cc");
        TypesetBook book = typesetter.complete();
        assertEquals(List.of("aa", "bb", "cc"), runTexts(book));
        assertEquals(1, book.sections().size());
        assertEquals(3, book.sections().get(0).lines.size());
        assertEquals(20, book.getSize()[0]);
        assertEquals(48, book.getSize()[1]);
        assertEquals(1, book.pageCount());
        assertEquals(new Page(0, 48), book.pages().get(0));
    }

    // bookpage.cpp:42-100 @ f4bec41: NBSP (0x00A0) is in neither
    // table; figure space (0x2007) and narrow NBSP (0x202F) and
    // ZWNBSP (0xFEFF) are spaces but not breaking spaces.
    @Test
    void spaceTables() {
        assertTrue(BookTypeset.ucsSpace(0x0020));
        assertTrue(BookTypeset.ucsSpace(0x2007));
        assertTrue(BookTypeset.ucsSpace(0x202F));
        assertTrue(BookTypeset.ucsSpace(0xFEFF));
        assertTrue(!BookTypeset.ucsSpace(0x00A0));
        assertTrue(BookTypeset.ucsBreakingSpace(0x0020));
        assertTrue(!BookTypeset.ucsBreakingSpace(0x2007));
        assertTrue(!BookTypeset.ucsBreakingSpace(0x202F));
        assertTrue(!BookTypeset.ucsBreakingSpace(0xFEFF));
        assertTrue(!BookTypeset.ucsBreakingSpace(0x00A0));
        assertTrue(BookTypeset.ucsLineBreak('\n'));
        assertTrue(BookTypeset.ucsCarriageReturn('\r'));
    }

    // Because NBSP is not a breaking space, "a<NBSP>b" is one
    // word (bookpage.cpp:609): a single run, 3 printable chars.
    @Test
    void nbspIsAWordCharacter() {
        Typesetter typesetter = typesetter(1000, 1000);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "a\u00A0b");
        TypesetBook book = typesetter.complete();
        assertEquals(List.of("a\u00A0b"), runTexts(book));
        assertEquals(3, book.sections().get(0).lines.get(0).runs.get(0).printableChars);
    }

    // bookpage.cpp:353-401 @ f4bec41: createStyle dedupes on
    // font+colours; createHotStyle dedupes only when not unique.
    @Test
    void styleDedupAndUniqueHotStyles() {
        Typesetter typesetter = typesetter(100, 100);
        Style first = typesetter.createStyle("", RED);
        assertEquals("Journalbook DefaultFont", first.fontName);
        assertSame(first, typesetter.createStyle("", RED));
        assertNotSame(first, typesetter.createStyle("", BLUE));
        assertSame(first, typesetter.createStyle("DefaultFont", RED, true));
        assertNotSame(first, typesetter.createStyle("DefaultFont", RED, false));

        Style hotA = typesetter.createHotStyle(first, RED, BLUE, BLACK, 7);
        Style hotB = typesetter.createHotStyle(first, RED, BLUE, BLACK, 7);
        assertNotSame(hotA, hotB);
        assertSame(hotA, typesetter.createHotStyle(first, RED, BLUE, BLACK, 7, false));
        assertTrue(typesetter.book().affectedFont(hotA) != null);
        assertEquals("Journalbook DefaultFont", typesetter.book().affectedFont(hotA));
        assertNull(typesetter.book().affectedFont(new Style()));
    }

    // bookpage.cpp:410-439, :713 @ f4bec41: span writes into the
    // selected content; reselecting another content breaks run
    // merging even at a contiguous offset, because the ranges
    // point into different buffers.
    @Test
    void contentSelectionAndSpanWrites() {
        Typesetter typesetter = typesetter(1000, 1000);
        Style style = typesetter.createStyle("", BLACK);
        BookTypeset.Content first = typesetter.addContent("abcdef");
        typesetter.write(style, 0, 3);
        typesetter.addContent("XYZ");
        typesetter.write(style, 0, 3);
        typesetter.selectContent(first);
        typesetter.write(style, 3, 6);
        TypesetBook book = typesetter.complete();
        assertEquals(List.of("abc", "XYZ", "def"), runTexts(book));
        Line line = book.sections().get(0).lines.get(0);
        assertEquals(3, line.runs.size());
    }

    // bookpage.cpp:451-464 @ f4bec41: sectionBreak(30) pushes the
    // book bottom to lastSection.bottom + 30 = 16 + 30 = 46, so
    // the next section's line starts at top 46 and ends at 62.
    // Both sections fit one 1000px page: page (0, 62).
    @Test
    void sectionBreakMargin() {
        Typesetter typesetter = typesetter(100, 1000);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "aa");
        typesetter.sectionBreak(30);
        typesetter.write(style, "bb");
        TypesetBook book = typesetter.complete();
        assertEquals(2, book.sections().size());
        assertEquals(46, book.sections().get(1).lines.get(0).rect.top);
        assertEquals(62, book.getSize()[1]);
        assertEquals(List.of(new Page(0, 62)), book.pages());
    }

    // bookpage.cpp:475-506 @ f4bec41: alignment shifts whole
    // lines in complete(). Line width 20, page width 100, excess
    // 80: center puts left at 80/2 = 40, right at 80.
    @Test
    void alignmentOffsets() {
        Typesetter typesetter = typesetter(100, 1000);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.setSectionAlignment(Alignment.ALIGN_CENTER);
        typesetter.write(style, "aa");
        typesetter.sectionBreak();
        typesetter.setSectionAlignment(Alignment.ALIGN_RIGHT);
        typesetter.write(style, "bb");
        TypesetBook book = typesetter.complete();
        Line centered = book.sections().get(0).lines.get(0);
        assertEquals(40, centered.rect.left);
        assertEquals(60, centered.rect.right);
        Line right = book.sections().get(1).lines.get(0);
        assertEquals(80, right.rect.left);
        assertEquals(100, right.rect.right);
    }

    // bookpage.cpp:514-536 @ f4bec41: a section that fits a page
    // whole (height 32 <= 40) but not the space left (24) moves
    // to the next page intact: pages (0,16) and (16,48).
    @Test
    void sectionKeptTogether() {
        Typesetter typesetter = typesetter(100, 40);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "aa");
        typesetter.sectionBreak();
        typesetter.write(style, "bb\ncc");
        TypesetBook book = typesetter.complete();
        assertEquals(List.of(new Page(0, 16), new Page(16, 48)), book.pages());
    }

    // bookpage.cpp:538-569 @ f4bec41: one 5-line section (height
    // 80) on 40px pages. The over-height branch first emits the
    // empty page (0,0) (curPageStart == curPageStop at entry),
    // then splits at lines ending past 40 (top 32) and past 72
    // (top 64), leaving (64,80): 4 pages in all.
    @Test
    void longSectionSplitting() {
        Typesetter typesetter = typesetter(100, 40);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "a\nb\nc\nd\ne");
        TypesetBook book = typesetter.complete();
        assertEquals(List.of(new Page(0, 0), new Page(0, 32), new Page(32, 64), new Page(64, 80)), book.pages());
        assertEquals(4, book.pageCount());
    }

    // bookpage.cpp:181-191 @ f4bec41: setColour bounds-checks
    // silently and recolours the shared style.
    @Test
    void setColourBoundsAndSharedStyle() {
        Typesetter typesetter = typesetter(100, 1000);
        Style style = typesetter.createStyle("", BLACK);
        typesetter.write(style, "aa");
        TypesetBook book = typesetter.complete();
        book.setColour(9, 0, 0, RED);
        book.setColour(0, 9, 0, RED);
        book.setColour(0, 0, 9, RED);
        assertEquals(BLACK, style.normalColour);
        book.setColour(0, 0, 0, RED);
        assertEquals(RED, style.normalColour);
    }

    // bookpage.cpp:239-293 @ f4bec41: "aa" occupies x 0..20,
    // y 0..16 with interactive id 7. hitTest(25,8) misses
    // (25 >= 20); hitTestWithMargin steps left to x=19 at margin
    // 6 (25-6=19 < 20) and hits. Non-interactive text never hits
    // with margin.
    @Test
    void hitTestAndMargin() {
        Typesetter typesetter = typesetter(100, 1000);
        Style base = typesetter.createStyle("", BLACK);
        Style hot = typesetter.createHotStyle(base, RED, BLUE, BLACK, 7);
        typesetter.write(hot, "aa");
        TypesetBook book = typesetter.complete();
        assertSame(hot, book.hitTest(10, 8));
        assertNull(book.hitTest(25, 8));
        assertSame(hot, book.hitTestWithMargin(25, 8));
        assertNull(book.hitTestWithMargin(100, 8));

        Typesetter plain = typesetter(100, 1000);
        Style plainStyle = plain.createStyle("", BLACK);
        plain.write(plainStyle, "aa");
        TypesetBook plainBook = plain.complete();
        assertSame(plainStyle, plainBook.hitTest(10, 8));
        assertNull(plainBook.hitTestWithMargin(10, 8));
        assertNull(plainBook.hitTestWithMargin(15, 8));
    }
}
