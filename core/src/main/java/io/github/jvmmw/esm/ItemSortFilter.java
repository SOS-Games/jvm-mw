package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import io.github.jvmmw.esm.ItemModel.ItemStack;

/**
 * Sorting and filtering over item stacks, ported from
 * {@code SortFilterItemModel} (sortfilteritemmodel.cpp:30-420 and the
 * header-inline {@code setSortByType}, sortfilteritemmodel.hpp:33
 * @ f4bec41). An instance carries the same filter state as the C++
 * proxy model; {@link #update} rebuilds the display list from a source
 * list with drag subtraction, filtering, and the Compare sort.
 *
 * <p>Per-unit values Java cannot read off a counted stack (normalized
 * enchant charge, live item health, remaining usage, soul validity,
 * usable-action presence, ingredient effect descriptions, apparatus
 * type, scroll flag) arrive through {@link SortEntry} and
 * {@link FilterInputs}. Record-derived values (name, value, weight,
 * max health) read from the stack's resolved {@code EsmObject}.</p>
 */
public final class ItemSortFilter {
    // Category and filter bits (sortfilteritemmodel.hpp:39-53 @ f4bec41).
    public static final int CATEGORY_WEAPON = 1 << 1;
    public static final int CATEGORY_APPAREL = 1 << 2;
    public static final int CATEGORY_MISC = 1 << 3;
    public static final int CATEGORY_MAGIC = 1 << 4;
    public static final int CATEGORY_ALL = 255;

    public static final int FILTER_ONLY_INGREDIENTS = 1 << 0;
    public static final int FILTER_ONLY_ENCHANTED = 1 << 1;
    public static final int FILTER_ONLY_ENCHANTABLE = 1 << 2;
    public static final int FILTER_ONLY_CHARGED_SOULSTONES = 1 << 3;
    public static final int FILTER_ONLY_USABLE_ITEMS = 1 << 4;
    public static final int FILTER_ONLY_REPAIRABLE = 1 << 5;
    public static final int FILTER_ONLY_RECHARGEABLE = 1 << 6;
    public static final int FILTER_ONLY_REPAIR_TOOLS = 1 << 7;
    public static final int FILTER_ONLY_ALCHEMY_TOOLS = 1 << 8;

    /** Per-stack sort inputs the Compare branch reads off live units. */
    public record SortEntry(ItemStack stack, int chargePercent, int itemHealth,
                            float remainingUsageTime) {
    }

    /**
     * Per-stack filter inputs. {@code chargedSoulstone} folds the C++
     * misc-type + soul-present + creature-found triple
     * (sortfilteritemmodel.cpp:273-275) into one resolved boolean;
     * {@code usable} folds the use-action null check (288-293);
     * {@code enchantmentFound} is false when the enchantment record
     * lookup misses (306-314). {@code apparatusType}/{@code scroll} have
     * no EsmObject fields yet and arrive here until the parser lands.
     */
    public record FilterInputs(boolean chargedSoulstone, boolean usable,
                               List<String> effectDescriptions, float enchantCharge,
                               int enchantMaxCharge, boolean enchantmentFound,
                               int apparatusType, boolean scroll, int itemHealth) {
        public static final FilterInputs EMPTY =
            new FilterInputs(false, false, List.of(), -1f, 0, false, -1, false, 0);
    }

    private int category = CATEGORY_ALL;
    private int filter;
    private boolean sortByType = true;
    private int apparatusTypeFilter = -1;
    private String nameFilter = "";
    private String effectFilter = "";
    private final List<ItemStack> dragItems = new ArrayList<>();

    /** setCategory (sortfilteritemmodel.cpp:352-355 @ f4bec41). */
    public void setCategory(int category) {
        this.category = category;
    }

    /** setFilter (sortfilteritemmodel.cpp:357-360 @ f4bec41). */
    public void setFilter(int filter) {
        this.filter = filter;
    }

    /** setNameFilter (sortfilteritemmodel.cpp:362-365 @ f4bec41): stored lowercased. */
    public void setNameFilter(String filter) {
        this.nameFilter = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
    }

