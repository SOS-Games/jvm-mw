package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.WindowMaximizeGesture;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.DynamicStatBar;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import io.github.sosgames.engine.ui.PinState;

import io.github.jvmmw.actor.PaperDollRules;
import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter;
import io.github.jvmmw.esm.ItemTooltipText;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Main inventory window, ported from OpenMW {@code InventoryWindow}
 * (inventorywindow.cpp:83-932 @ f4bec41). Geometry is the literal
 * {@code openmw_inventory_window.layout} design (root 600x300, same
 * file:4 @ f4bec41): LeftPane 224 wide with the blue encumbrance bar
 * and Avatar box, RightPane at x228 with the category/filter row on
 * top and the ItemView below. The caption is a {@link TitlePlate}
 * centered on the top border (readied weapon name, else Hand to
 * Hand, windowmanagerimp.cpp:1576); there is no Close button in the
 * OpenMW window and no worn-item list: the Avatar box holds the
 * worn-body preview (rendered by the app into a small target and fed
 * via {@link #setAvatarPreview}) and the armor rating, and equipped
 * items are unequipped from the grid. The controller branch is
 * SKIPPED glue; window rects, pin and maximize have landed.
 * Actions report through
 * {@link Listener}; count>1 picks route through the owned
 * {@link CountDialog} (:339-378). Live-store effects (equip/use
 * scripts, merchant services checks, attacking-weapon guard
 * :304-335) belong to the integrator.
 */
public final class InventoryWindow extends UiScreen {
    public interface Listener {
        void onCloseRequest();
        /** equipItem/useItem (:467-484, :610-692): use or equip one branch. */
        void onUseEquip(ItemStack stack, int count);
        /** dropItem to the world (:454-465). */
        void onDropItem(ItemStack stack, int count);
        /** transferItem Alt-click branch (:423-428). */
        void onTransferItem(ItemStack stack, int count);
        /** sellItem in trading mode (:430-452). */
        void onSellItem(ItemStack stack, int count);
        /** dragItem when no DragAndDrop controller is bound (:416-421). */
        void onDragItem(ItemStack stack, int count);
        /** Kept for callers: slot label in, equip/unequip out (:694-729). */
        void onSlotClicked(String slotLabel);
    }

    /** messageBox analogue for refusal keys (:310, :319, :332). */
    public interface MessageCallback {
        void message(String key);
    }

    /**
     * Paper-doll drops and clicks on the avatar preview
     * ({@link PaperDollRules}): a drag released on a body-slot rect
     * reports the resolved target slot instead of the whole-box
     * equip, and clicking a worn slot rect unequips it (upstream
     * stores the same pick in the 3D preview,
     * characterpreview.cpp:462-494 @ f4bec41). A null listener keeps
     * today's whole-box drop behavior exactly.
     */
    public interface PaperDollListener {
        /** Dragged stack dropped on an accepting slot rect. */
        void onPaperEquip(ItemStack stack, int count, int targetSlot);
        /** Worn slot rect clicked (or a worn entry dropped back on it). */
        void onPaperUnequip(int slot);
    }

    /** One worn entry: equipment slot name + worn item label (caption feed). */
    public record WornSlot(String slot, String itemLabel) {
    }

    private enum PendingAction {
        Drag,
        Transfer,
        Sell,
        Drop
    }

    // OpenMW openmw_inventory_window.layout:4 @ f4bec41 (root window).
    private static final float WINDOW_W = 600f;
    private static final float WINDOW_H = 300f;
    // openmw_inventory_window.layout:7 @ f4bec41 (LeftPane 224x223).
    private static final float LEFT_W = 224f;
    // openmw_inventory_window.layout:25 @ f4bec41 (RightPane x228 w350).
    private static final float RIGHT_W = 350f;
    private static final float RIGHT_GAP = 228f - LEFT_W;
    // Pane height from the layout: both panes are h223 (layout:7, :25).
    private static final float PANE_H = 223f;
    // openmw_inventory_window.layout:10 @ f4bec41 (EncumbranceBar 8 8 212 24).
    private static final float ENC_X = 8f;
    private static final float ENC_Y = 8f;
    private static final float ENC_W = 212f;
    private static final float ENC_H = 24f;
    // openmw_inventory_window.layout:14 @ f4bec41 (Avatar 8 38 212 185).
    private static final float AVATAR_X = 8f;
    private static final float AVATAR_H = 185f;
    private static final float AVATAR_TOP_GAP = 38f - (ENC_Y + ENC_H);
    // openmw_inventory_window.layout:18 @ f4bec41 (ArmorRating h24 at box bottom).
    private static final float ARMOR_H = 24f;
    // openmw_inventory_window.layout:32 @ f4bec41 (Categories y6 h28).
    private static final float CAT_Y = 6f;
    private static final float CAT_H = 28f;
    // openmw_inventory_window.layout:28 @ f4bec41 (ItemView y38 h185).
    private static final float ITEM_H = 185f;
    private static final float ITEM_TOP_GAP = 38f - (CAT_Y + CAT_H);
    // openmw_inventory_window.layout:40-58 @ f4bec41 (filter buttons h24);
    // :68 (FilterEdit h23).
    private static final float BUTTON_H = 24f;
    private static final float FILTER_EDIT_H = 23f;
    // Gap after each filter button (reference tabs stand apart;
    // our button backgrounds fill their cells edge to edge).
    private static final float FILTER_BUTTON_GAP = 4f;

    private static final int[] FILTER_CATEGORIES = {
        ItemSortFilter.CATEGORY_ALL, ItemSortFilter.CATEGORY_WEAPON,
        ItemSortFilter.CATEGORY_APPAREL, ItemSortFilter.CATEGORY_MAGIC,
        ItemSortFilter.CATEGORY_MISC
    };

    private final Skin skin;
    private final Table window;

    /** Current window rect as {x, y, width, height} in stage units. */
    public float[] windowStageRect() {
        return new float[] {window.getX(), window.getY(), window.getWidth(), window.getHeight()};
    }
    private final TitlePlate titlePlate;
    private final ItemView itemView;
    private final ItemSortFilter sortFilter = new ItemSortFilter();
    private final TextButton[] filterButtons = new TextButton[FILTER_CATEGORIES.length];
    private final EncumbranceBar encumbranceBar;
    private final Label armorRating;
    private final ItemTooltip itemTooltip;
    private final Table avatarBox;
    private final Image avatarPreview;
    private int dragCount;
    private final float armorWidth;
    // Panel insets + layout cells captured for fraction relayout.
    private final float inL;
    private final float inR;
    private final float inT;
    private final float inB;
    // Avatar box border insets (thin MW_Box frame when supplied).
    private final float boxInL;
    private final float boxInR;
    // Inner ring insets: panes size to the area inside the ring.
    private final float thinT;
    private final float thinB;
    private final Drawable avatarBoxBg;
    private Cell encumbranceCell;
    private Cell avatarCell;
    private Cell armorCell;
    private Cell categoriesCell;
    private Cell filterEditCell;
    private Cell itemViewCell;
    private final Cell[] filterButtonCells = new Cell[FILTER_CATEGORIES.length];
    private Cell leftPaneCell;
    private Cell rightPaneCell;
    private Cell bodyCell;
    private Cell spacerCell;
    private final CountDialog countDialog;
    private final DragAndDrop dragAndDrop;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // JournalWindowScreen: hover maps zones via MwCursors.cursorForZone,
    // drag proposals apply through applyResize. Suppressed while an
    // item drag is active (drop_ground precedence, DragAndDrop.java:109):
    // the default supplier reads the bound DragAndDrop, and the setter
    // below is the integrator/test seam the journal exposes.
    private BooleanSupplier itemDragActive;
    // User-resized size (0 = tracked-rect size). onResize re-applies
    // it through relayout, clamped [filter-row minimum, stage], so a
    // grown frame keeps its grown panes.
    private float userW;
    private float userH;
    private float lastStageW;
    private float lastStageH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // WindowPinnableBase pin (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
    private final PinState pinState = new PinState();
    private final Image pinButton;
    private final Drawable pinUpArt;
    private final Drawable pinDownArt;
    private Runnable pinToggleCallback;
    private Runnable hiddenToggleCallback;
    // Caption fallback (windowmanagerimp.cpp:1576 @ f4bec41): carried-right
    // weapon name, else GMST sHandToHand. Slot "16" is SLOT_CARRIED_RIGHT
    // (EquipRules.java:51).
    private String readiedWeapon = "";
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private ItemStack selected;
    private PendingAction pending = PendingAction.Drag;
    private boolean trading;
    private boolean updateNextFrame;
    private Listener listener;
    private MessageCallback messageCallback;
    // Paper doll (PaperDollRules): overlay targets ride the avatar
    // box as plain children (never Table cells), tinted per drag.
    private PaperDollListener paperDollListener;
    private boolean paperClickWired;
    private List<WornSlot> wornList = List.of();
    private final Image[] paperDollTargets;
    private final TextureRegion paperDollWhite;
    private boolean paperDollVisible;
    private int paperDollHoveredSlot = -1;
    private java.util.Set<Integer> paperDollAcceptable = java.util.Set.of();

    // OpenMW inventorywindow.cpp:83-159 @ f4bec41 (ctor): avatar pane,
    // encumbrance bar, five filter buttons, name filter, item view in
    // openmw_inventory_window.layout coordinates. The RTT preview
    // (:94-101, :119-122) is fed by the app via setAvatarPreview; the
    // caption plate shows the readied weapon (updateTitle).
    public InventoryWindow(Skin skin, Drawable background, Drawable divider,
                           Drawable titlePlateBackground, DragAndDrop dragAndDrop) {
        this(skin, background, null, divider, titlePlateBackground, dragAndDrop, null, null);
    }

    /**
     * Layout ctor with pin-button art (MenuTextures.pinUp()/pinDown(),
     * or null for an artless pin button).
     */
    public InventoryWindow(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
                           Drawable titlePlateBackground, DragAndDrop dragAndDrop,
                           Drawable pinUpArt, Drawable pinDownArt) {
        super("inventory", new Group());
        this.skin = skin;
        this.dragAndDrop = dragAndDrop;
        this.itemDragActive = () -> dragAndDrop != null && dragAndDrop.isOnDragAndDrop();
        this.pinUpArt = pinUpArt;
        this.pinDownArt = pinDownArt;
        float inL = background == null ? 0f : background.getLeftWidth();
        float inR = background == null ? 0f : background.getRightWidth();
        float inT = background == null ? 0f : background.getTopHeight();
        float inB = background == null ? 0f : background.getBottomHeight();
        this.inL = inL;
        this.inR = inR;
        this.inT = inT;
        this.inB = inB;
        // Avatar box border (MW_Box thin frame, layout Avatar): the
        // thin border when supplied, else the window panel.
        Drawable avatarBoxBg = thinBorder != null ? thinBorder : background;
        this.boxInL = avatarBoxBg == null ? 0f : avatarBoxBg.getLeftWidth();
        this.boxInR = avatarBoxBg == null ? 0f : avatarBoxBg.getRightWidth();
        this.thinT = thinBorder == null ? 0f : thinBorder.getTopHeight();
        this.thinB = thinBorder == null ? 0f : thinBorder.getBottomHeight();
        this.avatarBoxBg = avatarBoxBg;
        // Window frame (UiWindow recipe): panel ring outside, thin
        // inner ring on the body, body cell top-left. The body
        // cell gets its budget sizes at the layout below.
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        Table body = frame.body();
        titlePlate = new TitlePlate(skin, titlePlateBackground);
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
                updatePaperHover(stageX, stageY);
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
        encumbranceBar = new EncumbranceBar(skin);
        armorRating = new Label("", skin);
        armorRating.setAlignment(Align.center);
        armorRating.setTouchable(Touchable.disabled);
        armorWidth = Math.max(0f, ENC_W - inL - inR);
        itemTooltip = new ItemTooltip(skin, background);
        // Tag resolver forwarded below via setItemTagResolver.
        countDialog = new CountDialog(skin, background, divider);
        countDialog.setListener(new CountDialog.Listener() {
            @Override
            public void onOkClicked(int count) {
                onCountConfirmed(count);
            }

            @Override
            public void onCancelClicked() {
                selected = null;
                updateTitle();
            }
        });

        TextField filterEdit = new TextField("", skin);
        // onNameFilterChanged (:564-568).
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                sortFilter.setNameFilter(filterEdit.getText());
                refreshView();
            }
        });

        // Categories HBox (layout:32-72): five auto-width filter
        // buttons, then FilterEdit stretching to fill the rest.
        // inventorywindow.cpp:128-135 @ f4bec41 (ctor wiring; All
        // starts selected, :135).
        Table categories = UiWindow.tl();
        String[] filterLabels = {"All", "Weapon", "Apparel", "Magic", "Misc"};
        // Fixed widths: auto-width buttons overflow the 350px pane at
        // the app font size (measured in the ui inventory capture).
        float[] filterWidths = {40f, 72f, 72f, 58f, 50f};
        for (int i = 0; i < FILTER_CATEGORIES.length; i++) {
            filterButtons[i] = filterButton(filterLabels[i], FILTER_CATEGORIES[i], skin);
            filterButtonCells[i] = categories.add(filterButtons[i]).width(filterWidths[i]).height(BUTTON_H)
                .padRight(FILTER_BUTTON_GAP).align(Align.topLeft);
        }
        filterButtons[0].setChecked(true);
        // Fixed remainder width (350 pane - 292 buttons): expandX alone
        // lets the field's preferred width push the row past the pane.
        float filterEditW = Math.max(20f, RIGHT_W - 292f);
        filterEditCell = categories.add(filterEdit).width(filterEditW).height(FILTER_EDIT_H)
            .align(Align.topLeft);

        // Avatar box (layout:14-21): OpenMW shows the 3D AvatarImage
        // preview here; with no RTT preview the box stays empty apart
        // from ArmorRating at its bottom (layout:18). Equipped items
        // are clicked in the grid to unequip, as upstream.
        avatarBox = new Table(skin);
        avatarBox.setBackground(avatarBoxBg);
        // Worn-body preview (the app renders it into a small target and
        // feeds the texture via setAvatarPreview); dropping a dragged
        // item here equips/uses it, as on OpenMW's avatar image.
        avatarPreview = new Image();
        avatarPreview.setTouchable(Touchable.disabled);
        // AvatarImage inset (layout: 3px inside the Avatar box).
        avatarBox.add(avatarPreview).expand().fill().padLeft(1f).padTop(1f).padRight(1f).row();
        // Paper-doll slot targets: plain children over the preview,
        // shown only while dragging with a listener bound (null
        // listener = hidden forever, today's behavior). Bounds are
        // re-derived from the box size on show/frame (relayout owns
        // the box size); the tint texture mirrors EncumbranceBar.
        Pixmap dollPx = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        dollPx.setColor(1f, 1f, 1f, 1f);
        dollPx.fill();
        paperDollWhite = new TextureRegion(new Texture(dollPx));
        dollPx.dispose();
        paperDollTargets = new Image[PaperDollRules.SLOT_RECTS.size()];
        for (int i = 0; i < paperDollTargets.length; i++) {
            Image target = new Image(new TextureRegionDrawable(paperDollWhite));
            target.setColor(1f, 1f, 1f, 0.1f);
            target.setTouchable(Touchable.disabled);
            target.setVisible(false);
            avatarBox.addActor(target);
            paperDollTargets[i] = target;
        }
        armorCell = avatarBox.add(armorRating).width(armorWidth).height(ARMOR_H);

        // Top-left aligned (UiWindow.tl): the Table default center
        // would shift the pane right by the leftover width.
        Table leftPane = UiWindow.tl();
        encumbranceCell = leftPane.add(encumbranceBar).width(ENC_W).height(ENC_H)
            .padLeft(ENC_X).padTop(ENC_Y).align(Align.topLeft);
        leftPane.row();
        avatarCell = leftPane.add(avatarBox).width(ENC_W).height(AVATAR_H)
            .padLeft(AVATAR_X).padTop(AVATAR_TOP_GAP).align(Align.topLeft);
        leftPane.row();

        Table rightPane = UiWindow.tl();
        categoriesCell = rightPane.add(categories).width(RIGHT_W).height(CAT_H)
            .padTop(CAT_Y).align(Align.topLeft);
        rightPane.row();
        // MW_ItemView thin border: the scroll pane's own background.
        if (thinBorder != null) {
            itemView.setPaneBackground(thinBorder);
        }
        itemViewCell = rightPane.add(itemView).width(RIGHT_W).height(ITEM_H)
            .padTop(ITEM_TOP_GAP).align(Align.topLeft);
        rightPane.row();

        // Body table from the frame (thin inner ring already set:
        // MW_Window_Pinnable inner TB_* at inset 4, its top edge
        // forming the title strip's lower line).
        leftPaneCell = body.add(leftPane).width(LEFT_W).height(PANE_H).align(Align.topLeft);
        rightPaneCell = body.add(rightPane).width(RIGHT_W).height(PANE_H)
            .padLeft(RIGHT_GAP).align(Align.topLeft);

        // Fixed layout budget: body (223) plus the layout bottom
        // slack absorb the panel insets so the packed window is
        // exactly 600x300 (layout:4), whatever background is passed.
        float spacerH = Math.max(0f, WINDOW_H - inT - UiWindow.CAPTION_H - inB - PANE_H);
        float rightSlack = Math.max(0f, WINDOW_W - inL - inR - (LEFT_W + RIGHT_GAP + RIGHT_W));
        bodyCell = frame.bodyCell();
        bodyCell.width(LEFT_W + RIGHT_GAP + RIGHT_W).height(PANE_H).padRight(rightSlack);
        window.row();
        spacerCell = window.add().height(spacerH);
        window.row();
        window.pack();
        window.setSize(WINDOW_W, WINDOW_H);
        // Pin button rides the caption row at the right
        // (windowpinnablebase.cpp @ f4bec41), mirroring MapScreen.
        pinButton = new Image(pinUpArt);
        pinButton.setSize(19f, 19f);
        pinButton.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                // Left button only toggles (windowpinnablebase.cpp:17-30 @ f4bec41).
                if (pinState.onPinButtonPressed(event.getButton() == 0)) {
                    refreshPinSkin();
                }
            }
        });
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, pinButton);
        ((Group) root()).addActor(window);
        ((Group) root()).addActor(itemTooltip);
        attachResizeAndHover();
    }

    /** Legacy ctor: no caption plate art; {@link TitlePlate} still shows text. */
    public InventoryWindow(Skin skin, Drawable background, Drawable divider, DragAndDrop dragAndDrop) {
        this(skin, background, divider, null, dragAndDrop);
    }

    private TextButton filterButton(String text, int category, Skin skin) {
        TextButton button = new TextButton(text, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onFilterChanged(category);
            }
        });
        return button;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // OpenMW mwgui/windowpinnablebase.cpp:17-36 @ f4bec41 (pin toggle).
    @Override
    public boolean isPinned() {
        return pinState.pinned();
    }

    /** App hook after every pin toggle (flush settings, drop retention when unpinned). */
    public void setPinToggleCallback(Runnable callback) {
        this.pinToggleCallback = callback;
    }

    private void refreshPinSkin() {
        pinButton.setDrawable(pinState.pinned() ? pinDownArt : pinUpArt);
    }

    /** App hook after every hidden toggle (flush settings). */
    public void setHiddenToggleCallback(Runnable callback) {
        this.hiddenToggleCallback = callback;
    }

    public void setMessageCallback(MessageCallback callback) {
        this.messageCallback = callback;
    }

    /**
     * Bind paper-doll drop/click routing on the avatar preview. The
     * slot click listener attaches on first bind only, so a null
     * listener keeps the pre-paper-doll input behavior untouched.
     */
    public void setPaperDollListener(PaperDollListener listener) {
        this.paperDollListener = listener;
        if (listener == null) {
            avatarBox.setTouchable(Touchable.childrenOnly);
            hidePaperDoll();
            return;
        }
        // Table defaults to childrenOnly: presses on the (disabled)
        // preview would fall through the box and never reach the click
        // listener, so the box itself must be hittable while bound.
        avatarBox.setTouchable(Touchable.enabled);
        if (!paperClickWired) {
            paperClickWired = true;
            avatarBox.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    if (paperDollListener == null
                            || (dragAndDrop != null && dragAndDrop.isOnDragAndDrop())) {
                        return;
                    }
                    float w = avatarBox.getWidth();
                    float h = avatarBox.getHeight();
                    if (w <= 0f || h <= 0f) {
                        return;
                    }
                    int slot = PaperDollRules.slotAt(x / w, y / h);
                    if (slot >= 0 && occupiedSlots().contains(slot)) {
                        paperDollListener.onPaperUnequip(slot);
                    }
                }
            });
        }
    }

    // Occupied slots off the last updatePlayer worn list (slot labels
    // are EquipRules slot numbers as text, as fed by the app).
    private java.util.Set<Integer> occupiedSlots() {
        java.util.Set<Integer> occupied = new java.util.LinkedHashSet<>();
        for (WornSlot slot : wornList) {
            if (slot == null || slot.slot() == null) {
                continue;
            }
            try {
                occupied.add(Integer.parseInt(slot.slot().trim()));
            } catch (NumberFormatException ignored) {
                // Non-numeric label: no slot to occupy.
            }
        }
        return occupied;
    }

    private void showPaperDoll(ItemStack dragged) {
        paperDollAcceptable = new java.util.LinkedHashSet<>(
            PaperDollRules.acceptableSlots(dragged == null ? null : dragged.obj));
        paperDollHoveredSlot = -1;
        paperDollVisible = true;
        for (Image target : paperDollTargets) {
            target.setVisible(true);
        }
        recolorPaperDoll();
        layoutPaperDollTargets();
    }

    private void hidePaperDoll() {
        if (!paperDollVisible) {
            return;
        }
        paperDollVisible = false;
        paperDollHoveredSlot = -1;
        paperDollAcceptable = java.util.Set.of();
        for (Image target : paperDollTargets) {
            target.setVisible(false);
        }
    }

    private void recolorPaperDoll() {
        for (int i = 0; i < paperDollTargets.length; i++) {
            int slot = PaperDollRules.SLOT_RECTS.get(i).slot();
            boolean acceptable = paperDollAcceptable.contains(slot);
            boolean hovered = slot == paperDollHoveredSlot;
            Image target = paperDollTargets[i];
            if (hovered && acceptable) {
                target.setColor(0.35f, 1f, 0.45f, 0.7f);
            } else if (hovered) {
                target.setColor(1f, 0.4f, 0.3f, 0.35f);
            } else if (acceptable) {
                target.setColor(0.25f, 0.85f, 0.35f, 0.4f);
            } else {
                target.setColor(1f, 1f, 1f, 0.1f);
            }
        }
    }

    private void layoutPaperDollTargets() {
        float w = avatarBox.getWidth();
        float h = avatarBox.getHeight();
        for (int i = 0; i < paperDollTargets.length; i++) {
            PaperDollRules.SlotRect rect = PaperDollRules.SLOT_RECTS.get(i);
            paperDollTargets[i].setBounds(rect.x() * w, rect.y() * h, rect.w() * w, rect.h() * h);
        }
    }

    private void updatePaperHover(float stageX, float stageY) {
        if (!paperDollVisible) {
            return;
        }
        float w = avatarBox.getWidth();
        float h = avatarBox.getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        com.badlogic.gdx.math.Vector2 local = avatarBox.stageToLocalCoordinates(
            new com.badlogic.gdx.math.Vector2(stageX, stageY));
        int slot = PaperDollRules.slotAt(local.x / w, local.y / h);
        if (slot != paperDollHoveredSlot) {
            paperDollHoveredSlot = slot;
            recolorPaperDoll();
        }
    }

    private void resolvePaperDrop(float stageX, float stageY) {
        float w = avatarBox.getWidth();
        float h = avatarBox.getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        com.badlogic.gdx.math.Vector2 local = avatarBox.stageToLocalCoordinates(
            new com.badlogic.gdx.math.Vector2(stageX, stageY));
        PaperDollRules.Decision decision = PaperDollRules.resolve(
            local.x / w, local.y / h, selected.obj, occupiedSlots());
        switch (decision.kind()) {
            case EQUIP -> paperDollListener.onPaperEquip(selected, dragCount, decision.targetSlot());
            case UNEQUIP -> paperDollListener.onPaperUnequip(decision.targetSlot());
            case NO_SLOT -> message("Drop the item onto a body slot.");
            case REFUSE -> message(paperRefusalText(decision));
        }
    }

    private String paperRefusalText(PaperDollRules.Decision decision) {
        String name = displayName(selected);
        String slotName = decision.slot() >= 0 && decision.slot() < EquipRules.SLOT_NAMES.length
            ? EquipRules.SLOT_NAMES[decision.slot()] : "that slot";
        return switch (decision.refuse()) {
            case WRONG_SLOT -> name + " does not fit the " + slotName + " slot.";
            case RINGS_FULL -> "Both ring slots are full.";
            case AMMUNITION -> "Ammunition is carried, not worn.";
            case ALREADY_WORN -> name + " is already worn somewhere else.";
            case BROKEN -> name + " is broken and cannot be worn.";
            default -> name + " cannot be worn.";
        };
    }

    /**
     * Compat hook: the caption is not the player name. OpenMW shows the
     * readied weapon name (windowmanagerimp.cpp:1576 @ f4bec41), fed from
     * the worn list in updatePlayer. Kept so older callers still compile.
     */
    public void setPlayerName(String name) {
        // Intentionally unused: see updateTitle.
    }

    // Caption (windowmanagerimp.cpp:1576 @ f4bec41): the readied weapon
    // name, else GMST sHandToHand ("Hand to Hand"). Selection does not
    // change it; onItemSelectedFromSourceModel only tracks clicks.
    private void updateTitle() {
        titlePlate.setText(readiedWeapon.isEmpty() ? "Hand to Hand" : readiedWeapon);
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setSize(WINDOW_W, WINDOW_H);
        window.setPosition(x, y);
    }

    /** The owned count dialog; the integrator pushes/pops it (:341). */
    public CountDialog countDialog() {
        return countDialog;
    }

    // getSortFilterModel (:260-263) and getModel (:270-273; the C++ returns
    // the trade model, Java has no live trade model yet, so the source
    // stack list stands in until stage-4 wiring).
    public ItemSortFilter getSortFilterModel() {
        return sortFilter;
    }

    public List<ItemStack> getModel() {
        return source;
    }

    public ItemView getItemView() {
        return itemView;
    }

    // OpenMW inventorywindow.cpp:170-204 @ f4bec41 (updatePlayer): rebuild
    // source stacks while preserving category/filter state. The preview
    // rebuild (:193-199) needs the RTT avatar and stays empty here; the
    // worn list only feeds the caption plate (slot 16, updateTitle).
    // The window size is fixed by the layout, so no pack() growth happens.
    public void updatePlayer(List<ItemStack> stacks, List<WornSlot> worn,
                             int encumbranceCeil, int capacity, int armor) {
        source = stacks == null ? List.of() : List.copyOf(stacks);
        wornList = worn == null ? List.of() : List.copyOf(worn);
        readiedWeapon = "";
        if (worn != null) {
            for (WornSlot slot : worn) {
                if ("16".equals(slot.slot()) && slot.itemLabel() != null) {
                    readiedWeapon = slot.itemLabel();
                }
            }
        }
        refreshView();
        updateEncumbranceBar(encumbranceCeil, capacity);
        updateArmorRating(armor);
        updateTitle();
    }

    // onFilterChanged (:570-591): set the category, move the selected
    // state to the pressed button, and rebuild.
    public void onFilterChanged(int category) {
        sortFilter.setCategory(category);
        for (int i = 0; i < filterButtons.length; i++) {
            if (filterButtons[i] != null) {
                filterButtons[i].setChecked(FILTER_CATEGORIES[i] == category);
            }
        }
        refreshView();
    }

    // updateEncumbranceBar (:751-759): ceil value over capacity on the
    // blue charge bar (layout:10, MW_ChargeBar_Blue).
    public void updateEncumbranceBar(int encumbranceCeil, int capacity) {
        encumbranceBar.setValue(encumbranceCeil, capacity);
    }

    // updateArmorRating (:543-552): "Armor: " + rating, falling back
    // to the bare rating when the full caption is wider than the box.
    public void updateArmorRating(int rating) {
        armorRating.setText("Armor: " + rating);
        if (armorRating.getPrefWidth() > armorWidth) {
            armorRating.setText(String.valueOf(rating));
        }
    }

    // setTrading (:782-785).
    public void setTrading(boolean trading) {
        this.trading = trading;
    }

    public boolean isTrading() {
        return trading;
    }

    private void refreshView() {
        displayed = sortFilter.update(source, null, null);
        itemView.setModel(displayed);
    }

    // onInventoryUpdate (:939-943) / onFrame (:761-780) skeleton: the
    // rebuild-on-action convention defers to the next frame tick.
    public void markDirty() {
        updateNextFrame = true;
    }

    @Override
    public void onFrame(float dt) {
        if (updateNextFrame) {
            refreshView();
            updateNextFrame = false;
        }
        if (paperDollVisible) {
            // Relayout sizes the avatar box per frame budget; keep
            // the targets glued to it while a drag is live.
            layoutPaperDollTargets();
        }
        if (!root().isVisible()) {
            itemTooltip.clear();
        } else {
            itemTooltip.onFrame(dt);
        }
    }

    // onBackgroundSelected (:275-279): drop onto this window's model.
    public void onBackgroundSelected() {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.drop(this, true);
        }
    }

    // onAvatarClicked (:694-729) kept for callers; no worn list UI.
    public void onSlotClicked(String slotLabel) {
        if (listener != null) {
            listener.onSlotClicked(slotLabel);
        }
    }

    // OpenMW inventorywindow.cpp:281-284 + :286-381 @ f4bec41
    // (onItemSelected / onItemSelectedFromSourceModel). The trading
    // canSell check (:314-321) and attacking-weapon guard (:324-335)
    // read live stores the integrator owns; only the Bound refusal
    // (:306-312) and the count/branch skeleton live here.
    public void onItemSelected(int index, boolean shift, boolean ctrl, boolean alt) {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.drop(this, true);
            return;
        }
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        ItemStack item = displayed.get(index);
        selected = item;
        int count = item.count;
        if (ctrl) {
            count = 1;
        }
        if (trading && item.isBound()) {
            message("#{sBarterDialog9}");
            return;
        }
        updateTitle();
        boolean useAlt = alt;
        if (count > 1 && !shift) {
            pending = trading ? PendingAction.Sell
                : useAlt ? PendingAction.Transfer : PendingAction.Drag;
            String message = trading ? "#{sQuanityMenuMessage01}" : "#{sTake}";
            countDialog.openCountDialog(displayName(item), message, count);
            // The integrator pushes the dialog screen; opening here only
            // shows the actor for preview layouts.
            root().getStage();
        } else if (trading) {
            route(count, PendingAction.Sell);
        } else if (useAlt) {
            route(count, PendingAction.Transfer);
        } else {
            // Plain click equips/uses at once (the drag pickup stays on
            // press-and-move; dropping a dragged item on the avatar box
            // also equips, as in OpenMW).
            equipItem(count);
        }
    }

    private void onCountConfirmed(int count) {
        if (selected != null) {
            route(count, pending);
        }
        selected = null;
        updateTitle();
    }

    private void route(int count, PendingAction action) {
        if (selected == null || listener == null) {
            return;
        }
        switch (action) {
            case Sell -> listener.onSellItem(selected, count);
            case Transfer -> listener.onTransferItem(selected, count);
            case Drop -> listener.onDropItem(selected, count);
            case Drag -> {
                if (dragAndDrop != null) {
                    dragAndDrop.startDrag(selected, count, this, itemView, sortFilter,
                        topLayerOf(), skin);
                } else {
                    listener.onDragItem(selected, count);
                }
            }
        }
    }

    // dragItem (:416-421): ensureSelectedItemUnequipped (:383-414) is the
    // integrator's restack fixup; the drag itself delegates.
    public void dragItem(int count) {
        route(count, PendingAction.Drag);
    }

    // transferItem (:423-428).
    public void transferItem(int count) {
        route(count, PendingAction.Transfer);
    }

    // sellItem (:430-452) two-phase borrow stays with the trade model;
    // this window only reports the branch.
    public void sellItem(int count) {
        route(count, PendingAction.Sell);
    }

    // dropItem (:454-465): drag-then-drop-to-world; the world spawn is
    // the integrator's (Hud dropDraggedItem :464).
    public void dropItem(int count) {
        route(count, PendingAction.Drop);
    }

    // equipItem (:467-484): use/equip branch for controller-style picks.
    public void equipItem(int count) {
        if (selected != null && listener != null) {
            listener.onUseEquip(selected, count);
        }
    }

    /** Feed the worn-body preview texture (rendered by the app into a small target). */
    public void setAvatarPreview(TextureRegion region) {
        if (region == null) {
            return;
        }
        avatarPreview.setDrawable(new TextureRegionDrawable(region));
        // No manual resize here: parking the actor at 1x1 stops the table
        // cell fill from stretching it on later frames. The cell fill owns
        // the size and re-runs at the next layout before draw.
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

    private void startItemDrag(int index, float stageX, float stageY) {
        itemTooltip.clear();
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        selected = displayed.get(index);
        dragCount = controlPressed() ? 1 : selected.count;
        if (dragAndDrop != null) {
            dragAndDrop.startDrag(selected, dragCount, this, itemView, sortFilter, topLayerOf(), skin);
            dragAndDrop.moveGhost(stageX, stageY);
        }
        if (paperDollListener != null) {
            showPaperDoll(selected);
        }
    }

    private void endItemDrag(float stageX, float stageY) {
        if (selected == null) {
            return;
        }
        // Paper doll bound: a release over the avatar box resolves
        // to one slot rect (or refuses) instead of the whole-box
        // equip below; the drag always ends here.
        if (paperDollListener != null && isOverAvatar(stageX, stageY)) {
            hidePaperDoll();
            if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
                dragAndDrop.finish();
            }
            resolvePaperDrop(stageX, stageY);
            selected = null;
            return;
        }
        hidePaperDoll();
        if (!isOverAvatar(stageX, stageY)) {
            if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
                dragAndDrop.drop(this, true);
            }
            selected = null;
            return;
        }
        // Dropped on the avatar preview: equip/use it (onAvatarClicked).
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.finish();
        }
        equipItem(dragCount);
        selected = null;
    }

    private boolean isOverAvatar(float stageX, float stageY) {
        com.badlogic.gdx.math.Vector2 local = avatarBox.stageToLocalCoordinates(
            new com.badlogic.gdx.math.Vector2(stageX, stageY));
        return local.x >= 0 && local.y >= 0
            && local.x < avatarBox.getWidth() && local.y < avatarBox.getHeight();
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

    private Group topLayerOf() {
        // The ghost needs the UiStack top layer; without a stage the
        // window root stands in and the integrator re-parents on push.
        return (Group) root();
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

    /**
     * Blue encumbrance charge bar (layout:10 MW_ChargeBar_Blue;
     * openmw_text.skin.xml:176-179 @ f4bec41): one full-width row,
     * dark track, blue fill to the clamped fraction, and the
     * "cur/max" text centered over the bar. {@link DynamicStatBar}
     * models the split title+bar skins instead (its text sits on
     * its own row, DynamicStatBar.java:86-88), so it cannot fit
     * this single-row skin; only its clamp/text helpers are reused.
     */
    private static final class EncumbranceBar extends com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup {
        // MW_Track_Blue is texture art with no decoded Java
        // analogue; this flat magicka blue is the chosen default.
        private static final float FILL_R = 0.16f;
        private static final float FILL_G = 0.32f;
        private static final float FILL_B = 0.78f;

        private final Label label;
        private final TextureRegion white;
        private float fraction;

        EncumbranceBar(Skin skin) {
            Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            px.setColor(1f, 1f, 1f, 1f);
            px.fill();
            Texture texture = new Texture(px);
            px.dispose();
            white = new TextureRegion(texture);
            label = new Label("", skin);
            label.setAlignment(Align.center);
            label.setTouchable(Touchable.disabled);
            setTouchable(Touchable.disabled);
            addActor(label);
            setValue(0, 1);
        }

        void setValue(int cur, int max) {
            fraction = DynamicStatBar.fraction(cur, max);
            label.setText(DynamicStatBar.barText(cur, max));
        }

        // WidgetGroup gets layout() from validate(); the label fills
        // the bar so its centered text tracks the cell size. A plain
        // Group setSize override never fires under Table layout.
        @Override
        public void layout() {
            label.setBounds(0f, 0f, getWidth(), getHeight());
        }

        @Override
        public float getPrefWidth() {
            return label.getPrefWidth();
        }

        @Override
        public float getPrefHeight() {
            return label.getPrefHeight();
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float w = getWidth();
            float h = getHeight();
            float oldR = batch.getColor().r;
            float oldG = batch.getColor().g;
            float oldB = batch.getColor().b;
            float oldA = batch.getColor().a;
            batch.setColor(0.14f, 0.14f, 0.2f, parentAlpha);
            batch.draw(white, x, y, w, h);
            batch.setColor(FILL_R, FILL_G, FILL_B, parentAlpha);
            batch.draw(white, x, y, w * fraction, h);
            // MW_ChargeBar_Blue frame: 2px gold-brown border.
            batch.setColor(0.42f, 0.35f, 0.2f, parentAlpha);
            batch.draw(white, x, y + h - 2f, w, 2f);
            batch.draw(white, x, y, w, 2f);
            batch.draw(white, x, y, 2f, h);
            batch.draw(white, x + w - 2f, y, 2f, h);
            batch.setColor(oldR, oldG, oldB, oldA);
            super.draw(batch, parentAlpha);
        }
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;
    // Same store the move-drag listener persists through; resize
    // proposals persist the grown rect through it too. Null until
    // setSettingsStore (defaults-only: persisting no-ops).
    private WindowRectStore rectStore;

    /** Load this window's rects once; never reloaded on resize. */
    /** Forwards the GMST tag resolver to the item tooltip (#{key} tokens). */
    public void setItemTagResolver(java.util.function.Function<String, String> resolver) {
        itemTooltip.setTagResolver(resolver);
    }

    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY);
        // Shift+double-click toggles maximize (windowbase.cpp:65-69 @ f4bec41); attached before the drag listener so tap 2 never starts a drag.
        window.addListener(WindowMaximizeGesture.maximizeListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                winSettings = io.github.jvmmw.settings.WindowRectSettings.toggleMaximized(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY, winSettings);
                if (window.getStage() != null) {
                    onResize(window.getStage().getWidth(), window.getStage().getHeight());
                }
            }));
        // Batch-next21 slice 3: plain double-click toggles [Windows]
        // hidden (windowmanagerimp.cpp:1709-1719 @ f4bec41), attached
        // after maximize and before drag so tap 2 never starts a drag.
        // Batch-next22 slice 2: boot seeding from cfg below mirrors
        // updatePinnedWindows (windowmanagerimp.cpp:2214-2241 @ f4bec41;
        // assignment equals the hidden XOR mShown given the default-false
        // field). The writer stays unconditional (no !pinned gate) so a
        // seeded pinned-hidden pane recovers in-session.
        window.addListener(WindowMaximizeGesture.toggleListener(
            new WindowMaximizeGesture(() -> System.nanoTime(),
                () -> com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_LEFT)
                    || com.badlogic.gdx.Gdx.input.isKeyPressed(com.badlogic.gdx.Input.Keys.SHIFT_RIGHT)),
            () -> {
                setHidden(!isHidden());
                io.github.jvmmw.settings.WindowRectSettings.saveHidden(store,
                    io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY, isHidden());
                if (hiddenToggleCallback != null) {
                    hiddenToggleCallback.run();
                }
            }));
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "inventory",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
        // Pin state from [Windows] (windowmanagerimp.cpp:2226-2240 @ f4bec41):
        // listener first so a restored true also refreshes the skin.
        pinState.setListener(() -> {
            io.github.jvmmw.settings.WindowRectSettings.savePin(store,
                io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY, pinState.pinned());
            refreshPinSkin();
            if (pinToggleCallback != null) {
                pinToggleCallback.run();
            }
        });
        pinState.setPinned(io.github.jvmmw.settings.WindowRectSettings.loadPin(store,
            io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY));
        setHidden(io.github.jvmmw.settings.WindowRectSettings.loadHidden(store, io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.INVENTORY));
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * JournalWindowScreen: while it reports an active item drag,
     * border hover sets no resize cursor and border drags propose
     * no resize. Unwired, the bound DragAndDrop decides.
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

    // Filter-row minimum width (see onResize): the buttons at their
    // widest plus a usable filter edit, beside the left pane at
    // design height. This is the resize floor, not the window's
    // packed pref: relayout sizes the cells to the last budget, so
    // the packed pref follows the current (possibly grown) size and
    // would floor a shrink at the grown size.
    private float minWindowWidth() {
        float leftW = Math.max(72f, UiScale.inventoryLeftWidth(WINDOW_H, ARMOR_H));
        float prefSum = 0f;
        for (TextButton button : filterButtons) {
            prefSum += button.getPrefWidth();
        }
        float neededRightW = Math.max(292f, prefSum) + 64f
            + FILTER_BUTTON_GAP * filterButtons.length;
        return inL + inR + leftW + RIGHT_GAP + 27f + neededRightW;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // Unlike the journal (no move listener on its window), this
    // window carries a whole-window move drag (setSettingsStore),
    // and one border press must not start both gestures: the
    // resize listener and the guard are capture listeners, in that
    // order, so a border press records the resize grab and then
    // stops before the bubble phase — the move drag (and the hit
    // child) never see it, and the stage routes the drag to the
    // listeners that accepted the press. Interior presses pass
    // through untouched; border double-clicks no longer reach the
    // bubble-phase maximize/hidden gestures (8px strip only).
    private void attachResizeAndHover() {
        window.addCaptureListener(WindowChrome.resizeListener(window,
                this::minWindowWidth, () -> WINDOW_H,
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

    // Applies one engine resize proposal. The onResize minimum
    // (filter row fits, design height) is the floor and the stage
    // the ceiling. relayout runs first so the panes and the item
    // grid grow into the frame (upstream setGuiMode: setSize then
    // adjustPanes, inventorywindow.cpp:249-254 @ f4bec41;
    // adjustPanes :161-168 sizes the right pane to the remainder).
    // The accepted rect persists through the same WindowRectStore
    // the move drag uses, and the cached winSettings follow it, so
    // the next onResize loads the grown rect instead of snapping
    // back. Ignored while an item drag is active.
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
        float ch = clampUserSize(h, WINDOW_H, sh);
        userW = cw;
        userH = ch;
        relayout(cw, ch);
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        window.validate();
        persistResizeRect(sw, sh);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("inventory", fractions);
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

    // Re-apply the user size after packFit (see onResize): packFit
    // packs around the relayout cells, so this only corrects the
    // frame when the packed size fell short of the budget.
    private void applyUserSize(float stageWidth, float stageHeight, float minW) {
        if (userW <= 0f && userH <= 0f) {
            return;
        }
        float cw = userW > 0f
                ? clampUserSize(userW, minW, stageWidth)
                : window.getWidth();
        float ch = userH > 0f
                ? clampUserSize(userH, WINDOW_H, stageHeight)
                : window.getHeight();
        if (cw != window.getWidth() || ch != window.getHeight()) {
            window.setSize(cw, ch);
            window.validate();
        }
    }


    /**
     * Tracked-window placement (inventorywindow.cpp:243-252 setGuiMode
     * @ f4bec41): the regular-mode fraction rect (.015,.54,.45,.38 of
     * the view, settings-default.cfg:737-744) anchors the position
     * only (top-left corner at the rect's top-left, clamped
     * on-screen). The outer size packs to content floored at the
     * filter-row minimum width and the design height (below
     * design height the encumbrance/armor labels spill out of
     * their column onto the filter row and the preview box, and
     * the left pane width follows the window height at the fixed
     * 0.5 avatar aspect). Panes are adjusted to that budget
     * (adjustPanes, inventorywindow.cpp:162-168), then the
     * window packs around them. Stage size arrives in design
     * units (gui-scaled viewport).
     */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        // Minimum width so the filter row fits inside the frame at
        // small stage sizes (minWindowWidth). OpenMW keeps the row
        // inside the frame (buttons are AutoSizedButton with the
        // edit at width 0, sized to what remains).
        float minW = minWindowWidth();
        // The grid scroll viewport cannot size itself from its
        // (unbounded) content, so the fraction rect budgets the
        // pane split; the outer window then packs around the
        // resulting cells (floored, stage-capped) instead of
        // taking the rect size directly.
        rect[3] = Math.min(stageHeight, Math.max(rect[3], WINDOW_H));
        rect[2] = Math.min(stageWidth, Math.max(rect[2], minW));
        // Border-resize adoption: a user-grown size (applyResize)
        // overrides the tracked-rect budget so relayout sizes the
        // panes to it; a maximized tracked rect still wins
        // (inventorywindow.cpp:243 @ f4bec41 picks the maximized
        // rect). Without a settings store the tracked rect alone
        // would pack the window back to its persisted size.
        boolean maximized = winSettings != null && winSettings.isMaximized();
        if (!maximized && (userW > 0f || userH > 0f)) {
            if (userW > 0f) {
                rect[2] = clampUserSize(userW, minW, stageWidth);
            }
            if (userH > 0f) {
                rect[3] = clampUserSize(userH, WINDOW_H, stageHeight);
            }
        }
        relayout(rect[2], rect[3]);
        UiWindow.packFit(window, stageWidth, stageHeight, minW, WINDOW_H);
        if (!maximized) {
            applyUserSize(stageWidth, stageHeight, minW);
        }
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy);
    }

    // adjustPanes at the given window size: left pane width from the
    // fixed 0.5 avatar aspect against the window height, right pane
    // takes the rest (inventorywindow.cpp:162-168 @ f4bec41); pane
    // heights fill the client height.
    private void relayout(float w, float h) {
        float contentW = Math.max(0f, w - inL - inR);
        float contentH = Math.max(0f, h - inT - UiWindow.CAPTION_H - inB);
        float leftW = UiScale.inventoryLeftWidth(h, ARMOR_H);
        leftW = Math.max(72f, Math.min(leftW, Math.max(72f, contentW - 160f)));
        float encW = Math.max(40f, leftW - 16f);
        // Panes fit inside the thin ring; the body cell keeps
        // the full client height (ring included).
        float paneH = Math.max(0f, contentH - thinT - thinB);
        float avatarH = Math.max(40f, paneH - ENC_Y - ENC_H - AVATAR_TOP_GAP);
        float rightW = Math.max(80f, contentW - leftW - RIGHT_GAP - 27f);
        encumbranceCell.width(encW);
        avatarCell.width(encW).height(avatarH);
        armorCell.width(Math.max(20f, encW - boxInL - boxInR));
        categoriesCell.width(rightW);
        // Filter buttons shrink toward their text width at narrow
        // widths, never below it (labels stay readable). The window
        // minimum width in onResize keeps the row inside the frame
        // at normal stage sizes, so the floor only binds on stages
        // too small for the whole window.
        float[] filterWidths = {40f, 72f, 72f, 58f, 50f};
        float buttonsBudget = Math.max(120f, rightW - 70f);
        float scale = Math.min(1f, buttonsBudget / 292f);
        float[] buttonWidths = new float[filterButtonCells.length];
        float used = 0f;
        for (int i = 0; i < filterButtonCells.length; i++) {
            buttonWidths[i] = Math.max(filterButtons[i].getPrefWidth(), filterWidths[i] * scale);
            used += buttonWidths[i];
        }
        // Last-resort fit: on stages too narrow for the minimum
        // window width the text-width floor alone can overflow the
        // pane; shrink buttons proportionally so the row (gaps and
        // filter edit included) always ends inside the frame.
        float padsTotal = FILTER_BUTTON_GAP * filterButtonCells.length;
        float maxButtons = Math.max(60f, rightW - 20f - padsTotal);
        if (used > maxButtons) {
            float shrink = maxButtons / used;
            used = 0f;
            for (int i = 0; i < buttonWidths.length; i++) {
                buttonWidths[i] *= shrink;
                used += buttonWidths[i];
            }
        }
        for (int i = 0; i < filterButtonCells.length; i++) {
            filterButtonCells[i].width(buttonWidths[i]);
        }
        filterEditCell.width(Math.max(20f, rightW - used - padsTotal));
        itemViewCell.width(rightW).height(Math.max(42f, paneH - 38f));
        leftPaneCell.width(leftW).height(paneH);
        rightPaneCell.width(rightW).height(paneH);
        bodyCell.width(contentW).height(contentH).padRight(0f);
        spacerCell.height(0f);
        window.invalidateHierarchy();
    }
}
