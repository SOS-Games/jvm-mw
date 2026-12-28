package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.ClippedGroup;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ImageButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import io.github.jvmmw.esm.BookFormatter;
import io.github.jvmmw.esm.BookTypeset;

import java.util.ArrayList;
import java.util.List;

/**
 * Two-page book window: left and right page actors, page numbers,
 * Prev/Next paging (buttons, wheel, ArrowUp/ArrowDown), Close, and
 * Take (visible only when shown and inventory allows it). Pages
 * come either as a typeset book ({@link BookTypeset.TypesetBook}
 * runs, the journal path) or as BookFormatter blocks plus page
 * ranges (the regular book markup path).
 *
 * <p>Port of BookWindow from OpenMW bookwindow.cpp @ f4bec41
 * (ctor :22-74, onMouseWheel :76-82, clearPages :84-87, setPtr
 * :89-117, setTakeButtonShow :119-123, onKeyButtonPressed
 * :125-131, setInventoryAllowed :133-137, onCloseButtonClicked
 * :139-142, onTakeButtonClicked :144-152, page buttons :154-162,
 * updatePages :164-200, nextPage :202-212, prevPage :213-223).
 * Gamepad buttons (:225-249) are not ported. Sounds arrive through
 * the injected {@link SoundHook}; the Take action itself (adding
 * the book to the inventory, "Item Book Up" bookkeeping) stays
 * integrator-side behind {@link Listener#onTake()}.
 *
 * <p>Take/Prev/Next/Close are textured ImageButtons when book
 * button art is supplied (openmw_book.layout:11-32 @ f4bec41:
 * tx_menubook_* idle/over/pressed), else the skin TextButtons;
 * handlers, visibility and table slots are the same either way.
 */
public final class BookWindowScreen extends UiScreen {
    /** UI sounds ("book page", "book page2", "Item Book Up"). */
    public interface SoundHook {
        SoundHook NO_OP = soundId -> {
        };

        void play(String soundId);
    }

    /** Bookart/inline images for formatter blocks; null hides to a caption. */
    public interface ImageProvider {
        Drawable drawableFor(String src, int width, int height);
    }

    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();

