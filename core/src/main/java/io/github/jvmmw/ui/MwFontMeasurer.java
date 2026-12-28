package io.github.jvmmw.ui;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/**
 * The production measurer behind BookTypeset and BookFormatter,
 * over the retained bitmap fonts of {@link FontRegistry}.
 * Implements the BookTypeset.Measurer advance contract of
 * mwgui/bookpage.cpp:17-30 and :601-613 @ f4bec41 (see
 * {@link RetainedFont#advance}), the FontResolver existence
 * check (FontManager::getByName at bookpage.cpp:368-370), the
 * BlockMeasurer height/width queries of mwgui/formatting.cpp
 * :475-526, FaceResolver's getFontForFace
 * (components/fontloader/fontloader.cpp:730-736 @ f4bec41), and
 * ImageResolver's bookart path correction
 * (components/misc/resourcehelpers.cpp:81-178 @ f4bec41).
 *
 * <p>The GUI font size arrives through a live supplier and is
 * clamped to 12-18 here (components/settings/categories/
 * gui.hpp:22 @ f4bec41, makeClampSanitizerInt(12, 18)); the
 * settings store that owns the value lands separately. Line
 * pitch for the typesetter is the GUI font size for every font
 * (bookpage.cpp:634 @ f4bec41), so fontHeight and lineHeight
 * ignore the font.
 */