    /** setEffectFilter (sortfilteritemmodel.cpp:367-370 @ f4bec41): stored lowercased. */
    public void setEffectFilter(String filter) {
        this.effectFilter = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
    }

    /** setApparatusTypeFilter (sortfilteritemmodel.cpp:372-375 @ f4bec41). */
    public void setApparatusTypeFilter(int type) {
        this.apparatusTypeFilter = type;
    }

    /** setSortByType, header-inline (sortfilteritemmodel.hpp:33 @ f4bec41). */
    public void setSortByType(boolean sort) {
        this.sortByType = sort;
    }

    public int category() {
        return category;
    }

    public int filter() {
        return filter;
    }

    public boolean sortByType() {
        return sortByType;
    }

    public int apparatusTypeFilter() {
        return apparatusTypeFilter;
    }

    public String nameFilter() {
        return nameFilter;
    }

    public String effectFilter() {
        return effectFilter;
    }

    /**
     * getTypeOrder (sortfilteritemmodel.cpp:32-63 @ f4bec41). Unknown
     * record types order last (numeric_limits max); the C++ assert on
     * that path has no Java counterpart.
     */
    public static int getTypeOrder(String rec) {
        if (rec == null) {
            return Integer.MAX_VALUE;
        }
        return switch (rec) {
            case "WEAP" -> 0;
            case "ARMO" -> 1;
            case "CLOT" -> 2;
            case "ALCH" -> 3;
            case "INGR" -> 4;
            case "APPA" -> 5;
            case "BOOK" -> 6;
            case "LIGH" -> 7;
            case "MISC" -> 8;
            case "LOCK" -> 9;
            case "REPA" -> 10;
            case "PROB" -> 11;
            default -> Integer.MAX_VALUE;
        };
    }

    /**
     * Charge percent for Compare (sortfilteritemmodel.cpp:103-134
     * @ f4bec41): -1 when there is no resolvable enchantment, 101 for
     * constant effect, else the normalized charge times 100 truncated
     * toward zero. {@code enchant} is null for a missing lookup.
     */
    public static int chargePercent(EsmEnchantment enchant, float normalizedCharge) {
        if (enchant == null) {
            return -1;
        }
        if (enchant.type == EsmEnchantment.CONSTANT_EFFECT) {
            return 101;
        }
        return (int) (normalizedCharge * 100);
    }

    /** hasItemHealth classes in Java terms: weapons and armor carry condition. */
    public static boolean hasItemHealth(EsmObject obj) {
        return obj != null && ("WEAP".equals(obj.rec) || "ARMO".equals(obj.rec));
    }

    private static int maxHealthOf(EsmObject obj) {
        if (obj == null) {
            return 0;
        }
        if ("WEAP".equals(obj.rec)) {
            return obj.weaponHealth;
        }
        if ("ARMO".equals(obj.rec)) {
            return obj.armorHealth;
        }
        return 0;
    }

