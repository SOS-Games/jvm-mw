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
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.EsmBirthSign;
import io.github.jvmmw.esm.EsmSpell;

/**
 * Birthsign list sorted by name, with description and the
 * granted powers/abilities/spells split by spell type.
 */
// OpenMW mwgui/birth.cpp:38 @ f4bec41 (BirthDialog)
public final class BirthDialogScreen extends UiScreen {
    public interface Listener {
        /** Next pressed with the selected birthsign id. */
        void onDone(String birthsignId);

        /** Back pressed. */
        void onBack();
    }

    /** Categorized granted spells for one sign. */
    public record Categorized(List<String> powers, List<String> abilities, List<String> spells) {
    }

    private final Skin skin;
    private final Table window;
    private final Table signRows;
    private final Label detailLabel;
    private Listener listener;
    private List<EsmBirthSign> signs = List.of();
    private Map<String, EsmSpell> spellsById = Map.of();
    private int selectedIndex;

    // OpenMW mwgui/birth.cpp:38 @ f4bec41 (BirthDialog ctor)
    public BirthDialogScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-birth", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        signRows = new Table(skin);
        detailLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(signRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton nextButton = new TextButton("Next", skin);
        nextButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                String birthId = getBirthId();
                if (listener != null && birthId != null) {
                    listener.onDone(birthId);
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

        window.add(new Label("Choose your birthsign", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(300f).height(200f).padBottom(6f).row();
        window.add(detailLabel).align(Align.left).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Open with signs sorted by name (updateBirths). */
    // OpenMW mwgui/birth.cpp:94 @ f4bec41 (onOpen); :162 (updateBirths)
    public void show(List<EsmBirthSign> signs, Map<String, EsmSpell> spellsById) {
        List<EsmBirthSign> sorted = new ArrayList<>(signs);
        sorted.sort(Comparator.comparing(sign -> sign.name == null ? "" : sign.name,
            String.CASE_INSENSITIVE_ORDER));
        this.signs = sorted;
        this.spellsById = spellsById == null ? Map.of() : spellsById;
        this.selectedIndex = 0;
        rebuild();
        window.pack();
        root().setVisible(true);
    }

    /** Preselect a sign by id; unknown or empty ids keep the current row. */
    // OpenMW mwgui/birth.cpp:108-123 @ f4bec41 (setBirthId)
    public void setBirthId(String birthId) {
        if (birthId == null || birthId.isEmpty()) {
            return;
        }
        for (int i = 0; i < signs.size(); i++) {
            String id = signs.get(i).id;
            if (id != null && id.equalsIgnoreCase(birthId)) {
                selectedIndex = i;
                rebuild();
                window.pack();
                root().setVisible(true);
                return;
            }
        }
    }

    private void rebuild() {
        signRows.clear();
        for (int i = 0; i < signs.size(); i++) {
            final int index = i;
            EsmBirthSign sign = signs.get(i);
            String caption = sign.name.isEmpty() ? sign.id : sign.name;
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
            signRows.add(button).align(Align.left).fillX().row();
        }
        detailLabel.setText(detailText(current()));
    }

    // OpenMW mwgui/birth.cpp:195 @ f4bec41 (updateSpells)
    private String detailText(EsmBirthSign sign) {
        if (sign == null) {
            return "";
        }
        Categorized categorized = categorize(sign, spellsById);
        StringBuilder text = new StringBuilder();
        if (!sign.description.isEmpty()) {
            text.append(sign.description).append('\n');
        }
        appendGroup(text, "Powers", categorized.powers());
        appendGroup(text, "Abilities", categorized.abilities());
        appendGroup(text, "Spells", categorized.spells());
        return text.toString().trim();
    }

    private static void appendGroup(StringBuilder text, String title, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        text.append(title).append(":\n");
        for (String name : names) {
            text.append("  ").append(name).append('\n');
        }
    }

    /**
     * Split a sign's granted spell ids into powers/abilities/
     * spells by EsmSpell type; unknown ids fall to spells.
     * Pure helper for headless tests.
     */
    // OpenMW mwgui/birth.cpp:195 @ f4bec41 (updateSpells type split)
    public static Categorized categorize(EsmBirthSign sign, Map<String, EsmSpell> spellsById) {
        List<String> powers = new ArrayList<>();
        List<String> abilities = new ArrayList<>();
        List<String> spells = new ArrayList<>();
        for (String powerId : sign.powers) {
            EsmSpell spell = spellsById == null ? null : spellsById.get(powerId.toLowerCase());
            String name = spell == null || spell.name.isEmpty() ? powerId : spell.name;
            int type = spell == null ? EsmSpell.TYPE_SPELL : spell.type;
            if (type == EsmSpell.TYPE_POWER) {
                powers.add(name);
            } else if (type == EsmSpell.TYPE_ABILITY) {
                abilities.add(name);
            } else {
                spells.add(name);
            }
        }
        return new Categorized(powers, abilities, spells);
    }

    private EsmBirthSign current() {
        return signs.isEmpty() ? null : signs.get(selectedIndex);
    }

    /** Selected birthsign id or null when empty (birth.hpp:20 getBirthId). */
    public String getBirthId() {
        EsmBirthSign sign = current();
        return sign == null ? null : sign.id;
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
