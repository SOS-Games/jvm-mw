# Phase 93: render step listener

Status: DONE (implemented and unit-tested; uncommitted
pending review). Decision: the PNG writer stays in
ForwardRenderer, which implements the registry listener.
The fallback 03-opaque step name is registered too, so
the bound list carries 16 names. Slice 8 of
[phase 85](phase85-engine-split-overview.md). Lands in
engine-3d. The realistic renderer stays in jvm-mw.

## Goal

Give engine-3d a generic step registry: a place where a
renderer registers its own step names, targets, and kinds
events at runtime, plus single-step and dump-all queues,
a latch with reset, and the render.steps command.
ForwardRenderer keeps drawing every pass itself. It never
calls RenderPipeline execute today, and this slice does
not change that. The hook is opt-in reporting, not a
takeover of pass execution. No Morrowind step name is
hardcoded in engine-3d.

## Current state

- Step dumps exist in ForwardRenderer only. With
  dumpSteps on, after each main pass the frame is saved
  to build/step-<name>.png: 00 shadow depth, 01 sky,
  02a to 02g terrain variants (no-fog, fog, no-lights,
  albedo, weight-sum, tiles, layers), 03a and 03b opaque
  fog pair, 04 water, 05 alpha, plus 06 to 08 reflection
  steps. Before-fog and after-fog steps are redraw pairs
  under changed uniforms, not pass skips.
- The sequence is one-shot. A latch sets only at 05-alpha,
  reflection and shadow steps never set it, and only
  render.dumpTargets re-arms it. Toggling dumpSteps alone
  does not refire. The firing frame redraws passes, so its
  draw counters and pass times inflate about 7 to 8 times.
- Generic pass skip or isolate does not exist. Per-frame
  land mesh filters and the noCull, noDepth, noCullFace,
  and bodiesOnTop bisect toggles exist and stay game-side.
- Some ForwardRenderer windows were not read in audit
  (shader setup, sky and water draws, present path).
  Re-inspect before designing the hook, so no second
  debug path hides there.

## Moves to jvm-engine

- engine-3d: a step registry on or beside RenderPipeline.
  The game registers each step at runtime with a name,
  target (for example scene, reflect, shadow), and kind
  (color or depth). The registry owns the single-step
  queue, the dump-all queue, and the latch. The game also
  names which registered step is the latch step.
- engine-3d: render.steps command (payload below).
- No execute mandate. A renderer that never registers
  steps still works. Headless and unbound always read
  bound=false with an empty step list.

## Changes in jvm-mw

- At startup ForwardRenderer registers its own 15 step
  names, targets, and kinds with the registry, and names
  its alpha step as the latch step. dumpStep and
  dumpReflectStep then report into the listener instead of
  writing PNGs directly. The latch lives in the listener.
  resetStepLatch calls happen through the listener re-arm
  path.
- The PNG writer stays in jvm-mw, or moves behind an
  engine-gl readback interface. Pick one in the slice
  implementation notes and write it down. Do not leave
  both paths live.
- Land filters and bisect toggles stay in submitMesh.
  They are not generalized into pass toggles by this slice.
- render.dumpTargets keeps working and becomes the
  documented re-arm path, or the slice replaces it and
  says so in both repos' docs.

## Command payload

render.steps, standard envelope, three forms:

- No argument or `list`: `{bound:boolean, dumped:boolean,
  steps:[{name, target, kind}]}`. Steps are whatever the
  game registered. There is no dir field: where dumps are
  written is the game's business. Dumped is true once the
  sequence has fired since the last arming.
- `dump on`: `{queued:boolean, dumped:false}`. Applies
  next frame. `dump off`: `{queued:boolean}`, cancels a
  pending dump. This cancel is new; the slice doc must
  state it plainly.
- `step <name>`: `{queued:boolean, name:string}` for one
  step next frame. A name that is not in the registry
  gives an error result and queues nothing.
- Headless unbound: `{bound:false, dumped:false,
  steps:[]}`. No game-specific names appear, and queued
  flags are always false.

Overlap check: render.passes returns counts only,
`{bound, count, passes:[{order, name, target, shader,
material, items}]}`. It does not change. render.inspect
and render.dumpTargets are jvm-mw commands with different
names. The exact string render.steps was free in both
repos at audit time.

## Docs to update

- jvm-engine `docs/engine-3d.md`: step registry, latch
  rule in plain words (the latch sets only when the
  registered latch step fires, other steps such as
  reflection and shadow do not set it, and only reset
  latch re-arms), and the counter-inflation warning for
  the firing frame.
- jvm-mw `docs/rendering.md`: step list and re-arm path
  now go through the engine-3d listener.

## Tests

- Headless: render.passes output unchanged. render.steps
  returns bound=false, dumped=false, and steps=[].
- Registry unit tests in engine-3d with a fake game
  registering its own names: registration shows in list,
  unknown step names are rejected, the latch sets only on
  the named latch step, and reset latch re-arms. No GL
  needed for registry logic.
- jvm-mw `:core:test` green.

## In-game check

Turn dumpSteps on in Seyda Neen: the same step PNG set
appears in build/ with the same names. Run
render.dumpTargets: the sequence re-arms and fires again
next frame. F3 counters on the firing frame inflate as
before, and settle after. Harbor reflection steps 06 to
08 still capture.

## Out of scope

- Pass skip or isolate controls. They do not exist today
  and this slice does not invent them.
- Wireframe and channel views beyond the existing terrain
  step variants.
