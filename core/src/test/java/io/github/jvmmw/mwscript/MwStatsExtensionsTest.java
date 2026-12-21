package io.github.jvmmw.mwscript;

import io.github.jvmmw.actor.AttributeValue;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Stats extension keywords/ids from extensions0.cpp:371-508 and opcodes.hpp:371-500 @ f4bec41. */
class MwStatsExtensionsTest {

    private static final class FakeStats implements StatsExtensions.Callbacks {
        final AttributeValue attribute = new AttributeValue(95);
        StatsExtensions.DynamicStat dynamic = new StatsExtensions.DynamicStat(50, 0, 40);
        final Map<String, Float> magnitudes = new HashMap<>();
        int bounty = 30;
        boolean crimeRecorded;
        boolean died = true;

        @Override public boolean isActor(String id) { return true; }
        @Override public AttributeValue getAttribute(String id, int index) {
            return new AttributeValue(attribute.getBase()) {
            };
        }
        @Override public void setAttribute(String id, int index, AttributeValue value) {
            attribute.setBase(value.getBase());
            attribute.setModifier(value.getModifier());
            // Java AttributeValue has no copy of damage after setBase(true)+setModifier; mirrors are enough here.
            if (value.getDamage() != 0f) {
                attribute.damage(value.getDamage());
            }
        }
        @Override public StatsExtensions.DynamicStat getDynamic(String id, int index) {
            return new StatsExtensions.DynamicStat(dynamic);
        }
        @Override public void setDynamic(String id, int index, StatsExtensions.DynamicStat stat) {
            dynamic = new StatsExtensions.DynamicStat(stat);
        }
        @Override public int getBounty() { return bounty; }
        @Override public void setBounty(int value) { bounty = value; }
        @Override public void recordCrimeId() { crimeRecorded = true; }
        @Override public float getEffectMagnitude(String id, String effectId) {
            return magnitudes.getOrDefault(effectId, 0f);
        }
        @Override public float getEffectModifier(String id, String effectId) { return 0f; }
        @Override public void modifyEffectBase(String id, String effectId, int diff) {
            magnitudes.merge(effectId, (float) diff, Float::sum);
        }
        @Override public boolean hasDied(String id) { return died; }
        @Override public void clearHasDied(String id) { died = false; }
    }

    private static StatsExtensions.Keyword keyword(String name) {
        for (StatsExtensions.Keyword keyword : StatsExtensions.keywords()) {
            if (keyword.name.equals(name)) {
                return keyword;
            }
        }
        throw new AssertionError("missing keyword " + name);
    }

    private static MwRuntime runtime() {
        return ExtensionOpcodeTestSupport.runtime(new ExtensionOpcodeTestSupport.FakeContext());
    }

    @Test
    void keywordTablesMatchOpenMW() {
        // extensions0.cpp:397-446 generated families; opcodes.hpp:379-409 bases.
        StatsExtensions.Keyword getStrength = keyword("getstrength");
        assertTrue(getStrength.function);
        assertEquals('f', getStrength.returnType);
        assertEquals("", getStrength.args);
        assertEquals(0x2000027, getStrength.code);
        assertEquals(0x200002f, getStrength.codeExplicit);
        assertEquals(0x2000047 + 7, keyword("modluck").code);
        assertEquals("x", keyword("gethealth").args);
        assertEquals(0x2000069, keyword("modcurrenthealth").code);
        assertEquals(0x20000fa + 26, keyword("modhandtohand").code);
        assertEquals('l', keyword("getresistfire").returnType);
        assertEquals(0x2000264 + 1, keyword("getresistfire").code);
        assertEquals(0x2000264 + 1, keyword("getresistfire").code);
        assertEquals(0x20001a3, keyword("getdeadcount").code);
        assertEquals(-1, keyword("getdeadcount").codeExplicit);
        assertEquals(0x2000205, keyword("ondeath").codeExplicit);
        // 24 attributes + 15 dynamics + 81 skills + 72 magic effects + 42 explicit rows.
        assertEquals(234, StatsExtensions.keywords().size());
    }

    @Test
    void installCountsMatchOpenMW() {
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        StatsExtensions.installOpcodes(segment5, segment3);
        assertEquals(440, segment5.size());
        assertEquals(20, segment3.size());
        assertTrue(segment5.containsKey(StatsExtensions.OPCODE_GET_PC_VISION_BONUS));
        assertTrue(segment3.containsKey(StatsExtensions.OPCODE_GET_PC_FAC_REP_EXPLICIT));
    }

