package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Formatted, paginated document model and its typesetter, without
 * any rendering. Literal port of the document half of OpenMW
 * bookpage.cpp @ f4bec41: the ucs predicates (:32-100), StyleImpl
 * match/partialMatch (:126-146), TypesetBookImpl (:181-301) and
 * Typesetter (:339-734). The MyGUI glyph-vertex rendering half of
 * bookpage.cpp stays unported.
 *
 * <p>OpenMW measures glyphs through MyGUI fonts, summing
 * advance+bearingX per glyph and scaling by font height over the
 * GUI font size (bookpage.cpp:17-30, :601-613). Java has no
 * MwFont-backed measurer yet, so metrics arrive through the
 * injected {@link Measurer}: advance already includes the bearing,
 * and returns 0 for a missing glyph, mirroring the empty optional
 * in OpenMW. Font existence (the FontManager lookup at :368-370)
 * arrives through {@link FontResolver}, and the default font name
 * (FontManager::getDefaultFont at :357) as a constructor input.
 *
 * <p>OpenMW ranges are byte points into stored content buffers;
 * this port uses char indices into the content strings, which
 * agree on ASCII text. Run merging therefore also compares content
 * identity, the Java form of comparing buffer pointers.
 */
public final class BookTypeset {
    private BookTypeset() {
    }

    /** Glyph metrics at the configured GUI font size. */
    public interface Measurer {
        /** advance+bearingX for one code point; 0 when missing. */
        int advance(String font, int codePoint);

        /** Line height for a font. */
        int fontHeight(String font);
    }

    /** Stands in for MyGUI::FontManager::getByName. */
    public interface FontResolver {
        boolean exists(String fontName);
    }

    /** MyGUI::Colour as three float components. */
    public record Colour(float red, float green, float blue) {
    }

    /** bookpage.hpp:46-51 @ f4bec41. */
    public enum Alignment {
        ALIGN_LEFT(-1),
        ALIGN_CENTER(0),
        ALIGN_RIGHT(1);

        public final int value;

        Alignment(int value) {
            this.value = value;
        }
    }

    /** Mutable integer rect, MyGUI::IntRect. */
    public static final class Rect {
        public int left;
        public int top;
        public int right;
        public int bottom;

        public Rect(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() {
            return right - left;
        }

        public int height() {
            return bottom - top;
        }
    }

    /** bookpage.cpp:149-155 @ f4bec41, with a content handle. */
    public static final class Run {
        public Style style;
        public Content content;
        public int begin;
        public int end;
        public int left;
        public int right;
        public int printableChars;

        /** The run's slice of its content block. */
        public String text() {
            return content.text.substring(begin, end);
        }
    }

    /** bookpage.cpp:157-161 @ f4bec41. */
    public static final class Line {
        public final List<Run> runs = new ArrayList<>();
        public Rect rect = new Rect(0, 0, 0, 0);
    }

    /** bookpage.cpp:163-167 @ f4bec41. */
    public static final class Section {
        public final List<Line> lines = new ArrayList<>();
        public Rect rect = new Rect(0, 0, 0, 0);
    }

    /** One page's top/bottom window, bookpage.cpp:173 @ f4bec41. */
    public record Page(int first, int second) {
    }

    /** A stored, unlaid content block (TypesetBook::Content). */
    public static final class Content {
        public final String text;

        Content(String text) {
            this.text = text;
        }
    }

    /** bookpage.cpp:118-147 @ f4bec41 (StyleImpl). */
    public static final class Style {
        public String fontName;
        public Colour hotColour;
        public Colour activeColour;
        public Colour normalColour;
        public long interactiveId;

        // OpenMW bookpage.cpp:133-139 @ f4bec41. The IFont*
        // overload (:126-131) compared font pointers; Java
        // compares the resource name it resolved the font from.
        public boolean match(String tstFont, Colour tstHotColour, Colour tstActiveColour,
                             Colour tstNormalColour, long tstInteractiveId) {
            return fontName.equals(tstFont) && partialMatch(tstHotColour, tstActiveColour, tstNormalColour, tstInteractiveId);
        }

