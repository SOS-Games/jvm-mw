package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Creature barter gate and gold-pool restock/trade state on synthetic state. */
class CreatureMerchantRulesTest {

    // dialogue.cpp:598-599 @ f4bec41: any single AllItems bit opens
    // the Barter row (loadnpc.hpp:38-52 @ f4bec41); service bits
    // outside the composite (Spells 0x800, Training 0x4000) do not.
    @Test
    void barterGateReadsAnyAllItemsBit() {
        assertTrue(CreatureMerchantRules.offersBarter(0x27FF));
        assertTrue(CreatureMerchantRules.offersBarter(0x0001));
        assertTrue(CreatureMerchantRules.offersBarter(0x2000));
        assertFalse(CreatureMerchantRules.offersBarter(0));
        assertFalse(CreatureMerchantRules.offersBarter(0x0800));
        assertFalse(CreatureMerchantRules.offersBarter(0x4000));
        assertEquals(0x27FF, CreatureMerchantRules.ALL_ITEMS_SERVICES);
    }

    @Test
    void barterGateOverCreatureRecord() {
        EsmCreature creature = new EsmCreature();
        creature.id = "scrib";
        assertFalse(CreatureMerchantRules.offersBarter(creature));
        creature.services = 0x0010;
        assertTrue(CreatureMerchantRules.offersBarter(creature));
        assertFalse(CreatureMerchantRules.offersBarter((EsmCreature) null));
    }

    @Test
    void freshPoolIsZeroAndUnstamped() {
        CreatureMerchantRules.PoolState fresh = CreatureMerchantRules.PoolState.fresh();
        assertEquals(0, fresh.goldPool());
        assertNull(fresh.lastRestockHours());
    }

    // dialogue.cpp:535-540 @ f4bec41: due exactly when now reaches
    // last + delay (epoch 0 for a fresh merchant), resetting to
    // exactly base gold and stamping now.
    @Test
    void dialogueOpenRestocksOnlyWhenDue() {
        CreatureMerchantRules.PoolState fresh = CreatureMerchantRules.PoolState.fresh();
        CreatureMerchantRules.PoolState early = fresh.onDialogueOpen(500, 10.0, 24.0);
        assertEquals(0, early.goldPool());
        assertNull(early.lastRestockHours());

        CreatureMerchantRules.PoolState due = fresh.onDialogueOpen(500, 24.0, 24.0);
        assertEquals(500, due.goldPool());
        assertEquals(24.0, due.lastRestockHours());
    }

    @Test
    void restockResetsDownAndKeepsStampWhenNotDue() {
        CreatureMerchantRules.PoolState rich = new CreatureMerchantRules.PoolState(800, 0.0);
        CreatureMerchantRules.PoolState reset = rich.onDialogueOpen(500, 30.0, 24.0);
        assertEquals(500, reset.goldPool());
        assertEquals(30.0, reset.lastRestockHours());

        CreatureMerchantRules.PoolState stamped = new CreatureMerchantRules.PoolState(300, 100.0);
        CreatureMerchantRules.PoolState kept = stamped.onDialogueOpen(500, 110.0, 24.0);
        assertEquals(300, kept.goldPool());
        assertEquals(100.0, kept.lastRestockHours());
    }

    @Test
    void restockClampsNegativeBaseGold() {
        CreatureMerchantRules.PoolState state = new CreatureMerchantRules.PoolState(10, 0.0);
        assertEquals(0, state.onDialogueOpen(-50, 24.0, 24.0).goldPool());
    }

    // tradewindow.cpp:473-474 @ f4bec41: pool minus the signed
    // balance (positive drains the merchant, negative fills it),
    // last-restock stamp untouched.
    @Test
    void tradeBalanceMovesPool() {
        CreatureMerchantRules.PoolState state = new CreatureMerchantRules.PoolState(500, 24.0);
        assertEquals(380, state.afterBalance(120).goldPool());
        assertEquals(580, state.afterBalance(-80).goldPool());
        CreatureMerchantRules.PoolState even = state.afterBalance(0);
        assertEquals(500, even.goldPool());
        assertEquals(24.0, even.lastRestockHours());
    }

    // tradewindow.cpp:421-426 @ f4bec41: a positive balance must
    // not exceed the pool; zero/negative balances never draw on it.
    @Test
    void payoutGateReadsPool() {
        CreatureMerchantRules.PoolState state = new CreatureMerchantRules.PoolState(500, null);
        assertTrue(state.canAffordBalance(500));
        assertFalse(state.canAffordBalance(501));
        assertTrue(state.canAffordBalance(0));
        assertTrue(state.canAffordBalance(-999));
    }

    @Test
    void poolSequenceAcrossTrades() {
        CreatureMerchantRules.PoolState state = CreatureMerchantRules.PoolState.fresh()
            .onDialogueOpen(200, 25.0, 24.0);
        assertEquals(200, state.goldPool());
        state = state.afterBalance(-200);
        assertEquals(400, state.goldPool());
        state = state.afterBalance(50);
        assertEquals(350, state.goldPool());
        assertEquals(25.0, state.lastRestockHours());
    }
}
