package io.github.jvmmw.actor;

import java.util.ArrayList;
import java.util.List;

/**
 * Rest/wait gate from WaitDialog::setPtr. Pure value-in/value-out:
 * the caller supplies the World::canRest() flag components and
 * whether a bed ptr is in use, and gets back whether resting is
 * allowed, whether it counts as sleeping, and the message keys
 * upstream would show (sNotifyMessage1 before sNotifyMessage2).
 * When blocked, upstream pops the gui mode and returns before
 * canSleep is computed, so sleeping is false here too.
 * {@code canSleepFlag} is the raw Rest_CanSleep component
 * (!noSleepCell && !werewolf), not a combined sleeping result.
 */
public final class RestGate {

    /** Outcome of the rest gate: resting allowed, sleeping (not just waiting), ordered message keys. */
    public record Decision(boolean allowed, boolean sleeping, List<String> messages) {
    }

    private RestGate() {
    }

    // OpenMW apps/openmw/mwgui/waitdialog.cpp:87-116 @ f4bec41
    public static Decision decide(boolean underwater, boolean inAir, boolean hasBed,
                                  boolean enemiesNearby, boolean canSleepFlag) {
        // Resting in air is allowed if you're using a bed (waitdialog.cpp:92-93).
        boolean inAirBlocked = !hasBed && inAir;
        boolean solidGround = !underwater && !inAirBlocked;

        if (!solidGround || enemiesNearby) {
            List<String> messages = new ArrayList<>();
            if (!solidGround) {
                messages.add("#{sNotifyMessage1}");
            }
            if (enemiesNearby) {
                messages.add("#{sNotifyMessage2}");
            }
            return new Decision(false, false, List.copyOf(messages));
        }

        boolean sleeping = hasBed || canSleepFlag;
        return new Decision(true, sleeping, List.of());
    }
}
