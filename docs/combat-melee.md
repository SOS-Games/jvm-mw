# Combat melee: weapons and swings

Held weapons, swing animation, and the moment a swing connects.
Breakdown of the **Combat melee** row in [big-topics.md](big-topics.md).
Depends on [combat core](combat-core.md) for damage and death.

## Where things stand

- Weapons exist as meshes with stats now. Phase 79 parses the
  full `WPDT` (chop/slash/thrust damage, speed, reach, health,
  flags); phase 80 swings the player's worn melee weapon
  (types 0..8) or fists, and reads an NPC's first melee weapon
  and shield from its inventory via `EquipRules.slotFor`.
  Leveled inventory entries (the generic guard's random weapon and
  shield lists) roll once per actor at level 1, so guards fight with
  the sword and shield the data intends.
  Bow and crossbow types draw and fire instead (phase 82);
  thrown and ammo types still fall back to fists.
- Holding left click or **F** keeps swinging as each cooldown
  runs out; a single press swings once, immediately.
- Actor swings now animate: creatures play `attack1`–`attack3`
  by attack type, people play their weapon group's segment for
  the rolled attack type (`<type> start` to
  `<type> small follow stop` via `KfFile.playSegment`),
  falling back to fists. Landed hits
  flinch (`hit1`–`hit5`) once per flinch: while a flinch plays,
  further hits do not restart it and the actor does not swing or
  cast out of it. A finished one-shot always hands over to idle
  or walk, so poses from later groups in the animation file
  (death, knockdown, swim) never leak into a standing actor.
  A killed person plays a death
  clip and stays down; killed creatures are still removed at
  once. The swing itself is still a cooldown, a reach and
  front-arc test, one log line, and a fatigue charge — the
  clip plays alongside the instant hit test, with no wind-up
  charge or hit window yet.
- Actors walk through walls and each other still; actor capsules are
  leftover physics work (see [physics.md](physics.md)). Actor
  strikes use the chase step and reach test, not a swing sweep.
  Reach is the weapon reach stat times 128 (`fCombatDistance` in
  Morrowind.esm), measured center to center for both sides,
  with no body radius added on top.
- A damaging player hit shows that actor's health bar at the
  bottom center for three seconds (fading over the last half
  second), OpenMW-style; each new hit refreshes it.
- In third person (**V**), the player body plays the same swing
  clips on your swings. In first person there is still no visible
  body, arms, or viewmodel weapon; the
  [1st person / 3rd person body](big-topics.md) row owns that look.

## Design

- **Weapon data.** Parse the weapon record fields the game needs:
  damage ranges for chop, thrust, and slash where the data carries
  them, reach, speed, weight, and value. One-blade, two-blade, blunt,
  spear, and bow classes follow the record type split the data
  already makes. Unknown fields stay unparsed, not guessed.
- **Player swing, v1 input.** Hold and release, Morrowind style:
  pressing attack starts the draw and picks the swing by aim (high,
  low, forward), releasing swings. Keyboard and mouse share one
  attack verb so remapping later touches one place. With no weapon
  held, a bare-hand swing uses creature-style natural damage.
- **Hit window.** The swing animation group carries its own timing.
  The hit is tested once, at the group's strike moment, by sweeping
  the capsule from the attacker's facing arc: reach from the weapon
  record, arc in front of the body. A wall between attacker and
  target blocks the hit; the Bullet world already answers both
  questions.
- **Actor swings** use the same test and the same damage entry
  point. Their weapon comes from `autoEquip` as today; creatures
  with the `WEAPON` flag use their parsed natural attacks instead.
- **Reactions.** A landed hit plays the target's hit group if the
  data has one, spends fatigue on the attacker, and reports the
  blow to combat AI. No knockback in v1 beyond what the existing
  motor already does to pushed bodies.

## Slices

1. Weapon data parsing with a headless dump command, the way the
   walk `probe` command prints its findings. No swings yet.
2. Player bare-hand and weapon swings against actors and creatures,
   with the hit window and wall blocking. Actor-vs-player hits land
   here too, driven from the debug command until combat AI exists.
3. Actor and creature swings on their own initiative (approach,
   swing, recover), still without target selection; combat AI owns
   choosing the target next.

## Controls and readouts

- `jvmmw.debug.combat=0` (core) disables all damage from swings.
- F3 gains `swing=<group>` while a swing animates, and the last-hit
  line from core gains the kind and amount.
- The attack verb is one debug-mappable action; the current key
  choice is a tuning detail for the implementing phase, not the spec.

## Checks before calling it done

- Unit tests with synthetic geometry: a swing hits inside reach and
  arc, misses behind the attacker, and is blocked by a wall.
- In game: every weapon class swings with its own groups, hits
  connect at the strike moment and not before, misses pass through
  air, walls block, corpses cannot be hit again into standing up.
- Headless `probe`-style walk at a sparring spot confirms actor
  swings never move actors through walls.

## Non-goals

Blocking and parrying with a shield, dual wielding, weapon breaking,
enchanted weapons (magic spec), stealth and sneak attacks, and any
visible player arms. Drawn-weapon poses while walking arrive with
the player body topic, not here.
