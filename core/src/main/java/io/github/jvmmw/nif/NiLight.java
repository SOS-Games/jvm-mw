/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

// OpenMW components/nif/effect.hpp:33-48 @ f4bec41. NiAmbientLight and
// NiDirectionalLight records construct this same class upstream
// (components/nif/niffile.cpp:226-227 @ f4bec41). Morrowind meshes
// carry light nodes (ex_hlaalu_win_01); the fields are read so the
// record parses, but scene lights still come from placed Light refs.
public class NiLight extends NiAvObject {
    public boolean switchState = true;
    public final List<Integer> affectedNodes = new ArrayList<>();
    public float dimmer;
    public final float[] ambient = new float[3];
    public final float[] diffuse = new float[3];
    public final float[] specular = new float[3];
}
