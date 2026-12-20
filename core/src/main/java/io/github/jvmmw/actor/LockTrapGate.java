package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CellRef;

/**
 * Lock/key/trap gate for door and container activation. Pure
 * value-in/value-out port of the shared branch structure in OpenMW
 * Door::activate and Container::activate @ f4bec41: the caller reads
 * {@code locked}/{@code trapped} off the {@link CellRef}, supplies
 * {@code hasKey} from its inventory search by key id, then applies
 * the returned {@link Decision} (unlock, trap clear, trap cast,
 * sounds, key-used message) before proceeding to its open/teleport
 * action. Pick/probe attempts are a separate weapon-use path
 * (SecurityRules) and are not part of this gate.
 */
public final class LockTrapGate {

    /** Activation outcome, in contract order. */
    public enum Outcome {LOCKED_NO_KEY, KEY_USED_PROCEED, TRAP_FIRE, PROCEED}

    /**
     * Gate result. {@code message} is null on LOCKED_NO_KEY
     * (FailedAction constructed with an empty message, door.cpp:236 /
     * container.cpp:214 @ f4bec41; FailedAction::executeImp shows
     * nothing for an empty message, failedaction.cpp:16-20 @ f4bec41).
     * On KEY_USED_PROCEED {@code message} is the {@code #{sKeyUsed}}
     * suffix and the caller builds {@code <keyName> #{sKeyUsed}}
     * (door.cpp:160-161 player-only @ f4bec41 vs container.cpp:179
     * unconditional @ f4bec41 — that restriction stays with the
     * caller). {@code trapSpellId} is set only on TRAP_FIRE; the trap
     * does not fire on any other outcome.
     */
    public record Decision(Outcome outcome, String message, String sound, String trapSpellId) {
    }

    private LockTrapGate() {
    }

    /**
     * One activation decision. Branch order literal to
     * door.cpp:158-239 / container.cpp:177-217 @ f4bec41:
     * {@code locked && hasKey} uses the key (unlock; a trapped ref
     * also plays "Disarm Trap" and has its trap cleared by the
     * caller, door.cpp:164-169 / container.cpp:182-187 @ f4bec41 —
     * upstream mutates its local isTrapped to false so the second
     * branch then proceeds, hence KEY_USED_PROCEED here falls
     * through to the caller's open/teleport action and the trap
     * never fires); else {@code !locked || hasKey} fires the trap
     * when trapped (ActionTrap with "Disarm Trap Fail",
     * door.cpp:175-181 / container.cpp:203-209 @ f4bec41) or
     * proceeds untrapped; else the ref is locked without its key
     * (FailedAction + lockedSound, door.cpp:233-239 /
     * container.cpp:212-217 @ f4bec41). Callers pass
     * {@code lockedSound} = "LockedDoor" (door.cpp:114 @ f4bec41) or
     * "LockedChest" (container.cpp:215 @ f4bec41) and
     * {@code trapSpellId} = the ref's trap spell id (door.cpp:179 /
     * container.cpp:207 @ f4bec41).
     */
    // OpenMW apps/openmw/mwclass/door.cpp:158-239, apps/openmw/mwclass/container.cpp:177-217 @ f4bec41
    public static Decision decide(boolean locked, boolean hasKey, boolean trapped,
                                  String trapSpellId, String lockedSound) {
        if (locked && hasKey) {
            return new Decision(Outcome.KEY_USED_PROCEED, "#{sKeyUsed}",
                    trapped ? "Disarm Trap" : null, null);
        }
        if (!locked || hasKey) {
            if (trapped) {
                return new Decision(Outcome.TRAP_FIRE, null, "Disarm Trap Fail", trapSpellId);
            }
            return new Decision(Outcome.PROCEED, null, null, null);
        }
        return new Decision(Outcome.LOCKED_NO_KEY, null, lockedSound, null);
    }

    // OpenMW cellref.cpp:325-329 @ f4bec41
    public static void applyUnlock(CellRef ref) {
        ref.lockLevel = -ref.lockLevel;
        ref.locked = false;
    }

    // OpenMW actiontrap.cpp:34 @ f4bec41
    public static void clearTrap(CellRef ref) {
        ref.trap = "";
    }
}
