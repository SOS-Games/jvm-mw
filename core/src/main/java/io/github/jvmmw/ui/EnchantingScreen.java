package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.EnchantingRules;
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
 * Enchanting window (OpenMW EnchantingDialog): item and soul-gem
 * slots, name edit, enchant points against the item maximum,
 * gem charge, cast cost and (self-enchant mode) success chance
 * or (NPC mode) price, over the shared EffectEditorWidget in
 * Enchanting mode. Slot picks go to the listener; points,
 * chance, price and validation come from EnchantingRules, with
 * the barter offer injected. The listener creates the
 * enchantment, consumes the gem and item, and moves gold.
 */
public final class EnchantingScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Open the item picker (OnlyEnchantable) for the item slot. */
        void onPickItemRequest();

        /** Open the soul-gem picker (OnlyChargedSoulstones) for the gem slot. */
        void onPickSoulRequest();

        /** Buy/create accepted with the offered price (NPC mode price, else 0). */
        void onBuyCreate(String name, List<EsmEffect> effects, int castStyle, int price);
    }

    private final Skin skin;
    private final Table window;
    private final EffectEditorWidget editor;
    private final TextButton itemSlot;
    private final TextButton soulSlot;
    private final TextButton typeButton;
    private final TextButton buyButton;
    private final TextField nameEdit;
    private final Label pointsLabel;
    private final Label chargeLabel;
    private final Label castCostLabel;
    private final Label chanceLabel;
    private final Label priceLabel;
    private final Label goldLabel;
    private final Label statusLabel;
    private final Table chanceRow;
    private final Table priceRow;

    private Listener listener;

    /** Editor TargetSkill/TargetAttribute pick forwarding (app-owned picker). */
    public interface EffectPickListener {
        void onSkillPick(int effectId);

        void onAttributePick(int effectId);
    }

    private EffectPickListener effectPickListener;
    private IntUnaryOperator barterOffer = base -> base;
    private EsmMagicEffect[] byIndex;
    private boolean npcMode;
    private boolean showEnchantChance = true;
    private int playerGold;
    private int castStyle = EsmEnchantment.CAST_ONCE;
    private List<EsmEffect> effects = new ArrayList<>();
    private boolean itemPresent;
    private String itemName = "";
    private int itemKind = EnchantingRules.KIND_NONE;
    private int weaponClass = EnchantingRules.WEAPON_OTHER;
    private int itemEnchantPoints;
    private boolean gemPresent;
    private String gemName = "";
    private int gemSoulValue;
    private float enchantingSkill;
    private float intelligence;
    private float luck;
    private float fatigueTerm = 1f;
    private float projectilesSetting;
    private int ownedItemCount = 1;

    public EnchantingScreen(Skin skin, Drawable background, Drawable divider) {
        super("enchanting", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        editor = new EffectEditorWidget(skin, background);
        editor.setListener(new EffectEditorWidget.Listener() {
            @Override
            public void onEffectsChanged(List<EsmEffect> changed) {
                effects = changed;
                // enchantingdialog.cpp:282-287 @ f4bec41 (notifyEffectsChanged):
                // constant effect forces every line to self range.
                editor.setConstantEffect(castStyle == EsmEnchantment.CONSTANT_EFFECT);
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
        itemSlot = slotButton("Item: (none)", () -> {
            // enchantingdialog.cpp:206-222 @ f4bec41 (onSelectItem): a filled
            // slot clears, an empty one opens the picker.
            if (itemPresent) {
                clearItem();
            } else if (listener != null) {
                listener.onPickItemRequest();
            }
        });
        soulSlot = slotButton("Soul gem: (none)", () -> {
            // enchantingdialog.cpp:260-280 @ f4bec41 (onSelectSoul): same shape,
            // and clearing also re-cycles the cast style.
            if (gemPresent) {
                clearSoulGem();
                cycleCastStyle();
            } else if (listener != null) {
                listener.onPickSoulRequest();
            }
        });
        typeButton = new TextButton(castStyleName(castStyle), skin);
        typeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW enchantingdialog.cpp:289-294 @ f4bec41 (onTypeButtonClicked).
                cycleCastStyle();
            }
        });
        nameEdit = new TextField("", skin);
        pointsLabel = new Label("0/0", skin);
        chargeLabel = new Label("0", skin);
        castCostLabel = new Label("0", skin);
        chanceLabel = new Label("0", skin);
        priceLabel = new Label("0", skin);
        goldLabel = new Label("0", skin);
        statusLabel = new Label("", skin);
        chanceRow = labelRow("Chance:", chanceLabel);
        priceRow = labelRow("Price:", priceLabel);

        buyButton = new TextButton("Buy", skin);
        TextButton buy = buyButton;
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
                // OpenMW enchantingdialog.cpp:201-204 @ f4bec41 (onCancelButtonClicked).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });
        Table buttons = new Table(skin);
        buttons.add(buy).padRight(6f);
        buttons.add(cancel);

        Table slots = new Table(skin);
        slots.add(itemSlot).padRight(6f);
        slots.add(soulSlot).row();
        slots.add(typeButton).padTop(4f);

        Table info = new Table(skin);
        info.add(labelRow("Enchant points:", pointsLabel)).row();
        info.add(labelRow("Gem charge:", chargeLabel)).row();
        info.add(labelRow("Cast cost:", castCostLabel)).row();
        info.add(chanceRow).row();
        info.add(priceRow).row();
        info.add(labelRow("Your gold:", goldLabel));

        window.add(new Label("Enchant Item", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(slots).align(Align.center).padBottom(6f).row();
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
     * Opens enchanting. OpenMW enchantingdialog.cpp:149-184 @ f4bec41
     * (setPtr): an NPC enchanter shows price and hides chance;
     * self-enchanting at an altar shows chance only.
     */
    public void open(boolean npcMode, List<EsmSpell> knownSpells, EsmMagicEffect[] magicEffects, int gold,
                     float skill, float casterIntelligence, float casterLuck, float casterFatigueTerm) {
        this.npcMode = npcMode;
        byIndex = magicEffects;
        playerGold = gold;
        enchantingSkill = skill;
        intelligence = casterIntelligence;
        luck = casterLuck;
        fatigueTerm = casterFatigueTerm;
        nameEdit.setText("");
        statusLabel.setText("");
        clearItem();
        clearSoulGem();
        castStyle = EsmEnchantment.CAST_ONCE;
        typeButton.setText(castStyleName(castStyle));
        editor.setConstantEffect(false);
        editor.startEditing(SpellMakingRules.MODE_ENCHANTING,
            SpellMakingRules.knownEffects(knownSpells, byIndex, SpellMakingRules.MODE_ENCHANTING), byIndex);
        // enchantingdialog.cpp:156-179 @ f4bec41 (setPtr): NPC mode shows the
        // price and hides chance; self-enchanting shows chance only
        // when the show-enchant-chance setting allows it.
        buyButton.setText(npcMode ? "Buy" : "Create");
        chanceRow.setVisible(!npcMode && showEnchantChance);
        priceRow.setVisible(npcMode);
        window.pack();
        refreshLabels();
        onEnter();
    }

    /** The show-enchant-chance setting for self-enchant mode (enchantingdialog.cpp:174 @ f4bec41). */
    public void setShowEnchantChance(boolean show) {
        showEnchantChance = show;
    }

    // enchantingdialog.cpp:230 @ f4bec41,289-294: nextCastStyle plus the
    // constant-effect sync updateLabels performs (:121-146).
    private void cycleCastStyle() {
        int charge = EnchantingRules.gemCharge(gemPresent, gemSoulValue);
        castStyle = EnchantingRules.nextCastStyle(castStyle, itemKind, weaponClass,
            EnchantingRules.powerfulSoul(charge));
        editor.setConstantEffect(castStyle == EsmEnchantment.CONSTANT_EFFECT);
        typeButton.setText(castStyleName(castStyle));
        refreshLabels();
    }

    /** Fills the item slot (enchantingdialog.cpp:93-110 @ f4bec41, setItem). */
    public void setItem(String displayName, int kind, int enchantWeaponClass, int enchantPoints) {
        itemPresent = true;
        itemName = displayName == null ? "" : displayName;
        itemKind = kind;
        weaponClass = enchantWeaponClass;
        itemEnchantPoints = enchantPoints;
        itemSlot.setText("Item: " + (itemName.isEmpty() ? "(unnamed)" : itemName));
        if (!itemName.isEmpty()) {
            nameEdit.setText(itemName);
        }
        // onItemSelected (:230) advances the cast style for the new item.
        cycleCastStyle();
    }

    public void clearItem() {
        itemPresent = false;
        itemName = "";
        itemKind = EnchantingRules.KIND_NONE;
        itemEnchantPoints = 0;
        itemSlot.setText("Item: (none)");
        refreshLabels();
    }

    /** Fills the soul-gem slot (enchantingdialog.cpp:76-91 @ f4bec41, setSoulGem). */
    public void setSoulGem(String displayName, int soulValue) {
        // onSoulSelected (:239-248) refuses a gem with no soul.
        if (soulValue <= 0) {
            statusLabel.setText("That gem holds no soul");
            return;
        }
        gemPresent = true;
        gemName = displayName == null ? "" : displayName;
        gemSoulValue = soulValue;
        soulSlot.setText("Soul gem: " + (gemName.isEmpty() ? "(unnamed)" : gemName));
        refreshLabels();
    }

    public void clearSoulGem() {
        gemPresent = false;
        gemName = "";
        gemSoulValue = 0;
        soulSlot.setText("Soul gem: (none)");
        refreshLabels();
    }

    /** Thrown/ammo batch inputs for chance and price (enchanting.cpp:373-403 @ f4bec41). */
    public void setBatchInputs(float projectilesMultSetting, int ownedCount) {
        this.projectilesSetting = projectilesMultSetting;
        this.ownedItemCount = Math.max(1, ownedCount);
        refreshLabels();
    }

    private boolean itemIsWeapon() {
        return itemKind == EnchantingRules.KIND_WEAPON;
    }

    private float batchMultiplier(float precisePoints) {
        return EnchantingRules.typeMultiplier(projectilesSetting, weaponClass, itemIsWeapon(), precisePoints);
    }

    private int batchCount(float precisePoints, int charge) {
        return EnchantingRules.enchantItemsCount(projectilesSetting, weaponClass, itemIsWeapon(),
            precisePoints, charge, ownedItemCount);
    }

    /** Refreshes the gold label after the integrator moves gold. */
    public void setPlayerGold(int gold) {
        playerGold = gold;
        goldLabel.setText("" + gold);
    }

    // OpenMW enchantingdialog.cpp:112-147 @ f4bec41 (updateLabels).
    private void refreshLabels() {
        goldLabel.setText("" + playerGold);
        int charge = EnchantingRules.gemCharge(gemPresent, gemSoulValue);
        chargeLabel.setText("" + charge);
        int points = EnchantingRules.enchantPointsDisplay(effects, byIndex, castStyle);
        int max = EnchantingRules.maxEnchantValue(itemPresent, itemEnchantPoints);
        pointsLabel.setText(points + "/" + max);
        castCostLabel.setText("" + EnchantingRules.effectiveCastCost(effects, byIndex, castStyle,
            (int) enchantingSkill));
        float precise = EnchantingRules.enchantPoints(effects, byIndex, castStyle, true);
        int chance = EnchantingRules.enchantChance(effects, byIndex, castStyle, enchantingSkill,
            intelligence, luck, fatigueTerm, batchMultiplier(precise), batchCount(precise, charge));
        // updateLabels (:117) clamps the displayed chance to 0..100.
        chanceLabel.setText("" + Math.max(0, Math.min(100, chance)));
        priceLabel.setText("" + currentPrice());
    }

    /**
     * Unclamped self-enchant chance at the given stats (enchanting.cpp:353-371
     * @ f4bec41, getEnchantChance). The screen owns the item, gem, and batch
     * state the formula reads; the integrator supplies live player stats so
     * the create roll matches the displayed chance.
     */
    public int currentChance(float skill, float intelligence, float luck, float fatigueTerm) {
        int charge = EnchantingRules.gemCharge(gemPresent, gemSoulValue);
        float precise = EnchantingRules.enchantPoints(effects, byIndex, castStyle, true);
        return EnchantingRules.enchantChance(effects, byIndex, castStyle, skill,
            intelligence, luck, fatigueTerm, batchMultiplier(precise), batchCount(precise, charge));
    }

    private int currentPrice() {
        float precise = EnchantingRules.enchantPoints(effects, byIndex, castStyle, true);
        int charge = EnchantingRules.gemCharge(gemPresent, gemSoulValue);
        int offered = barterOffer.applyAsInt(EnchantingRules.enchantPriceOfferBase(effects, byIndex, castStyle));
        return EnchantingRules.enchantPrice(offered, batchCount(precise, charge), batchMultiplier(precise));
    }

    // OpenMW enchantingdialog.cpp:304-392 @ f4bec41 (onBuyButtonClicked).
    private void onBuyClicked() {
        int points = EnchantingRules.enchantPointsDisplay(effects, byIndex, castStyle);
        int max = EnchantingRules.maxEnchantValue(itemPresent, itemEnchantPoints);
        int price = npcMode ? currentPrice() : 0;
        EnchantingRules.BuyRefusal refusal = EnchantingRules.validateBuy(effects.size(), nameEdit.getText(),
            !gemPresent, !itemPresent, points, max, npcMode, price, playerGold);
        switch (refusal) {
            case NO_EFFECTS -> statusLabel.setText("You must add at least one effect");
            case NO_NAME -> statusLabel.setText("Your enchantment must have a name");
            case NO_SOUL_GEM -> statusLabel.setText("You need a soul gem");
            case NO_ITEM -> statusLabel.setText("You need an item to enchant");
            case POINTS_OVER_MAX -> statusLabel.setText("Too many enchant points for this item");
            case NO_GOLD -> statusLabel.setText("You don't have enough gold");
            case OK -> {
                statusLabel.setText("");
                if (listener != null) {
                    listener.onBuyCreate(nameEdit.getText(), new ArrayList<>(effects), castStyle, price);
                }
            }
        }
    }

    /** Enter in the name edit buys (enchantingdialog.cpp:296-302 @ f4bec41, onAccept). */
    public void acceptFromNameField() {
        onBuyClicked();
    }

    static String castStyleName(int style) {
        return switch (style) {
            case EsmEnchantment.WHEN_STRIKES -> "When Strikes";
            case EsmEnchantment.WHEN_USED -> "When Used";
            case EsmEnchantment.CONSTANT_EFFECT -> "Cast Constant";
            default -> EP_CAST_ONCE;
        };
    }

    private static final String EP_CAST_ONCE = "Cast Once";

    private TextButton slotButton(String text, Runnable action) {
        TextButton button = new TextButton(text, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    private Table labelRow(String caption, Label value) {
        Table row = new Table(skin);
        row.add(new Label(caption, skin)).align(Align.right);
        row.add(value).padLeft(6f);
        return row;
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
