# Combat ranged: projectiles in flight

Bows, crossbows, thrown weapons, and spell bolts once they leave the
hand. Breakdown of the **Combat ranged** row in
[big-topics.md](big-topics.md). Depends on
[combat core](combat-core.md) for damage and on the melee spec for
weapon data. This is the slice [physics.md](physics.md) section 7
hands to combat: same collision world, new shapes and callbacks.

## Where things stand

- Phase 81 adds the pure ranged numbers to `CombatRules`:
  Marksman (skill 23) for bow, crossbow, and thrown types;
  weapon-plus-ammo chop damage interpolated by draw strength
  under one Strength scale; the draw curve; projectile speeds
  (400–3000, thrown 300–1000) and gravity drop (62.7); and
  `resolveRanged`, the no-block impact roll that honors the
  always-hit debug mode. Thrown damage is formula only so far.
- Phase 82 puts shots in flight. Holding left click or **F**
  with a worn bow or crossbow draws: release fires along the
  look direction at release, pitch included, and a tap is a
  minimum-draw shot. No matching ammo refuses once and never
  falls back to fists. One arrow or bolt is spent at release
  (worn ammunition slot first, else the first matching carried
  kind). Shots fly from a 64-slot pool (`ProjectilePool`):
  each step sweeps the whole travelled segment against world
  geometry (`BulletWorld.projectileSweep`) and actor boxes
  (`ProjectileMath`), so a fast arrow cannot tunnel, gravity
  uses the phase 81 rate, the shooter is skipped for the first
  64 units, and slots park after 5 seconds or 6000 units. The
  F3 dump gains `shots=<active>`.
- Impacts resolve at arrival through the phase 80 paths:
  `rangedStrike` mirrors `playerStrike` (unaware and critical
  on a passive NPC, hostility on a landed hit, death, corpse
  loot, creature removal, enemy health bar), and NPC arrows
  ride `pendingPlayerDamage` to the player. Shields never
  block an arrow; armor still reduces it. A dice miss deals
  nothing and does not aggro the victim.
- Hostile NPCs carrying a bow or crossbow and matching ammo
  stand beyond melee reach and shoot at full draw; out of
  ammo, without line of sight, or inside melee reach they
  chase and strike as in phase 80. Creatures stay melee only.
  The `bowandarrow` and `crossbow` groups try their shoot
  segments with a fallback chain (`shoot start` to
  `shoot release`, then `shoot max attack`, then nothing);
  a missing clip changes nothing mechanical, and release
  fires on input release, not on a text key.
- Phase 84 reuses the same pool for spell bolts: gravity-free
  slots carrying their effect lines as payload, landing in the
  phase 83 instance lists instead of impact damage.
- Still missing on this path: thrown-weapon firing, sounds,
  arrow sticking and pickup, best-ammo rating across kinds, a
  HUD ammo counter, and the headless range probe below.

## Design

- **Ammo is inventory.** A bow needs arrows of a matching kind in
  the shooter's inventory (the `inventory` list NPCs already carry,
  and the take list the player picks up). Shooting consumes one.
  No ammo, no shot, with the same none-at-all message shape the
  debug console already speaks.
- **One projectile body per shot.** A small swept shape stepped each
  physics tick along its velocity, gravity applied per the weapon's
  data. The sweep is the engine-physics module's job, sized for
  fast small bodies the character motor never sees.
- **Impact callbacks.** First contact wins: world geometry stops the
  shot and it falls or sticks per slice rules; an actor contact
  applies damage through core and ends the shot. The shooter's own
  body is ignored for the first heartbeat so a drawn bow cannot hit
  its owner.
- **Spell bolts reuse this path.** The magic spec delivers cast
  spells as projectiles with an effect payload instead of weapon
  damage; the flight, sweep, and impact rules here are shared.
- **Lifetime.** A shot that hits nothing falls, loses energy, and
  despawns after a fixed age or rest. Stuck arrows in walls are a
  later cosmetic slice, not v1.

## Slices

The pure ranged numbers landed as
[phase 81](phases/phase81-ranged-rules.md), and draw, swept flight,
pooling, ammo use, and NPC archers landed as
[phase 82](phases/phase82-ranged-combat.md). Spell-bolt delivery
landed on the same path as [phase 84](phases/phase84-casting.md).
Thrown weapons remain a future slice on the same path.

1. The swept projectile step in engine-physics with unit tests:
   fast body versus thin wall, grazing hits, ignore-owner window.
2. Player bow and crossbow: draw, release, consume ammo, one arrow
   in flight at a time until the step is trusted.
3. Thrown weapons and actor archery, once combat AI picks targets.
   Spell-bolt delivery landed with the magic spec (phase 84).

## Controls and readouts

- `jvmmw.debug.combat=0` (core) stops impact damage; shots still fly.
- F3 gains `shots=<in flight>` so a stuck projectile is visible in
  dumps the way `bodies=` already is.
- A headless probe mirrors the walk `probe`: fire at a marked range
  spot and print impact point and damage dealt.

## Checks before calling it done

- Unit tests: no tunneling at maximum bow speed, owner immunity
  window expires, resting shots despawn, a spent arrow deals no
  damage.
- In game: arrows arc under gravity, hit actors and terrain where
  aimed, ammo count drops per shot, empty quivers refuse to fire,
  spell bolts from the magic spec fly the same path.
- Frame cost measured at Seyda Neen with a volley in flight; each
  shot is a handful of sweeps, never a full world query per frame.

## Non-goals

Arrow sticking and retrieval, ballistic drop tuning data beyond
what the weapon record carries, homing or guided shots, shooting
from horseback (no horses), and voice lines for archery.
