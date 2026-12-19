package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc keywords/ids from extensions0.cpp:219-332 and opcodes.hpp:211-333 @ f4bec41. */
class MwMiscExtensionsTest {

    private static final class FakeMisc implements MiscExtensions.Callbacks {
        int lockLevel;
        int lockedAt = -1;
        boolean door;
        boolean clearedHit;
        String disabledId;
        int rollResult;

        @Override public int getLockLevel(String id) { return lockLevel; }
        @Override public void lock(String id, int level) { lockedAt = level; }
        @Override public boolean isDoor(String id) { return door; }
        @Override public String searchPtr(String id) { return "found".equals(id) ? id : ""; }
        @Override public void disableObject(String id) { disabledId = id; }
        @Override public String getLastHitObject(String id) { return "sword"; }
        @Override public void clearLastHitObject(String id) { clearedHit = true; }
        @Override public int rollDice(int limit) { return rollResult; }
        @Override public boolean toggleVanityMode() { return true; }
    }

    private static MiscExtensions.Keyword keyword(String name) {
        for (MiscExtensions.Keyword keyword : MiscExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        // extensions0.cpp:224 random is a float function taking a long; :266 getlocked explicit pair.
        assertEquals('f', keyword("random").returnType);
        assertEquals("l", keyword("random").args);
        assertEquals(0x2000312, keyword("random").code);
        assertEquals(0x20001c7, keyword("getlocked").code);
        assertEquals(0x20001c8, keyword("getlocked").codeExplicit);
        // Aliases share the code (extensions0.cpp:241-242, 259, 300, 314, 320-331).
        assertEquals(keyword("togglecollisionboxes").code, keyword("tcb").code);
        assertEquals(keyword("togglecollisiongrid").code, keyword("tcg").code);
        assertEquals(keyword("togglevanitymode").code, keyword("tvm").code);
        assertEquals(keyword("betacomment").code, keyword("ori").code);
        assertEquals(keyword("showscenegraph").code, keyword("ssg").code);
        assertEquals(keyword("testmodels").code, keyword("t3d").code);
        assertEquals(0x20004, keyword("lock").code);
        assertEquals("/l", keyword("lock").args);
        assertEquals(101, MiscExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // miscextensions.cpp:1814-1940: 120 installs, 8 of them segment3
        // (Lock x2, RemoveSoulGem x2, BetaComment x2, ShowSceneGraph x2).
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        MiscExtensions.installOpcodes(segment5, segment3);
        assertEquals(112, segment5.size());
        assertEquals(8, segment3.size());
    }

    @Test
    void randomRejectsNegativeAndPushesFloatRoll() {
        // miscextensions.cpp:172-176: limit < 0 throws; rollDice result pushed as float.
        FakeMisc fake = new FakeMisc();
        fake.rollResult = 3;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(-1);
        assertThrows(RuntimeException.class, () -> new MiscExtensions.OpRandom(fake).execute(runtime));

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime2.push(6);
        new MiscExtensions.OpRandom(fake).execute(runtime2);
        assertEquals(3f, runtime2.get(0).floatValue);
    }

    @Test
    void squareRootMatchesHandComputedValues() {
        // sqrt(16) = 4 since 4*4 = 16; negative input throws (miscextensions.cpp:925-931).
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(16f);
        new MiscExtensions.OpGetSquareRoot().execute(runtime);
        assertEquals(4f, runtime.get(0).floatValue);

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime2.push(-1f);
        assertThrows(RuntimeException.class, () -> new MiscExtensions.OpGetSquareRoot().execute(runtime2));
    }

    @Test
    void lockDefaultsTo100AndHonoursArgument() {
        // miscextensions.cpp:376-386: stored level 0 -> default 100; arg0==1 pops the given level.
        FakeMisc fake = new FakeMisc();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new MiscExtensions.OpLock(false, fake).execute(runtime, 0);
        assertEquals(100, fake.lockedAt);

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime2.push(55);
        new MiscExtensions.OpLock(false, fake).execute(runtime2, 1);
        assertEquals(55, fake.lockedAt);
    }

    @Test
    void fallAndRepairedOnMeDoNotPopTarget() {
        // miscextensions.cpp:936-940 (empty body) and :1712-1721 (push 0 only).
        FakeMisc fake = new FakeMisc();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "actor1");
        runtime.push(0);
        new MiscExtensions.OpFall(true, fake).execute(runtime);
        assertEquals(1, runtime.getStackSize());

        new MiscExtensions.OpRepairedOnMe(true, fake).execute(runtime);
        assertEquals(2, runtime.getStackSize());
        assertEquals(0, runtime.get(0).intValue);
    }

    @Test
    void disableExplicitReportsMissingObject() {
        // miscextensions.cpp:263-271: explicit searchPtr empty -> report + log, no disable call.
        FakeMisc fake = new FakeMisc();
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context, "missing");
        runtime.push(0);
        new MiscExtensions.OpDisable(true, fake).execute(runtime);
        assertTrue(fake.disabledId == null);
        assertEquals(1, context.reports.size());
        assertTrue(context.reports.get(0).startsWith("Failed to find an instance of object "));
    }

    @Test
    void hitOnMeClearsOnlyOnHit() {
        // miscextensions.cpp:1034-1038: push the comparison, clear the last-hit object on a hit.
        FakeMisc fake = new FakeMisc();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "SWORD");
        runtime.push(0);
        new MiscExtensions.OpHitOnMe(false, fake).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
        assertTrue(fake.clearedHit);
    }

    @Test
    void levListHelpersDedupeAndRemoveAllAtMinusOne() {
        // miscextensions.cpp:118-147: duplicate (id, level) ignored; level -1 removes all rows.
        List<MiscExtensions.LevItem> list = new ArrayList<>();
        MiscExtensions.addToLevList(list, "rat", 5);
        MiscExtensions.addToLevList(list, "RAT", 5);
        MiscExtensions.addToLevList(list, "rat", 6);
        assertEquals(2, list.size());
        MiscExtensions.removeFromLevList(list, "rat", 5);
        assertEquals(1, list.size());
        assertEquals(6, list.get(0).level);
        MiscExtensions.removeFromLevList(list, "rat", -1);
        assertEquals(0, list.size());
    }

    @Test
    void toggleVanityModeFlipsStaticReport() {
        // miscextensions.cpp:565-585: sActivate starts true, flips only on a successful toggle.
        FakeMisc fake = new FakeMisc();
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context);
        new MiscExtensions.OpToggleVanityMode(fake).execute(runtime);
        new MiscExtensions.OpToggleVanityMode(fake).execute(runtime);
        assertEquals("Vanity Mode -> On", context.reports.get(0));
        assertEquals("Vanity Mode -> Off", context.reports.get(1));
    }
}
