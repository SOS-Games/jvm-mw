package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import io.github.jvmmw.esm.TrainingRules;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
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
 * Training window (OpenMW TrainingWindow): the trainer's best
 * three skills with prices from TrainingRules through the
 * injected barter offer. Choosing one checks the refusal order
 * in TrainingRules, then enters the training state (options
 * hidden, progress shown, exits vetoed) while the integrator
 * runs its two-hour timer; finishTraining ends it.
 */
public final class TrainingScreen extends UiScreen {
    public interface Listener {
        /** Close was clicked: pop this screen. */
        void onCloseRequest();

        /** Training accepted for this skill at this offered price; start the 2h advance. */
        void onTrainSelected(int skillIndex, int price);

        /** The 2h advance finished; the integrator applies the level-up bookkeeping. */
        void onTrainingFinished();
    }

    /** One trainer option snapshot. */
    public record TrainingOption(int skillIndex, String skillName, float trainerValue, float playerBase,
                                 float governingAttributeModified) {
    }

    private final Skin skin;
    private final Table window;
    private final Table optionsBox;
    private final Table progressBox;
    private final Label progressLabel;
    private final Label goldLabel;
    private final Label statusLabel;

    private Listener listener;
    private IntUnaryOperator barterOffer = base -> base;
    /** Live training GMSTs (null: vanilla values). */
    public io.github.jvmmw.esm.TrainingRules.Gmsts gmsts;
    private List<TrainingOption> options = new ArrayList<>();
    private int playerGold;
    private boolean training;

    public TrainingScreen(Skin skin, Drawable background, Drawable divider) {
        super("training", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        optionsBox = new Table(skin);
        progressBox = new Table(skin);
        progressLabel = new Label("Training...", skin);
        goldLabel = new Label("", skin);
        statusLabel = new Label("", skin);

        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW trainingwindow.cpp:158-161 @ f4bec41 (onCancelButtonClicked).
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        progressBox.add(progressLabel).align(Align.center);
        progressBox.setVisible(false);

        window.add(new Label("Training", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(optionsBox).padBottom(8f).row();
        window.add(progressBox).padBottom(8f).row();
        window.add(goldLabel).align(Align.center).padBottom(4f).row();
        window.add(statusLabel).align(Align.center).padBottom(6f).row();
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

    /** Exits are blocked while training runs (trainingwindow.cpp:244-247 @ f4bec41, exit). */
    @Override
    public boolean canExit() {
        return !training;
    }

    public boolean isTraining() {
        return training;
    }

    /**
     * Opens training. OpenMW trainingwindow.cpp:61-151 @ f4bec41 (setPtr):
     * the caller passes the trainer's best three (built with
     * TrainingRules.bestSkills) and the player's gold.
     */
    public void open(List<TrainingOption> trainerOptions, int gold) {
        options = trainerOptions == null ? new ArrayList<>() : new ArrayList<>(trainerOptions);
        playerGold = gold;
        training = false;
        statusLabel.setText("");
        rebuild();
        onEnter();
    }

    /** Refreshes prices and gold after the integrator moves gold. */
    public void setPlayerGold(int gold) {
        playerGold = gold;
        rebuild();
    }

    private int priceOf(TrainingOption option) {
        return barterOffer.applyAsInt(TrainingRules.displayPrice(gmsts, option.playerBase()));
    }

    // OpenMW trainingwindow.cpp:61-151 @ f4bec41 (setPtr labels) + :163-211 (onTrainingSelected).
    private void rebuild() {
        optionsBox.clear();
        optionsBox.setVisible(!training);
        progressBox.setVisible(training);
        goldLabel.setText("Gold: " + playerGold);
        if (training) {
            window.pack();
            return;
        }
        if (options.isEmpty()) {
            optionsBox.add(new Label("No training available", skin)).align(Align.left).row();
        } else {
            for (TrainingOption option : options) {
                int price = priceOf(option);
                TextButton button = new TextButton(option.skillName() + "  - " + price, skin);
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        onOptionClicked(option, price);
                    }
                });
                optionsBox.add(button).fillX().padBottom(2f).row();
            }
        }
        window.pack();
    }

    private void onOptionClicked(TrainingOption option, int displayedPrice) {
        // onTrainingSelected (:172-174) recomputes the price without
        // the display floor, then runs it through the barter offer.
        int offeredPrice = barterOffer.applyAsInt(TrainingRules.basePrice(gmsts, option.playerBase()));
        TrainingRules.Refusal refusal = TrainingRules.refusal(offeredPrice, playerGold, option.trainerValue(),
            option.playerBase(), option.governingAttributeModified());
        switch (refusal) {
            // NO_GOLD returns silently in OpenMW (:163-168).
            case NO_GOLD -> {
            }
            case TRAINER_NOT_BETTER -> statusLabel.setText("This trainer cannot teach you anything more");
            case AT_GOVERNING_ATTRIBUTE -> statusLabel.setText("One of your governing attributes is too low");
            case OK -> {
                statusLabel.setText("");
                training = true;
                progressLabel.setText("Training " + option.skillName() + "...");
                rebuild();
                if (listener != null) {
                    listener.onTrainSelected(option.skillIndex(), offeredPrice);
                }
            }
        }
    }

    /** Progress text while the integrator's timer runs (trainingwindow.cpp:213-216 @ f4bec41). */
    public void setProgress(float fraction) {
        progressLabel.setText("Training... " + (int) (fraction * 100f) + "%");
    }

    /** Ends the training state (trainingwindow.cpp:218-229 @ f4bec41, onTrainingFinished). */
    public void finishTraining() {
        if (!training) {
            return;
        }
        training = false;
        rebuild();
        if (listener != null) {
            listener.onTrainingFinished();
        }
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
