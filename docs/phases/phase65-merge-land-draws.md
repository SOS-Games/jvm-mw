# Phase 65 — Merge land draws (one draw per tile)

Status: SHIPPED. First slice under the session goal "build distant land, add efficiency improving code so it won't lag". Follow-up to [phase 64](phase64-far-cap.md), whose in-game test showed the cost clearly: at view distance 163840 from a high viewpoint, `draws.terrain=1650`, `ms.terrain=9.9`, and `ms.rttReflect=15.3` because the water reflection redraws every land layer again. User confirmed in-game at 40960 from a high viewpoint: `draws.terrain=67` (phase 63 same setting: 333), `ms.terrain=3.2` (was 4.9), `ms.rttReflect=3.3` (was 4.1), `glError=0`, `landTiles=121`. Counted `tris` fell to 481127 (was 1474031) because the same geometry is no longer submitted once per layer; that is the saving, not a loss of detail.

## Why

Each land tile is drawn once per ground texture layer. `LandMesh.attach` builds one `MeshGpu` per distinct texture in the tile's 17×17 blend samples, every one of them drawing the full tile geometry with its own blend-mask texture. A typical tile has 3–5 layers, so terrain costs 3–5× the draws it needs to. The same normals, sun, and point lights are also recomputed per layer in the shader, even though they are identical for every layer of a tile (same fragment position and normal).

This is the bottleneck that made the phase 64 cap raise lag, and it gets worse with every distant-land step that adds tiles. Merging layers into one draw per tile is the efficiency slice that the later distant-land steps (far statics, paging) depend on.

## How it works today (verified in code)

- `LandMesh.attach` (jvm-mw `render/LandMesh.java`): samples 17×17 blend points, groups them by texture name, and uploads one R8 blend-mask image per layer. The first layer draws with blend `SRC_ALPHA, ZERO` and depth `GEQUAL`; later layers add with `SRC_ALPHA, ONE` and depth `EQUAL` (the polygon offset in the terrain pass makes the depths match exactly).
- `ForwardRenderer` (world shader): the fragment multiplies texture alpha by the blend mask (`tex.a *= texture(u_blendMap, buv).r`), then the fixed-function blend accumulates `lit × tex.rgb × tex.a × mask` per layer. Because every layer of a tile shares position, normal, and lights, the accumulated color equals `lit × Σ(maskᵢ × texᵢ.rgb × texᵢ.a)`. The masks are a partition of unity (one-hot at texel centers, linear-filtered between), so the sum of masks is 1 away from image edges.
- Each layer also uploads its own copy of the same geometry (`upload()` per layer), so merging also removes duplicate VAOs/VBOs per tile.

## Design: weighted draws per tile (at most two)

Headless census first (Seyda Neen, 40960 tile set, 121 tiles): layer counts run 1–16 with a mean near 6 — 41 of 121 tiles have more than 8 layers. So one merged draw capped at 8 would miss a third of tiles. The design instead merges in chunks of 8 layers:

- **Weights, packed.** Instead of one R8 mask per layer, `attach` builds RGBA8 weight textures per chunk. Within a chunk, layer i's weight is one channel: layers 0–3 in the first texture (R,G,B,A), layers 4–7 in the second. One-hot at the 17×17 sample centers, linear filtering, same half-texel sampling offset as today. Neighboring-cell samples (the blend image spans into adjacent cells today) are unchanged. A tile with 9–16 layers gets a second chunk with its own pair of weight textures; texels belonging to the other chunk weigh 0 in this chunk's textures, so the two chunks partition the same unity.
- **Layer textures as a sampler array.** The chunk's layer textures bind to sampler array `u_landLayers[8]` (texture units 5–12) instead of rebinding `u_base` per layer. `GpuCache` textures are reused as-is; no texture-array copies. Total units in play stay within the guaranteed 16 (base/dark/detail/glow 0–3, weights 4 and 13, layers 5–12).
- **Shader.** A new define-gated path in the world fragment shader (`LAND_BLEND`): when set, it samples the chunk's layers, accumulates `Σ wᵢ × texᵢ.rgb × texᵢ.a`, sets alpha to `Σ wᵢ × texᵢ.a`, and then runs the existing lighting once. The first chunk draws like today's first layer (opaque-style: depth test `GEQUAL` with the terrain polygon offset, blending off, because the weighted sum already includes those layers). A second chunk, when present, adds with blend `ONE, ONE` on the already-premultiplied accumulator, matching what today's additive layers contribute.
- **Geometry.** One `MeshGpu` per chunk instead of per layer (the dedup the current code already half-does by sharing CPU arrays). `takeTilesFrom` and `dispose` already key by tile, so transfers in phases 60–63 are untouched.
- **Fallback.** Tiles with more than 16 distinct layers keep today's multi-draw path. The census found none at Seyda Neen; the count is recorded in the implementation record either way. If other cells exceed 16, the fallback keeps them correct and merely unmerged.

New `MeshGpu` fields (additive, land-only): layer texture ids, layer count, the two weight texture ids. `ForwardRenderer` gains the uniform locations and a bind branch when the LAND_BLEND define is compiled in for the draw. The world shader is compiled per variant already (`ShaderVariants`); land draws select the merged program, everything else is byte-identical to today.

