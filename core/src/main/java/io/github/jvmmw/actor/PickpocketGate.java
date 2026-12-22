package io.github.jvmmw.actor;

/**
 * Pure pickpocket entry decision.
 *
 * <p>Mirrors the player half of {@code Npc::activate}
 * (mwclass/npc.cpp:869-898 @ f4bec41): a knocked-down actor opens
 * when stealing from knocked-out actors is allowed (not in combat
 * with the player here; the launcher setting has no Java home), a
 * sneaking player opens when not in combat, talking needs not in
 * combat and a non-werewolf target, combat refuses with a
 * message, and anything else fails silently. Dead actors loot
 * through the corpse path and never reach this gate. The stack
 * listing and detection rolls live in
 * {@code esm/PickpocketItemModel} (pickpocketitemmodel.cpp port).
 */
public final class PickpocketGate {

    public enum Outcome {
        OPEN_KNOCKED_DOWN,
        OPEN_SNEAKING,
        TALK,
        COMBAT_REFUSAL,
        SILENT
    }

    private PickpocketGate() {
    }

    // OpenMW npc.cpp:884-898 @ f4bec41 (player-actor branch order).
    public static Outcome decide(boolean knockedDown, boolean sneaking,
                                 boolean inCombatWithActor, boolean targetWerewolf) {
        if (knockedDown && !inCombatWithActor) {
            return Outcome.OPEN_KNOCKED_DOWN;
        }
        if (sneaking && !inCombatWithActor) {
            return Outcome.OPEN_SNEAKING;
        }
        boolean allowTalking = !inCombatWithActor && !targetWerewolf;
        if (allowTalking) {
            return Outcome.TALK;
        }
        if (inCombatWithActor) {
            return Outcome.COMBAT_REFUSAL;
        }
        return Outcome.SILENT;
    }
}