    /**
     * Compare::operator() port (sortfilteritemmodel.cpp:70-172
     * @ f4bec41), as a Comparator-style int: negative when left sorts
     * first. Branch order and descending keys (charge, condition,
     * usage, value, weight) are literal; names compare lowercased.
     * The C++ string compare is byte-wise UTF-8, Java's is UTF-16;
     * identical for ASCII record names.
     */
    public static int compare(SortEntry left, SortEntry right, boolean sortByType) {
        if (sortByType && left.stack().type != right.stack().type) {
            return left.stack().type.ordinal() < right.stack().type.ordinal() ? -1 : 1;
        }
        // compare items by type
        String leftType = recordType(left.stack());
        String rightType = recordType(right.stack());
        if (!leftType.equals(rightType)) {
            int lo = getTypeOrder(leftType);
            int ro = getTypeOrder(rightType);
            return lo < ro ? -1 : 1;
        }
        // compare items by name
        int byName = lowerName(left.stack()).compareTo(lowerName(right.stack()));
        if (byName != 0) {
            return byName;
        }
        // compare items by enchantment charge percent (descending)
        int byCharge = left.chargePercent() - right.chargePercent();
        if (byCharge != 0) {
            return byCharge > 0 ? -1 : 1;
        }
        // compare items by condition (descending), only when both have health
        if (hasItemHealth(left.stack().obj) && hasItemHealth(right.stack().obj)) {
            int byHealth = left.itemHealth() - right.itemHealth();
            if (byHealth != 0) {
                return byHealth > 0 ? -1 : 1;
            }
        }
        // compare items by remaining usage time (descending)
        float byUsage = left.remainingUsageTime() - right.remainingUsageTime();
        if (byUsage != 0) {
            return byUsage > 0 ? -1 : 1;
        }
        // compare items by value (descending)
        int byValue = valueOf(left.stack()) - valueOf(right.stack());
        if (byValue != 0) {
            return byValue > 0 ? -1 : 1;
        }
        // compare items by weight (descending)
        float byWeight = weightOf(left.stack()) - weightOf(right.stack());
        if (byWeight != 0) {
            return byWeight > 0 ? -1 : 1;
        }
        return recordId(left.stack()).compareTo(recordId(right.stack()));
    }

    /**
     * filterAccepts port (sortfilteritemmodel.cpp:203-336 @ f4bec41) in
     * branch order. The name/effect mutual-exclusion logic_error stays
     * a throw: it signals a caller bug, not item state.
     */
    public boolean filterAccepts(ItemStack item, FilterInputs inputs) {
        if (item == null) {
            return false;
        }
        FilterInputs in = inputs == null ? FilterInputs.EMPTY : inputs;
        String rec = recordType(item);

        int category = 0;
        switch (rec) {
            case "ARMO", "CLOT" -> category = CATEGORY_APPAREL;
            case "WEAP" -> category = CATEGORY_WEAPON;
            case "INGR", "ALCH" -> category = CATEGORY_MAGIC;
            case "MISC", "REPA", "LOCK", "LIGH", "APPA", "BOOK", "PROB" -> category = CATEGORY_MISC;
            default -> category = 0;
        }
        if (item.isEnchanted()) {
            category |= CATEGORY_MAGIC;
        }
        if ((category & this.category) == 0) {
            return false;
        }

        if ((filter & FILTER_ONLY_INGREDIENTS) != 0) {
            if (!"INGR".equals(rec)) {
                return false;
            }
            if (!nameFilter.isEmpty() && !effectFilter.isEmpty()) {
                throw new IllegalStateException("name and magic effect filter are mutually exclusive");
            }
            if (!nameFilter.isEmpty()) {
                return lowerName(item).contains(nameFilter);
            }
            if (!effectFilter.isEmpty()) {
                List<String> effects = in.effectDescriptions();
                if (effects != null) {
                    for (String effect : effects) {
                        if (effect != null && effect.toLowerCase(Locale.ROOT).contains(effectFilter)) {
                            return true;
                        }
                    }
                }
                return false;
            }
            return true;
        }

        if ((filter & FILTER_ONLY_ENCHANTED) != 0 && !item.isEnchanted()) {
            return false;
        }
        if ((filter & FILTER_ONLY_CHARGED_SOULSTONES) != 0
            && (!"MISC".equals(rec) || !in.chargedSoulstone())) {
            return false;
        }
        if ((filter & FILTER_ONLY_REPAIR_TOOLS) != 0 && !"REPA".equals(rec)) {
            return false;
        }
        if ((filter & FILTER_ONLY_ENCHANTABLE) != 0
            && (item.isEnchanted()
                || (!"ARMO".equals(rec) && !"CLOT".equals(rec)
                    && !"WEAP".equals(rec) && !"BOOK".equals(rec)))) {
            return false;
        }
        if ((filter & FILTER_ONLY_ENCHANTABLE) != 0 && "BOOK".equals(rec) && !in.scroll()) {
            return false;
        }
        if ((filter & FILTER_ONLY_USABLE_ITEMS) != 0 && !in.usable()) {
            return false;
        }
        if ((filter & FILTER_ONLY_REPAIRABLE) != 0
            && (!hasItemHealth(item.obj)
                || in.itemHealth() >= maxHealthOf(item.obj)
                || (!"WEAP".equals(rec) && !"ARMO".equals(rec)))) {
            return false;
        }
        if ((filter & FILTER_ONLY_RECHARGEABLE) != 0) {
            if (!item.isEnchanted()) {
                return false;
            }
            if (!in.enchantmentFound()) {
                return false;
            }
            if (in.enchantCharge() == -1 || in.enchantCharge() >= in.enchantMaxCharge()) {
                return false;
            }
        }
        if ((filter & FILTER_ONLY_ALCHEMY_TOOLS) != 0) {
            if (!"APPA".equals(rec)) {
                return false;
            }
            if (apparatusTypeFilter >= 0 && in.apparatusType() != apparatusTypeFilter) {
                return false;
            }
        }

        return lowerName(item).contains(nameFilter);
    }

