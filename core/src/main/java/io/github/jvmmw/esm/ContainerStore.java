/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * One owner's items: a single insertion-ordered list of
 * {@link ItemUnit} stacks, ported from
 * {@code MWWorld::ContainerStore} (containerstore.cpp/.hpp
 * @ f4bec41). Disclosed deviation: OpenMW holds twelve per-type
 * lists and iterates them in type order (:256-284, :1046-1063);
 * one list changes only saved-state order and cross-type
 * first-match order (same-id entries cannot span types, so
 * {@link #search} results agree). Zero-count entries are retained
 * and filtered by {@link #liveEntries()}, as OpenMW retains them.
 *
 * <p>Inputs Java cannot supply arrive as parameters: the maximum
 * enchantment charge ({@link EnchantChargeOf}, per wire_perunit
 * §3a — the GMSTs {@code iMagicItemChargeOnce/Strike/Use/Const}
 * and {@code fEffectCostMult} stay behind that seam), the timed
 * recharge rate ({@code fMagicItemRechargePerSecond}, recharge.cpp:
 * 29-33 @ f4bec41), and the worn set on inventory-style stores.
 * Lazy container resolution is not ported: Java fills containers
 * eagerly, so {@link #isResolved()} is always true.</p>
 *
 * <p>Bound items stay unsupported: {@code Flag_Bound} needs
 * OpenMW's mechanics-manager bound registry (itemmodel.cpp:22-23
 * @ f4bec41), which Java has no surface for, so bound is always
 * false and no refusal depends on it.</p>
 */
public final class ContainerStore {
    /** Store change notifications (containerstore.hpp:72-78 @ f4bec41). */
    public interface ContainerStoreListener {
        // OpenMW containerstore.hpp:75 @ f4bec41
        default void itemAdded(ItemUnit item, int count) {
        }

        // OpenMW containerstore.hpp:76 @ f4bec41
        default void itemRemoved(ItemUnit item, int count) {
        }
    }

    /** Maximum enchantment charge of an entry's enchantment (0 when none). */
    @FunctionalInterface
    public interface EnchantChargeOf {
        float maxChargeOf(ItemUnit unit);
    }

    /** The enchantment record on an entry, or null when it carries none. */
    @FunctionalInterface
    public interface EnchantmentOf {
        EsmEnchantment enchantmentOf(ItemUnit unit);
    }

    /** sGoldId (containerstore.cpp:159 @ f4bec41): every gold pile folds into this record. */
    public static final String GOLD_ID = "gold_001";

    private final List<ItemUnit> entriesList = new ArrayList<>();
    private final boolean inventoryStore;
    private final Set<ItemUnit> wornUnits = Collections.newSetFromMap(new IdentityHashMap<>());
    private Predicate<ItemUnit> stackWhenEquipped = unit -> false;
    private ContainerStoreListener listener;
    private ItemUnit selectedEnchantItem;
    private long nextUnitId = 1;

    private float cachedWeight;
    private boolean weightUpToDate;
    private boolean rechargingItemsUpToDate;
    private final List<RechargingItem> rechargingItems = new ArrayList<>();

    private static final class RechargingItem {
        ItemUnit unit;
        final float maxCharge;

        RechargingItem(ItemUnit unit, float maxCharge) {
            this.unit = unit;
            this.maxCharge = maxCharge;
        }
    }

    // OpenMW containerstore.cpp:161-164 @ f4bec41 (ContainerStore())
    public ContainerStore() {
        this(false);
    }

    /**
     * @param inventoryStore true for an InventoryStore-shaped store:
     *        equipped entries never stack and are skipped while
     *        stacking (inventorystore.cpp:547-565, containerstore.cpp:
     *        508-510 @ f4bec41), and listener events stay suppressed
     *        (the C++ typeid check at containerstore.cpp:466, :701).
     */
    public ContainerStore(boolean inventoryStore) {
        this.inventoryStore = inventoryStore;
    }

    /**
     * OpenMW containerstore.cpp:166-185 @ f4bec41 (copy constructor):
     * entries deep-copy with their refnums kept, the selected
     * enchant item remaps by position, and the recharging list
     * resets. Unit ids are fresh in the new store.
     */
    public ContainerStore(ContainerStore other) {
        inventoryStore = other.inventoryStore;
        listener = other.listener;
        stackWhenEquipped = other.stackWhenEquipped;
        nextUnitId = other.nextUnitId;
        cachedWeight = other.cachedWeight;
        weightUpToDate = other.weightUpToDate;
        for (ItemUnit entry : other.entriesList) {
            ItemUnit copy = entry.copyPreservingRefNum();
            copy.unitId = nextUnitId++;
            entriesList.add(copy);
        }
        for (ItemUnit worn : other.wornUnits) {
            int at = other.entriesList.indexOf(worn);
            if (at >= 0) {
                wornUnits.add(entriesList.get(at));
            }
        }
        int distance = other.index(other.selectedEnchantItem);
        if (distance != -1) {
            selectedEnchantItem = entriesList.get(distance);
        }
    }

    // OpenMW containerstore.hpp:331-336 @ f4bec41 (clone: copy + updateRefNums)
    public ContainerStore clone() {
        ContainerStore result = new ContainerStore(this);
        result.updateRefNums();
        return result;
    }

    // OpenMW containerstore.cpp:295-303 @ f4bec41 (updateRefNums; the
    // Lua-script clear and registry re-seat have no Java surface)
    void updateRefNums() {
        for (ItemUnit entry : entriesList) {
            entry.unsetRefNum();
        }
    }

    // OpenMW containerstore.cpp:128-134 @ f4bec41 (index): -1 when the
    // iterator is the end or its count is 0, else its live position.
    // Java holds one list, so the position is the list index; -1 and
    // zero-count rules stay literal.
    int index(ItemUnit unit) {
        if (unit == null || unit.getCount() == 0) {
            return -1;
        }
        return entriesList.indexOf(unit);
    }

    // OpenMW containerstore.cpp:305-308 @ f4bec41 (getContListener)
    public ContainerStoreListener getContListener() {
        return listener;
    }

    // OpenMW containerstore.cpp:310-313 @ f4bec41 (setContListener)
    public void setContListener(ContainerStoreListener listener) {
        this.listener = listener;
    }

    // OpenMW containerstore.cpp:591-594 @ f4bec41 (setSelectedEnchantItem)
    public void setSelectedEnchantItem(ItemUnit unit) {
        selectedEnchantItem = unit;
    }

    // OpenMW containerstore.cpp:596-604 @ f4bec41 (getSelectedEnchantItem x2; null is end())
    public ItemUnit getSelectedEnchantItem() {
        return selectedEnchantItem;
    }

    /** Replaces the worn set an inventory-style store reads for stacking. */
    public void setWornUnits(Collection<ItemUnit> worn) {
        wornUnits.clear();
        if (worn != null) {
            wornUnits.addAll(worn);
        }
    }

    /** Whether worn entries may stack (inventorystore.cpp:558-560 @ f4bec41). */
    public void setStackWhenEquipped(Predicate<ItemUnit> stackWhenEquipped) {
        this.stackWhenEquipped = stackWhenEquipped == null ? unit -> false : stackWhenEquipped;
    }

    /** Every entry in insertion order, zero-count ones included (unmodifiable view). */
    public List<ItemUnit> entries() {
        return Collections.unmodifiableList(entriesList);
    }

    /** Entries with a nonzero count, in insertion order (the iterator view). */
    public List<ItemUnit> liveEntries() {
        List<ItemUnit> live = new ArrayList<>();
        for (ItemUnit entry : entriesList) {
            if (entry.getCount() != 0) {
                live.add(entry);
            }
        }
        return live;
    }

    // OpenMW containerstore.cpp:803-806 @ f4bec41 (isResolved); always
    // true here because resolve/resolveTemporarily/unresolve
    // (:808-858) are not ported — Java fills containers eagerly.
    public boolean isResolved() {
        return true;
    }

    // OpenMW containerstore.cpp:797-801 @ f4bec41 (flagAsModified)
    void flagAsModified() {
        weightUpToDate = false;
        rechargingItemsUpToDate = false;
    }

    /** Appends an already-built entry (inventory load), assigning its unitId. */
    public void appendLoadedEntry(ItemUnit unit) {
        unit.unitId = nextUnitId++;
        entriesList.add(unit);
    }

    private ItemUnit appendCopy(ItemUnit prototype) {
        ItemUnit entry = prototype.copy();
        entry.unitId = nextUnitId++;
        entriesList.add(entry);
        return entry;
    }

    private void fireItemAdded(ItemUnit item, int count) {
        if (listener != null && !inventoryStore) {
            listener.itemAdded(item, count);
        }
    }

    private void fireItemRemoved(ItemUnit item, int count) {
        if (listener != null && !inventoryStore) {
            listener.itemRemoved(item, count);
        }
    }

    // OpenMW containerstore.cpp:1030-1036 @ f4bec41 (addItems: negativity is infectious)
    static int addItems(int count1, int count2) {
        int sum = Math.abs(count1) + Math.abs(count2);
        if (count1 < 0 || count2 < 0) {
            return -sum;
        }
        return sum;
    }

    // OpenMW containerstore.cpp:1038-1044 @ f4bec41 (subtractItems)
    static int subtractItems(int count1, int count2) {
        int sum = Math.abs(count1) - Math.abs(count2);
        if (count1 < 0 || count2 < 0) {
            return -sum;
        }
        return sum;
    }

    // OpenMW misc.cpp:37-42 @ f4bec41 (Miscellaneous::isGold id set)
    public static boolean isGoldId(String recordId) {
        if (recordId == null) {
            return false;
        }
        String id = recordId.toLowerCase(Locale.ROOT);
        return id.equals("gold_001") || id.equals("gold_005") || id.equals("gold_010")
            || id.equals("gold_025") || id.equals("gold_100");
    }

    private static boolean hasEnchantment(ItemUnit unit) {
        return unit.obj != null && unit.obj.enchantId != null && !unit.obj.enchantId.isEmpty();
    }

    // OpenMW light.cpp:208-215 @ f4bec41 (Light::getRemainingUsageTime);
    // the base Class returns -1 (class.cpp:163-166 @ f4bec41).
    private static float remainingUsageTime(ItemUnit unit) {
        if (unit.obj != null && "LIGH".equals(unit.obj.rec)) {
            if (unit.getCharge() == -1) {
                return (float) unit.obj.lightUsageTime;
            }
            return unit.getChargeFloat();
        }
        return -1f;
    }

    // Health queries read the unit's condition model (class.cpp:81-92
    // @ f4bec41 via CombatRules); tool records (LOCK/PROB/REPA) carry
    // health in OpenMW but CombatRules has no such gate for them yet.
    private static boolean hasItemHealth(ItemUnit unit) {
        return unit.hasCondition();
    }

    private static int itemMaxHealth(ItemUnit unit) {
        return unit.maxCondition();
    }

    // OpenMW class.cpp:86-92 @ f4bec41 (getItemHealth): -1 reads as maximum.
    private static int itemHealth(ItemUnit unit) {
        return unit.condition();
    }

    /**
     * OpenMW containerstore.cpp:366-401 @ f4bec41 (stacks), plus the
     * inventory variant (inventorystore.cpp:547-565 @ f4bec41) on
     * inventory-style stores. The maximum enchantment charge arrives
     * as a parameter; a null supplier reads a zero maximum. Branch
     * order and the left-side health gate stay literal.
     */
    public boolean stacks(ItemUnit ptr1, ItemUnit ptr2, EnchantChargeOf maxChargeOf) {
        if (!ptr1.recordId.equals(ptr2.recordId)) {
            return false;
        }

        // If it has an enchantment, don't stack when some of the charge is already used
        if (hasEnchantment(ptr1)) {
            float maxCharge = maxChargeOf == null ? 0f : maxChargeOf.maxChargeOf(ptr1);
            float enchantCharge1 = ptr1.getEnchantmentCharge() == -1 ? maxCharge : ptr1.getEnchantmentCharge();
            float enchantCharge2 = ptr2.getEnchantmentCharge() == -1 ? maxCharge : ptr2.getEnchantmentCharge();
            if (enchantCharge1 != maxCharge || enchantCharge2 != maxCharge) {
                return false;
            }
        }

        boolean canStack = ptr1 != ptr2 // an item never stacks onto itself
            && ptr1.getSoul().equalsIgnoreCase(ptr2.getSoul())
            && remainingUsageTime(ptr1) == remainingUsageTime(ptr2)
            // Items with scripts never stack
            && !hasScript(ptr1)
            && !hasScript(ptr2)
            // item that is already partly used up never stacks
            && (!hasItemHealth(ptr1)
                || (itemHealth(ptr1) == itemMaxHealth(ptr1) && itemHealth(ptr2) == itemMaxHealth(ptr2)));
        if (!canStack) {
            return false;
        }
        if (inventoryStore) {
            // don't stack if either item is currently equipped
            if (isWorn(ptr1) && !stackWhenEquipped.test(ptr1)) {
                return false;
            }
            if (isWorn(ptr2) && !stackWhenEquipped.test(ptr2)) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasScript(ItemUnit unit) {
        return unit.obj != null && unit.obj.scriptId != null && !unit.obj.scriptId.isEmpty();
    }

    private boolean isWorn(ItemUnit unit) {
        return wornUnits.contains(unit);
    }

    /** Whether this exact unit is in the worn set (pickpocket listing). */
    public boolean isWornUnit(ItemUnit unit) {
        return isWorn(unit);
    }

    // OpenMW containerstore.cpp:286-293 @ f4bec41 (count: absolute counts summed)
    public int count(String id) {
        int total = 0;
        if (id == null) {
            return 0;
        }
        String wanted = id.toLowerCase(Locale.ROOT);
        for (ItemUnit entry : entriesList) {
            if (entry.recordId.equals(wanted)) {
                total += entry.getCount();
            }
        }
        return total;
    }

    /**
     * OpenMW containerstore.cpp:952-1028 @ f4bec41 (search) with
     * searchId (:62-78): the first entry with a nonzero count.
     * OpenMW scans its per-type lists in type order; the single
     * Java list scans in insertion order (same result per id).
     */
    public ItemUnit search(String id) {
        if (id == null) {
            return null;
        }
        String wanted = id.toLowerCase(Locale.ROOT);
        for (ItemUnit entry : entriesList) {
            if (entry.recordId.equals(wanted) && entry.getCount() != 0) {
                return entry;
            }
        }
        return null;
    }

    // OpenMW containerstore.cpp:930-950 @ f4bec41 (findReplacement)
    public ItemUnit findReplacement(String id) {
        ItemUnit item = null;
        int itemHealth = 1;
        if (id == null) {
            return null;
        }
        String wanted = id.toLowerCase(Locale.ROOT);
        for (ItemUnit entry : entriesList) {
            if (entry.getCount() == 0) {
                continue;
            }
            int iterHealth = hasItemHealth(entry) ? itemHealth(entry) : 1;
            if (entry.recordId.equals(wanted)) {
                // Prefer the stack with the lowest remaining uses
                // Try to get item with zero durability only if there are no other items found
                if (item == null || (iterHealth > 0 && iterHealth < itemHealth)
                    || (itemHealth <= 0 && iterHealth > 0)) {
                    item = entry;
                    itemHealth = iterHealth;
                }
            }
        }
        return item;
    }

    // OpenMW containerstore.cpp:664-673 @ f4bec41 (hasVisibleItems)
    public boolean hasVisibleItems() {
        for (ItemUnit entry : entriesList) {
            if (entry.getCount() == 0) {
                continue;
            }
            if (ItemTransferRules.showsInInventory(entry.obj)) {
                return true;
            }
        }
        return false;
    }

    // OpenMW containerstore.cpp:48-60 @ f4bec41 (getTotalWeight)
    private static float totalWeightOf(ItemUnit entry) {
        float sum = 0;
        int unitCount = entry.getCount();
        if (unitCount > 0) {
            sum += unitCount * (entry.obj == null ? 0f : entry.obj.weight);
        }
        return sum;
    }

    // OpenMW containerstore.cpp:860-883 @ f4bec41 (getWeight, cached)
    public float getWeight() {
        if (!weightUpToDate) {
            cachedWeight = 0;
            for (ItemUnit entry : entriesList) {
                cachedWeight += totalWeightOf(entry);
            }
            weightUpToDate = true;
        }
        return cachedWeight;
    }

    // OpenMW containerstore.cpp:788-795 @ f4bec41 (clear: zero the counts, keep the entries)
    public void clear() {
        for (ItemUnit entry : entriesList) {
            entry.setCount(0);
        }
        flagAsModified();
    }

    // OpenMW containerstore.cpp:525-589 @ f4bec41 (addNewStack): the
    // copy lands with a fresh unitId and unset refnum (ItemUnit.copy),
    // then takes the count. The twelve-list switch collapses to one
    // append; same-id entries share a type, so no dispatch is lost.
    ItemUnit addNewStack(ItemUnit prototype, int count) {
        ItemUnit entry = appendCopy(prototype);
        entry.setCount(count);
        flagAsModified();
        return entry;
    }

    /**
     * OpenMW containerstore.cpp:473-523 @ f4bec41 (addImp). Gold
     * folds into the gold_001 entry first (:488-502); then the
     * first stackable entry absorbs the count (:505-520), skipping
     * equipped entries on inventory stores (:508-510); else a new
     * stack lands (:522). The markModified/resolve arm (:475-476)
     * is a no-op here (eager resolution). Package-private for
     * ItemStoreFill, whose initial items must keep their owner.
     */
    ItemUnit addImp(ItemUnit prototype, int count, EnchantChargeOf maxChargeOf) {
        if (isGoldId(prototype.recordId)) {
            for (ItemUnit entry : entriesList) {
                if (entry.getCount() == 0) {
                    continue;
                }
                if (entry.recordId.equals(GOLD_ID)) {
                    entry.setCount(addItems(entry.getCount(false), count));
                    flagAsModified();
                    return entry;
                }
            }
            ItemUnit gold = new ItemUnit(GOLD_ID, prototype.obj, count);
            appendLoadedEntry(gold);
            flagAsModified();
            return gold;
        }

        for (ItemUnit entry : entriesList) {
            if (entry.getCount() == 0) {
                continue;
            }
            // Don't stack with equipped items
            if (inventoryStore && isWorn(entry)) {
                continue;
            }
            if (stacks(entry, prototype, maxChargeOf)) {
                entry.setCount(addItems(entry.getCount(false), count));
                flagAsModified();
                return entry;
            }
        }
        return addNewStack(prototype, count);
    }

    // OpenMW containerstore.cpp:403-407 @ f4bec41 (add by id, via a
    // fresh untouched prototype; Java leaves obj unresolved here)
    public ItemUnit add(String recordId, int count, EnchantChargeOf maxChargeOf) {
        return add(new ItemUnit(recordId, null, count), count, maxChargeOf);
    }

    /**
     * OpenMW containerstore.cpp:409-471 @ f4bec41 (add by prototype):
     * insert via addImp, then reset the landed entry — owner and
     * faction cleared, faction rank -2, global variable cleared
     * (:432-436). Placement zeroing (:421-430) holds by
     * construction (ItemUnit carries no placement fields). Script
     * attach and onpcadd (:438-463) have no Java surface; the
     * listener seam (itemAdded) stands in for them.
     */
    public ItemUnit add(ItemUnit prototype, int count, EnchantChargeOf maxChargeOf) {
        ItemUnit item = addImp(prototype, count, maxChargeOf);
        item.setOwner("");
        item.resetGlobalVariable();
        item.setFaction("");
        item.setFactionRank(-2);
        fireItemAdded(item, count);
        return item;
    }

    /**
     * OpenMW containerstore.cpp:648-662 @ f4bec41 (remove by id):
     * literal mutate-as-you-go — entries drain in order and the
     * actually-removed total returns; a shortfall is reported, not
     * refused. Callers needing atomic refusal check {@link #count}
     * first. Counts are assumed nonnegative, as in OpenMW callers.
     */
    public int remove(String itemId, int count) {
        int toRemove = count;
        if (itemId != null) {
            String wanted = itemId.toLowerCase(Locale.ROOT);
            for (ItemUnit entry : entriesList) {
                if (toRemove <= 0) {
                    break;
                }
                if (entry.getCount() != 0 && entry.recordId.equals(wanted)) {
                    toRemove -= remove(entry, toRemove);
                }
            }
        }
        flagAsModified();
        return count - toRemove;
    }

    /**
     * OpenMW containerstore.cpp:675-707 @ f4bec41 (remove by entry):
     * the absolute count decides the drain arm (:684), the signed
     * count feeds subtractItems (:694), and the selected enchant
     * item clears when its entry empties (:689-690).
     */
    public int remove(ItemUnit item, int count) {
        if (!entriesList.contains(item)) {
            throw new IllegalArgumentException("item is not from this container");
        }
        int toRemove = count;
        if (item.getCount() <= toRemove) {
            toRemove -= item.getCount();
            item.setCount(0);
            if (selectedEnchantItem == item) {
                selectedEnchantItem = null;
            }
        } else {
            item.setCount(subtractItems(item.getCount(false), toRemove));
            toRemove = 0;
        }
        flagAsModified();
        fireItemRemoved(item, count - toRemove);
        return count - toRemove;
    }

    // OpenMW containerstore.cpp:315-334 @ f4bec41 (unstack): the
    // absolute count decides the no-op (:318); the new entry takes
    // subtractItems(signed, count) (:320) as a copy (fresh identity,
    // refnum unset), then the source gives up the rest (:331).
    public ItemUnit unstack(ItemUnit unit, int count) {
        if (!entriesList.contains(unit)) {
            throw new IllegalArgumentException("item is not from this container");
        }
        if (unit.getCount() <= count) {
            return null;
        }
        ItemUnit added = addNewStack(unit, subtractItems(unit.getCount(false), count));
        remove(unit, unit.getCount() - count);
        return added;
    }

    // OpenMW containerstore.hpp:389 @ f4bec41 (unstack default count 1)
    public ItemUnit unstack(ItemUnit unit) {
        return unstack(unit, 1);
    }

    /**
     * OpenMW containerstore.cpp:336-364 @ f4bec41 (restack): the
     * first stackable partner absorbs the donor and the donor
     * zeroes; with no partner the donor returns untouched. A
     * foreign entry throws (runtime_error there, illegal argument
     * here). The stacks call keeps candidate-left argument order.
     */
    public ItemUnit restack(ItemUnit item, EnchantChargeOf maxChargeOf) {
        if (!entriesList.contains(item)) {
            throw new IllegalArgumentException("item is not from this container");
        }
        ItemUnit retval = item;
        for (ItemUnit entry : entriesList) {
            if (entry.getCount() != 0 && stacks(entry, item, maxChargeOf)) {
                entry.setCount(addItems(entry.getCount(false), item.getCount(false)));
                item.setCount(0);
                retval = entry;
                break;
            }
        }
        return retval;
    }

    /**
     * OpenMW itemmodel.cpp:58-65 @ f4bec41 (ItemModel::moveItem) over
     * two stores: remove first; when the source entry empties, the
     * entry object itself transfers (identity, refnum, and charges
     * preserved); otherwise a copy with the moved count lands
     * through the target's stacking insert. The moved count is
     * assumed no greater than the source entry's, as in OpenMW
     * callers. No bound refusal: Java has no bound registry.
     * Returns the entry now held by the target.
     */
    public ItemUnit moveItem(ItemUnit unit, int count, ContainerStore target, EnchantChargeOf maxChargeOf) {
        remove(unit, count);
        if (unit.getCount(false) == 0) {
            unit.setCount(count);
            entriesList.remove(unit);
            target.entriesList.add(unit);
            target.flagAsModified();
            target.fireItemAdded(unit, count);
            return unit;
        }
        return target.addImp(unit.copy(), count, maxChargeOf);
    }

    /**
     * OpenMW containerstore.cpp:606-622 @ f4bec41 (rechargeItems):
     * refresh the WhenUsed/WhenStrikes list when stale, tick each
     * entry (recharge.cpp:23-37 @ f4bec41), and restack any entry
     * that reaches exactly its maximum (:618-620). The rate is
     * GMST fMagicItemRechargePerSecond, supplied by the caller.
     */
    public void rechargeItems(float duration, EnchantmentOf enchantmentOf,
                              EnchantChargeOf maxChargeOf, float rechargePerSecond) {
        if (!rechargingItemsUpToDate) {
            updateRechargingItems(enchantmentOf, maxChargeOf);
            rechargingItemsUpToDate = true;
        }
        for (RechargingItem tracked : rechargingItems) {
            if (!rechargeItem(tracked.unit, tracked.maxCharge, duration, rechargePerSecond)) {
                continue;
            }
            if (tracked.unit.getEnchantmentCharge() == tracked.maxCharge) {
                tracked.unit = restack(tracked.unit, maxChargeOf);
            }
        }
    }

    // OpenMW containerstore.cpp:624-646 @ f4bec41 (updateRechargingItems).
    // A null enchantment covers both the empty-id skip and the
    // missing-record warning continue; Java logs neither.
    private void updateRechargingItems(EnchantmentOf enchantmentOf, EnchantChargeOf maxChargeOf) {
        rechargingItems.clear();
        for (ItemUnit entry : entriesList) {
            if (entry.getCount() == 0) {
                continue;
            }
            EsmEnchantment enchantment = enchantmentOf == null ? null : enchantmentOf.enchantmentOf(entry);
            if (enchantment == null) {
                continue;
            }
            if (enchantment.type == EsmEnchantment.WHEN_USED
                || enchantment.type == EsmEnchantment.WHEN_STRIKES) {
                float maxCharge = maxChargeOf == null ? 0f : maxChargeOf.maxChargeOf(entry);
                rechargingItems.add(new RechargingItem(entry, maxCharge));
            }
        }
    }

    /**
     * Merchant-restock application seam: writes the signed count the
     * restock rules computed for an entry held by this store. An
     * unchanged count is a complete no-op (no {@link #flagAsModified}),
     * so weight/recharging caches and every charge pool stay untouched
     * when restock leaves counts alone — the upstream inventory case
     * (containeritemmodel.cpp:134-141 @ f4bec41 never decrements a
     * restocking stack). Null or foreign entries are ignored.
     */
    public void applyRestockedCount(ItemUnit entry, int signedCount) {
        if (entry == null || !entriesList.contains(entry) || entry.getCount(false) == signedCount) {
            return;
        }
        entry.setCount(signedCount);
        flagAsModified();
    }

    // OpenMW recharge.cpp:23-37 @ f4bec41 (timed rechargeItem)
    private static boolean rechargeItem(ItemUnit item, float maxCharge, float duration, float rechargePerSecond) {
        float charge = item.getEnchantmentCharge();
        if (charge == -1 || charge == maxCharge) {
            return false;
        }
        item.setEnchantmentCharge(Math.min(charge + rechargePerSecond * duration, maxCharge));
        return true;
    }
}
