# Phase 63 — Coarser far land (vertex LOD)

Status: SHIPPED. Written from the work order in [distant-land.md](../distant-land.md) step 3, after phases 60–62 shipped. User confirmed in-game from a high viewpoint at the square ring (40960 setting): `landTiles=121`, `tris=1474031` (phase 62 raised: 2976710), `ms.terrain=3.5` (was 4.9), `fps=43.3` (was 37.5), `glError=0`.

## Why

Phase 62 made the far ring a setting (`jvmmw.debug.exteriorViewDistance`, default 7168, clamp [4096, 163840]). At the raised value 40960 the F3 dump showed the cost is the far tiles themselves, drawn at full resolution:

- Default 7168: `landTiles=49`, `tris=1459782`, `draws.terrain=162`, `ms.terrain=3.1` at a high viewpoint.
- Raised 40960: `landTiles=121`, `tris=2976710`, `draws.terrain=344`, `ms.terrain=4.9`.

Every far tile is a full 65×65 heightfield (4096 quads, 8192 tris) drawn once per blend layer. The far tiles are many cells away, where sub-cell detail is invisible. Drawing them at a coarser stride cuts their triangle count by 16× with no change near the player.

## What OpenMW does (verified in the local tree)

Read at `openmw/components/terrain/quadtreeworld.cpp` and `openmw/files/settings-default.cfg`:

- Vertex detail is distance-based. `getVertexLod` (line 314) computes a level from the node's native level, shifted by the `vertex lod mod` setting (default 0; each step of the mod doubles or halves vertex count, per the cfg comment at line 88).
- The `lod factor` setting default is 1.0 (cfg line 86) and scales the distance thresholds in `convertDistanceToLodLevel` (line 83): level = log2(distance / (cellSize × minSize × factor)).
- Neighbouring chunks at different LODs are stitched in the index buffer. `getLodFlags` (line 337) packs, per edge, how much coarser each neighbour is, and the chunk builder inserts degenerate triangles so the border stays closed. Our viewer has no quadtree, so this spec replaces that mechanism with a per-edge border strip (see Seams).

No claim here comes from another model's summary except the file names above, which were confirmed by listing the tree.

## Design

Rings are measured by Chebyshev distance from the active grid. The active grid radius is 2 (5×5). One coarser level only for this slice:

| Ring (Chebyshev) | Stride | Vertices | Tris per tile |
| --- | --- | --- | --- |
| ≤ active+1 (first far ring) | 1 (full, as today) | 65×65 | 8192 |
| ≥ active+2 (outer far rings) | 4 | 17×17 (+ border strips) | 512 |

Stride 4 divides 64, so coarse border vertices land exactly on full-resolution vertices. One level only: a second coarser tier (stride 8, 9×9) is a later slice if Dump says the outer rings still cost. Multi-tier borders would multiply the seam cases for little gain now.

### Raising the far cap

Phase 62 capped the far radius at active+4, because full-resolution tiles at that count were already expensive. Coarse tiles make more rings affordable, so global claim 1 of this spec: raise the cap in `EsmFile` from active+4 to **active+8**. The formula from phase 62 is unchanged (`farRadius = ceil(viewDistance / 8192)`, clamped to [active+1, active+8]):

- Default 7168: farRadius 3, 49 tiles, **no coarse tiles at all** — the default look and cost are byte-identical to phase 62.
- 40960: farRadius 5, 121 tiles (49 full + 72 coarse).
- 163840 (max): farRadius capped at 10. Sea cells have no LAND record and get no far tile, so the tile total is data-dependent: 338 tiles (49 full + 289 coarse) around Seyda Neen, not the full 441 square.

Water extent grows with the same formula phase 62 used (water texture pixels per unit are already tiny at the current extent; extending the plane to match the new cap is a constant change in `WaterMesh`, to confirm at implement time).

## Changes by file

### `render/LandMesh.java`

