# Physics (Bullet walk, drop the custom tracer)

This is a **big topic**, not a phase. Do **not** implement from this file. Split **one** sub-row into [next-topics.md](next-topics.md), then spec that slice after the user picks it. The leftover stays here and in [big-topics.md](big-topics.md). **(1) is several specs**, not one.

OpenMW pin: **openmw-0.51.0** (`f4bec41444214a7903bebd178389ca22ca13f646`).

Align with `apps/openmw/mwphysics/movementsolver.cpp` (`move`, `traceDown`, slide), `apps/openmw/mwphysics/stepper.cpp`, `apps/openmw/mwphysics/constants.hpp` / `components/misc/constants.hpp` (`sStepSizeUp` 34, `sStepSizeDown` 62, `sMaxSlope` 46, `sGroundOffset` 1, gravity), `apps/openmw/mwphysics/collisiontype.hpp` (player hits **World** + **HeightMap**, not actors), `apps/openmw/mwphysics/heightfield.cpp`, `apps/openmw/mwphysics/trace.cpp` (Bullet convex sweep / ray), and `components/nifbullet/bulletnifloader.cpp`. Do **not** port `mtphysics` (threaded world) or a second Recast.

## Do not touch nav

Recast, Detour, sqlite `navmesh.db`, F6 overlay, and the Phase 44 patch pass **stay as they are**. They are working. This work replaces **player movement**, not the walkable carpet.

While the player is on Bullet, Recast gathers shack tris from a `CollisionTris` snapshot of `CollisionMesh` placements. Do not change Recast config, tile size, Detour queries, or gap detection.

## What Town has now

WASD is a Bullet capsule vs land and object triangles ([phase 48](phases/phase48-bullet-walk.md)). Same numbers as OpenMW’s stepper (eye 96, capsule 128×30, step 34/62, slope 46°, gravity 627). NPC feet snap TES Z from a Bullet down hit ([phase 49](phases/phase49-npc-bullet-stick.md)). They still walk through shacks. Recast gathers shack tris from a `CollisionTris` snapshot ([phase 50](phases/phase50-delete-tracer.md)). Swung doors follow the leaf and stall if they hit you ([phase 51](phases/phase51-live-poses.md)). Script-driven platforms and lifts (batch next26) keep static bodies teleported by their scripts, with the standing player carried by the same script move; scripted refs cook live/follow bodies so collision tracks the mesh. Taken items leave Bullet. Extra-data chest lids still do not. Chair HUD still flies.

The sweep, slide, step, and ground snap live in `engine-physics` `CharacterMotor`. `BulletWorld` passes the numbers below and still cooks land and NIF shapes. The viewer does not step the dynamics world. Doors and taken items stay static collision objects, and the player does not push them. The capsule does not teleport to the end of a WASD step. Each frame is split so no slice is longer than 16 units or longer than 1/30 s. A slice sweeps the sideways move and the jump together. A walkable slope keeps the rest of that slice along the surface, so a longer step is not cut down to the first contact. A sweep that would begin inside a wall is refused. A ceiling lower than the standing capsule still allows a sideways step when a shorter sweep along the floor is clear, so a low pinch does not trap the camera. A walkable ramp that passes through the torso is a stair, not that ceiling, so the dock steps can be climbed. A low curb can still be stepped onto when the raised sweep is actually clear and the landing is not inside geometry. A second wall whose normal faces across the first slides along the crease instead of nudging through the corner. When those two walls meet in an upright line, like an open door against its frame, the step stays on one wall so that corner does not cancel the walk. After a slide that actually travelled, there is no positional nudge off the face: the sweep already stopped a margin short, and nudging every iteration shoved the capsule between two faces in a pocket corner (tradehouse tapestry and stool) so it vibrated forever at run speed. The nudge now only separates when a sweep started already touching. A closed corner still stops you. Getting back out of an overlap follows the contact normal by at most 2 units, and only while that push reduces the overlap. A contact above the feet is a ceiling even when that triangle's normal points up, so a jump is not lifted through a roof. A sweep Bullet reports as clear is still refused when a ray along the capsule meets a triangle. The F3 dump shows `move=` (last WASD intent and step), `vel=` (last move velocity), `block=` (recent stop reason: wall0, ledge, refused, embedded) and sticky `lastBlock=` so a wall report carries the direction and the exact refusal branch. `:core:test` (`BulletWorldMoveTest`) walks an acute corner, jumps at a thin wall and a sloped overhang, and runs one long frame.

OpenMW does the same *movement* on **Bullet** collision tests, not a hand-rolled triangle loop.

Navmesh is separate: sqlite first, then a background rebake of cracked Recast tiles ([phase 44](phases/phase44-navmesh-patch.md)). Straight wander dests use Detour ([phase 43](phases/phase43-navmesh-path.md)). Pathgrid wander stays on F5 edges ([phase 41](phases/phase41-pathgrid-wander.md)).

## What OpenMW does

Bullet is the **library**. OpenMW does not write a physics engine. `mwphysics` is a few thousand lines of glue:

