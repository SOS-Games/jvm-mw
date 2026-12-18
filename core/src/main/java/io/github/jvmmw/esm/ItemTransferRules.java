package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntConsumer;

import io.github.jvmmw.esm.EsmObject.ContItem;
import io.github.jvmmw.esm.ItemModel.ItemStack;

/**
 * Partial-count item transfers over Java's two container shapes: counted
 * inventories ({@code Map<String,Integer>}, lowercase id to units) and
 * placed container contents ({@code List<ContItem>}).
 *
 * <p>Ports {@code ItemModel::moveItem} (itemmodel.cpp:58-65),
 * {@code InventoryItemModel} add/copy/remove/move/update
 * (inventoryitemmodel.cpp:50-132), {@code ContainerItemModel}
 * add/copy/remove/drop checks (containeritemmodel.cpp:103-161, 217-253),
 * and {@code CompanionItemModel} profit handling
 * (companionitemmodel.cpp:8-58 @ f4bec41).</p>
 *
 * <p>OpenMW throws where Java refuses: every {@code removeItem} failure
 * becomes {@code false}/{@link TransferResult#REFUSED} with no mutation
 * (the codebase's pure-rules style, cf. EquipRules), instead of OpenMW's
 * mutate-then-throw. The different-container guards on add/copy have no
 * Java analogue on plain counts and are not checked.</p>
 */
public final class ItemTransferRules {
    /** How a move landed. Names follow the C++ add-vs-copy branch. */
    public enum TransferResult {
        /** Source stack emptied: the ref itself transfers (addItem). */
        MOVED_WHOLE,
        /** Source kept units: a copy with a fresh ref lands (copyItem). */
        COPIED_PARTIAL,
        /** Refused (bound, missing, or too few); nothing changed. */
        REFUSED
    }

    /** Per-unit weight lookup (C++ getWeight), keyed by lowercase record id. */
    @FunctionalInterface
    public interface WeightOf {
        float weightOf(String itemId);
    }

    /** Mother nature refusal (containeritemmodel.cpp:231 @ f4bec41). */
    public static final String MSG_CONTENTS_ORGANIC = "#{sContentsMessage2}";
    /** Capacity refusal (containeritemmodel.cpp:239, 248 @ f4bec41). */
    public static final String MSG_CONTENTS_CAPACITY = "#{sContentsMessage3}";

    private ItemTransferRules() {
    }

    /** The id werewolf robes hide under (class.cpp:294 @ f4bec41). */
    public static boolean showsInInventory(EsmObject obj) {
        return obj == null || !"werewolfrobe".equalsIgnoreCase(obj.id);
    }