    @Test
    void modAttributeClampsIncreaseAtModified100() {
        // statsextensions.cpp:45-65: base 95, modifier 0, damage 0 -> modifier pool 0, modified 95.
        // amount +10 with modifier <= 0 clamps to 100-95=5; newModified=100;
        // setBase(95+5=100, clear) then setModifier(100-100=0). Modified ends at 100.
        FakeStats stats = new FakeStats();
        MwRuntime runtime = runtime();
        runtime.push(10f);
        new StatsExtensions.OpModAttribute(false, 0, stats).execute(runtime);
        assertEquals(100f, stats.attribute.getBase(), 0.0001f);
        assertEquals(0f, stats.attribute.getModifier(), 0.0001f);
        assertEquals(100f, stats.attribute.getModified(), 0.0001f);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void modDynamicFatigueAllowsNegativeBaseAndCurrent() {
        // statsextensions.cpp:292-297 with index 2 (fatigue): base 50 + (-70) = -20 (no floor at 0);
        // setCurrent(-70+40=-30, allowDecreaseBelowZero=true) stores -30 (stat.cpp:81-85).
        FakeStats stats = new FakeStats();
        MwRuntime runtime = runtime();
        runtime.push(-70f);
        new StatsExtensions.OpModDynamic(false, 2, stats).execute(runtime);
        assertEquals(-20f, stats.dynamic.getBase(), 0.0001f);
        assertEquals(-30f, stats.dynamic.getCurrent(), 0.0001f);
    }

    @Test
    void getMagicEffectAddsElementalShield() {
        // statsextensions.cpp:1287-1300: ResistFire 20 - WeaknessToFire 5 + FireShield 7 = 22.
        FakeStats stats = new FakeStats();
        stats.magnitudes.put("ResistFire", 20f);
        stats.magnitudes.put("WeaknessToFire", 5f);
        stats.magnitudes.put("FireShield", 7f);
        MwRuntime runtime = runtime();
        new StatsExtensions.OpGetMagicEffect(false, "ResistFire", "WeaknessToFire", stats).execute(runtime);
        assertEquals(22, runtime.get(0).intValue);
    }

    @Test
    void modPcCrimeLevelFloorsAtZeroAndRecordsCrime() {
        // statsextensions.cpp:487-492: max(0, (int)-50f + 30) = 0, then recordCrimeId.
        FakeStats stats = new FakeStats();
        MwRuntime runtime = runtime();
        runtime.push(-50f);
        new StatsExtensions.OpModPcCrimeLevel(stats).execute(runtime);
        assertEquals(0, stats.bounty);
        assertTrue(stats.crimeRecorded);
        assertEquals(0, runtime.getStackSize());
    }

    @Test
    void setPcCrimeLevelTruncatesAndRecordsAtZero() {
        // statsextensions.cpp:463-478: (int)50.9f = 50, no record;
        // setting 0 records; -5 stores unclamped with no record.
        FakeStats stats = new FakeStats();
        MwRuntime runtime = runtime();
        runtime.push(50.9f);
        new StatsExtensions.OpSetPcCrimeLevel(stats).execute(runtime);
        assertEquals(50, stats.bounty);
        assertFalse(stats.crimeRecorded);

        runtime.push(0f);
        new StatsExtensions.OpSetPcCrimeLevel(stats).execute(runtime);
        assertEquals(0, stats.bounty);
        assertTrue(stats.crimeRecorded);

        stats.crimeRecorded = false;
        runtime.push(-5f);
        new StatsExtensions.OpSetPcCrimeLevel(stats).execute(runtime);
        assertEquals(-5, stats.bounty);
        assertFalse(stats.crimeRecorded);
    }

    @Test
    void modPcCrimeLevelTruncatesDeltaBeforeAdd() {
        // statsextensions.cpp:480-494: delta truncates before the add:
        // 10 + (int)-3.7f = 7; 10 + (int)-20f floors at 0 and records.
        FakeStats stats = new FakeStats();
        stats.bounty = 10;
        MwRuntime runtime = runtime();
        runtime.push(-3.7f);
        new StatsExtensions.OpModPcCrimeLevel(stats).execute(runtime);
        assertEquals(7, stats.bounty);
        assertFalse(stats.crimeRecorded);

        stats.bounty = 10;
        runtime.push(-20f);
        new StatsExtensions.OpModPcCrimeLevel(stats).execute(runtime);
        assertEquals(0, stats.bounty);
        assertTrue(stats.crimeRecorded);
    }

    @Test
    void pcVisionBonusClampsAndSetsDelta() {
        // statsextensions.cpp:1381: clamp(150/100, 0, 1) = 1; :1394-1396 delta = clamp(0.5*100,0,100) - 20 = 30.
        FakeStats stats = new FakeStats();
        stats.magnitudes.put("NightEye", 150f);
        MwRuntime runtime = runtime();
        new StatsExtensions.OpGetPcVisionBonus(stats).execute(runtime);
        assertEquals(1f, runtime.get(0).floatValue, 0.0001f);
        runtime.pop();
        stats.magnitudes.put("NightEye", 20f);
        runtime.push(0.5f);
        new StatsExtensions.OpSetPcVisionBonus(stats).execute(runtime);
        assertEquals(50f, stats.getEffectMagnitude("player", "NightEye"), 0.0001f);
    }

    @Test
    void onDeathPushesOneAndClearsFlag() {
        // statsextensions.cpp:1111-1121: hasDied true -> push 1 and clearHasDied.
        FakeStats stats = new FakeStats();
        MwRuntime runtime = runtime();
        new StatsExtensions.OpOnDeath(false, stats).execute(runtime);
        assertEquals(1, runtime.get(0).intValue);
        assertTrue(!stats.died);
    }
}
