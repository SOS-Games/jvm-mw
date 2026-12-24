# Phase 85: engine split overview

Status: SPEC (not started). This doc holds the overall idea.
The nine slices below each get their own spec. Work them in
order. Each slice must leave both repos building and green
before the next starts. The game screens and the realistic
renderer stay in jvm-mw. What moves is the generic plumbing
under them: pure logic, widgets, window handling, timing,
GPU timers, and render step reporting.

## Goal

Move reusable UI, debug, and render-step code from jvm-mw
into jvm-engine, slice by slice, with no visual change and
no speed loss. jvm-mw then uses the engine versions and
deletes its copies. Morrowind-specific work stays home:
game screens, menu art and font loading, saved window
rects, sky and water drawing, land terrain, and every
gameplay probe.

The new module is `engine-ui`:
`com.github.SOS-Games.jvm-engine:engine-ui:0.1.0`, package
`io.github.sosgames.engine.ui`. It does not exist yet. This
plan creates it in slice 1 with real code, not as an empty
shell, per the jvm-engine rules.

## Rules that shape every slice

- Every engine module except engine-core is optional.
- engine-ui depends only on engine-core and engine-console.
  It must never depend on engine-gl, engine-3d,
  engine-physics, engine-ecs, or engine-lua. This is already
  written in jvm-engine `docs/architecture.md`.
- libGDX Scene2D is allowed in engine-ui widgets. Model
  classes stay libGDX-free. Generic constructors must not
  own a Texture, because texture creation needs a GL
  context and breaks headless tests.
- Plain data crosses module lines through DTOs in
  engine-core, starting with window rect fractions.
  Textures, fonts, skins, and rect saving cross through
  injected hooks the game supplies. engine-ui never loads
  Morrowind data files.
- Every module runs headless and registers JSON console
  commands. With no game bound, commands report
  `bound:false` and zeros, so the headless CLI always works.
- Hot paths stay allocation-free. No per-frame maps,
  builders, or string formatting in moved code.
- `gpuTimers` stays off by default. The GPU timer binds
  only when a game constructs it.
- DebugVars stays split as today: the generic registry
  lives in engine-core, and the Morrowind store plus its
  bridge stay in jvm-mw.

## Slice order

| Phase | Slice | Lands in |
| --- | --- | --- |
| [86](phase86-engine-ui-pure-models.md) | Pure logic classes plus engine-ui module | engine-ui |
| [87](phase87-engine-ui-scale-and-focus.md) | UiScale math and KeyboardNavigation | engine-ui |
| [88](phase88-engine-ui-widgets.md) | Generic widgets, drawables, test harness | engine-ui |
| [89](phase89-engine-ui-windows.md) | UiScreen, UiStack, UiWindow, WindowChrome | engine-ui, engine-core DTO |
| [90](phase90-engine-ui-console-shells.md) | Console and debug shells, ui.screens, ui.layout | engine-ui |
| [91](phase91-frame-timing-core.md) | Frame timing core, debug.frame | engine-core, engine-console |
| [92](phase92-gpu-timer-host.md) | GPU timer host and timestamp queries | engine-gl |
| [93](phase93-render-step-listener.md) | Step listener, render.steps | engine-3d |
| [94](phase94-engine-split-deferred.md) | Fonts, sheet DTOs, overlay split, PerfTrace | deferred |

## New commands

Exact payloads live in slices 90, 91, and 93. In short:

- `ui.screens`: screen name, visible, pinned, modal per
  screen. Namespace ui.* is free in both repos.
- `ui.layout <screen>`: pixel rect, fraction rect, stage
  size. No geometry command exists today.
- `render.steps`: the generic step registry list, one-shot
  dump queue, and single-step queue. engine-3d holds no
  game step names. jvm-mw registers its own names at
  runtime, and headless unbound returns steps=[]. The
  exact string is free. render.passes keeps its counting
  job and does not change.
- `debug.frame`: rolling 60-frame timing window. Different
  from profile.sections, which is cumulative since boot.
- gl.timers already covers GPU timing. No new alias.

One live collision to fix before slice 90 completes, and
before any boot that loads both modules: jvm-mw and
engine-lua both register `lua.scripts` with different
payloads. Registration throws on duplicates. Preferred
fix: rename the jvm-mw command to `mw.lua.scripts`. Lua
stays, and a later backend swap inside engine-lua must
not change the command. Slice 90 verifies one registry
carrying both modules with no throw.

## Current state

Verified by audit before writing, in both repos:

- jvm-engine has nine modules. engine-ui is planned docs
  only. DebugVars, SectionProfiler, TextureCache,
  DdsParser, GpuTimer, RenderTargetDesc, FlatRenderList,
  RenderPipeline, and Frustum already live in the engine.
  None of those move again.
- The jvm-mw ui package has 94 files. Nine classes are
  pure and generic today. The generic widgets use Scene2D
  only and import no engine-gl or engine-3d types. The game
  screens are wired to Morrowind data and stay.
- There is no Theme class. JvmMwApp builds the skin. That
  stays in jvm-mw until the font and menu-art questions
  settle in slice 94.
- ForwardRenderer never calls RenderPipeline execute. Pass
  calls are hand-written in order. Generic pass skip or
  isolate does not exist. Step PNG dumps exist as a
  one-shot sequence with a latch that only render.dumpTargets
  re-arms, and the firing frame redraws passes, so its
  counters inflate about 7 to 8 times.
- Allocation watch list, tracked across all slices. Each
  item gets fixed in jvm-mw before its slice moves, or the
  slice doc waives it in writing. Nothing reaches
  jvm-engine silently:
  - GroundcoverProbe binds a new snapshot record every
    frame in fillSceneCounts, and counts by walking the
    scene tree every frame.
  - The perf HUD path builds three formatted strings per
    frame while it is on, and it defaults on.
    FrameProfiler counters themselves are allocation-free.
  - PerfTrace allocates one span object per span and
    merges boxed values per record.
  Slice 91 fixes the HUD path first or waives it in writing.

## Out of scope

- The realistic renderer, sky, water, and land drawing.
  They stay in jvm-mw by engine rule.
- Wireframe and channel debug views. Wireframe is a no-op
  stub today. Nothing here invents it.
- Any Lua, mod, or multiplayer surface. Java only.
