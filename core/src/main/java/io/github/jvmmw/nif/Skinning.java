/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Moves skinned vertices on the CPU: each vertex is a weighted blend of
 * bone poses. Rest pose first, then again after idle animation moves the
 * bones. Skin bind-pose data is rotation, then translation, then scale —
 * the other order flattens people onto the ground.
 */
public final class Skinning {
    private static float[] acc = new float[256];
    private static final Matrix4 skinT = new Matrix4();
    private static final Matrix4 invBind = new Matrix4();
    private static final Matrix4 boneMat = new Matrix4();
    private static final Matrix4 out = new Matrix4();
    private static final Matrix4 accM = new Matrix4();
    private static final Vector3 vert = new Vector3();

    private Skinning() {
    }

    public static Map<String, Matrix4> restBoneWorlds(NifFile nif) {
        Map<String, Matrix4> worlds = new HashMap<>();
        Matrix4 id = new Matrix4();
        for (int root : nif.roots) {
            walk(nif, root, id, worlds);
        }
        return worlds;
    }

    public static int apply(NifFile nif, NiTriBasedGeom geom, float[] verts, float[] norms,
        Map<String, Matrix4> boneWorld) {
        return apply(nif, geom, verts, norms, boneWorld, (Matrix4) null);
    }

    /**
     * Apply with per-bone inverse-bind overrides (FP rebase): per bone
     * {@code world * override[b]}, no skinT/pre applied afterwards.
     */
    public static int apply(NifFile nif, NiTriBasedGeom geom, float[] verts, float[] norms,
        Map<String, Matrix4> boneWorld, Matrix4[] invBindOverride) {
        return applyImpl(nif, geom, verts, norms, boneWorld, null, invBindOverride, null);
    }

    /**
     * Apply with per-bone repaired inverse binds (TP repair): standard
     * formula with the file inverse bind replaced per bone.
     */
    public static int apply(NifFile nif, NiTriBasedGeom geom, float[] verts, float[] norms,
        Map<String, Matrix4> boneWorld, Matrix4[] invBindRepair, boolean repairMode) {
        return applyImpl(nif, geom, verts, norms, boneWorld, null, null,
            repairMode ? invBindRepair : null);
    }

    /** Apply with an optional skin-to-skeleton pre-matrix applied left of skinT. */
    public static int apply(NifFile nif, NiTriBasedGeom geom, float[] verts, float[] norms,
        Map<String, Matrix4> boneWorld, Matrix4 pre) {
        return applyImpl(nif, geom, verts, norms, boneWorld, pre, null, null);
    }

    private static int applyImpl(NifFile nif, NiTriBasedGeom geom, float[] verts, float[] norms,
        Map<String, Matrix4> boneWorld, Matrix4 pre, Matrix4[] invBindOverride,
        Matrix4[] invBindRepair) {
        NifRecord skinRec = nif.get(geom.skin);
        if (!(skinRec instanceof NiSkinInstance skin)) {
            return -1;
        }
        NifRecord dataRec = nif.get(skin.data);
        if (!(dataRec instanceof NiSkinData data)) {
            return -2;
        }
        if (data.bones.size() != skin.bones.size()) {
            return -3;
        }
        int n = verts.length / 3;
        int need = n * 16;
        if (acc.length < need) {
            acc = new float[need];
        }
        Arrays.fill(acc, 0, need, 0f);
        for (int i = 0; i < n; i++) {
            acc[i * 16 + Matrix4.M33] = 1f;
        }
        data.transform.toMatrix(skinT);
        // Some armor files (e.g. the fist gauntlets) store vertices already in
        // skeleton space: the geometry path from the file root cancels to
        // identity, so skinT would lift the piece by the skin-root height a
        // second time. Racial pieces have a non-identity path and need skinT.
        if (data.transform.translation.len2() > 1f && geometryPathIsIdentity(nif, geom)) {
            skinT.idt();
        }
        int found = 0;
        int missing = 0;
        for (int b = 0; b < skin.bones.size(); b++) {
            NifRecord boneRec = nif.get(skin.bones.get(b));
            if (!(boneRec instanceof NiAvObject av) || av.name.isEmpty()) {
                missing++;
                continue;
            }
            Matrix4 world = boneWorld.get(av.nameKey());
            if (world == null) {
                missing++;
                continue;
            }
            found++;
            Matrix4 ov = invBindOverride != null && b < invBindOverride.length ? invBindOverride[b] : null;
            Matrix4 rep = invBindRepair != null && b < invBindRepair.length ? invBindRepair[b] : null;
            if (ov != null) {
                boneMat.set(world).mul(ov);
            } else if (rep != null) {
                boneMat.set(world).mul(rep);
            } else {
                data.bones.get(b).transform.toMatrix(invBind);
                boneMat.set(world).mul(invBind);
            }
            float[] bm = boneMat.val;
            for (NiSkinData.Weight w : data.bones.get(b).weights) {
                if (w.vertex < 0 || w.vertex >= n) {
                    continue;
                }
                int o = w.vertex * 16;
                for (int i = 0; i < 16; i++) {
                    if (i % 4 != 3) {
                        acc[o + i] += bm[i] * w.weight;
                    }
                }
            }
        }
        for (int i = 0; i < n; i++) {
            int o = i * 16;
            System.arraycopy(acc, o, accM.val, 0, 16);
            if (invBindOverride != null) {
                out.set(accM);
            } else if (pre != null) {
                out.set(pre).mul(skinT).mul(accM);
            } else {
                out.set(skinT).mul(accM);
            }
            int i3 = i * 3;
            vert.set(verts[i3], verts[i3 + 1], verts[i3 + 2]).mul(out);
            verts[i3] = vert.x;
            verts[i3 + 1] = vert.y;
            verts[i3 + 2] = vert.z;
            if (norms != null && norms.length == n * 3) {
                vert.set(norms[i3], norms[i3 + 1], norms[i3 + 2]);
                float nx = vert.x * out.val[Matrix4.M00] + vert.y * out.val[Matrix4.M01] + vert.z * out.val[Matrix4.M02];
                float ny = vert.x * out.val[Matrix4.M10] + vert.y * out.val[Matrix4.M11] + vert.z * out.val[Matrix4.M12];
                float nz = vert.x * out.val[Matrix4.M20] + vert.y * out.val[Matrix4.M21] + vert.z * out.val[Matrix4.M22];
                norms[i3] = nx;
                norms[i3 + 1] = ny;
                norms[i3 + 2] = nz;
            }
        }
        return missing == 0 ? found : -1000 - missing;
    }

