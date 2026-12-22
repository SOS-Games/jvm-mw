/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/node.hpp:221-227 @ f4bec41: a node used as the
// base to switch between child nodes, such as for LOD levels. Only the
// child at initialIndex is shown (nifosg/nifloader.cpp:535 @ f4bec41).
public class NiSwitchNode extends NiNode {
    public int switchFlags;
    public int initialIndex;
}
