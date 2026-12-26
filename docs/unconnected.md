# Built but never connected

Complete classes, screens, and callbacks that exist in the code but nothing
in the game uses. Found by a mechanical scan (Dec 2026): every class name in
the main sources was checked for mentions in other files, both game modules
and tests. A class only mentioned by its own test counts as test-only.

This file is about wiring that was never finished. Code that was never
written at all lives in [missing-systems.md](missing-systems.md) and the
[parity rollup](parity/missing-items.md) (184 functions: 121 ported, 50
differ, 6 skipped, 7 missing). Planned future work in
[next-topics.md](next-topics.md) is not repeated here.

## Summary

- 22 classes in `core` are named by no other main-source file. 4 of them are
  named by nothing at all, tests included. The rest are referenced only by
  their own unit test.
- 2 screens are never opened: `DebugWindowScreen`, `QuickKeysScreen`.
- 2 inventory callbacks are implemented but never fired:
  `InventoryWindow.Listener.onCloseRequest` and the worn-slot click path.
- 1 debug flag looked dead in the scan (`guiScale`) but is alive: the
  console setter in `JvmMwApp` reads it through the debug-var registry.
  All other 51 debug flags are read somewhere.
- In `jvm-engine`, whole modules sit unused by the game (see below). These
  are finished libraries awaiting adoption, not broken code.

## Whole classes nothing in the game uses

### AI packages (5)

Ported one file at a time from OpenMW, but the package list they run from
was never extended to hold them. Each header says so itself.

- `actor/AiAvoidDoor` — retreat from a door while it opens.
- `actor/AiBreathe` — surface to breathe when air runs low.
- `actor/AiCast` — cast a spell on command (script-driven upstream).
- `actor/AiFace` — turn to face a direction. Blocked: the package kind
  list has no FACE row.
- `actor/AiObstacle` — steering around obstacles. Also carries 12 of the
  23 TODO markers in the main sources, so the port itself is unfinished.

### Controller and keyboard support (4)

Pure logic models ported ahead of any input device. The headers state that
no gamepad exists in Java yet, so the integrator hooks (applying focus,
drawing icons) were left for later and never built.

- `ui/ControllerButtons` — button label/visibility model (has a test).
- `ui/ControllerFocus` — focus index math (has a test).
- `ui/KeyboardNavigation` — rect-list focus core plus an actor layer
  (has a test).
- `ui/CursorSpec` — cursor.xml resource parsing; no cursor actor loads the
  textures (has a test).

### Screens never opened (2)

Both are full screens with listeners, like the other 40 screens. Nothing
registers or pushes them, so they cannot appear in game.

- `ui/DebugWindowScreen` — log viewer and Bullet profiler tabs. Log
  capture and the profiler tree are in-file provider hooks with no feeder.
- `ui/QuickKeysScreen` — the ten quick-key slots over the working
  `actor/QuickKeys` model. Assign-item and assign-magic open pickers that
  were never supplied. Quick keys themselves work through the HUD; this
  assignment screen does not exist in play.

### Dialogs and widgets (3)

- `ui/TextInputDialog` — the OpenMW text prompt (label, one-line edit,
  OK/Next button). Named by nothing, tests included. Note editing uses
  `EditNoteScreen` instead; any other prompt that should ask for text has
  no dialog.
- `ui/ItemChargeView` — the rich charge/health line list from OpenMW's
  item tooltip (caption, small icon, bar per stack). Named by nothing,
  tests included. Hover tooltips therefore show plain text only, with no
  charge or health bars.
- `render/WaterRipples` — impulses feed, tick, and upload to the water
  shader every water draw (player plus actors), and rain detail 2
  layers ship behind the bound setting (default 1); only the detail-0
  ring-only branch remains unimplemented.

### Scripting and text plumbing (4)

- `lua/VfsLuaScriptSource` — a Lua script source over the game VFS. Named
  by nothing. The Lua runtime uses its own source instead.
- `mwscript/MwRef` — explicit/implicit reference resolution for script
  commands. Blocked on a world-object handle type that does not exist yet;
  the header says so.
- `esm/Utf8Encoder` — stateful legacy-encoding wrapper (has a test). The
  stateless encoder is what the running code uses.
- `audio/SoundLoudness` — per-segment loudness measurement (has a test).
  Blocked: there is no PCM decode feed and no lip-sync consumer yet.

### Logic extracted but not yet called (4)

Each has a unit test, so the math is verified; the game path still uses
the older inline code or a different owner.

