package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter.FilterInputs;
import io.github.jvmmw.esm.ItemSortFilter.SortEntry;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compare ordering, charge percent, category/filter matrix, drag update. */
class ItemSortFilterTest {
    private static EsmObject obj(String rec, String id, String name) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        obj.id = id;
        obj.name = name;
        return obj;
    }

    private static ItemStack stack(EsmObject obj, int count, boolean enchanted) {
        ItemStack stack = new ItemStack(obj, null, count, false);
        if (enchanted && !stack.isEnchanted()) {
            stack.flags |= ItemStack.FLAG_ENCHANTED;
            stack.hasEnchantment = true;
        }
        return stack;
    }

    private static SortEntry entry(ItemStack stack) {
        return new SortEntry(stack, -1, 0, 0f);
    }

    private static FilterInputs inputs(boolean chargedSoulstone, boolean usable,
                                       List<String> effects, float enchantCharge,
                                       int enchantMaxCharge, boolean enchantmentFound,
                                       int apparatusType, boolean scroll, int itemHealth) {
        return new FilterInputs(chargedSoulstone, usable, effects, enchantCharge,
            enchantMaxCharge, enchantmentFound, apparatusType, scroll, itemHealth);
    }

    @Test
    void typeOrderLadder() {
        // getTypeOrder (sortfilteritemmodel.cpp:32-63).
        assertEquals(0, ItemSortFilter.getTypeOrder("WEAP"));
        assertEquals(1, ItemSortFilter.getTypeOrder("ARMO"));
        assertEquals(2, ItemSortFilter.getTypeOrder("CLOT"));
        assertEquals(3, ItemSortFilter.getTypeOrder("ALCH"));
        assertEquals(4, ItemSortFilter.getTypeOrder("INGR"));
        assertEquals(5, ItemSortFilter.getTypeOrder("APPA"));
        assertEquals(6, ItemSortFilter.getTypeOrder("BOOK"));
        assertEquals(7, ItemSortFilter.getTypeOrder("LIGH"));
        assertEquals(8, ItemSortFilter.getTypeOrder("MISC"));
        assertEquals(9, ItemSortFilter.getTypeOrder("LOCK"));
        assertEquals(10, ItemSortFilter.getTypeOrder("REPA"));
        assertEquals(11, ItemSortFilter.getTypeOrder("PROB"));
        assertEquals(Integer.MAX_VALUE, ItemSortFilter.getTypeOrder("CONT"));
        assertEquals(Integer.MAX_VALUE, ItemSortFilter.getTypeOrder(null));
    }

    @Test
    void compareTypeThenLowercaseName() {
        // Type order beats name: a weapon named "Zzz" precedes armor "Aaa".
        SortEntry weapon = entry(stack(obj("WEAP", "w1", "Zzz"), 1, false));
        SortEntry armor = entry(stack(obj("ARMO", "a1", "Aaa"), 1, false));
        assertTrue(ItemSortFilter.compare(weapon, armor, true) < 0);
        assertTrue(ItemSortFilter.compare(armor, weapon, true) > 0);

        // Same type: lowercase names decide ("iron dagger" < "iron sword").
        SortEntry dagger = entry(stack(obj("WEAP", "w2", "Iron Dagger"), 1, false));
        SortEntry sword = entry(stack(obj("WEAP", "w1", "iron Sword"), 1, false));
        assertTrue(ItemSortFilter.compare(dagger, sword, true) < 0);
    }

    @Test
    void compareSortByTypeUsesStackTypeOrdinal() {
        // Barter(0) < Equipped(1) < Normal(2) when sorting by stack type
        // (itemmodel.hpp:20-25 order, sortfilteritemmodel.cpp:79-80).
        ItemStack barter = stack(obj("MISC", "same", "Same"), 1, false);
        barter.type = ItemStack.Type.Barter;
        ItemStack normal = stack(obj("MISC", "same", "Same"), 1, false);
        assertTrue(ItemSortFilter.compare(entry(barter), entry(normal), true) < 0);
        // With the flag off, identical stacks fall through to the refId tiebreak: equal.
        assertEquals(0, ItemSortFilter.compare(entry(barter), entry(normal), false));
    }

    @Test
    void chargePercentHelperAndDescendingOrder() {
        // chargePercent: missing enchant -1, constant 101, else (int)(norm*100)
        // (sortfilteritemmodel.cpp:108-134).
        assertEquals(-1, ItemSortFilter.chargePercent(null, 0.5f));
        EsmEnchantment constant = new EsmEnchantment();
        constant.type = EsmEnchantment.CONSTANT_EFFECT;
        assertEquals(101, ItemSortFilter.chargePercent(constant, 0f));
        EsmEnchantment strikes = new EsmEnchantment();
        strikes.type = EsmEnchantment.WHEN_STRIKES;
        assertEquals(80, ItemSortFilter.chargePercent(strikes, 0.8f)); // (int)(0.8*100)
        assertEquals(33, ItemSortFilter.chargePercent(strikes, 0.333f)); // truncates

        // Descending percent: 80 before 20; constant 101 before a full 100;
        // any enchanted (0) before unenchanted (-1).
        ItemStack sword = stack(obj("WEAP", "w1", "Sword"), 1, true);
        SortEntry full = new SortEntry(sword, 100, 0, 0f);
        SortEntry most = new SortEntry(sword, 80, 0, 0f);
        SortEntry least = new SortEntry(sword, 20, 0, 0f);
        SortEntry constantEntry = new SortEntry(sword, 101, 0, 0f);
        SortEntry mundane = new SortEntry(sword, -1, 0, 0f);
        assertTrue(ItemSortFilter.compare(most, least, true) < 0);
        assertTrue(ItemSortFilter.compare(constantEntry, full, true) < 0);
        assertTrue(ItemSortFilter.compare(new SortEntry(sword, 0, 0, 0f), mundane, true) < 0);
    }

    @Test
    void compareConditionUsageValueWeightRefIdTiebreaks() {
        // All keys descending except the final refId (ascending).
        EsmObject swordObj = obj("WEAP", "sword", "Sword");
        swordObj.weaponHealth = 100;
        ItemStack sword = stack(swordObj, 1, false);
        SortEntry worn = new SortEntry(sword, -1, 30, 9f);
        SortEntry fresh = new SortEntry(sword, -1, 50, 1f);
        // Condition 50 > 30 wins before usage is even read.
        assertTrue(ItemSortFilter.compare(fresh, worn, true) < 0);

        // Same health: remaining usage 9 > 1 wins.
        SortEntry usedMore = new SortEntry(sword, -1, 50, 9f);
        assertTrue(ItemSortFilter.compare(usedMore, fresh, true) < 0);

        // Value descending, then weight descending, then refId ascending.
        EsmObject cheap = obj("MISC", "aaa", "Junk");
        cheap.value = 5;
        cheap.weight = 1f;
        EsmObject pricey = obj("MISC", "zzz", "Junk");
        pricey.value = 50;
        pricey.weight = 1f;
        assertTrue(ItemSortFilter.compare(
            entry(stack(pricey, 1, false)), entry(stack(cheap, 1, false)), true) < 0);

        EsmObject light = obj("MISC", "aaa", "Junk");
        light.value = 50;
        light.weight = 1f;
        EsmObject heavy = obj("MISC", "zzz", "Junk");
        heavy.value = 50;
        heavy.weight = 9f;
        assertTrue(ItemSortFilter.compare(
            entry(stack(heavy, 1, false)), entry(stack(light, 1, false)), true) < 0);

        // Everything equal: refId ascending decides ("aaa" < "zzz").
        EsmObject aObj = obj("MISC", "aaa", "Junk");
        aObj.value = 50;
        aObj.weight = 1f;
        EsmObject zObj = obj("MISC", "zzz", "Junk");
        zObj.value = 50;
        zObj.weight = 1f;
        assertTrue(ItemSortFilter.compare(
            entry(stack(aObj, 1, false)), entry(stack(zObj, 1, false)), true) < 0);
        assertEquals(0, ItemSortFilter.compare(
            entry(stack(aObj, 1, false)), entry(stack(aObj, 1, false)), true));
    }

    @Test
    void categoryMatrixAndEnchantedMagicBit() {
        // Category assignment + enchanted |= Magic
        // (sortfilteritemmodel.cpp:207-236).
        ItemSortFilter filter = new ItemSortFilter();
        ItemStack weapon = stack(obj("WEAP", "w", "Sword"), 1, false);
        ItemStack miscMagic = stack(obj("MISC", "m", "Charm"), 1, true);

        filter.setCategory(ItemSortFilter.CATEGORY_WEAPON);
        assertTrue(filter.filterAccepts(weapon, FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(miscMagic, FilterInputs.EMPTY));

        filter.setCategory(ItemSortFilter.CATEGORY_MAGIC);
        assertFalse(filter.filterAccepts(weapon, FilterInputs.EMPTY));
        assertTrue(filter.filterAccepts(miscMagic, FilterInputs.EMPTY)); // enchanted bit

        filter.setCategory(ItemSortFilter.CATEGORY_ALL);
        assertTrue(filter.filterAccepts(weapon, FilterInputs.EMPTY));
        assertTrue(filter.filterAccepts(miscMagic, FilterInputs.EMPTY));
    }

    @Test
    void onlyEnchantedAndRepairToolsFilters() {
        ItemSortFilter filter = new ItemSortFilter();
        ItemStack plainSword = stack(obj("WEAP", "w", "Sword"), 1, false);
        ItemStack magicSword = stack(obj("WEAP", "w2", "Sword"), 1, true);
        ItemStack hammer = stack(obj("REPA", "h", "Hammer"), 1, false);

        filter.setFilter(ItemSortFilter.FILTER_ONLY_ENCHANTED);
        assertFalse(filter.filterAccepts(plainSword, FilterInputs.EMPTY));
        assertTrue(filter.filterAccepts(magicSword, FilterInputs.EMPTY));

        filter.setFilter(ItemSortFilter.FILTER_ONLY_REPAIR_TOOLS);
        assertTrue(filter.filterAccepts(hammer, FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(plainSword, FilterInputs.EMPTY));
    }

    @Test
    void onlyChargedSoulstonesFilter() {
        // Passes only MISC with a resolved charged soul
        // (sortfilteritemmodel.cpp:273-276).
        ItemSortFilter filter = new ItemSortFilter();
        filter.setFilter(ItemSortFilter.FILTER_ONLY_CHARGED_SOULSTONES);
        ItemStack gem = stack(obj("MISC", "gem", "Soul Gem"), 1, false);
        ItemStack sword = stack(obj("WEAP", "w", "Sword"), 1, false);
        assertTrue(filter.filterAccepts(gem, inputs(true, false, List.of(), -1f, 0, false, -1, false, 0)));
        assertFalse(filter.filterAccepts(gem, inputs(false, false, List.of(), -1f, 0, false, -1, false, 0)));
        assertFalse(filter.filterAccepts(sword, inputs(true, false, List.of(), -1f, 0, false, -1, false, 0)));
    }

    @Test
    void onlyEnchantableAndScrollRule() {
        // Unenchanted ARMO/CLOT/WEAP/BOOK pass; enchanted or other types
        // fail; books additionally need the scroll flag
        // (sortfilteritemmodel.cpp:279-286).
        ItemSortFilter filter = new ItemSortFilter();
        filter.setFilter(ItemSortFilter.FILTER_ONLY_ENCHANTABLE);
        assertTrue(filter.filterAccepts(stack(obj("ARMO", "a", "Helm"), 1, false), FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(stack(obj("ARMO", "a", "Helm"), 1, true), FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(stack(obj("MISC", "m", "Junk"), 1, false), FilterInputs.EMPTY));

        ItemStack book = stack(obj("BOOK", "b", "Tome"), 1, false);
        assertTrue(filter.filterAccepts(book, inputs(false, false, List.of(), -1f, 0, false, -1, true, 0)));
        assertFalse(filter.filterAccepts(book, inputs(false, false, List.of(), -1f, 0, false, -1, false, 0)));
    }

    @Test
    void usableRepairableRechargeableFilters() {
        ItemSortFilter filter = new ItemSortFilter();
        EsmObject swordObj = obj("WEAP", "w", "Sword");
        swordObj.weaponHealth = 100;
        ItemStack sword = stack(swordObj, 1, false);
        ItemStack magicSword = stack(swordObj, 1, true);

        // OnlyUsableItems reads the resolved usable input (288-293).
        filter.setFilter(ItemSortFilter.FILTER_ONLY_USABLE_ITEMS);
        assertTrue(filter.filterAccepts(sword, inputs(false, true, List.of(), -1f, 0, false, -1, false, 0)));
        assertFalse(filter.filterAccepts(sword, FilterInputs.EMPTY));

        // OnlyRepairable: has health, damaged, WEAP/ARMO (295-299).
        filter.setFilter(ItemSortFilter.FILTER_ONLY_REPAIRABLE);
        assertTrue(filter.filterAccepts(sword, inputs(false, false, List.of(), -1f, 0, false, -1, false, 40)));
        assertFalse(filter.filterAccepts(sword, inputs(false, false, List.of(), -1f, 0, false, -1, false, 100)));
        ItemStack robe = stack(obj("CLOT", "r", "Robe"), 1, false);
        assertFalse(filter.filterAccepts(robe, inputs(false, false, List.of(), -1f, 0, false, -1, false, 0)));

        // OnlyRechargable: enchanted, enchantment found, charge neither
        // untouched (-1) nor full (301-319).
        filter.setFilter(ItemSortFilter.FILTER_ONLY_RECHARGEABLE);
        assertTrue(filter.filterAccepts(magicSword, inputs(false, false, List.of(), 10f, 100, true, -1, false, 0)));
        assertFalse(filter.filterAccepts(magicSword, inputs(false, false, List.of(), 100f, 100, true, -1, false, 0)));
        assertFalse(filter.filterAccepts(magicSword, inputs(false, false, List.of(), -1f, 100, true, -1, false, 0)));
        assertFalse(filter.filterAccepts(magicSword, inputs(false, false, List.of(), 10f, 100, false, -1, false, 0)));
        assertFalse(filter.filterAccepts(sword, inputs(false, false, List.of(), 10f, 100, true, -1, false, 0)));
    }

    @Test
    void alchemyToolsApparatusAndNameFilters() {
        ItemSortFilter filter = new ItemSortFilter();
        ItemStack alembic = stack(obj("APPA", "ap", "Alembic"), 1, false);
        // Apparatus type 0 here (mortar=0 in AADT); filter -1 accepts any
        // (sortfilteritemmodel.cpp:321-329).
        filter.setFilter(ItemSortFilter.FILTER_ONLY_ALCHEMY_TOOLS);
        assertTrue(filter.filterAccepts(alembic, inputs(false, false, List.of(), -1f, 0, false, 0, false, 0)));
        filter.setApparatusTypeFilter(0);
        assertTrue(filter.filterAccepts(alembic, inputs(false, false, List.of(), -1f, 0, false, 0, false, 0)));
        assertFalse(filter.filterAccepts(alembic, inputs(false, false, List.of(), -1f, 0, false, 1, false, 0)));
        ItemStack sword = stack(obj("WEAP", "w", "Sword"), 1, false);
        assertFalse(filter.filterAccepts(sword, inputs(false, false, List.of(), -1f, 0, false, 0, false, 0)));

        // Trailing name filter: lowercased substring (331-333, setters 362-365).
        filter.setFilter(0);
        filter.setApparatusTypeFilter(-1);
        filter.setNameFilter("SWO");
        assertEquals("swo", filter.nameFilter());
        assertTrue(filter.filterAccepts(sword, FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(alembic, FilterInputs.EMPTY));
    }

    @Test
    void onlyIngredientsBranchAndMutualExclusion() {
        // The ingredient branch returns early: name XOR effect filter,
        // both set throws, as in C++ (sortfilteritemmodel.cpp:238-269).
        ItemSortFilter filter = new ItemSortFilter();
        filter.setFilter(ItemSortFilter.FILTER_ONLY_INGREDIENTS);
        ItemStack herb = stack(obj("INGR", "h", "Moon Herb"), 1, false);
        ItemStack sword = stack(obj("WEAP", "w", "Sword"), 1, false);
        assertTrue(filter.filterAccepts(herb, FilterInputs.EMPTY));
        assertFalse(filter.filterAccepts(sword, FilterInputs.EMPTY));

        filter.setNameFilter("herb");
        assertTrue(filter.filterAccepts(herb, FilterInputs.EMPTY));
        filter.setNameFilter("rock");
        assertFalse(filter.filterAccepts(herb, FilterInputs.EMPTY));
        filter.setNameFilter("");

        filter.setEffectFilter("heal");
        assertTrue(filter.filterAccepts(herb,
            inputs(false, false, List.of("Restore Health", "Shield"), -1f, 0, false, -1, false, 0)));
        assertFalse(filter.filterAccepts(herb,
            inputs(false, false, List.of("Shield"), -1f, 0, false, -1, false, 0)));

        filter.setNameFilter("herb");
        assertThrows(IllegalStateException.class, () -> filter.filterAccepts(herb, FilterInputs.EMPTY));
    }

    @Test
    void updateSubtractsDragSortsAndGuardsOverdraw() {
        // update (377-405): drag counts subtracted, zero stacks dropped,
        // Compare sort applied; over-drag throws.
        ItemSortFilter filter = new ItemSortFilter();
        ItemStack swords = new ItemStack(obj("WEAP", "sword", "Sword"), null, 5, false);
        ItemStack potions = new ItemStack(obj("ALCH", "potion", "Potion"), null, 2, false);
        filter.addDragItem(swords, 2);
        List<ItemStack> shown = filter.update(List.of(swords, potions), null, null);
        // WEAP(0) sorts before ALCH(3); sword count 5 - 2 = 3.
        assertEquals(2, shown.size());
        assertEquals("sword", shown.get(0).recordId);
        assertEquals(3, shown.get(0).count);
        assertEquals(5, swords.count); // source untouched

        filter.clearDragItems();
        filter.addDragItem(swords, 5);
        shown = filter.update(List.of(swords, potions), null, null);
        assertEquals(1, shown.size()); // fully dragged sword stack hidden
        assertEquals("potion", shown.get(0).recordId);

        filter.clearDragItems();
        filter.addDragItem(swords, 6);
        assertThrows(IllegalStateException.class,
            () -> filter.update(List.of(swords), null, null));
    }

    @Test
    void defaultsMatchCtor() {
        // SortFilterItemModel ctor: Category_All, filter 0, sortByType
        // true, apparatus filter -1 (sortfilteritemmodel.cpp:179-186).
        ItemSortFilter filter = new ItemSortFilter();
        assertEquals(ItemSortFilter.CATEGORY_ALL, filter.category());
        assertEquals(0, filter.filter());
        assertTrue(filter.sortByType());
        assertEquals(-1, filter.apparatusTypeFilter());
        assertEquals("", filter.nameFilter());
        assertEquals("", filter.effectFilter());
        filter.setSortByType(false);
        assertFalse(filter.sortByType());
    }
}
