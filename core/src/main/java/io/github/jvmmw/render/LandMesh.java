/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.BufferUtils;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One outdoor cell’s ground: a 65×65 heightfield, then one mesh per land
 * texture. Each layer uses a 17×17 blend map as its alpha so dirt fades
 * into grass instead of showing hard squares.
 *
 * Morrowind stores 17 blend samples. Doubling that to 34 and sampling
 * nearest made the GPU’s linear filter still look blocky, so we keep 17
 * and sample from the center of each texel.
 *
 * That image is 17 texels wide, so the upload cannot assume 4-byte rows.
 * The texture also has to be complete before the first draw. If it is not,
 * every layer samples white and adds together, and a cell that just
 * streamed in flashes white for one frame.
 */
public final class LandMesh {
    public static final String DEFAULT_TEXTURE = "_land_default.dds";
    public static final int CHUNK_SIZE = 1;
    public static final int BLENDMAP_SIZE = LandRecord.TEXTURE_SIZE * CHUNK_SIZE + 1;
    public static final int IMAGE_SCALE = 1;
    public static final int BLENDMAP_IMAGE_SIZE = BLENDMAP_SIZE * IMAGE_SCALE;
    public static final int TILE_COUNT = LandRecord.TEXTURE_SIZE * CHUNK_SIZE;

    /** Fine-edge bits for coarse tiles: a full-resolution neighbour across that edge. */
    public static final int EDGE_EAST = 1;
    public static final int EDGE_WEST = 2;
    public static final int EDGE_NORTH = 4;
    public static final int EDGE_SOUTH = 8;
    /** Vertex stride of coarse far tiles. Divides 64, so coarse verts land on full verts. */
    public static final int COARSE_STRIDE = 4;
    /** Vertex stride of the second coarse tier (fps lever 4, batch BD W2). Also divides 64. */
    public static final int COARSE8_STRIDE = 8;
    /** Chebyshev offset past the active radius where the first coarse tier starts (EsmFile rule). */
    public static final int COARSE4_RING_OFFSET = 2;
    /** Chebyshev offset past the active radius where the stride-8 tier starts (four coarse-4 rings). */
    public static final int COARSE8_RING_OFFSET = 6;

    /**
     * Land detail tier. Strides match the power-of-two vertex LOD strides of
     * upstream OpenMW terrain (lod 0/2/3; components/terrain quadtreeworld
     * {@code getVertexLod} + chunkmanager {@code 1 << lod} @ f4bec41), but
     * engagement differs: upstream picks lod by quadtree node size/distance,
     * here by Chebyshev ring ({@link #tierForChebyshev}). No upstream parity
     * is claimed for the engagement rule.
     */
    public enum Tier {
        FINE(1),
        COARSE4(COARSE_STRIDE),
        COARSE8(COARSE8_STRIDE);

        public final int stride;

        Tier(int stride) {
            this.stride = stride;
        }
    }
    /** Layers per merged land draw (phase 65): one sampler-array slot each, two RGBA weight textures. */
    static final int MERGE_CHUNK = 8;
    /** Tiles with more layers than this keep the legacy per-layer draws. */
    static final int MAX_MERGED_LAYERS = 16;

    private final List<MeshGpu> gpus = new ArrayList<>();
    private final List<Long> gpuTiles = new ArrayList<>();
    private final List<Integer> blendIds = new ArrayList<>();
    private final List<Long> blendTileIds = new ArrayList<>();
    // Per tile, one slot per detail class (v2 codec, see slotFor): 0 = fine,
    // 16|fineEdges = coarse-4 (v1 codepoints unchanged), 32|fineEdges = coarse-8.
    private static final ConcurrentHashMap<Long, CpuMesh[]> CPU = new ConcurrentHashMap<>();

    /** Live instances for the land.tiles debug dump; registered on construction, removed on dispose. */
    private static final java.util.Set<LandMesh> LIVE =
        java.util.Collections.newSetFromMap(new ConcurrentHashMap<>());

    public LandMesh() {
        LIVE.add(this);
    }

