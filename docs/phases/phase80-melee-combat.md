# Phase 80: melee combat

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows
[phase 79](phase79-combat-rules.md), which supplies the pure
formulas, the parsed weapon, armor, and creature numbers, and
the `CombatRules.Fighter` snapshot this phase assembles.
Phase 77 supplies the player's worn slots; phase 76 supplies
`PlayerStats`.

## Goal

The player can swing a melee weapon (or fists) at the nearest
actor in reach, actors can die, and actors fight back. Left
click in mouse-look, or **F**, swings when no pane is open.
Creatures aggro at short range and chase; NPCs stay passive
until struck, then retaliate. A killed NPC becomes a lootable
corpse through the existing loot pane; a killed creature is
removed. Player damage runs through `playerVitals` and the
existing HUD bars. Player death shows a message and respawns
at the cell spawn with full vitals. Melee only: no spells, no
ranged weapons, no sounds this slice. Actor swing, hit, and
NPC death animations were added after the first in-game test
(the player's own swing stays invisible: first person, no
viewmodel yet).

## Current state

Verified in this repo before writing:

- Input: one `InputAdapter` (`look`) handles `keyDown` by
  branch, ESC first, then F3-F7, R escort, E activate, C/TAB/J
  panes, brackets. A second adapter catches the cursor on a
  left click when free; once catched, clicks do nothing. The
  multiplexer order is look, lock-on-click, stage. Pane-open
  is tested as `uiStack.currentName()` equals "-" (no pane),
  with `modalOpen()` as the general guard. **F** is unused.
- Player state: `playerVitals` and `playerStats` at line 181,
  worn map `wornBySlot` (slot to lowercase id) at 185, eye and
  look direction vectors. No code damages the player; the HUD
  already pushes `playerVitals` to its bars every frame, so
  health loss shows with no HUD work. The `status` label is
  rewritten each frame with debug text, so a death message
  must append to that line, not fight it.
- Actors: `NpcMannequin.actors` holds every placed NPC and
  creature. Each `NpcActor` already carries `vitals` (built
  from the record's pools), TES position, spawn, yaw, scale,
  creature flag, package stack, and ref key. `update()` calls
  `wander()` when Bullet is ready at the actor; `wander()`
  dispatches travel, follow, escort, then wander. `follow()`
  is the movement pattern to copy for a chase: aim refresh,
  `armWalkTo`, `stepPath`, `beginStand`, `turnToward`.
  `closestHit` ray-picks actors by AABB for E and the
  crosshair name; creatures pick as actors but `lookedNpc`
  returns null for them. The cell builder already feeds the
  player feet position every frame via `setPlayer` before
  `mannequin.update`.
- Gear: the visual `autoEquip` picks clothing and armor slots
  by value, but its private `slotFor` returns -1 for weapons
  and shields, so nothing today records an NPC's weapon or
  shield. Combat assembly must use `EquipRules.slotFor`
  instead (weapon to CarriedRight, shield to CarriedLeft).
  `EsmNpc.inventory` and `inventoryCounts` carry every carried
  item id, worn copies included. Player gear resolves through
  `loadedCell.objects` by worn id, the pattern barter uses.
- Loot: E on a container ends in `openLootPane(Placed)`;
  take and take-all mutate the `Placed` contents copy, and the
  pane rebuilds from it. `Placed` is built only for container
  placements (constructor is package-private, tied to a kf
  file). No corpse source exists.
- Death and spawn: `ActorVitals.dead()` has no caller.
  `frameCellCamera()` already places the eye at the inbound
  door spawn, a teleport door, or the cell center fallback,
  and `placeEye` snaps the walk capsule. `SceneNode` removal
  is `removeFromParent()`. Test cells with actors: Census
  office (passive NPCs), Addamasartus (creatures, NPCs),
  Punsabanit nix cave, Seyda Neen exterior (-2,-9).

## Design

### Player swing

Two new input branches, both guarded by cell loaded, not
loading, and no pane open (`currentName` is "-"):

- `lockOnClick.touchDown`: when the cursor is already catched
  and the button is left, swing and consume the click. The
  existing catch-the-cursor branch is unchanged after it.
- `look.keyDown`: **F** swings, mirroring the R branch shape.

`playerAttack()` in `JvmMwApp` spends a cooldown first
(`playerAttackCooldownLeft`, ticked by frame delta beside the
cell update): a swing with no target still costs the cooldown,
so clicks cannot be spammed into a faster cadence. Cooldown
is `CombatRules.attackCooldownSeconds(weaponSpeed)`; unarmed
speed is 1. OpenMW gates the player by animation state, and
this viewer has no attack clips yet, so one second divided by
weapon speed is the stated simplification.

The worn CarriedRight item, resolved through
`loadedCell.objects`, is the weapon when it is a melee type
(0..8). Ranged, thrown, and ammo types have no melee use and
fall back to fists, as does no weapon. Reach is
`CombatRules.meleeReach`. Targeting (`NpcMannequin.meleeTarget`,
reached through `CellSceneBuilder`) considers living actors
only: horizontal TES distance from the feet position
(`setPlayer` coordinates) at most reach plus the actor radius
(256 times actor scale, the existing bound), vertical
difference at most reach, direction within the 60-degree
front arc (`CombatRules.inArc` against the look direction
mapped to TES), and no Bullet-blocked segment from eye to the
actor's chest height. Nearest eligible actor wins; none in
arc is a swing at air. This is deliberately not the crosshair
ray pick: reach and arc, not aim pixel, decide.

The swing builds the player's `Fighter` (weapon skill from
`CombatRules.weaponSkillFor`, or HandToHand unarmed; Agility,
Luck, Strength from `PlayerStats`; fatigue term from
`playerVitals`; armor rating from the worn map through
`CombatRules.armorRating`; shield when CarriedLeft holds an
armor-type shield), rolls the attack type (chop, slash,
thrust) on the app's combat `Random`, and computes raw damage
at full swing strength 1.0 (no wind-up charge exists without
attack animations; simplification stated). It then calls
`cellBuilder.playerStrike(target, fighter, raw, rng)`, which
assembles the defender snapshot inside `NpcMannequin`,
resolves, applies the result, and returns the `Strike`. The
app charges `strike.fatigueCost` to `playerVitals.fatigue`
(clamped at 0, the `UseRules` field-write pattern) and logs
one line: hit with damage, blocked, or miss. Hand-to-hand
damage goes to health in this slice: OpenMW routes fist
damage to fatigue except against knocked-down victims, and
there is no knockdown state yet; the deviation is recorded
here for the knockdown phase to revisit. There is no fatigue
regeneration anywhere today and none is added; swing costs
still apply.

