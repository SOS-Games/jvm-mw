package io.github.jvmmw.actor;

/**
 * Pure detection range decisions (actors.cpp / mechanicsmanagerimp.cpp
 * @ f4bec41).
 *
 * <p>Upstream AIDT (components/esm3/aipackage.hpp:15-23 @ f4bec41) is
 * hello (u16 greeting distance), fight/flee/alarm (u8 bytes), padding and
 * services (i32): it carries no sight or sound range. Detection range
 * emerges from three upstream gates instead: the actors-processing-range
 * early-out in engageCombat (actors.cpp:627-631 @ f4bec41), line of sight
 * at eye level (mtphysics.cpp:764-779 @ f4bec41), and the awareness roll
 * plus fight-distance bias (mechanicsmanagerimp.cpp:1612-1683 and
 * 1864-1909 @ f4bec41). This helper owns the distance gates and the
 * LOS refresh decision; the raycasts and awareness roll stay with
 * their existing call sites.
 *
 * <p>Absent-AIDT defaults follow the upstream blank-then-override loads:
 * NPC hello/fight/flee 30 (loadnpc.cpp:44 @ f4bec41), creature fight 90
 * and flee 20 (loadcrea.cpp:30-31 @ f4bec41). The de-aggro leash keeps
 * today's 4096 (NpcMannequin LEASH_RANGE) because upstream has no leash
 * field; combat end rides canFight/packages upstream.
 */
public final class DetectionRules {

    // components/settings/categories/game.hpp:30-31 @ f4bec41: clamp
    // 3584..7168; settings-default.cfg default 7168 (see enemiesNearby).
    public static final float PROCESSING_RANGE = 7168f;
    public static final float PROCESSING_RANGE_MIN = 3584f;
    public static final float PROCESSING_RANGE_MAX = 7168f;

    /**
     * Live {@code Game/actors processing range} value sanitized like
     * game.hpp:30-31 @ f4bec41 ({@code makeClampSanitizerInt(3584, 7168)}):
     * null or NaN reads the 7168 default, anything else clamps into
     * 3584..7168. The setting itself is an int upstream
     * (settings-default.cfg:273); float keys here so a
     * {@code Supplier<Float>} feed needs no boxing dance.
     */
    public static float processingRangeFromSetting(Float value) {
        return value == null ? PROCESSING_RANGE : clampProcessingRange(value);
    }

    /** Int-setting overload (the upstream declared kind), same clamp. */
    public static float processingRangeFromSetting(Integer value) {
        return value == null ? PROCESSING_RANGE : clampProcessingRange(value.floatValue());
    }

    private static float clampProcessingRange(float value) {
        if (Float.isNaN(value)) {
            return PROCESSING_RANGE;
        }
        return Math.max(PROCESSING_RANGE_MIN, Math.min(PROCESSING_RANGE_MAX, value));
    }

    /** Today's de-aggro leash (NpcMannequin.LEASH_RANGE), kept as fallback. */
    public static final float LEASH_RANGE = 4096f;

    // components/esm3/loadnpc.cpp:44 @ f4bec41 (blank defaults).
    public static final int NPC_DEFAULT_HELLO = 30;
    public static final int NPC_DEFAULT_FIGHT = 30;
    public static final int NPC_DEFAULT_FLEE = 30;

    // components/esm3/loadcrea.cpp:30-31 @ f4bec41 (blank defaults).
    public static final int CREATURE_DEFAULT_FIGHT = 90;
    public static final int CREATURE_DEFAULT_FLEE = 20;

    // GMST iFightDistanceBase / fFightDistanceMultiplier (Morrowind.esm);
    // combat.cpp getFightDistanceBias @ f4bec41, mirrored by
    // CombatRules.fightDistanceBias.
    private static final int FIGHT_DISTANCE_BASE = 20;
    private static final float FIGHT_DISTANCE_MULTIPLIER = 0.005f;

    private DetectionRules() {
    }

    /** NPC fight byte with the upstream absent-AIDT default (-1 sentinel). */
    public static int effectiveNpcFight(int storedAiFight) {
        return storedAiFight >= 0 ? storedAiFight : NPC_DEFAULT_FIGHT;
    }

