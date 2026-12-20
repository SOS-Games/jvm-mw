/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

/**
 * One {@code SOUN} record: id, the sound file path from FNAM, and
 * the raw DATA bytes (volume, min range, max range) as stored.
 * Blank defaults (loadsoun.cpp:69-77 @ f4bec41) are volume 128,
 * min range 0, max range 255. Decoding happens at play time
 * through {@link #decodedVolume()}; the raw bytes stay stored so
 * the range remapping upstream applies at buffer insertion
 * (soundbuffer.cpp:182-196 @ f4bec41) keeps its inputs.
 */
public final class EsmSound {
    public String id = "";
    public String sound = "";
    /** Raw DATA volume byte (0-255); 128 when no DATA subrecord was present. */
    public int volume = 128;
    /** Raw DATA min-range byte; 0 is the unset sentinel upstream remaps. */
    public int minRange;
    /** Raw DATA max-range byte; 255 when no DATA present. */
    public int maxRange = 255;

    // OpenMW apps/openmw/mwsound/soundbuffer.cpp:181 @ f4bec41.
    public float decodedVolume() {
        return (float) Math.pow(10.0, (volume / 255.0 * 3348.0 - 3348.0) / 2000.0);
    }
}
