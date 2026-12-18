/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.List;
import java.util.Locale;

import io.github.jvmmw.esm.ContainerStore.EnchantChargeOf;
import io.github.jvmmw.esm.EsmObject.ContItem;

/**
 * Template inventory fill, ported from
 * {@code ContainerStore::fill/fillNonRandom/addInitialItem/
 * addInitialItemImp} (containerstore.cpp:709-786 @ f4bec41):
 * template {@link ContItem} lists become store entries, scripted
 * items split one by one so no scripted stack forms, and leveled
 * items roll through an injected roll function. The seed and
 * resolved-flag arms (:717, :722, :729) have no Java surface —
 * fills are eager here — and an unresolvable id skips silently
 * where OpenMW warns (:751-754).
 */
public final class ItemStoreFill {
    /** Record and list resolution (the ManualRef / ESMStore lookups of :739, :764). */
    public interface Resolver {
        /** The object record for a lowercase id, or null when it does not resolve. */
        EsmObject resolve(String recordId);

        /** The leveled list for a lowercase id, or null when the id is no list. */
        EsmLevi levelledList(String recordId);
    }

    /** One leveled-list roll (getLevelledItem, containerstore.cpp:774 @ f4bec41). */
    @FunctionalInterface
    public interface LevelledRoll {
        /** The picked lowercase item id, or null/empty when the list rolls none. */
        String rollLevelled(String listId);
    }

    private ItemStoreFill() {
    }

    // OpenMW containerstore.cpp:709-718 @ f4bec41 (fill)
    public static void fill(ContainerStore store, List<ContItem> items, String owner,
                            Resolver resolver, LevelledRoll roll, EnchantChargeOf maxChargeOf) {
        if (items != null) {
            for (ContItem item : items) {
                addInitialItem(store, item.item, owner, item.count, resolver, roll, maxChargeOf, true);
            }
        }
        store.flagAsModified();
    }

    // OpenMW containerstore.cpp:720-730 @ f4bec41 (fillNonRandom:
    // the null-roll arm skips leveled lists in addInitialItemImp)
    public static void fillNonRandom(ContainerStore store, List<ContItem> items, String owner,
                                     Resolver resolver, EnchantChargeOf maxChargeOf) {
        if (items != null) {
            for (ContItem item : items) {
                addInitialItem(store, item.item, owner, item.count, resolver, null, maxChargeOf, true);
            }
        }
        store.flagAsModified();
    }

    // OpenMW containerstore.cpp:732-755 @ f4bec41 (addInitialItem)
    private static void addInitialItem(ContainerStore store, String id, String owner, int count,
                                       Resolver resolver, LevelledRoll roll,
                                       EnchantChargeOf maxChargeOf, boolean topLevel) {
        if (count == 0) {
            return; // Don't restock with nothing.
        }
        if (id == null || resolver == null) {
            return;
        }
        String wanted = id.toLowerCase(Locale.ROOT);
        EsmLevi levList = resolver.levelledList(wanted);
        EsmObject obj = levList == null ? resolver.resolve(wanted) : null;
        if (levList == null && obj == null) {
            return; // unresolvable: OpenMW warns and continues (:751-754)
        }
        boolean scripted = obj != null && obj.scriptId != null && !obj.scriptId.isEmpty();
        if (!scripted) {
            addInitialItemImp(store, wanted, obj, levList, owner, count, resolver, roll, maxChargeOf, topLevel);
        } else {
            // Adding just one item per time to make sure there isn't a stack of scripted items
            for (int i = 0; i < Math.abs(count); i++) {
                addInitialItemImp(store, wanted, obj, null, owner, count < 0 ? -1 : 1,
                    resolver, roll, maxChargeOf, topLevel);
            }
        }
    }

    // OpenMW containerstore.cpp:757-786 @ f4bec41 (addInitialItemImp)
    private static void addInitialItemImp(ContainerStore store, String id, EsmObject obj, EsmLevi levList,
                                          String owner, int count, Resolver resolver, LevelledRoll roll,
                                          EnchantChargeOf maxChargeOf, boolean topLevel) {
        if (levList != null) {
            if (roll == null) {
                return;
            }
            if (topLevel && Math.abs(count) > 1 && (levList.flags & EsmLevi.EACH) != 0) {
                for (int i = 0; i < Math.abs(count); ++i) {
                    addInitialItem(store, id, owner, count > 0 ? 1 : -1, resolver, roll, maxChargeOf, true);
                }
                return;
            }
            String itemId = roll.rollLevelled(id);
            if (itemId == null || itemId.isEmpty()) {
                return;
            }
            addInitialItem(store, itemId, owner, count, resolver, roll, maxChargeOf, false);
            return;
        }
        ItemUnit prototype = new ItemUnit(id, obj, count);
        prototype.setOwner(owner);
        store.addImp(prototype, count, maxChargeOf);
    }
}
