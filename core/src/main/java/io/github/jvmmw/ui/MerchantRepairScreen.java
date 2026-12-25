package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.actor.MerchantRepairRules;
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
import java.util.function.IntUnaryOperator;

/**
 * Merchant repair window (OpenMW MerchantRepair): the player's
 * damaged weapons and armor, each priced by
 * MerchantRepairRules through the injected barter offer.
 * Rows at full health never show. Clicking pays and restores
 * the item to full; gold movement is the listener's job.
 */
public final class MerchantRepairScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Repair this item to full health at this offered price. */
        void onRepairItem(String itemId, int price);
    }

    /** One damaged-item snapshot row. */
    public record DamagedRow(String itemId, String label, int health, int maxHealth, int baseValue) {
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final Label goldLabel;
    private final Label statusLabel;

    private Listener listener;
    private IntUnaryOperator barterOffer = base -> base;
    private List<DamagedRow> items = new ArrayList<>();
    private int playerGold;

    public MerchantRepairScreen(Skin skin, Drawable background, Drawable divider) {
        super("merchantrepair", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        goldLabel = new Label("", skin);
        statusLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton ok = new TextButton("OK", skin);
        ok.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW merchantrepair.cpp:172-175 @ f4bec41 (onOkButtonClick).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        window.add(new Label("Merchant Repair", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(list).width(400f).height(300f).padBottom(8f).row();
        window.add(goldLabel).align(Align.center).padBottom(4f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
        window.add(ok).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Injects the barter offer (BarterRules.buyPrice binding). */
    public void setBarterOffer(IntUnaryOperator offer) {
        barterOffer = offer == null ? base -> base : offer;
        rebuild();
    }

    /**
     * Opens the repair list. OpenMW merchantrepair.cpp:40-130 @ f4bec41
     * (setPtr): only damaged items (RepairRules.isDamaged),
     * sorted by name by the caller order the rows arrive in.
     */
    public void open(List<DamagedRow> damagedItems, int gold) {
        items = new ArrayList<>();
        if (damagedItems != null) {
            for (DamagedRow row : damagedItems) {
                if (row != null && RepairRules.isDamaged(row.maxHealth(), row.health())) {
                    items.add(row);
                }
            }
        }
        // merchantrepair.cpp:93-94 @ f4bec41: stable case-insensitive sort by
        // the full caption (name, dash, price).
        items.sort(java.util.Comparator.comparing(
            row -> row.label() + "  - " + priceOf(row), String.CASE_INSENSITIVE_ORDER));
        playerGold = gold;
        statusLabel.setText("");
        rebuild();
        onEnter();
    }

    /** Refreshes prices and gold after the integrator repairs an item. */
    public void setPlayerGold(int gold) {
        playerGold = gold;
        rebuild();
    }

    private int priceOf(DamagedRow row) {
        // merchantrepair.cpp:69-83 @ f4bec41 via the model helper: a
        // row that no longer lists (full condition) prices at 0
        // instead of the damaged-only floor of 1.
        int base = MerchantRepairRules.priceFor(row.maxHealth(), row.health(), row.baseValue());
        return base <= 0 ? 0 : barterOffer.applyAsInt(base);
    }

    // OpenMW merchantrepair.cpp:40-130 @ f4bec41 (setPtr) + :147-170 (onRepairButtonClick).
    private void rebuild() {
        rows.clear();
        goldLabel.setText("Gold: " + playerGold);
        if (items.isEmpty()) {
            rows.add(new Label("Nothing needs repair", skin)).align(Align.left).row();
        } else {
            for (DamagedRow row : items) {
                int price = priceOf(row);
                TextButton button = new TextButton(
                    row.label() + " (" + row.health() + "/" + row.maxHealth() + ")  - " + price, skin);
                button.getLabel().setAlignment(Align.left);
                button.setDisabled(price > playerGold);
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        // onRepairButtonClick (:147-153) returns silently
                        // when the price beats the player's gold.
                        if (price > playerGold) {
                            return;
                        }
                        if (listener != null) {
                            listener.onRepairItem(row.itemId(), price);
                        }
                    }
                });
                rows.add(button).fillX().padBottom(2f).row();
            }
        }
        window.pack();
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
