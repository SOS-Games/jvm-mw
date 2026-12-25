# Big topics

Large holes. **Do not spec these as a small phase.** Small slices live in [next-topics.md](next-topics.md). A breakdown of a hole (work order, not a phase) may live as a linked doc; split **one** row into next-topics before writing Java.

OpenMW 0.51.0 still does not do general scene occlusion; its “occlusion” is sun glare and rain. Rows here are missing from the viewer, not a promise they exist in the pin.

## Look

| Topic | Why |
| --- | --- |
| **Occlusion** | Terrain horizon culling done (far draws behind ridges skip). General object occlusion still not implemented. Not OpenMW’s default; a real occluder pass is its own project. |
| **Frame rate at long view** | Draw-bound at high viewpoints (about 4200 main draws plus reflection and shadow redraws). Parked plan: [fps-improvement.md](fps-improvement.md). |
| **Shadows** | Done. Shadow maps shipped; spec: [shadows.md](shadows.md). |
| **Distant land / object paging** | Done (phases 60–70). Record: [distant-land.md](distant-land.md). Follow-up: [coarse-objects.md](coarse-objects.md). |
| **Grass / groundcover** | Bounded v1 shipped (batch next25): plugin `grass/` STAT refs merge into the existing far chunks (no collision, distance-capped), off by default behind `jvmmw.debug.groundcover=1` + `jvmmw.data.groundcover=<esp paths>`. Still missing: instanced draws and quadtree paging, wind/stomp/fade shaders, shadow casting, reflection. |
| **GPU skinning** | CPU reskin per actor. `ModelBatch` stays forbidden. |
| **Postprocessing** | No OpenMW shader chain (AA, AO, etc.). |
| **Particles and effect visuals** | Spell-hit bursts shipped (batch-next28, pooled, upstream emitter maths); rain, dust, and real NIF emitters remain. Spec: [particles-effects-visuals.md](particles-effects-visuals.md). |
| **Full weather** | Clear hour slider only. Climate, rain meshes, thunder, and weather *types* as a set. |
| **Water extras** | No rain ripples, raindrop particles, or shader-off simple water fallback as a mode. |
| **1st person / 3rd person body** | Third-person body shipped: **V** toggles a camera behind a bare racial body (cloned from a real NPC record's race, head, and hair) that walks, idles, and plays your swing animations; the wheel zooms and walls pull the camera in. Batch-next28 added worn clothing and armor visuals on the body and a first-person viewmodel (first-person skeleton, arm parts, weapons on attach bones, camera on the skeleton). Still missing: race/sex choice on the third-person body, and the depth-cleared first-person pass with its own field of view. |

## World

| Topic | Why |
| --- | --- |
| **Combat core** | Damage and death rules shipped (phases 79-80): melee hit, block, and armor formulas in `CombatRules`, health loss through `ActorVitals.damage`, dead NPCs lootable as corpses, creatures removed, player death respawns at the cell spawn. Optional Better Balanced Combat mode (`jvmmw.debug.balancedCombat`): no hit rolls, BBC strength boosts and 1pt/s regen. The magic damage channel shipped with phases 83-84: spell instances tick through the same pools and deaths. Still missing: condition damage and knockdown. Spec: [combat-core.md](combat-core.md). |
| **Combat melee** | Swings shipped (phases 79-80): weapon, armor, and creature attack numbers parsed; left-click or **F** swings the worn melee weapon or fists at the nearest living actor in reach and the front arc, shields block inside their arc, strikes log hit, blocked, or miss, actors visibly swing, flinch, and (people) fall when killed, and a damaging hit shows the target's health bar briefly, OpenMW-style. Batch-next28 added visible first-person swings and player thrown weapons. Still missing: sounds and hold-and-release swing timing. Spec: [combat-melee.md](combat-melee.md). |
| **Combat ranged** | Shipped (phases 81–82): Marksman skill, weapon-plus-ammo damage interpolated by draw strength, projectile speeds and gravity drop, and a no-block impact roll in `CombatRules`; hold to draw and release to fire a worn bow or crossbow (a tap is a minimum-draw shot, no matching ammo refuses once without punching), one arrow or bolt spent per shot, pooled swept flight that cannot tunnel, impacts landing through the phase 80 paths (enemy health bar, death, corpse loot, player respawn), and hostile NPC archers who shoot beyond melee reach and fall back to melee when out of ammo. Spell projectiles shipped with phase 84 as gravity-free bolts on the same pool. Player thrown weapons shipped batch-next28 (hold/draw/release like a bow, one spent per throw, doubled damage); still missing: enemy throwing, sounds, and arrow sticking or pickup. Spec: [combat-ranged.md](combat-ranged.md). |
| **Combat magic** | Shipped (phases 83-84): effect, spell, and enchantment records parse; pure cost, cast-chance, and resistance formulas; live instances tick on the player, NPCs, and creatures; **G** casts (selection on **H**) with self, touch, and gravity-free bolt delivery; hostile NPCs cast bolt spells; the player's landed hits fire when-strikes weapon enchantments; worn constant-effect enchantments apply per physical unit while worn (two copies stack, unequip reverses). Still missing: potion drinking through instances, enchantment charge, NPC-dealt enchantments, area effects past the direct victim, creature casters, and spellmaking. Spec: [combat-magic.md](combat-magic.md). |
| **Combat AI** | Basic fighting shipped (phase 80): creatures turn hostile within 1024 and chase, NPCs retaliate after a landed player hit, both strike in reach and go passive past 4096. Still missing: `AIDT`-driven detection, fleeing, and hostile-versus-hostile fights. Spec: [combat-ai.md](combat-ai.md). |
| **Dialogue / journal** | Talk, topics, conditions, result-script subset, and journal shipped (phases 70–73); persuasion rolls and known-topic gating (save-persisted, live GMST reads) shipped (dialogue slice). Remaining: general script flow, services entry points, book-format journal (queued in [next-topics.md](next-topics.md)). Spec: [dialogue.md](dialogue.md). |
| **Trading and services** | Barter works (phases 74-75): merchant gold, stock, and services parsed; prices use the usual formula; buy and sell move items and gold. No training, repair, haggling, or restocking yet. Spec: [trading-services.md](trading-services.md). |
| **Inventory and equipment** | Equip, unequip, use, and read rules shipped (phases 77-78); armor ratings parsed and summed for combat damage reduction (phase 79); player weapon enchantments apply on hit (phase 84); worn constant enchantments grant per physical unit. Still missing condition and weight limits. Spec: [inventory-equipment.md](inventory-equipment.md). |
| **AI packages** | A front wander ends after its duration and can play idle2–idle9 while standing ([phase 54](phases/phase54-wander-duration.md)). A front travel walks to its point when it is within 7168 ([phase 55](phases/phase55-travel.md)). A front follow walks toward the named actor and stands when close ([phase 56](phases/phase56-follow.md)). A front escort leads the follower and waits when they lag ([phase 57](phases/phase57-escort.md)). Activate is not run. Work order: [ai-packages.md](ai-packages.md). |
| **Navmesh** | Overlay is [phase 42](phases/phase42-navmesh-bake.md). Straight wander dests use Detour ([phase 43](phases/phase43-navmesh-path.md)). Leftover of [nav-paths.md](nav-paths.md) **6**. |
| **Saves** | No `.ess` / OpenMW save. |
| **MWScript, quests and Lua** | Dialogue result scripts run a subset (phase 72: journal, disposition, player items, known globals, Choice branches). Remaining: general MWScript (attached scripts, locals, full flow), quest logic beyond journal stages, Lua. Spec: [scripting-quests.md](scripting-quests.md). |
| **Plugins and load order** | Extra data folders only. No ESP load-order UI. Spec: [plugins-load-order.md](plugins-load-order.md). |
| **Full physics** | Player WASD, NPC floors, and live doors are Bullet. Leftover: actor capsules. Recast/Detour stay. Work order: [physics.md](physics.md). |
| **Kinematic moving objects** | Scripted platforms and lifts shipped (batch next26) the upstream way: static bodies teleported by script, rider carried explicitly, player only. Kinematic bodies remain a future mod/Lua feature. Spec: [kinematic-objects.md](kinematic-objects.md). |
| **Swimming** | Underwater fog exists. No swim move, drown, or water current. |
| **Crime and factions** | Bounty, witness memory, guard arrest, and two-phase jail shipped (batch-next27); lockpicking and pickpocketing shipped in code (pickpocket slice, in-game confirmation pending); loot-pane theft crimes, live GMST crime settings, thief/intruder say lines, and OnMurder flags shipped (reading/crime slice). Spec: [crime-factions.md](crime-factions.md). |
| **Rest and waiting** | Shipped (next4/next6), corrected in batch-next31: plain Wait always starts, full enemies-nearby gate, outdoor sleep interrupt with spawn, every loaded actor rests on wait/jail/travel/training, EnableRest/GetPcSleep/WakeUpPc wired. Werewolf rest rules landed with werewolf itself. Spec: [rest-waiting.md](rest-waiting.md). |
| **Werewolf** | Shipped (werewolf slice): flag and kills, stat swap over the `fWerewolf*` GMSTs, transformation mechanics, claw and silver damage, rest and activation gates, beast body, save v14. Overlay, wolf sounds, projectile silver, and NPC meshes remain. Spec: [werewolf.md](werewolf.md). |
| **Vampire** | Shipped (vampire slice): disease spread by landed melee and corpse loot, the script-driven clan spell set and cure, weather-true sun damage, PcVampire dialogue, crime gate, and the player vampire head. NPC vampire heads and the contraction particle remain. Spec: [vampire.md](vampire.md). |
| **Alchemy, spellmaking and enchanting stations** | No brewing, spellmaking, or enchanting stations. Spec: [alchemy-spellmaking.md](alchemy-spellmaking.md). Combat half: [combat-magic.md](combat-magic.md). |
| **Attributes and skills** | NPC stats and skill/class records parsed; player store feeds barter prices and the character sheet. No training, leveling, or autocalc derivation yet. Spec: [attributes-skills.md](attributes-skills.md). |
| **Level-up** | Shipped (next6), corrected in batch-next31: sleeping-only trigger, real multiplier table, GMST total, trainer/book counter gains, EnableLevelupMenu wired. Spec: [level-up.md](level-up.md). |
| **New game and character creation** | The player always starts at the census boat. No race, class, or birthsign choice. Spec: [character-creation.md](character-creation.md). |
| **Fast travel** | Dialogue Travel service shipped (fast-travel slice): priced silt-strider/boat/mages-guild destinations from actor transport lists, gold-gated buttons, clock advances on exterior trips, interior guild trips instant. Creature carriers (silt striders, boats) pending creature dialogue. No world-map click travel (Morrowind has none). |

## UI and audio

| Topic | Why |
| --- | --- |
| **HUD and menus** | HUD vitals and the main panes shipped (loot, inventory, character, dialogue, journal, map; real font and frame textures). Remaining: magic menus, paper doll, any MyGUI port. Framework: [ui-framework.md](ui-framework.md). |
| **Map** | Done. Local and world maps with fog of war, explored-cell reveal, door marks, and editable notes, saved with the game. Remaining: detect-spell marks. Spec and status: [map.md](map.md). |
| **Loot / container GUI** | Done. Take-all pane shipped with lid animation. |
| **Magic and stats sheets** | Character sheet shipped; starter spells cast with **G**/**H** (phase 84). Remaining: magic sheet UI and paper doll. |
| **Sound / music** | Region music and FX shipped. Remaining: voice and full mix. Spec: [sound-music.md](sound-music.md). |

When a topic is split into a small slice and that slice ships, check it off on the breakdown if there is one, add the small row to [next-topics.md](next-topics.md) only if more of that slice remains, and leave the rest here.
