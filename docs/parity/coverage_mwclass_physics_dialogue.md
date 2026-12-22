# Coverage: mwclass + mwphysics + mwdialogue

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).

Status legend: PORTED = a Java counterpart covers the OpenMW job; PARTIAL = a counterpart exists with named gaps in the Note; MISSING = no counterpart found; SKIPPED = framework/OS plumbing with no gameplay job to port (reason in Note); DEEP = an existing function-level ledger in this folder covers the file (linked in the row, not re-audited here).


OpenMW pin `f4bec41444214a7903bebd178389ca22ca13f646`. Mechanical count (Get-ChildItem *.cpp): mwclass 26, mwphysics 14, mwdialogue 9, total 49. Rows below: 49 + header rows per section (not counted). DEEP rows link existing function-level ledgers and were not re-audited.

## mwclass (26)

| OpenMW file | Job | Java counterpart | Status | Note |
|---|---|---|---|---|
| apps/openmw/mwclass/activator.cpp | Activator class: mesh/physics insert, tooltip, activate script+sound gens | EsmFile ACTI load; CellSceneBuilder placement; BulletWorld bodies | PARTIAL | Placement covered; no Activator activate/tooltip/sound-gen semantics (ACTI not takeable, no script run) |
| apps/openmw/mwclass/actor.cpp | Actor base: speed, encumbrance, position adjust, consume, telekinesis | MovementRules (encumbrance/speeds); NpcMannequin/JvmMwApp actor handling | PARTIAL | Abstract base absorbed by creature/npc paths (see DEEP rows); no consume/telekinesis base |
| apps/openmw/mwclass/apparatus.cpp | Alchemy apparatus item: value/weight/sell/use | EsmObject APPA (takeable); EsmFile load; BarterRules sell path | PARTIAL | Generic item path only; no apparatus tier/alchemy use logic |
| apps/openmw/mwclass/armor.cpp | Armor item: slots, equipment skill, skill-adjusted rating, enchant, condition | EquipRules (slots/canEquip/equip); EsmObject armorType/rating/health | PARTIAL | Slots covered; health stored but scaling/enchant apply noted absent in EsmObject comments |
| apps/openmw/mwclass/bodypart.cpp | BodyPart record rendering insert (head/hair/etc meshes) | EsmBodyPart; NpcMannequin body-part selection | PORTED | Record fields (part/race/flags/type) + mannequin placement cover the insert job |
| apps/openmw/mwclass/book.cpp | Book item: read text, enchant points, value/weight | EsmObject bookText; BookScreen; JvmMwApp canRead/read | PARTIAL | Reading covered; enchant sheet is secondary (no book enchant application) Critic downgrade PORTED->PARTIAL: enchant application, canSell service check, werewolf refusal/sound and enchant points go beyond reading (BookScreen shows title+raw text only). |
| apps/openmw/mwclass/classes.cpp | registerSelf wiring for every MWClass into the class registry | EsmFile record-id dispatch (rec strings) | SKIPPED | Registry plumbing; Java has no MWWorld::Class registry and dispatches on rec id instead |
| apps/openmw/mwclass/clothing.cpp | Clothing item: slots, equipment skill, enchant | EquipRules CLOT slots; EsmObject clothType/parts | PARTIAL | Slot/equip covered; enchant/equipment-skill effects not applied as in C++ |
| apps/openmw/mwclass/container.cpp | Container: store, capacity, lock, respawn, custom data, lid anim | ContainerOpen (activate/take/lid kf); EsmObject.contcontents/ContItem; LootScreen | PARTIAL | Open/loot covered; lock, capacity enforcement, respawn, save custom-data gaps |
| apps/openmw/mwclass/creature.cpp | Creature class: stats, speeds, hit/health, inventory, services | MovementRules + EsmCreature + NpcMannequin | DEEP | Ledger: [apps_openmw_mwclass_creature.cpp.md](../apps_openmw_mwclass_creature.cpp.md) (movement scope) |
| apps/openmw/mwclass/creaturelevlist.cpp | LEVC spawn marker: pick creature on respawn, place it | LevelledCreatures.pick/pickOrRemember; EsmLevc; CellSceneBuilder buildCreature | PARTIAL | Chance-none, level band, nested lists, pick memory covered Critic downgrade PORTED->PARTIAL: respawn lifecycle (delete-previous, place at marker pos/scale, corpse-delay respawn, save state) absent; Java only picks and remembers. |
| apps/openmw/mwclass/door.cpp | Door: swing state, teleport destination, lock, sound anim | DoorSwing (swing/teleport/blockOnPlayer); CellRef dest fields | PARTIAL | Swing+teleport covered; door lock/key/script state absent |
| apps/openmw/mwclass/esm4base.cpp | ESM4 (TES4/FO4) base class impl: render/physics/tooltip | none | SKIPPED | ESM4-format support; JVM-MW loads only Morrowind ESM3 (no ESM4 hits in Java tree) |
| apps/openmw/mwclass/esm4npc.cpp | ESM4 NPC class: equipped gear applier, traits, race | none | SKIPPED | ESM4-format support, same as esm4base.cpp |
| apps/openmw/mwclass/ingredient.cpp | Ingredient item: eat for effects, alchemy gain | UseRules.isIngredient; JvmMwApp eat path + skill use; EsmObject ingredientEffects/Skills/Attributes | PARTIAL | Eat+skill wired in JvmMwApp; known-effect/alchemy crafting UI absent |
| apps/openmw/mwclass/itemlevlist.cpp | LEVI marker class shell (name/tooltip only; rolling lives in getLevelledItem) | EsmLevi.pick; EsmFile LEVI load | PORTED | The roll itself (chance-none, band, recursion) is in EsmLevi.pick |
| apps/openmw/mwclass/light.cpp | Carryable light: equip slot, remaining time, flicker, light insert | EsmObject LIGH flags; ItemTake.bindLight; CellLight/CellLighting | PARTIAL | Fixture/carry lights render; no equip slot in EquipRules.slotFor, no burn-down timer |
| apps/openmw/mwclass/light4.cpp | ESM4 light class (insert even when model empty) | none | SKIPPED | ESM4-format support, same as esm4base.cpp |
| apps/openmw/mwclass/lockpick.cpp | Lockpick tool item: held slot, condition, use | EsmObject LOCK takeable; generic inventory in JvmMwApp | PARTIAL | Item path covered; no unlock action/skill use found in Java |
| apps/openmw/mwclass/misc.cpp | MISC items: gold/key/soul-gem checks, soul-gem value formula | EsmObject MISC takeable; JvmMwApp gold_001 special cases | PARTIAL | Generic take/sell covered; isKey/isSoulGem and gem value formula absent. Batch-next4 (Dec 2026): esm/MiscValue.java ports getValue (gold-stack + soul-gem rules) and barterBaseValue consumes it; Batch-next5 (Dec 2026): rebalance branch reachable via the Game/rebalance soul gem values settings toggle. |
| apps/openmw/mwclass/npc.cpp | NPC class: stats/skills/factions/speeds/hit/inventory/services | MovementRules + EsmNpc + NpcMannequin + JvmMwApp | DEEP | Ledger: [apps_openmw_mwclass_npc.cpp.md](../apps_openmw_mwclass_npc.cpp.md) (movement scope) |
| apps/openmw/mwclass/potion.cpp | Potion item: drink for effects, auto-calc value, known effects | UseRules.isPotion; JvmMwApp drink path; EsmObject potionFlags/effects | PARTIAL | Drink/effects wired; getPotionValue auto-calc and known-effect list absent |
| apps/openmw/mwclass/probe.cpp | Probe tool item: held slot, condition, use | EsmObject PROB takeable; generic inventory | PARTIAL | Item path covered; no trap-disarm action found in Java |
| apps/openmw/mwclass/repair.cpp | Repair tool item: condition, use (repair action) | EsmObject REPA takeable; SkillRules/CombatRules mentions only | PARTIAL | Item path covered; no repair action found in Java |
| apps/openmw/mwclass/static.cpp | Static furniture class: mesh + physics insert | EsmFile STAT; CellSceneBuilder placement; BulletWorld/CollisionMesh bodies | PORTED | Placement+collision is the whole job and is covered |
| apps/openmw/mwclass/weapon.cpp | Weapon item: slots, skill, enchant, condition, ammo/thrown | EquipRules WEAP slots; EsmObject weapon fields; CombatRules damage | PARTIAL | Equip/damage covered; weaponHealth stored-not-scaled per EsmObject comment, enchant apply absent |

