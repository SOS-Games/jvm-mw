# Phase 92: GPU timer host

Status: DONE (implemented and unit-tested; uncommitted
pending review). Full LwjglTimestampQueries body was read
before the move. Startup change: ForwardRenderer now
builds the timer adapter lazily on the first gpuTimers-on
frame, so the viewer binds nothing while timers are off.
Slice 7 of
[phase 85](phase85-engine-split-overview.md). Lands in
engine-gl. No new command: gl.timers already exists.

## Goal

Move the generic GPU pass timing host into engine-gl:
the LWJGL timestamp query backend and the frame slot
management that feeds the engine-gl ring. jvm-mw keeps a
thin adapter that owns Morrowind section ids and labels.

## Current state

- engine-gl already has GpuTimer, GpuTimerRing, and the
  GpuQueryBackend interface. Nothing allocates after
  construction. The ring never waits. A full ring returns
  minus one and drops are counted, not stored as zero.
- jvm-mw GpuPassTimer stamps 4 frame slots times 7
  sections into that ring, harvests frames at least 3
  frames old, drops unread slots at 8 frames, and holds
  the water frame specially. It is off unless gpuTimers
  is on, which defaults off because timestamp waits
  stalled the harbor in testing.
- LwjglTimestampQueries implements GpuQueryBackend with
  GL timestamp pairs. Only its first 120 lines were read
  in audit. Read the full body (available, nanos, recycle)
  before moving it.

## Moves to jvm-engine

- engine-gl: LwjglTimestampQueries as the LWJGL backend
  for GpuQueryBackend.
- engine-gl: a pass timer host class. The game injects
  section labels as strings. Slot count, minimum age, and
  drop age stay as constants or constructor values
  matching today's 4, 3, and 8.
- GlProbe.bind happens only when the game constructs the
  host. No construct, no bind, timers read bound=false.

## Changes in jvm-mw

- GpuPassTimer shrinks to an adapter: it maps its section
  ids to the injected labels, calls the engine-gl host,
  and writes results into profiler.setGpuMs, which stays
  in jvm-mw.
- DebugVars.gpuTimers keeps default false and its engine
  registry writer. GpuTimerChecks stays in jvm-mw; its
  command names are Morrowind-specific.
- The startup path must not construct the host when
  gpuTimers is off. That is what keeps the default-off
  rule true in the viewer, not just headless.

## Docs to update

- jvm-engine `docs/engine-gl.md`: gl.timers bound
  semantics (bound only after a game constructs the host),
  the never-blocks rule, drop counting.
- jvm-mw `docs/rendering.md`: GPU pass times now come from
  the engine-gl host through the adapter.

## Tests

- Headless gl.timers returns bound=false with zeros.
  GpuTimerChecksTest token handling unchanged.
- jvm-mw `:core:test` green.

## In-game check

Turn gpuTimers on through debug.vars. F3 gpu lines appear
with at least 3 frames of lag and no stall. Harbor view:
frame time stays flat with timers on. Turn it off again:
in-flight slots are abandoned without reads, gl.timers
returns to unbound-ready zeros in the viewer, and F3
shows gpu off.

## Out of scope

- CPU frame timing. Slice 6.
- Any new timer command. gl.timers is reused as-is.
