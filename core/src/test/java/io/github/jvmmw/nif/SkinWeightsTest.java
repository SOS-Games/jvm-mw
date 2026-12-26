package io.github.jvmmw.nif;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * GPU skin influence extraction (S1): top-4 trimmed, renormalized weights
 * plus the skinT / inverse-bind matrices the bone combiner needs. Fixtures
 * are synthetic {@link NifFile}s built record by record; no GL is touched.
 */
class SkinWeightsTest {
    private static final float EPS = 1e-5f;

    private static final class Fixture {
        final NifFile nif = new NifFile();
        final NiNode root = new NiNode();
        final List<NiNode> bones = new ArrayList<>();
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

        NiNode bone(String name, float x, float y, float z) {
            NiNode bone = new NiNode();
            bone.name = name;
            bone.transform.translation.set(x, y, z);
            int idx = add(bone);
            root.children.add(idx);
            bones.add(bone);
            return bone;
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

        void linkBones(int... boneRecordIndices) {
            skin.bones.clear();
            for (int idx : boneRecordIndices) {
                skin.bones.add(idx);
            }
        }

        NiSkinData.Bone dataBone(float x, float y, float z) {
            NiSkinData.Bone bone = new NiSkinData.Bone();
            bone.transform.translation.set(x, y, z);
            data.bones.add(bone);
            return bone;
        }

        static void w(NiSkinData.Bone bone, int vertex, float weight) {
            bone.weights.add(new NiSkinData.Weight(vertex, weight));
        }
    }

    private static void assertInfluence(SkinWeights sw, int vertex, int slot, int bone, float weight) {
        assertEquals(bone, sw.boneIndex(vertex, slot), "bone v" + vertex + " s" + slot);
        assertEquals(weight, sw.boneWeights[vertex * 4 + slot], EPS, "weight v" + vertex + " s" + slot);
    }