### Actors fight back

`NpcActor` gains combat fields: `dead`, `hostile`,
`attackCooldownLeft`, and a lazily built corpse loot holder.
In `update()`, a dead actor is skipped entirely (the corpse
stands frozen where it fell; creatures are swept out of the
actor list and unparented on the next update). A hostile
living actor runs a new combat step instead of `wander()`;
the package stack is untouched, so passing ends or leashing
resumes the front package, if any.

- Aggro: a creature turns hostile within 1024 TES
  horizontally of the player (short range; awareness and
  persuasion rolls are out of scope). An NPC turns hostile
  only when a player strike lands on it, blocked or not; a
  missed swing does not. The player's first landed hit on a
  passive NPC is also the unaware case: defender evasion is
  zeroed and the damage takes the phase-79 critical
  multiplier. Creatures in reach are always aware.
- Chase and strike: the combat step copies `follow()`: aim at
  the player feet refreshed beyond 128 units, `armWalkTo`,
  `stepPath`, face the player with `turnToward` each frame.
  Inside strike range (reach plus actor radius, vertical
  within reach) the actor stands, faces the player, ticks its
  cooldown, and strikes when ready and the player is inside
  its own 60-degree arc. Leash: past 4096 units the NPC goes
  passive and the creature resumes its packages.
- Actor snapshots: creature skill is the record's combat
  stat, attributes are the creature attributes, raw damage
  from the attack pair rolled per strike, reach 128, no
  shield, no block skill, armor rating 0 (OpenMW creatures
  block only with a shield item, and creature inventories are
  not parsed). NPC skill and attributes come from the 52-byte
  record; autocalc records have neither parsed, so they fall
  back to attributes 40, weapon skill 20, Block 10,
  HandToHand 10 until autocalc derivation lands (its own
  later phase, per phase 76). An NPC's weapon is the first
  melee weapon in its inventory by `EquipRules.slotFor`;
  its armor rating and shield come from the first armor piece
  per slot over the same inventory. Unarmed NPCs use
  hand-to-hand numbers and reach 128.
