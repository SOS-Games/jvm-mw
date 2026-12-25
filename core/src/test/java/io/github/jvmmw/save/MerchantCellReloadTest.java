package io.github.jvmmw.save;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MerchantStoreRules;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cell-reload seam: a respawned merchant actor must reopen with its
 * retained (traded/saved) stock, not the ESM template fill. Upstream
 * keeps the actor inventory store in place across cell unload/reload
 * ({@code Scene::unloadCell} drops physics/rendering only,
 * mwworld/scene.cpp:363-424 @ f4bec41; {@code CellStore::load} no-ops
 * once loaded, cellstore.cpp:721-732 @ f4bec41; the fill runs once in
 * {@code Npc::ensureCustomData}, mwclass/npc.cpp:317-320,:420
 * @ f4bec41), so {@link MerchantSection#seedOrRestore} is the Java
 * spawn-time emulation. A reload here is simulated as: capture the
 * traded store, build a fresh template-seeded store, seed-or-restore.
 */
class MerchantCellReloadTest {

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

    /** Fresh ESM template fill, as spawn seeding builds it. */
    private static ContainerStore templateSeeded() {
        ContainerStore store = new ContainerStore();
        store.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), 3));
        store.appendLoadedEntry(new ItemUnit("steel_mace", obj("steel_mace", "WEAP"), 1));
        store.appendLoadedEntry(new ItemUnit("bread", obj("bread", "INGR"), 1));
        store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 500));
        return store;
    }

    @Test
    void restoreOverTemplateWinsOnRespawn() {
        // Traded state: swords sold out, maces restocked by trade to
        // 2, gold pool drawn down to 75.
        ContainerStore traded = new ContainerStore();
        traded.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), 0));
        traded.appendLoadedEntry(new ItemUnit("steel_mace", obj("steel_mace", "WEAP"), 2));
        traded.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 75));
        MerchantSection.MerchantState saved = MerchantSection.capture("bram", traded, 10.0);

        ContainerStore respawned = templateSeeded();
        boolean restored = MerchantSection.seedOrRestore(respawned, saved,
                objects()::get, id -> false);
        assertTrue(restored);
        // Sold-out swords stay sold out; template count 3 must not return.
        assertNull(respawned.search("iron_sword"));
        assertTrue(respawned.entries().stream()
                .filter(e -> "iron_sword".equals(e.recordId))
                .allMatch(e -> e.getCount(false) == 0));
        assertEquals(2, respawned.search("steel_mace").getCount(false));
        assertEquals(75, MerchantStoreRules.goldAmount(respawned));
    }

    @Test
    void noRestoredStateKeepsTemplateSeed() {
        ContainerStore respawned = templateSeeded();
        assertFalse(MerchantSection.seedOrRestore(respawned, null,
                objects()::get, id -> false));
        assertEquals(3, entry(respawned, "iron_sword").getCount(false));
        assertEquals(1, entry(respawned, "steel_mace").getCount(false));
        assertEquals(500, MerchantStoreRules.goldAmount(respawned));
    }

    @Test
    void negativeStackAndGoldSurviveSimulatedReload() {
        // Restocking (negative) sword stack plus a drawn gold pool:
        // both must ride capture -> respawn -> capture -> respawn.
        ContainerStore traded = new ContainerStore();
        traded.appendLoadedEntry(new ItemUnit("iron_sword", obj("iron_sword", "WEAP"), -5));
        traded.appendLoadedEntry(new ItemUnit("bread", obj("bread", "INGR"), 4));
        traded.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, 100));
        MerchantSection.MerchantState saved = MerchantSection.capture("bram", traded, 50.0);

        ContainerStore firstReload = templateSeeded();
        assertTrue(MerchantSection.seedOrRestore(firstReload, saved,
                objects()::get, id -> false));
        // applyTo zeroes the template entries in place (ContainerStore
        // clear semantics) and appends the restored ones behind them,
        // so read through search(), which skips zero counts.
        ItemUnit sword = firstReload.search("iron_sword");
        assertEquals(-5, sword.getCount(false));
        assertTrue(MerchantStoreRules.isRestocking(sword));
        assertEquals(5, MerchantStoreRules.availableCount(sword));
        assertEquals(4, firstReload.search("bread").getCount(false));
        assertEquals(100, MerchantStoreRules.goldAmount(firstReload));

        // Second cell exit/re-entry: recapture the live store and
        // respawn again; the negative stack and pool still hold.
        MerchantSection.MerchantState recaptured =
                MerchantSection.capture("bram", firstReload, saved.lastRestockHours());
        ContainerStore secondReload = templateSeeded();
        assertTrue(MerchantSection.seedOrRestore(secondReload, recaptured,
                objects()::get, id -> false));
        assertEquals(-5, secondReload.search("iron_sword").getCount(false));
        assertEquals(100, MerchantStoreRules.goldAmount(secondReload));
        assertEquals(50.0, recaptured.lastRestockHours(), 1e-9);
    }
}
