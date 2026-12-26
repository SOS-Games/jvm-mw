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
}
