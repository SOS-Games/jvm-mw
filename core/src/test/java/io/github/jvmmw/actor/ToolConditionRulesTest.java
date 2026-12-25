package io.github.jvmmw.actor;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tool condition gates and wear {@code (ToolConditionRules)}:
 * remaining uses resolve from the -1 sentinel to the record use
 * count (class.cpp:86-92 @ f4bec41; lockpick.cpp:161-166,
 * probe.cpp:159-164, repair.cpp:93-98 @ f4bec41), a zero-use tool
 * refuses silently (security.cpp:38, :86 @ f4bec41;
 * mwgui/repair.cpp:149-150 @ f4bec41), and one use spends exactly
 * one charge on any outcome (security.cpp:74, :125;
 * repair.cpp:31-33 @ f4bec41).
 */
class ToolConditionRulesTest {
    private static EsmObject tool(String rec, String id, int uses) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        obj.toolUses = uses;
        obj.toolQuality = 1f;
        return obj;
    }

    private static ItemUnit unit(EsmObject obj) {
        return new ItemUnit(obj.id, obj, 1);
    }

    // class.cpp:88-89 @ f4bec41: the untouched sentinel (-1) reads
    // as the record maximum until the first use materializes it.
    @Test
    void sentinelReadsFullThenMaterializes() {
        ItemUnit pick = unit(tool("LOCK", "test pick", 25));
        assertEquals(25, ToolConditionRules.uses(pick));
        assertEquals(25, ToolConditionRules.maxUses(pick.obj));
        assertEquals(ToolConditionRules.Kind.LOCKPICK, ToolConditionRules.kindOf(pick));

        ToolConditionRules.Decision decision = ToolConditionRules.decide(pick);
        assertTrue(decision.usable());
        assertEquals(ToolConditionRules.Refusal.NONE, decision.refusal());
        assertEquals(25, decision.uses());
        assertEquals(25, decision.maxUses());
        assertTrue(ToolConditionRules.canUse(pick));

        ToolConditionRules.Wear worn = ToolConditionRules.applyWear(pick);
        assertEquals(25, worn.usesBefore());
        assertEquals(24, worn.usesAfter());
        assertEquals(1, worn.wear());
        assertTrue(worn.applies());
        assertFalse(worn.spent());
        assertEquals(24, pick.getCharge());
        assertEquals(24, ToolConditionRules.uses(pick));

        // The pure read never writes back: the sentinel stays.
        ItemUnit fresh = unit(tool("LOCK", "test pick", 25));
        assertEquals(24, ToolConditionRules.wear(fresh).usesAfter());
        assertEquals(-1, fresh.getCharge());
    }

    // A worn-but-working tool keeps working until its last use;
    // that use spends the tool (security.cpp:74-76 @ f4bec41).
    @Test
    void wornButWorkingPassesAndLastUseSpends() {
        ItemUnit probe = unit(tool("PROB", "test probe", 3));
        probe.setCharge(1);
        assertEquals(ToolConditionRules.Kind.PROBE, ToolConditionRules.kindOf(probe));
        assertTrue(ToolConditionRules.canUse(probe));

        ToolConditionRules.Wear last = ToolConditionRules.applyWear(probe);
        assertEquals(1, last.usesBefore());
        assertEquals(0, last.usesAfter());
        assertTrue(last.spent());
        assertEquals(0, probe.getCharge());

        // Now spent: refused, and further wear is a no-op.
        ToolConditionRules.Decision spent = ToolConditionRules.decide(probe);
        assertFalse(spent.usable());
        assertEquals(ToolConditionRules.Refusal.BROKEN_TOOL, spent.refusal());
        assertEquals(0, spent.uses());
        assertFalse(ToolConditionRules.applyWear(probe).applies());
        assertEquals(0, probe.getCharge());
    }

    // security.cpp:38-39 and :86-87 @ f4bec41: zero uses return
    // silently, message and sound untouched. A record minted with
    // zero uses is spent from the first read.
    @Test
    void brokenToolRefusesSilently() {
        ItemUnit pick = unit(tool("LOCK", "test pick", 25));
        pick.setCharge(0);
        ToolConditionRules.Decision decision = ToolConditionRules.decide(pick);
        assertFalse(decision.usable());
        assertEquals(ToolConditionRules.Refusal.BROKEN_TOOL, decision.refusal());
        assertNull(decision.message());
        assertEquals(0, decision.uses());
        assertEquals(25, decision.maxUses());
        assertFalse(ToolConditionRules.canUse(pick));

        ItemUnit dead = unit(tool("REPA", "test hammer", 0));
        assertEquals(ToolConditionRules.Refusal.BROKEN_TOOL, ToolConditionRules.decide(dead).refusal());
        assertNull(ToolConditionRules.decide(dead).message());
    }

    // No unit, no record, a non-tool record, or an empty stack is
    // missing, never broken (mwgui/repair.cpp:149-150 @ f4bec41
    // count gate; security path requires the equipped unit).
    @Test
    void missingToolRefuses() {
        assertEquals(ToolConditionRules.Refusal.MISSING_TOOL, ToolConditionRules.decide(null).refusal());
        assertEquals(0, ToolConditionRules.uses(null));
        assertFalse(ToolConditionRules.canUse(null));
        assertFalse(ToolConditionRules.wear(null).applies());

        ItemUnit unresolved = new ItemUnit("test pick", null, 1);
        assertEquals(ToolConditionRules.Refusal.MISSING_TOOL, ToolConditionRules.decide(unresolved).refusal());
        assertEquals(0, ToolConditionRules.maxUses(null));

        EsmObject sword = new EsmObject();
        sword.id = "test sword";
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.weaponHealth = 100;
        ItemUnit blade = unit(sword);
        assertFalse(ToolConditionRules.isTool(sword));
        assertEquals(ToolConditionRules.Refusal.MISSING_TOOL, ToolConditionRules.decide(blade).refusal());
        assertEquals(0, ToolConditionRules.maxUses(sword));

        ItemUnit empty = unit(tool("LOCK", "test pick", 25));
        empty.setCount(0);
        assertEquals(ToolConditionRules.Refusal.MISSING_TOOL, ToolConditionRules.decide(empty).refusal());
    }

    // mwclass/repair.cpp:88-98 @ f4bec41: repair tools carry item
    // health like the others; wear matches the mechanics decrement
    // uses -= min(uses, 1) (repair.cpp:31-33 @ f4bec41) on every
    // attempt, success or fail.
    @Test
    void repairHammerWearsOnePerAttempt() {
        ItemUnit hammer = unit(tool("REPA", "test hammer", 3));
        assertEquals(ToolConditionRules.Kind.REPAIR, ToolConditionRules.kindOf(hammer));
        assertTrue(ToolConditionRules.isTool(hammer.obj));

        assertEquals(2, ToolConditionRules.applyWear(hammer).usesAfter());
        assertEquals(2, hammer.getCharge());
        assertEquals(1, ToolConditionRules.applyWear(hammer).usesAfter());
        ToolConditionRules.Wear last = ToolConditionRules.applyWear(hammer);
        assertEquals(0, last.usesAfter());
        assertTrue(last.spent());
        // repair.cpp:85-89 @ f4bec41: at zero the caller removes it.
        assertEquals(ToolConditionRules.Refusal.BROKEN_TOOL, ToolConditionRules.decide(hammer).refusal());
    }

    // Java-side guard: a corrupt negative charge (not the -1
    // sentinel) reads as spent instead of usable. Upstream only
    // tests == 0 (security.cpp:38 @ f4bec41); no wear path here
    // can produce a negative charge.
    @Test
    void negativeChargeReadsSpent() {
        ItemUnit pick = unit(tool("LOCK", "test pick", 25));
        pick.setCharge(-5);
        ToolConditionRules.Decision decision = ToolConditionRules.decide(pick);
        assertFalse(decision.usable());
        assertEquals(ToolConditionRules.Refusal.BROKEN_TOOL, decision.refusal());
        assertEquals(-5, decision.uses());
        assertFalse(ToolConditionRules.applyWear(pick).applies());
        assertEquals(-5, pick.getCharge());
    }

    private static ContainerStore storeWith(ItemUnit... units) {
        ContainerStore store = new ContainerStore(true);
        for (ItemUnit unit : units) {
            store.appendLoadedEntry(unit);
        }
        return store;
    }

    // The picker aggregates stacks by record id, so resolution must
    // skip a broken first unit: upstream removes the spent tool
    // (mwmechanics/repair.cpp:85-89 @ f4bec41) and readies the next
    // same-id unit (:100-111 @ f4bec41), while Java retains the
    // broken entry ahead of the usable one.
    @Test
    void mixedStackResolvesGoodUnit() {
        EsmObject hammer = tool("REPA", "test hammer", 25);
        ItemUnit broken = unit(hammer);
        broken.setCharge(0);
        ItemUnit good = unit(hammer);
        good.setCharge(7);
        ContainerStore store = storeWith(broken, good);

        // First-match search still lands on the broken unit
        // (containerstore.cpp:952-1028 @ f4bec41); usable resolution
        // must not.
        assertSame(broken, store.search("test hammer"));
        assertSame(good, ToolConditionRules.firstUsableUnit(store, "test hammer"));
        assertTrue(ToolConditionRules.hasUsable(store, "test hammer"));
        assertTrue(ToolConditionRules.hasUsable(store, hammer));
        assertEquals(7, ToolConditionRules.resolvedUses(store, "test hammer"));
        // Id matching is case-insensitive, like the store search.
        assertSame(good, ToolConditionRules.firstUsableUnit(store, "TEST HAMMER"));
    }

    // First usable in store order wins, even over a later unit with
    // fewer uses left.
    @Test
    void firstUsableKeepsStoreOrder() {
        EsmObject hammer = tool("REPA", "test hammer", 25);
        ItemUnit first = unit(hammer);
        first.setCharge(5);
        ItemUnit second = unit(hammer);
        second.setCharge(3);
        ContainerStore store = storeWith(first, second);
        assertSame(first, ToolConditionRules.firstUsableUnit(store, "test hammer"));
        assertEquals(5, ToolConditionRules.resolvedUses(store, "test hammer"));
    }

    // Every unit spent: no usable unit, and the screen-facing count
    // reads 0 (mwgui/repair.cpp:149-150 @ f4bec41 count gate).
    @Test
    void allBrokenRefuses() {
        EsmObject hammer = tool("REPA", "test hammer", 25);
        ItemUnit spentA = unit(hammer);
        spentA.setCharge(0);
        ItemUnit spentB = unit(hammer);
        spentB.setCharge(0);
        ContainerStore store = storeWith(spentA, spentB);
        assertNull(ToolConditionRules.firstUsableUnit(store, "test hammer"));
        assertFalse(ToolConditionRules.hasUsable(store, "test hammer"));
        assertFalse(ToolConditionRules.hasUsable(store, hammer));
        assertEquals(0, ToolConditionRules.resolvedUses(store, "test hammer"));
    }

    @Test
    void emptyAndMissingRefuse() {
        ContainerStore empty = new ContainerStore(true);
        assertNull(ToolConditionRules.firstUsableUnit(empty, "test hammer"));
        assertFalse(ToolConditionRules.hasUsable(empty, "test hammer"));
        assertEquals(0, ToolConditionRules.resolvedUses(empty, "test hammer"));

        assertNull(ToolConditionRules.firstUsableUnit(null, "test hammer"));
        assertNull(ToolConditionRules.firstUsableUnit(empty, null));
        assertNull(ToolConditionRules.firstUsableUnit(empty, ""));
        assertFalse(ToolConditionRules.hasUsable(null, (String) null));
        assertFalse(ToolConditionRules.hasUsable(empty, (EsmObject) null));
        assertEquals(0, ToolConditionRules.resolvedUses(null, "test hammer"));

        // A different record in the store does not count.
        EsmObject hammer = tool("REPA", "test hammer", 25);
        ItemUnit other = unit(tool("REPA", "other hammer", 25));
        ContainerStore store = storeWith(other);
        assertNull(ToolConditionRules.firstUsableUnit(store, "test hammer"));
        assertFalse(ToolConditionRules.hasUsable(store, hammer));

        // A zero-count entry is missing, never usable.
        ItemUnit zeroCount = unit(hammer);
        zeroCount.setCount(0);
        assertNull(ToolConditionRules.firstUsableUnit(storeWith(zeroCount), "test hammer"));

        // A non-tool record is never usable, whatever its charge.
        EsmObject sword = new EsmObject();
        sword.id = "test sword";
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.weaponHealth = 100;
        assertFalse(ToolConditionRules.hasUsable(storeWith(unit(sword)), sword));
    }

    // class.cpp:86-92 @ f4bec41: the -1 sentinel reads as the record
    // maximum, so an untouched hammer behind a broken one resolves
    // full, and resolution never writes the sentinel back.
    @Test
    void sentinelReadsFullUses() {
        EsmObject hammer = tool("REPA", "test hammer", 25);
        ItemUnit broken = unit(hammer);
        broken.setCharge(0);
        ItemUnit fresh = unit(hammer);
        assertEquals(-1, fresh.getCharge());
        ContainerStore store = storeWith(broken, fresh);
        assertSame(fresh, ToolConditionRules.firstUsableUnit(store, "test hammer"));
        assertEquals(25, ToolConditionRules.resolvedUses(store, "test hammer"));
        assertEquals(-1, fresh.getCharge());
    }
}
