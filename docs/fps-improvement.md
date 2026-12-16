# Frame-rate improvement

Parked spec, written from F3 dump evidence so it can be picked up
later without re-measuring. Breakdown material for a future phase;
split into a phase before writing Java, per
[big-topics.md](big-topics.md) rule.

## Where things stand

Horizon culling, coarse far land, coarse far objects, merged far
chunks, and the far-chunk reflection skip have already landed. The
F3 dump now splits triangles by bucket and culls by reason, which
is what makes the remaining costs readable.

Measured spots (view distance 163840 unless noted):

- **Town low view** (`shot -12381 -73919 1026 178 -1`): 20.4 fps
  before horizon culling, 28.5 fps after. Draws 4437 → 2650,
  triangles 2.11M → 599k. This spot is largely fixed.
- **High view over Seyda Neen** (eye 7828, looking down):
  20–22 fps, p95 frame 69 ms against a 50 ms mean. Draw-bound, not
  triangle-bound: coarsening far objects cut 417k triangles
  (1.95M → 1.53M) with no frame-rate change.
- **Very high view** (eye 17576): about 25–32 fps depending on
  horizon settings; whole-tile culling correctness there is fixed
  by the five-point test.

## What the dump says is expensive now

At the high view, per frame:

- About **4200 main draws** plus **434 reflection draws** plus
  **378 shadow draws**. Opaque draws alone run 1700–2400. Most are
  individual near and mid-ring static meshes submitted one by one.
- CPU section times: opaque about 10 ms, alpha about 7 ms, terrain
  about 7 ms, reflection about 5–6 ms, shadow about 3 ms, update
  and HUD about 5 ms. The sum is the frame; submission cost per
  draw is the dominant term.
- **Far chunks are 1.03M of 1.53M main triangles** even after
  coarsening. The reflection redraws another 435k triangles
  (`tris.rtt`) into the water mirror.
- **Alpha draws run 2271** at the high view (leaves, banners,
  glass as individual meshes).
- Culls at that view: frustum 5909, feature 1478, horizon 334–1658
  (settings dependent), chunks about 630. The cull side is healthy;
  the cost is what survives it.

## Levers, in expected-value order

1. **Merge active-tile statics.** Generalize the far-chunk merging
   (phases 65–67) to static objects inside the active ring: benign
   STAT/ACTI meshes baked per tile into material-signature chunks,
   like far statics but at full geometry. Actors, doors, containers,
   taken items, and anything that moves stay individual. Attack
   surface: 1700–2400 opaque draws and most of the 2271 alpha draws
   (alpha-tested statics merge like opaque; true blends stay).
   Biggest expected win by a wide margin. Shadow casters ride along
   for free.
2. **Shrink the reflection.** Options to measure in order: quarter
   resolution instead of half, alternate-frame updates, skipping
   alpha-blended draws in the mirror (already skips far chunks).
   Target: `tris.rtt` and `ms.rttReflect` both down by half or more
   with no visible difference on the water.
3. **Hitch smoothing.** p95 frame time runs 35–40% above the mean.
   Walk-load spikes (`load.pump` up to 174 ms in one dump) land on
   the frame thread. Spread land and chunk uploads thinner, and
   keep per-frame budgets honest.
4. **Second coarse land tier.** Stride 8 beyond a farther ring.
   Terrain is 346k triangles at the high view; worth doing only
   after (1), and only with shot-mode pop checks.
5. **Horizon culling inside reflection.** Currently skipped there.
   The mirrored eye makes the geometry valid but the bookkeeping
   easy to get wrong; only worth it after (2) shrinks what the
   mirror draws anyway.

## Measurement protocol

- Turn on `jvmmw.debug.gpuTimers=1` once to separate CPU submission
  cost from GPU cost per pass before choosing between (1) and (2).
- Fixed shot spots: town low (`-12381 -73919 1026 178 -1`), high
  (`-11056 -72286 7828 170 -15`), very high
  (`-11056 -72286 17576 162 -20`). Compare fps, frameP95Ms, draws,
  tris buckets, culled splits, hitches33, worstFrameMs sections, pass
  totals, and jvmGcColl before and after each slice.
- Acceptance per slice: no `glError`, no visible popping beyond
  what the slice already documents, and a dump from the changed
  spot attached to the phase doc.

## Targets worth aiming at

- High view: 30 fps sustained, p95 at or under 1.3× the mean.
- Reflection section under 3 ms at the high view.
- Total draws at the high view under 2500.

## Non-goals

Lower default view distance, removing shadows or water effects to
buy frames, and any change that trades correctness (gate, physics)
for speed. Occlusion beyond terrain horizon stays its own topic.
