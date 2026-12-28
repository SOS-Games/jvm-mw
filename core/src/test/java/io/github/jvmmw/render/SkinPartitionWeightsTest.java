package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.SkinWeights;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * NiSkinPartition-aware GPU influence extraction: partition palettes
 * restrict which {@link NiSkinData} influences survive, then the existing
 * top-4 trim and renormalization apply. No partition (or an unresolvable
 * one) must stay byte-identical to pre-partition extraction. Fixtures are
 * synthetic; no GL is touched.
 */
class SkinPartitionWeightsTest {
    private static final float EPS = 1e-5f;

    private static final class Fixture {
        final NifFile nif = new NifFile();
        final NiNode root = new NiNode();
        final NiTriBasedGeom geom = new NiTriBasedGeom();
        final NiSkinInstance skin = new NiSkinInstance();
        final NiSkinData data = new NiSkinData();
        final List<NifFile.SkinPartitionData.Partition> parts = new ArrayList<>();
        int partitionIndex = -1;

        Fixture() {
            root.name = "Root";
            add(root);
        }

        int add(NifRecord rec) {
            rec.recordIndex = nif.records.size();
            nif.records.add(rec);
            return rec.recordIndex;
        }

        int bone(String name) {
            NiNode bone = new NiNode();
            bone.name = name;
            int idx = add(bone);
            root.children.add(idx);
            return idx;
        }

        /** Adds the partition record (when parts are set) and links geom->skin->data. */
        Fixture finish() {
            if (!parts.isEmpty()) {
                partitionIndex = add(partitionRecord(parts));
                data.partition = partitionIndex;
            }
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

        NiSkinData.Bone dataBone() {
            NiSkinData.Bone bone = new NiSkinData.Bone();
            data.bones.add(bone);
            return bone;
        }

        static void w(NiSkinData.Bone bone, int vertex, float weight) {
            bone.weights.add(new NiSkinData.Weight(vertex, weight));
        }
    }

