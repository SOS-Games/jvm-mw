package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Fog-of-war and explored-cell state behind the local and global
 * maps (mwrender/localmap.cpp @ f4bec41 LocalMap fog half, plus
 * MapWindow cellExplored/addVisitedLocation in
 * mwgui/mapwindow.cpp:1122-1166 @ f4bec41). Fog grids are 32x32
 * alpha per cell segment (localmap.hpp:144 sFogOfWarResolution),
 * row 0 at the segment's north edge. Painting clears alpha around
 * the player and only touches segments whose map picture exists,
 * exactly as upstream gates on the render texture. Pure state:
 * no GL, no widgets; snapshots ride the save (save/MapSection).
 */
public final class MapFog {
    /** localmap.hpp:144 @ f4bec41 (sFogOfWarResolution). */
    public static final int FOG_RESOLUTION = 32;
    public static final int FOG_TEXELS = FOG_RESOLUTION * FOG_RESOLUTION;
    /** localmap.cpp:333 @ f4bec41 (interior padding, do not change). */
    public static final float INTERIOR_PADDING = 500.0f;

    /** One interior segment's fog grid. */
    public record SegFog(int segX, int segY, byte[] alpha) {
    }

    /** Saved interior fog for one cell (esm3/fogstate.hpp @ f4bec41 fields). */
    public record InteriorState(String cellId, float northAngle,
                                float minX, float minY, float maxX, float maxY,
                                float centerX, float centerY, List<SegFog> segments) {
    }

    /** One explored exterior cell; name is empty for unnamed cells. */
    public record Explored(int gridX, int gridY, String name) {
    }

    /** Interior layout for the active interior cell. */
    private static final class InteriorLayout {
        String cellId;
        float northAngle;
        float minX;
        float minY;
        float maxX;
        float maxY;
        float centerX;
        float centerY;
        int segsX;
        int segsY;
    }

    // Exterior segments by packed grid key; a grid exists once its
    // picture was requested (paint gate) or restored from a save.
    private final Map<Long, byte[]> exteriorFog = new HashMap<>();
    private final Set<Long> exteriorRendered = new HashSet<>();
    // Interior fogs by cell id (lowercase key, RefId-style compare).
    private final Map<String, InteriorState> interiorFogs = new HashMap<>();
    private InteriorLayout interiorLayout;
    private final Set<Long> interiorRendered = new HashSet<>();
    // Global-map explored cells and named-location markers.
    private final Map<Long, Explored> explored = new TreeMap<>();

    public static long packCell(int gx, int gy) {
        return ((long) gx << 32) | (gy & 0xFFFFFFFFL);
    }

    public static int unpackX(long key) {
        return (int) (key >> 32);
    }

    public static int unpackY(long key) {
        return (int) key;
    }

    private static byte[] freshFog() {
        byte[] fog = new byte[FOG_TEXELS];
        Arrays.fill(fog, (byte) 0xFF); // initFogOfWar: 0xff000000 (localmap.cpp:618)
        return fog;
    }

    /** Clear all savegame-specific data (localmap.cpp:106-110 clear). */
    public void clear() {
        exteriorFog.clear();
        exteriorRendered.clear();
        interiorFogs.clear();
        interiorLayout = null;
        interiorRendered.clear();
        explored.clear();
    }

    // --- exterior segments -------------------------------------------------

    /** Mark a cell's picture as existing so fog may paint into it. */
    public void markExteriorRendered(int gx, int gy) {
        long key = packCell(gx, gy);
        exteriorRendered.add(key);
        exteriorFog.computeIfAbsent(key, k -> freshFog());
    }

    public boolean hasExteriorFog(int gx, int gy) {
        return exteriorFog.containsKey(packCell(gx, gy));
    }

    /** Fog alpha grid for a cell, or null when never painted/restored. */
    public byte[] exteriorFog(int gx, int gy) {
        byte[] fog = exteriorFog.get(packCell(gx, gy));
        return fog == null ? null : fog.clone();
    }

    public int exteriorFogCellCount() {
        return exteriorFog.size();
    }

    // --- interior layout ---------------------------------------------------

