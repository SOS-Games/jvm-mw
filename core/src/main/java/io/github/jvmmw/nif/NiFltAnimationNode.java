/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/node.hpp:245-257 @ f4bec41: a switch node with a
// float duration after the switch fields (node.cpp:458-463 @ f4bec41).
public class NiFltAnimationNode extends NiSwitchNode {
    public float duration;
}
