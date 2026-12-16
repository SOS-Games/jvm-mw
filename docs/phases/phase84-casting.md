# Phase 84: casting

Status: DONE (implemented and unit-tested; the in-game pass is
the user's to confirm before commit). Follows [phase 83](phase83-magic-data-rules.md),
which supplies the parsed `MGEF`/`SPEL`/`ENCH` tables,
`MagicRules`, and the pure effect-instance tick this phase wires
into the live game. [Phase 82](phase82-ranged-combat.md) supplies
`ProjectilePool` flight, the pending-shot queue, draw input, and
the segment-animation fallback shape. [Phase 80](phase80-melee-combat.md)
supplies strike application, death, the enemy bar, and player
death and respawn. The topic sketch is
[combat-magic.md](../combat-magic.md); slices 2 and 3 there
(target casting, then self and touch) land together here.

## Goal

The player casts spells: **G** casts the selected known spell,
**H** cycles the selection. Magicka is paid at cast start and
the cast chance rolls there, success or failure. Delivery
follows each line's range kind: self lines apply at once,
touch lines need the melee reach arc, target lines fly as a
gravity-free bolt through the phase 82 pool carrying the
effect lines as payload. Landed effects become phase 83
instances on the victim and tick on the actor update for the
player, NPCs, and creatures alike: damage through the same
pools melee uses, heals and restores up, fortify raising the
cap while live. Hostile NPCs cast one known damaging bolt
spell from beyond melee reach on a cooldown. A landed
when-strikes weapon enchantment applies through the same
instance path. Worn constant effects and potion drinking stay
deferred, for the reasons under Out of scope.

Balanced-combat ruling, in one line: under
`DebugVars.balancedCombat` the cast chance still applies and
nothing about spells is guaranteed, because spells have no
delivery hit roll to guarantee (the cast roll is the hit
roll, paid for at cast start), so BBC-ing it would delete the
Destruction check and make low-skill bolt spam dominant.
Magicka regeneration is unchanged either way: +1/s under BBC,
none in vanilla mode, exactly as phases 80-82 left it.

## Current state

Verified in this repo before writing:

- Instances have nowhere to live yet. `NpcActor` carries
  vitals but no effect list, and `JvmMwApp` keeps no known
  spells, ready spell, or cast state. Phase 83 defines the
  storage (`EffectInstance`, `EffectInstances.tick`, fortify
  bonuses on `ActorVitals`); this phase owns the lists and
  every call site.
- Input is fully spoken for except the letters this phase
  takes. `keyDown` binds Escape, F3-F7, R, F (attack and
  draw), V, E, C, TAB, J, and `[`/`]` (`JvmMwApp.java:538-686`);
  movement polls WASD, arrows, Space, and Control (:3760-3785).
  **G** and **H** appear nowhere. Left click attacks and draws
  (:720-756), so the mouse cannot cast without stealing those.
- Cast timing today is frame-held input only:
  `tickCombatTimers` (:1774-1796) runs the attack repeat, and
  `keyUp` for **F** releases a draw (:689-698). A cast key
  needs its own edge latch in the same two handlers.
- The tick homes exist. Actors update in
  `NpcMannequin.update` (:749-833): BBC regen at :774-777, then
  hostility and `combatStep` under the Bullet-ready gate at
  :778-788, then animation. The player ticks in
  `tickCombatTimers`, called from render before the cell
  update (:3392), with strike results drained after it in
  `drainCombatResults` (:1798-1832), whose death branch
  (:1823-1832) refills vitals and respawns. A player killed by
  a ticking instance dies in that same branch; the branch must
  clear instances and bonuses around its `restore()` call.
- `combatStep` (:861-920) is melee in reach, then the ranged
  branch (not a creature, ranged weapon and ammo, distance
  past strike range and inside the 4096 leash, chest-to-chest
  `BulletWorld.blockedSegment` line of sight, 60 degree arc,
  `attackCooldownLeft`) firing through the pending-shot arrays
  (:214-228, `queueShot` :972), then chase. A caster branch is
  the ranged branch with a spell instead of a bow.
- Damage entries all funnel through vitals: `actorStrike`
  (:997) into `pendingPlayerDamage`, `playerStrike` (:1110),
  `rangedStrike` (:1152-1182, hostility on a by-player landed
  hit, death through `kill` :1195-1207), and `rangedHitPlayer`
  (:1185-1193). Spell damage joins the same doors: ticks call
  `vitals.damage` inside `EffectInstances.tick`, and each tick
  home checks `dead()` right after, killing through `kill`
  for actors and leaving the player to the drain death branch.
- Bolts have no payload. `ProjectilePool` slots (:32-54) carry
  position, velocity, raw damage, and the shooter snapshot;
  `spawn` (:121-162) refuses with no free slot and builds the
  ammo visual; `step` (:165) applies `PROJECTILE_GRAVITY`
  (62.7) to every slot and resolves actor hits in
  `resolveActorHit` (:251-268) into `rangedHitPlayer` or
  `rangedStrike`. `CellSceneBuilder.update` drains pending
  shots into the pool after the mannequin update, then steps
  (:622-627); `spawnPlayerShot` (:1101) is the player-shot
  entry. A bolt needs payload fields on the slot, a no-gravity
  step arm, and an impact branch beside `resolveActorHit`.
- Animation segments are generic and unfound. `playGroup`
  overloads (:2947-3014) play any group and text-key segment
  in the actor kf sources; `playAttackAnim` (:1053-1075) and
  `playRangedAnim` (:1027-1044) show the fallback-chain shape,
  and `playerSwingAnim`/`playerRangedAnim` (:619-632) mirror
  them on the player avatar. No cast or spellcast group string
  exists in the render sources (searched). Whether the shipped
  kf files carry a spellcast group is a probe item below, as
  phase 82 did for shoot groups.
- Debug: `DebugVars` has `balancedCombat` (field :101,
  registered :147, dumped :266) and no combat on-off knob
  exists. `snapshotText` already prints `shots=` (:3538) and
  the vitals triple (:3572-3574), the lines the effects count
  joins. The enemy bar refreshes from `enemyTarget` and
  `enemyBarLeft`, set in the app when a ranged result lands
  (`drainCombatResults` :1808-1822).

## Design

### Known spells and input

`JvmMwApp` owns the player's spellbook surface:
`List<String> knownSpells` (lowercase ids), `selectedSpell`
index, and `castKeyHeld` latch. The starter list is resolved
at implementation time with the phase 83 dump: run
`spell` on candidate vanilla ids and hardcode three
single-effect type-0 spells, one per range kind — a
destruction target bolt, a restoration self heal, and a
touch damage spell — lowest computed cost per kind, recorded
in a comment naming the dump run that resolved them. If a
kind has no single-effect candidate in the shipped data, take
the lowest-cost multi-effect spell whose lines are all one
range kind. **G** casts the selection; **H** advances it with
wrap and logs the new selection on the last-action line.
Guards mirror `playerAttack`: cell loaded, not loading, no
pane open (`uiStack` name `-`), player alive, and not
mid-draw (a bow draw owns the hands; **G** during a draw is
ignored silently). **F** and left click are untouched.

Casting is one attempt per key press. `keyDown` for **G**
casts only when `castKeyHeld` is clear, then sets it;
`keyUp` for **G** clears it. Operating-system key repeat
therefore cannot machine-gun bolts, and there is no cast
cooldown timer on the player path. `castKeyHeld` also clears
on cell change, pane open, and death, beside the draw-cancel
paths in `tickCombatTimers`.

### Cast attempt (player)

`castSelectedSpell()` in `JvmMwApp`, in order:

1. Resolve the spell in `loadedCell.spells`. Missing: log
   `unknown spell` and stop. Resolve mgefs from
   `loadedCell.magicEffectsByIndex`.
2. Non-recastable self check: when every line is
   non-recastable (phase 83 `canRecast` over the player list)
   log `cannot recast` and stop unpaid. Only self-range
   spells can trip this in practice; the check runs for any
   selection, as in OpenMW's inflict.
3. Cost through `MagicRules.spellCost`. Magicka under cost:
   log `fizzle: not enough magicka`, spend nothing, stop.
   This is the topic doc's zero-magicka fizzle; a cast that
   passes this gate pays in full even when the roll then
   fails, the shipped game's rule.
4. Pay: `playerVitals.magicka -= cost`. Roll order is
   deliberate: payment at cast start, before the chance roll,
   so a failed cast still costs.
5. Chance through `castChance` with the pre-payment magicka
   (the gate above already passed), school skills from
   `playerStats` via `SCHOOL_SKILL`, Willpower and Luck
   attributes, `CombatRules.fatigueTerm(fatigue,
   baseFatigue)`, and sound and silence aggregates from the
   player instance list. Roll one `combatRng.nextInt(100)`;
   at or over the chance: log `spell failed`, stop.
6. Play the cast segment try (Animations). Firing is
   immediate on this same call; no text key gates it, the
   phase 82 timer-decoupling precedent.
7. Deliver per range kind (below), then log the cast with
   spell id and cost.

Delivery splits the spell's lines by range, dispatching self
first, then touch, then target, as OpenMW inflicts:

- Self lines apply to the player through the mannequin-owned
  player list (Ticking below): create instances with the
  player as caster and target (no resistance roll), then one
  forced tick at dt 0 so applied-once kinds land now.
- Touch lines need a victim: the mannequin's melee pick at
  fist reach (128 units plus actor radius, 60 degree arc,
  reach overhead, the `combatStep` in-range shape at
  :868-869) around the eye and look direction. No victim:
  touch lines fizzle after payment, logged `no target in
  reach`, stated simplification of OpenMW's ray-cast fallback.
  A victim takes instances as below, and a passive NPC victim
  turns hostile on delivery, as a landed swing does.
- Target lines stop at the bolt: spawn through
  `CellSceneBuilder.spawnBolt` at the eye plus 48 units along
  the look direction (the phase 82 player-shot offset),
  velocity along the full look direction at
  `MagicRules.boltSpeed(TARGET_SPELL_MAX_SPEED,
  averageMgefSpeed(all spell lines))`. `TARGET_SPELL_MAX_SPEED`
  is a named constant in `MagicRules` beside the phase 83
  constants; its value is the vanilla `fTargetSpellMaxSpeed`
  GMST default, confirmed against the shipped data at
  implementation time and pinned in the constant's comment
  (no GMST parser exists; phase 83 arithmetic takes the value
  as an argument so its tests do not depend on it). Bolts get
  no gravity. A spell with no target lines spawns nothing.

### Bolt flight and impact

`ProjectilePool` slot gains payload fields, overwritten on
every spawn exactly like the damage fields: `boolean bolt`,
`EsmSpell spell`, `EsmMagicEffect[] mgefs`, and a `byPlayer`
shooter kind already carried by `shooterPlaced == null`.
Arrow spawns clear them (`bolt` false, refs null). The step
applies gravity only to non-bolt slots. `resolveActorHit`
branches first on `bolt`: a bolt impact calls the mannequin
spell path instead of `rangedHitPlayer`/`rangedStrike` — no
hit roll, no armor reduction, no block, because the cast roll
already happened and spell damage is not reduced by armor in
this port (resistance is the spell's armor, rolled at
creation):

- Player caster hits an actor: `NpcMannequin.spellStrike`
  applies the target lines to that actor's list (caster =
  player snapshot), sets hostility on a passive NPC, plays
  the hit animation, and records a pending spell result the
  app drains into `enemyTarget`/`enemyBarLeft` on any landed
  bolt (the ranged drain shape at :1808-1822; a bolt sets the
  bar on impact even though its first damage tick lands next
  update). Killing happens on the tick after, through the
  actor tick below, not at impact.
