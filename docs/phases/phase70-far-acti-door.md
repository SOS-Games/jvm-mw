# Phase 70 — Far ACTI/DOOR visual placement

Status: SHIPPED. Completes the step 5 filter scope in [distant-land.md](../distant-land.md) after [phase 67](phase67-object-paging.md) shipped STAT-only paging. User confirmed in-game: far activators and doors look the same as the phase 67 far statics.

## Change

`CellSceneBuilder.placeFarStat` accepts `STAT`, `ACTI`, and `DOOR` records (visual-only, merged per tile exactly like STATs since phase 67). Everything else about the path is unchanged: size cull, no registries, no collision, no lights.

One correctness guard came with the extension: a taken takeable/book ref is skipped by the far path too (`takenKeys` check, mirroring `place`). Without it, an item taken in the active grid would reappear as a far visual after walking away and letting its tile go far. Far copies never register take state themselves; when a tile turns active, the full active path owns the ref again, taken check included. That is the blacklist behavior this viewer needs — there is no separate paged-ref registry to sync because far placement is read-only and re-derived per load.

## Measurement (shot run at view 163840, same high viewpoint)

- STAT-only (phase 67/69 record): `farStat=7684/35488`, `farChunks=3118`.
- STAT+ACTI+DOOR: `farStat=7757/37701`, `farChunks=3220`, `glError=0`, `nifFail=0`. Most far ACTIs are small and culled by the 0.01 rule; kept additions are doors and larger activators. Draws essentially unchanged (4523 vs 4468 at the raised cap).

## In-game check (user runs it)

Far doors/activators visible on far buildings and sites, nothing doubled at the active border, taking an item then walking away and back does not resurrect it at distance, `glError=0`.

## Landing checklist

- [x] Filter widened to STAT/ACTI/DOOR with taken guard.
- [x] `:core:test` and `:lwjgl3:compileJava` pass; shot run clean.
- [x] Committed and pushed after the user confirmed in-game ("they look the same").
