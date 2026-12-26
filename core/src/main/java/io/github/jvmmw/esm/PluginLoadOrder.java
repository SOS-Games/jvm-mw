package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure load-order rules for content (plugin) files: validation,
 * stable repair, moves, and saved-order merging. No file I/O here;
 * the integrator discovers files and their {@code TES3} header
 * masters, feeds them in, and persists {@link #contentNames}.
 *
 * <p>Upstream anchors @ f4bec41: the launcher content list is
 * loaded in list order (worldimp.cpp:2784-2798
 * {@code World::loadContentFiles}, missing file throws at
 * :2792-2796); duplicates abort the launch (main.cpp:113-121);
 * each file's header masters resolve only against earlier files
 * (esmreader.cpp:67-88 {@code resolveParentFileIndices}, filename
 * compared case-insensitively at :78-80) and a master that resolves
 * to the file's own index throws "not available or has been loaded
 * in the wrong order" (esmloader.cpp:48-55); later files override
 * earlier records (store.cpp:213-215 {@code insert_or_assign}).
 * Header shape: loadtes3.hpp:39-51 ({@code MasterData} name+size
 * per {@code MAST}). Java today reads none of this:
 * {@code EsmReader.open} skips the {@code TES3} header unread and
 * only {@code PluginGmsts} consumes the cfg content order (GMST
 * merge, later wins); this class is the ordering half those
 * readers will share.
 *
 * <p>Name matching is by normalized key ({@link #normalize}):
 * trimmed, unquoted, basename, lowercased — the upstream
 * filename comparison (esmreader.cpp:78-80, esmloader.cpp:77).
 * Display names keep their original case everywhere.
 */
public final class PluginLoadOrder {

    /** Plugin header masters that violate a proposed order, in check order. */
    public enum ViolationKind {
        DUPLICATE_PLUGIN, MISSING_MASTER, MASTER_AFTER_DEPENDENT, SELF_MASTER, CYCLE
    }

    /**
     * One content file: display name plus the master names its
     * header declares, as written. Masters are copied defensively;
     * null reads as none.
     */
    public record Plugin(String name, List<String> masters) {
        public Plugin {
            Objects.requireNonNull(name, "name");
            masters = masters == null ? List.of() : List.copyOf(masters);
        }

        /** A plugin with no declared masters. */
        public static Plugin of(String name) {
            return new Plugin(name, List.of());
        }
    }

    /**
     * One ordering problem. {@code plugin} is the offending file's
     * name as given; {@code master} is the master name as written
     * in that file's header (the plugin's own name for
     * {@link ViolationKind#DUPLICATE_PLUGIN}).
     */
    public record Violation(ViolationKind kind, String plugin, String master) {
    }

    /** Validation outcome over one proposed (enabled) sequence. */
    public record Validation(List<Violation> violations) {
        public Validation {
            violations = violations == null ? List.of() : List.copyOf(violations);
        }

        public boolean isValid() {
            return violations.isEmpty();
        }
    }

    /**
     * Repair outcome: the reordered plugins plus every violation
     * that survives repair (duplicates dropped, missing/self
     * masters, cycle members left in place).
     */
    public record Repair(List<Plugin> order, List<Violation> remaining) {
        public Repair {
            order = order == null ? List.of() : List.copyOf(order);
            remaining = remaining == null ? List.of() : List.copyOf(remaining);
        }
    }

    private PluginLoadOrder() {
    }

    /** Matching key: trimmed, unquoted, basename, lowercased (esmreader.cpp:78-80 @ f4bec41). */
    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slash >= 0) {
            trimmed = trimmed.substring(slash + 1);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /**
     * True for files the content loader treats as plugins
     * (worldimp.cpp:2775-2779 @ f4bec41: .esm/.esp/.omwgame/
     * .omwaddon/.project). .omwscripts files ride the same content
     * list upstream but load through a separate loader
     * (worldimp.cpp:2781-2782), so they are not plugins here.
     */
    public static boolean isPluginFile(String name) {
        String key = normalize(name);
        return key.endsWith(".esm") || key.endsWith(".esp")
            || key.endsWith(".omwaddon") || key.endsWith(".omwgame")
            || key.endsWith(".project");
    }

    /**
     * Checks one proposed load sequence (enabled files only, in
     * load order): duplicates, self/missing/late masters, and
     * master cycles. Violations come back in sequence order;
     * cycle violations follow the per-file checks. A master that
     * is present but disabled upstream never reaches this method —
     * the caller passes the enabled sequence, where the master
     * reads as missing, exactly the esmloader throw
     * (esmloader.cpp:50-55 @ f4bec41).
     */
    public static Validation validate(List<Plugin> ordered) {
        List<Plugin> plugins = ordered == null ? List.of() : ordered;
        Map<String, Integer> indexByKey = firstIndexByKey(plugins);
        List<Violation> violations = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < plugins.size(); i++) {
            Plugin plugin = plugins.get(i);
            String key = normalize(plugin.name());
            if (!seen.add(key)) {
                violations.add(new Violation(ViolationKind.DUPLICATE_PLUGIN, plugin.name(), plugin.name()));
            }
            Set<String> seenMasters = new LinkedHashSet<>();
            for (String master : plugin.masters()) {
                String masterKey = normalize(master);
                if (!seenMasters.add(masterKey)) {
                    continue;
                }
                Integer masterIndex = indexByKey.get(masterKey);
                if (masterKey.equals(key)) {
                    violations.add(new Violation(ViolationKind.SELF_MASTER, plugin.name(), master));
                } else if (masterIndex == null) {
                    violations.add(new Violation(ViolationKind.MISSING_MASTER, plugin.name(), master));
                } else if (masterIndex > i) {
                    violations.add(new Violation(ViolationKind.MASTER_AFTER_DEPENDENT, plugin.name(), master));
                }
            }
        }
        violations.addAll(cycleViolations(plugins, indexByKey));
        return new Validation(violations);
    }

    /**
     * Stable masters-first reorder: every present master lands
     * before its dependents while unrelated files keep their
     * relative order. Duplicates drop after the first occurrence.
     * Missing and self masters are ignored as edges (a self-loop
     * cannot be ordered); cycle members stay in their original
     * relative order at the tail. {@code remaining} reports what
     * repair could not fix: dropped duplicates plus a fresh
     * {@link #validate} of the result.
     */
    public static Repair repair(List<Plugin> ordered) {
        List<Plugin> plugins = ordered == null ? List.of() : ordered;
        List<Plugin> deduped = new ArrayList<>();
        List<Violation> remaining = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Plugin plugin : plugins) {
            if (seen.add(normalize(plugin.name()))) {
                deduped.add(plugin);
            } else {
                remaining.add(new Violation(ViolationKind.DUPLICATE_PLUGIN, plugin.name(), plugin.name()));
            }
        }
        Map<String, Integer> indexByKey = firstIndexByKey(deduped);
        Map<String, Set<String>> presentMasters = new LinkedHashMap<>();
        for (Plugin plugin : deduped) {
            String key = normalize(plugin.name());
            Set<String> masters = new LinkedHashSet<>();
            for (String master : plugin.masters()) {
                String masterKey = normalize(master);
                if (!masterKey.equals(key) && indexByKey.containsKey(masterKey)) {
                    masters.add(masterKey);
                }
            }
            presentMasters.put(key, masters);
        }
        List<Plugin> repaired = new ArrayList<>(deduped.size());
        Set<String> emitted = new LinkedHashSet<>();
        while (repaired.size() < deduped.size()) {
            Plugin pick = null;
            for (Plugin plugin : deduped) {
                String key = normalize(plugin.name());
                if (!emitted.contains(key) && emitted.containsAll(presentMasters.get(key))) {
                    pick = plugin;
                    break;
                }
            }
            if (pick == null) {
                // Cycle tail: keep the rest in original relative order.
                for (Plugin plugin : deduped) {
                    if (!emitted.contains(normalize(plugin.name()))) {
                        repaired.add(plugin);
                    }
                }
                break;
            }
            repaired.add(pick);
            emitted.add(normalize(pick.name()));
        }
        remaining.addAll(validate(repaired).violations());
        return new Repair(repaired, remaining);
    }

    /**
     * The enabled subsequence of {@code plugins}, in display
     * order. {@code enabled} holds names or normalized keys in
     * any mix (normalized here); null means every file is enabled,
     * an empty set means none. Unrepaired: run {@link #repair}
     * when the sequence needs fixing.
     */
    public static List<Plugin> enabledOrder(List<Plugin> plugins, Set<String> enabled) {
        List<Plugin> all = plugins == null ? List.of() : plugins;
        if (enabled == null) {
            return new ArrayList<>(all);
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String name : enabled) {
            keys.add(normalize(name));
        }
        List<Plugin> out = new ArrayList<>();
        for (Plugin plugin : all) {
            if (keys.contains(normalize(plugin.name()))) {
                out.add(plugin);
            }
        }
        return out;
    }

    /** Content names in load order, original case — the saved {@code content} value. */
    public static List<String> contentNames(List<Plugin> orderedEnabled) {
        List<Plugin> plugins = orderedEnabled == null ? List.of() : orderedEnabled;
        List<String> names = new ArrayList<>(plugins.size());
        for (Plugin plugin : plugins) {
            names.add(plugin.name());
        }
        return names;
    }

    /**
     * Saved-order merge for the settings seam: saved names first
     * (first occurrence wins, saved-but-missing dropped), then
     * newly discovered files in discovery order. Upstream aborts
     * on duplicate content at launch (main.cpp:113-121 @ f4bec41);
     * saved data is user state, so merging dedupes instead of
     * failing and the loader still sees a clean list.
     */
    public static List<Plugin> mergeSavedOrder(List<Plugin> discovered, List<String> savedNames) {
        List<Plugin> files = discovered == null ? List.of() : discovered;
        Map<String, Plugin> byKey = new LinkedHashMap<>();
        for (Plugin plugin : files) {
            byKey.putIfAbsent(normalize(plugin.name()), plugin);
        }
        List<Plugin> out = new ArrayList<>(files.size());
        Set<String> taken = new LinkedHashSet<>();
        if (savedNames != null) {
            for (String saved : savedNames) {
                String key = normalize(saved);
                Plugin plugin = byKey.get(key);
                if (plugin != null && taken.add(key)) {
                    out.add(plugin);
                }
            }
        }
        for (Plugin plugin : files) {
            if (taken.add(normalize(plugin.name()))) {
                out.add(plugin);
            }
        }
        return out;
    }

    /** One step toward the front; first/unknown files stay (copy returned). */
    public static List<Plugin> moveUp(List<Plugin> order, String name) {
        List<Plugin> plugins = order == null ? List.of() : order;
        int index = indexOfKey(plugins, name);
        if (index <= 0) {
            return new ArrayList<>(plugins);
        }
        return moveTo(plugins, name, index - 1);
    }

    /** One step toward the back; last/unknown files stay (copy returned). */
    public static List<Plugin> moveDown(List<Plugin> order, String name) {
        List<Plugin> plugins = order == null ? List.of() : order;
        int index = indexOfKey(plugins, name);
        if (index < 0 || index >= plugins.size() - 1) {
            return new ArrayList<>(plugins);
        }
        return moveTo(plugins, name, index + 1);
    }

    /**
     * Moves the named file so it ends at {@code index} in the
     * result, clamped to the list bounds. Unknown names return
     * an unchanged copy. Matching is by normalized key, first
     * occurrence (esmreader.cpp:80 @ f4bec41).
     */
    public static List<Plugin> moveTo(List<Plugin> order, String name, int index) {
        List<Plugin> plugins = order == null ? List.of() : order;
        List<Plugin> out = new ArrayList<>(plugins);
        int from = indexOfKey(out, name);
        if (from < 0) {
            return out;
        }
        Plugin moved = out.remove(from);
        int to = Math.max(0, Math.min(index, out.size()));
        out.add(to, moved);
        return out;
    }

    private static Map<String, Integer> firstIndexByKey(List<Plugin> plugins) {
        Map<String, Integer> indexByKey = new LinkedHashMap<>();
        for (int i = 0; i < plugins.size(); i++) {
            indexByKey.putIfAbsent(normalize(plugins.get(i).name()), i);
        }
        return indexByKey;
    }

    private static int indexOfKey(List<Plugin> plugins, String name) {
        String key = normalize(name);
        for (int i = 0; i < plugins.size(); i++) {
            if (normalize(plugins.get(i).name()).equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /** DFS back-edge scan over present, non-self master edges; one violation per closing edge. */
    private static List<Violation> cycleViolations(List<Plugin> plugins, Map<String, Integer> indexByKey) {
        Map<String, Plugin> byKey = new LinkedHashMap<>();
        for (Plugin plugin : plugins) {
            byKey.putIfAbsent(normalize(plugin.name()), plugin);
        }
        Map<String, Integer> state = new LinkedHashMap<>(); // absent=white, 1=gray, 2=black
        List<Violation> violations = new ArrayList<>();
        for (String key : byKey.keySet()) {
            visit(key, byKey, state, violations);
        }
        return violations;
    }

    private static void visit(String key, Map<String, Plugin> byKey,
                              Map<String, Integer> state, List<Violation> violations) {
        if (state.containsKey(key)) {
            return;
        }
        state.put(key, 1);
        Plugin plugin = byKey.get(key);
        Set<String> seenMasters = new LinkedHashSet<>();
        for (String master : plugin.masters()) {
            String masterKey = normalize(master);
            if (masterKey.equals(key) || !seenMasters.add(masterKey) || !byKey.containsKey(masterKey)) {
                continue;
            }
            Integer masterState = state.get(masterKey);
            if (masterState != null && masterState == 1) {
                violations.add(new Violation(ViolationKind.CYCLE, plugin.name(), master));
            } else if (masterState == null) {
                visit(masterKey, byKey, state, violations);
            }
        }
        state.put(key, 2);
    }
}
