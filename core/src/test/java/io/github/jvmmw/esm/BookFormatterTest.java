package io.github.jvmmw.esm;

import io.github.jvmmw.esm.BookFormatter.HAlign;
import io.github.jvmmw.esm.BookFormatter.ImageBlock;
import io.github.jvmmw.esm.BookFormatter.Page;
import io.github.jvmmw.esm.BookFormatter.Result;
import io.github.jvmmw.esm.BookFormatter.TextBlock;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** markupToPages block layout and page-split arithmetic. */
class BookFormatterTest {
    // Fake measurer: no width wrapping; lines split on '\n' only.
    // Height 16/line; width 10/char, 5/space; empty line width 0.
    private static final BookFormatter.BlockMeasurer MEASURER = new BookFormatter.BlockMeasurer() {
        @Override
        public int textHeight(String text, String font, int pageWidth) {
            return text.split("\n", -1).length * 16;
        }

        @Override
        public int[] lineWidths(String text, String font, int pageWidth) {
            String[] lines = text.split("\n", -1);
            int[] widths = new int[lines.length];
            for (int i = 0; i < lines.length; i++) {
                int width = 0;
                for (int j = 0; j < lines[i].length(); j++) {
                    width += lines[i].charAt(j) == ' ' ? 5 : 10;
                }
                widths[i] = width;
            }
            return widths;
        }

        @Override
        public int lineHeight() {
            return 16;
        }
    };
    private static final BookFormatter.ImageResolver IMAGES = new BookFormatter.ImageResolver() {
        @Override
        public boolean exists(String path) {
            return true;
        }

        @Override
        public String correctBookartPath(String path, int width, int height) {
            return path;
        }
    };

    private static BookFormatter formatter() {
        return new BookFormatter(MEASURER, IMAGES, face -> "facefont");
    }

    // formatting.cpp:387-388 @ f4bec41: "aa" is one 16px block on
    // a 32px page; the final page is (startTop, startTop+32).
    @Test
    void singleBlockLastPageUsesPageHeight() {
        Result result = formatter().markupToPages("aa", 100, 32, false);
        assertEquals(1, result.blocks.size());
        TextBlock block = (TextBlock) result.blocks.get(0);
        assertEquals("aa", block.text);
        assertEquals(0, block.top);
        assertEquals(16, block.height);
        assertEquals(List.of(new Page(0, 32)), result.pages);
        assertEquals(16, result.totalHeight);
    }

    // formatting.cpp:456-467, :502-526 @ f4bec41: 5 lines = 80px
    // on 32px pages. Split 1: lastLine = (0+32-0)/16 = 2, ret 32,
    // line 2 non-empty so no leading-empty skipping: page (0,32).
    // Split 2: lastLine = (32+32-0)/16 = 4, ret 64: page (32,64).
    // Remainder 80-64 = 16 fits: final page (64, 64+32=96).
    @Test
    void textSplitArithmetic() {
        Result result = formatter().markupToPages("a\nb\nc\nd\ne", 100, 32, false);
        assertEquals(1, result.blocks.size());
        assertEquals(80, ((TextBlock) result.blocks.get(0)).height);
        assertEquals(List.of(new Page(0, 32), new Page(32, 64), new Page(64, 96)), result.pages);
    }

    // formatting.cpp:509-524, :263-275 @ f4bec41: block 1 text
    // "a\n\n\n" (after end-trim) has lines [10,0,0,0] and height
    // 64 on a 16px page. Its split scans past every remaining
    // empty line (ret 16+16+16+16 = 64) leaving
    // ignoreLeadingEmptyLines set, so the next block's leading
    // "\n" (from <br> after the <p>) is stripped: block 2 is "z"
    // at top 64, pages (0,64) and (64,80).
    @Test
    void leadingEmptyLinesSuppressedAfterSplit() {
        Result result = formatter().markupToPages("a\n\n<p align=left><br>z", 100, 16, false);
        assertEquals(2, result.blocks.size());
        assertEquals("a\n\n\n", ((TextBlock) result.blocks.get(0)).text);
        TextBlock second = (TextBlock) result.blocks.get(1);
        assertEquals("z", second.text);
        assertEquals(64, second.top);
        assertEquals(List.of(new Page(0, 64), new Page(64, 80)), result.pages);
    }