- NPC caster hits the player: `spellHitPlayer` applies the
  lines to the player list the mannequin owns. No instant
  damage at impact; the player tick applies amounts from the
  player's next `tickCombatTimers`.
- Bolt against the world or lifetime caps despawns silently,
  lines lost, as an arrow's damage is. Area lines (area over
  0) apply to the direct victim only this phase; see Out of
  scope.

NPC bolts spawn through the pending-shot machinery:
`queueShot` gains spell and mgef references in parallel
arrays beside the existing pending fields, and
`drainPendingShots` spawns bolts through the pool's bolt
entry. Player bolts spawn directly in the cast call.

### Instance ownership and ticking

The mannequin owns every live list, matching its role as the
combat-application hub: one `List<EffectInstance>` field per
`NpcActor`, plus one player list with
`tickPlayerEffects(dt, vitals)`, `playerEffectCount()`, and
`clearPlayerEffects()`. The app already hands the mannequin
the player snapshot per frame (`setPlayerFighter`); lists
ride the same hand-off, and `JvmMwApp` never touches an
instance directly. Creation goes through one mannequin entry,
`applyEffectLines(list, lines, mgefs, sourceId, caster,
target)` in `EffectInstances` terms: it rolls magnitudes and
resistances from the mannequin `combatRng`, exactly as phase
83's parallel roll arrays expect.

