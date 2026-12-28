package io.github.jvmmw.esm;

import java.util.Locale;

/**
 * Item stack value and stacking rules, ported from OpenMW
 * {@code itemmodel.hpp/itemmodel.cpp} plus {@code ContainerStore::stacks}
 * (containerstore.cpp:366-401 @ f4bec41).
 *
 * <p>OpenMW wraps a live {@code MWWorld::Ptr} per physical unit. Java
 * inventories still count units by record, so an {@code ItemStack} carries
 * the record id plus the per-unit inputs {@code stacks()} reads (enchant
 * charge, soul, remaining usage, script presence, item health). Callers
 * fill those fields per unit; until the per-unit rebuild lands they stay
 * at their full/empty defaults and stacking reduces to record-id equality,
 * matching today's grouping in JvmMwApp. {@link #fromUnit} is the per-unit
 * projection the rebuild switches builders to: it fills every field off
 * the entry, so stacking keys separate worn, spent, and soul-filled
 * units from pristine ones.</p>
 *
 * <p>{@code equals}/{@code hashCode} are deliberately not overridden:
 * OpenMW {@code operator==} is not value equality (same physical ref, or
 * {@code stacks()}), so it lives here as {@link #stacksEqual}. Grouping
 * code should use {@link #stackingKey} or the explicit predicates.</p>
 */
public final class ItemModel {
    private ItemModel() {
    }

    /** One item stack managed by an item model (itemmodel.hpp:14-38 @ f4bec41). */
    public static final class ItemStack {
        /** Declaration order is the C++ enum order; sort compare relies on it. */
        public enum Type {
            Barter,
            Equipped,
            Normal
        }

        /** Flag_Enchanted (itemmodel.hpp:30 @ f4bec41). */
        public static final int FLAG_ENCHANTED = 1 << 0;
        /** Flag_Bound (itemmodel.hpp:31 @ f4bec41). */
        public static final int FLAG_BOUND = 1 << 1;

        public Type type = Type.Normal;
        public int flags;
        /** Owning model token (C++ mCreator). Only transferItems reads it in OpenMW. */
        public Object creator;
        public int count;
        /** Lowercase record id (C++ RefId normalizes case). */
        public String recordId = "";
        /** Resolved record for this stack, when the caller has one. */
        public EsmObject obj;
        /** Physical-unit identity token; two stacks sharing one are the same unit. */
        public Object ref;

        // Per-unit inputs for stacks() (containerstore.cpp:374-400 @ f4bec41).
        public boolean hasEnchantment;
        /** Live enchant charge; -1 is the untouched sentinel and reads as full. */
        public float enchantCharge = -1f;
        /** Enchantment max charge (MWMechanics::getEnchantmentCharge). */
        public float maxEnchantCharge;
        /** Enchantment type (EsmEnchantment type); -1 unknown. */
        public int enchantType = -1;
        public String soulId = "";
        public float remainingUsageTime;
        public boolean hasScript;
        public boolean hasItemHealth;
        public int itemHealth;
        public int maxItemHealth;

        /** Empty sentinel (itemmodel.cpp:26-32 @ f4bec41). */
        public ItemStack() {
        }

        /**
         * Mirrors {@code ItemStack(base, creator, count)} (itemmodel.cpp:12-24
         * @ f4bec41): enchanted/bound arrive resolved because Java has no
         * class queries or bound-item registry yet.
         */
        public ItemStack(String recordId, Object creator, int count, boolean enchanted, boolean bound) {
            this.recordId = recordId == null ? "" : recordId.toLowerCase(Locale.ROOT);
            this.creator = creator;
            this.count = count;
            this.hasEnchantment = enchanted;
            if (enchanted) {
                flags |= FLAG_ENCHANTED;
            }
            if (bound) {
                flags |= FLAG_BOUND;
            }
        }

        /** Record-resolved form: enchanted comes from a non-empty enchantment id. */
        public ItemStack(EsmObject obj, Object creator, int count, boolean bound) {
            this(obj == null ? "" : obj.id, creator, count,
                obj != null && obj.enchantId != null && !obj.enchantId.isEmpty(), bound);
            this.obj = obj;
        }

