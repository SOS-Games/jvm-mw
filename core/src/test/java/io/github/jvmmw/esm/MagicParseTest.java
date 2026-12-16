package io.github.jvmmw.esm;

import io.github.jvmmw.debug.DebugCli;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** MGEF flags, SPEL and ENCH records, NPCS spell lists, string ENAM, and the spell dump. */
class MagicParseTest {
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

    private static EsmFile load(byte[]... records) {
        byte[][] parts = new byte[records.length + 1][];
        parts[0] = record("TES3", new byte[0]);
        System.arraycopy(records, 0, parts, 1, records.length);
        return EsmFile.load(new EsmReader(concat(parts)));
    }

    private static byte[] enam(int effectId, int skill, int attribute, int range, int area,
                               int duration, int magnMin, int magnMax) {
        ByteBuffer buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort(0, (short) effectId);
        buf.put(2, (byte) skill);
        buf.put(3, (byte) attribute);
        buf.putInt(4, range);
        buf.putInt(8, area);
        buf.putInt(12, duration);
        buf.putInt(16, magnMin);
        buf.putInt(20, magnMax);
        return subBytes("ENAM", buf.array());
    }

    private static byte[] medt(int school, float baseCost, int flags, float speed) {
        ByteBuffer buf = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, school);
        buf.putFloat(4, baseCost);
        buf.putInt(8, flags);
        buf.putFloat(28, speed);
        return subBytes("MEDT", buf.array());
    }

    private static byte[] mgefRecord(int index, String name, int school, float baseCost,
                                     int storedFlags, float speed) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INDX", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, index).array());
        if (name != null) {
            sub(subs, "NAME", str(name));
        }
        subs.write(medt(school, baseCost, storedFlags, speed), 0, 36 + 8);
        return record("MGEF", subs.toByteArray());
    }

    private static byte[] mgefRecordIcon(int index, String name, String icon) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "INDX", ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, index).array());
        if (name != null) {
            sub(subs, "NAME", str(name));
        }
        if (icon != null) {
            sub(subs, "ITEX", str(icon));
        }
        subs.write(medt(2, 3.0f, 0, 1.5f), 0, 36 + 8);
        return record("MGEF", subs.toByteArray());
    }

    private static byte[] spellRecord(String id, String name, int type, int cost, int flags,
                                      byte[]... lines) {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str(id));
        sub(subs, "FNAM", str(name));
        sub(subs, "SPDT", ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, type).putInt(4, cost).putInt(8, flags).array());
        for (byte[] line : lines) {
            subs.write(line, 0, line.length);
        }
        return record("SPEL", subs.toByteArray());
    }

    private static byte[] testSpellRecord() {
        return spellRecord("Test Spell", "Test Spell", 0, 99, 1,
            enam(14, -1, -1, 2, 0, 10, 5, 15),
            enam(75, -1, -1, 0, 0, 5, 10, 20));
    }

    @Test
    void mgefFlagsMaskedPlusHardcoded() {
        EsmFile file = load(
            mgefRecord(14, "FireDamage", 2, 3.0f, 0xFFFF, 1.5f),
            mgefRecord(0, null, 0, 1.0f, 0, 1.0f),
            mgefRecord(200, "Bogus", 1, 2.0f, 0xFFFF, 2.0f));
        assertEquals(143, file.magicEffectsByIndex.length);
        EsmMagicEffect fire = file.magicEffectsByIndex[14];
        assertNotNull(fire);
        assertEquals(14, fire.index);
        assertEquals("FireDamage", fire.id);
        assertEquals(2, fire.school);
        assertEquals(3.0f, fire.baseCost, 0.001f);
        assertEquals(1.5f, fire.speed, 0.001f);
        // (0xFFFF & 0xE00) | hardcoded[14] (0x1F0) = 0xFF0.
        assertEquals(0xFF0, fire.flags);
        assertEquals(fire, file.magicEffects.get("firedamage"));
        EsmMagicEffect water = file.magicEffectsByIndex[0];
        assertNotNull(water);
        assertEquals(0x11C8, water.flags);
        assertEquals("WaterBreathing", water.id);
        assertNull(file.magicEffects.get("bogus"));
        assertEquals(2, file.magicEffects.size());
    }

    @Test
    void mgefIconParsed() {
        EsmFile file = load(mgefRecordIcon(14, "FireDamage", "s\\Tx_S_fire_damage.tga"));
        assertNotNull(file.magicEffectsByIndex[14]);
        assertEquals("s\\Tx_S_fire_damage.tga", file.magicEffectsByIndex[14].icon);
    }

    @Test
    void spellParsesLinesFieldExact() {
        EsmFile file = load(testSpellRecord());
        EsmSpell spell = file.spells.get("test spell");
        assertNotNull(spell);
        assertEquals("Test Spell", spell.id);
        assertEquals("Test Spell", spell.name);
        assertEquals(0, spell.type);
        assertEquals(99, spell.storedCost);
        assertEquals(1, spell.flags);
        assertTrue(spell.autocalc());
        assertEquals(2, spell.effects.size());
        EsmEffect first = spell.effects.get(0);
        assertEquals(14, first.effectId);
        assertEquals(-1, first.skill);
        assertEquals(-1, first.attribute);
        assertEquals(2, first.range);
        assertEquals(0, first.area);
        assertEquals(10, first.duration);
        assertEquals(5, first.magnMin);
        assertEquals(15, first.magnMax);
        EsmEffect second = spell.effects.get(1);
        assertEquals(75, second.effectId);
        assertEquals(0, second.range);
        assertEquals(5, second.duration);
        assertEquals(10, second.magnMin);
        assertEquals(20, second.magnMax);
    }

    @Test
    void enchantmentParses() {
        ByteArrayOutputStream subs = new ByteArrayOutputStream();
        sub(subs, "NAME", str("Fire Ench"));
        sub(subs, "ENDT", ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0, 1).putInt(4, 20).putInt(8, 100).putInt(12, 1).array());
        byte[] line = enam(14, -1, -1, 2, 0, 10, 5, 15);
        subs.write(line, 0, line.length);
        EsmFile file = load(record("ENCH", subs.toByteArray()));
        EsmEnchantment enchantment = file.enchants.get("fire ench");
        assertNotNull(enchantment);
        assertEquals(1, enchantment.type);
        assertEquals(20, enchantment.cost);
        assertEquals(100, enchantment.charge);
        assertEquals(1, enchantment.flags);
        assertEquals(1, enchantment.effects.size());
        assertEquals(14, enchantment.effects.get(0).effectId);
        assertEquals(15, enchantment.effects.get(0).magnMax);
    }

    @Test
    void npcAndCreatureSpellsParseLowercaseInOrder() {
        ByteArrayOutputStream npcSubs = new ByteArrayOutputStream();
        sub(npcSubs, "NAME", str("Spell Tester"));
        sub(npcSubs, "NPCS", str("Fire Bite"));
        sub(npcSubs, "NPCS", str("Heal"));
        ByteArrayOutputStream creaSubs = new ByteArrayOutputStream();
        sub(creaSubs, "NAME", str("Spell Beast"));
        sub(creaSubs, "NPCS", str("Summon Scamp"));
        EsmFile file = load(
            record("NPC_", npcSubs.toByteArray()),
            record("CREA", creaSubs.toByteArray()));
        assertEquals(List.of("fire bite", "heal"), file.npcs.get("spell tester").spells);
        assertEquals(List.of("summon scamp"), file.creatures.get("spell beast").spells);
    }

    @Test
    void weaponEnchantIdAndPotionEnamForms() {
        ByteArrayOutputStream weapSubs = new ByteArrayOutputStream();
        sub(weapSubs, "NAME", str("ench blade"));
        sub(weapSubs, "FNAM", str("Ench Blade"));
        sub(weapSubs, "ENAM", str("fire ench"));
        ByteArrayOutputStream alchSubs = new ByteArrayOutputStream();
        sub(alchSubs, "NAME", str("potion test"));
        sub(alchSubs, "FNAM", str("Potion Test"));
        byte[] line = enam(75, -1, -1, 0, 0, 5, 10, 20);
        alchSubs.write(line, 0, line.length);
        EsmFile file = load(
            record("WEAP", weapSubs.toByteArray()),
            record("ALCH", alchSubs.toByteArray()));
        EsmObject blade = file.objects.get("ench blade");
        assertNotNull(blade);
        assertEquals("fire ench", blade.enchantId);
        assertTrue(blade.effects.isEmpty());
        EsmObject potion = file.objects.get("potion test");
        assertNotNull(potion);
        assertEquals(1, potion.effects.size());
        assertEquals("", potion.enchantId);
    }

    @Test
    void spellDumpPrintsHeaderRowsAndNotFound() {
        EsmFile file = load(
            mgefRecord(14, "FireDamage", 2, 3.0f, 0, 1.5f),
            mgefRecord(75, "RestoreHealth", 5, 5.0f, 0, 1.0f),
            spellRecord("Test Spell", "Test Spell", 0, 99, 1,
                enam(14, -1, -1, 2, 0, 10, 5, 15),
                enam(75, -1, -1, 0, 0, 5, 10, 20),
                enam(200, -1, -1, 1, 0, 3, 1, 2)));
        String dump = DebugCli.spellDump(file, "test spell");
        assertTrue(dump.contains("spell Test Spell"), dump);
        assertTrue(dump.contains("name=\"Test Spell\""), dump);
        assertTrue(dump.contains("type=0"), dump);
        assertTrue(dump.contains("cost=99"), dump);
        assertTrue(dump.contains("flags=1"), dump);
        assertTrue(dump.contains("autocalc=1"), dump);
        assertTrue(dump.contains("computed=41"), dump);
        assertTrue(dump.contains("effect=14 FireDamage"), dump);
        assertTrue(dump.contains("school=Destruction"), dump);
        assertTrue(dump.contains("range=target"), dump);
        assertTrue(dump.contains("magn=5-15"), dump);
        assertTrue(dump.contains("effect=75 RestoreHealth"), dump);
        assertTrue(dump.contains("school=Restoration"), dump);
        assertTrue(dump.contains("range=self"), dump);
        assertTrue(dump.contains("magn=10-20"), dump);
        assertTrue(dump.contains("effect=200 ?"), dump);
        assertTrue(DebugCli.spellDump(file, "nope").contains("spell not found"));
    }
}
