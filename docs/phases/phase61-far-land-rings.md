# Phase 61: Far land rings

Step 1 from [distant-land.md](../distant-land.md). The viewer draws full-detail land for the active 5x5 minus corners and nothing past it. This slice adds one land-only ring beyond the active grid, same 65x65 decode as Town. Ground then continues to the horizon of the 7x7; there are still no far refs, far collision, or far navmesh.

## Goal

From Census `DODT` and the coast, terrain visibly continues past the active grid instead of ending at its edge. Walking recenters the active grid only; far tiles ride the same keep/drop machinery as active tiles, with land as the only thing that ever transfers for them (below).

## In scope

- `EsmFile.LoadedCell` tiles gain a `far` flag. `loadExterior` builds the active 5x5-minus-corners as today, plus every other cell of the 7x7 square as a far tile: `LAND` record only (already parsed into `landByGrid` during the plugin scan), no refs, no pathgrid. A ring cell with no `LAND` record gets no tile; the water plane covers the hole. Interior loads are untouched.
- Builder treats far tiles as land-only tile subtrees:
  - Land attaches under the far tile node exactly like active land. No refs are placed there (the tile carry no refs), so no actors, doors, lights, items, or takeables exist on far cells.
  - Far tiles never enter collision order (`buildColOrder` skips them), never bake recast tris, and never count as ready-walkable. `beyondViewDistance` already exempts terrain-pass meshes, so far land draws past 7168 as long as the far plane allows.
- Three transfer classes on a walk recenter, by old/new tile kind:
  - **Active to active** (today's kept set): full subtree, registries, actors, lights, Bullet bodies, recast chunks transfer as in phase 60.
  - **Far to far**: the land node alone moves to the new far tile node. Land mesh and blend texture ownership moves with it (`LandMesh.takeTilesFrom` by grid key, as today).
  - **Active to far**: only the land node moves. Ref subtrees, actors, and registrations die with the old builder, and the tile's Bullet bodies and ready marks are removed like any leaving active tile.
  - **Far to active**: only the land node moves in. Refs, actors, lights, and Bullet bodies are built fresh on top of it during the entering-strip build; the land itself is not rebuilt or re-uploaded.
  - Body removal and recast retention keep using the active-kept set from phase 60. Land ownership uses the wider land-kept set (any tile that had land before and has land now). The builder carries both sets.
- Exterior camera far plane grows from 40000 to 60000 in the two places that set it. Fog is unchanged in this slice: the view-distance cull stays 7168 for non-terrain meshes, and far land fades with whatever fog the weather already sets. Making view distance a setting is step 2.
- The water plane needs no work: it follows the camera at 80000 extent, already wider than the 7x7 ring.
- Swap log keeps the phase split and adds far counts (`landKeptTiles`, `farTiles`) so Dump and the console log show ring size and reuse.

## Out of scope

- Fog settings, view-distance setting, distant fog (step 2)
- Coarser far geometry, LOD, object paging, composite maps, statics on far cells (steps 3-6)
- Far collision, far navmesh, actors or refs on far cells
- Bigger active grid

## Pass / fail

Town spawn, `n=60`, then the same after walking north across two boundaries:

- `glError=0`. From Census `DODT` looking inland and along the coast, ground continues past the active grid to the 7x7 edge. No seam, cliff, or water hole at the active/far border, including at the four active corners, which far tiles now fill.
- F3 `draws.terrain` and `ms.terrain` rise by the ring's share (28 far tiles at most, fewer where `LAND` is missing) with no other count moving out of family: bodies stay area-normal and do not grow per swap, `nav` source and counts stay as before.
- Walking into a former far tile: everything active appears (refs, actors, doors with `E`, collision you can stand on). Walking back out: the tile becomes land-only again with no leftover actors, bodies, or lights, and its land continues seamlessly.
- Harbor reflection and refraction still work with far land in the reflection pass; underwater still reads as before.
- Interior loads unchanged (no far tiles, no far plane change inside).

## Other-LLM claims

None.