    /**
     * Set the active interior layout from world bounds before the
     * 500-unit padding (localmap.cpp:330-336) and the north-marker
     * angle. Restored fog for this cell is kept when the saved angle
     * matches within 5 degrees and the saved bounds still cover the
     * cell; otherwise the saved fog is dropped (DIFFERS: upstream
     * expands the bounds and shifts segment indexes instead,
     * localmap.cpp:349-386 @ f4bec41).
     */
    public void setInteriorLayout(String cellId, float boundsMinX, float boundsMinY,
                                  float boundsMaxX, float boundsMaxY, float northAngle) {
        InteriorLayout layout = new InteriorLayout();
        layout.cellId = cellId;
        layout.northAngle = northAngle;
        layout.minX = boundsMinX - INTERIOR_PADDING;
        layout.minY = boundsMinY - INTERIOR_PADDING;
        layout.maxX = boundsMaxX + INTERIOR_PADDING;
        layout.maxY = boundsMaxY + INTERIOR_PADDING;
        layout.centerX = (layout.minX + layout.maxX) * 0.5f;
        layout.centerY = (layout.minY + layout.maxY) * 0.5f;
        // Rotated corners expand the bounds (localmap.cpp:316-328).
        float[][] corners = {
            {layout.minX, layout.minY}, {layout.minX, layout.maxY},
            {layout.maxX, layout.minY}, {layout.maxX, layout.maxY}};
        for (float[] corner : corners) {
            float[] rotated = rotatePoint(corner[0], corner[1], layout.centerX, layout.centerY, northAngle);
            layout.minX = Math.min(layout.minX, rotated[0]);
            layout.minY = Math.min(layout.minY, rotated[1]);
            layout.maxX = Math.max(layout.maxX, rotated[0]);
            layout.maxY = Math.max(layout.maxY, rotated[1]);
        }
        layout.centerX = (layout.minX + layout.maxX) * 0.5f;
        layout.centerY = (layout.minY + layout.maxY) * 0.5f;
        int[] segs = divideIntoSegments(layout.minX, layout.minY, layout.maxX, layout.maxY);
        layout.segsX = segs[0];
        layout.segsY = segs[1];
        interiorLayout = layout;
        interiorRendered.clear();

        String key = cellId == null ? "" : cellId.toLowerCase(java.util.Locale.ROOT);
        InteriorState saved = interiorFogs.get(key);
        if (saved != null && !interiorCompatible(saved, layout)) {
            interiorFogs.remove(key);
        }
    }

    private static boolean interiorCompatible(InteriorState saved, InteriorLayout layout) {
        // localmap.cpp:351 @ f4bec41: angle within 5 degrees, then the
        // saved bounds must still cover the cell (expanded upstream;
        // dropped here, see setInteriorLayout note).
        if (Math.abs(saved.northAngle() - layout.northAngle) >= Math.toRadians(5f)) {
            return false;
        }
        return saved.minX() <= layout.minX && saved.minY() <= layout.minY
            && saved.maxX() >= layout.maxX && saved.maxY() >= layout.maxY;
    }

    public boolean hasInteriorLayout() {
        return interiorLayout != null;
    }

    /** Active interior layout north angle in radians, or 0 without a layout. */
    public float interiorNorthAngle() {
        return interiorLayout == null ? 0f : interiorLayout.northAngle;
    }

    public float interiorCenterX() {
        return interiorLayout == null ? 0f : interiorLayout.centerX;
    }

    public float interiorCenterY() {
        return interiorLayout == null ? 0f : interiorLayout.centerY;
    }

    /** Rotated layout bounds min corner (segment 0,0 origin). */
    public float interiorMinX() {
        return interiorLayout == null ? 0f : interiorLayout.minX;
    }

    public float interiorMinY() {
        return interiorLayout == null ? 0f : interiorLayout.minY;
    }

    public void clearInteriorLayout() {
        interiorLayout = null;
        interiorRendered.clear();
    }

    /** localmap.cpp:589-593 getInteriorGrid: {-1, -1, segsX, segsY}. */
    public int[] interiorGrid() {
        if (interiorLayout == null) {
            return new int[] {-1, -1, 0, 0};
        }
        return new int[] {-1, -1, interiorLayout.segsX, interiorLayout.segsY};
    }

    /** Mark an interior segment's picture as existing (paint gate). */
    public void markInteriorRendered(int segX, int segY) {
        if (interiorLayout == null) {
            return;
        }
        interiorRendered.add(packCell(segX, segY));
        interiorSegmentFog(segX, segY);
    }

