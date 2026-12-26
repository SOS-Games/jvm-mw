package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Spell + enchanted-item picker for quickkey magic assignment.
 * The integrator supplies both row lists and applies the pick to
 * {@code QuickKeys.assignMagic} (spell) or
 * {@code QuickKeys.assignMagicItem} (enchanted item).
 */
// OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog):
// one SpellModel list mixing spells and Type_EnchantedItem rows;
// onModelIndexSelected routes items to onAssignMagicItem and
// spells/powers to onAssignMagic.
public final class MagicSelectionScreen extends UiScreen {
    /** One pickable spell row. */
    public record SpellOption(String id, String name) {
    }

    /** One pickable enchanted-item row (carried item id). */
    public record ItemOption(String id, String name) {
    }

    public interface Listener {
        /** A spell was picked (index into the shown list). */
        void onPicked(SpellOption spell);

        /**
         * An enchanted item was picked. Defaulted so existing
         * spell-only listeners keep compiling unchanged.
         */
        default void onItemPicked(ItemOption item) {
        }

        /** Cancel pressed. */
        void onCancel();
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private Listener listener;

    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog ctor)
    public MagicSelectionScreen(Skin skin, Drawable background, Drawable divider) {
        super("magic-selection", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });

        window.add(new Label("Select spell or enchanted item", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(320f).height(280f).padBottom(8f).row();
        window.add(cancel).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the pickable spells (legacy spell-only feed; no item rows). */
    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41 (MagicSelectionDialog::setSpells equivalent)
    public void show(List<SpellOption> spells) {
        show(spells, List.of());
    }

    /**
     * Show pickable spells plus pickable enchanted items in one
     * list (spells first, then items, matching the integrator's
     * feed order). Empty-state placeholder shows only when both
     * lists are empty.
     */
    // OpenMW mwgui/quickkeysmenu.cpp @ f4bec41
    // (MagicSelectionDialog::onOpen SpellModel + onModelIndexSelected)
    public void show(List<SpellOption> spells, List<ItemOption> items) {
        List<SpellOption> spellRows = spells == null ? List.of() : spells;
        List<ItemOption> itemRows = items == null ? List.of() : items;
        rows.clear();
        for (SpellOption spell : spellRows) {
            TextButton button = new TextButton(spell.name(), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onPicked(spell);
                    }
                }
            });
            rows.add(button).align(Align.left).fillX().row();
        }
        for (ItemOption item : itemRows) {
            TextButton button = new TextButton(item.name(), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onItemPicked(item);
                    }
                }
            });
            rows.add(button).align(Align.left).fillX().row();
        }
        if (spellRows.isEmpty() && itemRows.isEmpty()) {
            rows.add(new Label("No spells or enchanted items", skin)).align(Align.left).row();
        }
        window.pack();
        root().setVisible(true);
    }

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
