package io.github.jvmmw.render;

import io.github.jvmmw.esm.LandRecord;

/**
 * Top-down cell pictures for the local map, rasterized on the CPU
 * from the same data the renderer draws (LAND heights plus static
 * placement triangles in TES space). OpenMW renders the live scene
 * from straight above with one fixed light instead
 * (mwrender/localmap.cpp:707-777 @ f4bec41: ortho camera, ambient
 * 0.3, directional (-0.3,-0.3,0.7)); a software raster over
 * collision triangles gives the same layout and coverage without a
 * second renderer pass. That substitution is the one deliberate
 * DIFFERS of this slice (see docs/parity ledger): structures are
 * flat-shaded grey rather than textured, and meshes whose file is
 * tagged NC (no collision) are absent.
 *
 * Pictures are row-major ARGB, row 0 at the north edge, resolution
 * 256 per 8192-unit segment (settings local map resolution).
 */
public final class MapRaster {
    /** settings-default.cfg:172 @ f4bec41 (local map resolution). */
    public static final int RESOLUTION = 256;

    // Fixed map light direction (localmap.cpp:756 @ f4bec41), normalized.
    private static final float[] LIGHT = normalize(-0.3f, -0.3f, 0.7f);
    private static final float AMBIENT = 0.3f;
    private static final float DIFFUSE = 0.7f;

    private MapRaster() {
    }