Actor tick: in `NpcMannequin.update`, after `spendHours` and
the BBC regen (:773-777) and before the Bullet-ready gate,
tick the actor's list at frame `dt` through
`EffectInstances.tick` with the `debug.combat` gate below.
Outside the gate so instances age while an actor waits for
collision, beside regen. Right after the tick, a dead actor
runs `kill(actor)`, places its bound, and continues the loop
(the dead-sweep body at :756-772), so a damage-over-time kill
never reaches `combatStep` that frame. Creature victims die
the same way and are removed by the existing dead sweep.

Player tick: in `tickCombatTimers` after the BBC regen
(:1775-1777), call `tickPlayerEffects`. Damage lands on
`playerVitals` before the cell update; the existing
`drainCombatResults` death branch then respawns as today,
edited to clear the player list and zero the three bonus
fields before `restore()`, and to clear the cast latch. Cell
change clears every actor list with the actors themselves
(they are rebuilt) and clears the player list through the
same builder hand-off that drops pending shots. Ticking
allocates nothing per frame: phase 83's tick is the only
code in the path, and list creation happens at delivery, not
per tick.

### NPC casters

A caster branch in `combatStep` between melee (:870-885) and
ranged (:886-908), NPCs only (`!actor.creature`), mirroring
the ranged branch's stand, turn, arc, and line-of-sight
shape:

