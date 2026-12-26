package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.AlchemyRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

/**
 * Alchemy window (OpenMW AlchemyWindow): 4 ingredient slots,
 * 4 apparatus slots, a filterable ingredient list, brew count
 * stepper and the created-effects preview. Every quantity is
 * computed by AlchemyRules; slot picks go to the listener,
 * which opens the integrator's item picker and hands the
 * chosen record back through setIngredient / setTool.
 */
public final class AlchemyScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Open the ingredient picker for this empty slot (0-3). */
        void onIngredientPickRequest(int slot);

        /** Open the apparatus picker for this tool type (AlchemyRules.TOOL_*). */
        void onApparatusPickRequest(int toolType);

        /** Create accepted: brew brewCount potions named name with these effects. */
        void onCreate(String name, List<EsmEffect> effects, int brewCount, int potionValue);
    }

    /** One ingredient list row: record id, display name and owned count. */
    public record IngredientRow(String itemId, String label, int count, EsmObject record) {
    }

    private static final int SLOT_COUNT = 4;
    private static final String[] TOOL_NAMES = {"Mortar & Pestle", "Alembic", "Calcinator", "Retort"};

    private final Skin skin;
    private final Table window;
    private final Table ingredientRows;
    private final TextField filterEdit;
    private final TextButton[] ingredientSlots = new TextButton[SLOT_COUNT];
    private final TextButton[] apparatusSlots = new TextButton[AlchemyRules.TOOL_COUNT];
    private final Label previewLabel;
    private final Label countLabel;
    private final Label statusLabel;
    private final TextField nameEdit;
    private final Table ingredientSlotBox;
    private final Table apparatusSlotBox;

    private Listener listener;
    private final List<EsmObject> slots = new ArrayList<>();
    private final List<Integer> slotCounts = new ArrayList<>();
    private final float[] tools = AlchemyRules.emptyTools();
    private List<IngredientRow> ingredients = new ArrayList<>();
    private EsmMagicEffect[] byIndex;
    private float alchemySkill;
    private float intelligence;
    private float luck;
    private int brewCount = 1;
    private boolean filterByEffect;
    private String lastSuggested = "";

    public AlchemyScreen(Skin skin, Drawable background, Drawable divider) {
        super("alchemy", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        for (int i = 0; i < SLOT_COUNT; i++) {
            slots.add(null);
            slotCounts.add(0);
        }
        ingredientRows = new Table(skin);
        filterEdit = new TextField("", skin);
        filterEdit.setMessageText("Filter");
        // OpenMW alchemywindow.cpp:262-273 @ f4bec41 (onFilterChanged/onFilterEdited):
        // both the list filter and its text field rebuild the list.
        filterEdit.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                rebuildIngredientList();
            }
        });
        TextButton filterType = new TextButton("By name", skin);
        filterType.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW alchemywindow.cpp:172-212 @ f4bec41 (initFilter/switchFilterType).
                filterByEffect = !filterByEffect;
                filterType.setText(filterByEffect ? "By effect" : "By name");
                rebuildIngredientList();
            }
        });

        ingredientSlotBox = new Table(skin);
        for (int i = 0; i < SLOT_COUNT; i++) {
            int slot = i;
            ingredientSlots[i] = slotButton("(empty)", () -> onIngredientSlotClicked(slot));
            ingredientSlotBox.add(ingredientSlots[i]).padRight(4f);
        }
        apparatusSlotBox = new Table(skin);
        for (int t = 0; t < AlchemyRules.TOOL_COUNT; t++) {
            int type = t;
            apparatusSlots[t] = slotButton(TOOL_NAMES[t] + ": (none)", () -> onApparatusSlotClicked(type));
            apparatusSlots[t].setText(TOOL_NAMES[t] + ": (none)");
            apparatusSlotBox.add(apparatusSlots[t]).padRight(4f);
        }

        previewLabel = new Label("", skin);
        countLabel = new Label("1", skin);
        statusLabel = new Label("", skin);
        nameEdit = new TextField("", skin);

        TextButton increase = stepButton("+", 1);
        TextButton decrease = stepButton("-", -1);
        TextButton create = new TextButton("Create", skin);
        create.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCreateClicked();
            }
        });
        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW alchemywindow.cpp:115-118 @ f4bec41 (onCancelButtonClicked).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        ScrollPane list = new ScrollPane(ingredientRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        UiScreen.hoverScrollFocus(list);

        Table filterRow = new Table(skin);
        filterRow.add(filterEdit).width(180f).padRight(4f);
        filterRow.add(filterType);

        Table countRow = new Table(skin);
        countRow.add(new Label("Brew:", skin)).padRight(4f);
        countRow.add(decrease).padRight(4f);
        countRow.add(countLabel).width(36f).align(Align.center);
        countRow.add(increase).padLeft(4f);

        Table buttons = new Table(skin);
        buttons.add(create).padRight(6f);
        buttons.add(cancel);

        window.add(new Label("Alchemy", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(ingredientSlotBox).align(Align.center).padBottom(4f).row();
        window.add(apparatusSlotBox).align(Align.center).padBottom(6f).row();
        window.add(filterRow).padBottom(4f).row();
        window.add(list).width(380f).height(170f).padBottom(6f).row();
        window.add(new Label("Effects:", skin)).align(Align.left).row();
        window.add(previewLabel).align(Align.left).width(380f).padBottom(6f).row();
        window.add(new Label("Name:", skin)).align(Align.left).row();
        window.add(nameEdit).width(320f).padBottom(4f).row();
        window.add(countRow).align(Align.center).padBottom(4f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Opens alchemy. OpenMW alchemywindow.cpp:275-312 @ f4bec41 (onOpen):
     * brew cleared, ByName filter, apparatus seeded by the
     * caller through setTool.
     */
    public void open(List<IngredientRow> ingredientList, EsmMagicEffect[] magicEffects,
                     float skill, float casterIntelligence, float casterLuck) {
        byIndex = magicEffects;
        alchemySkill = skill;
        intelligence = casterIntelligence;
        luck = casterLuck;
        ingredients = ingredientList == null ? new ArrayList<>() : new ArrayList<>(ingredientList);
        slots.replaceAll(slot -> null);
        slotCounts.replaceAll(count -> 0);
        java.util.Arrays.fill(tools, Float.NaN);
        brewCount = 1;
        countLabel.setText("1");
        filterByEffect = false;
        filterEdit.setText("");
        nameEdit.setText("");
        lastSuggested = "";
        statusLabel.setText("");
        refreshSlots();
        rebuildIngredientList();
        refreshPreview();
        onEnter();
    }

    /** Fills an ingredient slot (addIngredient, alchemy.cpp:452-476 @ f4bec41). */
    public boolean setIngredient(int slot, EsmObject ingredient, int ownedCount) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return false;
        }
        slots.set(slot, ingredient);
        slotCounts.set(slot, ownedCount);
        refreshSlots();
        refreshPreview();
        return true;
    }

    /** Empties an ingredient slot (onIngredientSelected removes it). */
    public void clearIngredient(int slot) {
        if (slot >= 0 && slot < SLOT_COUNT) {
            slots.set(slot, null);
            slotCounts.set(slot, 0);
            refreshSlots();
            refreshPreview();
        }
    }

    /** Seeds one apparatus slot; NaN-quality values clear it (onOpen tool seeding). */
    public void setTool(int toolType, float quality) {
        if (toolType >= 0 && toolType < AlchemyRules.TOOL_COUNT) {
            tools[toolType] = quality;
            refreshSlots();
            refreshPreview();
        }
    }

    /** Current tool qualities by type (NaN = empty slot). */
    public float[] tools() {
        return tools.clone();
    }

    // OpenMW alchemywindow.cpp:314-319 @ f4bec41 (onIngredientSelected):
    // a filled slot gives its ingredient back, an empty one picks.
    private void onIngredientSlotClicked(int slot) {
        if (slots.get(slot) != null) {
            clearIngredient(slot);
        } else if (listener != null) {
            listener.onIngredientPickRequest(slot);
        }
    }

    // OpenMW alchemywindow.cpp:350-396 @ f4bec41 (onApparatusSelected).
    private void onApparatusSlotClicked(int toolType) {
        if (!Float.isNaN(tools[toolType])) {
            setTool(toolType, Float.NaN);
        } else if (listener != null) {
            listener.onApparatusPickRequest(toolType);
        }
    }

    private void refreshSlots() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            EsmObject held = slots.get(i);
            ingredientSlots[i].setText(held == null ? "(empty)"
                : displayName(held) + (slotCounts.get(i) > 1 ? " x" + slotCounts.get(i) : ""));
        }
        for (int t = 0; t < AlchemyRules.TOOL_COUNT; t++) {
            apparatusSlots[t].setText(TOOL_NAMES[t] + ": "
                + (Float.isNaN(tools[t]) ? "(none)" : "" + tools[t]));
        }
    }

    // OpenMW alchemywindow.cpp:214-246 @ f4bec41 (updateFilters) + :248-260 (applyFilter).
    private void rebuildIngredientList() {
        ingredientRows.clear();
        String filter = filterEdit.getText().toLowerCase(java.util.Locale.ROOT);
        for (IngredientRow row : ingredients) {
            if (!filter.isEmpty() && !matches(row, filter)) {
                continue;
            }
            int slot = AlchemyRules.addIngredientSlot(slots, row.record());
            TextButton button = new TextButton(row.label() + (row.count() > 1 ? " x" + row.count() : ""), skin);
            button.setDisabled(slot < 0);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    // OpenMW alchemywindow.cpp:398-410 @ f4bec41 (onSelectedItem).
                    if (setIngredient(slot, row.record(), row.count())) {
                        rebuildIngredientList();
                    }
                }
            });
            ingredientRows.add(button).fillX().padBottom(2f).row();
        }
        window.pack();
    }

    private boolean matches(IngredientRow row, String filterLower) {
        if (!filterByEffect) {
            return row.label().toLowerCase(java.util.Locale.ROOT).contains(filterLower);
        }
        for (int effectId : AlchemyRules.revealedEffectIds(row.record(), alchemySkill)) {
            String name = SpellMakingRules.displayName(MagicRules.mgefAt(byIndex, effectId))
                .toLowerCase(java.util.Locale.ROOT);
            if (name.contains(filterLower)) {
                return true;
            }
        }
        return false;
    }

    // OpenMW alchemywindow.cpp:412-491 @ f4bec41 (update): suggested name,
    // slots and the known/unknown effect preview.
    private void refreshPreview() {
        List<AlchemyRules.EffectKey> shared = AlchemyRules.listEffects(slots);
        AlchemyRules.Brew brew = AlchemyRules.computeBrew(slots, tools, alchemySkill, intelligence, luck, byIndex);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < brew.effects().size(); i++) {
            EsmEffect line = brew.effects().get(i);
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, line.effectId);
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(SpellMakingRules.displayName(mgef));
            if (SpellMakingRules.showMagnitude(mgef)) {
                text.append(' ').append(line.magnMin);
                if (line.magnMax != line.magnMin) {
                    text.append('-').append(line.magnMax);
                }
            }
            if (SpellMakingRules.showDuration(mgef, false)) {
                text.append(" for ").append(line.duration).append("s");
            }
            if (!AlchemyRules.knownEffect(i, alchemySkill)) {
                text.append(" (?)");
            }
        }
        previewLabel.setText(text.length() == 0 ? "(no effects)" : text.toString());
        // alchemywindow.cpp:414-419 @ f4bec41 (update): a changed suggestion
        // overwrites the name edit, even over typed text.
        String suggested = AlchemyRules.suggestPotionName(shared,
            effectId -> SpellMakingRules.displayName(MagicRules.mgefAt(byIndex, effectId)));
        if (!suggested.equals(lastSuggested)) {
            nameEdit.setText(suggested);
            lastSuggested = suggested;
        }
        AlchemyRules.Result ready = AlchemyRules.readyStatus(slots, tools, nameEdit.getText(), shared);
        int maxBrew = AlchemyRules.countPotionsToBrew(ready, slotCounts);
        if (maxBrew > 0 && brewCount > maxBrew) {
            brewCount = maxBrew;
            countLabel.setText("" + brewCount);
        }
    }

    private TextButton stepButton(String caption, int delta) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW alchemywindow.cpp:532-548 @ f4bec41 (increase/decrease triggered).
                brewCount = Math.max(1, brewCount + delta);
                countLabel.setText("" + brewCount);
            }
        });
        return button;
    }

    private TextButton slotButton(String caption, Runnable action) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    // OpenMW alchemywindow.cpp:120-170 @ f4bec41 (onCreateButtonClicked/createPotions).
    private void onCreateClicked() {
        List<AlchemyRules.EffectKey> shared = AlchemyRules.listEffects(slots);
        AlchemyRules.Result ready = AlchemyRules.readyStatus(slots, tools, nameEdit.getText(), shared);
        switch (ready) {
            case NO_MORTAR_AND_PESTLE -> statusLabel.setText("You need a mortar and pestle");
            case LESS_THAN_TWO_INGREDIENTS -> statusLabel.setText("Select at least two ingredients");
            case NO_NAME -> statusLabel.setText("Your potion must have a name");
            case NO_EFFECTS -> {
                statusLabel.setText("These ingredients make no potion");
                // alchemy.cpp:548-549 @ f4bec41: NO_EFFECTS still spends
                // one ingredient set; the app consumes it via onCreate.
                if (listener != null) {
                    listener.onCreate(nameEdit.getText(), List.of(), 1, 0);
                }
            }
            case RANDOM_FAILURE -> statusLabel.setText("The potion failed");
            case SUCCESS -> {
                AlchemyRules.Brew brew = AlchemyRules.computeBrew(slots, tools, alchemySkill, intelligence, luck, byIndex);
                int toBrew = Math.min(AlchemyRules.countPotionsToBrew(ready, slotCounts), brewCount);
                statusLabel.setText("");
                if (listener != null) {
                    listener.onCreate(nameEdit.getText(), new ArrayList<>(brew.effects()), toBrew, brew.value());
                }
            }
        }
    }

    /**
     * Drops spent ingredient units and purges emptied slots.
     * OpenMW alchemywindow.cpp:159-170 @ f4bec41 (createPotions): after a
     * create, slots whose ingredient ran out are removed and the
     * window updates. Every attempt spends its ingredients (success or
     * fail), so the integrator passes the attempt count; success rolls
     * stay with the integrator.
     */
    public void afterBrew(int consumedCount) {
        if (consumedCount <= 0) {
            return;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (slots.get(i) != null) {
                int left = slotCounts.get(i) - consumedCount;
                if (left <= 0) {
                    slots.set(i, null);
                    slotCounts.set(i, 0);
                } else {
                    slotCounts.set(i, left);
                }
            }
        }
        refreshSlots();
        rebuildIngredientList();
        refreshPreview();
    }

    /** Enter creates (alchemywindow.cpp:107-113 @ f4bec41, onAccept). */
    public void acceptFromNameField() {
        onCreateClicked();
    }

    private static String displayName(EsmObject obj) {
        return obj.name == null || obj.name.isEmpty() ? obj.id : obj.name;
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
