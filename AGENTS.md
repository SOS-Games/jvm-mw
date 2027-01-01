# AGENTS

Instructions for AI coding agents working in **jvm-mw**.

## Project

Unofficial GPLv3 Java port of OpenMW **0.51.0** (`f4bec41444214a7903bebd178389ca22ca13f646`). libGDX window/input/Scene2D only — never `ModelBatch`. Package `io.github.jvmmw`.

- Codebase map: [docs/architecture.md](docs/architecture.md). Read it before hunting for a class.
- When a change alters behavior a doc in `docs/` describes, update that doc in the same commit.
- OpenMW source is local: `D:\coding\morrowind\openmw` at pin `f4bec41444214a7903bebd178389ca22ca13f646`. **Read that tree.** Do not fetch OpenMW from GitHub.
- You **may read** `D:\morrowind_mods` (modlist, meshes, `.kf`). **Do not** edit, move, or write anything there.
- **Do not** port OpenMW tools.
- **Do not** commit Bethesda assets (`testdata/`, ESM/BSA) or OpenMW `navmesh.db`.
- **Do not** commit mid-implementation.
- **Do not** revert `debug.DebugVars` defaults the user has changed.
- **Buffers handed to native GL must be direct.** LWJGL calls (`glReadPixels`, `glGetBufferSubData`, vertex/index uploads, `Gdx.gl` reflective-style reads) crash the whole JVM process (`0xC0000005`) on heap `ByteBuffer`s and on null function pointers — this has bitten repeatedly (shadow-map readback probes). Always `ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())` for anything crossing into native code. If a native call segfaults, suspect the buffer being heap-backed first.
- Once the user says a phase is **working**, **commit and push that phase before writing the next spec.** Do not start the next spec while the previous working phase is uncommitted. After a working phase, `proceed` means commit first, then spec the next slice.
- In **goal mode**, build the main phase together with its adjacent phases as one chunk, and use sub-agents for separate pieces where they help. Tell the user when the whole chunk is complete. The user delays manual testing until then, so do not ask for a test after each phase inside a goal chunk.
- Write detailed summaries in plain, human-readable language. Use less-technical wording where possible and avoid jargon. Keep exact names (files, commands, numbers) only where they help the reader act.
- Other-LLM claims: when OpenMW behavior is uncertain, put them in the phase spec using the syntax below. Point at that file; **do not paste the prompts into chat.** Skip them when confidence is already high. If only one corner is shaky, one claim. Do not invent three when zero or one would do. Any claims in the spec must **hold** before Java. One claim per chat. The fenced prompt is copied as-is to the other LLM — put the whole excerpt in it so that model does not open files or search.

```
## Other-LLM claims to verify (do not code until these hold)

1. Short title.
What OpenMW does. One sentence per line. No markdown.

## Prompts for another model

Plain lines. No bold, backticks, or wrapping.
Enough pseudocode that the other model needs nothing else.
Every prompt ends with this exact line:

Does the claim hold? If it fails, say exactly which sentence is wrong.

### Prompt 1

OpenMW pin openmw-0.51.0
Do not use web search.
Use only this excerpt.

Claim:
one sentence per line

Excerpt:
enough pseudocode

Does the claim hold? If it fails, say exactly which sentence is wrong.
```
- Possible next **small** slices live in [docs/next-topics.md](docs/next-topics.md). Spec one only after the user picks it (or says **proceed** naming it). Large holes live in [docs/big-topics.md](docs/big-topics.md). Do not spec those as a small phase. A breakdown of a large hole (todo order, not a phase) may live as a linked doc; split one row into next-topics before writing Java. Code map: [docs/architecture.md](docs/architecture.md). Distant land: [docs/distant-land.md](docs/distant-land.md). Nav paths: [docs/nav-paths.md](docs/nav-paths.md). Physics: [docs/physics.md](docs/physics.md). AI packages: [docs/ai-packages.md](docs/ai-packages.md). Rendering: [docs/rendering.md](docs/rendering.md).

Data path: gitignored `local.properties` `jvmmw.data=...` (or `JVMMW_DATA` / `-Djvmmw.data`). Extra data folders: `jvmmw.data.extra=...` (`;` separated; or `JVMMW_DATA_EXTRA` / `-Djvmmw.data.extra`). OpenMW `navmesh.db` (umo / navmeshtool) is read from `Documents\My Games\OpenMW\navmesh.db`, or `jvmmw.navmesh` / `JVMMW_NAVMESH`. Do not commit it. How to install and run: [docs/setup.md](docs/setup.md).

