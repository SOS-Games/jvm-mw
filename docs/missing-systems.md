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
- **Full weather. Mostly landed (batch next30).** Clear, Overcast,
  Rain, and Thunderstorm blend on the hour slider and on real
  per-region climate (REGN chances, 20 h expiry, teleport snap,
  save v11); rain streaks and thunder flash/sound are in. Still
  missing: Foggy/Snow/Blizzard/Ashstorm/Blight rows, cloud texture
  swap, precipitation occlusion, water rain ripples, and storm
  gameplay (walk slowdown, wind push).
- **Grass and groundcover. Large single project (bounded v1 shipped).**
  Batch next25 loads groundcover plugin files when configured
  (`jvmmw.data.groundcover` + `jvmmw.debug.groundcover=1`) and merges
  the grass into far chunks. Still missing: instanced paging, wind,
  stomp, and fade.
- **Particles and spell-hit effects. Mostly landed (batch-next28).**
  Spell impacts burst with pooled particles (batch-next28);
  NIF point emitters now play for hit bursts, storm weather,
  and static ambient placements, provisional constants as
  fallback. Left: rain and dust (weather precipitation source
  first), colour-key/bomb/rotation/collider/spawn-on-death
  playback, PSys records, textured billboards, shaped sprites.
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
- **Skill gains from crafting. Done.** Brewing, eating ingredients,
  repairing your own gear, charging gear with a soul gem, and making
  your own enchantments now train the matching skill with the same
  success rules as the original. Buying an enchanting service still
  trains nobody, also as in the original.
- **Map extras. Large single project.** Terrain tiles, fog of war, a
  world map you can travel from, and editing marker notes are not
  there; the local map and plotted markers work.
- **First-person hands and worn looks. Landed v1 (batch-next28).**
  First person now shows the first-person arm body (first-person
  skeleton and arm parts, weapons on their attach bones, camera
  on the skeleton). Left: the depth-cleared first-person pass
  with its own field of view, third-person arms without a
  first-person variant, and werewolf first person.
- **Thrown weapons. Player done (batch-next28).** You can throw
  thrown-type weapons like arrows, spending one per throw. Left:
  enemies throwing, and the carried-ammo display for thrown
  stacks.
- **Crime consequences. Mostly landed (batch-next27).** Bounty,
  witness memory with paid-only calm, guard arrest, and jail now
  work upstream-style. Left: pickpocket activation, loot-pane
  theft crimes, sell-back confiscation, the full AiPursue package
  driver, and stolen-registry persistence across saves.
- **Object scripts. Mostly landed (batch-next29).** Startup scripts,
  StartScript with targets, cell-change checks, live spawn joining,
  scripted AI packages and combat pushes, container-item scripts,
  and script state in saves (door timers, follow state) now work.
  Left: control-switch and animation script bundles, face commands
  and AI settings from scripts, fights between two NPCs started by
  script, scripts on items you carry, and copied state when objects
  move cells.

## Small queued items

Small slices already queued live in [next-topics.md](next-topics.md)
(sun glare and the like). This document
is only for the larger holes.