public final class MwFontMeasurer implements BookTypeset.Measurer, BookTypeset.FontResolver,
        BookFormatter.BlockMeasurer, BookFormatter.FaceResolver, BookFormatter.ImageResolver {
    // BlockMeasurer.textHeight pitch extra over guiFontSize.
    // Paper check against the pin (no in-game A/B needed):
    // upstream block height is EditBox::getTextSize().height
    // (mwgui/formatting.cpp:493,499 @ f4bec41) and its pageSplit
    // pitch is Settings::gui().mFontSize (:505). The book box is
    // a Gui::EditBox (formatting.cpp:480-482), whose
    // FontWrapper::setFontName forces the MyGUI FontHeight
    // property to mFontSize on every font change
    // (components/widgets/fontwrapper.hpp:17-21 @ f4bec41).
    // MyGUI EditText then holds mFontHeight = that custom height
    // (setFontHeight wins over the font defaultHeight, which is
    // only the fallback for custom height 0), and TextView
    // height is exactly lines * mFontHeight, so the EditBox
    // pitch equals the pageSplit pitch: mFontSize. Rejected
    // candidates: the font defaultHeight (.fnt fontSize,
    // fontloader.cpp:496-498) is unreachable once FontHeight is
    // set; HeightLine = mFontSize + 2 (fontloader.cpp:702-728)
    // is injected only into ResourceLayout Root widgets, never
    // into this programmatic box (NormalText skin,
    // openmw_text.skin.xml:13-19, carries no HeightLine); the
    // EditText shadow +1 never applies (no shadow is enabled).
    // Hence extra 0 for every font and size; see
    // MwFontMeasurerWrapTest.bookPitchEqualsGuiFontSize.
    private static final int TEXT_HEIGHT_EXTRA = 0;

    private final FontRegistry fonts;
    private final IntSupplier guiFontSizeSupplier;
    private final Predicate<String> vfsExists;

    public MwFontMeasurer(FontRegistry fonts, IntSupplier guiFontSizeSupplier, Predicate<String> vfsExists) {
        this.fonts = fonts;
        this.guiFontSizeSupplier = guiFontSizeSupplier;
        this.vfsExists = vfsExists;
    }

    // OpenMW components/settings/categories/gui.hpp:22 @ f4bec41.
    public static int clampGuiFontSize(int fontSize) {
        return Math.max(12, Math.min(18, fontSize));
    }

    private int guiFontSize() {
        return clampGuiFontSize(guiFontSizeSupplier.getAsInt());
    }

    // OpenMW mwgui/bookpage.cpp:601-613 @ f4bec41 through
    // RetainedFont.advance; an unknown font has no glyphs and
    // contributes 0 like a missing glyph.
    @Override
    public int advance(String font, int codePoint) {
        RetainedFont retained = fonts.get(font);
        if (retained == null) {
            return 0;
        }
        return retained.advance(codePoint, guiFontSize());
    }

    // OpenMW mwgui/bookpage.cpp:634 @ f4bec41: the line pitch is
    // Settings::gui().mFontSize for every font.
    @Override
    public int fontHeight(String font) {
        return guiFontSize();
    }

    // OpenMW mwgui/bookpage.cpp:368-370 @ f4bec41
    // (FontManager::getByName existence), via FontRegistry.
    // This one method also serves BookFormatter.ImageResolver
    // .exists (formatting.cpp:359): Java gives both interfaces
    // the signature exists(String), so a single class cannot
    // implement them separately. Font names and corrected VFS
    // paths are disjoint inputs, so the registry check runs
    // first and the VFS predicate answers for paths.
    @Override
    public boolean exists(String name) {
        if (fonts.exists(name)) {
            return true;
        }
        return vfsExists.test(name);
    }

    // OpenMW components/fontloader/fontloader.cpp:730-736
    // @ f4bec41 (getFontForFace): ciEqual "daedric" selects
    // ScrollFont, everything else DefaultFont.
    @Override
    public String fontForFace(String face) {
        if ("daedric".equalsIgnoreCase(face)) {
            return "ScrollFont";
        }
        return "DefaultFont";
    }

    // OpenMW mwgui/formatting.cpp:505 @ f4bec41
    // (TextElement::pageSplit): lineHeight is mFontSize.
    @Override
    public int lineHeight() {
        return guiFontSize();
    }

    // OpenMW mwgui/formatting.cpp:480-499 @ f4bec41
    // (TextElement): height is the wrapped text height of the
    // EditBox. The wrap is replicated with the typesetter's
    // per-glyph advance sums (bookpage.cpp:601-613); the pitch
    // is TEXT_HEIGHT_EXTRA (= 0, paper-checked) over
    // guiFontSize (see the constant's comment).
    @Override
    public int textHeight(String text, String font, int pageWidth) {
        return lineWidths(text, font, pageWidth).length * (lineHeight() + TEXT_HEIGHT_EXTRA);
    }

    // OpenMW mwgui/formatting.cpp:514-524 @ f4bec41 (pageSplit
    // reads EditText line widths; 0 marks an empty line).
    // Greedy word wrap at pageWidth over advance() sums, words
    // separated by single spaces; a word wider than the page
    // stays whole on its own line, as in the typesetter
    // (bookpage.cpp:645-650). MyGUI EditText's own wrap
    // comparison is unverified. Widths and line texts come from
    // this one pass, so measurement and rendering share breaks.
    @Override
    public int[] lineWidths(String text, String font, int pageWidth) {
        List<WrappedLine> lines = wrap(text, font, pageWidth);
        int[] result = new int[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            result[i] = lines.get(i).width();
        }
        return result;
    }

    @Override
    public List<String> wrappedLines(String text, String font, int pageWidth) {
        List<WrappedLine> lines = wrap(text, font, pageWidth);
        List<String> result = new ArrayList<>(lines.size());
        for (WrappedLine line : lines) {
            result.add(line.text());
        }
        return result;
    }

    private record WrappedLine(String text, int width) {
    }

    private List<WrappedLine> wrap(String text, String font, int pageWidth) {
        List<WrappedLine> lines = new ArrayList<>();
        int spaceAdvance = advance(font, ' ');
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                lines.add(new WrappedLine("", 0));
                continue;
            }
            int current = 0;
            List<String> currentWords = new ArrayList<>();
            for (String word : paragraph.split(" ", -1)) {
                int wordWidth = 0;
                for (int i = 0; i < word.length();) {
                    int codePoint = word.codePointAt(i);
                    wordWidth += advance(font, codePoint);
                    i += Character.charCount(codePoint);
                }
                if (currentWords.isEmpty()) {
                    current = wordWidth;
                    currentWords.add(word);
                } else if (current + spaceAdvance + wordWidth <= pageWidth) {
                    current += spaceAdvance + wordWidth;
                    currentWords.add(word);
                } else {
                    lines.add(new WrappedLine(String.join(" ", currentWords), current));
                    current = wordWidth;
                    currentWords = new ArrayList<>();
                    currentWords.add(word);
                }
            }
            lines.add(new WrappedLine(String.join(" ", currentWords), current));
        }
        return lines;
    }

    // OpenMW components/misc/resourcehelpers.cpp:162-178
    // @ f4bec41 (correctBookartPath size form): correct the
    // path, and when it does not exist retry with the
    // "_width_height" suffix before the extension. The input
    // arrives VFS-normalized as at formatting.cpp:355-356.
    @Override
    public String correctBookartPath(String path, int width, int height) {
        String normalized = path.replace('\\', '/').toLowerCase(java.util.Locale.ROOT);
        String image = correctBookartPath(normalized);
        if (!vfsExists.test(image)) {
            int dot = image.lastIndexOf('.');
            if (dot < 0) {
                return image;
            }
            String sized = image.substring(0, dot) + "_" + width + "_" + height + image.substring(dot);
            image = correctBookartPath(sized);
        }
        return image;
    }

    // OpenMW components/misc/resourcehelpers.cpp:156-160
    // @ f4bec41 (correctBookartPath): top-level directories
    // {bookart, textures} with extension dds.
    private String correctBookartPath(String resPath) {
        return correctResourcePath(new String[] {"bookart", "textures"}, resPath, "dds");
    }

    // OpenMW components/misc/resourcehelpers.cpp:81-131
    // @ f4bec41 (correctResourcePath).
    private String correctResourcePath(String[] topLevelDirectories, String resPath, String ext) {
        String correctedPath = null;
        boolean needsPrefix = true;
        for (String potentialTopLevelDirectory : topLevelDirectories) {
            int topLevelPos = findDirectory(resPath, potentialTopLevelDirectory);
            if (topLevelPos >= 0) {
                correctedPath = resPath.substring(topLevelPos);
                needsPrefix = false;
                break;
            }
        }
        if (needsPrefix) {
            correctedPath = topLevelDirectories[0] + "/" + resPath;
        }
        String origExt = correctedPath;
        String ddsPath = correctedPath;
        boolean isExtChanged = false;
        if (!ext.isEmpty()) {
            int dot = ddsPath.lastIndexOf('.');
            int slash = ddsPath.lastIndexOf('/');
            if (dot > slash) {
                ddsPath = ddsPath.substring(0, dot + 1) + ext;
                isExtChanged = true;
            }
        }
        correctedPath = ddsPath;
        if (vfsExists.test(correctedPath)) {
            return correctedPath;
        }
        if (isExtChanged && vfsExists.test(origExt)) {
            return origExt;
        }
        String fallback = topLevelDirectories[0] + "/" + filename(correctedPath);
        if (vfsExists.test(fallback)) {
            return fallback;
        }
        if (isExtChanged) {
            String fallbackOrig = topLevelDirectories[0] + "/" + filename(origExt);
            if (vfsExists.test(fallbackOrig)) {
                return fallbackOrig;
            }
        }
        return correctedPath;
    }

    // OpenMW components/misc/resourcehelpers.cpp:38-62
    // @ f4bec41 (findDirectory): first whole-component match
    // of the directory name, -1 when absent.
    private static int findDirectory(String path, String directory) {
        int directorySize = directory.length();
        for (int offset = 0; offset < path.length();) {
            int position = path.indexOf(directory, offset);
            if (position < 0) {
                return -1;
            }
            if (position + directorySize >= path.length()) {
                return -1;
            }
            if ((position == 0 || path.charAt(position - 1) == '/')
                    && path.charAt(position + directorySize) == '/') {
                return position;
            }
            offset = position + directorySize;
        }
        return -1;
    }

    private static String filename(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }
}
