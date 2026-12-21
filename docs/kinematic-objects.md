# Kinematic moving objects

Moving platforms, lifts, and animated mod objects that carry or
push the player. Breakdown of the **Kinematic moving objects** row
in [big-topics.md](big-topics.md). The design sketch lives in the
future section of [next-topics.md](next-topics.md); this spec makes
it a big topic with slices.

## Where things stand

- The physics engine already supports kinematic bodies:
  `BodyConfig.kinematic`, `PhysicsWorld.setKinematicTarget`, and a
  character motor that rides moving platforms and separates from
  them. None of it is fed by moving game objects yet.
- Doors and taken items stay static collision objects whose
  transforms are synced per frame (`syncFollowers`). A swinging
  door is a static body teleported, not a kinematic body stepped.
- Nothing in the game moves an object on a path today. Animated
  scenery from mods has no physics at all.

## Design

- **One body per moving object.** The triangles `BulletWorld`
  already cooks for a placed object become a kinematic body when
  the object is marked moving. Static objects keep today's path.
- **Motion comes from one driver.** A node moves by its controller,
  by script, or by a authored path, then calls
  `setKinematicTarget` with the new world matrix each frame. The
  physics step derives velocity from the matrix delta, so the
  player is carried or pushed by the engine's own rules.
- **Doors graduate here.** A swinging door becomes slice two's
  proof: same visual swing, but its body steps kinematically
  instead of teleporting, so it can push without tunneling.
- **Sleep when still.** A kinematic body with no new target is
  parked like a static one. Cost is charged only while moving.

## Slices

1. One test platform on a debug path: the player motor rides it,
   steps off, and is pushed without tunneling. Headless motor tests
   cover the carry first.
2. Doors move to kinematic bodies. Cell swaps re-seat them like
   static bodies do today.
3. Script- or controller-driven mod objects, once the scripting
   row can move things. Until then, authored paths only.

## Controls and readouts

- `physics.bodies` (engine console) already reports kinematic
  counts; F3 gains nothing new unless a slice proves it needs it.
- `jvmmw.debug.kinematic=0` freezes all kinematic motion for A/B
  testing against static behavior.

## Checks before calling it done

- Unit tests in engine-physics: platform carries the capsule,
  fast platform pushes without tunneling, a stopped platform is
  walkable ground.
- In game: ride a lift end to end, stand on a moving platform
  through a cell border moment, swing a door into the player
  without clipping through.
- Frame cost measured with several movers live; parked bodies
  cost nothing.

## Batch next26 note (Dec 2026)

Game platforms and lifts shipped **without** kinematic bodies,
matching upstream: placed objects keep static collision bodies,
scripts teleport them, and riders standing on a platform are
moved by the same script diff first (`Move`/`MoveWorld` carry,
player only in v1). The design above remains the future route
for animated mod objects, NIF controllers, and Lua movers.
`jvmmw.debug.kinematic=0` landed as the freeze gate for the
script route (scripts run, application skipped). The engine
console count for kinematic bodies is `physics.stats`
(`data.kinematic`), not `physics.bodies` (the body list).

## Non-goals

Rigid-body ragdolls, vehicles, hand-carried physics objects, and
dynamic (mass-having) bodies the player can throw. Those are the
mod-physics future beyond this spec, and each needs its own slice
decision.
