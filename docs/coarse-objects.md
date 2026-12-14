# Coarse far objects

Full geometry is the biggest remaining triangle source at long view
distances. Far statics already merge into one chunk per tile; this
spec coarsens those chunks the way far terrain coarsens to stride 4.
Breakdown under the distant-land work. Split into a phase before
writing Java, per [big-topics.md](big-topics.md) rule.

## Status

Implemented. Far chunks coarsen in two rings past the near ring
(grid 24, then 48; `jvmmw.debug.farObjectGrid=0` disables). At the
high test view triangles dropped 1.95M to 1.53M with no frame-rate
change there (draw-bound), and the shapes were not noticeable in
game. Remaining tuneables: grid sizes by ring.

## Where things stand

- Far statics (STAT/ACTI/DOOR visuals) bake into merged chunks per
  tile, grouped by material signature, at full geometry
  ([distant-land.md](distant-land.md), phase 67).
- Cull rules already in force: frustum, sub-2px feature cull,
  view-distance cull for non-landmarks, horizon culling behind
  ridges. None of them reduce triangles on chunks that do draw.
- Near and mid-ring objects are untouched by anything here.

## Design

Vertex clustering, applied once at load to each finished far chunk
before its GPU upload:

- **Quantize.** Each vertex snaps to a grid cell of size G world
  units (floor of position over G, per axis). Vertices in the same
  cell merge into one; the survivor keeps that cell's first vertex
  attributes, except normals, which average over the cluster and
  renormalize.
- **Clean up.** Indices remap to survivors. Triangles that collapse
  to a repeated index drop out.
- **Tiers by tile distance.** The grid size comes from the tile's
  Chebyshev distance to the loaded cell center: full geometry for
  the nearest far tiles, a medium grid for the next ring, a coarse
  grid beyond that. Starting points to tune by measurement: off
  within 4 cells, G=24 for ring 5–8, G=48 beyond 8. Tiers are fixed
  at load per tile, so the boundary sits in world space and moves
  only on a cell swap, like the rest of the far content.
- **Scope.** Far static chunks only (`farChunk` meshes). Land, near
  objects, actors, and water never coarsen. Alpha-tested chunk
  groups coarsen too in v1; if leaf cutouts turn ugly in game, they
  keep full geometry as the fallback.

Load-time cost is a hash map per chunk while arrays are already in
hand. Per-frame cost stays zero; the merged arrays get smaller on
both CPU and GPU.

## Controls and readouts

- `jvmmw.debug.farObjectGrid=0` turns coarsening off (full geometry,
  today's behavior). A nonzero value overrides the medium grid size.
- F3 draws and triangles already show the effect; the shot-mode
  numbers at fixed spots are the before/after comparison.
- Optional load trace line per chunk (before/after triangle counts)
  while tuning, following the existing trace style.

## Checks before calling it done

- Unit test on synthetic chunk arrays: duplicate points merge,
  degenerate triangles drop, indices stay in range, normals average
  and normalize, grid 0 is a byte-identical pass-through.
- Shot mode at the usual spots (Seyda Neen spawn high view, the
  hillside cell): triangles and fps with coarsening off versus the
  tiered grids.
- In game: tree and rock silhouettes at mid distance, no chunk
  popping at tier boundaries while flying, leaf cutouts still read
  as leaves, `glError=0` on F3.
- Existing tests green in both repos if engine files move; this work
  is expected to stay inside jvm-mw.

## Non-goals

Imposters or billboards, near-object LOD swaps, terrain changes,
and any runtime (per-frame) geometry work. If clustering proves too
crude on some mesh class, the fallback is finer grids, not a new
system.