- Pick: the first spell in `npcRecord.spells` order that
  resolves in the loaded cell, has at least one target line,
  costs no more than current magicka, and rolls a cast chance
  over 0. School skills come through the existing `npcSkill`
  lookup per school; Willpower and Luck from the record's
  attributes or the snapshot fallbacks. No qualifying spell:
  fall through to ranged and chase unchanged.
- Conditions: horizontal distance past melee strike range
  and inside the 4096 leash, chest-to-chest line of sight
  clear, player inside the 60 degree arc, cooldown ready.
  `castCooldownLeft` is a new `NpcActor` float ticked down by
  `dt` at the top of `combatStep` whenever positive; firing
  sets it to `CAST_COOLDOWN_SECONDS = 2.0` (named constant in
  the mannequin; sparse enough to read as volleys, far under
  phase 80 swing cadence).
- Fire: pay magicka at cast start, roll `castChance` on the
  mannequin rng. Failure spends the magicka and sets the
  cooldown, fires nothing. Success plays the cast segment
  try, then queues the bolt through the pending arrays aimed
  at the player chest in GL with no lead (the `fireRanged`
  aim shape at :937-952). Self and touch lines on the chosen
  spell are ignored by this branch; the pick guarantees a
  target line, and only target lines fly.
- Creatures never enter: their parsed spell lists wait for a
  later slice (Out of scope), so creature actors keep the
  phase 80 melee step unchanged.

### Weapon enchantments on hit

Included, narrowed. The data path is trivial after phase 83:
`EsmObject.enchantId` names an `ENCH` record whose lines are
phase 83 `EsmEffect`s, applied through the same instance
creation as a spell. Charge is the part deferred (Out of
scope), so an enchantment fires on every landed hit this
phase. Rules: only `ENCH` type 1 (when strikes) fires; only
the player's own hits apply it (melee and arrow), because the
NPC-to-player direction needs a pending-lines queue into the
app that does not exist, while the player-as-attacker
direction resolves entirely inside existing call sites:

- Melee: `playerAttack` holds the worn weapon object; after a
  landed `playerStrike`, the app resolves the enchantment and
  calls the mannequin to apply its lines to the victim
  (touch and target lines to the victim, self lines to the
  player, the OpenMW item-cast split). No cast chance roll:
  the physical hit already connected through phase 80.
- Arrows: the pool slot gains the firing weapon reference
  beside the ammo reference, overwritten per spawn;
  `rangedStrike` with `byPlayer` applies the same split after
  a landed hit. NPC shooters skip (their hits ride
  `pendingPlayerDamage` floats only).
- Caster snapshot for resistance uses uncapped chance 100
  (there is no cast roll to scale by). Source id is the
  enchantment id, so refresh-not-stack keys on the item's
  enchantment, and reapplying the same enchantment refreshes
  as a recast spell does.

