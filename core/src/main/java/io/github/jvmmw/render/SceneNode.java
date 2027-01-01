package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One node in the cell: a local pose, children, and optional meshes.
 * World pose is parent’s world times local. Static pieces keep the world
 * pose from load. A direct child of the cell root is a chunk: one world
 * box around its meshes. The renderer skips a chunk that is off camera
 * instead of testing every mesh inside it. Skinned meshes contribute
 * their posed vertex box, so a rebuilt chunk follows the current pose.
 *
 * actor marks NPCs and creatures so water reflections skip them.
 * skipMeshes is collision or marker extra data from the .nif (not drawn).
 * Picking up an item unparents it instead.
 * moved means the local pose changed and this chunk needs updateWorld.
 */
public final class SceneNode {
    // No shared scratch box: absorb takes a caller-local box so parallel chunk-bounds rebuilds stay thread-safe.

    public String name = "";
    /** NIF record index stamped at build/clone (Batch AS); -1 unstamped. */
    public int recordIndex = -1;
    public SceneNode parent;
    public final List<SceneNode> children = new ArrayList<>();
    public final Matrix4 local = new Matrix4();
    public final Matrix4 world = new Matrix4();
    public final List<MeshInstance> meshes = new ArrayList<>();
    public boolean skipMeshes;
    public boolean actor;
    /** First-person subtree root (player hands/weapon). Drawn depth-cleared with its own FOV. */
    public boolean firstPerson;
    /** False hides this subtree from every draw walk (the first-person player body). */
    public boolean visible = true;
    /** Pathgrid / navmesh overlays. Water cameras skip these. */
    public boolean debugDraw;
    /** Direct child of the cell root. The cull walk can reject this whole subtree. */
    public boolean chunk;
    /** Exterior tile node: direct child of the cell root owning one TES cell grid square. */
    public boolean tile;
    /** Placed-static instanced batch node: carries one dummy instance whose placedBatch draws the tile batch. */
    public boolean placedBatchNode;
    public int tileGx;
    public int tileGy;
    /** Local pose changed. The cell update refreshes world from the parent. */
    public boolean moved;
    public boolean boundReady;
    public float bMinX;
    public float bMinY;
    public float bMinZ;
    public float bMaxX;
    public float bMaxY;
    public float bMaxZ;
    private String nameKey;

    public void addChild(SceneNode child) {
        child.parent = this;
        children.add(child);
    }

    /** Grid key of the tile subtree this node hangs under, or {@code Long.MIN_VALUE} outside one. */
    public long tileKey() {
        for (SceneNode n = this; n != null; n = n.parent) {
            if (n.tile) {
                return ((long) n.tileGx << 32) ^ (n.tileGy & 0xffffffffL);
            }
        }
        return Long.MIN_VALUE;
    }

    public void removeFromParent() {
        if (parent != null) {
            parent.children.remove(this);
            parent = null;
        }
    }

    /** Lowercase name, cached. Bone skinning looks bones up by this every pose. */
    public String nameKey() {
        if (nameKey == null) {
            nameKey = name == null ? "" : name.toLowerCase(Locale.ROOT);
        }
        return nameKey;
    }

    public void updateWorld(Matrix4 parentWorld) {
        world.set(parentWorld).mul(local);
        for (int i = 0; i < children.size(); i++) {
            children.get(i).updateWorld(world);
        }
    }

    /** Loose world box around a moving actor. Replaces a full mesh walk. */
    public void boundAround(float x, float y, float z, float radius) {
        bMinX = x - radius;
        bMinY = y - radius;
        bMinZ = z - radius;
        bMaxX = x + radius;
        bMaxY = y + radius;
        bMaxZ = z + radius;
        boundReady = true;
        chunk = true;
    }

    /** World box of this chunk and everything under it. Call after world poses exist. */
    public void rebuildChunkBounds() {
        bMinX = Float.POSITIVE_INFINITY;
        bMinY = Float.POSITIVE_INFINITY;
        bMinZ = Float.POSITIVE_INFINITY;
        bMaxX = Float.NEGATIVE_INFINITY;
        bMaxY = Float.NEGATIVE_INFINITY;
        bMaxZ = Float.NEGATIVE_INFINITY;
        absorb(this, new BoundingBox());
        boundReady = bMinX <= bMaxX;
        chunk = true;
    }

    private void absorb(SceneNode node, BoundingBox scratch) {
        // Batch dummies carry a template at identity; covered instances already count via their real nodes.
        if (node.placedBatchNode) {
            return;
        }
        if (!node.skipMeshes) {
            for (int i = 0; i < node.meshes.size(); i++) {
                scratch.inf();
                node.meshes.get(i).expandWorldAabb(node.world, scratch);
                if (scratch.min.x > scratch.max.x) {
                    continue;
                }
                if (scratch.min.x < bMinX) {
                    bMinX = scratch.min.x;
                }
                if (scratch.min.y < bMinY) {
                    bMinY = scratch.min.y;
                }
                if (scratch.min.z < bMinZ) {
                    bMinZ = scratch.min.z;
                }
                if (scratch.max.x > bMaxX) {
                    bMaxX = scratch.max.x;
                }
                if (scratch.max.y > bMaxY) {
                    bMaxY = scratch.max.y;
                }
                if (scratch.max.z > bMaxZ) {
                    bMaxZ = scratch.max.z;
                }
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            absorb(node.children.get(i), scratch);
        }
    }

    public void collectAabb(BoundingBox box) {
        if (!skipMeshes) {
            for (MeshInstance inst : meshes) {
                inst.expandWorldAabb(world, box);
            }
        }
        for (SceneNode child : children) {
            child.collectAabb(box);
        }
    }
}
