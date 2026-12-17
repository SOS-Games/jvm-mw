package io.github.jvmmw.actor;

/**
 * One attribute or skill number: a base value, a modifier pool fed by
 * fortify effects, and a damage pool fed by damage and drain effects.
 * Readers see the modified value, base minus damage plus modifier,
 * floored at zero. Port of OpenMW AttributeValue in stat.cpp.
 */
public class AttributeValue {
    private float base;
    private float modifier;
    private float damage;

    // OpenMW stat.cpp:119-124 @ f4bec41
    public AttributeValue() {
        this(0f);
    }

    public AttributeValue(float base) {
        this.base = base;
        this.modifier = 0f;
        this.damage = 0f;
    }

    // OpenMW stat.cpp:126-129 @ f4bec41
    public final float getModified() {
        return Math.max(0f, base - damage + modifier);
    }

    // OpenMW stat.cpp:130-133 @ f4bec41
    public final float getBase() {
        return base;
    }

    // OpenMW stat.cpp:134-137 @ f4bec41
    public final float getModifier() {
        return modifier;
    }

    // OpenMW stat.cpp:172-175 @ f4bec41
    public final float getDamage() {
        return damage;
    }

    // OpenMW stat.cpp:139-147 @ f4bec41
    public void setBase(float value, boolean clearModifier) {
        base = value;
        if (clearModifier) {
            modifier = 0f;
            damage = 0f;
        }
    }

    public void setBase(float value) {
        setBase(value, false);
    }

    // OpenMW stat.cpp:149-158 @ f4bec41: a negative modifier becomes plain damage.
    public void setModifier(float mod) {
        if (mod < 0f) {
            modifier = 0f;
            damage -= mod;
        } else {
            modifier = mod;
        }
    }

    // OpenMW stat.cpp:160-163 @ f4bec41
    public void damage(float amount) {
        damage += amount;
    }

    // OpenMW stat.cpp:164-170 @ f4bec41
    public void restore(float amount) {
        if (damage <= 0f) {
            return;
        }
        damage -= Math.min(damage, amount);
    }
}
