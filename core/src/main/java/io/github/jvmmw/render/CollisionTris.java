package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * World-space shack triangles Recast gathers. Copied once at cell load so
 * the nav worker does not read live SceneNode matrices. Not a physics
 * world — player and NPC feet are Bullet.
 *
 * <p>AvoidNode triangles ({@code CollisionMesh.avoidTris}) bake into
 * a separate avoid list, never the ground soup {@link
 * #appendObjectTris} returns: upstream registers them with the
 * navigator as blocked {@code AreaType_null} areas
 * (navigatorimpl.cpp:51-63 @ f4bec41), but NavmeshBaker's
 * single-soup input has no blocked-area channel yet, so they are
 * retained here (owner-tagged, owner-removable, readable via
 * {@link #appendAvoidTris}) until that seam lands. No avoid snaps
 * means byte-identical ground behavior.
 */
public final class CollisionTris {
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Chunk> avoidChunks = new ArrayList<>();
    private final Matrix4 world = new Matrix4();
    private final Vector3 v = new Vector3();

    public synchronized void clear() {
        chunks.clear();
        avoidChunks.clear();
    }

    /** World-space triangles already copied off the live scene. Worker-safe. */
    public static final class Snap {
        public final float[] tris;
        public final Matrix4 world;
        public final long tileKey;
        /**
         * Batch-next20 slice 2: owner identity token (the placing
         * CellRef instance) so a later disable can find and remove
         * exactly this placement's chunks. Null = untagged, never
         * owner-removable.
         */
        public final Object owner;
        /**
         * True for AvoidNode (blocked-area) snaps: baked into the
         * avoid list, never the ground soup. False on every legacy
         * constructor, so existing call sites are unchanged.
         */
        public final boolean avoid;

        public Snap(float[] tris, Matrix4 world) {
            this(tris, world, Long.MIN_VALUE);
        }

        public Snap(float[] tris, Matrix4 world, long tileKey) {
            this(tris, world, tileKey, null);
        }

        public Snap(float[] tris, Matrix4 world, long tileKey, Object owner) {
            this(tris, world, tileKey, owner, false);
        }

        public Snap(float[] tris, Matrix4 world, long tileKey, Object owner, boolean avoid) {
            this.tris = tris;
            this.world = world;
            this.tileKey = tileKey;
            this.owner = owner;
            this.avoid = avoid;
        }
    }

    public synchronized void bakeSnaps(List<Snap> snaps) {
        clear();
        bakeInto(snaps);
    }

    /** Bake entering-tile snaps while keeping chunks for retained tiles. */
    public synchronized void bakeSnaps(List<Snap> snaps, java.util.Set<Long> retainTileKeys) {
        chunks.removeIf(chunk -> retainTileKeys == null || !retainTileKeys.contains(chunk.tileKey));
        avoidChunks.removeIf(chunk -> retainTileKeys == null || !retainTileKeys.contains(chunk.tileKey));
        bakeInto(snaps);
    }

    /** Copy another snapshot's ground and avoid chunks for the given tiles. Chunk data is immutable after bake. */
    public synchronized void copyRetainedFrom(CollisionTris other, java.util.Set<Long> tileKeys) {
        clear();
        synchronized (other) {
            for (Chunk chunk : other.chunks) {
                if (tileKeys.contains(chunk.tileKey)) {
                    chunks.add(chunk);
                }
            }
            for (Chunk chunk : other.avoidChunks) {
                if (tileKeys.contains(chunk.tileKey)) {
                    avoidChunks.add(chunk);
                }
            }
        }
    }

    private void bakeInto(List<Snap> snaps) {
        if (snaps == null) {
            return;
        }
        for (Snap snap : snaps) {
            addChunk(snap);
        }
    }

    /**
     * Append one live snapshot without clearing (stage 1.5 live-enable,
     * worldimp.cpp:718-729 @ f4bec41): GL verts stored as-is (the TES
     * conversion happens at gather time). Returns a copy of the padded
     * chunk AABB for tile-range enqueue, or null when nothing appended.
     * An avoid snap appends to the avoid list and returns its AABB the
     * same way.
     */
    public synchronized BoundingBox appendSnap(Snap snap) {
        Chunk chunk = addChunk(snap);
        return chunk == null ? null : new BoundingBox(chunk.aabb);
    }

    /**
     * Batch-next20 slice 2: remove every chunk owned by {@code owner}
     * (identity) and return copies of their padded AABBs for
     * tile-range rebake enqueue (worldimp.cpp:758-785 ->
     * scene.cpp:1056-1079 @ f4bec41). Ground boxes in insertion
     * order first, then avoid boxes in insertion order. Null owner
     * removes nothing: untagged chunks are never owner-removable.
     * Removal is list-level only; shared chunk instances
     * (copyRetainedFrom) are never mutated.
     */
    public synchronized List<BoundingBox> removeSnapsByOwner(Object owner) {
        List<BoundingBox> removed = new ArrayList<>();
        if (owner == null) {
            return removed;
        }
        chunks.removeIf(chunk -> takeIfOwned(chunk, owner, removed));
        avoidChunks.removeIf(chunk -> takeIfOwned(chunk, owner, removed));
        return removed;
    }

    private static boolean takeIfOwned(Chunk chunk, Object owner, List<BoundingBox> removed) {
        if (chunk.owner == owner) {
            removed.add(new BoundingBox(chunk.aabb));
            return true;
        }
        return false;
    }

    /** Transform one snap into a chunk and append it (avoid list for avoid snaps, else ground); null when guarded out or empty. */
    private Chunk addChunk(Snap snap) {
        if (snap == null || snap.tris == null || snap.tris.length < 9 || snap.world == null) {
            return null;
        }
        world.set(snap.world);
        float[] src = snap.tris;
        float[] dst = new float[src.length];
        Chunk chunk = new Chunk();
        chunk.aabb.inf();
        for (int i = 0; i + 2 < src.length; i += 3) {
            v.set(src[i], src[i + 1], src[i + 2]).mul(world);
            dst[i] = v.x;
            dst[i + 1] = v.y;
            dst[i + 2] = v.z;
            chunk.aabb.ext(v);
        }
        chunk.tris = dst;
        chunk.tileKey = snap.tileKey;
        chunk.owner = snap.owner;
        if (!chunk.aabb.isValid()) {
            return null;
        }
        chunk.aabb.min.add(-1f, -1f, -1f);
        chunk.aabb.max.add(1f, 1f, 1f);
        (snap.avoid ? avoidChunks : chunks).add(chunk);
        return chunk;
    }

    public synchronized void bake(List<CollisionMesh.Pending> pending) {
        clear();
        if (pending == null) {
            return;
        }
        for (CollisionMesh.Pending pnd : pending) {
            if (pnd.mesh == null || pnd.node == null
                || (pnd.mesh.isEmpty() && !pnd.mesh.hasAvoid())) {
                continue;
            }
            long tileKey = ((long) pnd.gridX << 32) ^ (pnd.gridY & 0xffffffffL);
            if (!pnd.mesh.isEmpty()) {
                world.set(pnd.node.world);
                float[] src = pnd.mesh.tris;
                float[] dst = new float[src.length];
                Chunk chunk = new Chunk();
                chunk.aabb.inf();
                for (int i = 0; i + 2 < src.length; i += 3) {
                    v.set(src[i], src[i + 1], src[i + 2]).mul(world);
                    dst[i] = v.x;
                    dst[i + 1] = v.y;
                    dst[i + 2] = v.z;
                    chunk.aabb.ext(v);
                }
                chunk.tris = dst;
                chunk.tileKey = tileKey;
                if (chunk.aabb.isValid()) {
                    chunk.aabb.min.add(-1f, -1f, -1f);
                    chunk.aabb.max.add(1f, 1f, 1f);
                    chunks.add(chunk);
                }
            }
            if (pnd.mesh.hasAvoid()) {
                addChunk(new Snap(pnd.mesh.avoidTris, pnd.node.world, tileKey, null, true));
            }
        }
    }

    /** Packed xyz triples of object triangles whose AABB overlaps the GL XZ box. */
    public synchronized void appendObjectTris(float minX, float maxX, float minZ, float maxZ, FloatBuf xyz) {
        for (Chunk chunk : chunks) {
            if (chunk.aabb.max.x < minX || chunk.aabb.min.x > maxX
                || chunk.aabb.max.z < minZ || chunk.aabb.min.z > maxZ) {
                continue;
            }
            xyz.add(chunk.tris);
        }
    }

    /** Packed xyz triples of AvoidNode triangles whose AABB overlaps the GL XZ box. */
    public synchronized void appendAvoidTris(float minX, float maxX, float minZ, float maxZ, FloatBuf xyz) {
        for (Chunk chunk : avoidChunks) {
            if (chunk.aabb.max.x < minX || chunk.aabb.min.x > maxX
                || chunk.aabb.max.z < minZ || chunk.aabb.min.z > maxZ) {
                continue;
            }
            xyz.add(chunk.tris);
        }
    }

    /** Whether any AvoidNode chunk is retained. No baker consumer yet; fail-open guard for the seam. */
    public synchronized boolean hasAvoidTris() {
        return !avoidChunks.isEmpty();
    }

    private static final class Chunk {
        final BoundingBox aabb = new BoundingBox();
        float[] tris = new float[0];
        long tileKey = Long.MIN_VALUE;
        /** Batch-next20 slice 2: placing-ref identity token; null = untagged. */
        Object owner;
    }
}