        /** The Take button was clicked: take the book, pop the screen. */
        void onTake();
    }

    private static final int DEFAULT_PAGE_WIDTH = 240;
    private static final int DEFAULT_PAGE_HEIGHT = 320;

    // Upstream button widget sizes (openmw_book.layout @ f4bec41:
    // TakeButton 64x32 at :11, Prev/Next/Close 48x32 at :17, :22, :28).
    static final int TAKE_BUTTON_WIDTH = 64;
    static final int NAV_BUTTON_WIDTH = 48;
    static final int BUTTON_HEIGHT = 32;

    // Readable-area margins inside each page actor, from the
    // upstream page widgets (openmw_book.layout:47-48 @ f4bec41:
    // LeftPage inner+30 of 250 wide, RightPage ending 24 short,
    // both 15 from the top of 328), scaled to 240x320 pages and
    // widened to the measured dark edge gradient of the fitted
    // spread texture (capture scan: dark columns reach ~13% of
    // the frame width; 48 clears them at pref and stretched
    // window sizes, symmetric so both pages share one value).
    // Top 15*(320/328) ~ 14. Text wraps inside these margins.
    static final int TEXT_MARGIN_X = 48;
    static final int TEXT_MARGIN_TOP = 14;
    static final int TEXT_MARGIN_BOTTOM = 10;

    private int textWidth() {
        return Math.max(1, pageWidth - 2 * TEXT_MARGIN_X);
    }

    private int textHeight() {
        return Math.max(1, pageHeight - TEXT_MARGIN_TOP - TEXT_MARGIN_BOTTOM);
    }

    private final Skin skin;
    private final Table window;
    private final Table body;
    private final Label title;
    private final Group leftContainer;
    private final Group rightContainer;
    private final Label leftPageNumber;
    private final Label rightPageNumber;
    private final Button takeButton;
    private final Button prevButton;
    private final Button nextButton;
    private final Button closeButton;
    private final SoundHook sound;
    private final BookFormatter formatter;
    private final ImageProvider images;
    private final int pageWidth;
    private final int pageHeight;

    private final List<Group> pageGroups = new ArrayList<>();
    private int currentPage;
    private boolean takeButtonShow = true;
    private boolean takeButtonAllowed = true;
    private Listener listener;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public BookWindowScreen(Skin skin, Drawable background, Drawable divider, SoundHook sound) {
        this(skin, background, null, divider, sound, null, null, DEFAULT_PAGE_WIDTH, DEFAULT_PAGE_HEIGHT);
    }

    public BookWindowScreen(Skin skin, Drawable background, Drawable divider, SoundHook sound,
            BookFormatter formatter, ImageProvider images, int pageWidth, int pageHeight) {
        this(skin, background, null, divider, sound, formatter, images, pageWidth, pageHeight);
    }

    /** Frame ctor: thinBorder is the inner ring (MenuTextures.thinPanel()). */
    public BookWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider, SoundHook sound,
            BookFormatter formatter, ImageProvider images, int pageWidth, int pageHeight) {
        this(skin, background, thinBorder, divider, sound, formatter, images, pageWidth, pageHeight, null);
    }

    /**
     * Frame ctor with book button art ({@link MenuTextures.BookButtons};
     * null or per-button null art keeps the text-button fallback).
     */
    public BookWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider, SoundHook sound,
            BookFormatter formatter, ImageProvider images, int pageWidth, int pageHeight,
            MenuTextures.BookButtons buttonArt) {
        super("book", new Group());
        this.skin = skin;
        this.sound = sound != null ? sound : SoundHook.NO_OP;
        this.formatter = formatter;
        this.images = images;
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder);
        window = frame.window();
        body = frame.body();
        // Page margins inside the parchment spread (openmw_book.layout:9
        // inner widget at x71 of 728 @ f4bec41); with the panel fallback
        // these read as ordinary window padding.
        window.padLeft(40f).padRight(40f).padTop(14f).padBottom(10f);
        title = new Label("Book", skin, "title");

        leftContainer = pageContainer();
        rightContainer = pageContainer();
        leftPageNumber = new Label("1", skin);
        rightPageNumber = new Label("2", skin);

        prevButton = bookButton("Prev", "PrevPageBTN",
            buttonArt != null ? buttonArt.prev() : null, this::prevPage);
        nextButton = bookButton("Next", "NextPageBTN",
            buttonArt != null ? buttonArt.next() : null, this::nextPage);
        takeButton = bookButton("Take", "TakeButton",
            buttonArt != null ? buttonArt.take() : null, this::onTakeButtonClicked);
        closeButton = bookButton("Close", "CloseButton",
            buttonArt != null ? buttonArt.close() : null, () -> {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            });

        Table pages = new Table(skin);
        pages.add(leftContainer).width(pageWidth).height(pageHeight).padRight(8f);
        pages.add(rightContainer).width(pageWidth).height(pageHeight);

        Table numbers = new Table(skin);
        numbers.add(leftPageNumber).width(pageWidth).align(Align.center);
        numbers.add(rightPageNumber).width(pageWidth).align(Align.center).padLeft(8f);

        Table buttons = new Table(skin);
        sizedButtonCell(buttons, prevButton, NAV_BUTTON_WIDTH, 6f);
        sizedButtonCell(buttons, takeButton, TAKE_BUTTON_WIDTH, 6f);
        sizedButtonCell(buttons, closeButton, NAV_BUTTON_WIDTH, 6f);
        sizedButtonCell(buttons, nextButton, NAV_BUTTON_WIDTH, 0f);

        body.add(title).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            body.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        body.add(pages).padBottom(4f).row();
        body.add(numbers).fillX().padBottom(6f).row();
        body.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        attachPageKeysAndWheel();
        updatePages();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public int pageCount() {
        return pageGroups.size();
    }

    public int currentPage() {
        return currentPage;
    }

    /** Take button (ImageButton with art, else TextButton). */
    public Button takeButton() {
        return takeButton;
    }

    /** Prev-page button (ImageButton with art, else TextButton). */
    public Button prevButton() {
        return prevButton;
    }

    /** Next-page button (ImageButton with art, else TextButton). */
    public Button nextButton() {
        return nextButton;
    }

    /** Close button (ImageButton with art, else TextButton). */
    public Button closeButton() {
        return closeButton;
    }

    private Group pageContainer() {
        // Split-block fragments overflow by design; the clipping
        // container keeps the paint inside the page.
        Group container = new ClippedGroup();
        container.setSize(pageWidth, pageHeight);
        return container;
    }

    // Upstream ImageButtons (openmw_book.layout:11-32 @ f4bec41):
    // idle is Normal, over is Highlighted, pressed is Pushed.
    // Incomplete art (any state missing) keeps the skin TextButton;
    // the listener, name and table slot are identical either way.
    private Button bookButton(String text, String name, MenuTextures.BookButtonArt art, Runnable action) {
        Button button;
        if (art != null && art.idle() != null && art.over() != null && art.pressed() != null) {
            ImageButton.ImageButtonStyle style = new ImageButton.ImageButtonStyle();
            style.imageUp = art.idle();
            style.imageOver = art.over();
            style.imageDown = art.pressed();
            button = new ImageButton(style);
        } else {
            button = new TextButton(text, skin);
        }
        button.setName(name);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    // Textured buttons take the upstream widget size; text
    // fallbacks keep their skin-preferred size as before.
    private static void sizedButtonCell(Table table, Button button, int width, float padRight) {
        com.badlogic.gdx.scenes.scene2d.ui.Cell<?> cell = table.add(button).padRight(padRight);
        if (button instanceof ImageButton) {
            cell.width(width).height(BUTTON_HEIGHT);
        }
    }

    // OpenMW bookwindow.cpp:51-59, :76-82, :125-131 @ f4bec41.
    // libGDX reports wheel-down as a positive amountY where MyGUI
    // reports it as a negative rel, hence the sign flip.
    private void attachPageKeysAndWheel() {
        InputListener paging = new InputListener() {
            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                if (amountY > 0) {
                    nextPage();
                } else if (amountY < 0) {
                    prevPage();
                }
                return true;
            }

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.UP) {
                    prevPage();
                    return true;
                }
                if (keycode == Input.Keys.DOWN) {
                    nextPage();
                    return true;
                }
                return false;
            }
        };
        window.addListener(paging);
        leftContainer.addListener(paging);
        rightContainer.addListener(paging);
    }

    // OpenMW bookwindow.cpp:84-87 @ f4bec41 (clearPages).
    public void clearPages() {
        pageGroups.clear();
        currentPage = 0;
        updatePages();
    }

    /**
     * Show a typeset book (journal-style runs). The caller owns
     * record validation (REC_BOOK in OpenMW setPtr :89-92) and the
     * take-button-by-ownership choice behind {@code takeShown}.
     */
    public void show(BookTypeset.TypesetBook book, String bookTitle, boolean takeShown) {
        setTitle(bookTitle);
        pageGroups.clear();
        currentPage = 0;
        if (book != null) {
            // Page width, not book.getSize()[0] (max line width,
            // bookpage.cpp:207-210 @ f4bec41).
            for (BookTypeset.Page page : book.pages()) {
                pageGroups.add(typesetPage(book, page, pageWidth));
            }
        }
        takeButtonShow = takeShown;
        updatePages();
    }

    /**
     * Show book markup through the injected formatter (the regular
     * OpenMW path, setPtr :108-110; shrink is its REC_BOOK flag).
     */
    public void showMarkup(String bookTitle, String markup, boolean takeShown, boolean shrinkTextAtLastTag) {
        if (formatter == null) {
            throw new IllegalStateException("BookWindowScreen: no BookFormatter configured");
        }
        setTitle(bookTitle);
        BookFormatter.Result result = formatter.markupToPages(markup, textWidth(), textHeight(), shrinkTextAtLastTag);
        pageGroups.clear();
        currentPage = 0;
        for (BookFormatter.Page page : result.pages) {
            pageGroups.add(formatterPage(result, page));
        }
        takeButtonShow = takeShown;
        updatePages();
    }

    private void setTitle(String bookTitle) {
        title.setText(bookTitle == null || bookTitle.isEmpty() ? "Book" : bookTitle);
    }

    // One typeset page as positioned run labels. Run x follows
    // TypesetBook.hitTest (bookpage.cpp:266-293): section left +
    // line left + run left; y flips the top-down typeset rects.
    private Group typesetPage(BookTypeset.TypesetBook book, BookTypeset.Page page, int width) {
        int height = Math.max(1, page.second() - page.first());
        Group group = new Group();
        group.setSize(width, height);
        book.visitRuns(page.first(), page.second(), (section, line, run) -> {
            String text = run.text();
            if (text.isEmpty()) {
                return;
            }
            Label label = runLabel(text, skin, run.style.fontName, run.style.normalColour);
            int lineHeight = Math.max(1, line.rect.height());
            label.setSize(Math.max(1, run.right - run.left), lineHeight);
            // Callers typeset at textWidth/textHeight; the same
            // margins inset the runs inside the page actor.
            label.setPosition(TEXT_MARGIN_X + section.rect.left + line.rect.left + run.left,
                height - TEXT_MARGIN_TOP - (line.rect.top - page.first()) - lineHeight);
            group.addActor(label);
        });
        return group;
    }

    // One formatter page: every block intersecting the page range
    // is placed (a fresh copy per page), so a block split across
    // pages shows its remainder on the next page, clipped by the
    // page container. OpenMW splits the widget instead; the
    // visible result is the same stack of fragments.
    private Group formatterPage(BookFormatter.Result result, BookFormatter.Page page) {
        int height = Math.max(1, page.stopTop() - page.startTop());
        Group group = new Group();
        group.setSize(pageWidth, height);
        for (BookFormatter.Block block : result.blocks) {
            int blockTop = block.top - page.startTop();
            if (block instanceof BookFormatter.TextBlock textBlock) {
                if (blockTop + textBlock.height <= 0 || blockTop >= height) {
                    continue;
                }
                addTextBlock(group, textBlock, blockTop, height);
            } else if (block instanceof BookFormatter.ImageBlock imageBlock) {
                if (blockTop + imageBlock.height <= 0 || blockTop >= height) {
                    continue;
                }
                Drawable drawable = images != null ? images.drawableFor(imageBlock.src, imageBlock.width, imageBlock.height) : null;
                if (drawable != null) {
                    Image image = new Image(drawable);
                    image.setSize(imageBlock.width, imageBlock.height);
                    image.setPosition(TEXT_MARGIN_X + imageBlock.left,
                        height - TEXT_MARGIN_TOP - blockTop - imageBlock.height);
                    group.addActor(image);
                } else {
                    Label label = runLabel("[image: " + imageBlock.src + "]", skin, null, null);
                    label.setSize(Math.max(1, imageBlock.width), Math.max(1, imageBlock.height));
                    label.setPosition(TEXT_MARGIN_X + imageBlock.left,
                        height - TEXT_MARGIN_TOP - blockTop - imageBlock.height);
                    group.addActor(label);
                }
            }
        }
        return group;
    }

    // Paint the measurer's own lines at its pitch (block height
    // over line count), so rendered breaks and tops are the ones
    // pagination decided on; a wrapped Label would re-break with
    // skin-font metrics and drift from the measured page stack.
    // Empty lines stay pitch gaps with no actor.
    private void addTextBlock(Group group, BookFormatter.TextBlock textBlock, int blockTop, int pageHeightPx) {
        List<String> lines = textBlock.lines;
        if (lines == null || lines.isEmpty()) {
            Label label = runLabel(textBlock.text, skin, textBlock.font, textBlock.colour);
            label.setWrap(true);
            label.setWidth(textWidth());
            label.setHeight(Math.max(1, textBlock.height));
            label.setPosition(TEXT_MARGIN_X,
                pageHeightPx - TEXT_MARGIN_TOP - blockTop - label.getHeight());
            group.addActor(label);
            return;
        }
        int pitch = textBlock.pitch > 0 ? textBlock.pitch
            : Math.max(1, textBlock.height / lines.size());
        int available = textWidth();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null || line.isEmpty()) {
                continue;
            }
            int lineTop = blockTop + i * pitch;
            if (lineTop + pitch <= 0 || lineTop >= pageHeightPx) {
                continue;
            }
            int measured = textBlock.lineWidths != null && i < textBlock.lineWidths.length
                ? textBlock.lineWidths[i] : available;
            int w = Math.max(1, Math.min(available, measured));
            int xOff = 0;
            if (textBlock.align == BookFormatter.HAlign.CENTER) {
                xOff = (available - w) / 2;
            } else if (textBlock.align == BookFormatter.HAlign.RIGHT) {
                xOff = available - w;
            }
            Label label = runLabel(line, skin, textBlock.font, textBlock.colour);
            label.setSize(w, pitch);
            label.setPosition(TEXT_MARGIN_X + xOff,
                pageHeightPx - TEXT_MARGIN_TOP - lineTop - pitch);
            group.addActor(label);
        }
    }

    /** Run label in the style's font when the skin carries it, else the default. */
    static Label runLabel(String text, Skin skin, String fontName, BookTypeset.Colour colour) {
        BitmapFont font = null;
        if (fontName != null && skin.has(fontName, BitmapFont.class)) {
            font = skin.getFont(fontName);
        }
        Label label;
        if (font != null) {
            Label.LabelStyle style = new Label.LabelStyle(font,
                colour != null ? new Color(colour.red(), colour.green(), colour.blue(), 1f) : Color.WHITE);
            label = new Label(text, style);
        } else {
            label = new Label(text, skin);
            if (colour != null) {
                label.setColor(colour.red(), colour.green(), colour.blue(), 1f);
            }
        }
        return label;
    }

    // OpenMW bookwindow.cpp:119-123 @ f4bec41 (setTakeButtonShow).
    public void setTakeButtonShow(boolean show) {
        takeButtonShow = show;
        updateTakeButton();
    }

    // OpenMW bookwindow.cpp:133-137 @ f4bec41 (setInventoryAllowed).
    public void setInventoryAllowed(boolean allowed) {
        takeButtonAllowed = allowed;
        updateTakeButton();
    }

    private void updateTakeButton() {
        takeButton.setVisible(takeButtonShow && takeButtonAllowed);
    }

    // OpenMW bookwindow.cpp:144-152 @ f4bec41 (onTakeButtonClicked).
    // The sound plays here; taking the item and closing are the
    // listener's job, as popping is in the other Java screens.
    private void onTakeButtonClicked() {
        sound.play("Item Book Up");
        if (listener != null) {
            listener.onTake();
        }
    }

    // OpenMW bookwindow.cpp:164-200 @ f4bec41 (updatePages). The
    // key-focus swap at :175-178 has no Java form: hidden buttons
    // simply stop taking input.
    private void updatePages() {
        leftPageNumber.setText(String.valueOf(currentPage * 2 + 1));
        rightPageNumber.setText(String.valueOf(currentPage * 2 + 2));
        boolean nextVisible = (currentPage + 1) * 2 < pageGroups.size();
        nextButton.setVisible(nextVisible);
        boolean prevVisible = currentPage != 0;
        prevButton.setVisible(prevVisible);
        updateTakeButton();
        if (pageGroups.isEmpty()) {
            leftContainer.clearChildren();
            rightContainer.clearChildren();
            return;
        }
        showPage(leftContainer, currentPage * 2);
        showPage(rightContainer, currentPage * 2 + 1);
    }

    private void showPage(Group container, int index) {
        container.clearChildren();
        if (index < pageGroups.size()) {
            Group page = pageGroups.get(index);
            page.setPosition(0, pageHeight - page.getHeight());
            container.addActor(page);
            container.setVisible(true);
        } else {
            container.setVisible(false);
        }
    }

    // OpenMW bookwindow.cpp:202-212 @ f4bec41 (nextPage).
    public void nextPage() {
        if ((currentPage + 1) * 2 < pageGroups.size()) {
            sound.play("book page2");
            currentPage++;
            updatePages();
        }
    }

    // OpenMW bookwindow.cpp:154-162, :213-223 @ f4bec41
    // (onPrevPageButtonClicked / prevPage).
    public void prevPage() {
        if (currentPage > 0) {
            sound.play("book page");
            currentPage--;
            updatePages();
        }
    }

    /** Center the pane for this stage size, clamped on-stage. */
    public void onResize(float stageWidth, float stageHeight) {
        UiWindow.packFit(window, stageWidth, stageHeight);
        window.setPosition(
            WindowChrome.clampX(stageWidth * 0.5f - window.getWidth() * 0.5f,
                window.getWidth(), stageWidth),
            WindowChrome.clampY(stageHeight * 0.5f - window.getHeight() * 0.5f,
                window.getHeight(), stageHeight),
            Align.bottomLeft);
    }
}
