package io.github.jvmmw.render;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * GL adapter over the frozen pure-data {@code RecastMeshDebug}: builds
 * one {@code recastmesh-debug} triangle group under the cellRoot while
 * {@link #visible} is on, rebuilding only tiles whose version changed.
 *
 * DIFFERS: OpenMW's RecastMesh holds its tile groups and versions in
 * its own map (recastmesh.hpp:41-53); the frozen Java source exposes
 * only {@code get(tileX, tileY)} and {@code size()}, no tile
 * enumeration, so the per-tile version fingerprint is read from its
 * private groups map reflectively and compared with
 * {@code RecastMeshDebug.sameVersion}. If that read fails, attach
 * builds nothing and refresh reports no change rather than guessing.
 */
public final class RecastMeshGlDebug {
    public static boolean visible = false;

    private final RecastMeshDebug source;
    private final List<MeshGpu> owned = new ArrayList<>();
    private final Map<Long, List<MeshGpu>> tiled = new HashMap<>();
    private final Map<Long, TileSnapshot> snapshot = new HashMap<>();
    private SceneNode group;

    private static final class TileSnapshot {
        final long generation;
        final long revision;
        final RecastMeshDebug.MeshData data;

        TileSnapshot(long generation, long revision, RecastMeshDebug.MeshData data) {
            this.generation = generation;
            this.revision = revision;
            this.data = data;
        }
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:20-26 @ f4bec41
    public RecastMeshGlDebug(RecastMeshDebug source) {
        this.source = source != null ? source : new RecastMeshDebug(true);
    }

    /** Java accessor for the wrapped source (mirrors the frozen get/size accessor precedent). */
    public RecastMeshDebug source() {
        return source;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:34-42 @ f4bec41
    public static boolean toggleVisible() {
        visible = !visible;
        return visible;
    }

    // OpenMW components/sceneutil/recastmesh.cpp:44-75 @ f4bec41
    public SceneNode attach(SceneNode cellRoot) {
        if (!visible || cellRoot == null) {
            return null;
        }
        Map<Long, TileSnapshot> current = snapshotOf(source);
        if (current == null || current.isEmpty() || source.size() == 0) {
            detach();
            return null;
        }
        detach();
        group = new SceneNode();
        group.name = "recastmesh-debug";
        group.debugDraw = true;
        for (Map.Entry<Long, TileSnapshot> e : current.entrySet()) {
            List<MeshGpu> made = buildTileMeshes(e.getValue().data);
            if (!made.isEmpty()) {
                tiled.put(e.getKey(), made);
            }
        }
        if (group.meshes.isEmpty()) {
            group = null;
            tiled.clear();
            return null;
        }
        cellRoot.addChild(group);
        group.moved = true;
        snapshot.putAll(current);
        return group;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:44-100 @ f4bec41
    public boolean refreshIfChanged(SceneNode cellRoot) {
        if (!visible || group == null || cellRoot == null) {
            return false;
        }
        Map<Long, TileSnapshot> current = snapshotOf(source);
        if (current == null) {
            return false;
        }
        boolean changed = false;
        for (Long key : new ArrayList<>(snapshot.keySet())) {
            if (!current.containsKey(key)) {
                dropTile(key);
                snapshot.remove(key);
                changed = true;
            }
        }
        for (Map.Entry<Long, TileSnapshot> e : current.entrySet()) {
            TileSnapshot old = snapshot.get(e.getKey());
            TileSnapshot now = e.getValue();
            if (old != null && RecastMeshDebug.sameVersion(
                    old.generation, old.revision, now.generation, now.revision)) {
                snapshot.put(e.getKey(), now);
                continue;
            }
            dropTile(e.getKey());
            List<MeshGpu> made = buildTileMeshes(now.data);
            if (!made.isEmpty()) {
                tiled.put(e.getKey(), made);
            }
            snapshot.put(e.getKey(), now);
            changed = true;
        }
        if (changed) {
            if (group.parent != cellRoot) {
                group.removeFromParent();
                cellRoot.addChild(group);
            }
            group.moved = true;
        }
        return changed;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:102-106 @ f4bec41
    // OpenMW apps/openmw/mwrender/recastmesh.cpp:114-118 @ f4bec41
    public void detach() {
        if (group != null) {
            group.removeFromParent();
            group = null;
        }
        DebugMeshGl.disposeAll(owned);
        tiled.clear();
        snapshot.clear();
    }

    /** Java accessor: whether a group is currently parented (PathgridDebug.java:72-74 precedent). */
    public boolean attached() {
        return group != null;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:59-73 @ f4bec41
    private List<MeshGpu> buildTileMeshes(RecastMeshDebug.MeshData data) {
        List<MeshGpu> made = new ArrayList<>();
        if (data == null || group == null) {
            return made;
        }
        DebugMeshPacking.PackedTriangles packed = DebugMeshPacking.packTriangles(data);
        int before = owned.size();
        DebugMeshGl.buildTriangles(packed, owned);
        for (int i = before; i < owned.size(); i++) {
            MeshGpu mesh = owned.get(i);
            made.add(mesh);
            group.meshes.add(new MeshInstance(mesh));
        }
        return made;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:49-57 @ f4bec41
    private void dropTile(long key) {
        List<MeshGpu> old = tiled.remove(key);
        if (old == null || old.isEmpty() || group == null) {
            return;
        }
        Set<MeshGpu> gone = new HashSet<>(old);
        group.meshes.removeIf(inst -> gone.contains(inst.mesh));
        for (MeshGpu gpu : old) {
            owned.remove(gpu);
            gpu.dispose();
        }
    }

    private static Map<Long, TileSnapshot> snapshotOf(RecastMeshDebug src) {
        try {
            Field groupsField = RecastMeshDebug.class.getDeclaredField("groups");
            groupsField.setAccessible(true);
            Map<?, ?> groups = (Map<?, ?>) groupsField.get(src);
            Map<Long, TileSnapshot> out = new HashMap<>();
            for (Map.Entry<?, ?> e : groups.entrySet()) {
                Object entry = e.getValue();
                Field generationField = entry.getClass().getDeclaredField("generation");
                generationField.setAccessible(true);
                Field revisionField = entry.getClass().getDeclaredField("revision");
                revisionField.setAccessible(true);
                Field dataField = entry.getClass().getDeclaredField("data");
                dataField.setAccessible(true);
                out.put((Long) e.getKey(), new TileSnapshot(
                    generationField.getLong(entry),
                    revisionField.getLong(entry),
                    (RecastMeshDebug.MeshData) dataField.get(entry)));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }
}
