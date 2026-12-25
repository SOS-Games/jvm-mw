/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * Merchant restocking rules, upstream-exact: inventory supply is
 * <b>untimed</b> and only the gold pool is timed.
 *
 * <p>Inventory (containeritemmodel.cpp:112-120, :134-141 @ f4bec41):
 * buying from a negative-count (restocking) stack copies a fresh
 * item to the buyer and never decrements the stack, so its
 * available magnitude sits at the template level forever — there is
 * no elapsed-time refill rate. A finite (positive-count) stack is
 * spent for good: a sold-out common item and a sold unique item
 * alike stay at zero, and no stack ever grows past its current
 * signed count on restock. Items the player sold to the merchant
 * stay in the store untouched by restock (a partial sale stacks
 * through {@link ContainerStore}; negativity is infectious there,
 * containerstore.cpp:1030-1036 @ f4bec41).</p>
 *
 * <p>Gold (dialogue.cpp:525-541 @ f4bec41): at dialogue open, when
 * the world timestamp reaches the last-restock time plus
 * {@code fBarterGoldResetDelay} (default 24h,
 * defaultgmsts.cpp:1643 @ f4bec41), the pool resets to exactly the
 * base gold — up or down — and the last-restock time becomes now.
 * Upstream persists both pool and timestamp per merchant
 * (creaturestats.cpp:514-515, :569, :574 @ f4bec41); Java's save
 * layer excludes them today (SaveSnapshot.java:32-36), so the
 * clock, last-restock map and base gold arrive as parameters and
 * the integrator owns persistence. Exact-entry item and gold
 * transfers live in {@link MerchantStoreRules}; this class owns
 * only the restock decision and its store application, routed
 * through {@link ContainerStore#applyRestockedCount} so an
 * unchanged count never disturbs condition or charge pools.</p>
 */
public final class MerchantRestockRules {
    /** GMST {@code fBarterGoldResetDelay} default in hours (defaultgmsts.cpp:1643 @ f4bec41). */
    public static final double BARTER_GOLD_RESET_DELAY_HOURS =
        MerchantStoreRules.BARTER_GOLD_RESET_DELAY_HOURS;

    /**
     * Epoch reading for a merchant that has never rested: upstream
     * {@code CreatureStats::mLastRestock} default-constructs to
     * {@code TimeStamp(0, 0)} (creaturestats.hpp:70, timestamp.hpp:20
     * @ f4bec41), so in elapsed-hours coordinates the unstamped
     * reading is 0.0, identical to a stamp genuinely taken at the
     * epoch. Our clock is forward-moved hours only
     * (ClearCycle.hoursPassed, session origin 0), so 0.0 is the
     * epoch here too: a fresh merchant's first reset is due only
     * once the clock reaches the delay past 0.0, instead of the
     * former {@code Double.NEGATIVE_INFINITY} default, which forced
     * a reset (and a first-contact stamp) at the first dialogue.
     */
    public static final double UNSTAMPED_LAST_RESTOCK_HOURS = 0.0;

    private MerchantRestockRules() {
    }

    /** Whether a signed count marks restocking supply (containeritemmodel.cpp:134-137 @ f4bec41). */
    public static boolean isRestockingSigned(int signedCount) {
        return signedCount < 0;
    }

    /** Whether an entry is restocking supply; null reads false. */
    public static boolean isRestocking(ItemUnit entry) {
        return entry != null && isRestockingSigned(entry.getCount(false));
    }

    /**
     * Saturating magnitude: {@code Integer.MIN_VALUE} reads
     * {@code Integer.MAX_VALUE} instead of wrapping negative,
     * unlike {@link Math#abs(int)}.
     */
    public static int magnitude(int signedCount) {
        return signedCount == Integer.MIN_VALUE ? Integer.MAX_VALUE : Math.abs(signedCount);
    }

    /** Units a buyer can take from an entry; null reads 0 and never goes negative. */
    public static int availableCount(ItemUnit entry) {
        return entry == null ? 0 : magnitude(entry.getCount(false));
    }

    /**
     * Signed count after a restock evaluation with the given elapsed
     * in-game hours. Upstream inventory restock has no timer and no
     * rate: a restocking (negative) stack keeps its exact signed
     * count because buys copy instead of decrementing
     * (containeritemmodel.cpp:134-141 @ f4bec41), and a finite or
     * zero stack keeps its count because nothing refills it
     * (dialogue.cpp:525-541 @ f4bec41 resets gold only). The elapsed
     * parameter keeps the integrator's clock hook symmetric with
     * gold and is deliberately not consulted; zero, negative and
     * non-finite elapsed all read the same — unchanged.
     */
    public static int restockedSignedCount(int currentSignedCount, double elapsedHours) {
        return currentSignedCount;
    }

    /**
     * Whether the gold reset is due: now has reached the last
     * restock time plus the delay, inclusive
     * (dialogue.cpp:535 @ f4bec41). Delegates to
     * {@link MerchantStoreRules#goldRestockDue}.
     */
    // OpenMW dialogue.cpp:528-535 @ f4bec41
    public static boolean goldRestockDue(double nowHours, double lastRestockTimeHours, double delayHours) {
        return MerchantStoreRules.goldRestockDue(nowHours, lastRestockTimeHours, delayHours);
    }

    /**
     * Effective last-restock reading for a possibly unstamped
     * merchant: null (never rested, not yet saved) reads the epoch
     * {@link #UNSTAMPED_LAST_RESTOCK_HOURS}; any stamped value —
     * including a genuine stamped 0.0 — passes through unchanged.
     * Upstream has no distinct unstamped state: the field simply
     * starts at {@code TimeStamp(0, 0)} (timestamp.hpp:20
     * @ f4bec41), and reading a default-constructed or restored
     * epoch stamp is the same comparison (dialogue.cpp:535
     * @ f4bec41).
     */
    public static double lastRestockTimeOrEpoch(Double stampedLastRestockHours) {
        return stampedLastRestockHours == null
            ? UNSTAMPED_LAST_RESTOCK_HOURS
            : stampedLastRestockHours.doubleValue();
    }

    /**
     * Due reading through {@link #lastRestockTimeOrEpoch}: a
     * never-rested merchant is due exactly when a merchant stamped
     * at the epoch would be — not before the delay has elapsed
     * since 0.0 (dialogue.cpp:535 @ f4bec41).
     */
    public static boolean goldRestockDue(double nowHours, Double stampedLastRestockHours, double delayHours) {
        return goldRestockDue(nowHours, lastRestockTimeOrEpoch(stampedLastRestockHours), delayHours);
    }

    /**
     * Delay in hours read from a raw GMST value: a {@link Number}
     * (the FLTV arm, {@code GmstLookup} values are Float for FLTV),
     * its string form (trimmed, parsed as a double), or anything
     * else. Missing (null), unparsable, non-finite (NaN/infinite)
     * and non-numeric readings fall back to the upstream default
     * {@code fBarterGoldResetDelay} 24h (defaultgmsts.cpp:1643
     * @ f4bec41). Finite values pass through unclamped — upstream
     * feeds the GMST float straight into the comparison
     * (dialogue.cpp:528-535 @ f4bec41), so a zero delay is due at
     * once and a negative delay is always due. The non-finite
     * fallback is this seam's own guard: a textual "NaN" would
     * otherwise parse successfully and silently disable restock.
     */
    public static double parseDelayHours(Object rawGmstValue) {
        double parsed;
        if (rawGmstValue instanceof Number number) {
            parsed = number.doubleValue();
        } else if (rawGmstValue instanceof String text) {
            String trimmed = text.trim();
            if (trimmed.isEmpty()) {
                return BARTER_GOLD_RESET_DELAY_HOURS;
            }
            try {
                parsed = Double.parseDouble(trimmed);
            } catch (NumberFormatException unparsable) {
                return BARTER_GOLD_RESET_DELAY_HOURS;
            }
        } else {
            return BARTER_GOLD_RESET_DELAY_HOURS;
        }
        return Double.isFinite(parsed) ? parsed : BARTER_GOLD_RESET_DELAY_HOURS;
    }

    /**
     * Gold pool after a restock evaluation: exactly base gold
     * (clamped at zero) when due — a reset, not a top-up, so an
     * above-base pool comes down too (dialogue.cpp:537 @ f4bec41) —
     * otherwise the current pool. Negative readings clamp to zero
     * so a restock amount is never negative.
     */
    public static int goldAfterRestock(int currentGold, int baseGold, double nowHours,
                                       double lastRestockTimeHours, double delayHours) {
        if (goldRestockDue(nowHours, lastRestockTimeHours, delayHours)) {
            return Math.max(0, baseGold);
        }
        return Math.max(0, currentGold);
    }

    /**
     * Apply the dialogue-open restock upstream performs
     * (dialogue.cpp:522, :525-541 @ f4bec41): first route every
     * non-gold entry through {@link #restockedSignedCount} with the
     * elapsed hours since the last restock — upstream leaves
     * inventory counts exactly as they are, so restocking stacks
     * stay perpetual, spent finite stacks stay spent and
     * player-sold items stay put — then apply the timed gold reset
     * through {@link MerchantStoreRules#restockGold}, which stamps
     * the new last-restock time when it fires. A null store changes
     * nothing and reports no reset.
     */
    public static MerchantStoreRules.RestockDecision applyDialogueOpenRestock(
            ContainerStore merchant, int baseGold, double nowHours,
            double lastRestockTimeHours, double delayHours) {
        if (merchant == null) {
            return new MerchantStoreRules.RestockDecision(false, 0, lastRestockTimeHours);
        }
        double elapsedHours = nowHours - lastRestockTimeHours;
        List<ItemUnit> entries = new ArrayList<>(merchant.entries());
        for (ItemUnit entry : entries) {
            if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                continue;
            }
            merchant.applyRestockedCount(entry, restockedSignedCount(entry.getCount(false), elapsedHours));
        }
        return MerchantStoreRules.restockGold(merchant, baseGold, nowHours, lastRestockTimeHours, delayHours);
    }
}
