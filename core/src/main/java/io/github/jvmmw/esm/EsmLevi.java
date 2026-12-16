/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * An item leveled list: NPC and container inventory entries that name a
 * list instead of a concrete item (the generic town guard's
 * "Imperial Guard Random Weapon" is the famous one). The list is rolled
 * once per actor/container instance at load, at the player's level.
 * {@code Each} is bit 0 (re-roll per extra copy in a container) and
 * {@code AllLevels} is bit 1 — the reverse of the creature list's bit,
 * per the file format.
 */
public final class EsmLevi {
    /** Select a new item each time the list is instantiated. */
    public static final int EACH = 0x01;
    /** Include every entry at or below the player, not only the closest band. */
    public static final int ALL_LEVELS = 0x02;

    public String id = "";
    public int flags;
    public int chanceNone;
    public final List<Entry> entries = new ArrayList<>();

    public boolean allLevels() {
        return (flags & ALL_LEVELS) != 0;
    }

    public static final class Entry {
        public String id = "";
        public int level;
    }

    /**
     * Roll one item id (lowercase) from {@code listId}, or null when the
     * list rolls none. Mirrors OpenMW {@code getLevelledItem}: chance-none
     * first, then a uniform pick among entries at the highest band the
     * player reaches (every band when AllLevels), recursing when the pick
     * is itself a list. A pick naming no loaded record or list gives null.
     */
    public static String pick(Map<String, EsmLevi> levis, Map<String, EsmObject> objects,
                              String listId, int playerLevel, Random rng) {
        String id = listId.toLowerCase(Locale.ROOT);
        for (int depth = 0; depth < 8; depth++) {
            EsmLevi list = levis.get(id);
            if (list == null) {
                return null;
            }
            if (rng.nextInt(100) < list.chanceNone) {
                return null;
            }
            int highest = 0;
            for (Entry entry : list.entries) {
                if (entry.level > highest && entry.level <= playerLevel) {
                    highest = entry.level;
                }
            }
            List<String> candidates = new ArrayList<>();
            for (Entry entry : list.entries) {
                if (entry.level <= playerLevel && (list.allLevels() || entry.level == highest)) {
                    candidates.add(entry.id.toLowerCase(Locale.ROOT));
                }
            }
            if (candidates.isEmpty()) {
                return null;
            }
            id = candidates.get(rng.nextInt(candidates.size()));
            if (!levis.containsKey(id)) {
                return objects.containsKey(id) ? id : null;
            }
        }
        return null;
    }
}
