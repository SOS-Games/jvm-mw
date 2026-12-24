package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiStack;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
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

import io.github.jvmmw.esm.ChargenRules;

/**
 * Custom-class editor: name, description, specialization,
 * 2 favored attributes, 5 major + 5 minor skills. Validity
 * delegates to {@code ChargenRules.isValidCustomClass}. The
 * sub-pickers are nested {@link PickerScreen} modals handed to
 * the listener for pushing on the UiStack.
 */
// OpenMW mwgui/class.cpp:523 @ f4bec41 (CreateClassDialog)
public final class CreateClassScreen extends UiScreen {
    public interface Listener {
        /** Push this picker on the stack (nested modal). */
        void onShowPicker(UiScreen picker);

        /** Next pressed with a valid custom class. */
        void onDone(String name, String description, int specialization,
                    int[] favoredAttributes, int[] majorSkills, int[] minorSkills);

        /** Back pressed. */
        void onBack();

        /** The picker hid itself (picked or cancelled); pop it off the stack. */
        default void onHidePicker(UiScreen picker) {
        }
    }

    /** Generic nested list picker (spec/attribute/skill sub-dialogs). */
    // OpenMW mwgui/class.cpp:850 @ f4bec41 (SelectSpecializationDialog); :930 (SelectAttributeDialog); :1019 (SelectSkillDialog)
    public static final class PickerScreen extends UiScreen {
        public interface PickerListener {
            void onPicked(int index);

            void onCancel();
        }

        private final Table window;
        private final Table rows;
        private final Skin skin;
        private PickerListener listener;

