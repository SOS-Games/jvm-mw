package io.github.jvmmw.render;

import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.NiNode;
import io.github.jvmmw.nif.NiSkinData;
import io.github.jvmmw.nif.NiSkinInstance;
import io.github.jvmmw.nif.NiTriBasedGeom;
import io.github.jvmmw.nif.NiTriShapeData;
import io.github.jvmmw.nif.SkinWeights;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Partitioned connectivity for skinned draws (OpenMW
 * components/nifosg/nifloader.cpp:1482-1507 @ f4bec41): when
 * {@code NiSkinData.partition} resolves, partition true
 * triangles/strips replace the data triangles; influences still
 * come from NiSkinData (:1613-1625), so the single global palette
 * (and Batch BM partition palettes in {@link SkinWeights}) are
 * unchanged. True lists are already global indices (vertexMap
 * remap at read, data.cpp:506-521 @ f4bec41 == NifFile.java
 * :1225-1228) and are consumed verbatim, exactly as CollisionMesh
 * does; strips convert with the node.cpp:36-59 parity rule.
 * Absent/broken/empty partitions keep {@code data.triangles}
 * byte-identical, and NiLines pairs keep precedence. No GL is
 * touched: the {@code skinnedIndices} seam is pure data, so GL
 * upload/draw stays unverified headlessly.
 */
class SkinnedPartitionConnectivityTest {

    /** In-memory file: root -> bone; geom -> data; geom.skin -> instance -> data -> partition. */
    private static final class Fixture {
        final NifFile nif = new NifFile();
        final NiNode root = new NiNode();
        final NiNode bone = new NiNode();
        final NiSkinInstance skin = new NiSkinInstance();
        final NiSkinData skinData = new NiSkinData();
        final NiTriBasedGeom geom = new NiTriBasedGeom();
        NiTriShapeData data;
        NifFile.SkinPartitionData partitions;
        int partitionIndex = -1;
        int boneIndex = -1;

        Fixture(NiTriShapeData geomData) {
            data = geomData;
            root.name = "Root";
            bone.name = "Bip0";
            geom.name = "Tri Body";
            add(root);
            boneIndex = add(bone);
            root.children.add(boneIndex);
            skin.bones.add(boneIndex);
            NiSkinData.Bone skinBone = new NiSkinData.Bone();
            for (int v = 0; v < geomData.numVertices; v++) {
                skinBone.weights.add(new NiSkinData.Weight(v, 1f));
            }
            skinData.bones.add(skinBone);
        }

        int add(NifRecord rec) {
            rec.recordIndex = nif.records.size();
            nif.records.add(rec);
            return rec.recordIndex;
        }

        Fixture finish() {
            if (partitions != null) {
                partitionIndex = add(partitions);
                skinData.partition = partitionIndex;
            }
            int dataIdx = add(data);
            int skinDataIdx = add(skinData);
            int skinIdx = add(skin);
            int geomIdx = add(geom);
            geom.data = dataIdx;
            geom.skin = skinIdx;
            skin.data = skinDataIdx;
            root.children.add(geomIdx);
            nif.roots.add(0);
            return this;
        }

        short[] indices() {
            return NifSceneBuilder.skinnedIndices(nif, geom, data);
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

    private static NifFile.SkinPartitionData.Partition part(short[] vertexMap,
            short[] triangles, short[] trueTriangles, short[]... trueStrips) {
        try {
            var ctor = NifFile.SkinPartitionData.Partition.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            NifFile.SkinPartitionData.Partition part = ctor.newInstance();
            part.vertexMap = vertexMap;
            part.numVertices = vertexMap.length;
            part.bones = new short[] {0};
            part.numBones = 1;
            part.bonesPerVertex = 1;
            part.triangles = triangles;
            part.trueTriangles = trueTriangles;
            part.trueStrips.addAll(List.of(trueStrips));
            return part;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static NiTriShapeData quadData() {
        NiTriShapeData data = new NiTriShapeData();
        data.recordName = "NiTriShapeData";
        data.numVertices = 4;
        data.vertices = new float[] {0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0};
        data.normals = new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1};
        data.triangles = new short[] {3, 2, 1};
        return data;
    }

    @Test
    void trueTrianglesReplaceDataTriangles() {
        Fixture f = new Fixture(quadData());
        f.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2}, new short[] {0, 1, 2}, new short[] {0, 1, 2})));
        f.finish();

