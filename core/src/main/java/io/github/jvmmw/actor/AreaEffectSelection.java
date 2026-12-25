package io.github.jvmmw.actor;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure selection of the actors an area effect line splashes onto.
 * OpenMW explodeSpell (spellcasting.cpp:40-125 @ f4bec41) queues every
 * actor within the line's area radius of the hit point, then drops the
 * caster and the direct target from that queue: the direct target
 * already received the line once from inflict, and the caster never
 * receives its own splash. There is no falloff and no line-of-sight
 * check; range is plain Euclidean distance in TES units, inclusive of
 * the boundary (actors.cpp:2107, length2 &lt;= radius*radius). Magnitude
 * and resistance rolls stay with the per-victim application that calls
 * this helper, so each selected victim rolls independently.
 * Positions are TES triples (x, y, z-up); the caller passes the actor
 * point and the center in the same frame.
 */
public final class AreaEffectSelection {
    // spellcasting.cpp:95 @ f4bec41: ceil(Constants::UnitsPerFoot),
    // UnitsPerFoot 21.33333333f (constants.hpp:11 @ f4bec41) -> 22.
    public static final int UNITS_PER_FOOT = 22;

    private AreaEffectSelection() {
    }

    /** Splash radius in TES units for one effect line (spellcasting.cpp:96-97 @ f4bec41). */
    public static float radiusTes(int area) {
        return area <= 0 ? 0f : area * (float) UNITS_PER_FOOT;
    }

    /** Inclusive Euclidean TES range test (actors.cpp:2107 @ f4bec41). */
    public static boolean inRange(float dx, float dy, float dz, float radiusTes) {
        if (radiusTes < 0f) {
            return false;
        }
        return dx * dx + dy * dy + dz * dz <= radiusTes * radiusTes;
    }

    /**
     * One candidate actor: alive, neither caster nor direct victim, and
     * inside the splash radius of the center. The direct victim is
     * excluded here because its own delivery already applied the line
     * (spellcasting.cpp:118-119 @ f4bec41); the caster is excluded
     * outright (spellcasting.cpp:115-116 @ f4bec41).
     */
    public static boolean isAffected(float tesX, float tesY, float tesZ, boolean alive,
                                     boolean isCaster, boolean isDirectVictim,
                                     float centerTesX, float centerTesY, float centerTesZ,
                                     float radiusTes) {
        if (!alive || isCaster || isDirectVictim) {
            return false;
        }
        return inRange(tesX - centerTesX, tesY - centerTesY, tesZ - centerTesZ, radiusTes);
    }

    /**
     * Indices of the affected actors, in input order. {@code tesPositions}
     * holds one (x, y, z-up) triple per actor and {@code alive} one flag
     * per actor; a missing flag reads as dead. {@code casterIndex} and
     * {@code directIndex} name the excluded actors, negative for none
     * (a terrain hit has no direct victim). Area lines splash only when
     * area &gt; 0 (spellcasting.cpp:71-81 @ f4bec41): zero or negative area
     * selects nobody. Null or empty input selects nobody.
     */
    public static List<Integer> affectedIndices(float[] tesPositions, boolean[] alive,
                                                int casterIndex, int directIndex,
                                                float centerTesX, float centerTesY, float centerTesZ,
                                                int area) {
        List<Integer> affected = new ArrayList<>();
        if (tesPositions == null || tesPositions.length == 0 || area <= 0) {
            return affected;
        }
        float radiusTes = radiusTes(area);
        int count = tesPositions.length / 3;
        for (int i = 0; i < count; i++) {
            boolean actorAlive = alive != null && i < alive.length && alive[i];
            if (!isAffected(tesPositions[i * 3], tesPositions[i * 3 + 1], tesPositions[i * 3 + 2],
                    actorAlive, i == casterIndex, i == directIndex,
                    centerTesX, centerTesY, centerTesZ, radiusTes)) {
                continue;
            }
            affected.add(i);
        }
        return affected;
    }
}