        // OpenMW bookpage.cpp:141-146 @ f4bec41.
        public boolean partialMatch(Colour tstHotColour, Colour tstActiveColour,
                                    Colour tstNormalColour, long tstInteractiveId) {
            return hotColour.equals(tstHotColour) && activeColour.equals(tstActiveColour)
                    && normalColour.equals(tstNormalColour) && interactiveId == tstInteractiveId;
        }
    }

    /** bookpage.cpp:114-303 @ f4bec41 (TypesetBookImpl). */
    public static final class TypesetBook {
        final List<Page> pages = new ArrayList<>();
        final List<Section> sections = new ArrayList<>();
        final List<Content> contents = new ArrayList<>();
        final List<Style> styles = new ArrayList<>();
        Rect rect = new Rect(0, 0, 0, 0);

        public List<Page> pages() {
            return Collections.unmodifiableList(pages);
        }

        public List<Section> sections() {
            return Collections.unmodifiableList(sections);
        }

        public List<Style> styles() {
            return Collections.unmodifiableList(styles);
        }

        public Rect rect() {
            return rect;
        }

        // OpenMW bookpage.cpp:205 @ f4bec41.
        public int pageCount() {
            return pages.size();
        }

        // OpenMW bookpage.cpp:207-210 @ f4bec41: {max line width,
        // total height before pagination}.
        public int[] getSize() {
            return new int[] {rect.width(), rect.height()};
        }

        // OpenMW bookpage.cpp:181-191 @ f4bec41. Out-of-range
        // indices are silently ignored, and the colour lands on
        // the shared style, recolouring every run that uses it.
        public void setColour(int section, int line, int run, Colour colour) {
            if (section >= sections.size()) {
                return;
            }
            if (line >= sections.get(section).lines.size()) {
                return;
            }
            if (run >= sections.get(section).lines.get(line).runs.size()) {
                return;
            }
            sections.get(section).lines.get(line).runs.get(run).style.normalColour = colour;
        }

        @FunctionalInterface
        public interface RunVisitor {
            void visit(Section section, Line line, Run run);
        }

        // OpenMW bookpage.cpp:212-230 @ f4bec41. Note the section
        // skip tests the book rect's bottom, not the section's;
        // preserved literally. A null font visits every run.
        public void visitRuns(int top, int bottom, String font, RunVisitor visitor) {
            for (Section section : sections) {
                if (top >= rect.bottom || bottom <= section.rect.top) {
                    continue;
                }
                for (Line line : section.lines) {
                    if (top >= line.rect.bottom || bottom <= line.rect.top) {
                        continue;
                    }
                    for (Run run : line.runs) {
                        if (font == null || font.equals(run.style.fontName)) {
                            visitor.visit(section, line, run);
                        }
                    }
                }
            }
        }

        // OpenMW bookpage.cpp:232-236 @ f4bec41.
        public void visitRuns(int top, int bottom, RunVisitor visitor) {
            visitRuns(top, bottom, null, visitor);
        }

        // OpenMW bookpage.cpp:266-293 @ f4bec41.
        public Style hitTest(int left, int top) {
            for (Section section : sections) {
                if (top < section.rect.top || top >= section.rect.bottom) {
                    continue;
                }
                int left1 = left - section.rect.left;
                for (Line line : section.lines) {
                    if (top < line.rect.top || top >= line.rect.bottom) {
                        continue;
                    }
                    int left2 = left1 - line.rect.left;
                    for (Run run : line.runs) {
                        if (left2 < run.left || left2 >= run.right) {
                            continue;
                        }
                        return run.style;
                    }
                }
            }
            return null;
        }

