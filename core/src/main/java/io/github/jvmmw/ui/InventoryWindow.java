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
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Main inventory window, ported from OpenMW {@code InventoryWindow}
 * (inventorywindow.cpp:83-932 @ f4bec41). Worn-slot buttons stand in
 * for RTT preview picking (:694-749, plan-accepted deviation); the
 * preview itself, window rects/pin/maximize and controller branches
 * are SKIPPED glue. Actions report through {@link Listener}; count>1
 * picks route through the owned {@link CountDialog} (:339-378).
 * Live-store effects (equip/use scripts, merchant services checks,
 * attacking-weapon guard :304-335) belong to the integrator.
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
        /** Worn-slot button clicked: slot label in, equip/unequip out (:694-729). */
        void onSlotClicked(String slotLabel);
    }

    /** messageBox analogue for refusal keys (:310, :319, :332). */
    public interface MessageCallback {
        void message(String key);
    }

    /** One worn-slot button: equipment slot name + worn item label. */
    public record WornSlot(String slot, String itemLabel) {
    }

    private enum PendingAction {
        Drag,
        Transfer,
        Sell,
        Drop
    }

    private static final float WIDTH = 640f;
    private static final float LIST_HEIGHT = 300f;

    private final Skin skin;
    private final Table window;
    private final Table wornSlots;
    private final ItemView itemView;
    private final ItemSortFilter sortFilter = new ItemSortFilter();
    private final CountDialog countDialog;
    private final DragAndDrop dragAndDrop;
    private final Label encumbranceBar;
    private final Label armorRating;
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private ItemStack selected;
    private PendingAction pending = PendingAction.Drag;
    private boolean trading;
    private boolean updateNextFrame;
    private Listener listener;
    private MessageCallback messageCallback;

    // OpenMW inventorywindow.cpp:83-159 @ f4bec41 (ctor): title, avatar
    // pane, encumbrance bar, five filter buttons, name filter, item view.
    // The RTT preview (:94-101, :119-122) is replaced by worn-slot buttons.
    public InventoryWindow(Skin skin, Drawable background, Drawable divider, DragAndDrop dragAndDrop) {
        super("inventory", new Group());
        this.skin = skin;
        this.dragAndDrop = dragAndDrop;
        window = new Table(skin);
        window.setBackground(background);
        wornSlots = new Table(skin);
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
        encumbranceBar = new Label("", skin);
        armorRating = new Label("", skin);
        countDialog = new CountDialog(skin, background, divider);
        countDialog.setListener(new CountDialog.Listener() {
            @Override
            public void onOkClicked(int count) {
                onCountConfirmed(count);
            }

            @Override
            public void onCancelClicked() {
                selected = null;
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

        Table filters = new Table();
        filters.add(filterButton("All", ItemSortFilter.CATEGORY_ALL, skin));
        filters.add(filterButton("Weapon", ItemSortFilter.CATEGORY_WEAPON, skin));
        filters.add(filterButton("Apparel", ItemSortFilter.CATEGORY_APPAREL, skin));
        filters.add(filterButton("Magic", ItemSortFilter.CATEGORY_MAGIC, skin));
        filters.add(filterButton("Misc", ItemSortFilter.CATEGORY_MISC, skin));

        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        Table header = new Table();
        header.add(wornSlots).align(Align.top).padRight(8f);
        Table right = new Table();
        right.add(itemView).width(WIDTH * 0.62f).height(LIST_HEIGHT).padBottom(6f).row();
        right.add(filters).align(Align.center).padBottom(4f).row();
        right.add(filterEdit).width(220f).align(Align.center).padBottom(6f).row();
        Table bars = new Table();
        bars.add(encumbranceBar).align(Align.left).padRight(12f);
        bars.add(armorRating).align(Align.left);
        right.add(bars).align(Align.center).padBottom(6f).row();
        right.add(close).align(Align.center);
        header.add(right).align(Align.top);

        window.add(new Label("Inventory", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Image(divider)).fillX().height(2f).padBottom(6f).row();
        }
        window.add(header).align(Align.top);
        window.pack();
        ((Group) root()).addActor(window);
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

    public void setMessageCallback(MessageCallback callback) {
        this.messageCallback = callback;
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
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
    // rebuild (:193-199) is the worn-slot buttons here.
    public void updatePlayer(List<ItemStack> stacks, List<WornSlot> worn,
                             int encumbranceCeil, int capacity, int armor) {
        source = stacks == null ? List.of() : List.copyOf(stacks);
        wornSlots.clear();
        if (worn != null) {
            for (WornSlot slot : worn) {
                TextButton button = new TextButton(slot.itemLabel(), skin);
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        onSlotClicked(slot.slot() + ": " + slot.itemLabel());
                    }
                });
                wornSlots.add(button).align(Align.left).padBottom(2f).row();
            }
        }
        refreshView();
        updateEncumbranceBar(encumbranceCeil, capacity);
        updateArmorRating(armor);
        window.pack();
    }

    // onFilterChanged (:570-591): set the category and rebuild. The
    // selected-state visuals (:582-590) have no TextButton analogue here.
    public void onFilterChanged(int category) {
        sortFilter.setCategory(category);
        refreshView();
    }

    // updateEncumbranceBar (:751-759): ceil value over capacity. The C++
    // bar widget becomes a label until a stat-bar actor is wired.
    public void updateEncumbranceBar(int encumbranceCeil, int capacity) {
        encumbranceBar.setText(encumbranceCeil + " / " + capacity);
    }

    // updateArmorRating (:543-552): "#{sArmor}: " + rating.
    public void updateArmorRating(int rating) {
        armorRating.setText("#{sArmor}: " + rating);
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
    }

    // onBackgroundSelected (:275-279): drop onto this window's model.
    public void onBackgroundSelected() {
        if (dragAndDrop != null && dragAndDrop.isOnDragAndDrop()) {
            dragAndDrop.drop(this, true);
        }
    }

    // onAvatarClicked substitute (:694-729): worn-slot buttons.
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
        boolean useAlt = alt;
        if (count > 1 && !shift) {
            pending = trading ? PendingAction.Sell
                : useAlt ? PendingAction.Transfer : PendingAction.Drag;
            String message = trading ? "#{sQuanityMenuMessage01}" : "#{sTake}";
            countDialog.openCountDialog(displayName(item), message, count);
            // The integrator pushes the dialog screen; opening here only
            // shows the actor for preview layouts.
            root().getStage();
        } else {
            route(count, trading ? PendingAction.Sell : useAlt ? PendingAction.Transfer : PendingAction.Drag);
        }
    }

    private void onCountConfirmed(int count) {
        if (selected != null) {
            route(count, pending);
        }
        selected = null;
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

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
