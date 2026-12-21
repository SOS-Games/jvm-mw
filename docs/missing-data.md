# Missing data

What game data the game never reads, skips, or has not yet checked
against your installed files. For the missing features themselves, see
[missing-systems.md](missing-systems.md). The exact record-by-record
detail lives in the parity ledgers under
[docs/parity](parity/missing-items.md).

## Files we cannot open

- **Cutscene videos.** The video files are never opened; there is no
  reader for their format.
- **Newer archive and material files.** The newer archive format (BA2)
  and the newer material files (BGSM/BGEM) have no reader. These belong
  to newer games, so this only matters if a mod uses them.
- **Newer game records (ESM4).** Records from the newer format,
  including its land data and its numbered ids, are absent. Only the
  classic Morrowind files load.

## Records and fields we skip

- **Many record types are only skimmed.** The main records (people,
  creatures, spells, items, cells, land) are fully read. Placeable
  scenery and props are handled generically, and a long tail of rarer
  record types is skipped rather than understood.
- **Most game settings (GMST) are ignored.** Only the settings the code
  actually asks for are read (activation range, breath time, and the
  like). The rest of the thousands of values in the file are passed
  over. Harmless today, because nothing asks for them yet.
- **Animation blend rules are not read.** The files that say how
  animations blend into each other have no reader.
- **Translated text bundles are not loaded.** Only the one language in
  the base files is used; locale bundles have no reader.
- **Voice lines are not loaded.** There are no voice recordings in the
  game data we use, and no reader for them.
- **Groundcover data loads only when configured.** The plant-carpet
  files used by groundcover mods are read only when listed in
  `jvmmw.data.groundcover` with `jvmmw.debug.groundcover=1`; they are
  not part of the default data set (see missing-systems).
- **Script storage for mods is absent.** Mod scripts have nowhere to
  keep their saved variables between sessions.

## Values we fake or have not checked against your files

- **Skeleton size. Checked.** Your installed skeletons carry the
  size value (batch next23), so the shooting aim really uses it; the
  fixed fallback is now only a safety net.
- **A few fallback values are stand-ins.** Most shipped default values
  are now read from the fallback file and used. A small remainder
  (sky atmosphere is the known one) still uses a hardcoded value.
- **Navigation extras are not in the data we build.** The walking mesh
  comes from a ready-made database plus a per-cell bake. Data for
  special links (jump-up ledges, doors the pathfinder must use) is
  not built. Script-driven platforms (batch next26) move without
  navmesh data; other characters being carried by them is not
  built yet.

## Settings and saves that do not keep everything

- **Hidden panes save at once now.** A hidden-pane switch reaches
  the settings file when you click (batch next23).
- **Fonts do not grow with the interface scale.** Past the default
  scale, text looks soft because the font sizes are loaded once at
  start and never reloaded bigger.
- **Original-game saves cannot be read.** Saves use our own format
  (v8) and keep positions, inventories, locks, factions, reputations,
  and disabled things. Save files from the original game (.ess) cannot
  be opened at all.
