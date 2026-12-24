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

import io.github.jvmmw.esm.CustomMarkers;

/**
 * Map-note editor with optional delete. Results go out through
 * {@link Listener}; the marker store itself stays with the
 * integrator (CustomMarkers.updateMarker/deleteMarker).
 */
// OpenMW mwgui/mapwindow.cpp @ f4bec41 (EditNoteDialog)
public final class EditNoteScreen extends UiScreen {
    public interface Listener {
        /** OK pressed with the edited note text. */
        void onOk(CustomMarkers.Marker marker, String newNote);

        /** Delete pressed. */
        void onDelete(CustomMarkers.Marker marker);

        /** Cancel pressed. */
        void onCancel();
    }

    private final Table window;
    private final TextField noteField;
    private final TextButton deleteButton;
    private Listener listener;
    private CustomMarkers.Marker marker;
    private boolean deleteShown = true;

    // OpenMW mwgui/mapwindow.cpp @ f4bec41 (EditNoteDialog ctor)
    public EditNoteScreen(Skin skin, Drawable background, Drawable divider) {
        super("edit-note", new Group());
        window = new Table(skin);
        window.setBackground(background);
        noteField = new TextField("", skin);

        TextButton okButton = new TextButton("OK", skin);
        okButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onOk(marker, noteField.getText());
                }
            }
        });
        deleteButton = new TextButton("Delete", skin);
        deleteButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onDelete(marker);
                }
            }
        });
        TextButton cancelButton = new TextButton("Cancel", skin);
        cancelButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });
        noteField.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) {
                    if (listener != null) {
                        listener.onOk(marker, noteField.getText());
                    }
                    return true;
                }
                return false;
            }
        });

        Table buttons = new Table();
        buttons.add(deleteButton).padRight(8f);
        buttons.add(cancelButton).padRight(8f);
        buttons.add(okButton);

        window.add(new Label("Edit note", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(noteField).width(300f).padBottom(10f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Show the editor for one marker (existing marker: delete shown). */
    // OpenMW mwgui/mapwindow.cpp @ f4bec41 (EditNoteDialog::setMarker equivalent)
    public void show(CustomMarkers.Marker marker) {
        show(marker, true);
    }

    /**
     * Show the editor; {@code showDelete} mirrors
     * EditNoteDialog::showDeleteButton (mapwindow.cpp:905, 938
     * @ f4bec41): editing an existing marker shows Delete, a new
     * marker does not, and OK then adds instead of updating
     * (onNoteEditOk :872-883).
     */
    public void show(CustomMarkers.Marker marker, boolean showDelete) {
        this.marker = marker;
        this.deleteShown = showDelete;
        deleteButton.setVisible(showDelete);
        noteField.setText(marker == null || marker.note() == null ? "" : marker.note());
        window.pack();
        root().setVisible(true);
        if (noteField.getStage() != null) {
            noteField.getStage().setKeyboardFocus(noteField);
        }
    }

    public boolean isDeleteShown() {
        return deleteShown;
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