        public PickerScreen(Skin skin, Drawable background) {
            super("chargen-picker", new Group());
            this.skin = skin;
            window = new Table(skin);
            window.setBackground(background);
            rows = new Table(skin);
            ScrollPane list = new ScrollPane(rows, skin);
            list.setFadeScrollBars(false);
            list.setScrollingDisabled(true, false);
            hoverScrollFocus(list);
            TextButton cancelButton = new TextButton("Cancel", skin);
            cancelButton.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    if (listener != null) {
                        listener.onCancel();
                    }
                }
            });
            window.add(list).width(300f).height(240f).padBottom(8f).row();
            window.add(cancelButton).align(Align.center);
            window.pack();
            ((Group) root()).addActor(window);
            root().setVisible(false);
        }

        public void setListener(PickerListener listener) {
            this.listener = listener;
        }

        /** Fill the list; clicking a row picks it. */
        public void showOptions(List<String> options) {
            rows.clear();
            for (int i = 0; i < options.size(); i++) {
                final int index = i;
                TextButton button = new TextButton(options.get(i), skin);
                button.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onPicked(index);
                        }
                    }
                });
                rows.add(button).align(Align.left).fillX().row();
            }
            window.pack();
            root().setVisible(true);
        }

        public void hidePicker() {
            root().setVisible(false);
        }
    }

    private final Skin skin;
    private final Drawable background;
    private final Drawable divider;
    private final Table window;
    private final Table fields;
    private final TextField nameField;
    private final TextField descriptionField;
    private final PickerScreen picker;
    private Listener listener;
    private List<String> attributeNames = List.of();
    private List<String> skillNames = List.of();
    private int specialization;
    private final int[] favoredAttributes = {-1, -1};
    private final int[] majorSkills = {-1, -1, -1, -1, -1};
    private final int[] minorSkills = {-1, -1, -1, -1, -1};

    // OpenMW mwgui/class.cpp:523 @ f4bec41 (CreateClassDialog ctor); :615 (update)
    public CreateClassScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-create-class", new Group());
        this.skin = skin;
        this.background = background;
        this.divider = divider;
        window = new Table(skin);
        window.setBackground(background);
        fields = new Table(skin);
        nameField = new TextField("", skin);
        descriptionField = new TextField("", skin);
        picker = new PickerScreen(skin, background);
        picker.setListener(new PickerScreen.PickerListener() {
            @Override
            public void onPicked(int index) {
                picker.hidePicker();
                applyPick(index);
                if (listener != null) {
                    listener.onHidePicker(picker);
                }
            }

            @Override
            public void onCancel() {
                picker.hidePicker();
                if (listener != null) {
                    listener.onHidePicker(picker);
                }
            }
        });

        TextButton okButton = new TextButton("Next", skin);
        okButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null && isValid()) {
                    listener.onDone(getName(), getDescription(), specialization,
                        favoredAttributes.clone(), majorSkills.clone(), minorSkills.clone());
                }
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

        Table buttons = new Table();
        buttons.add(backButton).padRight(8f);
        buttons.add(okButton);

        window.add(new Label("Create a class", skin, "title")).align(Align.center).padBottom(2f).row();
        window.add(fields).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The nested picker to push via the listener. */
    public PickerScreen picker() {
        return picker;
    }

    /** Open the editor with fresh selections. */
    // OpenMW mwgui/class.cpp:615 @ f4bec41 (update)
    public void show(List<String> attributeNames, List<String> skillNames) {
        this.attributeNames = attributeNames == null ? List.of() : attributeNames;
        this.skillNames = skillNames == null ? List.of() : skillNames;
        specialization = 0;
        favoredAttributes[0] = -1;
        favoredAttributes[1] = -1;
        java.util.Arrays.fill(majorSkills, -1);
        java.util.Arrays.fill(minorSkills, -1);
        nameField.setText("");
        descriptionField.setText("");
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    private enum PickTarget { SPECIALIZATION, FAVORED_0, FAVORED_1, MAJOR, MINOR }

    private PickTarget pickTarget;
    private int pickSlot;

    private void openPicker(PickTarget target, int slot, List<String> options) {
        pickTarget = target;
        pickSlot = slot;
        picker.showOptions(options);
        if (listener != null) {
            listener.onShowPicker(picker);
        }
    }

    private void applyPick(int index) {
        switch (pickTarget) {
            case SPECIALIZATION -> specialization = index;
            case FAVORED_0, FAVORED_1 -> favoredAttributes[pickSlot] = index;
            case MAJOR -> majorSkills[pickSlot] = index;
            case MINOR -> minorSkills[pickSlot] = index;
        }
        rebuild();
    }

    private void rebuild() {
        fields.clear();
        fields.add(new Label("Name", skin)).align(Align.left).padRight(8f);
        fields.add(nameField).width(280f).row();
        fields.add(new Label("Description", skin)).align(Align.left).padRight(8f);
        fields.add(descriptionField).width(280f).row();
        fields.add(pickerButton("Specialization: " + PickClassScreen.specializationName(specialization),
            () -> openPicker(PickTarget.SPECIALIZATION, 0,
                List.of("Combat", "Magic", "Stealth")))).colspan(2).row();
        for (int i = 0; i < 2; i++) {
            final int slot = i;
            fields.add(pickerButton("Favorite " + (i + 1) + ": " + nameAt(attributeNames, favoredAttributes[i]),
                () -> openPicker(slot == 0 ? PickTarget.FAVORED_0 : PickTarget.FAVORED_1, slot, attributeNames)))
                .colspan(2).row();
        }
        for (int i = 0; i < 5; i++) {
            final int slot = i;
            fields.add(pickerButton("Major " + (i + 1) + ": " + nameAt(skillNames, majorSkills[i]),
                () -> openPicker(PickTarget.MAJOR, slot, skillNames))).colspan(2).row();
        }
        for (int i = 0; i < 5; i++) {
            final int slot = i;
            fields.add(pickerButton("Minor " + (i + 1) + ": " + nameAt(skillNames, minorSkills[i]),
                () -> openPicker(PickTarget.MINOR, slot, skillNames))).colspan(2).row();
        }
        window.pack();
    }

    private TextButton pickerButton(String caption, Runnable action) {
        TextButton button = new TextButton(caption, skin);
        button.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        });
        return button;
    }

    private static String nameAt(List<String> names, int index) {
        return index >= 0 && index < names.size() ? names.get(index) : "(none)";
    }

    /** Custom-class validity via ChargenRules (2 distinct favorites, 5+5 distinct, no overlap). */
    public boolean isValid() {
        return ChargenRules.isValidCustomClass(favoredAttributes, majorSkills, minorSkills);
    }

    // OpenMW mwgui/class.cpp:627 @ f4bec41 (getName)
    public String getName() {
        return nameField.getText() == null ? "" : nameField.getText().trim();
    }

    // OpenMW mwgui/class.cpp:632 @ f4bec41 (getDescription)
    public String getDescription() {
        return descriptionField.getText() == null ? "" : descriptionField.getText().trim();
    }

    // charactercreation.cpp:475,479,484-485 @ f4bec41
    // (getSpecializationId / getFavoriteAttributes / getMajorSkills /
    // getMinorSkills): the current selections, -1 while unpicked.
    public int getSpecialization() {
        return specialization;
    }

    public int[] getFavoredAttributes() {
        return favoredAttributes.clone();
    }

    public int[] getMajorSkills() {
        return majorSkills.clone();
    }

    public int[] getMinorSkills() {
        return minorSkills.clone();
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
