# Phase 90: engine-ui console shells

Status: DONE (implemented and unit-tested; uncommitted
pending review). Deviations: DebugWindowScreen stays in
jvm-mw (its log and profiler providers have no callers;
wire it there first, then move it, see phase 94). The
dead JvmMwApp copyPosition helper was deleted. Slice 5 of
[phase 85](phase85-engine-split-overview.md). Follows
[phase 89](phase89-engine-ui-windows.md).

## Goal

Move the console and debug shells into engine-ui, and add
the ui.* headless commands. The shells take providers from
the game, so jvm-mw keeps owning what the toggles and the
log actually do.

Moves: ConsoleScreen, DebugTogglesScreen,
DebugWindowScreen. New: UiConsoleModule with ui.screens
and ui.layout, registered through the engine-console
ServiceLoader pattern so the headless CLI loads it with no
compile link back.

## Prerequisite

Fix the lua.scripts collision before any boot that loads
both modules at once, ServiceLoader headless boot
included. Lua itself stays. The engine-lua backend may
later move from LuaJ to a luava fork. That swap is
internal to engine-lua and must not change the command
name or payload.

jvm-mw registers lua.scripts with a counts payload.
engine-lua registers the same name with a scripts list
payload. Registration throws on duplicates. Today it
works only because EngineConsole omits the engine-lua
module. Pick one fix in this slice:

- Preferred: rename the jvm-mw command to mw.lua.scripts,
  keeping its counts payload. engine-lua keeps
  lua.scripts with its scripts list payload.
- Alternative: fold the counts into engine-lua's
  lua.scripts schema and delete the jvm-mw command.

Verify by booting one registry with both modules: no
duplicate registration throw, help lists each name once,
and each returns its own payload. Also wire
or delete the two dead surfaces found in audit:
DebugWindowScreen log and profiler providers have no
callers, and JvmMwApp copyPosition has no caller. Do not
move dead providers into engine-ui.

## Command payloads

Envelope for every command: success is ok true, command
echoing the line, and data. Failure is ok false, command,
and error. Extra arguments are ignored.

ui.screens, no arguments:

- Bound: `{bound:true, count:int, screens:[{name, visible,
  pinned, modal}]}` in stack order, bottom to top. Visible
  means the screen root is shown, not hidden. Modal means
  the screen sits in the modal deque.
- Headless: `{bound:false, count:0, screens:[]}`.

ui.layout, one argument (screen name):

- Bound: `{bound:true, screen, rect:{x,y,w,h} floats in
  stage pixels, fractions:{x,y,w,h} floats, stage:{w,h}
  ints, tracked:boolean}`. Tracked means a saved rect
  exists for this screen.
- Headless: `{bound:false, screen, rect:null,
  fractions:null, stage:null, tracked:false}`.
- Errors: missing argument gives a usage error. Unknown
  screen gives an unknown screen error.

Overlap check: no ui.* command exists in either repo.
engine.info returns module info only. debug.vars returns
values only. Neither conflicts.

## Changes in jvm-mw

- Delete the three shells from jvm-mw ui. Repoint imports.
- JvmMwApp supplies the providers: the six F11 toggles
  (Perf HUD, Pathgrid, Recast carpet, Bullet colliders,
  Actor paths, Recast mesh), the console runner
  (EngineConsole.run), and any log lines. None of the F11
  toggles edit DebugVars today, and that stays true.
- The MWScript compile gap noted in ConsoleScreen stays an
  integrator concern in jvm-mw.

## Docs to update

- jvm-engine `docs/engine-ui.md`: ui.screens and ui.layout
  payloads, bound=false contract.
- jvm-engine `docs/engine-console.md`: cross-reference, so
  the command list names ui.* owners once.

## Tests

- Headless: `engine ui.screens` returns bound=false zeros.
  `engine ui.layout` with no argument and with an unknown
  screen returns the named errors.
- DebugTogglesScreenTest moves and stays green mock-GL.
- jvm-mw `:core:test` green.

## In-game check

F11 window opens and its six toggles still work. In-game
console: run a command, check history, find next and
previous. Ui captures unchanged, goldens still pass.

## Out of scope

- EngineConsole itself and its 23 Morrowind commands.
  They stay in jvm-mw.
- DebugBindings and all Lua bindings. engine-ui never
  depends on engine-lua, in this slice or any other.
- Frame timing. Slice 6.
