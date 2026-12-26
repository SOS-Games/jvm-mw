# Next topics

Pick one, then say **proceed** to spec that slice. This is the **small** queue.

Big holes (occlusion, combat, shadows, full UI, …) live in [big-topics.md](big-topics.md). Do not spec those here.

Bundled parallel-batch queue: [future-batches.md](future-batches.md).

## Strong next slices

These match what the viewer already is (walk Town, look, Dump) and were explicitly left out of recent phases.

| Topic | Why |
| --- | --- |
| **Moons** | Done (batch next23): Masser and Secunda with phase, shadow, reference reflection. |
| **Sunglare** | Done: sunflash quad with upstream fade factors and occlusion-query visibility (`SkyGlareRules`, `SunVisibility`), plus the full-screen wash after present. |
| **Weather** | Done (batch next30): Overcast, Rain, and Thunderstorm rows with blends, rain streaks, thunder flash and sound, per-region picks on the game clock, teleport snap, save v11, and the sky weather script opcodes. All ten weather rows now resolve (Cloudy/Foggy/Snow/Blizzard/Ashstorm/Blight added with upstream values; Snow reuses rain streaks at slow fall). Ash/Blight/Blizzard particles spawn as pooled billboards (provisional rates; true NIF emitter playback awaits parser support). Cloud decks crossfade per weather (`CloudBlend`, two layers). Rain ripples dimple the water while it rains (`RainRipples`). In Ashstorm and Blight the cloud domes counter-rotate away from Red Mountain (`CloudStormRotation`), VISUAL UNVERIFIED in GL. Left: NIF particle playback (shipped later; see big-topics), precip occlusion (CPU spawn test shipped). |
| **Lua** | Paused by owner decision: Lua is off by default for development (`jvmmw.debug.lua`, set `=1` to re-enable) until the other systems below land. Diagnostics and the prototype cache shipped (phase95: `lua.*` commands, `mw.lua.scripts`, F11 Lua tab). Remaining Lua work afterwards: load-failure triage (904 failures at (6,-11), mostly missing APIs), REPL contexts (luam/luap/luag/luas), and `reloadlua` hot reload. |

## Interact

| Topic | Why |
| --- | --- |
| **Inventory for taken items** | Take unparents the mesh. A list of what you picked up. |
| **More activate** | Beds shipped (scripted beds unchanged; script-less beds fall back to sleep with werewolf, enemies-nearby, and owned-bed crime gates). Left: levers and other `E` types beyond doors, chests, take, and beds. |

## Speed (after overlapping tiles)

Done: skinned bounds now use posed vertices (`MeshInstance.expandWorldAabb`), sacks and baskets animate with their pack clips like chests, and the shadow pass culls hidden subtrees, empty meshes, duplicate land layers, and pose-outside casters (`RedrawCull`). Reflection redraws at long view are mostly legitimate (water on screen); remaining levers are the parked ones in [fps-improvement.md](fps-improvement.md).

When a topic ships, delete its row here.

## Future: mod physics objects

Not a small slice. Script-driven platforms and lifts shipped in
batch next26 the upstream way (static bodies teleported by script,
player carried explicitly) — the kinematic-body variant below is
only for animated mod objects, NIF controllers, and Lua movers.

Animated mod objects would create a kinematic body from the triangles `BulletWorld` already cooks, then call `setKinematicTarget` with that node's world matrix each frame. The player motor can ride that body or be pushed out of it. Today's doors, taken items, and scripted platforms stay static collision objects updated by `syncFollowers`. The player capsule, step, and push impulse stay the OpenMW numbers, with push left off.