```bat
gradlew.bat compileJava
gradlew.bat lwjgl3:run
gradlew.bat lwjgl3:run --args="cell -3 -7"
gradlew.bat lwjgl3:run --args="interior Addamasartus"
gradlew.bat lwjgl3:run --args="shot -11056 -72286 8534 133.8 -10"
gradlew.bat lwjgl3:run --args="tp 4576 -57960 1826 132.5"
gradlew.bat lwjgl3:run --args="avatar 180 1.5"
```

`tp <tesX> <tesY> <tesZ> [yawDeg]` boots in the exterior cell holding that feet position, facing the yaw (the door-arrival placement). Exterior only.

`avatar [yawDeg] [waitSeconds]` is the lightweight body probe: it loads only census records, builds the player body, renders it alone on black to `uitest/avatar.png`, and exits. No world cells, sound, or UI. (`shot` boots the full game; prefer `avatar` for body work.)

## Debug CLI (headless)

Run from the repo root. Uses the same ESM parser as the viewer; no OpenGL.

Never loop shell calls to run one Gradle invocation per item (one `debugCli` run per spell name, per NPC, per cell). Each start forks a fresh single-use daemon and reloads the game data, so 25 items cost about 2 minutes instead of seconds. Batch instead: pass every name to one run, and when a command takes only one name, extend that command to accept several names in a single run (one per line, or a list argument) rather than looping outside it.

```bat
gradlew.bat :core:debugCli --args="help"
gradlew.bat :core:debugCli --args="nif meshes/d/door_cavern_doors00.nif"
gradlew.bat :core:debugCli --args="cell Addamasartus"
gradlew.bat :core:debugCli --args="interiors cave"
gradlew.bat :core:debugCli --args="spawn Addamasartus"
gradlew.bat :core:debugCli --args="npc sellus gravius"
gradlew.bat :core:debugCli --args="crea nix-hound"
gradlew.bat :core:debugCli --args="actor fargoth"
gradlew.bat :core:debugCli --args="levc ex_bittercoast_lev+0"
gradlew.bat :core:debugCli --args="spell fire bite"
gradlew.bat :core:debugCli --args="kf meshes/xbase_anim.kf"
gradlew.bat :core:debugCli --args="exterior -2 -9"
gradlew.bat :core:debugCli --args="pgrd -2 -9"
gradlew.bat :core:debugCli --args="collision Addamasartus 499 1822 140"
gradlew.bat :core:debugCli --args="navdb -2 -9"
gradlew.bat :core:debugCli --args="navpath -2 -9"
gradlew.bat :core:debugCli --args="engine help"
gradlew.bat :core:debugCli --args="engine gl.timers"
gradlew.bat :core:debugCli --args="engine profile.sections"
gradlew.bat :core:debugCli --args="engine physics.stats"
```

| Command | Use when |
| --- | --- |
| `nif` | Door/chunk looks offset — dump node tree and local transforms |
| `cell` | Fog, inbound spawn, door DODT/DNAM, `pgrd=N e=M`. Kit lines include `gl=` world AABB. Then `seam meet` / `seam gap` / `seam island` — whether cave hulls actually touch (not just ESM placement) |
| `interiors` | Pick a cell large enough to see fog (`fogStart = 7168 * (1 - density)`) |
| `spawn` | Confirm the exterior-door arrival point |
| `npc` | Race/head/hair/skeleton/equipped parts, `wander=` / `allowed=`, then the AI package list |
| `crea` | Model, x-path, flags, scale, `wander=` / `allowed=`, then the AI package list |
| `actor` | NPC or creature by id or name (NPC wins if both match). Same text as `npc` or `crea`, including `active=` and packages |
| `levc` | Creature leveled list: chance-none, flags, `level id` rows |
| `spell` | Spells by id (comma-separated ids batch in one run): name, type, stored cost, flags, autocalc and computed cost, then one line per effect |
| `kf` | Idle groups / bone tracks from a `.kf` |
| `exterior` | 5×5 minus corners around a grid: 21 `grid=` lines with `pgrd=`, then center spawn/doors / `water=-1`. `crea=` hardcoded, `levc=` / `levcNone=` a dry roll at level 1 |
| `pgrd` | One cell’s pathgrid nodes and edges. Interior name or exterior grid |
| `collision` | Stuck on a door or a corner. NIF triangles near a standing capsule: interior name or exterior grid, then TES x y z, optional radius (default 80). `d=` is clearance from the capsule (30×128); a swing door is listed closed and open. No Bullet. `col` is the same command |
| `navdb` | OpenMW `navmesh.db` Recast tiles vs TES cell edges. Default Town. Writes `build/navdb-*.png` and `*-after.png` after a land rebake of `patch` tiles |
| `navpath` | Detour polyline from inbound spawn 512 TES east. Interior name or exterior grid |
| `engine` | JSON from the engine console: `engine help`, `engine engine.info`, `engine debug.vars`, `engine gl.timers`, `engine profile.sections`, `engine physics.stats`. No window, so `gl.timers` and `physics.stats` are unbound. `gl.timers` and `profile.sections` pass `-Djvmmw.debug.gpuTimers=true` unless that knob is already set. The viewer default stays off |

