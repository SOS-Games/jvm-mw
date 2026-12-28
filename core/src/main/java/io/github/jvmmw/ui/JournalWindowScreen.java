package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.ClippedGroup;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import io.github.jvmmw.esm.BookTypeset;
import io.github.jvmmw.esm.JournalBooks;
import io.github.jvmmw.esm.JournalModel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.Objects;

/**
 * Journal window: a stack of typeset books shown two pages at a
 * time, fast-forwarded to the last page on open, with an Options
 * overlay (A-Z topic index, per-letter topic lists, and the quest
 * list with Show All / Show Active). In-text topic links and index
 * letters are clickable.
 *
 * <p>Port of JournalWindowImpl from OpenMW journalwindow.cpp
 * @ f4bec41 (ctor :92-237, onOpen :239-267, onClose :269-280,
 * setBookMode :284-295, setOptionsMode :297-329, pushBook :331-339,
 * replaceBook :341-347, popBook :349-354, updateCloseJournalButton
 * :356-361, updateShowingPages :363-413, notifyKeyPress :415-421,
 * notifyTopicClicked :423-441, notifyTopicSelected :443-450,
 * notifyQuestClicked :452-469, notifyOptions :471-492,
 * notifyJournal :494-501, notifyIndexLinkClicked :518-544,
 * notifyTopics :546-560, notifyQuests :589-625, notifyShowAll
 * :627-631, notifyShowActive :633-637, notifyCancel :639-650,
 * notifyClose :652-657, notifyMouseWheel :659-665, notifyNextPage
 * :667-684, notifyPrevPage :686-702). Gamepad handlers (:503-516,
 * :704-950) are not ported. Two Java-side seams: topic links carry
 * JournalBooks' hash-code interactive ids, resolved back through
 * {@link TopicResolver}; and the empty check plus model
 * load/unload stay with the integrator, since JournalBooks exposes
 * neither. The options overlay replaces the whole spread here
 * instead of covering the right page (upstream's own TODO at
 * journalwindow.cpp:318-319). Spread cursor and quest-index
 * math live in {@link JournalPaging}; this screen typesets
 * entries into pages and renders the current spread.
 */
public final class JournalWindowScreen extends UiScreen {
    /** Maps JournalBooks interactive ids / topic names back to topic ids. */
    public interface TopicResolver {
        String topicIdFor(long interactiveId);

        default String topicIdForName(String topicName) {
            return null;
        }
    }

    public interface Listener {
        /** The Close button was clicked: pop this screen off the stack. */
        void onCloseRequest();

        /** An unresolved in-text topic link was clicked (interactive id). */
        default void onTopicLink(long interactiveId) {
        }
    }

    private static final class DisplayState {
        BookTypeset.TypesetBook book;
        JournalPaging paging;

        DisplayState(BookTypeset.TypesetBook book, JournalPaging paging) {
            this.book = book;
            this.paging = paging;
        }

        int page() {
            return paging.currentLeftPage();
        }
    }

    private static final int BOOK_PAGE_WIDTH = 240;
    private static final int BOOK_PAGE_HEIGHT = 320;
    private static final int INDEX_PAGE_WIDTH = 92;
    private static final int INDEX_PAGE_HEIGHT = 260;

    private final Skin skin;
    private final Table window;
    private final Table body;
    private final Drawable thinBorder;
    private final Table bookPane;
    private final Table optionsPane;
    private final Group leftContainer;
    private final Group rightContainer;
    private final Group leftIndex;
    private final Group centerIndex;
    private final Group rightIndex;
    private final Label pageOneNum;
    private final Label pageTwoNum;
    private final TextButton optionsButton;
    private final TextButton bookTopicsButton;
    private final TextButton closeButton;
    private final TextButton journalButton;
    private final TextButton prevButton;
    private final TextButton nextButton;
    private final TextButton showAllButton;
    private final TextButton showActiveButton;
    private final Table topicsRows;
    private final Table questsRows;
    private final Table topicsListPane;
    private final Table questsListPane;
    private final Table indexPane;
    private final Table optionsButtons;
    private final TitlePlate titlePlate;
    private final float inT;

    private final Drawable dividerDrawable;
    private final TextButton questsButton;
    private final BookWindowScreen.SoundHook sound;
    private final boolean questList;

