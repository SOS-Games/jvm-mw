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

import io.github.jvmmw.esm.ChargenRules;
import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmRace;

/**
 * Playable-race picker with gender/face/hair cycling (wrap-around
 * lists from {@code ChargenRules.bodyPartsFor}), race skill-bonus
 * and power captions, and a preview callback. Rebuilding the
 * 3D preview prototype stays an integrator callback.
 */
// OpenMW mwgui/race.cpp @ f4bec41 (RaceDialog)
public final class RaceDialogScreen extends UiScreen {
    public interface Listener {
        /** Next pressed with the current selection. */
        void onDone(String raceId, boolean female, String headId, String hairId);

        /** Back pressed. */
        void onBack();
    }

    /** Preview rebuild hook (race/gender/head/hair) owned by the integrator. */
    public interface PreviewCallback {
        void onPreview(String raceId, boolean female, String headId, String hairId);
    }

    private final Skin skin;
    private final Table window;
    private final Table raceRows;
    private final Label detailLabel;
    private final Label faceLabel;
    private final Label hairLabel;
    private final Label genderLabel;
    private Listener listener;
    private PreviewCallback previewCallback;
    private List<EsmRace> races = List.of();
    private List<EsmBodyPart> bodies = List.of();
    private int raceIndex;
    private boolean female;
    private int faceIndex;
    private int hairIndex;

