package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.ConfirmationScreen;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;

/**
 * Save-slot list with character picker and slot detail
 * (level/day/health/date/time-played), save-name editing, and
 * delete. Persistence lives behind the in-file {@link Provider};
 * the integrator backs it with the real save system.
 */
// OpenMW mwgui/savegamedialog.cpp @ f4bec41 (SaveGameDialog)
public final class SaveGameScreen extends UiScreen {
    /** One save slot as the dialog reads it. */
    public record Slot(String id, String characterName, String saveName, int level,
                       int dayOfMonth, int month, int healthPercent,
                       String dateText, String timePlayedText) {
    }

    /** Slot storage the integrator supplies (shell until persistence lands). */
    public interface Provider {
        List<Slot> slots();

        /** Save into {@code slotId} (null = new slot) under {@code saveName}. */
        void save(String slotId, String saveName);

        void delete(String slotId);
    }

    public interface Listener {
        /** Load pressed with the selected slot. */
        void onLoad(Slot slot);

        /** Close pressed. */
        void onCloseRequest();
    }

    private final Skin skin;
    private final Table window;
    private final Table slotRows;
    private final Label detailLabel;
    private final TextField nameField;
    private Listener listener;
    private Provider provider;
    private final ConfirmationScreen deleteConfirm;
    private List<Slot> slots = List.of();
    private int selectedIndex = -1;

    // OpenMW mwgui/savegamedialog.cpp @ f4bec41 (SaveGameDialog ctor)
    public SaveGameScreen(Skin skin, Drawable background, Drawable divider) {
        super("savegame", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        slotRows = new Table(skin);
        detailLabel = new Label("", skin);
        nameField = new TextField("", skin);

        ScrollPane list = new ScrollPane(slotRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton saveButton = new TextButton("Save", skin);
        saveButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (provider != null) {
                    Slot slot = selected();
                    provider.save(slot == null ? null : slot.id(), nameField.getText());
                    refresh();
                }
            }
        });
        TextButton loadButton = new TextButton("Load", skin);
        loadButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onLoad(selected());
                }
            }
        });
        // Delete asks first (savegamedialog.cpp delete-with-confirmation).
        deleteConfirm = new ConfirmationScreen(skin, background, divider);
        deleteConfirm.setListener(new ConfirmationScreen.Listener() {
            @Override
            public void onOk() {
                if (provider != null && selected() != null) {
                    provider.delete(selected().id());
                    refresh();
                }
            }

            @Override
            public void onCancel() {
            }
        });
        TextButton deleteButton = new TextButton("Delete", skin);
        deleteButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (selected() != null) {
                    deleteConfirm.askForConfirmation("Delete this saved game?");
                }
            }
        });
        TextButton close = new TextButton("Close", skin);
        close.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
            }
        });

        Table buttons = new Table();
        buttons.add(saveButton).padRight(8f);
        buttons.add(loadButton).padRight(8f);
        buttons.add(deleteButton).padRight(8f);
        buttons.add(close);

        window.add(new Label("Save Game", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(360f).height(200f).padBottom(6f).row();
        window.add(detailLabel).align(Align.left).padBottom(6f).row();
        window.add(nameField).width(300f).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        // Confirmation rides above the window inside this screen's root.
        ((Group) root()).addActor(deleteConfirm.root());
        deleteConfirm.placeWindow(0f, 0f);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setProvider(Provider provider) {
        this.provider = provider;
    }

    /** Show the slots from the provider. */
    // OpenMW mwgui/savegamedialog.cpp @ f4bec41 (updateSaveList equivalent)
    public void show() {
        refresh();
        window.pack();
        root().setVisible(true);
    }

    private void refresh() {
        slots = provider == null ? List.of() : provider.slots();
        if (selectedIndex >= slots.size()) {
            selectedIndex = slots.isEmpty() ? -1 : 0;
        }
        slotRows.clear();
        for (int i = 0; i < slots.size(); i++) {
            final int index = i;
            Slot slot = slots.get(i);
            String caption = slot.saveName() == null || slot.saveName().isEmpty()
                ? slot.characterName() : slot.saveName();
            if (i == selectedIndex) {
                caption = ">> " + caption;
            }
            TextButton button = new TextButton(caption, skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    selectedIndex = index;
                    refresh();
                }
            });
            slotRows.add(button).align(Align.left).fillX().row();
        }
        Slot slot = selected();
        detailLabel.setText(slot == null ? "" : detailText(slot));
        nameField.setText(slot == null ? "" : slot.saveName());
    }

    /** Slot detail caption; pure helper for headless tests. */
    public static String detailText(Slot slot) {
        return slot.characterName() + "  Level " + slot.level()
            + "  Day " + slot.dayOfMonth() + "/" + slot.month()
            + "  Health " + slot.healthPercent() + "%"
            + "  " + slot.dateText() + "  " + slot.timePlayedText();
    }

    private Slot selected() {
        return selectedIndex >= 0 && selectedIndex < slots.size() ? slots.get(selectedIndex) : null;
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