    /** Fog grid of one interior segment, or null without a layout. */
    public byte[] interiorFog(int segX, int segY) {
        if (interiorLayout == null) {
            return null;
        }
        String key = interiorLayout.cellId.toLowerCase(java.util.Locale.ROOT);
        InteriorState state = interiorFogs.get(key);
        if (state != null) {
            for (SegFog seg : state.segments()) {
                if (seg.segX() == segX && seg.segY() == segY) {
                    return seg.alpha().clone();
                }
            }
        }
        return null;
    }

    private byte[] interiorSegmentFog(int segX, int segY) {
        String key = interiorLayout.cellId.toLowerCase(java.util.Locale.ROOT);
        InteriorState state = interiorFogs.get(key);
        List<SegFog> segs = state == null ? new ArrayList<>() : new ArrayList<>(state.segments());
        for (SegFog seg : segs) {
            if (seg.segX() == segX && seg.segY() == segY) {
                return seg.alpha();
            }
        }
        byte[] fog = freshFog();
        segs.add(new SegFog(segX, segY, fog));
        interiorFogs.put(key, new InteriorState(interiorLayout.cellId, interiorLayout.northAngle,
            interiorLayout.minX, interiorLayout.minY, interiorLayout.maxX, interiorLayout.maxY,
            interiorLayout.centerX, interiorLayout.centerY, segs));
        return fog;
    }

    // --- explored cells (global map) ---------------------------------------

    /**
     * windowmanagerimp.cpp:1126-1132 @ f4bec41: entering an exterior
     * cell explores it, and named cells gain a visited-location
     * marker (mapwindow.cpp:1122-1166 @ f4bec41). Returns true when
     * the explored set changed.
     */
    public boolean markExplored(int gx, int gy, String cellName) {
        long key = packCell(gx, gy);
        String name = cellName == null ? "" : cellName;
        Explored prev = explored.get(key);
        if (prev != null && prev.name().equals(name)) {
            return false;
        }
        explored.put(key, new Explored(gx, gy, name));
        return true;
    }

    public boolean isExplored(int gx, int gy) {
        return explored.containsKey(packCell(gx, gy));
    }

    /** Explored cells in grid order (save order). */
    public List<Explored> exploredCells() {
        return List.copyOf(explored.values());
    }

    /** Named visited locations for global-map markers. */
    public List<Explored> visitedLocations() {
        List<Explored> result = new ArrayList<>();
        for (Explored cell : explored.values()) {
            if (!cell.name().isEmpty()) {
                result.add(cell);
            }
        }
        return result;
    }

    // --- fog painting ------------------------------------------------------

    /**
     * Exterior paint arm of {@code LocalMap::updatePlayer}
     * (localmap.cpp:478-565 @ f4bec41) for a player at TES (x, y).
     * The shared paint loop lives in {@link #paintAround}.
     */
    public void updatePlayerExterior(float tesX, float tesY) {
        int cellX = (int) (Math.ceil(tesX / MapMath.CELL_SIZE_IN_UNITS) - 1);
        int cellY = (int) (Math.ceil(tesY / MapMath.CELL_SIZE_IN_UNITS) - 1);
        float u = Math.abs((tesX - MapMath.CELL_SIZE_IN_UNITS * cellX) / MapMath.CELL_SIZE_IN_UNITS);
        float v = 1.0f - Math.abs((tesY - MapMath.CELL_SIZE_IN_UNITS * cellY) / MapMath.CELL_SIZE_IN_UNITS);
        paintAround(u, v, cellX, cellY, false);
    }

    /**
     * Interior paint arm of {@code updatePlayer}
     * (localmap.cpp:484-490 @ f4bec41): decompose through
     * {@link #worldToInteriorMapPosition} first.
     */
    public void updatePlayerInterior(float tesX, float tesY) {
        if (interiorLayout == null) {
            return;
        }
        float[] decomposed = worldToInteriorMapPosition(tesX, tesY);
        paintAround(decomposed[0], decomposed[1], (int) decomposed[2], (int) decomposed[3], true);
    }

