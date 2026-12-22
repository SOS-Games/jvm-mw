/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

// OpenMW components/nif/node.hpp:229-243 @ f4bec41. For Morrowind-version
// files (<= 10.0.1.0) the LOD center and per-level ranges follow the
// switch fields (components/nif/node.cpp:442-456 @ f4bec41); each level
// is one {minRange, maxRange} pair (node.cpp:436-440 @ f4bec41).
public class NiLODNode extends NiSwitchNode {
    public final float[] lodCenter = new float[3];
    public final List<float[]> lodLevels = new ArrayList<>();
}