### Animations

First step, before wiring: probe the shipped actor kf
sources for a `spellcast` group and its text keys (the debug
kf dump), recording what exists beside the phase 82 probe
pattern. The wiring mirrors `playRangedAnim`: a
`playCastAnim(actor, firstRange)` trying, in order, segment
(`spellcast`, `<type> start`, `<type> release`),
(`spellcast`, `start`, `stop`), then the hand-to-hand
(`start`, `stop`) fallback `playAttackAnim` ends on, where
`<type>` is self, touch, or target from the spell's first
line. The player path adds `playerCastAnim` beside
`playerRangedAnim`. Missing groups or keys leave the pose
alone; firing never waits on a clip, the stated phase 82
deviation. The avatar hand pose is an in-game-pass item.
Bolts carry a procedural glow mesh tinted by element (fire
orange, frost blue, shock violet, poison green), with pooled
glow flashes at cast start, touch delivery, and bolt impact
(added after the first in-game pass, which reported no spell
FX and no animation on failed casts; the cast clip now plays
at cast start, before the success roll, as in vanilla).

### Debug gate and readouts

`DebugVars` gains `combat` in the established pattern
(field beside `balancedCombat` :101, `register` writable
:147, `appendDump` line :266): `jvmmw.debug.combat=0` blocks
harmful effect application. The gate passes into every tick
as phase 83's `harmfulOn`: damage kinds subtract nothing
while off, instances still tick and expire, and helpfully
flagged kinds (heal, restore, fortify) still apply, so
healing stays testable with combat damage off, per the topic
doc. Casts still pay and roll; the gate is at application,
not at casting. Balanced combat is untouched by this knob
and vice versa.

