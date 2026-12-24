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
 * Two-button soul-gem prompt (OpenMW SoulgemDialog): using a
 * filled soul gem asks Recharge or Make Enchantment. The
 * choice returns through the in-file listener; the integrator
 * pops this screen and pushes the chosen service screen with
 * the gem. It is a plain UiScreen with two buttons, confirmed
 * through the in-file listener (no shared modal dialog).
 */
public final class SoulGemScreen extends UiScreen {
    public interface Listener {
        /** Recharge button: push the recharge screen with the gem. */
        void onRechargeChosen();

        /** Make Enchantment button: push the enchanting screen with the gem. */
        void onEnchantChosen();

        /** Close without choosing: pop this screen. */
        void onCloseRequest();
    }

    private final Skin skin;
    private final Table window;
    private final Label gemLabel;
    private Listener listener;
    private String gemName = "";

    public SoulGemScreen(Skin skin, Drawable background, Drawable divider) {
        super("soulgem", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        gemLabel = new Label("", skin);

        TextButton recharge = new TextButton("Recharge", skin);
        recharge.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // soulgemdialog.cpp:21-32 @ f4bec41 (onButtonPressed, index 0).
                if (listener != null) {
                    listener.onRechargeChosen();
                }
            }
        });
        TextButton enchant = new TextButton("Make Enchantment", skin);
        enchant.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // soulgemdialog.cpp:21-32 @ f4bec41 (onButtonPressed, index 1).
                if (listener != null) {
                    listener.onEnchantChosen();
                }
            }
        });
        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        Table buttons = new Table(skin);
        buttons.add(recharge).padRight(6f);
        buttons.add(enchant).padRight(6f);
        buttons.add(cancel);

        window.add(new Label("Soul Gem", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(gemLabel).align(Align.center).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Shows the prompt for one gem (soulgemdialog.cpp:11-19 @ f4bec41, show). */
    public void show(String displayName) {
        gemName = displayName == null ? "" : displayName;
        gemLabel.setText(gemName.isEmpty() ? "What do you want to do with this soul gem?"
            : gemName + " - what stage of its use do you want?");
        window.pack();
        onEnter();
    }

    public String gemName() {
        return gemName;
    }

    public void onResize(float stageWidth, float stageHeight) {
        window.pack();
        window.setPosition(stageWidth * 0.5f - window.getWidth() * 0.5f,
            stageHeight * 0.5f - window.getHeight() * 0.5f, Align.bottomLeft);
    }
}
