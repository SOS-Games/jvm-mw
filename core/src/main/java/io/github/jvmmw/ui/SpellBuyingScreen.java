package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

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
import java.util.Comparator;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Spell buying window (OpenMW SpellBuyingWindow): the
 * merchant's spell list sorted by name, each row priced by
 * SpellMakingRules.buyingPrice through the injected barter
 * offer, unaffordable rows disabled. Clicking a row buys it;
 * gold movement and teaching the spell are the listener's job.
 */
public final class SpellBuyingScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Buy this spell at this offered price. */
        void onBuySpell(String spellId, int price);
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final Label goldLabel;

    private Listener listener;
    private IntUnaryOperator barterOffer = base -> base;
    private EsmMagicEffect[] byIndex;
    /** Live spell GMSTs (null: vanilla values). */
    public io.github.jvmmw.esm.SpellMakingRules.Gmsts gmsts;
    private List<EsmSpell> spells = new ArrayList<>();
    private int playerGold;

    public SpellBuyingScreen(Skin skin, Drawable background, Drawable divider) {
        super("spellbuying", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);
        goldLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(rows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW spellbuyingwindow.cpp:200-203 @ f4bec41 (onCancelButtonClicked).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        window.add(new Label("Spells for Sale", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(400f).height(300f).padBottom(8f).row();
        window.add(goldLabel).align(Align.center).padBottom(6f).row();
        window.add(cancel).align(Align.center);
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
     * Opens the shop list. OpenMW spellbuyingwindow.cpp:103-167 @ f4bec41
     * (setPtr with offset): the caller passes the merchant's
     * spells already minus racial powers and known spells; this
     * screen sorts case-insensitively by name (:47-50).
     */
    public void open(List<EsmSpell> merchantSpells, EsmMagicEffect[] magicEffects, int gold) {
        byIndex = magicEffects;
        playerGold = gold;
        spells = merchantSpells == null ? new ArrayList<>() : new ArrayList<>(merchantSpells);
        spells.sort(Comparator.comparing(s -> s.name == null ? "" : s.name, String.CASE_INSENSITIVE_ORDER));
        rebuild();
        onEnter();
    }

    /** Refreshes prices and the gold label after the integrator moves gold. */
    public void setPlayerGold(int gold) {
        playerGold = gold;
        rebuild();
    }

    private int priceOf(EsmSpell spell) {
        int base = SpellMakingRules.buyingPrice(gmsts, MagicRules.spellCost(spell, byIndex));
        return barterOffer.applyAsInt(base);
    }

    // OpenMW spellbuyingwindow.cpp:52-86 @ f4bec41 (addSpell) + :205-212 (updateLabels).
    private void rebuild() {
        rows.clear();
        goldLabel.setText("Gold: " + playerGold);
        if (spells.isEmpty()) {
            rows.add(new Label("No spells for sale", skin)).align(Align.left).row();
        } else {
            for (EsmSpell spell : spells) {
                int price = priceOf(spell);
                String name = spell.name == null || spell.name.isEmpty() ? spell.id : spell.name;
                TextButton button = new TextButton(name + "  - " + price, skin);
                button.setDisabled(price > playerGold);
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        // OpenMW spellbuyingwindow.cpp:175-198 @ f4bec41 (onSpellButtonClick).
                        if (listener != null) {
                            listener.onBuySpell(spell.id, price);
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
