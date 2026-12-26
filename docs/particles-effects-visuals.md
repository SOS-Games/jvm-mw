# Particles and effect visuals

Short-lived billboard effects: spell hits, rain, dust, splashes.
Breakdown of the **Particles and effect visuals** row in
[big-topics.md](big-topics.md). Consumers come first in the slices;
the system itself stays generic so each consumer brings one emitter.

## Where things stand

- Slice 1 landed (batch-next28): pooled spell-hit bursts fire at
  every existing impact point, with the upstream emitter maths
  (cone shooter, grow/fade sizing, gravity) and a hard pool cap.
  Bursts use the shipped glow-flash octahedra scaled per particle
  instead of billboard quads — a written deviation from the
  billboard sketch below, kept until a consumer needs sprites.
- Spell effect records now parse their VFX fields (hit/cast/area
  statics, sounds, glow colour); the burst tint reads the glow
  colour. Cast/area/bolt NIF playback remains deferred.
- NIF particle emitters: the parser now retains everything it
  used to discard (controller, data arrays, modifier chains;
  P1). Point playback shipped on top (`NifParticleRules`
  definitions + `NifParticlePlayer`): projectile-hit bursts
  spawn from the effect's hit-statics NIF (mHit, else
  VFX_DefaultHit), ash/blight/blizzard weather binds its effect
  NIF (ashcloud/blightcloud/snow), and static placed instances
  attach a player per particle node (torches and braziers).
  Provisional constants remain the fallback wherever no emitter
  data binds. Played: rate, box spawn, cone velocity, lifetime,
  grow/fade, wind/point gravity, constant colour, stored
  seeding. Retained but not played: colour-key curves (the
  parser still discards NiColorData keys), particle bombs,
  rotation modifiers, colliders, spawn-on-death, PSys records
  (unreachable in Morrowind-version files), textured billboards
  (texture tints the octahedra this slice). Ambient players
  spawn once at the placement pose, so animated placements do
  not carry their particles. Nothing here is verified in game
  yet (GL check pending).
- The combat magic spec applies effects with no visuals and lists
  particles as out of scope there. This spec is that scope.
- Water already has its own shader motion and reflection targets.
  Splashes and rain ripples are named water extras, not this spec's
  first slice.

## Design

- **One pooled emitter type.** An emitter owns a fixed pool of
  billboards (position, velocity, life, size, tint), drawn as one
  instanced quad batch through the engine-3d list like any mesh.
  No per-particle allocation; dead particles park at zero scale.
- **Emitters are data plus a trigger.** Each effect kind names a
  texture, a lifetime range, a spread, and a gravity factor. Game
  code fires an emitter at a point with a strength; the pool does
  the rest. The same kind always looks the same.
- **Soft round sprites only in v1.** Round soft-alpha quads with a
  generated texture. Shaped sprites and mesh particles wait until a
  consumer proves it needs them.
- **Depth behavior follows the world.** Particles depth-test against
  the terrain like everything else, render in the alpha pass order,
  and skip the reflection pass until far chunks join it (the same
  rule far statics follow).

## Slices

1. The pooled emitter and one consumer: spell impact bursts from
   combat magic. Prove cost and look with a debug fire command.
2. Ambient weather particles: rain streaks tied to the one-extra-weather
   slice, dust motes in interiors.
3. Water splashes on entry and hits, then shaped sprites if a
   consumer asks.

## Controls and readouts

- `jvmmw.debug.particles=0/1` turns emission off without touching
  the game rules behind it.
- F3 gains `particles=<live count>` so a leak shows in dumps.
- The fire command takes an effect kind and a spot, in the style of
  the walk `probe` command.

## Checks before calling it done

- Unit tests: pool never grows past its cap, dead particles cost
  nothing, lifetime expiry is exact.
- In game: bursts at spell impacts, no glowing boxes through walls,
  rain looks right against the sky, frame cost flat with a burst
  volley in flight.
- `glError=0` on F3 with particles on, as with every other pass.

## Non-goals

Fluid simulation, smoke that occludes or collides, GPU compute
particles, and weather *types* themselves. This spec owns the
drawing and pooling, not what the weather row decides to emit.
