package io.github.jvmmw.actor;

import java.util.Objects;

/**
 * Pure strike-flag decision for touch-range spell delivery.
 * OpenMW ActionTrap::executeImp (actiontrap.cpp:28-33 @ f4bec41)
 * casts the trap spell with the trap source as caster and the
 * activator as target, so a trapped touch strike is never a player
 * strike: CastSpell::inflict computes castByPlayer as
 * {@code caster == getPlayer()} (spellcasting.cpp:174 @ f4bec41),
 * which is false for the non-actor trap source. The Java delivery
 * paths mirror that split field-for-field: the by-player branch
 * (NpcMannequin.spellStrike, NpcMannequin.java:6122-6137) wires the
 * player protections, sets playerStruckMe/hostile and excludes the
 * player from splash as caster, while the non-player branches
 * (NpcMannequin.java:6125-6142, spellHitPlayer 6170-6172,
 * trapExplodeAt 6195-6200) pass a plain delivery, include a
 * bystander player in splash, and never blame the player. This
 * helper resolves every one of those flags from the caster kind
 * and whether the direct target is the player, so the trap touch
 * call site stops reusing the player hardcodes.
 *
 * <p>Target selection ({@link #decideTrapTouch}) is the other half of
 * the same upstream arm: ActionTrap::executeImp receives the
 * activating actor and casts trap-source-on-activator
 * (actiontrap.cpp:28-33 @ f4bec41), except when the player activated
 * from beyond the base activation distance, where it casts
 * trap-source-on-trap-source (actiontrap.cpp:20-27 @ f4bec41). The
 * touch lines then inflict on that target (spellcasting.cpp:439
 * @ f4bec41) — never on whatever actor happens to stand in the
 * activator's view arc.
 */
public final class TrapTouchRules {

    /** Who cast the touch spell. TRAP_SOURCE is the non-actor trapped object (actiontrap.cpp:30 @ f4bec41). */
    public enum CasterKind {PLAYER, TRAP_SOURCE, ACTOR}

    /**
     * Resolved strike flags. {@code byPlayer} is spellcasting.cpp:174
     * {@code castByPlayer} (@ f4bec41): true only for a player caster.
     * {@code includePlayer} lets the splash reach a bystander player
     * (explodeSpell excludes only the caster, spellcasting.cpp:115-116,
     * and the direct target, spellcasting.cpp:118-119, @ f4bec41), so
     * it is false when the player cast or when the player is the
     * direct target. {@code setsPlayerStruckMe}/{@code marksHostile}
     * name the direct-victim bookkeeping of spellStrike
     * (NpcMannequin.java:6132-6137); the caller keeps its existing
     * non-creature gate on hostile. {@code hasActorCaster} marks the
     * retaliate-on-caster branch (NpcMannequin.java:6138-6142), which
     * a non-actor trap source can never take. {@code casterRef} and
     * the protection/absorb flags are the crime-attribution inputs of
     * the wired applyFiltered call (NpcMannequin.java:6123-6124):
     * only a player strike on an actor victim wires the player
     * caster list, restores absorb magicka, attributes casterRef
     * "player" and counts as a player crime hit.
     */
    public record Decision(CasterKind casterKind, boolean targetIsPlayer, boolean byPlayer,
                           boolean includePlayer, boolean setsPlayerStruckMe, boolean marksHostile,
                           boolean hasActorCaster, boolean wirePlayerProtections,
                           boolean absorbRestorePending, String casterRef, boolean playerCrimeHit) {
    }

    /** Who receives the touch lines of a fired trap (spellcasting.cpp:439 @ f4bec41). */
    public enum TargetKind {ACTIVATOR, TRAP_SOURCE}

    /**
     * Resolved trap target. {@code beyondRange} echoes the caller's
     * strict-greater-than-base-distance flag (actiontrap.cpp:20-22
     * @ f4bec41) even when it does not select the self arm — the
     * upstream self branch also requires the activator to be the
     * player (:20), so an NPC activator always lands on
     * {@link TargetKind#ACTIVATOR}. {@code flags} is the strike
     * decision for the resolved target: decide(TRAP_SOURCE,
     * targetIsPlayer) with targetIsPlayer true only for the
     * in-range player activator; the self arm targets the non-actor
     * trap source, so its direct lines drop Java-side while its
     * area lines splash bystanders around the trap (the
     * trapExplodeAt shape).
     */
    public record TrapTouch(boolean activatorIsPlayer, boolean beyondRange,
                            TargetKind targetKind, Decision flags) {
    }

    private TrapTouchRules() {
    }

    /**
     * One touch-strike decision. {@code playerTouchOnActor} reproduces
     * the current hardcoded touchStrike flags exactly (byPlayer,
     * casterRef "player", wired protections, playerStruckMe and
     * hostile, no player splash); {@code trapTouchOnPlayer} is the
     * ActionTrap in-range case (actiontrap.cpp:30-32 @ f4bec41):
     * non-player caster, player direct target, so no player flags at
     * all and the player is excluded from splash as the direct
     * target, exactly like spellHitPlayer (NpcMannequin.java:6170-6172).
     */
    public static Decision decide(CasterKind casterKind, boolean targetIsPlayer) {
        Objects.requireNonNull(casterKind, "casterKind");
        boolean byPlayer = casterKind == CasterKind.PLAYER;
        boolean onActorVictim = byPlayer && !targetIsPlayer;
        return new Decision(casterKind, targetIsPlayer, byPlayer,
                !byPlayer && !targetIsPlayer,
                onActorVictim, onActorVictim,
                casterKind == CasterKind.ACTOR,
                onActorVictim, onActorVictim,
                onActorVictim ? "player" : "",
                onActorVictim);
    }

    /**
     * ActionTrap target selection (actiontrap.cpp:20-33 @ f4bec41):
     * the self arm (caster == target == trap source, :24) fires only
     * when the player activated beyond the base activation distance
     * (:20-22); every other activation — in-range player or any NPC
     * activator — targets the activating actor (:28-33). The flags
     * follow the resolved target through {@link #decide}.
     */
    public static TrapTouch decideTrapTouch(boolean activatorIsPlayer, boolean beyondRange) {
        boolean self = activatorIsPlayer && beyondRange;
        return new TrapTouch(activatorIsPlayer, beyondRange,
                self ? TargetKind.TRAP_SOURCE : TargetKind.ACTIVATOR,
                decide(CasterKind.TRAP_SOURCE, !self && activatorIsPlayer));
    }
}