        // OpenMW bookpage.cpp:239-264 @ f4bec41. Only interactive
        // hits count; the search expands up to 9px in the order
        // top, bottom, left, right at each margin.
        public Style hitTestWithMargin(int left, int top) {
            Style hit = hitTest(left, top);
            if (hit != null && hit.interactiveId != 0) {
                return hit;
            }
            int maxMargin = 10;
            for (int margin = 1; margin < maxMargin; ++margin) {
                for (int i = 0; i < 4; ++i) {
                    if (i == 0) {
                        hit = hitTest(left, top - margin);
                    } else if (i == 1) {
                        hit = hitTest(left, top + margin);
                    } else if (i == 2) {
                        hit = hitTest(left - margin, top);
                    } else {
                        hit = hitTest(left + margin, top);
                    }
                    if (hit != null && hit.interactiveId != 0) {
                        return hit;
                    }
                }
            }
            return null;
        }

        // OpenMW bookpage.cpp:295-301 @ f4bec41: the font of a
        // style this book created, else null.
        public String affectedFont(Style style) {
            for (Style s : styles) {
                if (s == style) {
                    return s.fontName;
                }
            }
            return null;
        }
    }

    /** bookpage.cpp:308-322 @ f4bec41 (PartialText). */
    private static final class PartialText {
        final Style style;
        final Content content;
        final int begin;
        final int end;
        final int width;

        PartialText(Style style, Content content, int begin, int end, int width) {
            this.style = style;
            this.content = content;
            this.begin = begin;
            this.end = end;
            this.width = width;
        }
    }

    /** bookpage.cpp:306-734 @ f4bec41 (Typesetter). */
    public static final class Typesetter {
        private final int pageWidth;
        private final int pageHeight;
        private final Measurer measurer;
        private final FontResolver fontResolver;
        private final String defaultFontName;

        private final TypesetBook book = new TypesetBook();
        private Section section;
        private Line line;
        private Run run;

        private final List<Alignment> sectionAlignment = new ArrayList<>();
        private final List<PartialText> partialWhitespace = new ArrayList<>();
        private final List<PartialText> partialWord = new ArrayList<>();

        private Content currentContent;
        private Alignment currentAlignment = Alignment.ALIGN_LEFT;

        Typesetter(int pageWidth, int pageHeight, Measurer measurer, FontResolver fontResolver, String defaultFontName) {
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
            this.measurer = measurer;
            this.fontResolver = fontResolver;
            this.defaultFontName = defaultFontName;
        }

        public TypesetBook book() {
            return book;
        }

        // OpenMW bookpage.cpp:353-380 @ f4bec41.
        public Style createStyle(String fontName, Colour colour) {
            return createStyle(fontName, colour, true);
        }

        public Style createStyle(String fontName, Colour colour, boolean useBookFont) {
            String fullFontName;
            if (fontName.isEmpty()) {
                fullFontName = defaultFontName;
            } else {
                fullFontName = fontName;
            }
            if (useBookFont) {
                fullFontName = "Journalbook " + fullFontName;
            }
            for (Style style : book.styles) {
                if (style.match(fullFontName, colour, colour, colour, 0)) {
                    return style;
                }
            }
            if (!fontResolver.exists(fullFontName)) {
                throw new IllegalStateException("can't find font " + fullFontName);
            }
            Style style = new Style();
            style.fontName = fullFontName;
            style.hotColour = colour;
            style.activeColour = colour;
            style.normalColour = colour;
            style.interactiveId = 0;
            book.styles.add(style);
            return style;
        }

        // OpenMW bookpage.cpp:382-401 @ f4bec41.
        public Style createHotStyle(Style baseStyle, Colour normalColour, Colour hoverColour,
                                    Colour activeColour, long id) {
            return createHotStyle(baseStyle, normalColour, hoverColour, activeColour, id, true);
        }

        public Style createHotStyle(Style baseStyle, Colour normalColour, Colour hoverColour,
                                    Colour activeColour, long id, boolean unique) {
            if (!unique) {
                for (Style style : book.styles) {
                    if (style.match(baseStyle.fontName, hoverColour, activeColour, normalColour, id)) {
                        return style;
                    }
                }
            }
            Style style = new Style();
            style.fontName = baseStyle.fontName;
            style.hotColour = hoverColour;
            style.activeColour = activeColour;
            style.normalColour = normalColour;
            style.interactiveId = id;
            book.styles.add(style);
            return style;
        }

