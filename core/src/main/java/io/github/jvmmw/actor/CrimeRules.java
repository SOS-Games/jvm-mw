package io.github.jvmmw.actor;

import java.util.List;

/**
 * Pure crime/bounty arithmetic (mechanicsmanagerimp.cpp @ f4bec41).
 *
 * <p>GMST values are the vanilla Morrowind.esm constants (probed from
 * the installed ESM), frozen as literals the way {@link BarterRules}
 * freezes its own: {@code iCrimeTresspass=5, iDispTresspass=-20,
 * iCrimePickPocket=25, fDispPickPocketMod=-25f, iCrimeAttack=40,
 * iDispAttackMod=-50, fDispAttacking=-10f, iCrimeKilling=1000,
 * iDispKilling=-50, fCrimeStealing=1.0f, fDispStealing=-0.5f,
 * iFightTrespass=25, iFightPickpocket=25, iFightAttacking=50,
 * iFightAttack=100, iFightKilling=50, fFightStealing=50f,
 * fAlarmRadius=2000f, iCrimeThreshold=1000,
 * iCrimeThresholdMultiplier=10, iDaysinPrisonMod=100,
 * fCrimeGoldDiscountMult=0.5f, fCrimeGoldTurnInMult=0.9f,
 * fFightDispMult=0.2f, iFightDistanceBase=20,
 * fFightDistanceMultiplier=0.005f}. Upstream reads
 * these from GMSTs at construction (mechanicsmanagerimp.cpp:94-127);
 * a mod that overrides them will not apply here (DIFFERS, recorded in
 * docs/parity/mwmechanics_mechanicsmanagerimp.cpp.md).
 */
public final class CrimeRules {

    // mwbase/mechanicsmanager.hpp:117-126 @ f4bec41 (OT_Theft..OT_Pickpocket)
    public static final int THEFT = 0;
    public static final int ASSAULT = 1;
    public static final int MURDER = 2;
    public static final int TRESPASSING = 3;
    public static final int SLEEPING_IN_OWNED_BED = 4;
    public static final int PICKPOCKET = 5;

    // mechanicsmanagerimp.cpp:94-127 constructor GMST reads @ f4bec41
    private static final int I_CRIME_TRESSPASS = 5;
    private static final int I_DISP_TRESSPASS = -20;
    private static final int I_CRIME_PICK_POCKET = 25;
    private static final float F_DISP_PICK_POCKET_MOD = -25f;
    private static final int I_CRIME_ATTACK = 40;
    private static final int I_DISP_ATTACK_MOD = -50;
    private static final float F_DISP_ATTACKING = -10f;
    private static final int I_CRIME_KILLING = 1000;
    private static final int I_DISP_KILLING = -50;
    private static final float F_CRIME_STEALING = 1.0f;
    private static final float F_DISP_STEALING = -0.5f;
    private static final int I_FIGHT_TRESPASS = 25;
    private static final int I_FIGHT_PICKPOCKET = 25;
    private static final int I_FIGHT_ATTACKING = 50;
    private static final int I_FIGHT_ATTACK = 100;
    private static final int I_FIGHT_KILLING = 50;
    private static final float F_FIGHT_STEALING = 50f;
    private static final float F_ALARM_RADIUS = 2000f;
    private static final int I_CRIME_THRESHOLD = 1000;
    private static final int I_CRIME_THRESHOLD_MULTIPLIER = 10;
    private static final float F_CRIME_GOLD_DISCOUNT_MULT = 0.5f;
    private static final float F_CRIME_GOLD_TURN_IN_MULT = 0.9f;
    private static final int I_DAYSIN_PRISON_MOD = 100;
    private static final float F_FIGHT_DISP_MULT = 0.2f;
    private static final int I_FIGHT_DISTANCE_BASE = 20;
    private static final float F_FIGHT_DISTANCE_MULTIPLIER = 0.005f;

    private CrimeRules() {
    }

    /** Vanilla alarm radius (fAlarmRadius): commitCrime/reportCrime neighbour cut-off. */
    public static float alarmRadius() {
        return F_ALARM_RADIUS;
    }