    private final Deque<DisplayState> states = new ArrayDeque<>();
    private JournalBooks books;
    private JournalModel model;
    private BookTypeset.TypesetBook topicIndexBook;
    private boolean questMode;
    private boolean optionsMode;
    private boolean topicsMode;
    private boolean allQuests;
    private TopicResolver topicResolver;
    private Listener listener;
    private float lastStageW;
    private float lastStageH;
    // Border-resize adoption (WindowChrome.resizeListener): the
    // integrator wires this to DragAndDrop.isOnDragAndDrop so the
    // drop_ground pointer wins over resize hover; unwired, hover
    // and resize behave as if no item drag is active.
    private BooleanSupplier itemDragActive = () -> false;
    // User-resized window size (0 = packed size). onResize
    // re-applies it after packFit, clamped to [packed, stage],
    // so a grown frame survives mode-switch packs.
    private float userW;
    private float userH;
    // Retained so border resizes persist (bound in
    // setSettingsStore); null until bound (persisting no-ops).
    private WindowRectStore rectStore;
    // Saved regular rect fractions ([Windows] journal x/y/w/h),
    // loaded once in setSettingsStore and following every accepted
    // resize. hasSavedRect false = no saved rect (packed+centered).
    private float savedX;
    private float savedY;
    private float savedW;
    private float savedH;
    private boolean hasSavedRect;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /**
     * @param questList false when Tribunal is absent (journalwindow
     *                  :168-185): no Options/Quests/ShowAll/ShowActive,
     *                  and the Topics button takes the Options slot
     */
    public JournalWindowScreen(Skin skin, Drawable background, Drawable divider,
            BookWindowScreen.SoundHook sound, boolean questList) {
        this(skin, background, null, divider, sound, questList);
    }

