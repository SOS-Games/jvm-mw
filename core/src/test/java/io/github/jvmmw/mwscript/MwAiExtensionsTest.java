package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AI keywords/ids from extensions0.cpp:32-66 and opcodes.hpp:6-63 @ f4bec41. */
class MwAiExtensionsTest {

    private static final class FakeAi implements AiExtensions.Callbacks {
        List<Integer> wanderIdles;
        boolean wanderRepeat;
        int wanderRange;
        int helloBase = 30;
        int helloSet = -1;
        boolean dead;
        boolean animFinished = true;
        int lastRunType = 5;

        @Override public boolean isActor(String id) { return true; }
        @Override public void stackAiWander(String id, int range, int duration, int time,
                                            List<Integer> idleList, boolean repeat) {
            wanderRange = range;
            wanderIdles = idleList;
            wanderRepeat = repeat;
        }
        @Override public int getAiSettingBase(String id, int setting) { return helloBase; }
        @Override public void setAiSetting(String id, int setting, int value) { helloSet = value; }
        @Override public int getAiSettingModified(String id, int setting) { return helloBase; }
        @Override public boolean isDead(String id) { return dead; }
        @Override public boolean isDeathAnimationFinished(String id) { return animFinished; }
        @Override public int getLastRunTypeId(String id) { return lastRunType; }
    }

    private static AiExtensions.Keyword keyword(String name) {
        for (AiExtensions.Keyword keyword : AiExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    @Test
    void keywordTablesMatchOpenMW() {
        assertEquals("fff/llllllllll", keyword("aiwander").args);
        assertEquals(0x20010, keyword("aiwander").code);
        assertEquals(0x2000224, keyword("toggleai").code);
        assertEquals(0x2000224, keyword("tai").code);
        assertEquals("x", keyword("stopcombat").args);
        assertEquals(30, AiExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        AiExtensions.installOpcodes(segment5, segment3);
        assertEquals(41, segment5.size());
        assertEquals(14, segment3.size());
        assertTrue(segment5.containsKey(AiExtensions.OPCODE_SET_HELLO_EXPLICIT));
        assertTrue(segment3.containsKey(AiExtensions.OPCODE_AI_WANDER));
    }

    @Test
    void aiWanderClampsIdlesAndReadsRepeatLast() {
        // aiextensions.cpp:204-243. Optional args = 10: idle1 discard, idle2..idle9, repeat.
        // Pushed bottom..top in opcode pop order reversed: repeat=0, idle9..idle2, idle1=99,
        // time=30f, duration=20f, range=10f. idle2=300 clamps to 255 (std::clamp :228);
        // idle3=-5 clamps to 0; repeat read last = 0 -> false.
        FakeAi fake = new FakeAi();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(0);
        runtime.push(60);
        runtime.push(50);
        runtime.push(40);
        runtime.push(30);
        runtime.push(20);
        runtime.push(10);
        runtime.push(-5);
        runtime.push(300);
        runtime.push(99);
        runtime.push(30f);
        runtime.push(20f);
        runtime.push(10f);
        new AiExtensions.OpAiWander(false, fake).execute(runtime, 10);
        assertEquals(10, fake.wanderRange);
        assertEquals(List.of(255, 0, 10, 20, 30, 40, 50, 60), fake.wanderIdles);
        assertEquals(false, fake.wanderRepeat);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void modAiSettingWritesBasePlusValue() {
        // aiextensions.cpp:294-297: modified = getBase() + value = 30 + 5 = 35.
        FakeAi fake = new FakeAi();
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        runtime.push(7);
        new AiExtensions.OpModAiSetting(false, AiExtensions.AI_HELLO, fake).execute(runtime);
        assertEquals(37, fake.helloSet);
    }

    @Test
    void currentAiPackageIsMinusOneWhenDeadAndAnimationFinished() {
        // aiextensions.cpp:410-417: value stays -1 when isDead && isDeathAnimationFinished.
        FakeAi fake = new FakeAi();
        fake.dead = true;
        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
        new AiExtensions.OpGetCurrentAiPackage(false, fake).execute(runtime);
        assertEquals(-1, runtime.get(0).intValue);
        fake.animFinished = false;
        runtime.pop();
        new AiExtensions.OpGetCurrentAiPackage(false, fake).execute(runtime);
        assertEquals(5, runtime.get(0).intValue);
    }
}
