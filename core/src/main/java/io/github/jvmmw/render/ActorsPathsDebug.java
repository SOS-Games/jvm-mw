package io.github.jvmmw.render;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-actor live Recast path overlay data (the toggle behind the
 * ActorsPaths render mode). Pure data builder: callers pass a path,
 * start, end, agent bounds and max climb as plain values and get back
 * line/circle/strip vertex arrays in Morrowind world coordinates
 * (x, y, z-up). No GL calls; a renderer uploads the arrays when the
 * debug mode is on. The manager half mirrors OpenMW's per-actor map:
 * update replaces an actor's entry while enabled, remove drops one
 * actor, removeCell drops a whole cell, updatePtr moves an actor to
 * its updated cell.
 */
public final class ActorsPathsDebug {
    // OpenMW components/detournavigator/collisionshapetype.hpp:8-13 @ f4bec41
    public enum ShapeType {
        AABB(0),
        ROTATING_BOX(1),
        CYLINDER(2);

        public final int value;

        ShapeType(int value) {
            this.value = value;
        }
    }

    /** Segment counts for the external Recast debug-draw helpers (see buildAgentPath). */
    public static final int DEFAULT_CYLINDER_SEGMENTS = 16;
    public static final int DEFAULT_CIRCLE_SEGMENTS = 24;

    /**
     * Vertex bundles for one actor path. Line arrays hold flat xyz
     * triples: crossLines and cylinderLines/circleLines are independent
     * segments (pairs of vertices), strip is one polyline in order.
     * Color arrays hold one RGBA quadruple per vertex.
     */
    public static final class AgentPath {
        public final float[] crossLines;
        public final float[] crossColors;
        public final float[] cylinderLines;
        public final float[] cylinderColors;
        public final float[] circleLines;
        public final float[] circleColors;
        public final float[] strip;
        public final float[] stripColors;
        public final float stripLineWidth;
        public final float cylinderLineWidth;
        public final float circleLineWidth;
        public final float radius;
        public final float height;
        public final float climb;

        AgentPath(float[] crossLines, float[] crossColors, float[] cylinderLines, float[] cylinderColors,
                  float[] circleLines, float[] circleColors, float[] strip, float[] stripColors,
                  float stripLineWidth, float cylinderLineWidth, float circleLineWidth,
                  float radius, float height, float climb) {
            this.crossLines = crossLines;
            this.crossColors = crossColors;
            this.cylinderLines = cylinderLines;
            this.cylinderColors = cylinderColors;
            this.circleLines = circleLines;
            this.circleColors = circleColors;
            this.strip = strip;
            this.stripColors = stripColors;
            this.stripLineWidth = stripLineWidth;
            this.cylinderLineWidth = cylinderLineWidth;
            this.circleLineWidth = circleLineWidth;
            this.radius = radius;
            this.height = height;
            this.climb = climb;
        }
    }

    static final class Entry {
        Object cell;
        AgentPath path;

        Entry(Object cell, AgentPath path) {
            this.cell = cell;
            this.path = path;
        }
    }

