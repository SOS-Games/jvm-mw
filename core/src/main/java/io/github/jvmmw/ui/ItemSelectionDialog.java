package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Modal item picker, ported from OpenMW {@code ItemSelectionDialog}
 * (itemselection.cpp:15-84, itemselection.hpp @ f4bec41). Home of the
 * header-inline {@code getSortModel} (itemselection.hpp:35). Also
 * serves the spell-chunk pickers (plan Section 5 item 15). The C++
 * wraps an InventoryItemModel over a live container (:43-51); Java
 * receives the resolved stacks from the integrator instead.
 */
public final class ItemSelectionDialog extends UiScreen {
    public interface Listener {
        /** eventItemSelected (itemselection.hpp:26-28): chosen stack. */
        void onItemSelected(ItemStack stack);

        /** eventDialogCanceled (itemselection.hpp:29) from exit(). */
        void onDialogCanceled();
    }

    private final Table window;
    private final ItemView itemView;
    private final ItemSortFilter sortModel = new ItemSortFilter();
    private List<ItemStack> source = List.of();
    private List<ItemStack> displayed = List.of();
    private Listener listener;

    // OpenMW itemselection.cpp:15-35 @ f4bec41 (ctor with label).
    // Controller buttons (:32-34, :76-84) are SKIPPED controller glue.
    public ItemSelectionDialog(Skin skin, Drawable background, Drawable divider, String label) {
        super("itemselection", new Group());
        window = new Table(skin);
        window.setBackground(background);
        itemView = new ItemView(skin);
        itemView.setListener(new ItemView.Listener() {
            @Override
            public void onItemClicked(int index) {
                onSelectedItem(index);
            }

            @Override
            public void onBackgroundClicked() {
                // No background action in the C++ dialog.
            }
        });

        TextButton cancelButton = new TextButton("Cancel", skin);
        cancelButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCancelButtonClicked();
            }
        });

        window.add(new Label(label == null ? "" : label, skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(itemView).width(436f).height(300f).padBottom(8f).row();
        window.add(cancelButton).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    // Header-inline getSortModel (itemselection.hpp:35 @ f4bec41).
    public ItemSortFilter getSortModel() {
        return sortModel;
    }

    public ItemView getItemView() {
        return itemView;
    }

    // exit (:37-41): cancel event, always allowed.
    public boolean exit() {
        if (listener != null) {
            listener.onDialogCanceled();
        }
        return true;
    }

    // OpenMW itemselection.cpp:43-51 @ f4bec41 (openContainer): new
    // sort model over the container, scroll reset.
    public void openContainer(List<ItemStack> stacks) {
        source = stacks == null ? List.of() : List.copyOf(stacks);
        refreshView();
        itemView.resetScrollBars();
        window.pack();
    }

    // setCategory (:53-57).
    public void setCategory(int category) {
        sortModel.setCategory(category);
        refreshView();
    }

    // setFilter (:59-63).
    public void setFilter(int filter) {
        sortModel.setFilter(filter);
        refreshView();
    }

    // onSelectedItem (:65-69): report the picked stack (mBase in C++).
    public void onSelectedItem(int index) {
        if (index < 0 || index >= displayed.size()) {
            return;
        }
        if (listener != null) {
            listener.onItemSelected(displayed.get(index));
        }
    }

    // onCancelButtonClicked (:71-74).
    public void onCancelButtonClicked() {
        exit();
    }

    private void refreshView() {
        displayed = sortModel.update(source, null, null);
        itemView.setModel(displayed);
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
