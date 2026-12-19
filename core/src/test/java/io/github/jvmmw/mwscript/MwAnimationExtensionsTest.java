package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Animation keywords/ids from extensions0.cpp:69-77 and opcodes.hpp:65-73 @ f4bec41. */
class MwAnimationExtensionsTest {

    private static final class FakeAnimation implements AnimationExtensions.Callbacks {
        boolean enabled = true;
        String group;
        int mode = -1;
        long loops = -2;

        @Override public boolean isEnabled(String id) { return enabled; }
        @Override public void playAnimationGroup(String id, String group, int mode, long loops) {
            this.group = group;
            this.mode = mode;
            this.loops = loops;
        }
    }

    private static AnimationExtensions.Keyword keyword(String name) {
        for (AnimationExtensions.Keyword keyword : AnimationExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("c/l", keyword("playgroup").args);
        assertEquals(0x20006, keyword("playgroup").code);
        assertEquals(0x20007, keyword("playgroup").codeExplicit);
        assertEquals("cl/l", keyword("loopgroup").args);
        assertEquals(0x2000138, keyword("skipanim").code);
        assertEquals(3, AnimationExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        AnimationExtensions.installOpcodes(segment5, segment3);
        assertEquals(2, segment5.size());
        assertEquals(4, segment3.size());
    }

    @Test
    void playAnimWithModeUsesUnlimitedLoops() {
        // animationextensions.cpp:49-59: mode arg present -> loops = uint32 max (recorded as -1L here).
        FakeAnimation fake = new FakeAnimation();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "deathfall");
        runtime.push(2);
        runtime.push(0);
        new AnimationExtensions.OpPlayAnim(false, fake).execute(runtime, 1);
        assertEquals("deathfall", fake.group);
        assertEquals(2, fake.mode);
        assertEquals(-1L, fake.loops);
    }

    @Test
    void playAnimRejectsModeOutOfRange() {
        // animationextensions.cpp:54-55: mode 3 throws.
        FakeAnimation fake = new FakeAnimation();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "deathfall");
        runtime.push(3);
        runtime.push(0);
        assertThrows(RuntimeException.class,
            () -> new AnimationExtensions.OpPlayAnim(false, fake).execute(runtime, 1));
    }

    @Test
    void loopAnimRejectsNegativeLoopsAndDisabledSkipsPops() {
        // animationextensions.cpp:80-81: loops < 0 throws; :71-72 disabled returns before popping the group.
        FakeAnimation fake = new FakeAnimation();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "walk");
        runtime.push(-1);
        runtime.push(0);
        assertThrows(RuntimeException.class,
            () -> new AnimationExtensions.OpLoopAnim(false, fake).execute(runtime, 0));

        fake.enabled = false;
        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "walk");
        runtime2.push(0);
        new AnimationExtensions.OpPlayAnim(false, fake).execute(runtime2, 0);
        assertEquals(1, runtime2.getStackSize());
        assertTrue(fake.group == null || !fake.group.equals("walk"));
    }
}