    /** Frame ctor: thinBorder is the inner ring (MenuTextures.thinPanel()). */
    public JournalWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            BookWindowScreen.SoundHook sound, boolean questList) {
        this(skin, background, thinBorder, divider, null, sound, questList);
    }

    /** Frame + caption-plate ctor (plate art: MenuTextures.titlePlate()). */
    public JournalWindowScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            Drawable titlePlateBackground, BookWindowScreen.SoundHook sound, boolean questList) {
        super("journal", new Group());
        this.skin = skin;
        this.sound = sound != null ? sound : BookWindowScreen.SoundHook.NO_OP;
        this.questList = questList;
        this.dividerDrawable = divider;
        this.thinBorder = thinBorder;
        this.inT = background == null ? 0f : background.getTopHeight();
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        body = frame.body();
        titlePlate = new TitlePlate(skin, titlePlateBackground);
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, null);
        titlePlate.setText("Journal");

        leftContainer = pageContainer(BOOK_PAGE_WIDTH, BOOK_PAGE_HEIGHT);
        rightContainer = pageContainer(BOOK_PAGE_WIDTH, BOOK_PAGE_HEIGHT);
        leftIndex = pageContainer(INDEX_PAGE_WIDTH, INDEX_PAGE_HEIGHT);
        centerIndex = pageContainer(INDEX_PAGE_WIDTH, INDEX_PAGE_HEIGHT);
        rightIndex = pageContainer(INDEX_PAGE_WIDTH, INDEX_PAGE_HEIGHT);
        pageOneNum = new Label("1", skin);
        pageTwoNum = new Label("2", skin);

        optionsButton = navButton("Options", this::notifyOptions);
        bookTopicsButton = navButton("Topics", this::notifyOptions);
        prevButton = navButton("Prev", this::notifyPrevPage);
        nextButton = navButton("Next", this::notifyNextPage);
        closeButton = navButton("Close", this::notifyClose);
        journalButton = navButton("Journal", this::notifyJournal);

        // Batch-next23 slice 3: open-book chrome at the upstream
        // layout anchors (openmw_journal.layout: LeftBookPage 30 22,
        // RightBookPage 295 22, bottom row y=350). Presentation
        // only; handlers and visibility logic are byte-identical.
        Table pages = new Table(skin);
        // Pages keep their design height but shrink (clip) when
        // the stage clamps the window, instead of pushing the
        // button row over the bottom border (barter pattern).
        pages.add(leftContainer).width(BOOK_PAGE_WIDTH).height(BOOK_PAGE_HEIGHT)
            .expandY().minHeight(120f).padRight(25f);
        pages.add(rightContainer).width(BOOK_PAGE_WIDTH).height(BOOK_PAGE_HEIGHT)
            .expandY().minHeight(120f);
        Table bookButtons = new Table(skin);
        bookButtons.add(optionsButton).padLeft(40f).padRight(6f);
        bookButtons.add(bookTopicsButton).padRight(6f);
        bookButtons.add(pageOneNum).width(55f).align(Align.center);
        bookButtons.add(prevButton).padRight(6f);
        bookButtons.add(nextButton).padRight(6f);
        bookButtons.add(pageTwoNum).width(50f).align(Align.center);
        bookButtons.add(closeButton).padRight(6f);
        bookButtons.add(journalButton);

        bookPane = new Table(skin);
        bookPane.add(pages).padLeft(30f).padBottom(4f).expandY().fillY().minHeight(120f).row();
        bookPane.add(bookButtons).padBottom(6f);

        showAllButton = navButton("Show All", this::notifyShowAll);
        showActiveButton = navButton("Show Active", this::notifyShowActive);
        TextButton topicsButton = navButton("Topics", this::notifyTopics);
        questsButton = navButton("Quests", this::notifyQuests);
        if (!questList) {
            questsButton.setVisible(false);
        }
        TextButton cancelButton = navButton("Cancel", this::notifyCancel);
        optionsButtons = new Table(skin);
        optionsButtons.add(topicsButton).padRight(6f);
        optionsButtons.add(questsButton).padRight(6f);
        optionsButtons.add(showAllButton).padRight(6f);
        optionsButtons.add(showActiveButton).padRight(6f);
        optionsButtons.add(cancelButton);

        indexPane = new Table(skin);
        indexPane.add(leftIndex).width(INDEX_PAGE_WIDTH).height(INDEX_PAGE_HEIGHT)
            .expandY().minHeight(96f).padRight(8f);
        indexPane.add(centerIndex).width(INDEX_PAGE_WIDTH).height(INDEX_PAGE_HEIGHT)
            .expandY().minHeight(96f).padRight(8f);
        indexPane.add(rightIndex).width(INDEX_PAGE_WIDTH).height(INDEX_PAGE_HEIGHT)
            .expandY().minHeight(96f);

        topicsRows = new Table(skin);
        questsRows = new Table(skin);
        ScrollPane topicsScroll = new ScrollPane(topicsRows, skin);
        topicsScroll.setFadeScrollBars(true);
        topicsScroll.setScrollingDisabled(true, false);
        hoverScrollFocus(topicsScroll);
        ScrollPane questsScroll = new ScrollPane(questsRows, skin);
        questsScroll.setFadeScrollBars(true);
        questsScroll.setScrollingDisabled(true, false);
        hoverScrollFocus(questsScroll);
        topicsListPane = new Table(skin);
        // Lists keep their design height but shrink (scroll) when
        // the stage clamps the window, instead of pushing the
        // options button row over the bottom border.
        topicsListPane.add(topicsScroll).width(BOOK_PAGE_WIDTH * 2 + 8).height(BOOK_PAGE_HEIGHT)
            .expandY().minHeight(64f);
        questsListPane = new Table(skin);
        questsListPane.add(questsScroll).width(BOOK_PAGE_WIDTH * 2 + 8).height(BOOK_PAGE_HEIGHT)
            .expandY().minHeight(64f);

        optionsPane = new Table(skin);
        optionsPane.add(optionsButtons).align(Align.center).padBottom(6f).row();
        optionsPane.add(indexPane).align(Align.center).expandY().fillY().minHeight(96f).row();
        optionsPane.setVisible(false);

        if (divider != null) {
            body.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        body.add(bookPane).expandY().fillY();
        window.pack();
        ((Group) root()).addActor(window);
        attachResizeAndHover();
        attachKeysAndWheel();
        updateShowingPages();
        updateCloseJournalButton();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setTopicResolver(TopicResolver topicResolver) {
        this.topicResolver = topicResolver;
    }

    /**
     * Integrator seam for drop_ground precedence: wire to
     * {@code dragAndDrop::isOnDragAndDrop}. While it reports an
     * active item drag, border hover sets no resize cursor and
     * border drags propose no resize.
     */
    public void setItemDragActiveSupplier(BooleanSupplier itemDragActive) {
        this.itemDragActive = Objects.requireNonNull(itemDragActive, "itemDragActive");
    }

    /**
     * Load the saved regular rect fractions once; never reloaded
     * on resize (accepted resizes update the cache in
     * persistResizeRect). Unlike MapScreen/CharacterScreen there
     * is no move drag, maximize, pin or hidden gesture to bind:
     * upstream journal (@ f4bec41) is a BookWindowBase centered in
     * its ctor (journalwindow.cpp:96) with no tracked-window
     * setting values, so only resize persistence carries over.
     * Accepted resizes therefore keep the resized position (edge
     * drags move the origin); with no saved rect the window keeps
     * its packed, centered placement.
     */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        rectStore = WindowRectStore.forJournal(store);
        var loaded = rectStore.load("journal");
        if (loaded != null) {
            savedX = loaded.x();
            savedY = loaded.y();
            savedW = loaded.w();
            savedH = loaded.h();
            hasSavedRect = true;
        }
    }

    private float stageW() {
        var stage = window.getStage();
        return stage != null ? stage.getWidth() : lastStageW;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : lastStageH;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    private void attachResizeAndHover() {
        window.addListener(WindowChrome.resizeListener(window,
                () -> window.getPrefWidth(), () -> window.getPrefHeight(),
                this::stageW, this::stageH, this::applyResize));
        window.addListener(new InputListener() {
            @Override
            public boolean mouseMoved(InputEvent event, float x, float y) {
                boolean dragging = itemDragActive.getAsBoolean();
                if (dragging) {
                    hoverCursor = null;
                    return false;
                }
                String name = hoverCursorAt(x, y, false);
                if (name != null) {
                    MwCursors.set(name);
                    hoverCursor = name;
                } else if (hoverCursor != null) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
                return false;
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer,
                             com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && hoverCursor != null && !itemDragActive.getAsBoolean()) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
            }
        });
    }

    /**
     * Pure hover decision for a window-local point: the resize
     * pointer name for the border zone there, or null in the
     * interior and while an item drag is active (drop_ground
     * precedence). Uses the window's current size.
     */
    String hoverCursorAt(float localX, float localY, boolean dragActive) {
        return MwCursors.cursorForZone(
                WindowChrome.zoneAt(localX, localY, window.getWidth(), window.getHeight()),
                dragActive);
    }

    // Applies one engine resize proposal. The packed design size
    // is the floor (the fixed-width book spread cannot shrink
    // with packFit sizing; growing stretches the frame around
    // the top-left-anchored pages, as upstream's anchored layout
    // does) and the stage is the ceiling. The accepted size is
    // kept as the user size so onResize re-applies it after
    // packFit. Ignored while an item drag is active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, window.getPrefWidth(), sw);
        float ch = clampUserSize(h, window.getPrefHeight(), sh);
        userW = cw;
        userH = ch;
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        window.validate();
        persistResizeRect(sw, sh);
    }

    // Persists the accepted rect as regular fractions through the
    // journal WindowRectStore (MapScreen.persistResizeRect pattern;
    // regular-save clears the maximized flag there, mirrored in
    // WindowRectStore.forJournal). The cache follows the save so
    // the next onResize restores this rect instead of recenter.
    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("journal", fractions);
        savedX = fractions.x();
        savedY = fractions.y();
        savedW = fractions.w();
        savedH = fractions.h();
        hasSavedRect = true;
    }

    private static float clampUserSize(float proposed, float pref, float stage) {
        float floor = Math.min(Math.max(0f, pref), stage);
        return Math.min(stage, Math.max(proposed, floor));
    }

    // Re-apply the user size after packFit (see onResize).
    private void applyUserSize(float stageWidth, float stageHeight) {
        if (userW <= 0f && userH <= 0f) {
            return;
        }
        float cw = userW > 0f
                ? clampUserSize(userW, window.getWidth(), stageWidth)
                : window.getWidth();
        float ch = userH > 0f
                ? clampUserSize(userH, window.getHeight(), stageHeight)
                : window.getHeight();
        if (cw != window.getWidth() || ch != window.getHeight()) {
            window.setSize(cw, ch);
            window.validate();
        }
    }

    // Re-apply the saved regular rect after packFit: fractionRect
    // inverts toFractions inside the view, then the containment
    // clamps apply (packed size floor of the current mode, stage
    // ceiling, position clamped on-stage), so a saved rect can
    // never shrink the spread or leave the stage. Returns false
    // with no saved rect, keeping the centered placement.
    private boolean applySavedRect(float stageWidth, float stageHeight) {
        if (!hasSavedRect || stageWidth <= 0f || stageHeight <= 0f) {
            return false;
        }
        float[] rect = UiScale.fractionRect(savedX, savedY, savedW, savedH,
                stageWidth, stageHeight);
        float cw = clampUserSize(rect[2], window.getPrefWidth(), stageWidth);
        float ch = clampUserSize(rect[3], window.getPrefHeight(), stageHeight);
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(rect[0], cw, stageWidth),
                WindowChrome.clampY(rect[1], ch, stageHeight));
        window.validate();
        return true;
    }

    private Group pageContainer(int width, int height) {
        // Page fragments may overflow the container by design
        // (split blocks); the clipping container keeps paint in.
        Group container = new ClippedGroup();
        container.setSize(width, height);
        return container;
    }

    private TextButton navButton(String text, Runnable action) {
        TextButton button = new TextButton(text, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    // OpenMW journalwindow.cpp:111-115, :132-136, :415-421, :659-665
    // @ f4bec41 (key press and wheel on the book pages; libGDX
    // wheel-down is positive amountY where MyGUI rel is negative).
    private void attachKeysAndWheel() {
        InputListener paging = new InputListener() {
            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                if (amountY > 0) {
                    notifyNextPage();
                } else if (amountY < 0) {
                    notifyPrevPage();
                }
                return true;
            }

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.UP) {
                    notifyPrevPage();
                    return true;
                }
                if (keycode == Input.Keys.DOWN) {
                    notifyNextPage();
                    return true;
                }
                return false;
            }
        };
        window.addListener(paging);
        leftContainer.addListener(paging);
        rightContainer.addListener(paging);
    }

    /**
     * Open the journal (journalwindow.cpp:239-267 @ f4bec41):
     * empty or full journal book pushed, fast-forwarded to the
     * last spread. The integrator calls JournalModel.load()
     * before this and unload() after the screen pops.
     */
    public void open(JournalBooks newBooks, JournalModel newModel, boolean journalEmpty) {
        books = newBooks;
        model = newModel;
        questMode = false;
        allQuests = false;
        optionsMode = false;
        topicsMode = false;
        topicIndexBook = null;
        states.clear();
        if (books != null) {
            BookTypeset.TypesetBook journalBook = journalEmpty ? books.createEmptyJournalBook() : books.createJournalBook();
            states.push(new DisplayState(journalBook, pagingFor(journalBook, true)));
            states.peek().paging.goToLastSpread();
        }
        setBookMode();
        updateShowingPages();
        recenter();
    }

    // OpenMW journalwindow.cpp:269-280 @ f4bec41 (onClose).
    @Override
    public void onExit() {
        states.clear();
        topicIndexBook = null;
        leftContainer.clearChildren();
        rightContainer.clearChildren();
    }

    // OpenMW journalwindow.cpp:284-295 @ f4bec41 (setBookMode).
    private void setBookMode() {
        optionsMode = false;
        topicsMode = false;
        showOptionsPane(false);
        optionsButton.setVisible(questList);
        bookTopicsButton.setVisible(!questList);
        updateShowingPages();
        updateCloseJournalButton();
    }

    // OpenMW journalwindow.cpp:297-329 @ f4bec41 (setOptionsMode).
    // In Java the overlay takes the book pane's place in the
    // window instead of covering the right page.
    private void setOptionsMode() {
        optionsMode = true;
        topicsMode = false;
        showOptionsPane(true);
        showAllButton.setVisible(questMode && !allQuests);
        showActiveButton.setVisible(questMode && allQuests);
        if (questMode) {
            notifyQuests();
        } else {
            notifyTopics();
        }
    }

    // The window Table holds one pane row at a time; mode switches
    // rebuild it (libGDX 1.14 Table cells have no visibility flag).
    private void showOptionsPane(boolean options) {
        body.reset();
        body.setBackground(thinBorder);
        if (dividerDrawable != null) {
            body.add(new Divider(dividerDrawable)).fillX().padBottom(6f).row();
        }
        body.add(options ? optionsPane : bookPane).expandY().fillY();
        optionsPane.setVisible(options);
        bookPane.setVisible(!options);
        window.pack();
        recenter();
    }

    private static final int OPTIONS_INDEX = 0;
    private static final int OPTIONS_TOPICS = 1;
    private static final int OPTIONS_QUESTS = 2;

    private void showOptionsBody(int kind) {
        optionsPane.reset();
        optionsPane.add(optionsButtons).align(Align.center).padBottom(6f).row();
        Table body = kind == OPTIONS_TOPICS ? topicsListPane : kind == OPTIONS_QUESTS ? questsListPane : indexPane;
        // The options body absorbs a clamped window height
        // (lists scroll, index pages clip) so the button row
        // on top never leaves the frame.
        optionsPane.add(body).align(Align.center).expandY().fillY()
            .minHeight(kind == OPTIONS_INDEX ? 96f : 64f);
    }

    // OpenMW journalwindow.cpp:331-339 @ f4bec41 (pushBook).
    public void pushBook(BookTypeset.TypesetBook book) {
        states.push(new DisplayState(book, pagingFor(book, false)));
        updateShowingPages();
        updateCloseJournalButton();
    }

    // OpenMW journalwindow.cpp:341-347 @ f4bec41 (replaceBook).
    public void replaceBook(BookTypeset.TypesetBook book) {
        if (states.isEmpty()) {
            pushBook(book);
            return;
        }
        DisplayState top = states.peek();
        top.book = book;
        top.paging = pagingFor(book, false);
        updateShowingPages();
    }

    // OpenMW journalwindow.cpp:349-354 @ f4bec41 (popBook).
    public void popBook() {
        if (!states.isEmpty()) {
            states.pop();
        }
        updateShowingPages();
        updateCloseJournalButton();
    }

    public int bookStackDepth() {
        return states.size();
    }

    // Journal books carry one typeset section per entry
    // (JournalBooks.addJournalEntry ends each entry with a
    // section break), so an entry sits on every page whose
    // window overlaps its section rect, the same overlap test
    // TypesetBook.visitRuns uses. Topic and quest books get
    // entry-free pages: only their spread cursor matters.
    private JournalPaging pagingFor(BookTypeset.TypesetBook book, boolean journalBook) {
        if (!journalBook || model == null) {
            List<List<Integer>> pages = new ArrayList<>(book.pageCount());
            for (int page = 0; page < book.pageCount(); page++) {
                pages.add(List.of());
            }
            return new JournalPaging(List.of(), pages);
        }
        List<String> questOfEntry = new ArrayList<>();
        model.visitJournalEntries("", view -> questOfEntry.add(view.entry.questId()));
        Map<String, List<Integer>> byQuest = new LinkedHashMap<>();
        for (int entry = 0; entry < questOfEntry.size(); entry++) {
            byQuest.computeIfAbsent(questOfEntry.get(entry), quest -> new ArrayList<>()).add(entry);
        }
        List<JournalPaging.Quest> quests = new ArrayList<>();
        byQuest.forEach((questId, indices) -> quests.add(new JournalPaging.Quest(questId, indices)));
        List<List<Integer>> pages = new ArrayList<>(book.pageCount());
        int sections = Math.min(questOfEntry.size(), book.sections().size());
        for (BookTypeset.Page page : book.pages()) {
            List<Integer> onPage = new ArrayList<>();
            for (int section = 0; section < sections; section++) {
                BookTypeset.Rect rect = book.sections().get(section).rect;
                if (rect.top < page.second() && rect.bottom > page.first()) {
                    onPage.add(section);
                }
            }
            pages.add(onPage);
        }
        return new JournalPaging(quests, pages);
    }

    // OpenMW journalwindow.cpp:356-361 @ f4bec41
    // (updateCloseJournalButton).
    private void updateCloseJournalButton() {
        closeButton.setVisible(states.size() < 2);
        journalButton.setVisible(states.size() >= 2);
    }

    private void showJournalButton() {
        journalButton.setVisible(true);
    }

    // OpenMW journalwindow.cpp:363-413 @ f4bec41 (updateShowingPages,
    // minus the key-focus swap at :390-393).
    private void updateShowingPages() {
        DisplayState top = states.peek();
        int pageCount = top != null ? top.book.pageCount() : 0;
        int page = top != null ? top.page() : 0;
        int relPages = pageCount - page;
        nextButton.setVisible(top != null && top.paging.canNext());
        prevButton.setVisible(top != null && top.paging.canPrev());
        pageOneNum.setVisible(relPages > 0);
        pageTwoNum.setVisible(relPages > 1);
        pageOneNum.setText(String.valueOf(page + 1));
        pageTwoNum.setText(String.valueOf(page + 2));
        showBodyPage(leftContainer, top, page);
        showBodyPage(rightContainer, top, page + 1);
    }

    private void showBodyPage(Group container, DisplayState top, int pageIndex) {
        container.clearChildren();
        if (top != null && pageIndex < top.book.pageCount()) {
            Group page = typesetPage(top.book, pageIndex, false);
            page.setPosition(0, BOOK_PAGE_HEIGHT - page.getHeight());
            container.addActor(page);
            container.setVisible(true);
        } else {
            container.setVisible(false);
        }
    }

    // OpenMW journalwindow.cpp:423-441 @ f4bec41 (notifyTopicClicked).
    public void openTopic(String topicId) {
        if (books == null || topicId == null) {
            return;
        }
        BookTypeset.TypesetBook topicBook = books.createTopicBook(topicId);
        if (states.size() > 1) {
            replaceBook(topicBook);
        } else {
            pushBook(topicBook);
        }
        showOptionsPane(false);
        optionsButton.setVisible(questList);
        bookTopicsButton.setVisible(!questList);
        showJournalButton();
        optionsMode = false;
        topicsMode = false;
        sound.play("book page");
    }

    // OpenMW journalwindow.cpp:452-469 @ f4bec41 (notifyQuestClicked).
    public void openQuest(String questName) {
        if (books == null || questName == null) {
            return;
        }
        BookTypeset.TypesetBook questBook = books.createQuestBook(questName);
        if (states.size() > 1) {
            replaceBook(questBook);
        } else {
            pushBook(questBook);
        }
        showOptionsPane(false);
        optionsButton.setVisible(questList);
        bookTopicsButton.setVisible(!questList);
        showJournalButton();
        optionsMode = false;
        sound.play("book page");
    }

    // OpenMW journalwindow.cpp:443-450 @ f4bec41 (notifyTopicSelected).
    private void notifyTopicSelected(String topicName) {
        String topicId = topicResolver != null ? topicResolver.topicIdForName(topicName) : null;
        openTopic(topicId != null ? topicId : topicName);
    }

    // OpenMW journalwindow.cpp:471-492 @ f4bec41 (notifyOptions).
    private void notifyOptions() {
        setOptionsMode();
        if (topicIndexBook == null && books != null) {
            topicIndexBook = books.createTopicIndexBook();
            renderIndexPages();
        }
    }

    private void renderIndexPages() {
        int count = books != null ? books.indexPagesCount() : 2;
        setIndexPage(leftIndex, 0);
        if (count == 3) {
            setIndexPage(centerIndex, 1);
            setIndexPage(rightIndex, 2);
            centerIndex.setVisible(true);
        } else {
            centerIndex.clearChildren();
            centerIndex.setVisible(false);
            setIndexPage(rightIndex, 1);
        }
    }

    private void setIndexPage(Group container, int pageIndex) {
        container.clearChildren();
        if (topicIndexBook != null && pageIndex < topicIndexBook.pageCount()) {
            Group page = typesetPage(topicIndexBook, pageIndex, true);
            page.setPosition(0, INDEX_PAGE_HEIGHT - page.getHeight());
            container.addActor(page);
        }
    }

    // OpenMW journalwindow.cpp:494-501 @ f4bec41 (notifyJournal).
    private void notifyJournal() {
        if (states.size() > 1) {
            popBook();
            sound.play("book page");
        }
    }

    // OpenMW journalwindow.cpp:518-544 @ f4bec41
    // (notifyIndexLinkClicked).
    private void notifyIndexLinkClicked(int character) {
        leftIndex.setVisible(false);
        centerIndex.setVisible(false);
        rightIndex.setVisible(false);
        showOptionsBody(OPTIONS_TOPICS);
        topicsMode = true;
        topicsRows.clear();
        if (books != null) {
            fillTopicNames(character);
        }
        sound.play("book page");
        window.pack();
        recenter();
    }

    private void fillTopicNames(int character) {
        if (model != null) {
            model.visitTopicNamesStartingWith(character, name ->
                addListRow(topicsRows, name, () -> notifyTopicSelected(name), false));
        }
        topicsRows.row();
    }

    // OpenMW journalwindow.cpp:546-560 @ f4bec41 (notifyTopics).
    private void notifyTopics() {
        questMode = false;
        topicsMode = false;
        leftIndex.setVisible(true);
        centerIndex.setVisible(books != null && books.indexPagesCount() == 3);
        rightIndex.setVisible(true);
        showOptionsBody(OPTIONS_INDEX);
        showAllButton.setVisible(false);
        showActiveButton.setVisible(false);
        sound.play("book page");
        window.pack();
        recenter();
    }

    // OpenMW journalwindow.cpp:589-625 @ f4bec41 (notifyQuests).
    // AddNamesToList (:562-571) fills unsorted, then list->sort()
    // orders it; SetNamesInactive (:572-587) dims finished quests,
    // here a grey label in place of the selected skin.
    private void notifyQuests() {
        questMode = true;
        leftIndex.setVisible(false);
        centerIndex.setVisible(false);
        rightIndex.setVisible(false);
        showOptionsBody(OPTIONS_QUESTS);
        showAllButton.setVisible(!allQuests);
        showActiveButton.setVisible(allQuests);
        questsRows.clear();
        if (model != null) {
            List<String> names = new ArrayList<>();
            model.visitQuestNames(!allQuests, (name, finished) -> names.add(name));
            names.sort(String::compareTo);
            Set<String> finishedNames = new HashSet<>();
            if (allQuests) {
                model.visitQuestNames(false, (name, finished) -> {
                    if (finished) {
                        finishedNames.add(name);
                    }
                });
            }
            for (String name : names) {
                boolean finished = finishedNames.contains(name);
                addListRow(questsRows, name, () -> openQuest(name), finished);
            }
        }
        questsRows.row();
        sound.play("book page");
        window.pack();
        recenter();
    }

    // OpenMW journalwindow.cpp:627-637 @ f4bec41
    // (notifyShowAll / notifyShowActive).
    private void notifyShowAll() {
        allQuests = true;
        notifyQuests();
    }

    private void notifyShowActive() {
        allQuests = false;
        notifyQuests();
    }

    // OpenMW journalwindow.cpp:639-650 @ f4bec41 (notifyCancel).
    private void notifyCancel() {
        if (topicsMode) {
            notifyTopics();
        } else {
            setBookMode();
            sound.play("book page");
        }
    }

    // OpenMW journalwindow.cpp:652-657 @ f4bec41 (notifyClose).
    private void notifyClose() {
        sound.play("book close");
        if (listener != null) {
            listener.onCloseRequest();
        }
    }

    // OpenMW journalwindow.cpp:667-684 @ f4bec41 (notifyNextPage),
    // bounds via the JournalPaging cursor (journalwindow.cpp:676).
    private void notifyNextPage() {
        if (optionsMode || states.isEmpty()) {
            return;
        }
        DisplayState top = states.peek();
        if (top.paging.next()) {
            sound.play("book page");
            updateShowingPages();
        }
    }

    // OpenMW journalwindow.cpp:686-702 @ f4bec41 (notifyPrevPage).
    private void notifyPrevPage() {
        if (optionsMode || states.isEmpty()) {
            return;
        }
        DisplayState top = states.peek();
        if (top.paging.prev()) {
            sound.play("book page");
            updateShowingPages();
        }
    }

    private void addListRow(Table rows, String name, Runnable action, boolean inactive) {
        TextButton row = new TextButton(name, skin);
        row.getLabel().setAlignment(Align.left);
        if (inactive) {
            row.getLabel().setColor(0.55f, 0.55f, 0.55f, 1f);
        }
        row.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        rows.add(row).align(Align.left).expandX().padLeft(4f).row();
    }

    // One typeset page as positioned run labels; interactive runs
    // (topic links in the body, index letters on the index pages)
    // get hover colours and a click. X follows hitTest
    // (bookpage.cpp:266-293) as in BookWindowScreen.
    private Group typesetPage(BookTypeset.TypesetBook book, int pageIndex, boolean indexPage) {
        BookTypeset.Page page = book.pages().get(pageIndex);
        // Page width, not book.getSize()[0]: that is the max line
        // width (bookpage.cpp:207-210 @ f4bec41), narrower than the
        // page whenever lines do not fill it (index letters).
        int width = indexPage ? INDEX_PAGE_WIDTH : BOOK_PAGE_WIDTH;
        int height = Math.max(1, page.second() - page.first());
        Group group = new Group();
        group.setSize(width, height);
        book.visitRuns(page.first(), page.second(), (section, line, run) -> {
            String text = run.text();
            if (text.isEmpty()) {
                return;
            }
            // BookTypeset's default normal colour is black (for the
            // parchment book page); journal entries sit on the black
            // panel, so black runs fall back to the skin default.
            BookTypeset.Colour nc = run.style.normalColour;
            boolean black = nc != null && nc.red() == 0 && nc.green() == 0 && nc.blue() == 0;
            Label label = BookWindowScreen.runLabel(text, skin, run.style.fontName, black ? null : nc);
            int lineHeight = Math.max(1, line.rect.height());
            label.setSize(Math.max(1, run.right - run.left), lineHeight);
            label.setPosition(section.rect.left + line.rect.left + run.left,
                height - (line.rect.top - page.first()) - lineHeight);
            if (run.style.interactiveId != 0) {
                wireLink(label, run.style, indexPage);
            }
            group.addActor(label);
        });
        return group;
    }

    private void wireLink(Label label, BookTypeset.Style style, boolean indexPage) {
        long id = style.interactiveId;
        label.addListener(new ClickListener() {
            @Override
            public void enter(InputEvent event, float x, float y, int pointer, com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && style.hotColour != null) {
                    label.setColor(style.hotColour.red(), style.hotColour.green(), style.hotColour.blue(), 1f);
                }
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer, com.badlogic.gdx.scenes.scene2d.Actor toActor) {
                if (pointer == -1 && style.normalColour != null) {
                    label.setColor(style.normalColour.red(), style.normalColour.green(), style.normalColour.blue(), 1f);
                }
            }

            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (indexPage) {
                    notifyIndexLinkClicked((int) id);
                } else {
                    onBodyLinkClicked(id);
                }
            }
        });
    }

    // Body topic links carry JournalBooks hash-code ids
    // (JournalBooks.addSpan); the resolver maps them back to the
    // topic id notifyTopicClicked needs, else the listener sees
    // the raw interactive id.
    private void onBodyLinkClicked(long interactiveId) {
        String topicId = topicResolver != null ? topicResolver.topicIdFor(interactiveId) : null;
        if (topicId != null) {
            openTopic(topicId);
        } else if (listener != null) {
            listener.onTopicLink(interactiveId);
        }
    }

    private void recenter() {
        // The last onResize size, not the stage's: mode switches
        // re-pack at the size the window was laid out for
        // (barter pattern; a stage may report another size).
        if (lastStageW > 0f) {
            onResize(lastStageW, lastStageH);
            return;
        }
        var stage = ((Group) root()).getStage();
        if (stage != null) {
            onResize(stage.getWidth(), stage.getHeight());
        }
    }

    /**
     * Center the pane for this stage size, clamped on-stage. A
     * saved regular rect (setSettingsStore load or an accepted
     * resize) wins over recenter, size and position alike, as the
     * tracked rect does in MapScreen.onResize.
     */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        UiWindow.packFit(window, stageWidth, stageHeight);
        applyUserSize(stageWidth, stageHeight);
        if (applySavedRect(stageWidth, stageHeight)) {
            return;
        }
        window.setPosition(
            WindowChrome.clampX(stageWidth * 0.5f - window.getWidth() * 0.5f,
                window.getWidth(), stageWidth),
            WindowChrome.clampY(stageHeight * 0.5f - window.getHeight() * 0.5f,
                window.getHeight(), stageHeight),
            Align.bottomLeft);
    }
}
