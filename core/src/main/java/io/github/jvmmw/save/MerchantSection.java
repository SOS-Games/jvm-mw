/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.save;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.InventoryStateCodec;
import io.github.jvmmw.esm.ItemRefNum;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.MerchantStoreRules;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Save v17 tail: per-merchant trade state. Upstream persists the
 * gold pool and last-restock timestamp on the actor's creature
 * stats ({@code mGoldPool}/{@code mTradeTime} write,
 * mwmechanics/creaturestats.cpp:514-515 @ f4bec41; read
 * :569,:574; ESM3 GOLD/TIME arms, components/esm3/creaturestats.cpp:
 * 193-197 @ f4bec41) and the actor inventory through the container
 * store ({@code writeState}/{@code readState},
 * mwworld/containerstore.cpp:1046-1063,:1065-1125 @ f4bec41; the
 * per-entry fields are {@link InventoryStateCodec.ItemRecord}).
 * Java holds merchant gold as {@code gold_001} entries instead of
 * a stats scalar ({@link MerchantStoreRules} class doc), so this
 * tail stores the pool as one signed int — the
 * {@link MerchantStoreRules#goldAmount} sum — and keeps
 * {@code gold_001} entries out of the stock list. The restock
 * timestamp rides as in-game hours (double), the unit the Java
 * restock clock already uses ({@link MerchantStoreRules}:
 * timestamp differences in hours, dialogue.cpp:528-535 @ f4bec41);
 * a merchant that never rested reads {@code -Infinity}, the
 * integrator's absent-key default.
 *
 * <p>Stock entries keep store order and every item-unit field the
 * player inventory codec carries: signed count (negative marks a
 * restocking stack, containeritemmodel.cpp:134-141 @ f4bec41),
 * condition charge, both charges, enchantment charge, soul, owner,
 * faction/rank, global variable, and refnum. One disclosed
 * deviation from upstream {@code storeStates}
 * (containerstore.cpp:148-149 @ f4bec41 drops count-0 entries at
 * write): zero-count entries are kept here. Upstream actors keep
 * their stores in place across a load, but Java reseeds merchant
 * stores from ESM templates, so a dropped sold-out entry would
 * resurrect its template count; the zero entry is the sold-out
 * marker. Merchants sort by id for deterministic bytes.
 */
public final class MerchantSection {

    // Mirror SaveFormat caps (same wire limits as the other sections).
    private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;
    private static final int MAX_COUNT = 1_000_000;

    private MerchantSection() {
    }

    /**
     * One merchant: lowercase NPC id, signed gold pool, last-restock
     * time in game hours, and the stock entries ({@code gold_001}
     * excluded; zero-count sold-out markers included).
     */
    public record MerchantState(String merchantId, int goldPool, double lastRestockHours,
                                List<InventoryStateCodec.ItemRecord> stock) {
        public MerchantState {
            merchantId = merchantId == null ? "" : merchantId.toLowerCase(Locale.ROOT);
            stock = stock == null ? List.of() : List.copyOf(stock);
        }
    }

    /**
     * Captures one merchant from its live store. A null store reads
     * gold 0 with empty stock; a null restock reading reads the
     * never-rested sentinel ({@code -Infinity}).
     */
    // OpenMW creaturestats.cpp:514-515 @ f4bec41 (trade time + gold
    // pool) and containerstore.cpp:1046-1063 @ f4bec41 (inventory).
    public static MerchantState capture(String merchantId, ContainerStore store,
                                        Double lastRestockHours) {
        List<InventoryStateCodec.ItemRecord> stock = new ArrayList<>();
        if (store != null) {
            for (ItemUnit entry : store.entries()) {
                if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                    continue;
                }
                stock.add(toRecord(entry));
            }
        }
        return new MerchantState(merchantId, MerchantStoreRules.goldAmount(store),
                lastRestockHours == null ? Double.NEGATIVE_INFINITY : lastRestockHours, stock);
    }

    /**
     * Captures every merchant known to either map, sorted by id.
     * Keys are read lowercased (the integrator's merchant maps are
     * lowercase-keyed); an id present in only one map still gets a
     * record, with the missing half at its capture default.
     */
    public static List<MerchantState> captureAll(Map<String, ContainerStore> storesById,
                                                 Map<String, Double> lastRestockById) {
        TreeSet<String> ids = new TreeSet<>();
        if (storesById != null) {
            for (String key : storesById.keySet()) {
                if (key != null && !key.isBlank()) {
                    ids.add(key.toLowerCase(Locale.ROOT));
                }
            }
        }
        if (lastRestockById != null) {
            for (String key : lastRestockById.keySet()) {
                if (key != null && !key.isBlank()) {
                    ids.add(key.toLowerCase(Locale.ROOT));
                }
            }
        }
        List<MerchantState> merchants = new ArrayList<>(ids.size());
        for (String id : ids) {
            merchants.add(capture(id,
                    storesById == null ? null : storesById.get(id),
                    lastRestockById == null ? null : lastRestockById.get(id)));
        }
        return merchants;
    }

    /**
     * Rebuilds a fresh store from saved state (unknown ids drop and
     * orphan souls clear, exactly as the player inventory load:
     * containerstore.cpp:1116-1119 and livecellref.cpp:96-101
     * @ f4bec41). The fresh store is a plain container store; prefer
     * {@link #applyTo} when the integrator already holds the seeded
     * store it wants to overwrite.
     */
    public static ContainerStore toStore(MerchantState state,
                                         Function<String, EsmObject> resolve,
                                         Predicate<String> creatureExists) {
        Objects.requireNonNull(state, "state");
        ContainerStore store = InventoryStateCodec.readState(
                new InventoryStateCodec.InventoryData(state.stock(), null),
                resolve, creatureExists);
        writeGold(store, state.goldPool());
        return store;
    }

    /**
     * Overwrites a live or seeded store with saved state: existing
     * entries zero out (the retained-zero shape upstream keeps in
     * memory), saved stock appends without stacking, and the gold
     * pool lands on the gold entries. Merchant stores need no
     * selected enchant item, so none is restored.
     */
    // OpenMW containerstore.cpp:1065-1068 @ f4bec41 (readState
    // clears first) and MerchantStoreRules restock write shape.
    public static void applyTo(MerchantState state, ContainerStore target,
                               Function<String, EsmObject> resolve,
                               Predicate<String> creatureExists) {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(target, "target");
        target.clear();
        InventoryStateCodec.readStateInto(
                new InventoryStateCodec.InventoryData(state.stock(), null),
                resolve, creatureExists, target);
        writeGold(target, state.goldPool());
    }

    /**
     * Spawn-time decision: overwrite a freshly template-seeded store
     * with saved merchant state when one exists, else leave the seed
     * untouched. Returns true when restored state won.
     *
     * <p>Upstream never reseeds a live actor: the template fill runs
     * once inside {@code ensureCustomData} behind the null-custom-data
     * guard ({@code Npc::ensureCustomData}, mwclass/npc.cpp:317-320
     * and the fill at :420 @ f4bec41), a save load builds the custom
     * data <em>without</em> filling from ESM records and reads state
     * over it ({@code Npc::readAdditionalState}, npc.cpp:1268-1289
     * @ f4bec41), and cell unload only drops physics/rendering while
     * the world-owned cell store keeps every ref's data
     * ({@code Scene::unloadCell}, mwworld/scene.cpp:363-424
     * @ f4bec41; {@code CellStore::load} is a no-op once loaded,
     * mwworld/cellstore.cpp:721-732 @ f4bec41). Java rebuilds the
     * mannequin per cell entry, so this helper is the retained-store
     * emulation at spawn: restored stock (negative restocking
     * stacks, sold-out zeros, gold pool) beats the template fill.
     */
    public static boolean seedOrRestore(ContainerStore target, MerchantState restored,
                                        Function<String, EsmObject> resolve,
                                        Predicate<String> creatureExists) {
        Objects.requireNonNull(target, "target");
        if (restored == null) {
            return false;
        }
        applyTo(restored, target, resolve, creatureExists);
        return true;
    }

    // Same write shape as MerchantStoreRules.restockGold
    // (MerchantStoreRules.java:207-218): the pool lands on the
    // first gold entry, any others zero, else a pile appends.
    private static void writeGold(ContainerStore store, int goldPool) {
        List<ItemUnit> goldEntries = new ArrayList<>();
        for (ItemUnit entry : store.entries()) {
            if (ContainerStore.GOLD_ID.equals(entry.recordId)) {
                goldEntries.add(entry);
            }
        }
        if (!goldEntries.isEmpty()) {
            goldEntries.get(0).setCount(goldPool);
            for (int i = 1; i < goldEntries.size(); i++) {
                goldEntries.get(i).setCount(0);
            }
        } else if (goldPool != 0) {
            store.appendLoadedEntry(new ItemUnit(ContainerStore.GOLD_ID, null, goldPool));
        }
    }

    // Field copy mirroring InventoryStateCodec.toRecord (the
    // containerstore.cpp:1046-1063 @ f4bec41 writeState fields),
    // but keeping count-0 entries (see class doc).
    private static InventoryStateCodec.ItemRecord toRecord(ItemUnit entry) {
        return new InventoryStateCodec.ItemRecord(
                entry.recordId,
                entry.getCount(false),
                entry.chargeInt,
                entry.chargeFloat,
                entry.chargeIntRemainder,
                entry.enchantmentCharge,
                entry.soul,
                entry.owner,
                entry.faction,
                entry.factionRank,
                entry.globalVariable,
                entry.refNum);
    }

    /**
     * Writes merchant count, then per merchant (sorted by id):
     * merchant id, gold pool, last-restock hours, stock count, and
     * per stock entry the player-inventory field order (record id,
     * signed count, charge int/float/remainder, enchantment
     * charge, soul, owner, faction, faction rank, global variable,
     * refnum index/content file; cf. containerstore.cpp:1046-1063
     * @ f4bec41 through {@link InventoryStateCodec.ItemRecord}).
     */
    public static void write(DataOutput out, List<MerchantState> merchants) throws IOException {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(merchants, "merchants");
        List<MerchantState> sorted = new ArrayList<>(merchants);
        sorted.sort(Comparator.comparing(MerchantState::merchantId));
        out.writeInt(sorted.size());
        for (MerchantState merchant : sorted) {
            writeString(out, merchant.merchantId());
            out.writeInt(merchant.goldPool());
            out.writeDouble(merchant.lastRestockHours());
            List<InventoryStateCodec.ItemRecord> stock = merchant.stock();
            out.writeInt(stock.size());
            for (InventoryStateCodec.ItemRecord record : stock) {
                writeString(out, record.recordId());
                out.writeInt(record.count());
                out.writeInt(record.chargeInt());
                out.writeFloat(record.chargeFloat());
                out.writeFloat(record.chargeIntRemainder());
                out.writeFloat(record.enchantmentCharge());
                writeString(out, record.soul());
                writeString(out, record.owner());
                writeString(out, record.faction());
                out.writeInt(record.factionRank());
                writeString(out, record.globalVariable());
                ItemRefNum refNum = record.refNum() == null ? ItemRefNum.UNSET : record.refNum();
                out.writeInt(refNum.index);
                out.writeInt(refNum.contentFile);
            }
        }
    }

    /** Reads the v17 merchant tail written by {@link #write}. */
    public static List<MerchantState> read(DataInput in) throws IOException {
        Objects.requireNonNull(in, "in");
        int merchantCount = readCount(in, "merchants");
        List<MerchantState> merchants = new ArrayList<>(merchantCount);
        for (int i = 0; i < merchantCount; i++) {
            String merchantId = readString(in);
            int goldPool = in.readInt();
            double lastRestockHours = in.readDouble();
            int stockCount = readCount(in, "merchant stock entries");
            List<InventoryStateCodec.ItemRecord> stock = new ArrayList<>(stockCount);
            for (int j = 0; j < stockCount; j++) {
                stock.add(new InventoryStateCodec.ItemRecord(
                        readString(in), in.readInt(), in.readInt(), in.readFloat(),
                        in.readFloat(), in.readFloat(), readString(in), readString(in),
                        readString(in), in.readInt(), readString(in),
                        new ItemRefNum(in.readInt(), in.readInt())));
            }
            merchants.add(new MerchantState(merchantId, goldPool, lastRestockHours, stock));
        }
        return merchants;
    }

    private static int readCount(DataInput in, String what) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_COUNT) {
            throw new SaveFormat.CorruptSaveException("Implausible " + what + " count " + count);
        }
        return count;
    }

    // Byte-identical to SaveFormat.writeString (int32 UTF-8 byte
    // length + bytes), as in DialogueStateSection.
    private static void writeString(DataOutput out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    // Byte-identical to SaveFormat.readString (length cap 16 MiB).
    private static String readString(DataInput in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) {
            throw new SaveFormat.CorruptSaveException("Implausible string length " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
