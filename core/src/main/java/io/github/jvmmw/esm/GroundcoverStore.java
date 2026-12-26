/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import io.github.jvmmw.resource.TexturePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Groundcover content of separate plugin files (groundcoverstore.cpp
 * @ f4bec41): the STATs whose model starts with {@code grass/} form the
 * registry, and exterior CELL refs to them become decoration instances.
 * Upstream keeps two passes (store registry + context lists, then the
 * renderer's collect); this Java store fuses them and owns density
 * thinning, so render-side collect passes density 1.0 on these lists
 * and must never thin twice.
 */
public final class GroundcoverStore {
    /** Lowercase STAT id -> normalized {@code meshes/...} path. */
    public final Map<String, String> meshByStatId = new HashMap<>();
    /** Exterior grid key -> surviving instances, frmr order within a cell. */
    public final Map<Long, List<CellRef>> groundcoverByGrid = new HashMap<>();
    /**
     * Merged-content generation this store was built under (identity
     * stamp; the {@code ProbeContent.bind} idiom for this holder). The
     * registry pass consumes the main ESM's STATs, which are the
     * load-order winners in the merged content (upstream
     * {@code GroundcoverStore::init(statics, ...)} @ f4bec41), so a
     * live load-order rebuild changes what this store should hold.
     * Null when never bound (legacy/test builds): reads stay fail-open.
     */
    private volatile EsmFile contentStamp;

    /** Stamp this store with the merged content it was built under; null clears. */
    public void bindContent(EsmFile content) {
        contentStamp = content;
    }

    /** The stamped merged content, or null when unbound. */
    public EsmFile contentStamp() {
        return contentStamp;
    }

    /**
     * True only when bound to a different non-null generation than
     * {@code current}. Either side null reads as current: an unstamped
     * store keeps its pre-stamp behaviour instead of losing groundcover.
     */
    public boolean isStaleFor(EsmFile current) {
        return contentStamp != null && current != null && contentStamp != current;
    }

    /**
     * Clear-on-generation-change, in place: the same two maps the app
     * already aliases into loaded cells read empty afterwards, so no
     * frame can render tufts from the previous load order through a
     * held reference. Restamps to {@code current}; a second call at the
     * same generation is a no-op. Returns true when it cleared.
     * Call at the content-swap point only, never mid-draw.
     */
    public boolean invalidateFor(EsmFile current) {
        if (!isStaleFor(current)) {
            return false;
        }
        meshByStatId.clear();
        groundcoverByGrid.clear();
        contentStamp = current;
        return true;
    }

    /** groundcoverstore.cpp:27-33 @ f4bec41: normalize first, then the prefix check. */
    public static boolean isGroundcoverModel(String model) {
        if (model == null) {
            return false;
        }
        String normalized = model.replace('\\', '/').toLowerCase(Locale.ROOT);
        return normalized.startsWith("grass/");
    }

    /** correctMeshPath (resourcehelpers.cpp:206-210 @ f4bec41), via TexturePaths. */
    public static String groundcoverMesh(String model) {
        return TexturePaths.normalizeMeshPath(model);
    }

    /**
     * groundcoverstore.cpp:28-42 @ f4bec41: every STAT with a grass model
     * registers by lowercase id; later registrations overwrite earlier ones.
     */
    public void registerStatics(Iterable<EsmObject> objects) {
        for (EsmObject obj : objects) {
            if (obj == null || !"STAT".equals(obj.rec) || obj.model == null || obj.model.isEmpty()) {
                continue;
            }
            if (!isGroundcoverModel(obj.model)) {
                continue;
            }
            meshByStatId.put(obj.id.toLowerCase(Locale.ROOT), groundcoverMesh(obj.model));
        }
    }

    public static GroundcoverStore load(List<Path> groundcoverFiles, float density) throws IOException {
        return load(groundcoverFiles, density, null);
    }

    /**
     * Build the registry and instance lists from the given files, in file
     * order. {@code mainStatics} (the main ESM's objects, may be null)
     * registers first, exactly like upstream's statics pass. Cell sightings
     * merge per tile across files (later wins, DELE erases), then one
     * density pass per tile runs over the merged sightings
     * (groundcover.cpp:393-422 @ f4bec41).
     */
    public static GroundcoverStore load(List<Path> groundcoverFiles, float density,
            Collection<EsmObject> mainStatics) throws IOException {
        GroundcoverStore store = new GroundcoverStore();
        if (mainStatics != null) {
            store.registerStatics(mainStatics);
        }
        Map<Long, List<CellRef>> sightings = new HashMap<>();
        for (Path file : groundcoverFiles) {
            byte[] bytes = Files.readAllBytes(file);
            store.registerStatics(EsmFile.load(new EsmReader(bytes)).objects.values());
            for (EsmFile.LoadedCell cell : EsmFile.readAllExteriorCells(new EsmReader(bytes))) {
                sightings.computeIfAbsent(EsmFile.gridKey(cell.gridX, cell.gridY), k -> new ArrayList<>())
                    .addAll(cell.refs);
            }
        }
        // groundcover.cpp:375-376 @ f4bec41: density <= 0 collects nothing.
        if (density <= 0f) {
            return store;
        }
        DensityCalculator calculator = new DensityCalculator(density);
        for (Map.Entry<Long, List<CellRef>> cellEntry : sightings.entrySet()) {
            calculator.reset();
            TreeMap<Integer, CellRef> refs = new TreeMap<>();
            for (CellRef ref : cellEntry.getValue()) {
                boolean deleted = ref.deleted;
                if (!deleted && !refs.containsKey(ref.frmr) && !calculator.isInstanceEnabled()) {
                    deleted = true;
                }
                if (deleted) {
                    refs.remove(ref.frmr);
                    continue;
                }
                refs.put(ref.frmr, ref);
            }
            List<CellRef> survivors = new ArrayList<>();
            for (CellRef ref : refs.values()) {
                if (store.meshByStatId.containsKey(ref.refId.toLowerCase(Locale.ROOT))) {
                    survivors.add(ref);
                }
            }
            if (!survivors.isEmpty()) {
                store.groundcoverByGrid.put(cellEntry.getKey(), survivors);
            }
        }
        return store;
    }

    /** Total surviving instances across all tiles. */
    public int instanceCount() {
        int total = 0;
        for (List<CellRef> refs : groundcoverByGrid.values()) {
            total += refs.size();
        }
        return total;
    }

    /** DensityCalculator, groundcover.cpp:262-288 @ f4bec41. Literal port. */
    public static final class DensityCalculator {
        private final float density;
        private float currentGroundcover;

        public DensityCalculator(float density) {
            this.density = density;
        }

        public boolean isInstanceEnabled() {
            if (density >= 1f) {
                return true;
            }
            currentGroundcover += density;
            if (currentGroundcover < 1f) {
                return false;
            }
            currentGroundcover -= 1f;
            return true;
        }

        public void reset() {
            currentGroundcover = 0f;
        }
    }
}