    private static float[] normalize(float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / len, y / len, z / len};
    }

    /**
     * Exterior cell picture: hillshaded terrain under the static
     * triangles. {@code tesTris} packs xyz triplets in TES space
     * (z up); null or empty draws terrain only. A null land record
     * leaves the base black, as an unlanded cell would clear.
     */
    public static int[] rasterExteriorCell(int gx, int gy, LandRecord land, float waterLevel,
                                           float[] tesTris) {
        return rasterExteriorCell(gx, gy, land, waterLevel, tesTris, RESOLUTION);
    }

    /** Exterior cell picture at an explicit resolution (settings local map resolution). */
    public static int[] rasterExteriorCell(int gx, int gy, LandRecord land, float waterLevel,
                                           float[] tesTris, int res) {
        res = Math.max(1, res);
        int[] argb = new int[res * res];
        float[] depth = new float[res * res];
        float minX = gx * (float) LandRecord.CELL_SIZE;
        float minY = gy * (float) LandRecord.CELL_SIZE;
        float size = LandRecord.CELL_SIZE;
        java.util.Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        if (land != null) {
            float waterY = waterLevel >= 0f ? waterLevel : 0f;
            for (int py = 0; py < res; py++) {
                float wy = minY + (1f - (py + 0.5f) / res) * size;
                for (int px = 0; px < res; px++) {
                    float wx = minX + (px + 0.5f) / res * size;
                    float h = sampleHeight(land, wx - minX, wy - minY);
                    float[] normal = sampleNormal(land, wx - minX, wy - minY);
                    int idx = py * res + px;
                    depth[idx] = h;
                    argb[idx] = terrainColor(h, waterY, normal);
                }
            }
        } else {
            java.util.Arrays.fill(argb, 0xFF000000);
        }
        rasterTriangles(argb, depth, minX, minY, size, tesTris);
        return argb;
    }

    /**
     * Interior (or arbitrary rect) picture in map space: black
     * clear, then triangles by height. {@code minX/minY/size} are
     * the segment rect in the same space as the triangles (already
     * rotated for interiors).
     */
    public static int[] rasterRect(float minX, float minY, float size, float[] tesTris) {
        return rasterRect(minX, minY, size, tesTris, RESOLUTION);
    }

    /** Rect picture at an explicit resolution (settings local map resolution). */
    public static int[] rasterRect(float minX, float minY, float size, float[] tesTris, int res) {
        res = Math.max(1, res);
        int[] argb = new int[res * res];
        float[] depth = new float[res * res];
        java.util.Arrays.fill(argb, 0xFF000000);
        java.util.Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        rasterTriangles(argb, depth, minX, minY, size, tesTris);
        return argb;
    }

    /** Height at a cell-local position, bilinear over the 65x65 grid. */
    static float sampleHeight(LandRecord land, float localX, float localY) {
        float gx = clamp(localX / LandRecord.CELL_SIZE, 0f, 1f) * (LandRecord.SIZE - 1);
        float gy = clamp(localY / LandRecord.CELL_SIZE, 0f, 1f) * (LandRecord.SIZE - 1);
        int x0 = Math.min((int) gx, LandRecord.SIZE - 2);
        int y0 = Math.min((int) gy, LandRecord.SIZE - 2);
        float fx = gx - x0;
        float fy = gy - y0;
        float h00 = land.height(x0, y0);
        float h10 = land.height(x0 + 1, y0);
        float h01 = land.height(x0, y0 + 1);
        float h11 = land.height(x0 + 1, y0 + 1);
        float top = h00 + (h10 - h00) * fx;
        float bottom = h01 + (h11 - h01) * fx;
        return top + (bottom - top) * fy;
    }

    /** Heightfield normal at a cell-local position (central differences). */
    static float[] sampleNormal(LandRecord land, float localX, float localY) {
        float step = LandRecord.CELL_SIZE / (LandRecord.SIZE - 1f);
        float hL = sampleHeight(land, Math.max(0f, localX - step), localY);
        float hR = sampleHeight(land, Math.min(LandRecord.CELL_SIZE, localX + step), localY);
        float hD = sampleHeight(land, localX, Math.max(0f, localY - step));
        float hU = sampleHeight(land, localX, Math.min(LandRecord.CELL_SIZE, localY + step));
        return normalize(-(hR - hL) / (2f * step), -(hU - hD) / (2f * step), 1f);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Terrain tint by height band under the fixed map light.
     * Bands approximate Morrowind ground cover; only the layout
     * needs to match upstream, not the grass texture.
     */
    static int terrainColor(float height, float waterY, float[] normal) {
        float[] rgb;
        if (height < waterY) {
            float depth = clamp((waterY - height) / 400f, 0f, 1f);
            rgb = lerp(new float[] {0.25f, 0.38f, 0.42f}, new float[] {0.10f, 0.20f, 0.28f}, depth);
        } else {
            float above = height - waterY;
            if (above < 30f) {
                rgb = new float[] {0.72f, 0.65f, 0.48f};
            } else if (above < 150f) {
                rgb = lerp(new float[] {0.72f, 0.65f, 0.48f}, new float[] {0.42f, 0.50f, 0.30f},
                    (above - 30f) / 120f);
            } else if (above < 400f) {
                rgb = lerp(new float[] {0.42f, 0.50f, 0.30f}, new float[] {0.50f, 0.44f, 0.32f},
                    (above - 150f) / 250f);
            } else if (above < 800f) {
                rgb = lerp(new float[] {0.50f, 0.44f, 0.32f}, new float[] {0.52f, 0.50f, 0.47f},
                    (above - 400f) / 400f);
            } else {
                rgb = lerp(new float[] {0.52f, 0.50f, 0.47f}, new float[] {0.82f, 0.82f, 0.80f},
                    clamp((above - 800f) / 800f, 0f, 1f));
            }
        }
        float ndl = Math.max(0f, normal[0] * LIGHT[0] + normal[1] * LIGHT[1] + normal[2] * LIGHT[2]);
        float shade = AMBIENT + DIFFUSE * ndl;
        return pack(rgb[0] * shade, rgb[1] * shade, rgb[2] * shade);
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static int pack(float r, float g, float b) {
        int ri = (int) (clamp(r, 0f, 1f) * 255f);
        int gi = (int) (clamp(g, 0f, 1f) * 255f);
        int bi = (int) (clamp(b, 0f, 1f) * 255f);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }

    /**
     * Software top-down raster: each triangle shades the pixels
     * whose centres it covers, keeping the highest z. Normals face
     * up (both windings draw, as upstream fills FRONT_AND_BACK).
     */
    static void rasterTriangles(int[] argb, float[] depth, float minX, float minY, float size,
                                float[] tesTris) {
        if (tesTris == null || tesTris.length < 9) {
            return;
        }
        int res = (int) Math.sqrt(argb.length);
        for (int t = 0; t + 8 < tesTris.length; t += 9) {
            float x0 = tesTris[t];
            float y0 = tesTris[t + 1];
            float z0 = tesTris[t + 2];
            float x1 = tesTris[t + 3];
            float y1 = tesTris[t + 4];
            float z1 = tesTris[t + 5];
            float x2 = tesTris[t + 6];
            float y2 = tesTris[t + 7];
            float z2 = tesTris[t + 8];
            float denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2);
            if (Math.abs(denom) < 1e-6f) {
                continue;
            }
            float ux = x1 - x0;
            float uy = y1 - y0;
            float uz = z1 - z0;
            float vx = x2 - x0;
            float vy = y2 - y0;
            float vz = z2 - z0;
            float[] normal = normalize(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx);
            if (normal[2] < 0f) {
                normal[0] = -normal[0];
                normal[1] = -normal[1];
                normal[2] = -normal[2];
            }
            float ndl = Math.max(0f, normal[0] * LIGHT[0] + normal[1] * LIGHT[1] + normal[2] * LIGHT[2]);
            float shade = AMBIENT + DIFFUSE * ndl;
            int color = pack(0.70f * shade, 0.66f * shade, 0.59f * shade);

            float loX = Math.min(x0, Math.min(x1, x2));
            float hiX = Math.max(x0, Math.max(x1, x2));
            float loY = Math.min(y0, Math.min(y1, y2));
            float hiY = Math.max(y0, Math.max(y1, y2));
            int px0 = clampPixel((loX - minX) / size * res, res);
            int px1 = clampPixel((hiX - minX) / size * res, res);
            int py1 = clampPixel((1f - (loY - minY) / size) * res, res);
            int py0 = clampPixel((1f - (hiY - minY) / size) * res, res);
            for (int py = py0; py <= py1; py++) {
                float wy = minY + (1f - (py + 0.5f) / res) * size;
                for (int px = px0; px <= px1; px++) {
                    float wx = minX + (px + 0.5f) / res * size;
                    float w0 = ((y1 - y2) * (wx - x2) + (x2 - x1) * (wy - y2)) / denom;
                    float w1 = ((y2 - y0) * (wx - x2) + (x0 - x2) * (wy - y2)) / denom;
                    float w2 = 1f - w0 - w1;
                    if (w0 < 0f || w1 < 0f || w2 < 0f) {
                        continue;
                    }
                    float z = w0 * z0 + w1 * z1 + w2 * z2;
                    int idx = py * res + px;
                    if (z > depth[idx]) {
                        depth[idx] = z;
                        argb[idx] = color;
                    }
                }
            }
        }
    }

    private static int clampPixel(float v, int res) {
        return Math.max(0, Math.min(res - 1, (int) Math.floor(v)));
    }
}