In the viewer, **F3** or HUD **Dump** copies the live snapshot to the clipboard and writes `build/debug-snapshot.txt`. Wait until overlay `n=60` before treating fps as settled. **F4** toggles the top-right fps overlay. HUD panel `gl=` / `tes=` / `grid=` / `recast=` is the camera cell. **Copy pos** copies that line. **F5** toggles pathgrid spheres and edges. **F6** toggles the Recast walkable carpet for the loaded cells. **F7** toggles Bullet colliders: yellow land, orange docks/kit. Dump `navPath=` is the last Detour polyline used by a straight wander dest (`0` until one succeeds). Dump `patch=` is Recast tiles rebaked after sqlite (`0` until that pass finishes). Dump `onGround` / `floorY` / `ceilY` are the player Bullet capsule. Dump `traceFrame` is this frame’s slowest named chunks; `traceMax` / `traceSlow` keep stalls over 50ms (a cell enter stays listed after fps settles). Dump `traceLoad` is the sum of that enter (place, cook, parse, and the rest) and the console logs `perf load` when the overlay finishes. The overlay line `slow` is the biggest stall in the last 30 seconds. Anything over 100ms also logs `perf`. Dump `bullet=` is the JNI Bullet world (`1` with a cell, `0` on Chair); `land=` is TES land tiles (`21` on Town, `0` interior); `world=` is dock/kit bodies; `bodies=` is the sum; `btFloorY=` is a HeightMap ray (`none` indoors); `btHitY=` is World+HeightMap (dock boards). Dump `frameLastMs=` is the last finished frame and `frameMedMs=` / `hitches33=` are the window median and its frames over 33ms; `passUpdateMs=` / `passRenderMs=` / `passHudMs=` / `passUntimedMs=` split that frame (walkStep counts with update); `worstFrameMs=` with `worst.*=` is the slowest finished frame since the load ended, with its section times; `gpuTotalMs=` sums the GPU passes when timers are on; `jvmGcColl=` / `jvmGcTimeMs=` / `jvmHeapUsedMB=` / `jvmHeapMaxMB=` are JVM totals at dump time. Gradle Ctrl+C does not save a dump.

## Tracing: measure, do not guess

When a bug survives one round of reading code, **build a trace instead of theorizing further.** TEMPORARY traces have cracked the hard ones here (vanishing torsos, cursor jumps, one-frame flickers) where reasoning alone looped for days. The user welcomes extra probes and logging for diagnosis — use them.

- Trace at the decision point, with the values that decide it: the winning pick and its distances, the bone worlds and posed centroid of the suspect mesh, the saved look yaw on tab-out and tab-in. Print the inputs and the outputs of the suspect computation, not just "it ran".
- Label every trace `TEMP` in code and comment, gate it (frame % 30, a marker flag on one instance, an F3-only helper), and **remove it before committing** once the fix is confirmed. A trace left in is log spam forever; a trace removed too early costs a second hunt.
- Mirror the real dispatch in trace math. A centroid computed with the standard formula proves nothing about a skin the renderer poses through an override — replicate the exact branch (override, then repair, then skinToSkel) or the trace will mislead.
- Headless probes (`shotseq`, screenshot steps) starve themselves: per-frame PNG dumps tank fps so `% 30` gates never fire, and the 25s watchdog kills the JVM before buffered `System.out` flushes. Drop the dumps for trace runs and `System.out.flush()` after key lines.
- When the data lives in a file (embedded skeleton vs live bind, skin transforms), measure the file the game actually loads. Read it through the VFS (`TestData.readBytes`) in a temporary core test and print both sides. The loose `testdata/` copy can be a different file than the mod the game loads, and a wrong-file measurement misled a whole debugging session here.
- Keep the permanent on-demand helpers (the F3 dump sections). They cost nothing until F3 is pressed. Per-frame prints are the temporary kind.

## Placement / fog gotchas

