# Phase 82: ranged combat

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows
[phase 81](phase81-ranged-rules.md), which supplies the pure
ranged numbers: Marksman mapping, weapon-plus-ammo damage,
draw curve, projectile speed and gravity, and the no-block
`resolveRanged`. [Phase 80](phase80-melee-combat.md)
supplies swing input, `playerStrike` and actor strike
application, death, corpse loot, the enemy health bar, and
player death and respawn. The older sketch in
[combat-ranged.md](../combat-ranged.md) is superseded by
the two phase docs together.

## Goal

The player draws and releases a bow or crossbow: hold left
click or **F** with a bow or crossbow and matching arrows
or bolts carried, release to fire, tap for a minimum-draw
shot. The arrow flies under gravity with swept collision,
consumes one unit of ammo at release, and damages through
the phase 80 paths: enemy health bar refresh, NPC corpse
loot, creature removal, and player death by NPC arrows.
The player avatar and NPC archers play bow and crossbow
animation segments. Hostile NPCs with a bow or crossbow
shoot at the player from beyond melee reach. Creatures
keep melee only. Thrown weapons and sounds are deferred,
for the reasons under Out of scope.

## Current state

Verified in this repo before writing:

- No projectile exists. `BulletWorld` defines a
  `PROJECTILE` collision group (`1 << 4`,
  `BulletWorld.java:49`) and static bodies already accept
  it, but no projectile body, flight step, or sweep
  wrapper is ever created or called. `BulletWorld` exposes
  only `blockedSegment` ray queries (:597-602) over its
  private static `PhysicsWorld`. The engine module has
  the allocation-free sweep this phase needs:
  `PhysicsWorld.sweepCenters(x0.., group, mask, walkableY,
  shape, ignoreId, debrisMass, SweepHit)` runs one
  `convexSweepTest` over reused scratch and reports the
  closest fraction, normal, and hit body id
  (`engine-physics PhysicsWorld.java:430-472`).
- Actors and the player have no Bullet bodies. Melee
  targeting picks actors by placed-node AABB
  (`NpcMannequin.meleeTarget` :933, `closestHit` :2270,
  which fills a reused scratch box from
  `placed.collectAabb`), and the player motor sweeps a
  capsule that is not a world body. A projectile actor
  test therefore cannot rely on the Bullet sweep alone;
  it needs the same AABB approach for actors plus the
  sweep for world geometry. GL feet position for an actor
  is `(tesPos[0], tesPos[2], -tesPos[1])` (:1177).
- Input today fires instantly and repeats while held:
  **F** keyDown sets `attackHeldKey` and calls
  `playerAttack()` (`JvmMwApp.java:540-543`), its keyUp
  only clears the flag (:646); a caught-cursor left click
  does the same on touchDown (:677-680) and touchUp
  (:699). `tickCombatTimers` re-calls `playerAttack()`
  while either flag is held and the cooldown has expired
  (:1597-1598). There is no release action anywhere to
  hook a draw release onto, so this phase adds one.
- Player attack today: `playerAttack()` (:1478) spends
  the cooldown first, takes `meleeWeapon()` (:1542), worn
  CarriedRight only when its type is 0..8, else fists,
  rolls attack type and damage at full strength 1.0,
  targets by reach and arc, and calls
  `cellBuilder.playerStrike(...)`. Equipping a bow or
  crossbow today therefore falls back to fist swings at
  128 reach and HandToHand numbers. The ranged branch
  must intercept before that fallback, and a bow with no
  ammo must never fall through to fists either.
- Ammunition worn state already works: `EquipRules`
  slots arrows and bolts in `SLOT_AMMUNITION` (18) as a
  single worn id, and equipping does not consume counts.
  Owned counts rebuild from the take list in
  `playerCounts()` (`JvmMwApp.java:1672`);
  `consumeLootUnit(id)` (:2154) removes one unit and
  `EquipRules.prune` then syncs the worn map. No
  find-ammo-for-weapon helper exists; the caller resolves
  records through `loadedCell.objects`, the barter
  pattern. There is no ammo readout on the HUD
  (`HudScreen` shows vitals and the enemy bar only).
