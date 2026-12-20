package io.github.jvmmw.render;

import com.badlogic.gdx.graphics.GL20;

import java.util.Arrays;
import java.util.List;

/**
 * GL build half of the debug overlays: wraps packed arrays in a
 * {@code MeshGpu} with the PathgridDebug style (white texture in every
 * slot, COLOR_EMISSION, ambient/diffuse zero, noSorter, depthWrite).
 * Constructing a MeshGpu needs a GL context (Gdx.gl30 in its ctor), so
 * headless tests never call these methods; the parent verifies the
 * build in-game.
 *
 * DIFFERS: the style follows the existing Java PathgridDebug/NavmeshDebug
 * convention, not OpenMW's AMBIENT_AND_DIFFUSE group state set
 * (actorspaths.cpp:25-33), because MeshGpu emission is this renderer's
 * debug-draw path. Line width is not settable here: GL core draws 1px
 * lines, matching PathgridDebug.
 */
public final class DebugMeshGl {
    private DebugMeshGl() {
    }

    // OpenMW components/sceneutil/detourdebugdraw.cpp:16-31 @ f4bec41
    public static MeshGpu buildLines(float[] packedVertices, short[] indices, List<MeshGpu> owned) {
        if (packedVertices == null || packedVertices.length == 0
                || indices == null || indices.length == 0 || owned == null) {
            return null;
        }
        MeshGpu mesh = style(new MeshGpu(packedVertices, indices), GL20.GL_LINES);
        mesh.cull = false;
        owned.add(mesh);
        return mesh;
    }

    // OpenMW components/sceneutil/detourdebugdraw.cpp:16-31 @ f4bec41
    // OpenMW components/sceneutil/recastmesh.cpp:69-72 @ f4bec41
    public static MeshGpu buildTriangles(DebugMeshPacking.PackedTriangles packed, List<MeshGpu> owned) {
        if (packed == null || packed.vertices == null || packed.vertices.length == 0
                || packed.indices == null || packed.indices.length == 0 || owned == null) {
            return null;
        }
        if (packed.chunkVertexCounts != null && packed.chunkVertexCounts.length > 1
                && packed.chunkIndexCounts != null
                && packed.chunkIndexCounts.length == packed.chunkVertexCounts.length) {
            MeshGpu first = null;
            int vertOffset = 0;
            int indexOffset = 0;
            for (int c = 0; c < packed.chunkVertexCounts.length; c++) {
                int vc = packed.chunkVertexCounts[c];
                int ic = packed.chunkIndexCounts[c];
                if (vc <= 0 || ic <= 0) {
                    vertOffset += vc;
                    indexOffset += ic;
                    continue;
                }
                float[] verts = Arrays.copyOfRange(packed.vertices,
                    vertOffset * DebugMeshPacking.STRIDE_FLOATS,
                    (vertOffset + vc) * DebugMeshPacking.STRIDE_FLOATS);
                short[] idx = Arrays.copyOfRange(packed.indices, indexOffset, indexOffset + ic);
                vertOffset += vc;
                indexOffset += ic;
                MeshGpu mesh = style(new MeshGpu(verts, idx), GL20.GL_TRIANGLES);
                mesh.cull = false;
                owned.add(mesh);
                if (first == null) {
                    first = mesh;
                }
            }
            return first;
        }
        MeshGpu mesh = style(new MeshGpu(packed.vertices, packed.indices), GL20.GL_TRIANGLES);
        mesh.cull = false;
        owned.add(mesh);
        return mesh;
    }

    // OpenMW apps/openmw/mwrender/recastmesh.cpp:102-106 @ f4bec41
    public static void disposeAll(List<MeshGpu> owned) {
        if (owned == null) {
            return;
        }
        for (MeshGpu mesh : owned) {
            if (mesh != null) {
                mesh.dispose();
            }
        }
        owned.clear();
    }

    /** PathgridDebug style semantics (PathgridDebug.java:183-198); caller appends to its owned list. */
    private static MeshGpu style(MeshGpu mesh, int primitive) {
        int white = GpuCache.whiteId();
        mesh.primitive = primitive;
        mesh.baseTex = white;
        mesh.darkTex = white;
        mesh.detailTex = white;
        mesh.glowTex = white;
        mesh.textureId = white;
        mesh.colorMode = MeshGpu.COLOR_EMISSION;
        mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 0f;
        mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 0f;
        mesh.noSorter = true;
        mesh.depthWrite = true;
        return mesh;
    }
}
