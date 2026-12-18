package io.github.jvmmw.actor;

/**
 * One aggregated magic-effect parameter pool: an integer base plus a
 * float modifier, merged with 1/1024 truncation on the modifier.
 * OpenMW MWMechanics::EffectParam (magiceffects.cpp @ f4bec41).
 */
public final class EffectParam {
    private int base;
    private float modifier;

    public EffectParam() {
    }

    // magiceffects.cpp:65-68 @ f4bec41
    public float getMagnitude() {
        return base + modifier;
    }

    // magiceffects.cpp:70-73 @ f4bec41
    public void modifyBase(int diff) {
        base += diff;
    }

    // magiceffects.cpp:75-78 @ f4bec41
    public int getBase() {
        return base;
    }

    // magiceffects.cpp:80-83 @ f4bec41
    public void setBase(int base) {
        this.base = base;
    }

    // magiceffects.cpp:85-88 @ f4bec41
    public void setModifier(float mod) {
        modifier = mod;
    }

    // magiceffects.cpp:90-93 @ f4bec41
    public float getModifier() {
        return modifier;
    }

    // magiceffects.cpp:101-107 @ f4bec41 (operator+=)
    public void add(EffectParam param) {
        addValues(param.base, param.modifier);
    }

    // magiceffects.cpp:109-115 @ f4bec41 (operator-=)
    public void subtract(EffectParam param) {
        addValues(-param.base, -param.modifier);
    }

    /** Adds raw base and modifier pools, then truncates (the operator bodies above). */
    public void addValues(int baseDiff, float modDiff) {
        modifier += modDiff;
        base += baseDiff;
        truncate();
    }

    // magiceffects.cpp:19-23 @ f4bec41
    private void truncate() {
        modifier = (int) (modifier * 1024f) / 1024f;
    }
}
