package io.github.jvmmw.render;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * GL adapter over the frozen pure-data {@code ActorsPathsDebug}: builds
 * one {@code actorspaths-debug} line group under the cellRoot while
 * {@link #visible} is on, and rebuilds it only when the source data
 * changed. Rebuild-on-change only is binding: a per-frame MeshGpu
 * rebuild allocates VAOs.
 *
 * DIFFERS: OpenMW's ActorsPaths holds its OSG groups in its own map
 * (actorspaths.hpp:54-60); the frozen Java source exposes only
 * {@code get(actor)} and {@code size()}, no actor enumeration, so the
 * change fingerprint and the path list are read from its private
 * groups map reflectively. If that read fails, attach/refresh build
 * nothing rather than guessing. The strip polyline is expanded into
 * independent segment pairs because MeshGpu lines have no strip mode
 * here (PathgridDebug lines are independent pairs too).
 */
public final class ActorsPathsGlDebug {
    public static boolean visible = false;

    private final ActorsPathsDebug source;
    private final List<MeshGpu> owned = new ArrayList<>();
    private SceneNode group;
    private final IdentityHashMap<Object, Snapshot> snapshot = new IdentityHashMap<>();

    private static final class Snapshot {
        final ActorsPathsDebug.AgentPath path;
        final int[] lengths;

        Snapshot(ActorsPathsDebug.AgentPath path, int[] lengths) {
            this.path = path;
            this.lengths = lengths;
        }
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:44-50 @ f4bec41
    public ActorsPathsGlDebug(ActorsPathsDebug source) {
        this.source = source != null ? source : new ActorsPathsDebug(true);
    }

    /** Java accessor for the wrapped source (mirrors the frozen get/size accessor precedent). */
    public ActorsPathsDebug source() {
        return source;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:58-66 @ f4bec41
    public static boolean toggleVisible() {
        visible = !visible;
        return visible;
    }

    // OpenMW components/sceneutil/agentpath.cpp:40-74 @ f4bec41
    // OpenMW components/sceneutil/detourdebugdraw.cpp:87-99 @ f4bec41
    public SceneNode attach(SceneNode cellRoot) {
        if (!visible || cellRoot == null) {
            return null;
        }
        IdentityHashMap<Object, Snapshot> current = snapshotOf(source);
        if (current == null || current.isEmpty() || source.size() == 0) {
            detach();
            return null;
        }
        detach();
        group = new SceneNode();
        group.name = "actorspaths-debug";
        group.debugDraw = true;
        for (Snapshot entry : current.values()) {
            buildPathMeshes(entry.path);
        }
        if (group.meshes.isEmpty()) {
            group = null;
            snapshot.clear();
            return null;
        }
        cellRoot.addChild(group);
        group.moved = true;
        snapshot.putAll(current);
        return group;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:68-88 @ f4bec41
    public boolean refreshIfChanged(SceneNode cellRoot) {
        if (!visible || group == null || cellRoot == null) {
            return false;
        }
        IdentityHashMap<Object, Snapshot> current = snapshotOf(source);
        if (current == null) {
            return false;
        }
        if (current.isEmpty() || source.size() == 0) {
            detach();
            return true;
        }
        if (sameSnapshot(current)) {
            return false;
        }
        DebugMeshGl.disposeAll(owned);
        group.meshes.clear();
        snapshot.clear();
        for (Snapshot entry : current.values()) {
            buildPathMeshes(entry.path);
        }
        snapshot.putAll(current);
        if (group.parent != cellRoot) {
            group.removeFromParent();
            cellRoot.addChild(group);
        }
        group.moved = true;
        return true;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:90-98 @ f4bec41
    // OpenMW apps/openmw/mwrender/actorspaths.cpp:129-134 @ f4bec41
    public void detach() {
        if (group != null) {
            group.removeFromParent();
            group = null;
        }
        DebugMeshGl.disposeAll(owned);
        snapshot.clear();
    }

    /** Java accessor: whether a group is currently parented (PathgridDebug.java:72-74 precedent). */
    public boolean attached() {
        return group != null;
    }

    // OpenMW components/sceneutil/agentpath.cpp:14-35 @ f4bec41
    private void buildPathMeshes(ActorsPathsDebug.AgentPath path) {
        if (path == null) {
            return;
        }
        addSegments(path.crossLines, path.crossColors);
        addSegments(path.cylinderLines, path.cylinderColors);
        addSegments(path.circleLines, path.circleColors);
        addStrip(path.strip, path.stripColors);
    }

    // OpenMW components/sceneutil/detourdebugdraw.cpp:87-99 @ f4bec41
    private void addSegments(float[] xyz, float[] rgba) {
        if (xyz == null || xyz.length == 0) {
            return;
        }
        float[] packed = DebugMeshPacking.packSegments(xyz, rgba);
        short[] indices = DebugMeshPacking.sequentialIndices(xyz.length / 3);
        MeshGpu mesh = DebugMeshGl.buildLines(packed, indices, owned);
        if (mesh != null) {
            group.meshes.add(new MeshInstance(mesh));
        }
    }

    // OpenMW components/sceneutil/agentpath.cpp:61-69 @ f4bec41
    private void addStrip(float[] strip, float[] colors) {
        if (strip == null) {
            return;
        }
        int verts = strip.length / 3;
        if (verts < 2) {
            return;
        }
        float[] segXyz = new float[(verts - 1) * 2 * 3];
        float[] segColors = new float[(verts - 1) * 2 * 4];
        for (int i = 0; i < verts - 1; i++) {
            System.arraycopy(strip, i * 3, segXyz, i * 6, 3);
            System.arraycopy(strip, (i + 1) * 3, segXyz, i * 6 + 3, 3);
            if (colors != null && i * 4 < colors.length) {
                System.arraycopy(colors, i * 4, segColors, i * 8, Math.min(4, colors.length - i * 4));
            }
            if (colors != null && (i + 1) * 4 < colors.length) {
                System.arraycopy(colors, (i + 1) * 4, segColors, i * 8 + 4,
                    Math.min(4, colors.length - (i + 1) * 4));
            }
        }
        addSegments(segXyz, colors == null ? null : segColors);
    }

    private boolean sameSnapshot(IdentityHashMap<Object, Snapshot> current) {
        if (current.size() != snapshot.size()) {
            return false;
        }
        for (Map.Entry<Object, Snapshot> e : current.entrySet()) {
            Snapshot old = snapshot.get(e.getKey());
            if (old == null || old.path != e.getValue().path
                    || !Arrays.equals(old.lengths, e.getValue().lengths)) {
                return false;
            }
        }
        return true;
    }

    private static IdentityHashMap<Object, Snapshot> snapshotOf(ActorsPathsDebug src) {
        try {
            Field groupsField = ActorsPathsDebug.class.getDeclaredField("groups");
            groupsField.setAccessible(true);
            Map<?, ?> groups = (Map<?, ?>) groupsField.get(src);
            IdentityHashMap<Object, Snapshot> out = new IdentityHashMap<>();
            for (Map.Entry<?, ?> e : groups.entrySet()) {
                Field pathField = e.getValue().getClass().getDeclaredField("path");
                pathField.setAccessible(true);
                ActorsPathsDebug.AgentPath path =
                    (ActorsPathsDebug.AgentPath) pathField.get(e.getValue());
                out.put(e.getKey(), new Snapshot(path, lengthsOf(path)));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static int[] lengthsOf(ActorsPathsDebug.AgentPath path) {
        if (path == null) {
            return new int[0];
        }
        return new int[] {
            lengthOf(path.crossLines), lengthOf(path.crossColors),
            lengthOf(path.cylinderLines), lengthOf(path.cylinderColors),
            lengthOf(path.circleLines), lengthOf(path.circleColors),
            lengthOf(path.strip), lengthOf(path.stripColors)
        };
    }

    private static int lengthOf(float[] array) {
        return array == null ? -1 : array.length;
    }
}