    /** SkinPartitionData via reflection: its constructor is package-private to io.github.jvmmw.nif. */
    private static NifFile.SkinPartitionData partitionRecord(
            List<NifFile.SkinPartitionData.Partition> parts) {
        try {
            var ctor = NifFile.SkinPartitionData.class.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            NifFile.SkinPartitionData rec = ctor.newInstance("NiSkinPartition");
            rec.recordName = "NiSkinPartition";
            rec.partitions.addAll(parts);
            return rec;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static NifFile.SkinPartitionData.Partition part(short[] bones, short[] vertexMap,
            int bonesPerVertex, byte[] boneIndices) {
        try {
            var ctor = NifFile.SkinPartitionData.Partition.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            NifFile.SkinPartitionData.Partition part = ctor.newInstance();
            part.bones = bones;
            part.vertexMap = vertexMap;
            part.numVertices = vertexMap.length;
            part.numBones = bones.length;
            part.bonesPerVertex = bonesPerVertex;
            part.boneIndices = boneIndices;
            part.weights = new float[vertexMap.length * Math.max(0, bonesPerVertex)];
            return part;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void assertInfluence(SkinWeights sw, int vertex, int slot, int bone, float weight) {
        assertEquals(bone, sw.boneIndex(vertex, slot), "bone v" + vertex + " s" + slot);
        assertEquals(weight, sw.boneWeights[vertex * 4 + slot], EPS, "weight v" + vertex + " s" + slot);
    }

    private static void assertSameArrays(SkinWeights a, SkinWeights b) {
        assertArrayEquals(a.boneIndices, b.boneIndices);
        assertArrayEquals(a.boneWeights, b.boneWeights);
        assertEquals(a.boneCount, b.boneCount);
        assertEquals(a.missingBoneRecords, b.missingBoneRecords);
        assertEquals(a.outOfRangeWeights, b.outOfRangeWeights);
        assertEquals(a.trimmedVertices, b.trimmedVertices);
        assertEquals(a.uninfluencedVertices, b.uninfluencedVertices);
    }

    /** Two-bone, two-vertex skin summing to 1; partitionIndexOverride -1 leaves data.partition unset. */
    private static Fixture twoBoneFixture(int partitionIndexOverride) {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        f.finish();
        f.linkBones(b0, b1);
        if (partitionIndexOverride >= 0) {
            f.data.partition = partitionIndexOverride;
        }
        Fixture.w(f.dataBone(), 0, 0.5f);
        Fixture.w(f.dataBone(), 0, 0.5f);
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(1, 1f));
        return f;
    }

    @Test
    void noPartitionUnderCapUnchanged() {
        Fixture f = twoBoneFixture(-1);
        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertEquals(0, sw.partitionedVertices);
        assertEquals(0, sw.partitionExcludedWeights);
        assertEquals(0, sw.partitionFallbackVertices);
        assertEquals(0, sw.trimmedVertices);
        assertInfluence(sw, 0, 0, 0, 0.5f);
        assertInfluence(sw, 0, 1, 1, 0.5f);
        assertInfluence(sw, 1, 0, 0, 1f);
    }

    @Test
    void brokenPartitionLinkStaysByteIdentical() {
        Fixture clean = twoBoneFixture(-1);
        Fixture broken = twoBoneFixture(999);
        SkinWeights a = SkinWeights.extract(clean.nif, clean.geom, 2);
        SkinWeights b = SkinWeights.extract(broken.nif, broken.geom, 2);
        assertSameArrays(a, b);
        assertEquals(0, b.partitionedVertices);
        assertEquals(0, b.partitionExcludedWeights);
        assertEquals(0, b.partitionFallbackVertices);
    }

    /** Six-bone single vertex; paletteIndices null omits the partition record entirely. */
    private static Fixture sixBoneFixture(byte[] paletteIndices) {
        Fixture f = new Fixture();
        int[] boneIdx = new int[6];
        for (int i = 0; i < 6; i++) {
            boneIdx[i] = f.bone("Bip0" + i);
        }
        if (paletteIndices != null) {
            f.parts.add(part(new short[] {0, 1, 2, 3, 4, 5}, new short[] {0}, 4,
                paletteIndices));
        }
        f.finish();
        f.linkBones(boneIdx);
        float[] raw = {0.40f, 0.25f, 0.15f, 0.10f, 0.06f, 0.04f};
        for (int i = 0; i < 6; i++) {
            Fixture.w(f.dataBone(), 0, raw[i]);
        }
        return f;
    }

    @Test
    void consistentPartitionLeavesOverCapWeightsUnchanged() {
        Fixture plain = sixBoneFixture(null);
        Fixture partitioned = sixBoneFixture(new byte[] {0, 1, 2, 3});
        SkinWeights a = SkinWeights.extract(plain.nif, plain.geom, 1);
        SkinWeights b = SkinWeights.extract(partitioned.nif, partitioned.geom, 1);
        assertArrayEquals(a.boneIndices, b.boneIndices);
        assertArrayEquals(a.boneWeights, b.boneWeights);
        // The palette already narrows to four influences, so the top-4 trim
        // that fires without partitions (trimmedVertices=1) no longer fires;
        // the two dropped tail influences surface as palette exclusions.
        assertEquals(1, a.trimmedVertices);
        assertEquals(0, b.trimmedVertices);
        assertEquals(1, b.partitionedVertices);
        assertEquals(2, b.partitionExcludedWeights);
        assertEquals(0, b.partitionFallbackVertices);
        float keptSum = 0.40f + 0.25f + 0.15f + 0.10f;
        assertInfluence(b, 0, 0, 0, 0.40f / keptSum);
        assertInfluence(b, 0, 3, 3, 0.10f / keptSum);
    }

    @Test
    void paletteExcludesMiddleBoneAndRenormalizes() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        int b2 = f.bone("Bip03");
        f.parts.add(part(new short[] {0, 2}, new short[] {0}, 2, new byte[] {0, 1}));
        f.finish();
        f.linkBones(b0, b1, b2);
        Fixture.w(f.dataBone(), 0, 0.5f);
        Fixture.w(f.dataBone(), 0, 0.3f);
        Fixture.w(f.dataBone(), 0, 0.2f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.partitionedVertices);
        assertEquals(1, sw.partitionExcludedWeights);
        assertEquals(0, sw.partitionFallbackVertices);
        assertEquals(0, sw.trimmedVertices);
        assertInfluence(sw, 0, 0, 0, 0.5f / 0.7f);
        assertInfluence(sw, 0, 1, 2, 0.2f / 0.7f);
        assertInfluence(sw, 0, 2, 0, 0f);
    }

    @Test
    void paletteExcludingLargestBoneKeepsNextFour() {
        Fixture f = new Fixture();
        int[] boneIdx = new int[6];
        for (int i = 0; i < 6; i++) {
            boneIdx[i] = f.bone("Bip0" + i);
        }
        f.parts.add(part(new short[] {1, 2, 3, 4, 5}, new short[] {0}, 5,
            new byte[] {0, 1, 2, 3, 4}));
        f.finish();
        f.linkBones(boneIdx);
        float[] raw = {0.40f, 0.25f, 0.15f, 0.10f, 0.06f, 0.04f};
        for (int i = 0; i < 6; i++) {
            Fixture.w(f.dataBone(), 0, raw[i]);
        }

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.partitionExcludedWeights);
        assertEquals(1, sw.trimmedVertices);
        float keptSum = 0.25f + 0.15f + 0.10f + 0.06f;
        assertInfluence(sw, 0, 0, 1, 0.25f / keptSum);
        assertInfluence(sw, 0, 1, 2, 0.15f / keptSum);
        assertInfluence(sw, 0, 2, 3, 0.10f / keptSum);
        assertInfluence(sw, 0, 3, 4, 0.06f / keptSum);
    }

    @Test
    void disjointPaletteFallsBackToFullSet() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        int b2 = f.bone("Bip03");
        f.parts.add(part(new short[] {2}, new short[] {0}, 1, new byte[] {0}));
        f.finish();
        f.linkBones(b0, b1, b2);
        Fixture.w(f.dataBone(), 0, 0.6f);
        Fixture.w(f.dataBone(), 0, 0.4f);
        f.dataBone();

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.partitionedVertices);
        assertEquals(1, sw.partitionFallbackVertices);
        assertEquals(0, sw.partitionExcludedWeights);
        assertInfluence(sw, 0, 0, 0, 0.6f);
        assertInfluence(sw, 0, 1, 1, 0.4f);
    }

