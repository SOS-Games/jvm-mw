package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Combat formulas at their edges, plus the WPDT, AODT, and creature NPDT reads they eat. */
class CombatRulesTest {
    private static void recHeader(ByteArrayOutputStream out, String name, int size) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        out.write(n, 0, 4);
        byte[] h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(size).array();
        out.write(h, 0, h.length);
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
        recHeader(out, name, subs.length);
        out.write(subs, 0, subs.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    private static byte[] str(String s) {
        return (s + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] subBytes(String name, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sub(out, name, data);
        return out.toByteArray();
    }

    private static byte[] objectRecord(String rec, String id, String name, byte[]... extraSubs) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(name));
        for (byte[] extra : extraSubs) {
            subs.write(extra, 0, extra.length);
        }
        return record(rec, subs.toByteArray());
    }

    private static EsmFile loadObjects(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    private static EsmCreature loadCreature(byte[] npdt) {
        ByteArrayOutputStream creaSubs = new ByteArrayOutputStream();
        sub(creaSubs, "NAME", str("testcrea"));
        sub(creaSubs, "NPDT", npdt);
        sub(creaSubs, "FLAG", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array());
        ByteArrayOutputStream cellSubs = new ByteArrayOutputStream();
        sub(cellSubs, "NAME", new byte[1]);
        sub(cellSubs, "DATA", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).array());
        byte[] data = concat(
            record("TES3", new byte[0]),
            record("CREA", creaSubs.toByteArray()),
            record("CELL", cellSubs.toByteArray()));
        EsmFile.LoadedCell cell = EsmFile.loadExterior(new EsmReader(data), 0, 0);
        return cell.creatures.get("testcrea");
    }

    private static CombatRules.Fighter fighter(int skill, int agility, int luck, int blockSkill,
                                               double fatigueTerm) {
        CombatRules.Fighter f = new CombatRules.Fighter();
        f.skill = skill;
        f.agility = agility;
        f.luck = luck;
        f.blockSkill = blockSkill;
        f.fatigueTerm = fatigueTerm;
        return f;
    }

    private static CombatRules.Fighter mirrored(double fatigueTerm) {
        return fighter(50, 50, 50, 50, fatigueTerm);
    }