## mwphysics (14)

| OpenMW file | Job | Java counterpart | Status | Note |
|---|---|---|---|---|
| apps/openmw/mwphysics/actor.cpp | Physics Actor capsule: half extents, masks, water-walk, standing-on | BulletWorld capsule consts; engine CharacterMotor; NpcMannequin stickLand | PARTIAL | Player capsule covered; no per-actor mask/water-walk physics object |
| apps/openmw/mwphysics/actorconvexcallback.cpp | Bullet convex-sweep callback for actor moves | BulletWorld sweeps (engine CharacterMotor) | SKIPPED | Bullet callback adapter plumbing; queries live in engine/BulletWorld, no separate class needed |
| apps/openmw/mwphysics/closestnotmerayresultcallback.cpp | Closest-ray callback excluding self | BulletWorld.blockedSegment/hitY | SKIPPED | Bullet callback adapter plumbing; same queries in BulletWorld segment tests |
| apps/openmw/mwphysics/contacttestresultcallback.cpp | Contact-pair test callback harvester | engine CharacterMotor contacts | SKIPPED | Bullet callback adapter plumbing, no gameplay class needed |
| apps/openmw/mwphysics/contacttestwrapper.cpp | ContactTestWrapper helpers over Bullet world | engine CharacterMotor/PhysicsProbe | SKIPPED | Thin Bullet wrapper plumbing replaced by jvm-engine probes |
| apps/openmw/mwphysics/heightfield.cpp | Bullet heightfield terrain shape from TES land grid | BulletWorld land triangle mesh; LandRecord/LandMesh | PORTED | Rewrite per docs/physics.md: land tris instead of btHeightfieldTerrainShape |
| apps/openmw/mwphysics/movementsolver.cpp | Kinematic move: capsule sweep, slide, step, unstuck | jvm-engine CharacterMotor via BulletWorld.move | PARTIAL | Numbers passed by BulletWorld (step 34/62, slope 46, gravity 627); see docs/physics.md Critic downgrade PORTED->PARTIAL: storm-velocity modifier and seam-normal logic have no motor counterpart; sweep/slide/step hold. Batch-next24 (Dec 2026): swim landed — feet-level tests, pitch vertical, surface clamp, gravity-scale suppression in the motor (DIFFERS site: motor gains gravityScale, default 1), shore-exit boost as a Java-side DIFFERS patch at the ledge band (no upstream boost exists); true 3D actor steering deferred. |
| apps/openmw/mwphysics/mtphysics.cpp | Multi-threaded physics task scheduler/world | none (single-threaded BulletWorld) | SKIPPED | Threaded-world plumbing; docs/physics.md explicitly says do not port mtphysics |
| apps/openmw/mwphysics/object.cpp | Physics Object: NIF collision shapes, animated shapes, solid flag | CollisionMesh/CollisionTris; BulletWorld cooked bodies + followPose | PARTIAL | Static cooked shapes covered; animated-shape updates only via doors/items follow-pose |
| apps/openmw/mwphysics/physicssystem.cpp | PhysicsSystem facade: actors/objects/projectiles, LOS, water, step | BulletWorld + MovementRules jump wiring | DEEP | Ledger: [apps_openmw_mwphysics_physicssystem.cpp.md](../apps_openmw_mwphysics_physicssystem.cpp.md) (jump scope) |
| apps/openmw/mwphysics/projectile.cpp | Projectile data: caster/target validity, collision update | ProjectilePool (spawn/step/hit); ProjectileMath | PARTIAL | Pool owns caster/target, flight stepping, and hit resolution Critic downgrade PORTED->PARTIAL: Java excludes the shooter only while the shot starts inside his AABB and stores a caster snapshot, not OpenMW always-exclude-caster plus validTargets validity. |
| apps/openmw/mwphysics/projectileconvexcallback.cpp | Bullet convex callback for projectile sweeps | BulletWorld.projectileSweep; ProjectilePool.step | SKIPPED | Bullet callback adapter plumbing; sweep lives in BulletWorld |
| apps/openmw/mwphysics/stepper.cpp | Stepper: step-up/down and slope walk logic | CharacterMotor + BulletWorld STEP_UP/STEP_DOWN/MAX_SLOPE | PORTED | Engine motor implements stepper numbers; NAME_MAP maps Stepper to BulletWorld |
| apps/openmw/mwphysics/trace.cpp | ActorTracer: traceDown/findGround via Bullet | BulletWorld.hitY/floorY; NpcMannequin.stickLand | PORTED | Down-hit ground snap covers tracer job (NAME_MAP: ActorTracer -> stickLand) |