    /** NPC hello (greeting) distance with the upstream absent-AIDT default. */
    public static int effectiveNpcHello(int storedAiHello) {
        return storedAiHello >= 0 ? storedAiHello : NPC_DEFAULT_HELLO;
    }

    /** NPC flee byte with the upstream absent-AIDT default. */
    public static int effectiveNpcFlee(int storedAiFlee) {
        return storedAiFlee >= 0 ? storedAiFlee : NPC_DEFAULT_FLEE;
    }

    /** Creature fight byte; absent AIDT reads the loadcrea.cpp:30 default. */
    public static int effectiveCreatureFight(int storedAiFight, boolean hasAidData) {
        return hasAidData ? storedAiFight : CREATURE_DEFAULT_FIGHT;
    }

    /** Creature flee byte; absent AIDT reads the loadcrea.cpp:31 default. */
    public static int effectiveCreatureFlee(int storedAiFlee, boolean hasAidData) {
        return hasAidData && storedAiFlee >= 0 ? storedAiFlee : CREATURE_DEFAULT_FLEE;
    }

    /**
     * engageCombat processing gate (actors.cpp:630-631 @ f4bec41):
     * squared 3D distance past the range never engages. Boundary inclusive.
     */
    public static boolean withinProcessingRange(float distSq3d) {
        return withinProcessingRange(distSq3d, PROCESSING_RANGE);
    }

    /**
     * Same gate at a live range (already sanitized, e.g. via
     * {@link #processingRangeFromSetting(Float)}); boundary inclusive.
     */
    public static boolean withinProcessingRange(float distSq3d, float range) {
        return distSq3d <= range * range;
    }

    /** Java de-aggro leash on squared 2D distance; boundary inclusive. */
    public static boolean withinLeash(float distSq2d) {
        return distSq2d <= LEASH_RANGE * LEASH_RANGE;
    }

    /** Greeting gate on the AIDT hello distance; boundary inclusive. */
    public static boolean withinHelloRange(float distSq, int helloDistance) {
        float range = Math.max(0, helloDistance);
        return distSq <= range * range;
    }

    /** AiCombat LOS refresh cadence (aicombat.cpp:353 @ f4bec41). */
    public static final float LOS_UPDATE_SECONDS = 0.5f;

    /**
     * AiCombat updateLOS expiry (aicombat.cpp:354-357 @ f4bec41) plus
     * the per-target key: a verdict cached against another target
     * (or the player) never answers for this one, so a target switch
     * refreshes even inside the 0.5s window. Upstream keys its
     * package storage by target the same way (aicombat.cpp:350-356
     * @ f4bec41) and its physics LOS cache by unordered actor pair
     * (mtphysics.cpp:681-696 @ f4bec41).
     */
    public static boolean losRefreshDue(boolean sameTarget, float losTimer) {
        return !sameTarget || losTimer <= 0f;
    }

    /**
     * True when fight plus the truncated distance/disposition bias sum
     * reaches 100 at {@code dist} (mechanicsmanagerimp.cpp:1892-1908
     * @ f4bec41, calm/already-in-combat terms excluded).
     */
    public static boolean isAggressiveAt(int fight, float fightDispositionBias, float dist) {
        float distanceBias = FIGHT_DISTANCE_BASE - FIGHT_DISTANCE_MULTIPLIER * dist;
        int adjustedFight = fight + (int) (distanceBias + fightDispositionBias);
        return adjustedFight >= 100;
    }

    /**
     * Largest distance at which {@link #isAggressiveAt} still holds,
     * capped at the processing range; -1 when even point-blank fails.
     * The bias is monotone decreasing in distance, so binary search on
     * the same integer-truncated formula keeps the boundary exact.
     */
    public static float maxAggressiveDistance(int fight, float fightDispositionBias) {
        return maxAggressiveDistance(fight, fightDispositionBias, PROCESSING_RANGE);
    }