        // OpenMW bookpage.cpp:403-408 @ f4bec41.
        public void write(Style style, String text) {
            Content content = addToBook(text);
            writeImpl(style, content, 0, content.text.length());
        }

        // OpenMW bookpage.cpp:410-420 @ f4bec41.
        public Content addContent(String text) {
            return addContent(text, true);
        }

        public Content addContent(String text, boolean select) {
            addPartialText();
            Content content = addToBook(text);
            if (select) {
                currentContent = content;
            }
            return content;
        }

        // OpenMW bookpage.cpp:422-427 @ f4bec41.
        public void selectContent(Content contentHandle) {
            addPartialText();
            currentContent = contentHandle;
        }

        // OpenMW bookpage.cpp:429-439 @ f4bec41. The asserts there
        // (selected content, in-range span) throw here instead.
        public void write(Style style, int begin, int end) {
            if (currentContent == null) {
                throw new IllegalStateException("write without selected content");
            }
            if (begin < 0 || end > currentContent.text.length() || begin > currentContent.text.length()) {
                throw new IllegalArgumentException("write span out of content bounds");
            }
            writeImpl(style, currentContent, begin, end);
        }

        // OpenMW bookpage.cpp:441-449 @ f4bec41. The margin is
        // asserted to be 0 there and otherwise ignored.
        public void lineBreak() {
            lineBreak(0f);
        }

        public void lineBreak(float margin) {
            addPartialText();
            run = null;
            line = null;
        }

        // OpenMW bookpage.cpp:451-464 @ f4bec41.
        public void sectionBreak() {
            sectionBreak(0);
        }

        public void sectionBreak(int margin) {
            addPartialText();
            if (!book.sections.isEmpty()) {
                run = null;
                line = null;
                section = null;
                if (book.rect.bottom < (book.sections.get(book.sections.size() - 1).rect.bottom + margin)) {
                    book.rect.bottom = (book.sections.get(book.sections.size() - 1).rect.bottom + margin);
                }
            }
        }

        // OpenMW bookpage.cpp:466-473 @ f4bec41.
        public void setSectionAlignment(Alignment alignment) {
            addPartialText();
            if (section != null) {
                sectionAlignment.set(sectionAlignment.size() - 1, alignment);
            }
            currentAlignment = alignment;
        }

        // OpenMW bookpage.cpp:475-576 @ f4bec41. Alignment is
        // applied first, then sections are kept together on pages
        // where they fit and split line by line where they do not.
        // Note the split loop never advances when a section's
        // first line is taller than the page (splitPos stays at
        // curPageStart); OpenMW has the same behaviour.
        public TypesetBook complete() {
            int curPageStart = 0;
            int curPageStop = 0;
            addPartialText();
            for (int si = 0; si < book.sections.size(); si++) {
                Section section = book.sections.get(si);
                Alignment sa = sectionAlignment.get(si);
                for (Line line : section.lines) {
                    int width = line.rect.width();
                    int excess = pageWidth - width;
                    switch (sa) {
                        case ALIGN_CENTER:
                            line.rect.left = excess / 2;
                            break;
                        case ALIGN_RIGHT:
                            line.rect.left = excess;
                            break;
                        default:
                        case ALIGN_LEFT:
                            line.rect.left = 0;
                            break;
                    }
                    line.rect.right = line.rect.left + width;
                }
                if (curPageStop == curPageStart) {
                    curPageStart = section.rect.top;
                    curPageStop = section.rect.top;
                }
                int spaceLeft = pageHeight - (curPageStop - curPageStart);
                int sectionHeight = section.rect.height();
                // NOT section height: accounts for section breaks.
                int spaceRequired = (section.rect.bottom - curPageStop);
                if (curPageStart == curPageStop) {
                    spaceRequired = section.rect.height();
                }
                if (spaceRequired <= pageHeight) {
                    if (spaceRequired > spaceLeft) {
                        // The section won't completely fit on the
                        // current page. Finish it and start a new one.
                        book.pages.add(new Page(curPageStart, curPageStop));
                        curPageStart = section.rect.top;
                        curPageStop = section.rect.bottom;
                    } else {
                        curPageStop = section.rect.bottom;
                    }
                } else {
                    book.pages.add(new Page(curPageStart, curPageStop));
                    curPageStart = section.rect.top;
                    curPageStop = section.rect.bottom;
                    // Split the section.
                    int sectionHeightLeft = sectionHeight;
                    while (sectionHeightLeft >= pageHeight) {
                        int splitPos = curPageStop;
                        for (Line line : section.lines) {
                            if (line.rect.bottom > curPageStart + pageHeight) {
                                splitPos = line.rect.top;
                                break;
                            }
                        }
                        book.pages.add(new Page(curPageStart, splitPos));
                        curPageStart = splitPos;
                        curPageStop = splitPos;
                        sectionHeightLeft = (section.rect.bottom - splitPos);
                    }
                    curPageStop = section.rect.bottom;
                }
            }
            if (curPageStart != curPageStop) {
                book.pages.add(new Page(curPageStart, curPageStop));
            }
            return book;
        }