    // localmap.cpp:503-564 @ f4bec41 (explore radius + 3x3 paint).
    private void paintAround(float u, float v, int cellX, int cellY, boolean interior) {
        final float exploreRadius = 0.17f * (FOG_RESOLUTION - 1);
        final float sqrExploreRadius = exploreRadius * exploreRadius;
        final float exploreRadiusUV = exploreRadius / FOG_RESOLUTION;
        final int cellDistance = MapMath.CELL_GRID_RADIUS;
        for (int mx = -cellDistance; mx <= cellDistance; mx++) {
            for (int my = -cellDistance; my <= cellDistance; my++) {
                boolean affected;
                if (mx == 0 && my == 0) {
                    affected = true;
                } else {
                    boolean affectsX = mx > 0 ? (u + exploreRadiusUV > 1) : (u - exploreRadiusUV < 0);
                    boolean affectsY = my > 0 ? (v + exploreRadiusUV > 1) : (v - exploreRadiusUV < 0);
                    affected = (affectsX && my == 0) || (affectsY && mx == 0) || (affectsX && affectsY);
                }
                if (!affected) {
                    continue;
                }
                int texX = cellX + mx;
                int texY = cellY + my * -1;
                byte[] fog;
                if (interior) {
                    if (interiorLayout == null || !interiorRendered.contains(packCell(texX, texY))) {
                        continue;
                    }
                    fog = interiorSegmentFog(texX, texY);
                } else {
                    long key = packCell(texX, texY);
                    if (!exteriorRendered.contains(key)) {
                        continue;
                    }
                    fog = exteriorFog.computeIfAbsent(key, k -> freshFog());
                }
                for (int texV = 0; texV < FOG_RESOLUTION; texV++) {
                    for (int texU = 0; texU < FOG_RESOLUTION; texU++) {
                        float dx = (texU + mx * (FOG_RESOLUTION - 1)) - u * (FOG_RESOLUTION - 1);
                        float dy = (texV + my * (FOG_RESOLUTION - 1)) - v * (FOG_RESOLUTION - 1);
                        float sqrDist = dx * dx + dy * dy;
                        int idx = texV * FOG_RESOLUTION + texU;
                        int oldAlpha = fog[idx] & 0xFF;
                        float scaled = Math.max(0f, Math.min(1f, sqrDist / sqrExploreRadius)) * 255f;
                        int alpha = Math.min(oldAlpha, (int) scaled);
                        fog[idx] = (byte) alpha;
                    }
                }
            }
        }
    }

    /**
     * localmap.cpp:454-471 @ f4bec41 (isPositionExplored): clamped
     * texel alpha below 200 counts as explored.
     */
    public boolean isPositionExplored(float nx, float ny, int segX, int segY, boolean interior) {
        byte[] fog = interior ? interiorFog(segX, segY) : exteriorFog(segX, segY);
        if (fog == null) {
            return false;
        }
        float clampedX = Math.max(0f, Math.min(1f, nx));
        float clampedY = Math.max(0f, Math.min(1f, ny));
        int texU = (int) ((FOG_RESOLUTION - 1) * clampedX);
        int texV = (int) ((FOG_RESOLUTION - 1) * clampedY);
        return (fog[texV * FOG_RESOLUTION + texU] & 0xFF) < 200;
    }

    // --- interior transforms -----------------------------------------------

