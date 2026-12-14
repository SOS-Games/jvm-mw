# Map

Local and world maps with fog of war over explored ground.
Breakdown of the **Map** row in [big-topics.md](big-topics.md).
The window follows
[ui framework](ui-framework.md); fast travel rides this record
later and keeps its own row.

## Where things stand

- No map exists and nothing records explored ground. The game
  knows loaded cells for rendering, but that set is a cache of
  loader state, not a visited record, and it is forgotten on swap.
- Terrain heights exist per loaded tile in `LandRecord`, ready to
  shade relief. Nothing rasterizes them outside the 3D view.
- F3 prints cell keys and navmesh tiles. That text is currently
  the only geography a dump can show.

## Design

- **Explored is a record, not a cache.** Two sets per session:
  whole cells visited, and nothing finer in v1. Entering a cell
  (the same moment loading marks it walked-in) adds it. The record
  survives cell swaps and joins saved state when saves land.
- **The world map draws cell relief.** Each explored cell renders
  its heightfield as shaded pixels from data already parsed, on
  load or when first explored, then cached as an image. Unexplored
  cells stay blank. Markers for the player and placed doors appear
  as dots, positions read from the same snapshots the UI framework
  uses.
- **The local map draws the current grid.** The loaded 5 by 5 area
  at finer detail, same relief source, current position centered.
  Interiors show their own floor outline only when the loaded cell
  carries one; otherwise blank with the position dot.
- **Fast travel reads, never writes.** This spec exposes explored
  cells and markers; the fast travel row decides travel rules on
  top. Unexplored cells are never travel targets by construction.

## Slices

1. The explored-cells record with the visited hook, and a headless
   dump command printing it. No window yet.
2. World map rendering from `LandRecord` heights with the player
   marker, on the UI framework.
3. Local map detail and interior handling, then marker hooks for
   fast travel and journal locations.

## Controls and readouts

- `jvmmw.debug.mapExplore=<gridX>,<gridY>` marks one cell explored
  for screenshot testing without walking there.
- F3 gains `seen=<explored count>` beside the cell readout, so a
  dump proves the record moved.
- Rasterizing a newly explored cell charges the load budget, not
  the render frame; the map never hitches a frame to draw itself.

## Checks before calling it done

- Unit tests: visited hook adds exactly the entered cell, record
  survives swap simulation, unexplored stays blank in raster.
- In game: walk two cells and see both drawn with relief, the
  border cell stays blank until entered, interior map shows the
  player dot.
- No per-frame allocation while the map is open; images cache per
  cell and free with the session.

## Non-goals

Minimap or compass (HUD row owns any later addition), cloud reveal
spells, marker custom labels, and travel rules themselves. This
spec owns remembering and drawing ground, not moving the player.
