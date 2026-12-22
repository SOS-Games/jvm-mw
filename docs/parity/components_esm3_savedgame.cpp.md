# components/esm3/savedgame.cpp (+ player.cpp) — parity ledger

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Rollup: [missing-items.md](missing-items.md).

Scope of this pass (Dec 2026, OpenMW save import): read-only conversion
of a `.omwsave` (format version 37) into a Java `.jvmsave` snapshot in
`save/OmwSaveConverter.java`, booted via `jvmmw.debug.loadOmwSave` with
save writing refused via `jvmmw.debug.noSaveWrites` (`SaveStore`
guard). Conversion covers the SavedGame header, the PLAY player record
(position, inventory with worn links, attributes, skills, vitals,
factions, crime, known spells, birthsign, player cell), changed GLOB
globals, JOUR journal/topic entries, and the WTHR weather state.
Inventory/spell entries with
non-string RefIds (FormId/Generated/Index) are dropped and counted.
World state (CSTA changed cells, NPC_/CREA actors, QUES quest state,
active spells/effects, script locals, Lua state) is not
converted. Inventory of functions is mechanical (grep of the pinned
files).

## Functions

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| `SavedGame::load` | savedgame.cpp:17 | `save/OmwSaveConverter.readSavedGame` | DIFFERS: read-only import subset; DEPE content list goes to the header only, SCRN screenshot dropped |
| `SavedGame::save` | savedgame.cpp:46 | — | SKIPPED: import-only pass; Java writes its own `.jvmsave` format (see SaveFormat deviation note) |
| `SavedGame::getMissingContentFiles` | savedgame.cpp:73 | — | MISSING: content-file availability check not ported |
| `Player::load` | player.cpp:9 | `OmwSaveConverter.readPlayer` + `readInventory`/`readNpcStats`/`readCreatureStats`/`readPlayerTail` | DIFFERS: player state imported; MARK/BOUN-PREV links, locals, Lua, active spells/effects and AI sequence not converted |
| `Player::save` | player.cpp:83 | — | SKIPPED: import-only pass |

Counts: PORTED 0, DIFFERS 2, SKIPPED 2, MISSING 1 (5 functions).

## Header subrecords and constants

| Subrecord / key | Used in OpenMW at | Java at | Status |
|---|---|---|---|
| `PLNA` player name | savedgame.cpp:19 | `readSavedGame` | PORTED |
| `PLLE` player level | savedgame.cpp:20 | `readSavedGame` | PORTED |
| `PLCL` player class id (RefId) | savedgame.cpp:22 | `readSavedGame` (string form) | PORTED |
| `PLCN` player class name | savedgame.cpp:23 | `readSavedGame` | PORTED |
| `PLCE` player cell (string in v37) | savedgame.cpp:26-28 | `readSavedGame`; cell resolved from the PLAY tail cell id first | PORTED |
| `TSTM` in-game time composite | savedgame.cpp:29 | `readSavedGame` (hour float + day/month/year ints) | PORTED |
| `TIME` time played (double) | savedgame.cpp:30 | `readSavedGame` | PORTED |
| `DESC` description | savedgame.cpp:31 | `readSavedGame` | PORTED |
| `DEPE` dependencies | savedgame.cpp:33 | TES3 MAST list used as header content files | DIFFERS: availability check MISSING |
| `SCRN` screenshot | savedgame.cpp:36 | skipped | SKIPPED: Java saves carry no screenshot |
| `CDAY` current day | savedgame.cpp:41 | `readSavedGame` | PORTED |
| `CHLT` / `MHLT` health | savedgame.cpp:42-43 | `readSavedGame` header health | PORTED |
| Format version 37 gate | savedgame.cpp (FORM) | any version attempted, version noted | DIFFERS: no version preflight |
| `WTHR` weather state (CREG/TMPS/FAST/WUPD/TRFC/CWTH/NWTH/QWTH + RGNN/RGNW/RGNC rows) | weatherstate.cpp:26-51 | `OmwSaveConverter.readWeather` → `WeatherSection.Tail` | PORTED: TMPS/FAST dropped (no Tail fields); winds/flashes not persisted upstream at this pin |