- A Bullet collision world holds heightfields (TES 65×65 land) and triangle meshes from NIFs (`RootCollisionNode` if it has children, else rendered tris; `NC` extra = no collide; empty collision node / `NCC` still hits the camera).
- The player and actors are **not** rigid bodies. `MovementSolver` does kinematic traces: convex sweep the capsule, slide, step up, snap down. Same idea as `BulletWorld.move`, with Bullet answering “what did I hit?”
- Actors are capsules on **Actor** + **World** + **HeightMap**. The player does not collide with actors in the default camera walk (that is a later flag / occupancy).
- Projectiles and contact tests sit on the same world. `mtphysics` runs steps off the main thread. Swimming is a different move mode.

libGDX already ships this library as **`gdx-bullet`** (JNI natives next to the LWJGL3 desktop jar). We do not vendor Bullet C++ ourselves.

## Frozen custom tracer

Deleted in **2.2**. Recast object input is `CollisionTris`. Player WASD, NPC feet, spawn snap, Dump `onGround` / `floorY` / `ceilY`, and ceilings go through Bullet.

## Why it is large

Not because we implement Bullet. Because the player walk has to match Town docks and cave roofs on a new JNI world, then the old class has to go away without breaking Recast gather. Later slices (live doors, NPC capsules, actor-actor) hang off Bullet.

## Prerequisites

| Must already be true | Why |
| --- | --- |
| Stay-on-land behavior is the bar | Town docks / cave roofs / Census ceiling are the pass test. Bullet must match that, not invent a new feel. |
| `CollisionMesh` NIF rules | Same `RootCollisionNode` / `NC` / `NCC` choice as OpenMW. Keep intern-by-VFS. Recast gather reuses it. |
| Recast / Detour working | Do not “fix” nav by changing physics mid-slice. |

Overlapping tiles and distant land are **not** required.

## Work order

Check a box only when that slice has shipped as a phase. Move **one** 1.x (or later row) to [next-topics.md](next-topics.md) when the user wants it next; write the phase spec then. Do not spec all of (1) at once.

NPCs keep today’s `CollisionWorld` land stick through every 1.x. Recast gather may still call `appendObjectTris`. Do not change or bugfix that tracer. Chair HUD still flies. Water is never a floor.

### 1. Player walk on Bullet (several specs)

**1.1–1.3** kept WASD on the old tracer so Town docks did not go fly-through. Two worlds exist on purpose until **2.2**.

#### 1.1 Wire `gdx-bullet`

Spec: [phase45-bullet-wire.md](phases/phase45-bullet-wire.md). **Working.**

- [x] Add `gdx-bullet` + desktop natives on `lwjgl3` (libGDX **1.14.0**). No extra physics engine besides Bullet.
- [x] Create / dispose one Bullet collision world with the loaded cells (empty or stub is fine). Rebuild hooks on interior load and walk-grid swap, same moments as today.
- [x] Player still uses `CollisionWorld`.

**Town test:** walk unchanged. `glError=0`. Dump `bullet=1` `bodies=0`.

#### 1.2 Land in Bullet

Spec: [phase46-bullet-land.md](phases/phase46-bullet-land.md). **Working.**

- [x] TES land as a heightfield (or equivalent triangles) in that world.
- [x] Dump `bodies=` land tiles and `btFloorY=` from a HeightMap ray. Player still uses `CollisionWorld`.

**Town test:** walk unchanged. `bodies=21` on Town, `0` interior. Dirt `btFloorY` ≈ `floorY`. Nav unchanged.

#### 1.3 Object meshes in Bullet

Spec: [phase47-bullet-objects.md](phases/phase47-bullet-objects.md). **Working.**

- [x] Static objects as meshes from existing `CollisionMesh` + `SceneNode` world matrices. Same `RootCollisionNode` / `NC` / `NCC` as today.
- [x] Player still uses `CollisionWorld`. Dump `land=` / `world=` / `btHitY=`.

**Town test:** walk unchanged. Dock `btHitY` ≈ `floorY`. Cave `world>0`. Doors still do not update after they swing. F7 yellow land / orange kit.

#### 1.4 Player WASD on Bullet

Spec: [phase48-bullet-walk.md](phases/phase48-bullet-walk.md). **Working.**

- [x] Player WASD / step / slide / gravity / spawn `traceDown` go through Bullet convex sweeps / rays. Keep the Phase 36 numbers (eye 96, capsule 128×30, step 34/62, slope 46°, ground offset 1, gravity 627). Player hits World + HeightMap only.
- [x] Dump `onGround` / `floorY` / `ceilY` from Bullet for the camera.
- [x] NPCs still on `CollisionWorld`. Recast gather still may use `appendObjectTris`.

**Town test:** Census `DODT`. Dirt, docks, dock undersides, hills, Census rafters, Addamasartus roof. Same pass/fail as Phase 36. `glError=0`. F5 / F6 / F7 / `src=db` / `patch=` / Detour wander unchanged. NPCs may still clip shacks and float on bilinear land.