    /** DispositionModifier branch a witness takes (reportCrime :1361-1399). */
    public enum DispBranch {
        PERMANENT, MOD, ONLY_IF_HOSTILE, NONE
    }

    /** Raw disposition modifier plus its branch for one witness. */
    public record DispMod(DispBranch branch, int rawMod) {
    }

    /** Guard reaction to the player's bounty (guard.cpp getReaction :2699-2711). */
    public enum GuardReaction {
        NONE, PURSUE, COMBAT
    }

    /**
     * One witness snapshot for the pure report outcome. {@code alarm}
     * is the actor's base Alarm attribute (−never −1 here; the app
     * maps an absent attribute to 0).
     */
    public record WitnessSnap(boolean canReport, boolean isVictim, boolean isGuard,
                              int alarm, boolean los, boolean awarenessOk,
                              int disp, int rating, float dist) {
    }

    /** Per-witness disposition/fight result of a report. */
    public record WitnessOutcome(DispBranch branch, int rawMod, float fightTerm,
                                 boolean engages, boolean calmApplies) {
    }

    /** Assault fallback when the crime was not seen (commitCrime :1200-1210). */
    public enum AssaultFallback {
        NONE, REPORT, COMBAT
    }

    /**
     * Pure report outcome. {@code sayThief}/{@code sayIntruder} cover
     * the seen-theft/trespass say lines (commitCrime :1193-1199);
     * {@code witnesses} is empty unless the report path ran.
     */
    public record ReportOutcome(boolean seen, boolean reported, int bountyDelta,
                                boolean sayThief, boolean sayIntruder,
                                AssaultFallback assaultFallback,
                                List<WitnessOutcome> witnesses) {
        public ReportOutcome {
            witnesses = witnesses == null ? List.of() : List.copyOf(witnesses);
        }
    }

    // OpenMW mechanicsmanagerimp.cpp:1317-1332 @ f4bec41
    public static int bountyFor(int type, int arg) {
        return switch (type) {
            case THEFT -> Math.max(1, (int) (arg * F_CRIME_STEALING));
            case MURDER -> I_CRIME_KILLING;
            case ASSAULT -> I_CRIME_ATTACK;
            case TRESPASSING -> I_CRIME_TRESSPASS;
            case SLEEPING_IN_OWNED_BED -> I_CRIME_TRESSPASS;
            case PICKPOCKET -> I_CRIME_PICK_POCKET;
            default -> Math.max(1, arg);
        };
    }

    // mechanicsmanagerimp.cpp:1334-1345 @ f4bec41
    public static float dispFor(int type, int arg) {
        return switch (type) {
            case THEFT -> arg * F_DISP_STEALING;
            case MURDER -> I_DISP_KILLING;
            case ASSAULT -> I_DISP_ATTACK_MOD;
            case TRESPASSING -> I_DISP_TRESSPASS;
            case SLEEPING_IN_OWNED_BED -> I_DISP_TRESSPASS;
            case PICKPOCKET -> F_DISP_PICK_POCKET_MOD;
            default -> 0f;
        };
    }

    // mechanicsmanagerimp.cpp:1347-1358 @ f4bec41
    public static float dispVictimFor(int type, int arg) {
        return switch (type) {
            case ASSAULT -> F_DISP_ATTACKING;
            default -> dispFor(type, arg);
        };
    }

    // mechanicsmanagerimp.cpp:1495-1506 @ f4bec41 (assault witness uses
    // iFightAttacking, victim iFightAttack below — literal despite the
    // misleading names)
    public static float fightFor(int type, int arg) {
        return switch (type) {
            case THEFT -> (int) F_FIGHT_STEALING * arg;
            case MURDER -> I_FIGHT_KILLING;
            case ASSAULT -> I_FIGHT_ATTACKING;
            case TRESPASSING -> I_FIGHT_TRESPASS;
            case SLEEPING_IN_OWNED_BED -> I_FIGHT_TRESPASS;
            case PICKPOCKET -> I_FIGHT_PICKPOCKET;
            default -> 0f;
        };
    }