    // OpenMW mwgui/race.cpp:36 @ f4bec41 (RaceDialog ctor)
    public RaceDialogScreen(Skin skin, Drawable background, Drawable divider) {
        super("chargen-race", new Group());
        this.skin = skin;
        window = new Table(skin);
        window.setBackground(background);
        raceRows = new Table(skin);
        detailLabel = new Label("", skin);
        faceLabel = new Label("", skin);
        hairLabel = new Label("", skin);
        genderLabel = new Label("", skin);

        ScrollPane list = new ScrollPane(raceRows, skin);
        list.setFadeScrollBars(false);
        list.setScrollingDisabled(true, false);
        hoverScrollFocus(list);

        TextButton nextButton = new TextButton("Next", skin);
        nextButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                String raceId = getRaceId();
                if (listener != null && raceId != null) {
                    listener.onDone(raceId, female, currentFaceId(), currentHairId());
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

        window.add(new Label("Choose your race", skin, "title")).align(Align.center).padBottom(2f).row();
        if (divider != null) {
            window.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        window.add(list).width(280f).height(180f).padBottom(6f).row();
        window.add(detailLabel).align(Align.left).padBottom(6f).row();
        window.add(cycleRow(skin, "<", genderLabel, ">", this::cycleGender, this::cycleGender)).padBottom(4f).row();
        window.add(cycleRow(skin, "<", faceLabel, ">", () -> cycleFace(-1), () -> cycleFace(1))).padBottom(4f).row();
        window.add(cycleRow(skin, "<", hairLabel, ">", () -> cycleHair(-1), () -> cycleHair(1))).padBottom(8f).row();
        window.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        root().setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setPreviewCallback(PreviewCallback callback) {
        this.previewCallback = callback;
    }

    /** Open with playable races only (updateRaces), preselected race/gender. */
    // OpenMW mwgui/race.cpp:146 @ f4bec41 (onOpen); :379 (updateRaces)
    public void show(List<EsmRace> allRaces, List<EsmBodyPart> bodies, String raceId, boolean female) {
        this.bodies = bodies == null ? List.of() : bodies;
        List<EsmRace> playable = new ArrayList<>();
        for (EsmRace race : allRaces) {
            if (race.playable()) {
                playable.add(race);
            }
        }
        this.races = playable;
        this.raceIndex = 0;
        for (int i = 0; i < playable.size(); i++) {
            if (playable.get(i).id.equalsIgnoreCase(raceId == null ? "" : raceId)) {
                this.raceIndex = i;
                break;
            }
        }
        this.female = female;
        this.faceIndex = 0;
        this.hairIndex = 0;
        rebuild();
        window.pack();
        root().setVisible(true);
        firePreview();
    }

    private Table cycleRow(Skin skin, String prev, Label middle, String next, Runnable backward, Runnable forward) {
        Table table = new Table();
        TextButton prevButton = new TextButton(prev, skin);
        prevButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                backward.run();
            }
        });
        TextButton nextButton = new TextButton(next, skin);
        nextButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                forward.run();
            }
        });
        table.add(prevButton).padRight(8f);
        table.add(middle).width(160f).align(Align.center);
        table.add(nextButton).padLeft(8f);
        return table;
    }

    private void rebuild() {
        raceRows.clear();
        for (int i = 0; i < races.size(); i++) {
            final int index = i;
            EsmRace race = races.get(i);
            String caption = race.displayName.isEmpty() ? race.id : race.displayName;
            if (i == raceIndex) {
                caption = ">> " + caption;
            }
            TextButton button = new TextButton(caption, skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    raceIndex = index;
                    faceIndex = 0;
                    hairIndex = 0;
                    rebuild();
                    firePreview();
                }
            });
            raceRows.add(button).align(Align.left).fillX().row();
        }
        genderLabel.setText(female ? "Female" : "Male");
        faceLabel.setText("Face: " + (currentFaceId() == null ? "-" : currentFaceId()));
        hairLabel.setText("Hair: " + (currentHairId() == null ? "-" : currentHairId()));
        detailLabel.setText(detailText());
    }

    // OpenMW mwgui/race.cpp:406 @ f4bec41 (updateSkills) + :440 (updateSpellPowers)
    private String detailText() {
        EsmRace race = currentRace();
        if (race == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < race.skillBonuses.length; i++) {
            int bonus = race.skillBonuses[i][1];
            if (bonus != 0) {
                text.append("Skill ").append(race.skillBonuses[i][0])
                    .append(": +").append(bonus).append('\n');
            }
        }
        for (String power : race.powers) {
            text.append("Power: ").append(power).append('\n');
        }
        return text.toString().trim();
    }

    private void cycleGender() {
        female = !female;
        faceIndex = 0;
        hairIndex = 0;
        rebuild();
        firePreview();
    }

    // OpenMW mwgui/race.cpp:274-292 @ f4bec41 (face/hair cycling)
    private void cycleFace(int delta) {
        List<String> faces = headIds();
        if (!faces.isEmpty()) {
            faceIndex = wrap(faceIndex + delta, faces.size());
        }
        rebuild();
        firePreview();
    }

    private void cycleHair(int delta) {
        List<String> hairs = hairIds();
        if (!hairs.isEmpty()) {
            hairIndex = wrap(hairIndex + delta, hairs.size());
        }
        rebuild();
        firePreview();
    }

    /** Wrap-around index for gender/face/hair cycling; pure helper for tests. */
    public static int wrap(int index, int count) {
        if (count <= 0) {
            return 0;
        }
        int wrapped = index % count;
        return wrapped < 0 ? wrapped + count : wrapped;
    }

    // OpenMW mwgui/race.cpp:324 @ f4bec41 (getBodyParts via ChargenRules)
    private List<String> headIds() {
        EsmRace race = currentRace();
        if (race == null) {
            return List.of();
        }
        return ChargenRules.bodyPartsFor(bodies, race.id, female, 0);
    }

    private List<String> hairIds() {
        EsmRace race = currentRace();
        if (race == null) {
            return List.of();
        }
        return ChargenRules.bodyPartsFor(bodies, race.id, female, 1);
    }

    private String currentFaceId() {
        List<String> faces = headIds();
        return faces.isEmpty() ? null : faces.get(wrap(faceIndex, faces.size()));
    }

    private String currentHairId() {
        List<String> hairs = hairIds();
        return hairs.isEmpty() ? null : hairs.get(wrap(hairIndex, hairs.size()));
    }

    private EsmRace currentRace() {
        return races.isEmpty() ? null : races.get(wrap(raceIndex, races.size()));
    }

    private void firePreview() {
        if (previewCallback != null) {
            previewCallback.onPreview(getRaceId(), female, currentFaceId(), currentHairId());
        }
    }

    /** Selected race id or null when empty (race.hpp getRaceId). */
    public String getRaceId() {
        EsmRace race = currentRace();
        return race == null ? null : race.id;
    }

    public boolean isFemale() {
        return female;
    }

    /** Selected head body-part id or null when none (the onDone headId). */
    public String getHeadId() {
        return currentFaceId();
    }

    /** Selected hair body-part id or null when none (the onDone hairId). */
    public String getHairId() {
        return currentHairId();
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
