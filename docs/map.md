# Map

Local and world maps with fog of war over explored ground.
Breakdown of the **Map** row in [big-topics.md](big-topics.md).
The window follows
[ui framework](ui-framework.md); fast travel rides this record
later and keeps its own row.

OpenMW parity ledger:
[apps_openmw_mwgui_mapwindow.cpp.md](parity/apps_openmw_mwgui_mapwindow.cpp.md).

## Where things stand

Both maps work (map completion slice, Dec 2026):

- The local map shows a real picture per cell segment: shaded
  terrain plus building and rock shapes, with fog of war that
  clears around you as you walk. Interiors draw their own floor
  plan, rotated to the north marker. Doors show as small marks.
- The world map shows the whole island in terrain colors from
  the LAND records. Cells you have entered are stamped over it
  with their local picture; everywhere else stays dim. Named
  places you found and your own notes appear as marks.
- Explored cells, fog, and notes save with the game (save format
  v15) and come back on load. A new character starts blank.
- You can drag to pan and, when zooming is on in settings, use
  the mouse wheel. Zooming out past the local fit switches to
  the world map, and zooming in past the world maximum switches
  back, like OpenMW.
- Double-click empty ground to add a note, or an existing note
  to edit or delete it.

Still missing: the marks that appear while a detect spell runs
(needs the detect-effect target lists), and the mark-position
dot (needs Mark/recall state).

## Design notes

- **Explored is a record, not a cache.** Entering an exterior
  cell records it and stamps its picture into the world map.
  The record survives cell swaps and saves.
- **Fog paints around the player.** A 32 by 32 grid per cell
  segment clears near your position each frame, only in cells
  whose picture exists, matching OpenMW's rule.
- **Pictures come from game data, not a second render pass.**
  Terrain heights and static shapes rasterize on the CPU once
  per cell and cache. The light direction matches OpenMW's map
  light, so slopes shade the same way; buildings are flat grey
  instead of textured (see the ledger DIFFERS row).
- **Fast travel reads, never writes.** This record exposes
  explored cells and markers; the fast travel row decides
  travel rules on top.

## Controls and readouts

- `engine map.info` in the debug console prints explored and
  fog counts as JSON for comparing state in game.
- F3 `glError=0` remains the graphics sanity readout beside the
  map; a broken map picture usually shows up there first.

## Checks before calling it done

- Unit tests cover fog painting, interior transforms, the
  world picture builder, the raster shading, and the save
  round trip, plus a guarded test over the real ESM.
- In game: walk into a new cell and see it revealed on both
  maps; Seyda Neen frame rate holds near 60 with no new errors
  on F3; an interior cell draws its floor plan; notes add,
  edit, delete, and survive a save reload.
