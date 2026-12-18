/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.debug;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmReader;
import io.github.jvmmw.render.CollisionMesh;
import io.github.jvmmw.render.EsmTransforms;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Headless list of the NIF triangles a standing capsule would meet.
 * Same meshes the viewer cooks, including a swung door's open yaw.
 * No Bullet. Land is a heightfield and is not in the list.
 */
public final class CollisionDump {
    /** Same standing capsule the viewer walks with. */
    static final float CAPSULE_RADIUS = 30f;
    static final float CAPSULE_HEIGHT = 128f;
    private static final float DEFAULT_RADIUS = 80f;
    private static final int SHOW = 24;
    private static final float OPEN_YAW = (float) (Math.PI / 2.0);

    private CollisionDump() {
    }

    public static void run(String spec) throws Exception {
        Query q = parse(spec);
        EsmFile.LoadedCell cell = q.exterior
            ? EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), q.gridX, q.gridY)
            : EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), q.name);
        List<Hit> hits = collect(cell, q.x, q.y, q.z, q.radius);
        hits.sort(Comparator.comparingDouble(h -> h.clearance));
        System.out.println("collision cell=" + cell.name
            + " interior=" + cell.interior
            + " feet=(" + num(q.x) + "," + num(q.y) + "," + num(q.z) + ")"
            + " radius=" + num(q.radius)
            + " capsule=" + num(CAPSULE_RADIUS) + "x" + num(CAPSULE_HEIGHT)
            + (cell.interior ? " land=none" : " land=heightfield"));
        int shown = Math.min(SHOW, hits.size());
        for (int i = 0; i < shown; i++) {
            Hit hit = hits.get(i);
            System.out.println("d=" + num(hit.clearance)
                + " " + (Math.abs(hit.nz) > 0.7f ? "floor" : "wall")
                + " n=(" + num(hit.nx) + "," + num(hit.ny) + "," + num(hit.nz) + ")"
                + " tris=" + hit.tris
                + " " + hit.rec + " " + hit.id
                + hit.pose
                + " tes=(" + num(hit.px) + "," + num(hit.py) + "," + num(hit.pz) + ")"
                + " " + hit.model);
            System.out.println("  tri=(" + num(hit.ax) + "," + num(hit.ay) + "," + num(hit.az) + ")"
                + " (" + num(hit.bx) + "," + num(hit.by) + "," + num(hit.bz) + ")"
                + " (" + num(hit.cx) + "," + num(hit.cy) + "," + num(hit.cz) + ")");
        }
        System.out.println("near=" + hits.size() + " shown=" + shown);
    }

    private static List<Hit> collect(EsmFile.LoadedCell cell, float x, float y, float z, float radius) {
        List<Hit> hits = new ArrayList<>();
        Matrix4 local = new Matrix4();
        Vector3 a = new Vector3();
        Vector3 b = new Vector3();
        Vector3 c = new Vector3();
        float reach = radius + CAPSULE_RADIUS;
        for (CellRef ref : cell.refs) {
            if (ref.deleted) {
                continue;
            }
            EsmObject obj = cell.objects.get(ref.refId.toLowerCase(Locale.ROOT));
            if (obj == null || obj.model == null || obj.model.isEmpty()) {
                continue;
            }
            String model = placeMesh(obj);
            CollisionMesh mesh = CollisionMesh.intern(model);
            if (mesh.isEmpty()) {
                continue;
            }
            float span = meshRadius(mesh) * ref.scale;
            float dx = ref.pos[0] - x;
            float dy = ref.pos[1] - y;
            float dz = ref.pos[2] - z;
            if (dx * dx + dy * dy + dz * dz > (reach + span) * (reach + span)) {
                continue;
            }
            boolean swing = "DOOR".equals(obj.rec) && !ref.teleport;
            int passes = swing ? 2 : 1;
            for (int pass = 0; pass < passes; pass++) {
                float[] rot = ref.rot;
                String pose = "";
                if (swing) {
                    rot = ref.rot.clone();
                    if (pass == 1) {
                        rot[2] += OPEN_YAW;
                        pose = " open";
                    } else {
                        pose = " closed";
                    }
                }
                EsmTransforms.setLocal(local, ref.pos, rot, ref.scale);
                Hit hit = closest(mesh, local, x, y, z, radius, a, b, c);
                if (hit == null) {
                    continue;
                }
                hit.rec = obj.rec;
                hit.id = ref.refId;
                hit.pose = pose;
                hit.px = ref.pos[0];
                hit.py = ref.pos[1];
                hit.pz = ref.pos[2];
                hit.model = model;
                hits.add(hit);
            }
        }
        return hits;
    }

    private static Hit closest(CollisionMesh mesh, Matrix4 local, float x, float y, float z, float radius,
        Vector3 a, Vector3 b, Vector3 c) {
        float[] t = mesh.tris;
        Hit best = null;
        int near = 0;
        for (int i = 0; i + 8 < t.length; i += 9) {
            a.set(t[i], t[i + 1], t[i + 2]).mul(local);
            b.set(t[i + 3], t[i + 4], t[i + 5]).mul(local);
            c.set(t[i + 6], t[i + 7], t[i + 8]).mul(local);
            float axis = axisDist(x, y, z, a, b, c);
            float clearance = axis - CAPSULE_RADIUS;
            if (clearance > radius) {
                continue;
            }
            near++;
            if (best != null && clearance >= best.clearance) {
                continue;
            }
            if (best == null) {
                best = new Hit();
            }
            best.clearance = clearance;
            best.ax = a.x;
            best.ay = a.y;
            best.az = a.z;
            best.bx = b.x;
            best.by = b.y;
            best.bz = b.z;
            best.cx = c.x;
            best.cy = c.y;
            best.cz = c.z;
            float ex = b.x - a.x;
            float ey = b.y - a.y;
            float ez = b.z - a.z;
            float fx = c.x - a.x;
            float fy = c.y - a.y;
            float fz = c.z - a.z;
            best.nx = ey * fz - ez * fy;
            best.ny = ez * fx - ex * fz;
            best.nz = ex * fy - ey * fx;
            float nl = (float) Math.sqrt(best.nx * best.nx + best.ny * best.ny + best.nz * best.nz);
            if (nl > 1e-4f) {
                best.nx /= nl;
                best.ny /= nl;
                best.nz /= nl;
            }
        }
        if (best != null) {
            best.tris = near;
        }
        return best;
    }

    /** Distance from the capsule's upright axis to a triangle. */
    private static float axisDist(float x, float y, float z, Vector3 a, Vector3 b, Vector3 c) {
        float z0 = z + CAPSULE_RADIUS;
        float z1 = z + CAPSULE_HEIGHT - CAPSULE_RADIUS;
        float best = 1e9f;
        for (int s = 0; s <= 4; s++) {
            float sz = z0 + (z1 - z0) * (s / 4f);
            best = Math.min(best, pointTri(x, y, sz, a, b, c));
        }
        return best;
    }

    private static float pointTri(float px, float py, float pz, Vector3 a, Vector3 b, Vector3 c) {
        float best = dist3(px, py, pz, a.x, a.y, a.z);
        best = Math.min(best, dist3(px, py, pz, b.x, b.y, b.z));
        best = Math.min(best, dist3(px, py, pz, c.x, c.y, c.z));
        best = Math.min(best, pointSeg(px, py, pz, a, b));
        best = Math.min(best, pointSeg(px, py, pz, b, c));
        best = Math.min(best, pointSeg(px, py, pz, c, a));
        float abx = b.x - a.x;
        float aby = b.y - a.y;
        float abz = b.z - a.z;
        float acx = c.x - a.x;
        float acy = c.y - a.y;
        float acz = c.z - a.z;
        float nx = aby * acz - abz * acy;
        float ny = abz * acx - abx * acz;
        float nz = abx * acy - aby * acx;
        float nl2 = nx * nx + ny * ny + nz * nz;
        if (nl2 < 1e-8f) {
            return best;
        }
        float nl = (float) Math.sqrt(nl2);
        float dist = ((px - a.x) * nx + (py - a.y) * ny + (pz - a.z) * nz) / nl;
        float qx = px - nx * dist / nl;
        float qy = py - ny * dist / nl;
        float qz = pz - nz * dist / nl;
        float d00 = abx * abx + aby * aby + abz * abz;
        float d01 = abx * acx + aby * acy + abz * acz;
        float d11 = acx * acx + acy * acy + acz * acz;
        float d20 = (qx - a.x) * abx + (qy - a.y) * aby + (qz - a.z) * abz;
        float d21 = (qx - a.x) * acx + (qy - a.y) * acy + (qz - a.z) * acz;
        float denom = d00 * d11 - d01 * d01;
        if (Math.abs(denom) < 1e-8f) {
            return best;
        }
        float v = (d11 * d20 - d01 * d21) / denom;
        float w = (d00 * d21 - d01 * d20) / denom;
        float u = 1f - v - w;
        if (u >= -0.02f && v >= -0.02f && w >= -0.02f) {
            best = Math.min(best, Math.abs(dist));
        }
        return best;
    }

    private static float pointSeg(float px, float py, float pz, Vector3 a, Vector3 b) {
        float abx = b.x - a.x;
        float aby = b.y - a.y;
        float abz = b.z - a.z;
        float ab2 = abx * abx + aby * aby + abz * abz;
        float t = ab2 < 1e-8f ? 0f : ((px - a.x) * abx + (py - a.y) * aby + (pz - a.z) * abz) / ab2;
        if (t < 0f) {
            t = 0f;
        } else if (t > 1f) {
            t = 1f;
        }
        return dist3(px, py, pz, a.x + abx * t, a.y + aby * t, a.z + abz * t);
    }

    private static float dist3(float x, float y, float z, float x2, float y2, float z2) {
        float dx = x - x2;
        float dy = y - y2;
        float dz = z - z2;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float meshRadius(CollisionMesh mesh) {
        float r = 0f;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? mesh.localMin[0] : mesh.localMax[0];
            float y = (i & 2) == 0 ? mesh.localMin[1] : mesh.localMax[1];
            float z = (i & 4) == 0 ? mesh.localMin[2] : mesh.localMax[2];
            r = Math.max(r, (float) Math.sqrt(x * x + y * y + z * z));
        }
        return r;
    }

    /** Door and container meshes follow the x-prefix path when that file exists. */
    private static String placeMesh(EsmObject obj) {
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

    private static Query parse(String spec) {
        // Whitespace tokens only: interior names keep their commas
        // ("Seyda Neen, Census and Excise Office"), which the old
        // comma-splitting destroyed before the exact CELL match.
        String[] parts = spec == null ? new String[0] : spec.trim().split("\\s+");
        if (parts.length == 1 && parts[0].isEmpty()) {
            parts = new String[0];
        }
        // Exterior shorthand "-2,-9 x y z [radius]".
        if (parts.length >= 4) {
            String[] grid = parts[0].split(",", -1);
            if (grid.length == 2 && isInt(grid[0]) && isInt(grid[1]) && allNumbers(parts, 1)
                    && (parts.length == 4 || parts.length == 5)) {
                Query q = new Query();
                q.exterior = true;
                q.gridX = Integer.parseInt(grid[0]);
                q.gridY = Integer.parseInt(grid[1]);
                q.x = Float.parseFloat(parts[1]);
                q.y = Float.parseFloat(parts[2]);
                q.z = Float.parseFloat(parts[3]);
                q.radius = parts.length == 5 ? Float.parseFloat(parts[4]) : DEFAULT_RADIUS;
                if (q.radius < 0f) {
                    throw new IllegalArgumentException("radius must be >= 0");
                }
                return q;
            }
        }
        if (parts.length >= 5 && isInt(parts[0]) && isInt(parts[1]) && allNumbers(parts, 2)
            && (parts.length == 5 || parts.length == 6)) {
            Query q = new Query();
            q.exterior = true;
            q.gridX = Integer.parseInt(parts[0]);
            q.gridY = Integer.parseInt(parts[1]);
            q.x = Float.parseFloat(parts[2]);
            q.y = Float.parseFloat(parts[3]);
            q.z = Float.parseFloat(parts[4]);
            q.radius = parts.length == 6 ? Float.parseFloat(parts[5]) : DEFAULT_RADIUS;
            if (q.radius < 0f) {
                throw new IllegalArgumentException("radius must be >= 0");
            }
            return q;
        }
        int numbers = 0;
        for (int i = parts.length - 1; i >= 0; i--) {
            if (!isFloat(parts[i])) {
                break;
            }
            numbers++;
        }
        if (numbers < 3 || parts.length - numbers < 1) {
            throw new IllegalArgumentException(
                "Usage: collision <interior name> <x> <y> <z> [radius] | <gridX> <gridY> <x> <y> <z> [radius]");
        }
        int coords = numbers >= 4 ? 4 : 3;
        int nameEnd = parts.length - coords;
        if (nameEnd < 1) {
            throw new IllegalArgumentException(
                "Usage: collision <interior name> <x> <y> <z> [radius] | <gridX> <gridY> <x> <y> <z> [radius]");
        }
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < nameEnd; i++) {
            if (i > 0) {
                name.append(' ');
            }
            name.append(parts[i]);
        }
        Query q = new Query();
        q.name = name.toString();
        q.x = Float.parseFloat(parts[nameEnd]);
        q.y = Float.parseFloat(parts[nameEnd + 1]);
        q.z = Float.parseFloat(parts[nameEnd + 2]);
        q.radius = coords == 4 ? Float.parseFloat(parts[nameEnd + 3]) : DEFAULT_RADIUS;
        if (q.radius < 0f) {
            throw new IllegalArgumentException("radius must be >= 0");
        }
        return q;
    }

    private static boolean allNumbers(String[] parts, int from) {
        for (int i = from; i < parts.length; i++) {
            if (!isFloat(parts[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean isInt(String s) {
        try {
            Integer.parseInt(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isFloat(String s) {
        try {
            Float.parseFloat(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String num(float v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private static final class Query {
        boolean exterior;
        int gridX;
        int gridY;
        String name = "";
        float x;
        float y;
        float z;
        float radius = DEFAULT_RADIUS;
    }

    private static final class Hit {
        float clearance;
        float nx;
        float ny;
        float nz;
        int tris;
        String rec = "";
        String id = "";
        String pose = "";
        float px;
        float py;
        float pz;
        String model = "";
        float ax;
        float ay;
        float az;
        float bx;
        float by;
        float bz;
        float cx;
        float cy;
        float cz;
    }
}