        assertArrayEquals(new short[] {0, 1, 2}, f.indices());
        assertNotSame(f.data.triangles, f.indices());
        // The file-less seam keeps its prior meaning: lines else triangles.
        assertSame(f.data.triangles, NifSceneBuilder.skinnedIndices(f.geom, f.data));
    }

    @Test
    void trueConnectivityIsAlreadyGlobalNotRemappedAgain() {
        Fixture f = new Fixture(quadData());
        // Local order (0,2,1) remaps via vertexMap to (2,9,5); the stored
        // true list says (2,5,9). Only verbatim true* use yields (2,5,9):
        // re-remapping true* would give (9,5,9), re-deriving from local
        // triangles would give (2,9,5).
        f.partitions = partitionRecord(List.of(
            part(new short[] {2, 5, 9}, new short[] {0, 2, 1}, new short[] {2, 5, 9})));
        f.finish();

        assertArrayEquals(new short[] {2, 5, 9}, f.indices());
    }

    @Test
    void partitionsConcatenateTrianglesThenTriangulatedStrips() {
        Fixture f = new Fixture(quadData());
        f.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2}, new short[] {0, 1, 2}, new short[] {0, 1, 2},
                new short[] {0, 1, 2, 3}),
            part(new short[] {1, 2, 3}, new short[] {0, 1, 2}, new short[] {1, 2, 3})));
        f.finish();

        // All true triangles first (CollisionMesh order), then the strip
        // (0,1,2,3) -> (0,1,2),(1,3,2) per node.cpp:36-59 @ f4bec41.
        assertArrayEquals(new short[] {0, 1, 2, 1, 2, 3, 0, 1, 2, 1, 3, 2}, f.indices());
    }

    @Test
    void stripOnlyPartitionTriangulatesAndSkipsDegenerates() {
        NiTriShapeData data = quadData();
        data.numVertices = 5;
        data.vertices = new float[] {0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0, 2, 0, 0};
        data.normals = new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1};
        Fixture f = new Fixture(data);
        f.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2, 3, 4}, new short[0], new short[0],
                new short[] {0, 1, 2, 2, 3}, new short[] {0, 1}, new short[] {0, 1, 2, 3, 4})));
        f.finish();

        // {0,1,2,2,3}: (0,1,2) then two degenerate segments skipped.
        // {0,1}: too short. {0,1,2,3,4}: (0,1,2),(1,3,2),(2,3,4).
        assertArrayEquals(new short[] {0, 1, 2, 0, 1, 2, 1, 3, 2, 2, 3, 4}, f.indices());
    }

    @Test
    void absentPartitionKeepsDataTrianglesSameArray() {
        Fixture f = new Fixture(quadData());
        f.finish();

        assertSame(f.data.triangles, f.indices());
        assertNull(NifSceneBuilder.skinPartitions(f.nif, f.geom));
        assertNull(NifSceneBuilder.partitionedIndices(null));
    }

    @Test
    void brokenPartitionKeepsDataTrianglesSameArray() {
        Fixture dangling = new Fixture(quadData());
        dangling.finish();
        dangling.skinData.partition = 999;
        assertSame(dangling.data.triangles, dangling.indices());

        Fixture wrongType = new Fixture(quadData());
        wrongType.finish();
        wrongType.skinData.partition = wrongType.boneIndex;
        assertSame(wrongType.data.triangles, wrongType.indices());

        Fixture brokenSkin = new Fixture(quadData());
        brokenSkin.finish();
        brokenSkin.skin.data = 999;
        assertSame(brokenSkin.data.triangles, brokenSkin.indices());
    }

    @Test
    void emptyPartitionConnectivityKeepsDataTrianglesSameArray() {
        Fixture f = new Fixture(quadData());
        f.partitions = partitionRecord(new ArrayList<>());
        f.finish();
        assertSame(f.data.triangles, f.indices());

        Fixture g = new Fixture(quadData());
        g.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2}, new short[0], new short[0], new short[] {1, 1, 1})));
        g.finish();
        assertNull(NifSceneBuilder.partitionedIndices(g.partitions));
        assertSame(g.data.triangles, g.indices());
    }

    @Test
    void linesPrecedenceUnchangedWithPartitions() throws Exception {
        var ctor = NifFile.LinesData.class.getDeclaredConstructor(String.class);
        ctor.setAccessible(true);
        NifFile.LinesData data = ctor.newInstance("NiLinesData");
        data.recordName = "NiLinesData";
        data.numVertices = 4;
        data.vertices = new float[] {0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0};
        data.normals = new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1};
        short[] pairs = {0, 1, 1, 2};
        data.lines = pairs;
        Fixture f = new Fixture(data);
        f.geom.recordName = "NiLines";
        f.geom.lines = true;
        f.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2}, new short[] {0, 1, 2}, new short[] {0, 1, 2})));
        f.finish();

        assertSame(pairs, f.indices());
    }

    @Test
    void unskinnedGeomKeepsDataTriangles() {
        Fixture f = new Fixture(quadData());
        f.partitions = partitionRecord(List.of(
            part(new short[] {0, 1, 2}, new short[] {0, 1, 2}, new short[] {0, 1, 2})));
        f.finish();
        f.geom.skin = -1;

        assertSame(f.data.triangles, f.indices());
    }

    @Test
    void partitionedSkinWeightsStillExtractFromNiSkinData() {
        Fixture f = new Fixture(quadData());
        NifFile.SkinPartitionData.Partition p =
            part(new short[] {0, 1, 2}, new short[] {0, 1, 2}, new short[] {0, 1, 2});
        p.bones = new short[] {0};
        p.boneIndices = new byte[] {0, 0, 0};
        f.partitions = partitionRecord(List.of(p));
        f.finish();

        // Connectivity selection does not disturb Batch BM influence
        // extraction: weights still come from NiSkinData alone.
        assertArrayEquals(new short[] {0, 1, 2}, f.indices());
        SkinWeights weights = SkinWeights.extract(f.nif, f.geom, f.data.numVertices);
        assertNotNull(weights);
        assertEquals(1, weights.boneCount);
        assertEquals(0, weights.uninfluencedVertices);
        assertEquals(3, weights.partitionedVertices);
        for (int v = 0; v < f.data.numVertices; v++) {
            assertEquals(0, weights.boneIndex(v, 0));
        }
    }
}