    /**
     * One summary line per land tile with attached meshes, across live
     * instances: grid, mesh count split by detail class, additive chunk
     * count, and total triangles. Used by the land.tiles console command.
     */
    public static List<String> dumpTileLines() {
        java.util.TreeMap<Long, int[]> byTile = new java.util.TreeMap<>();
        for (LandMesh lm : LIVE) {
            for (MeshGpu gpu : lm.gpus) {
                int[] row = byTile.computeIfAbsent(gpu.landTileKey, k -> new int[5]);
                row[0]++;
                if (gpu.landCoarse) {
                    row[1]++;
                } else {
                    row[2]++;
                }
                if (gpu.landAdditive) {
                    row[3]++;
                }
                row[4] += gpu.indexCount / 3;
            }
        }
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : byTile.entrySet()) {
            long key = e.getKey();
            int gx = (int) (key >> 32);
            int gy = (int) key;
            int[] r = e.getValue();
            lines.add("tile=(" + gx + "," + gy + ") meshes=" + r[0]
                + " coarse=" + r[1] + " full=" + r[2] + " additive=" + r[3] + " tris=" + r[4]);
        }
        return lines;
    }

    /**
     * Per-mesh dump for one tile (renderer debugging): detail class,
     * chunk kind, texture ids, and index count for every attached land
     * mesh of the tile, across live instances.
     */
    public static List<String> dumpTileDetail(int gx, int gy) {
        long want = gridKey(gx, gy);
        List<String> lines = new ArrayList<>();
        for (LandMesh lm : LIVE) {
            for (MeshGpu gpu : lm.gpus) {
                if (gpu.landTileKey != want) {
                    continue;
                }
                StringBuilder sb = new StringBuilder("mesh coarse=").append(gpu.landCoarse)
                    .append(" tier=").append(gpu.landTier)
                    .append(" additive=").append(gpu.landAdditive)
                    .append(" blend=").append(gpu.landBlend)
                    .append(" farChunk=").append(gpu.farChunk)
                    .append(" tris=").append(gpu.indexCount / 3)
                    .append(" baseTex=").append(gpu.baseTex)
                    .append(" weight0=").append(gpu.landWeight0)
                    .append(" weight1=").append(gpu.landWeight1)
                    .append(" layers=");
                if (gpu.landLayerTex != null) {
                    for (int i = 0; i < gpu.landLayerTex.length; i++) {
                        if (i > 0) {
                            sb.append(',');
                        }
                        sb.append(gpu.landLayerTex[i]);
                    }
                }
                lines.add(sb.toString());
            }
        }
        return lines;
    }

    // Slot codec v2 (additive over v1). V1 codepoints decode identically:
    // 0 = fine, 16|fineEdges = coarse-4. V2 adds 32|fineEdges = coarse-8.
    // Slots 1..15 were never written by v1; they and any out-of-range value
    // fail open to FINE (full resolution is always safe to draw).
    static final int SLOT_COUNT = 48;
    private static final int SLOT_COARSE4_BASE = 16;
    private static final int SLOT_COARSE8_BASE = 32;

    /**
     * Slot for one detail class, or 0 (fine) for a null tier. Fine ignores
     * {@code fineEdges}, exactly as v1 {@code slot(false, _)} returned 0.
     */
    static int slotFor(Tier tier, int fineEdges) {
        if (tier == Tier.COARSE4) {
            return SLOT_COARSE4_BASE + (fineEdges & 15);
        }
        if (tier == Tier.COARSE8) {
            return SLOT_COARSE8_BASE + (fineEdges & 15);
        }
        return 0;
    }

    /** Decode tier of a slot; v1 slots (0, 16..31) decode as before, anything unknown fails open to FINE. */
    static Tier tierOfSlot(int slot) {
        if (slot >= SLOT_COARSE8_BASE && slot < SLOT_COUNT) {
            return Tier.COARSE8;
        }
        if (slot >= SLOT_COARSE4_BASE && slot < SLOT_COARSE8_BASE) {
            return Tier.COARSE4;
        }
        return Tier.FINE;
    }

    /** Fine-edge bits carried by a slot; 0 for fine and for slots that fail open to fine. */
    static int fineEdgesOfSlot(int slot) {
        return tierOfSlot(slot) == Tier.FINE ? 0 : slot & 15;
    }

    /**
     * Border-vertex stride along a fine-flagged edge: the stride of the
     * finer neighbour the edge faces. A flagged coarse-4 edge faces fine
     * (stride 1, the v1 behaviour); a flagged coarse-8 edge faces coarse-4
     * (stride 4) under Chebyshev-ring engagement, where tiers differ by at
     * most one step across any edge. Seam: a non-ring layout that puts a
     * coarse-8 tile directly against a fine tile would need border stride 1
     * there; the slot codec cannot express that, so such a layout must not
     * select coarse-8 (or must widen the slot key) when this tier is wired.
     */
    static int borderStrideForTier(Tier tier) {
        return tier == Tier.COARSE8 ? COARSE_STRIDE : 1;
    }

    /**
     * Pure ring-selection rule: fine inside {@code radius + 2} (the existing
     * EsmFile coarse boundary, preserved), coarse-4 for four rings, then
     * coarse-8. {@code chebyshev} is the caller's max(|dx|, |dy|) grid
     * distance from the active centre. Not wired to any caller in this
     * slice: default selection is unchanged (see seam note on
     * {@link #borderStrideForTier}); engagement also needs the far ring to
     * reach {@code radius + 6} and shot-mode pop checks (fps lever 4).
     */
    public static Tier tierForChebyshev(int chebyshev, int radius) {
        if (chebyshev >= radius + COARSE8_RING_OFFSET) {
            return Tier.COARSE8;
        }
        if (chebyshev >= radius + COARSE4_RING_OFFSET) {
            return Tier.COARSE4;
        }
        return Tier.FINE;
    }

    private static CpuMesh cpuFor(LandRecord land, boolean coarse, int fineEdges,
                                  Map<Long, LandRecord> byGrid) {
        return cpuFor(land, coarse ? Tier.COARSE4 : Tier.FINE, fineEdges, byGrid);
    }

    private static CpuMesh cpuFor(LandRecord land, Tier tier, int fineEdges,
                                  Map<Long, LandRecord> byGrid) {
        CpuMesh[] slots = CPU.computeIfAbsent(gridKey(land.gridX, land.gridY), k -> new CpuMesh[SLOT_COUNT]);
        int slot = slotFor(tier, fineEdges);
        CpuMesh mesh = slots[slot];
        if (mesh == null) {
            mesh = buildCpu(land, tier, fineEdges, byGrid);
            synchronized (slots) {
                if (slots[slot] == null) {
                    slots[slot] = mesh;
                } else {
                    mesh = slots[slot];
                }
            }
        }
        return mesh;
    }

    /** Heightfield arrays for one tile in one detail class. Built on a worker; uploaded on the main thread. */
    public static void prepare(LandRecord land, boolean coarse, int fineEdges,
                               Map<Long, LandRecord> byGrid) {
        prepare(land, coarse ? Tier.COARSE4 : Tier.FINE, fineEdges, byGrid);
    }

    /** Tier form of {@link #prepare(LandRecord, boolean, int, Map)} (batch BD W2). */
    public static void prepare(LandRecord land, Tier tier, int fineEdges,
                               Map<Long, LandRecord> byGrid) {
        if (land == null) {
            return;
        }
        cpuFor(land, tier, fineEdges, byGrid);
    }

    public static boolean ready(LandRecord land, boolean coarse, int fineEdges) {
        return ready(land, coarse ? Tier.COARSE4 : Tier.FINE, fineEdges);
    }

    /** Tier form of {@link #ready(LandRecord, boolean, int)} (batch BD W2). */
    public static boolean ready(LandRecord land, Tier tier, int fineEdges) {
        if (land == null) {
            return false;
        }
        CpuMesh[] slots = CPU.get(gridKey(land.gridX, land.gridY));
        return slots != null && slots[slotFor(tier, fineEdges)] != null;
    }

    public SceneNode attach(SceneNode cellRoot, LandRecord land, Map<Integer, String> palette,
        List<LandRecord> allLands, boolean coarse, int fineEdges) {
        return attach(cellRoot, land, palette, allLands,
            coarse ? Tier.COARSE4 : Tier.FINE, fineEdges);
    }

    /** Tier form of the boolean attach (batch BD W2); the boolean form delegates here unchanged. */
    public SceneNode attach(SceneNode cellRoot, LandRecord land, Map<Integer, String> palette,
        List<LandRecord> allLands, Tier tier, int fineEdges) {
        SceneNode node = new SceneNode();
        node.name = "land:" + land.gridX + "," + land.gridY;
        Map<Integer, String> ltex = palette != null ? palette : Map.of();
        Map<Long, LandRecord> byGrid = indexLands(allLands);
        List<String> samples = new ArrayList<>(BLENDMAP_SIZE * BLENDMAP_SIZE);
        Map<String, byte[]> images = new LinkedHashMap<>();
        for (int y = 0; y < BLENDMAP_SIZE; y++) {
            for (int x = 0; x < BLENDMAP_SIZE; x++) {
                String vfs = textureName(sampleVtex(land, byGrid, x, y), ltex);
                samples.add(vfs);
                images.computeIfAbsent(vfs, k -> new byte[BLENDMAP_IMAGE_SIZE * BLENDMAP_IMAGE_SIZE]);
            }
        }
        boolean blend = images.size() > 1;
        if (blend) {
            for (int y = 0; y < BLENDMAP_SIZE; y++) {
                for (int x = 0; x < BLENDMAP_SIZE; x++) {
                    byte[] data = images.get(samples.get(y * BLENDMAP_SIZE + x));
                    data[y * BLENDMAP_IMAGE_SIZE + x] = (byte) 255;
                }
            }
        }
        if (blend && images.size() <= MAX_MERGED_LAYERS) {
            // Merged path (phase 65): one draw per chunk of up to MERGE_CHUNK layers,
            // weights packed into two RGBA textures. See phase65 spec.
            List<String> layers = new ArrayList<>(images.keySet());
            long tileKey = gridKey(land.gridX, land.gridY);
            for (int base = 0; base < layers.size(); base += MERGE_CHUNK) {
                int count = Math.min(MERGE_CHUNK, layers.size() - base);
                MeshGpu mesh = upload(land, tier, fineEdges, byGrid);
                int tex0 = bind(layers.get(base));
                mesh.baseTex = tex0;
                mesh.darkTex = tex0;
                mesh.detailTex = tex0;
                mesh.glowTex = tex0;
                mesh.textureId = tex0;
                mesh.uvScale = TILE_COUNT;
                mesh.terrainPass = true;
                mesh.landBlend = true;
                mesh.landAdditive = base > 0;
                mesh.alphaBlend = base > 0;
                mesh.blendSrc = GL20.GL_ONE;
                mesh.blendDst = GL20.GL_ONE;
                mesh.depthFunc = GL20.GL_GEQUAL;
                mesh.landLayerTex = new int[count];
                for (int i = 0; i < count; i++) {
                    mesh.landLayerTex[i] = bind(layers.get(base + i));
                }
                WeightPack pack = packWeights(samples, layers, base);
                // uploadBlend already registers the id in blendIds; only the tile key is added here,
                // keeping the two lists parallel for takeTilesFrom/dispose.
                mesh.landWeight0 = uploadBlend(pack.low, GL20.GL_RGBA, GL20.GL_RGBA);
                blendTileIds.add(tileKey);
                mesh.landWeight1 = uploadBlend(pack.high, GL20.GL_RGBA, GL20.GL_RGBA);
                blendTileIds.add(tileKey);
                mesh.blendMapWrapS = GL20.GL_CLAMP_TO_EDGE;
                mesh.blendMapWrapT = GL20.GL_CLAMP_TO_EDGE;
                gpus.add(mesh);
                gpuTiles.add(tileKey);
                node.meshes.add(new MeshInstance(mesh));
            }
            cellRoot.addChild(node);
            return node;
        }
        MeshGpu geom = upload(land, tier, fineEdges, byGrid);
        boolean first = true;
        for (Map.Entry<String, byte[]> e : images.entrySet()) {
            MeshGpu mesh = first ? geom : upload(land, tier, fineEdges, byGrid);
            first = false;
            int tex = bind(e.getKey());
            mesh.baseTex = tex;
            mesh.darkTex = tex;
            mesh.detailTex = tex;
            mesh.glowTex = tex;
            mesh.textureId = tex;
            mesh.uvScale = TILE_COUNT;
            mesh.terrainPass = true;
            if (blend) {
                mesh.terrainPass = true;
                mesh.alphaBlend = true;
                mesh.useBlendMap = true;
                mesh.blendMapTex = uploadBlend(e.getValue(), GL30.GL_R8, GL30.GL_RED);
                blendTileIds.add(gridKey(land.gridX, land.gridY));
                mesh.blendMapWrapS = GL20.GL_CLAMP_TO_EDGE;
                mesh.blendMapWrapT = GL20.GL_CLAMP_TO_EDGE;
                if (mesh == geom) {
                    mesh.blendSrc = GL20.GL_SRC_ALPHA;
                    mesh.blendDst = GL20.GL_ZERO;
                    mesh.depthFunc = GL20.GL_GEQUAL;
                } else {
                    mesh.blendSrc = GL20.GL_SRC_ALPHA;
                    mesh.blendDst = GL20.GL_ONE;
                    mesh.depthFunc = GL20.GL_EQUAL;
                }
            }
            gpus.add(mesh);
            gpuTiles.add(gridKey(land.gridX, land.gridY));
            node.meshes.add(new MeshInstance(mesh));
        }
        cellRoot.addChild(node);
        return node;
    }

    /** Move ownership of the given tiles' meshes and blend textures to this instance. */
    public void takeTilesFrom(LandMesh other, java.util.Set<Long> tileKeys) {
        for (int i = other.gpus.size() - 1; i >= 0; i--) {
            if (tileKeys.contains(other.gpuTiles.get(i))) {
                gpus.add(other.gpus.remove(i));
                gpuTiles.add(other.gpuTiles.remove(i));
            }
        }
        for (int i = other.blendIds.size() - 1; i >= 0; i--) {
            if (tileKeys.contains(other.blendTileIds.get(i))) {
                blendIds.add(other.blendIds.remove(i));
                blendTileIds.add(other.blendTileIds.remove(i));
            }
        }
    }

    public void dispose() {
        LIVE.remove(this);
        for (MeshGpu gpu : gpus) {
            gpu.dispose();
        }
        gpus.clear();
        gpuTiles.clear();
        for (int id : blendIds) {
            // Deleting a texture means forgetting it in the shared cache
            // first, or a recycled id can skip its clamp wrap setup.
            GpuCache.TEXTURE_CACHE.forgetTexture(id);
            Gdx.gl.glDeleteTexture(id);
        }
        blendIds.clear();
        blendTileIds.clear();
    }

    static String textureName(int vtex, Map<Integer, String> palette) {
        String raw = DEFAULT_TEXTURE;
        if (vtex != 0) {
            String hit = palette.get(vtex - 1);
            if (hit != null && !hit.isEmpty()) {
                raw = hit;
            }
        }
        return TexturePaths.correctTexturePath(raw, TestData::vfsExists);
    }

    public static int layerCount(LandRecord land, List<LandRecord> allLands, Map<Integer, String> palette) {
        Map<Integer, String> ltex = palette != null ? palette : Map.of();
        Map<Long, LandRecord> byGrid = indexLands(allLands);
        java.util.HashSet<String> ids = new java.util.HashSet<>();
        for (int y = 0; y < BLENDMAP_SIZE; y++) {
            for (int x = 0; x < BLENDMAP_SIZE; x++) {
                ids.add(textureName(sampleVtex(land, byGrid, x, y), ltex));
            }
        }
        return ids.size();
    }

    public static Map<Long, LandRecord> indexLands(List<LandRecord> allLands) {
        Map<Long, LandRecord> byGrid = new HashMap<>();
        if (allLands != null) {
            for (LandRecord land : allLands) {
                byGrid.put(gridKey(land.gridX, land.gridY), land);
            }
        }
        return byGrid;
    }

    private static int sampleVtex(LandRecord land, Map<Long, LandRecord> byGrid, int x, int y) {
        int gx = land.gridX;
        int gy = land.gridY;
        int tx = x;
        int ty = y;
        if (x >= LandRecord.TEXTURE_SIZE) {
            gx += 1;
            tx = x - LandRecord.TEXTURE_SIZE;
        }
        if (y >= LandRecord.TEXTURE_SIZE) {
            gy += 1;
            ty = y - LandRecord.TEXTURE_SIZE;
        }
        LandRecord src = gx == land.gridX && gy == land.gridY ? land : byGrid.get(gridKey(gx, gy));
        if (src == null) {
            return 0;
        }
        return src.texture(tx, ty);
    }

    private static long gridKey(int x, int y) {
        return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    static final class CpuMesh {
        final float[] interleaved;
        final short[] indices;

        CpuMesh(float[] interleaved, short[] indices) {
            this.interleaved = interleaved;
            this.indices = indices;
        }
    }

    /**
     * Height at heightfield coords possibly outside {@code land} (normal
     * gradients at tile borders pull neighbour columns/rows, like
     * {@link #sampleVtex}). Missing neighbours clamp to the own edge.
     */
    /**
     * Bilinear terrain height at TES {@code (tesX, tesY)} over indexed
     * lands ({@link #indexLands}), or NaN outside every tile / on
     * non-finite input. Heightfield samples sit
     * {@code CELL_SIZE / (SIZE - 1)} apart; a tile-edge point belongs
     * to the tile {@link LandRecord#cellGrid} puts it in.
     */
    public static float heightAtTes(Map<Long, LandRecord> byGrid, float tesX, float tesY) {
        if (byGrid == null || byGrid.isEmpty()
                || !Float.isFinite(tesX) || !Float.isFinite(tesY)) {
            return Float.NaN;
        }
        int gx = LandRecord.cellGrid(tesX);
        int gy = LandRecord.cellGrid(tesY);
        LandRecord land = byGrid.get(gridKey(gx, gy));
        if (land == null) {
            return Float.NaN;
        }
        float step = LandRecord.CELL_SIZE / (float) (LandRecord.SIZE - 1);
        int last = LandRecord.SIZE - 1;
        float fx = (tesX - gx * (float) LandRecord.CELL_SIZE) / step;
        float fy = (tesY - gy * (float) LandRecord.CELL_SIZE) / step;
        int x0 = Math.max(0, Math.min(last - 1, (int) Math.floor(fx)));
        int y0 = Math.max(0, Math.min(last - 1, (int) Math.floor(fy)));
        float tx = Math.max(0f, Math.min(1f, fx - x0));
        float ty = Math.max(0f, Math.min(1f, fy - y0));
        float h00 = land.height(x0, y0);
        float h10 = land.height(x0 + 1, y0);
        float h01 = land.height(x0, y0 + 1);
        float h11 = land.height(x0 + 1, y0 + 1);
        float top = h00 + (h10 - h00) * tx;
        float bottom = h01 + (h11 - h01) * tx;
        return top + (bottom - top) * ty;
    }

    static float sampleHeight(LandRecord land, Map<Long, LandRecord> byGrid, int x, int y) {
        int last = LandRecord.SIZE - 1;
        int cellX = Math.floorDiv(x, last);
        int cellY = Math.floorDiv(y, last);
        LandRecord src = land;
        if (cellX != 0 || cellY != 0) {
            src = byGrid == null ? null
                : byGrid.get(gridKey(land.gridX + cellX, land.gridY + cellY));
            if (src == null) {
                int cx = Math.max(0, Math.min(last, x));
                int cy = Math.max(0, Math.min(last, y));
                return land.height(cx, cy);
            }
        }
        return src.height(x - cellX * last, y - cellY * last);
    }

    /** World-space vertex for fine heightfield point (fx, fy); normal gradient spans ±span fine steps. */
    private static void fillLandVert(float[] buf, int vi, LandRecord land, int fx, int fy, int span,
                                     Map<Long, LandRecord> byGrid) {
        int n = LandRecord.SIZE;
        float step = LandRecord.CELL_SIZE / (float) (n - 1);
        int o = vi * MeshGpu.STRIDE_FLOATS;
        buf[o] = land.gridX * (float) LandRecord.CELL_SIZE + fx * step;
        buf[o + 1] = land.gridY * (float) LandRecord.CELL_SIZE + fy * step;
        buf[o + 2] = land.height(fx, fy);
        int x0 = fx - span;
        int x1 = fx + span;
        int y0 = fy - span;
        int y1 = fy + span;
        float dx = sampleHeight(land, byGrid, x1, fy) - sampleHeight(land, byGrid, x0, fy);
        float dy = sampleHeight(land, byGrid, fx, y1) - sampleHeight(land, byGrid, fx, y0);
        float nx = -dx;
        float ny = -dy;
        float nz = step * (x1 - x0);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-5f) {
            nx = 0f;
            ny = 0f;
            nz = 1f;
        } else {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        buf[o + 3] = nx;
        buf[o + 4] = ny;
        buf[o + 5] = nz;
        buf[o + 6] = fx / (float) (n - 1);
        buf[o + 7] = fy / (float) (n - 1);
        buf[o + 8] = 1f;
        buf[o + 9] = 1f;
        buf[o + 10] = 1f;
        buf[o + 11] = 1f;
    }

    static CpuMesh buildCpu(LandRecord land, boolean coarse, int fineEdges,
                            Map<Long, LandRecord> byGrid) {
        return buildCpu(land, coarse ? Tier.COARSE4 : Tier.FINE, fineEdges, byGrid);
    }

    static CpuMesh buildCpu(LandRecord land, Tier tier, int fineEdges,
                            Map<Long, LandRecord> byGrid) {
        if (tier == Tier.COARSE4 || tier == Tier.COARSE8) {
            return buildCoarse(land, tier.stride, fineEdges, borderStrideForTier(tier), byGrid);
        }
        int n = LandRecord.SIZE;
        float[] interleaved = new float[n * n * MeshGpu.STRIDE_FLOATS];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                fillLandVert(interleaved, y * n + x, land, x, y, 1, byGrid);
            }
        }
        int quads = (n - 1) * (n - 1);
        short[] indices = new short[quads * 6];
        int w = 0;
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                int i00 = y * n + x;
                int i10 = i00 + 1;
                int i01 = i00 + n;
                int i11 = i01 + 1;
                indices[w++] = (short) i00;
                indices[w++] = (short) i10;
                indices[w++] = (short) i01;
                indices[w++] = (short) i10;
                indices[w++] = (short) i11;
                indices[w++] = (short) i01;
            }
        }
        return new CpuMesh(interleaved, indices);
    }

    /**
     * Stride-{@code stride} heightfield (batch BD W2: was stride-{@link #COARSE_STRIDE} only).
     * An edge flagged in {@code fineEdges} faces a finer neighbour, so it carries border
     * vertices every {@code borderStride} fine steps (1 = every fine vertex, the v1
     * behaviour) and its quads fan from that border row to the first coarse row; the shared
     * border polyline then matches the neighbour exactly and no crack opens. {@code stride}
     * and {@code borderStride} must divide {@code LandRecord.SIZE - 1} (64). All other edges
     * stay coarse. With {@code stride == COARSE_STRIDE} and {@code borderStride == 1} the
     * output is byte-identical to the pre-BD builder.
     */
    static CpuMesh buildCoarse(LandRecord land, int stride, int fineEdges, int borderStride,
                               Map<Long, LandRecord> byGrid) {
        int n = LandRecord.SIZE;
        int s = stride;
        int b = Math.max(1, borderStride);
        int m = (n - 1) / s + 1;
        int borderPerEdge = (n - 1) / b - (n - 1) / s;
        float[] verts = new float[(m * m + 4 * borderPerEdge) * MeshGpu.STRIDE_FLOATS];
        for (int cy = 0; cy < m; cy++) {
            for (int cx = 0; cx < m; cx++) {
                fillLandVert(verts, cy * m + cx, land, cx * s, cy * s, s, byGrid);
            }
        }
        int next = m * m;
        int[] east = null;
        int[] west = null;
        int[] north = null;
        int[] south = null;
        if ((fineEdges & EDGE_EAST) != 0) {
            east = new int[n];
            for (int fy = 0; fy < n; fy++) {
                if (fy % s == 0) {
                    east[fy] = (fy / s) * m + (m - 1);
                } else if (fy % b == 0) {
                    east[fy] = next;
                    fillLandVert(verts, next++, land, n - 1, fy, b, byGrid);
                }
            }
        }
        if ((fineEdges & EDGE_WEST) != 0) {
            west = new int[n];
            for (int fy = 0; fy < n; fy++) {
                if (fy % s == 0) {
                    west[fy] = (fy / s) * m;
                } else if (fy % b == 0) {
                    west[fy] = next;
                    fillLandVert(verts, next++, land, 0, fy, b, byGrid);
                }
            }
        }
        if ((fineEdges & EDGE_NORTH) != 0) {
            north = new int[n];
            for (int fx = 0; fx < n; fx++) {
                if (fx % s == 0) {
                    north[fx] = (m - 1) * m + fx / s;
                } else if (fx % b == 0) {
                    north[fx] = next;
                    fillLandVert(verts, next++, land, fx, n - 1, b, byGrid);
                }
            }
        }
        if ((fineEdges & EDGE_SOUTH) != 0) {
            south = new int[n];
            for (int fx = 0; fx < n; fx++) {
                if (fx % s == 0) {
                    south[fx] = fx / s;
                } else if (fx % b == 0) {
                    south[fx] = next;
                    fillLandVert(verts, next++, land, fx, 0, b, byGrid);
                }
            }
        }
        verts = Arrays.copyOf(verts, next * MeshGpu.STRIDE_FLOATS);
        // Scratch sized for the worst fan at this stride: (4 + 4*(s-1) - 2) tris per cell.
        // At s=4 this is the old 256*14*3 tmp and 20-int poly exactly (4*s+4 = 20).
        int[] tmp = new int[(m - 1) * (m - 1) * (2 + 4 * (s - 1)) * 3];
        int[] poly = new int[4 * s + 4];
        int w = 0;
        for (int cy = 0; cy < m - 1; cy++) {
            for (int cx = 0; cx < m - 1; cx++) {
                int p = 0;
                poly[p++] = cy * m + cx;
                if (cy == 0 && south != null) {
                    for (int k = b; k < s; k += b) {
                        poly[p++] = south[cx * s + k];
                    }
                }
                poly[p++] = cy * m + cx + 1;
                if (cx == m - 2 && east != null) {
                    for (int k = b; k < s; k += b) {
                        poly[p++] = east[cy * s + k];
                    }
                }
                poly[p++] = (cy + 1) * m + cx + 1;
                if (cy == m - 2 && north != null) {
                    for (int k = b; k < s; k += b) {
                        poly[p++] = north[(cx + 1) * s - k];
                    }
                }
                poly[p++] = (cy + 1) * m + cx;
                if (cx == 0 && west != null) {
                    for (int k = b; k < s; k += b) {
                        poly[p++] = west[(cy + 1) * s - k];
                    }
                }
                for (int k = 1; k + 1 < p; k++) {
                    tmp[w++] = (short) poly[0];
                    tmp[w++] = (short) poly[k];
                    tmp[w++] = (short) poly[k + 1];
                }
            }
        }
        short[] indices = new short[w];
        for (int i = 0; i < w; i++) {
            indices[i] = (short) tmp[i];
        }
        return new CpuMesh(verts, indices);
    }

    private MeshGpu upload(LandRecord land, boolean coarse, int fineEdges,
                           Map<Long, LandRecord> byGrid) {
        return upload(land, coarse ? Tier.COARSE4 : Tier.FINE, fineEdges, byGrid);
    }

    private MeshGpu upload(LandRecord land, Tier tier, int fineEdges,
                           Map<Long, LandRecord> byGrid) {
        CpuMesh cpu = cpuFor(land, tier, fineEdges, byGrid);
        MeshGpu mesh = new MeshGpu(cpu.interleaved, cpu.indices);
        // landCoarse stays true for both coarse tiers so the existing debug
        // filters and tile dump keep their meaning; landTier splits them.
        mesh.landCoarse = tier == Tier.COARSE4 || tier == Tier.COARSE8;
        mesh.landTier = tier == null ? Tier.FINE.ordinal() : tier.ordinal();
        mesh.landTileKey = gridKey(land.gridX, land.gridY);
        mesh.ambient[0] = 0.55f;
        mesh.ambient[1] = 0.58f;
        mesh.ambient[2] = 0.62f;
        mesh.diffuse[0] = 1f;
        mesh.diffuse[1] = 0.98f;
        mesh.diffuse[2] = 0.9f;
        return mesh;
    }

    /** Packed RGBA weights for one merged chunk: layers base..base+3 in low, base+4..base+7 in high. */
    static final class WeightPack {
        final byte[] low;
        final byte[] high;

        WeightPack(byte[] low, byte[] high) {
            this.low = low;
            this.high = high;
        }
    }

    static WeightPack packWeights(List<String> samples, List<String> layers, int base) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < layers.size(); i++) {
            index.put(layers.get(i), i);
        }
        int texels = BLENDMAP_IMAGE_SIZE * BLENDMAP_IMAGE_SIZE;
        byte[] low = new byte[texels * 4];
        byte[] high = new byte[texels * 4];
        for (int t = 0; t < samples.size(); t++) {
            Integer layer = index.get(samples.get(t));
            if (layer == null) {
                continue;
            }
            int local = layer - base;
            if (local < 0 || local >= MERGE_CHUNK) {
                continue;
            }
            byte[] dst = local < 4 ? low : high;
            dst[t * 4 + (local & 3)] = (byte) 255;
        }
        return new WeightPack(low, high);
    }

    private int uploadBlend(byte[] data, int internalFormat, int format) {
        int id = Gdx.gl.glGenTexture();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, id);
        // Filter and max level before the pixels. The default min filter wants
        // mipmaps; with only this one level the first draw samples white, every
        // land layer adds, and the new cell flashes.
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_BASE_LEVEL, 0);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
        java.nio.IntBuffer align = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGetIntegerv(GL20.GL_UNPACK_ALIGNMENT, align);
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
        ByteBuffer px = BufferUtils.newByteBuffer(data.length);
        px.put(data).flip();
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, internalFormat, BLENDMAP_IMAGE_SIZE, BLENDMAP_IMAGE_SIZE, 0,
            format, GL20.GL_UNSIGNED_BYTE, px);
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, align.get(0));
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
        blendIds.add(id);
        return id;
    }

    private int bind(String vfs) {
        int tex = GpuCache.texture(vfs);
        return tex != 0 ? tex : GpuCache.whiteId();
    }
}
