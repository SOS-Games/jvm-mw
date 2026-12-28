package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Book markup pagination, decomposed from MyGUI widgets into plain
 * blocks. Literal port of BookFormatter, Paginator and the
 * GraphicElement/TextElement/ImageElement split arithmetic from
 * OpenMW formatting.cpp @ f4bec41 (markupToWidget :229-393, element
 * heights and splits :449-561; Paginator and the style structs in
 * formatting.hpp:13-118).
 *
 * <p>OpenMW measures text through MyGUI EditBox widgets and
 * resolves images through the VFS. Those inputs arrive here as
 * injected interfaces: {@link BlockMeasurer} for text height and
 * per-line widths, {@link ImageResolver} for bookart paths, and
 * {@link FaceResolver} for Gui::FontLoader::getFontForFace
 * (formatting.cpp:438). Block layout and widget creation stay with
 * the rendering screen.
 */
public final class BookFormatter {
    /** formatting.hpp:84 @ f4bec41 (Paginator::Page). */
    public record Page(int startTop, int stopTop) {
    }

    /** formatting.hpp:81-118 @ f4bec41 (Paginator). */
    public static final class Paginator {
        private int startTop;
        private int currentTop;
        private final int pageWidth;
        private final int pageHeight;
        private boolean ignoreLeadingEmptyLines;
        private final List<Page> pages = new ArrayList<>();

        public Paginator(int pageWidth, int pageHeight) {
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
        }

        public int getStartTop() {
            return startTop;
        }

        public int getCurrentTop() {
            return currentTop;
        }

        public int getPageWidth() {
            return pageWidth;
        }

        public int getPageHeight() {
            return pageHeight;
        }

        public boolean getIgnoreLeadingEmptyLines() {
            return ignoreLeadingEmptyLines;
        }

        public List<Page> getPages() {
            return pages;
        }

        public void setStartTop(int top) {
            startTop = top;
        }

        public void setCurrentTop(int top) {
            currentTop = top;
        }

        public void setIgnoreLeadingEmptyLines(boolean ignore) {
            ignoreLeadingEmptyLines = ignore;
        }

        /** formatting.hpp:107-111 @ f4bec41 (operator&lt;&lt;). */
        public Paginator addPage(Page page) {
            pages.add(page);
            return this;
        }
    }

    /** Horizontal block alignment (MyGUI::Align HCenter/Left/Right). */
    public enum HAlign {
        LEFT,
        CENTER,
        RIGHT
    }

    /** formatting.hpp:13-25 @ f4bec41 (TextStyle). */
    public static final class TextStyle {
        public BookTypeset.Colour colour = new BookTypeset.Colour(0, 0, 0);
        public String font = "Journalbook DefaultFont";
        public int textSize = 16;
    }

    /** formatting.hpp:27-35 @ f4bec41 (BlockStyle; default Left|Top). */
    public static final class BlockStyle {
        public HAlign align = HAlign.LEFT;
    }

    /** Text metrics behind the old EditBox widgets. */
    public interface BlockMeasurer {
        /** Wrapped text height in pixels. */
        int textHeight(String text, String font, int pageWidth);

        /** Per-line widths after wrapping; 0 for an empty line. */
        int[] lineWidths(String text, String font, int pageWidth);

        /**
         * Line texts after wrapping at pageWidth, for rendering the
         * same breaks measurement paginated on (the EditBox held
         * both upstream). Count and order must match
         * {@link #lineWidths}; the default splits on '\n' only,
         * for measurers whose wrap is newline-only.
         */
        default List<String> wrappedLines(String text, String font, int pageWidth) {
            return List.of(text.split("\n", -1));
        }

        /** Settings::gui().mFontSize stand-in (formatting.cpp:505). */
        int lineHeight();
    }

    /** Bookart VFS lookups (formatting.cpp:334-363). */
    public interface ImageResolver {
        boolean exists(String path);

        /** Misc::ResourceHelpers::correctBookartPath (size form). */
        String correctBookartPath(String path, int width, int height);
    }

