# Phase 64 — Raise the far tile cap

Status: CLOSED. Follow-up to [phase 63](phase63-coarse-far-land.md). The cap raise was implemented and tested in-game at 163840: 516 land tiles loaded with no errors, but the frame rate fell to 25 fps from a high viewpoint (`ms.terrain=9.9`, terrain draws 1650, plus `ms.rttReflect=15.3` redrawing the land in the water mirror). The user chose to stay at 10 cells, so the cap raise was reverted. Only the water extent change was kept.

## Why

The user asked whether distant chunks can keep growing. Phase 63 made outer tiles cheap (stride 4), but the radius cap is still the binding limit: `EsmFile` clamps the far radius to active+8 (10 cells), while the view-distance setting already allows 20 cells (163840). This phase raises the cap one step and measures what it costs. It is a measurement slice: the point is the F3 numbers at the new maximum, not a promise that the frame rate holds there.

## Change (two constants)

1. `esm/EsmFile.java`: far radius cap `radius + 8` → `radius + 12` (14 cells from the player). The formula is otherwise unchanged: `farRadius = ceil(viewDistance / 8192)` clamped to [active+1, active+12].
2. `render/WaterMesh.java`: `EXTENT` 180000 → 260000, and update its comment. At radius 14 the camera far plane is (14+1.5)×8192×1.415 ≈ 179600, which only just fits the old extent. 260000 gives margin and also covers a future radius-20 cap (far plane ≈ 249000). Texture repeats scale with the extent in `attach`, so texel density is unchanged; the plane is still one draw.

Nothing else moves. The view-distance clamp stays [4096, 163840]. The camera far plane already derives from the loaded tiles, so it grows by itself.

## What changes for the user, by setting

- Default 7168 and raised 40960: nothing. Both settings sit below the old cap, so their tile counts, look, and cost are identical to phase 63.
- Settings above 114688 (14 cells): more land rings appear, up to the new cap. At the maximum 163840 the cap binds at 14 cells.
- Tile totals are data-dependent (sea cells have no LAND record). Phase 63 measured 338 land tiles at the old cap around Seyda Neen. Measured at the new cap: 516 land tiles (49 full + 467 coarse) of the 29×29 square.

## Cost to watch (the point of the slice)

- `draws.terrain` is the expected bottleneck: every tile still draws once per ground texture layer, and tiles fill a square, so draws grow with the square of the radius. Merging land draws is the known fix and stays its own slice ([next-topics.md](../next-topics.md)); this phase only measures how bad it gets.
- `tris` should stay modest: outer tiles are stride 4 since phase 63.
- Load time: more LAND records parse and more coarse meshes build on cell load. Watch `load.land` in the trace.
- Memory: the static CPU mesh cache in `LandMesh` never evicts (pre-existing, unchanged here). At ~600 tiles it holds a few tens of MB of coarse arrays. Note it, do not fix it in this slice.

## Tests

Headless, before any in-game claim:

1. Temporary probe test (deleted after passing, as in phase 63): tile and coarse counts at 163840 around Seyda Neen, recorded in this doc. Counts at 7168 and 40960 must match phase 63 exactly (49 tiles / 0 coarse, 121 tiles / 72 coarse).
2. `:core:test` and `:lwjgl3:compileJava` pass (existing tests cover the builders; this slice changes no geometry code).

## In-game test (user runs it; F3 dump is the confirmation signal)

Pass conditions:

1. At 163840: land fills to the new ring, `landTiles` matches the headless count, `glError=0`, no crash on load or while walking.
2. No visible water-plane edge at the horizon when flying high over the sea (this is what the EXTENT bump buys).
3. No seam cracks at the full/coarse border (unchanged from phase 63, but the border moves relative to the player as the cap grows; recheck once).
4. Default and 40960 dumps unchanged from phase 63 numbers.

Record, do not judge: `fps`, `frameMs`, `ms.terrain`, `draws.terrain`, `tris` at 163840 from a high viewpoint. If draw calls sink the frame rate there, the next slice is merge-land-draws, in that order.

Fail conditions: crash, `glError≠0`, visible water edge, missing land tiles inside the cap, or any change at the default or 40960 settings.

## Out of scope

- Merge land draws (next slice if the numbers call for it).
- Raising the view-distance clamp past 163840.
- A second, coarser stride tier for the outermost rings.
- Eviction for the static CPU mesh cache.

## Landing checklist (when implemented)

- [x] `EsmFile` cap raised to active+12, tested in-game, then reverted to active+8 per the user.
- [x] `WaterMesh` EXTENT 260000 with comment updated (kept).
- [x] Headless counts at 7168 / 40960 / 163840 recorded in this doc (temporary probe, removed after).
- [x] `:core:test` and `:lwjgl3:compileJava` pass.
- [x] [distant-land.md](../distant-land.md) cap text stays at radius+8 (phase 63), which is again the shipped value.
- [x] Committed after the user decided the outcome from the 163840 dump.

## Implementation record (headless-verified, then in-game)

- Real-data probe at Seyda Neen (-2,-9): default 7168 → 49 tiles, 0 coarse (unchanged). Raised 40960 → 121 tiles, 72 coarse (unchanged). Max 163840 at the raised cap → 516 tiles, 467 coarse, farthest tile at Chebyshev 14.
- In-game at 163840 from a high viewpoint: `landTiles=516`, `glError=0`, `fps=25.3`, `ms.terrain=9.9`, `draws.terrain=1650`, `ms.rttReflect=15.3`, `tris=2036595`. The raise works but lags at the maximum setting. At 40960 the same build matched phase 63 exactly (121 tiles, `glError=0`).
- Decision: far cap stays at active+8 (10 cells, phase 63 value). The water extent raise to 260000 is kept; it costs one draw and keeps the horizon covered if the cap is revisited after land draws are merged.
