package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

// A shot the pool refuses never flies, so it can never become a spent
// projectile in a victim store: spawn answers false and no slot is
// spent (ProjectilePool.spawn; the player caller reads the refusal
// before consuming its ammo unit). Headless: an unattached pool has
// no holder and refuses every spawn without touching GL.
class SpentProjectilePoolTest {

    @Test
    void unattachedPoolRefusesArrowAndBoltWithoutSpendingSlot() {
        ProjectilePool pool = new ProjectilePool();
        boolean arrowSpawned = pool.spawn(0f, 0f, 0f, 1f, 0f, 0f, 1.0, 10, 10, 10, 10,
            1f, 1f, 0.5f, 0f, 0f, null, null, null);
        boolean boltSpawned = pool.spawnBolt(0f, 0f, 0f, 1f, 0f, 0f, null, null,
            40f, 40f, 1f, 100f, null);
        assertFalse(arrowSpawned);
        assertFalse(boltSpawned);
        assertEquals(0, pool.activeShots());
    }

    @Test
    void clearOnRefusingPoolLeavesNoActiveShots() {
        ProjectilePool pool = new ProjectilePool();
        pool.clear();
        assertEquals(0, pool.activeShots());
    }
}