- NPC gear cache keeps melee only: `cacheNpcGear`
  records the first inventory weapon of type 0..8 as
  `weaponObj` (`NpcMannequin.java:1137`); bows,
  crossbows, thrown weapons, and ammo are skipped, and
  `npcSkill` falls back to HandToHand for them. NPC
  inventory counts live on the retained `npcRecord`
  (`EsmNpc.inventoryCounts`, `NpcActor.npcRecord`
  :2927), and corpse loot is built from those counts
  (:998-1000), so decrementing them keeps loot honest.
- Combat application paths to reuse: `playerStrike`
  (:880-912) computes `unaware` as a passive NPC, passes
  `critical` equal to unaware, resolves with
  `DebugVars.balancedCombat` as `alwaysHit`, applies
  damage through `vitals.damage`, sets hostility on a
  landed hit, plays the hit animation, and kills at 0.
  `actorStrike` (:791) resolves against the player and
  accumulates `pendingPlayerDamage` (:203), drained by
  the app each frame (:620). The enemy bar refreshes
  from `enemyTarget` vitals in `syncEnemyBar`
  (`JvmMwApp.java:3084`), so an impact that sets
  `enemyTarget` and `enemyBarLeft` reuses it unchanged.
- Animation: `playAttackAnim` (:823) plays
  `weaponAnimGroup` segments named by melee attack type,
  chop, slash, or thrust, through `playGroup` segment
  lookup in the actor kf sources. `playerSwingAnim`
  (:586) runs the same path on the player avatar.
  Phase 81 fixes the group names (`bowandarrow`,
  `crossbow`); whether the shipped kf files carry the
  `shoot start` and `shoot release` text keys is not yet
  runtime-verified (see Design, first step under
  Animations).

## Design

### Player draw and release

New draw state in `JvmMwApp`, beside the existing held
flags: `drawingRanged`, `drawSeconds`, `drawWeapon`,
`drawAmmoId`, a flag for which held source began the
draw, and `drawBlockedLogged`. A `rangedWeapon()` helper
mirrors `meleeWeapon()`: the worn CarriedRight object when
its type is 9 or 10, else null.

- Begin: `playerAttack()` gains a ranged branch ahead of
  the melee path. When `rangedWeapon()` is non-null and
  a matching ammo id resolves (below), it begins the
  draw instead of swinging: `drawingRanged` true,
  `drawSeconds` 0, the avatar tries the draw segment
  (Animations), and no cooldown is spent yet. Calling it
  while already drawing is a no-op, because
  `tickCombatTimers` re-enters `playerAttack()` on its
  existing held-repeat cadence. When a ranged weapon is
  worn but no matching ammo exists, `playerAttack()`
  does nothing at all: no fist fallback, no cooldown
  spend, and one latched log line saying no arrows or
  bolts are carried, reset on release of the input.
- Holding: `tickCombatTimers` checks the draw first.
  While drawing it accumulates `drawSeconds` by the
  frame delta and never auto-repeats a swing. If a pane
  opens mid-draw (`currentName` not "-"), the draw is
  cancelled with no shot, no ammo spent, and no cooldown
  spent. Cell changes clear the draw through the same
  cancel path.
- Release: the existing keyUp for **F** and touchUp for
  left click each gain one hook: if the draw source that
  began this draw is the one going up, `releaseShot()`
  fires and clears the draw. A tap therefore spends one
  frame at most in the draw, so its elapsed time is
  near 0 and its draw fraction is the phase 81 minimum.
  Aim is the look direction at release, pitch included,
  not at draw begin, so the player can track a moving
  target while holding.
- `releaseShot()` re-checks the melee guards (cell
  loaded, not loading, no pane). It computes
  `draw = CombatRules.drawStrength(drawSeconds, 0,
  CombatRules.attackCooldownSeconds(drawWeapon.weaponSpeed))`,
  so full draw arrives after `1 / weaponSpeed` seconds
  (dead speeds count as 1), the same base phase 80 uses
  for swing cooldowns. It builds the player `Fighter`
  exactly as the swing path does (skill now Marksman via
  phase 81 `weaponSkillFor`, `attackStrength` set to the
  draw), charges `attackFatigueCost` to
  `playerVitals.fatigue` clamped at 0, spends the
  cooldown `attackCooldownSeconds(weaponSpeed)`, consumes
  one ammo unit, computes raw damage with
  `rangedDamage(weapon, ammoObject, draw, strength)`,
  and spawns the projectile. Holding the input after a
  shot starts a fresh draw when the cooldown expires,
  through the existing repeat path.

