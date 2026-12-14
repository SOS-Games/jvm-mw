# Phase 67 — Object paging: merged far statics per tile

Status: SHIPPED. Distant-land step 5 from [distant-land.md](../distant-land.md), after far statics shipped in [phase 66](phase66-far-statics.md). User confirmed in-game at 40960: far trees and rocks populate the rings as in phase 66, total draws 4037 at a high viewpoint in cell (1,-7) during a walk swap (phase 66 same setting: 14149). The user also reports a pre-existing blue highlight flash on terrain during chunk loading (with `glError=1282` in that dump), which clears after a few seconds and predates this slice; recorded here, not addressed here.

## Why

Phase 66 populated the far rings, and the in-game numbers showed the known cost: at 40960 from a high viewpoint, `draws=14149` (alpha 10894, opaque 3198), `fps=18.2`. Each far STAT is still drawn mesh-part by mesh-part like a near object. This slice merges the kept far placements of each tile into a few batched meshes grouped by material, cutting those thousands of draws to a handful per tile. It is the efficiency step the session goal asks for, applied to the objects phase 66 added. Land draws were already merged in phase 65 (`draws.terrain=56` in the same dump), so objects are now the whole problem.

## Design

### Retention first (`MeshGpu`)

Merging needs template vertex data on the CPU. Today `MeshGpu` uploads the arrays and drops them (only a direct scratch buffer copy remains). Add two retained references set from the constructor arguments — `float[] verts`, `short[] indices`, no copy. Templates are interned and shared, and land meshes already share their CPU arrays through the `LandMesh` cache, so retention costs references, not copies, for existing code. The retained template data is the new memory: one copy of every built template's vertices for the session. That is the deliberate trade for mergeability; note the size in the implementation record if it can be measured cheaply.

### Chunk = one far tile

- During the ref step, far placements are no longer instanced as nodes. `placeFarStat` keeps today's guards, `waitForMesh`, model resolution, and size cull, but a kept placement is recorded instead of parented: template path, ref transform (`EsmTransforms` matrix), scale.
- Ref ranges are contiguous per tile (phase 66), so placements collect per tile in order. When the ref index leaves a far tile's range (or placement ends), that tile's chunk is built:
  - Walk each kept placement's template tree (`GpuCache.meshTemplate` clone), accumulating node matrices: placement transform × template node locals.
  - Transform every vertex position by the accumulated matrix; normals by the upper 3×3 (the shader normalizes them, so uniform-scale-only care is unnecessary; Morrowind placements are uniform-scale anyway).
  - Group transformed geometry by **material signature**: base/dark/detail/glow texture ids and wraps, use-dark/detail/glow flags, alpha-test flag and ref, alpha-blend flag and blend factors, color mode, uv scale, cull face, depth func. Everything on `MeshGpu` that the draw binds per mesh is part of the signature. Groups never mix signatures.
  - Emit one `MeshGpu` per signature group, split so no chunk exceeds 65,000 vertices (the draw uses unsigned-short indices). The merged mesh copies the signature fields from its template source mesh.
  - Parent the chunk meshes under the far tile node, exactly where the individual instances hung before. Chunk bounds come from the merged localMin/localMax `MeshGpu` already computes.
- Build runs on the main thread inside the existing placement step budget: a tile's chunk builds when its ref range completes, then the budget check runs before the next tile. Load traces (`load.place`) will show the cost; if one tile's merge is slow, that is recorded, not hidden.

### Ownership and transfers

