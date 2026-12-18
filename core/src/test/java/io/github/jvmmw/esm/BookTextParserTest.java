package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** BookTextParser events, attributes and OpenMW quirks. */
class BookTextParserTest {
    // formatting.cpp:105-121 @ f4bec41: Br/P append newlines to the
    // buffer but do not flush it (only P with attributes and other
    // tags flush), so ready text arrives whole at EOF:
    // "a" + "\n" (br) + "b" + "\n\n" (p) + "c" = "a\nb\n\nc".
    @Test
    void brPTagsBufferUntilEof() {
        BookTextParser parser = new BookTextParser("a<br>b<p>c", false);
        assertEquals(BookTextParser.Event.BR_TAG, parser.next());
        assertEquals("", parser.getReadyText());
        assertEquals(BookTextParser.Event.P_TAG, parser.next());
        assertEquals("", parser.getReadyText());
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("a\nb\n\nc", parser.getReadyText());
    }

    // formatting.cpp:166-226 @ f4bec41: quoted and unquoted
    // attribute values; closing tags carry no attributes.
    @Test
    void attributesQuotedUnquotedAndClosing() {
        BookTextParser parser = new BookTextParser("<font color=\"#FF0000\" face=Book size='2'>x</font>", false);
        assertEquals(BookTextParser.Event.FONT_TAG, parser.next());
        assertFalse(parser.isClosingTag());
        assertEquals("#FF0000", parser.getAttributes().get("color"));
        assertEquals("Book", parser.getAttributes().get("face"));
        assertEquals("2", parser.getAttributes().get("size"));
        assertEquals(BookTextParser.Event.FONT_TAG, parser.next());
        assertTrue(parser.isClosingTag());
        assertTrue(parser.getAttributes().isEmpty());
        assertEquals("x", parser.getReadyText());
    }

    // formatting.cpp:83-90 @ f4bec41: "[pagebreak]\n" flushes the
    // buffer and returns PageBreak; afterwards Br stops being
    // suppressed (ignoreNewlineTags=false), so ready text is
    // "\n" (br) + "x".
    @Test
    void pageBreakFlushesAndUnsilencesBr() {
        BookTextParser parser = new BookTextParser("a[pagebreak]\n<br>x", false);
        assertEquals(BookTextParser.Event.PAGE_BREAK, parser.next());
        assertEquals("a", parser.getReadyText());
        assertEquals(BookTextParser.Event.BR_TAG, parser.next());
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("\nx", parser.getReadyText());
    }

    // formatting.cpp:29,107-115 @ f4bec41: before any plain text a
    // leading Br is suppressed (ignoreNewlineTags starts true).
    @Test
    void leadingBrSuppressedBeforePlainText() {
        BookTextParser parser = new BookTextParser("<br>x", false);
        assertEquals(BookTextParser.Event.BR_TAG, parser.next());
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("x", parser.getReadyText());
    }

    // formatting.cpp:39-57 @ f4bec41: shrink ends plain text at
    // the last <br>/<p>. "ab<br>cd<p>ef": last tag <p> starts at
    // index 8, so buffered chars are indices 0..7 = "ab", then the
    // br newline and "cd", then the p "\n\n": "ab\ncd\n\n".
    // Chars at 10..11 ("ef") are past plainTextEnd and skipped.
    @Test
    void shrinkTruncatesAfterLastTag() {
        BookTextParser parser = new BookTextParser("ab<br>cd<p>ef", true);
        assertEquals(BookTextParser.Event.BR_TAG, parser.next());
        assertEquals(BookTextParser.Event.P_TAG, parser.next());
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("ab\ncd\n\n", parser.getReadyText());
    }

    // formatting.cpp:45-54 @ f4bec41 quirk: with shrink and no
    // <br>/<p> at all, both rfinds miss equally, plainTextEnd
    // stays 0 and no plain text is ever buffered.
    @Test
    void shrinkWithoutTagsBuffersNothing() {
        BookTextParser parser = new BookTextParser("ab", true);
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("", parser.getReadyText());
    }

    // formatting.cpp:37 @ f4bec41: all '\r' removed up front;
    // formatting.cpp:134-140: a leading '\n' is swallowed while
    // ignoreLineEndings holds, later ones are kept once plain
    // text has cleared it. "a\r\nb" -> "a\nb" -> ready "a\nb".
    @Test
    void carriageReturnsStrippedAndLeadingNewlineSwallowed() {
        BookTextParser parser = new BookTextParser("a\r\nb", false);
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("a\nb", parser.getReadyText());

        BookTextParser leading = new BookTextParser("\na\rb", false);
        assertEquals(BookTextParser.Event.EOF, leading.next());
        assertEquals("ab", leading.getReadyText());
    }

    // formatting.cpp:33-35 @ f4bec41: the defines fixer runs on
    // the whole text before parsing.
    @Test
    void definesFixerHookRunsFirst() {
        BookTextParser parser = new BookTextParser("say @x@", false, t -> t.replace("@x@", "hi"));
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("say hi", parser.getReadyText());
    }

    // formatting.cpp:96-97 and :204-205 @ f4bec41: unterminated
    // tag and unterminated quote both throw.
    @Test
    void unterminatedTagAndQuoteThrow() {
        BookTextParser tag = new BookTextParser("abc<def", false);
        IllegalStateException tagError = assertThrows(IllegalStateException.class, tag::next);
        assertEquals("BookTextParser Error: Tag is not terminated", tagError.getMessage());

        BookTextParser quote = new BookTextParser("<font color=\"red>", false);
        IllegalStateException quoteError = assertThrows(IllegalStateException.class, quote::next);
        assertEquals("BookTextParser Error: Missing end quote in tag", quoteError.getMessage());
    }

    // formatting.cpp:101-131 @ f4bec41: an unregistered tag yields
    // no event; scanning resumes after its '>' as plain text, so
    // "a<unknown>b" reads as "ab" at EOF with no event between.
    @Test
    void unknownTagIsPassedOver() {
        BookTextParser parser = new BookTextParser("a<unknown>b", false);
        assertEquals(BookTextParser.Event.EOF, parser.next());
        assertEquals("ab", parser.getReadyText());
    }
}
