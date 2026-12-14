# Combat melee: weapons and swings

Held weapons, swing animation, and the moment a swing connects.
Breakdown of the **Combat melee** row in [big-topics.md](big-topics.md).
Depends on [combat core](combat-core.md) for damage and death.

## Where things stand

- Weapons exist as meshes only. `WEAP` records are placeable and
  takeable, and NPC inventory auto-equips through `autoEquip`, with a
  weapon body part (`PRT_WEAPON`) and a Weapon Bone in the skeleton.
  No weapon stats (damage, reach, speed) are parsed.
- `playGroup` can play any named group already. Only idle and walk
  groups are used; the attack, swing, and hit groups in the `.kf`
  files are never requested.
- Actors walk through walls and each other still; actor capsules are
  leftover physics work (see [physics.md](physics.md)).
- The player has no visible body or arms, so a player swing has no
  mesh to animate in v1. The [1st person / 3rd person body](big-topics.md)
  row owns that look; melee hit checks do not need it.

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
