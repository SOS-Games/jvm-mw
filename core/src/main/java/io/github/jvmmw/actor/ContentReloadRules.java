package io.github.jvmmw.actor;

import io.github.jvmmw.esm.PluginLoadOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure decisions for applying a load-order change without a
 * restart: given the ordered content names before and after an
 * edit, plus the currently loaded cell, decide whether the
 * merged content must be rebuilt and whether the live cell must
 * reload under the new merge. No file I/O, no app state here;
 * the integrator rebuilds {@code EsmFile.loadAllPaths} content,
 * re-points the Lua ESM at it, re-applies GMSTs, and requests
 * the reload key this plan returns.
 *
 * <p>Upstream applies the content order at boot only — the
 * launcher list loads verbatim in order
 * (worldimp.cpp:2784-2798 {@code World::loadContentFiles}
 * @ f4bec41) — so hot reload is a Java-only bonus with no
 * upstream counterpart to mirror. The reload keys copy the
 * app's private formats verbatim: {@code "cell:" + name} for
 * interiors and {@code "ext:" + gridX + "," + gridY} for
 * exteriors ({@code JvmMwApp.CELL_PREFIX}/{@code EXT_PREFIX}),
 * the same strings {@code requestLoad} consumes.
 *
 * <p>Only the decision is made here. Rebuilding (build the new
 * merge first, swap on success, keep the old merge on failure)
 * and everything downstream — GMST re-apply via
 * {@code PluginGmsts.applyOverrides} over the rebuilt ordered
 * names — stays with the integrator, gated on
 * {@link Plan#rebuild()}. Session state that survives a cell
 * swap survives this reload the same way: the integrator
 * retains it across the {@code requestLoad} exactly as a door
 * travel does, and never resets it for a content rebuild.
 */
public final class ContentReloadRules {

    /** Interior reload-key prefix; mirrors {@code JvmMwApp.CELL_PREFIX}. */
    public static final String CELL_PREFIX = "cell:";

    /** Exterior reload-key prefix; mirrors {@code JvmMwApp.EXT_PREFIX}. */
    public static final String EXT_PREFIX = "ext:";

    /** What applying one load-order edit requires. */
    public enum Action {
        /** Lists equal under normalized keys: keep the live merge, touch nothing. */
        NO_CHANGE,
        /** Lists differ and validate: rebuild the merge; no cell is loaded to reload. */
        REBUILD_ONLY,
        /** Lists differ and validate: rebuild the merge, then reload the live cell by key. */
        REBUILD_AND_RELOAD_CELL,
        /** New list fails validation: keep the old merge and cell; report the violations. */
        REJECTED_KEEP_OLD
    }

    /**
     * The cell a reload would target: an interior by name or an
     * exterior by grid, plus whether a cell is loaded at all.
     * Mirrors the save descriptor shape ({@code interior} flag,
     * {@code name}, {@code gridX}/{@code gridY}); the integrator
     * maps its live cell state onto this record. A null cell
     * reads as {@link #none()}.
     */
    public record CurrentCell(boolean interior, String name, int gridX, int gridY, boolean loaded) {
        public CurrentCell {
            name = name == null ? "" : name;
        }

        /** No cell loaded (menu/boot): a rebuild never reloads anything. */
        public static CurrentCell none() {
            return new CurrentCell(false, "", 0, 0, false);
        }

        /** Loaded interior named {@code name} (blank names cannot form a key). */
        public static CurrentCell interior(String name) {
            return new CurrentCell(true, name, 0, 0, true);
        }

        /** Loaded exterior at TES grid {@code (gridX, gridY)}. */
        public static CurrentCell exterior(int gridX, int gridY) {
            return new CurrentCell(false, "", gridX, gridY, true);
        }

        /**
         * The exact {@code requestLoad} key for this cell, or
         * null when unloaded — or for a loaded interior with a
         * blank name, which has no key to request.
         */
        public String reloadKey() {
            if (!loaded) {
                return null;
            }
            if (interior) {
                return name.isBlank() ? null : CELL_PREFIX + name;
            }
            return EXT_PREFIX + gridX + "," + gridY;
        }
    }

    /**
     * One edit's outcome. {@code orderedNames} is the effective
     * order after the edit: the new list on a rebuild, the old
     * list when nothing changes or the edit is rejected — the
     * names the live merge was (or stays) built from, original
     * case, blanks dropped. {@code reloadKey} is non-null only
     * for {@link Action#REBUILD_AND_RELOAD_CELL}.
     * {@code reapplyGmsts} is true exactly on rebuilds: GMSTs
     * layer in the same order the records merged in, so any
     * rebuild re-applies them over {@code orderedNames}.
     * {@code violations} is non-empty only on
     * {@link Action#REJECTED_KEEP_OLD}.
     */
    public record Plan(Action action, List<String> orderedNames, String reloadKey,
                       boolean reapplyGmsts, List<PluginLoadOrder.Violation> violations) {
        public Plan {
            Objects.requireNonNull(action, "action");
            orderedNames = orderedNames == null ? List.of() : List.copyOf(orderedNames);
            violations = violations == null ? List.of() : List.copyOf(violations);
        }

        /** True when the merged content must be rebuilt before anything else. */
        public boolean rebuild() {
            return action == Action.REBUILD_ONLY || action == Action.REBUILD_AND_RELOAD_CELL;
        }

        /** True when, after a successful rebuild, the live cell reloads by {@link #reloadKey}. */
        public boolean reloadCell() {
            return action == Action.REBUILD_AND_RELOAD_CELL;
        }
    }

    private ContentReloadRules() {
    }

    /**
     * Decide one edit from ordered name lists. Equality is by
     * normalized key ({@link PluginLoadOrder#normalize}: trimmed,
     * unquoted, basename, lowercased — the upstream filename
     * comparison, esmreader.cpp:78-80 @ f4bec41), so a pure
     * rename of case is no change while a reorder, an added
     * file, or a removed file all count. Null lists read as
     * empty; null/blank entries drop, matching the loader,
     * which never sees them. Validation here runs over
     * master-less plugins, so only duplicates can reject; pass
     * header masters through {@link #decideEnabled} to also
     * catch missing, late, self, and cyclic masters before any
     * rebuild starts.
     */
    public static Plan decide(List<String> oldOrdered, List<String> newOrdered, CurrentCell cell) {
        List<PluginLoadOrder.Plugin> plugins = new ArrayList<>();
        for (String name : cleaned(newOrdered)) {
            plugins.add(PluginLoadOrder.Plugin.of(name));
        }
        return planFor(oldOrdered, plugins, cell);
    }

    /**
     * Decide one edit from the new enabled plugins (names plus
     * header masters, in load order). Order of checks: equal
     * lists short-circuit to {@link Action#NO_CHANGE} — nothing
     * rebuilds, so validation is moot. A differing list is
     * validated with {@link PluginLoadOrder#validate} first;
     * violations reject the edit whole ({@code
     * REJECTED_KEEP_OLD}: the old merge and cell stay live,
     * {@code orderedNames} keeps the old list). A valid edit
     * rebuilds always, and reloads the current cell exactly
     * when one is loaded with a formable key.
     */
    public static Plan decideEnabled(List<String> oldOrdered,
                                     List<PluginLoadOrder.Plugin> newEnabled, CurrentCell cell) {
        return planFor(oldOrdered, newEnabled, cell);
    }

    /** True when both lists hold the same names in the same order, by normalized key. */
    public static boolean sameOrder(List<String> oldOrdered, List<String> newOrdered) {
        List<String> before = keysOf(oldOrdered);
        List<String> after = keysOf(newOrdered);
        return before.equals(after);
    }

    private static Plan planFor(List<String> oldOrdered,
                                      List<PluginLoadOrder.Plugin> newEnabled, CurrentCell cell) {
        List<String> oldNames = cleaned(oldOrdered);
        List<String> newNames = new ArrayList<>();
        List<PluginLoadOrder.Plugin> plugins = new ArrayList<>();
        if (newEnabled != null) {
            for (PluginLoadOrder.Plugin plugin : newEnabled) {
                if (plugin == null || plugin.name() == null || plugin.name().isBlank()) {
                    continue;
                }
                plugins.add(plugin);
                newNames.add(plugin.name());
            }
        }
        if (keysOf(oldNames).equals(keysOf(newNames))) {
            return new Plan(Action.NO_CHANGE, oldNames, null, false, List.of());
        }
        PluginLoadOrder.Validation validation = PluginLoadOrder.validate(plugins);
        if (!validation.isValid()) {
            return new Plan(Action.REJECTED_KEEP_OLD, oldNames, null, false,
                validation.violations());
        }
        CurrentCell current = cell == null ? CurrentCell.none() : cell;
        String reloadKey = current.reloadKey();
        if (reloadKey != null) {
            return new Plan(Action.REBUILD_AND_RELOAD_CELL, newNames, reloadKey, true, List.of());
        }
        return new Plan(Action.REBUILD_ONLY, newNames, null, true, List.of());
    }

    /** Display names with null/blank entries dropped; null list reads empty. */
    private static List<String> cleaned(List<String> names) {
        List<String> out = new ArrayList<>();
        if (names != null) {
            for (String name : names) {
                if (name != null && !name.isBlank()) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    /** Normalized matching keys over the cleaned list, for order equality. */
    private static List<String> keysOf(List<String> names) {
        List<String> cleaned = cleaned(names);
        List<String> keys = new ArrayList<>(cleaned.size());
        for (String name : cleaned) {
            keys.add(PluginLoadOrder.normalize(name));
        }
        return keys;
    }
}