    // mechanicsmanagerimp.cpp:1508-1518 @ f4bec41
    public static float fightVictimFor(int type, int arg) {
        return switch (type) {
            case ASSAULT -> I_FIGHT_ATTACK;
            case PICKPOCKET -> I_FIGHT_PICKPOCKET * 4f;
            default -> fightFor(type, arg);
        };
    }

    // mechanicsmanagerimp.cpp:1285-1290 @ f4bec41
    public static int addBounty(int bounty, int delta) {
        return Math.max(0, bounty + delta);
    }

    // mechanicsmanagerimp.cpp:1387-1397 (getFightDispositionBias) @ f4bec41
    public static float fightDispositionBias(int dispTerm) {
        return (50 - dispTerm) * F_FIGHT_DISP_MULT;
    }

    // mechanicsmanagerimp.cpp:1399-1404 (getFightDistanceBias) @ f4bec41
    public static float fightDistanceBias(float dist) {
        return I_FIGHT_DISTANCE_BASE - F_FIGHT_DISTANCE_MULTIPLIER * dist;
    }

    /**
     * Alarm term for the fight/disposition math. Pickpocket overrides
     * (reportCrime :1432-1435): a victim with alarmTerm 0 counts as
     * 1.0, a non-victim counts as 0.0.
     */
    public static float alarmTermFor(int type, boolean isVictim, int alarm) {
        float term = alarm * 0.01f;
        if (type == PICKPOCKET) {
            if (isVictim && term == 0f) {
                return 1.0f;
            } else if (!isVictim) {
                return 0.0f;
            }
        }
        return term;
    }

    /**
     * Fight term: ({victim?fightVictim:fight} + dispBias + distBias)
     * * alarmTerm, capped so rating+term &le; 100, floored at 0
     * (reportCrime :1437-1445).
     */
    public static float fightTerm(int type, float fight, float fightVictim,
                                  boolean isVictim, int alarm,
                                  float dispBias, float distBias, int rating) {
        float term = isVictim ? fightVictim : fight;
        term += dispBias;
        term += distBias;
        term *= alarmTermFor(type, isVictim, alarm);
        if (rating + term > 100) {
            term = 100 - rating;
        }
        return Math.max(0f, term);
    }

    /**
     * Disposition branch + raw modifier for one witness
     * (reportCrime :1361-1399). Murdering and trespassing do not
     * affect disposition: modifier stays 0.
     */
    public static DispMod dispositionModifier(int type, boolean isVictim,
                                              boolean isGuard, int alarm,
                                              float dispTerm) {
        float alarmTerm = alarm * 0.01f;
        if (type == THEFT) {
            return new DispMod(DispBranch.MOD, (int) (dispTerm * alarmTerm));
        }
        if (type == PICKPOCKET) {
            if (alarm >= 100 && isGuard) {
                return new DispMod(DispBranch.MOD, (int) dispTerm);
            }
            if (isVictim && isGuard) {
                return new DispMod(DispBranch.PERMANENT, (int) (dispTerm * alarmTerm));
            }
            if (isVictim) {
                return new DispMod(DispBranch.PERMANENT, (int) dispTerm);
            }
            return new DispMod(DispBranch.NONE, 0);
        }
        if (type == ASSAULT) {
            if (isVictim && !isGuard) {
                return new DispMod(DispBranch.PERMANENT, (int) dispTerm);
            }
            if (alarm >= 100) {
                return new DispMod(DispBranch.MOD, (int) dispTerm);
            }
            if (isVictim && isGuard) {
                return new DispMod(DispBranch.PERMANENT, (int) (dispTerm * alarmTerm));
            }
            return new DispMod(DispBranch.ONLY_IF_HOSTILE, (int) (dispTerm * alarmTerm));
        }
        return new DispMod(DispBranch.NONE, 0);
    }

