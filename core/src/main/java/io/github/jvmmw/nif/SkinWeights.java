/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import com.badlogic.gdx.math.Matrix4;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-vertex skin influences extracted from {@link NiSkinData} for GPU
 * skinning: at most four bone influences per vertex, weights renormalized
 * to sum to one. Pure data (no GL), so it is headless-testable.
 *
 * <p>Extraction mirrors {@link Skinning#apply} semantics:
 * <ul>
 *   <li>Bone indices are positions in {@code NiSkinInstance.bones} order
 *       (the same {@code b} loop index {@code apply} uses).</li>
 *   <li>A bone whose record is missing, is not a {@link NiAvObject}, or has
 *       an empty name is skipped entirely — its weights never reach any
 *       vertex, exactly as {@code apply} {@code continue}s past it (its
 *       first {@code missing} branch). Counted in {@link #missingBoneRecords}.
 *       The second {@code apply} missing branch (bone absent from the
 *       per-frame pose map) cannot be decided at extraction time; the
 *       combiner below falls back to the bind pose for such bones.</li>
 *   <li>Weight entries naming a vertex outside {@code [0, vertexCount)} are
 *       skipped silently, as in {@code apply}; counted in
 *       {@link #outOfRangeWeights}.</li>
 *   <li>Duplicate entries for the same bone and vertex are summed first,
 *       matching {@code apply} accumulating both into its vertex matrix.</li>
 *   <li>The skin matrix uses the identity-path rule from {@code apply}
 *       verbatim: {@code data.transform} converted to a matrix, replaced by
 *       identity when the translation is longer than 1 and the geometry path
 *       from the file root cancels to identity.</li>
 * </ul>
 *
 * <p>Vertices with more than four influences keep the four largest weights
 * (ties broken by ascending bone index, so extraction is deterministic) and
 * are renormalized over the kept four; {@link #trimmedVertices} counts them
 * (after any partition palette restriction below).
 * Vertices with four or fewer influences are renormalized over all of them,
 * so when the file weights already sum to 1 — the normal Morrowind case —
 * the result is identical to the CPU blend. A vertex with no usable
 * influence (or whose kept weights sum to zero or less) falls back to bone
 * 0 with weight 1 and is counted in {@link #uninfluencedVertices}; the CPU
 * path instead collapses such vertices to the skin-matrix origin, so this
 * fallback only matters for degenerate skin data.
 *
 * <p>Final per-bone matrices for a shader uniform array are
 * {@code skinT * (boneWorld * invBind)} — see {@link #finalBoneMatrix}.
 *
 * <p>NiSkinPartition is consulted as a bone palette only: when
 * {@code NiSkinData.partition} resolves to a {@link NifFile.SkinPartitionData},
 * an influence survives only if its bone is in the palette of some partition
 * covering the vertex (partitions covering one global vertex union their
 * palettes). Weights still come from {@code NiSkinData} — upstream builds rig
 * influences from {@code data->mBones[i].mWeights} alone
 * (components/nifosg/nifloader.cpp:1613-1625 @ f4bec41) and uses partitions
 * for render connectivity only (:1482-1507), so partition {@code weights}
 * values are never read here; {@code boneIndices}, when present, only
 * resolves which palette bones a partition vertex uses. A vertex whose
 * palette is disjoint from its influences keeps the full set (counted in
 * {@link #partitionFallbackVertices}), matching upstream's
 * partition-blind weights. Without a resolvable partition record, or for
 * vertices no partition covers, extraction is unchanged.
 */
public final class SkinWeights {
    /** Influences kept per vertex: the GPU blends at most this many bones. */
    public static final int MAX_INFLUENCES = 4;

    public final int vertexCount;
    /** Bones in the skin, in {@code NiSkinInstance.bones} order. */
    public final int boneCount;
    /** {@code vertexCount * 4} bone indices as floats (exact for 0..64), GPU-ready. */
    public final float[] boneIndices;
    /** {@code vertexCount * 4} renormalized weights, descending per vertex. */
    public final float[] boneWeights;
    /** Per-bone {@code nameKey()} parallel to skin bone order; null for missing-record bones. */
    public final String[] boneNameKeys;
    /** Bones skipped because the record was missing, not an avatar object, or unnamed. */
    public final int missingBoneRecords;
    /** Weight entries skipped for naming a vertex outside the mesh. */
    public final int outOfRangeWeights;
    /** Vertices that had more than four influences and were trimmed to four. */
    public final int trimmedVertices;
    /** Vertices given the bone-0 fallback (no usable influence). */
    public final int uninfluencedVertices;
    /** Vertices covered by at least one partition palette; 0 without partitions. */
    public final int partitionedVertices;
    /** (Vertex, bone) influences dropped by partition palette restriction. */
    public final int partitionExcludedWeights;
    /** Vertices whose palette was disjoint from their influences (full set kept). */
    public final int partitionFallbackVertices;

    private final Matrix4 skinT;
    private final Matrix4[] inverseBinds;

    private SkinWeights(int vertexCount, int boneCount, float[] boneIndices, float[] boneWeights,
            String[] boneNameKeys, int missingBoneRecords, int outOfRangeWeights,
            int trimmedVertices, int uninfluencedVertices, int partitionedVertices,
            int partitionExcludedWeights, int partitionFallbackVertices,
            Matrix4 skinT, Matrix4[] inverseBinds) {
        this.vertexCount = vertexCount;
        this.boneCount = boneCount;
        this.boneIndices = boneIndices;
        this.boneWeights = boneWeights;
        this.boneNameKeys = boneNameKeys;
        this.missingBoneRecords = missingBoneRecords;
        this.outOfRangeWeights = outOfRangeWeights;
        this.trimmedVertices = trimmedVertices;
        this.uninfluencedVertices = uninfluencedVertices;
        this.partitionedVertices = partitionedVertices;
        this.partitionExcludedWeights = partitionExcludedWeights;
        this.partitionFallbackVertices = partitionFallbackVertices;
        this.skinT = skinT;
        this.inverseBinds = inverseBinds;
    }

    /**
     * Extracts influences for the geometry's skin, resolving the skin
     * instance and data from the file the way {@link Skinning#apply} does.
     * Returns null on the same structural failures {@code apply} reports as
     * negative codes: skin record missing or not a {@link NiSkinInstance},
     * data record missing or not {@link NiSkinData}, or the bone counts of
     * instance and data disagreeing.
     */
    public static SkinWeights extract(NifFile nif, NiTriBasedGeom geom, int vertexCount) {
        if (nif == null || geom == null) {
            return null;
        }
        if (!(nif.get(geom.skin) instanceof NiSkinInstance skin)) {
            return null;
        }
        if (!(nif.get(skin.data) instanceof NiSkinData data)) {
            return null;
        }
        return extractInternal(nif, skin, data, vertexCount, geom);
    }

    /**
     * Extracts influences from an already-resolved skin instance and data.
     * The identity-path skin rule needs the owning geometry, so it is found
     * by scanning the file for the geometry whose skin instance is
     * {@code skin}; when none is found the path counts as non-identity,
     * matching {@code apply} when the geometry is not in the tree. Returns
     * null when either argument is null, {@code vertexCount} is negative, or
     * the bone counts disagree.
     */
    public static SkinWeights extract(NifFile nif, NiSkinInstance skin, NiSkinData data, int vertexCount) {
        if (nif == null || skin == null || data == null) {
            return null;
        }
        NiTriBasedGeom owner = null;
        int skinIndex = -1;
        for (int i = 0; i < nif.records.size(); i++) {
            if (nif.records.get(i) == skin) {
                skinIndex = i;
                break;
            }
        }
        if (skinIndex >= 0) {
            for (NifRecord rec : nif.records) {
                if (rec instanceof NiTriBasedGeom g && g.skin == skinIndex) {
                    owner = g;
                    break;
                }
            }
        }
        return extractInternal(nif, skin, data, vertexCount, owner);
    }

    private static SkinWeights extractInternal(NifFile nif, NiSkinInstance skin, NiSkinData data,
            int vertexCount, NiTriBasedGeom geomForPath) {
        if (vertexCount < 0 || data.bones.size() != skin.bones.size()) {
            return null;
        }
        int boneCount = skin.bones.size();
        String[] nameKeys = new String[boneCount];
        Matrix4[] inverseBinds = new Matrix4[boneCount];
        int missing = 0;
        for (int b = 0; b < boneCount; b++) {
            NifRecord rec = nif.get(skin.bones.get(b));
            NiAvObject av = rec instanceof NiAvObject a ? a : null;
            if (av == null || av.name == null || av.name.isEmpty()) {
                missing++;
            } else {
                nameKeys[b] = av.nameKey();
            }
            Matrix4 inv = new Matrix4();
            data.bones.get(b).transform.toMatrix(inv);
            inverseBinds[b] = inv;
        }

        Matrix4 skinT = new Matrix4();
        data.transform.toMatrix(skinT);
        if (data.transform.translation.len2() > 1f && geomForPath != null
                && Skinning.isGeometryPathIdentity(nif, geomForPath)) {
            skinT.idt();
        }


        List<HashMap<Integer, Float>> perVertex = new ArrayList<>(vertexCount);
        for (int i = 0; i < vertexCount; i++) {
            perVertex.add(null);
        }
        int outOfRange = 0;
        for (int b = 0; b < boneCount; b++) {
            if (nameKeys[b] == null) {
                continue;
            }
            for (NiSkinData.Weight w : data.bones.get(b).weights) {
                if (w.vertex < 0 || w.vertex >= vertexCount) {
                    outOfRange++;
                    continue;
                }
                HashMap<Integer, Float> byBone = perVertex.get(w.vertex);
                if (byBone == null) {
                    byBone = new HashMap<>();
                    perVertex.set(w.vertex, byBone);
                }
                byBone.merge(b, w.weight, Float::sum);
            }
        }

        // Partition palettes restrict (never extend) the influences above.
        // Null when no SkinPartitionData resolves through data.partition:
        // every vertex then keeps the unpartitioned path below unchanged.
        List<Set<Integer>> palettes = null;
        int partitioned = 0;
        if (data.partition >= 0
                && nif.get(data.partition) instanceof NifFile.SkinPartitionData partitions) {
            palettes = partitionPalettes(partitions, vertexCount, boneCount);
            for (Set<Integer> pal : palettes) {
                if (pal != null && !pal.isEmpty()) {
                    partitioned++;
                }
            }
        }
        int partitionExcluded = 0;
        int partitionFallback = 0;

        float[] indices = new float[vertexCount * MAX_INFLUENCES];
        float[] weights = new float[vertexCount * MAX_INFLUENCES];
        int trimmed = 0;
        int uninfluenced = 0;
        for (int v = 0; v < vertexCount; v++) {
            int base = v * MAX_INFLUENCES;
            HashMap<Integer, Float> byBone = perVertex.get(v);
            if (palettes != null && byBone != null && !byBone.isEmpty()) {
                Set<Integer> pal = palettes.get(v);
                if (pal != null && !pal.isEmpty()) {
                    HashMap<Integer, Float> kept = new HashMap<>();
                    for (Map.Entry<Integer, Float> e : byBone.entrySet()) {
                        if (pal.contains(e.getKey())) {
                            kept.put(e.getKey(), e.getValue());
                        }
                    }
                    if (kept.isEmpty()) {
                        partitionFallback++;
                    } else {
                        partitionExcluded += byBone.size() - kept.size();
                        byBone = kept;
                    }
                }
            }
            if (byBone == null || byBone.isEmpty()) {
                indices[base] = 0f;
                weights[base] = 1f;
                uninfluenced++;
                continue;
            }
            List<Map.Entry<Integer, Float>> entries = new ArrayList<>(byBone.entrySet());
            entries.sort((x, y) -> {
                int c = Float.compare(y.getValue(), x.getValue());
                return c != 0 ? c : Integer.compare(x.getKey(), y.getKey());
            });
            if (entries.size() > MAX_INFLUENCES) {
                trimmed++;
            }
            int kept = Math.min(MAX_INFLUENCES, entries.size());
            float sum = 0f;
            for (int s = 0; s < kept; s++) {
                sum += entries.get(s).getValue();
            }
            if (sum > 0f) {
                for (int s = 0; s < kept; s++) {
                    indices[base + s] = entries.get(s).getKey().floatValue();
                    weights[base + s] = entries.get(s).getValue() / sum;
                }
            } else {
                indices[base] = 0f;
                weights[base] = 1f;
                uninfluenced++;
            }
        }
        return new SkinWeights(vertexCount, boneCount, indices, weights, nameKeys,
                missing, outOfRange, trimmed, uninfluenced, partitioned,
                partitionExcluded, partitionFallback, skinT, inverseBinds);
    }

    /**
     * Per-global-vertex bone palettes from every partition: partition-local
     * vertices resolve through {@code vertexMap}; a local vertex uses its
     * {@code boneIndices} slots (indices into the partition's {@code bones})
     * when the array covers them, else the partition's whole {@code bones}
     * list. Entries naming bones outside {@code [0, boneCount)} or vertices
     * outside {@code [0, vertexCount)} are ignored. Slots stay null for
     * uncovered vertices.
     */
    private static List<Set<Integer>> partitionPalettes(NifFile.SkinPartitionData partitions,
            int vertexCount, int boneCount) {
        List<Set<Integer>> allowed = new ArrayList<>(vertexCount);
        for (int i = 0; i < vertexCount; i++) {
            allowed.add(null);
        }
        for (NifFile.SkinPartitionData.Partition part : partitions.partitions) {
            if (part == null || part.vertexMap == null || part.bones == null) {
                continue;
            }
            int bpv = Math.max(0, part.bonesPerVertex);
            for (int pv = 0; pv < part.vertexMap.length; pv++) {
                int g = part.vertexMap[pv] & 0xffff;
                if (g >= vertexCount) {
                    continue;
                }
                Set<Integer> pal = allowed.get(g);
                if (pal == null) {
                    pal = new HashSet<>();
                    allowed.set(g, pal);
                }
                long base = (long) pv * bpv;
                boolean indexed = bpv > 0 && part.boneIndices != null
                        && base + bpv <= part.boneIndices.length;
                if (indexed) {
                    for (int s = 0; s < bpv; s++) {
                        int idx = part.boneIndices[(int) base + s] & 0xff;
                        if (idx < part.bones.length) {
                            int bone = part.bones[idx] & 0xffff;
                            if (bone < boneCount) {
                                pal.add(bone);
                            }
                        }
                    }
                } else {
                    for (short raw : part.bones) {
                        int bone = raw & 0xffff;
                        if (bone < boneCount) {
                            pal.add(bone);
                        }
                    }
                }
            }
        }
        return allowed;
    }

    /** Bone index of one influence slot, in skin bone order. */
    public int boneIndex(int vertex, int slot) {
        if (vertex < 0 || vertex >= vertexCount || slot < 0 || slot >= MAX_INFLUENCES) {
            throw new IndexOutOfBoundsException("vertex " + vertex + " slot " + slot
                    + " of " + vertexCount + "x" + MAX_INFLUENCES);
        }
        return Math.round(boneIndices[vertex * MAX_INFLUENCES + slot]);
    }

    /** Copy of the skin matrix (after the identity-path rule). */
    public Matrix4 skinMatrix() {
        return new Matrix4(skinT);
    }

    /** Copy of one bone's inverse bind matrix, {@code data.bones[bone].transform}. */
    public Matrix4 inverseBind(int bone) {
        checkBone(bone);
        return new Matrix4(inverseBinds[bone]);
    }

    /** Name key for pose lookups, or null when the bone record was missing. */
    public String boneNameKey(int bone) {
        checkBone(bone);
        return boneNameKeys[bone];
    }

    private void checkBone(int bone) {
        if (bone < 0 || bone >= boneCount) {
            throw new IndexOutOfBoundsException("bone " + bone + " of " + boneCount);
        }
    }

    /**
     * Final shader bone matrix for one bone:
     * {@code skinT * (boneWorld * invBind)}. This is the per-bone factor of
     * the CPU blend in {@link Skinning#apply}, which computes
     * {@code skinT * (sum of weight * (boneWorld * invBind))} per vertex;
     * factoring {@code skinT} into each bone is exact because matrix
     * multiplication distributes over the weighted sum. A null
     * {@code boneWorld} (bone absent from this frame's pose) falls back to
     * the bind pose, {@code skinT * invBind}.
     */
    public Matrix4 finalBoneMatrix(int bone, Matrix4 boneWorld, Matrix4 out) {
        return finalBoneMatrix(bone, boneWorld, out, null);
    }

    /**
     * Final bone matrix with per-bone inverse-bind overrides (FP rebase):
     * {@code boneWorld * invBindOverride[bone]}, no skinT/pre. A null
     * override array (or entry) falls back to the standard formula.
     */
    public Matrix4 finalBoneMatrix(int bone, Matrix4 boneWorld, Matrix4 out, Matrix4 pre,
            Matrix4[] invBindOverride) {
        return finalBoneMatrix(bone, boneWorld, out, pre, invBindOverride, null);
    }

    /**
     * With per-bone inverse-bind repairs: {@code skinT * boneWorld * repaired[bone]}
     * (standard formula with the inverse bind replaced). Repairs correct the
     * file inverse binds against the live TP bind; the FP skip-skinT
     * override above takes precedence when both are set.
     */
    public Matrix4 finalBoneMatrix(int bone, Matrix4 boneWorld, Matrix4 out, Matrix4 pre,
            Matrix4[] invBindOverride, Matrix4[] invBindRepair) {
        checkBone(bone);
        Matrix4 ov = invBindOverride != null && bone < invBindOverride.length ? invBindOverride[bone] : null;
        if (ov != null) {
            if (boneWorld != null) {
                out.set(boneWorld).mul(ov);
            } else {
                out.set(ov);
            }
            return out;
        }
        Matrix4 rep = invBindRepair != null && bone < invBindRepair.length ? invBindRepair[bone] : null;
        if (rep != null) {
            out.set(skinT);
            if (boneWorld != null) {
                out.mul(boneWorld);
            }
            out.mul(rep);
            return out;
        }
        return finalBoneMatrix(bone, boneWorld, out, pre);
    }

    /** Final bone matrix with an optional skin-to-skeleton pre-matrix (upstream RigGeometry transform). */
    public Matrix4 finalBoneMatrix(int bone, Matrix4 boneWorld, Matrix4 out, Matrix4 pre) {
        checkBone(bone);
        if (pre != null) {
            out.set(pre).mul(skinT);
        } else {
            out.set(skinT);
        }
        if (boneWorld != null) {
            out.mul(boneWorld);
        }
        out.mul(inverseBinds[bone]);
        return out;
    }

    /**
     * Bakes {@link #finalBoneMatrix} for every bone into {@code outFinal}
     * (sized at least {@link #boneCount}, entries created when null), looking
     * worlds up by {@link #boneNameKey}. Missing-record bones and bones
     * absent from the map bake to the bind pose. Returns how many bones had
     * a world in the map.
     */
    public int bakeFinalBones(Map<String, Matrix4> boneWorldByNameKey, Matrix4[] outFinal) {
        if (outFinal == null || outFinal.length < boneCount) {
            throw new IllegalArgumentException("outFinal needs " + boneCount + " slots");
        }
        int found = 0;
        for (int b = 0; b < boneCount; b++) {
            Matrix4 world = null;
            if (boneNameKeys[b] != null && boneWorldByNameKey != null) {
                world = boneWorldByNameKey.get(boneNameKeys[b]);
            }
            if (outFinal[b] == null) {
                outFinal[b] = new Matrix4();
            }
            finalBoneMatrix(b, world, outFinal[b]);
            if (world != null) {
                found++;
            }
        }
        return found;
    }
}

