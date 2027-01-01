package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.SkinWeights;
import io.github.jvmmw.nif.Skinning;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.Map;

/**
 * A GPU mesh hung on a scene node. Furniture shares the cached original.
 * Skinned copies keep a pointer back to the .nif so idle animation can
 * rewrite vertices.
 */
public final class MeshInstance {
    public final MeshGpu mesh;
    public boolean frontClockwise;
    public NifFile skinNif;
    public NiTriBasedGeom skinGeom;
    public float[] bindVerts;
    public float[] bindNorms;
    public float[] workVerts;
    public float[] workNorms;
    public float[] interleaved;
    /**
     * GPU bone uniform holder: {@link SkinBoneRules#MAX_BONES} *
     * {@link SkinBoneRules#FLOATS_PER_BONE} column-major floats, slot
     * {@code b} = final matrix {@code skinT * (boneWorld * invBind)} for
     * bone {@code b} in skin.bones order, trailing slots identity. Null
     * whenever the CPU path owns this instance (never fed, flag off, no
     * bone buffers, or a bone missing from the pose that tick); while
     * non-null it holds the last fed pose and the shader path applies.
     * CPU vertex arrays ({@link #workVerts}, {@link #interleaved}) are
     * not refreshed while GPU-fed, so {@link #expandWorldAabb} bounds
     * the last CPU (bind) pose.
     */
    public float[] skinBones16;

    /**
     * Upstream skin-to-skeleton matrix (RigGeometry::updateSkinToSkelMatrix):
     * inverse of the live skeleton chain world from the skeleton root down
     * to (excluding) this skin's root bone, applied left of skinT in every
     * final bone matrix. Null when the chain is trivial (skin root is the
     * top bone), which is the usual character case upstream.
     */
    public Matrix4 skinToSkel;

    /**
     * Placed-static instancing tag: non-null when this (rigid) instance
     * is drawn by a tile batch in the main opaque pass. The instance
     * stays in the tree for shadow and reflection passes, which draw
     * it per-mesh. Null = normal per-mesh draw everywhere.
     */
    public GrassInstancedMesh placedBatch;

    /**
     * FP only: per-bone file inverse binds used as
     * {@code boneWorld * fpInvBind[b]} with no skinT. The plain skinT
     * formula conjugates the embedded-vs-live skeleton delta into a
     * large FP displacement; bone-local placement is exact at bind.
     * Null = standard formula (all TP skins).
     */
    public Matrix4[] fpInvBind;

    /**
     * TP only: per-bone repaired inverse binds used in the standard
     * formula ({@code skinT * boneWorld * invBindRepair[b]}). Repairs
     * correct file inverse binds authored against an embedded skeleton
     * that differs from the live TP skeleton (racial forearm skins were
     * displaced up to ~120u from their bones). Null = file inverse binds.
     */
    public Matrix4[] invBindRepair;



    /** True after a CPU {@link #reskin} uploaded posed verts into the VBO. */
    private boolean vboPosed;

    /** World-box padding while GPU-fed (workVerts stay at the bind pose). */
    private static final float GPU_SKIN_PAD = 256f;

    // Thread-local: parallel collect workers expand posed boxes concurrently.
    private static final ThreadLocal<Vector3> POSE_TMP = ThreadLocal.withInitial(Vector3::new);

    public MeshInstance(MeshGpu mesh) {
        this.mesh = mesh;
    }

    public int reskin(Map<String, Matrix4> boneWorld) {
        if (skinNif == null || bindVerts == null) {
            return 0;
        }
        System.arraycopy(bindVerts, 0, workVerts, 0, bindVerts.length);
        if (bindNorms.length > 0) {
            System.arraycopy(bindNorms, 0, workNorms, 0, bindNorms.length);
        }
        int skinResult = fpInvBind != null
            ? Skinning.apply(skinNif, skinGeom, workVerts,
                workNorms.length == 0 ? null : workNorms, boneWorld, fpInvBind)
            : invBindRepair != null
                ? Skinning.apply(skinNif, skinGeom, workVerts,
                    workNorms.length == 0 ? null : workNorms, boneWorld, invBindRepair, true)
                : Skinning.apply(skinNif, skinGeom, workVerts,
                    workNorms.length == 0 ? null : workNorms, boneWorld, skinToSkel);
        int n = workVerts.length / 3;
        for (int i = 0; i < n; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            interleaved[o] = workVerts[i * 3];
            interleaved[o + 1] = workVerts[i * 3 + 1];
            interleaved[o + 2] = workVerts[i * 3 + 2];
            if (workNorms.length == n * 3) {
                interleaved[o + 3] = workNorms[i * 3];
                interleaved[o + 4] = workNorms[i * 3 + 1];
                interleaved[o + 5] = workNorms[i * 3 + 2];
            }
        }
        mesh.updateVertices(interleaved);
        vboPosed = true;
        return skinResult;
    }