### Ammo lookup and consumption

Consumption happens once, at release, never at impact
and never at draw begin, so a cancelled draw is free.

- Lookup for a bow (type 9) needs an owned `WEAP` record
  of type 12; a crossbow (type 10) needs type 13, per
  phase 81 `ammoTypeFor`. Candidate order is
  deterministic: the worn `SLOT_AMMUNITION` item first
  when it matches and its owned count is over 0, else the
  first matching id in `playerCounts()` iteration order.
  Best-by-damage rating across arrow kinds is deferred;
  the first-match rule is the stated v1 simplification.
- Consumption calls the existing `consumeLootUnit(id)`,
  then `EquipRules.prune` semantics already inside that
  path sync the worn slot if the last unit went. The
  resolved ammo object is kept for the damage numbers, so
  the order is resolve, compute, spawn, consume, or the
  projectile stores the precomputed raw damage (below)
  and consumption order does not matter afterwards.

### Projectile flight, swept collision, pooling

New class `render/ProjectilePool.java`, owned by
`CellSceneBuilder` and stepped beside the mannequin
update with the app's combat `Random` and the fresh
player `Fighter` handed in, the same hand-off shape
phase 80 uses for pending player damage. New pure class
`render/ProjectileMath.java` holds the testable float
math with no Bullet or GL references. All flight state
is GL coordinates (y up), matching the eye and forward
vectors `playerAttack` already passes to `meleeTarget`.

- Pool: 64 preallocated slots. Each slot carries float
  position and velocity, age, path length travelled, raw
  damage, the attacker snapshot fields the impact roll
  needs (skill, Agility, Luck, Strength, fatigue term,
  weapon weight, draw), the shooter kind (player, or the
  `NpcActor`), one lazily built visual `SceneNode`, and
  an active flag. Spawning and stepping allocate nothing:
  no vectors, boxes, or nodes per shot or per frame; the
  pool reuses slot fields and scratch objects in the
  `BulletWorld` style. A spawn with no free slot is
  refused and logged once per `releaseShot`; at 64
  concurrent arrows that refusal is unreachable in normal
  play and exists to bound memory.
- Visual: on first use a slot builds its node from the
  ammo record's model through the existing loose-item
  node path; a missing model leaves an invisible node
  and flight continues. Each step orients the node along
  the velocity with reused scratch matrices, then hides
  it on despawn. Cell unload clears every slot and
  removes the nodes, hooked where the builder already
  drops cell actors.
- Step, per active slot and frame `dt`: age and path
  length accumulate; `vel.y -= PROJECTILE_GRAVITY * dt`
  (phase 81 constant, not `BulletWorld.GRAVITY`); the new
  position is `pos + vel * dt`. Flight is tested as the
  whole segment from old to new position, so a fast
  arrow cannot tunnel at low frame rates: world
  fraction `fW` comes from a new `BulletWorld` sweep
  wrapper holding one shared small sphere shape and one
  `SweepHit` scratch, calling
  `physics.sweepCenters(from, to, PROJECTILE,
  WORLD | HEIGHT_MAP | ACTOR, 0, shape, 0, 0, hit)`;
  actor fraction `fA` is the minimum over living actors
  of `ProjectileMath.segmentAabbFraction` against each
  actor's placed-node AABB (scratch box filled by
  `collectAabb`, as `closestHit` does), plus the player
  box when the shooter is not the player: the player
  avatar placed AABB when valid, else feet plus or minus
  `BulletWorld.RADIUS` horizontally and `HEIGHT`
  vertically. Dead actors are skipped. The shooter is
  skipped while `pathLength < 64` units
  (`ProjectileMath.OWNER_IGNORE_DISTANCE =
  64.0`), so the spawn point inside the shooter's own
  box cannot self-hit, and point-blank enemy hits still
  register from the first step.
