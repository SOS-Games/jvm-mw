package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmSpell;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectilePoolFxTest {
    @Test
    void elementIndexMapsDamageKinds() {
        assertEquals(0, ProjectilePool.elementIndex(14));
        assertEquals(1, ProjectilePool.elementIndex(16));
        assertEquals(2, ProjectilePool.elementIndex(15));
        assertEquals(3, ProjectilePool.elementIndex(23));
        assertEquals(3, ProjectilePool.elementIndex(27));
        assertEquals(4, ProjectilePool.elementIndex(75));
        assertEquals(4, ProjectilePool.elementIndex(0));
    }

    @Test
    void spellElementUsesFirstLine() {
        EsmSpell spell = new EsmSpell();
        assertEquals(4, ProjectilePool.spellElement(spell));
        assertEquals(4, ProjectilePool.spellElement((EsmSpell) null));
        spell.effects.add(new EsmEffect(15, 0, -1, 2, 0, 1, 2, 20));
        assertEquals(2, ProjectilePool.spellElement(spell));
    }

    // Velocities from the two user reports: lookDir at yaw=-206.6 pitch=28.6
    // aimed the arrow mesh left; yaw=-84.9 pitch=47 aimed it right. The raw
    // ammo tip on local +Y must track the velocity at every facing.
    private static final float[][] FLIGHT_CASES = {
        {0.390f, 0.478f, -0.785f},
        {-0.679f, 0.731f, 0.061f},
        {0f, 0f, -1f},
        {1f, 0f, 0f},
        {-1f, 0f, 0f},
        {0f, 0f, 1f},
        {0.2f, -0.9f, 0.3f},
        {0.02f, 0.99f, 0.1f},
    };

    @Test
    void arrowTipFollowsVelocity() {
        Vector3 fwd = new Vector3(), x = new Vector3(), y = new Vector3(), z = new Vector3();
        Vector3 tip = new Vector3(), zero = new Vector3(), want = new Vector3();
        Matrix4 mat = new Matrix4();
        for (float[] v : FLIGHT_CASES) {
            want.set(v[0], v[1], v[2]).nor();
            ProjectilePool.flightBasis(v[0], v[1], v[2], true, fwd, x, y, z);
            ProjectilePool.setBasisColumns(mat, x, y, z, zero);
            tip.set(0f, 1f, 0f).mul(mat);
            assertEquals(want.x, tip.x, 1e-4f, "tip x for velocity " + want);
            assertEquals(want.y, tip.y, 1e-4f, "tip y for velocity " + want);
            assertEquals(want.z, tip.z, 1e-4f, "tip z for velocity " + want);
            ProjectilePool.flightBasis(v[0], v[1], v[2], false, fwd, x, y, z);
            ProjectilePool.setBasisColumns(mat, x, y, z, zero);
            tip.set(0f, 0f, -1f).mul(mat);
            assertEquals(want.x, tip.x, 1e-4f, "bolt tip x for velocity " + want);
            assertEquals(want.y, tip.y, 1e-4f, "bolt tip y for velocity " + want);
            assertEquals(want.z, tip.z, 1e-4f, "bolt tip z for velocity " + want);
        }
    }

    @Test
    void arrowTipSurvivesHolderChain() {
        SceneNode cellRoot = new SceneNode();
        cellRoot.local.setToRotation(1, 0, 0, -90);
        ProjectilePool pool = new ProjectilePool();
        pool.attach(cellRoot);
        SceneNode holder = cellRoot.children.get(0);
        SceneNode slotNode = new SceneNode();
        holder.addChild(slotNode);
        Vector3 fwd = new Vector3(), x = new Vector3(), y = new Vector3(), z = new Vector3();
        Vector3 tip = new Vector3(), zero = new Vector3(), want = new Vector3();
        Matrix4 mat = new Matrix4();
        for (float[] v : FLIGHT_CASES) {
            want.set(v[0], v[1], v[2]).nor();
            ProjectilePool.flightBasis(v[0], v[1], v[2], true, fwd, x, y, z);
            ProjectilePool.setBasisColumns(mat, x, y, z, zero);
            slotNode.local.set(mat);
            cellRoot.updateWorld(new Matrix4());
            tip.set(0f, 1f, 0f).mul(slotNode.world);
            assertEquals(want.x, tip.x, 1e-4f, "chain tip x for velocity " + want);
            assertEquals(want.y, tip.y, 1e-4f, "chain tip y for velocity " + want);
            assertEquals(want.z, tip.z, 1e-4f, "chain tip z for velocity " + want);
        }
    }
}
