package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemTooltipText;
import io.github.jvmmw.esm.ItemSortFilter;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.TimeUtils;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Container partner window, ported from OpenMW {@code ContainerWindow}
 * (container.cpp:37-415 @ f4bec41). Home of the header-inline one-shot
 * {@code treatNextOpenAsLoot} flag (container.hpp; consumed at
 * container.cpp:159-168) and of {@code clear} folded into
 * {@link #resetReference} (:195-201). Theft permission, live model
 * moves and the dispose-corpse purge (:280-341) report through
 * {@link Listener}; the integrator performs them.
 */
public final class ContainerWindow extends UiScreen {
    /** Model choice from setPtr (:165-180). */
    public enum Mode {
        Loot,
        Pickpocket
    }

    /** Container row click decision (see {@link #decideClickAction}). */
    public enum ClickAction {
        TAKE,
        READ,
        NONE
    }

    /** Second click within this window on the same row is a double-click (0.4s, LocalMapView tap counting). */
    public static final long DOUBLE_CLICK_WINDOW_MS = 400L;

    public interface Listener {
        void onCloseRequest();
        /** This screen left the stack, by button or Esc (onClose :208-222). */
        void onPaneClosed();
        /** transferItem branch (:125-136): instant take, theft callback inside. */
        void onTakeItem(ItemStack stack, int count);
        /** dragItem branch (:112-123) when no controller is bound. */
        void onDragItem(ItemStack stack, int count);
        /**
         * Second click on a BOOK row: read in place without taking
         * (Book::use -> ActionRead, mwclass/book.cpp:155-158 @
         * f4bec41). Default no-op so existing listeners keep working.
         */
        default void onReadItem(ItemStack stack) {
        }
        /** onTakeAllButtonClicked (:229-278) transfers; this window closes after. */
        void onTakeAll();
        /** onDisposeCorpseButtonClicked (:280-341), corpse mode only. */
        void onDisposeCorpse();
    }

    /** messageBox analogue for refusal keys (:82). */
    public interface MessageCallback {
        void message(String key);
    }

    /** onDropItem validation (:138-147): organic/capacity gate outside. */
    public interface DropValidator {
        boolean canDrop(ItemStack stack, int count);
    }

    private final Table window;
    private final Table body;
    private final float thinL;
    private final float thinR;
    private final float thinT;
    private final float thinB;
    private final Skin skin;
    private final TitlePlate titlePlate;
    private final ItemView itemView;
    private final float inL;
    private final float inR;
    private final float inT;
    private final float inB;
    private Cell itemViewCell;
    private Cell dividerCell;
    private boolean hasDivider;
    private final ItemSortFilter sortFilter = new ItemSortFilter();
    private final CountDialog countDialog;
    private final ItemTooltip itemTooltip;
    private final DragAndDrop dragAndDrop;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // CharacterScreen/SpellListScreen: hover maps zones via
    // MwCursors.cursorForZone, drag proposals apply through
    // applyResize. Suppressed while an item drag is active
    // (drop_ground precedence, DragAndDrop.java:109): the default
    // supplier reads the bound DragAndDrop, and the setter below is
    // the integrator/test seam the adopted windows expose.
    private BooleanSupplier itemDragActive;
    // User-resized size (0 = design minimum). onResize re-applies
    // it after packFit, clamped [design minimum, stage], unless
    // the maximized rect wins.
    private float userW;
    private float userH;
    private float lastStageW;
    private float lastStageH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // Retained so border resizes persist through the same store the
    // move drag uses (bound in setSettingsStore).
    private WindowRectStore rectStore;
    private final TextButton disposeCorpseButton;
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private ItemStack selected;
    private int lastClickedIndex = -1;
    private long lastClickMs;
    private String lastClickedRecordId = "";
    private Mode mode = Mode.Loot;
    private boolean treatNextOpenAsLoot;
    private boolean updateNextFrame;
    private boolean transferPending;
    private Listener listener;
    private MessageCallback messageCallback;
    private DropValidator dropValidator;

    // OpenMW container.cpp:37-67 @ f4bec41 (ctor): Dispose/Take/Close
    // buttons and the item view; controller buttons (:62-66) SKIPPED.
    public ContainerWindow(Skin skin, Drawable background, Drawable divider, DragAndDrop dragAndDrop) {
        this(skin, background, null, divider, dragAndDrop);
    }

    /** Frame ctor: thinBorder is the inner ring (MenuTextures.thinPanel()). */
    public ContainerWindow(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            DragAndDrop dragAndDrop) {
        this(skin, background, thinBorder, divider, null, dragAndDrop);
    }

    /** Frame + caption-plate ctor (plate art: MenuTextures.titlePlate()). */
    public ContainerWindow(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            Drawable titlePlateBackground, DragAndDrop dragAndDrop) {
        super("container", new Group());
        this.skin = skin;
        this.dragAndDrop = dragAndDrop;
        this.itemDragActive = () -> dragAndDrop != null && dragAndDrop.isOnDragAndDrop();
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        body = frame.body();
        // Body fills the window when the pack floor makes the
        // window bigger than the content pref (the expanding
        // item view needs the slack height).
        frame.bodyCell().expand().fill();
        thinL = thinBorder == null ? 0f : thinBorder.getLeftWidth();
        thinR = thinBorder == null ? 0f : thinBorder.getRightWidth();
        thinT = thinBorder == null ? 0f : thinBorder.getTopHeight();
        thinB = thinBorder == null ? 0f : thinBorder.getBottomHeight();
        inL = background == null ? 0f : background.getLeftWidth();
        inR = background == null ? 0f : background.getRightWidth();
        inT = background == null ? 0f : background.getTopHeight();
        inB = background == null ? 0f : background.getBottomHeight();
        hasDivider = divider != null;
        titlePlate = new TitlePlate(skin, titlePlateBackground);
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, null);
        itemView = new ItemView(skin);
        itemView.setListener(new ItemView.Listener() {
            @Override
            public void onItemClicked(int index) {
                onItemClickedTracked(index, shiftPressed(), controlPressed(), altPressed());
            }

            @Override
            public void onBackgroundClicked() {
                onBackgroundSelected();
            }

            @Override
            public void onItemDragStart(int index, float stageX, float stageY) {
                startItemDrag(index, stageX, stageY);
            }

            @Override
            public void onItemDragMoved(float stageX, float stageY) {
                if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
                    dragAndDrop.moveGhost(stageX, stageY);
                }
            }

            @Override
            public void onItemDragEnd(int index, float stageX, float stageY) {
                endItemDrag(stageX, stageY);
            }

            @Override
            public void onItemHovered(int index, float stageX, float stageY) {
                showItemTooltip(index, stageX, stageY);
            }

            @Override
            public void onItemHoverMoved(float stageX, float stageY) {
                itemTooltip.trackMouse((int) stageX, (int) stageY);
            }

            @Override
            public void onItemHoverEnd() {
                itemTooltip.clear();
            }
        });
        itemTooltip = new ItemTooltip(skin, background);
        countDialog = new CountDialog(skin, background, divider);
        countDialog.setListener(new CountDialog.Listener() {
            @Override
            public void onOkClicked(int count) {
                if (selected != null) {
                    if (transferPending) {
                        transferItem(count);
                    } else {
                        dragItem(count);
                    }
                }
                selected = null;
            }

            @Override
            public void onCancelClicked() {
                selected = null;
            }
        });

        disposeCorpseButton = new TextButton("Dispose Corpse", skin);
        disposeCorpseButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onDisposeCorpseButtonClicked();
            }
        });
        TextButton takeButton = new TextButton("Take All", skin);
        takeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onTakeAllButtonClicked();
            }
        });
        TextButton closeButton = new TextButton("Close", skin);
        closeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCloseButtonClicked();
            }
        });

        Table buttons = UiWindow.tl();
        buttons.add(disposeCorpseButton).padRight(8f);
        buttons.add(takeButton).padRight(8f);
        buttons.add(closeButton);

        if (divider != null) {
            dividerCell = body.add(new Divider(divider)).fillX().padBottom(6f);
            body.row();
        }
        // The grid fills whatever size the packed window has
        // (floored at the design size in onResize); no exact
        // pixel size on this container cell. expandX joins
        // expandY so a border-grown frame widens the grid too
        // (the SpellListScreen pattern), not only its height.
        itemViewCell = body.add(itemView).fillX().fillY().expandX().expandY().padBottom(8f)
            .align(Align.topLeft);
        body.row();
        body.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        ((Group) root()).addActor(itemTooltip);
        attachResizeAndHover();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setMessageCallback(MessageCallback callback) {
        this.messageCallback = callback;
    }

    public void setDropValidator(DropValidator validator) {
        this.dropValidator = validator;
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * CharacterScreen: wire to {@code dragAndDrop::isOnDragAndDrop}.
     * While it reports an active item drag, border hover sets no
     * resize cursor and border drags propose no resize. Unwired,
     * the bound DragAndDrop decides.
     */
    public void setItemDragActiveSupplier(BooleanSupplier itemDragActive) {
        this.itemDragActive = Objects.requireNonNull(itemDragActive, "itemDragActive");
    }

    private float stageW() {
        var stage = window.getStage();
        return stage != null ? stage.getWidth() : lastStageW;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : lastStageH;
    }

    // Design minimum width (see onResize): the panel/ring insets
    // plus the 436px design item view. This is the resize floor,
    // not the packed pref: the packed pref follows the current
    // (possibly grown) frame and would floor a shrink at the
    // grown size.
    private float minWindowWidth() {
        return inL + inR + thinL + thinR + 436f;
    }

    // Design minimum height (see onResize): caption, insets, the
    // fixed rows and the 300px design item view.
    private float minWindowHeight() {
        float fixedH = (hasDivider ? 8f : 0f) + 8f + disposeCorpseButton.getPrefHeight();
        return inT + UiWindow.CAPTION_H + inB + thinT + thinB + fixedH + 8f + 300f;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // MW_Window outer/inner border Action widgets :466-535
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // This window also carries a bubble-phase move drag in
    // setSettingsStore, and one border press must not start two
    // gestures: the resize listener and the guard are capture
    // listeners, in that order, so a border press records the
    // resize grab and then stops before the bubble phase.
    // Interior presses pass through untouched.
    private void attachResizeAndHover() {
        window.addCaptureListener(WindowChrome.resizeListener(window,
                this::minWindowWidth, this::minWindowHeight,
                this::stageW, this::stageH, this::applyResize));
        window.addCaptureListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (button != 0 || itemDragActive.getAsBoolean()) {
                    return false;
                }
                if (WindowChrome.zoneAt(x, y, window.getWidth(), window.getHeight())
                        == WindowChrome.Edge.NONE) {
                    return false;
                }
                event.stop();
                return true;
            }
        });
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

    // Applies one engine resize proposal. The design minimum
    // (436x300 item view plus the fixed rows, the onResize floor
    // below) is the floor and the stage the ceiling. The item
    // grid fills the frame (ItemView Left Top Stretch,
    // openmw_container_window.layout:9 @ f4bec41; the grid
    // derives its rows and columns from its size, ItemView.java
    // layoutWidgets), so it reflows into the grown frame. The
    // accepted rect persists through the same WindowRectStore
    // the move drag uses, and the cached winSettings follow it,
    // so the next onResize loads the grown rect instead of
    // snapping back. Ignored while an item drag is active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, minWindowWidth(), sw);
        float ch = clampUserSize(h, minWindowHeight(), sh);
        userW = cw;
        userH = ch;
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        relayoutItemView(cw, ch);
        window.invalidateHierarchy();
        window.validate();
        // The frame nests the body table inside the window table:
        // validating the window sizes the body, and validating
        // the body lays its cells out at that size this pass.
        body.validate();
        persistResizeRect(sw, sh);
    }

    // Explicit grid budget for a grown frame (the InventoryWindow
    // relayout pattern): the frame nests the body table inside
    // the window table, and the body's expand distribution alone
    // does not resize the grid cell in the same pass, so the cell
    // takes the frame size minus the fixed overhead the design
    // minimum already accounts for (436x300 grid at the floor).
    private void relayoutItemView(float cw, float ch) {
        float gridW = Math.max(0f, cw - (minWindowWidth() - 436f));
        float gridH = Math.max(0f, ch - (minWindowHeight() - 300f));
        itemViewCell.width(gridW).height(gridH);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("container", fractions);
        if (winSettings != null) {
            winSettings = new io.github.jvmmw.settings.WindowRectSettings.WindowSettings(
                    new io.github.jvmmw.settings.WindowRectSettings.WindowRect(
                            fractions.x(), fractions.y(), fractions.w(), fractions.h()),
                    winSettings.maximized(), false);
        }
    }

    private static float clampUserSize(float proposed, float floor, float stage) {
        float f = Math.min(Math.max(0f, floor), stage);
        return Math.min(stage, Math.max(proposed, f));
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /** Place the window beside the inventory rect so items drag between them. */
    public void placeBeside(float invX, float invY, float invW, float invH, float stageW, float stageH) {
        float gap = 8f;
        float x = invX + invW + gap;
        if (x + window.getWidth() > stageW) {
            x = invX - window.getWidth() - gap;
        }
        x = Math.max(0f, Math.min(x, Math.max(0f, stageW - window.getWidth())));
        float y = Math.max(0f, Math.min(invY, Math.max(0f, stageH - window.getHeight())));
        window.setPosition(x, y, Align.bottomLeft);
    }

    /** The owned count dialog; the integrator pushes/pops it (:97). */
    public CountDialog countDialog() {
        return countDialog;
    }

    public Mode mode() {
        return mode;
    }

    // Header-inline treatNextOpenAsLoot (container.hpp; fold-in per plan
    // Section 1): one-shot flag consumed by the next open.
    public void setTreatNextOpenAsLoot(boolean treat) {
        treatNextOpenAsLoot = treat;
    }

    public boolean treatNextOpenAsLoot() {
        return treatNextOpenAsLoot;
    }

    // Inline getItemView/getModel (container.hpp @ f4bec41, fold-in).
    public ItemView getItemView() {
        return itemView;
    }

    public List<ItemStack> getModel() {
        return source;
    }

    public ItemSortFilter getSortFilterModel() {
        return sortFilter;
    }

    // OpenMW container.cpp:155-193 @ f4bec41 (setPtr). The C++ throws on
    // an invalid arg (:157-158); Java callers pass resolved stacks, so
    // the mode choice is the part kept: dead actor loots (:163), living
    // NPC pickpockets unless the one-shot flag fires (:159-172).
    public void setPtr(String heading, List<ItemStack> stacks, boolean isActor, boolean dead, boolean isNpc) {
        boolean lootAnyway = treatNextOpenAsLoot;
        treatNextOpenAsLoot = false;
        boolean loot = isActor && dead;
        mode = isNpc && !loot && !lootAnyway ? Mode.Pickpocket : Mode.Loot;
        disposeCorpseButton.setVisible(loot);
        titlePlate.setText(heading == null ? "" : heading);
        source = stacks == null ? List.of() : List.copyOf(stacks);
        clearLastClick();
        refreshView();
        itemView.resetScrollBars();
        window.pack();
    }

    /** Direct show with an explicit mode (preview layouts, tests). */
    public void show(String heading, List<ItemStack> stacks, Mode showMode, boolean corpse) {
        mode = showMode == null ? Mode.Loot : showMode;
        disposeCorpseButton.setVisible(corpse);
        titlePlate.setText(heading == null ? "" : heading);
        source = stacks == null ? List.of() : List.copyOf(stacks);
        clearLastClick();
        refreshView();
        itemView.resetScrollBars();
        window.pack();
    }

    private void refreshView() {
        displayed = sortFilter.update(source, null, null);
        itemView.setModel(displayed);
    }

    // resetReference (:195-201); header-inline clear folds into this.
    public void resetReference() {
        source = List.of();
        displayed = List.of();
        selected = null;
        clearLastClick();
        itemView.setModel(List.of());
    }

    // onClose (:208-222): mechanics onClose + transfer-target removal
    // are integrator hooks; the model/view nulling stays here.
    @Override
    public void onExit() {
        if (listener != null) {
            listener.onPaneClosed();
        }
        resetReference();
    }

    // onCloseButtonClicked (:224-227): removeGuiMode(GM_Container).
    public void onCloseButtonClicked() {
        if (listener != null) {
            listener.onCloseRequest();
        }
    }

    // Double-click read inside the loot pane (docs/next-topics.md,
    // "Books in containers"): a second plain click on the same BOOK
    // row within DOUBLE_CLICK_WINDOW_MS reads in place instead of
    // the drop/cancel that second click otherwise gets. OpenMW
    // container.cpp:69-110 @ f4bec41 has no double-click branch (one
    // click takes or drags); the read itself is Book::use ->
    // ActionRead (mwclass/book.cpp:155-158 @ f4bec41). Shift/Alt
    // stay explicit take gestures, a bound item keeps the refusal
    // in onItemSelected, and a click dropping some other dragged
    // item keeps the drop path.
    private void onItemClickedTracked(int index, boolean shift, boolean ctrl, boolean alt) {
        if (index < 0 || index >= displayed.size()) {
            clearLastClick();
            return;
        }
        ItemStack item = displayed.get(index);
        long nowMs = TimeUtils.millis();
        boolean plain = !shift && !alt;
        ClickAction action = plain && !item.isBound()
            ? decideClickAction(index, isBook(item), lastClickedIndex, lastClickMs, nowMs)
            : ClickAction.TAKE;
        if (action == ClickAction.READ && item.recordId != null
                && item.recordId.equals(lastClickedRecordId) && !isDraggingOther(item)) {
            clearLastClick();
            if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
                dragAndDrop.finish();
            }
            if (listener != null) {
                listener.onReadItem(item);
            }
            return;
        }
        lastClickedIndex = index;
        lastClickMs = nowMs;
        lastClickedRecordId = item.recordId == null ? "" : item.recordId;
        onItemSelected(index, shift, ctrl, alt);
    }

    private boolean isDraggingOther(ItemStack item) {
        if (dragAndDrop == null || !dragAndDrop.isOnDragAndDrop()) {
            return false;
        }
        ItemStack dragged = dragAndDrop.draggedItem();
        return dragged == null || dragged.recordId == null
            || !dragged.recordId.equals(item.recordId);
    }

    private void clearLastClick() {
        lastClickedIndex = -1;
        lastClickMs = 0L;
        lastClickedRecordId = "";
    }

    /**
     * Pure row-click decision: READ only for a second click on the
     * same BOOK row inside {@link #DOUBLE_CLICK_WINDOW_MS}; every
     * other valid click keeps the existing take/drag path (TAKE),
     * and an out-of-range row does nothing (NONE).
     */
    public static ClickAction decideClickAction(int clickedIndex, boolean clickedIsBook,
            int lastClickedIndex, long lastClickMs, long nowMs) {
        if (clickedIndex < 0) {
            return ClickAction.NONE;
        }
        if (clickedIsBook && lastClickedIndex == clickedIndex && lastClickedIndex >= 0
                && nowMs >= lastClickMs && nowMs - lastClickMs <= DOUBLE_CLICK_WINDOW_MS) {
            return ClickAction.READ;
        }
        return ClickAction.TAKE;
    }

    /** BOOK records only (scrolls are BOOK with mIsScroll); a null record is not a book. */
    static boolean isBook(ItemStack stack) {
        return stack != null && stack.obj != null && "BOOK".equals(stack.obj.rec);
    }

    // OpenMW container.cpp:69-110 @ f4bec41 (onItemSelected). The
    // onTakeItem theft callback (:119, :132) lives in the listener.
    public void onItemSelected(int index, boolean shift, boolean ctrl, boolean alt) {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dropItem();
            return;
        }
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        ItemStack item = displayed.get(index);
        // We can't take a conjured item from a container (:79-84).
        if (item.isBound()) {
            message("#{sContentsMessage1}");
            return;
        }
        selected = item;
        int count = item.count;
        if (ctrl) {
            count = 1;
        }
        if (count > 1 && !shift) {
            transferPending = alt;
            countDialog.openCountDialog(displayName(item), "#{sTake}", count);
        } else if (alt) {
            transferItem(count);
        } else {
            dragItem(count);
        }
    }

    // Press-drag start (ItemView drag callbacks): mirrors the click
    // dragItem path but positions the ghost at the pointer instead of
    // leaving it at the layer origin until the next click.
    private void startItemDrag(int index, float stageX, float stageY) {
        itemTooltip.clear();
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        selected = displayed.get(index);
        if (selected.isBound()) {
            message("#{sContentsMessage1}");
            selected = null;
            return;
        }
        int count = controlPressed() ? 1 : selected.count;
        if (dragAndDrop != null) {
            dragAndDrop.startDrag(selected, count, this, itemView, sortFilter,
                (Group) root(), skin);
            dragAndDrop.moveGhost(stageX, stageY);
        } else if (listener != null) {
            listener.onDragItem(selected, count);
        }
    }

    // Release after a press-drag: over this pane cancels back to the
    // source; elsewhere the drag stays active for a click-drop.
    private void endItemDrag(float stageX, float stageY) {
        if (dragAndDrop == null || !dragAndDrop.isOnDragAndDrop()) {
            return;
        }
        com.badlogic.gdx.math.Vector2 local = root().stageToLocalCoordinates(
            new com.badlogic.gdx.math.Vector2(stageX, stageY));
        boolean over = local.x >= 0 && local.y >= 0
            && local.x < root().getWidth() && local.y < root().getHeight();
        if (over) {
            dropItem();
        }
    }

    // dragItem (:112-123).
    public void dragItem(int count) {
        if (selected == null) {
            return;
        }
        if (dragAndDrop != null) {
            dragAndDrop.startDrag(selected, count, this, itemView, sortFilter,
                (Group) root(), skin);
        } else if (listener != null) {
            listener.onDragItem(selected, count);
        }
    }

    // transferItem (:125-136).
    public void transferItem(int count) {
        if (selected != null && listener != null) {
            listener.onTakeItem(selected, count);
        }
    }

    // dropItem (:138-147): onDropItem validation first, then the drop.
    public void dropItem() {
        if (dragAndDrop == null || !dragAndDrop.isOnDragAndDrop()) {
            return;
        }
        ItemStack dragged = dragAndDrop.draggedItem();
        if (dropValidator != null && dragged != null
            && !dropValidator.canDrop(dragged, dragAndDrop.draggedCount())) {
            return;
        }
        dragAndDrop.drop(this, true);
    }

    // onBackgroundSelected (:149-153).
    public void onBackgroundSelected() {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dropItem();
        }
    }

    // onTakeAllButtonClicked (:229-278): the unequip loop, per-item
    // theft/sound and the final close (:277) split between listener
    // (transfer) and this window (close request after reporting).
    public void onTakeAllButtonClicked() {
        if (source.isEmpty() || (dragAndDrop != null && dragAndDrop.isOnDragAndDrop())) {
            return;
        }
        if (listener != null) {
            listener.onTakeAll();
            listener.onCloseRequest();
        }
    }

    // onDisposeCorpseButtonClicked (:280-341): take-all first, then the
    // persistent/death-counter/summon purge belongs to the integrator.
    public void onDisposeCorpseButtonClicked() {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            return;
        }
        if (listener != null) {
            listener.onDisposeCorpse();
        }
    }

    private void message(String key) {
        if (messageCallback != null) {
            messageCallback.message(key);
        }
    }

    private static String displayName(ItemStack stack) {
        if (stack.obj != null && stack.obj.name != null && !stack.obj.name.isEmpty()) {
            return stack.obj.name;
        }
        return stack.recordId == null ? "" : stack.recordId;
    }

    // onInventoryUpdate (:411-415) / onFrame (:400-409) skeleton.
    public void markDirty() {
        updateNextFrame = true;
    }

    @Override
    public void onFrame(float dt) {
        if (updateNextFrame) {
            refreshView();
            updateNextFrame = false;
        }
        if (!root().isVisible()) {
            itemTooltip.clear();
        } else {
            itemTooltip.onFrame(dt);
        }
    }

    private void showItemTooltip(int index, float stageX, float stageY) {
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        ItemStack stack = displayed.get(index);
        if (stack == null || stack.obj == null) {
            return;
        }
        com.badlogic.gdx.scenes.scene2d.Stage stage = root().getStage();
        int viewW = stage != null ? (int) stage.getWidth() : (int) root().getWidth();
        int viewH = stage != null ? (int) stage.getHeight() : (int) root().getHeight();
        ItemTooltipText.BuildInputs inputs = new ItemTooltipText.BuildInputs(
            stack.obj.icon == null ? "" : stack.obj.icon, "", null,
            stack.enchantCharge, false, null, "", false, false,
            stack.hasItemHealth, stack.itemHealth, 0, "", null,
            stack.maxEnchantCharge, stack.enchantType);
        itemTooltip.show(ItemTooltipText.buildText(stack.obj, stack.count, inputs),
            true, (int) stageX, (int) stageY, viewW, viewH);
    }

    /** Forwards the GMST tag resolver to the item tooltip (#{key} tokens). */
    public void setItemTagResolver(java.util.function.Function<String, String> resolver) {
        itemTooltip.setTagResolver(resolver);
    }

    private static boolean shiftPressed() {
        try {
            return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean controlPressed() {
        try {
            return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean altPressed() {
        try {
            return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
                || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.CONTAINER);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.CONTAINER);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "container",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.CONTAINER));
    }

    /**
     * Tracked-window placement (container via trackWindow @ f4bec41):
     * the regular fraction rect (.49,.54,.39,.38 of the view,
     * settings-default.cfg:722-723; loot and dead-view share it)
     * anchors the position only; the outer size packs to content
     * and the item view fills it. Stage size arrives in design
     * units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        // Outer size packs to content, floored at the design
        // size (436x300 item view plus the fixed rows): below
        // the floor the buttons row and grid spill past the
        // frame at small stage sizes. The fraction rect only
        // anchors the position (top-left corner at the rect's
        // top-left, clamped on-stage).
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        // Title lives on the caption plate (top strip), not a row.
        UiWindow.packFit(window, stageWidth, stageHeight, minWindowWidth(), minWindowHeight());
        // Border-resize adoption: re-apply a user-grown size
        // (applyResize) after packFit, which packs back to the
        // design minimum; a maximized tracked rect still wins
        // (mirrors CharacterScreen.onResize).
        boolean maximized = winSettings != null && winSettings.isMaximized();
        if (!maximized && (userW > 0f || userH > 0f)) {
            float cw = userW > 0f
                ? clampUserSize(userW, minWindowWidth(), stageWidth) : window.getWidth();
            float ch = userH > 0f
                ? clampUserSize(userH, minWindowHeight(), stageHeight) : window.getHeight();
            if (cw != window.getWidth() || ch != window.getHeight()) {
                window.setSize(cw, ch);
                relayoutItemView(cw, ch);
                window.validate();
                body.validate();
            }
        }
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
        window.invalidateHierarchy();
    }
}
