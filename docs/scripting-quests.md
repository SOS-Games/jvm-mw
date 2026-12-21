# MWScript, quests and Lua

The game's own logic: scripted objects, quest stages, and the
modern Lua layer. Breakdown of the **MWScript, quests and Lua** row
in [big-topics.md](big-topics.md). The engine repo already carries
an engine-lua module; this spec is about the game-side systems that
consume it.

## Where things stand

- MWScript runs (global scripts and attached per-ref scripts).
  Scripted movement of placed objects landed in batch next26:
  platforms and lifts move with their collision and carry the
  standing player. Batch next29 wired the rest of the object-script
  lifecycle: startup scripts ('main' plus the file's start list) run
  at boot, StartScript works with its target kept, CellChanged fires
  once per cell entry in upstream frame order, spawned objects join
  the run list without a reload, scripted AI packages and combat
  pushes reach NPCs, container-held item scripts run, and script
  timers/state survive save and load. Still open: NPC riders,
  moved-position save persistence, control-switch and animation
  script bundles, and full event parity.
- Dialogue, factions, and crime are specced to need quest state
  later. Combat AI, trading, and doors all currently change state
  from Java rules only.
- The engine-lua module exists in the engine repo with its own
  tests. The game side has never called it.

## Design

- **MWScript first, as data.** Parse script records into a compiled
  form with a headless dump listing one script's commands. Execution
  starts with the command subset the placed world needs: movement,
  enable and disable, journal and stage changes, AI package pushes.
  Unknown commands are logged and skipped, never fatal.
- **Quests are stage data.** A quest record names stages and their
  journal entries. Scripts and dialogue advance stages; the journal
  (dialogue row) renders what stages recorded. Quest state joins
  actor state so cell swaps keep it.
- **Events enter through one door.** Activation, combat outcomes,
  timers, and cell entry raise named events into the runtime.
  Java systems raise them; scripts answer by name. No system calls
  script code directly.
- **Lua second, as the mod layer.** The engine-lua module hosts
  mod scripts beside the native ones, behind the same event door.
  Lua writes game state only through the same verbs MWScript uses,
  so both languages share one rules surface.

## Slices

1. MWScript record parsing and the headless dump. No execution.
2. The runtime for the movement and journal command subset on
   placed objects, with unit tests on synthetic scripts.
3. Quest stages and journal recording, wired to dialogue topics.
4. Lua hosting through engine-lua behind the same event door, once
   MWScript verbs exist for it to share.

## Controls and readouts

- `jvmmw.debug.scripts=0` disables all script execution; the world
  runs on Java rules alone, for A/B testing a mod's effect.
- F3 gains `quests=<active stages>` when nonzero.
- A script error prints its script name and line once, then that
  script is parked. Errors never repeat per frame.

## Checks before calling it done

- Unit tests: parser rejects malformed text with a line number,
  the command subset moves and records journal correctly, unknown
  commands skip without failing the tick.
- In game: a scripted door or lever obeys its script, a simple
  quest advances stages and journals them, disabling scripts
  returns the object to plain behavior.
- Frame cost measured with scripts firing every frame on timed
  events; parked scripts cost nothing.

## Non-goals

Full MWScript language parity in one pass, script debugging UI,
multiplayer script networking, and converting Java systems into
scripts. Rules migrate only where a mod proves the need.