## mwdialogue (9)

| OpenMW file | Job | Java counterpart | Status | Note |
|---|---|---|---|---|
| apps/openmw/mwdialogue/dialoguemanagerimp.cpp | Dialogue session: topics, choices, persuade, services, goodbye, disposition | esm/DialogueManager.java seated in JvmMwApp over live Conditions; DialogueScripts sink | PARTIAL | Wired (Pass 2 dialogue switch): known-topic learning with flags, choice second-response, goodbye commit clamp, persuasion temp/perm + gold, service-refusal search, barter disposition gate. Gaps: restock (no clock), faction reactions empty (no FACTION parse), translation identity, say() ambient unwired, spell-service screens pending. Batch 2 (Dec 2026): persuasion passes live NPC speechcraft; seating gaps otherwise unchanged. |
| apps/openmw/mwdialogue/filter.cpp | INFO filter matching: actor/player/disposition/select-struct tests | esm/DialogueFilter.java (first-match list/search) | PARTIAL | Live selection behind DialogueManager; unset surfaces read neutral (player race/gender/faction ranks pending identity, weather 0, NPC script locals empty); frozen DialogueSelect kept for compat/tests but no longer called by the app. Batch 2 (Dec 2026): playerHealthPercent truncation fixed (filter.cpp:326). Deferred: the wider talkConditions live overrides (race/gender/factions/weather/locals); Function_PcVampire went live with the vampire slice (player Vampirism aggregate). |
| apps/openmw/mwdialogue/journalentry.cpp | JournalEntry/StampedEntry data + ESM save write | JournalEntry record; JvmMwApp journalEntries; JournalScreen | PARTIAL | In-memory append/list covered; ESM save serialization (write) absent. Batch 2 (Dec 2026): literal DialogueJournalEntry/Entry port added under esm/ (sliced entries + defines); the app still records into its flat JournalEntry lists. |
| apps/openmw/mwdialogue/journalimp.cpp | Journal manager: quests, topics, index, save records | JvmMwApp journal list/map; DialogueScripts.Sink.journal | PARTIAL | Advance/list covered; no Journal/Quest objects or save-record counting. Batch 2 (Dec 2026): DialogueJournal/DialogueQuest types ported under esm/ and Journal::addEntry dedup/index semantics wired locally in JvmMwApp.recordJournalStage; full seating deferred. |
| apps/openmw/mwdialogue/keywordsearch.cpp | Clickable topic keywords in response text (trie highlight/parse) | esm/DialogueKeywords.java | PARTIAL | Trie keyword search ported earlier; Batch 2 (Dec 2026) added DialogueKeywordSearchTest ported from OpenMW testkeywordsearch.cpp (15 tests). In-text linking rides the dialogue history links. |
| apps/openmw/mwdialogue/quest.cpp | Quest object: index, entries, finished flag | Snapshot.journal map + JournalEntry list in JvmMwApp | PARTIAL | Stage state implicit in maps; no Quest type (isFinished/setIndex/write absent). Batch 2 (Dec 2026): DialogueQuest ported under esm/ (index/entries/finished); not seated in the app. |
| apps/openmw/mwdialogue/scripttest.cpp | Dev tool: compile-check every INFO result script | DialogueScripts runtime subset runner (not a checker) | SKIPPED | Offline compile-check harness; no runtime/gameplay counterpart needed |
| apps/openmw/mwdialogue/selectwrapper.cpp | SelectWrapper: decode SCVR condition function/argument | DialogueSelect.evaluate/actualValue; EsmDialCondition | PARTIAL | Decode+compare covered for supported functions; unsupported functions stubbed null |
| apps/openmw/mwdialogue/topic.cpp | Topic registry: entries, insert/remove last response | EsmDial topics map; DialogueSelect.offeredTopics | PARTIAL | Static INFO lists per topic; no mutable Topic registry with last-response removal. Batch 2 (Dec 2026): DialogueTopic ported under esm/; its dedup rule and exact actor-name removal wired locally in JvmMwApp.addTopic/removeLastAddedTopicResponse. |

## Counts

PORTED=6 PARTIAL=29 MISSING=0 SKIPPED=11 DEEP=3 total=49 (matches mechanical 26+14+9; 4 PORTED downgraded to PARTIAL on critic re-audit; Batch 2, Dec 2026: keywordsearch MISSING→PARTIAL).


Critic re-audit (PORTED claims checked against OpenMW and Java bodies): PORTED downgraded to PARTIAL where gaps were substantiated; notes appended in those rows.
