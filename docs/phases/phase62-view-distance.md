# Phase 62: View distance and fog setting

Step 2 from [distant-land.md](../distant-land.md). Phase 61 drew one far ring at a hardcoded size. This slice makes the distance a setting: `exteriorViewDistance` (TES units) drives the far ring radius, the fog range, the non-terrain cull distance, and the exterior far plane. Default keeps today's look exactly.

## Goal

One knob, `jvmmw.debug.exteriorViewDistance`, default 7168 (today's constant). Raising it grows the far ring on the next cell load, pushes fog end out with it, and keeps far land visible to the new ring edge instead of ending at a hardcoded 7x7.

## In scope

- `DebugVars.exteriorViewDistance`, a non-final float like `gpuTimers`, readable and writable from the engine console (`debug.vars` register with a writer, F3 dump line `debug.exteriorViewDistance=`). Writer parses a float and clamps to [4096, 163840]; anything unparseable keeps the old value. No live resize: a new value applies from the next exterior load (ring radius is parse-time, fog is configured at load).
- Fog follows the setting, OpenMW's non-distant-fog formula: density 0 stays fog off (Clear look unchanged at any distance); otherwise `fogEnd = viewDistance` and `fogStart = viewDistance * (1 - density)`. `CellLighting.configureFog` stops reading the 7168 constant. Underwater end becomes `min(viewDistance, 7168)`, again OpenMW's formula, so underwater is unchanged at the default and when raised.
- Non-terrain cull distance in `ForwardRenderer.beyondViewDistance` reads the setting per collect instead of the static 7168 squared constant. Terrain meshes stay exempt at every setting, as today.
- Far ring radius derives from the setting at parse time in `EsmFile.loadExterior`: `farRadius = min(radius + 4, max(radius + 1, ceil(viewDistance / 8192)))`. Default 7168 gives `radius + 1` (today's 7x7). 40960 gives an 11x11 square. The `radius + 4` cap (13x13) is this slice's sanity limit; coarse far geometry (step 3) is what makes going past it cheap. Everything else about far tiles (land only, transfers, exclusions) is phase 61 unchanged.
- Exterior far plane derives from the loaded cell's farthest tile instead of a constant 60000: `(maxChebyshev + 1.5) * 8192 * sqrt(2)`, floored at 60000 so the default scene keeps today's clip. Both set sites (cell load apply and walk keep-camera) use the same helper. Interior far stays `max(8000, 7168 + 256)`.
- Water plane extent grows to 180000 (half-extent 90000) so the surface still covers the largest capped far plane (13x13 corners are about 81000 from the grid center). The repeats formula already scales off the extent.
- Interior loads, mesh preview far, and the active grid are untouched.

## Out of scope

- OpenMW distant-fog settings (`mDistantLandFog*`): fog here stays the plain view-distance formula above.
- Coarse far geometry, LOD, object paging (steps 3-6). Full-res far tiles to the cap is this slice's accepted cost.
- Weather types: the viewer is Clear-only, so the raised-fog look can only be checked underwater and by the uniform values. A foggy-weather visual pass waits for weather work.
- Live ring resize without a reload.

## Pass / fail

- Default (7168): Seyda Neen spawn and walk dumps match phase 61 (7x7 ring, `landTiles` 49 max, same fog and cull behavior, `glError=0`).
- Set 40960 in `local.properties`, reload: F3 `landTiles` reaches 121 (11x11 where `LAND` exists), ground visibly continues past the old 7x7 edge from high ground, bodies and nav counts stay area-normal, `glError=0`. Console `debug.vars` shows the new value and F3 prints it.
- Set it back to 7168 and reload: the ring shrinks to 7x7 again with no leftover far meshes.
- Walk across a boundary at the raised setting: kept-tile timings stay entering-strip sized, far tiles transfer land-only, nothing falls through at the active/far border.
- Harbor and underwater unchanged at both settings.

## Other-LLM claims

OpenMW's plain formula was read in the local tree, `apps/openmw/mwrender/fogmanager.cpp` `configure(viewDistance, fogDepth, ...)`: fog depth 0 means fog end is unbounded; otherwise start is `viewDistance * (1 - fogDepth)` and end is `viewDistance`; underwater end is `min(viewDistance, 7168)`. The distant-fog branch in the same file is not adopted here.