    /** Gui::FontLoader::getFontForFace (formatting.cpp:438). */
    public interface FaceResolver {
        String fontForFace(String face);
    }

    /** One laid-out block on the virtual page stack. */
    public abstract static class Block {
        public int top;
    }

    /** A text block between two tags. */
    public static final class TextBlock extends Block {
        public String text;
        public String font;
        public BookTypeset.Colour colour;
        public HAlign align;
        public int height;
        /** Wrapped line texts (measurer breaks) for rendering. */
        public List<String> lines;
        /** Per-line widths matching {@link #lines}; 0 for empty lines. */
        public int[] lineWidths;
        /** Measurer line pitch pagination split on; rendering reuses it. */
        public int pitch;
    }

    /** An inline or bookart image block. */
    public static final class ImageBlock extends Block {
        public String src;
        public int width;
        public int height;
        public int left;
    }

    /** markupToPages result: ordered blocks plus page ranges. */
    public static final class Result {
        public final List<Block> blocks;
        public final List<Page> pages;
        public final int totalHeight;

        Result(List<Block> blocks, List<Page> pages, int totalHeight) {
            this.blocks = blocks;
            this.pages = pages;
            this.totalHeight = totalHeight;
        }
    }

    private final BlockMeasurer measurer;
    private final ImageResolver images;
    private final FaceResolver faces;
    private final BookTextParser.DefinesFixer definesFixer;
    private TextStyle textStyle = new TextStyle();
    private BlockStyle blockStyle = new BlockStyle();

    /**
     * @param faces may be null, leaving font face attributes
     *              without effect until a FontLoader exists
     * @param definesFixer may be null (identity), standing in for
     *                     Interpreter::fixDefinesBook
     */
    public BookFormatter(BlockMeasurer measurer, ImageResolver images, FaceResolver faces,
                         BookTextParser.DefinesFixer definesFixer) {
        this.measurer = measurer;
        this.images = images;
        this.faces = faces;
        this.definesFixer = definesFixer != null ? definesFixer : t -> t;
    }

    public BookFormatter(BlockMeasurer measurer, ImageResolver images, FaceResolver faces) {
        this(measurer, images, faces, null);
    }

