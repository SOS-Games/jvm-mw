package io.github.jvmmw.actor;

/**
 * Rest/wait rules: sleep restoration rates, one-hour restore, hours
 * needed to heal, the sleep-interrupt roll, and the can-rest flags.
 * Pure headless statics over {@link ActorVitals}; the caller drives
 * them per hour (upstream rest(1, mSleeping) then advanceTime(1) per
 * hour, never a bulk advance). GMST values are passed in by the
 * caller, who computes the stunted-magicka restoreHours gate
 * (actors.cpp:860-886) and gates the interrupt roll on sleeping in
 * an exterior cell with a region sleep list. The interrupt creature
 * spawn (waitdialog.cpp:269-274) has no Java seam and is not ported.
 */
public final class RestRules {

    /** Outcome of the can-rest check: resting allowed, and sleeping (not just waiting). */
    public record CanRest(boolean canRest, boolean sleeping) {
    }

    // OpenMW apps/openmw/mwmechanics/actors.cpp:106-119 @ f4bec41
    public static float[] restorationPerHour(float endurance, float intelligence, float fRestMagicMult) {
        float health = 0.1f * endurance;
        float magicka = fRestMagicMult * intelligence;
        return new float[] {health, magicka};
    }

    // OpenMW apps/openmw/mwmechanics/actors.cpp:843-911 @ f4bec41
    public static void restoreOneHour(ActorVitals vitals, float endurance, float intelligence,
                                      float fRestMagicMult, float normalizedEncumbrance,
                                      float fFatigueReturnBase, float fFatigueReturnMult, float fEndFatigueMult,
                                      boolean sleep, double magickaRestoreHours) {
        restoreBulk(vitals, endurance, intelligence, fRestMagicMult, normalizedEncumbrance,
                fFatigueReturnBase, fFatigueReturnMult, fEndFatigueMult, sleep, 1f, magickaRestoreHours);
    }

    /** Bulk form of {@link #restoreOneHour} for whole travels (actors.cpp:843-911 @ f4bec41). */
    public static void restoreBulk(ActorVitals vitals, float endurance, float intelligence,
                                   float fRestMagicMult, float normalizedEncumbrance,
                                   float fFatigueReturnBase, float fFatigueReturnMult, float fEndFatigueMult,
                                   boolean sleep, float hours, double magickaRestoreHours) {
        if (vitals.dead()) {
            return;
        }

        if (sleep) {
            float[] rates = restorationPerHour(endurance, intelligence, fRestMagicMult);
            // DynamicStat.setCurrent (stat.cpp:69-91 @ f4bec41): cap at
            // the modified pool, preserving a pool already above it.
            vitals.setCurrentHealth(vitals.health + rates[0] * hours);
            if (magickaRestoreHours > 0) {
                vitals.setCurrentMagicka(vitals.magicka + (float) (rates[1] * magickaRestoreHours));
            }
        }

        // Current fatigue can be above base value due to a fortify effect.
        // In that case stop here and don't try to restore.
        if (vitals.fatigue >= vitals.baseFatigue) {
            return;
        }

        if (normalizedEncumbrance > 1) {
            normalizedEncumbrance = 1;
        }

        float x = (fFatigueReturnBase + fFatigueReturnMult * (1 - normalizedEncumbrance))
            * (fEndFatigueMult * endurance);

        vitals.setCurrentFatigue(vitals.fatigue + 3600 * x * hours);
    }

    // OpenMW apps/openmw/mwmechanics/actors.cpp:1997-2012 @ f4bec41
    public static int hoursToRest(ActorVitals vitals, float endurance, float intelligence,
                                  float fRestMagicMult, boolean stunted) {
        float[] rates = restorationPerHour(endurance, intelligence, fRestMagicMult);

        float healthHours = rates[0] > 0
            ? (vitals.maxHealth() - vitals.health) / rates[0]
            : 1.0f;
        float magickaHours = rates[1] > 0 && !stunted
            ? (vitals.maxMagicka() - vitals.magicka) / rates[1]
            : 1.0f;

        return (int) Math.ceil(Math.max(1f, Math.max(healthHours, magickaHours)));
    }

    // OpenMW apps/openmw/mwgui/waitdialog.cpp:213-225 @ f4bec41
    public static int interruptAtFor(int hoursToWait, int roll, float fSleepRandMod,
                                     float fSleepRestMod, boolean hasSleepList) {
        if (!hasSleepList) {
            return -1;
        }
        if (roll < fSleepRandMod * hoursToWait) {
            int interruptAtHoursRemaining = (int) (fSleepRestMod * hoursToWait);
            if (interruptAtHoursRemaining != 0) {
                return hoursToWait - interruptAtHoursRemaining;
            }
        }
        return -1;
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:2264-2293 @ f4bec41
    // OpenMW apps/openmw/mwgui/waitdialog.cpp:91-110 @ f4bec41
    public static CanRest canRestFlags(boolean underwater, boolean inAir, boolean enemiesNearby,
                                       boolean noSleepCell, boolean werewolf, boolean hasBed) {
        // Resting in air is allowed if you're using a bed.
        boolean inAirBlocked = !hasBed && inAir;
        boolean solidGround = !underwater && !inAirBlocked;

        boolean canRest = solidGround && !enemiesNearby;

        boolean canSleep = !noSleepCell && !werewolf;
        boolean sleeping = hasBed || canSleep;

        return new CanRest(canRest, sleeping);
    }
}
