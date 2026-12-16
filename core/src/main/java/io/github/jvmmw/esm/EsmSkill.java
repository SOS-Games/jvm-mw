/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * A skill: its stored index, governing attribute index, and specialization
 * (combat, magic, or stealth). The use-, level-, and skill-description
 * floats in SKDT are not kept.
 */
public final class EsmSkill {
    public String id = "";
    /** SKIL INDX, the slot this skill holds in NPDT skill bytes. */
    public int index;
    /** Governing attribute index (0-7) from SKDT. */
    public int attribute;
    /** Specialization index from SKDT. */
    public int specialization;
}
