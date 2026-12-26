package io.github.jvmmw.esm;

/**
 * Creature-merchant barter gate and gold-pool state.
 *
 * <p>Barter row (mwgui/dialogue.cpp:586, :598-599 @ f4bec41): the
 * Barter topic appears whenever {@code services & AllItems} is
 * nonzero, for NPC and creature speakers alike — services come
 * polymorphically from the record's AIDT
 * (mwclass/creature.cpp:610-613 @ f4bec41;
 * {@code ESM::NPC::AllItems} is the composite at
 * components/esm3/loadnpc.hpp:51-52 @ f4bec41). Prices need no
 * creature term here: {@link BarterRules} already returns the base
 * price for {@code creatureMerchant=true} in both directions
 * (mechanicsmanagerimp.cpp:578-579 @ f4bec41) and rejects creature
 * haggling (tradewindow.cpp:56-60 @ f4bec41), and the 75 percent
 * offer caps never bind a creature price (tradewindow.cpp:623-638
 * @ f4bec41).</p>
 *
 * <p>Gold pool (mwmechanics/creaturestats.hpp:73 @ f4bec41): the
 * merchant's money sits outside the inventory as the creature-stats
 * gold pool, seeded at {@code 0} with an epoch last-restock stamp.
 * At dialogue open the pool resets to exactly the record base gold
 * ({@code Creature::getBaseGold}, mwclass/creature.cpp:829-832
 * @ f4bec41) once the timestamp reaches last-restock plus
 * {@code fBarterGoldResetDelay} (mwgui/dialogue.cpp:522, :525-541
 * @ f4bec41); {@link MerchantRestockRules} owns that due/reset
 * reading and this class reuses it. A settled trade then moves the
 * pool by the signed balance — pool minus balance, so a positive
 * balance (merchant owes the player) drains it — while the player's
 * own gold moves through the container store
 * (tradewindow.cpp:469-475 @ f4bec41). The displayed merchant gold
 * is this pool, never a {@code gold_001} pile in the trade store
 * (tradewindow.cpp:655-659 @ f4bec41).</p>
 *
 * <p>Pure state only: the integrator keys one {@link PoolState} per
 * creature id, supplies the NPDT base gold, the world clock and the
 * GMST delay, and persists pool plus stamp beside its other
 * merchant state.</p>
 */
public final class CreatureMerchantRules {

    /** {@code ESM::NPC::AllItems} composite (loadnpc.hpp:51-52 @ f4bec41). */
    public static final int ALL_ITEMS_SERVICES = 0x27FF;

    private CreatureMerchantRules() {
    }

    /**
     * Whether a services bitfield carries any AllItems bit, which is
     * the whole barter-row gate (dialogue.cpp:598-599 @ f4bec41): a
     * single trade bit (for example Potions alone) opens barter.
     */
    public static boolean offersBarter(int services) {
        return (services & ALL_ITEMS_SERVICES) != 0;
    }

    /** Barter gate over a creature record; a missing record never trades. */
    public static boolean offersBarter(EsmCreature creature) {
        return creature != null && offersBarter(creature.services);
    }

    /**
     * One creature merchant's gold pool plus last-restock stamp in
     * elapsed-hours coordinates. {@code lastRestockHours} null reads
     * the epoch, upstream's default-constructed stamp
     * (creaturestats.hpp:70 @ f4bec41; see
     * {@link MerchantRestockRules#UNSTAMPED_LAST_RESTOCK_HOURS}).
     */
    public record PoolState(int goldPool, Double lastRestockHours) {

        /** Spawn state: empty pool, never rested (creaturestats.hpp:70, :73 @ f4bec41). */
        public static PoolState fresh() {
            return new PoolState(0, null);
        }

        /**
         * Whether the pool covers a payout balance, using the trade
         * window's signed convention: a positive balance is money
         * the merchant owes the player and must not exceed the pool
         * (tradewindow.cpp:421-426 @ f4bec41); a zero or negative
         * balance pays the merchant instead and always passes here
         * (the player's own affordability is checked separately,
         * tradewindow.cpp:413-418 @ f4bec41).
         */
        public boolean canAffordBalance(int balance) {
            return balance <= 0 || goldPool >= balance;
        }

        /**
         * Dialogue-open restock (dialogue.cpp:522, :525-541
         * @ f4bec41): when the reset is due the pool becomes exactly
         * {@code baseGold} and the stamp becomes now; otherwise
         * pool and stamp stand. Pool readings follow
         * {@link MerchantRestockRules#goldAfterRestock}, the shipped
         * Java restock reading (negative readings clamp to zero).
         */
        public PoolState onDialogueOpen(int baseGold, double nowHours, double delayHours) {
            boolean due = MerchantRestockRules.goldRestockDue(nowHours, lastRestockHours, delayHours);
            int pool = MerchantRestockRules.goldAfterRestock(goldPool, baseGold, nowHours,
                MerchantRestockRules.lastRestockTimeOrEpoch(lastRestockHours), delayHours);
            return new PoolState(pool, due ? Double.valueOf(nowHours) : lastRestockHours);
        }

        /**
         * Pool after a settled trade balance
         * (tradewindow.cpp:473-474 @ f4bec41): pool minus balance,
         * stamp unchanged. Unclamped as upstream; the caller gates
         * payouts through {@link #canAffordBalance} first.
         */
        public PoolState afterBalance(int balance) {
            return new PoolState(goldPool - balance, lastRestockHours);
        }
    }
}
