package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Persuasion dialog: Admire, Intimidate, Taunt, the three Bribe
 * amounts, and Cancel. Bribe buttons are enabled by the player's
 * gold, shown in the gold caption. Choosing an action only reports
 * it through the listener; the persuade rolls, disposition deltas
 * and gold costs stay with the integrator, as OpenMW keeps them in
 * the DialogueManager behind this dialog.
 *
 * <p>Port of PersuasionDialog from OpenMW dialogue.cpp @ f4bec41
 * (ctor :49-95, adjustAction :97-103, onCancel :105-108,
 * onPersuade :110-130, onOpen :132-170). The gamepad focus list
 * (:151-167, :177-200) is not ported as a list; gamepad input
 * reaches this screen through the shared keyboard-navigation
 * path (GamepadNav -> UiStack).
 */
public final class PersuasionScreen extends UiScreen {
    /** OpenMW MechanicsManager::PersuasionType (dialogue.cpp:110-124). */
    public enum Action {
        ADMIRE,
        INTIMIDATE,
        TAUNT,
        BRIBE_10,
        BRIBE_100,
        BRIBE_1000
    }

    public interface Listener {
        /** An action button was clicked: report the type, hide. */
        void onPersuade(Action action);

        /** The Cancel button was clicked: hide without reporting. */
        void onCancel();
    }

    private final Table window;
    private final Label goldLabel;
    private final TextButton bribe10;
    private final TextButton bribe100;
    private final TextButton bribe1000;
    private Listener listener;
    private String goldCaption = "Gold";
    private int playerGold;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public PersuasionScreen(Skin skin, Drawable background, Drawable divider) {
        this(skin, background, divider, 16);
    }

    /**
     * @param fontSize Settings::gui().mFontSize stand-in; action
     *                 rows are fontSize+2 high (dialogue.cpp:99)
     */
    public PersuasionScreen(Skin skin, Drawable background, Drawable divider, int fontSize) {
        super("persuasion", new Group());
        window = new Table(skin);
        window.setBackground(background);
        goldLabel = new Label("", skin);

        // OpenMW dialogue.cpp:65-72 @ f4bec41: rows start at
        // totalHeight 3, each fontSize+2 high, plus 3 at the end.
        int lineHeight = fontSize + 2;
        Table actions = new Table(skin);
        actions.add(actionButton("Admire", skin, Action.ADMIRE)).fillX().height(lineHeight).row();
        actions.add(actionButton("Intimidate", skin, Action.INTIMIDATE)).fillX().height(lineHeight).row();
        actions.add(actionButton("Taunt", skin, Action.TAUNT)).fillX().height(lineHeight).row();
        bribe10 = actionButton("Bribe 10", skin, Action.BRIBE_10);
        bribe100 = actionButton("Bribe 100", skin, Action.BRIBE_100);
        bribe1000 = actionButton("Bribe 1000", skin, Action.BRIBE_1000);
        actions.add(bribe10).fillX().height(lineHeight).row();
        actions.add(bribe100).fillX().height(lineHeight).row();
        actions.add(bribe1000).fillX().height(lineHeight).row();

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onCancelClicked();
            }
        });

        window.add(goldLabel).align(Align.left).expandX().padBottom(6f).row();
        window.add(actions).fillX().padBottom(6f).row();
        window.add(cancel).fillX().height(lineHeight);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Hide this dialog without reporting (embedded use). */
    public void hide() {
        root().setVisible(false);
    }

    /** Show this dialog (embedded use); gold enables are re-applied. */
    public void showDialog() {
        applyGold();
        root().setVisible(true);
    }

    /** The sGold GMST caption prefix (integrator-supplied string). */
    public void setGoldCaption(String goldCaption) {
        this.goldCaption = goldCaption == null ? "Gold" : goldCaption;
        applyGold();
    }

    /** Player gold for the bribe enables and caption. */
    public void setGold(int gold) {
        playerGold = gold;
        applyGold();
    }

    /** Show {@code gold} and open (standalone pushed use). */
    public void show(int gold) {
        setGold(gold);
        root().setVisible(true);
    }

    @Override
    public void onEnter() {
        applyGold();
    }

    // OpenMW dialogue.cpp:132-149 @ f4bec41 (onOpen, minus the
    // controller focus list). The layout widens when the gold
    // caption outgrows its slot; the packed Table is the Java form
    // of that widening, so growing the label grows the window.
    private void applyGold() {
        bribe10.setDisabled(playerGold < 10);
        bribe100.setDisabled(playerGold < 100);
        bribe1000.setDisabled(playerGold < 1000);
        goldLabel.setText(goldCaption + ": " + playerGold);
        window.pack();
        recenter();
    }

    private void recenter() {
        var stage = ((Group) root()).getStage();
        if (stage != null) {
            onResize(stage.getWidth(), stage.getHeight());
        }
    }

    private TextButton actionButton(String text, Skin skin, Action action) {
        TextButton button = new TextButton(text, skin);
        button.getLabel().setAlignment(Align.left);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                onPersuadeClicked(action);
            }
        });
        return button;
    }

    // OpenMW dialogue.cpp:105-108 @ f4bec41 (onCancel).
    private void onCancelClicked() {
        hide();
        if (listener != null) {
            listener.onCancel();
        }
    }

    // OpenMW dialogue.cpp:110-130 @ f4bec41 (onPersuade). OpenMW
    // calls DialogueManager::persuade here; Java only reports the
    // chosen type, the rolls stay integrator-side.
    private void onPersuadeClicked(Action action) {
        hide();
        if (listener != null) {
            listener.onPersuade(action);
        }
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