    /** Owned units of an id in a counts map (case-insensitive key scan). */
    public static int countOf(Map<String, Integer> counts, String itemId) {
        if (counts == null || itemId == null) {
            return 0;
        }
        int total = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                && entry.getKey().equalsIgnoreCase(itemId)) {
                total += entry.getValue();
            }
        }
        return total;
    }

    /**
     * Adds units to a counts map (InventoryItemModel::addItem /
     * ContainerItemModel::addItem, minus the container guard).
     */
    public static void addToCounts(Map<String, Integer> counts, String itemId, int count) {
        if (counts == null || itemId == null) {
            return;
        }
        String key = keyOf(counts, itemId);
        counts.merge(key, count, Integer::sum);
    }

    /**
     * Copies units into a counts map (copyItem). Counts cannot tell a copy
     * from a transfer; the distinction only surfaces in
     * {@link #moveItem}'s result.
     */
    public static void copyToCounts(Map<String, Integer> counts, String itemId, int count) {
        addToCounts(counts, itemId, count);
    }

    /**
     * Removes units from a counts map (InventoryItemModel::removeItem).
     * The entry is erased at zero. Returns false, changing nothing, when
     * fewer than {@code count} units are present.
     */
    public static boolean removeFromCounts(Map<String, Integer> counts, String itemId, int count) {
        if (counts == null || itemId == null || count < 0) {
            return false;
        }
        if (count == 0) {
            return true;
        }
        String key = findKey(counts, itemId);
        if (key == null) {
            return false;
        }
        int current = counts.get(key);
        if (current < count) {
            return false;
        }
        if (current == count) {
            counts.remove(key);
        } else {
            counts.put(key, current - count);
        }
        return true;
    }

    /**
     * Moves units between counts maps (ItemModel::moveItem,
     * itemmodel.cpp:58-65 @ f4bec41), with the inventory model's bound-item
     * refusal first (inventoryitemmodel.cpp:97-106 @ f4bec41). When the
     * source stack empties the result is {@link TransferResult#MOVED_WHOLE};
     * a partial move is {@link TransferResult#COPIED_PARTIAL}. On refusal
     * neither map changes.
     */
    public static TransferResult moveItem(Map<String, Integer> source, Map<String, Integer> target,
                                          String itemId, int count, boolean bound) {
        if (bound) {
            return TransferResult.REFUSED;
        }
        if (source == null || target == null || itemId == null || count < 0) {
            return TransferResult.REFUSED;
        }
        int current = countOf(source, itemId);
        if (current < count) {
            return TransferResult.REFUSED;
        }
        removeFromCounts(source, itemId, count);
        addToCounts(target, itemId, count);
        return current - count == 0 ? TransferResult.MOVED_WHOLE : TransferResult.COPIED_PARTIAL;
    }

    /**
     * Adds units to placed container contents, merging into the existing
     * entry for the id when present (keeping its stored casing).
     */
    public static void addToContents(List<ContItem> contents, String itemId, int count) {
        if (contents == null || itemId == null) {
            return;
        }
        for (int i = 0; i < contents.size(); i++) {
            ContItem entry = contents.get(i);
            if (entry.item != null && entry.item.equalsIgnoreCase(itemId)) {
                contents.set(i, new ContItem(entry.item, entry.count + count));
                return;
            }
        }
        contents.add(new ContItem(itemId, count));
    }

    /**
     * Removes units from placed container contents
     * (ContainerItemModel::removeItem, containeritemmodel.cpp:122-161
     * @ f4bec41). Entries merge by id only (per-unit stacking deferred).
     * A negative restocking quantity under trading offsets the amount
     * still to remove, exactly as the C++ accumulation does, and removes
     * nothing itself. Zero/negative entries outside trading contribute
     * nothing. The removal is planned first: on refusal nothing changes,
     * where OpenMW throws after partial removals. An emptied entry is
     * dropped from the list.
     */
    public static boolean removeFromContents(List<ContItem> contents, String itemId, int count,
                                             boolean trading) {
        if (contents == null || itemId == null || count < 0) {
            return false;
        }
        if (count == 0) {
            return true;
        }
        int toRemove = count;
        List<int[]> plan = new ArrayList<>();
        for (int i = 0; i < contents.size() && toRemove > 0; i++) {
            ContItem entry = contents.get(i);
            if (entry.item == null || !entry.item.equalsIgnoreCase(itemId)) {
                continue;
            }
            if (entry.count < 0 && trading) {
                // Restocking quantity: just don't remove it.
                toRemove += entry.count;
            } else if (entry.count > 0) {
                int take = Math.min(entry.count, toRemove);
                plan.add(new int[] {i, take});
                toRemove -= take;
            }
        }
        if (toRemove > 0) {
            return false;
        }
        for (int p = plan.size() - 1; p >= 0; p--) {
            int index = plan.get(p)[0];
            int take = plan.get(p)[1];
            ContItem entry = contents.get(index);
            int left = entry.count - take;
            if (left == 0) {
                contents.remove(index);
            } else {
                contents.set(index, new ContItem(entry.item, left));
            }
        }
        return true;
    }

    /**
     * Drop validation (ContainerItemModel::onDropItem,
     * containeritemmodel.cpp:217-253 @ f4bec41) in branch order: no
     * target refuses, a non-container target always accepts, an organic
     * container refuses ({@link #MSG_CONTENTS_ORGANIC}), zero capacity
     * refuses, and the new total weight must fit within capacity plus
     * one float step ({@link #MSG_CONTENTS_CAPACITY}). Current weight
     * sums every contents entry at its signed count, as getEncumbrance
     * does over restocking stacks.
     */
    public static boolean canDropIntoContainer(List<ContItem> contents, String itemId, int count,
                                               boolean hasTarget, boolean containerTarget,
                                               boolean organic, float capacity, WeightOf weightOf) {
        if (!hasTarget) {
            return false;
        }
        if (!containerTarget) {
            return true;
        }
        if (organic) {
            return false;
        }
        if (capacity <= 0.0f) {
            return false;
        }
        float current = 0.0f;
        if (contents != null && weightOf != null) {
            for (ContItem entry : contents) {
                current += weightOf.weightOf(entry.item) * entry.count;
            }
        }
        float itemWeight = weightOf == null ? 0.0f : weightOf.weightOf(itemId);
        float newEncumbrance = current + itemWeight * count;
        return !(Math.nextUp(capacity) < newEncumbrance);
    }

    /**
     * Companion give (CompanionItemModel::addItem,
     * companionitemmodel.cpp:28-34 @ f4bec41): profit is credited before
     * the add when the actor has a {@code minimumprofit} local. The
     * {@code profit} consumer stands in for modifyProfit's script-local
     * write (companionitemmodel.cpp:8-17 @ f4bec41); {@code hasProfit}
     * folds in its script-var check (companionitemmodel.cpp:52-58).
     */
    public static void companionAdd(Map<String, Integer> counts, String itemId, int count,
                                    int unitValue, boolean hasProfit, IntConsumer profit) {
        if (hasProfit && profit != null) {
            profit.accept(unitValue * count);
        }
        addToCounts(counts, itemId, count);
    }

    /**
     * Companion take (CompanionItemModel::removeItem,
     * companionitemmodel.cpp:44-50 @ f4bec41). Profit is debited before
     * the remove, as in OpenMW, so a refused remove still took the debit.
     */
    public static boolean companionRemove(Map<String, Integer> counts, String itemId, int count,
                                          int unitValue, boolean hasProfit, IntConsumer profit) {
        if (hasProfit && profit != null) {
            profit.accept(-(unitValue * count));
        }
        return removeFromCounts(counts, itemId, count);
    }

    /**
     * Rebuilds display stacks from counted inventory
     * (InventoryItemModel::update, inventoryitemmodel.cpp:108-132
     * @ f4bec41): unresolved or hidden records are skipped, worn units
     * (present in the worn map) get type Equipped, the rest Normal.
     * {@code resolve} supplies the record behind each counts key.
     */
    public static List<ItemStack> buildStacks(Map<String, Integer> counts,
                                              Map<Integer, String> worn,
                                              Function<String, EsmObject> resolve) {
        List<ItemStack> stacks = new ArrayList<>();
        if (counts == null || resolve == null) {
            return stacks;
        }
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            EsmObject obj = resolve.apply(entry.getKey());
            if (obj == null || !showsInInventory(obj)) {
                continue;
            }
            ItemStack stack = new ItemStack(obj, null, entry.getValue(), false);
            if (worn != null && wornContains(worn, entry.getKey())) {
                stack.type = ItemStack.Type.Equipped;
            }
            stacks.add(stack);
        }
        return stacks;
    }

    private static boolean wornContains(Map<Integer, String> worn, String itemId) {
        for (String held : worn.values()) {
            if (held != null && held.equalsIgnoreCase(itemId)) {
                return true;
            }
        }
        return false;
    }

    private static String findKey(Map<String, Integer> counts, String itemId) {
        for (String key : counts.keySet()) {
            if (key != null && key.equalsIgnoreCase(itemId)) {
                return key;
            }
        }
        return null;
    }

    private static String keyOf(Map<String, Integer> counts, String itemId) {
        String existing = findKey(counts, itemId);
        return existing != null ? existing : itemId.toLowerCase(Locale.ROOT);
    }
}
