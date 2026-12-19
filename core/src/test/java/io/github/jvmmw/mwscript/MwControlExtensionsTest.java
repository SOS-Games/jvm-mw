package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Control keywords/ids from extensions0.cpp:119-157 and opcodes.hpp:114-158 @ f4bec41. */
class MwControlExtensionsTest {

    private static final class FakeControl implements ControlExtensions.Callbacks {
        String control;
        boolean enable;
        boolean switchOn = true;
        int flagSetFlag = -1;
        boolean flagSetValue;
        String flagId;

        @Override public void toggleControlSwitch(String control, boolean enable) {
            this.control = control;
            this.enable = enable;
        }

        @Override public boolean getControlSwitch(String control) { return switchOn; }
        @Override public void setMovementFlag(String id, int flag, boolean value) {
            flagId = id;
            flagSetFlag = flag;
            flagSetValue = value;
        }

        @Override public boolean getMovementFlag(String id, int flag) { return flag == 1; }
    }

    private static ControlExtensions.Keyword keyword(String name) {
        for (ControlExtensions.Keyword keyword : ControlExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void controlTableMatchesOpenMW() {
        // opcodes.hpp:118-126 names and :128-129 bases; jumping is index 2.
        assertEquals(7, ControlExtensions.NUMBER_OF_CONTROLS);
        assertEquals("playerjumping", ControlExtensions.CONTROLS[2]);
        assertEquals(0x2000080, keyword("enableplayerjumping").code); // 0x200007e + 2
        assertEquals(0x2000087, keyword("disableplayerjumping").code); // 0x2000085 + 2
        assertEquals(0x2000177, keyword("getplayerjumpingdisabled").code); // 0x2000175 + 2
        assertEquals(0x2000130, keyword("tcl").code);
        assertEquals(0x2000156, keyword("forcerun").code);
        assertEquals(0x2000157, keyword("forcerun").codeExplicit);
        // extensions0.cpp:126-155: 7*3 loop rows + 2 toggle aliases + 8 force pairs
        // + getpcrunning/sneaking + 4 getforce = 37.
        assertEquals(37, ControlExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        // controlextensions.cpp:181-246: 7*3 control installs + toggle + 16 flag sets/clears
        // + getpcrunning/sneaking + 8 getforce = 48 segment5 installs.
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        ControlExtensions.installOpcodes(segment5, segment3);
        assertEquals(48, segment5.size());
        assertEquals(0, segment3.size());
    }

    @Test
    void setControlAndGetDisabled() {
        FakeControl fake = new FakeControl();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new ControlExtensions.OpSetControl("playerlooking", false, fake).execute(runtime);
        assertEquals("playerlooking", fake.control);
        assertEquals(false, fake.enable);

        // controlextensions.cpp:56: push(!getControlSwitch(...)); switch on -> 0.
        new ControlExtensions.OpGetDisabled("playerlooking", fake).execute(runtime);
        assertEquals(0, runtime.get(0).intValue);
        fake.switchOn = false;
        new ControlExtensions.OpGetDisabled("playerlooking", fake).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
    }

    @Test
    void forceRunExplicitPopsIdAndSetsFlag1() {
        // creaturestats.hpp:238 Flag_ForceRun = 1; explicit form pops the ref id first (:103-105).
        FakeControl fake = new FakeControl();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(
            new ExtensionOpcodeTestSupport.FakeContext(), "actor1");
        runtime.push(0);
        new ControlExtensions.OpSetMovementFlag(true, ControlExtensions.FLAG_FORCE_RUN, fake).execute(runtime);
        assertEquals("actor1", fake.flagId);
        assertEquals(1, fake.flagSetFlag);
        assertTrue(fake.flagSetValue);
        assertEquals(0, runtime.getStackSize());

        MwRuntime runtime2 = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new ControlExtensions.OpGetForceRun(false, fake).execute(runtime2);
        assertEquals(1, runtime2.get(0).intValue); // fake reports flag 1 set
    }
}