    // formatting.cpp:406-420 @ f4bec41: align=center (ci) centers
    // following blocks; an unrecognized value leaves it alone.
    @Test
    void divAlign() {
        Result result = formatter().markupToPages("<div align=CENTER>aa</div>", 100, 32, false);
        TextBlock block = (TextBlock) result.blocks.get(0);
        assertEquals("aa", block.text);
        assertEquals(HAlign.CENTER, block.align);

        Result unknown = formatter().markupToPages("<div align=middle>aa", 100, 32, false);
        assertEquals(HAlign.LEFT, ((TextBlock) unknown.blocks.get(0)).align);
    }

    // formatting.cpp:422-446 @ f4bec41: color FF8000 ->
    // (255/255, 128/255, 0/255); face -> "Journalbook facefont";
    // </font> resets both. size is ignored upstream.
    @Test
    void fontColorFaceAndReset() {
        Result result = formatter().markupToPages(
                "<font color=\"FF8000\" face=\"Book\" size=\"9\">aa</font>bb", 100, 32, false);
        assertEquals(2, result.blocks.size());
        TextBlock first = (TextBlock) result.blocks.get(0);
        assertEquals("aa", first.text);
        assertEquals("Journalbook facefont", first.font);
        assertEquals(1.0f, first.colour.red(), 0.0001f);
        assertEquals(128f / 255f, first.colour.green(), 0.0001f);
        assertEquals(0.0f, first.colour.blue(), 0.0001f);
        TextBlock second = (TextBlock) result.blocks.get(1);
        assertEquals("bb", second.text);
        assertEquals("Journalbook DefaultFont", second.font);
        assertEquals(new BookTypeset.Colour(0, 0, 0), second.colour);
    }

    // formatting.cpp:338-350, :295-300 @ f4bec41: img:// with no
    // width defaults to 50x50 and marks an inline image; the
    // following text block pulls up by textSize (16) and gains
    // eight leading spaces. Image 50 tall, text 16 tall:
    // tops 0 and 50-16=34, total height 34+16=50.
    @Test
    void inlineImageDefaultsAndIndent() {
        Result result = formatter().markupToPages("<img src=\"img://pic\">x", 100, 1000, false);
        assertEquals(2, result.blocks.size());
        ImageBlock image = (ImageBlock) result.blocks.get(0);
        assertEquals("pic", image.src);
        assertEquals(50, image.width);
        assertEquals(50, image.height);
        assertEquals(0, image.top);
        TextBlock text = (TextBlock) result.blocks.get(1);
        assertEquals("        x", text.text);
        assertEquals(34, text.top);
        assertEquals(50, result.totalHeight);
    }

    // formatting.cpp:359-363, :353-357 @ f4bec41: a missing image
    // is skipped with a warning upstream; a non-inline image
    // without width/height is skipped before lookup.
    @Test
    void missingAndUnsizedImagesSkipped() {
        BookFormatter missing = new BookFormatter(MEASURER, new BookFormatter.ImageResolver() {
            @Override
            public boolean exists(String path) {
                return false;
            }

            @Override
            public String correctBookartPath(String path, int width, int height) {
                return path;
            }
        }, face -> "facefont");
        Result result = missing.markupToPages("<img src=\"img://nope\">aa", 100, 32, false);
        assertEquals(1, result.blocks.size());
        // Quirk (formatting.cpp:346 vs :359): inlineImageInserted
        // is set before the existence check, so the missing image
        // still indents the following text by eight spaces.
        assertEquals("        aa", ((TextBlock) result.blocks.get(0)).text);

        Result unsized = formatter().markupToPages("<img src=\"pic\">aa", 100, 32, false);
        assertEquals(1, unsized.blocks.size());
        assertEquals("aa", ((TextBlock) unsized.blocks.get(0)).text);
    }

