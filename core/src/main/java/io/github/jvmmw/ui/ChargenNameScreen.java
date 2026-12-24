package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Chargen name entry (the first TextField screen in ui/). Enter
 * accepts like the Next button. The result goes out through
 * {@link Listener}; applying the name is integrator work.
 */
// OpenMW mwgui/charactercreation.cpp:398 @ f4bec41 (onNameDialogDone flow)
public final class ChargenNameScreen extends UiScreen {
    public interface Listener {
        /** Next pressed with the entered name (may be empty). */
        void onDone(String name);

        /** Back pressed. */
        void onBack();
    }

    private final Table window;
    private final TextField nameField;
    private Listener listener;

    // OpenMW mwgui/charactercreation.cpp @ f4bec41 (name dialog spawn)
    public ChargenNameScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-name", new Group());
        window = new Table(skin);
        window.setBackground(background);
        nameField = new TextField("", skin);

        TextButton nextButton = new TextButton("Next", skin);
        nextButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                accept();
            }
        });
        TextButton backButton = new TextButton("Back", skin);
        backButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onBack();
                }
            }
        });
        // Enter duplicates the Next button.
        nameField.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                    accept();
                    return true;
                }
                return false;
            }
        });

        Table buttons = new Table();
        buttons.add(backButton).padRight(8f);
        buttons.add(nextButton);

        window.add(new Label("Enter your name", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(8f).row();
        }
        window.add(nameField).width(260f).padBottom(10f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the field pre-filled, and focus it when on stage. */
    public void show(String initialName) {
        nameField.setText(initialName == null ? "" : initialName);
        window.pack();
        root().setVisible(true);
        if (nameField.getStage() != null) {
            nameField.getStage().setKeyboardFocus(nameField);
        }
    }

    public String enteredName() {
        return nameField.getText() == null ? "" : nameField.getText().trim();
    }

    private void accept() {
        if (listener != null) {
            listener.onDone(enteredName());
        }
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