    private static EsmObject armor(int rating) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.armorRating = rating;
        return obj;
    }

    @Test
    void wpdtFullRecordLandsEveryField() {
        ByteBuffer wpdt = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        wpdt.putFloat(0, 2.5f);
        wpdt.putInt(4, 123);
        wpdt.putShort(8, (short) 1);
        wpdt.putShort(10, (short) 456);
        wpdt.putFloat(12, 1.5f);
        wpdt.putFloat(16, 1.2f);
        wpdt.putShort(20, (short) 999);
        wpdt.put(22, (byte) 3);
        wpdt.put(23, (byte) 9);
        wpdt.put(24, (byte) 4);
        wpdt.put(25, (byte) 8);
        wpdt.put(26, (byte) 2);
        wpdt.put(27, (byte) 11);
        wpdt.putInt(28, 3);
        EsmFile file = loadObjects(objectRecord("WEAP", "test sword", "Test Sword",
            subBytes("WPDT", wpdt.array())));
        EsmObject sword = file.objects.get("test sword");
        assertNotNull(sword);
        assertEquals(2.5f, sword.weight, 0.001f);
        assertEquals(123, sword.value);
        assertEquals(1, sword.weaponType);
        assertEquals(456, sword.weaponHealth);
        assertEquals(1.5f, sword.weaponSpeed, 0.001f);
        assertEquals(1.2f, sword.weaponReach, 0.001f);
        assertEquals(3, sword.chopMin);
        assertEquals(9, sword.chopMax);
        assertEquals(4, sword.slashMin);
        assertEquals(8, sword.slashMax);
        assertEquals(2, sword.thrustMin);
        assertEquals(11, sword.thrustMax);
        assertEquals(3, sword.weaponFlags);
    }

    @Test
    void shortWpdtReadsHeadOnly() {
        ByteBuffer wpdt = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);
        wpdt.putFloat(0, 1.5f);
        wpdt.putInt(4, 17);
        wpdt.putShort(8, (short) 5);
        EsmFile file = loadObjects(objectRecord("WEAP", "plain club", "Plain Club",
            subBytes("WPDT", wpdt.array())));
        EsmObject club = file.objects.get("plain club");
        assertNotNull(club);
        assertEquals(1.5f, club.weight, 0.001f);
        assertEquals(17, club.value);
        assertEquals(5, club.weaponType);
        assertEquals(0, club.weaponHealth);
        assertEquals(0.0f, club.weaponSpeed, 0.0f);
        assertEquals(0.0f, club.weaponReach, 0.0f);
        assertEquals(0, club.chopMin);
        assertEquals(0, club.chopMax);
        assertEquals(0, club.slashMin);
        assertEquals(0, club.thrustMax);
        assertEquals(0, club.weaponFlags);
    }

    @Test
    void aodtLandsHealthAndRating() {
        ByteBuffer aodt = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        aodt.putInt(0, 1);
        aodt.putFloat(4, 12.5f);
        aodt.putInt(8, 300);
        aodt.putInt(12, 777);
        aodt.putInt(16, 55);
        aodt.putInt(20, 40);
        EsmFile file = loadObjects(objectRecord("ARMO", "test cuirass", "Test Cuirass",
            subBytes("AODT", aodt.array())));
        EsmObject cuirass = file.objects.get("test cuirass");
        assertNotNull(cuirass);
        assertEquals(1, cuirass.armorType);
        assertEquals(12.5f, cuirass.weight, 0.001f);
        assertEquals(300, cuirass.value);
        assertEquals(777, cuirass.armorHealth);
        assertEquals(40, cuirass.armorRating);
    }

    @Test
    void creatureNpdt96LandsCombatFields() {
        ByteBuffer npdt = ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN);
        npdt.putInt(4, 7);
        for (int i = 0; i < 8; i++) {
            npdt.putInt(8 + i * 4, 10 * (i + 1));
        }
        npdt.putInt(40, 321);
        npdt.putInt(44, 22);
        npdt.putInt(48, 33);
        npdt.putInt(52, 999);
        npdt.putInt(56, 42);
        npdt.putInt(60, 11);
        npdt.putInt(64, 12);
        for (int i = 0; i < 6; i++) {
            npdt.putInt(68 + i * 4, i + 1);
        }
        npdt.putInt(92, 1234);
        EsmCreature crea = loadCreature(npdt.array());
        assertNotNull(crea);
        assertTrue(crea.hasStats);
        assertEquals(7, crea.level);
        assertArrayEquals(new int[] {10, 20, 30, 40, 50, 60, 70, 80}, crea.attributes);
        assertEquals(321, crea.health);
        assertEquals(22, crea.magicka);
        assertEquals(33, crea.fatigue);
        assertEquals(42, crea.combat);
        assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6}, crea.attacks);
    }

    @Test
    void creatureNpdt52ReadsPoolsOnly() {
        ByteBuffer npdt = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        npdt.putInt(4, 7);
        npdt.putInt(8, 99);
        npdt.putInt(40, 321);
        npdt.putInt(44, 22);
        npdt.putInt(48, 33);
        EsmCreature crea = loadCreature(npdt.array());
        assertNotNull(crea);
        assertTrue(crea.hasStats);
        assertEquals(321, crea.health);
        assertEquals(22, crea.magicka);
        assertEquals(33, crea.fatigue);
        assertEquals(0, crea.level);
        assertArrayEquals(new int[8], crea.attributes);
        assertEquals(0, crea.combat);
        assertArrayEquals(new int[6], crea.attacks);
    }

    @Test
    void fatigueTermEdges() {
        assertEquals(1.25, CombatRules.fatigueTerm(100, 100), 1e-9);
        assertEquals(0.75, CombatRules.fatigueTerm(0, 100), 1e-9);
        assertEquals(1.0, CombatRules.fatigueTerm(50, 100), 1e-9);
        assertEquals(1.25, CombatRules.fatigueTerm(150, 100), 1e-9);
        assertEquals(0.75, CombatRules.fatigueTerm(-10, 100), 1e-9);
        assertEquals(1.0, CombatRules.fatigueTerm(50, 0), 1e-9);
        assertEquals(1.0, CombatRules.fatigueTerm(0, -5), 1e-9);
    }

    @Test
    void hitChanceMirroredFifties() {
        CombatRules.Fighter att = mirrored(1.0);
        CombatRules.Fighter def = mirrored(1.0);
        assertEquals(50, CombatRules.hitChance(att, def, false));
        assertTrue(CombatRules.resolve(10, att, def, false, false, false, false, 49, 0).hit);
        assertFalse(CombatRules.resolve(10, att, def, false, false, false, false, 50, 0).hit);
    }

    @Test
    void hitChanceFullFatigueBothSides() {
        assertEquals(63, CombatRules.hitChance(mirrored(1.25), mirrored(1.25), false));
    }

    @Test
    void hitChanceUnawareDropsDefense() {
        assertEquals(65, CombatRules.hitChance(mirrored(1.0), mirrored(1.0), true));
    }

    @Test
    void hitChanceTiredAttackerFreshDefender() {
        assertEquals(30, CombatRules.hitChance(mirrored(0.75), mirrored(1.25), false));
    }

    @Test
    void hitChanceHopelessNeverHits() {
        CombatRules.Fighter att = fighter(0, 0, 0, 0, 1.0);
        CombatRules.Fighter def = fighter(0, 100, 100, 0, 1.0);
        assertEquals(-30, CombatRules.hitChance(att, def, false));
        CombatRules.Strike miss = CombatRules.resolve(10, att, def, false, false, false, false, 0, 0);
        assertFalse(miss.hit);
        assertEquals(0.0, miss.damage, 1e-9);
    }

    @Test
    void hitChanceMaximalAlwaysHits() {
        CombatRules.Fighter att = fighter(100, 100, 100, 0, 1.25);
        CombatRules.Fighter def = fighter(0, 0, 0, 0, 1.0);
        assertEquals(163, CombatRules.hitChance(att, def, false));
        assertTrue(CombatRules.resolve(10, att, def, false, false, false, false, 99, 0).hit);
    }

    @Test
    void meleeDamageInterpolationAndStrength() {
        assertEquals(5.0, CombatRules.meleeDamage(5, 10, 0.0, 50), 1e-9);
        assertEquals(10.0, CombatRules.meleeDamage(5, 10, 1.0, 50), 1e-9);
        assertEquals(11.25, CombatRules.meleeDamage(5, 10, 0.5, 100), 1e-9);
        assertEquals(5.0, CombatRules.meleeDamage(5, 10, 1.0, 0), 1e-9);
        assertEquals(5.0, CombatRules.meleeDamage(5, 10, -1.0, 50), 1e-9);
        assertEquals(10.0, CombatRules.meleeDamage(5, 10, 2.0, 50), 1e-9);
    }

    @Test
    void weaponDamagePicksAttackPair() {
        EsmObject sword = new EsmObject();
        sword.rec = "WEAP";
        sword.chopMin = 3;
        sword.chopMax = 9;
        sword.slashMin = 4;
        sword.slashMax = 8;
        sword.thrustMin = 2;
        sword.thrustMax = 11;
        assertEquals(9.0, CombatRules.weaponDamage(sword, 0, 1.0, 50), 1e-9);
        assertEquals(8.0, CombatRules.weaponDamage(sword, 1, 1.0, 50), 1e-9);
        assertEquals(11.0, CombatRules.weaponDamage(sword, 2, 1.0, 50), 1e-9);
        assertEquals(9.0, CombatRules.weaponDamage(sword, 99, 1.0, 50), 1e-9);
        assertEquals(9.0, CombatRules.weaponDamage(sword, -1, 1.0, 50), 1e-9);
        assertEquals(9.0, CombatRules.weaponDamage(sword, 0, 0.5, 100), 1e-9);
        assertEquals(3.0, CombatRules.weaponDamage(sword, 0, 0.0, 50), 1e-9);
        assertEquals(0.0, CombatRules.weaponDamage(null, 0, 1.0, 50), 1e-9);
    }

    @Test
    void creatureDamagePicksAttackPair() {
        EsmCreature crea = new EsmCreature();
        int[] attacks = {1, 2, 3, 4, 5, 6};
        System.arraycopy(attacks, 0, crea.attacks, 0, attacks.length);
        assertEquals(2.0, CombatRules.creatureDamage(crea, 0, 1.0, 50), 1e-9);
        assertEquals(4.0, CombatRules.creatureDamage(crea, 1, 1.0, 50), 1e-9);
        assertEquals(6.0, CombatRules.creatureDamage(crea, 2, 1.0, 50), 1e-9);
        assertEquals(2.0, CombatRules.creatureDamage(crea, 99, 1.0, 50), 1e-9);
        assertEquals(5.0, CombatRules.creatureDamage(crea, 2, 0.0, 50), 1e-9);
        assertEquals(0.0, CombatRules.creatureDamage(null, 0, 1.0, 50), 1e-9);
    }

    @Test
    void handToHandDamageScalesWithSwing() {
        assertEquals(5.0, CombatRules.handToHandDamage(50, 0.0), 1e-9);
        assertEquals(15.0, CombatRules.handToHandDamage(50, 0.5), 1e-9);
        assertEquals(25.0, CombatRules.handToHandDamage(50, 1.0), 1e-9);
        assertEquals(5.0, CombatRules.handToHandDamage(50, -1.0), 1e-9);
        assertEquals(25.0, CombatRules.handToHandDamage(50, 2.0), 1e-9);
    }

    @Test
    void blockChanceMirroredFloor() {
        CombatRules.Fighter att = mirrored(1.0);
        CombatRules.Fighter def = mirrored(1.0);
        def.hasShield = true;
        assertEquals(10, CombatRules.blockChance(att, def, false));
        CombatRules.Strike blocked = CombatRules.resolve(10, att, def, false, true, false, false, 0, 9);
        assertTrue(blocked.hit);
        assertTrue(blocked.blocked);
        CombatRules.Strike through = CombatRules.resolve(10, att, def, false, true, false, false, 0, 10);
        assertTrue(through.hit);
        assertFalse(through.blocked);
    }

    @Test
    void blockChanceStillBonus() {
        assertEquals(16, CombatRules.blockChance(mirrored(1.0), mirrored(1.0), true));
    }

    @Test
    void blockChanceFullSwingCap() {
        CombatRules.Fighter att = mirrored(1.0);
        att.attackStrength = 1.0;
        assertEquals(50, CombatRules.blockChance(att, mirrored(1.0), false));
    }

    @Test
    void blockChanceTiredAttacker() {
        assertEquals(16, CombatRules.blockChance(mirrored(0.75), mirrored(1.0), false));
    }

    @Test
    void blockArcEdges() {
        assertTrue(CombatRules.blockAngleOk(-90));
        assertTrue(CombatRules.blockAngleOk(30));
        assertTrue(CombatRules.blockAngleOk(0));
        assertFalse(CombatRules.blockAngleOk(-91));
        assertFalse(CombatRules.blockAngleOk(31));
        assertFalse(CombatRules.blockAngleOk(180));
    }

    @Test
    void reduceByArmorSharesAndFloor() {
        assertEquals(10.0, CombatRules.reduceByArmor(10, 0), 1e-9);
        assertEquals(2.5, CombatRules.reduceByArmor(10, 30), 1e-9);
        assertEquals(2.5, CombatRules.reduceByArmor(10, 90), 1e-9);
        assertEquals(5.0, CombatRules.reduceByArmor(10, 10), 1e-9);
        assertEquals(1.0, CombatRules.reduceByArmor(2, 1000), 1e-9);
        assertEquals(0.0, CombatRules.reduceByArmor(0, 100), 1e-9);
        assertEquals(0.0, CombatRules.reduceByArmor(-5, 10), 1e-9);
    }

    @Test
    void armorRatingWeightedSum() {
        Map<Integer, EsmObject> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_CUIRASS, armor(40));
        worn.put(EquipRules.SLOT_HELMET, armor(10));
        worn.put(EquipRules.SLOT_BOOTS, armor(10));
        worn.put(EquipRules.SLOT_LEFT_PAULDRON, armor(20));
        worn.put(EquipRules.SLOT_LEFT_GAUNTLET, armor(10));
        worn.put(EquipRules.SLOT_CARRIED_LEFT, armor(30));
        assertEquals(19.5, CombatRules.armorRating(worn), 1e-9);
        assertEquals(0.0, CombatRules.armorRating(Map.of()), 1e-9);
        assertEquals(0.0, CombatRules.armorRating(null), 1e-9);
    }

    @Test
    void armorRatingOtherSlotsAndIgnoredSlots() {
        Map<Integer, EsmObject> worn = new HashMap<>();
        worn.put(EquipRules.SLOT_GREAVES, armor(10));
        worn.put(EquipRules.SLOT_RIGHT_PAULDRON, armor(20));
        worn.put(EquipRules.SLOT_RIGHT_GAUNTLET, armor(10));
        worn.put(EquipRules.SLOT_SHIRT, armor(999));
        assertEquals(3.5, CombatRules.armorRating(worn), 1e-9);
    }

    @Test
    void resolveMissChargesFatigueAndDealsNothing() {
        CombatRules.Fighter att = mirrored(1.0);
        att.weaponWeight = 4.0;
        att.attackStrength = 0.5;
        CombatRules.Strike miss = CombatRules.resolve(
            10, att, mirrored(1.0), false, false, false, false, 50, 0);
        assertFalse(miss.hit);
        assertFalse(miss.blocked);
        assertEquals(0.0, miss.damage, 1e-9);
        assertEquals(2.5, miss.fatigueCost, 1e-9);
        assertEquals(0.0, miss.blockFatigueCost, 1e-9);
    }

    @Test
    void resolveAlwaysHitConnectsDespiteHopelessRoll() {
        CombatRules.Fighter att = fighter(0, 0, 0, 0, 1.0);
        CombatRules.Fighter def = fighter(100, 100, 100, 100, 1.0);
        // Vanilla: chance is negative, so even roll 0 misses.
        assertFalse(CombatRules.resolve(10, att, def, false, false, false, false, 0, 0).hit);
        // BBC mode: the same swing connects at full raw damage.
        CombatRules.Strike hit = CombatRules.resolve(
            10, att, def, false, false, false, false, 0, 0, true);
        assertTrue(hit.hit);
        assertFalse(hit.blocked);
        assertEquals(10.0, hit.damage, 1e-9);
    }

    @Test
    void resolveAlwaysHitStillBlockedByShield() {
        CombatRules.Fighter att = mirrored(1.0);
        att.weaponWeight = 4.0;
        att.attackStrength = 0.5;
        CombatRules.Fighter def = mirrored(1.0);
        def.hasShield = true;
        CombatRules.Strike blocked = CombatRules.resolve(
            10, att, def, false, true, false, false, 99, 9, true);
        assertTrue(blocked.hit);
        assertTrue(blocked.blocked);
        assertEquals(0.0, blocked.damage, 1e-9);
        assertEquals(6.0, blocked.blockFatigueCost, 1e-9);
    }

    @Test
    void resolveHitWithoutShieldDealsRawDamage() {
        CombatRules.Strike hit = CombatRules.resolve(
            10, mirrored(1.0), mirrored(1.0), false, false, false, false, 0, 0);
        assertTrue(hit.hit);
        assertFalse(hit.blocked);
        assertEquals(10.0, hit.damage, 1e-9);
    }

    @Test
    void resolveBlockedHitZeroesAndChargesBlockFatigue() {
        CombatRules.Fighter att = mirrored(1.0);
        att.weaponWeight = 4.0;
        att.attackStrength = 0.5;
        CombatRules.Fighter def = mirrored(1.0);
        def.hasShield = true;
        CombatRules.Strike blocked = CombatRules.resolve(
            10, att, def, false, true, false, false, 0, 9);
        assertTrue(blocked.hit);
        assertTrue(blocked.blocked);
        assertEquals(0.0, blocked.damage, 1e-9);
        assertEquals(2.5, blocked.fatigueCost, 1e-9);
        assertEquals(6.0, blocked.blockFatigueCost, 1e-9);
    }

    @Test
    void resolveHitOutsideBlockArcConnects() {
        CombatRules.Fighter def = mirrored(1.0);
        def.hasShield = true;
        CombatRules.Strike hit = CombatRules.resolve(
            10, mirrored(1.0), def, false, false, false, false, 0, 0);
        assertTrue(hit.hit);
        assertFalse(hit.blocked);
        assertEquals(10.0, hit.damage, 1e-9);
        assertEquals(0.0, hit.blockFatigueCost, 1e-9);
    }

    @Test
    void resolveCriticalQuadruplesBeforeArmor() {
        CombatRules.Fighter def = mirrored(1.0);
        def.armorRating = 60;
        CombatRules.Strike crit = CombatRules.resolve(
            10, mirrored(1.0), def, false, false, false, true, 0, 0);
        assertTrue(crit.hit);
        assertEquals(16.0, crit.damage, 1e-9);
    }

    @Test
    void resolveArmorFloorsFinishingHitAtOne() {
        CombatRules.Fighter def = mirrored(1.0);
        def.armorRating = 1000;
        CombatRules.Strike hit = CombatRules.resolve(
            2, mirrored(1.0), def, false, false, false, false, 0, 0);
        assertTrue(hit.hit);
        assertEquals(1.0, hit.damage, 1e-9);
    }

    @Test
    void resolveUnawareHitUsesDroppedDefense() {
        CombatRules.Strike hit = CombatRules.resolve(
            10, mirrored(1.0), mirrored(1.0), true, false, false, false, 60, 0);
        assertTrue(hit.hit);
    }

    @Test
    void weaponSkillForEveryType() {
        int[] expected = {22, 5, 5, 4, 4, 4, 7, 6, 6, -1, -1, -1, -1, -1};
        for (int type = 0; type < expected.length; type++) {
            assertEquals(expected[type], CombatRules.weaponSkillFor(type), "weapon type " + type);
        }
        assertEquals(-1, CombatRules.weaponSkillFor(99));
        assertEquals(-1, CombatRules.weaponSkillFor(-1));
    }

    @Test
    void reachAndCooldown() {
        assertEquals(192.0, CombatRules.meleeReach(true, 1.5), 1e-9);
        assertEquals(128.0, CombatRules.meleeReach(true, 1.0), 1e-9);
        assertEquals(128.0, CombatRules.meleeReach(false, 1.5), 1e-9);
        assertEquals(128.0, CombatRules.meleeReach(false, 9.0), 1e-9);
        assertEquals(1.0, CombatRules.attackCooldownSeconds(1.0), 1e-9);
        assertEquals(0.5, CombatRules.attackCooldownSeconds(2.0), 1e-9);
        assertEquals(2.0, CombatRules.attackCooldownSeconds(0.5), 1e-9);
        assertEquals(1.0, CombatRules.attackCooldownSeconds(0.0), 1e-9);
        assertEquals(1.0, CombatRules.attackCooldownSeconds(-3.0), 1e-9);
    }

    @Test
    void fatigueCostsArmedAndUnarmed() {
        CombatRules.Fighter unarmed = new CombatRules.Fighter();
        unarmed.attackStrength = 1.0;
        assertEquals(2.0, CombatRules.attackFatigueCost(unarmed), 1e-9);
        assertEquals(4.0, CombatRules.blockFatigueCost(unarmed), 1e-9);
        CombatRules.Fighter armed = new CombatRules.Fighter();
        armed.weaponWeight = 4.0;
        armed.attackStrength = 1.0;
        assertEquals(3.0, CombatRules.attackFatigueCost(armed), 1e-9);
        assertEquals(8.0, CombatRules.blockFatigueCost(armed), 1e-9);
        armed.attackStrength = 0.5;
        assertEquals(2.5, CombatRules.attackFatigueCost(armed), 1e-9);
        assertEquals(6.0, CombatRules.blockFatigueCost(armed), 1e-9);
        armed.attackStrength = 0.0;
        assertEquals(2.0, CombatRules.attackFatigueCost(armed), 1e-9);
        assertEquals(4.0, CombatRules.blockFatigueCost(armed), 1e-9);
    }

    @Test
    void inArcConeEdges() {
        assertTrue(CombatRules.inArc(1, 0, 5, 0));
        assertTrue(CombatRules.inArc(2, 0, 3, 0));
        assertTrue(CombatRules.inArc(1, 0, 0.5, Math.sqrt(3.0) / 2.0));
        assertTrue(CombatRules.inArc(1, 0, 0.5, -Math.sqrt(3.0) / 2.0));
        double past = Math.toRadians(61);
        assertFalse(CombatRules.inArc(1, 0, Math.cos(past), Math.sin(past)));
        assertFalse(CombatRules.inArc(1, 0, 0, 5));
        assertFalse(CombatRules.inArc(1, 0, -5, 0));
        assertFalse(CombatRules.inArc(0, 0, 1, 0));
        assertFalse(CombatRules.inArc(1, 0, 0, 0));
    }

    @Test
    void weaponAnimGroupByType() {
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(0));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(1));
        assertEquals("weapontwohand", CombatRules.weaponAnimGroup(2));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(3));
        assertEquals("weapontwohand", CombatRules.weaponAnimGroup(4));
        assertEquals("weapontwowide", CombatRules.weaponAnimGroup(5));
        assertEquals("weapontwowide", CombatRules.weaponAnimGroup(6));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(7));
        assertEquals("weapontwohand", CombatRules.weaponAnimGroup(8));
        assertEquals("handtohand", CombatRules.weaponAnimGroup(-3));
        assertEquals("handtohand", CombatRules.weaponAnimGroup(-1));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(99));
    }

    @Test
    void attackTypeNameByType() {
        assertEquals("chop", CombatRules.attackTypeName(CombatRules.ATTACK_CHOP));
        assertEquals("slash", CombatRules.attackTypeName(CombatRules.ATTACK_SLASH));
        assertEquals("thrust", CombatRules.attackTypeName(CombatRules.ATTACK_THRUST));
        assertEquals("chop", CombatRules.attackTypeName(99));
    }
}
