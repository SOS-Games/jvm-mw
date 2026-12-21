/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.GroundcoverStore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure groundcover collect (groundcover.cpp:373-430 @ f4bec41): authored
 * refs in a cell range become per-model entries with the ref transform
 * copied verbatim. No height sampling, no scatter, no RNG: upstream
 * placement is authored in the plugin files. Density thinning is owned
 * by {@link GroundcoverStore} in production wiring (callers pass 1.0 on
 * store lists); this method still carries the literal calculator so the
 * collect port stays faithful on raw lists.
 */
public final class GroundcoverPlacer {
    private GroundcoverPlacer() {
    }

    /** One authored instance: pos/rot/scale copied from the ref (groundcover.hpp:37-47). */
    public static final class Entry {
        public final float[] pos;
        public final float[] rot;
        public final float scale;

        public Entry(CellRef ref) {
            pos = ref.pos.clone();
            rot = ref.rot.clone();
            scale = ref.scale;
        }
    }

    /**
     * Registry from STAT objects (groundcoverstore.cpp:27-42 @ f4bec41):
     * grass-model STATs only, keyed by lowercase id, later wins.
     */
    public static Map<String, String> index(List<EsmObject> objects) {
        Map<String, String> out = new LinkedHashMap<>();
        for (EsmObject obj : objects) {
            if (obj == null || !"STAT".equals(obj.rec) || obj.model == null || obj.model.isEmpty()) {
                continue;
            }
            if (!GroundcoverStore.isGroundcoverModel(obj.model)) {
                continue;
            }
            out.put(obj.id.toLowerCase(Locale.ROOT), GroundcoverStore.groundcoverMesh(obj.model));
        }
        return out;
    }

    /**
     * Literal collectInstances (groundcover.cpp:373-430 @ f4bec41). Cells
     * iterate x outer, y inner from {@code floor(center - size/2)}; per
     * cell the density accumulator resets, sightings dedupe by frmr
     * (later wins, DELE erases), fractional chunk borders clip, and
     * survivors group by registry model in frmr order.
     *
     * @param size chunk size in cells (float, as upstream)
     * @param centerX chunk center x in cell units
     * @param centerY chunk center y in cell units
     */
    public static Map<String, List<Entry>> collect(Map<String, String> meshByStatId,
            Map<Long, List<CellRef>> refsByGrid, float size, float centerX, float centerY, float density) {
        Map<String, List<Entry>> out = new LinkedHashMap<>();
        if (density <= 0f) {
            return out;
        }
        float minX = centerX - size / 2f;
        float minY = centerY - size / 2f;
        float maxX = centerX + size / 2f;
        float maxY = centerY + size / 2f;
        GroundcoverStore.DensityCalculator calculator = new GroundcoverStore.DensityCalculator(density);
        int startCellX = (int) Math.floor(minX);
        int startCellY = (int) Math.floor(minY);
        for (int cellX = startCellX; cellX < startCellX + size; cellX++) {
            for (int cellY = startCellY; cellY < startCellY + size; cellY++) {
                List<CellRef> cellRefs = refsByGrid.get(gridKey(cellX, cellY));
                if (cellRefs == null || cellRefs.isEmpty()) {
                    continue;
                }
                calculator.reset();
                TreeMap<Integer, CellRef> refs = new TreeMap<>();
                for (CellRef ref : cellRefs) {
                    boolean deleted = ref.deleted;
                    if (!deleted && !refs.containsKey(ref.frmr) && !calculator.isInstanceEnabled()) {
                        deleted = true;
                    }
                    if (!deleted && !isInChunkBorders(ref.pos, minX, minY, maxX, maxY)) {
                        deleted = true;
                    }
                    if (deleted) {
                        refs.remove(ref.frmr);
                        continue;
                    }
                    refs.put(ref.frmr, ref);
                }
                for (CellRef ref : refs.values()) {
                    String mesh = meshByStatId.get(ref.refId.toLowerCase(Locale.ROOT));
                    if (mesh == null) {
                        continue;
                    }
                    out.computeIfAbsent(mesh, k -> new ArrayList<>()).add(new Entry(ref));
                }
            }
        }
        return out;
    }

    /** isInChunkBorders (groundcover.cpp:309-324 @ f4bec41), bounds from center/size. */
    public static boolean isInChunkBorders(float[] pos, float centerX, float centerY, float size) {
        return isInChunkBorders(pos, centerX - size / 2f, centerY - size / 2f,
            centerX + size / 2f, centerY + size / 2f);
    }

    private static boolean isInChunkBorders(float[] pos, float minX, float minY, float maxX, float maxY) {
        float sizeX = maxX - minX;
        float sizeY = maxY - minY;
        if (sizeX >= 1f && sizeY >= 1f) {
            return true;
        }
        // ESM::Land::REAL_SIZE (cell units -> TES units).
        float cellPosX = pos[0] / 8192f;
        float cellPosY = pos[1] / 8192f;
        if ((minX > Math.floor(minX) && cellPosX < minX)
                || (minY > Math.floor(minY) && cellPosY < minY)
                || (maxX < Math.ceil(maxX) && cellPosX >= maxX)
                || (maxY < Math.ceil(maxY) && cellPosY >= maxY)) {
            return false;
        }
        return true;
    }

    // Same formula as EsmFile.gridKey (EsmFile.java:471).
    private static long gridKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }
}
