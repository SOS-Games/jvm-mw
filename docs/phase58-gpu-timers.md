# Phase 58: GPU pass times and the water gate

OpenMW pin: **openmw-0.51.0** (`f4bec41444214a7903bebd178389ca22ca13f646`).

Timer queries are new in this viewer. The shader’s above/below cut moves from GL Y 0 to the plane at −1, which is already `Water::isUnderwater` (`pos.z < mTop`) and already the Java fog flag. A look at the sky kept both water cameras on because a ray miss never started the hold. No other-LLM prompt. **Working.**

## Goal

Same viewer. Town, Cave, both 512 water cameras, and refraction stay. The F4 overlay and F3 Dump show a GPU time beside each drawing pass. Standing by the harbor and looking straight up turns refraction and reflection off after the existing hold. Looking back at the water draws them again on that frame.

## Why this slice

`ms.*` is CPU time around the submits, not GPU completion. The gate only counted down when a ray was blocked, so once water had been seen, a look into the sky (rays miss, nothing blocked, the big flat box still overlaps the frustum test) left both passes running. The fragment shader treated GL Y `< 0` as underwater. Java fog and the plane use GL Y `< −1`.

## In scope

TES3 `Morrowind.esm` + `Morrowind.bsa` + existing extra data folders. No new plugins. Never `ModelBatch`. Do not commit Bethesda assets or `navmesh.db`. Do not change `DebugVars` defaults.

- `GL_TIME_ELAPSED` around refraction, reflection, sky, terrain, opaque, water, and transparent. Opaque is the main solid walk (pass 0). Terrain stays its own query so it sits next to that CPU number. Two query objects per pass. Read a result only after `GL_QUERY_RESULT_AVAILABLE`. Never wait on `GL_QUERY_RESULT`. If both slots are still pending, skip issuing that frame and keep the last sample.
- Overlay text is `cpu/gpu` milliseconds for those passes. The Dump `ms.*` line stays one number per section. A new `gpu.<section>=` line carries the GPU times. If timer queries are missing, the overlay is unchanged and the dump says `gpu=off`.
- The hold stays 45 frames. It also runs when the water rectangle does not meet the camera frustum, which is the straight-up case where every ray misses and none is blocked. A blocked ray still uses that same hold. A cell with no Bullet yet still does not count down. A hit still resets the hold and turns the passes on immediately.
- Underwater is `eyeY < WaterMesh.HEIGHT`. The shader reads that height as `u_waterHeight`. On the plane is above water.
- `RTT_SIZE` stays 512. Refraction is not skipped.

## Out of scope

- A smaller refraction or reflection target, or dropping refraction ([phase33-water-rtt.md](phase33-water-rtt.md))
- Skipping meshes on the wrong side of the plane, occlusion queries, reversed-Z, updating a water map on only some frames
- `DebugVars` defaults

## Test

```bat
gradlew.bat compileJava
gradlew.bat lwjgl3:run
```

Town, look at the harbor. Overlay shows cpu/gpu for the passes. Dump at `n=60`: `gpu.rttRefract` and `gpu.rttReflect` above 0, `glError=0`, `ms.*` still one number each. Look straight up: after a short moment both water cameras read 0 (CPU and GPU). Look back at the water: the mirror returns with that view. Cave still has no water cameras. Chair stays unfogged.

## Pass / fail

- GPU numbers show beside the drawing passes, or `gpu=off` when the driver has no timer queries. `glError=0`.
- Straight up beside the harbor: after the hold, refraction and reflection are 0 ms. The water plane itself may still draw.
- Back on the water: reflections return. Docks, land, and sky stay in the mirror. RTT stays 512.
- The `ms.*` dump line still parses.

## Other-LLM claims

None.
