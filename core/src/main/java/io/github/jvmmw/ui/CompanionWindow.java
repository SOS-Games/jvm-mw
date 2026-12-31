package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter;

import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Companion contents window, ported from OpenMW {@code CompanionWindow}
 * (companionwindow.cpp:29-235 @ f4bec41). Home of the header-inline
 * {@code getItemView}/{@code getModel} (companionwindow.hpp, fold-in).
 * The {@code minimumprofit} script local (:29-37) arrives through
 * {@link ProfitProvider}; the negative-profit confirm (:187-216)
 * reports through {@link Listener} and vetoes {@link #canExit()}.
 * Profit credit/debit on give/take lives in the stage-1 transfer
 * rules behind the listener.
 */
public final class CompanionWindow extends UiScreen {
    public interface Listener {
        void onCloseRequest();
        /** transferItem branch (:128-131): instant take from companion. */
        void onTakeItem(ItemStack stack, int count);
        /** dragItem branch (:123-126) when no controller is bound. */
        void onDragItem(ItemStack stack, int count);
        /** Negative-profit interactive message shown (:193-206). */
        void onNegativeProfitWarning();
    }

    /** messageBox analogue for refusal keys (:87). */
    public interface MessageCallback {
        void message(String key);
    }

    /** Script-local seam: hasProfit + minimumprofit (:29-37, :179-184). */
    public interface ProfitProvider {
        boolean hasProfit();
        int profit();
    }

    private final Table window;
    private final float inL;
    private final float inR;
    private final float inT;
    private final float inB;
    private final float dividerH;
    private final boolean hasDivider;
    private final Skin skin;
    private final Label title;
    private final TextField filterEdit;
    private final Table bars;
    private final TextButton closeButton;
    private final ItemView itemView;
    private Cell itemViewCell;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // ContainerWindow: hover maps zones via MwCursors.cursorForZone,
    // drag proposals apply through applyResize. Suppressed while an
    // item drag is active (drop_ground precedence,
    // DragAndDrop.java:109): the default supplier reads the bound
    // DragAndDrop, and the setter below is the integrator/test seam.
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
    // Tracked-window rects from [Windows] settings
    // (windowmanagerimp.cpp:1924-1940 @ f4bec41); null until bound.
    private WindowRectSettings.WindowSettings winSettings;
    private final ItemSortFilter sortFilter = new ItemSortFilter();
    private final CountDialog countDialog;
    private final DragAndDrop dragAndDrop;
    private final Label profitLabel;
    private final Label encumbranceBar;
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private ItemStack selected;
    private boolean transferPending;
    private boolean updateNextFrame;
    private ProfitProvider profitProvider;
    private Listener listener;
    private MessageCallback messageCallback;

    // OpenMW companionwindow.cpp:44-71 @ f4bec41 (ctor): close button,
    // profit label, encumbrance bar, name filter, item view.
    public CompanionWindow(Skin skin, Drawable background, Drawable divider, DragAndDrop dragAndDrop) {
        super("companion", new Group());
        this.skin = skin;
        this.dragAndDrop = dragAndDrop;
        this.itemDragActive = () -> dragAndDrop != null && dragAndDrop.isOnDragAndDrop();
        inL = background == null ? 0f : background.getLeftWidth();
        inR = background == null ? 0f : background.getRightWidth();
        inT = background == null ? 0f : background.getTopHeight();
        inB = background == null ? 0f : background.getBottomHeight();
        hasDivider = divider != null;
        // Hand-built tracked frame (UiWindow.windowTable): the
        // FrameTable border-hit policy lets stage hits land on
        // border strips no row covers, as in ContainerWindow's
        // UiWindow.frame. Top-left so a grown frame does not
        // shift the content block (the libGDX default centers).
        window = UiWindow.windowTable(skin);
        window.setBackground(background);
        window.align(Align.topLeft);
        title = new Label("", skin, "title");
        itemView = new ItemView(skin);
        itemView.setListener(new ItemView.Listener() {
            @Override
            public void onItemClicked(int index) {
                onItemSelected(index, shiftPressed(), controlPressed(), altPressed());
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
        });
        profitLabel = new Label("", skin);
        encumbranceBar = new Label("", skin);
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

        filterEdit = new TextField("", skin);
        // onNameFilterChanged (:117-121).
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                sortFilter.setNameFilter(filterEdit.getText());
                refreshView();
            }
        });
        closeButton = new TextButton("Close", skin);
        closeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCloseButtonClicked();
            }
        });

        window.add(title).align(Align.center).padBottom(2f).row();
        float dividerPrefH = 0f;
        if (divider != null) {
            Divider dividerActor = new Divider(divider);
            dividerPrefH = dividerActor.getPrefHeight();
            window.add(dividerActor).fillX().padBottom(6f).row();
        }
        dividerH = dividerPrefH;
        // The grid fills whatever size the packed window has
        // (floored at the design size in onResize); expandX joins
        // expandY so a border-grown frame widens the grid too
        // (the ContainerWindow pattern; ItemView Stretch,
        // openmw_companion_window.layout:15 @ f4bec41).
        itemViewCell = window.add(itemView).width(436f).height(300f)
            .fillX().fillY().expandX().expandY().padBottom(6f).align(Align.topLeft);
        window.row();
        window.add(filterEdit).width(220f).align(Align.center).padBottom(6f).row();
        bars = new Table();
        bars.add(encumbranceBar).align(Align.left).padRight(12f);
        bars.add(profitLabel).align(Align.left);
        window.add(bars).align(Align.center).padBottom(6f).row();
        window.add(closeButton).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        attachResizeAndHover();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setMessageCallback(MessageCallback callback) {
        this.messageCallback = callback;
    }

    public void setProfitProvider(ProfitProvider provider) {
        this.profitProvider = provider;
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * ContainerWindow: wire to {@code dragAndDrop::isOnDragAndDrop}.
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

    // Design minimum width (see onResize): the panel insets
    // plus the 436px design item view. This is the resize floor,
    // not the packed pref: the packed pref follows the current
    // (possibly grown) grid cell and would floor a shrink at
    // the grown size.
    private float minWindowWidth() {
        return inL + inR + 436f;
    }

    // Design minimum height (see onResize): panel insets, the
    // fixed rows (title, divider, filter, bars, close) and the
    // 300px design item view.
    private float minWindowHeight() {
        float fixedH = title.getPrefHeight() + 2f
            + (hasDivider ? dividerH + 6f : 0f)
            + 6f + filterEdit.getPrefHeight() + 6f + bars.getPrefHeight() + 6f
            + closeButton.getPrefHeight();
        return inT + inB + fixedH + 300f;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // MW_Window outer/inner border Action widgets :466-535
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // This window gains a bubble-phase move drag in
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
    // openmw_companion_window.layout:15 @ f4bec41; the grid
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
        persistResizeRect(sw, sh);
    }

    // Explicit grid budget for a grown frame (the ContainerWindow
    // relayout pattern): the grid cell takes the frame size
    // minus the fixed overhead the design minimum already
    // accounts for (436x300 grid at the floor).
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
        rectStore.save("companion", fractions);
        if (winSettings != null) {
            winSettings = new WindowRectSettings.WindowSettings(
                    new WindowRectSettings.WindowRect(
                            fractions.x(), fractions.y(), fractions.w(), fractions.h()),
                    winSettings.maximized(), false);
        }
    }

    private static float clampUserSize(float proposed, float floor, float stage) {
        float f = Math.min(Math.max(0f, floor), stage);
        return Math.min(stage, Math.max(proposed, f));
    }

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(SettingsStore store) {
        winSettings = WindowRectSettings.load(store, WindowRectSettings.Window.COMPANION);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, WindowRectSettings.Window.COMPANION);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "companion", this::stageW, this::stageH));
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /** The owned count dialog; the integrator pushes/pops it (:101). */
    public CountDialog countDialog() {
        return countDialog;
    }

    // Inline getItemView/getModel (companionwindow.hpp @ f4bec41, fold-in).
    public ItemView getItemView() {
        return itemView;
    }

    public List<ItemStack> getModel() {
        return source;
    }

    public ItemSortFilter getSortFilterModel() {
        return sortFilter;
    }

    // OpenMW companionwindow.cpp:142-157 @ f4bec41 (setPtr): title from
    // the actor name, filter cleared, scroll reset, encumbrance shown.
    // The C++ throws on a non-actor (:144-145); Java passes resolved stacks.
    public void setPtr(String heading, List<ItemStack> stacks, float encumbrance, int capacity) {
        title.setText(heading == null ? "" : heading);
        source = stacks == null ? List.of() : List.copyOf(stacks);
        sortFilter.setNameFilter("");
        refreshView();
        itemView.resetScrollBars();
        updateEncumbranceBar(encumbrance, capacity);
        window.pack();
    }

    private void refreshView() {
        displayed = sortFilter.update(source, null, null);
        itemView.setModel(displayed);
    }

    // updateEncumbranceBar (:171-185): ceil encumbrance over capacity,
    // profit line only with profit (:179-184). Bar widget becomes a label.
    public void updateEncumbranceBar(float encumbrance, int capacity) {
        encumbranceBar.setText((int) Math.ceil(encumbrance) + " / " + capacity);
        if (profitProvider != null && profitProvider.hasProfit()) {
            profitLabel.setText("#{sProfitValue} " + profitProvider.profit());
        } else {
            profitLabel.setText("");
        }
    }

    // onCloseButtonClicked (:187-191): close only when exit() allows.
    public void onCloseButtonClicked() {
        if (exit() && listener != null) {
            listener.onCloseRequest();
        }
    }

    // exit (:193-206): negative profit opens the confirm and vetoes.
    // UiStack polls canExit() for the same veto (plan Section 2.3c/d).
    public boolean exit() {
        if (profitProvider != null && profitProvider.hasProfit() && profitProvider.profit() < 0) {
            if (listener != null) {
                listener.onNegativeProfitWarning();
            }
            return false;
        }
        return true;
    }

    @Override
    public boolean canExit() {
        return exit();
    }

    // onMessageBoxButtonClicked (:208-216): button 0 closes the window.
    public void onMessageBoxButtonClicked(int button) {
        if (button == 0 && listener != null) {
            listener.onCloseRequest();
        }
    }

    // OpenMW companionwindow.cpp:73-115 @ f4bec41 (onItemSelected).
    public void onItemSelected(int index, boolean shift, boolean ctrl, boolean alt) {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.drop(this, true);
            return;
        }
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        ItemStack item = displayed.get(index);
        // We can't take conjured items from a companion actor (:84-89).
        if (item.isBound()) {
            message("#{sBarterDialog12}");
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
    // dragItem path but positions the ghost at the pointer.
    private void startItemDrag(int index, float stageX, float stageY) {
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        selected = displayed.get(index);
        if (selected.isBound()) {
            message("#{sBarterDialog12}");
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
            dragAndDrop.drop(this, true);
        }
    }

    // dragItem (:123-126).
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

    // transferItem (:128-131).
    public void transferItem(int count) {
        if (selected != null && listener != null) {
            listener.onTakeItem(selected, count);
        }
    }

    // onBackgroundSelected (:133-140).
    public void onBackgroundSelected() {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.drop(this, true);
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

    // onInventoryUpdate (:231-235) / onFrame (:159-169) skeleton.
    public void markDirty() {
        updateNextFrame = true;
    }

    @Override
    public void onFrame(float dt) {
        if (updateNextFrame) {
            refreshView();
            updateNextFrame = false;
        }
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

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        // Pack to content, floored at the design size (436x300
        // item view plus the fixed rows) and capped at the stage.
        UiWindow.packFit(window, stageWidth, stageHeight, minWindowWidth(), minWindowHeight());
        // Border-resize adoption: re-apply a user-grown size
        // (applyResize) after packFit, which packs back to the
        // design minimum; a maximized tracked rect still wins
        // (mirrors ContainerWindow.onResize).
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
            }
        }
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
