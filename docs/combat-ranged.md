# Combat ranged: projectiles in flight

Bows, crossbows, thrown weapons, and spell bolts once they leave the
hand. Breakdown of the **Combat ranged** row in
[big-topics.md](big-topics.md). Depends on
[combat core](combat-core.md) for damage and on the melee spec for
weapon data. This is the slice [physics.md](physics.md) section 7
hands to combat: same collision world, new shapes and callbacks.

## Where things stand

- Bullet already has a `PROJECTILE` collision group, and world
  bodies accept `ACTOR | PROJECTILE` masks. No projectile body is
  ever created.
- The physics engine module has a push impulse path for dynamic
  bodies (`pushDynamic`) and ray and sweep queries the motor uses.
  A fast small body needs a swept test instead, because a per-frame
  step tunnels straight through thin targets.
- Weapon meshes exist, including bows and bolts as placeable,
  takeable items. Ammunition is not tracked anywhere; there is no
  inventory count for arrows or bolts.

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

1. The swept projectile step in engine-physics with unit tests:
   fast body versus thin wall, grazing hits, ignore-owner window.
2. Player bow and crossbow: draw, release, consume ammo, one arrow
   in flight at a time until the step is trusted.
3. Thrown weapons and actor archery, once combat AI picks targets.
   Spell-bolt delivery joins when the magic spec lands.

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
