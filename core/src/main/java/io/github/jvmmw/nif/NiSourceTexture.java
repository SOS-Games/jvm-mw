/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

public class NiSourceTexture extends NifRecord {
    public boolean external = true;
    public String file = "";
    /** Embedded NiPixelData record index, or -1 when absent/external. */
    public int pixelData = -1;
}