When **2.2** is **working**, next is **3** (live door / chest poses). Do not patch a deleted tracer.

### 2. Delete the custom tracer, port NPCs to Bullet (several specs)

**(1)** shipped. One Bullet world; Recast gather is `CollisionTris`.

#### 2.1 NPC floor from Bullet

Spec: [phase49-npc-bullet-stick.md](phases/phase49-npc-bullet-stick.md). **Working.**

- [x] NPC / creature `stickLand` uses a Bullet World|HeightMap down hit (`hitY`), not `CollisionWorld.landHeight`.
- [x] XY wander stays pathgrid / Detour / straight line. Actors are not Bullet bodies. They may still walk through shacks.
- [x] Recast gather still may use `appendObjectTris`. Do not delete `CollisionWorld`.

**Town test:** player feel unchanged from **1.4**. Fargoth on dirt; a dock walker on boards; Census / Cave idle actors on kit floors, not spawn Z. Recast `src=db` and patch still work. Chair still flies.

#### 2.2 Delete `CollisionWorld`

Spec: [phase50-delete-tracer.md](phases/phase50-delete-tracer.md). **Working.**

- [x] Recast `gatherTesRecast` object tris come from `CollisionMesh` placements (or the Bullet mesh verts — same triangles). No Recast config or patch logic changes.
- [x] Delete `CollisionWorld` (triangle loop, `fits`, interned-float traces, `landHeight`, unused `move`). Constants live on `BulletWorld`. No leftover dual path.
- [x] Still no actor-actor unless that is explicitly in the spec.

**Town test:** player and NPC floors unchanged from **2.1**. Recast `src=db` and patch still work. Chair still flies.

**2** shipped. Actor vs shack collision is **4**, not a tracer bugfix.

### 3. Live object poses

Spec: [phase51-live-poses.md](phases/phase51-live-poses.md). **Working.**

- [x] Door swing follows the leaf in Bullet. **E** that opens a hide door blocks the camera. Closing it on the player stalls the leaf.
- [x] Taken world items leave the collision world when the mesh unparents.

Extra-data chest lid bones still have no hull. Next is **4**.

### 4. Actor vs world (shacks, not only land stick)

- [ ] After NPCs are on Bullet, fallback wanderers collide with World + HeightMap so they cannot walk through a shack the F6 carpet already goes around.
- [ ] Pathgrid wander can stay on authored edges; this slice is for dests that are not on the graph.
- [ ] Still no actor-actor.

### 5. Actor vs player (and each other)

- [ ] Walking into an NPC stops the camera (or slides). Occupied dest ([nav-paths.md](nav-paths.md) **4**) can use the same contacts later.
- [ ] Actor-actor skip-through is optional in the same slice or right after; say which in the spec.

### 6. Activation ray

- [ ] **E** nearest-door / chest / take can share Bullet ray tests instead of a second triangle picker. Only if the current pickers are the pain; otherwise leave them.

### 7. Projectiles / combat contacts

- Done in phases 81-82: pooled projectiles sweep this collision world. See [combat ranged](combat-ranged.md).

### 8. Swim / water move

- [x] Swimming landed (batch next24). The swim tests are feet-based
  (feet below water level − 1.8×half-height), pitch steers the
  vertical swim (no more Space/Ctrl swimming; Space jumps and Ctrl
  sneaks again on land and in water), gravity is switched off
  while swimming (a `gravityScale` on the engine character motor),
  and a surface clamp stops you breaching. Breath drains only when
  the head is under, and not at all with Water Breathing. Actors
  hold their depth in water instead of sinking to the lakebed.
  Bullet walk does not treat the water plane as a floor (true
  since **1.4**). Still deferred: true 3D steering for actors
  (they hold depth and swim at swim speed, XY only), corpse
  float-up, and interior water levels (the plane stays at the
  exterior height).

`mtphysics` (OpenMW’s worker-thread step) is not a slice until Bullet is on the main thread and Dump shows physics as the hitch.

## Out of this hole

- Recast tile size, sqlite, Detour, F6 draw, Phase 44 detection
- Rigid-body ragdoll, vehicles, Havok parity
- 1st / 3rd person body
- Jump groups, sneak, fall damage
- Porting OpenMW tools

## NAME_MAP (when Java exists)

| OpenMW | Java | Status |
| --- | --- | --- |
| `btCollisionWorld` + dispatcher / dbvt | `BulletWorld` | rewrite |
| `HeightField` / `btHeightfieldTerrainShape` | `BulletWorld` land tris (Y-up GL) | rewrite |
| `btCollisionWorld` convex sweep / ray | gdx-bullet world | rewrite |
| `MovementSolver::move` | player move on that world | rewrite |
| `BulletNifLoader` | `CollisionMesh` + `BulletWorld` World bodies | rewrite |
| Recast object input | `CollisionTris` from `CollisionMesh` placements | rewrite |
| `CollisionWorld` triangle tracer | **deleted** | — |
