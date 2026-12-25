package io.github.jvmmw.actor;

import java.util.List;

/**
 * Pure hostile-target choice: given the actors around one combatant,
 * pick which one it fights. Nothing here rolls dice, reads a cell,
 * or knows about line of sight or awareness; the caller supplies
 * distances and relationship flags and owns every detection roll.
 *
 * Upstream shape (@ f4bec41): spontaneous aggression only ever
 * targets the player side. Actors::engageCombat runs the pair scan
 * (actors.cpp:1601-1609) and, past the ally-hit and mutual-combat
 * paths (actors.cpp:644-692), the fight-roll check fires only when
 * the other actor is the player or a player follower/escorter
 * (actors.cpp:720-730, MechanicsManager::isAggressive
 * mechanicsmanagerimp.cpp:1864-1909). Non-player combat therefore
 * starts from a landed hit (actorAttacked retaliation,
 * mechanicsmanagerimp.cpp:1531-1555), from an ally engagement, from
 * the guard rule (actors.cpp:734-766), or from a scripted
 * StartCombat (MechanicsManager::startCombat
 * mechanicsmanagerimp.cpp:1685-1730). Once engaged, the front
 * combat package is the target (AiSequence::getCombatTarget
 * aisequence.cpp:106-114). Siding actors (the follow/escort chain,
 * Actors::getActorsSidingWith actors.cpp:2125-2181) never count as
 * candidates.
 *
 * Priority, highest first:
 * <ol>
 *   <li>The attacker who last landed a hit on me (retaliation).
 *       The player lands here too when the player struck last.</li>
 *   <li>The nearest actor already in combat with me (an engaged
 *       fight continues before a new one starts).</li>
 *   <li>The player. This is the player preference: when nobody has
 *       hit me and nobody is engaged with me, the player wins over
 *       a merely nearby hostile, matching the player-only
 *       spontaneous aggression above.</li>
 *   <li>The nearest remaining candidate. The caller only supplies
 *       actors it already counts as hostile here (guard-rule
 *       creatures, script-seeded fights); mere proximity to a
 *       neutral actor is the caller's exclusion, not this rule's.</li>
 * </ol>
 * Dead and siding candidates (self included) are dropped before
 * every tier. Distance ties keep list order.
 */
public final class HostileTargetRules {

    /** One potential target, as seen by the choosing actor. */
    public static final class Candidate {
        /** Stable id for the caller to map back (the player reads "player"). */
        public final String id;
        /** True for the player candidate. */
        public final boolean player;
        /** TES-unit distance from the choosing actor; NaN counts as farthest. */
        public final float distance;
        /** Dead or down actors are never chosen. */
        public final boolean dead;
        /** Siding with the chooser (follow/escort chain, either direction). */
        public final boolean friendly;
        /** This candidate's last landed hit was on the chooser. */
        public final boolean hitMe;
        /** The chooser already has a combat package on this candidate. */
        public final boolean inCombatWithMe;

        public Candidate(String id, boolean player, float distance, boolean dead,
                         boolean friendly, boolean hitMe, boolean inCombatWithMe) {
            this.id = id;
            this.player = player;
            this.distance = distance;
            this.dead = dead;
            this.friendly = friendly;
            this.hitMe = hitMe;
            this.inCombatWithMe = inCombatWithMe;
        }
    }

    private HostileTargetRules() {
    }

    /**
     * The chosen candidate, or null when nobody qualifies. {@code selfId}
     * also excludes the chooser itself when a candidate carries its id.
     */
    public static Candidate choose(String selfId, List<Candidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        Candidate bestHit = null;
        Candidate bestEngaged = null;
        Candidate bestPlayer = null;
        Candidate bestAny = null;
        for (Candidate c : candidates) {
            if (c == null || c.dead || c.friendly) {
                continue;
            }
            if (selfId != null && c.id != null && selfId.equalsIgnoreCase(c.id)) {
                continue;
            }
            if (bestAny == null || nearer(c, bestAny)) {
                bestAny = c;
            }
            if (c.hitMe && (bestHit == null || nearer(c, bestHit))) {
                bestHit = c;
            }
            if (c.inCombatWithMe && (bestEngaged == null || nearer(c, bestEngaged))) {
                bestEngaged = c;
            }
            if (c.player && (bestPlayer == null || nearer(c, bestPlayer))) {
                bestPlayer = c;
            }
        }
        if (bestHit != null) {
            return bestHit;
        }
        if (bestEngaged != null) {
            return bestEngaged;
        }
        if (bestPlayer != null) {
            return bestPlayer;
        }
        return bestAny;
    }

    /** Strictly nearer wins; NaN reads as farthest; equal distance keeps the incumbent. */
    private static boolean nearer(Candidate a, Candidate b) {
        float da = Float.isNaN(a.distance) ? Float.POSITIVE_INFINITY : a.distance;
        float db = Float.isNaN(b.distance) ? Float.POSITIVE_INFINITY : b.distance;
        return da < db;
    }
}