    public static String describe(NifFile nif, NiSkinInstance skin) {
        StringBuilder sb = new StringBuilder();
        NifRecord dataRec = nif.get(skin.data);
        NifRecord rootRec = nif.get(skin.root);
        sb.append("skinInst data=").append(skin.data).append(" root=").append(skin.root);
        if (rootRec != null) {
            sb.append('(').append(rootRec.name).append(')');
        }
        sb.append(" bones=").append(skin.bones.size());
        if (dataRec instanceof NiSkinData data) {
            sb.append(" dataBones=").append(data.bones.size());
            sb.append(" skinT=(")
                .append(fmt(data.transform.translation.x)).append(',')
                .append(fmt(data.transform.translation.y)).append(',')
                .append(fmt(data.transform.translation.z)).append(") s=")
                .append(fmt(data.transform.scale));
        }
        sb.append(" [");
        for (int i = 0; i < skin.bones.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            NifRecord rec = nif.get(skin.bones.get(i));
            sb.append(rec instanceof NiAvObject av ? av.name : String.valueOf(skin.bones.get(i)));
        }
        sb.append(']');
        return sb.toString();
    }

    /**
     * The identity-path check {@link #apply} uses for its skinT override,
     * exposed so {@link SkinWeights} extraction applies the identical rule.
     */
    public static boolean isGeometryPathIdentity(NifFile nif, NiAvObject geom) {
        return geometryPathIsIdentity(nif, geom);
    }

    private static boolean geometryPathIsIdentity(NifFile nif, NiAvObject geom) {
        Matrix4 pw = new Matrix4();
        java.util.List<NiAvObject> path = new java.util.ArrayList<>();
        boolean foundPath = false;
        for (int root : nif.roots) {
            if (findPath(nif, root, geom, path)) {
                foundPath = true;
                break;
            }
            path.clear();
        }
        if (!foundPath) {
            return false;
        }
        for (NiAvObject pn : path) {
            Matrix4 pm = new Matrix4();
            pn.transform.toMatrix(pm);
            pw.mul(pm);
        }
        for (int i = 0; i < 16; i++) {
            double want = (i == 0 || i == 5 || i == 10 || i == 15) ? 1 : 0;
            if (Math.abs(pw.val[i] - want) >= 0.01) {
                return false;
            }
        }
        return true;
    }

    private static boolean findPath(NifFile nif, int idx, NiAvObject target, java.util.List<NiAvObject> path) {
        NifRecord rec = nif.get(idx);
        if (!(rec instanceof NiAvObject av)) {
            return false;
        }
        path.add(av);
        if (av == target) {
            return true;
        }
        if (av instanceof NiNode node) {
            for (int child : node.children) {
                if (findPath(nif, child, target, path)) {
                    return true;
                }
            }
        }
        path.remove(path.size() - 1);
        return false;
    }

    private static void walk(NifFile nif, int idx, Matrix4 parent, Map<String, Matrix4> worlds) {
        NifRecord rec = nif.get(idx);
        if (!(rec instanceof NiAvObject av)) {
            return;
        }
        Matrix4 local = new Matrix4();
        av.transform.toMatrix(local);
        Matrix4 world = new Matrix4(parent).mul(local);
        if (!av.name.isEmpty()) {
            worlds.putIfAbsent(av.nameKey(), world);
        }
        if (av instanceof NiNode node) {
            for (int child : node.children) {
                walk(nif, child, world, worlds);
            }
        }
    }

    private static String fmt(float v) {
        if (v == (int) v) {
            return Integer.toString((int) v);
        }
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
