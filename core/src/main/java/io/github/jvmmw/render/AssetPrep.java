package io.github.jvmmw.render;

import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmLevc;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Matrix4;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Parses meshes, decodes textures, and builds land and collision arrays
 * off the main thread. Four workers share that CPU work. The main thread
 * only uploads to GL and inserts bodies into the Bullet world. Workers
 * never call GL and never add to a live scene or physics world.
 */
public final class AssetPrep {
    private static final int PREP_THREADS = 4;
    private static final ExecutorService PREP = Executors.newFixedThreadPool(PREP_THREADS, r -> {
        Thread t = new Thread(r, "asset-prep");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService BAKE = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "asset-bake");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger JOBS = new AtomicInteger();

    private AssetPrep() {
    }

    /** True while a prefetch for some cell is still parsing or decoding. */
    public static boolean pending() {
        return JOBS.get() > 0;
    }

    /** Queue CPU prep for every mesh and land tile this cell will place. */
    public static void prefetch(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return;
        }
        List<Runnable> tasks = new ArrayList<>();
        collect(cell, tasks);
        for (Runnable task : tasks) {
            JOBS.incrementAndGet();
            PREP.execute(() -> {
                try {
                    task.run();
                } catch (Exception e) {
                    Gdx.app.error("AssetPrep", "prefetch", e);
                } finally {
                    JOBS.decrementAndGet();
                }
            });
        }
    }

    /**
     * Transform collision triangles into world space on the bake thread.
     * {@code whenDone} runs on that thread when the bake has finished or failed.
     */
    public static void bake(CollisionTris tris, List<CollisionTris.Snap> snaps, int gen, AtomicInteger liveGen,
        Runnable whenDone) {
        bake(tris, snaps, null, gen, liveGen, whenDone);
    }

    /** Bake entering-tile snaps while keeping chunks for the retained tiles. Null retain clears all. */
    public static void bake(CollisionTris tris, List<CollisionTris.Snap> snaps, java.util.Set<Long> retainTileKeys,
        int gen, AtomicInteger liveGen, Runnable whenDone) {
        BAKE.execute(() -> {
            long start = System.nanoTime();
            try {
                if (gen == liveGen.get()) {
                    if (retainTileKeys == null) {
                        tris.bakeSnaps(snaps);
                    } else {
                        tris.bakeSnaps(snaps, retainTileKeys);
                    }
                }
            } catch (Exception e) {
                Gdx.app.error("AssetPrep", "bake", e);
            } finally {
                PerfTrace.add("prep.recast", System.nanoTime() - start);
                if (gen == liveGen.get() && whenDone != null) {
                    whenDone.run();
                }
            }
        });
    }

    private static void collect(EsmFile.LoadedCell cell, List<Runnable> tasks) {
        Set<String> meshes = new LinkedHashSet<>();
        if (!cell.interior) {
            java.util.Map<Long, io.github.jvmmw.esm.LandRecord> byGrid =
                LandMesh.indexLands(cell.lands);
            if (!cell.tiles.isEmpty()) {
                for (EsmFile.GridTile tile : cell.tiles) {
                    if (tile.land != null) {
                        tasks.add(() -> LandMesh.prepare(tile.land, tile.effectiveTier(), tile.fineEdges, byGrid));
                    }
                }
            } else if (cell.land != null) {
                tasks.add(() -> LandMesh.prepare(cell.land, false, 0, byGrid));
            }
            for (String tex : cell.landTextures.values()) {
                if (tex != null && !tex.isEmpty()) {
                    String path = TexturePaths.correctTexturePath(tex, TestData::vfsExists);
                    tasks.add(() -> GpuCache.prefetchTexture(path));
                }
            }
        }
        meshes.add("meshes/xbase_anim.nif");
        meshes.add("meshes/base_anim.nif");
        meshes.add("meshes/base_anim_female.nif");
        meshes.add("meshes/base_animkna.nif");
        List<String> actorMeshes = new ArrayList<>();
        for (CellRef ref : cell.refs) {
            if (ref.deleted || ref.refId.isEmpty() || EsmFile.isHiddenMarker(ref.refId)) {
                continue;
            }
            String key = ref.refId.toLowerCase(Locale.ROOT);
            EsmNpc npc = cell.npcs.get(key);
            if (npc != null) {
                actorMeshes.clear();
                NpcMannequin.addMeshPaths(npc, cell, actorMeshes);
                meshes.addAll(actorMeshes);
                continue;
            }
            EsmCreature crea = cell.creatures.get(key);
            if (crea != null) {
                addCreature(crea, meshes);
                continue;
            }
            EsmLevc list = cell.levc.get(key);
            if (list != null) {
                for (EsmLevc.Entry entry : list.entries) {
                    EsmCreature rolled = cell.creatures.get(entry.id.toLowerCase(Locale.ROOT));
                    if (rolled != null) {
                        addCreature(rolled, meshes);
                    }
                }
                continue;
            }
            EsmObject obj = cell.objects.get(key);
            if (obj != null && obj.model != null && !obj.model.isEmpty()) {
                meshes.add(meshFor(obj));
            }
        }
        for (String mesh : meshes) {
            tasks.add(() -> prefetchOne(mesh));
        }
    }

