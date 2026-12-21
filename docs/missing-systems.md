# Missing systems

A plain list of what the game does not have yet, grouped by area. This is
the short version. The exact detail (what is ported, what differs, what
blocks each piece) lives in the parity ledgers under
[docs/parity](parity/missing-items.md). For the data side (files never
opened, records skipped, values unchecked), see
[missing-data.md](missing-data.md).

Labels: **Parallel candidate** means a small or medium slice in its own
files, so several can be built side by side. **Large single project**
means one focused project, not a side-by-side slice. **Blocked** means
it must wait for data or another system first.

## Whole systems not present yet

- **Mod scripts (Lua). Large single project.** The script library
  exists and already handles some events, but the actual mod scripts
  for objects never run.
- **Video playback. Large single project.** Cutscene videos cannot
  play; there is no decoder for the game's video format.
- **Werewolf transformation. Blocked.** Becoming a werewolf (changed
  stats, model, and behaviour) does not exist, and it needs the stats
  groundwork first.
- **Controller menus. Large single project.** Menus driven by a game
  controller, including how pinned windows behave under them.
- **Moving platforms and lifts. Bounded v1 shipped (batch next26).**
  Script-driven platforms move with their collision and carry the
  player. Still missing: NPC/creature riders, remembering a moved
  platform's position in saves, and far-tile movers.
- **Swimming movement. Mostly done.** You float, steer up and down
  by aiming, climb out on shores, and breathe only drains with
  your head under (batch next24). Still missing: full 3D steering
  for other swimmers (they hold depth and swim level), currents,
  and corpse float-up.
- **Fast travel. Blocked.** No travelling across the world map;
  transport records are read, but the trip itself is not there. Needs
  the world-map mode first (see map extras below).
- **Full weather. Large single project.** Only clear sky with a
  time-of-day slider. No rain, thunder, overcast, or per-region
  climate. (One extra weather type is a small queued slice; see
  next-topics.)
- **Grass and groundcover. Large single project (bounded v1 shipped).**
  Batch next25 loads groundcover plugin files when configured
  (`jvmmw.data.groundcover` + `jvmmw.debug.groundcover=1`) and merges
  the grass into far chunks. Still missing: instanced paging, wind,
  stomp, and fade.
- **Particles and spell-hit effects. Parallel candidate (medium).**
  Spell hits, rain, and dust have no particle visuals wired in (the
  effect system exists but nothing calls it).
- **Post-processing. Large single project.** No anti-aliasing or
  ambient-occlusion pass like the original's shader chain (the
  renderer deliberately differs).
- **General object occlusion. Large single project.** Things hidden
  behind other things still cost draws. (The original game does not
  do this either; only terrain horizon culling exists.)
- **GPU skinning. Large single project.** Characters are skinned on
  the CPU each frame. This is a speed item, not a missing feature you
  can see.
- **Newer game format (ESM4) and localization. Large single
  projects.** Only the classic Morrowind format loads, and translated
  text support is incomplete.

## Working systems with gaps

- **Pick cost check. Blocked on frame numbers.** The per-frame
  crosshair scan may or may not be worth a shortcut. Needs frame
  numbers (F3) from a busy spot first; the fix after that is small.
- **Saving a hidden pane at once. Done.** A hidden-pane switch now
  reaches the settings file when you click (batch next23).
- **Skeleton size check. Done.** Your installed skeletons carry the
  size value, so the shooting aim really uses it (batch next23).
- **Skill gains from crafting and services. Blocked.** Using a station
  or a bought service does not yet train the matching skill. Needs
  the station activation path first.
- **Map extras. Large single project.** Terrain tiles, fog of war, a
  world map you can travel from, and editing marker notes are not
  there; the local map and plotted markers work.
- **First-person hands and worn looks. Parallel candidate (medium).**
  The third-person body does not show worn clothing or armour yet,
  and there is no first-person weapon view.
- **Thrown weapons. Parallel candidate (small-medium).** The damage
  numbers are ready, but throwing is not wired up.
- **Crime consequences. Mostly landed (batch-next27).** Bounty,
  witness memory with paid-only calm, guard arrest, and jail now
  work upstream-style. Left: pickpocket activation, loot-pane
  theft crimes, sell-back confiscation, the full AiPursue package
  driver, and stolen-registry persistence across saves.

## Small queued items

Small slices already queued live in [next-topics.md](next-topics.md)
(moons, sun glare, one extra weather type, and the like). This document
is only for the larger holes.