- `actor/SpellEffects` — protection rolls, lock/disintegrate math, summon
  and bound-item tables. Spell resolution has not been routed through it.
- `esm/TradeBorrow` — barter borrow piles for previewing offers. Barter
  still goes through `TradeItemModel` directly.
- `esm/ServiceRefusal` — a thin adapter whose header admits the single
  authority already lives in `DialogueManager.checkServiceRefused` and is
  wired in `JvmMwApp`. This class is now a duplicate.
- `debug/GpuTimerChecks` — test helper that turns GPU timers on for one
  headless process. Only tests call it.

## Callbacks and data that go nowhere

- `InventoryWindow.Listener.onCloseRequest` is declared, and `JvmMwApp`
  implements it (pop the inventory pane). `InventoryWindow` never calls
  it — every other screen calls its own on close. Closing the inventory
  works through the UI stack instead, so the callback is dead.
- The worn-slot click path: `JvmMwApp` implements
  `Listener.onSlotClicked` (unequip the worn unit named in the label),
  and `InventoryWindow` exposes a public `onSlotClicked` wrapper "kept
  for callers". No caller exists. This is correct behavior, not a gap:
  upstream shows equipped items in the right-hand grid with the equip
  border, and they are unequipped from there. The worn list built in
  `JvmMwApp` reaches the window and only slot 16 (the readied weapon
  caption) is read, matching upstream. Do not add icons on the preview
  body; the reference UI (`examples/openmw UI.png`) has none.

## Engine library pieces the game does not use

`jvm-mw` depends on engine-core, engine-console, engine-gl, engine-3d,
engine-physics, and engine-lua. The other three modules are not
dependencies at all. Nothing here is broken; these are finished pieces
waiting for an adoption pass like the renderer one.

- `engine-mod` — the whole module (22 classes: layered VFS sources, load
  order, mod hosting). The game uses its own `VfsManager` instead.
- `engine-procgen` — 28 of 33 classes unused (dungeon generation:
  layouts, corridors, loot and trap placement). No game code path calls
  it.
- `engine-ecs` — all 4 classes unused. The renderer keeps its own flat
  lists; no ECS adoption happened.
- `engine-3d` — `Orderings`, `PassFilter`, `PassFilters`,
  `RenderSubmitter` are never named by the game. The pass ordering the
  game uses came through `RenderPipeline` instead.
- `engine-gl` — `GpuTimerRing` unused; GPU timing lives in the game.
- `engine-core` — `EngineInfo` and `FixedStepLoop` unused; the game loop
  is its own.
- `engine-physics` — `BodyConfig`, `CapsuleCache`, `PhysicsStats`,
  `PushReport` unused (the other 7 classes are the working set).
- `engine-lua` — `LuaConsoleModule`, `LuaBudgetError`, `LuaResult`,
  `MapScriptResolver`, `ScriptPaths` unused. The console module is
  registered for classpath discovery, but the game's CLI and console
  build their registry explicitly (see next section), so its commands
  never appear.

## Console modules that never load in the game

Every engine module ships a `ConsoleModule` service registration.
`HeadlessCli` in engine-console would load them all by classpath
discovery, but the game's `debugCli` and in-game console both go through
`EngineConsole`, which registers Builtin, Gl, Render, and Physics
explicitly. Consequences:

- `LuaConsoleModule` (engine-lua is a dependency, service file present):
  its commands are unreachable in the game.
- Ecs, Mod, and Procgen console modules: unreachable twice over, since
  those jars are not game dependencies.

## Suggested connection order

1. `ItemChargeView` inside the item tooltip, replacing plain-text charge
   lines.
2. `QuickKeysScreen` behind the quick-key assignment flow.
3. `TextInputDialog` for prompts that need typed input.
4. AI packages: add the missing package kinds (FACE first), then seat
   AvoidDoor/Breathe/Cast/Obstacle in the mannequin.
5. `ServiceRefusal`: delete it or route the one authority through it.
6. Rain ripple detail 0 ring-only branch in `WATER_FRAG` (detail 2
   layers and actor impulse consumption are wired).
7. Controller stack (`ControllerButtons`, `ControllerFocus`,
   `KeyboardNavigation`, `CursorSpec`): needs real gamepad/keyboard
   focus wiring in the screens; largest of the UI items.
8. Engine modules: adopt or drop per module (ecs and procgen are the
   big parked pieces; engine-mod overlaps the game's own VFS).

## Keeping this list honest

Re-run the scan after connecting anything: a class counts as connected
only when a main-source file outside itself names it. Test-only
references do not count. Update this file in the same change.
