/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * A birthsign: display name, description, and its granted powers and
 * abilities (loadbsgn.hpp:17-36 @ f4bec41).
 */
public final class EsmBirthSign {
    public String id = "";
    /** Display name from FNAM (loadbsgn.cpp:25-30 @ f4bec41). */
    public String name = "";
    /** Description from DESC (loadbsgn.cpp:31-33 @ f4bec41). */
    public String description = "";
    /** Texture path from TNAM (loadbsgn.hpp:26, loadbsgn.cpp:28-30 @ f4bec41). */
    public String texture = "";
    /** Granted power/ability spell ids (lowercase), from NPCS subrecords. */
    public final List<String> powers = new ArrayList<>();
}
