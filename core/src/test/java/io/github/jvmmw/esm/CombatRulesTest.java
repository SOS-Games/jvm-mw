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

    // OpenMW creaturestats.cpp getFatigueTerm @ f4bec41: floor(max)==0 counts
    // as rested, ratio floored at 0, never capped above.
    @Test
    void fatigueTermEdges() {
        assertEquals(1.25, CombatRules.fatigueTerm(100, 100), 1e-9);
        assertEquals(0.75, CombatRules.fatigueTerm(0, 100), 1e-9);
        assertEquals(1.0, CombatRules.fatigueTerm(50, 100), 1e-9);
        // 150/100 = 1.5 ratio: 1.25 - 0.5 * (1 - 1.5) = 1.5.
        assertEquals(1.5, CombatRules.fatigueTerm(150, 100), 1e-9);
        assertEquals(0.75, CombatRules.fatigueTerm(-10, 100), 1e-9);
        // floor(0) == 0 takes the rested branch: 1.25.
        assertEquals(1.25, CombatRules.fatigueTerm(50, 0), 1e-9);
        // floor(-5) != 0: ratio max(0, 0 / -5) = 0, term 0.75.
        assertEquals(0.75, CombatRules.fatigueTerm(0, -5), 1e-9);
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

    // OpenMW combat.cpp:337-341 @ f4bec41: attack term gains FortifyAttack
    // and loses Blind after the fatigue scale. Mirrored 50s base is 65.
    @Test
    void hitChanceFortifyAndBlind() {
        CombatRules.Fighter att = mirrored(1.0);
        att.fortifyAttack = 10;
        assertEquals(60, CombatRules.hitChance(att, mirrored(1.0), false));
        att.fortifyAttack = 0;
        att.blind = 25;
        assertEquals(25, CombatRules.hitChance(att, mirrored(1.0), false));
    }

    // OpenMW combat.cpp:325-335 @ f4bec41: sanctuary joins evasion, invisibility
    // terms add at 0.2 each capped at 100, and all of it drops when the
    // defender's current fatigue is below zero.
    @Test
    void hitChanceSanctuaryInvisibilityAndFatigueGate() {
        CombatRules.Fighter att = mirrored(1.0);
        CombatRules.Fighter def = mirrored(1.0);
        def.sanctuary = 30;
        assertEquals(20, CombatRules.hitChance(att, def, false));
        def.sanctuary = 0;
        def.invisibility = 100;
        assertEquals(30, CombatRules.hitChance(att, def, false));
        // Unaware drops evasion but not the invisibility term: 65 - 20 = 45.
        assertEquals(45, CombatRules.hitChance(att, def, true));
        def.sanctuary = 50;
        def.fatigueCurrent = -1;
        assertEquals(65, CombatRules.hitChance(att, def, false));
    }

    // OpenMW returns round(...) with halves away from zero (combat.cpp:343):
    // defense (25/5) * 0.5 = 2.5 against attack 0 gives -2.5, rounding to -3.
    @Test
    void hitChanceRoundsHalfAwayFromZero() {
        CombatRules.Fighter att = fighter(0, 0, 0, 0, 1.0);
        CombatRules.Fighter def = fighter(0, 25, 0, 0, 0.5);
        assertEquals(-3, CombatRules.hitChance(att, def, false));
    }

    // OpenMW combat.cpp:281-284 @ f4bec41: knockout hits multiply by
    // fCombatKODamageMult 1.5 before armor. Raw 10 becomes 15 at armor 0.
    @Test
    void knockoutMultiplierIsOnePointFive() {
        CombatRules.Strike strike = CombatRules.resolve(10, mirrored(1.0), mirrored(1.0),
            true, false, false, true, 0, 0);
        assertTrue(strike.hit);
        assertEquals(15.0, strike.damage, 1e-9);
    }

    // OpenMW combat.cpp:180-207 @ f4bec41: plain weapons are normal; silver,
    // magical, and enchanted are not; bare hands never are.
    @Test
    void normalWeaponResistance() {
        assertFalse(CombatRules.isNormalWeapon(false, 0, false));
        assertTrue(CombatRules.isNormalWeapon(true, 0, false));
        assertFalse(CombatRules.isNormalWeapon(true, CombatRules.WEAPON_FLAG_SILVER, false));
        assertFalse(CombatRules.isNormalWeapon(true, CombatRules.WEAPON_FLAG_MAGICAL, false));
        assertFalse(CombatRules.isNormalWeapon(true, 0, true));
        assertEquals(5.0, CombatRules.resistNormalWeaponDamage(10, true, 50, 0), 1e-9);
        assertEquals(0.0, CombatRules.resistNormalWeaponDamage(10, true, 150, 0), 1e-9);
        assertEquals(20.0, CombatRules.resistNormalWeaponDamage(10, true, 0, 100), 1e-9);
        assertEquals(10.0, CombatRules.resistNormalWeaponDamage(10, false, 100, 0), 1e-9);
    }

    // resolve applies the resistance before armor (combat.cpp:269-288).
    @Test
    void resolveResistsNormalWeaponsOnly() {
        CombatRules.Fighter att = mirrored(1.0);
        att.hasWeapon = true;
        CombatRules.Fighter def = mirrored(1.0);
        def.resistNormalWeapons = 50;
        assertEquals(5.0, CombatRules.resolve(10, att, def, false, false, false, false, 0, 0).damage, 1e-9);
        att.weaponFlags = CombatRules.WEAPON_FLAG_SILVER;
        assertEquals(10.0, CombatRules.resolve(10, att, def, false, false, false, false, 0, 0).damage, 1e-9);
    }

    // OpenMW combat.cpp:366-396 @ f4bec41: save term (50 + 0.2*50 + 0.1*50)
    // * 1.25 = 81.25 at full fatigue. Roll 81 leaves 0.25 saved:
    // 0.1 * 20 * (1 - 0.0025) = 1.995. Roll 0 leaves 81.25: 0.375.
    @Test
    void elementalShieldSaveRoll() {
        assertEquals(1.995, CombatRules.elementalShieldDamage(20, 50, 50, 50, 100, 100, 0, 81), 1e-9);
        assertEquals(0.375, CombatRules.elementalShieldDamage(20, 50, 50, 50, 100, 100, 0, 0), 1e-9);
        // Zero modified fatigue counts as rested, same as full.
        assertEquals(0.375, CombatRules.elementalShieldDamage(20, 50, 50, 50, 0, 0, 0, 0), 1e-9);
        // Saved chance caps at 100 together with element resistance.
        assertEquals(0.0, CombatRules.elementalShieldDamage(20, 50, 50, 50, 100, 100, 50, 0), 1e-9);
    }

    // OpenMW combat.cpp:542 @ f4bec41: the encumbrance term multiplies
    // fFatigueAttackMult, which is 0 in vanilla data, so full encumbrance
    // still costs only base plus weapon weight.
    @Test
    void attackFatigueIgnoresEncumbranceAtVanillaMult() {
        CombatRules.Fighter att = mirrored(1.0);
        att.encumbranceNormalized = 1.0;
        att.weaponWeight = 2.0;
        att.attackStrength = 1.0;
        assertEquals(2.5, CombatRules.attackFatigueCost(att), 1e-9);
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

    // OpenMW combat.cpp:472-508 @ f4bec41 at Strength 40 (factor 1.0):
    // 50 * (0.1 + 0.4 * swing), swing not clamped.
    @Test
    void handToHandDamageScalesWithSwing() {
        assertEquals(5.0, CombatRules.handToHandDamage(50, 40, 0.0, false), 1e-9);
        assertEquals(15.0, CombatRules.handToHandDamage(50, 40, 0.5, false), 1e-9);
        assertEquals(25.0, CombatRules.handToHandDamage(50, 40, 1.0, false), 1e-9);
        assertEquals(-15.0, CombatRules.handToHandDamage(50, 40, -1.0, false), 1e-9);
        assertEquals(45.0, CombatRules.handToHandDamage(50, 40, 2.0, false), 1e-9);
        // Strength 80 doubles through the /40 factor; health damage keeps a tenth.
        assertEquals(50.0, CombatRules.handToHandDamage(50, 80, 1.0, false), 1e-9);
        assertEquals(2.5, CombatRules.handToHandDamage(50, 40, 1.0, true), 1e-9);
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

    // OpenMW combat.cpp:281-284 @ f4bec41: knockout damage is raw x 1.5
    // before armor: 15 at armor 60 keeps the quarter floor, 3.75.
    @Test
    void resolveKnockoutMultipliesBeforeArmor() {
        CombatRules.Fighter def = mirrored(1.0);
        def.armorRating = 60;
        CombatRules.Strike crit = CombatRules.resolve(
            10, mirrored(1.0), def, false, false, false, true, 0, 0);
        assertTrue(crit.hit);
        assertEquals(3.75, crit.damage, 1e-9);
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
        int[] expected = {22, 5, 5, 4, 4, 4, 7, 6, 6, 23, 23, 23, -1, -1};
        for (int type = 0; type < expected.length; type++) {
            assertEquals(expected[type], CombatRules.weaponSkillFor(type), "weapon type " + type);
        }
        assertEquals(-1, CombatRules.weaponSkillFor(99));
        assertEquals(-1, CombatRules.weaponSkillFor(-1));
    }

    @Test
    void reachAndCooldown() {
        // fCombatDistance is 128 in Morrowind.esm (verified by reading the
        // GMST record): the product is the full center-to-center range
        // with no body radius added.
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

    // OpenMW combat.cpp hit contact @ f4bec41. Expected values hand-computed:
    // fCombatDistance 128, fHandToHandReach 0.7460938, angle tolerances 60/90.
    @Test
    void hitContactHelpersMatchOpenMw() {
        // combat.cpp:590-600: NPC bare hands get the hand-to-hand factor.
        assertEquals(95.5, CombatRules.meleeReach(false, 0, true), 0.001);
        assertEquals(128.0, CombatRules.meleeReach(false, 0, false), 0.001);
        assertEquals(192.0, CombatRules.meleeReach(true, 1.5, true), 0.001);
        // combat.cpp:578-588: center distance minus both forward half extents.
        assertEquals(130.0, CombatRules.distanceToBounds(200f, 30f, 40f), 0.001);
        assertEquals(120.0, CombatRules.distanceToBounds(190f, 30f, 40f), 0.001);
        // combat.cpp:602-606: strict reach on both terms.
        assertTrue(CombatRules.isInMeleeReach(0f, 120f, 128f));
        assertFalse(CombatRules.isInMeleeReach(0f, 128f, 128f));
        assertFalse(CombatRules.isInMeleeReach(128f, 0f, 128f));
        // combat.cpp:651-662: sine arc tolerance 60/90 (about 41.8 degrees).
        assertTrue(CombatRules.inHitArc(0, 1, Math.sin(Math.toRadians(40)), Math.cos(Math.toRadians(40))));
        assertFalse(CombatRules.inHitArc(0, 1, Math.sin(Math.toRadians(45)), Math.cos(Math.toRadians(45))));
        assertTrue(CombatRules.inHitArc(0, 1, 2, Math.sqrt(5)));
        assertFalse(CombatRules.inHitArc(0, 1, 0, -1));
        assertFalse(CombatRules.inHitArc(0, 1, 0, 0));
        // combat.cpp:665-678: vertical head and feet angle checks.
        assertTrue(CombatRules.verticalAngleOk(0f, -0.5f, 0.1f));
        assertFalse(CombatRules.verticalAngleOk(0f, 0.8f, 0.9f));
        assertFalse(CombatRules.verticalAngleOk(1.0f, -0.5f, 0.2f));
        // combat.cpp:571-576: XY distance when moving by Z, else 3D.
        assertEquals(5.0, CombatRules.aggroDistance(3f, 4f, 12f, true), 0.001);
        assertEquals(13.0, CombatRules.aggroDistance(3f, 4f, 12f, false), 0.001);
    }

    // OpenMW aicombataction.cpp / aicombat.cpp @ f4bec41 parity ports.
    // Expected values are hand-computed from the C++ in each comment.

    @Test
    void suggestCombatRangeMatchesOpenMw() {
        // Touch: fCombatDistance. Other: 128 * max(2, fHandToHandReach=1) * 4 = 1024.
        assertEquals(128.0, CombatRules.suggestCombatRange(true), 0.001);
        assertEquals(1024.0, CombatRules.suggestCombatRange(false), 0.001);
    }

    @Test
    void distanceMinusHalfExtentsMatchesOpenMw() {
        // 500 - 30 - 40 = 430; minus Z first: (500 - 100) - 30 - 40 = 330.
        assertEquals(430.0, CombatRules.distanceMinusHalfExtents(500f, 100f, 30f, 40f, false), 0.001);
        assertEquals(330.0, CombatRules.distanceMinusHalfExtents(500f, 100f, 30f, 40f, true), 0.001);
    }

    @Test
    void maxAttackDistanceMatchesOpenMw() {
        // No weapon, no spell branch: dist=1, then 1 * 128.
        assertEquals(128.0, CombatRules.maxAttackDistance(-1f, false, 1f, false, 0f, false, false), 0.001);
        // Melee reach 1.5: 1.5 * 128.
        assertEquals(192.0, CombatRules.maxAttackDistance(1.5f, false, 1f, false, 0f, false, false), 0.001);
        // Melee reach 0.5 is not > 1: dist stays 1, then * 128.
        assertEquals(128.0, CombatRules.maxAttackDistance(0.5f, false, 1f, false, 0f, false, false), 0.001);
        // Ranged: fProjectileMaxSpeed 3000 * ammo speed 1.2 (already past combat distance).
        assertEquals(3600.0, CombatRules.maxAttackDistance(1.0f, true, 1.2f, false, 0f, false, false), 0.001);
        // Spell draw with a target effect at speed 555: 555 * max(1000, 1000).
        assertEquals(555000.0, CombatRules.maxAttackDistance(-1f, false, 1f, true, 555f, false, false), 0.001);
        // Spell draw without a target effect: dist stays 1, then * 1000.
        assertEquals(1000.0, CombatRules.maxAttackDistance(-1f, false, 1f, true, 0f, false, false), 0.001);
        // Werewolf: combat distance 128 * 1.3 = 166.4; melee 1.5 * 166.4.
        assertEquals(249.6, CombatRules.maxAttackDistance(1.5f, false, 1f, false, 0f, false, true), 0.01);
    }

    @Test
    void fleeRatingsMatchOpenMw() {
        // Bias at distance 0 is iFightDistanceBase = 20.
        // 20 - 0.005 * 4000 = 0 (Morrowind.esm fFightDistanceMultiplier).
        assertEquals(0.0, CombatRules.fightDistanceBias(4000f), 0.001);
        assertEquals(20.0, CombatRules.fightDistanceBias(0f), 0.001);
        assertEquals(-5.0, CombatRules.fightDistanceBias(5000f), 0.001);
        // flee >= 100 shortcut returns the flee value itself, no bias.
        assertEquals(100.0, CombatRules.vanillaRateFlee(100, 0.5f, 5, true, true, false, 20f), 0.001);
        // Full health, flee 30: (1-1)*7 + 30*0.3 = 9, plus bias 20 = 29.
        assertEquals(29.0, CombatRules.vanillaRateFlee(30, 1.0f, 5, true, true, false, 20f), 0.001);
        // Half health: 0.5*7 + 9 + 20 = 32.5.
        assertEquals(32.5, CombatRules.vanillaRateFlee(30, 0.5f, 5, true, true, false, 20f), 0.001);
        // Werewolf enemy below level 20: rating = iWereWolfFleeMod 100, plus bias = 120.
        assertEquals(120.0, CombatRules.vanillaRateFlee(30, 1.0f, 10, true, true, true, 20f), 0.001);
        // Same at level 20: normal formula.
        assertEquals(29.0, CombatRules.vanillaRateFlee(30, 1.0f, 20, true, true, true, 20f), 0.001);
        assertTrue(CombatRules.makeFleeDecision(120f, 50f, false));
        assertFalse(CombatRules.makeFleeDecision(100f, 100f, false));
        assertTrue(CombatRules.makeFleeDecision(0f, 0f, true));
        assertFalse(CombatRules.makeFleeDecision(0f, 0f, false));
    }

    // weaponpriority.cpp:173-209 @ f4bec41. Vanilla GMSTs: melee weapon
    // mult 2, melee armor mult 1, ranged melee weapon mult 5.
    // Melee at skill 50 (mult 0.5): chop 10*0.5*2 = 10, slash 8, thrust 6,
    // armor 5*1 = 5, total 15. Ranged with ammo (chop 6, ammo chop 4):
    // (6+4)*0.5*5 = 25 wins over slash 3 and thrust 2, plus armor 5 = 30.
    // A swimming enemy or missing ammo zeroes the chop term.
    @Test
    void vanillaRateWeaponAndAmmoMatchesOpenMw() {
        assertEquals(0.0, CombatRules.vanillaRateWeaponAndAmmo(
            false, false, 10, 8, 6, false, 0, 50, 5.0, false), 0.001);
        assertEquals(15.0, CombatRules.vanillaRateWeaponAndAmmo(
            true, false, 10, 8, 6, false, 0, 50, 5.0, false), 0.001);
        assertEquals(30.0, CombatRules.vanillaRateWeaponAndAmmo(
            true, true, 6, 3, 2, true, 4, 50, 5.0, false), 0.001);
        assertEquals(8.0, CombatRules.vanillaRateWeaponAndAmmo(
            true, true, 6, 3, 2, true, 4, 50, 5.0, true), 0.001);
        assertEquals(8.0, CombatRules.vanillaRateWeaponAndAmmo(
            true, true, 6, 3, 2, false, 0, 50, 5.0, false), 0.001);
    }

    // spellpriority.cpp:733-757 @ f4bec41. Vanilla GMSTs: magic spell
    // mult 3, ranged magic spell mult 5. No target effect rates at 3x;
    // a target effect rates at 5x unless the enemy swims, then 0.
    @Test
    void vanillaRateSpellMatchesOpenMw() {
        assertEquals(150.0, CombatRules.vanillaRateSpell(false, 50.0, false), 0.001);
        assertEquals(250.0, CombatRules.vanillaRateSpell(true, 50.0, false), 0.001);
        assertEquals(0.0, CombatRules.vanillaRateSpell(true, 50.0, true), 0.001);
        assertEquals(0.0, CombatRules.vanillaRateSpell(false, 0.0, false), 0.001);
    }

    @Test
    void chooseBestAttackMatchesOpenMw() {
        // roll = closed01 * (slash+chop+thrust); slash, then thrust, then chop.
        assertEquals(CombatRules.ATTACK_SLASH, CombatRules.chooseBestAttack(10, 0, 0, 0f));
        // Quirk pinned literally: roll 0 picks slash even with zero slash damage.
        assertEquals(CombatRules.ATTACK_SLASH, CombatRules.chooseBestAttack(0, 10, 0, 0f));
        // slash 5, chop 5, thrust 10 (sum 20): 0.25*20=5 <= 5 slash; 0.5*20=10 <= 15 thrust; 0.9*20=18 chop.
        assertEquals(CombatRules.ATTACK_SLASH, CombatRules.chooseBestAttack(5, 5, 10, 0.25f));
        assertEquals(CombatRules.ATTACK_THRUST, CombatRules.chooseBestAttack(5, 5, 10, 0.5f));
        assertEquals(CombatRules.ATTACK_CHOP, CombatRules.chooseBestAttack(5, 5, 10, 0.9f));
        // Weapon overload: avgs (4+8)/2=6, (2+4)/2=3, 0. 0.5*9=4.5 <= 6 slash; 0.9*9=8.1 chop.
        EsmObject weapon = new EsmObject();
        weapon.slashMin = 4;
        weapon.slashMax = 8;
        weapon.chopMin = 2;
        weapon.chopMax = 4;
        assertEquals(CombatRules.ATTACK_SLASH, CombatRules.chooseBestAttack(weapon, 0.5f));
        assertEquals(CombatRules.ATTACK_CHOP, CombatRules.chooseBestAttack(weapon, 0.9f));
    }

    @Test
    void aimDirToMovingTargetMatchesOpenMw() {
        float[] out = new float[3];
        // Stationary target: aim is the plain direction.
        CombatRules.aimDirToMovingTarget(0f, 0f, -100f, 0f, 0f, -100f, 0f, 0f, -100f, 0.25f, 3000f, out);
        assertEquals(0.0, out[0], 0.001);
        assertEquals(-100.0, out[2], 0.001);
        // Perpendicular mover crossing at (10 units / 0.25s) = 40 u/s:
        // velPerp 40, projDistDiff 100, t = 100 / sqrt(3000^2 - 40^2) = 0.033336,
        // out.x = 40 * 0.033336 = 1.3334.
        CombatRules.aimDirToMovingTarget(0f, 0f, -100f, -5f, 0f, -100f, 5f, 0f, -100f, 0.25f, 3000f, out);
        assertEquals(1.3334, out[0], 0.01);
        assertEquals(0.0, out[1], 0.001);
        assertEquals(-100.0, out[2], 0.001);
        // Projectile slower than the perpendicular speed: plain direction.
        CombatRules.aimDirToMovingTarget(0f, 0f, -100f, -5f, 0f, -100f, 5f, 0f, -100f, 0.25f, 10f, out);
        assertEquals(0.0, out[0], 0.001);
        assertEquals(-100.0, out[2], 0.001);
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
        assertEquals("bowandarrow", CombatRules.weaponAnimGroup(9));
        assertEquals("crossbow", CombatRules.weaponAnimGroup(10));
        assertEquals("throwweapon", CombatRules.weaponAnimGroup(11));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(12));
        assertEquals("weapononehand", CombatRules.weaponAnimGroup(13));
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

    private static EsmObject rangedWeapon(int chopMin, int chopMax) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.chopMin = chopMin;
        obj.chopMax = chopMax;
        return obj;
    }

    @Test
    void rangedSkillAndTypeMapping() {
        assertEquals(23, CombatRules.SKILL_MARKSMAN);
        assertEquals(CombatRules.SKILL_MARKSMAN, CombatRules.weaponSkillFor(9));
        assertEquals(CombatRules.SKILL_MARKSMAN, CombatRules.weaponSkillFor(10));
        assertEquals(CombatRules.SKILL_MARKSMAN, CombatRules.weaponSkillFor(11));
        assertEquals(-1, CombatRules.weaponSkillFor(12));
        assertEquals(-1, CombatRules.weaponSkillFor(13));
        assertEquals(-1, CombatRules.weaponSkillFor(14));
        assertEquals(-1, CombatRules.weaponSkillFor(-1));

        assertEquals(12, CombatRules.ammoTypeFor(9));
        assertEquals(13, CombatRules.ammoTypeFor(10));
        assertEquals(-1, CombatRules.ammoTypeFor(11));
        assertEquals(-1, CombatRules.ammoTypeFor(12));
        assertEquals(-1, CombatRules.ammoTypeFor(13));
        assertEquals(-1, CombatRules.ammoTypeFor(0));
        assertEquals(-1, CombatRules.ammoTypeFor(-1));

        for (int type = 0; type <= 13; type++) {
            assertEquals(type == 9 || type == 10, CombatRules.isRangedWeaponType(type),
                "ranged type " + type);
            assertEquals(EquipRules.isThrown(type), CombatRules.isThrownWeaponType(type),
                "thrown type " + type);
            if (EquipRules.isAmmo(type)) {
                assertFalse(CombatRules.isRangedWeaponType(type), "ammo type " + type);
                assertFalse(CombatRules.isThrownWeaponType(type), "ammo type " + type);
            }
            int ammo = CombatRules.ammoTypeFor(type);
            if (ammo != -1) {
                assertTrue(EquipRules.isAmmo(ammo), "ammo for type " + type);
            }
        }
        assertFalse(CombatRules.isRangedWeaponType(-1));
        assertFalse(CombatRules.isThrownWeaponType(-1));
    }

    @Test
    void rangedDamageSumsChopPairsUnderOneStrengthScale() {
        EsmObject bow = rangedWeapon(5, 15);
        bow.slashMin = 99;
        bow.slashMax = 99;
        bow.thrustMin = 99;
        bow.thrustMax = 99;
        EsmObject arrow = rangedWeapon(2, 6);
        arrow.slashMin = 99;
        arrow.slashMax = 99;
        arrow.thrustMin = 99;
        arrow.thrustMax = 99;
        assertEquals(7.0, CombatRules.rangedDamage(bow, arrow, 0.0, 50), 1e-9);
        assertEquals(14.0, CombatRules.rangedDamage(bow, arrow, 0.5, 50), 1e-9);
        assertEquals(21.0, CombatRules.rangedDamage(bow, arrow, 1.0, 50), 1e-9);
        assertEquals(31.5, CombatRules.rangedDamage(bow, arrow, 1.0, 100), 1e-9);
        assertEquals(7.0, CombatRules.rangedDamage(bow, arrow, -0.5, 50), 1e-9);
        assertEquals(21.0, CombatRules.rangedDamage(bow, arrow, 2.0, 50), 1e-9);
        assertEquals(15.0, CombatRules.rangedDamage(bow, null, 1.0, 50), 1e-9);
        assertEquals(0.0, CombatRules.rangedDamage(null, arrow, 1.0, 50), 1e-9);
        assertEquals(0.0, CombatRules.rangedDamage(null, null, 1.0, 50), 1e-9);
    }

    @Test
    void thrownDamageCountsWeaponTwice() {
        EsmObject thrown = rangedWeapon(4, 10);
        thrown.slashMin = 99;
        thrown.slashMax = 99;
        thrown.thrustMin = 99;
        thrown.thrustMax = 99;
        assertEquals(8.0, CombatRules.thrownDamage(thrown, 0.0, 50), 1e-9);
        assertEquals(14.0, CombatRules.thrownDamage(thrown, 0.5, 50), 1e-9);
        assertEquals(20.0, CombatRules.thrownDamage(thrown, 1.0, 50), 1e-9);
        assertEquals(0.0, CombatRules.thrownDamage(null, 1.0, 50), 1e-9);
    }

    @Test
    void drawStrengthClampsBetweenMinAndMaxAttack() {
        assertEquals(0.0, CombatRules.drawStrength(-1, 0.2, 1.0), 1e-9);
        assertEquals(0.0, CombatRules.drawStrength(0, 0.2, 1.0), 1e-9);
        assertEquals(0.0, CombatRules.drawStrength(0.2, 0.2, 1.0), 1e-9);
        assertEquals(0.5, CombatRules.drawStrength(0.6, 0.2, 1.0), 1e-9);
        assertEquals(1.0, CombatRules.drawStrength(1.0, 0.2, 1.0), 1e-9);
        assertEquals(1.0, CombatRules.drawStrength(2.5, 0.2, 1.0), 1e-9);
        assertEquals(0.0, CombatRules.drawStrength(0.4, 0.5, 0.5), 1e-9);
        assertEquals(1.0, CombatRules.drawStrength(0.5, 0.5, 0.5), 1e-9);
        assertEquals(0.25, CombatRules.drawStrength(0.25, 0, 1), 1e-9);
    }

    @Test
    void projectileSpeedScalesWithDrawOnly() {
        assertEquals(400.0, CombatRules.PROJECTILE_MIN_SPEED, 1e-9);
        assertEquals(3000.0, CombatRules.PROJECTILE_MAX_SPEED, 1e-9);
        assertEquals(300.0, CombatRules.THROWN_MIN_SPEED, 1e-9);
        assertEquals(1000.0, CombatRules.THROWN_MAX_SPEED, 1e-9);
        assertEquals(400.0, CombatRules.projectileSpeed(0.0, false), 1e-9);
        assertEquals(1700.0, CombatRules.projectileSpeed(0.5, false), 1e-9);
        assertEquals(3000.0, CombatRules.projectileSpeed(1.0, false), 1e-9);
        assertEquals(400.0, CombatRules.projectileSpeed(-0.5, false), 1e-9);
        assertEquals(3000.0, CombatRules.projectileSpeed(2.0, false), 1e-9);
        assertEquals(300.0, CombatRules.projectileSpeed(0.0, true), 1e-9);
        assertEquals(650.0, CombatRules.projectileSpeed(0.5, true), 1e-9);
        assertEquals(1000.0, CombatRules.projectileSpeed(1.0, true), 1e-9);
        assertEquals(300.0, CombatRules.projectileSpeed(-1.0, true), 1e-9);
        assertEquals(1000.0, CombatRules.projectileSpeed(2.0, true), 1e-9);
    }

    @Test
    void projectileDropGrowsWithFlightTime() {
        assertEquals(62.7, CombatRules.PROJECTILE_GRAVITY, 1e-9);
        assertEquals(0.0, CombatRules.projectileDrop(0), 1e-9);
        assertEquals(31.35, CombatRules.projectileDrop(1), 1e-9);
        assertEquals(125.4, CombatRules.projectileDrop(2), 1e-9);
        assertEquals(0.0, CombatRules.projectileDrop(-1), 1e-9);
    }

    @Test
    void resolveRangedNeverBlocksAndHonorsRolls() {
        CombatRules.Fighter att = mirrored(1.0);
        att.weaponWeight = 3.0;
        att.attackStrength = 0.5;
        CombatRules.Fighter def = mirrored(1.0);
        def.hasShield = true;
        assertEquals(50, CombatRules.hitChance(att, def, false));

        CombatRules.Strike hit = CombatRules.resolveRanged(14, att, def, false, false, 49, false);
        assertTrue(hit.hit);
        assertFalse(hit.blocked);
        assertEquals(14.0, hit.damage, 1e-9);
        assertEquals(2.375, hit.fatigueCost, 1e-9);
        assertEquals(0.0, hit.blockFatigueCost, 1e-9);

        CombatRules.Strike miss = CombatRules.resolveRanged(14, att, def, false, false, 50, false);
        assertFalse(miss.hit);
        assertFalse(miss.blocked);
        assertEquals(0.0, miss.damage, 1e-9);
        assertEquals(2.375, miss.fatigueCost, 1e-9);
        assertEquals(0.0, miss.blockFatigueCost, 1e-9);

        CombatRules.Strike forced = CombatRules.resolveRanged(14, att, def, false, false, 99, true);
        assertTrue(forced.hit);
        assertFalse(forced.blocked);
        assertEquals(14.0, forced.damage, 1e-9);
        assertEquals(0.0, forced.blockFatigueCost, 1e-9);

        CombatRules.Strike unawareHit = CombatRules.resolveRanged(14, att, def, true, false, 64, false);
        assertTrue(unawareHit.hit);
        CombatRules.Strike unawareMiss = CombatRules.resolveRanged(14, att, def, true, false, 65, false);
        assertFalse(unawareMiss.hit);

        CombatRules.Fighter armored = mirrored(1.0);
        armored.hasShield = true;
        armored.armorRating = 30;
        CombatRules.Strike armoredHit = CombatRules.resolveRanged(21, att, armored, false, false, 49, false);
        assertTrue(armoredHit.hit);
        assertEquals(21.0 * 21.0 / 51.0, armoredHit.damage, 1e-9);

        CombatRules.Fighter bare = mirrored(1.0);
        bare.hasShield = true;
        CombatRules.Strike crit = CombatRules.resolveRanged(10, att, bare, false, true, 49, false);
        assertTrue(crit.hit);
        // Knockout multiplier 1.5 (fCombatKODamageMult), not the old 4.0.
        assertEquals(15.0, crit.damage, 1e-9);
        assertEquals(0.0, crit.blockFatigueCost, 1e-9);
    }

    // OpenMW combat.cpp:209-222,272 @ f4bec41 (projectileHit): silver is
    // read off the projectile record (ammo for a bow shot, the thrown
    // weapon itself for a throw), never the launcher, and bites only an
    // NPC werewolf victim at fWereWolfSilverWeaponDamageMult 1.5. It lands
    // after normal-weapon resistance, before the knockout multiplier,
    // then armor. Mirrored fighters hit on rolls under 50 at armor 0
    // unless a row says otherwise; raw damage 10 throughout.
    @Test
    void resolveRangedSilverBitesOnlyWerewolfVictims() {
        CombatRules.Fighter att = mirrored(1.0);
        CombatRules.Fighter def = mirrored(1.0);
        int silver = CombatRules.WEAPON_FLAG_SILVER;

        // Silver arrow vs werewolf: 10 * 1.5 = 15.
        assertEquals(15.0, CombatRules.resolveRanged(10, att, def, false, false, 49, false,
            false, silver, true).damage, 1e-9);
        // Silver arrow vs a normal victim: no bonus.
        assertEquals(10.0, CombatRules.resolveRanged(10, att, def, false, false, 49, false,
            false, silver, false).damage, 1e-9);
        // Non-silver arrow vs werewolf: no bonus.
        assertEquals(10.0, CombatRules.resolveRanged(10, att, def, false, false, 49, false,
            false, 0, true).damage, 1e-9);
        // The launcher's silver flag earns nothing: only the projectile
        // record counts (combat.cpp:272 passes projectile, not weapon).
        // For a thrown weapon the projectile is the weapon itself, so its
        // flags arrive through this same argument and bite as above.
        CombatRules.Fighter silverLauncher = mirrored(1.0);
        silverLauncher.hasWeapon = true;
        silverLauncher.weaponFlags = silver;
        assertEquals(10.0, CombatRules.resolveRanged(10, silverLauncher, def, false, false, 49, false,
            false, 0, true).damage, 1e-9);
        // Knockout stacks after silver (combat.cpp:272 then 281-284):
        // 10 * 1.5 * 1.5 = 22.5.
        assertEquals(22.5, CombatRules.resolveRanged(10, att, def, false, true, 49, false,
            false, silver, true).damage, 1e-9);
        // Silver lands before armor: 15 * 15 / (15 + 30) = 5 (after armor
        // would give 10 * 10 / 40 * 1.5 = 3.75).
        CombatRules.Fighter armoredDef = mirrored(1.0);
        armoredDef.armorRating = 30;
        assertEquals(5.0, CombatRules.resolveRanged(10, att, armoredDef, false, false, 49, false,
            false, silver, true).damage, 1e-9);
        // A miss stays a miss: roll 50 against hit chance 50 deals nothing.
        CombatRules.Strike miss = CombatRules.resolveRanged(10, att, def, false, false, 50, false,
            false, silver, true);
        assertFalse(miss.hit);
        assertEquals(0.0, miss.damage, 1e-9);
        // Regression: the pre-silver overloads are untouched. Melee keeps
        // its caller-side pre-multiply (resolve itself adds no silver),
        // and the older ranged overload applies no bonus.
        CombatRules.Fighter meleeAtt = mirrored(1.0);
        meleeAtt.hasWeapon = true;
        meleeAtt.weaponFlags = silver;
        assertEquals(10.0, CombatRules.resolve(10, meleeAtt, def, false, false, false, false, 0, 0).damage, 1e-9);
        assertEquals(10.0, CombatRules.resolveRanged(10, att, def, false, false, 49, false, false).damage, 1e-9);
    }

    @Test
    void ammoWpdtType12LandsChopPair() {
        ByteBuffer wpdt = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        wpdt.putFloat(0, 0.1f);
        wpdt.putInt(4, 5);
        wpdt.putShort(8, (short) 12);
        wpdt.putShort(10, (short) 100);
        wpdt.putFloat(12, 1.0f);
        wpdt.putFloat(16, 1.0f);
        wpdt.putShort(20, (short) 50);
        wpdt.put(22, (byte) 2);
        wpdt.put(23, (byte) 6);
        wpdt.put(24, (byte) 3);
        wpdt.put(25, (byte) 7);
        wpdt.put(26, (byte) 1);
        wpdt.put(27, (byte) 5);
        wpdt.putInt(28, 0);
        EsmFile file = loadObjects(objectRecord("WEAP", "test arrow", "Test Arrow",
            subBytes("WPDT", wpdt.array())));
        EsmObject arrow = file.objects.get("test arrow");
        assertNotNull(arrow);
        assertEquals(12, arrow.weaponType);
        assertTrue(EquipRules.isAmmo(arrow.weaponType));
        assertEquals(2, arrow.chopMin);
        assertEquals(6, arrow.chopMax);
        assertEquals(3, arrow.slashMin);
        assertEquals(7, arrow.slashMax);
    }

    // combat.cpp:299-302 @ f4bec41: fProjectileThrownStoreChance is 25,
    // so rolls under 0.25 store the arrow when no enchantment fired.
    @Test
    void projectileStoreChanceCases() {
        assertEquals(25f, CombatRules.PROJECTILE_STORE_CHANCE, 0.0001f);
        assertTrue(CombatRules.projectileStoredInInventory(false, 0f));
        assertTrue(CombatRules.projectileStoredInInventory(false, 0.249f));
        assertFalse(CombatRules.projectileStoredInInventory(false, 0.25f));
        assertFalse(CombatRules.projectileStoredInInventory(true, 0f));
    }

    // creaturestats.cpp:419-448 @ f4bec41 knockdown state: set, tick down.
    @Test
    void knockdownTimerCases() {
        io.github.jvmmw.actor.ActorStats stats = io.github.jvmmw.actor.ActorStats.empty(true);
        assertFalse(stats.getKnockedDown());
        stats.setKnockedDown(2.5f);
        assertTrue(stats.getKnockedDown());
        stats.tickKnockdown(1.0f);
        assertTrue(stats.getKnockedDown());
        stats.tickKnockdown(1.5f);
        assertFalse(stats.getKnockedDown());
        stats.setKnockedDown(-1f);
        assertFalse(stats.getKnockedDown());
    }

    private static EsmObject weaponForRate(int type, int chopMin, int chopMax, int slashMin, int slashMax,
                                           int thrustMin, int thrustMax, float speed) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.weaponType = type;
        obj.chopMin = chopMin;
        obj.chopMax = chopMax;
        obj.slashMin = slashMin;
        obj.slashMax = slashMax;
        obj.thrustMin = thrustMin;
        obj.thrustMax = thrustMax;
        obj.weaponSpeed = speed;
        obj.weaponHealth = 100;
        return obj;
    }

    private static CombatRules.WeaponRatingContext rateCtx(CombatRules.Fighter att,
                                                           CombatRules.Fighter def) {
        CombatRules.WeaponRatingContext ctx = new CombatRules.WeaponRatingContext();
        ctx.attacker = att;
        ctx.defender = def;
        ctx.strength = 50;
        ctx.actorIsNpc = true;
        ctx.distMinusHalfExtents = 0f;
        ctx.enemyMaxAttackDistance = 128f;
        return ctx;
    }

    private static CombatRules.WeaponRatingInput rateIn(EsmObject weapon, int equipmentSkill) {
        CombatRules.WeaponRatingInput in = new CombatRules.WeaponRatingInput();
        in.weapon = weapon;
        in.itemHealth = weapon.weaponHealth;
        in.equipmentSkill = equipmentSkill;
        return in;
    }

    // weapontype.cpp:21-342,377-420 @ f4bec41: class, health flag,
    // and usage skill tables.
    @Test
    void weaponStaticsTables() {
        assertEquals(CombatRules.WEAPON_CLASS_MELEE, CombatRules.weaponClassFor(0));
        assertEquals(CombatRules.WEAPON_CLASS_MELEE, CombatRules.weaponClassFor(8));
        assertEquals(CombatRules.WEAPON_CLASS_MELEE, CombatRules.weaponClassFor(-1));
        assertEquals(CombatRules.WEAPON_CLASS_MELEE, CombatRules.weaponClassFor(-4));
        assertEquals(CombatRules.WEAPON_CLASS_MELEE, CombatRules.weaponClassFor(99));
        assertEquals(CombatRules.WEAPON_CLASS_RANGED, CombatRules.weaponClassFor(9));
        assertEquals(CombatRules.WEAPON_CLASS_RANGED, CombatRules.weaponClassFor(10));
        assertEquals(CombatRules.WEAPON_CLASS_THROWN, CombatRules.weaponClassFor(11));
        assertEquals(CombatRules.WEAPON_CLASS_AMMO, CombatRules.weaponClassFor(12));
        assertEquals(CombatRules.WEAPON_CLASS_AMMO, CombatRules.weaponClassFor(13));
        assertTrue(CombatRules.weaponHasHealth(0));
        assertTrue(CombatRules.weaponHasHealth(10));
        assertFalse(CombatRules.weaponHasHealth(11));
        assertFalse(CombatRules.weaponHasHealth(12));
        assertFalse(CombatRules.weaponHasHealth(-1));
        assertEquals(CombatRules.SKILL_SECURITY, CombatRules.usageSkillFor(-4));
        assertEquals(CombatRules.SKILL_HAND_TO_HAND, CombatRules.usageSkillFor(-3));
        assertEquals(CombatRules.SKILL_HAND_TO_HAND, CombatRules.usageSkillFor(-1));
        assertEquals(CombatRules.SKILL_SHORT_BLADE, CombatRules.usageSkillFor(0));
        assertEquals(CombatRules.SKILL_SHORT_BLADE, CombatRules.usageSkillFor(99));
        assertEquals(CombatRules.SKILL_MARKSMAN, CombatRules.usageSkillFor(12));
        assertEquals(CombatRules.SKILL_MARKSMAN, CombatRules.usageSkillFor(13));
    }

    // combat.cpp:446-470 @ f4bec41: normalized health gates on
    // HasHealth types; Strength 50 scales by 0.5 + 50*0.01 = 1.
    @Test
    void adjustWeaponDamageCases() {
        assertEquals(5.0, CombatRules.adjustWeaponDamage(10f, true, 0.5, 50), 0.001);
        assertEquals(10.0, CombatRules.adjustWeaponDamage(10f, false, 0.5, 50), 0.001);
        assertEquals(5.0, CombatRules.adjustWeaponDamage(10f, true, 1.0, 0), 0.001);
        assertEquals(15.0, CombatRules.applyWerewolfSilverMult(10f,
            CombatRules.WEAPON_FLAG_SILVER, true), 0.001);
        assertEquals(0.0, CombatRules.applyWerewolfSilverMult(0f,
            CombatRules.WEAPON_FLAG_SILVER, true), 0.001);
        assertEquals(10.0, CombatRules.applyWerewolfSilverMult(10f,
            CombatRules.WEAPON_FLAG_SILVER, false), 0.001);
    }

    // weaponpriority.cpp:22-144 @ f4bec41. Strength 50 scales by 1;
    // attack (80+10+4)*1.25 = 117.5, defense (8+4)*1.25 = 15, hit
    // round(102.5) = 103 clamps to 1. Melee base
    // (12.5^2 + 7.5^2 + 10^2)/30 = 10.4167, times mult 2 = 20.8333.
    @Test
    void rateWeaponMeleeCases() {
        EsmObject blade = weaponForRate(1, 5, 15, 5, 20, 5, 10, 1.0f);
        CombatRules.Fighter att = fighter(80, 50, 40, 0, 1.25);
        CombatRules.Fighter def = fighter(50, 40, 40, 0, 1.25);
        CombatRules.WeaponRatingContext ctx = rateCtx(att, def);
        assertEquals(20.8333, CombatRules.rateWeapon(ctx, rateIn(blade, 80), -1, 0f, 0f), 0.01);
        // Skill gate: zero equipment skill rates nothing.
        assertEquals(0.0, CombatRules.rateWeapon(ctx, rateIn(blade, 0), -1, 0f, 0f), 0.001);
        // Broken weapon rates nothing (HasHealth type).
        CombatRules.WeaponRatingInput broken = rateIn(blade, 80);
        broken.itemHealth = 0;
        assertEquals(0.0, CombatRules.rateWeapon(ctx, broken, -1, 0f, 0f), 0.001);
        // Type filter mismatch rates nothing.
        assertEquals(0.0, CombatRules.rateWeapon(ctx, rateIn(blade, 80), 9, 0f, 0f), 0.001);
        // Ammunition class is rejected with no type filter.
        EsmObject arrow = weaponForRate(12, 1, 5, 0, 0, 0, 0, 1.0f);
        assertEquals(0.0, CombatRules.rateWeapon(ctx, rateIn(arrow, 80), -1, 15f, 0f), 0.001);
    }

    // Thrown: chop avg 8 doubled, no health gate even at zero
    // health, speed 1.2, mult 2: 16 * 1.2 * 2 = 38.4.
    // Bow at Marksman 60: hit round(74*1.25 - 15) = 78 -> 0.78;
    // chop avg 10 + arrow 15 = 25, out of enemy reach mult 5:
    // 25 * 0.78 * 5 = 97.5. No arrows zeroes the rating.
    @Test
    void rateWeaponThrownAndRangedCases() {
        CombatRules.Fighter att = fighter(80, 50, 40, 0, 1.25);
        CombatRules.Fighter def = fighter(50, 40, 40, 0, 1.25);
        CombatRules.WeaponRatingContext ctx = rateCtx(att, def);
        EsmObject thrown = weaponForRate(11, 4, 12, 0, 0, 0, 0, 1.2f);
        CombatRules.WeaponRatingInput thrownIn = rateIn(thrown, 80);
        thrownIn.itemHealth = 0;
        assertEquals(38.4, CombatRules.rateWeapon(ctx, thrownIn, -1, 0f, 0f), 0.01);

        CombatRules.Fighter bowman = fighter(60, 50, 40, 0, 1.25);
        CombatRules.WeaponRatingContext bowCtx = rateCtx(bowman, def);
        bowCtx.distMinusHalfExtents = 5000f;
        EsmObject bow = weaponForRate(9, 8, 12, 0, 0, 0, 0, 1.0f);
        assertEquals(97.5, CombatRules.rateWeapon(bowCtx, rateIn(bow, 60), -1, 15f, 0f), 0.01);
        assertEquals(0.0, CombatRules.rateWeapon(bowCtx, rateIn(bow, 60), -1, 0f, 0f), 0.001);
        // Crossbow with bolts only: arrow rating does not help it.
        EsmObject crossbow = weaponForRate(10, 8, 12, 0, 0, 0, 0, 1.0f);
        assertEquals(0.0, CombatRules.rateWeapon(bowCtx, rateIn(crossbow, 60), -1, 15f, 0f), 0.001);
        assertEquals(97.5, CombatRules.rateWeapon(bowCtx, rateIn(crossbow, 60), -1, 0f, 15f), 0.01);
    }

    // weaponpriority.cpp:146-171 @ f4bec41: strictly best wins.
    // Arrows rate chop avg times melee mult 2 (ammo class, no
    // speed term): avg 3 -> 6, avg 7 -> 14.
    @Test
    void rateAmmoPicksBest() {
        CombatRules.Fighter att = fighter(100, 50, 40, 0, 1.25);
        CombatRules.Fighter def = fighter(50, 40, 40, 0, 1.25);
        CombatRules.WeaponRatingContext ctx = rateCtx(att, def);
        EsmObject weak = weaponForRate(12, 1, 5, 0, 0, 0, 0, 1.0f);
        EsmObject strong = weaponForRate(12, 5, 9, 0, 0, 0, 0, 1.0f);
        EsmObject bolt = weaponForRate(13, 5, 9, 0, 0, 0, 0, 1.0f);
        java.util.List<CombatRules.WeaponRatingInput> items = java.util.List.of(
            rateIn(weak, 100), rateIn(strong, 100), rateIn(bolt, 100));
        CombatRules.AmmoPick pick = CombatRules.rateAmmoPick(items, 12, ctx);
        assertEquals(14.0, pick.rating, 0.01);
        assertTrue(pick.weapon == strong);
        assertEquals(14.0, CombatRules.rateAmmo(items, 13, ctx), 0.01);
        assertEquals(0.0, CombatRules.rateAmmo(items, 9, ctx), 0.001);
    }

    // aicombataction.cpp:428-505 @ f4bec41 branch verdicts with
    // injected world answers. Melee reach 1.5 gives max attack 192.
    @Test
    void canFightBranches() {
        // B3: in reach with clear sight.
        assertTrue(CombatRules.canFight(false, false, false, false,
            192f, 180f, 0f, true, false, false, false, false, true, false,
            0f, 0f, true, 0f, true, false, false, false, 50f));
        // B3 fails without sight; vertical overlap gate decides.
        assertFalse(CombatRules.canFight(false, false, false, false,
            192f, 180f, 0f, false, false, false, false, false, true, false,
            0f, 0f, true, 0f, true, false, false, false, -70f));
        // B1: hidden without awareness.
        assertFalse(CombatRules.canFight(true, false, false, false,
            192f, 180f, 0f, true, false, false, false, false, true, false,
            0f, 0f, true, 0f, true, false, false, false, 50f));
        // B2: pure water creature, enemy not wading.
        assertFalse(CombatRules.canFight(false, false, true, false,
            192f, 180f, 0f, true, false, false, false, false, true, false,
            0f, 0f, true, 0f, true, false, false, false, 50f));
        // B6: levitating enemy too high above exterior terrain.
        assertFalse(CombatRules.canFight(false, false, false, false,
            192f, 430f, 500f, false, false, false, false, false, true, true,
            0f, 500f, true, 100f, true, false, false, false, 50f));
        // B6 interior: height check skipped, falls through to true.
        assertTrue(CombatRules.canFight(false, false, false, false,
            192f, 430f, 500f, false, false, false, false, false, true, true,
            0f, 500f, false, 100f, true, false, false, false, 50f));
        // B8c: purely vertical overlap.
        assertFalse(CombatRules.canFight(false, false, false, false,
            192f, 430f, 500f, false, false, false, false, false, true, false,
            0f, 500f, true, 100f, true, false, false, false, -70f));
        // B7: cannot walk and not bipedal always fights.
        assertTrue(CombatRules.canFight(false, false, false, false,
            192f, 430f, 500f, false, false, false, false, false, true, false,
            0f, 500f, true, 100f, false, false, false, false, -70f));
        // B8a: levitating actor always fights.
        assertTrue(CombatRules.canFight(false, false, false, false,
            192f, 430f, 500f, false, false, false, false, false, true, false,
            0f, 500f, true, 100f, true, false, true, false, -70f));
    }

    // aicombat.cpp:679 @ f4bec41: base + 0.01 * roll, cap base + 0.9.
    @Test
    void aiAttackCooldownCases() {
        assertEquals(0.10, CombatRules.aiAttackCooldownSeconds(0.1f, 0), 0.001);
        assertEquals(0.25, CombatRules.aiAttackCooldownSeconds(0.1f, 15), 0.001);
        assertEquals(0.60, CombatRules.aiAttackCooldownSeconds(0.1f, 50), 0.001);
        assertEquals(0.99, CombatRules.aiAttackCooldownSeconds(0.1f, 89), 0.001);
        assertEquals(1.00, CombatRules.aiAttackCooldownSeconds(0.1f, 90), 0.001);
        assertEquals(1.00, CombatRules.aiAttackCooldownSeconds(0.1f, 99), 0.001);
        assertEquals(1.20, CombatRules.aiAttackCooldownSeconds(0.3f, 99), 0.001);
    }

    // combat.cpp:410-444 @ f4bec41 (reduceWeaponCondition): wear is
    // max(1, int(0.1 * post-adjust damage)); a miss zeroes damage first.
    @Test
    void reduceWeaponConditionCases() {
        // int(0.1 * 10) = 1
        assertEquals(99, CombatRules.reducedWeaponCondition(100, 10.0, true));
        // int(0.1 * 37.5) = int(3.75) = 3
        assertEquals(97, CombatRules.reducedWeaponCondition(100, 37.5, true));
        // int(0.1 * 5) = 0, floored to 1
        assertEquals(99, CombatRules.reducedWeaponCondition(100, 5.0, true));
        // Miss: damage forced to 0, wear exactly 1.
        assertEquals(99, CombatRules.reducedWeaponCondition(100, 999.0, false));
        // Capped at current condition.
        assertEquals(0, CombatRules.reducedWeaponCondition(2, 1000.0, true));
        assertEquals(0, CombatRules.reducedWeaponCondition(1, 10.0, true));
    }

    // class.cpp:86-104 @ f4bec41 (getItemHealth / getItemNormalizedHealth).
    @Test
    void itemHealthReadCases() {
        EsmObject sword = new EsmObject();
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.weaponHealth = 100;
        ItemInstance fresh = new ItemInstance("test sword", sword);
        assertEquals(100, CombatRules.itemHealthCurrent(sword, fresh));
        assertEquals(1.0, CombatRules.itemHealthNormalized(sword, fresh), 1e-9);
        fresh.charge = 50;
        assertEquals(50, CombatRules.itemHealthCurrent(sword, fresh));
        assertEquals(0.5, CombatRules.itemHealthNormalized(sword, fresh), 1e-9);
        // Zero maximum reads normalized 0 (class.cpp:96-98).
        EsmObject dead = new EsmObject();
        dead.rec = "WEAP";
        dead.weaponType = 1;
        dead.weaponHealth = 0;
        assertEquals(0.0, CombatRules.itemHealthNormalized(dead, fresh), 1e-9);
        // Health gates: weapon types 0-10 and armor carry condition.
        assertTrue(CombatRules.hasItemHealth(sword));
        sword.weaponType = 12;
        assertFalse(CombatRules.hasItemHealth(sword));
        EsmObject plate = new EsmObject();
        plate.rec = "ARMO";
        assertTrue(CombatRules.hasItemHealth(plate));
        assertFalse(CombatRules.hasItemHealth(null));
    }

    // combat.cpp:446-470 @ f4bec41 (adjustWeaponDamage): normalized
    // health scales before the Strength factor (Str 50 keeps damage).
    @Test
    void weaponDamageConditionCases() {
        EsmObject sword = new EsmObject();
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.chopMin = 10;
        sword.chopMax = 10;
        assertEquals(10.0, CombatRules.weaponDamage(sword, 0, 1.0, 50, 1.0), 1e-9);
        assertEquals(5.0, CombatRules.weaponDamage(sword, 0, 1.0, 50, 0.5), 1e-9);
        assertEquals(0.0, CombatRules.weaponDamage(sword, 0, 1.0, 50, 0.0), 1e-9);
        // combat.cpp:252-262 @ f4bec41 (projectileHit): bow + arrow sum, then bow condition.
        EsmObject arrow = new EsmObject();
        arrow.rec = "WEAP";
        arrow.weaponType = 12;
        arrow.chopMin = 5;
        arrow.chopMax = 5;
        assertEquals(7.5, CombatRules.rangedDamage(sword, arrow, 1.0, 50, 0.5), 1e-9);
    }

    // combat/local.lua:83-90 @ f4bec41: piece rating times condition over health.
    @Test
    void armorRatingConditionCase() {
        EsmObject cuirass = armor(40);
        cuirass.id = "cuirass";
        java.util.Map<Integer, EsmObject> worn = java.util.Map.of(EquipRules.SLOT_CUIRASS, cuirass);
        // 0.3 * 40 * 0.5 = 6.0
        assertEquals(6.0, CombatRules.armorRating(worn, java.util.Map.of("cuirass", 0.5)), 1e-9);
        assertEquals(12.0, CombatRules.armorRating(worn), 1e-9);
    }

    // combat.cpp:150-156 @ f4bec41 (shield wear int cast) and
    // combat/local.lua:182 @ f4bec41 (floor of the armor gap).
    @Test
    void shieldAndArmorWearCases() {
        assertEquals(90, CombatRules.shieldWornCondition(100, 10.9));
        assertEquals(0, CombatRules.shieldWornCondition(5, 100.0));
        // floor(75.2 - 100) = floor(-24.8) = -25
        assertEquals(-25, CombatRules.armorWearDelta(100.0, 75.2));
        assertEquals(0, CombatRules.armorWearDelta(100.0, 100.0));
    }

    // combat/local.lua:132-164 @ f4bec41 (pickRandomArmor slot bands).
    @Test
    void pickRandomArmorSlotCases() {
        assertEquals(EquipRules.SLOT_CUIRASS, CombatRules.pickRandomArmorSlot(29, true, true));
        assertEquals(EquipRules.SLOT_HELMET, CombatRules.pickRandomArmorSlot(30, true, true));
        assertEquals(EquipRules.SLOT_RIGHT_GAUNTLET, CombatRules.pickRandomArmorSlot(85, true, true));
        assertEquals(EquipRules.SLOT_CARRIED_LEFT, CombatRules.pickRandomArmorSlot(92, true, true));
        // No shield worn: 90-94 redistributes to the left pauldron, 95+ to the cuirass.
        assertEquals(EquipRules.SLOT_LEFT_PAULDRON, CombatRules.pickRandomArmorSlot(92, true, false));
        assertEquals(EquipRules.SLOT_CUIRASS, CombatRules.pickRandomArmorSlot(96, true, false));
        assertEquals(EquipRules.SLOT_CARRIED_LEFT, CombatRules.pickRandomArmorSlot(92, false, false));
    }

    // mechanicsmanagerimp.cpp:383-394 @ f4bec41 (isSneaking) truth table.
    @Test
    void isSneakingCases() {
        assertFalse(CombatRules.isSneaking(false, true, false, false, false));
        assertTrue(CombatRules.isSneaking(true, true, true, true, true));
        assertFalse(CombatRules.isSneaking(true, false, true, false, false));
        assertFalse(CombatRules.isSneaking(true, false, false, true, false));
        assertFalse(CombatRules.isSneaking(true, false, false, false, true));
        assertTrue(CombatRules.isSneaking(true, false, false, false, false));
    }

    // mechanicsmanagerimp.cpp:1612-1683 @ f4bec41 (awarenessCheck) at
    // vanilla GMSTs; fatigue terms full 1.25 here unless stated.
    @Test
    void awarenessCheckCases() {
        // T1 frontal at distance 10: sneakTerm = 100 + 0.2*50 + 0.1*50 = 115;
        // distTerm = 0.5 + 0.002*10 = 0.52; x = 115*0.52*1.25 = 74.75.
        // obsTerm = 10 + 0.2*40 + 0.1*40 = 22; y = 22*1.25*1.5 = 41.25; target 33.5.
        assertFalse(awareness(33, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        assertTrue(awareness(34, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T2 behind (observer faces -x, target at +x; angle > 90): y = 22*1.25*0.5 = 13.75; target 61.0
        // (float dust puts it just over 61, so 62 is the first detecting roll).
        assertFalse(awareness(61, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 0f));
        assertTrue(awareness(62, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 0f));
        // T3 not sneaking: x = 0, target -41.25, always detected.
        assertTrue(awareness(0, false, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T4 distance 1000: distTerm = 0.5 + 2 = 2.5; x = 359.375; never.
        assertFalse(awareness(99, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 1000f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T5 invisibility adds 100: target 130.625, never.
        assertFalse(awareness(99, true, 100, 50, 50, 1.25, 0, 1, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T6 chameleon 30: x = 104.75; target 63.5.
        assertFalse(awareness(63, true, 100, 50, 50, 1.25, 30, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        assertTrue(awareness(64, true, 100, 50, 50, 1.25, 30, 0, true, true, 0,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T7 boots weight 3 grounded: sneakTerm = 115 - 3 = 112; x = 112*0.52*1.25 = 72.8; target 31.55.
        assertFalse(awareness(31, true, 100, 50, 50, 1.25, 0, 0, true, true, 3,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        assertTrue(awareness(32, true, 100, 50, 50, 1.25, 0, 0, true, true, 3,
            10, 40, 40, 0, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T8 tired observer (0.75): y = 24.75; target just over 50.0 (float dust).
        assertFalse(awareness(50, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 0.75, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        assertTrue(awareness(51, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 0.75, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // T9 blind 50: obsTerm = -28; y = -52.5; target 124.375, never.
        assertFalse(awareness(99, true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 50, 1.25, 10f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f));
        // Dead observer never detects (mechanicsmanagerimp.cpp:1616 @ f4bec41).
        assertFalse(CombatRules.awarenessCheck(true, true,
            true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25,
            10f, 0f, 0f, 0f, 0f, 0f, true, 1f, 0f, 0f, 99));
    }

    private static boolean awareness(int roll, boolean sneaking, int sneak, int agi, int luck,
                                     double fatigue, double cham, double invis,
                                     boolean isNpc, boolean onGround, double boots,
                                     int obsSneak, int obsAgi, int obsLuck, double blind, double obsFatigue,
                                     float tx, float ty, float tz, float ox, float oy, float oz,
                                     float dirX, float dirY, float dirZ) {
        return CombatRules.awarenessCheck(false, true,
            sneaking, sneak, agi, luck, fatigue, cham, invis, isNpc, onGround, boots,
            obsSneak, obsAgi, obsLuck, blind, obsFatigue,
            tx, ty, tz, ox, oy, oz, true, dirX, dirY, dirZ, roll);
    }

    // mechanicsmanagerimp.cpp:1864-1909 @ f4bec41 (isAggressive):
    // bias 20 - 0.005*d, disposition bias (50-disp)*0.2, sum truncates.
    @Test
    void isAggressiveCases() {
        // fight 90 at d=2000: 90 + int(20 - 10 + 0) = 100.
        assertTrue(CombatRules.isAggressive(90, CombatRules.fightDistanceBias(2000f),
            CombatRules.fightDispositionBias(50f), false, false));
        // d=2001: int(9.995) = 9, total 99.
        assertFalse(CombatRules.isAggressive(90, CombatRules.fightDistanceBias(2001f),
            CombatRules.fightDispositionBias(50f), false, false));
        // fight 30 at d=0: 30 + 20 = 50, never.
        assertFalse(CombatRules.isAggressive(30, CombatRules.fightDistanceBias(0f),
            CombatRules.fightDispositionBias(50f), false, false));
        // fight 100 at d=4000: 100 + 0 = 100.
        assertTrue(CombatRules.isAggressive(100, CombatRules.fightDistanceBias(4000f),
            CombatRules.fightDispositionBias(50f), false, false));
        // Disposition 0 adds 10; disposition 100 subtracts 10.
        assertTrue(CombatRules.isAggressive(85, CombatRules.fightDistanceBias(0f),
            CombatRules.fightDispositionBias(0f), false, false));
        assertFalse(CombatRules.isAggressive(85, CombatRules.fightDistanceBias(0f),
            CombatRules.fightDispositionBias(100f), false, false));
        // Calm blocks; already-in-combat always reads aggressive.
        assertFalse(CombatRules.isAggressive(100, CombatRules.fightDistanceBias(0f), 0f, true, false));
        assertTrue(CombatRules.isAggressive(0, -50f, -50f, true, true));
    }

    // timer.hpp:24-34 @ f4bec41: the crossing frame still waits; the
    // next frame elapses and re-deviates, discarding the overshoot.
    @Test
    void deviatingPeriodicTimerCases() {
        java.util.Random fixed = new java.util.Random() {
            @Override
            public float nextFloat() {
                return 0.5f;
            }
        };
        // deviate(0.25, 0.1) at 0.5 = 0.25 exactly.
        assertEquals(0.25, DeviatingPeriodicTimer.deviate(0.25f, 0.1f, fixed), 1e-6);
        DeviatingPeriodicTimer timer = new DeviatingPeriodicTimer(0.25f, 0.1f, 0.04f);
        // 0.04 - 0.05 <= 0 but this frame still waits.
        assertEquals(DeviatingPeriodicTimer.Status.WAITING, timer.update(0.05f, fixed));
        // Next frame elapses and resets to the deviated period.
        assertEquals(DeviatingPeriodicTimer.Status.ELAPSED, timer.update(0.05f, fixed));
        assertEquals(0.25, timer.timeLeft(), 1e-6);
        // 0.25 counts down over 4 frames of 0.0625 (exact in binary):
        // frames 1-4 wait (the fourth brings it to 0), frame 5 elapses.
        for (int i = 0; i < 4; i++) {
            assertEquals(DeviatingPeriodicTimer.Status.WAITING, timer.update(0.0625f, fixed));
        }
        assertEquals(DeviatingPeriodicTimer.Status.ELAPSED, timer.update(0.0625f, fixed));
    }

    // OpenMW components/esm3/loadweap.hpp:44 @ f4bec41 (MarksmanThrown
    // = 11) and mwmechanics/combat.cpp:224-261: thrown counts as
    // weapon and projectile, speed band 300..1000.
    @Test
    void thrownWeaponTypeDamageAndSpeed() {
        assertTrue(CombatRules.isThrownWeaponType(11));
        assertFalse(CombatRules.isThrownWeaponType(9));
        assertFalse(CombatRules.isThrownWeaponType(10));
        assertFalse(CombatRules.isThrownWeaponType(0));

        EsmObject thrown = rangedWeapon(3, 9);
        // draw 0.5 -> interp 6, doubled 12; strength 50 -> x(0.5+0.5)=12.
        assertEquals(12.0, CombatRules.thrownDamage(thrown, 0.5, 50.0), 1e-9);
        // strength 40 -> x(0.5+0.4)=10.8.
        assertEquals(10.8, CombatRules.thrownDamage(thrown, 0.5, 40.0), 1e-9);
        // Full draw: interp 9, doubled 18, strength 50 -> 18.
        assertEquals(18.0, CombatRules.thrownDamage(thrown, 1.0, 50.0), 1e-9);

        assertEquals(300.0, CombatRules.projectileSpeed(0.0, true), 1e-9);
        assertEquals(650.0, CombatRules.projectileSpeed(0.5, true), 1e-9);
        assertEquals(1000.0, CombatRules.projectileSpeed(1.0, true), 1e-9);
        assertEquals(400.0, CombatRules.projectileSpeed(0.0, false), 1e-9);
        assertEquals(3000.0, CombatRules.projectileSpeed(1.0, false), 1e-9);
    }
}
