# Next topics

Pick one, then say **proceed** to spec that slice. This is the **small** queue.

Big holes (occlusion, combat, shadows, full UI, …) live in [big-topics.md](big-topics.md). Do not spec those here.

## Strong next slices

These match what the viewer already is (walk Town, look, Dump) and were explicitly left out of recent phases.

| Topic | Why |
| --- | --- |
| **Moons** | Done (batch next23): Masser and Secunda with phase, shadow, reference reflection. |
| **Sunglare** | Midday sun disc is there; OpenMW glare/flash is not. Deferred whole (needs the rain pass for its occlusion term). |
| **Weather** | Done (batch next30): Overcast, Rain, and Thunderstorm rows with blends, rain streaks, thunder flash and sound, per-region picks on the game clock, teleport snap, save v11, and the sky weather script opcodes. Left: Foggy/Snow/Blizzard/Ash/Blight rows, cloud texture swap, precip occlusion, water ripples. |
| **Lua REPL and hot reload** | Deferred. Diagnostics shipped (phase95: `lua.*` commands, `mw.lua.scripts`, F11 Lua tab, prototype cache). Interactive per-context eval (luam/luap/luag/luas) and `reloadlua` hot reload still need clean wiring without risking script state. |

## Interact

| Topic | Why |
| --- | --- |
| **Books** | **E** on a book logs only. A simple read pane (no inventory). |
| **Journal book format** | The journal is a flat scrolling list today. OpenMW shows an open book: two pages, page buttons, and a quest index page. Restyle later; data is already right. |
| **Inventory for taken items** | Take unparents the mesh. A list of what you picked up. |
| **Sacks / baskets open** | Chests with extra-data kf already lid; sacks do not. |
| **More activate** | Beds, levers, and other `E` types beyond doors, chests, and take. |

## Speed (after overlapping tiles)

| Topic | Why |
| --- | --- |
| **Skinned bound updates** | NPC AABB is rest-pose. Idle motion can pop in/out of cull. |

When a topic ships, delete its row here.

## Future: mod physics objects

Not a small slice. Script-driven platforms and lifts shipped in
batch next26 the upstream way (static bodies teleported by script,
player carried explicitly) — the kinematic-body variant below is
only for animated mod objects, NIF controllers, and Lua movers.

Animated mod objects would create a kinematic body from the triangles `BulletWorld` already cooks, then call `setKinematicTarget` with that node's world matrix each frame. The player motor can ride that body or be pushed out of it. Today's doors, taken items, and scripted platforms stay static collision objects updated by `syncFollowers`. The player capsule, step, and push impulse stay the OpenMW numbers, with push left off.