    @Test
    void exactWhenWeightsSumToOne() {
        Fixture f = new Fixture();
        NiNode b0 = f.bone("Bip01", 0, 0, 0);
        NiNode b1 = f.bone("Bip02", 1, 0, 0);
        f.finish();
        f.linkBones(b0.recordIndex, b1.recordIndex);
        Fixture.w(f.dataBone(0, 0, 0), 0, 0.5f);
        Fixture.w(f.dataBone(0, 0, 0), 0, 0.5f);
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(1, 1f));
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(2, 0.75f));
        f.data.bones.get(1).weights.add(new NiSkinData.Weight(2, 0.25f));

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);
        assertEquals(3, sw.vertexCount);
        assertEquals(2, sw.boneCount);
        assertEquals(0, sw.missingBoneRecords);
        assertEquals(0, sw.outOfRangeWeights);
        assertEquals(0, sw.trimmedVertices);
        assertEquals(0, sw.uninfluencedVertices);
        // v0: tie 0.5/0.5 keeps ascending bone order; v2: 0.75 bone wins slot 0.
        assertInfluence(sw, 0, 0, 0, 0.5f);
        assertInfluence(sw, 0, 1, 1, 0.5f);
        assertInfluence(sw, 0, 2, 0, 0f);
        assertInfluence(sw, 1, 0, 0, 1f);
        assertInfluence(sw, 1, 1, 0, 0f);
        assertInfluence(sw, 2, 0, 0, 0.75f);
        assertInfluence(sw, 2, 1, 1, 0.25f);
        assertEquals("bip01", sw.boneNameKey(0));
        assertEquals("bip02", sw.boneNameKey(1));
    }

    @Test
    void renormalizesUnnormalizedWeights() {
        Fixture f = new Fixture();
        NiNode b0 = f.bone("Bip01", 0, 0, 0);
        NiNode b1 = f.bone("Bip02", 0, 0, 0);
        f.finish();
        f.linkBones(b0.recordIndex, b1.recordIndex);
        NiSkinData.Bone d0 = f.dataBone(0, 0, 0);
        NiSkinData.Bone d1 = f.dataBone(0, 0, 0);
        Fixture.w(d0, 0, 2f);
        Fixture.w(d1, 0, 2f);
        Fixture.w(d0, 1, 3f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertInfluence(sw, 0, 0, 0, 0.5f);
        assertInfluence(sw, 0, 1, 1, 0.5f);
        assertInfluence(sw, 1, 0, 0, 1f);
    }

    @Test
    void trimsBeyondFourAndRenormalizes() {
        Fixture f = new Fixture();
        int[] boneIdx = new int[6];
        for (int i = 0; i < 6; i++) {
            boneIdx[i] = f.bone("Bip0" + i, 0, 0, 0).recordIndex;
        }
        f.finish();
        f.linkBones(boneIdx);
        float[] raw = {0.40f, 0.25f, 0.15f, 0.10f, 0.06f, 0.04f};
        for (int i = 0; i < 6; i++) {
            Fixture.w(f.dataBone(0, 0, 0), 0, raw[i]);
        }

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.trimmedVertices);
        float keptSum = 0.40f + 0.25f + 0.15f + 0.10f;
        assertInfluence(sw, 0, 0, 0, 0.40f / keptSum);
        assertInfluence(sw, 0, 1, 1, 0.25f / keptSum);
        assertInfluence(sw, 0, 2, 2, 0.15f / keptSum);
        assertInfluence(sw, 0, 3, 3, 0.10f / keptSum);
        float total = 0f;
        for (int s = 0; s < 4; s++) {
            total += sw.boneWeights[s];
            assertTrue(sw.boneIndex(0, s) < 4, "dropped bones 4 and 5 must not survive");
        }
        assertEquals(1f, total, EPS);
    }

    @Test
    void trimmingTiesKeepLowestBoneIndices() {
        Fixture f = new Fixture();
        int[] boneIdx = new int[5];
        for (int i = 0; i < 5; i++) {
            boneIdx[i] = f.bone("Bip0" + i, 0, 0, 0).recordIndex;
        }
        f.finish();
        f.linkBones(boneIdx);
        for (int i = 0; i < 5; i++) {
            Fixture.w(f.dataBone(0, 0, 0), 0, 0.2f);
        }

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.trimmedVertices);
        for (int s = 0; s < 4; s++) {
            assertInfluence(sw, 0, s, s, 0.25f);
        }
    }

    @Test
    void missingBoneRecordsExcludedAndCounted() {
        Fixture f = new Fixture();
        NiNode valid = f.bone("Bip01", 0, 0, 0);
        int plain = f.add(new NifRecord());
        NiNode unnamed = new NiNode();
        unnamed.name = "";
        int unnamedIdx = f.add(unnamed);
        f.finish();
        // Bone 3 names a record index that does not exist.
        f.linkBones(valid.recordIndex, plain, unnamedIdx, 999);
        Fixture.w(f.dataBone(0, 0, 0), 0, 0.5f);
        Fixture.w(f.dataBone(0, 0, 0), 0, 0.5f);
        Fixture.w(f.dataBone(0, 0, 0), 1, 1f);
        Fixture.w(f.dataBone(0, 0, 0), 0, 0.25f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertEquals(4, sw.boneCount);
        assertEquals(3, sw.missingBoneRecords);
        assertEquals("bip01", sw.boneNameKey(0));
        assertNull(sw.boneNameKey(1));
        assertNull(sw.boneNameKey(2));
        assertNull(sw.boneNameKey(3));
        // Only the valid bone survives on v0; v1 was weighted only to a missing bone.
        assertInfluence(sw, 0, 0, 0, 1f);
        assertInfluence(sw, 1, 0, 0, 1f);
        assertEquals(1, sw.uninfluencedVertices);
    }

    @Test
    void outOfRangeSkippedAndDuplicatesMerged() {
        Fixture f = new Fixture();
        NiNode b0 = f.bone("Bip01", 0, 0, 0);
        NiNode b1 = f.bone("Bip02", 0, 0, 0);
        f.finish();
        f.linkBones(b0.recordIndex, b1.recordIndex);
        NiSkinData.Bone d0 = f.dataBone(0, 0, 0);
        NiSkinData.Bone d1 = f.dataBone(0, 0, 0);
        Fixture.w(d0, 0, 0.2f);
        Fixture.w(d0, 0, 0.3f);
        Fixture.w(d0, -1, 0.5f);
        Fixture.w(d0, 99, 0.5f);
        Fixture.w(d1, 0, 0.5f);
        Fixture.w(d1, 1, 2f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertEquals(2, sw.outOfRangeWeights);
        // Duplicates merge to 0.5 before ranking: tie with bone 1, bone 0 first.
        assertInfluence(sw, 0, 0, 0, 0.5f);
        assertInfluence(sw, 0, 1, 1, 0.5f);
        assertInfluence(sw, 1, 0, 1, 1f);
    }

    @Test
    void structuralFailuresReturnNull() {
        Fixture f = new Fixture();
        NiNode b0 = f.bone("Bip01", 0, 0, 0);
        f.finish();
        f.linkBones(b0.recordIndex);
        // Data has no parallel bone: apply returns -3, extraction returns null.
        assertNull(SkinWeights.extract(f.nif, f.skin, f.data, 1));
        assertNull(SkinWeights.extract(f.nif, f.geom, 1));
        assertNull(SkinWeights.extract(f.nif, f.skin, null, 1));
        assertNull(SkinWeights.extract(f.nif, f.skin, f.data, -1));

        Fixture noSkin = new Fixture();
        noSkin.finish();
        assertEquals(-1, new NiTriBasedGeom().skin);
        noSkin.geom.skin = -1;
        assertNull(SkinWeights.extract(noSkin.nif, noSkin.geom, 1));
    }

    private static Fixture twoBoneFixture() {
        Fixture f = new Fixture();
        NiNode b0 = f.bone("Bip01", 1, 0, 0);
        NiNode b1 = f.bone("Bip02", 2, 0, 0);
        f.finish();
        f.linkBones(b0.recordIndex, b1.recordIndex);
        Fixture.w(f.dataBone(-1, 0, 0), 0, 0.5f);
        Fixture.w(f.dataBone(-2, 0, 0), 0, 0.5f);
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(1, 1f));
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(2, 0.25f));
        f.data.bones.get(1).weights.add(new NiSkinData.Weight(2, 0.75f));
        return f;
    }

    @Test
    void skinMatrixIdentityPathRule() {
        // Identity path + long translation: skinT is overridden to identity.
        Fixture identity = twoBoneFixture();
        identity.data.transform.translation.set(10, 0, 0);
        SkinWeights sw = SkinWeights.extract(identity.nif, identity.geom, 3);
        Matrix4 skinT = sw.skinMatrix();
        assertEquals(1f, skinT.val[Matrix4.M00], EPS);
        assertEquals(0f, skinT.val[Matrix4.M03], EPS);

        // Non-identity path (root translated): skinT survives.
        Fixture raised = twoBoneFixture();
        raised.root.transform.translation.set(0, 0, 5);
        raised.data.transform.translation.set(10, 0, 0);
        SkinWeights raisedSw = SkinWeights.extract(raised.nif, raised.geom, 3);
        assertEquals(10f, raisedSw.skinMatrix().val[Matrix4.M03], EPS);

        // Short translation never triggers the override.
        Fixture slight = twoBoneFixture();
        slight.data.transform.translation.set(0.5f, 0, 0);
        SkinWeights slightSw = SkinWeights.extract(slight.nif, slight.geom, 3);
        assertEquals(0.5f, slightSw.skinMatrix().val[Matrix4.M03], EPS);
    }

    @Test
    void inverseBindAndFinalBoneMatrix() {
        Fixture f = twoBoneFixture();
        f.root.transform.translation.set(0, 0, 5);
        f.data.transform.translation.set(1, 2, 3);
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);

        assertEquals(-1f, sw.inverseBind(0).val[Matrix4.M03], EPS);
        assertEquals(-2f, sw.inverseBind(1).val[Matrix4.M03], EPS);

        // final = skinT(1,2,3) * world(10,0,0) * invBind0(-1,0,0) = (10,2,3).
        Matrix4 out = new Matrix4();
        sw.finalBoneMatrix(0, new Matrix4().setToTranslation(10, 0, 0), out);
        assertEquals(10f, out.val[Matrix4.M03], EPS);
        assertEquals(2f, out.val[Matrix4.M13], EPS);
        assertEquals(3f, out.val[Matrix4.M23], EPS);

        // Null world falls back to bind pose: skinT * invBind0 = (0,2,3).
        sw.finalBoneMatrix(0, null, out);
        assertEquals(0f, out.val[Matrix4.M03], EPS);
        assertEquals(2f, out.val[Matrix4.M13], EPS);

        Map<String, Matrix4> worlds = new HashMap<>();
        worlds.put("bip01", new Matrix4().setToTranslation(10, 0, 0));
        Matrix4[] finals = new Matrix4[sw.boneCount];
        assertEquals(1, sw.bakeFinalBones(worlds, finals));
        assertEquals(10f, finals[0].val[Matrix4.M03], EPS);
        // Bone 1 absent from the pose: skinT * invBind1 = (-1,2,3).
        assertEquals(-1f, finals[1].val[Matrix4.M03], EPS);
    }

    @Test
    void zeroBoneSkinExtractsWithFallbacks() {
        SkinWeights sw = SkinWeights.extract(new NifFile(), new NiSkinInstance(), new NiSkinData(), 2);
        assertEquals(0, sw.boneCount);
        assertEquals(2, sw.uninfluencedVertices);
        assertInfluence(sw, 0, 0, 0, 1f);
        assertInfluence(sw, 1, 0, 0, 1f);
    }

    /** GPU blend from extracted weights: sum of weight * finalBone per vertex. */
    private static float[] gpuBlend(SkinWeights sw, float[] bindVerts, Map<String, Matrix4> worlds) {
        Matrix4[] finals = new Matrix4[sw.boneCount];
        sw.bakeFinalBones(worlds, finals);
        int n = bindVerts.length / 3;
        float[] out = new float[bindVerts.length];
        float[] acc = new float[16];
        Matrix4 blended = new Matrix4();
        Vector3 point = new Vector3();
        for (int v = 0; v < n; v++) {
            java.util.Arrays.fill(acc, 0f);
            for (int s = 0; s < 4; s++) {
                float wgt = sw.boneWeights[v * 4 + s];
                float[] fb = finals[sw.boneIndex(v, s)].val;
                for (int i = 0; i < 16; i++) {
                    acc[i] += fb[i] * wgt;
                }
            }
            for (int i = 0; i < 16; i++) {
                blended.val[i] = acc[i];
            }
            point.set(bindVerts[v * 3], bindVerts[v * 3 + 1], bindVerts[v * 3 + 2]).mul(blended);
            out[v * 3] = point.x;
            out[v * 3 + 1] = point.y;
            out[v * 3 + 2] = point.z;
        }
        return out;
    }

    @Test
    void gpuBlendMatchesCpuApplyAtRestAndPosed() {
        Fixture f = twoBoneFixture();
        f.data.transform.translation.set(0.5f, 0, 0);
        float[] bind = {1, 2, 3, 4, 5, 6, 7, 8, 9};
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 3);
        assertEquals(0.5f, sw.skinMatrix().val[Matrix4.M03], EPS);

        Map<String, Matrix4> rest = Skinning.restBoneWorlds(f.nif);
        assertTrue(rest.containsKey("bip01") && rest.containsKey("bip02"));
        float[] cpuRest = bind.clone();
        assertEquals(2, Skinning.apply(f.nif, f.geom, cpuRest, null, rest));
        float[] gpuRest = gpuBlend(sw, bind, rest);
        for (int i = 0; i < bind.length; i++) {
            assertEquals(cpuRest[i], gpuRest[i], 1e-4f, "rest component " + i);
        }

        Map<String, Matrix4> posed = new HashMap<>(rest);
        posed.put("bip01", new Matrix4().setToTranslation(3, 1, 0));
        posed.put("bip02", new Matrix4().setToTranslation(2, 0, 4));
        float[] cpuPosed = bind.clone();
        assertEquals(2, Skinning.apply(f.nif, f.geom, cpuPosed, null, posed));
        float[] gpuPosed = gpuBlend(sw, bind, posed);
        for (int i = 0; i < bind.length; i++) {
            assertEquals(cpuPosed[i], gpuPosed[i], 1e-4f, "posed component " + i);
        }
    }
}
