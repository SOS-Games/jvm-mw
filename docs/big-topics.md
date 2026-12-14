# Big topics

Large holes. **Do not spec these as a small phase.** Small slices live in [next-topics.md](next-topics.md). A breakdown of a hole (work order, not a phase) may live as a linked doc; split **one** row into next-topics before writing Java.

OpenMW 0.51.0 still does not do general scene occlusion; its “occlusion” is sun glare and rain. Rows here are missing from the viewer, not a promise they exist in the pin.

## Look

| Topic | Why |
| --- | --- |
| **Occlusion** | Terrain horizon culling done (far draws behind ridges skip). General object occlusion still not implemented. Not OpenMW’s default; a real occluder pass is its own project. |
| **Frame rate at long view** | Draw-bound at high viewpoints (about 4200 main draws plus reflection and shadow redraws). Parked plan: [fps-improvement.md](fps-improvement.md). |
| **Shadows** | No shadow maps. Town is flat-lit. Spec: [shadows.md](shadows.md). |
| **Distant land / object paging** | Done (phases 60–70). Record: [distant-land.md](distant-land.md). Follow-up: [coarse-objects.md](coarse-objects.md). |
| **Grass / groundcover** | No `grass` / groundcover paging. |
| **GPU skinning** | CPU reskin per actor. `ModelBatch` stays forbidden. |
| **Postprocessing** | No OpenMW shader chain (AA, AO, etc.). |
| **Particles and effect visuals** | No particle system for spell hits, rain, or dust. Spec: [particles-effects-visuals.md](particles-effects-visuals.md). |
| **Full weather** | Clear hour slider only. Climate, rain meshes, thunder, and weather *types* as a set. |
| **Water extras** | No rain ripples, raindrop particles, or shader-off simple water fallback as a mode. |
| **1st person / 3rd person body** | Fly-cam only. No player mesh or arms. |

## World

| Topic | Why |
| --- | --- |
| **Combat core** | No vitals, damage, or death rules. Spec: [combat-core.md](combat-core.md). |
| **Combat melee** | Weapons are meshes only; no swings or hit tests. Spec: [combat-melee.md](combat-melee.md). |
| **Combat ranged** | No ammunition or projectiles in flight. Spec: [combat-ranged.md](combat-ranged.md). |
| **Combat magic** | No spells, enchants, or effect instances. Spec: [combat-magic.md](combat-magic.md). |
| **Combat AI** | No detection, fight, or flee behavior. Spec: [combat-ai.md](combat-ai.md). |
| **Dialogue / journal** | NPCs are mannequins. No talk, topics, or journal. Spec: [dialogue.md](dialogue.md). |
| **Trading and services** | No gold, barter, or paid training and repair. Spec: [trading-services.md](trading-services.md). |
| **Inventory and equipment** | No carry list, gold, or equip and use rules. Take unparents a mesh. Spec: [inventory-equipment.md](inventory-equipment.md). |
| **AI packages** | A front wander ends after its duration and can play idle2–idle9 while standing ([phase 54](phases/phase54-wander-duration.md)). A front travel walks to its point when it is within 7168 ([phase 55](phases/phase55-travel.md)). A front follow walks toward the named actor and stands when close ([phase 56](phases/phase56-follow.md)). A front escort leads the follower and waits when they lag ([phase 57](phases/phase57-escort.md)). Activate is not run. Work order: [ai-packages.md](ai-packages.md). |
| **Navmesh** | Overlay is [phase 42](phases/phase42-navmesh-bake.md). Straight wander dests use Detour ([phase 43](phases/phase43-navmesh-path.md)). Leftover of [nav-paths.md](nav-paths.md) **6**. |
| **Saves** | No `.ess` / OpenMW save. |
| **MWScript, quests and Lua** | No script VM, so no quests run and no scripts fire. Spec: [scripting-quests.md](scripting-quests.md). |
| **Plugins and load order** | Extra data folders only. No ESP load-order UI. Spec: [plugins-load-order.md](plugins-load-order.md). |
| **Full physics** | Player WASD, NPC floors, and live doors are Bullet. Leftover: actor capsules. Recast/Detour stay. Work order: [physics.md](physics.md). |
| **Kinematic moving objects** | Doors and taken items are static. No moving platforms or lifts. Spec: [kinematic-objects.md](kinematic-objects.md). |
| **Swimming** | Underwater fog exists. No swim move, drown, or water current. |
| **Crime and factions** | No bounty, jail, or faction standing. Spec: [crime-factions.md](crime-factions.md). |
| **Rest and waiting** | No bed rest or wait menu, and no time passing on demand. Spec: [rest-waiting.md](rest-waiting.md). |
| **Alchemy, spellmaking and enchanting stations** | No brewing, spellmaking, or enchanting stations. Spec: [alchemy-spellmaking.md](alchemy-spellmaking.md). Combat half: [combat-magic.md](combat-magic.md). |
| **Attributes and skills** | No attribute or skill values for combat and trading to read. Spec: [attributes-skills.md](attributes-skills.md). |
| **Level-up** | No level-up, and no rest to advance one. Spec: [level-up.md](level-up.md). |
| **New game and character creation** | The player always starts at the census boat. No race, class, or birthsign choice. Spec: [character-creation.md](character-creation.md). |
| **Fast travel** | No world map travel. |

## UI and audio

| Topic | Why |
| --- | --- |
| **HUD and menus** | Scene2D HUD is debug + load buttons. No status bars or menus, and no MyGUI port. Framework: [ui-framework.md](ui-framework.md). |
| **Map** | No local or world map. Spec: [map.md](map.md). |
| **Loot / container GUI** | Chests play a lid. No take-all pane. |
| **Magic and stats sheets** | No character, magic, or stats screens. No paper doll. |
| **Sound / music** | libGDX audio is available; no region music, FX, or voice. Spec: [sound-music.md](sound-music.md). |

When a topic is split into a small slice and that slice ships, check it off on the breakdown if there is one, add the small row to [next-topics.md](next-topics.md) only if more of that slice remains, and leave the rest here.
