package io.github.jvmmw.render;

import io.github.jvmmw.render.EffectManager.Effect;
import io.github.jvmmw.render.EffectManager.EffectAnimationTime;
import io.github.jvmmw.render.EffectManager.SceneSource;
import io.github.jvmmw.render.EffectManager.TextureMode;
import io.github.jvmmw.render.EffectManager.TextureOverrider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectManagerTest {
    private static SceneSource sourceWithLengths(float... lengths) {
        int[] next = {0};
        return model -> new SceneSource.Built(new SceneNode(),
            lengths[Math.min(next[0]++, lengths.length - 1)]);
    }

    @Test
    void animationClockAddsAndResets() {
        // animation.cpp:2052-2065: time starts 0, addTime accumulates, resetTime assigns.
        EffectAnimationTime clock = new EffectAnimationTime();
        assertEquals(0f, clock.getTime(), 1e-6f);
        clock.addTime(0.5f);
        clock.addTime(0.25f);
        assertEquals(0.75f, clock.getValue(), 1e-6f);
        clock.resetTime(0.1f);
        assertEquals(0.1f, clock.getTime(), 1e-6f);
    }

    @Test
    void effectExpiresAtMaxLength() {
        // Max length 2.0, steps of 0.5: t = 0.5, 1.0, 1.5 still live;
        // t = 2.0 >= 2.0 removes (effectmanager.cpp:96-108).
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, sourceWithLengths(2f));
        Effect effect = manager.addEffect("meshes/effect/test.nif", "textures/tx.dds", 1, 2, 3, 2f);
        assertEquals(1, manager.activeCount());
        assertEquals(1, parent.children.size());
        assertEquals(1f, effect.posX, 0f);
        assertEquals(2f, effect.scale, 0f);

        manager.update(0.5f);
        manager.update(0.5f);
        manager.update(0.5f);
        assertEquals(1, manager.activeCount(), "t=1.5 < 2.0 stays");
        manager.update(0.5f);
        assertEquals(0, manager.activeCount(), "t=2.0 >= 2.0 expires");
        assertEquals(0, parent.children.size());
        assertTrue(effect.transform.parent == null);
    }

    @Test
    void zeroLengthExpiresOnFirstUpdate() {
        // Max length 0 (no controllers): getTime() 0 >= 0 expires even at dt 0.
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, SceneSource.EMPTY);
        manager.addEffect("meshes/effect/none.nif", "", 0, 0, 0, 1f);
        assertEquals(1, manager.activeCount());
        manager.update(0f);
        assertEquals(0, manager.activeCount());
    }

    @Test
    void loopingKeepsRemainder() {
        // Max 2.0. dt 2.5 -> t=2.5 >= 2.0, remainder 2.5-2.0 = 0.5 kept (cpp:101-102).
        // Next dt 1.6 -> t=0.5+1.6=2.1, remainder 0.1. Never removed.
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, sourceWithLengths(2f));
        Effect effect = manager.addEffect("meshes/effect/loop.nif", "", 0, 0, 0, 1f,
            true, true, "loop", true);
        manager.update(2.5f);
        assertEquals(1, manager.activeCount());
        assertEquals(0.5f, effect.animTime.getTime(), 1e-6f);
        manager.update(1.6f);
        assertEquals(1, manager.activeCount());
        assertEquals(0.1f, effect.animTime.getTime(), 1e-6f);
        assertSame(parent, effect.transform.parent);
    }

    @Test
    void removeEffectByIdRemovesOnlyMatches() {
        // removeEffect erases every effect with the id and detaches it (cpp:78-88).
        // Empty id matches effects added with the default empty id.
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, sourceWithLengths(10f));
        manager.addEffect("a.nif", "", 0, 0, 0, 1f, true, true, "fire", false);
        manager.addEffect("b.nif", "", 0, 0, 0, 1f, true, true, "frost", false);
        manager.addEffect("c.nif", "", 0, 0, 0, 1f);

        assertEquals(1, manager.removeEffect("fire"));
        assertEquals(2, manager.activeCount());
        assertEquals(2, parent.children.size());
        assertEquals(0, manager.removeEffect("missing"));
        assertEquals(2, manager.activeCount());
        assertEquals(1, manager.removeEffect(""));
        assertEquals(1, manager.activeCount());
        assertEquals("frost", manager.effects().get(0).effectId);
    }

    @Test
    void clearDetachesEverything() {
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, sourceWithLengths(10f));
        manager.addEffect("a.nif", "", 0, 0, 0, 1f);
        manager.addEffect("b.nif", "", 5, 0, 0, 1f);
        manager.clear();
        assertEquals(0, manager.activeCount());
        assertEquals(0, parent.children.size());
    }

    @Test
    void textureOverrideSelectionFollowsMagicFlag() {
        // effectmanager.cpp:57-60: isMagicVFX -> overrideFirstRootTexture,
        // else overrideTexture. util.cpp:52: empty texture applies neither.
        String[] seen = new String[2];
        TextureOverrider recording = new TextureOverrider() {
            @Override
            public void overrideFirstRootTexture(String texture, SceneNode node) {
                seen[0] = texture;
            }

            @Override
            public void overrideTexture(String texture, SceneNode node) {
                seen[1] = texture;
            }
        };
        EffectManager manager = new EffectManager(new SceneNode(), sourceWithLengths(10f), recording);

        Effect magic = manager.addEffect("m.nif", "Textures\\Glow.TGA", 0, 0, 0, 1f, true, true, "", false);
        assertEquals(TextureMode.FIRST_ROOT, magic.textureMode);
        assertTrue(magic.textureApplied);
        assertEquals("textures/glow.tga", seen[0]);

        Effect plain = manager.addEffect("p.nif", "textures/plain.dds", 0, 0, 0, 1f, false, false, "", false);
        assertEquals(TextureMode.ALL, plain.textureMode);
        assertTrue(plain.textureApplied);
        assertEquals("textures/plain.dds", seen[1]);
        assertFalse(plain.useAmbientLight);

        Effect empty = manager.addEffect("e.nif", "", 0, 0, 0, 1f, true, true, "", false);
        assertFalse(empty.textureApplied, "empty override is a no-op (util.cpp:52-53)");
        assertEquals(TextureMode.FIRST_ROOT, EffectManager.textureModeFor(true));
        assertEquals(TextureMode.ALL, EffectManager.textureModeFor(false));
    }

    @Test
    void transformCarriesPositionAndScale() {
        // cpp:47-50: PositionAttitudeTransform at worldPosition, uniform scale.
        // Local matrix must map the instance origin to the world position.
        SceneNode parent = new SceneNode();
        EffectManager manager = new EffectManager(parent, sourceWithLengths(10f));
        Effect effect = manager.addEffect("m.nif", "", 10, 20, 30, 3f);
        com.badlogic.gdx.math.Vector3 origin = new com.badlogic.gdx.math.Vector3(1, 0, 0).mul(effect.transform.local);
        // T * S applied to (1,0,0): scale first (3,0,0), then translate -> (13,20,30).
        assertEquals(13f, origin.x, 1e-5f);
        assertEquals(20f, origin.y, 1e-5f);
        assertEquals(30f, origin.z, 1e-5f);
        assertEquals(1, effect.transform.children.size());
    }
}
