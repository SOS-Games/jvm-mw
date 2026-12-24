package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.RepairRules;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

/**
 * Self-repair window (OpenMW Repair): a repair-tool slot with
 * its uses and quality, and the player's repairable items.
 * Clicking an item runs one RepairRules.repairAttempt with the
 * injected caster stats and roll, spends a tool use either
 * way, and reports the outcome; applying the new health and
 * the spent use to the inventory is the listener's job.
 */
public final class RepairScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Open the repair-tool picker (OnlyRepairTools) for the tool slot. */
        void onPickToolRequest();

        /** One attempt was rolled on this item; apply the result. */
        void onRepairAttempt(String itemId, RepairRules.RepairAttempt attempt, int toolUsesAfter);
    }

    /** Caster inputs for the repair roll, supplied by the integrator. */
    public interface CasterStats {
        float strength();

        float luck();

        float armorerSkill();

        float fatigueTerm();

        /** Next 0..99 roll. */
        int nextRoll0to99();
    }

    /** One repairable-item snapshot row. */
    public record RepairableRow(String itemId, String label, int health, int maxHealth) {
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final TextButton toolSlot;
    private final Label toolInfo;
    private final Label statusLabel;

    private Listener listener;
    private CasterStats stats;
    private String toolName = "";
    private int toolUses;
    private float toolQuality;
    private final List<RepairableRow> items = new ArrayList<>();

    public RepairScreen(Skin skin, Drawable background, Drawable divider) {
        super("repair", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        toolInfo = new Label("", skin);
        statusLabel = new Label("", skin);
        toolSlot = new TextButton("Repair tool: (none)", skin);
        toolSlot.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW repair.cpp:113-121 @ f4bec41 (onSelectItem).
                if (listener != null) {
                    listener.onPickToolRequest();
                }
            }
        });

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW repair.cpp:142-145 @ f4bec41 (onCancel).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        window.add(new Label("Repair", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(toolSlot).align(Align.center).padBottom(4f).row();
        window.add(toolInfo).align(Align.center).padBottom(6f).row();
        window.add(list).width(400f).height(260f).padBottom(8f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
        window.add(cancel).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setCasterStats(CasterStats casterStats) {
        stats = casterStats;
    }

    /**
     * Opens self-repair. OpenMW repair.cpp:61-75 @ f4bec41 (setPtr): the
     * tool item arrives from the integrator; the list model is
     * the caller's repairable rows.
     */
    public void open(List<RepairableRow> repairableItems) {
        items.clear();
        if (repairableItems != null) {
            items.addAll(repairableItems);
        }
        statusLabel.setText("");
        refreshTool();
        rebuild();
        onEnter();
    }

    /** Fills the tool slot (repair.cpp:77-111 @ f4bec41, updateRepairView). */
    public void setTool(String displayName, int uses, float quality) {
        toolName = displayName == null ? "" : displayName;
        toolUses = uses;
        toolQuality = quality;
        refreshTool();
        rebuild();
    }

    public void clearTool() {
        toolName = "";
        toolUses = 0;
        toolQuality = 0f;
        refreshTool();
        rebuild();
    }

    private void refreshTool() {
        boolean present = !toolName.isEmpty();
        toolSlot.setText("Repair tool: " + (present ? toolName : "(none)"));
        toolInfo.setText(present
            ? "Uses: " + toolUses + "  Quality: " + String.format(java.util.Locale.ROOT, "%.3g", toolQuality)
            : "");
    }

    // OpenMW repair.cpp:147-155 @ f4bec41 (onRepairItem) over RepairRules.
    private void rebuild() {
        rows.clear();
        if (items.isEmpty()) {
            rows.add(new Label("Nothing to repair", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < items.size(); i++) {
                RepairableRow row = items.get(i);
                int index = i;
                TextButton button = new TextButton(
                    row.label() + " (" + row.health() + "/" + row.maxHealth() + ")", skin);
                button.setDisabled(toolName.isEmpty() || !RepairRules.hasUses(toolUses));
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        onItemClicked(index);
                    }
                });
                rows.add(button).fillX().padBottom(2f).row();
            }
        }
        window.pack();
    }

    private void onItemClicked(int index) {
        if (toolName.isEmpty() || !RepairRules.hasUses(toolUses) || stats == null) {
            return;
        }
        RepairableRow row = items.get(index);
        RepairRules.RepairAttempt attempt = RepairRules.repairAttempt(stats.nextRoll0to99(), stats.strength(),
            stats.luck(), stats.armorerSkill(), stats.fatigueTerm(), toolQuality, row.health(), row.maxHealth());
        int usesAfter = RepairRules.usesAfterAttempt(toolUses);
        toolUses = usesAfter;
        items.set(index, new RepairableRow(row.itemId(), row.label(), attempt.newHealth(), row.maxHealth()));
        statusLabel.setText(attempt.success() ? "Repaired" : "Repair failed");
        refreshTool();
        rebuild();
        if (listener != null) {
            listener.onRepairAttempt(row.itemId(), attempt, usesAfter);
        }
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