- Cell root is **one** −90° X (Z-up → Y-up). Instance NIFs `build(false)`.
- Root `NiNode` (record 0, not `bip01`) is identity, matching OpenMW `NiNode::read`.
- `NiTransform.toMatrix` copies the NIF 3x3 into libGDX (`GL(row,col) = mValues[row][col] * scale`). OpenMW’s `toMatrix` transpose is OSG-only; do not apply it twice. Kit pieces like `in_moldcave_doorway00` have a local +90° X; transposing that opens wall seams. Addamasartus and Zainsipilu both fail if this 3x3 is swapped.
- ESM eulers are yaw then pitch then roll around `(0,0,-1)` / `(0,-1,0)` / `(-1,0,0)`. libGDX quat mul is Hamilton, not OSG: `QX*QY*QZ`. Copying OSG’s `QZ*QY*QX` token order is a 180° yaw on pieces that combine 180° X with a heading (Zainsipilu floor/ceiling halls). Yaw-only caves (Addamasartus) look the same either way.
- `NiSkinData` transforms use packed order (rotation, translation, scale), not `NiAVObject` (translation, rotation, scale). Wrong order flattens skinned parts onto the ground.
- Interior spawn is the **inbound door DODT** (where the player arrives), not the cell AABB center.
- Census office is too small for fog at density 0.75 (`fogStart` ≈ 1792). Use a long interior (Addamasartus density 1.0, **Cave** button).
- Walk-in HUD: **Cell** = Census office, **Cave** = Addamasartus, **Nix** = Punsabanit, **Guild** = Wolverine Hall Mage's Guild (door into the hall), **Town** = Seyda Neen exterior `(-2, -9)` (5×5-minus-corners land with linear 17×17 mix + shader water at −1 with refraction and underwater fog + Clear-day atmosphere, clouds, and midday sun; Census door `DODT`), **Zain** = Zainsipilu, **Manor** = Ald-ruhn, Venim Manor Right Wing (inbound door; Malsa Ules travels here), **Club** = Balmora, Council Club (Sovor Trandel follows Vadusa Sathryon). The load overlay lists `loading land`, `loading models N/M`, then `loading collision` for the spawn cell before you walk. Neighbor cells fill collision after that; WASD and wander freeze on a cell that has no Bullet yet. WASD walks on land/docks (Bullet capsule); ceilings and dock undersides stop the camera. NPCs sit on Bullet land, docks, and interior floors; they still clip shacks. Recast gathers shack tris from a load-time `CollisionMesh` snapshot, not the old tracer. Walking recenters that grid on the camera cell in the background (no freeze); the new camera cell’s Bullet cooks during that pass so swap does not stall. A small 5×5-minus-corners bar grid (bottom-right) fills per tile while a walk load is in flight, then reads `swap` for a beat. Top-right fps overlay (F4) shows frame ms, draws, culled, tex, nif, the fattest section, and cpu/gpu ms for each drawing pass when `debug.gpuTimers` is on. **F5** toggles pathgrid spheres and edges (off at load; the spheres are built when it is on). **F6** toggles Recast walkable polys for the loaded cells (off at load; the carpet meshes are built only while it is on; sqlite first from OpenMW `navmesh.db` when present, then a background rebake of Recast tiles that fail TES cell-edge coverage; red squares mark tiles still generating; they turn green when that bake finishes; tiles stay when the 5×5 moves). **F7** collider shapes are built only while that overlay is on. Meshes outside the camera frustum are not submitted. Meshes smaller than 2 pixels are skipped on the main view. Objects farther than 7168 are skipped unless they are large (trees, shacks). Land and water stay. DDS and static NIF GPU templates intern by VFS path. The water plane follows the camera and is drawn every frame; the depth test hides it under land, so it does not vanish when cells stream. The mirror redraw and the refraction copy run when a view ray reaches the plane before land or a building, and they stay on for a short while after that. A look that leaves the plane outside the frustum, including straight up, drops them after that same hold. The mirror skips NPCs, creatures, and meshes smaller than 20 pixels on the 512 map. Refraction is a copy of the main frame after sky, land, and solid meshes, not a second scene. HUD **slider / [ ] / Play** scrubs the Clear hour (stars at night).
- **E** opens/closes a non-teleport door (the swung leaf blocks WASD; closing it on you stalls the leaf), loads a named interior dest, loads an empty-`DNAM` dest as a 5×5-minus-corners around that exterior grid, plays a chest `containeropen` / `containerclose` if those kf groups exist, or takes a world item (mesh unparents and its Bullet hull goes; no inventory). Books open the read pane (`ActionRead`; Take button inside takes the book, skill books teach on open). Fixture lights without Carry stay. A closer NPC or creature logs their AI package list and nothing else. The log starts with `active=` for the front package. Their name sits at the center of the screen while the crosshair is on them, and hides when a wall is in the way. E on a dead NPC opens its corpse in the same loot pane (name as heading, gold stays) instead of dialogue. Left-click in mouse-look or **F** swings the worn melee weapon (or fists) at the nearest living actor in reach and the front arc, on the weapon-speed cooldown, only with no pane open; strikes log hit/blocked/miss and cost fatigue (phase 80). A worn bow or crossbow takes over that held input instead: hold to draw, release to fire (a tap is a minimum-draw shot), one arrow or bolt spent per shot, and no matching ammo refuses once without punching (phase 82). **G** casts the selected starter spell (fireball bolt, hearth heal, flame touch; magicka paid at cast start, failed rolls still cost) and **H** cycles the selection; hostile NPCs cast known bolt spells beyond melee reach on a 2 s cooldown, landed player melee and arrow hits fire when-strikes weapon enchantments, and spell effects tick on the victim (phase 84).
- NPCs are mannequins on `base_anim` / `_female` / `kna` (yaw-only, race scale). Not `NPC_.MODL`. ESM placement is a parent of `Bip01`; idle `.kf` overwrites bone locals then re-skins. The front package is the one that runs. When that is wander and its distance is greater than 0, they walk around spawn along that cell’s pathgrid when it has enough nodes (the F5 spheres); otherwise they follow the F6 carpet when Detour has a path, or a straight line if the mesh is still loading. A front travel walks to that point when it is within 7168, along the pathgrid, else the carpet, else a straight line, and then the package ends. A point farther than 7168 leaves them standing. A front follow walks toward the named actor when farther than 256 and stands when closer. No loaded target ends it. A cell name keeps them still outside that cell. Duration hours end a follow the same way they end a wander. A front escort leads the follower to the point while they are within 450, and waits with idle3 once they are farther, until they are within 250 again. No destination finishes once the follower is close. **R** uses E’s crosshair pick and puts an escort of the player in front, 2048 units along the look. Activate in front leaves them standing, even when a later wander has a distance. Distance 0 stays. When a package finishes it is dropped; if it repeats, a fresh copy goes on the back. A front wander with a duration above 0 ends after that many Clear hours (Play, ], or dragging the slider later); 0 does not end, and dragging earlier does not count. While they stand, one idle2–idle9 can play when the kf has that group, then a wanderer sets off again. Someone who stays put waits a few seconds before another gesture. Walking still plays walkforward. The time-of-day byte is stored and unused. Walk clips translate `Bip01` / `root bone` in XY — zero those so the loop does not yank them back. Test knobs live in `debug.DebugVars`: `wanderSpeed`, `creaWanderSpeed` (creatures only), `wanderTurn`, `wanderRadius` (random dest TES cap from spawn; 0 is ESM AI_W), `nodeWanderRadius` (pathgrid hop cap from where they stand; 0 is ESM AI_W), `wanderFrequency`, `idleDuration` (seconds an idle2–idle9 may play; 0 is the whole clip), `exteriorViewDistance` (TES units; fog end, non-terrain cull, and far ring radius, applied on next cell load; see phase62).
- Creatures use `CREA.MODL` (x-prefix if the kf exists), not body parts. Skip drawables named `tri bip`. Scale is ref `XSCL` times `CREA.XSCL`. Wilderness spawn markers are `LEVC`: roll at player level 1 (`AllLevels` is bit 0, not the item-list bit). Empty rolls are chance-none or entries above level 1. Walk-grid rebuilds keep the last pick for each marker and leave wanderers where they stood. LEVC uses the picked `CREA` wander. A creature within 1024 of the player turns hostile, chases, and melee-strikes through `CombatRules` (past 4096 it beds down and its packages resume); killing it removes it outright. NPCs fight back only after a landed player hit, and a killed NPC freezes as a lootable corpse (phase 80). Player death shows "You died" on the status line, refills vitals, clears hostility, and respawns at the cell spawn.

## Class comments

Large classes get a short block immediately above `public class` — not per-line, not on tiny NIF property stubs. Write for a person learning the viewer: what this type does, where it sits, and the gotchas that bite. Plain English. Names the player sees are fine (`.nif`, `E`, Town). Do **not** write “Maps to OpenMW::Foo” or “Rewrite of Bar” — that lives in [docs/NAME_MAP.md](docs/NAME_MAP.md). Skip `{@link}` / `{@code}` unless a type name would be ambiguous.

Core: `core/src/main/java/io/github/jvmmw/`. NAME_MAP: [docs/NAME_MAP.md](docs/NAME_MAP.md).
