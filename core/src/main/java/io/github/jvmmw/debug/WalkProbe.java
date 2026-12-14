package io.github.jvmmw.debug;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmReader;
import io.github.jvmmw.render.BulletWorld;
import io.github.jvmmw.render.CollisionMesh;
import io.github.jvmmw.render.EsmTransforms;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import java.util.Locale;

/**
 * Headless walk probe. Cooks one exterior cell the way the viewer does
 * (land heightfields plus baked object triangles), settles the standing
 * capsule at the given feet point, then walks it in eight directions and
 * prints how far each walk got. A walk that barely moves is flagged, which
 * is how an invisible wall shows up off-screen. Exterior only.
 */
public final class WalkProbe {
    private static final float DT = 1f / 60f;
    private static final float DEFAULT_SPEED = 600f;
    private static final int SETTLE_FRAMES = 60;
    private static final float DEFAULT_SECONDS = 3f;
    /** A walk moving under a quarter of its expected distance counts as blocked. */
    private static final float BLOCKED_FRACTION = 0.25f;
    private static final String[] NAMES = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    /** TES directions: +x east, +y north. */
    private static final float[][] DIRS = {
        {0f, 1f}, {0.7071f, 0.7071f}, {1f, 0f}, {0.7071f, -0.7071f},
        {0f, -1f}, {-0.7071f, -0.7071f}, {-1f, 0f}, {-0.7071f, 0.7071f}
    };

    private WalkProbe() {
    }

    public static void run(String spec) throws Exception {
        float[] q = parse(spec);
        int gridX = (int) q[0];
        int gridY = (int) q[1];
        float tesX = q[2];
        float tesY = q[3];
        float feetZ = q[4];
        int frames = Math.max(1, Math.round(q[5] * 60f));
        float step = q[6] * DT;
        EsmFile.LoadedCell cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gridX, gridY);
        BulletWorld.initNatives();
        BulletWorld.rebuild();
        try {
            BulletWorld.addLand(cell.lands);
            int cooked = cookObjects(cell);
            System.out.println("probe cell=(" + gridX + "," + gridY + ")"
                + " feet=(" + num(tesX) + "," + num(tesY) + "," + num(feetZ) + ")"
                + " speed=" + num(q[6]) + " frames=" + frames + " cooked=" + cooked
                + " lands=" + cell.lands.size()
                + " floor=" + num(BulletWorld.floorY(tesX, feetZ + 4000f, -tesY)));
            StringBuilder profile = new StringBuilder("floorW=" + num(BulletWorld.floorY(tesX - 400f, feetZ + 4000f, -tesY))
                + " floorE=" + num(BulletWorld.floorY(tesX + 400f, feetZ + 4000f, -tesY))
                + " floorN=" + num(BulletWorld.floorY(tesX, feetZ + 4000f, -(tesY + 400f)))
                + " floorS=" + num(BulletWorld.floorY(tesX, feetZ + 4000f, -(tesY - 400f))));
            System.out.println("probe " + profile);
            for (int d = 0; d < DIRS.length; d++) {
                walk(tesX, tesY, feetZ, DIRS[d][0], DIRS[d][1], frames, step, NAMES[d]);
            }
        } finally {
            BulletWorld.disposeWorld();
        }
    }

    private static void walk(float tesX, float tesY, float feetZ, float dxTes, float dyTes, int frames,
        float step, String name) {
        // GL: x east is the same, z south is the flipped tes y, y up.
        Vector3 eye = new Vector3(tesX, feetZ + BulletWorld.EYE_HEIGHT, -tesY);
        for (int i = 0; i < SETTLE_FRAMES; i++) {
            BulletWorld.move(eye, 0f, 0f, 0f, DT);
        }
        float sx = eye.x;
        float sz = eye.z;
        float sFeet = eye.y - BulletWorld.EYE_HEIGHT;
        for (int i = 0; i < frames; i++) {
            BulletWorld.move(eye, dxTes * step, 0f, -dyTes * step, DT);
        }
        float movedX = eye.x - sx;
        float movedTesY = -(eye.z - sz);
        float expected = frames * step;
        float dist = (float) Math.hypot(movedX, movedTesY);
        String flag = dist < BLOCKED_FRACTION * expected ? " BLOCKED" : "";
        System.out.println("dir=" + name
            + " from=(" + num(sx) + "," + num(-sz) + "," + num(sFeet) + ")"
            + " to=(" + num(eye.x) + "," + num(-eye.z) + "," + num(eye.y - BulletWorld.EYE_HEIGHT) + ")"
            + " d=(" + num(movedX) + "," + num(movedTesY) + ")"
            + " dist=" + num(dist) + "/" + num(expected) + flag);
    }

    private static int cookObjects(EsmFile.LoadedCell cell) {
        Matrix4 m = new Matrix4();
        Vector3 p = new Vector3();
        int cooked = 0;
        for (int i = 0; i < cell.refs.size(); i++) {
            CellRef ref = cell.refs.get(i);
            if (ref.deleted) {
                continue;
            }
            EsmObject obj = cell.objects.get(ref.refId.toLowerCase(Locale.ROOT));
            if (obj == null || obj.model == null || obj.model.isEmpty()) {
                continue;
            }
            CollisionMesh cm = CollisionMesh.intern(
                TexturePaths.normalizeMeshPath(obj.model));
            if (cm.isEmpty()) {
                continue;
            }
            EsmTransforms.setLocal(m, ref.pos, ref.rot, ref.scale);
            float[] tris = cm.tris;
            float[] world = new float[tris.length];
            for (int v = 0; v + 2 < tris.length; v += 3) {
                // setLocal works in TES axes (x, north, up); Bullet wants
                // GL axes (x, up, south), so swap y/z and flip the last one.
                p.set(tris[v], tris[v + 1], tris[v + 2]).mul(m);
                world[v] = p.x;
                world[v + 1] = p.z;
                world[v + 2] = -p.y;
            }
            BulletWorld.addWorldTris(world);
            cooked++;
        }
        return cooked;
    }

    private static float[] parse(String spec) {
        String[] parts = spec == null ? new String[0] : spec.trim().split("[,\\s]+");
        if (parts.length >= 5 && parts.length <= 7) {
            try {
                float[] q = new float[7];
                q[0] = Integer.parseInt(parts[0]);
                q[1] = Integer.parseInt(parts[1]);
                q[2] = Float.parseFloat(parts[2]);
                q[3] = Float.parseFloat(parts[3]);
                q[4] = Float.parseFloat(parts[4]);
                q[5] = parts.length > 5 ? Float.parseFloat(parts[5]) : DEFAULT_SECONDS;
                q[6] = parts.length > 6 ? Float.parseFloat(parts[6]) : DEFAULT_SPEED;
                if (!(q[5] > 0f) || !(q[6] > 0f)) {
                    throw new IllegalArgumentException("seconds and speed must be > 0");
                }
                return q;
            } catch (NumberFormatException e) {
                // fall through to usage
            }
        }
        throw new IllegalArgumentException(
            "Usage: probe <gridX> <gridY> <tesX> <tesY> <feetZ> [seconds] [unitsPerSecond]");
    }

    private static String num(float v) {
        return String.format(Locale.US, "%.1f", v);
    }
}