    /**
     * Feeds this tick's final bone matrices into {@link #skinBones16}
     * when the mesh carries GPU bone buffers and
     * {@link SkinBoneRules#canGpuSkin} passes. Returns false — leaving
     * the holder null so the caller runs the CPU {@link #reskin} path —
     * for meshes without bone buffers (over-cap skins, flag-off builds)
     * and for poses missing a named bone.
     */
    public boolean feedGpuSkinBones(Map<String, Matrix4> boneWorld) {
        SkinWeights weights = mesh == null ? null : mesh.skinWeights;
        if (weights == null || !mesh.hasSkinBones() || !SkinBoneRules.canGpuSkin(weights, boneWorld)) {
            skinBones16 = null;
            return false;
        }
        if (skinBones16 == null || skinBones16.length < SkinBoneRules.MAX_FLOATS) {
            skinBones16 = new float[SkinBoneRules.MAX_FLOATS];
        }
        SkinBoneRules.bake(weights, boneWorld, skinBones16, skinToSkel, fpInvBind, invBindRepair);
        if (vboPosed) {
            restoreRawVbo();
        }
        return true;
    }

    /**
     * Re-uploads the raw bind verts/norms into the VBO (GPU draws
     * blend final bones over raw bind pose; a preceding CPU tick
     * left posed verts there, which would double-transform).
     */
    private void restoreRawVbo() {
        if (bindVerts == null || interleaved == null || mesh == null) {
            return;
        }
        int n = bindVerts.length / 3;
        boolean hasNorms = bindNorms != null && bindNorms.length == n * 3;
        for (int i = 0; i < n; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            interleaved[o] = bindVerts[i * 3];
            interleaved[o + 1] = bindVerts[i * 3 + 1];
            interleaved[o + 2] = bindVerts[i * 3 + 2];
            if (hasNorms) {
                interleaved[o + 3] = bindNorms[i * 3];
                interleaved[o + 4] = bindNorms[i * 3 + 1];
                interleaved[o + 5] = bindNorms[i * 3 + 2];
            } else {
                interleaved[o + 3] = 0f;
                interleaved[o + 4] = 1f;
                interleaved[o + 5] = 0f;
            }
        }
        mesh.updateVertices(interleaved);
        vboPosed = false;
    }

    /**
     * World box of this instance. Skinned copies bound the posed CPU
     * vertices {@link #reskin} last wrote (exact, no rest-pose lag);
     * rigid copies keep the mesh's local-box corner path.
     */
    public void expandWorldAabb(Matrix4 world, BoundingBox box) {
        float[] posed = workVerts;
        if (posed != null && posed.length >= 3) {
            Vector3 tmp = POSE_TMP.get();
            for (int i = 0; i + 2 < posed.length; i += 3) {
                tmp.set(posed[i], posed[i + 1], posed[i + 2]).mul(world);
                box.ext(tmp);
            }
            if (skinBones16 != null) {
                // GPU-fed: workVerts are the bind pose; pad so swung
                // limbs cannot frustum/cull outside the box.
                box.min.add(-GPU_SKIN_PAD, -GPU_SKIN_PAD, -GPU_SKIN_PAD);
                box.max.add(GPU_SKIN_PAD, GPU_SKIN_PAD, GPU_SKIN_PAD);
            }
            return;
        }
        if (mesh != null) {
            mesh.expandWorldAabb(world, box);
        }
    }
}