        // OpenMW bookpage.cpp:578-627 @ f4bec41. Tokenises
        // whitespace and word runs; a missing glyph contributes
        // width 0 (Measurer.advance contract).
        private void writeImpl(Style style, Content content, int begin, int end) {
            String text = content.text;
            int i = begin;
            while (i < end) {
                int cp = text.codePointAt(i);
                if (ucsLineBreak(cp)) {
                    addPartialText();
                    i += Character.charCount(cp);
                    line = null;
                    run = null;
                    continue;
                }
                if (ucsBreakingSpace(cp) && !partialWord.isEmpty()) {
                    addPartialText();
                }
                int wordWidth = 0;
                int spaceWidth = 0;
                int lead = i;
                while (i < end) {
                    int c = text.codePointAt(i);
                    if (ucsLineBreak(c) || !ucsBreakingSpace(c)) {
                        break;
                    }
                    spaceWidth += measurer.advance(style.fontName, c);
                    i += Character.charCount(c);
                }
                int origin = i;
                while (i < end) {
                    int c = text.codePointAt(i);
                    if (ucsLineBreak(c) || ucsBreakingSpace(c)) {
                        break;
                    }
                    wordWidth += measurer.advance(style.fontName, c);
                    i += Character.charCount(c);
                }
                int extent = i;
                if (lead == extent) {
                    break;
                }
                if (lead != origin) {
                    partialWhitespace.add(new PartialText(style, content, lead, origin, spaceWidth));
                }
                if (origin != extent) {
                    partialWord.add(new PartialText(style, content, origin, extent, wordWidth));
                }
            }
        }

        // OpenMW bookpage.cpp:629-676 @ f4bec41. OpenMW takes the
        // line height from Settings::gui().mFontSize for every
        // run (:634); here it comes from the injected measurer
        // per style font.
        private void addPartialText() {
            if (partialWhitespace.isEmpty() && partialWord.isEmpty()) {
                return;
            }
            int spaceWidth = 0;
            int wordWidth = 0;
            for (PartialText partialText : partialWhitespace) {
                spaceWidth += partialText.width;
            }
            for (PartialText partialText : partialWord) {
                wordWidth += partialText.width;
            }
            int left = line != null ? line.rect.right : 0;
            if (left + spaceWidth + wordWidth > pageWidth) {
                // Overflow: pending whitespace is dropped whole.
                line = null;
                run = null;
                left = 0;
            } else {
                for (PartialText partialText : partialWhitespace) {
                    int top = line != null ? line.rect.top : book.rect.bottom;
                    int fontHeight = measurer.fontHeight(partialText.style.fontName);
                    appendRun(partialText.style, partialText.content, partialText.begin, partialText.end,
                            0, left + partialText.width, top + fontHeight);
                    left = line.rect.right;
                }
            }
            for (PartialText partialText : partialWord) {
                int top = line != null ? line.rect.top : book.rect.bottom;
                int fontHeight = measurer.fontHeight(partialText.style.fontName);
                int numChars = partialText.end - partialText.begin;
                appendRun(partialText.style, partialText.content, partialText.begin, partialText.end,
                        numChars, left + partialText.width, top + fontHeight);
                left = line.rect.right;
            }
            partialWhitespace.clear();
            partialWord.clear();
        }

