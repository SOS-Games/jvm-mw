package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: {@code CollisionMesh.offer} runs on prefetch worker threads
 * concurrently, but extraction composed node matrices and emitted verts
 * through static scratch ({@code TMP_M}/{@code TMP_V}). Interleaved builds
 * baked spikes into random interned colliders until restart. Builds must
 * now be thread-isolated and identical under concurrency.
 */
class CollisionMeshConcurrentBuildTest {
    private static final float EPS = 1e-4f;

    private static NiTriBasedGeom geomAt(float dx) {
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.recordName = "NiTriShape";
        geom.data = 4;
        geom.transform.translation.set(dx, 0f, 0f);
        return geom;
    }

    private static NifFile fixture(float base) {
        NiNode root = new NiNode();
        root.recordName = "NiNode";
        root.children.add(1);
        root.children.add(2);
        root.children.add(3);
        NiTriShapeData data = new NiTriShapeData();
        data.vertices = new float[] {0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f, 10f};
        data.triangles = new short[] {0, 1, 2};
        NifFile file = new NifFile();
        NifRecord[] records = {root, geomAt(base), geomAt(base + 100f), geomAt(base + 200f), data};
        for (int i = 0; i < records.length; i++) {
            records[i].recordIndex = i;
            file.records.add(records[i]);
        }
        file.roots.add(0);
        return file;
    }

    private static float[] expected(float base) {
        float[] out = new float[27];
        for (int g = 0; g < 3; g++) {
            float dx = base + g * 100f;
            float[] tri = {dx, 0f, 0f, dx + 10f, 0f, 0f, dx, 0f, 10f};
            System.arraycopy(tri, 0, out, g * 9, 9);
        }
        return out;
    }

    @Test
    void concurrentBuildsMatchSerialTris() throws Exception {
        NifFile a = fixture(0f);
        NifFile b = fixture(1000f);
        float[] wantA = expected(0f);
        float[] wantB = expected(1000f);
        int threads = 8;
        int rounds = 60;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            boolean useA = (t % 2 == 0);
            futures.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < rounds; i++) {
                    CollisionMesh mesh = CollisionMesh.build(useA ? a : b);
                    assertArrayEquals(useA ? wantA : wantB, mesh.tris, EPS);
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS));
    }
}
