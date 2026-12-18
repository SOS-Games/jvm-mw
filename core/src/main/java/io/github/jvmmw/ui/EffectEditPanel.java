package io.github.jvmmw.ui;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * Modal single-effect editor (OpenMW EditEffectDialog): range
 * cycle button plus magnitude-min/max, duration and area sliders,
 * each shown or hidden by the effect flags. The owning
 * EffectEditorWidget adds this panel and reads the confirmed
 * line back; nothing here reaches the stage or the store.
 */
public final class EffectEditPanel extends Group {
    public interface Listener {
        /** OK: replace the edited line with this one. */
        void onEffectConfirmed(EsmEffect updated);

        /** Delete (edit mode only): drop the line being edited. */
        void onEffectDeleted();

        /** Cancel: a new line is removed, an edited line kept as-is. */
        void onEffectCancelled();
    }

    private static final float SLIDER_MAX = 100f;

    private final Skin skin;
    private final Table box;
    private final Label effectName;
    private final TextButton rangeButton;
    private final TextButton deleteButton;
    private final Slider magnMinSlider;
    private final Slider magnMaxSlider;
    private final Slider durationSlider;
    private final Slider areaSlider;
    private final Label magnMinValue;
    private final Label magnMaxValue;
    private final Label durationValue;
    private final Label areaValue;
    private final Table magnitudeBox;
    private final Table durationBox;
    private final Table areaBox;

    private Listener listener;
    private EsmMagicEffect mgef;
    private boolean constantEffect;
    private boolean editing;
    private int effectId;
    private int skill;
    private int attribute;
    private int range;

