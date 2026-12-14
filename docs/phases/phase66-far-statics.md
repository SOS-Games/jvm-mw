# Phase 66 — Far statics on far cells

Status: SHIPPED. Distant-land step 4 from [distant-land.md](../distant-land.md), after steps 1–3 shipped (phases 61–63) and land draws were merged (phase 65). User confirmed in-game at 40960 from a high viewpoint: vegetation and rocks populate the far rings, `glError=0`, `landTiles=121`. It lags as expected at that setting: `fps=18.2`, `draws=14149` (alpha 10894, opaque 3198) — step 5 paging is the fix.

## Why

Far rings today are land only. From any raised viewpoint the world ends in empty ground: no towers, shacks, ruins, or standing stones beyond the active grid. Phase 63 made the far land cheap and phase 65 made it one draw per chunk; the missing piece for the rings to look like Vvardenfell is the objects standing on them. This slice places far `STAT` refs with the existing NIF path, still one mesh each. Batched paging (step 5) is the later fix for draw count, and this slice must not foreclose it.

## Current state (verified in code)

- `EsmFile.loadExterior` collects `CELL` records only for the active grid (`readCell`, `takeExterior`). Far cells fall into `harvestRefs`, which keeps moved-reference bookkeeping but discards the cell. Far `GridTile`s therefore carry `refs=0` and no ref data exists for them at build time.
- `CellSceneBuilder.place(ref)` handles every ref type: actors, leveled lists, doors, containers, takeable items, lights, collision registration. Far placement must not reuse it wholesale.
- Walk swaps are safe for this slice by construction: a ref belongs to exactly one tile in a `LoadedCell`, far tiles transfer only their land node (`commitKeptTiles` land-only path matches the `land:` name prefix), and active-to-active kept subtrees move whole. A ref whose tile reclassifies active↔far is rebuilt by the new builder; the old copy dies with the old root. Double-drawing within one load is impossible if far refs are attached to far tiles only.

## Design

### Collect far refs (`EsmFile`)

- `readCell` gains the far radius: exterior cells inside the far square but outside the active grid are collected into a separate far-cells map instead of being harvested and discarded. Interiors and cells beyond the far square are unchanged.
- In the tile assembly loop, a far tile with a collected cell gets the same treatment active tiles get today: `refStart` at the current end of the shared ordered ref list, refs appended, `tile.refs` set. Ref order across the whole load stays the x/y scan order, so `tileParentForRef` range mapping in the builder works unchanged.
- Memory cost is real: at 40960 the load now retains refs for 121 cells instead of 21. Refs are small (id, position, rotation); objects/templates are shared maps already loaded. Record the retained ref count in the headless check.

### Place far statics only (`CellSceneBuilder`)

- In the ref step loop, when the target tile is a far tile, call a restricted `placeFarStat(ref)` instead of `place(ref)`:
  - Skip deleted refs, hidden markers, empty refIds (same guards as `place`).
  - Resolve `cell.objects`; only `STAT` records with a non-empty model proceed. Everything else (actors, `LEVC`, `DOOR`, `ACTI`, `CONT`, lights-only objects) is skipped silently — no log spam per ref.
  - `waitForMesh` / asset-prep behavior identical to `place` (the step loop already retries on `false`).
  - Build with the same `instance(mesh)` + `EsmTransforms.setLocal` as `place`, parented to the far tile node.
  - Register **nothing**: no `CollisionMesh` intern or pending collision, no doors/containers/items registries, no pending lights, no counters beyond a dedicated far-stat counter. The instance is visual only.
- **Size cull.** After building, take the instance bound radius; drop the instance (remove from parent, count as culled) when `radius < 0.01 × distance`, where distance is from the ref position to the center cell's center. 0.01 is OpenMW's object-paging min-size factor from the work order; copy the number. The cull predicate is a small pure static helper so it is unit-testable without GL.
- Builder stats line gains `farStat=` (placed) and `farStatCulled=` counts so the Dump shows the cost split. The existing per-record `byRec` counts stay active-grid only.

### What deliberately does not happen

- No collision, navmesh, actors, lights, or activation on far tiles. Walking into a far tile's area is impossible without it becoming an active tile first, at which point the swap rebuilds it fully.
- No `DOOR`/`ACTI` placement this slice (work order says "maybe"; STAT-only proves the pipeline with the least surface). Doors need their registry to be harmless before they are visual-only.
- No batching. One mesh per STAT, as the work order states for this step.

## Cost expectation (to verify against Dump)

