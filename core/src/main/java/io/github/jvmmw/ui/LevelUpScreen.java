package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.LevelUpRules;

/**
 * Three-coin attribute picker over {@link LevelUpRules}: toggle
 * to spend a coin, picking a fourth replaces the oldest spent,
 * multiplier previews cap at 100. The integrator applies the
 * gains ({@link LevelUpRules#appliedBases}) and levels the player.
 */
// OpenMW mwgui/levelupdialog.cpp @ f4bec41 (LevelupDialog)
public final class LevelUpScreen extends UiScreen {
    public interface Listener {
        /** OK pressed with the spent attributes, in spend order. */
        void onOk(List<Integer> spentAttributes, int[] appliedBases);
    }

    private final Skin skin;
    private final Table window;
    private final Table rows;
    private final TextButton okButton;
    private Listener listener;
    private String[] attributeNames = new String[0];
    private int[] bases = new int[0];
    private int[] multipliers = new int[0];
    private LevelUpRules.Coins coins;

    // OpenMW mwgui/levelupdialog.cpp @ f4bec41 (LevelupDialog ctor)
    public LevelUpScreen(Skin skin, Drawable background, Drawable divider) {
        super("levelup", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        rows = new Table(skin);

        okButton = new TextButton("OK", skin);
        okButton.setDisabled(true);
        okButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null && coins != null) {
                    listener.onOk(List.copyOf(coins.spent()),
                        LevelUpRules.appliedBases(bases, multipliers, coins.spent()));
                }
            }
        });

        window.add(new Label("Level Up", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(rows).padBottom(8f).row();
        window.add(okButton).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Open the picker for eight attribute bases and their multipliers. */
    // OpenMW mwgui/levelupdialog.cpp @ f4bec41 (onOpen)
    public void show(String[] names, int[] bases, int[] multipliers) {
        this.attributeNames = names;
        this.bases = bases;
        this.multipliers = multipliers;
        this.coins = new LevelUpRules.Coins(LevelUpRules.coinCount(bases));
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    private void rebuild() {
        rows.clear();
        List<TextButton> buttons = new ArrayList<>();
        for (int i = 0; i < bases.length; i++) {
            final int attribute = i;
            int shown = LevelUpRules.previewValue(bases[i], multipliers[i], coins.isSpent(i));
            String caption = attributeLine(i, shown);
            TextButton button = new TextButton(caption, skin);
            button.setDisabled(!LevelUpRules.isEnabled(bases[i]));
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    coins.toggle(attribute);
                    rebuild();
                }
            });
            buttons.add(button);
            rows.add(button).align(Align.left).fillX().row();
        }
        okButton.setDisabled(!coins.isComplete());
    }

    private String attributeLine(int attribute, int shownValue) {
        String name = attribute < attributeNames.length ? attributeNames[attribute] : "Attribute";
        String mult = "";
        if (multipliers[attribute] > 0 && LevelUpRules.isEnabled(bases[attribute])) {
            mult = " " + LevelUpRules.multiplierCaption(bases[attribute], multipliers[attribute]);
        }
        return name + ": " + shownValue + mult;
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
