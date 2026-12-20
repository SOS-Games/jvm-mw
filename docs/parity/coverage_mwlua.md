# Coverage: apps/openmw/mwlua + shipped omw Lua scripts

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).

Status legend: PORTED = a Java counterpart covers the OpenMW job; PARTIAL = a counterpart exists with named gaps in the Note; MISSING = no counterpart found; SKIPPED = framework/OS plumbing with no gameplay job to port (reason in Note); DEEP = an existing function-level ledger in this folder covers the file (linked in the row, not re-audited here).

PROVENANCE DEFECT (critic finding, verified at synthesis): the 10 Lua rows below classify the build-msvc copy (`openmw/build-msvc/Release/resources/vfs-mw/scripts/omw`), not the pin source tree. The openmw checkout HEAD was verified to equal the pin above, and at that pin `files/data/scripts/omw` holds 40 Lua files, disjoint from the 10 build-copy files. `skillhandlers.lua` in the source tree is covered by the DEEP ledger linked from the playerskillhandlers row; the other 39 source scripts have no row here and are unclassified pending a re-sweep of the source inventory. The 63 .cpp and 12 header-only .hpp rows are unaffected (critic verified the header set exactly).


Mechanical inventory (Get-ChildItem): 63 `.cpp` under `apps/openmw/mwlua`
(38 root + 25 `types/`), 52 `.hpp` (paired headers folded into their `.cpp`
row; 12 header-only areas get their own row), 10 `.lua` under
`build-msvc/Release/resources/vfs-mw/scripts/omw`. Rows below:
63 + 12 + 10 = 85.

Java Lua finding: `jvm-engine/engine-lua` is a generic sandboxed LuaJ host
(`LuaHost`, game-agnostic, opened) but `jvm-mw` core has zero references to it
(search for `sosgames.engine.lua|LuaHost|LuaScript` in core: no hits;
positive control: same pattern hits in `engine-lua`). So no `openmw.*` Lua
package is registered anywhere in Java. Rule used: game-facing Lua API
surface = MISSING (underlying data/mechanics noted where a Java class was
opened); pure Lua-VM plumbing with no gameplay meaning absent Lua = SKIPPED;
script mechanics reimplemented natively in Java = PARTIAL. No mwlua deep
ledger exists in `docs/parity`; the one DEEP row links the existing
skillhandlers ledger.

Counts: PORTED=0 PARTIAL=15 MISSING=59 SKIPPED=10 DEEP=1 total=85. (Batch 3, Dec 2026: host + 12 binding rows moved to PARTIAL; omw default script load set is only the conditional worldeventhandlers opt-in — mechanics scripts stay native to avoid double-apply.)