- Merged chunk `MeshGpu`s are per-load objects. The builder tracks them in a list disposed in `CellSceneBuilder.dispose()` (next to `landMesh.dispose()`).
- Far chunks are never transferred at walk swaps: land-only transfers move the land node only (phase 60–63 behavior), far chunks die with the old builder and are rebuilt by the new one — the same lifecycle far statics have today. Active tiles are never paged in this slice, so double-drawing cannot occur: a ref belongs to one tile, and paging owns far tiles only (the work order's sync rule, satisfied by construction like phase 66).
- Take/disable/blacklist: far statics remain non-interactive visuals with no registry entries, so there is nothing to blacklist yet. When ACTI/DOOR paging arrives later, that is where take handling belongs.

### What stays individual

- A placement whose template fails to build counts as `skippedNif` exactly as today.
- Animated far statics (banners and the like) bake to their template rest pose. At far distances this is the standard paging trade (OpenMW bakes too); if a specific asset looks wrong frozen, that is a per-asset follow-up, not a slice blocker. Recorded here so it is a decision, not a surprise.
- `ACTI` and `DOOR` remain unplaced on far tiles this slice. The filter stays STAT-only until their registries are safe to bypass.

## Expected effect (to verify against Dump)

- At 40960 from a high viewpoint (phase 66: `draws=14149`, `fps=18.2`): far statics collapse from thousands of per-part draws to roughly one draw per signature group per visible far tile. Total draws should return near the phase 65 level (3835 at the same setting/viewpoint class) plus a few hundred chunk draws.
- `tris` counted should stay similar on the object side (same triangles, submitted once per chunk instead of once per instance — counted tris drop where instances shared templates, which is the saving itself).
- `farStat=placed/culled` unchanged: same placements kept and culled, now baked instead of instanced. Add `farChunks=` (merged mesh count) to the builder log line so Dump shows both.

## Tests

Headless, before any in-game claim:

1. Unit test for the merge math on synthetic template data: two placements of one triangle template at known transforms produce one merged mesh with expected vertex positions, normal rotation, and index offsets; signature grouping keeps different materials apart; the 65,000-vertex split produces two meshes with rebased indices.
2. Retention check: a `MeshGpu` built from arrays exposes them unchanged (same references).
3. Existing probe counts still hold (far refs, STAT candidates); `:core:test` and `:lwjgl3:compileJava` pass.

## In-game test (user runs it; F3 dump is the confirmation signal)

Pass conditions:

1. At 40960 from the same high viewpoint class as the phase 66 dump: far rings still populated (vegetation, rocks, buildings in the same places), `draws` down by thousands versus 14149, `glError=0`. Frame rate recorded; anything near the phase 65 level (≈38 fps at its viewpoint) is a pass, the exact number depends on viewpoint.
2. No double objects at the active/far border (walk it), no missing far objects versus phase 66, no frozen-animation oddities worth reporting beyond the known rest-pose bake.
3. Default 7168: first-ring statics present, frame rate unharmed versus phase 66 default expectations; `farChunks=` in the log line matches grouped expectations (≤ placements, ≥ tiles with placements).
4. Walking across tiles for a few swaps: no lingering chunks from the previous center (disposal works), no crash, no leak-shaped slowdown in `load.place` beyond the recorded merge cost.

Fail conditions: missing/duplicated far objects, wrong materials on merged chunks (wrong textures or alpha behavior on trees/rocks), crash or `glError≠0`, or draws not dropping materially.

## Out of scope

- Multi-tile chunks and distance-tiered chunk sizes (OpenMW quadtree). Per-tile chunks first; revisit only if Dump says chunk count still dominates.
- Paging inside the active grid (later knob, per work order).
- ACTI/DOOR far placement and take/blacklist handling.
- Composite far land textures (step 6) and raising the far cap (phase 64 decision stands; revisit with measurements after this slice).

## Landing checklist (when implemented)

- [x] `MeshGpu` retains verts/indices; templates unchanged otherwise.
- [x] Per-tile far chunk merge with signature grouping and 65k split; builder ownership/disposal.
- [x] Unit tests for merge math and split (grouping exercised end-to-end by the shot run below; no GL in unit tests).
- [x] `:core:test` and `:lwjgl3:compileJava` pass.
- [x] [distant-land.md](../distant-land.md) step 5 checked off with draw counts.
- [x] Committed and pushed after the user confirmed in-game from an F3 dump at 40960.

## Implementation record (headless + shot-run verified)

- Self-exiting shot run at 40960 (`shot -11056 -72286 8500 180 -10 3`): `farStat=3072/6147`, `farChunks=1198`, `nifFail=0`, `glError=0`. Frame snapshot: `draws=3245` total (opaque 1098, alpha 2083, terrain 63) versus the phase 66 in-game dump at the same setting: `draws=14149`, `fps=18.2`. This run measured `fps=33.2` over a short 3-second wait. Load cost unchanged (`load.place=383` vs 372 in phase 66).
- The template root transform is skipped during merge (the instance path overwrites it with the placement), and `skipMeshes` subtrees are not baked. Normals use the upper 3×3 of the accumulated matrix.
- Still pending: the user's visual check that merged materials and population match phase 66 in-game.
