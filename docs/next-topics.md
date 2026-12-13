# Next topics

Pick one, then say **proceed** to spec that slice. This is the **small** queue.

Big holes (occlusion, combat, shadows, full UI, …) live in [big-topics.md](big-topics.md). Do not spec those here.

## Strong next slices

These match what the viewer already is (walk Town, look, Dump) and were explicitly left out of recent phases.

| Topic | Why |
| --- | --- |
| **Keep overlapping tiles** | Walk still rebuilds land and the scene graph for cells you already have. Textures/static NIFs intern; live tiles do not. Biggest remaining swap hitch. Prerequisite for [distant land](distant-land.md). |
| **Moons** | Night is stars only. Masser and Secunda. |
| **Sunglare** | Midday sun disc is there; OpenMW glare/flash is not. |
| **One extra weather** | Clear only. Overcast or rain on the existing hour slider would test weather without a full climate system. |

## Interact

| Topic | Why |
| --- | --- |
| **Books** | **E** on a book logs only. A simple read pane (no inventory). |
| **Inventory for taken items** | Take unparents the mesh. A list of what you picked up. |
| **Sacks / baskets open** | Chests with extra-data kf already lid; sacks do not. |
| **More activate** | Beds, levers, and other `E` types beyond doors, chests, and take. |

## Speed (after overlapping tiles)

| Topic | Why |
| --- | --- |
| **Merge land draws** | Many blend layers per tile. Fewer terrain submits. |
| **Skinned bound updates** | NPC AABB is rest-pose. Idle motion can pop in/out of cull. |

## Engine adoption leftovers

| Topic | Why it waits |
| --- | --- |
| **Program-bind cache** | `ForwardRenderer` calls `glUseProgram` directly. Safe adoption needs a program-only forget (or a HUD-seam invalidate) in `engine-gl`: libGDX binds programs behind the cache each frame, and `invalidate()` also drops the wrap memory `bindUnit` uses. |
| **Render-target factory for water RTT** | Scene/reflection/refraction targets resize in place (same texture/renderbuffer ids, `TexImage2D`/`glRenderbufferStorage` realloc). The factory disposes and recreates, so a backend must first prove the in-place resize semantics match frame for frame. |
| **Filter memory at upload** | `GlStateCache.setTextureFilter` exists, but filters are set once at upload in `GpuCache`. Only worth it if upload sites move behind the cache. |

When a topic ships, delete its row here.

## Future: mod physics objects

Not a small slice. Do not spec it until the engine-physics kinematic bodies are confirmed in-game.

Animated mod objects (NIF controllers, Lua-moved platforms, lifts) would create a kinematic body from the triangles `BulletWorld` already cooks, then call `setKinematicTarget` with that node's world matrix each frame. The player motor can ride that body or be pushed out of it. Today's doors and taken items stay static collision objects updated by `syncFollowers`. The player capsule, step, and push impulse stay the OpenMW numbers, with push left off.