    @Test
    void vertexMapRemapsAndUncoveredVertexUntouched() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        // Local vertex 0 maps to global vertex 1; no boneIndices: whole bones list.
        f.parts.add(part(new short[] {1}, new short[] {1}, 1, new byte[0]));
        f.finish();
        f.linkBones(b0, b1);
        Fixture.w(f.dataBone(), 0, 1f);
        Fixture.w(f.dataBone(), 1, 0.5f);
        f.data.bones.get(0).weights.add(new NiSkinData.Weight(1, 0.5f));

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 2);
        assertEquals(1, sw.partitionedVertices);
        assertEquals(1, sw.partitionExcludedWeights);
        assertInfluence(sw, 0, 0, 0, 1f);
        assertInfluence(sw, 1, 0, 1, 1f);
    }

    @Test
    void palettesUnionAcrossPartitions() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        f.parts.add(part(new short[] {0}, new short[] {0}, 1, new byte[] {0}));
        f.parts.add(part(new short[] {1}, new short[] {0}, 1, new byte[] {0}));
        f.finish();
        f.linkBones(b0, b1);
        Fixture.w(f.dataBone(), 0, 0.5f);
        Fixture.w(f.dataBone(), 0, 0.5f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.partitionedVertices);
        assertEquals(0, sw.partitionExcludedWeights);
        assertEquals(0, sw.partitionFallbackVertices);
        assertInfluence(sw, 0, 0, 0, 0.5f);
        assertInfluence(sw, 0, 1, 1, 0.5f);
    }

    @Test
    void outOfRangePaletteEntriesIgnored() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        // Bone 99 is outside the skin; local vertex 1 maps outside the mesh.
        f.parts.add(part(new short[] {0, 99}, new short[] {0, 99}, 2,
            new byte[] {0, 1, 0, 1}));
        f.finish();
        f.linkBones(b0, b1);
        Fixture.w(f.dataBone(), 0, 0.5f);
        Fixture.w(f.dataBone(), 0, 0.5f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(1, sw.partitionedVertices);
        assertEquals(1, sw.partitionExcludedWeights);
        assertInfluence(sw, 0, 0, 0, 1f);
    }

    @Test
    void partitionWeightValuesAreIgnored() {
        Fixture f = new Fixture();
        int b0 = f.bone("Bip01");
        int b1 = f.bone("Bip02");
        NifFile.SkinPartitionData.Partition p =
            part(new short[] {0, 1}, new short[] {0}, 2, new byte[] {0, 1});
        // Garbage hardware-copy weights must not leak into the result.
        for (int i = 0; i < p.weights.length; i++) {
            p.weights[i] = 999f;
        }
        f.parts.add(p);
        f.finish();
        f.linkBones(b0, b1);
        Fixture.w(f.dataBone(), 0, 0.25f);
        Fixture.w(f.dataBone(), 0, 0.75f);

        SkinWeights sw = SkinWeights.extract(f.nif, f.geom, 1);
        assertEquals(0, sw.partitionExcludedWeights);
        assertInfluence(sw, 0, 0, 1, 0.75f);
        assertInfluence(sw, 0, 1, 0, 0.25f);
    }
}