    private boolean enabled;
    private final Map<Object, Entry> groups = new LinkedHashMap<>();
    private long version;

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:44-50 @ f4bec41
    public ActorsPathsDebug(boolean enabled) {
        this.enabled = enabled;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:58-66 @ f4bec41
    public boolean toggle() {
        if (enabled) {
            disable();
        } else {
            enable();
        }
        return enabled;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:122-127 @ f4bec41
    public void enable() {
        enabled = true;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:129-134 @ f4bec41
    public void disable() {
        enabled = false;
    }

    /** Java accessor for the same flag toggle() returns. */
    public boolean isEnabled() {
        return enabled;
    }

    /** Bumps whenever a stored path changes; GL halves poll it instead of reflecting. */
    public long version() {
        return version;
    }

    /** Live stored entries for the same-package GL half (Java accessor). */
    Map<Object, Entry> entries() {
        return groups;
    }

    // OpenMW components/detournavigator/recastparams.hpp:14-17 @ f4bec41
    public static float agentHeight(float halfExtentsZ) {
        return 2.0f * halfExtentsZ;
    }

    // OpenMW components/detournavigator/recastparams.hpp:19-32 @ f4bec41
    public static float agentRadius(ShapeType shapeType, float halfExtentsX, float halfExtentsY) {
        switch (shapeType) {
            case AABB:
                return Math.max(halfExtentsX, halfExtentsY) * (float) Math.sqrt(2.0f);
            case ROTATING_BOX:
                return halfExtentsX;
            case CYLINDER:
                return Math.max(halfExtentsX, halfExtentsY);
        }
        return 0f;
    }

    /**
     * Packs channels the way Detour's duRGBA macro does (red in the low
     * byte); the shifts OpenMW unpacks with are at util.cpp:173-182.
     */
    // OpenMW components/sceneutil/util.cpp:173-182 @ f4bec41
    public static int duRGBA(int r, int g, int b, int a) {
        return r | (g << 8) | (b << 16) | (a << 24);
    }

    // OpenMW components/sceneutil/util.cpp:173-182 @ f4bec41
    public static float[] colourFromRGBA(int value) {
        return new float[] {
            colourComponent(value, 0), colourComponent(value, 8),
            colourComponent(value, 16), colourComponent(value, 24)
        };
    }

    private static float colourComponent(int value, int shift) {
        return ((value >> shift) & 0xFF) / 255.0f;
    }

    public static AgentPath buildAgentPath(float[] path,
                                           float startX, float startY, float startZ,
                                           float endX, float endY, float endZ,
                                           ShapeType shapeType, float halfExtentsX, float halfExtentsY,
                                           float halfExtentsZ, float maxClimb) {
        return buildAgentPath(path, startX, startY, startZ, endX, endY, endZ,
            shapeType, halfExtentsX, halfExtentsY, halfExtentsZ, maxClimb,
            DEFAULT_CYLINDER_SEGMENTS, DEFAULT_CIRCLE_SEGMENTS);
    }

    /**
     * Builds one actor's overlay. OpenMW hands start/path/end to the
     * debug draw in Recast axis order (x, z-up, y) and the draw swaps
     * y/z back per vertex (detourdebugdraw.cpp:101-105), so the arrays
     * here are already Morrowind (x, y, z-up) with maxClimb added to z
     * along the strip. The cylinder wire and ground circle come from
     * Recast's duDebugDrawCylinderWire/duDebugDrawCircle, whose bodies
     * are not vendored in the OpenMW tree; segment counts are parameters
     * (defaults 16/24) instead of being baked in.
     */
    // OpenMW components/sceneutil/agentpath.cpp:14-35 @ f4bec41
    // OpenMW components/sceneutil/agentpath.cpp:40-74 @ f4bec41
    // OpenMW components/sceneutil/detourdebugdraw.cpp:101-105 @ f4bec41
    public static AgentPath buildAgentPath(float[] path,
                                           float startX, float startY, float startZ,
                                           float endX, float endY, float endZ,
                                           ShapeType shapeType, float halfExtentsX, float halfExtentsY,
                                           float halfExtentsZ, float maxClimb,
                                           int cylinderSegments, int circleSegments) {
        if (path == null) {
            path = new float[0];
        }
        if (path.length % 3 != 0) {
            throw new IllegalArgumentException("path length must be a multiple of 3, got " + path.length);
        }
        if (cylinderSegments <= 0 || circleSegments <= 0) {
            throw new IllegalArgumentException("segment counts must be positive");
        }
        float radius = agentRadius(shapeType, halfExtentsX, halfExtentsY);
        float height = agentHeight(halfExtentsZ);
        float climb = maxClimb;
        float[] startColor = colourFromRGBA(duRGBA(128, 25, 0, 192));
        float[] endColor = colourFromRGBA(duRGBA(51, 102, 0, 129));
        float[] pathColor = colourFromRGBA(duRGBA(0, 0, 0, 220));
        float[] crossColor = colourFromRGBA(duRGBA(0, 0, 0, 196));
        float[] circleColor = colourFromRGBA(duRGBA(0, 0, 0, 64));

        // drawAgent cross: vertical climb bar plus two ground-plane bars.
        float[] crossLines = new float[2 * 6 * 3];
        float[] crossColors = new float[2 * 6 * 4];
        putAgentCross(crossLines, 0, startX, startY, startZ, radius, climb);
        putAgentCross(crossLines, 6, endX, endY, endZ, radius, climb);
        for (int i = 0; i < 12; i++) {
            System.arraycopy(crossColor, 0, crossColors, i * 4, 4);
        }

        float[] cylinderLines = new float[2 * cylinderSegments * 6 * 3];
        float[] cylinderColors = new float[2 * cylinderSegments * 6 * 4];
        putCylinderWire(cylinderLines, 0, startX, startY, startZ, radius, height, cylinderSegments);
        putCylinderWire(cylinderLines, cylinderSegments * 6, endX, endY, endZ, radius, height, cylinderSegments);
        fillColors(cylinderColors, 0, cylinderSegments * 6, startColor);
        fillColors(cylinderColors, cylinderSegments * 6, cylinderSegments * 6, endColor);

        float[] circleLines = new float[2 * circleSegments * 2 * 3];
        float[] circleColors = new float[2 * circleSegments * 2 * 4];
        putCircle(circleLines, 0, startX, startY, startZ + climb, radius, circleSegments);
        putCircle(circleLines, circleSegments * 2, endX, endY, endZ + climb, radius, circleSegments);
        fillColors(circleColors, 0, circleSegments * 2, circleColor);
        fillColors(circleColors, circleSegments * 2, circleSegments * 2, circleColor);

        int stripVerts = path.length / 3 + 2;
        float[] strip = new float[stripVerts * 3];
        float[] stripColors = new float[stripVerts * 4];
        putVert3(strip, 0, startX, startY, startZ + climb);
        System.arraycopy(startColor, 0, stripColors, 0, 4);
        for (int i = 0; i < path.length / 3; i++) {
            putVert3(strip, i + 1, path[i * 3], path[i * 3 + 1], path[i * 3 + 2] + climb);
            System.arraycopy(pathColor, 0, stripColors, (i + 1) * 4, 4);
        }
        putVert3(strip, stripVerts - 1, endX, endY, endZ + climb);
        System.arraycopy(endColor, 0, stripColors, (stripVerts - 1) * 4, 4);

        return new AgentPath(crossLines, crossColors, cylinderLines, cylinderColors,
            circleLines, circleColors, strip, stripColors,
            radius * 0.5f, radius * 0.2f, radius * 0.1f, radius, height, climb);
    }

    private static void putVert3(float[] out, int vertex, float x, float y, float z) {
        out[vertex * 3] = x;
        out[vertex * 3 + 1] = y;
        out[vertex * 3 + 2] = z;
    }

    private static void fillColors(float[] colors, int firstVertex, int vertexCount, float[] rgba) {
        for (int i = 0; i < vertexCount; i++) {
            System.arraycopy(rgba, 0, colors, (firstVertex + i) * 4, 4);
        }
    }

    private static void putAgentCross(float[] out, int firstVertex, float x, float y, float z,
                                      float radius, float climb) {
        putVert3(out, firstVertex, x, y, z - climb);
        putVert3(out, firstVertex + 1, x, y, z + climb);
        putVert3(out, firstVertex + 2, x - radius / 2, y, z + 0.02f);
        putVert3(out, firstVertex + 3, x + radius / 2, y, z + 0.02f);
        putVert3(out, firstVertex + 4, x, y - radius / 2, z + 0.02f);
        putVert3(out, firstVertex + 5, x, y + radius / 2, z + 0.02f);
    }

    private static void putCylinderWire(float[] out, int firstVertex, float x, float y, float z,
                                        float radius, float height, int segments) {
        float z0 = z + 0.02f;
        float z1 = z + height;
        int v = firstVertex;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (2.0 * Math.PI * i / segments);
            float a1 = (float) (2.0 * Math.PI * (i + 1) / segments);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            putVert3(out, v++, x + c0 * radius, y + s0 * radius, z0);
            putVert3(out, v++, x + c1 * radius, y + s1 * radius, z0);
            putVert3(out, v++, x + c0 * radius, y + s0 * radius, z1);
            putVert3(out, v++, x + c1 * radius, y + s1 * radius, z1);
            putVert3(out, v++, x + c0 * radius, y + s0 * radius, z0);
            putVert3(out, v++, x + c0 * radius, y + s0 * radius, z1);
        }
    }

    private static void putCircle(float[] out, int firstVertex, float x, float y, float z,
                                  float radius, int segments) {
        int v = firstVertex;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (2.0 * Math.PI * i / segments);
            float a1 = (float) (2.0 * Math.PI * (i + 1) / segments);
            putVert3(out, v++, x + (float) Math.cos(a0) * radius, y + (float) Math.sin(a0) * radius, z);
            putVert3(out, v++, x + (float) Math.cos(a1) * radius, y + (float) Math.sin(a1) * radius, z);
        }
    }

    /**
     * Replaces the actor's stored path when enabled (OpenMW drops the
     * old scene group and inserts the new one under the same ref).
     * Returns false, storing nothing, while disabled.
     */
    // OpenMW apps/openmw/mwrender/actorspaths.cpp:68-88 @ f4bec41
    public boolean update(Object actor, Object cell, float[] path,
                          float startX, float startY, float startZ,
                          float endX, float endY, float endZ,
                          ShapeType shapeType, float halfExtentsX, float halfExtentsY,
                          float halfExtentsZ, float maxClimb) {
        return update(actor, cell, path, startX, startY, startZ, endX, endY, endZ,
            shapeType, halfExtentsX, halfExtentsY, halfExtentsZ, maxClimb,
            DEFAULT_CYLINDER_SEGMENTS, DEFAULT_CIRCLE_SEGMENTS);
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:68-88 @ f4bec41
    public boolean update(Object actor, Object cell, float[] path,
                          float startX, float startY, float startZ,
                          float endX, float endY, float endZ,
                          ShapeType shapeType, float halfExtentsX, float halfExtentsY,
                          float halfExtentsZ, float maxClimb,
                          int cylinderSegments, int circleSegments) {
        if (!enabled) {
            return false;
        }
        AgentPath built = buildAgentPath(path, startX, startY, startZ, endX, endY, endZ,
            shapeType, halfExtentsX, halfExtentsY, halfExtentsZ, maxClimb, cylinderSegments, circleSegments);
        Entry old = groups.get(actor);
        if (old == null) {
            groups.put(actor, new Entry(cell, built));
        } else {
            old.cell = cell;
            old.path = built;
        }
        version++;
        return true;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:90-98 @ f4bec41
    public boolean remove(Object actor) {
        boolean removed = groups.remove(actor) != null;
        if (removed) {
            version++;
        }
        return removed;
    }

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:100-112 @ f4bec41
    public int removeCell(Object cell) {
        int removed = 0;
        var it = groups.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().cell == cell) {
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            version++;
        }
        return removed;
    }

    /** Keeps the actor key and re-points its cell, as OpenMW does. */
    // OpenMW apps/openmw/mwrender/actorspaths.cpp:114-120 @ f4bec41
    public boolean updatePtr(Object actor, Object updatedCell) {
        Entry entry = groups.get(actor);
        if (entry == null) {
            return false;
        }
        entry.cell = updatedCell;
        return true;
    }

    /** Stored path for an actor, or null when absent (Java accessor). */
    public AgentPath get(Object actor) {
        Entry entry = groups.get(actor);
        return entry == null ? null : entry.path;
    }

    /** Number of stored actors (Java accessor). */
    public int size() {
        return groups.size();
    }
}
