/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

// OpenMW components/nif/particle.hpp:120-139 @ f4bec41 (NiParticlesData
// : NiGeometryData) with read order in components/nif/particle.cpp:
// 109-157 (base geometry arrays) and :159-165 (rotating rotations).
// At VER_MW the radii vector holds one float (particle.cpp:119-122)
// and rotations are read only for NiRotatingParticlesData. The
// bounding sphere is consumed but not retained, like NiTriShapeData,
// and only the first UV set is kept.
public class NiParticlesData extends NifRecord {
    public int numVertices;
    public float[] vertices = new float[0];
    public float[] normals = new float[0];
    public float[] colors = new float[0];
    public float[] uvs = new float[0];
    public int dataFlags;
    public int numParticles;
    public float[] radii = new float[0];
    public int activeCount;
    public float[] sizes = new float[0];
    public float[] rotations = new float[0];
}