    /** Clamp a disposition modifier so the result stays within [0,100] (:1405). */
    public static int clampDisposition(int currentDisposition, int rawMod) {
        return Math.max(-currentDisposition, Math.min(100 - currentDisposition, rawMod));
    }

    /**
     * True when this witness branch records the crime id, i.e. the
     * calm-down path may later apply (:1401-1473): permanent/mod
     * branches with a non-zero modifier, a guard at alarm &ge; 100, or
     * a fight engage (whose ONLY_IF_HOSTILE modifier then applies).
     */
    public static boolean calmApplies(DispMod mod, boolean isGuard, int alarm,
                                      boolean engages) {
        if (isGuard && alarm >= 100) {
            return true;
        }
        if (engages) {
            return true;
        }
        return mod.rawMod() != 0 && mod.branch() != DispBranch.ONLY_IF_HOSTILE
                && mod.branch() != DispBranch.NONE;
    }

    // mechanicsmanagerimp.cpp:1214-1235 (canReportCrime) @ f4bec41:
    // false at once for the player themselves, else false when any
    // proxy flag fails (non-NPC, dead, in combat with the victim,
    // knocked down, player follower).
    public static boolean canReportCrime(boolean isPlayer, boolean isNpc,
                                         boolean dead, boolean inCombatVsVictim,
                                         boolean knockedDown,
                                         boolean isPlayerFollower) {
        if (isPlayer) {
            return false;
        }
        boolean result = true;
        if (!isNpc) {
            result = false;
        }
        if (dead) {
            result = false;
        }
        if (inCombatVsVictim) {
            result = false;
        }
        if (knockedDown) {
            result = false;
        }
        if (isPlayerFollower) {
            result = false;
        }
        return result;
    }

    // mechanicsmanagerimp.cpp:1569-1577 (canCommitCrimeAgainst) @ f4bec41
    public static boolean canCommitCrimeAgainst(boolean isNpc,
                                                boolean attackerPresent,
                                                boolean targetAggressiveToAttacker,
                                                boolean engaged, boolean inPursuit,
                                                boolean werewolf,
                                                int vampirismMag) {
        return isNpc && attackerPresent && !targetAggressiveToAttacker
                && !engaged && !inPursuit && !werewolf && vampirismMag <= 0;
    }

    /**
     * Seen test (commitCrime :1165-1191): the victim saw it
     * (awareness forced by the caller for assault), any non-victim
     * witness for murder, or any witness with line of sight and
     * awareness.
     */
    public static boolean crimeSeen(int type, boolean victimAware,
                                    List<WitnessSnap> witnesses) {
        for (WitnessSnap w : witnesses) {
            if (w.isVictim() && victimAware) {
                return true;
            }
            if (type == MURDER && !w.isVictim()) {
                return true;
            }
            if (w.los() && w.awarenessOk()) {
                return true;
            }
        }
        return false;
    }

