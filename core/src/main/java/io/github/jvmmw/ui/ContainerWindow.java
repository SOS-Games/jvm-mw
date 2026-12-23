package io.github.jvmmw.ui;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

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

    public interface Listener {
        void onCloseRequest();
        /** This screen left the stack, by button or Esc (onClose :208-222). */
        void onPaneClosed();
        /** transferItem branch (:125-136): instant take, theft callback inside. */
        void onTakeItem(ItemStack stack, int count);
        /** dragItem branch (:112-123) when no controller is bound. */
        void onDragItem(ItemStack stack, int count);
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
    private final Label title;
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
    private final DragAndDrop dragAndDrop;
    private final TextButton disposeCorpseButton;
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private ItemStack selected;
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
        super("container", new Group());
        this.skin = skin;
        this.dragAndDrop = dragAndDrop;
        MwWindow.Frame frame = MwWindow.frame(skin, background, thinBorder);
        window = frame.window();
        body = frame.body();
        thinL = thinBorder == null ? 0f : thinBorder.getLeftWidth();
        thinR = thinBorder == null ? 0f : thinBorder.getRightWidth();
        thinT = thinBorder == null ? 0f : thinBorder.getTopHeight();
        thinB = thinBorder == null ? 0f : thinBorder.getBottomHeight();
        inL = background == null ? 0f : background.getLeftWidth();
        inR = background == null ? 0f : background.getRightWidth();
        inT = background == null ? 0f : background.getTopHeight();
        inB = background == null ? 0f : background.getBottomHeight();
        hasDivider = divider != null;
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
        });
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

        Table buttons = MwWindow.tl();
        buttons.add(disposeCorpseButton).padRight(8f);
        buttons.add(takeButton).padRight(8f);
        buttons.add(closeButton);

        body.add(title).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            // Explicit cell width (resized in onResize): fillX alone
            // lets the divider's natural texture width widen the
            // column past the window frame at small stage sizes.
            dividerCell = body.add(new Image(divider)).height(2f).padBottom(6f);
            body.row();
        }
        itemViewCell = body.add(itemView).width(436f).height(300f).padBottom(8f);
        body.row();
        body.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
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

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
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
        title.setText(heading == null ? "" : heading);
        source = stacks == null ? List.of() : List.copyOf(stacks);
        refreshView();
        itemView.resetScrollBars();
        window.pack();
    }

    /** Direct show with an explicit mode (preview layouts, tests). */
    public void show(String heading, List<ItemStack> stacks, Mode showMode, boolean corpse) {
        mode = showMode == null ? Mode.Loot : showMode;
        disposeCorpseButton.setVisible(corpse);
        title.setText(heading == null ? "" : heading);
        source = stacks == null ? List.of() : List.copyOf(stacks);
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
        window.addListener(WindowChrome.dragListener(window,
            io.github.jvmmw.settings.WindowRectSettings.Window.CONTAINER, store, () -> winSettings,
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
     * settings-default.cfg:722-723; loot and dead-view share it),
     * clamped on-screen, with the item view taking the rect. Stage
     * size arrives in design units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        float[] rect = UiScale.fractionRect(windowRect(), stageWidth, stageHeight);
        float fixedH = title.getPrefHeight() + 2f + (hasDivider ? 8f : 0f) + 8f
            + disposeCorpseButton.getPrefHeight();
        // Minimum size is the design size (436x300 item view plus the
        // fixed rows): below it the buttons row and grid spill past
        // the frame at small stage sizes. Grow + clamp is the
        // MwWindow recipe sequence.
        float minW = inL + inR + thinL + thinR + 436f;
        float minH = inT + inB + thinT + thinB + fixedH + 8f + 300f;
        MwWindow.growToMin(rect, stageWidth, stageHeight, minW, minH);
        itemViewCell.width(Math.max(42f, rect[2] - inL - inR - thinL - thinR))
            .height(Math.max(42f, rect[3] - inT - inB - thinT - thinB - fixedH));
        if (dividerCell != null) {
            dividerCell.width(Math.max(42f, rect[2] - inL - inR - thinL - thinR));
        }
        window.setSize(rect[2], rect[3]);
        window.setPosition(rect[0], rect[1], Align.bottomLeft);
        window.invalidateHierarchy();
    }
}