    // localmap.cpp:99-104 @ f4bec41 (rotatePoint).
    public static float[] rotatePoint(float x, float y, float centerX, float centerY, float angle) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        return new float[] {
            cos * (x - centerX) - sin * (y - centerY) + centerX,
            sin * (x - centerX) + cos * (y - centerY) + centerY};
    }

    // localmap.cpp:43-51 @ f4bec41 (divideIntoSegments).
    public static int[] divideIntoSegments(float minX, float minY, float maxX, float maxY) {
        int segsX = (int) Math.ceil((maxX - minX) / MapMath.CELL_SIZE_IN_UNITS);
        int segsY = (int) Math.ceil((maxY - minY) / MapMath.CELL_SIZE_IN_UNITS);
        return new int[] {segsX, segsY};
    }

    /**
     * localmap.cpp:432-443 @ f4bec41 (worldToInteriorMapPosition):
     * returns {nX, nY, segX, segY}.
     */
    public float[] worldToInteriorMapPosition(float tesX, float tesY) {
        float[] rotated = rotatePoint(tesX, tesY, interiorLayout.centerX, interiorLayout.centerY,
            interiorLayout.northAngle);
        float minX = interiorLayout.minX;
        float minY = interiorLayout.minY;
        int x = (int) (Math.ceil((rotated[0] - minX) / MapMath.CELL_SIZE_IN_UNITS) - 1);
        int y = (int) (Math.ceil((rotated[1] - minY) / MapMath.CELL_SIZE_IN_UNITS) - 1);
        float nx = (rotated[0] - minX - MapMath.CELL_SIZE_IN_UNITS * x) / MapMath.CELL_SIZE_IN_UNITS;
        float ny = 1.0f - (rotated[1] - minY - MapMath.CELL_SIZE_IN_UNITS * y) / MapMath.CELL_SIZE_IN_UNITS;
        return new float[] {nx, ny, x, y};
    }

    /**
     * localmap.cpp:445-452 @ f4bec41 (interiorMapToWorldPosition).
     * Returns {worldX, worldY}.
     */
    public float[] interiorMapToWorldPosition(float nx, float ny, int segX, int segY) {
        float px = MapMath.CELL_SIZE_IN_UNITS * (nx + segX) + interiorLayout.minX;
        float py = MapMath.CELL_SIZE_IN_UNITS * (1.0f - ny + segY) + interiorLayout.minY;
        return rotatePoint(px, py, interiorLayout.centerX, interiorLayout.centerY, -interiorLayout.northAngle);
    }

    /**
     * localmap.cpp:280-291 @ f4bec41 (getNorthVector angle): the
     * northmarker yaw becomes the map angle via
     * atan2(north.x, north.y) of the rotated (0,1) vector.
     */
    public static float northAngleFromMarkerYaw(float rotZ) {
        float northX = (float) Math.sin(rotZ);
        float northY = (float) Math.cos(rotZ);
        return (float) Math.atan2(northX, northY);
    }

    // --- snapshot ----------------------------------------------------------

    /** Save body for save/MapSection (sorted for stable bytes). */
    public record Snapshot(List<Explored> explored, Map<Long, byte[]> exteriorFog,
                           List<InteriorState> interiorFogs) {
    }

    public Snapshot snapshot() {
        Map<Long, byte[]> exterior = new TreeMap<>();
        for (Map.Entry<Long, byte[]> entry : exteriorFog.entrySet()) {
            exterior.put(entry.getKey(), entry.getValue().clone());
        }
        List<InteriorState> interiors = new ArrayList<>();
        for (InteriorState state : interiorFogs.values()) {
            List<SegFog> segs = new ArrayList<>();
            for (SegFog seg : state.segments()) {
                segs.add(new SegFog(seg.segX(), seg.segY(), seg.alpha().clone()));
            }
            interiors.add(new InteriorState(state.cellId(), state.northAngle(),
                state.minX(), state.minY(), state.maxX(), state.maxY(),
                state.centerX(), state.centerY(), segs));
        }
        interiors.sort((a, b) -> a.cellId().compareToIgnoreCase(b.cellId()));
        return new Snapshot(exploredCells(), exterior, interiors);
    }

    /** Replace all state from a save snapshot (clear + load). */
    public void restore(Snapshot snapshot) {
        clear();
        if (snapshot == null) {
            return;
        }
        for (Explored cell : snapshot.explored()) {
            explored.put(packCell(cell.gridX(), cell.gridY()), cell);
        }
        for (Map.Entry<Long, byte[]> entry : snapshot.exteriorFog().entrySet()) {
            if (entry.getValue() != null && entry.getValue().length == FOG_TEXELS) {
                exteriorFog.put(entry.getKey(), entry.getValue().clone());
            }
        }
        for (InteriorState state : snapshot.interiorFogs()) {
            List<SegFog> segs = new ArrayList<>();
            for (SegFog seg : state.segments()) {
                if (seg.alpha() != null && seg.alpha().length == FOG_TEXELS) {
                    segs.add(new SegFog(seg.segX(), seg.segY(), seg.alpha().clone()));
                }
            }
            InteriorState copy = new InteriorState(state.cellId(), state.northAngle(),
                state.minX(), state.minY(), state.maxX(), state.maxY(),
                state.centerX(), state.centerY(), segs);
            interiorFogs.put(state.cellId().toLowerCase(java.util.Locale.ROOT), copy);
        }
    }
}
