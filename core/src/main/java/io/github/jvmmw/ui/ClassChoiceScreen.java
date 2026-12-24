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

/**
 * Four-way class choice: answer the questions to generate a
 * class, pick a stock class, create a custom class, or go back.
 */
// OpenMW mwgui/class.cpp:506 @ f4bec41 (ClassChoiceDialog)
public final class ClassChoiceScreen extends UiScreen {
    public interface Listener {
        /** Generate (quiz) chosen. */
        void onGenerate();

        /** Pick a stock class chosen. */
        void onPick();

        /** Create a custom class chosen. */
        void onCreate();

        /** Back chosen. */
        void onBack();
    }

    private final Table window;
    private Listener listener;

    // OpenMW mwgui/class.cpp:506 @ f4bec41 (ClassChoiceDialog ctor)
    public ClassChoiceScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-class-choice", new Group());
        window = new Table(skin);
        window.setBackground(background);

        TextButton generateButton = choiceButton(skin, "Answer the questions", () -> {
            if (listener != null) {
                listener.onGenerate();
            }
        });
        TextButton pickButton = choiceButton(skin, "Pick a class", () -> {
            if (listener != null) {
                listener.onPick();
            }
        });
        TextButton createButton = choiceButton(skin, "Create a class", () -> {
            if (listener != null) {
                listener.onCreate();
            }
        });
        TextButton backButton = choiceButton(skin, "Back", () -> {
            if (listener != null) {
                listener.onBack();
            }
        });

        window.add(new Label("Choose a class", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(8f).row();
        }
        window.add(generateButton).align(Align.center).padBottom(6f).row();
        window.add(pickButton).align(Align.center).padBottom(6f).row();
        window.add(createButton).align(Align.center).padBottom(6f).row();
        window.add(backButton).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    private TextButton choiceButton(Skin skin, String caption, Runnable action) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the choice pane. */
    // OpenMW mwgui/charactercreation.cpp:375 @ f4bec41 (onClassChoice)
    public void show() {
        window.pack();
        root().setVisible(true);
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
