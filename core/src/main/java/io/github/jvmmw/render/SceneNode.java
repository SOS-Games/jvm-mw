package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One node in the cell: a local pose, children, and optional meshes.
 * World pose is parent’s world times local. Static pieces keep the world
 * pose from load. A direct child of the cell root is a chunk: one world
 * box around its meshes. The renderer skips a chunk that is off camera
 * instead of testing every mesh inside it.
 *
 * actor marks NPCs and creatures so water reflections skip them.
 * skipMeshes is collision or marker extra data from the .nif (not drawn).
 * Picking up an item unparents it instead.
 * moved means the local pose changed and this chunk needs updateWorld.
 */
public final class SceneNode {
    private static final Vector3 CORNER = new Vector3();

    public String name = "";
    public SceneNode parent;
    public final List<SceneNode> children = new ArrayList<>();
    public final Matrix4 local = new Matrix4();
    public final Matrix4 world = new Matrix4();
    public final List<MeshInstance> meshes = new ArrayList<>();
    public boolean skipMeshes;
    public boolean actor;
    /** False hides this subtree from every draw walk (the first-person player body). */
    public boolean visible = true;
    /** Pathgrid / navmesh overlays. Water cameras skip these. */
    public boolean debugDraw;
    /** Direct child of the cell root. The cull walk can reject this whole subtree. */
    public boolean chunk;
    /** Exterior tile node: direct child of the cell root owning one TES cell grid square. */
    public boolean tile;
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
        absorb(this);
        boundReady = bMinX <= bMaxX;
        chunk = true;
    }

    private void absorb(SceneNode node) {
        if (!node.skipMeshes) {
            for (int i = 0; i < node.meshes.size(); i++) {
                MeshGpu mesh = node.meshes.get(i).mesh;
                if (mesh.localMin[0] > mesh.localMax[0]) {
                    continue;
                }
                Matrix4 w = node.world;
                for (int x = 0; x < 2; x++) {
                    for (int y = 0; y < 2; y++) {
                        for (int z = 0; z < 2; z++) {
                            CORNER.set(
                                x == 0 ? mesh.localMin[0] : mesh.localMax[0],
                                y == 0 ? mesh.localMin[1] : mesh.localMax[1],
                                z == 0 ? mesh.localMin[2] : mesh.localMax[2]);
                            CORNER.mul(w);
                            if (CORNER.x < bMinX) {
                                bMinX = CORNER.x;
                            }
                            if (CORNER.y < bMinY) {
                                bMinY = CORNER.y;
                            }
                            if (CORNER.z < bMinZ) {
                                bMinZ = CORNER.z;
                            }
                            if (CORNER.x > bMaxX) {
                                bMaxX = CORNER.x;
                            }
                            if (CORNER.y > bMaxY) {
                                bMaxY = CORNER.y;
                            }
                            if (CORNER.z > bMaxZ) {
                                bMaxZ = CORNER.z;
                            }
                        }
                    }
                }
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            absorb(node.children.get(i));
        }
    }

    public void collectAabb(BoundingBox box) {
        if (!skipMeshes) {
            for (MeshInstance inst : meshes) {
                inst.mesh.expandWorldAabb(world, box);
            }
        }
        for (SceneNode child : children) {
            child.collectAabb(box);
        }
    }
}