        /** Value copy, as C++ copies ItemStack structs around freely. */
        public ItemStack(ItemStack other) {
            type = other.type;
            flags = other.flags;
            creator = other.creator;
            count = other.count;
            recordId = other.recordId;
            obj = other.obj;
            ref = other.ref;
            hasEnchantment = other.hasEnchantment;
            enchantCharge = other.enchantCharge;
            maxEnchantCharge = other.maxEnchantCharge;
            enchantType = other.enchantType;
            soulId = other.soulId;
            remainingUsageTime = other.remainingUsageTime;
            hasScript = other.hasScript;
            hasItemHealth = other.hasItemHealth;
            itemHealth = other.itemHealth;
            maxItemHealth = other.maxItemHealth;
        }

        public boolean isEnchanted() {
            return (flags & FLAG_ENCHANTED) != 0;
        }

        public boolean isBound() {
            return (flags & FLAG_BOUND) != 0;
        }
    }

    /**
     * Builds the display stack for one physical entry (wire_perunit
     * T06): every per-unit field {@code stacks()} reads comes off the
     * entry itself — signed count, item charge as health
     * (class.cpp:86-92 @ f4bec41, −1 reads as maximum), enchantment
     * charge (−1 sentinel kept), soul, script presence, and light
     * remaining usage (light.cpp:208-215 @ f4bec41, −1 off lights as
     * in {@code ContainerStore}). {@code maxEnchantCharge} is the
     * caller's resolved maximum (e.g. {@code
     * ContainerStore.EnchantChargeOf.maxChargeOf}); bound stays false
     * (no bound registry in Java). {@code type} is the caller's
     * typing input — {@code Equipped} for the worn entry, else
     * {@code Normal} (null reads as {@code Normal}).
     *
     * <p>{@code ref} is the entry object itself: {@link #sameBase}
     * compares it by reference and {@link #stackingKey}'s unit tag
     * hashes its identity, which a boxed {@code unitId} cannot
     * guarantee (and unstored entries all share unitId 0).</p>
     *
     * <p>A null entry yields the empty sentinel stack.</p>
     */
    public static ItemStack fromUnit(ItemUnit unit, Object creator, ItemStack.Type type,
                                     float maxEnchantCharge) {
        if (unit == null) {
            return new ItemStack();
        }
        ItemStack stack = new ItemStack(unit.obj, creator, unit.getCount(false), false);
        stack.recordId = unit.recordId;
        stack.type = type == null ? ItemStack.Type.Normal : type;
        stack.ref = unit;
        stack.enchantCharge = unit.getEnchantmentCharge();
        stack.maxEnchantCharge = maxEnchantCharge;
        stack.soulId = unit.getSoul();
        stack.hasScript = unit.obj != null && unit.obj.scriptId != null
            && !unit.obj.scriptId.isEmpty();
        stack.hasItemHealth = CombatRules.hasItemHealth(unit.obj);
        stack.maxItemHealth = CombatRules.maxItemHealth(unit.obj);
        stack.itemHealth = unit.getCharge() == -1 ? stack.maxItemHealth : unit.getCharge();
        stack.remainingUsageTime = remainingUsageTime(unit);
        return stack;
    }

    /** {@link #fromUnit(ItemUnit, Object, ItemStack.Type, float)} with no creator token. */
    public static ItemStack fromUnit(ItemUnit unit, ItemStack.Type type, float maxEnchantCharge) {
        return fromUnit(unit, null, type, maxEnchantCharge);
    }

    // OpenMW light.cpp:208-215 @ f4bec41 (Light::getRemainingUsageTime);
    // the base Class returns -1 (class.cpp:163-166 @ f4bec41).
    private static float remainingUsageTime(ItemUnit unit) {
        if (unit.obj != null && "LIGH".equals(unit.obj.rec)) {
            return unit.getCharge() == -1
                ? (float) unit.obj.lightUsageTime : unit.getChargeFloat();
        }
        return -1f;
    }

    /** True when both stacks wrap the same physical unit (C++ mBase equality). */
    public static boolean sameBase(ItemStack left, ItemStack right) {
        if (left == right) {
            return true;
        }
        return left != null && right != null && left.ref != null && left.ref == right.ref;
    }