## Expected effect (to verify against Dump)

- `draws.terrain` drops by roughly the average layer count: at 40960 (phase 63: `draws.terrain=333` at a high viewpoint, mean ≈6 layers per tile) expect roughly 60–80. At the phase 64 raised-cap numbers (1650) the same merge would land near 300, before reflection.
- `ms.terrain` and `ms.rttReflect` both fall: the reflection pass draws the same merged meshes, so the win applies twice.
- `tris` stays the same (same geometry, counted once). If `tris` moves, something regressed.
- Colors should be unchanged: the math above is the same weighted sum the blend stack computes today, with lighting factored out. Any visible difference in land texture transitions is a fail, not a rounding note.

## Risks and open points to settle in testing

- **Framebuffer alpha.** Today terrain alpha accumulates through blending; after the merge it is written once (`Σ wᵢ × texᵢ.a`). Nothing downstream should read terrain alpha (water refraction copies the color frame; HUD is Scene2D), but the harbor and underwater dumps are the check.
- **Depth.** The merged draw must keep the terrain polygon offset and `GEQUAL` reversed-Z test so buildings and docks still win over land. The additive `EQUAL` layers disappear; equal-depth self-overlap between layers was an artifact of drawing identical geometry repeatedly.
- **Sampler limits.** 8 layer samplers + base/dark/detail/glow/blend units must fit the guaranteed GL minimum (16 texture units in practice on every desktop GL 3.0+; units 5–12 for layers, weight textures take two of the currently used slots). Confirm unit count at startup headless-style if cheap; do not add a fallback path for exotic hardware.
- **Layer count distribution.** Census (done): 1–16 layers per tile, mean ≈6, none above 16 at Seyda Neen. The two-chunk design covers the full observed range within 16 sampler units.

## Tests

Headless, before any in-game claim:

1. Unit tests on the weight packing: at every sample texel center the weights across both chunks are one-hot and sum to 1; channel assignment matches layer order within a chunk.
2. Layer-count census headless at Seyda Neen (done): 121 tiles, 1–16 layers, mean ≈6, none above 16.
3. `:core:test` and `:lwjgl3:compileJava` pass; existing `LandMeshCoarseTest` unchanged and green (geometry untouched).

## In-game test (user runs it; F3 dump is the confirmation signal)

Pass conditions:

1. Land, harbor, and underwater dumps look the same as phase 63: texture transitions on grass/dirt borders show no hard squares, no darkening, no missing layers. `glError=0` in all three.
2. `draws.terrain` drops by roughly the layer factor at the same viewpoint and setting (compare against the phase 63 40960 dump: 333 draws, `tris=1474031`); `tris` unchanged within viewpoint noise.
3. At 163840 with the phase 63 cap (338 tiles): frame rate clearly above the phase 64 raised-cap dump (25.3 fps, `ms.rttReflect=15.3` at 516 tiles). Record the number; it decides whether the cap raise is worth retrying.
4. Walking across tiles (active/far and coarse/far borders from phases 60–63) shows no flicker, holes, or texture swaps.

Fail conditions: any visible land blending change, `glError≠0`, `tris` moving materially, or draws not dropping.

## Out of scope

- Raising the far cap again (phase 64 decision stands until this merge is in and measured).
- Far statics / object paging (distant-land steps 4–5, later slices).
- Texture arrays, atlases, or composite maps (step 6).
- Any geometry or stride change (phase 63 outputs untouched).

## Landing checklist (when implemented)

- [x] Packed RGBA weight textures built in `LandMesh.attach`; one `MeshGpu` per chunk of up to 8 layers (at most two chunks); legacy path kept above 16 layers.
- [x] `LAND_BLEND` shader path with sampler array; lighting computed once per fragment.
- [x] Unit tests for weight packing; layer census recorded.
- [x] `:core:test` and `:lwjgl3:compileJava` pass.
- [x] [next-topics.md](../next-topics.md) Speed row removed; [distant-land.md](../distant-land.md) notes the merge.
- [x] Committed and pushed after the user confirmed in-game from an F3 dump at 40960.

## Implementation record (headless-verified)

- Census at Seyda Neen (40960 set, 121 tiles): 1–16 layers per tile, mean ≈6, none above 16, so the legacy fallback is not exercised there.
- `LandMesh.attach` builds merged chunks of up to 8 layers with packed RGBA weights (`packWeights`); a second chunk (layers 9–16) adds with `ONE, ONE` blending on the premultiplied accumulator. Single-layer tiles and >16-layer tiles keep the previous path byte-for-byte.
- `ForwardRenderer` gained a third world program compiled with the `LAND_BLEND` define. Existing solid/cutout programs compile the same source as before. Texture-unit tracking widened from 5 to 16 units; the land-count uniform cache slot is new (slot 8).
- New unit test `weightPackCoversBothChunksExactlyOnce`: across both chunks every texel's weights sum to exactly 255 with the single hot channel on its own layer.
- `:core:test` and `:lwjgl3:compileJava` pass. In-game confirmation still pending: land/harbor/underwater looks, `draws.terrain` drop, `tris` stable, `glError=0`.
- Post-implementation diff review found and fixed a double registration of weight texture ids in `blendIds` (the upload helper already registers); the two parallel lists stay aligned for tile transfers and disposal.
