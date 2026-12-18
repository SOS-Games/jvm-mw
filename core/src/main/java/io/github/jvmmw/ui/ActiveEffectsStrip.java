package io.github.jvmmw.ui;

import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.esm.EffectDisplayText;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.SpellMakingRules;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Active-effect icon strip (OpenMW SpellIcons): one 16px icon
 * per live effect id, position-ordered, fading near expiry.
 * Icons come from the injected texture provider (the HUD's
 * icon cache); without a texture a text chip shows instead.
 * Tooltip text is rebuilt per update and kept in descriptions
 * for the host HUD to display, since Java has no tooltip layer
 * yet. Unit words resolve through the injected GMST lookup.
 */
public final class ActiveEffectsStrip extends Group {
    /** Vanilla GMST fMagicStartIconBlink (spellicons.cpp:10 @ f4bec411 @ f4bec41). */
    public static final float FADE_TIME = 5f;
    private static final float SIZE = 16f;
    private static final float OFFSET = 2f;

    private final Skin skin;
    private final Table layout;
    private final Map<Integer, Image> icons = new LinkedHashMap<>();
    private final Map<Integer, Label> chips = new LinkedHashMap<>();
    private final Map<Integer, String> descriptions = new LinkedHashMap<>();
    private Function<Integer, TextureRegion> iconProvider = effectId -> null;
    private Function<String, String> unitText = key -> key;
    private String[] skillNames;
    private String[] attributeNames;

    public ActiveEffectsStrip(Skin skin) {
        this.skin = skin;
        layout = new Table(skin);
        layout.setPosition(OFFSET, OFFSET);
        addActor(layout);
    }

    /** Injects effect-id to icon texture resolution (the HUD icon cache). */
    public void setIconProvider(Function<Integer, TextureRegion> provider) {
        iconProvider = provider == null ? effectId -> null : provider;
    }

    /** Injects GMST unit-word resolution for magnitude text. */
    public void setUnitText(Function<String, String> unitLookup) {
        unitText = unitLookup == null ? key -> key : unitLookup;
    }

    /** Skill names by index for the description suffix (spellicons.cpp:139-143 @ f4bec41). */
    public void setSkillNames(String[] names) {
        skillNames = names;
    }

    /** Attribute names by index for the description suffix (spellicons.cpp:144-148 @ f4bec41). */
    public void setAttributeNames(String[] names) {
        attributeNames = names;
    }

    private static String nameAt(String[] names, int index) {
        return names != null && index >= 0 && index < names.length ? names[index] : null;
    }

    /** Tooltip text per live effect id, from the last update. */
    public Map<Integer, String> descriptions() {
        return new LinkedHashMap<>(descriptions);
    }

    /**
     * Rebuilds the strip from the player's live effects. OpenMW
     * spellicons.cpp:88-168 @ f4bec41 (updateWidgets): applied effects
     * with time left only, deduped by effect id in first-seen
     * order, alpha fading inside the blink window.
     */
    public void update(List<EffectInstance> activeEffects, EsmMagicEffect[] byIndex,
                       Function<String, String> sourceNameOf, boolean showDuration) {
        Map<Integer, List<EffectInstance>> byEffect = new LinkedHashMap<>();
        if (activeEffects != null) {
            for (EffectInstance effect : activeEffects) {
                if (effect == null || effect.timeLeft <= 0f) {
                    continue;
                }
                byEffect.computeIfAbsent(effect.effectId, key -> new ArrayList<>()).add(effect);
            }
        }
        descriptions.clear();
        layout.clearChildren();
        icons.keySet().retainAll(byEffect.keySet());
        chips.keySet().retainAll(byEffect.keySet());
        for (Image stray : new ArrayList<>(icons.values())) {
            if (stray.getParent() == layout) {
                stray.remove();
            }
        }
        for (Label stray : new ArrayList<>(chips.values())) {
            if (stray.getParent() == layout) {
                stray.remove();
            }
        }

        for (Map.Entry<Integer, List<EffectInstance>> entry : byEffect.entrySet()) {
            int effectId = entry.getKey();
            EffectInstance first = entry.getValue().get(0);
            EsmMagicEffect mgef = MagicRules.mgefAt(byIndex, effectId);
            TextureRegion texture = iconProvider.apply(effectId);
            if (texture != null) {
                Image icon = icons.get(effectId);
                if (icon == null) {
                    icon = new Image(texture);
                    icon.setSize(SIZE, SIZE);
                    icons.put(effectId, icon);
                }
                float alpha = 1f;
                if (first.durationTotal >= FADE_TIME && FADE_TIME > 0f) {
                    alpha = Math.min(first.timeLeft / FADE_TIME, 1f);
                }
                icon.setColor(1f, 1f, 1f, alpha);
                layout.add(icon).size(SIZE).padRight(OFFSET);
            } else {
                Label chip = chips.get(effectId);
                if (chip == null) {
                    chip = new Label(chipText(mgef), skin);
                    chips.put(effectId, chip);
                }
                layout.add(chip).padRight(OFFSET);
            }
            descriptions.put(effectId, buildDescription(entry.getValue(), mgef, sourceNameOf, showDuration));
        }
        layout.pack();
        setSize(layout.getWidth() + OFFSET * 2f, SIZE + OFFSET * 2f);
    }

    // OpenMW spellicons.cpp:133-151 @ f4bec41: source name, skill/attribute
    // suffix, magnitude text, optional duration, one line each.
    private String buildDescription(List<EffectInstance> group, EsmMagicEffect mgef,
                                    Function<String, String> sourceNameOf, boolean showDuration) {
        StringBuilder text = new StringBuilder();
        String effectName = SpellMakingRules.displayName(mgef);
        for (EffectInstance effect : group) {
            if (text.length() > 0) {
                text.append('\n');
            }
            String source = sourceNameOf == null ? null : sourceNameOf.apply(effect.sourceId);
            text.append(source == null || source.isEmpty() ? effectName : source);
            if (mgef != null && (mgef.flags & SpellMakingRules.FLAG_TARGET_SKILL) != 0 && effect.skill >= 0) {
                String skillName = nameAt(skillNames, effect.skill);
                text.append(" (").append(skillName == null ? "skill " + effect.skill : skillName).append(')');
            }
            if (mgef != null && (mgef.flags & SpellMakingRules.FLAG_TARGET_ATTRIBUTE) != 0 && effect.attribute >= 0) {
                String attributeName = nameAt(attributeNames, effect.attribute);
                text.append(" (").append(attributeName == null ? "attribute " + effect.attribute : attributeName)
                    .append(')');
            }
            // Magnitude display type is not parsed into EsmMagicEffect yet;
            // points are the fallback until the MDT field lands.
            text.append(EffectDisplayText.magnitudeText(effect.lastRolled, EffectDisplayText.MDT_POINTS, unitText));
            if (showDuration && effect.timeLeft > -1f) {
                text.append(EffectDisplayText.durationString(effect.timeLeft, "Duration"));
            }
        }
        return text.toString();
    }

    private static String chipText(EsmMagicEffect mgef) {
        String name = SpellMakingRules.displayName(mgef);
        if (name.length() <= 2) {
            return name.isEmpty() ? "?" : name;
        }
        return "" + Character.toUpperCase(name.charAt(0)) + Character.toLowerCase(name.charAt(1));
    }

    /** Positions the strip's bottom-left corner (HUD placement). */
    public void placeAt(float x, float y) {
        setPosition(x, y);
    }

}
