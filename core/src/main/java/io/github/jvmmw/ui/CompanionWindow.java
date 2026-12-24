package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.CountDialog;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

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
    private final Skin skin;
    private final Label title;
    private final ItemView itemView;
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
        window = new Table(skin);
        window.setBackground(background);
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

        TextField filterEdit = new TextField("", skin);
        // onNameFilterChanged (:117-121).
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                sortFilter.setNameFilter(filterEdit.getText());
                refreshView();
            }
        });
        TextButton closeButton = new TextButton("Close", skin);
        closeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCloseButtonClicked();
            }
        });

        window.add(title).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(itemView).width(436f).height(300f).padBottom(6f).row();
        window.add(filterEdit).width(220f).align(Align.center).padBottom(6f).row();
        Table bars = new Table();
        bars.add(encumbranceBar).align(Align.left).padRight(12f);
        bars.add(profitLabel).align(Align.left);
        window.add(bars).align(Align.center).padBottom(6f).row();
        window.add(closeButton).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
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
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