    // formatting.cpp:555-561, :469-472 @ f4bec41: a 50px image on
    // a 32px page falls back to the default split
    // (startTop + pageHeight = 32): pages (0,32), then the final
    // page (32, 32+32=64).
    @Test
    void oversizeImageFallbackSplit() {
        Result result = formatter().markupToPages("<img src=\"img://pic\" width=10 height=50>", 100, 32, false);
        assertEquals(1, result.blocks.size());
        ImageBlock image = (ImageBlock) result.blocks.get(0);
        assertEquals(50, image.height);
        assertEquals(List.of(new Page(0, 32), new Page(32, 64)), result.pages);
    }

    // Rendered lines come from the measurer (the EditBox held the
    // breaks upstream, formatting.cpp:480-493 @ f4bec41): the
    // default wrappedLines splits on '\n', matching this fake's
    // newline-only wrap, and widths stay per-line.
    @Test
    void textBlockRecordsMeasurerLines() {
        Result result = formatter().markupToPages("aa\nbbb", 100, 1000, false);
        TextBlock block = (TextBlock) result.blocks.get(0);
        assertEquals(List.of("aa", "bbb"), block.lines);
        assertEquals(2, block.lineWidths.length);
        assertEquals(20, block.lineWidths[0]);
        assertEquals(30, block.lineWidths[1]);
        assertEquals(32, block.height);
    }

    // A wrapping measurer's breaks reach the block unchanged, so
    // the screen paints the lines measurement paginated on.
    @Test
    void textBlockUsesMeasurerWrappedLines() {
        BookFormatter.BlockMeasurer wrapping = new BookFormatter.BlockMeasurer() {
            @Override
            public int textHeight(String text, String font, int pageWidth) {
                return wrappedLines(text, font, pageWidth).size() * 16;
            }

            @Override
            public int[] lineWidths(String text, String font, int pageWidth) {
                java.util.List<String> lines = wrappedLines(text, font, pageWidth);
                int[] widths = new int[lines.size()];
                for (int i = 0; i < lines.size(); i++) {
                    widths[i] = lines.get(i).length() * 10;
                }
                return widths;
            }

            @Override
            public java.util.List<String> wrappedLines(String text, String font, int pageWidth) {
                java.util.List<String> lines = new java.util.ArrayList<>();
                for (int i = 0; i < text.length(); i += 2) {
                    lines.add(text.substring(i, Math.min(i + 2, text.length())));
                }
                return lines;
            }

            @Override
            public int lineHeight() {
                return 16;
            }
        };
        BookFormatter wrappingFormatter = new BookFormatter(wrapping, IMAGES, face -> "facefont");
        Result result = wrappingFormatter.markupToPages("aabbcc", 20, 1000, false);
        TextBlock block = (TextBlock) result.blocks.get(0);
        assertEquals(List.of("aa", "bb", "cc"), block.lines);
        assertEquals(48, block.height);
        assertEquals(20, block.lineWidths[2]);
    }

    // formatting.cpp:534-540 @ f4bec41: image left offsets on a
    // 100px page for a 10px image: right = 100-10 = 90,
    // center = (100-10)/2 = 45.
    @Test
    void imageAlignOffsets() {
        Result right = formatter().markupToPages(
                "<div align=right><img src=\"img://p\" width=10 height=10>", 100, 32, false);
        assertEquals(90, ((ImageBlock) right.blocks.get(0)).left);
        Result center = formatter().markupToPages(
                "<div align=center><img src=\"img://p\" width=10 height=10>", 100, 32, false);
        assertEquals(45, ((ImageBlock) center.blocks.get(0)).left);
        assertTrue(center.blocks.get(0) instanceof ImageBlock);
    }
}
