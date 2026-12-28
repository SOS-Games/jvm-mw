/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifKeyMap;

/**
 * NiFlipController texture-swap math (no GL, no wall clock: every
 * method takes the elapsed time as a parameter).
 *
 * <p>Upstream wiring (nifloader.cpp:1119-1169 @ f4bec41): for each
 * active NiFlipController on a NiTexturingProperty, the source
 * textures become a FlipController whose slot is always diffuse
 * (nifosg/controller.cpp:548-556, the texSlot read from the file is
 * ignored). Per frame, FlipController.apply
 * (nifosg/controller.cpp:575-586) sets the diffuse texture to
 * {@code textures[int(input / delta) % size]} when delta is nonzero,
 * else {@code textures[int(interpKey(input)) % size]}, where input is
 * the raw frame time run through the controller's ControllerFunction
 * (nifosg/controller.cpp:20-70: frequency/phase, then
 * cycle/reverse/constant extrapolation over [start, stop]; the start
 * is the flipStart that overwrote mTimeStart during the read).
 *
 * <p>Fail-open: no textures, or a count below one, yields -1 so the
 * caller keeps the bind-time diffuse texture byte-identical. The
 * C++ remainder can go negative (undefined indexing upstream);
 * floorMod keeps the same result for every non-negative input and
 * stays in range for the rest.
 */
public final class FlipTextureRules {
    /** Extrapolation modes (base.hpp:31-37 @ f4bec41): Cycle, Reverse, Constant. */
    public static final int EXTRAP_CYCLE = 0;
    public static final int EXTRAP_REVERSE = 2;
    public static final int EXTRAP_CONSTANT = 4;

    private FlipTextureRules() {
    }

    /**
     * ControllerFunction.calculate (nifosg/controller.cpp:29-70 @
     * f4bec41): frequency * value + phase, clamped or wrapped into
     * [start, stop] per extrapolation mode.
     */
    public static float controllerTime(float value, float frequency, float phase,
            float start, float stop, int extrapolation) {
        float time = frequency * value + phase;
        if (time >= start && time <= stop) {
            return time;
        }
        switch (extrapolation) {
            case EXTRAP_CYCLE -> {
                float delta = stop - start;
                if (delta <= 0.f) {
                    return start;
                }
                float cycles = (time - start) / delta;
                float remainder = (cycles - (float) Math.floor(cycles)) * delta;
                return start + remainder;
            }
            case EXTRAP_REVERSE -> {
                float delta = stop - start;
                if (delta <= 0.f) {
                    return start;
                }
                float cycles = (time - start) / delta;
                float remainder = (cycles - (float) Math.floor(cycles)) * delta;
                if ((int) Math.abs(Math.floor(cycles)) % 2 == 0) {
                    return start + remainder;
                }
                return stop - remainder;
            }
            default -> {
                if (time < start) {
                    return start;
                }
                if (time > stop) {
                    return stop;
                }
                return time;
            }
        }
    }

    /**
     * FlipController.apply index (nifosg/controller.cpp:580-583 @
     * f4bec41): delta branch when delta != 0, interpolator branch
     * otherwise. -1 when there is nothing to swap in.
     */
    public static int index(float controllerTime, float delta, float interpValue, int textureCount) {
        if (textureCount <= 0) {
            return -1;
        }
        int raw = delta != 0.f
            ? (int) (controllerTime / delta)
            : (int) interpValue;
        return Math.floorMod(raw, textureCount);
    }

    /**
     * Diffuse texture id for one frame, or -1 to keep the current
     * (bind-time) texture. {@code interp} is the retained float
     * interpolator keys, or null for upstream's empty
     * FloatInterpolator (interpKey returns its default value 0,
     * nifosg/controller.hpp:96-99 @ f4bec41) — the only case accepted
     * VER_MW files reach, since the interpolator link is not read
     * below 10.1.0.104.
     */
    public static int textureFor(int[] flipTex, NifFile.FlipControllerStub flip, float rawTime,
            NifKeyMap interp) {
        if (flipTex == null || flipTex.length == 0 || flip == null) {
            return -1;
        }
        float time = controllerTime(rawTime, flip.frequency, flip.phase,
            flip.flipStart, flip.timeStop, flip.flags & 0x6);
        float interpValue = interp != null ? interp.interpFloat(time) : 0.f;
        int idx = index(time, flip.delta, interpValue, flipTex.length);
        return idx < 0 ? -1 : flipTex[idx];
    }
}