    private static void addCreature(EsmCreature crea, Set<String> meshes) {
        if (crea.model == null || crea.model.isEmpty()) {
            return;
        }
        String mesh = TexturePaths.normalizeMeshPath(crea.model);
        meshes.add(TexturePaths.correctActorModelPath(mesh, TestData::vfsExists));
    }

    private static String meshFor(EsmObject obj) {
        String mesh = TexturePaths.normalizeMeshPath(obj.model);
        if (!"CONT".equals(obj.rec) && !"DOOR".equals(obj.rec)) {
            return mesh;
        }
        String anim = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        if (anim.equals(mesh) || TestData.vfsExists(anim)) {
            return anim;
        }
        return mesh;
    }

    private static void prefetchOne(String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        String key = TexturePaths.normalizeMeshPath(path);
        if (GpuCache.isParsed(key) || !TestData.vfsExists(key)) {
            return;
        }
        try {
            NifFile nif = GpuCache.nifFile(key);
            if (key.endsWith(".nif")) {
                prefetchTextures(nif);
                CollisionMesh.offer(key, nif);
                String kf = TexturePaths.nifToKf(key);
                if (!kf.equals(key) && TestData.vfsExists(kf) && !GpuCache.isParsed(kf)) {
                    try {
                        GpuCache.nifFile(kf);
                    } catch (Exception e) {
                        logFailureThrottled(kf, e);
                    }
                }
            }
        } catch (Exception e) {
            logFailureThrottled(key, e);
        }
    }

    // Prefetch runs over every placed mesh, so one bad record type (for
    // example NiPixelData) used to dump a full stack per mesh and bury
    // real startup errors. Log the first failure of each kind in full,
    // then only a running count every 100 repeats.
    private static final Map<String, AtomicInteger> FAILURE_COUNTS = new ConcurrentHashMap<>();

    private static void logFailureThrottled(String path, Exception error) {
        String message = String.valueOf(error.getMessage());
        if (message.length() > 100) {
            message = message.substring(0, 100);
        }
        String signature = error.getClass().getSimpleName() + ": " + message;
        int count = FAILURE_COUNTS
                .computeIfAbsent(signature, ignored -> new AtomicInteger())
                .incrementAndGet();
        if (count == 1) {
            Gdx.app.error("AssetPrep", path, error);
        } else if (count % 100 == 0) {
            Gdx.app.error("AssetPrep", "suppressed " + count
                    + " repeated failures like " + path + " (" + signature + ")");
        }
    }

    private static void prefetchTextures(NifFile nif) {
        for (NifRecord rec : nif.records) {
            if (rec instanceof NiSourceTexture st && st.file != null && !st.file.isEmpty()) {
                GpuCache.prefetchTexture(TexturePaths.correctTexturePath(st.file, TestData::vfsExists));
            }
        }
    }

    /** Copy of each placed collider’s triangles and world matrix. Main thread, before the bake. */
    public static List<CollisionTris.Snap> snapshot(List<CollisionMesh.Pending> pending) {
        List<CollisionTris.Snap> snaps = new ArrayList<>();
        if (pending == null) {
            return snaps;
        }
        for (CollisionMesh.Pending pnd : pending) {
            if (pnd == null || pnd.mesh == null || pnd.node == null
                    || (pnd.mesh.isEmpty() && !pnd.mesh.hasAvoid())) {
                continue;
            }
            long tileKey = ((long) pnd.gridX << 32) ^ (pnd.gridY & 0xffffffffL);
            // Batch-next20 slice 2: tag with the placing ref so a later
            // disable can remove exactly this placement's chunks.
            if (!pnd.mesh.isEmpty()) {
                snaps.add(new CollisionTris.Snap(pnd.mesh.tris, new Matrix4(pnd.node.world),
                        tileKey, pnd.ref));
            }
            if (pnd.mesh.hasAvoid()) {
                snaps.add(new CollisionTris.Snap(pnd.mesh.avoidTris, new Matrix4(pnd.node.world),
                        tileKey, pnd.ref, true));
            }
        }
        return snaps;
    }
}
