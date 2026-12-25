package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
}
