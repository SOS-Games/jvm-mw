package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Spellmaking window (OpenMW SpellCreationDialog): name edit,
 * magicka cost, success chance, price and player gold over the
 * shared EffectEditorWidget. Cost and price come from
 * SpellMakingRules; the barter offer is injected (identity until
 * the integrator binds BarterRules.buyPrice). Buying reports the
 * name, lines and offered price to the listener, which moves
 * gold, inserts the spell record and teaches it.
 */
public final class SpellCreationScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Buy accepted: create a spell named name from effects at price. */
        void onBuy(String name, List<EsmEffect> effects, int price);
    }

    private final Skin skin;
    private final Table window;
    private final EffectEditorWidget editor;
    private final TextField nameEdit;
    private final Label costLabel;
    private final Label chanceLabel;
    private final Label priceLabel;
    private final Label goldLabel;
    private final Label statusLabel;

    private Listener listener;

    /** Editor TargetSkill/TargetAttribute pick forwarding (app-owned picker). */
    public interface EffectPickListener {
        void onSkillPick(int effectId);

        void onAttributePick(int effectId);
    }

    private EffectPickListener effectPickListener;
    private IntUnaryOperator barterOffer = base -> base;
    private EsmMagicEffect[] byIndex;
    /** Live spellmaking GMSTs (null: vanilla values). */
    public io.github.jvmmw.esm.SpellMakingRules.Gmsts gmsts;
    private int playerGold;
    private int[] schoolSkills = new int[6];
    private float willpower;
    private float luck;
    private List<EsmEffect> effects = new ArrayList<>();
    private String pendingStatus = "";

    public SpellCreationScreen(Skin skin, Drawable background, Drawable divider) {
        super("spellcreation", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        editor = new EffectEditorWidget(skin, background);
        editor.setListener(new EffectEditorWidget.Listener() {
            @Override
            public void onEffectsChanged(List<EsmEffect> changed) {
                effects = changed;
                refreshLabels();
            }

            @Override
            public void onSkillPickRequested(int effectId) {
                if (effectPickListener != null) {
                    effectPickListener.onSkillPick(effectId);
                } else {
                    statusLabel.setText("Choose a skill for this effect");
                }
            }

            @Override
            public void onAttributePickRequested(int effectId) {
                if (effectPickListener != null) {
                    effectPickListener.onAttributePick(effectId);
                } else {
                    statusLabel.setText("Choose an attribute for this effect");
                }
            }

            @Override
            public void onAddRefused(String tag) {
                statusLabel.setText(switch (tag) {
                    case "limit" -> "Maximum 8 effects";
                    case "duplicate" -> "Effect already added";
                    default -> "Effect cannot be used here";
                });
            }
        });
        nameEdit = new TextField("", skin);
        costLabel = new Label("0", skin);
        chanceLabel = new Label("0", skin);
        priceLabel = new Label("0", skin);
        goldLabel = new Label("0", skin);
        statusLabel = new Label("", skin);

        TextButton buy = new TextButton("Buy", skin);
        buy.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onBuyClicked();
            }
        });
        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW spellcreationdialog.cpp:620-623 @ f4bec41 (onCancelButtonClicked).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        Table info = new Table(skin);
        info.add(new Label("Magicka cost:", skin)).align(Align.right);
        info.add(costLabel).padLeft(6f).row();
        info.add(new Label("Success chance:", skin)).align(Align.right);
        info.add(chanceLabel).padLeft(6f).row();
        info.add(new Label("Price:", skin)).align(Align.right);
        info.add(priceLabel).padLeft(6f).row();
        info.add(new Label("Your gold:", skin)).align(Align.right);
        info.add(goldLabel).padLeft(6f);

        Table buttons = new Table(skin);
        buttons.add(buy).padRight(6f);
        buttons.add(cancel);

        window.add(new Label("Spell Making", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(editor).padBottom(8f).row();
        window.add(new Label("Name:", skin)).align(Align.left).row();
        window.add(nameEdit).width(320f).padBottom(6f).row();
        window.add(info).padBottom(6f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setEffectPickListener(EffectPickListener effectPickListener) {
        this.effectPickListener = effectPickListener;
    }

    /** Injects the barter offer (BarterRules.buyPrice binding). */
    public void setBarterOffer(IntUnaryOperator offer) {
        barterOffer = offer == null ? base -> base : offer;
        refreshLabels();
    }

    /** The shared editor, for skill/attribute pick completion. */
    public EffectEditorWidget editor() {
        return editor;
    }

    /**
     * Opens spellmaking. OpenMW spellcreationdialog.cpp:605-618 @ f4bec41
     * (setPtr) plus :682-686 (onOpen): known effects from the
     * player's spells, gold label filled, name field focused.
     */
    public void open(List<EsmSpell> knownSpells, EsmMagicEffect[] magicEffects, int gold,
                     int[] casterSchoolSkills, float casterWillpower, float casterLuck) {
        byIndex = magicEffects;
        playerGold = gold;
        schoolSkills = casterSchoolSkills == null ? new int[6] : casterSchoolSkills.clone();
        willpower = casterWillpower;
        luck = casterLuck;
        nameEdit.setText("");
        statusLabel.setText("");
        editor.startEditing(SpellMakingRules.MODE_SPELLMAKING,
            SpellMakingRules.knownEffects(knownSpells, byIndex, SpellMakingRules.MODE_SPELLMAKING), byIndex);
        refreshLabels();
        onEnter();
    }

    /** Refreshes the gold label after the integrator moves gold. */
    public void setPlayerGold(int gold) {
        playerGold = gold;
        goldLabel.setText("" + gold);
    }

    // OpenMW spellcreationdialog.cpp:694-735 @ f4bec41 (notifyEffectsChanged).
    private void refreshLabels() {
        goldLabel.setText("" + playerGold);
        if (effects.isEmpty()) {
            costLabel.setText("0");
            priceLabel.setText("0");
            chanceLabel.setText("0");
            return;
        }
        int cost = SpellMakingRules.spellCost(effects, byIndex);
        costLabel.setText("" + cost);
        priceLabel.setText("" + currentPrice());
        chanceLabel.setText("" + successChance());
    }

    private int currentPrice() {
        return barterOffer.applyAsInt(SpellMakingRules.price(gmsts, effects, byIndex));
    }

    private int successChance() {
        EsmSpell draft = new EsmSpell();
        draft.type = EsmSpell.TYPE_SPELL;
        draft.effects.addAll(effects);
        double chance = MagicRules.baseCastChance(draft, byIndex, schoolSkills, willpower, luck);
        return Math.min(100, (int) chance);
    }

    // OpenMW spellcreationdialog.cpp:625-672 @ f4bec41 (onBuyButtonClicked);
    // refusals show on the status label instead of a message box.
    private void onBuyClicked() {
        int price = currentPrice();
        SpellMakingRules.BuyRefusal refusal = SpellMakingRules.validateBuy(
            effects.size(), nameEdit.getText(), SpellMakingRules.spellCost(effects, byIndex), price, playerGold);
        switch (refusal) {
            case NO_EFFECTS -> statusLabel.setText("You must add at least one effect");
            case NO_NAME -> statusLabel.setText("Your spell must have a name");
            case ZERO_COST -> statusLabel.setText("Your spell must have a magicka cost");
            case NO_GOLD -> statusLabel.setText("You don't have enough gold");
            case OK -> {
                statusLabel.setText("");
                if (listener != null) {
                    listener.onBuy(nameEdit.getText(), new ArrayList<>(effects), price);
                }
            }
        }
    }

    /** Enter in the name edit buys (spellcreationdialog.cpp:674-679 @ f4bec41, onAccept). */
    public void acceptFromNameField() {
        onBuyClicked();
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