    /**
     * {@code ContainerStore::stacks} port (containerstore.cpp:366-401 @ f4bec41),
     * without the type check {@code operator==} adds. The C++ both-ways
     * container-store dance collapses here: Java has one stacking rule and
     * no per-owner stores.
     */
    public static boolean stacks(ItemStack left, ItemStack right) {
        if (left == null || right == null) {
            return false;
        }
        if (!recordId(left).equals(recordId(right))) {
            return false;
        }
        // If it has an enchantment, don't stack when some of the charge is already used.
        if (left.hasEnchantment) {
            float maxCharge = left.maxEnchantCharge;
            float charge1 = left.enchantCharge == -1 ? maxCharge : left.enchantCharge;
            float charge2 = right.enchantCharge == -1 ? maxCharge : right.enchantCharge;
            if (charge1 != maxCharge || charge2 != maxCharge) {
                return false;
            }
        }
        boolean differentRef = left != right
            && (left.ref == null || right.ref == null || left.ref != right.ref);
        return differentRef
            && soulId(left).equalsIgnoreCase(soulId(right))
            && left.remainingUsageTime == right.remainingUsageTime
            // Items with scripts never stack.
            && !left.hasScript
            && !right.hasScript
            // Item that is already partly used up never stacks. The C++
            // checks hasItemHealth on the left side only; kept literal.
            && (!left.hasItemHealth
                || (left.itemHealth == left.maxItemHealth && right.itemHealth == right.maxItemHealth));
    }

    /**
     * {@code operator==(ItemStack, ItemStack)} port (itemmodel.cpp:34-54
     * @ f4bec41): type must match, then same base, then stacking.
     */
    public static boolean stacksEqual(ItemStack left, ItemStack right) {
        if (left == null || right == null) {
            return false;
        }
        if (left.type != right.type) {
            return false;
        }
        if (sameBase(left, right)) {
            return true;
        }
        return stacks(left, right);
    }

    /**
     * Grouping key with the same partition as {@link #stacks} for distinct
     * units: equal keys merge, different keys never do. Two known
     * conservative splits versus OpenMW: the asymmetric no-health check
     * (a no-health stack keys apart from a full-health one) and partially
     * used units, which key uniquely per unit because OpenMW never stacks
     * them at all.
     */
    public static String stackingKey(ItemStack stack) {
        StringBuilder key = new StringBuilder(recordId(stack));
        key.append('|').append(soulId(stack).toLowerCase(Locale.ROOT));
        key.append('|').append(Integer.toHexString(Float.floatToIntBits(stack.remainingUsageTime)));
        if (!stack.hasEnchantment) {
            key.append("|noenchant");
        } else {
            float charge = stack.enchantCharge == -1 ? stack.maxEnchantCharge : stack.enchantCharge;
            key.append(charge == stack.maxEnchantCharge ? "|fullcharge" : "|partcharge:" + unitTag(stack));
        }
        key.append(stack.hasScript ? "|script:" + unitTag(stack) : "|noscript");
        if (!stack.hasItemHealth) {
            key.append("|nohealth");
        } else {
            key.append(stack.itemHealth == stack.maxItemHealth
                ? "|fullhealth" : "|parthealth:" + unitTag(stack));
        }
        return key.toString();
    }

    private static String unitTag(ItemStack stack) {
        Object tag = stack.ref != null ? stack.ref : stack;
        return Integer.toHexString(System.identityHashCode(tag));
    }

    private static String recordId(ItemStack stack) {
        return stack.recordId == null ? "" : stack.recordId;
    }

    private static String soulId(ItemStack stack) {
        return stack.soulId == null ? "" : stack.soulId;
    }

    /**
     * Group raw item ids into display labels, first-seen order kept.
     * One entry per unit goes in; "Name x3" comes out. (Formerly
     * InventoryScreen.summarize, moved with the window swap.)
     */
    public static java.util.List<String> summarizeLabels(
            java.util.List<String> ids, java.util.function.Function<String, String> nameOf) {
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (String id : ids) {
            counts.merge(id, 1, Integer::sum);
        }
        java.util.List<String> labels = new java.util.ArrayList<>(counts.size());
        for (java.util.Map.Entry<String, Integer> entry : counts.entrySet()) {
            String name = nameOf.apply(entry.getKey());
            int n = entry.getValue();
            labels.add(n > 1 ? name + " x" + n : name);
        }
        return labels;
    }
}
