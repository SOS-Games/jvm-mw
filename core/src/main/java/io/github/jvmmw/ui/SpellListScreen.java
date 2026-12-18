package io.github.jvmmw.ui;

import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.actor.SpellListModel;
import io.github.jvmmw.esm.EsmMagicEffect;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Magic window (OpenMW SpellWindow + SpellView): filter edit,
 * grouped Powers/Spells/Magic Item rows with cost columns from
 * SpellListModel, delete button and Shift-click delete. Row
 * clicks report selection; delete requests go to the listener,
 * which owns the inherent-spell guard and the confirmation
 * prompt (integrator wiring). The active-effects strip hosts
 * at the top of the window and refreshes with the row model.
 */
public final class SpellListScreen extends UiScreen {
    public interface Listener {
        /** A spell or power row was clicked (already selected by the integrator). */
        void onSpellSelected(String spellId);

        /** An enchanted-item row was clicked. */
        void onEnchantedItemSelected(String itemId);

        /** Delete requested for this spell (button or Shift-click). */
        void onSpellDeleteRequested(String spellId);

        /** Close was clicked: pop this screen. */
        void onCloseRequest();
    }

    /** Snapshot source for the row model; the integrator reads live state. */
    public interface SpellListProvider {
        List<SpellListModel.SpellInput> spells();

        List<SpellListModel.ItemInput> items();

        EsmMagicEffect[] byIndex();

        String[] skillNames();

        String[] attributeNames();

        String selectedSpellId();

        String selectedItemId();

        /** Live player effects for the strip (spellwindow.cpp:115 @ f4bec41). */
        List<EffectInstance> activeEffects();

        /** Display name for an effect source id, or null for the effect name. */
        String sourceDisplayName(String sourceId);

        /** Whether tooltips carry the duration suffix (mShowEffectDuration). */
        boolean showEffectDuration();
    }

    private static final float REFRESH_SECONDS = 0.5f;

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final TextField filterEdit;
    private final TextButton deleteButton;
    private final ActiveEffectsStrip effectsStrip;

    private Listener listener;
    private SpellListProvider provider;
    private SpellListModel model;
    private float refreshAccumulator;