- Impact: when the smaller of `fW` and `fA` is at most 1,
  the slot advances to that fraction point and despawns
  after resolving. Actor wins ties (`fA <= fW`). A world
  impact despawns with no damage and no pickup: shot
  ammo is gone, as in OpenMW cleanup. An actor impact
  resolves through Impact resolution below, then
  despawns. A slot with no impact continues. Hard
  lifetime, checked away from impact: despawn silently
  at age over 5.0 seconds or path length over 6000
  units, so no slot can leak.
- Spawn: player shots start at the eye offset 48 units
  along the look direction, velocity along the full look
  direction at `projectileSpeed(draw, false)`. NPC shots
  start at the actor chest position built from the same
  feet conversion, aimed per NPC archers below.

### Impact resolution

Resolution runs synchronously inside the pool step, at
impact, never at release. Raw damage and the attacker
snapshot were frozen in the slot at release.

- Player shooter: a new `NpcMannequin.rangedStrike`
  mirrors `playerStrike` line for line (unaware and
  critical from a passive NPC victim, `alwaysHit` from
  `DebugVars.balancedCombat`, damage, hostility on a
  landed hit, hit animation, death) except it calls
  phase 81 `resolveRanged` with one impact roll from the
  app `Random`, and it charges no fatigue to anyone:
  the player paid `attackFatigueCost` at release, and
  the block-fatigue line of `playerStrike` is always 0
  here. A dice miss at impact deals nothing and does
  not aggro the victim, exactly as a missed swing does
  not. Death reuses `kill`, so NPC corpse loot and
  creature removal are unchanged; the app sets
  `enemyTarget` and `enemyBarLeft` from a landed hit,
  the same two fields the melee path sets, so
  `syncEnemyBar` refreshes the bar with no HUD work.
  The strike outcome reaches the app log line through a
  pending drained result on the mannequin, the
  `pendingPlayerDamage` pattern in reverse.
- NPC shooter: the mannequin builds its attacker
  snapshot from `(rangedWeaponObj, ammoLeft)` gear
  cached below, calls `resolveRanged` against the fresh
  player `Fighter` handed in for this frame (unaware
  false, critical false), and adds any damage to
  `pendingPlayerDamage` for the existing drain. A
  shield never blocks the arrow; armor still reduces it
  through phase 79 `reduceByArmor` inside `resolve`.
  Player death and respawn are unchanged.
- Bystanders: any living actor box can be hit by any
  arrow, player or NPC. OpenMW restricts NPC arrows to
  designated combat targets; this port has no such
  target list (actors only fight the player), so the
  stated v1 rule is first box touched wins, whoever
  shot. A player arrow that strikes a passive NPC is
  the unaware case above; an NPC arrow that strikes a
  third party damages it without changing its
  hostility toward the player.

### Animations

First step, before wiring anything: probe the shipped
actor kf sources for the `bowandarrow` and `crossbow`
groups and their `shoot start`, `shoot release`, and
`shoot attach` text keys (the debug kf dump used in
earlier animation work), and record what exists in the
implementation notes. The wiring then follows, in order:

- `NpcMannequin` gains a ranged segment player sharing
  the `playGroup` lookup: the group from phase 81
  `weaponAnimGroup(weaponType)`, start key `shoot
  start`, stop key `shoot release`. At draw begin it
  tries that segment on the avatar (new
  `playerRangedAnim(weapon)`, beside `playerSwingAnim`)
  or on the NPC archer; at release it tries the
  follow-through segment (`shoot release` to `shoot
  follow stop`) when the group has one.
- Fallback chain when a group or key is missing:
  try (`shoot start`, `shoot max attack`), then no
  animation at all. Firing never waits on the
  animation: release fires on input release at the
  timer draw fraction, not on a `shoot release` text
  key, and a missing clip changes nothing mechanical.
  That decoupling is the stated deviation from OpenMW,
  the same simplification phase 80 made for swing
  cooldowns. The avatar bow mesh in hand is verified
  in the in-game pass; an invisible avatar swing was
  acceptable in phase 80 and stays acceptable here.

### NPC archers