    /**
     * OpenMW formatting.cpp:229-393 @ f4bec41
     * (BookFormatter::markupToWidget with explicit page size),
     * returning laid-out blocks and page ranges instead of
     * creating widgets.
     */
    public Result markupToPages(String markup, int pageWidth, int pageHeight, boolean shrinkTextAtLastTag) {
        Paginator pag = new Paginator(pageWidth, pageHeight);
        List<Block> blocks = new ArrayList<>();
        textStyle = new TextStyle();
        blockStyle = new BlockStyle();
        BookTextParser parser = new BookTextParser(markup, shrinkTextAtLastTag, definesFixer);

        boolean brBeforeLastTag = false;
        boolean isPrevImg = false;
        boolean inlineImageInserted = false;
        for (;;) {
            BookTextParser.Event event = parser.next();
            if (event == BookTextParser.Event.BR_TAG
                    || (event == BookTextParser.Event.P_TAG && parser.getAttributes().isEmpty())) {
                continue;
            }
            String plainText = parser.getReadyText();
            // When a split block ends in empty lines, following
            // blocks lose their leading empty lines.
            if (pag.getIgnoreLeadingEmptyLines()) {
                while (!plainText.isEmpty()) {
                    if (plainText.charAt(0) == '\n') {
                        plainText = plainText.substring(1);
                    } else {
                        pag.setIgnoreLeadingEmptyLines(false);
                        break;
                    }
                }
            }
            if (plainText.isEmpty()) {
                brBeforeLastTag = true;
            } else {
                boolean brAtStart = plainText.charAt(0) == '\n';
                boolean brAtEnd = plainText.charAt(plainText.length() - 1) == '\n';
                if (brAtStart && !brBeforeLastTag && !isPrevImg) {
                    plainText = plainText.substring(1);
                }
                if (!plainText.isEmpty() && brAtEnd) {
                    plainText = plainText.substring(0, plainText.length() - 1);
                }
                if (!plainText.isEmpty() || brBeforeLastTag || isPrevImg) {
                    if (inlineImageInserted) {
                        pag.setCurrentTop(pag.getCurrentTop() - textStyle.textSize);
                        plainText = "        " + plainText;
                        inlineImageInserted = false;
                    }
                    TextBlock block = new TextBlock();
                    block.text = plainText;
                    block.font = textStyle.font;
                    block.colour = textStyle.colour;
                    block.align = blockStyle.align;
                    block.top = pag.getCurrentTop();
                    block.height = measurer.textHeight(plainText, textStyle.font, pageWidth);
                    block.lines = measurer.wrappedLines(plainText, textStyle.font, pageWidth);
                    block.lineWidths = measurer.lineWidths(plainText, textStyle.font, pageWidth);
                    block.pitch = measurer.lineHeight();
                    blocks.add(block);
                    String blockText = plainText;
                    String blockFont = textStyle.font;
                    paginate(pag, block.height, () -> textPageSplit(pag, blockText, blockFont));
                }
                brBeforeLastTag = brAtEnd;
            }
            if (event == BookTextParser.Event.EOF) {
                break;
            }
            isPrevImg = event == BookTextParser.Event.IMG_TAG;
            switch (event) {
                case PAGE_BREAK:
                    pag.addPage(new Page(pag.getStartTop(), pag.getCurrentTop()));
                    pag.setStartTop(pag.getCurrentTop());
                    break;
                case IMG_TAG: {
                    Map<String, String> attr = parser.getAttributes();
                    String src = attr.get("src");
                    if (src == null) {
                        continue;
                    }
                    int width = 0;
                    if (attr.containsKey("width")) {
                        width = parseIntOrZero(attr.get("width"));
                    }
                    int height = 0;
                    if (attr.containsKey("height")) {
                        height = parseIntOrZero(attr.get("height"));
                    }
                    String correctedSrc;
                    String imgPrefix = "img://";
                    if (src.startsWith(imgPrefix)) {
                        // OpenMW VFS-normalizes here; Java defers
                        // normalization to the resolver.
                        correctedSrc = src.substring(imgPrefix.length());
                        if (width == 0) {
                            width = 50;
                            inlineImageInserted = true;
                        }
                        if (height == 0) {
                            height = 50;
                        }
                    } else {
                        if (width == 0 || height == 0) {
                            continue;
                        }
                        correctedSrc = images.correctBookartPath(src, width, height);
                    }
                    if (!images.exists(correctedSrc)) {
                        // OpenMW logs a warning and moves on.
                        break;
                    }
                    pag.setIgnoreLeadingEmptyLines(false);
                    ImageBlock block = new ImageBlock();
                    block.src = correctedSrc;
                    block.width = width;
                    block.height = height;
                    block.left = imageLeft(pag, blockStyle.align, width);
                    block.top = pag.getCurrentTop();
                    blocks.add(block);
                    int imageHeight = height;
                    paginate(pag, imageHeight,
                            () -> imagePageSplit(pag, imageHeight));
                    break;
                }
                case FONT_TAG:
                    if (parser.isClosingTag()) {
                        resetFontProperties();
                    } else {
                        handleFont(parser.getAttributes());
                    }
                    break;
                case P_TAG:
                case DIV_TAG:
                    handleDiv(parser.getAttributes());
                    break;
                default:
                    break;
            }
        }
        // Insert last page (note: stop is startTop + pageHeight,
        // not currentTop; formatting.cpp:387-388).
        if (pag.getStartTop() != pag.getCurrentTop()) {
            pag.addPage(new Page(pag.getStartTop(), pag.getStartTop() + pag.getPageHeight()));
        }
        return new Result(blocks, pag.getPages(), pag.getCurrentTop());
    }

    // OpenMW formatting.cpp:401-404 @ f4bec41.
    private void resetFontProperties() {
        textStyle = new TextStyle();
    }

