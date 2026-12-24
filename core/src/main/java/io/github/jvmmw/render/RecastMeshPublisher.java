package io.github.jvmmw.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.jvmmw.esm.LandRecord;

/**
 * Feeds retained Recast input soups into {@link RecastMeshDebug} (the F10
 * debug overlay): each stored tile that kept its input soup is deduped into
 * shared vertices and published under a per-tile generation that bumps only
 * when a new Tile instance replaces the previous one, so the sink's
 * rebuild-on-change pass (recastmesh.cpp:44-100 @ f4bec41) stays idle while
 * the retained tiles are unchanged.
 *
 * <p>Java-only feeder: upstream pushes RecastMeshTiles from the navigator;
 * here the tiles come from {@link NavmeshCache#storedTiles} (a snapshot, NOT
 * the poll queue — pumpNavmesh owns that queue). Tiles without a retained
 * soup (db-loaded tiles) are skipped honestly. Heightfields are published
 * empty because the land triangles are already part of the retained soup.
 */
public final class RecastMeshPublisher {

    private final Map<Long, NavmeshCache.Tile> mSeen = new HashMap<>();
    private final Map<Long, Long> mGenerations = new HashMap<>();
    // Deduped soup per tile instance: publish runs every frame while the
    // overlay is visible, and re-deduping unchanged soups was its whole cost.
    private final Map<Long, RecastMeshDebug.RawMesh> mMeshes = new HashMap<>();

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:44-100 @ f4bec41 (update over the retained tiles)
    public void publish(RecastMeshDebug sink, String world) {
        if (sink == null || world == null) {
            return;
        }
        publishTiles(sink, NavmeshCache.storedTiles(world));
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:44-100 @ f4bec41 (version gate per tile position)
    // Headless seam over an explicit tile list; publish() above feeds it the cache snapshot.
    void publishTiles(RecastMeshDebug sink, List<NavmeshCache.Tile> tiles) {
        if (sink == null || tiles == null) {
            return;
        }
        List<RecastMeshDebug.TileInput> inputs = new ArrayList<>();
        for (NavmeshCache.Tile tile : tiles) {
            if (tile == null || tile.inputSoup == null) {
                continue;
            }
            long key = NavmeshCache.key(tile.x, tile.y);
            long generation;
            RecastMeshDebug.RawMesh mesh;
            if (mSeen.get(key) == tile) {
                generation = mGenerations.getOrDefault(key, 0L);
                mesh = mMeshes.get(key);
            } else {
                generation = mGenerations.getOrDefault(key, 0L) + 1;
                mGenerations.put(key, generation);
                mSeen.put(key, tile);
                // OpenMW components/detournavigator/recastmeshbuilder.cpp:53-96 @ f4bec41 (makeMesh dedupe)
                mesh = RecastMeshDebug.dedupeTriangles(tile.inputSoup, 0f, 0f, 0f);
                mMeshes.put(key, mesh);
            }
            // 8192 = LandRecord.CELL_SIZE; 46f = maxSlopeDegrees from NavmeshBaker.recastConfig.
            inputs.add(new RecastMeshDebug.TileInput(tile.x, tile.y, generation, 0L,
                mesh.vertices, mesh.indices, List.of(), LandRecord.CELL_SIZE, 46f));
        }
        sink.update(inputs);
    }
}
