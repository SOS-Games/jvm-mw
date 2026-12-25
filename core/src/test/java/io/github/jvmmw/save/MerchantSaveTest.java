package io.github.jvmmw.save;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MerchantRestockRules;
import io.github.jvmmw.esm.MerchantStoreRules;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Save v17 merchant tail: per-merchant gold pool, last-restock
 * time, and stock (including negative restocking stacks and
 * sold-out zero markers) round-trip; v16 bodies load with no
 * merchants. Upstream anchors: creaturestats.cpp:514-515,:569,:574
 * @ f4bec41 (GOLD/TIME) over containerstore.cpp:1046-1063,
 * :1065-1125 @ f4bec41 (inventory writeState/readState).
 */
class MerchantSaveTest {

    private static SaveFormat.Header header(String description) {
        return SaveFormat.Header.builder()
                .description(description)
                .playerName("Test Hero")
                .playerLevel(3)
                .playerClassName("Adventurer")
                .currentDay(2)
                .currentHealth(80f)
                .maximumHealth(100f)
                .timePlayedSeconds(60.0)
                .contentFiles(List.of("Morrowind.esm"))
                .build();
    }

    private static EsmObject obj(String id, String rec) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = rec;
        return obj;
    }

    private static Map<String, EsmObject> objects() {
        return Map.of(
                "iron_sword", obj("iron_sword", "WEAP"),
                "steel_mace", obj("steel_mace", "WEAP"),
                "misc_soulgem", obj("misc_soulgem", "MISC"),
                "bread", obj("bread", "INGR"));
    }

    private static ItemUnit entry(ContainerStore store, String recordId) {
        for (ItemUnit entry : store.entries()) {
            if (recordId.equals(entry.recordId)) {
                return entry;
            }
        }
        return null;
    }

    private static MerchantSection.MerchantState roundTripped(MerchantSection.MerchantState state)
            throws IOException {
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Merchants"))
                .merchants(List.of(state))
                .build();
        SaveSnapshot loaded = SaveFormat.deserialize(SaveFormat.serialize(snapshot));
        assertEquals(1, loaded.merchants().size());
        return loaded.merchants().get(0);
    }

    @Test
    void merchantTailRoundTripsSortedAndByteStable() throws IOException {
        MerchantSection.MerchantState bram = new MerchantSection.MerchantState(
                "bram", 450, 123.5,
                List.of(new InventoryStateCodec.ItemRecord("iron_sword", 3, 40, 0f, 0.25f,
                                12.5f, "", "", "", -2, "", new ItemRefNum(9, 2)),
                        new InventoryStateCodec.ItemRecord("misc_soulgem", 2, -1, 0f, 0f,
                                -1f, "scamp", "", "", -2, "", ItemRefNum.UNSET)));
        MerchantSection.MerchantState sedara = new MerchantSection.MerchantState(
                "sedara", 0, Double.NEGATIVE_INFINITY, List.of());
        // Input deliberately unsorted: the tail writes sorted by id.
        SaveSnapshot snapshot = SaveSnapshot.builder(header("Sorted"))
                .merchants(List.of(sedara, bram))
                .build();
        byte[] bytes = SaveFormat.serialize(snapshot);
        assertEquals(17, SaveFormat.CURRENT_FORMAT_VERSION);
        assertEquals(17, bytes[7]);
        SaveSnapshot loaded = SaveFormat.deserialize(bytes);
        assertEquals(List.of(bram, sedara), loaded.merchants());
        assertTrue(Arrays.equals(bytes, SaveFormat.serialize(loaded)));
    }

    @Test
    void noMerchantsReadsEmpty() throws IOException {
        SaveSnapshot loaded = SaveFormat.deserialize(
                SaveFormat.serialize(SaveSnapshot.headerOnly(header("Alone"))));
        assertEquals(List.of(), loaded.merchants());
    }

    @Test
    void negativeRestockingStackSurvives() throws IOException {
        // containeritemmodel.cpp:134-141 @ f4bec41: a negative count
        // is restocking supply; the save must keep the sign.
        ContainerStore store = new ContainerStore();
        store.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), -5));
        store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 100));
        MerchantSection.MerchantState captured = MerchantSection.capture("bram", store, 50.0);
        assertEquals(-5, captured.stock().get(0).count());

        MerchantSection.MerchantState loaded = roundTripped(captured);
        assertEquals(-5, loaded.stock().get(0).count());
        ContainerStore restored = MerchantSection.toStore(loaded, objects()::get, id -> false);
        ItemUnit sword = entry(restored, "iron_sword");
        assertEquals(-5, sword.getCount(false));
        assertTrue(MerchantStoreRules.isRestocking(sword));
        assertEquals(5, MerchantStoreRules.availableCount(sword));
        assertEquals(100, MerchantStoreRules.goldAmount(restored));
    }

    @Test
    void soldOutFiniteStaysSoldOutOverTemplateSeed() throws IOException {
        // Upstream writeState drops count-0 entries
        // (containerstore.cpp:148-149 @ f4bec41) because actors keep
        // their stores; Java reseeds from the ESM template, so the
        // zero entry must persist as the sold-out marker.
        ContainerStore store = new ContainerStore();
        store.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), 0));
        store.appendLoadedEntry(new ItemUnit("steel_mace", obj("steel_mace", "WEAP"), 2));
        store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 75));
        MerchantSection.MerchantState captured = MerchantSection.capture("bram", store, 10.0);
        assertEquals(2, captured.stock().size());
        assertEquals(0, captured.stock().get(0).count());

        MerchantSection.MerchantState loaded = roundTripped(captured);
        // A fresh template seed (sword x3, mace x1) must not resurrect.
        ContainerStore templateSeeded = new ContainerStore();
        templateSeeded.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), 3));
        templateSeeded.appendLoadedEntry(new ItemUnit("steel_mace", obj("steel_mace", "WEAP"), 1));
        MerchantSection.applyTo(loaded, templateSeeded, objects()::get, id -> false);
        assertNull(templateSeeded.search("iron_sword"));
        assertTrue(templateSeeded.entries().stream()
                .filter(e -> "iron_sword".equals(e.recordId))
                .allMatch(e -> e.getCount(false) == 0));
        // search skips the zeroed template entries and lands on the
        // saved mace stack (count 2, not the template's 1).
        assertEquals(2, templateSeeded.search("steel_mace").getCount(false));
        assertEquals(75, MerchantStoreRules.goldAmount(templateSeeded));

        ContainerStore fresh = MerchantSection.toStore(loaded, objects()::get, id -> false);
        assertNull(fresh.search("iron_sword"));
        assertEquals(2, entry(fresh, "steel_mace").getCount(false));
    }

    @Test
    void goldPoolAndRestockTimeSurvive() throws IOException {
        // creaturestats.cpp:514-515 @ f4bec41: gold pool and trade
        // time persist beside (not inside) the inventory.
        ContainerStore store = new ContainerStore();
        store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 300));
        store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 150));
        store.appendLoadedEntry(new ItemUnit("bread", obj("bread", "INGR"), 4));
        MerchantSection.MerchantState captured = MerchantSection.capture("sedara", store, 200.25);
        assertEquals(450, captured.goldPool());
        assertEquals(List.of("bread"), captured.stock().stream()
                .map(InventoryStateCodec.ItemRecord::recordId).toList());

        MerchantSection.MerchantState loaded = roundTripped(captured);
        assertEquals(450, loaded.goldPool());
        assertEquals(200.25, loaded.lastRestockHours(), 1e-9);
        ContainerStore restored = MerchantSection.toStore(loaded, objects()::get, id -> false);
        assertEquals(450, MerchantStoreRules.goldAmount(restored));
        // dialogue.cpp:528-535 @ f4bec41 continuity: not due at
        // +23h, due at the restored last-restock + 24h delay.
        assertFalse(MerchantStoreRules.goldRestockDue(223.25, loaded.lastRestockHours(), 24.0));
        assertTrue(MerchantStoreRules.goldRestockDue(224.25, loaded.lastRestockHours(), 24.0));
        MerchantStoreRules.RestockDecision decision = MerchantRestockRules
                .applyDialogueOpenRestock(restored, 500, 210.0, loaded.lastRestockHours(), 24.0);
        assertFalse(decision.restocked());
        assertEquals(450, decision.goldAfter());
    }

    @Test
    void conditionChargesSoulAndRefNumSurvive() throws IOException {
        // containerstore.cpp:1046-1063 @ f4bec41 writeState fields,
        // as carried by InventoryStateCodec.ItemRecord.
        ContainerStore store = new ContainerStore();
        ItemUnit sword = new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), 1);
        sword.chargeInt = 17;              // condition (ItemUnit.condition)
        sword.chargeIntRemainder = -0.25f;
        sword.enchantmentCharge = 33.5f;
        sword.refNum = new ItemRefNum(9, 2);
        store.appendLoadedEntry(sword);
        ItemUnit gem = new ItemUnit("misc_soulgem", obj("misc_soulgem", "MISC"), 2);
        gem.setSoul("scamp");
        gem.setOwner("npc1");
        gem.setFaction("fighters");
        gem.factionRank = 2;
        gem.globalVariable = "rentvar";
        store.appendLoadedEntry(gem);

        MerchantSection.MerchantState loaded = roundTripped(
                MerchantSection.capture("bram", store, 0.0));
        ContainerStore restored = MerchantSection.toStore(loaded, objects()::get,
                soul -> soul.equals("scamp"));
        ItemUnit swordBack = entry(restored, "iron_sword");
        assertEquals(17, swordBack.chargeInt);
        assertEquals(-0.25f, swordBack.chargeIntRemainder, 0.0001f);
        assertEquals(33.5f, swordBack.enchantmentCharge, 0.0001f);
        assertEquals(new ItemRefNum(9, 2), swordBack.refNum);
        ItemUnit gemBack = entry(restored, "misc_soulgem");
        assertEquals("scamp", gemBack.getSoul());
        assertEquals("npc1", gemBack.getOwner());
        assertEquals("fighters", gemBack.getFaction());
        assertEquals(2, gemBack.factionRank);
        assertEquals("rentvar", gemBack.globalVariable);
        assertEquals(2, gemBack.getCount(false));
    }

    @Test
    void captureAllMergesSortsAndDefaults() {
        ContainerStore sedaraStore = new ContainerStore();
        sedaraStore.appendLoadedEntry(new ItemUnit("bread", obj("bread", "INGR"), 4));
        sedaraStore.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 10));
        List<MerchantSection.MerchantState> merchants = MerchantSection.captureAll(
                Map.of("sedara", sedaraStore),
                Map.of("bram", 10.0, "sedara", 20.0));
        assertEquals(List.of("bram", "sedara"), merchants.stream()
                .map(MerchantSection.MerchantState::merchantId).toList());
        // bram is restock-known only: gold/stock defaults, time kept.
        assertEquals(0, merchants.get(0).goldPool());
        assertTrue(merchants.get(0).stock().isEmpty());
        assertEquals(10.0, merchants.get(0).lastRestockHours(), 1e-9);
        assertEquals(10, merchants.get(1).goldPool());
        assertEquals(20.0, merchants.get(1).lastRestockHours(), 1e-9);
        assertEquals(List.of(), MerchantSection.captureAll(null, null));
    }

    @Test
    void v16BodyLoadsWithEmptyMerchants() throws IOException {
        // Prefix property: a v17 body re-labelled v16 reads every
        // section through v16 and leaves the merchant tail unread.
        MerchantSection.MerchantState state = MerchantSection.capture("bram",
                new ContainerStore(), 5.0);
        byte[] v17 = SaveFormat.serialize(SaveSnapshot.builder(header("Old"))
                .merchants(List.of(state)).build());
        byte[] v16 = Arrays.copyOf(v17, v17.length);
        v16[7] = 16;
        SaveSnapshot loaded = SaveFormat.deserialize(v16);
        assertEquals(List.of(), loaded.merchants());
        assertEquals("Old", loaded.header().description());
    }

    @Test
    void truncatedMerchantTailThrows() throws IOException {
        ContainerStore store = new ContainerStore();
        store.appendLoadedEntry(new ItemUnit("bread", obj("bread", "INGR"), 1));
        byte[] bytes = SaveFormat.serialize(SaveSnapshot.builder(header("Truncated"))
                .merchants(List.of(MerchantSection.capture("bram", store, 5.0))).build());
        byte[] truncated = Arrays.copyOf(bytes, bytes.length - 1);
        assertThrows(IOException.class, () -> SaveFormat.deserialize(truncated));
    }
}
