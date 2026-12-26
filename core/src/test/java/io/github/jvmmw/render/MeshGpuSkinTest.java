package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.SkinWeights;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MeshGpu skin-buffer contract (S1), headless: the interleaved layout and
 * attribute locations are asserted as constants, and the attach gate is
 * exercised through the pure static check plus the GL-free rejection paths
 * of {@link MeshGpu#setSkinBones}. A real mesh needs a GL context, so
 * instances here are allocated without the constructor.
 */
class MeshGpuSkinTest {

    @Test
    void interleavedLayoutUnchanged() {
        assertEquals(12, MeshGpu.STRIDE_FLOATS);
        assertEquals(0, MeshGpu.LAYOUT.offsetOf("position"));
        assertEquals(3, MeshGpu.LAYOUT.offsetOf("normal"));
        assertEquals(6, MeshGpu.LAYOUT.offsetOf("uv"));
        assertEquals(8, MeshGpu.LAYOUT.offsetOf("color"));
        assertEquals(3, MeshGpu.LAYOUT.componentsOf("position"));
        assertEquals(3, MeshGpu.LAYOUT.componentsOf("normal"));
        assertEquals(2, MeshGpu.LAYOUT.componentsOf("uv"));
        assertEquals(4, MeshGpu.LAYOUT.componentsOf("color"));
        assertEquals(8, MeshGpu.COLOR_OFFSET);
    }

    @Test
    void skinAttributeLocationsAndCap() {
        assertEquals(64, MeshGpu.MAX_SKIN_BONES);
        assertEquals(5, MeshGpu.BONE_ATTRIB_LOCATION);
        assertEquals(6, MeshGpu.WEIGHT_ATTRIB_LOCATION);
    }

    @Test
    void skinBuffersAllowedGate() {
        float[] four = new float[12];
        assertTrue(MeshGpu.skinBuffersAllowed(1, 3, four, four));
        assertTrue(MeshGpu.skinBuffersAllowed(64, 3, four, four));
        assertFalse(MeshGpu.skinBuffersAllowed(0, 3, four, four));
        assertFalse(MeshGpu.skinBuffersAllowed(65, 3, four, four));
        assertFalse(MeshGpu.skinBuffersAllowed(4, 0, new float[0], new float[0]));
        assertFalse(MeshGpu.skinBuffersAllowed(4, 3, null, four));
        assertFalse(MeshGpu.skinBuffersAllowed(4, 3, four, null));
        assertFalse(MeshGpu.skinBuffersAllowed(4, 3, new float[11], four));
        assertFalse(MeshGpu.skinBuffersAllowed(4, 3, four, new float[13]));
    }

    private static MeshGpu bareMesh(float[] verts) throws Exception {
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
        MeshGpu mesh = (MeshGpu) unsafe.allocateInstance(MeshGpu.class);
        Field vertsField = MeshGpu.class.getDeclaredField("verts");
        vertsField.setAccessible(true);
        vertsField.set(mesh, verts);
        return mesh;
    }

    private static SkinWeights skinWithBones(int boneCount, int vertexCount) {
        NifFile nif = new NifFile();
        NiNode root = new NiNode();
        root.name = "Root";
        nif.records.add(root);
        root.recordIndex = 0;
        NiSkinInstance skin = new NiSkinInstance();
        NiSkinData data = new NiSkinData();
        for (int i = 0; i < boneCount; i++) {
            NiNode bone = new NiNode();
            bone.name = "Bip" + i;
            bone.recordIndex = nif.records.size();
            nif.records.add(bone);
            root.children.add(bone.recordIndex);
            skin.bones.add(bone.recordIndex);
            NiSkinData.Bone dataBone = new NiSkinData.Bone();
            if (vertexCount > 0) {
                dataBone.weights.add(new NiSkinData.Weight(0, 1f));
            }
            data.bones.add(dataBone);
        }
        NiTriBasedGeom geom = new NiTriBasedGeom();
        geom.name = "Tri Test";
        geom.recordIndex = nif.records.size();
        nif.records.add(geom);
        root.children.add(geom.recordIndex);
        skin.recordIndex = nif.records.size();
        nif.records.add(skin);
        data.recordIndex = nif.records.size();
        nif.records.add(data);
        geom.skin = skin.recordIndex;
        skin.data = data.recordIndex;
        nif.roots.add(0);
        return SkinWeights.extract(nif, geom, vertexCount);
    }

    @Test
    void bareMeshDefaultsToNoSkinBones() throws Exception {
        MeshGpu mesh = bareMesh(new float[MeshGpu.STRIDE_FLOATS * 2]);
        assertFalse(mesh.hasSkinBones());
        assertEquals(0, mesh.boneCount());
        assertEquals(0, mesh.boneBuffer);
        assertEquals(0, mesh.boneWeightBuffer);
        assertNull(mesh.skinWeights);
        assertFalse(mesh.setSkinBones(null));
        assertEquals(0, mesh.boneCount());
    }

    @Test
    void overCapSkinRejectedBeforeGl() throws Exception {
        MeshGpu mesh = bareMesh(new float[MeshGpu.STRIDE_FLOATS * 2]);
        SkinWeights overCap = skinWithBones(65, 2);
        assertEquals(65, overCap.boneCount);
        assertFalse(mesh.setSkinBones(overCap));
        assertFalse(mesh.hasSkinBones());
        assertEquals(65, mesh.boneCount());
        assertNull(mesh.skinWeights);
    }

    @Test
    void vertexCountMismatchRejectedBeforeGl() throws Exception {
        MeshGpu mesh = bareMesh(new float[MeshGpu.STRIDE_FLOATS * 2]);
        SkinWeights wrongCount = skinWithBones(2, 3);
        assertFalse(mesh.setSkinBones(wrongCount));
        assertFalse(mesh.hasSkinBones());
        assertEquals(2, mesh.boneCount());
        assertNull(mesh.skinWeights);
    }

    @Test
    void hasSkinBonesFollowsBufferIds() throws Exception {
        MeshGpu mesh = bareMesh(new float[MeshGpu.STRIDE_FLOATS]);
        Field bones = MeshGpu.class.getDeclaredField("boneBuffer");
        bones.setAccessible(true);
        bones.setInt(mesh, 7);
        assertFalse(mesh.hasSkinBones());
        Field weights = MeshGpu.class.getDeclaredField("boneWeightBuffer");
        weights.setAccessible(true);
        weights.setInt(mesh, 9);
        assertTrue(mesh.hasSkinBones());
    }
}
