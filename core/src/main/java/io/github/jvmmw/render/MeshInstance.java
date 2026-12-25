package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NifFile;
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

    private static final Vector3 POSE_TMP = new Vector3();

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
        int skinResult = Skinning.apply(skinNif, skinGeom, workVerts,
            workNorms.length == 0 ? null : workNorms, boneWorld);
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
        return skinResult;
    }

    /**
     * World box of this instance. Skinned copies bound the posed CPU
     * vertices {@link #reskin} last wrote (exact, no rest-pose lag);
     * rigid copies keep the mesh's local-box corner path.
     */
    public void expandWorldAabb(Matrix4 world, BoundingBox box) {
        float[] posed = workVerts;
        if (posed != null && posed.length >= 3) {
            for (int i = 0; i + 2 < posed.length; i += 3) {
                POSE_TMP.set(posed[i], posed[i + 1], posed[i + 2]).mul(world);
                box.ext(POSE_TMP);
            }
            return;
        }
        if (mesh != null) {
            mesh.expandWorldAabb(world, box);
        }
    }
}
