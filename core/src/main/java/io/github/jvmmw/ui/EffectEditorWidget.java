package io.github.jvmmw.ui;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

import com.badlogic.gdx.scenes.scene2d.Group;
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

/**
 * Shared available/used effect editor behind spellmaking and
 * enchanting (OpenMW EffectEditorBase): the player-known effects
 * on the left, the chosen lines on the right. Clicking an
 * available effect runs SpellMakingRules.checkAdd, opens the
 * EffectEditPanel for that line, and reports line changes.
 * TargetSkill/TargetAttribute picks are delegated to the
 * listener; the integrator opens its picker and calls
 * addEffectWithSkill / addEffectWithAttribute / cancelEffectPick.
 */
public final class EffectEditorWidget extends Group {
    public interface Listener {
        /** The used-effect list changed (add, edit, remove, clear). */
        void onEffectsChanged(List<EsmEffect> effects);

        /** A TargetSkill effect needs a skill pick first. */
        void onSkillPickRequested(int effectId);

        /** A TargetAttribute effect needs an attribute pick first. */
        void onAttributePickRequested(int effectId);

        /** A click was refused; tag is a short status key to show. */
        void onAddRefused(String tag);
    }

    private final Skin skin;
    private final Table availableRows;
    private final Table usedRows;
    private final EffectEditPanel editPanel;
    private final List<EsmEffect> used = new ArrayList<>();
    private List<Integer> known = new ArrayList<>();
    private EsmMagicEffect[] byIndex;
    private int mode = SpellMakingRules.MODE_SPELLMAKING;
    private boolean constantEffect;
    private Listener listener;
    private int pendingPickEffectId = -1;
    private int editingIndex = -1;
    private boolean editingIsNew;

    public EffectEditorWidget(Skin skin, Drawable background) {
        this.skin = skin;
        availableRows = new Table(skin);
        usedRows = new Table(skin);
        editPanel = new EffectEditPanel(skin, background);
        editPanel.setListener(new EffectEditPanel.Listener() {
            @Override
            public void onEffectConfirmed(EsmEffect updated) {
                // spellcreationdialog.cpp:935-940 @ f4bec41 (onEffectModified).
                if (editingIndex >= 0 && editingIndex < used.size()) {
                    used.set(editingIndex, updated);
                }
                editingIndex = -1;
                rebuildUsed();
                fireEffectsChanged();
            }

            @Override
            public void onEffectDeleted() {
                // spellcreationdialog.cpp:942-946 @ f4bec41 (onEffectRemoved).
                if (editingIndex >= 0 && editingIndex < used.size()) {
                    used.remove(editingIndex);
                }
                editingIndex = -1;
                rebuildUsed();
                fireEffectsChanged();
            }

            @Override
            public void onEffectCancelled() {
                // spellcreationdialog.cpp:116-123 @ f4bec41 (exit): a new line
                // that was never confirmed is removed again.
                if (editingIsNew && editingIndex >= 0 && editingIndex < used.size()) {
                    used.remove(editingIndex);
                    rebuildUsed();
                    fireEffectsChanged();
                }
                editingIndex = -1;
                editingIsNew = false;
            }
        });

        ScrollPane availableScroll = new ScrollPane(availableRows, skin);
        availableScroll.setFadeScrollBars(false);
        availableScroll.setScrollingDisabled(true, false);
        ScrollPane usedScroll = new ScrollPane(usedRows, skin);
        usedScroll.setFadeScrollBars(false);
        usedScroll.setScrollingDisabled(true, false);

        Table layout = new Table(skin);
        layout.add(new Label("Known effects", skin)).align(Align.center);
        layout.add(new Label("Effects", skin)).align(Align.center).padLeft(12f).row();
        layout.add(availableScroll).width(190f).height(300f).top();
        layout.add(usedScroll).width(290f).height(300f).top().padLeft(12f);
        layout.pack();
        addActor(layout);
        addActor(editPanel);
        setSize(layout.getWidth(), layout.getHeight());
        editPanel.fitTo(getWidth(), getHeight());
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // OpenMW spellcreationdialog.cpp:1019-1026 @ f4bec41 (setConstantEffect).
    public void setConstantEffect(boolean constant) {
        constantEffect = constant;
        if (constant) {
            boolean changed = false;
            for (int i = 0; i < used.size(); i++) {
                EsmEffect line = used.get(i);
                if (line.range != MagicRules.EFFECT_RANGE_SELF) {
                    used.set(i, new EsmEffect(line.effectId, line.skill, line.attribute,
                        MagicRules.EFFECT_RANGE_SELF, 0, line.duration, line.magnMin, line.magnMax));
                    changed = true;
                }
            }
            if (changed) {
                rebuildUsed();
                fireEffectsChanged();
            }
        }
    }

    @Override
    public void setSize(float width, float height) {
        super.setSize(width, height);
        editPanel.fitTo(width, height);
    }

    // Table layout uses setBounds -> sizeChanged, never setSize (see ItemView).
    @Override
    protected void sizeChanged() {
        if (editPanel != null) {
            editPanel.fitTo(getWidth(), getHeight());
        }
    }

    public boolean isConstantEffect() {
        return constantEffect;
    }

    /**
     * Opens the editor for one mode. OpenMW
     * spellcreationdialog.cpp:773-805 @ f4bec41 (startEditing): known
     * effects come from the player's normal spells through
     * SpellMakingRules.knownEffects; the list starts empty.
     */
    public void startEditing(int editorMode, List<Integer> knownEffectIds, EsmMagicEffect[] magicEffects) {
        mode = editorMode;
        known = knownEffectIds == null ? new ArrayList<>() : new ArrayList<>(knownEffectIds);
        byIndex = magicEffects;
        used.clear();
        editingIndex = -1;
        pendingPickEffectId = -1;
        rebuildAvailable();
        rebuildUsed();
        fireEffectsChanged();
    }

    /** Current used lines, in order (a copy). */
    public List<EsmEffect> getEffects() {
        return new ArrayList<>(used);
    }

    /** Drops every used line (EnchantingDialog::resetReference job). */
    public void clearEffects() {
        used.clear();
        editingIndex = -1;
        rebuildUsed();
        fireEffectsChanged();
    }

    // OpenMW spellcreationdialog.cpp:883-933 @ f4bec41 (onAvailableEffectClicked).
    private void onAvailableEffectClicked(int effectId) {
        EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, effectId);
        SpellMakingRules.AddRefusal refusal = SpellMakingRules.checkAdd(used, effectId, mgef, constantEffect);
        switch (refusal) {
            case LIMIT_REACHED -> refuse("limit");
            case NO_ALLOWED_RANGE -> refuse("range");
            case DUPLICATE -> refuse("duplicate");
            case NEEDS_SKILL_PICK -> {
                pendingPickEffectId = effectId;
                if (listener != null) {
                    listener.onSkillPickRequested(effectId);
                }
            }
            case NEEDS_ATTRIBUTE_PICK -> {
                pendingPickEffectId = effectId;
                if (listener != null) {
                    listener.onAttributePickRequested(effectId);
                }
            }
            case OK -> addLine(SpellMakingRules.defaultLine(effectId, -1, -1, mgef, constantEffect));
        }
    }

