package io.github.jvmmw.actor;

/**
 * A skill number: the attribute pools plus the use-based progress
 * counter. Port of OpenMW SkillValue in stat.cpp. Nothing fills the
 * progress yet; skill training is a later pass.
 */
public final class SkillValue extends AttributeValue {
    private float progress;

    // OpenMW stat.cpp:191-194 @ f4bec41
    public SkillValue() {
        super();
    }

    public SkillValue(float base) {
        super(base);
    }

    // OpenMW stat.cpp:196-199 @ f4bec41
    public float getProgress() {
        return progress;
    }

    // OpenMW stat.cpp:200-203 @ f4bec41
    public void setProgress(float value) {
        progress = value;
    }
}
