package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.RechargeRules;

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
 * Soul-gem recharge window (OpenMW Recharge): a soul-gem slot
 * showing the creature soul charge, and the player's enchanted
 * items. Clicking an item runs one RechargeRules.rechargeFromGem
 * with the injected caster stats and roll and reports the
 * result; consuming the gem afterwards is the listener's job,
 * exactly as the rules class leaves it.
 */
public final class RechargeScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Open the soul-gem picker (OnlyChargedSoulstones) for the gem slot. */
        void onPickGemRequest();

        /** One recharge was rolled on this item; apply it and spend the gem. */
        void onRechargeAttempt(String itemId, RechargeRules.RechargeAttempt attempt);
    }

    /** Caster inputs for the recharge roll, supplied by the integrator. */
    public interface CasterStats {
        float enchantSkill();

        float intelligence();

        float luck();

        float fatigueTerm();

        /** Next 0..99 roll. */
        int nextRoll0to99();
    }

    /** One enchanted-item snapshot row; charge -1 reads as full. */
    public record RechargeableRow(String itemId, String label, float charge, int maxCharge) {
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final TextButton gemSlot;
    private final Label gemInfo;
    private final Label statusLabel;

    private Listener listener;
    private CasterStats stats;
    private String gemName = "";
    private int gemSoulValue;
    private int gemCount;
    private final List<RechargeableRow> items = new ArrayList<>();

    public RechargeScreen(Skin skin, Drawable background, Drawable divider) {
        super("recharge", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        gemInfo = new Label("", skin);
        statusLabel = new Label("", skin);
        gemSlot = new TextButton("Soul gem: (none)", skin);
        gemSlot.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW recharge.cpp:107-115 @ f4bec41 (onSelectItem).
                if (listener != null) {
                    listener.onPickGemRequest();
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
                // OpenMW recharge.cpp:102-105 @ f4bec41 (onCancel).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        window.add(new Label("Recharge Item", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(gemSlot).align(Align.center).padBottom(4f).row();
        window.add(gemInfo).align(Align.center).padBottom(6f).row();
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

    /** Opens recharge with the caller's enchanted-item rows. */
    public void open(List<RechargeableRow> rechargeableItems) {
        items.clear();
        if (rechargeableItems != null) {
            items.addAll(rechargeableItems);
        }
        statusLabel.setText("");
        refreshGem();
        rebuild();
        onEnter();
    }

    /** Fills the gem slot (recharge.cpp:73-100 @ f4bec41, updateView). */
    public void setGem(String displayName, int soulValue, int count) {
        gemName = displayName == null ? "" : displayName;
        gemSoulValue = soulValue;
        gemCount = count;
        refreshGem();
        rebuild();
    }

    public void clearGem() {
        gemName = "";
        gemSoulValue = 0;
        gemCount = 0;
        refreshGem();
        rebuild();
    }

    private void refreshGem() {
        boolean present = !gemName.isEmpty();
        gemSlot.setText("Soul gem: " + (present ? gemName : "(none)"));
        gemInfo.setText(present ? "Charge: " + gemSoulValue : "");
    }

    private boolean gemReady() {
        return !gemName.isEmpty() && RechargeRules.canSpendGem(gemCount) && RechargeRules.hasSoul(gemSoulValue);
    }

    // OpenMW recharge.cpp:134-155 @ f4bec41 (onItemClicked) over RechargeRules.
    private void rebuild() {
        rows.clear();
        if (items.isEmpty()) {
            rows.add(new Label("No enchanted items", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < items.size(); i++) {
                RechargeableRow row = items.get(i);
                int index = i;
                int shown = row.charge() == -1f ? row.maxCharge() : (int) row.charge();
                TextButton button = new TextButton(row.label() + " (" + shown + "/" + row.maxCharge() + ")", skin);
                button.setDisabled(!gemReady());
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
        if (!gemReady() || stats == null) {
            return;
        }
        RechargeableRow row = items.get(index);
        // recharge.cpp:60-76 @ f4bec41: the -1 sentinel resolves to full first.
        float current = row.charge() == -1f ? row.maxCharge() : row.charge();
        RechargeRules.RechargeAttempt attempt = RechargeRules.rechargeFromGem(current, row.maxCharge(),
            gemSoulValue, stats.enchantSkill(), stats.intelligence(), stats.luck(), stats.fatigueTerm(),
            stats.nextRoll0to99());
        items.set(index, new RechargeableRow(row.itemId(), row.label(), attempt.newCharge(), row.maxCharge()));
        statusLabel.setText(attempt.success() ? "Item recharged" : "Recharge failed");
        // recharge.cpp:60-88 @ f4bec41: the gem is spent on success and failure
        // alike, so the slot empties after one attempt either way.
        clearGem();
        if (listener != null) {
            listener.onRechargeAttempt(row.itemId(), attempt);
        }
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
