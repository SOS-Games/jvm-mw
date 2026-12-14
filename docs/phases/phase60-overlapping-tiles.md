# Phase 60: Keep overlapping tiles

Prerequisite slice 0 from [distant-land.md](../distant-land.md). Today a walk recenter builds a whole new 5x5-minus-corners grid offscreen (`JvmMwApp.pumpWalkLoad`: parse, `CellSceneBuilder.begin/step`, root swap, old builder disposed), even though 16 of 21 tiles are unchanged. This slice keeps those 16 live and only drops the leaving strip and builds the entering strip.

## Goal

Same viewer, same Town. Crossing a cell boundary no longer rebuilds overlapping tiles: their scene nodes, actors with live poses, lights, and Bullet bodies stay live. Only the delta loads. No visual change.

## In scope

- Per-tile ownership in `CellSceneBuilder`: each `EsmFile.GridTile` gets its own subtree under the cell root, land included. Placement, doors, containers, items, lights, actors, Bullet staging, and recast tris register against their tile, so a tile can be built or dropped on its own.
- Walk recenter becomes incremental on the live builder:
  - Parse still loads the full exterior bundle on the worker (`EsmFile.loadExterior` unchanged). The builder ignores parsed data for kept tiles.
  - Drop leaving tiles (orthogonal move: 5): remove subtree, unregister its doors/containers/items/lights/actors, remove its Bullet bodies, drop its recast tris.
  - Build entering tiles (5): land, refs, lights, actors, Bullet cook, recast tris, through the same stepped budget path the loader uses today.
  - Update center-dependent state: current cell/center grid, water plane bounds, pathgrid/nav debug overlays, `LevelledCreatures` picks for dropped markers forgotten and entering markers rolled.
- Actors in kept tiles are untouched: no `takeWanderFrom` copy on a walk swap, poses and wander continue across the boundary. Actors in dropped tiles are disposed with their tile.
- The HUD walk strip keeps its meaning: progress fills per entering tile, and the swap beat still shows after the last entering tile lands.
- Log line at swap keeps the phase split (`walk.parse` unchanged, `load.place`/`load.cook` only for entering tiles, plus a kept/dropped tile count) so the win is visible in Dump and the console log.

## Out of scope

- Far land rings, viewing distance, distant fog (distant-land steps 1-2)
- ESM parse caching (the worker still scans the whole plugin per recenter)
- Merging land draws, bigger active grid, interior loads (full build as today)
- Teleport loads (full build as today; only walk recenter is incremental)

## Pass / fail

Town, walk across a cell boundary in each direction, `n=60` after the swap settles:

- `glError=0`. No visual change: no missing or doubled tiles, seams closed, water still covers the grid edge.
- Dump `traceLoad walk` shows `load.place` and `load.cook` for the entering strip only, well under a full swap (today roughly place 285-375 ms, cook 187 ms on a full walk load). `walk.parse` may stay similar; that is expected and out of scope.
- An NPC or creature standing in a kept tile keeps its pose and wander across the boundary (no snap back to spawn). One in a dropped tile disappears with its tile and does not error.
- Doors and containers in kept tiles still open with `E`; a took item in a kept tile stays took. Walking the seam never falls through Bullet land or a dropped tile's hull.
- Wander/follow still paths across kept tiles (navmesh db is worldspace-static; recast tris of kept tiles remain baked).

## Other-LLM claims

None.