    /**
     * Same cap at a live processing range; the cap sanitizes through
     * the game.hpp:30-31 @ f4bec41 clamp before use.
     */
    public static float maxAggressiveDistance(int fight, float fightDispositionBias, float range) {
        if (!isAggressiveAt(fight, fightDispositionBias, 0f)) {
            return -1f;
        }
        float lo = 0f;
        float hi = clampProcessingRange(range);
        if (isAggressiveAt(fight, fightDispositionBias, hi)) {
            return hi;
        }
        for (int i = 0; i < 40; i++) {
            float mid = (lo + hi) * 0.5f;
            if (isAggressiveAt(fight, fightDispositionBias, mid)) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    // ---- Proximity greeting (actors.cpp:477-573 @ f4bec41) ----

    /** actors.cpp:240 @ f4bec41: greeting state polls every 0.25s. */
    public static final float GREETING_POLL_SECONDS = 0.25f;

    /** actors.cpp:541 @ f4bec41: qualifying polls before the "hello" dispatch. */
    public static final int GREETING_INITIAL_DELAY_TICKS = 2;

    // Vanilla GMST defaults (defaultgmsts.cpp:1929-1930, :1730 @ f4bec41):
    // iGreetDistanceMultiplier 6, iGreetDuration 4, fGreetDistanceReset 512.
    public static final int GREET_DISTANCE_MULTIPLIER_DEFAULT = 6;
    public static final int GREET_DURATION_DEFAULT_SECONDS = 4;
    public static final float GREET_DISTANCE_RESET_DEFAULT = 512f;

    /**
     * Greeting voice range (actors.cpp:523-524 @ f4bec41): the AIDT
     * hello setting times the GMST multiplier. Negative inputs clamp
     * to zero, as no negative range can admit a distance.
     */
    public static float greetingDistance(int effectiveHello, int multiplier) {
        return Math.max(0, effectiveHello) * (float) Math.max(0, multiplier);
    }

    /** In-progress length in polls (actors.cpp:555 @ f4bec41). */
    public static int greetingDurationTicks(int durationSeconds) {
        return (int) (durationSeconds / GREETING_POLL_SECONDS);
    }

    /** GreetingState (greetingstate.hpp:6-11 @ f4bec41). */
    public enum GreetingState { NONE, IN_PROGRESS, DONE }

    /**
     * Per-actor greeting decision (actors.cpp:532-569 @ f4bec41), one
     * poll per {@link #updateTick} call. The caller owns the hard
     * gates (combat, swimming, package, paralysis — actors.cpp:487-494
     * @ f4bec41) via {@link #reset}, the 3D distance squared, and the
     * eligible verdict (range handled here; player-dead, hidden, LOS
     * and awareness upstream at :536-539 @ f4bec41 arrive folded into
     * {@code eligible}). Returns true exactly on the dispatch poll:
     * the caller then makes the say("hello") call (actors.cpp:545
     * @ f4bec41) and reports it through {@link #dispatchOutcome}.
     */
    public static final class GreetingTracker {
        private GreetingState state = GreetingState.NONE;
        private int timer;

        public GreetingState state() {
            return state;
        }

        public int timer() {
            return timer;
        }

        /** Hard-gate reset (actors.cpp:491-493 @ f4bec41). */
        public void reset() {
            state = GreetingState.NONE;
            timer = 0;
        }

        /**
         * One 0.25s poll in upstream order: a None-state increment
         * may dispatch, an InProgress timer may expire to Done, then
         * the >= reset distance returns any non-None state to None
         * (:565-569 @ f4bec41). A None timer held across lapses or
         * excursions is upstream behavior, not a bug: only the reset
         * above and {@link #reset} clear it.
         */
        public boolean updateTick(boolean eligible, float distSq, float helloRange,
                                  float resetRange, int durationTicks) {
            boolean fired = false;
            if (state == GreetingState.NONE) {
                if (eligible && distSq <= helloRange * helloRange) {
                    timer++;
                }
                if (timer >= GREETING_INITIAL_DELAY_TICKS) {
                    state = GreetingState.IN_PROGRESS;
                    fired = true;
                    timer = 0;
                }
            }
            if (state == GreetingState.IN_PROGRESS) {
                timer++;
                if (timer > durationTicks) {
                    state = GreetingState.DONE;
                    timer = 0;
                }
            }
            if (state != GreetingState.NONE && distSq >= resetRange * resetRange) {
                state = GreetingState.NONE;
                timer = 0;
            }
            return fired;
        }

        /** say() returned false: the dispatch lands Done at once (:545-546 @ f4bec41). */
        public void dispatchOutcome(boolean said) {
            if (!said && state == GreetingState.IN_PROGRESS) {
                state = GreetingState.DONE;
                timer = 0;
            }
        }
    }
}
