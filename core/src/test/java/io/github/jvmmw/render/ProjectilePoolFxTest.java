package io.github.jvmmw.render;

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
}
