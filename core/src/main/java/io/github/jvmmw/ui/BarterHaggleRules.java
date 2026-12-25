package io.github.jvmmw.ui;

import io.github.jvmmw.esm.BarterRules;

import java.util.Objects;

/**
 * Player haggle offer for the barter window: what the merchant
 * expects (the list-price net of both piles), what the player
 * offers instead, and whether the merchant takes it. The roll
 * itself stays with {@link BarterRules#haggle} (tradewindow.cpp
 * :48-116 @ f4bec41); this helper adds the offer arithmetic
 * around it: signed offers on the merchant-offer axis (negative
 * means the player is buying, tradewindow.cpp:65-69, :447), the
 * +/- steppers and typed-amount entry (:537-576), the
 * pile-change retarget that keeps the player's adjustment
 * (:641-644), the gold limits checked before gold moves
 * (:413-426), and the disposition delta applied after the roll
 * (:450-456). Offering exactly the merchant price skips the roll
 * entirely, as upstream, so the no-haggle path prices exactly as
 * before.
 *
 * <p>Disposition here is the derived disposition the caller
 * already computes for pricing (0..100); 0 is a real reading
 * (its term is -50), not a missing input. Gold movement and the
 * item transfers stay with the caller: {@link Outcome} reports
 * the signed amount to settle.</p>
 */
public final class BarterHaggleRules {

    /** The haggle inputs upstream reads at offer time (tradewindow.cpp:71-87 @ f4bec41). */
    public record Terms(int disposition, int playerMercantile, int playerLuck, int playerPersonality,
                        int merchantMercantile, int merchantLuck, int merchantPersonality,
                        float playerFatigueTerm, float merchantFatigueTerm, boolean merchantIsNpc) {
    }

    /**
     * Outcome of one submitted offer. {@code playerOffer} is the
     * clamped signed amount to settle (negative: player pays);
     * {@code dispositionDelta} is the upstream barter delta for
     * an NPC merchant, 0 for a creature; {@code mercantileSkillGain}
     * is the percent saved on an accepted haggle, 0 otherwise.
     */
    public record Outcome(boolean accepted, int playerOffer, int merchantOffer,
                          int dispositionDelta, int mercantileSkillGain) {
    }

    private BarterHaggleRules() {
    }

    /** Absolute amount of a signed offer; {@code Integer.MIN_VALUE} reads as {@code MAX_VALUE} (tradewindow.cpp:170-171 @ f4bec41 bans INT_MIN for the same reason). */
    public static int magnitudeOf(int signedOffer) {
        return signedOffer == Integer.MIN_VALUE ? Integer.MAX_VALUE : Math.abs(signedOffer);
    }

    /**
     * Signed offer carrying {@code magnitude} on the current
     * offer's side (tradewindow.cpp:383, :542 @ f4bec41). A zero
     * current offer takes the positive side, as upstream.
     */
    public static int withMagnitude(int currentSignedOffer, int magnitude) {
        int mag = magnitudeOf(magnitude);
        if (mag == 0) {
            return 0;
        }
        return currentSignedOffer < 0 ? -mag : mag;
    }

    /**
     * What the amount edit box yields (tradewindow.cpp:537-550
     * @ f4bec41): the typed value on the current offer's sign, a
     * negative typed value flips the side, and unparseable text
     * or a zero result keeps the current offer. The result is not
     * gold-clamped here; callers run {@link #clampOffer} next.
     */
    public static int parseEnteredOffer(String text, int currentSignedOffer) {
        if (text == null) {
            return currentSignedOffer;
        }
        final int entered;
        try {
            entered = Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return currentSignedOffer;
        }
        int candidate = (currentSignedOffer < 0 ? -1 : 1) * entered;
        return candidate == 0 ? currentSignedOffer : candidate;
    }

