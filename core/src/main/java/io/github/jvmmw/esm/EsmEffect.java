package io.github.jvmmw.esm;

/**
 * One potion effect from an ENAM subrecord: what it does (effect id), the
 * skill or attribute it targets, its range and area, how long it lasts,
 * and its low and high magnitudes.
 */
public final class EsmEffect {
    public final int effectId;
    public final int skill;
    public final int attribute;
    public final int range;
    public final int area;
    public final int duration;
    public final int magnMin;
    public final int magnMax;

    public EsmEffect(int effectId, int skill, int attribute, int range, int area,
                     int duration, int magnMin, int magnMax) {
        this.effectId = effectId;
        this.skill = skill;
        this.attribute = attribute;
        this.range = range;
        this.area = area;
        this.duration = duration;
        this.magnMin = magnMin;
        this.magnMax = magnMax;
    }
}
