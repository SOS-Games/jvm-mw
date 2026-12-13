# Phase 69 — Skip far chunks in the water reflection

Status: SHIPPED. After [phase 68](phase68-far-cap-retry.md), the worst-viewpoint cost is triangle throughput plus the reflection redraw (`ms.rttReflect=8.5` at 10 cells, `draws.rtt=873` at 14). The reflection renders at half window height and the water shader distorts it with waves; far merged chunks are invisible detail there. This slice stops drawing them into the mirror. User confirmed in-game at 163840: distant terrain still reflects, far trees/rocks are absent from the mirror (accepted), `draws.rtt=373`, `glError=0`, `landTiles=516`.

## Change

- `MeshGpu` gains a `farChunk` flag, set only on merged far chunk meshes in `CellSceneBuilder.emitFarGroup` (phase 67).
- `ForwardRenderer.collectNode`: when collecting for the reflection (`reflection=true`), skip meshes with `farChunk` set. This sits next to the existing reflection skips (actors, alpha-blend meshes, debug draws). Land, near statics, and docks still reflect, so the horizon line and near reflections are unchanged. Only far merged chunks disappear from the mirror.

## Expected effect (to verify by shot runs)

- `draws.rtt` and `ms.rttReflect` drop at high viewpoints (the reflection currently redraws up to ~3,100 chunk meshes at the 14-cell cap; frustum culling based on the player frustum keeps a subset).
- Main-view draws, tris, and fps unchanged except the reflection time saved.
- Harbor look: near reflections identical. Far-shore vegetation/rocks will not appear in the mirror; at half resolution with wave distortion this is the accepted trade (OpenMW's own reflection detail settings make the same class of cut). If the user sees a problem at the harbor, the fallback is distance-based: skip only chunks beyond N units instead of all of them.

## Tests

1. Shot runs at 163840 and 81920 from the standard high viewpoint, before/after compared on `ms.rttReflect`, `draws.rtt`, `fps`, `glError=0`. The "before" numbers are the phase 68 record.
2. `:core:test` and `:lwjgl3:compileJava` pass (no unit-testable pure logic changes; the flag is set at emit time).

## In-game test (user runs it; F3 dump is the confirmation signal)

1. Harbor view with water in frame: reflections of near docks/buildings present, no artifacts, `glError=0`.
2. Numbers at 163840 high viewpoint: `ms.rttReflect` clearly below the phase 68 record; population elsewhere unchanged.

## Landing checklist

- [x] `farChunk` flag on merged meshes; reflection collection skips them.
- [x] Shot measurements recorded (before/after reflection cost).
- [x] `:core:test` and `:lwjgl3:compileJava` pass.
- [x] Committed and pushed after the user confirmed in-game from an F3 dump at 163840.

## Measurement record (shot run, same high viewpoint as phase 68, view 163840, 5s wait)

- Before (phase 68 record): `fps=21.3`, `frameMs=46.9`, `draws.rtt=873`, `draws=4468`.
- After: `fps=24.2`, `frameMs=41.4`, `draws.rtt=344`, `draws=4465`, `ms.rttReflect=5.3`, `glError=0`. Main-view draws unchanged, as intended. The remaining reflection cost is land, sky, and near meshes.
- Pending: user harbor check that near reflections still look right.