- `buildCpu(land)` gains a stride parameter. Stride 1 is today's code path unchanged. Stride 4 samples heights at indices 0,4,…,64; the normal gradient uses ±stride neighbours (`x0 = max(0, x-stride)` etc.) and world step `128 × stride`. UVs stay `x/64` in fine-grid units, so layer textures and blend maps are unaffected — blending is per-fragment and does not care about vertex density.
- Coarse edge strips (see Seams): extra border vertices along each fine-facing edge, triangulated as a fan strip between the 65-vertex fine edge and the 17-vertex coarse row.
- The static CPU cache key gains the stride class: `gridKey` plus a coarse bit. `prepare(land, coarse)` and `ready(land, coarse)` take the class; `attach` takes it and passes it to `upload`. Cache entries for the two classes are independent meshes of the same tile.
- Blend layers are unchanged: every layer of a coarse tile reuses the one coarse geometry, exactly as layers reuse the full geometry today. Blend maps stay 17×17.

### `render/CellSceneBuilder.java` (and its prepare path)

- Tile classification gains a coarse flag: a far tile is coarse when its Chebyshev distance from the center cell is ≥ activeRadius+2.
- The fine-facing edge mask for a coarse tile is computed at build time from the current radius: an edge is fine-facing when the neighbouring tile is full resolution (active grid or first far ring).
- Transfer rule (the phase 60/61 lesson): a kept tile transfers its mesh only when its required stride class is unchanged. A tile whose class changed (coarse→full as the player approaches, or full→coarse receding) is rebuilt fresh; the old mesh is disposed with the old builder at swap, never transferred across classes. This keeps the deferred-commit invariant from phase 60: a failed build cannot leave the live scene with missing land.
- `AssetPrep` calls to `LandMesh.prepare` thread the coarse flag through, so the worker builds the right class before upload.

### `esm/EsmFile.java`

- Far radius clamp upper bound: active+8 (was active+4).

### `render/WaterMesh.java`

- No change needed (confirmed at implement time): `EXTENT` is already 180000, and the far plane at the new cap is (10+1.5)×8192×1.415 ≈ 133000, inside the plane.

### `debug/DebugVars.java`

- No new debug variable. Stride is fixed at 4 for this slice. The existing `exteriorViewDistance` setting drives everything.

## Seams (the load-bearing part)

Two border types exist, and both must stay watertight:

1. **Coarse–coarse** (outer ring against outer ring): both sides sample the same stride-4 vertices along the shared edge, with identical heights from the same heightfield border. Watertight by construction.
2. **Full–coarse** (first far ring against the first coarse ring): the full tile's edge polyline has vertices every 128 units; the coarse tile's edge has them every 512. The coarse edge vertices sit on the full edge line, but between them the coarse triangle cuts across the full edge's intermediate heights, opening a sliver gap that shows sky or water through (the same class of bug as the kit-wall seam noted in the work order).

Fix for type 2, a simplified form of OpenMW's `lodFlags` stitching: a coarse tile whose edge faces a full-resolution neighbour includes **all 65 fine edge vertices** along that edge (real heights, real normals), and fans triangles from that fine border row to the first coarse interior row. The shared border polyline is then identical on both sides — same positions, same heights — so the seam is closed by construction. Only the strip between the border and the first coarse row is fanned; everything inward stays coarse.

Expected worst case per coarse tile on the inner coarse ring: 289 grid vertices + up to 4×48 extra border vertices (corners shared) ≈ 480 vertices, still ~1/8 of a full tile, and only inner-ring tiles pay for strips.

Valleys between coarse vertices can still poke through the coarse surface at grazing angles (a dip sampled away). OpenMW accepts the same artifact with sampled vertex LOD; it reads as distant terrain roughness, not a hole. Not a fail condition for this slice.

## Cost after this change (expectations to check against Dump)

At 40960, from the phase 62 raised dump (121 full tiles, `tris=2976710`, `ms.terrain=4.9`):

- Terrain triangles drop by roughly the coarse share: 72 tiles go from 8192 tris to ~512–900 (strips) per layer. Expected total `tris` ≈ 1.1–1.3M.
- `draws.terrain` is unchanged (coarse tiles still draw once per blend layer). Draw count is the next bottleneck and belongs to the merge-land-draws queue item, not this slice.
- `ms.terrain` should fall toward the default-setting range (~3).
- At the default 7168 nothing changes: no coarse tiles exist, geometry and draws identical to phase 62.

