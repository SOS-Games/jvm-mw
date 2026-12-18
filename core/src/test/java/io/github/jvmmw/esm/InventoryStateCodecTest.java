package io.github.jvmmw.esm;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.jvmmw.esm.InventoryStateCodec.InventoryData;
import io.github.jvmmw.esm.InventoryStateCodec.ItemRecord;

/** InventoryStateCodec round-trips, unknown-record drops, dead-soul clearing, selected index. */
class InventoryStateCodecTest {
    private static EsmObject object(String id, String rec) {
        EsmObject obj = new EsmObject();
        obj.id = id.toLowerCase();
        obj.rec = rec;
        return obj;
    }

    private static Function<String, EsmObject> resolver(Map<String, EsmObject> objects) {
        return objects::get;
    }

    @Test
    void roundTripPreservesUnitState() {
        EsmObject swordObj = object("iron_sword", "WEAP");
        swordObj.weaponType = 1;
        swordObj.weaponHealth = 100;
        EsmObject potionObj = object("potion_a", "ALCH");

        ContainerStore store = new ContainerStore();
        ItemUnit sword = store.addNewStack(new ItemUnit("iron_sword", swordObj, 1), 1);
        sword.setCharge(37);
        sword.setChargeIntRemainder(-0.5f);
        sword.setEnchantmentCharge(12.5f);
        sword.setSoul("scamp");
        sword.setOwner("npc1");
        sword.setFaction("fighters");
        sword.setFactionRank(2);
        sword.globalVariable = "rentvar";
        sword.setRefNum(new ItemRefNum(9, 2));
        ItemUnit potion = store.addNewStack(new ItemUnit("potion_a", potionObj, 3), 3);
        potion.setCount(0); // zero-count entries are skipped on write
        store.setSelectedEnchantItem(sword);

        InventoryData data = InventoryStateCodec.writeState(store);
        assertEquals(1, data.items().size());
        // The sword is the first written (index 0) and equipable (WEAP): the selection records 0.
        assertEquals(0, data.selectedEnchantItem());

        ContainerStore loaded = InventoryStateCodec.readState(data,
            resolver(Map.of("iron_sword", swordObj, "potion_a", potionObj)),
            soul -> soul.equals("scamp"));
        assertEquals(1, loaded.entries().size());
        ItemUnit loadedSword = loaded.entries().get(0);
        assertNotSame(sword, loadedSword);
        assertEquals("iron_sword", loadedSword.recordId);
        assertEquals(1, loadedSword.getCount(false));
        assertEquals(37, loadedSword.chargeInt);
        assertEquals(-0.5f, loadedSword.chargeIntRemainder, 0.0001f);
        assertEquals(12.5f, loadedSword.enchantmentCharge, 0.0001f);
        assertEquals("scamp", loadedSword.getSoul());
        assertEquals("npc1", loadedSword.getOwner());
        assertEquals("fighters", loadedSword.getFaction());
        assertEquals(2, loadedSword.factionRank);
        assertEquals("rentvar", loadedSword.globalVariable);
        assertEquals(new ItemRefNum(9, 2), loadedSword.refNum);
        assertSame(loadedSword, loaded.getSelectedEnchantItem());
    }

    private static ItemRecord record(String recordId, int count) {
        return new ItemRecord(recordId, count, -1, 0f, 0f, -1f, "", "", "", -2, "", ItemRefNum.UNSET);
    }

    @Test
    void unknownRecordDroppedAndSelectionLost() {
        EsmObject swordObj = object("iron_sword", "WEAP");
        // Input order: [gone(item 0), iron_sword(item 1)]; selection index 0 names the dropped record.
        InventoryData data = new InventoryData(
            List.of(record("gone_item", 1), record("iron_sword", 1)), 0);
        ContainerStore loaded = InventoryStateCodec.readState(data,
            resolver(Map.of("iron_sword", swordObj)), soul -> true);
        assertEquals(1, loaded.entries().size());
        assertEquals("iron_sword", loaded.entries().get(0).recordId);
        // readEquipmentState(end, 0) leaves the selection empty.
        assertNull(loaded.getSelectedEnchantItem());

        // With the selection on the surviving record (input index 1), it restores.
        InventoryData selected = new InventoryData(
            List.of(record("gone_item", 1), record("iron_sword", 1)), 1);
        ContainerStore loadedSelected = InventoryStateCodec.readState(selected,
            resolver(Map.of("iron_sword", swordObj)), soul -> true);
        assertSame(loadedSelected.entries().get(0), loadedSelected.getSelectedEnchantItem());
    }

    @Test
    void deadSoulClearedKnownSoulKept() {
        EsmObject gemObj = object("misc_soulgem", "MISC");
        ItemRecord deadSoul = new ItemRecord("misc_soulgem", 1, -1, 0f, 0f, -1f,
            "deadscamp", "", "", -2, "", ItemRefNum.UNSET);
        ItemRecord liveSoul = new ItemRecord("misc_soulgem", 1, -1, 0f, 0f, -1f,
            "scamp", "", "", -2, "", ItemRefNum.UNSET);
        ContainerStore loaded = InventoryStateCodec.readState(
            new InventoryData(List.of(deadSoul, liveSoul), null),
            resolver(Map.of("misc_soulgem", gemObj)),
            soul -> soul.equals("scamp"));
        // Loaded entries append without stacking: both gems survive as separate entries.
        assertEquals(2, loaded.entries().size());
        assertEquals("", loaded.entries().get(0).getSoul());
        assertEquals("scamp", loaded.entries().get(1).getSoul());
    }

    @Test
    void nonEquipableSelectionNotRecorded() {
        EsmObject potionObj = object("potion_a", "ALCH");
        ContainerStore store = new ContainerStore();
        ItemUnit potion = store.addNewStack(new ItemUnit("potion_a", potionObj, 1), 1);
        store.setSelectedEnchantItem(potion);
        // ALCH is not in writeState's equipable set, so no selection is recorded.
        InventoryData data = InventoryStateCodec.writeState(store);
        assertEquals(1, data.items().size());
        assertNull(data.selectedEnchantItem());
    }

    @Test
    void negativeCountRoundTrips() {
        EsmObject miscObj = object("misc_item", "MISC");
        InventoryData data = new InventoryData(List.of(record("misc_item", -3)), null);
        ContainerStore loaded = InventoryStateCodec.readState(data,
            resolver(Map.of("misc_item", miscObj)), soul -> true);
        ItemUnit entry = loaded.entries().get(0);
        assertEquals(-3, entry.getCount(false));
        // count(id) reads the magnitude back: |-3| = 3.
        assertEquals(3, loaded.count("misc_item"));
    }
}
