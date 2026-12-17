# Shadows

One directional shadow map from the sun. Towns and rocks stop looking
flat-lit. Breakdown for the **Shadows** row in [big-topics.md](big-topics.md).
Split into a phase before writing Java, per that doc's rule.

## Where things stand

- `CellLighting` already carries `sunDir` and `sunDiffuse`; the world
  shader binds them every frame (`u_lightDir`, `u_sunDiffuse` in
  `ForwardRenderer`).
- The frame is pass-ordered through engine-3d: shadow (depth only),
  sky, terrain, opaque, water, alpha, plus water reflection/refraction
  targets. Reversed-Z throughout the main passes.
- Slices 1 and 2 are in. Slice 3 has the toggle, F3 readouts, and CPU
  timing; bias tuning by eye is still open.

## Design

One shadow cascade in v1. Cascades are a later slice only if the box
proves too small to read well.

- **Shadow camera.** Orthographic, looking along `sunDir` (negated),
  centered on the viewer target on the ground (eye point projected to
  the floor height the renderer already reports). Box half-size
  default 2500 units, debug-tunable. The center snaps to shadow texel
  steps so shadows do not swim while walking.
- **Target.** One depth texture, 2048×2048, from the engine-gl
  render-target factory (float depth texture, real create/resize/
  dispose). Cleared once per frame when shadows are on.
- **Depth pass.** A new engine-3d pass before the sky pass. It draws
  casters with a depth-only program: the world vertex shader plus a
  trivial fragment shader, so vertex layout matches the main draws.
  The cascade itself (target, light camera, box test, pass state, and
  the receiver GLSL snippet) lives in engine-3d as
  `DirectionalShadowMap` and `ShadowGlsl`; `ForwardRenderer` keeps the
  enable rule, the horizon-grid ground center, the depth programs, and
  the caster walk. The pass still records its draw count on the
  pipeline's `shadow` pass.
  Alpha-tested casters (leaves, banners) draw with the alpha-test
  variant so they cast cutout shapes, not boxes.
- **Casters v1:** terrain (near + far chunks inside the box), opaque
  meshes inside the box. Water, sky, and alpha-blended draws never
  cast. Far chunks outside the box are culled by bounds as usual.
- **Receivers v1:** the world shader for plain meshes and the
  LAND_BLEND terrain program. Water does not receive in v1.
- **Sampling.** The fragment shader transforms world position by
  `u_shadowMatrix`, compares with a normal-offset bias, and softens
  with a 3×3 PCF. Everything sits behind `#ifdef SHADOWS`, added
  through `ShaderVariants` the same way `LAND_BLEND` is, so the
  no-shadow program stays byte-identical to today.
- **Reversed-Z.** The shadow target uses its own depth state
  (standard less-than, clear to 1). Only the compare direction in the
  receiver shader cares, and it is written for that convention.
- **Interiors** get no shadow pass. Sun intensity is already the
  cell's call; when `sunDiffuse` is black the pass is skipped.

## Slices

1. Depth pass renders terrain into the target. Receivers: terrain
   only. Prove the plumbing: correct placement at noon, no acne at
   grazing angles after bias tuning. **Done, pending eye tuning.**
2. Opaque meshes cast and receive. Alpha-tested casters join.
   **Done, pending eye tuning.**
3. Tuning and budget: texel-snap the shadow camera (**done**),
   frame-cost check at Seyda Neen and at maximum view distance, add
   the debug toggle (**done**) and F3 readouts (**done**). Bias by
   eye is the open remainder.

## Controls and readouts

- `jvmmw.debug.shadows=0/1` turns the whole system off; off must leave
  the frame byte-identical in program text and equal in cost.
- F3 gains `shadow=on/off` and `ms.shadow` timing.
- `render.passes` lists the shadow pass with its draw count.
- `shadows.stats` reports enabled, map size, box half-size, and last
  pass caster/triangle counts. `lights.stats` reports the cell light
  count and per-mesh pick averages.
- `shot` mode screenshots are the repeatable eye test.

## Checks before calling it done

- In game: house and tree shadows at noon and at a low golden hour,
  no acne stripes on flat ground, no swimming while walking, shadows
  follow across a cell border, interior cells unaffected, water
  reflection still right with shadows on.
- Frame time at Seyda Neen and at 163840 view distance compared with
  shadows off; `glError=0` on F3 throughout.
- Existing tests green; shader variant output tested byte-for-byte
  with shadows off.

## Non-goals

Point-light shadows, cascades, shadow-receiving water, clouds casting
shadows, and any change to how lights are culled for the main pass.