    /** addDragItem (sortfilteritemmodel.cpp:193-196 @ f4bec41): dragged items are not displayed. */
    public void addDragItem(ItemStack item, int count) {
        if (item == null) {
            return;
        }
        ItemStack copy = new ItemStack(item);
        copy.count = count;
        dragItems.add(copy);
    }

    /** clearDragItems (sortfilteritemmodel.cpp:198-201 @ f4bec41). */
    public void clearDragItems() {
        dragItems.clear();
    }

    /**
     * update port (sortfilteritemmodel.cpp:377-405 @ f4bec41): copies
     * each source stack, subtracts dragged counts (throwing, as OpenMW
     * does, when more is dragged than present), keeps positive stacks
     * the filter accepts, and sorts with Compare. Source stacks are
     * not mutated.
     */
    public List<ItemStack> update(List<ItemStack> source,
                                  Function<ItemStack, FilterInputs> filterInputsOf,
                                  Function<ItemStack, SortEntry> entryOf) {
        List<ItemStack> items = new ArrayList<>();
        if (source != null) {
            for (ItemStack original : source) {
                ItemStack item = new ItemStack(original);
                for (ItemStack drag : dragItems) {
                    if (sameBase(item, drag)) {
                        if (item.count < drag.count) {
                            throw new IllegalStateException("Dragging more than present in the model");
                        }
                        item.count -= drag.count;
                    }
                }
                FilterInputs in = filterInputsOf == null ? FilterInputs.EMPTY : filterInputsOf.apply(item);
                if (item.count > 0 && filterAccepts(item, in)) {
                    items.add(item);
                }
            }
        }
        items.sort((a, b) -> compare(a, b, sortByType, entryOf));
        return items;
    }

    private static int compare(ItemStack a, ItemStack b, boolean sortByType,
                               Function<ItemStack, SortEntry> entryOf) {
        SortEntry ea = entryOf == null ? new SortEntry(a, -1, 0, 0f) : entryOf.apply(a);
        SortEntry eb = entryOf == null ? new SortEntry(b, -1, 0, 0f) : entryOf.apply(b);
        return compare(ea, eb, sortByType);
    }

    private static boolean sameBase(ItemStack left, ItemStack right) {
        if (left != null && right != null && left.ref != null && right.ref != null) {
            return left.ref == right.ref;
        }
        return recordId(left).equalsIgnoreCase(recordId(right));
    }

    private static String recordType(ItemStack stack) {
        return stack != null && stack.obj != null && stack.obj.rec != null ? stack.obj.rec : "";
    }

    private static String recordId(ItemStack stack) {
        return stack == null || stack.recordId == null ? "" : stack.recordId;
    }

    private static String lowerName(ItemStack stack) {
        String name = stack != null && stack.obj != null ? stack.obj.name : null;
        if (name == null) {
            name = recordId(stack);
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private static int valueOf(ItemStack stack) {
        return stack != null && stack.obj != null ? stack.obj.value : 0;
    }

    private static float weightOf(ItemStack stack) {
        return stack != null && stack.obj != null ? stack.obj.weight : 0f;
    }
}