        // OpenMW bookpage.cpp:678-733 @ f4bec41.
        private void appendRun(Style style, Content content, int begin, int end, int pc, int right, int bottom) {
            if (section == null) {
                section = new Section();
                section.rect = new Rect(0, book.rect.bottom, 0, book.rect.bottom);
                book.sections.add(section);
                sectionAlignment.add(currentAlignment);
            }
            if (line == null) {
                line = new Line();
                line.rect = new Rect(0, section.rect.bottom, 0, book.rect.bottom);
                section.lines.add(line);
            }
            if (book.rect.right < right) {
                book.rect.right = right;
            }
            if (book.rect.bottom < bottom) {
                book.rect.bottom = bottom;
            }
            if (section.rect.right < right) {
                section.rect.right = right;
            }
            if (section.rect.bottom < bottom) {
                section.rect.bottom = bottom;
            }
            if (line.rect.right < right) {
                line.rect.right = right;
            }
            if (line.rect.bottom < bottom) {
                line.rect.bottom = bottom;
            }
            if (run == null || run.style != style || run.content != content || run.end != begin) {
                int left = run != null ? run.right : line.rect.left;
                run = new Run();
                run.style = style;
                run.content = content;
                run.begin = begin;
                run.end = end;
                run.left = left;
                run.right = right;
                run.printableChars = pc;
                line.runs.add(run);
            } else {
                run.right = right;
                run.end = end;
                run.printableChars += pc;
            }
        }

        // OpenMW bookpage.cpp:195-203 @ f4bec41 (book-side
        // addContent; unlike the typesetter's, it does not flush).
        private Content addToBook(String text) {
            Content content = new Content(text);
            book.contents.add(content);
            return content;
        }
    }

    // OpenMW bookpage.cpp:736-739 @ f4bec41
    // (BookTypesetter::create), with the measurer and font inputs
    // Java cannot supply yet as parameters.
    public static Typesetter create(int pageWidth, int pageHeight, Measurer measurer,
                                    FontResolver fontResolver, String defaultFontName) {
        return new Typesetter(pageWidth, pageHeight, measurer, fontResolver, defaultFontName);
    }

    // OpenMW bookpage.cpp:32-35 @ f4bec41.
    public static boolean ucsLineBreak(int codePoint) {
        return codePoint == '\n';
    }

    // OpenMW bookpage.cpp:37-40 @ f4bec41.
    public static boolean ucsCarriageReturn(int codePoint) {
        return codePoint == '\r';
    }

    // OpenMW bookpage.cpp:42-71 @ f4bec41. Normal no-break space
    // (0x00A0) is deliberately absent: Morrowind compatibility
    // requires rendering its glyph.
    public static boolean ucsSpace(int codePoint) {
        switch (codePoint) {
            case 0x0020:
            case 0x1680:
            case 0x180E:
            case 0x2000:
            case 0x2001:
            case 0x2002:
            case 0x2003:
            case 0x2004:
            case 0x2005:
            case 0x2006:
            case 0x2007:
            case 0x2008:
            case 0x2009:
            case 0x200A:
            case 0x200B:
            case 0x202F:
            case 0x205F:
            case 0x3000:
            case 0xFEFF:
                return true;
            default:
                return false;
        }
    }

    // OpenMW bookpage.cpp:73-100 @ f4bec41. No-break spaces
    // (0x00A0, 0x202F, 0xFEFF) and figure space (0x2007) are not
    // breaking spaces.
    public static boolean ucsBreakingSpace(int codePoint) {
        switch (codePoint) {
            case 0x0020:
            case 0x1680:
            case 0x180E:
            case 0x2000:
            case 0x2001:
            case 0x2002:
            case 0x2003:
            case 0x2004:
            case 0x2005:
            case 0x2006:
            case 0x2008:
            case 0x2009:
            case 0x200A:
            case 0x200B:
            case 0x205F:
            case 0x3000:
                return true;
            default:
                return false;
        }
    }
}