F3 gains `effects=<n>` on the vitals line (:3572-3574) only
when the player list is non-empty, and `spell=<selected id>`
beside it always, so the manual pass can see selection and
live count (the topic doc's `effects=<count on player>`).
Cast refusals and outcomes print to the log line the swing
readout uses: fizzle, failed, no target, cannot recast, and
successful casts with spell id and cost.

## Files to touch

- `core/src/main/java/io/github/jvmmw/JvmMwApp.java`: known
  spells, selection, and cast latch; **G**/**H** hooks in
  `keyDown`/`keyUp`; `castSelectedSpell` with payment, roll,
  and dispatch; tick call and latch clears in
  `tickCombatTimers`; death-branch instance and bonus clear
  in `drainCombatResults`; melee enchantment application;
  F3 `effects=` and `spell=`.
- `core/src/main/java/io/github/jvmmw/render/NpcMannequin.java`:
  per-actor and player instance lists, creation entry with
  rng rolls, actor tick and DoT death in `update`, player
  tick hand-off, touch pick, `spellStrike` and
  `spellHitPlayer`, pending bolt arrays, caster branch and
  `castCooldownLeft` in `combatStep`, ranged enchantment
  application, `playCastAnim` and `playerCastAnim`.
- `core/src/main/java/io/github/jvmmw/render/CellSceneBuilder.java`:
  `spawnBolt` pass-through, pending bolt drain, player-effect
  count and clear pass-throughs, starter spell resolution
  needs no builder change (the app reads `loadedCell`).
- `core/src/main/java/io/github/jvmmw/render/ProjectilePool.java`:
  bolt payload and weapon fields on the slot, bolt spawn
  entry, gravity skipped for bolts, impact branch to the
  spell path, enchantment application hand-off.
- `core/src/main/java/io/github/jvmmw/debug/DebugVars.java`:
  the `combat` knob (field, register, dump line).
- `core/src/main/java/io/github/jvmmw/esm/MagicRules.java`:
  `TARGET_SPELL_MAX_SPEED` constant only (phase 83).
- `docs/combat-magic.md`: point its slices at phases 83 and
  84 as the landed spec pair.
- Tests: none new. The tick, application, and formulas are
  unit tested in phase 83; this phase adds wiring whose
  homes (mannequin, app, pool step) have no simulation
  harness, as phase 82 recorded. The manual pass below is
  the check, beside a green `:core:test`.

## Tests

- `:core:test` passes and `gradlew.bat compileJava` is
  clean, as in phases 80-82. Phase 83 numbers stand: cost
  charged once at cast start, failed roll still paid, bolt
  delivers its lines on impact only, instances expire on
  schedule, reapplying refreshes instead of stacking.
- Implementation step, before wiring input: run the phase 83
  `spell` dump and pin the three starter ids (target bolt,
  self heal, touch damage) in code with the dump recorded in
  a comment; run `kf` on the actor sources and record the
  spellcast probe result in the implementation notes.
- In-game player pass (Seyda Neen or Addamasartus): **H**
  cycles the three starters with the selection logged and
  `spell=` in F3. **G** on the bolt spell: magicka drops by
  the dumped cost at once (a failed roll still shows the
  spend), a bolt flies flat with no gravity drop, hits in
  the enemy bar, and ticks the victim down; holding **G**
  fires once per press. Drain magicka below cost: **G**
  fizzles and spends nothing. **G** on the heal: health
  rises over its duration and `effects=` counts down to
  absent at expiry. **G** on the touch spell out of reach:
  paid, logged, nothing lands; in reach and arc: the victim
  takes the burn and turns hostile. A pane opened with **G**
  held casts nothing further.
- In-game combat pass: a bolt killing a creature removes it;
  a bolt killing an NPC leaves a lootable corpse with no
  resurrection. An NPC with a known bolt spell (from its
  parsed spell list) stands beyond melee reach, casts on
  the 2 second cooldown with line of sight, and falls back
  to chase when the player closes or breaks sight; its
  magicka visibly limits casts (no cast at under cost).
  Creatures keep melee only. Let an NPC bolt kill the
  player: message, refill with an empty effect list and no
  fortify bonus, and respawn behave as in phase 80.
  `jvmmw.debug.combat=0`: harmful ticks deal nothing on
  player or NPCs while the heal starter still restores.
  With a when-strikes enchanted weapon from the shipped
  data (resolved through the dump's enchantment lines):
  landed melee and arrow hits add the burn without a cast
  roll, refresh on re-hit, and a missed swing adds nothing.
- Frame cost spot check with several instances ticking on
  the player and nearby actors plus bolts in flight: F3
  `effects=` tracks the player list, `shots=` returns to 0
  after impacts, and no per-frame allocation shows in the
  phase 82 F2 baseline comparison.

## Out of scope

Worn constant-effect enchantments, deferred because applying
them means scanning worn slots every frame in two owners
(app worn state, mannequin actors) and reversing bonuses on
unwear, while constant effects never drain charge so nothing
forces the slice. Potion and ingredient drinking through
instances, deferred because `UseRules` keeps its instant
midpoint path and switching it touches the inventory use
flow and ingredient rolls for no combat gain; the parsed
lines are ready when that slice comes. Enchantment charge
in all forms (no per-instance charge store exists; worn and
carried items are ids here), including the Enchant-skill
cost adjustment. NPC-dealt weapon enchantments (needs the
pending-lines queue named above). Area-of-effect
explosions (no area query over actors exists in the pool
step; direct-victim only). Reflect and spell absorption
(their aggregates parse and persist but nothing triggers
them). Drain, absorb, and attribute or skill kinds beyond
phase 83's applied subset. Creature casters (spell lists
parsed in phase 83; creature cast groups and attack shapes
differ). Touch ray-cast fallback past reach, homing and
target lead on bolts, underwater casting rules, spell
making, and any spellbook UI beyond the log line and F3.

## Checklist

- [x] Starter spell ids resolved through the phase 83 dump
  and pinned; kf spellcast probe recorded.
- [x] Player **G**/**H** casting: payment at cast start,
  roll, fizzle unpaid under cost, one cast per press.
- [x] Self, touch, and target delivery, touch reach using
  the melee pick shape; bolt payload with no gravity.
- [x] Instances tick for player, NPCs, and creatures;
  DoT deaths for actors and player through existing paths;
  fortify caps and clamps live.
- [x] NPC casters beyond reach on cooldown with line of
  sight; creatures stay melee.
- [x] When-strikes enchantments on the player's landed
  melee and arrow hits; charge deferred as recorded.
- [x] `debug.combat=0` gates harmful ticks only; F3 shows
  `effects=` and `spell=`; BBC cast-chance ruling above.
- [x] `:core:test` passes; docs updated.
- [ ] In-game pass still outstanding; to be confirmed by
  the user before commit.