    /** Completes a TargetSkill pick (setSkill, spellcreationdialog.cpp:330-334 @ f4bec41). */
    public void addEffectWithSkill(int effectId, int skill) {
        pendingPickEffectId = -1;
        EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, effectId);
        addLine(SpellMakingRules.defaultLine(effectId, skill, -1, mgef, constantEffect));
    }

    /** Completes a TargetAttribute pick (setAttribute, spellcreationdialog.cpp:336-340 @ f4bec41). */
    public void addEffectWithAttribute(int effectId, int attribute) {
        pendingPickEffectId = -1;
        EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, effectId);
        addLine(SpellMakingRules.defaultLine(effectId, -1, attribute, mgef, constantEffect));
    }

    /** Abandons a pending skill/attribute pick (onAttributeOrSkillCancel, :875-881). */
    public void cancelEffectPick() {
        pendingPickEffectId = -1;
    }

    private void addLine(EsmEffect line) {
        // spellcreationdialog.cpp:1001-1007 @ f4bec41 (onEffectAdded): the
        // line joins the list first, then the editor opens on it.
        used.add(line);
        editingIndex = used.size() - 1;
        editingIsNew = true;
        rebuildUsed();
        fireEffectsChanged();
        editPanel.openNew(line, MagicRules.mgefAt(byIndex, line.effectId), constantEffect);
    }

    private void refuse(String tag) {
        if (listener != null) {
            listener.onAddRefused(tag);
        }
    }

    private void rebuildAvailable() {
        availableRows.clear();
        for (Integer effectId : known) {
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, effectId);
            String name = SpellMakingRules.displayName(mgef);
            TextButton button = new TextButton(name.isEmpty() ? "Effect" : name, skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    onAvailableEffectClicked(effectId);
                }
            });
            availableRows.add(button).fillX().padBottom(2f).row();
        }
    }

    // OpenMW spellcreationdialog.cpp:948-999 @ f4bec41 (updateEffectsView).
    private void rebuildUsed() {
        usedRows.clear();
        for (int i = 0; i < used.size(); i++) {
            EsmEffect line = used.get(i);
            int index = i;
            TextButton button = new TextButton(effectLineText(line), skin);
            button.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                    // spellcreationdialog.cpp:1009-1017 @ f4bec41 (onEditEffect).
                    if (editPanel.isVisible()) {
                        return;
                    }
                    editingIndex = index;
                    editingIsNew = false;
                    editPanel.openEdit(line, MagicRules.mgefAt(byIndex, line.effectId), constantEffect);
                }
            });
            usedRows.add(button).fillX().padBottom(2f).row();
        }
    }

    private void fireEffectsChanged() {
        if (listener != null) {
            listener.onEffectsChanged(getEffects());
        }
    }

    /** One used-effect row caption: name, range, magnitude/duration/area. */
    public String effectLineText(EsmEffect line) {
        EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, line.effectId);
        StringBuilder text = new StringBuilder(SpellMakingRules.displayName(mgef));
        text.append(" (").append(EffectEditPanel.rangeName(line.range)).append(')');
        if (SpellMakingRules.showMagnitude(mgef)) {
            text.append(" ").append(line.magnMin);
            if (line.magnMax != line.magnMin) {
                text.append('-').append(line.magnMax);
            }
        }
        if (SpellMakingRules.showDuration(mgef, constantEffect)) {
            text.append(" for ").append(line.duration).append("s");
        }
        if (SpellMakingRules.showArea(line.range)) {
            text.append(", area ").append(line.area);
        }
        return text.toString();
    }
}
