# Phase 91: frame timing core

Status: DONE (implemented and unit-tested; uncommitted
pending review). Allocation watch list fixed, not waived:
perf HUD text rebuilds every 6th frame, scene counts walk
every 6th frame over one reused groundcover snapshot.
Slice 6 of
[phase 85](phase85-engine-split-overview.md). No engine-ui
involved. This slice lands in engine-core and
engine-console.

## Goal

Move the frame timing core out of FrameProfiler into
engine-core, and expose it as the debug.frame command.
The F3 text building stays in jvm-mw, because the section
names and labels are Morrowind-facing.

## Prerequisite fixes in jvm-mw

- The perf HUD builds three formatted strings per frame
  while it is on, and it defaults on. fillSceneCounts also
  allocates a snapshot record every frame and walks the
  scene tree. FrameProfiler counters themselves are
  allocation-free. Fix the HUD path in jvm-mw first, or
  write an explicit waiver in this slice's implementation
  notes. Do not move the allocation problem into engine-core.
- Allocation watch list (from phase 85): fix in jvm-mw
  before the move, or waive in writing — GroundcoverProbe
  binds a new snapshot record every frame in
  fillSceneCounts (reuse one snapshot or bind on change);
  the FrameProfiler.hudText caller path above; and
  PerfTrace per-span allocation, which stays behind until
  slice 9 pooling.
- Dedup against SectionProfiler, which already lives in
  engine-core with an allocation-free record-by-id path.
  The section name list gets defined once, in the game,
  and injected into both.

## Moves to jvm-engine

- engine-core: the 60-frame ring, fps and frame ms stats,
  p95 and median, worst frame with worst section, hitch
  count over 33 ms. Section names are injected by the game
  as a string list. No Morrowind names in engine-core.
- engine-console: debug.frame command (below).

## Changes in jvm-mw

- FrameProfiler delegates timing storage and stats to the
  engine-core core. Its duplicated long and float arrays
  are deleted.
- hudText and appendDump stay in jvm-mw. The F3 dump keeps
  its current field names and order.
- PerfTrace does not move in this slice. It allocates per
  span today. Pooling is slice 9.

## Command payload

debug.frame, no arguments, follows the standard envelope:

- Bound: `{bound:true, window:60, fps:float, frameMs:float,
  frameMaxMs:float, frameP95Ms:float, medianMs:float,
  worstFrameMs:float, worstSection:{name, ms:float},
  hitchCount33:int, cpu:[{name, ms:float, calls:int}]}`.
  Cpu entries follow the injected section list in declared
  order, values from the last completed frame.
- Headless unbound: bound false, window 60, all numbers
  zero, cpu empty list.
- Overlap check: profile.sections already exists and
  returns cumulative totals since boot or reset, shaped
  `{depth, sections:[{name, nanos, calls}]}`. debug.frame
  is a rolling 60-frame window, a different source. Ship
  both only after the section list is named once.

## Docs to update

- jvm-engine `docs/engine-core.md`: frame timing core,
  injected section names, allocation rule.
- jvm-engine `docs/engine-console.md`: debug.frame payload
  and the line separating it from profile.sections.
- jvm-mw `docs/rendering.md`: F3 numbers now come from the
  engine-core core through FrameProfiler.

## Tests

- FrameProfilerTest core parts green against the moved
  core. Headless debug.frame returns bound=false zeros,
  or bound=true zeros when the adapter registers the core.
- jvm-mw `:core:test` green.

## In-game check

In Seyda Neen, F3 numbers match the pre-move dump at the
same spot: fps near 61 at n=60, same draws and section ms
within noise. F4 overlay pairs unchanged.

## Out of scope

- PerfTrace pooling. Slice 9.
- GPU timers. Slice 7.