    public SpellListScreen(Skin skin, Drawable background, Drawable divider) {
        super("spelllist", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        filterEdit = new TextField("", skin);
        filterEdit.setMessageText("Filter");
        // OpenMW spellwindow.cpp:205-208 @ f4bec41 (onFilterChanged).
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                rebuild();
            }
        });
        deleteButton = new TextButton("Delete", skin);
        deleteButton.setDisabled(true);
        deleteButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW spellwindow.cpp:210-219 @ f4bec41 (onDeleteClicked).
                requestDeleteOfSelected();
            }
        });
        effectsStrip = new ActiveEffectsStrip(skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        Table filterRow = new Table(skin);
        filterRow.add(new Label("Filter:", skin)).padRight(4f);
        filterRow.add(filterEdit).width(220f).padRight(6f);
        filterRow.add(deleteButton);

        window.add(new Label("Spells", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(filterRow).padBottom(6f).row();
        window.add(effectsStrip).align(Align.left).padBottom(6f).row();
        window.add(list).width(420f).height(300f);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setProvider(SpellListProvider spellListProvider) {
        provider = spellListProvider;
    }

    /** The hosted active-effects strip (spellwindow.cpp hosts SpellIcons). */
    public ActiveEffectsStrip effectsStrip() {
        return effectsStrip;
    }

    /** Opens the window (spellwindow.cpp:88-96 @ f4bec41, onOpen: filter focus reset). */
    public void open() {
        filterEdit.setText("");
        refreshAccumulator = 0f;
        rebuild();
        onEnter();
    }

    /** Rebuilds rows from the provider snapshot (spellwindow.cpp:113-118 @ f4bec41, updateSpells). */
    public void rebuild() {
        rows.clear();
        if (provider == null) {
            model = null;
            window.pack();
            return;
        }
        model = SpellListModel.build(provider.spells(), provider.items(), filterEdit.getText(),
            provider.selectedSpellId(), provider.selectedItemId(), provider.byIndex(),
            provider.skillNames(), provider.attributeNames());
        int lastType = -1;
        for (int i = 0; i < model.getItemCount(); i++) {
            SpellListModel.Row row = model.getItem(i);
            if (row.type() != lastType) {
                lastType = row.type();
                rows.add(new Label(groupTitle(row.type()), skin, "title")).align(Align.left).padTop(6f).row();
            }
            String caption = row.name() + (row.count() > 1 ? " x" + row.count() : "");
            if (!row.costColumn().isEmpty()) {
                caption += "  (" + row.costColumn() + ")";
            }
            if (row.selected()) {
                caption = "> " + caption;
            }
            if (!row.active()) {
                caption += " (inactive)";
            }
            int index = i;
            TextButton button = new TextButton(caption, skin);
            button.getLabel().setAlignment(Align.left);
            button.addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int buttonCode) {
                    // spellwindow.cpp:189-203 @ f4bec41 (onModelIndexSelected):
                    // Shift-click asks to delete a spell instead.
                    boolean shift = com.badlogic.gdx.Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
                        || com.badlogic.gdx.Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
                    if (row.type() == SpellListModel.TYPE_ENCHANTED_ITEM) {
                        if (listener != null) {
                            listener.onEnchantedItemSelected(row.id());
                        }
                    } else if (shift) {
                        if (listener != null) {
                            listener.onSpellDeleteRequested(row.id());
                        }
                    } else if (listener != null) {
                        listener.onSpellSelected(row.id());
                    }
                    return true;
                }
            });
            rows.add(button).fillX().padBottom(2f).row();
        }
        if (model.getItemCount() == 0) {
            rows.add(new Label("No spells known", skin)).align(Align.left).row();
        }
        updateDeleteButton();
        refreshStrip();
        window.pack();
    }

    // spellwindow.cpp:113-118 @ f4bec41 (updateSpells) also refreshes the icons.
    private void refreshStrip() {
        if (provider == null) {
            return;
        }
        effectsStrip.setSkillNames(provider.skillNames());
        effectsStrip.setAttributeNames(provider.attributeNames());
        effectsStrip.update(provider.activeEffects(), provider.byIndex(),
            provider::sourceDisplayName, provider.showEffectDuration());
    }

    private void updateDeleteButton() {
        boolean deletable = false;
        if (model != null && model.getSelectedIndex() >= 0) {
            // onDeleteClicked (:210-219): any non-item row asks; the
            // inherent guard (powers included) lives in askDeleteSpell.
            deletable = model.getItem(model.getSelectedIndex()).type()
                != SpellListModel.TYPE_ENCHANTED_ITEM;
        }
        deleteButton.setDisabled(!deletable);
    }

    private void requestDeleteOfSelected() {
        if (model == null || model.getSelectedIndex() < 0) {
            return;
        }
        SpellListModel.Row row = model.getItem(model.getSelectedIndex());
        if (row.type() != SpellListModel.TYPE_ENCHANTED_ITEM && listener != null) {
            listener.onSpellDeleteRequested(row.id());
        }
    }

    // OpenMW spellwindow.cpp:98-111 @ f4bec41 (onFrame): 0.5s incremental refresh,
    // with the effect icons updated every frame while unpaused. Java
    // delivers onFrame only while this screen is the top modal, so the
    // HUD-mounted strip needs its own per-frame feed from the integrator.
    @Override
    public void onFrame(float dt) {
        refreshStrip();
        refreshAccumulator += dt;
        if (refreshAccumulator >= REFRESH_SECONDS) {
            refreshAccumulator = 0f;
            rebuild();
        }
    }

    private static String groupTitle(int type) {
        return switch (type) {
            case SpellListModel.TYPE_POWER -> "Powers";
            case SpellListModel.TYPE_ENCHANTED_ITEM -> "Magic Item";
            default -> "Spells / Cost/Chance";
        };
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