Creatures never enter this path: `cacheNpcGear` runs
for NPC records only, and their `rangedWeaponObj` stays
null, so creature actors keep the phase 80 melee step
unchanged.

- Cache: `cacheNpcGear` additionally records the first
  inventory weapon of type 9 or 10 as
  `rangedWeaponObj`, the first matching ammo id by
  `inventory` order (arrow type 12 for a bow, bolt type
  13 for a crossbow, per phase 81 `ammoTypeFor`) as
  `ammoItemId`, and its `inventoryCounts` value as
  `ammoLeft`. The ranged skill comes through the same
  `npcSkill` path as melee, now returning Marksman
  (23) for the 52-byte records and the existing
  fallback otherwise. Recording the ammo id matters:
  firing decrements both `ammoLeft` and
  `npcRecord.inventoryCounts[ammoItemId]`, so corpse
  loot built later from the counts cannot resurrect
  spent arrows.
- Combat step: in `combatStep`, before the chase branch,
  an actor with a ranged weapon and `ammoLeft` over 0
  shoots from beyond melee strike range. Conditions:
  horizontal distance over strike range (reach plus
  actor radius, as today) and at most the 4096 leash,
  line of sight clear (`BulletWorld.blockedSegment`
  from actor chest to player chest), player inside the
  actor's 60 degree arc, and cooldown ready. The actor
  then stands and faces the player with the existing
  `beginStand` and `turnToward`, ticks the existing
  `attackCooldownLeft`, and on fire: draws at full
  draw 1.0 (deterministic; OpenMW rolls a random draw
  per shot, deferred here), aims at the player chest
  point in GL with no lead and no gravity compensation
  (a strafing player dodges, as in OpenMW), spawns at
  `projectileSpeed(1.0, false)` with raw damage from
  `rangedDamage(rangedWeaponObj, ammoObject, 1.0,
  strength)`, plays the draw segment try, sets the
  cooldown to `attackCooldownSeconds(weaponSpeed)`,
  and decrements ammo as above.
- Fall-through: with no ammo, no line of sight, or the
  player inside melee strike range, the actor runs the
  existing chase and melee strike exactly as today
  (melee weapon when cached, else hand-to-hand). Aggro
  rules are unchanged: a passive NPC archer stays
  passive until a player hit lands on it, by arrow or
  swing; this phase adds no ranged aggro radius.

### Debug and readouts

Shots always fly; only impact damage follows the
existing combat debug switches at the resolve call sites,
as melee does today. The F3 perf line gains
`shots=<active>` from the pool active count, so a stuck
slot is visible beside `bodies=`. No HUD ammo counter:
the inventory pane already shows counts, and a worn
ammo label is a later HUD item if wanted.

## Files to touch

- `core/src/main/java/io/github/jvmmw/JvmMwApp.java`:
  draw state fields, `rangedWeapon()` and ammo lookup,
  begin, hold, cancel, and release hooks on keyUp and
  touchUp, `tickCombatTimers` draw branch, release
  fatigue and cooldown spend, pool spawn calls, impact
  log and enemy-bar hand-off, F3 `shots=` readout.
- `core/src/main/java/io/github/jvmmw/render/NpcMannequin.java`:
  `rangedStrike`, NPC-shooter impact resolution into
  `pendingPlayerDamage`, `cacheNpcGear` ranged fields,
  archer branch in `combatStep`, ranged segment player
  and `playerRangedAnim`.
- `core/src/main/java/io/github/jvmmw/render/CellSceneBuilder.java`:
  owns the `ProjectilePool`, step and spawn
  pass-throughs, clear on cell change, active count for
  the F3 readout.
- `core/src/main/java/io/github/jvmmw/render/ProjectilePool.java`
  (new): slot pool, flight step, world sweep plus actor
  AABB test, visuals, synchronous impact dispatch,
  lifetime caps.
- `core/src/main/java/io/github/jvmmw/render/ProjectileMath.java`
  (new, pure): `segmentAabbFraction`, owner-ignore
  distance and predicate.
- `core/src/main/java/io/github/jvmmw/render/BulletWorld.java`:
  one projectile sweep wrapper over the private physics
  world, reusing one sphere shape and one `SweepHit`
  scratch.