- Player as defender: each frame the app hands the builder a
  freshly built player `Fighter` (same assembly as the swing,
  minus weapon skill and raw damage) plus the horizontal look
  direction, before the cell update. The actor strike resolves
  through phase 79 with the block arc taken from the player's
  facing (attackers behind the shield side are not blocked;
  the -90..30 sign convention gets its in-game check below)
  and still-standing treated as false (no still bonus this
  slice). Results accumulate in the mannequin as pending
  player damage and pending block fatigue. After the cell
  update the app drains both: damage through a new
  `ActorVitals.damage(amount)` (clamped at 0; actors use the
  same method), block fatigue off `playerVitals.fatigue`.
  Damage shows on the health bar (a red hurt flash was tried
  and removed at the user's request).

### Death

- NPC: at health 0 the actor is marked dead, hostility
  clears, and its corpse contents are built once from
  `inventoryCounts` (item ids to counts) into a persistent
  `ContainerOpen.Placed` created by a new
  `ContainerOpen.corpse(node, refId, title, contents)` factory
  (null kf; the existing take paths and close path are safe on
  it). E on the corpse picks it by the usual activate
  arbitration (door, container, or item nearer still wins)
  through a `CellSceneBuilder.corpseLootLooking` mirroring
  `consumeOpenedContainer`, checked before the dialogue
  branch so the dead do not talk, and opens the same loot
  pane. `refreshLootPane` shows the corpse title when set,
  else "Container" as today. Taking items mutates the stored
  `Placed`, so reopening shows what remains. NPC gold is not
  transferred this slice.
- Creature: at health 0 the placed node is unparented and the
  actor swept from the list on the next update. No loot, no
  corpse. Dead actors never target, pick, or act.
- Player: when pending damage leaves `playerVitals` dead,
  the app shows "You died" appended to the status line for
  about 3 seconds, restores all pools, clears its attack
  cooldown and every actor's hostility and cooldowns
  (`cellBuilder.clearHostiles()`), and respawns by calling
  `frameCellCamera()` with no door arrival pending, which
  lands on the current cell's spawn handling. Inventory and
  worn gear are untouched.

### HUD feedback

The health bar needs nothing: it already renders
`playerVitals` each frame, and damage shows there. (A red
hurt flash was implemented, then removed at the user's
request; the bar alone is the feedback.) Strike outcomes are
log lines only; no floating text.

## Files to touch

- `core/src/main/java/io/github/jvmmw/JvmMwApp.java`: input
  branches, `playerAttack()`, cooldown tick, player `Fighter`
  assembly, pending-damage drain, death and respawn, death
  message timer in the status line.
- `core/src/main/java/io/github/jvmmw/render/NpcMannequin.java`:
  actor combat fields, `meleeTarget`, `playerStrike`, combat
  step in `update()`, snapshot assembly, corpse pick, sweeps.
- `core/src/main/java/io/github/jvmmw/render/CellSceneBuilder.java`:
  pass-throughs for target, strike, corpse loot, pending
  player damage, player fighter and facing, hostile reset.
- `core/src/main/java/io/github/jvmmw/render/ContainerOpen.java`:
  corpse factory and title on `Placed`.
- `core/src/main/java/io/github/jvmmw/actor/ActorVitals.java`:
  `damage(amount)` clamped at 0.
- `core/src/main/java/io/github/jvmmw/ui/HudScreen.java`:
  untouched (hurt flash tried and removed).
- Tests: `ActorVitalsTest` damage cases; targeting math is
  already covered in phase 79 (`inArc`, `blockAngleOk`).

## Tests

- Unit: `ActorVitals.damage` reduces, clamps at 0, ignores
  negative amounts, and `dead()` flips at 0.
- `:core:test` passes and `gradlew.bat compileJava` is clean.
- In-game (the chunk's manual pass): Census office, strike a
  passive NPC with F and with left click: swings respect the
  weapon cooldown, misses and hits log, the NPC retaliates
  only after a landed hit, and killing it lets E open its
  corpse loot; taking an item updates the inventory and a
  second E shows the remainder. Addamasartus or Punsabanit:
  a creature aggros inside short range, chases, and hits the
  player (bar drops); killing it removes it.
  Equip a shield and weapon from the inventory and confirm
  blocked strikes occur and cost fatigue. Let a creature kill
  the player: message shows, vitals refill, the player is
  back at the cell spawn, and former attackers are passive.
  With any pane open (Tab, C, J, loot), clicks and F do not
  swing. Block-arc sign check: strikes from the player's
  front-left block more often than from front-right.

## Out of scope

Sounds; spells and
casting; ranged, thrown, and ammo combat; persuasion,
awareness rolls, fleeing, and mercy payment; fatigue
regeneration and knockdown (with true hand-to-hand fatigue
routing); creature loot and soul gems; NPC gold transfer;
weapon and armor condition damage; skill gains from combat;
hostile-to-hostile AI (actors only fight the player, and
only the player can target actors).

## Checklist

- [x] Swing input, cooldown, reach and arc targeting wired.
- [x] Actor retaliation, creature aggro, chase and strikes.
- [x] NPC corpse loot and creature removal on death.
- [x] Player damage, death message and respawn.
- [x] `:core:test` passes; docs updated. In-game pass above still outstanding.
- [ ] Committed and pushed after the user confirms in-game
  (phase 79 together).