## Tests

Headless, before any in-game claim:

1. Unit test on the coarse builder: vertex positions and heights at stride-4 sample points equal the full builder's at the same fine indices; normals finite; index count = 512 tris + strip tris.
2. Watertight check: for a coarse tile with a fine-facing edge, the border vertex positions/heights exactly equal the full-resolution neighbour edge's vertices (same values, reversed order). This is the seam invariant, tested without GL.
3. Cache test: `prepare`/`ready` keep stride classes separate (a coarse entry does not satisfy a full request and vice versa).
4. `gradle build test` in jvm-mw; `:lwjgl3:compileJava`.
5. Headless `debugCli` exterior dumps at default and at 40960: `landTiles` 49 and 121 as today; `tris` at 40960 in the expected band; `glError=0`.

## In-game test (user runs it; F3 dump is the confirmation signal)

Pass conditions:

1. Default setting (7168): unchanged look, 49 land tiles, fps no worse than the phase 62 default dump (~43 fps at the high viewpoint, ~60 at ground level).
2. Raised 40960: more land visible, `landTiles=121`, `tris` clearly below the phase 62 raised dump (2,976,710), `ms.terrain` improved, `glError=0`.
3. **No seam cracks**: from a high viewpoint, the square ring boundary at the first coarse ring (a square line roughly 3–4 cells out) shows no sky/water slivers along it. Fly along the boundary and look along it, not just across.
4. Walking across the boundary: no cracks, no popping holes, no land tile vanishing. Actors/NPCs near the boundary keep standing on ground.
5. Max setting 163840: land tiles load without crash (338 at Seyda Neen, sea cells excluded), `glError=0`, terrain still renders.
6. Interior cell still works (no land code path touched there).

Fail conditions: any visible crack at the full–coarse border, any tile that disappears or swaps to the wrong detail while walking, `glError≠0`, or default-setting numbers moving at all.

## Out of scope

- Multi-tier LOD (stride 8+) and the OpenMW quadtree itself.
- Merging land draws per tile (separate queue item in next-topics.md).
- Far statics / object paging (work order steps 4–5).
- Fog: the viewer is still Clear-only, so the coarse rings are judged without fog. OpenMW hides distant LOD under its fog start; here the seams must be clean on their own.
- Raising the active grid. The 5×5 stays.

## Landing checklist (when implemented)

- [x] `LandMesh` stride build + border strips + classed cache keys.
- [x] `CellSceneBuilder` coarse classification, edge masks, stride-change rebuild rule.
- [x] `EsmFile` cap active+8; `WaterMesh` extent confirmed already sufficient.
- [x] Unit tests (sampled heights, watertight border, cache classes).
- [x] Headless classification counts verified against real ESM data (temporary probe test, removed after passing).
- [x] `distant-land.md` step 3 checked off; phase doc status flipped to shipped.
- [x] Committed and pushed after the user confirmed in-game from an F3 dump at the square ring.

## Implementation record (headless-verified)

- Unit tests in `LandMeshCoarseTest`: full build unchanged (65×65, 24576 indices); coarse samples equal full heights/positions at all 289 stride points; the fine east border of a coarse tile matches a full tile's east edge vertex-for-vertex (heights keyed by fine y); cache classes stay separate; every coarse triangle faces up (fan crosses ≥ 0 in XY).
- Real-data probe at Seyda Neen (-2,-9): default 7168 → 49 tiles, 0 coarse. Raised 40960 → 121 tiles, 72 coarse, 28 tiles carrying a stitch edge (the straight-side cheb-4 ring, 7 per side). Max 163840 → 338 tiles, 289 coarse. All 110 shared east borders in the raised load have identical heights on both records, which is what makes the stitch exact.
- Corner tiles at cheb radius+2 on the diagonal have all neighbours coarse, so they correctly carry no stitch edge; the full–coarse seam only exists along the straight sides.
- `:core:test` and `:lwjgl3:compileJava` pass.
