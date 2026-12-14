# Phase 68 — Retry the far cap raise with merged draws

Status: SHIPPED (cap kept at radius+12 by user decision from the shot measurements below). Follow-up to [phase 64](phase64-far-cap.md) (cap raise measured laggy, reverted) and [phase 67](phase67-object-paging.md) (far statics merged). The two costs that sank the phase 64 test — per-layer land draws and per-instance far statics — are both merged now. Re-raised the cap one step: at the maximum setting the worst-case high viewpoint measures the same frame rate as the old 10-cell cap (21.3 vs 20.6 fps), so the user chose to keep 14 cells.

## Change

One constant: `EsmFile` far radius cap `radius + 8` → `radius + 12` (14 cells). Nothing else changes. The water extent raise from phase 64 (260000) is already in and covers the radius-14 far plane (≈180000). The view-distance clamp stays [4096, 163840]; at settings above ~106496 the cap binds at 14 cells.

## Measurement plan (shot mode, before any in-game ask)

Shot mode (added with phase 66) makes this measurable without manual flying:

1. Baseline at the current cap: shot at 81920 view distance (10 cells, 338 tiles around Seyda Neen) from the standard high viewpoint, wait 5s.
2. Raised cap: shot at 163840 (14 cells, 516 tiles) from the same viewpoint, wait 5s.
3. Compare `fps`, `frameMs`, `draws`, `draws.terrain`, `ms.terrain`, `ms.rttReflect`, and load traces. Record both in this doc.

Expected shape: terrain draws stay near one per visible tile (phase 65 merge), far chunks near a dozen per visible far tile (phase 67 merge). The open question is whether the sheer visible area from up high still swamps the frame. Ground-level cost is a separate, easier question; the high viewpoint is the worst case and the one phase 64 failed.

## Decision rule

- Keep the raise if the 163840 high-viewpoint shot holds a frame rate the user accepts in-game (their call from the numbers; the phase 64 failure was 25 fps / 39.5 ms with `ms.rttReflect=15.3`).
- Revert to radius+8 if it lags again, exactly as phase 64 did. The doc records either outcome with numbers. No other code rides along.

## Tests

1. Headless probe counts at 163840 already known from phase 64 (516 tiles, 467 coarse at radius+12); re-verify cheaply if the cap line moves.
2. `:core:test` and `:lwjgl3:compileJava` pass (no geometry changes; this is a constant).
3. Shot runs above, recorded below before the user flies it themselves.

## In-game test (user runs it; F3 dump is the confirmation signal)

1. At 163840: land and objects fill to the 14-cell ring, `landTiles=516` at Seyda Neen, `glError=0`, no water edge at the horizon.
2. Frame rate at the high viewpoint and at ground level both judged acceptable by the user.
3. Default and 40960 dumps unchanged from phases 65–67.

## Out of scope

- Raising the view clamp past 163840, multi-tile chunks, composite maps (step 6).
- The pre-existing blue terrain flash during chunk loading (user-reported, predates this slice; separate investigation if pursued).

## Measurement record (shot runs, same high viewpoint: TES -11056,-72286,8500, yaw 180, pitch -10, 5s wait)

- Baseline at 10 cells (view 81920, 338 land tiles): `fps=20.6`, `frameMs=48.6`, `draws=4024`, `tris=1791733`, `draws.terrain=167`, `ms.rttReflect=8.5`, `farChunks=2583`, `glError=0`.
- Raised cap at maximum (view 163840, 516 land tiles): `fps=21.3`, `frameMs=46.9`, `draws=4468`, `tris=2248449`, `draws.terrain=279`, `draws.rtt=873`, `farChunks=3118`, `glError=0`.
- Reading: from this worst-case viewpoint the frame rate is no longer draw-bound (phase 64 failed at 1650 terrain draws + 15.3 ms reflection). It is triangle-throughput-bound: 1.79M vs 2.25M visible triangles plus the reflection redraw. The raise from 10 to 14 cells costs within noise at this viewpoint (20.6 vs 21.3 fps). Ground-level cost will be far lower in both cases (frustum culls most chunks).
- Load traces comparable (sum ≈1946 ms both runs; raised run parse/land higher, place lower).

## Landing checklist

- [x] Cap constant raised; shot measurements recorded (baseline vs raised).
- [x] User judgment recorded: keep 14 cells (chosen from the shot measurements).
- [x] [distant-land.md](../distant-land.md) cap text updated to the shipped value.
- [x] Committed and pushed after the user's decision.
