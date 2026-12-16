package io.github.jvmmw.actor;

import io.github.jvmmw.debug.DebugVars;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** PlayerStats level-1 base, mercantile seed, clamping, and vanilla tables. */
class PlayerStatsTest {
    @Test
    void personDefaults() {
        float saved = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 0f;
            PlayerStats stats = PlayerStats.person();
            assertEquals(8, stats.attributes.length);
            assertEquals(27, stats.skills.length);
            for (int i = 0; i < stats.attributes.length; i++) {
                assertEquals(40, stats.attribute(i), "attribute " + i);
            }
            for (int i = 0; i < 24; i++) {
                assertEquals(5, stats.skill(i), "skill " + i);
            }
            assertEquals(0, stats.mercantile());
            assertEquals(5, stats.skill(25));
            assertEquals(5, stats.skill(26));
            assertEquals(40, stats.personality());
            assertEquals(40, stats.luck());
        } finally {
            DebugVars.mercantile = saved;
        }
    }

    @Test
    void mercantileSeededFromDebugVar() {
        float saved = DebugVars.mercantile;
        try {
            DebugVars.mercantile = 63.4f;
            assertEquals(63, PlayerStats.person().mercantile());
            DebugVars.mercantile = 63.6f;
            assertEquals(64, PlayerStats.person().mercantile());
        } finally {
            DebugVars.mercantile = saved;
        }
    }

    @Test
    void settersClampAndIgnoreBadIndices() {
        PlayerStats stats = PlayerStats.person();
        stats.setSkill(0, 150);
        assertEquals(100, stats.skill(0));
        stats.setSkill(0, -5);
        assertEquals(0, stats.skill(0));
        stats.setAttribute(6, 250);
        assertEquals(100, stats.personality());
        stats.setAttribute(7, -1);
        assertEquals(0, stats.luck());
        stats.setSkill(24, 42);
        assertEquals(42, stats.mercantile());
        stats.setSkill(-1, 90);
        stats.setSkill(27, 90);
        stats.setAttribute(-1, 90);
        stats.setAttribute(8, 90);
        assertEquals(0, stats.skill(-1));
        assertEquals(0, stats.skill(27));
        assertEquals(0, stats.attribute(-1));
        assertEquals(0, stats.attribute(8));
    }

    @Test
    void vanillaTables() {
        assertEquals(8, PlayerStats.ATTRIBUTE_NAMES.length);
        assertEquals("Strength", PlayerStats.ATTRIBUTE_NAMES[0]);
        assertEquals("Personality", PlayerStats.ATTRIBUTE_NAMES[6]);
        assertEquals("Luck", PlayerStats.ATTRIBUTE_NAMES[7]);
        assertEquals(27, PlayerStats.SKILL_NAMES.length);
        assertEquals("Block", PlayerStats.SKILL_NAMES[0]);
        assertEquals("Mercantile", PlayerStats.SKILL_NAMES[24]);
        assertEquals("HandToHand", PlayerStats.SKILL_NAMES[26]);
        assertEquals(27, PlayerStats.SKILL_GOVERNING.length);
        assertEquals(6, PlayerStats.SKILL_GOVERNING[24]);
        assertEquals(0, PlayerStats.SKILL_GOVERNING[1]);
        assertEquals(3, PlayerStats.SKILL_GOVERNING[0]);
        assertEquals(5, PlayerStats.SKILL_GOVERNING[7]);
        assertEquals(4, PlayerStats.SKILL_GOVERNING[22]);
        assertEquals(1, PlayerStats.SKILL_GOVERNING[16]);
        assertEquals(2, PlayerStats.SKILL_GOVERNING[15]);
    }
}
