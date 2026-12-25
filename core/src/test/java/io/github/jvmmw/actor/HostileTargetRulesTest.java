package io.github.jvmmw.actor;

import io.github.jvmmw.actor.HostileTargetRules.Candidate;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Target tiers (actors.cpp:720-730 player-only spontaneous aggression,
 * mechanicsmanagerimp.cpp:1531-1555 retaliation @ f4bec41): the last
 * attacker wins, then an already-engaged actor, then the player over
 * a merely nearby hostile, then the nearest remaining hostile.
 */
class HostileTargetRulesTest {

    private static Candidate player(float dist) {
        return new Candidate("player", true, dist, false, false, false, false);
    }

    private static Candidate npc(String id, float dist) {
        return new Candidate(id, false, dist, false, false, false, false);
    }

    private static Candidate hitBy(String id, float dist) {
        return new Candidate(id, false, dist, false, false, true, false);
    }

    private static Candidate engaged(String id, float dist) {
        return new Candidate(id, false, dist, false, false, false, true);
    }

    /** Both near, neither engaged: the player wins over the nearby hostile. */
    @Test
    void playerPreferredWhenBothNear() {
        Candidate p = player(300f);
        Candidate n = npc("bandit", 100f);
        assertSame(p, HostileTargetRules.choose("me", List.of(n, p)));
        assertSame(p, HostileTargetRules.choose("me", List.of(p, n)));
    }

    /** Player far away, a hostile already engaged with me: the engaged fight continues. */
    @Test
    void engagedNonPlayerChosenWhenPlayerFar() {
        Candidate n = engaged("skeleton", 150f);
        assertSame(n, HostileTargetRules.choose("me", List.of(player(3000f), n)));
    }

    /** Player absent entirely: the last attacker is the target. */
    @Test
    void attackerChosenWhenPlayerAbsent() {
        Candidate n = hitBy("scrib", 80f);
        assertSame(n, HostileTargetRules.choose("me", List.of(n)));
    }

    /** Retaliation outranks engagement and the player alike. */
    @Test
    void lastAttackerOutranksEngagedAndPlayer() {
        Candidate attacker = hitBy("wolf", 900f);
        Candidate engagedNpc = engaged("bandit", 50f);
        Candidate p = player(40f);
        assertSame(attacker, HostileTargetRules.choose("me", List.of(engagedNpc, p, attacker)));
    }

    /** The player as last attacker wins too (landed player hit, actorAttacked). */
    @Test
    void playerLastAttackerWins() {
        Candidate p = new Candidate("player", true, 900f, false, false, true, false);
        assertSame(p, HostileTargetRules.choose("me", List.of(engaged("bandit", 50f), p)));
    }

    /** Siding actors never qualify, even as the only hostile-looking candidate. */
    @Test
    void friendlyExcluded() {
        Candidate friend = new Candidate("follower", false, 10f, false, true, true, true);
        Candidate p = player(500f);
        assertSame(p, HostileTargetRules.choose("me", List.of(friend, p)));
        assertNull(HostileTargetRules.choose("me", List.of(friend)));
    }

    /** The chooser itself is dropped by id. */
    @Test
    void selfExcluded() {
        assertNull(HostileTargetRules.choose("me", List.of(npc("ME", 10f))));
    }

    /** Dead candidates never qualify. */
    @Test
    void deadExcluded() {
        Candidate corpse = new Candidate("corpse", false, 10f, true, false, true, true);
        assertNull(HostileTargetRules.choose("me", List.of(corpse)));
    }

    /** Fallback tier: nearest remaining hostile wins when the player is absent. */
    @Test
    void nearestHostileFallback() {
        Candidate near = npc("rat", 120f);
        Candidate far = npc("ogre", 800f);
        assertSame(near, HostileTargetRules.choose("me", List.of(far, near)));
    }

    /** Equal distances keep list order in every tier. */
    @Test
    void tieKeepsFirst() {
        Candidate first = hitBy("first", 100f);
        Candidate second = hitBy("second", 100f);
        assertSame(first, HostileTargetRules.choose("me", List.of(first, second)));
    }

    /** Null and empty inputs choose nobody. */
    @Test
    void emptyChoosesNobody() {
        assertNull(HostileTargetRules.choose("me", null));
        assertNull(HostileTargetRules.choose("me", List.of()));
    }
}
