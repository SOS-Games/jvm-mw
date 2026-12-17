/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * A skill: its stored index, governing attribute index, specialization
 * (combat, magic, or stealth), and the four SKDT use values. What each
 * use value means depends on the skill (see the use types in SkillRules).
 */
public final class EsmSkill {
    public String id = "";
    /** SKIL INDX, the slot this skill holds in NPDT skill bytes. */
    public int index;
    /** Governing attribute index (0-7) from SKDT. */
    public int attribute;
    /** Specialization index from SKDT. */
    public int specialization;
    /** SKDT use values; index 0..3 selects by use type. */
    public final float[] useValue = new float[4];
}