    public EffectEditPanel(Skin skin, Drawable background) {
        this.skin = skin;
        box = new Table(skin);
        box.setBackground(background);
        effectName = new Label("", skin, "title");
        rangeButton = new TextButton("Self", skin);
        deleteButton = new TextButton("Delete", skin);
        magnMinSlider = slider();
        magnMaxSlider = slider();
        durationSlider = slider();
        areaSlider = slider();
        magnMinValue = new Label("1", skin);
        magnMaxValue = new Label("- 1", skin);
        durationValue = new Label("1", skin);
        areaValue = new Label("0", skin);
        magnitudeBox = sliderRow("Magnitude", magnMinSlider, magnMinValue, magnMaxSlider, magnMaxValue);
        durationBox = sliderRow("Duration", durationSlider, durationValue, null, null);
        areaBox = sliderRow("Area", areaSlider, areaValue, null, null);

        rangeButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // OpenMW spellcreationdialog.cpp:278-31 @ f4bec410 @ f4bec41 (onRangeButtonClicked).
                range = SpellMakingRules.nextRange(range, mgef, constantEffect);
                refreshRangeAndBoxes();
            }
        });
        magnMinSlider.addListener(sliderListener(() -> {
            // spellcreationdialog.cpp:342-350 @ f4bec41 (onMagnitudeMinChanged).
            int min = SpellMakingRules.magnitudeMinAt((int) magnMinSlider.getValue());
            magnMinValue.setText("" + min);
            int max = SpellMakingRules.clampMagnitudeMax((int) magnMaxSlider.getValue(), min);
            magnMaxSlider.setValue(max - 1);
            magnMaxValue.setText("- " + max);
        }));
        magnMaxSlider.addListener(sliderListener(() -> {
            // spellcreationdialog.cpp:352-363 @ f4bec41 (onMagnitudeMaxChanged).
            int min = SpellMakingRules.magnitudeMinAt((int) magnMinSlider.getValue());
            int max = SpellMakingRules.clampMagnitudeMax((int) magnMaxSlider.getValue(), min);
            magnMaxSlider.setValue(max - 1);
            magnMaxValue.setText("- " + max);
        }));
        durationSlider.addListener(sliderListener(() ->
            durationValue.setText("" + SpellMakingRules.durationAt((int) durationSlider.getValue()))));
        areaSlider.addListener(sliderListener(() ->
            areaValue.setText("" + SpellMakingRules.areaAt((int) areaSlider.getValue(), range))));

        TextButton ok = new TextButton("OK", skin);
        ok.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                setVisible(false);
                if (listener != null) {
                    listener.onEffectConfirmed(currentLine());
                }
            }
        });
        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // spellcreationdialog.cpp:116-123 @ f4bec41 (exit): cancel of a
                // new line removes it, of an edit restores the old one.
                setVisible(false);
                if (listener != null) {
                    listener.onEffectCancelled();
                }
            }
        });
        deleteButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                // spellcreationdialog.cpp:312-317 @ f4bec41 (onDeleteButtonClicked).
                setVisible(false);
                if (listener != null) {
                    listener.onEffectDeleted();
                }
            }
        });

        Table buttons = new Table(skin);
        buttons.add(deleteButton).padRight(6f);
        buttons.add(ok).padRight(6f);
        buttons.add(cancel);

        box.add(effectName).align(Align.center).padBottom(6f).row();
        box.add(rangeButton).align(Align.center).padBottom(8f).row();
        box.add(magnitudeBox).padBottom(4f).row();
        box.add(durationBox).padBottom(4f).row();
        box.add(areaBox).padBottom(8f).row();
        box.add(buttons).align(Align.center);
        box.pack();
        addActor(box);
        setVisible(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Open for a freshly added line (spellcreationdialog.cpp:125-172 @ f4bec41 newEffect). */
    public void openNew(EsmEffect line, EsmMagicEffect magicEffect, boolean constant) {
        editing = false;
        deleteButton.setVisible(false);
        load(line, magicEffect, constant);
    }

    /** Open to edit an existing line (spellcreationdialog.cpp:174-214 @ f4bec41 editEffect). */
    public void openEdit(EsmEffect line, EsmMagicEffect magicEffect, boolean constant) {
        editing = true;
        deleteButton.setVisible(true);
        load(line, magicEffect, constant);
    }

    private void load(EsmEffect line, EsmMagicEffect magicEffect, boolean constant) {
        mgef = magicEffect;
        constantEffect = constant;
        effectId = line.effectId;
        skill = line.skill;
        attribute = line.attribute;
        range = constant ? MagicRules.EFFECT_RANGE_SELF : line.range;
        magnMinSlider.setValue(Math.max(0, line.magnMin - 1));
        magnMaxSlider.setValue(Math.max(0, line.magnMax - 1));
        durationSlider.setValue(Math.max(0, line.duration - 1));
        areaSlider.setValue(Math.max(0, line.area));
        String name = SpellMakingRules.displayName(magicEffect);
        effectName.setText(name.isEmpty() ? "Effect" : name);
        refreshRangeAndBoxes();
        // spellcreationdialog.cpp:198-201 @ f4bec41: slider handlers re-run on load.
        magnMinValue.setText("" + SpellMakingRules.magnitudeMinAt((int) magnMinSlider.getValue()));
        int max = SpellMakingRules.clampMagnitudeMax((int) magnMaxSlider.getValue(), line.magnMin);
        magnMaxValue.setText("- " + max);
        durationValue.setText("" + SpellMakingRules.durationAt((int) durationSlider.getValue()));
        areaValue.setText("" + SpellMakingRules.areaAt((int) areaSlider.getValue(), range));
        packAndCenter();
        setVisible(true);
    }

    /** The line as the sliders stand now. */
    public EsmEffect currentLine() {
        int min = SpellMakingRules.magnitudeMinAt((int) magnMinSlider.getValue());
        int max = SpellMakingRules.clampMagnitudeMax((int) magnMaxSlider.getValue(), min);
        return new EsmEffect(effectId, skill, attribute, range,
            SpellMakingRules.areaAt((int) areaSlider.getValue(), range),
            SpellMakingRules.durationAt((int) durationSlider.getValue()), min, max);
    }

    public boolean isEditing() {
        return editing;
    }

    // OpenMW spellcreationdialog.cpp:230-276 @ f4bec41 (updateBoxes) via the rules.
    private void refreshRangeAndBoxes() {
        rangeButton.setText(rangeName(range));
        magnitudeBox.setVisible(SpellMakingRules.showMagnitude(mgef));
        durationBox.setVisible(SpellMakingRules.showDuration(mgef, constantEffect));
        areaBox.setVisible(SpellMakingRules.showArea(range));
        box.pack();
    }

    private void packAndCenter() {
        box.pack();
        box.setPosition(getWidth() * 0.5f - box.getWidth() * 0.5f,
            getHeight() * 0.5f - box.getHeight() * 0.5f, Align.bottomLeft);
    }

    /** Sizes the panel to the host group (the editor widget). */
    public void fitTo(float width, float height) {
        setSize(width, height);
        packAndCenter();
    }

    static String rangeName(int range) {
        if (range == MagicRules.EFFECT_RANGE_TOUCH) {
            return "Touch";
        }
        if (range == MagicRules.EFFECT_RANGE_TARGET) {
            return "Target";
        }
        return "Self";
    }

    private Slider slider() {
        return new Slider(0f, SLIDER_MAX, 1f, false, skin);
    }

    private ChangeListener sliderListener(Runnable action) {
        return new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                action.run();
            }
        };
    }

    private Table sliderRow(String caption, Slider first, Label firstValue, Slider second, Label secondValue) {
        Table row = new Table(skin);
        row.add(new Label(caption, skin)).width(80f);
        row.add(first).width(140f);
        row.add(firstValue).width(44f);
        if (second != null) {
            row.add(second).width(140f);
            row.add(secondValue).width(44f);
        }
        return row;
    }
}