- `docs/combat-ranged.md`: point its slices at phases 81
  and 82 as the landed spec pair.
- Tests: `core/src/test/java/io/github/jvmmw/render/ProjectileMathTest.java`
  (new). `CombatRules` itself is untouched here; phase
  81 lands first.

## Tests

- Unit, `ProjectileMath`: segment from (0,0,0) to
  (10,0,0) against box min (4,-1,-1), max (6,1,1) gives
  fraction 0.4; the segment above the box gives -1 (no
  hit); a segment starting inside the box gives 0; a
  segment travelling in negative x from (10,0,0) to
  (0,0,0) against the same box gives 0.4; a grazing
  segment along the box face (y equal to the max y)
  hits. Owner predicate: shooter at path length 63.9 is
  skipped, at 64.0 is not; a non-shooter is never
  skipped by it.
- `:core:test` passes and `gradlew.bat compileJava` is
  clean, as in phase 80.
- In-game (the chunk's manual pass): work from the
  debug console item grant if the test cells hold no
  bow and arrows. Seyda Neen exterior: equip bow and
  arrows, hold **F** and release: an arrow arcs and
  lands where aimed, the ammo count drops by one, and
  `shots=` returns to 0 after a miss. Tap **F**: the
  shot still fires, slower and weaker. Hold past full
  draw: the shot is at full speed and damage. Unequip
  the arrows: holding **F** logs the refusal once, fires
  nothing, and does not punch. Open a pane mid-draw:
  the draw cancels and no ammo is spent. Shoot a wall
  at point-blank and at maximum speed from far off: no
  tunneling, no damage.
- In-game combat: Addamasartus or Seyda Neen: hit a
  creature with an arrow: the enemy bar shows, damage
  lands through armor, and killing it removes it. Hit a
  passive NPC: first landed arrow takes the unaware
  critical case, the NPC turns hostile, and killing it
  opens corpse loot with the spent arrow already gone
  from the counts. Equip a shield as the defender
  against an NPC archer: arrows are not blocked.
  Strike an NPC carrying bow and arrows until it turns
  hostile: beyond melee reach it stands, plays the
  shoot segment when the kf probe found one, and
  returns fire at full draw until its ammo runs out,
  then falls back to chase and melee. Creatures in the
  same cells still chase and strike in melee only.
  Let an archer kill the player: message, refill, and
  respawn behave as in phase 80.
- Frame cost spot check at Seyda Neen with a volley in
  flight: each shot costs one world sweep plus one
  AABB test per living actor per step, never a full
  world query per frame, and the F2 numbers do not
  regress against the phase 80 baseline.

## Out of scope

Thrown-weapons firing (phase 81 formulas are ready; the
input and consumption path differs because the thrown
weapon itself leaves the worn slot, so it lands as its
own slice after bows prove out); creature ranged
attacks; spell projectiles delivering effects; sounds
(no sound hooks exist yet, as in phase 80); arrow
sticking, ground pickup, and the 25 percent victim-store
recovery chance; homing, target lead, and gravity
compensation in NPC aim; random NPC draw fractions;
best-ammo rating across arrow kinds; ranged aggro
radii and backing-away archer positioning; weapon
condition wear; animation-text-key-gated release (the
timer draw decoupling above); a HUD ammo counter.

## Checklist

- [x] Shoot segment tries wired with the fallback chain
  (kf probe findings not recorded; missing groups or keys
  leave the pose alone and firing never waits on a clip).
- [x] Player draw, hold, cancel, tap, and release wired;
  no-ammo refusal never falls back to fists.
- [x] Ammo lookup and one-unit consumption at release.
- [x] Pooled swept flight: no tunneling, owner ignore,
  lifetime caps, no per-frame allocation.
- [x] Impact damage both directions through phase 80
  paths: enemy bar, death, corpse loot, respawn.
- [x] NPC archers shoot beyond melee reach and fall
  back cleanly; creatures stay melee.
- [x] `:core:test` passes; docs updated. In-game pass
  confirmed by the user (guards fight with sword and shield;
  the Imperial Archer east of Seyda Neen shoots back).
- [x] Committed and pushed after the user confirms
  in-game.