Draw calls will rise, roughly one per placed far STAT instance (statics with multi-part NIFs cost more). At 40960 there are 100 far tiles; even after the size cull the count may run to thousands. That is the known step-4 trade ("Draw count will hurt; (5) is the fix" in the work order). The pass bar for this slice is correctness and look, with the numbers recorded; if the frame rate collapses at 40960, the follow-up is step 5 paging, not abandoning far statics. At the default 7168 setting the first far ring (28 tiles) gains statics too, which is intended: the default view should already show nearby towers on the horizon ring.

## Tests

Headless, before any in-game claim:

1. Temporary probe test (deleted after passing, as in phases 63–64): at 40960, far tiles carry refs (sum of `tile.refs` over far tiles > 0), ref ranges are contiguous and match `center.refs` size, and active-tile ref counts are unchanged from phase 63 (3630 total refs at 40960 before far collection — record the new total). At default 7168 the far ring collects refs as well.
2. Unit test for the size-cull predicate (kept/dropped at the boundary, distance 0 edge).
3. `:core:test` and `:lwjgl3:compileJava` pass.

## In-game test (user runs it; F3 dump is the confirmation signal)

Pass conditions:

1. At 40960 from a high viewpoint: buildings, ruins, and standing stones stand on the far rings; the horizon reads as Vvardenfell, not empty ground. `farStat=` in Dump matches the headless expectation order of magnitude; `glError=0`.
2. No double shacks at the active/far border: walk the boundary; every object appears exactly once, and stepping a tile across the border swaps its far copy for the full active copy with no duplicate and no disappearance.
3. No floating or buried far statics beyond what coarse land already does (statics sit on the full-resolution heightfield data, so they stand correctly even on coarse tiles; a STAT floating over a coarse-terrain cut corner is a fail to report, not to silently accept).
4. Default 7168: first-ring statics visible from high ground, no errors, frame rate in the phase 63/65 range.
5. `E` on a far STAT does nothing harmful (no registry entry); walking into where a far STAT stands only happens after it becomes active, where it behaves normally.

Fail conditions: double-drawn objects at any border, refs from inactive far cells appearing without land, crash or `glError≠0`, statics registered for collision/lights (visible as phantom collisions or wrong light count in Dump), or active-grid content changing in any way.

## Out of scope

- Object paging / batching (step 5), composite maps (step 6).
- `ACTI`/`DOOR` far placement, take/disable/blacklist handling for far objects (needed by step 5, harmless to defer while statics are read-only visuals).
- Raising the far cap (phase 64 decision stands; revisit with measurements once paging lands).

## Landing checklist (when implemented)

- [x] `EsmFile` collects far-cell refs into far tiles; active collection unchanged.
- [x] `CellSceneBuilder.placeFarStat` restricted path + size cull + Dump counters.
- [x] Headless probe counts recorded (far refs retained, ranges contiguous); cull predicate unit test.
- [x] `:core:test` and `:lwjgl3:compileJava` pass.
- [x] [distant-land.md](../distant-land.md) step 4 checked off with the farStat numbers.
- [x] Committed and pushed after the user confirmed in-game from an F3 dump at 40960.

## Implementation record (headless-verified)

- Probe at Seyda Neen (-2,-9): default 7168 → 49 tiles, 6802 total refs (3630 active, unchanged from phase 63, plus 3172 far, of which 2506 are STAT). Raised 40960 → 121 tiles, 15638 refs (3630 active + 12008 far, 9221 STAT). Tile ref ranges sum exactly to the shared ref list size at both settings.
- The STAT counts are pre-cull candidates. The 0.01 size cull (bound radius from template local boxes × ref scale, distance from center-cell center) drops small far objects at placement; the kept/culled split shows in Dump as `farStat=placed/culled`.
- No other code was deleted or changed in behavior: active placement, collision, registries, and land paths are untouched. Far statics register nothing.
- Diff review found two flat ref-list consumers that must stay active-only: the spawn teleport-door search (`JvmMwApp.findTeleportDoor`) and the actor describe helper (`NpcMannequin.countAllowed`). Both now filter through `LoadedCell.refActiveMask()` (interiors, which have no tiles, count every ref active). The size estimate also accumulates child-node translations so spread-out multi-part statics are not under-measured.
- Headless `debugCli exterior -2 -9` at 40960 loads cleanly with far collection on: `doors=238 stat=11897` (2676 active STAT + 9221 far STAT, matching the probe exactly; the CLI tally is diagnostic only, far actors/doors are never placed).
- `:core:test` and `:lwjgl3:compileJava` pass. In-game confirmation still pending: far rings populated, no doubles at borders, `glError=0`, frame rate recorded at default and 40960.