    /**
     * Clamp a signed offer to the gold that can settle it: the
     * player's gold when buying (offer below zero), the
     * merchant's gold when selling (tradewindow.cpp:413-426
     * @ f4bec41). Negative gold readings count as zero; the
     * magnitude never goes negative.
     */
    public static int clampOffer(int playerOffer, int playerGold, int merchantGold) {
        int limit = playerOffer < 0 ? Math.max(0, playerGold)
            : playerOffer > 0 ? Math.max(0, merchantGold) : 0;
        int mag = Math.min(magnitudeOf(playerOffer), limit);
        return playerOffer < 0 ? -mag : mag;
    }

    /**
     * One +/- step (tradewindow.cpp:552-576 @ f4bec41): increase
     * pays one more when buying and demands one more when
     * selling; decrease mirrors. The stepped offer is clamped to
     * the settling gold, and the overflow ends keep the offer.
     */
    public static int stepOffer(int currentSignedOffer, boolean increase, int playerGold, int merchantGold) {
        if (currentSignedOffer == Integer.MAX_VALUE || currentSignedOffer == Integer.MIN_VALUE + 1) {
            return clampOffer(currentSignedOffer, playerGold, merchantGold);
        }
        int stepped = currentSignedOffer + (increase ? (currentSignedOffer < 0 ? -1 : 1)
                                                     : (currentSignedOffer < 0 ? 1 : -1));
        return clampOffer(stepped, playerGold, merchantGold);
    }

    /**
     * Retarget a standing offer after the piles change
     * (tradewindow.cpp:641-644 @ f4bec41): the player's haggle
     * adjustment carries over by the merchant offer's change,
     * then the result clamps to the settling gold.
     */
    public static int retargetOffer(int previousMerchantOffer, int currentSignedOffer, int newMerchantOffer,
                                    int playerGold, int merchantGold) {
        long retargeted = (long) currentSignedOffer + ((long) newMerchantOffer - (long) previousMerchantOffer);
        long clamped = Math.max(-(long) Integer.MAX_VALUE, Math.min((long) Integer.MAX_VALUE, retargeted));
        return clampOffer((int) clamped, playerGold, merchantGold);
    }

    /** {@link #evaluate} with the offer left at the merchant price: the no-haggle path. */
    public static Outcome evaluateAtMerchantOffer(int merchantOffer, int playerGold, int merchantGold,
                                                  Terms terms, int roll) {
        return evaluate(merchantOffer, merchantOffer, playerGold, merchantGold, terms, roll);
    }

    /**
     * Run one submitted offer through the upstream gate. The
     * offer clamps to the settling gold first (tradewindow.cpp
     * :413-426 @ f4bec41); the roll reads in 1..100 upstream
     * (:90), out-of-range inputs clamp. Accepting at or below the
     * merchant offer never rolls (:51-54). The disposition delta
     * applies only to NPC merchants (:450-456).
     */
    public static Outcome evaluate(int merchantOffer, int playerOffer, int playerGold, int merchantGold,
                                   Terms terms, int roll) {
        Objects.requireNonNull(terms, "terms");
        int clampedOffer = clampOffer(playerOffer, playerGold, merchantGold);
        int clampedRoll = Math.max(1, Math.min(100, roll));
        boolean accepted = BarterRules.haggle(clampedOffer, merchantOffer, terms.merchantIsNpc(),
            terms.disposition(), terms.playerMercantile(), terms.playerLuck(), terms.playerPersonality(),
            terms.merchantMercantile(), terms.merchantLuck(), terms.merchantPersonality(),
            terms.playerFatigueTerm(), terms.merchantFatigueTerm(), clampedRoll);
        int delta = !terms.merchantIsNpc() ? 0
            : accepted ? BarterRules.BARTER_SUCCESS_DISPOSITION : BarterRules.BARTER_FAIL_DISPOSITION;
        int gain = accepted ? BarterRules.mercantileSkillGain(clampedOffer, merchantOffer) : 0;
        return new Outcome(accepted, clampedOffer, merchantOffer, delta, gain);
    }
}
