package io.github.jvmmw.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.SkinWeights;
import io.github.jvmmw.nif.Skinning;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SkinBoneRules (S3): baked float slots reproduce the CPU
 * {@link Skinning#apply} oracle on a synthetic two-bone skin, and the
 * per-tick decision refuses the GPU path when a named bone is missing
 * from the pose map. No GL is touched; the MeshGpu is allocated without
 * its constructor, mirroring MeshGpuSkinTest.
 */
class SkinBoneRulesTest {
    private static final float EPS = 1e-5f;

    private static final class Fixture {
        final NifFile nif = new NifFile();
        final NiNode root = new NiNode();
        final NiTriBasedGeom geom = new NiTriBasedGeom();
        final NiSkinInstance skin = new NiSkinInstance();
        final NiSkinData data = new NiSkinData();

        Fixture() {
            root.name = "Root";
            add(root);
        }

        int add(NifRecord rec) {
            rec.recordIndex = nif.records.size();
            nif.records.add(rec);
            return rec.recordIndex;
        }

        void bone(String name, float x, float y, float z) {
            NiNode bone = new NiNode();
            bone.name = name;
            bone.transform.translation.set(x, y, z);
            int idx = add(bone);
            root.children.add(idx);
            skin.bones.add(idx);
        }

        Fixture finish() {
            int geomIdx = add(geom);
            int skinIdx = add(skin);
            int dataIdx = add(data);
            geom.name = "Tri Test";
            geom.skin = skinIdx;
            skin.data = dataIdx;
            root.children.add(geomIdx);
            nif.roots.add(0);
            return this;
        }

        NiSkinData.Bone dataBone(float x, float y, float z, Object... vertexWeights) {
            NiSkinData.Bone bone = new NiSkinData.Bone();
            bone.transform.translation.set(x, y, z);
            for (int i = 0; i < vertexWeights.length; i += 2) {
                bone.weights.add(new NiSkinData.Weight(
                    (Integer) vertexWeights[i], (Float) vertexWeights[i + 1]));
            }
            data.bones.add(bone);
            return bone;
        }
    }

    /** Two bones, three vertices, file weights summing to 1 per vertex. */
    private static Fixture twoBoneFixture() {
        Fixture f = new Fixture();
        f.bone("Bip01", 1, 0, 0);
        f.bone("Bip02", 2, 0, 0);
        f.finish();
        f.dataBone(-1, 0, 0, 0, 0.5f, 1, 1f, 2, 0.25f);
        f.dataBone(-2, 0, 0, 0, 0.5f, 2, 0.75f);
        f.data.transform.translation.set(0.5f, 0, 0);
        return f;
    }

    private static Map<String, Matrix4> posedWorlds() {
        Map<String, Matrix4> worlds = new HashMap<>();
        worlds.put("bip01", new Matrix4().setToTranslation(3, 1, 0));
        // LibGDX float-axis setToRotation takes degrees.
        Matrix4 rz90 = new Matrix4().setToRotation(0, 0, 1, 90f);
        worlds.put("bip02", new Matrix4().setToTranslation(2, 0, 4).mul(rz90));
        return worlds;
    }

    /** Shader-style blend over baked slots: sum(weight * slotMatrix) * bind. */
    private static float[] gpuBlend(SkinWeights sw, float[] baked16, float[] bindVerts, float[] bindNorms) {
        int n = bindVerts.length / 3;
        float[] outVerts = new float[bindVerts.length];
        float[] outNorms = bindNorms == null ? null : new float[bindNorms.length];
        float[] acc = new float[16];
        Matrix4 blended = new Matrix4();
        Vector3 point = new Vector3();
        for (int v = 0; v < n; v++) {
            Arrays.fill(acc, 0f);
            for (int s = 0; s < 4; s++) {
                float wgt = sw.boneWeights[v * 4 + s];
                int slot = sw.boneIndex(v, s);
                for (int i = 0; i < 16; i++) {
                    acc[i] += baked16[slot * 16 + i] * wgt;
                }
            }
            System.arraycopy(acc, 0, blended.val, 0, 16);
            point.set(bindVerts[v * 3], bindVerts[v * 3 + 1], bindVerts[v * 3 + 2]).mul(blended);
            outVerts[v * 3] = point.x;
            outVerts[v * 3 + 1] = point.y;
            outVerts[v * 3 + 2] = point.z;
            if (outNorms != null) {
                float nx = bindNorms[v * 3];
                float ny = bindNorms[v * 3 + 1];
                float nz = bindNorms[v * 3 + 2];
                outNorms[v * 3] = nx * blended.val[Matrix4.M00] + ny * blended.val[Matrix4.M01]
                    + nz * blended.val[Matrix4.M02];
                outNorms[v * 3 + 1] = nx * blended.val[Matrix4.M10] + ny * blended.val[Matrix4.M11]
                    + nz * blended.val[Matrix4.M12];
                outNorms[v * 3 + 2] = nx * blended.val[Matrix4.M20] + ny * blended.val[Matrix4.M21]
                    + nz * blended.val[Matrix4.M22];
            }
        }
        return outNorms == null ? outVerts : concat(outVerts, outNorms);
    }

    private static float[] concat(float[] a, float[] b) {
        float[] both = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, both, a.length, b.length);
        return both;
    }

    @Test
    void bakedSlotsMatchCpuApplyPosedAndRest() {
        Fixture f = twoBoneFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);
        float[] bind = {1, 2, 3, 4, 5, 6, 7, 8, 9};
        float[] bindNorms = {0, 0, 1, 1, 0, 0, 0, 1, 0};

        for (Map<String, Matrix4> worlds : List.of(Skinning.restBoneWorlds(f.nif), posedWorlds())) {
            assertTrue(SkinBoneRules.canGpuSkin(sw, worlds));
            float[] baked = new float[SkinBoneRules.MAX_FLOATS];
            assertEquals(2, SkinBoneRules.bake(sw, worlds, baked));

            float[] cpuVerts = bind.clone();
            float[] cpuNorms = bindNorms.clone();
            assertEquals(2, Skinning.apply(f.nif, f.geom, cpuVerts, cpuNorms, worlds));

            float[] gpuBoth = gpuBlend(sw, baked, bind, bindNorms);
            for (int i = 0; i < bind.length; i++) {
                assertEquals(cpuVerts[i], gpuBoth[i], 1e-4f, "vertex component " + i);
                assertEquals(cpuNorms[i], gpuBoth[bind.length + i], 1e-4f, "normal component " + i);
            }
        }
    }

    @Test
    void bakeWritesFinalMatricesAndIdentityTrailing() {
        Fixture f = twoBoneFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);
        float[] baked = new float[SkinBoneRules.MAX_FLOATS];
        Arrays.fill(baked, 99f);
        assertEquals(2, SkinBoneRules.bake(sw, posedWorlds(), baked));

        // Slot 0: skinT(0.5,0,0) * W0(3,1,0) * invBind0(-1,0,0) -> (2.5,1,0).
        assertEquals(2.5f, baked[12], EPS);
        assertEquals(1f, baked[13], EPS);
        assertEquals(0f, baked[14], EPS);
        // Slot 1: skinT * T(2,0,4)Rz90 * invBind1(-2,0,0) -> translation (2.5,-2,4),
        // rotation columns (0,1,0) and (-1,0,0) in column-major val order.
        int s1 = 16;
        assertEquals(2.5f, baked[s1 + 12], EPS);
        assertEquals(-2f, baked[s1 + 13], EPS);
        assertEquals(4f, baked[s1 + 14], EPS);
        assertEquals(0f, baked[s1 + 0], EPS);
        assertEquals(1f, baked[s1 + 1], EPS);
        assertEquals(-1f, baked[s1 + 4], EPS);
        assertEquals(0f, baked[s1 + 5], EPS);
        // Trailing slots identity, including the last.
        for (int slot : new int[] {2, 63}) {
            int o = slot * 16;
            assertEquals(1f, baked[o], EPS, "slot " + slot + " M00");
            assertEquals(1f, baked[o + 5], EPS, "slot " + slot + " M11");
            assertEquals(1f, baked[o + 10], EPS, "slot " + slot + " M22");
            assertEquals(1f, baked[o + 15], EPS, "slot " + slot + " M33");
            assertEquals(0f, baked[o + 12], EPS, "slot " + slot + " tx");
        }
        assertEquals(1024, SkinBoneRules.MAX_FLOATS);
        assertEquals(64, SkinBoneRules.MAX_BONES);
    }

    @Test
    void missingNamedBoneFallsBackToCpu() {
        Fixture f = twoBoneFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);

        Map<String, Matrix4> partial = new HashMap<>(posedWorlds());
        partial.remove("bip02");
        assertEquals(1, SkinBoneRules.missingBones(sw, partial));
        assertFalse(SkinBoneRules.canGpuSkin(sw, partial));

        Map<String, Matrix4> nullValue = new HashMap<>(posedWorlds());
        nullValue.put("bip02", null);
        assertEquals(1, SkinBoneRules.missingBones(sw, nullValue));
        assertFalse(SkinBoneRules.canGpuSkin(sw, nullValue));

        assertEquals(2, SkinBoneRules.missingBones(sw, null));
        assertFalse(SkinBoneRules.canGpuSkin(sw, null));
        assertEquals(-1, SkinBoneRules.missingBones(null, posedWorlds()));
        assertFalse(SkinBoneRules.canGpuSkin(null, posedWorlds()));
    }

    @Test
    void missingRecordBoneDoesNotBlockGpu() {
        // Middle bone is a plain record: no name key, extraction gives it
        // no weights, and the CPU path skips it too.
        NifFile nif = new NifFile();
        NiNode root = new NiNode();
        root.name = "Root";
        nif.records.add(root);
        root.recordIndex = 0;
        NiSkinInstance skin = new NiSkinInstance();
        NiSkinData data = new NiSkinData();
        String[] names = {"Bip01", null, "Bip03"};
        for (int i = 0; i < 3; i++) {
            int idx;
            if (names[i] != null) {
                NiNode bone = new NiNode();
                bone.name = names[i];
                bone.recordIndex = nif.records.size();
                nif.records.add(bone);
                root.children.add(bone.recordIndex);
                idx = bone.recordIndex;
            } else {
                NifRecord plain = new NifRecord();
                plain.recordIndex = nif.records.size();
                nif.records.add(plain);
                idx = plain.recordIndex;
            }
            skin.bones.add(idx);
            NiSkinData.Bone db = new NiSkinData.Bone();
            if (i == 0) {
                db.weights.add(new NiSkinData.Weight(0, 0.5f));
            }
            if (i == 1) {
                db.weights.add(new NiSkinData.Weight(0, 0.5f));
            }
            if (i == 2) {
                db.weights.add(new NiSkinData.Weight(0, 0.5f));
            }
            data.bones.add(db);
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

        SkinWeights sw = SkinWeights.extract(nif, geom, 1);
        assertEquals(1, sw.missingBoneRecords);
        Map<String, Matrix4> worlds = new HashMap<>();
        worlds.put("bip01", new Matrix4().setToTranslation(1, 0, 0));
        worlds.put("bip03", new Matrix4().setToTranslation(3, 0, 0));
        assertEquals(0, SkinBoneRules.missingBones(sw, worlds));
        assertTrue(SkinBoneRules.canGpuSkin(sw, worlds));
    }

    @Test
    void zeroBoneAndOverCapSkinsRefused() {
        SkinWeights zero = SkinWeights.extract(new NifFile(), new NiSkinInstance(), new NiSkinData(), 2);
        assertEquals(0, zero.boneCount);
        assertFalse(SkinBoneRules.canGpuSkin(zero, Map.of()));

        Fixture f = new Fixture();
        for (int i = 0; i < 65; i++) {
            f.bone("Bip" + i, 0, 0, 0);
        }
        f.finish();
        for (int i = 0; i < 65; i++) {
            f.dataBone(0, 0, 0);
        }
        SkinWeights overCap = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(65, overCap.boneCount);
        Map<String, Matrix4> worlds = new HashMap<>();
        for (int i = 0; i < 65; i++) {
            worlds.put("bip" + i, new Matrix4());
        }
        assertFalse(SkinBoneRules.canGpuSkin(overCap, worlds));
        assertThrows(IllegalArgumentException.class,
            () -> SkinBoneRules.bake(overCap, worlds, new float[SkinBoneRules.MAX_FLOATS]));
    }

    @Test
    void bakeValidatesArgumentsAndBindFallback() {
        Fixture f = twoBoneFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);
        assertThrows(IllegalArgumentException.class,
            () -> SkinBoneRules.bake(null, posedWorlds(), new float[SkinBoneRules.MAX_FLOATS]));
        assertThrows(IllegalArgumentException.class,
            () -> SkinBoneRules.bake(sw, posedWorlds(), new float[16]));
        // Ungated bake with no pose map falls back to bind pose per bone:
        // slot 0 = skinT(0.5,0,0) * invBind0(-1,0,0) -> (-0.5,0,0).
        float[] baked = new float[SkinBoneRules.MAX_FLOATS];
        assertEquals(2, SkinBoneRules.bake(sw, null, baked));
        assertEquals(-0.5f, baked[12], EPS);
    }

    private static MeshGpu bareMesh(SkinWeights weights, boolean withBuffers) {
        try {
            java.lang.reflect.Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            theUnsafe.setAccessible(true);
            sun.misc.Unsafe unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
            MeshGpu mesh = (MeshGpu) unsafe.allocateInstance(MeshGpu.class);
            mesh.skinWeights = weights;
            if (withBuffers) {
                mesh.boneBuffer = 7;
                mesh.boneWeightBuffer = 9;
            }
            return mesh;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void meshInstanceFeedGate() {
        Fixture f = twoBoneFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);

        MeshInstance inst = new MeshInstance(bareMesh(sw, true));
        assertNull(inst.skinBones16);
        assertTrue(inst.feedGpuSkinBones(posedWorlds()));
        assertEquals(SkinBoneRules.MAX_FLOATS, inst.skinBones16.length);
        assertEquals(2.5f, inst.skinBones16[12], EPS);
        float[] holder = inst.skinBones16;
        assertTrue(inst.feedGpuSkinBones(posedWorlds()));
        assertTrue(inst.skinBones16 == holder, "holder array reused across fed ticks");

        Map<String, Matrix4> partial = new HashMap<>(posedWorlds());
        partial.remove("bip01");
        assertFalse(inst.feedGpuSkinBones(partial));
        assertNull(inst.skinBones16, "fallback tick must clear the holder");

        assertTrue(inst.feedGpuSkinBones(posedWorlds()));
        assertEquals(SkinBoneRules.MAX_FLOATS, inst.skinBones16.length);

        // No bone buffers attached: CPU path even with a complete pose.
        MeshInstance cpuOnly = new MeshInstance(bareMesh(sw, false));
        assertFalse(cpuOnly.feedGpuSkinBones(posedWorlds()));
        assertNull(cpuOnly.skinBones16);

        // No extraction retained at all.
        MeshInstance bare = new MeshInstance(bareMesh(null, true));
        assertFalse(bare.feedGpuSkinBones(posedWorlds()));
        assertNull(bare.skinBones16);
    }

    // Batch AF W1: creature skeletons take the same GPU feed as NPCs.
    // Hand-computed two-bone quadruped-style skin (skinT identity):
    // body invBind (-10,0,0), head invBind (-20,0,0); pose body
    // T(15,0,0), head T(26,4,0)*Rz90. Final slots: body T(5,0,0);
    // head translation (26,-16,0) with Rz90 rotation.
    private static Fixture creatureFixture() {
        Fixture f = new Fixture();
        f.bone("Netch_cowbody", 10, 0, 0);
        f.bone("Netch_head", 20, 0, 0);
        f.finish();
        f.dataBone(-10, 0, 0, 0, 0.5f);
        f.dataBone(-20, 0, 0, 0, 0.5f, 1, 1f);
        return f;
    }

    private static Map<String, Matrix4> creaturePose() {
        Map<String, Matrix4> worlds = new HashMap<>();
        worlds.put("netch_cowbody", new Matrix4().setToTranslation(15, 0, 0));
        Matrix4 rz90 = new Matrix4().setToRotation(0, 0, 1, 90f);
        worlds.put("netch_head", new Matrix4().setToTranslation(26, 4, 0).mul(rz90));
        return worlds;
    }

    @Test
    void creatureSkinBakesMatchHandComputedAndCpu() {
        Fixture f = creatureFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertEquals(2, sw.boneCount);
        assertTrue(SkinBoneRules.canGpuSkin(sw, creaturePose()));

        float[] baked = new float[SkinBoneRules.MAX_FLOATS];
        assertEquals(2, SkinBoneRules.bake(sw, creaturePose(), baked));
        // Slot 0: T(15,0,0) * T(-10,0,0) = T(5,0,0).
        assertEquals(5f, baked[12], EPS);
        assertEquals(0f, baked[13], EPS);
        // Slot 1: T(26,4,0)*Rz90 * T(-20,0,0) -> translation (26,-16,0).
        int s1 = 16;
        assertEquals(26f, baked[s1 + 12], EPS);
        assertEquals(-16f, baked[s1 + 13], EPS);
        assertEquals(0f, baked[s1 + 14], EPS);
        assertEquals(1f, baked[s1 + 1], EPS);
        assertEquals(-1f, baked[s1 + 4], EPS);

        float[] bind = {10, 2, 0, 20, 3, 0};
        float[] bindNorms = {1, 0, 0, 0, 1, 0};
        float[] gpuBoth = gpuBlend(sw, baked, bind, bindNorms);
        // v0 (10,2,0), half body / half head: .5*(15,2,0)+.5*(24,-6,0).
        assertEquals(19.5f, gpuBoth[0], EPS);
        assertEquals(-2f, gpuBoth[1], EPS);
        assertEquals(0f, gpuBoth[2], EPS);
        // v1 (20,3,0), head only: Rz90*(20,3,0) + (26,-16,0) = (23,4,0).
        assertEquals(23f, gpuBoth[3], EPS);
        assertEquals(4f, gpuBoth[4], EPS);
        // Normals: v0 .5*(1,0,0)+.5*Rz90*(1,0,0) = (.5,.5,0); v1 Rz90*(0,1,0)=(-1,0,0).
        assertEquals(0.5f, gpuBoth[6], EPS);
        assertEquals(0.5f, gpuBoth[7], EPS);
        assertEquals(-1f, gpuBoth[9], EPS);
        assertEquals(0f, gpuBoth[10], EPS);

        float[] cpuVerts = bind.clone();
        float[] cpuNorms = bindNorms.clone();
        assertEquals(2, Skinning.apply(f.nif, f.geom, cpuVerts, cpuNorms, creaturePose()));
        for (int i = 0; i < bind.length; i++) {
            assertEquals(cpuVerts[i], gpuBoth[i], 1e-4f, "vertex component " + i);
            assertEquals(cpuNorms[i], gpuBoth[bind.length + i], 1e-4f, "normal component " + i);
        }
    }

    @Test
    void creatureMeshInstanceFeedAndMissingBoneFallback() {
        Fixture f = creatureFixture();
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        MeshInstance inst = new MeshInstance(bareMesh(sw, true));
        assertTrue(inst.feedGpuSkinBones(creaturePose()));
        assertEquals(SkinBoneRules.MAX_FLOATS, inst.skinBones16.length);
        assertEquals(26f, inst.skinBones16[16 + 12], EPS);
        assertEquals(-16f, inst.skinBones16[16 + 13], EPS);

        Map<String, Matrix4> partial = new HashMap<>(creaturePose());
        partial.remove("netch_head");
        assertFalse(inst.feedGpuSkinBones(partial));
        assertNull(inst.skinBones16, "creature fallback tick clears the holder");
    }

    @Test
    void creatureCapacityBoundary64Fits65StaysCpu() {
        for (int count : new int[] {64, 65}) {
            Fixture f = new Fixture();
            for (int i = 0; i < count; i++) {
                f.bone("CreaBone" + i, 0, 0, 0);
            }
            f.finish();
            for (int i = 0; i < count; i++) {
                if (i == count - 1) {
                    f.dataBone(0, 0, 0, 0, 1f);
                } else {
                    f.dataBone(0, 0, 0);
                }
            }
            SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
            assertEquals(count, sw.boneCount);
            Map<String, Matrix4> worlds = new HashMap<>();
            for (int i = 0; i < count; i++) {
                worlds.put("creabone" + i, new Matrix4().setToTranslation(i, 0, 0));
            }
            if (count == 64) {
                assertTrue(SkinBoneRules.canGpuSkin(sw, worlds));
                float[] baked = new float[SkinBoneRules.MAX_FLOATS];
                assertEquals(64, SkinBoneRules.bake(sw, worlds, baked));
                // Last slot: T(63,0,0) * identity invBind.
                assertEquals(63f, baked[63 * 16 + 12], EPS);
                MeshInstance inst = new MeshInstance(bareMesh(sw, true));
                assertTrue(inst.feedGpuSkinBones(worlds));
            } else {
                assertFalse(SkinBoneRules.canGpuSkin(sw, worlds));
                MeshInstance inst = new MeshInstance(bareMesh(sw, true));
                assertFalse(inst.feedGpuSkinBones(worlds));
                assertNull(inst.skinBones16, "over-cap creature skin stays on the CPU path");
            }
        }
    }
}
