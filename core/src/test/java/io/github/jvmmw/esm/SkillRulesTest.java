package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Skill progression math and the SKIL read, by hand from OpenMW @ f4bec41. */
class SkillRulesTest {
    private static EsmSkill skill(float... useValues) {
        EsmSkill skill = new EsmSkill();
        System.arraycopy(useValues, 0, skill.useValue, 0, Math.min(4, useValues.length));
        return skill;
    }

    private static EsmObject armor(int type, float weight) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.armorType = type;
        obj.weight = weight;
        return obj;
    }

    // playerskillhandlers.lua:20-38: (base + 1) x kind factor x spec factor.
    @Test
    void progressRequirementFactors() {
        assertEquals(12.5f, SkillRules.progressRequirement(9, false, false, false), 0.0001f);
        assertEquals(10f, SkillRules.progressRequirement(9, false, true, false), 0.0001f);
        assertEquals(7.5f, SkillRules.progressRequirement(9, true, false, false), 0.0001f);
        assertEquals(6f, SkillRules.progressRequirement(9, true, false, true), 0.0001f);
        assertEquals(10f, SkillRules.progressRequirement(9, false, false, true), 0.0001f);
        // Minor is checked before major in both the Lua and C++ versions.
        assertEquals(10f, SkillRules.progressRequirement(9, true, true, false), 0.0001f);
        assertEquals(1.25f, SkillRules.progressRequirement(0, false, false, false), 0.0001f);
    }

    // skillhandlers.lua:59-71: gain is the use value times the scale.
    @Test
    void skillGainScalesAndBounds() {
        EsmSkill skill = skill(1.5f, 3f, 0f, 0f);
        assertEquals(1.5f, SkillRules.skillGain(skill, 0, 1f), 0.0001f);
        assertEquals(6f, SkillRules.skillGain(skill, 1, 2f), 0.0001f);
        assertEquals(0f, SkillRules.skillGain(skill, 4, 1f), 0.0001f);
        assertEquals(0f, SkillRules.skillGain(skill, -1, 1f), 0.0001f);
        assertEquals(0f, SkillRules.skillGain(null, 0, 1f), 0.0001f);
    }

    // npcstats.cpp:254-266: iLevelUp01Mult..10Mult, count capped at 10, 0 gives 1.
    @Test
    void levelUpAttributeMultiplierTable() {
        assertEquals(1, SkillRules.levelUpAttributeMultiplier(0));
        assertEquals(2, SkillRules.levelUpAttributeMultiplier(1));
        assertEquals(2, SkillRules.levelUpAttributeMultiplier(4));
        assertEquals(3, SkillRules.levelUpAttributeMultiplier(5));
        assertEquals(3, SkillRules.levelUpAttributeMultiplier(7));
        assertEquals(4, SkillRules.levelUpAttributeMultiplier(8));
        assertEquals(5, SkillRules.levelUpAttributeMultiplier(10));
        assertEquals(5, SkillRules.levelUpAttributeMultiplier(25));
    }

    @Test
    void levelUpCountersByKind() {
        assertEquals(0, SkillRules.levelUpProgress(false, false));
        assertEquals(1, SkillRules.levelUpProgress(true, false));
        assertEquals(1, SkillRules.levelUpProgress(false, true));
        assertEquals(1, SkillRules.levelUpAttributeIncrease(false, false));
        assertEquals(1, SkillRules.levelUpAttributeIncrease(true, false));
        assertEquals(1, SkillRules.levelUpAttributeIncrease(false, true));
    }

    // combat/local.lua:57-71: weight class decides the armor skill.
    // Cuirass class weight 30: light up to 30*0.5986213=17.9588, medium to 27.
    @Test
    void armorSkillByWeightClass() {
        assertEquals(SkillRules.SKILL_LIGHT_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_CUIRASS, 17f)));
        assertEquals(SkillRules.SKILL_MEDIUM_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_CUIRASS, 18f)));
        assertEquals(SkillRules.SKILL_MEDIUM_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_CUIRASS, 27f)));
        assertEquals(SkillRules.SKILL_HEAVY_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_CUIRASS, 28f)));
        // Helm class weight 5: light up to 2.9936.
        assertEquals(SkillRules.SKILL_LIGHT_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_HELMET, 2.9f)));
        assertEquals(SkillRules.SKILL_MEDIUM_ARMOR, SkillRules.armorSkill(armor(EsmObject.ARMO_HELMET, 3f)));
        assertEquals(SkillRules.SKILL_UNARMORED, SkillRules.armorSkill(null));
        EsmObject cloth = new EsmObject();
        cloth.rec = "CLOT";
        assertEquals(SkillRules.SKILL_UNARMORED, SkillRules.armorSkill(cloth));
    }

    private static void sub(ByteArrayOutputStream out, String name, byte[] data) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(data.length).array();
        out.write(h, 0, h.length);
        out.write(data, 0, data.length);
    }

    private static byte[] record(String name, byte[] subs) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(subs.length).array();
        out.write(h, 0, h.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    // loadskil.cpp:47-81: INDX then SKDT (attribute, specialization, 4 use floats).
    @Test
    void skilRecordReadsUseValues() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", "Longblade\0".getBytes(StandardCharsets.US_ASCII));
        sub(subs, "INDX", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(5).array());
        sub(subs, "SKDT", ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0).putInt(0)
            .putFloat(1.5f).putFloat(2.5f).putFloat(3.5f).putFloat(4.5f).array());
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] tes3 = record("TES3", new byte[0]);
        byte[] skil = record("SKIL", subs.toByteArray());
        all.write(tes3, 0, tes3.length);
        all.write(skil, 0, skil.length);
        EsmFile file = EsmFile.load(new EsmReader(all.toByteArray()));
        EsmSkill parsed = file.skillsByIndex[5];
        assertNotNull(parsed);
        assertEquals(0, parsed.attribute);
        assertEquals(0, parsed.specialization);
        assertEquals(1.5f, parsed.useValue[0], 0.0001f);
        assertEquals(2.5f, parsed.useValue[1], 0.0001f);
        assertEquals(3.5f, parsed.useValue[2], 0.0001f);
        assertEquals(4.5f, parsed.useValue[3], 0.0001f);
    }
}
