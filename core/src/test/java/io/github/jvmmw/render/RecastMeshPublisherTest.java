package io.github.jvmmw.render;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** RecastMeshPublisher over synthetic tiles (recastmesh.cpp:44-100 @ f4bec41; needs Tile.inputSoup). */
class RecastMeshPublisherTest {
    private static final float EPS = 1e-5f;

    private static NavmeshCache.Tile tile(int x, int y, float[] soup) {
        NavmeshCache.Tile tile = new NavmeshCache.Tile();
        tile.x = x;
        tile.y = y;
        tile.inputSoup = soup;
        return tile;
    }

    private static float[] flatTri(float z) {
        return new float[] {0, 0, z, 2, 0, z, 0, 2, z};
    }

    @Test
    void publishDedupesSoupIntoSink() {
        RecastMeshDebug sink = new RecastMeshDebug(true);
        RecastMeshPublisher publisher = new RecastMeshPublisher();
        // Two tris sharing an edge: sorted unique (0,0,0)(0,1,0)(1,0,0)(1,1,0),
        // indices tri0 -> 0,2,1 and tri1 -> 2,3,1.
        float[] soup = {0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0};
        publisher.publishTiles(sink, List.of(tile(1, 2, soup)));

        assertEquals(1, sink.size());
        RecastMeshDebug.MeshData data = sink.get(1, 2);
        assertArrayEquals(new float[] {0, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1, 0}, data.vertices, EPS);
        assertArrayEquals(new int[] {0, 2, 1, 2, 3, 1}, data.indices);
        // cellSize 8192 -> texScale 1/(8192*10); slope ceiling is the baker's 46 degrees.
        assertEquals(1f / 81920f, data.texScale, EPS);
        assertEquals(46f, data.maxSlopeDegrees, 0f);
    }

    @Test
    void generationBumpsOnlyOnNewTileInstance() {
        RecastMeshDebug sink = new RecastMeshDebug(true);
        RecastMeshPublisher publisher = new RecastMeshPublisher();
        NavmeshCache.Tile first = tile(0, 0, flatTri(0));
        publisher.publishTiles(sink, List.of(first));
        RecastMeshDebug.MeshData built = sink.get(0, 0);

        // Same instance again: same generation, sink keeps its bundle untouched.
        publisher.publishTiles(sink, List.of(first));
        assertSame(built, sink.get(0, 0));

        // Replacement instance at the same position: generation bumps, sink rebuilds.
        publisher.publishTiles(sink, List.of(tile(0, 0, flatTri(9))));
        assertNotSame(built, sink.get(0, 0));
        assertEquals(9f, sink.get(0, 0).vertices[2], EPS);
    }

    @Test
    void nullSoupTilesAreSkippedHonestly() {
        RecastMeshDebug sink = new RecastMeshDebug(true);
        RecastMeshPublisher publisher = new RecastMeshPublisher();
        publisher.publishTiles(sink, List.of(tile(0, 0, null), tile(1, 0, flatTri(0))));
        assertEquals(1, sink.size());
        assertNull(sink.get(0, 0));

        publisher.publishTiles(sink, List.of(tile(0, 0, null)));
        assertEquals(0, sink.size());
    }

    @Test
    void disabledSinkStoresNothing() {
        RecastMeshDebug sink = new RecastMeshDebug(false);
        new RecastMeshPublisher().publishTiles(sink, List.of(tile(0, 0, flatTri(0))));
        assertEquals(0, sink.size());
    }
}
