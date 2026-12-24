package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.Divider;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.esm.EsmClass;

/**
 * Stock-class list with a stats pane (specialization, favored
 * attributes, major/minor skills). Attribute and skill names
 * arrive through the show-time maps so ids stay display-agnostic.
 */
// OpenMW mwgui/class.cpp:119 @ f4bec41 (PickClassDialog)
public final class PickClassScreen extends UiScreen {
    public interface Listener {
        /** Next pressed with the selected class id. */
        void onDone(String classId);

        /** Back pressed. */
        void onBack();
    }

    private final Skin skin;
    private final Table window;
    private final Table classRows;
    private final Label statsLabel;
    private Listener listener;
    private List<EsmClass> classes = List.of();
    private List<String> attributeNames = List.of();
    private List<String> skillNames = List.of();
    private int selectedIndex;

    // OpenMW mwgui/class.cpp:119 @ f4bec41 (PickClassDialog ctor)
    public PickClassScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-pick-class", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        classRows = new Table(skin);
        statsLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(classRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton nextButton = new TextButton("Next", skin);
        nextButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                String classId = getClassId();
                if (listener != null && classId != null) {
                    listener.onDone(classId);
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
        buttons.add(nextButton);

        window.add(new Label("Pick a class", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(280f).height(200f).padBottom(6f).row();
        window.add(statsLabel).align(Align.left).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Open with playable classes only (updateClasses). */
    // OpenMW mwgui/class.cpp:183 @ f4bec41 (onOpen); :253 (updateClasses)
    public void show(List<EsmClass> allClasses, List<String> attributeNames, List<String> skillNames) {
        this.attributeNames = attributeNames == null ? List.of() : attributeNames;
        this.skillNames = skillNames == null ? List.of() : skillNames;
        List<EsmClass> playable = new ArrayList<>();
        for (EsmClass entry : allClasses) {
            if (entry.isPlayable()) {
                playable.add(entry);
            }
        }
        this.classes = playable;
        this.selectedIndex = 0;
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    /** Preselect a class by id; unknown or empty ids keep the current row. */
    // OpenMW mwgui/charactercreation.cpp:201 @ f4bec41 (setClassId on spawn)
    public void setClassId(String classId) {
        if (classId == null || classId.isEmpty()) {
            return;
        }
        for (int i = 0; i < classes.size(); i++) {
            String id = classes.get(i).id;
            if (id != null && id.equalsIgnoreCase(classId)) {
                selectedIndex = i;
                rebuild();
                window.pack();
                root().setVisible(true);
                return;
            }
        }
    }

    private void rebuild() {
        classRows.clear();
        for (int i = 0; i < classes.size(); i++) {
            final int index = i;
            EsmClass entry = classes.get(i);
            String caption = entry.displayName.isEmpty() ? entry.id : entry.displayName;
            if (i == selectedIndex) {
                caption = ">> " + caption;
            }
            TextButton button = new TextButton(caption, skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    selectedIndex = index;
                    rebuild();
                }
            });
            classRows.add(button).align(Align.left).fillX().row();
        }
        statsLabel.setText(statsText(current()));
    }

    // OpenMW mwgui/class.cpp:291 @ f4bec41 (updateStats)
    private String statsText(EsmClass entry) {
        if (entry == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        text.append("Specialization: ").append(specializationName(entry.specialization)).append('\n');
        for (int attribute : entry.favoredAttributes) {
            text.append("Favored: ").append(nameAt(attributeNames, attribute)).append('\n');
        }
        for (int slot = 0; slot < entry.skillPairs.length; slot++) {
            text.append("Major: ").append(nameAt(skillNames, entry.skillAt(slot, true))).append('\n');
        }
        for (int slot = 0; slot < entry.skillPairs.length; slot++) {
            text.append("Minor: ").append(nameAt(skillNames, entry.skillAt(slot, false))).append('\n');
        }
        if (!entry.description.isEmpty()) {
            text.append(entry.description);
        }
        return text.toString().trim();
    }

    /** Specialization caption for a CLDT index; pure helper for tests. */
    public static String specializationName(int specialization) {
        return switch (specialization) {
            case 0 -> "Combat";
            case 1 -> "Magic";
            case 2 -> "Stealth";
            default -> "Combat";
        };
    }

    private static String nameAt(List<String> names, int index) {
        return index >= 0 && index < names.size() ? names.get(index) : ("#" + index);
    }

    private EsmClass current() {
        return classes.isEmpty() ? null : classes.get(selectedIndex);
    }

    /** Selected class id or null when empty (PickClassDialog::getClassId, class.hpp:114). */
    public String getClassId() {
        EsmClass entry = current();
        return entry == null ? null : entry.id;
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
