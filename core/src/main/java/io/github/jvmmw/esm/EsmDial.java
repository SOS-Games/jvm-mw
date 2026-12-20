package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One DIAL record: a dialogue topic (or greeting, persuasion,
 * journal) plus the INFO lines that belong to it, in chain
 * order (see {@link #insertInfo}).
 */
public final class EsmDial {
    public static final int TYPE_TOPIC = 0;
    public static final int TYPE_VOICE = 1;
    public static final int TYPE_GREETING = 2;
    public static final int TYPE_PERSUASION = 3;
    public static final int TYPE_JOURNAL = 4;
    public static final int TYPE_UNKNOWN = -1;

    public String id = "";
    public int type = TYPE_UNKNOWN;
    public final List<EsmDialInfo> infos = new ArrayList<>();

    /** Lowercase INFO id -> positioned record (infoorder.hpp:25 @ f4bec41). */
    private final Map<String, EsmDialInfo> byId = new LinkedHashMap<>();
    /** Lowercase ids currently flagged deleted; pruned by {@link #removeDeleted}. */
    private final Set<String> deletedIds = new HashSet<>();

    // OpenMW infoorder.hpp:20-59 @ f4bec41
    public void insertInfo(EsmDialInfo value, boolean deleted) {
        String key = value.id.toLowerCase(Locale.ROOT);
        String prev = value.prev == null ? "" : value.prev;
        value.deleted = deleted;
        EsmDialInfo existing = byId.get(key);
        if (existing != null && prev(existing).equals(prev)) {
            infos.set(infos.indexOf(existing), value);
            byId.put(key, value);
            trackDeleted(key, deleted);
            return;
        }
        int insertAt;
        if (prev.isEmpty()) {
            insertAt = 0;
        } else {
            EsmDialInfo anchor = byId.get(prev.toLowerCase(Locale.ROOT));
            insertAt = anchor != null ? infos.indexOf(anchor) + 1 : infos.size();
        }
        if (existing == null) {
            infos.add(insertAt, value);
        } else {
            int oldAt = infos.indexOf(existing);
            infos.remove(oldAt);
            if (oldAt < insertAt) {
                insertAt--;
            }
            infos.add(insertAt, value);
        }
        byId.put(key, value);
        trackDeleted(key, deleted);
    }

    private void trackDeleted(String key, boolean deleted) {
        if (deleted) {
            deletedIds.add(key);
        } else {
            deletedIds.remove(key);
        }
    }

    private static String prev(EsmDialInfo info) {
        return info.prev == null ? "" : info.prev;
    }

    // OpenMW infoorder.hpp:72-85 @ f4bec41
    public void removeDeleted() {
        if (deletedIds.isEmpty()) {
            return;
        }
        infos.removeIf(info -> deletedIds.contains(info.id.toLowerCase(Locale.ROOT)));
        for (String key : deletedIds) {
            byId.remove(key);
        }
        deletedIds.clear();
    }
}