    // OpenMW formatting.cpp:406-420 @ f4bec41. A missing or
    // unrecognized align leaves the current alignment untouched.
    private void handleDiv(Map<String, String> attr) {
        String align = attr.get("align");
        if (align == null) {
            return;
        }
        if (align.equalsIgnoreCase("center")) {
            blockStyle.align = HAlign.CENTER;
        } else if (align.equalsIgnoreCase("left")) {
            blockStyle.align = HAlign.LEFT;
        } else if (align.equalsIgnoreCase("right")) {
            blockStyle.align = HAlign.RIGHT;
        }
    }

    // OpenMW formatting.cpp:422-446 @ f4bec41. The size attribute
    // is a TODO there and ignored here too.
    private void handleFont(Map<String, String> attr) {
        String colorString = attr.get("color");
        if (colorString != null) {
            int color = parseHexPrefix(colorString);
            textStyle.colour = new BookTypeset.Colour(
                    (color >> 16 & 0xFF) / 255.f,
                    (color >> 8 & 0xFF) / 255.f,
                    (color & 0xFF) / 255.f);
        }
        String face = attr.get("face");
        if (face != null && faces != null) {
            textStyle.font = "Journalbook " + faces.fontForFace(face);
        }
        // size: ignored, as upstream.
    }

    // OpenMW formatting.cpp:456-467 @ f4bec41
    // (GraphicElement::paginate).
    private static void paginate(Paginator pag, int height, IntSupplier pageSplit) {
        int newTop = pag.getCurrentTop() + height;
        while (newTop - pag.getStartTop() > pag.getPageHeight()) {
            int newStartTop = pageSplit.getAsInt();
            pag.addPage(new Page(pag.getStartTop(), newStartTop));
            pag.setStartTop(newStartTop);
        }
        pag.setCurrentTop(newTop);
    }

    // OpenMW formatting.cpp:502-526 @ f4bec41
    // (TextElement::pageSplit). OpenMW computes lastLine in
    // unsigned arithmetic; a negative remainder there wraps huge
    // and the scan finds nothing. Java clamps the scan start at
    // 0 instead, which differs only in that pathological case.
    private int textPageSplit(Paginator pag, String text, String font) {
        int lineHeight = measurer.lineHeight();
        int lastLine = (pag.getStartTop() + pag.getPageHeight() - pag.getCurrentTop());
        if (lineHeight > 0) {
            lastLine /= lineHeight;
        }
        int ret = pag.getCurrentTop() + lastLine * lineHeight;
        pag.setIgnoreLeadingEmptyLines(true);
        int[] lines = measurer.lineWidths(text, font, pag.getPageWidth());
        for (int i = Math.max(lastLine, 0); i < lines.length; ++i) {
            if (lines[i] == 0) {
                ret += lineHeight;
            } else {
                pag.setIgnoreLeadingEmptyLines(false);
                break;
            }
        }
        return ret;
    }

    // OpenMW formatting.cpp:555-561 @ f4bec41
    // (ImageElement::pageSplit; default split at :469-472).
    private static int imagePageSplit(Paginator pag, int imageHeight) {
        if (imageHeight > pag.getPageHeight()) {
            return pag.getStartTop() + pag.getPageHeight();
        }
        return pag.getCurrentTop();
    }

    // OpenMW formatting.cpp:534-540 @ f4bec41 (ImageElement left).
    private static int imageLeft(Paginator pag, HAlign align, int width) {
        switch (align) {
            case CENTER:
                return (pag.getPageWidth() - width) / 2;
            case RIGHT:
                return pag.getPageWidth() - width;
            case LEFT:
            default:
                return 0;
        }
    }

    /** MyGUI::utility::parseInt stand-in: 0 on failure. */
    private static int parseIntOrZero(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * std::from_chars hex prefix parse (formatting.cpp:429):
     * stops at the first non-hex digit; no digits reads as 0.
     */
    private static int parseHexPrefix(String s) {
        int color = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int digit;
            if (c >= '0' && c <= '9') {
                digit = c - '0';
            } else if (c >= 'a' && c <= 'f') {
                digit = c - 'a' + 10;
            } else if (c >= 'A' && c <= 'F') {
                digit = c - 'A' + 10;
            } else {
                break;
            }
            color = color * 16 + digit;
        }
        return color;
    }
}
