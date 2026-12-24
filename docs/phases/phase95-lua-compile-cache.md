# Phase 95: Lua script compile-once cache

Status: SPEC (not started, own plan when picked).

## Goal

Cut Lua attach time on cell load by compiling each unique
script file once and reusing the compiled form for every
object that attaches it.

## Background

At cell (6,-11) the loader counts 2,564 script attachments
but only about 80 unique script files. Today every
attachment recompiles the file and rebuilds the script
environment (`LuaHost.load` -> `Sandbox.open` -> chunk
compile + run). The loader now drains attaches in slices
(`pumpLuaAttach` in JvmMwApp), so the total attach time is
about 14 seconds of main-thread work spread across frames;
the worst single load step is 0.25s.

LuaJ supports reuse: `LuaClosure` exposes its public
`Prototype`, and a new closure can be bound to a new
environment with `new LuaClosure(prototype, env)`. The
main chunk has no upvalues, so one prototype serves every
environment. Constants in the prototype are immutable Lua
values and can be shared.

Worker threads are not needed. The unique compiles are
fractions of a second serially; the saving comes from not
recompiling 2,400 times. The run part (environment build +
`onInit`) must stay on the main thread: scripts call into
the live cell, the handle registry is single-threaded, and
engine-lua sandbox tests require per-script isolation of
globals and library tables (`scriptsDoNotShareGlobalsOrTheStringMetatable`).

## Plan

1. engine-lua: add a compile API.
   - `LuaHost.compile(name, source)` returns an opaque
     compiled handle (the `Prototype`), compiled against a
     throwaway `Globals`.
   - `LuaHost.loadCompiled(name, compiled, extraModules)`
     opens a fresh env exactly as `load` does, then runs
     `new LuaClosure(prototype, envGlobals)` instead of
     parsing source.
   - Test: same compiled form loaded into two scripts keeps
     globals and `string` mutations isolated; return values
     and registration capture match the source path.
2. jvm-mw `LuaGameHost`: cache compiled forms by script
   path (`loadChunk` path). First attachment of a path
   compiles; later attachments reuse. Cache lifetime is the
   host's lifetime; script sources do not change at runtime
   (`reload` recompiles explicitly and must bypass/refresh
   the cache).
3. Verify: timed launch at (6,-11). Log the attach total
   and worst `load.pump` before/after; expect roughly
   3-7s saved of the ~14s attach total. Loader caption
   (`lua scripts X/Y`) unchanged.

## Risks

- LuaJ `LoadState` compile against a bare `Globals` may
  need the compiler installed (`LuaC.install`); confirm
  with the isolation test above.
- `Prototype` sharing across envs must not share mutable
  state: constants and nested prototypes are read-only
  during execution in LuaJ; the two-env test pins this.
- Do not cache across `reload`: a reloaded script gets a
  fresh compile and replaces its cache entry.

## Results (implemented and confirmed in-game)

Part 1 showed npc.lua's 105 ms/NPC was almost entirely
`require('scripts.footsteps.common')` (~107 ms each): common's
top level reads two large storage tables, and every
`globalSection` call deep-converted them again (~15k-entry
mesh map). The conversion memo only applied at the top level
and keyed by equality, so repeat reads paid deep
hash/compare costs. The stage gaps (GLOBAL 20/34, MENU 1/19,
PLAYER 13/42) are load failures, not missing files
(`missing=0`, `failures=904` at that boot; settings-menu and
similar scripts error on APIs we do not provide yet). The 7
CUSTOM entries attach only through `addScript`, never
auto-attached by object type. lmm_load's 96 ms env was the
first template build (library and module class loading),
paid once.

Part 2 shipped:

- Shared base env in engine-lua: one template per host,
  instance envs linked by `__index`; `string`/`table`/
  `math`/`bit32` and module roots cloned per script.
- Prototype cache by VFS path for `load` and `require`;
  jvm-mw skips the source read on a hit. Stats now split
  loaded-unique paths (107) from attempted paths (997).
- Conversion memo covers nested maps/lists (shallow copy on
  repeat conversion) and keys by identity, not equality.

Boot at (6,-11), before → after: footsteps/npc.lua
8,312 ms → 205 ms (exec 8,229 → 192); harvest container env
1,087 → 168 ms (×1,117); actor envs ~120-131 ms → ~11-26 ms
each; require reads 2,513 → 316; footsteps/global stays
~379 ms (one-time literal data tables). No luava fork
needed: the hotspot was our conversion path, not LuaJ
execution speed.
