/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Free world effects: one dedicated scene node each, spawned at a world
 * position with a uniform scale, aged by a shared animation clock, and
 * removed when the clock reaches the node's longest controller length
 * (or wrapped with the remainder kept when looping). Effects attached to
 * another object are not managed here.
 *
 * <p>Headless by design: building the model node and applying the texture
 * override sit behind {@link SceneSource} and {@link TextureOverrider} so
 * spawn/expire logic is unit-testable without GL. The parent wires real
 * builders in and calls {@link #update(float)} once per frame.
 */
public final class EffectManager {

    /** Which {@code overrideTexture} path an effect takes (util.cpp:43-73). */
    public enum TextureMode {
        /** isMagicVFX: only nodes flagged overrideFx==1 (util.cpp:18-48). */
        FIRST_ROOT,
        /** Not magic VFX: the whole instance root (util.cpp:50-73). */
        ALL
    }

    /** Builds the instance node for a model path and reports its longest controller length. */
    public interface SceneSource {
        Built build(String model);

        /** A built instance plus its max controller length; node may be null (empty instance). */
        final class Built {
            public final SceneNode node;
            public final float maxControllerLength;

            public Built(SceneNode node, float maxControllerLength) {
                this.node = node;
                this.maxControllerLength = maxControllerLength;
            }
        }

        /** Safe default: empty instance, zero length (expires on the first update). */
        SceneSource EMPTY = model -> new Built(null, 0f);
    }

    /**
     * GL touchpoint for the texture override. OpenMW copies the node state
     * set and sets the diffuse texture with OVERRIDE on it (util.cpp:63-72);
     * here the parent records or applies the path on its own meshes.
     * The default does nothing.
     */
    public interface TextureOverrider {
        void overrideFirstRootTexture(String texture, SceneNode node);

        void overrideTexture(String texture, SceneNode node);

        TextureOverrider NOOP = new TextureOverrider() {
            @Override
            public void overrideFirstRootTexture(String texture, SceneNode node) {
            }

            @Override
            public void overrideTexture(String texture, SceneNode node) {
            }
        };
    }

    /**
     * Animation clock shared by every controller of one effect
     * (animation.hpp:57-73, animation.cpp:2047-2065).
     */
    public static final class EffectAnimationTime {
        private float time;

        // OpenMW apps/openmw/mwrender/animation.cpp:2047-2050 @ f4bec41
        public float getValue() {
            return time;
        }

        // OpenMW apps/openmw/mwrender/animation.cpp:2052-2055 @ f4bec41
        public void addTime(float duration) {
            time += duration;
        }

        // OpenMW apps/openmw/mwrender/animation.cpp:2057-2060 @ f4bec41
        public void resetTime(float time) {
            this.time = time;
        }

        // OpenMW apps/openmw/mwrender/animation.cpp:2062-2065 @ f4bec41
        public float getTime() {
            return time;
        }
    }

    /** One live free effect (effectmanager.hpp:49-56). */
    public static final class Effect {
        public final String effectId;
        public final String model;
        public final float maxControllerLength;
        public final boolean loop;
        public final boolean isMagicVFX;
        public final boolean useAmbientLight;
        public final float posX;
        public final float posY;
        public final float posZ;
        public final float scale;
        /** Normalized override texture path as passed to the branch below. */
        public final String textureOverride;
        public final TextureMode textureMode;
        /** False when the override texture is empty: overrideTexture returns early (util.cpp:52-53). */
        public final boolean textureApplied;
        public final EffectAnimationTime animTime = new EffectAnimationTime();
        /** Position+uniform-scale wrapper hung on the parent; holds the instance node. */
        public final SceneNode transform;

        private Effect(String effectId, String model, float maxControllerLength, boolean loop,
                       boolean isMagicVFX, boolean useAmbientLight,
                       float posX, float posY, float posZ, float scale,
                       String textureOverride, TextureMode textureMode, boolean textureApplied,
                       SceneNode transform) {
            this.effectId = effectId;
            this.model = model;
            this.maxControllerLength = maxControllerLength;
            this.loop = loop;
            this.isMagicVFX = isMagicVFX;
            this.useAmbientLight = useAmbientLight;
            this.posX = posX;
            this.posY = posY;
            this.posZ = posZ;
            this.scale = scale;
            this.textureOverride = textureOverride;
            this.textureMode = textureMode;
            this.textureApplied = textureApplied;
            this.transform = transform;
        }
    }

    private final SceneNode parent;
    private final SceneSource source;
    private final TextureOverrider overrider;
    private final List<Effect> effects = new ArrayList<>();

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:19-23 @ f4bec41
    public EffectManager(SceneNode parent, SceneSource source) {
        this(parent, source, TextureOverrider.NOOP);
    }

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:19-23 @ f4bec41
    public EffectManager(SceneNode parent, SceneSource source, TextureOverrider overrider) {
        this.parent = parent;
        this.source = source != null ? source : SceneSource.EMPTY;
        this.overrider = overrider != null ? overrider : TextureOverrider.NOOP;
    }

    /** Ambient intensity of the VFX light model (util.cpp:80-85: {1,1,1,1}). */
    public static final float VFX_AMBIENT_INTENSITY = 1f;

    /**
     * Add an effect. When it finishes playing it is removed automatically.
     * Coordinates are OpenMW world axes (x, y, z-up); the parent's scene
     * root converts, exactly as the osg parent did.
     */
    // OpenMW apps/openmw/mwrender/effectmanager.cpp:30-74 @ f4bec41
    public Effect addEffect(String model, String textureOverride,
                            float worldX, float worldY, float worldZ, float scale,
                            boolean isMagicVFX, boolean useAmbientLight, String effectId, boolean loop) {
        SceneSource.Built built = source.build(model);
        SceneNode node = built != null && built.node != null ? built.node : new SceneNode();
        float maxControllerLength = built != null ? built.maxControllerLength : 0f;
        // effectmanager.cpp:36 setNodeMask(Mask_Effect): no mask in the Java scene; skipped.

        String normalizedTexture = normalizeTexture(textureOverride);
        TextureMode mode = textureModeFor(isMagicVFX);
        boolean applied = textureApplies(normalizedTexture);

        SceneNode transform = new SceneNode();
        transform.name = "effect";
        transform.local.setToTranslation(worldX, worldY, worldZ).scale(scale, scale, scale);
        transform.addChild(node);

        // Controller sources assigned to the effect clock (effectmanager.cpp:54-55);
        // headless, the clock reference on the Effect above is that assignment.
        if (mode == TextureMode.FIRST_ROOT) {
            overrider.overrideFirstRootTexture(normalizedTexture, node);
        } else {
            overrider.overrideTexture(normalizedTexture, node);
        }

        if (parent != null) {
            parent.addChild(transform);
            transform.moved = true;
        }
        // useAmbientLight attaches the shared {1,1,1,1} VFX light model
        // (effectmanager.cpp:64-69, util.cpp:80-85); recorded on the Effect,
        // applied by the parent's shader state. setUpNormalsRT (cpp:71) has
        // no Java equivalent; skipped.
        Effect effect = new Effect(effectId != null ? effectId : "", model, maxControllerLength, loop,
            isMagicVFX, useAmbientLight, worldX, worldY, worldZ, scale,
            normalizedTexture, mode, applied, transform);
        effects.add(effect);
        return effect;
    }

    /** Defaults: isMagicVFX and useAmbientLight true, empty effect id, no loop (effectmanager.hpp:37-39). */
    public Effect addEffect(String model, String textureOverride,
                            float worldX, float worldY, float worldZ, float scale) {
        return addEffect(model, textureOverride, worldX, worldY, worldZ, scale, true, true, "", false);
    }

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:76-89 @ f4bec41
    public int removeEffect(String effectId) {
        String id = effectId != null ? effectId : "";
        int removed = 0;
        for (int i = effects.size() - 1; i >= 0; i--) {
            Effect effect = effects.get(i);
            if (id.equals(effect.effectId)) {
                effect.transform.removeFromParent();
                effects.remove(i);
                removed++;
            }
        }
        return removed;
    }

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:91-114 @ f4bec41
    public void update(float dt) {
        for (int i = effects.size() - 1; i >= 0; i--) {
            Effect effect = effects.get(i);
            effect.animTime.addTime(dt);
            if (effect.animTime.getTime() >= effect.maxControllerLength) {
                if (effect.loop) {
                    float remainder = effect.animTime.getTime() - effect.maxControllerLength;
                    effect.animTime.resetTime(remainder);
                } else {
                    effect.transform.removeFromParent();
                    effects.remove(i);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:116-123 @ f4bec41
    public void clear() {
        for (Effect effect : effects) {
            effect.transform.removeFromParent();
        }
        effects.clear();
    }

    /** Live effects in spawn order (read-only view for the parent/tests). */
    public List<Effect> effects() {
        return Collections.unmodifiableList(effects);
    }

    public int activeCount() {
        return effects.size();
    }

    // OpenMW apps/openmw/mwrender/effectmanager.cpp:57-60 @ f4bec41
    public static TextureMode textureModeFor(boolean isMagicVFX) {
        return isMagicVFX ? TextureMode.FIRST_ROOT : TextureMode.ALL;
    }

    // OpenMW apps/openmw/mwrender/util.cpp:50-53 @ f4bec41
    public static boolean textureApplies(String normalizedTexture) {
        return normalizedTexture != null && !normalizedTexture.isEmpty();
    }

    /**
     * VFS normalization of the override path (util.cpp:58,54-55 corrected
     * path lookup): slashes unified, lowercased. The .dds/background-dir
     * correction needs the VFS, which the headless default omits; the
     * overrider receives this normalized path.
     */
    public static String normalizeTexture(String texture) {
        if (texture == null) {
            return "";
        }
        return texture.replace('\\', '/').toLowerCase(Locale.ROOT);
    }
}
