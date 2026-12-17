package io.github.jvmmw.actor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** AttributeValue pool math, by hand from OpenMW stat.cpp @ f4bec41. */
class AttributeValueTest {
    @Test
    void modifiedIsBaseMinusDamagePlusModifierFlooredAtZero() {
        // stat.cpp:126-129: max(0, base - damage + modifier).
        AttributeValue value = new AttributeValue(40);
        value.damage(15);
        value.setModifier(10);
        assertEquals(35f, value.getModified(), 0.0001f);
        value.damage(60);
        assertEquals(0f, value.getModified(), 0.0001f);
    }

    @Test
    void negativeModifierBecomesDamage() {
        // stat.cpp:149-158: setModifier(-7) zeroes the modifier and adds 7 damage.
        AttributeValue value = new AttributeValue(40);
        value.setModifier(5);
        assertEquals(45f, value.getModified(), 0.0001f);
        value.setModifier(5 - 12);
        assertEquals(0f, value.getModifier(), 0.0001f);
        assertEquals(7f, value.getDamage(), 0.0001f);
        assertEquals(33f, value.getModified(), 0.0001f);
    }

    @Test
    void restoreStopsAtZeroDamage() {
        // stat.cpp:164-170: restore takes min(current damage, amount) off the pool.
        AttributeValue value = new AttributeValue(40);
        value.damage(15);
        value.restore(20);
        assertEquals(0f, value.getDamage(), 0.0001f);
        assertEquals(40f, value.getModified(), 0.0001f);
        value.restore(5);
        assertEquals(0f, value.getDamage(), 0.0001f);
    }

    @Test
    void setBaseClearModifierWipesBothPools() {
        // stat.cpp:139-147.
        AttributeValue value = new AttributeValue(40);
        value.damage(15);
        value.setModifier(10);
        value.setBase(50, false);
        assertEquals(45f, value.getModified(), 0.0001f);
        value.setBase(50, true);
        assertEquals(0f, value.getModifier(), 0.0001f);
        assertEquals(0f, value.getDamage(), 0.0001f);
        assertEquals(50f, value.getModified(), 0.0001f);
    }

    @Test
    void skillValueCarriesProgress() {
        SkillValue skill = new SkillValue(30);
        assertEquals(0f, skill.getProgress(), 0.0001f);
        skill.setProgress(12.5f);
        assertEquals(12.5f, skill.getProgress(), 0.0001f);
        assertEquals(30f, skill.getModified(), 0.0001f);
    }
}