    /** Any witness able to report with Alarm &ge; 100 (commitCrime :1204-1210). */
    public static boolean reported(List<WitnessSnap> witnesses) {
        for (WitnessSnap w : witnesses) {
            if (w.canReport() && w.alarm() >= 100) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pure report outcome (commitCrime/reportCrime :1147-1517):
     * seen ⇒ run the report (bounty only when {@code reported});
     * unseen assault falls back to a direct report for a guard
     * victim not in pursuit, else combat, with no bounty.
     */
    public static ReportOutcome reportOutcome(int type, int arg, boolean victimAware,
                                              boolean victimIsGuard,
                                              boolean victimInPursuit,
                                              List<WitnessSnap> witnesses) {
        boolean aware = type == ASSAULT ? true : victimAware;
        boolean seen = crimeSeen(type, aware, witnesses);
        boolean sayThief = seen && (type == THEFT || type == PICKPOCKET);
        boolean sayIntruder = seen && (type == TRESPASSING || type == SLEEPING_IN_OWNED_BED);
        AssaultFallback fallback = AssaultFallback.NONE;
        boolean runReport = seen;
        if (!runReport && type == ASSAULT) {
            if (victimIsGuard && !victimInPursuit) {
                fallback = AssaultFallback.REPORT;
                runReport = true;
            } else {
                fallback = AssaultFallback.COMBAT;
            }
        }
        if (!runReport) {
            return new ReportOutcome(seen, false, 0, sayThief, sayIntruder,
                    fallback, List.of());
        }
        boolean rep = reported(witnesses);
        int delta = rep ? bountyFor(type, arg) : 0;
        float disp = dispFor(type, arg);
        float dispVictim = dispVictimFor(type, arg);
        float fight = fightFor(type, arg);
        float fightVictim = fightVictimFor(type, arg);
        List<WitnessOutcome> outcomes = new java.util.ArrayList<>(witnesses.size());
        for (WitnessSnap w : witnesses) {
            float term = w.isVictim() ? dispVictim : disp;
            DispMod mod = dispositionModifier(type, w.isVictim(), w.isGuard(),
                    w.alarm(), term);
            float ft = fightTerm(type, fight, fightVictim, w.isVictim(), w.alarm(),
                    fightDispositionBias(w.disp()), fightDistanceBias(w.dist()),
                    w.rating());
            boolean engages = w.rating() + ft >= 100;
            outcomes.add(new WitnessOutcome(mod.branch(), mod.rawMod(), ft, engages,
                    calmApplies(mod, w.isGuard(), w.alarm(), engages)));
        }
        return new ReportOutcome(seen, rep, delta, sayThief, sayIntruder, fallback, outcomes);
    }

    // mwmechanics/actors.cpp:1154-1169 (guard reaction) @ f4bec41:
    // unseen or below threshold -> NONE; at/above
    // threshold*multiplier -> COMBAT; else PURSUE.
    public static GuardReaction guardReaction(int bounty, boolean seenOnSight) {
        if (!seenOnSight || bounty < I_CRIME_THRESHOLD) {
            return GuardReaction.NONE;
        }
        if (bounty >= I_CRIME_THRESHOLD * I_CRIME_THRESHOLD_MULTIPLIER) {
            return GuardReaction.COMBAT;
        }
        return GuardReaction.PURSUE;
    }

    /**
     * The five dialogue globals, in order [pchascrimegold,
     * pchasgolddiscount, crimegolddiscount, crimegoldturnin,
     * pchasturnin] (mwworld/worldimp.cpp:3456-3471). The discount is
     * {@code (int)(bounty * 0.5f)} and the turn-in value
     * {@code (int)(bounty * 0.9f)} in float32; each is raised to at
     * least 1 when the bounty is positive, and each flag is 1 exactly
     * when its amount fits the player's gold.
     */
    public static int[] dialogueGlobals(int bounty, int gold) {
        int discount = (int) (bounty * F_CRIME_GOLD_DISCOUNT_MULT);
        int turnIn = (int) (bounty * F_CRIME_GOLD_TURN_IN_MULT);
        if (bounty > 0) {
            discount = Math.max(1, discount);
            turnIn = Math.max(1, turnIn);
        }
        return new int[]{bounty <= gold ? 1 : 0, discount <= gold ? 1 : 0, discount,
                turnIn, turnIn <= gold ? 1 : 0};
    }

    // mechanicsmanagerimp.cpp:1022-1030 (goToJail) @ f4bec41
    public static int jailDays(int bounty) {
        int days = bounty / I_DAYSIN_PRISON_MOD;
        return Math.max(1, days);
    }

    /** Paid-calm gate (mechanicsmanagerimp.cpp:768-791) @ f4bec41. */
    public static boolean witnessCalmed(int crimeId, int paidCrimeId) {
        return crimeId != -1 && crimeId <= paidCrimeId;
    }

    /**
     * Debug-dump bounty token: empty at zero bounty (the F3 line
     * hides), else the literal {@code bounty=<n>} (unclamped, so a
     * script-set negative bounty shows negative).
     */
    public static String bountyLine(int bounty) {
        return bounty == 0 ? "" : "bounty=" + bounty;
    }
}