| OpenMW file | Job | Java counterpart | Status | Note |
|---|---|---|---|---|
| `apps/openmw/mwlua/animationbindings.cpp` | Lua animation API: bone groups/priorities, playQueued, VFX spawn/remove | `lua/AnimationBindings.java` | PARTIAL | Batch 3 (Dec 2026): animation tables ported and unit-tested; Callbacks default until mannequin animation services are wired. |
| `apps/openmw/mwlua/birthsignbindings.cpp` | Lua BirthSign record usertype: id, name, description, texture, spells | none | MISSING | Birthsign data exists in Java esm package (listed); Lua surface missing |
| `apps/openmw/mwlua/camerabindings.cpp` | Lua camera API: modes, FOV, view distance, viewport matrices | none | MISSING | No Lua camera API in Java |
| `apps/openmw/mwlua/cellbindings.cpp` | Lua Cell usertype and per-cell object listing `getAll(type)` | `lua/CellBindings.java` | PARTIAL | Batch 3 (Dec 2026): Cell usertype + getAll ported and unit-tested; object lists default until CellSceneBuilder enumeration is wired. Batch-next (Dec 2026): `luasvc/LuaServiceAdapters.cellCallbacks` wired in JvmMwApp over the loaded cell (name/grid/water/pathGrid/getAll with handle registry cleared on cell change). |
| `apps/openmw/mwlua/classbindings.cpp` | Lua Class record usertype: attributes, major/minor skills, specialization | none | MISSING | `esm/EsmClass.java` listed; Lua surface missing |
| `apps/openmw/mwlua/contentbindings.cpp` | `openmw.content`: read-only record stores, GMST values, fallback maps, mutable record drafts | none | MISSING | No content-store Lua API; no Java fallback-map system found |
| `apps/openmw/mwlua/corebindings.cpp` | `openmw.core`: content files, time, GMST, global events, quit, l10n, difficulty | `lua/CoreBindings.java` | PARTIAL | Batch 3 (Dec 2026): openmw.core ported and unit-tested (time/GMST/contentFiles/difficulty seams); CoreSeam defaults until TimeAdvancer/settings/GMST sources are wired. Batch-next (Dec 2026): coreSeam wired in JvmMwApp (simulation time from the play clock, paused=isLoading, frame duration; difficulty from the clamped settings value through a live seam). GMST wired in Batch-next2 (`luasvc/GmstLookup` over retained EsmFile GMST records); gameTime still 0 (no game clock). |
| `apps/openmw/mwlua/coremwscriptbindings.cpp` | Lua MWScript record usertype: id plus script text | none | MISSING | No MWScript record Lua type in Java |
| `apps/openmw/mwlua/debugbindings.cpp` | `openmw.debug` toggles: render mode, god mode, AI, collision, MWScript, reloadLua, navmesh | none | MISSING | No debug Lua package in Java |
| `apps/openmw/mwlua/dialoguebindings.cpp` | Lua ESM3 Dialogue and DialInfo stores and record fields | none | MISSING | `esm/EsmDial*` listed; Lua surface missing |
| `apps/openmw/mwlua/engineevents.cpp` | Dispatches engine events to Lua engine handlers | none | MISSING | Event routing exists only for Lua; no Java counterpart |
| `apps/openmw/mwlua/factionbindings.cpp` | Lua Faction and FactionRank usertypes: ranks, reactions, attributes, skills | none | MISSING | No faction Lua API in Java |
| `apps/openmw/mwlua/inputbindings.cpp` | Lua input usertypes: key, touch, action and trigger infos | `lua/InputBindings.java` | PARTIAL | Batch 3 (Dec 2026): input tables ported and unit-tested; action/trigger registries default until input services are wired. |
| `apps/openmw/mwlua/itemdata.cpp` | ItemData dynamic Lua properties: condition, charge, soul, enchant charge, with script-context checks | none | MISSING | Item instance data exists in Java (`esm/ItemInstance.java` listed); Lua surface missing |
| `apps/openmw/mwlua/landbindings.cpp` | Lua land API: terrain height lookup by position or cell | none | MISSING | `esm/LandRecord.java` listed; Lua surface missing |
| `apps/openmw/mwlua/localscripts.cpp` | LocalScripts container plus `openmw.self`: controls, AI package stacking (combat, pursue, follow, escort, wander, travel) | none | MISSING | `esm/AiPackage.java` listed; Lua self API missing |
| `apps/openmw/mwlua/luabindings.cpp` | Registers all `openmw.*` Lua packages for global, local, menu, player and load contexts | `lua/LuaGameHost.java` (init registers all binding packages) | PARTIAL | Batch 3 (Dec 2026): package registration wired in JvmMwApp.initLuaHost; local/menu/load containers not yet built (global only). |
| `apps/openmw/mwlua/luaevents.cpp` | Lua-to-Lua event queues: local, global and menu event batching, save and load of pending events | none | MISSING | Plumbing for Lua events only |
| `apps/openmw/mwlua/luamanagerimp.cpp` | LuaManager: LuaState limits and profiler, LuaScriptsCfg config, storage packages, script lifecycle, GC stepping | `lua/LuaGameHost.java` + engine-lua dep in core/build.gradle | PARTIAL | Batch 3 (Dec 2026): manager lifecycle over engine LuaHost (instruction limit 100M per OpenMW cfg, global container, update/save/load/newGame hooks); wired in JvmMwApp create/render/dispose with fail-safe logging. Local/menu containers and per-context isolation deferred (engine host-global modules). Batch-next (Dec 2026): `synchronizedUpdate` now runs per frame beside `update` (onFrame handlers fire); Batch-next2 (Dec 2026): newGameStarted fires at chargen finish and gameLoaded at save apply; Lua save-blob persistence still deferred. |
| `apps/openmw/mwlua/magicbindings.cpp` | `openmw.magic`: spell, enchantment and effect stores; actor spell and active-effect access | `lua/MagicBindings.java` | PARTIAL | Batch 3 (Dec 2026): openmw.magic tables ported and unit-tested; spell/effect stores default until Spells/EffectInstances are wired. Batch-next (Dec 2026): `luasvc/LuaServiceAdapters.magicCallbacks` wired with ESM spell/enchant/effect record lookups; per-actor spell add/remove stays no-op (no actor Spells lookup seam). |
| `apps/openmw/mwlua/magictypebindings.cpp` | Lua record types for potion, spell and enchantment effect lists; EffectParams conversion | none | MISSING | Effect data exists in Java cast lists; Lua surface missing |
| `apps/openmw/mwlua/markupbindings.cpp` | `openmw.markup`: YAML loading from VFS or string into Lua | none | MISSING | No markup Lua API in Java |
| `apps/openmw/mwlua/menuscripts.cpp` | MenuScripts container plus `openmw.menu`: game state, new, load, save, delete game, save listing, quit | none | MISSING | No menu Lua API in Java |
| `apps/openmw/mwlua/mwscriptbindings.cpp` | Lua-to-MWScript bridge: script globals, locals, start, stop, isRunning | `esm/DialogueScripts.java` (opened) | MISSING | Java has no MWScript engine; DialogueScripts covers only the dialogue INFO result-line subset, not this bridge |
| `apps/openmw/mwlua/nearbybindings.cpp` | `openmw.nearby`: raycasts, pathfinding, random points, PRNG roll | none | MISSING | Navmesh data exists in Java (`render/NavmeshQuery.java` hit); Lua surface missing |
| `apps/openmw/mwlua/objectbindings.cpp` | GameObject userdata: position, rotation, teleport, owner, faction, rank; object lists | `lua/ObjectBindings.java` | PARTIAL | Batch 3 (Dec 2026): GameObject userdata ported and unit-tested (handle-map model for engine LuaValues); callbacks default until world object services are wired. |
| `apps/openmw/mwlua/objectlists.cpp` | Tracks scene objects into Lua global and local object groups | none | MISSING | Bookkeeping for Lua object groups only |
| `apps/openmw/mwlua/postprocessingbindings.cpp` | `openmw.postprocessing`: shader technique load, enable, disable, uniforms | none | MISSING | No postprocessing Lua API in Java |
| `apps/openmw/mwlua/racebindings.cpp` | Lua Race record usertype: spells, skills, height, weight, attributes | none | MISSING | `esm/EsmRace.java` listed; Lua surface missing |
| `apps/openmw/mwlua/regionbindings.cpp` | Lua Region record usertype: map color, sleep list, weather probabilities, sounds | none | MISSING | Region data used by `audio/MusicSets.java` (opened); Lua surface missing |
| `apps/openmw/mwlua/soundbindings.cpp` | `openmw.ambient`: 3D sound play and stop, music streaming, say and subtitles; Sound record type | none | MISSING | Java audio is native (`audio/AudioBox.java` opened); Lua ambient API missing |
| `apps/openmw/mwlua/stats.cpp` | Actor stats usertypes for Lua: dynamic, attribute, skill, level, AI, reputation | none | MISSING | `actor/ActorStats.java` etc. listed (not opened); Lua surface missing |
| `apps/openmw/mwlua/types/activator.cpp` | Lua Activator record type plus record-draft creation | none | MISSING | No Lua type bindings in Java; record data via esm package (listed) |
| `apps/openmw/mwlua/types/actor.cpp` | Lua Actor object type: equipment slots, stance, selected spell and item | none | MISSING | Actor mechanics exist natively in Java; Lua surface missing |
| `apps/openmw/mwlua/types/apparatus.cpp` | Lua Apparatus (alchemy tool) record type | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/armor.cpp` | Lua Armor record type plus record-draft creation | none | MISSING | No Lua type bindings in Java; armor data via esm package (listed) |
| `apps/openmw/mwlua/types/book.cpp` | Lua Book and Scroll record type, mutable and draft variants | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/clothing.cpp` | Lua Clothing record type plus record-draft creation | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/container.cpp` | Lua Container record type plus inventory content accessor | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/creature.cpp` | Lua Creature record type plus draft: attacks, soul value, combat stats, move flags | none | MISSING | `esm/EsmCreature.java` listed; Lua surface missing |
| `apps/openmw/mwlua/types/door.cpp` | Lua Door record and object types (state, destination cell), ESM3 and ESM4 | none | MISSING | Door teleport and swing ported natively (phase11-doors.md); Lua surface missing |
| `apps/openmw/mwlua/types/ingredient.cpp` | Lua Ingredient record type: four effects, mutable and draft variants | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/item.cpp` | Lua Item object helpers (deprecated charge accessors, isCarriable) plus ItemData bindings | none | MISSING | Body opened (32 lines); no Lua item API in Java |
| `apps/openmw/mwlua/types/levelledlist.cpp` | Lua levelled creature and item list record types plus random ID roll | none | MISSING | `esm/LevelledCreatures.java` listed; Lua surface missing |
| `apps/openmw/mwlua/types/light.cpp` | Lua Light record type: color, radius, duration, flags, plus draft | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/lockable.cpp` | Lua Lockable object mixin: lock level, key and trap spell get and set | none | MISSING | Lock and trap mechanics not wired to any Lua surface in Java |
| `apps/openmw/mwlua/types/lockpick.cpp` | Lua Lockpick record type | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/misc.cpp` | Lua Miscellaneous record type (isKey and flags) plus draft with soul fields | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/npc.cpp` | Lua NPC record type plus draft (race, class, faction, services) and NPC object extras | none | MISSING | `esm/EsmNpc.java` listed; Lua surface missing |
| `apps/openmw/mwlua/types/player.cpp` | Lua Player object extras: set birthsign and faction, journal topics and entries | `lua/PlayerBindings.java` | PARTIAL | Batch 3 (Dec 2026): Player extras ported and unit-tested; journal/birthsign/faction callbacks default until wired. |
| `apps/openmw/mwlua/types/potion.cpp` | Lua Potion record type plus createRecordDraft from a Lua table | none | MISSING | Body opened; no Lua type bindings in Java |
| `apps/openmw/mwlua/types/probe.cpp` | Lua Probe (security tool) record type plus draft | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/repair.cpp` | Lua Repair (armorer tool) record type | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/static.cpp` | Lua Static record type (model property only) | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/terminal.cpp` | Lua ESM4 Terminal record type: id, text, result text | none | MISSING | No Lua type bindings in Java |
| `apps/openmw/mwlua/types/types.cpp` | `openmw.types` registry: assembles all type tables, hidden-marker filtering | none | MISSING | Registry for the missing Lua type surface |
| `apps/openmw/mwlua/types/weapon.cpp` | Lua Weapon record type plus draft: damage, reach, speed, flags | none | MISSING | No Lua type bindings in Java; weapon data via esm package (listed) |
| `apps/openmw/mwlua/uibindings.cpp` | `openmw.ui`: HUD visibility, console, fonts and colors, element and layer construction | `lua/UiBindings.java` + `lua/SettingsBindings.java` | PARTIAL | Batch 3 (Dec 2026): openmw.ui + registerSettingsPage surface ported and unit-tested; UiSeam defaults until window-manager services are wired. Batch-next (Dec 2026): settings storage wired in JvmMwApp (`luasvc/LuaSectionStores`, GLOBAL mode for global scripts); the settings-backed UiSeam is deferred because SettingsStore is built in buildUi after Lua init. |
| `apps/openmw/mwlua/userdataserializer.cpp` | Binary serialization of Lua userdata (object id lists) for events and savegames | none | SKIPPED | Lua-VM plumbing; nothing to serialize absent Lua |
| `apps/openmw/mwlua/vfsbindings.cpp` | `openmw.vfs`: file exists, open, read, write, seek handles, path listing | none | MISSING | Java VFS exists natively (`vfs` package listed); Lua surface missing |
| `apps/openmw/mwlua/weatherbindings.cpp` | Lua Weather record usertype and store: weather fields get and set, interval colors | none | MISSING | No weather Lua API in Java |
| `apps/openmw/mwlua/worker.cpp` | Worker thread running Lua updates off the main thread | none | SKIPPED | Threading plumbing for Lua only; no gameplay counterpart needed |
| `apps/openmw/mwlua/worldbindings.cpp` | `openmw.world`: time advance, cell lookup, createObject, createRecord into the ESM store | `lua/WorldBindings.java` | PARTIAL | Batch 3 (Dec 2026): openmw.world ported and unit-tested; createObject/createRecord/teleport callbacks default until world services are wired. Batch-next (Dec 2026): `luasvc/LuaServiceAdapters.worldCallbacks` wired (advanceTime through the renderer lighting cycle, current-cell lookup/snapshot); createObject/createRecord/teleport still default (no spawn seam). The DateTimeManager calendar fork is ready but unwired. |
| `apps/openmw/mwlua/context.hpp` | MWLua Context struct: script context kind (menu, global, local, load) plus manager, LuaState, serializer, lists, events pointers | none | SKIPPED | Header-only Lua plumbing; no independent gameplay job |
| `apps/openmw/mwlua/globalscripts.hpp` | GlobalScripts container: object, actor, item, new-game, player, activate, use-item, new-exterior handlers | `lua/LuaGameHost.java` (global container) | PARTIAL | Batch 3 (Dec 2026): global script container ported (register/run/update/save/load hooks); local object scripts remain unbuilt (no per-ref script storage). |
| `apps/openmw/mwlua/idcollectionbindings.hpp` | Template helper building read-only RefId tables for Lua | none | SKIPPED | Header-only binding helper; folded into missing bindings |
| `apps/openmw/mwlua/inputprocessor.hpp` | Template routing SDL, controller, touch and mouse events to Lua handlers | none | MISSING | Lua input delivery; no Java counterpart |
| `apps/openmw/mwlua/loadscripts.hpp` | LoadScripts container: onContentFilesLoaded handler | none | MISSING | Lua lifecycle container; no Java counterpart |
| `apps/openmw/mwlua/object.hpp` | Object, GObject and LObject lifetime-safe Ptr userdata wrappers for Lua | none | SKIPPED | Header-only Lua userdata plumbing |
| `apps/openmw/mwlua/objectvariant.hpp` | ObjectVariant holding self, local or global Lua object handles | none | SKIPPED | Header-only Lua plumbing |
| `apps/openmw/mwlua/playerscripts.hpp` | PlayerScripts container (LocalScripts subclass): onFrame, quest update, console command, UI mode, input | none | MISSING | Lua lifecycle container; no Java counterpart |
| `apps/openmw/mwlua/recordstore.hpp` | Template record(id) and records accessors for Lua content stores | none | SKIPPED | Header-only binding helper; folded into missing bindings |
| `apps/openmw/mwlua/types/modelproperty.hpp` | Template model property for Lua record usertypes | none | SKIPPED | Header-only binding helper |
| `apps/openmw/mwlua/types/servicesoffered.hpp` | Service flag to name table (19 NPC services) for Lua types | none | SKIPPED | Header-only name table for Lua bindings only |
| `apps/openmw/mwlua/types/usertypeutil.hpp` | Template property and setter helpers for mutable Lua record usertypes | none | SKIPPED | Header-only binding helper |
| `scripts/omw/combat/common.lua` | Registers the OMWCombat settings page and group (three combat toggles) | none | MISSING | Lua settings registration only; no Java settings page found |
| `scripts/omw/combat/global.lua` | One line registering the combat settings group in global scripts | none | MISSING | Registration only; no Java counterpart |
| `scripts/omw/combat/local.lua` | Per-actor combat: armor skill by weight, skill-adjusted and condition-scaled armor rating, armor wear | `esm/CombatRules.java`, `esm/SkillRules.java` (opened) | PARTIAL | Native rules cover hit, damage, shield and armor math with vanilla defaults; condition and spell terms left out per class header; armor wear done per missing-items.md |
| `scripts/omw/combat/menu.lua` | One line registering the combat settings page in menu scripts | none | MISSING | Registration only; no Java counterpart |
| `scripts/omw/music/helpers.lua` | Playlist field defaults, track listing from `music/<id>/`, shuffle and stored track order | `audio/MusicSets.java` (opened) | PARTIAL | Native code lists VFS music files and picks region sets; stored playlist order and shuffle not ported |
| `scripts/omw/music/music.lua` | Playlist registry and priorities, battle versus explore switching, player-death track | `audio/AudioBox.java`, `audio/MusicSets.java` (opened) | PARTIAL | Native region explore playback with crossfade exists; no battle playlist, priorities, death track or settings toggle |
| `scripts/omw/music/settings.lua` | Registers the OMWMusic settings page and group (CombatMusicEnabled) | none | MISSING | Lua settings registration only; no Java counterpart |
| `scripts/omw/playerskillhandlers.lua` | Player skill-up handlers: progress requirement, level-up options, jail skill branch | `esm/SkillRules.java` (opened) | DEEP | Function-level ledger: [files_data_scripts_omw_skillhandlers.lua.md](../files_data_scripts_omw_skillhandlers.lua.md) (covers skillhandlers.lua plus this file; PORTED 13, DIFFERS 7, MISSING 3, SKIPPED 1) |
| `scripts/omw/cellhandlers.lua` | onNewExterior: spawns fish (`h2o_all_lev-2`) around the player in exterior cells | none | MISSING | No Java hits for fish spawning (searched); mechanic not ported |
| `scripts/omw/esmfallbacks.lua` | On load, injects default statics, GMSTs and fallback values into the content stores | none | MISSING | No Java fallback-map system found; rules classes hardcode vanilla values (opened headers) |

