# Parity missing items and blockers

Rollup of every MISSING and DIFFERS item from the per-file ledgers in this
folder. For the plain-language version grouped by system, see
[missing-systems.md](../missing-systems.md). OpenMW pin for the current pass: `f4bec41444214a7903bebd178389ca22ca13f646`
(tag openmw-0.51.0). Update this file in the same change whenever a ledger
status changes, and keep the counts honest.

Current totals across the twenty combat, barter, spell, movement, and
skill ledgers plus the awareness and item-health rows added with topics
21-25 (184 functions): PORTED 121, DIFFERS 50, SKIPPED 6, MISSING 7.
Totals refreshed by the full audit of Dec 2026 (seven rows moved from
PORTED to DIFFERS on re-verification; see the ledgers), then topics 11-15
(combat knockdown and gates, tradewindow verification, derived
disposition, aicombataction flee and range wiring, skillhandlers fall
and armor training), topics 16-20 (weaponpriority and spellpriority
ratings, best-action selection, canFight gates, attack cooldown), and
topics 21-25 (item condition and wear, enchantment charge, awareness
and sneak, water mediums, reaction cadence), then the spell-service
wiring pass (the thirteen spell screens seated behind dialogue
services and inventory triggers; skill-gain sites and the per-unit
player cut remain), then the chargen boot gate (menu-first new
game; saves remain), then the per-unit player cut (player store
done; NPC stores and saves remain), then the movement live-GMST pass
(the 26 speed, jump, and fall GMSTs read live; swim sneak base and
jump fatigue clamp made literal; werewolf run multiplier inside
MovementRules.npcMaxSpeed; counts unchanged), then the mods/configs pass (layered openmw.cfg sections and userconfig settings.cfg into SettingsStore; cfg data= dirs as VFS roots; cfg-first fallback seeding; the two new ledgers below add 22 functions: PORTED 2, DIFFERS 12, SKIPPED 1, MISSING 7), then the OpenMW save import pass (read-only .omwsave conversion behind loadOmwSave plus the noSaveWrites write guard; its ledger adds 5 functions: PORTED 0, DIFFERS 2, SKIPPED 2, MISSING 1).

## Port order (full audit, Dec 2026)

Ranked by blocker: portable now first, then needs-subsystem in dependency
order, then blocked. Three ledgers need no work: creature, class, and
physicssystem have no open rows.

1. spellresistance.cpp — done (full tables, gate dropped, float roll)
2. npc.cpp — done (actor inventory weight summed for speed)
3. magiceffects.cpp — done (EffectParam store with 1/1024 truncation)
4. spells.cpp — done (per-actor spell list, purge layer, TYPE_POWER fix)
5. activespells.cpp — done (purge/merge, caster identity, worn constant-effect scan)
6. spellcasting.cpp — done (flags, explode splash, bolt formula; item charge landed with topic 22)
7. character.cpp — done (sneak stance, plain jump clip, player fall damage)
8. aicombat.cpp — done (flee blind-run, combat-move subsets, LOS timer, turn epsilons)
9. spelleffects.cpp — done (cure and dispel purges, sun gate, fortify base branch)
10. spellutil.cpp — done (ingredient formula, cost floor, potion autocalc; charge spend landed with topic 22)
11. combat.cpp — done (knockdown timer, block gates, NPC enchant burns,
    projectile store; shield durability landed with topic 21)
12. tradewindow.cpp — verified (haggle gate and 75 percent caps already
    wired; condition, ownership, and borrowed-stack models block the rest)
13. mechanicsmanagerimp.cpp — done (derived disposition math ported and
    wired into prices and the haggle roll; race, faction, and bounty
    inputs gated until that state exists)
14. aicombataction.cpp — done (vanilla weapon and spell ratings ported,
    flee decision and attack ranges wired; full best-action selection
    waits on the rateWeapon and rateSpell ports)
15. skillhandlers.lua — done (fall training, per-hit armor training;
    service UIs, jail, and character creation remain)
16. weaponpriority.cpp — done (rateWeapon and rateAmmo ported; werewolf,
    per-instance health, and underwater fraction inputs gated)
17. spellpriority.cpp — done (rateEffect, rateEffects, rateSpell,
    ratePotion, rateMagicItem ported; summoned map and swim inputs gated)
18. aicombataction.cpp finish — done (prepareNextAction selector wired;
    getBestActionRating not ported as a function, single target only)
19. canFight — done (gates ported and wired with injected world answers;
    awareness and water queries landed with topics 23-24)
20. aicombat leftovers — done (attack cooldown values wired; reaction
    slicing landed with topic 25, wind-up and voice lines remain)
21. item condition — done (pooled per-record condition, wear writers,
    armor and shield wear, barter scaling)
22. enchantment charge — done (charge window, spend sites, timed
    recharge; player WhenUsed surface remains)
23. awareness and sneak — done (awarenessCheck, cached rolls, engage
    scan, sneak training; creature AIDT fight and stealth parsed)
24. water mediums — done (cell water levels, WaterRules, canFight and
    canMoveByZ feeds; swim locomotion remains)
25. reaction cadence — done (DeviatingPeriodicTimer ticks, flat 0.25
    cooldown steps, strength sampling; wind-up hold remains)
26. spell-service wiring — done (thirteen screens seated; dialogue
    services Any-then-specific; inventory triggers via
    ServiceTriggers; transport and enchant-points parsed; station
    activation, skill-gain sites, and per-unit player identity remain)
27. chargen boot gate — done (menu before census load; controller
    over eight screens; build applies; Esc veto overlays the menu;
    saves, chargen door script exit, and preview-by-actor remain)
28. per-unit player cut — done (ContainerStore player inventory;
    worn exact units; timed recharge on the store; NPC stores and
    exact-entry barter remain for Phase 8, saves for Phase 9)
29. NPC/merchant stores + saves slice 1 — done (actor stores with
    per-unit wear/recharge/counts/corpse; exact-entry barter with
    timed gold restock; settings.cfg boot load + bound writers;
    save/load/quicksave wired in-game; autosave-on-wait landed with
    batch-next6, the calendar surface remains)

## Whole-project coverage sweep

The Dec 2026 sweep classified every OpenMW game source file against the
Java tree, one row per file (components at directory level). Full tables
and per-file notes: [coverage.md](coverage.md). These file-level counts
sit beside the function totals above: 439 rows covering 821 `.cpp` files
(plus header-only and Lua rows) — PORTED 9, PARTIAL 261, MISSING 83,
SKIPPED 66, DEEP 20 (counts refreshed Dec 2026 through the batch-next
slices; deep files link back to the function ledgers
rolled up in this file). The shape of the remaining work:

- Interface windows (updated by the 2026-12 mwgui batch, then wiring
  Pass 1): 72 of 82 files are PARTIAL and only 1 remains MISSING
  (video widget; the pickpocket item model landed Dec 2026 and
  its activation wiring landed in the pickpocket slice, in-game
  confirmation pending). The mwgui batch landed 97
  files (pure rules + screens); wiring Pass 1 seated the foundations
  (FontRegistry/MwFontMeasurer over retained bitmap fonts, per-unit
  ContainerStore for world containers, SettingsStore at boot) and
  swapped the book and journal screens onto BookWindowScreen /
  JournalWindowScreen. The dialogue switch then seated
  DialogueManager behind DialogueWindowScreen (first-match replies,
  goodbye disposition commit, persuasion rolls, service-refusal
  speech; DialogueScreen retired). The spell-service pass then
  seated the thirteen spell screens: dialogue services route
  Any-then-specific refusal into spell buying, travel (NPC/CREA
  transport now parsed), spellmaking, enchanting, training,
  merchant repair, and companion share; inventory use routes
  through ServiceTriggers (apparatus opens alchemy, repair tools
  open self-repair, filled soul gems open the prompt, combat and
  empty-gem guards message). The chargen pass then seated the boot
  gate: menu before the census load, the eight chargen screens
  under ChargenController, build applies (bases, seeded spells,
  derived vitals, synthetic avatar), skill-use major/minor flags
  live, and the C sheet fed from StatsSheetModel with identity
  lists. Bypass debug modes (shot/tp/cell/interior/previews) skip
  the gate unchanged. The per-unit player cut then landed: the
  player inventory is a ContainerStore of stacks with per-entry
  condition, enchantment charge, and soul; worn slots hold exact
  units. Phase 8 then landed: NPC actors carry their own stores
  (wear, recharge, counts, corpse all per-unit), barter commits
  exact entries against the live merchant store with timed gold
  restock, and Phase 9 slice 1 wired saves (save/load/quicksave
  in-game, settings.cfg boot load with bound DebugVars writers,
  true-staging settings Cancel). The UI layout parity pass then
  rebuilt the four inventory windows at their `.layout` geometry
  (stats 500x342 pane, inventory 600x300 with tabs/encumbrance/
  avatar box, spells 300x600, map 300x300 on M), the shared panel
  chrome (black fill at the 0.84 menu-transparency default, 4px
  border, 8px client margin), and caption plates (player name,
  readied weapon or Hand to Hand, selected spell or None, cell
  name); the book window gained its parchment background
  (tx_menubook.dds) so its black text reads again. The gui-scale
  pass then landed: viewport gui scaling ([GUI] scaling factor
  clamped 0.5-8 times the integer drawable/window ratio, virtual
  size truncated like upstream), tracked placement fractions for
  stats, inventory, spells, map, and container with responsive
  pane relayout (inventory adjustPanes half-aspect left pane,
  stats 0.44 split), and bottom-center message anchoring. Batch 6
  slice 1 then landed: journal topics feed (recorded responses replay
  in the topics pane), HUD spell-box spell-window entry, world-book
  Take button, and companion minimumprofit plumbing over a new SCPT
  parse (inert on Morrowind.esm alone; Tribunal scripts declare it).
  Batch 6 slice 2 then landed: HUD cell-name toast (5s), breath bar
  with drowning damage (fHoldBreathTime 20, fSuffocationDamage 3/s),
  HUD weapon box (click toggles inventory), active-effect icon strip,
  dialogue/barter/settings tracked-fraction anchors (position-only;
  fixed content does not stretch to the rect), and a real loading
  fraction (parse quarter, then builder land/models/collision stages).
  Batch 2 (native mechanics + dialogue) then landed in parallel
  slices: AI packages (avoid-door, breathe, cast, face, pursue,
  obstacle + steering) ported and tested standalone but unwired
  (stacking triggers need the script VM, crime bookkeeping, NPC
  breath state, and stepPath feeds); security/repair/pickpocket/
  difficulty rules ported (repair flow wired with credit, messages,
  and spent-tool removal; difficulty wired at the elemental-shield
  site; security locks landed earlier and the pickpocket
  container mode landed in the pickpocket slice, in-game
  confirmation pending); dialogue journal/topic/quest types
  and keyword-search tests ported (Journal::addEntry dedup/index
  semantics and topic dedup wired locally; full seating deferred);
  combat predicates, hand-to-hand full form, projectile normal-
  weapon verdict, and enchanted-item cooldown wired; magic
  drain/absorb dynamic kinds ported (caster-pool stamping and
  world-op sites deferred). Still unwired behind named blockers:
  station activation (altars are script-driven upstream),
  alchemy tracked fraction (packed layout stays centered), font
  reload at gui scale above 1 (fonts keep boot size and blur), and
  fraction reapply on every resize (upstream applies fractions at
  open/mode-change only),
  map terrain tiles, fog, world map, and marker note editing,
  autosave on rest/wait (no wait UI constructed in the app yet)
  and the quickload key, pooled fallbacks and corpse per-unit
  projection (Phase 4 deletions),
  skill-gain sites for crafting and service use,
  world drop spawn, and GMST parsing (deferred except the parses
  Pass 1 consumed).
- Lua is absent from the game: the engine ships a generic Lua host, but
  the game core never calls it, so all 71 mwlua binding rows are missing
  (the mechanics those scripts implement were ported natively where
  topics needed them).
- The Morrowind script VM now exists as a library (Batch 1, Dec 2026):
  compiler, interpreter, locals/globals/manager, and all 12 extension
  opcode sets ported and unit-tested in the `mwscript` package, with
  a keyword bridge feeding every extension table to the compiler.
  It is not yet driven by the app: BNAM dialogue scripts still run
  through the older DialogueScripts mini-executor (switching needs
  the OpenMW choice flow), attached/global scripts have no per-ref
  locals storage or activation seam, globals lose their type letter
  at parse, and every extension Callback defaults to no-op until its
  game service is wired. Script-driven packages (Batch 2 AI) stay
  blocked on that wiring. The host factory and stores now exist
  library-side (`mwscript/MwScriptHost.java`, Batch-next Dec 2026).
  Global and per-ref firing went live in Batch-next2 (Dec 2026);
  by-ref activation and the BNAM switch stay deferred.
- Batch-next29 object scripts landed (Dec 2026): startup globals run
  ('main' + SSCR ids parsed at load), StartScript/StopScript/
  ScriptRunning are live with resolved targets, CellChanged reads a
  level flag in upstream frame order (locals, globals, clear),
  scripted refs join/leave the run list live and their locals survive
  cell reloads by takeKey, AI stack/query/combat opcodes reach the
  mannequin package stacks (player-target combat only), non-player
  container stores and container-held item scripts run, PlaySound
  plays, and per-ref locals plus the global registry persist in save
  v10 (v9 loads zero-init). Still deferred: control-switch and
  animation script bundles (no seams), Face and AI settings,
  actor-vs-actor scripted combat, player-held item scripts, corpse
  one-shot runs, cross-cell move locals copy, and per-opcode fidelity
  audit. Details: `coverage_mwscript_state_input_sound.md`.
- The Lua surface now exists as a library (Batch 3, Dec 2026):
  `lua/LuaGameHost.java` plus twelve binding classes port the
  `openmw.*` tables and the global lifecycle over `engine-lua`,
  wired fail-safe in the app. Core/settings/cell/world/magic callbacks
  are service-backed since Batch-next (Dec 2026); the rest default to
  no-op or zero until their game service is wired, local (object)
  scripts are not built, and the only default script load is the
  conditional `worldeventhandlers` opt-in. Details:
  `coverage_mwlua.md`.
- Lua mods actually run (Lua batch, Dec 2026): all five script
  containers (LOAD/GLOBAL/MENU/LOCAL/PLAYER) with queued engine/lua
  events, `.omwscripts` loading, stable game-object handles, live
  services behind the binding seams (`luasvc/LuaLiveAdapters.java`),
  the new nearby/types/ambient/camera/content/markup/debug/
  postprocessing/vfs packages, per-script saved state in save v13, and
  OpenMW's built-in data-mw scripts running through the host. Still
  deferred: esmfallbacks behind read-only content views, per-record
  type usertypes (activator/container/door/...), mwscript<->Lua bridge,
  async timers, cross-cell teleport, inventory operations, and the
  menu-settings page framework (`mwui`). 30 ledger rows moved MISSING
  to PARTIAL; remaining Lua MISSING (29) are counted in
  `coverage_mwlua.md`; in-game confirmation pending.
- Werewolf form landed (Dec 2026): flag and kills on the stat
  pools, the player stat swap over the `fWerewolf*` GMSTs,
  transformation mechanics (unequip, robe, temporary purge,
  witness scan and bounty), claw and silver damage, rest and bed
  refusal, activation refusal, crime and flee gates, the beast
  body in third and first person, `player.werewolf` console,
  and save v14 state. Deferred: the red overlay and wolf
  sounds (no HUD fader seam), projectile silver, NPC werewolf
  meshes and kill counts, and vampirism beside it. Details:
  `../werewolf.md`; in-game confirmation pending.
- Four rendering pieces now exist headless (Batch 5, Dec 2026):
  `render/EffectManager.java`, `WaterRipples.java`,
  `ActorsPathsDebug.java`, and `RecastMeshDebug.java` port OpenMW's
  effect-node/ripple/debug systems behind seams. No GL draw or
  renderer call site calls them yet. Details:
  `coverage_mwrender.md`.
- Batch-next slices landed (Dec 2026, staged on top of Batch 3+5):
  calendar clock (`world/Duration.java`, `TimeStamp.java`,
  `DateTimeManager.java`), fallback store
  (`fallback/FallbackValidate.java`, `FallbackMap.java`,
  `misc/strings/StringUtils.java`), pickpocket item model
  (`esm/PickpocketItemModel.java`), MWScript host factory
  (`mwscript/MwScriptHost.java`, `MwGlobalsStore.java`,
  `EsmScriptStore.java`), Lua service adapters (`luasvc/`) wired in
  the app for core/settings/cell/world/magic with settings storage
  and per-frame synchronized updates, and render debug GL adapters
  (`render/DebugMeshPacking.java`, `DebugMeshGl.java`,
  `ActorsPathsGlDebug.java`, `RecastMeshGlDebug.java`). Still
  deferred: calendar Globals/save wiring, fallback cfg seeding and
  consumer swaps, pickpocket activation and crime wiring, MWScript
  in-game firing and BNAM switch, Lua GMST/input/animation/object
  services, EffectManager/water-ripple renderer wiring, and the
  video widget (no Bink decoder). Details: `coverage_mwworld.md`,
  `coverage_components.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`, `coverage_mwlua.md`,
  `coverage_mwrender.md`.
- Batch-next2 wiring landed (Dec 2026, staged on top): calendar
  driving (`world/CalendarGlobals.java` wired to boot setup,
  hour-step/tick/travel/training/Lua advances, save and load),
  fallback seeding (`fallback/FallbackSeeder.java` runs once in
  buildUi; consumer swaps still deferred for lack of shipped
  defaults), translation (`translation/TranslationStorage.java`
  wired into dialogue and journal topics), window-rect model
  (`settings/WindowRectSettings.java`; screen seating deferred),
  MWScript firing (`mwscript/AppWorld.java`/`AppMessages.java` plus
  host creation in the app; global and per-ref scripts run per
  frame, activation deferred), Lua GMST reads
  (`luasvc/GmstLookup.java` over retained GMST records in
  `esm/EsmFile.java`) with new-game/load lifecycle hooks, and inert
  render toggles (F8 actor paths, F10 recast mesh, EMPTY
  EffectManager shell). Still deferred: rest/wait driving, fallback
  consumer swaps, window screen seating, by-ref activation, BNAM
  switch, Lua save blob, debug-overlay feeders, real effect spawn.
  Details: `coverage_mwworld.md`, `coverage_components.md`,
  `coverage_mwgui.md`, `coverage_mwscript_state_input_sound.md`,
  `coverage_mwlua.md`, `coverage_mwrender.md`.
- Batch-next3 wiring landed (Dec 2026, staged on top): shipped
  fallback defaults (`fallback/FallbackDefaults.java` from
  files/openmw.cfg, seeded before cfg files in buildUi) with
  consumers swapped in ClearCycle (16 colors), CellLighting
  (underwater), and SkyClouds (cloud speed); CellRef lock fields
  (FLTV/KNAM/TNAM/UNAM parsed, derive-on-load in
  `esm/CellRefLock.java`); all eight window screens seated from
  `[Windows]` rects; scripted E-key activation
  (`mwscript/AppActivation.java` + `CellSceneBuilder.lookedRef`/
  `activateRef` with retained CellRef identity); toutf8 legacy
  encoders (`esm/Utf8Encoder.java`); rest/wait rules
  (`actor/RestRules.java`, library-only); navmesh input-soup
  retention + `render/RecastMeshPublisher.java` (library-only).
  Still deferred: rest/wait driving (bed activation path untraced),
  ChargenQuestionTexts/SkyAtmosphere fallback swaps, lock/trap
  activation gates and CellRef save persistence, ACTI pick
  registry, script `activate` opcode gate, debug-overlay publisher
  call-sites (ActorsPaths/RecastMesh feeders), maximize/pin/drag
  window chrome, BNAM switch. Details: `coverage_mwworld.md`,
  `coverage_components.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`,
  `coverage_mwmechanics.md`, `coverage_mwrender.md`.
- Batch-next4 wiring landed (Dec 2026, staged on top): rest/wait
  driving (T key + bed ShowRestMenu path via new ACTI pick registry
  in CellSceneBuilder, actor/RestGate gate, per-hour
  RestRules.restoreOneHour + CalendarGlobals.advance in
  JvmMwApp's WaitDialogScreen listener; enemies/noSleep/werewolf
  inputs fixed false, no sleep-interrupt roll or level-up screen),
  lock/trap activation gate (actor/LockTrapGate at
  CellSceneBuilder door/container activation: key unlocks and
  clears trap, locked-no-key blocks silently, trap-fire degrades
  to clear+spend; pick/probe surface and save v2 deferred),
  barter gold/soul-gem values (esm/MiscValue wired into
  barterBaseValue), chargen question texts from the fallback map,
  window drag seating (ui/WindowChrome on all eight screens;
  maximize/pin still deferred), and the loudness port
  (audio/SoundLoudness, library-only). Still deferred: script
  `activate` opcode gate, BNAM switch, debug-overlay publisher
  call-sites, SkyAtmosphere dead constant, soul-gem rebalance
  settings key, misc-rng distribution scaling. Details:
  `coverage_mwworld.md`, `coverage_components.md`,
  `coverage_mwgui.md`, `coverage_mwscript_state_input_sound.md`,
  `coverage_mwmechanics.md`, `coverage_mwclass_physics_dialogue.md`.
- Batch-next5 wiring landed (Dec 2026, staged on top): dialogue
  BNAM stage 1 (mwscript/DialogueScriptRunner on the VM behind the
  ScriptRunner seam, MwCompiler.compileDialogue + dialogue
  compiler context, callback bridge in initMwScriptHost;
  mini-executor fallback kept, resume deletion deferred),
  debug-overlay feeders live (ActorsPathsPublisher +
  RecastMeshPublisher publish calls at F8/F10, attach, per-frame),
  rest inputs real (enemies = any hostile, CELL_NO_SLEEP parsed,
  stunted-magicka duration/rate), shift+double-click maximize on
  Map/Inventory/Spells, Game/rebalance soul gem values toggle
  threaded into barter pricing, alchemy creation skill credit,
  lockpicking/probing wired (LOCK/PROB equip + attack branch),
  and save format v2 with the placed-lock section (v1 saves still
  load). Still deferred: script `activate` opcode gate (literal
  seam designed, blocked on decisions), BNAM stage 2 (resume
  deletion, Container/Stats opcode audit), level-up screen after
  rest, werewolf state, crime/unlock-attempt hook, trap spell
  casting on activate, autosave-on-rest, window pin. Details:
  `coverage_mwworld.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`,
  `coverage_mwmechanics.md`, `coverage_mwclass_physics_dialogue.md`.
- Batch-next6 wiring landed (Dec 2026, staged on top): script-activate
  gate (CellRef mFlags protocol literal from refdata.cpp:277-303, misc
  callbacks through AppWorld with hasContainerStore literally false and
  player actor null, E-key activate() first), BNAM stage 2 (manager and
  runner resume deleted, single-channel Choice, fallback sink addChoice,
  container player-only and stats speaker-gated opcode callbacks
  restored, topicExists/journal-index/clearInfoActor routed), level-up
  screen after rest (apply-bases-then-levelUp order, iLevelUpTotal gate),
  trap spell delivery on activate (touch/target, neutral caster), and
  autosave-on-wait (Autosave slot before startWaiting, never in the hour
  tick). Still deferred: ForceGreeting/Reputation/SameFaction/FillJournal
  opcodes, fallback post-Choice lines, self-range trap lines, telekinesis
  branch, trap bolt ownership and sound, werewolf state, window pin,
  quickload key. Details: `coverage_mwworld.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`.
- Batch-next7 wiring landed (Dec 2026, staged on top): the four deferred
  dialogue opcodes (FillJournal rows from loadedCell.dials with QS_Name
  skip and addJournalTopic routed; Reputation over a live
  actorReputations map seeded from EsmNpc.reputation, player inert;
  SameFaction primary-faction lookup with playerInFaction deliberately
  inert; ForceGreeting guards via AppWorld, NPC startDialogue wired,
  isEnabled = resolvable non-deleted ref), trap completion (range0 arm
  first with the self-to-player divergence flagged, non-player-owned
  trap bolts via spawnTrapBolt), and the quickload picker
  (SaveStore.pickQuickLoadSlot newest-overall description-blind +
  JvmMwApp.quickLoadNow into the deferred load consumer; key
  since bound by owner decision U-8 (F9 quickload, F5 quicksave;
  debug toggles moved to the F11 debug window), and
  chargen/isLoading guards are a
  documented DIFFERS from upstream's modal-only guard). Still deferred:
  player faction-membership and player-reputation state, a true
  isEnabled disabled state, creature ForceGreeting, FillJournal INFO
  chain order and topic attribution, actorReputations save persistence,
  telekinesis trap branch, literal trap bolt origin, trap sound
  playback, fallback BNAM run-to-completion (tier-1 recipe ready,
  next-batch first candidate), werewolf state, window pin.
  Details: `coverage_mwworld.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`.
- Batch-next8 wiring landed (Dec 2026, staged on top): fallback BNAM
  tier-1 (DialogueScripts no longer pauses at Choice; execution runs to
  completion with live sink delivery, three DialogueScriptsTest tests
  rewritten to the new counts), literal trap bolt origin (sink is now
  BiConsumer<Decision, CellRef>; range-2 bolts spawn at the trap and aim
  at the player chest; <1e-6 guard is a documented divergence from
  upstream's exactly-zero abort), and actorReputations persistence
  (save format v3 tail after placed locks; v1/v2 saves still load with
  empty reputations). Still deferred: trap sound playback (needs SOUN
  parse + one-shot audio surface), telekinesis branch, exact
  half-extent aim offset, player reputation + FACT/faction state,
  enabled-flag wiring, FillJournal chain order, werewolf state, window
  pin, quickload key, fallback resume tier-2 deletion, reputation
  0..255 clamp. Details: `coverage_mwworld.md`, `coverage_mwgui.md`,
  `coverage_mwscript_state_input_sound.md`.
- Batch-next9 wiring landed (Dec 2026, staged on top): INFO chain
  order (PNAM/NNAM/DELE parsed; EsmDial.insertInfo maintains chain
  order at load with deleted INFOs pruned at loader end; DIAL
  find-or-reuse plus DELE removal; FillJournal rows now come out in
  chain order), journal topic attribution threaded ('player' maps
  to the character name through the journal sink), player
  reputation scope R (PlayerStats field with the [0,255] clamp;
  dialogue conditions, persuasion, and the character sheet wired;
  save format v4 tail, v1-v3 saves still load with reputation 0),
  and CellRef.enabled with Enable/Disable/GetDisabled and
  ForceGreeting wiring (disabled refs stay resolvable and still
  render and collide; not yet persisted). Still deferred: trap
  sound playback, telekinesis branch, FACT/faction state (scope
  F), enabled persistence and scene/physics presence, werewolf
  state, window pin, quickload key, fallback resume tier-2
  deletion. Details: `coverage_mwworld.md`,
  `coverage_mwscript_state_input_sound.md`, `coverage_components.md`.
- Batch-next10 wiring landed (Dec 2026, staged on top): trap
  sound playback (SOUN records parse with DATA defaults and DELE
  removal; lock/trap gate sounds play at the pow10-decoded volume
  through a new one-shot audio path, no distance attenuation),
  telekinesis Option B (activation picks extend by magnitude x22
  for doors, containers, items and ACTI; a trapped target beyond
  the plain 192 range self-fires its trap and clears it with no
  player damage; untrapped beyond-range teleport doors do not
  teleport), and faction state scope F (FACT records parse:
  FADT block, rank names, lowest-wins reactions, DELE removal;
  player faction ranks on PlayerStats with the absent-is-minus-one
  rule and the rank walk-down; JoinFaction/InFaction/rank script
  opcodes wired; NPC/PC faction and rank names answered by the
  script world; FACT reactions feed derived disposition's store
  and dialogue PcFaction conditions; save format v5 tail, v1-v4
  saves still load with empty ranks). Still deferred: trap bolt
  half-extent aim offset, beyond-range self bolt and splash,
  item/ACTI telekinesis full parity, per-faction reputation and
  derived-disposition faction terms, expulsion set, enabled
  persistence and scene/physics presence, werewolf state, window
  pin, quickload key, fallback resume tier-2 deletion. Details:
  `coverage_mwworld.md`, `coverage_mwmechanics.md`,
  `coverage_mwscript_state_input_sound.md`, `coverage_components.md`.
- Batch-next11 wiring landed (Dec 2026, staged on top): faction
  reputation and expulsion (per-faction reputation on PlayerStats
  with absent-is-zero and unconditional set; expelled set with
  insert-if-absent reporting, expulsion erased by a negative rank
  set; the script opcodes wired, expulsion posting the upstream
  message once; dialogue reputation-rank and expelled conditions
  live), derived disposition now consumes the live faction
  reaction and rank selection (literal port including the first-
  faction baseline; an expelled member of the NPC faction stays
  neutral), trap bolt aim at the upstream mid-body formula
  (beyond-range no-spawn confirmed as parity), and script-disabled
  refs persisting in the current cell. Save format v6 carries all
  of it in one bump (reputations skip zeros on write; v1-v5 saves
  still load with empty v6 sections). Still deferred: per-race
  trap aim half extents and the beyond-range area splash,
  item/ACTI telekinesis completion (including the lookedRef ACTI
  arbitration defect) and GMST-driven activation range, multi-cell
  enabled persistence and scene/physics presence, the NpcMannequin
  aggro-side derived terms, werewolf state, window pin, quickload
  key, fallback resume tier-2 deletion. Details:
  `coverage_mwworld.md`, `coverage_mwmechanics.md`,
  `coverage_mwscript_state_input_sound.md`, `coverage_components.md`.
- Batch-next12 wiring landed (Dec 2026, staged on top): telekinesis
  completion (the lookedRef ACTI-only arbitration defect fixed via
  the extracted pickWinner helper; the activation base now reads
  the GMST iMaxActivateDist with the 192 fallback, threaded through
  the beyond-range compares and the mannequin actor/corpse caps),
  the fallback dialogue tier-2 deletion (dead resume machinery and
  Result.remainingLines removed; run() counts unchanged), and
  multi-cell flag-only enabled persistence (save v7 by
  cellKey+takeKey after v6c, retained accumulator applied before
  placement; v1-v6 saves still load). Still deferred: trap aim
  mesh Bounding Box half extents (per-race premise corrected
  upstream) and the beyond-range area splash, scene/physics
  presence on disable, the NpcMannequin aggro-side derived terms,
  werewolf state, window pin, quickload key, tier-2b
  pendingChoices deletion. Details:
- Batch-next13 wiring landed (Dec 2026, staged on top): beyond-range
  trap splash (the self sink now resolves the trap spell and
  splashes self/touch area lines around the trap feet; bolt still
  skipped, area-0 lines still drop), placed locks persisting
  across all visited cells (save v8 by cellKey+takeKey, retained
  accumulator, applied before placement; v1-v7 saves still load),
  a prerequisite fix so exterior snapshot apply fires at all, and
  the tier-2b/dead-overload cleanup (pendingChoices capture and
  unused nearest/activate/pick/telekinesis overloads deleted,
  zero behavior change). Details:
- Batch-next14 wiring landed (Dec 2026, staged on top): disabled
  refs are now removed from the scene at load time (place and
  far placement skip them; snapshot loads seed the retained map
  before placement; live script toggles update it so reloads
  honor them), trap bolts aim using the player skeleton mesh
  Bounding Box height when present (fixed fallback otherwise),
  and an activation-range override knob exists (runtime setting,
  zero or more wins over the game setting; unset keeps today's
  behavior). Saves unchanged at v8. Still deferred: live
  in-session scene toggling on disable, the within-session
  cell-revisit reset hole for enabled/locks (next-batch first
  candidate), shipped-skeleton Bounding Box confirmation against
  installed game data, the other four arbitration sites, the
  aggro handoff-channel decision, werewolf state, window pin,
  quickload key. Details:
  `coverage_mwworld.md`, `coverage_mwmechanics.md`,
  `coverage_mwscript_state_input_sound.md`, `coverage_components.md`.
- Batch-next15 wiring landed (Dec 2026, staged on top): the
  within-session cell-revisit reset hole is closed for enabled and
  locks (the app harvests live ref flags at cell swap, dispose, and
  save; saves unchanged at v8), the aggro check now pulls the same
  derived disposition the barter screens use (stored base, race,
  faction terms; crime modifier and bounty read neutral then,
  real since batch-next27), and script Enable/Disable now toggles the live scene for
  near refs in-session (hidden in place, unregistered, body
  removed; enable restores the same placement). Still deferred:
  enabling a ref that was disabled at load (needs a live placement
  call), far-tile toggles (chunk rebuild), the pickWinner ACTI
  variant, the window pin, quickload key, shipped-skeleton
  Bounding Box confirmation, werewolf state. Details:
  `coverage_mwworld.md`, `apps_openmw_mwmechanics_mechanicsmanagerimp.cpp.md`.
- Batch-next16 wiring landed (Dec 2026, staged on top): enabling a
  thing that was disabled when the cell loaded now spawns it live
  next frame (near refs; far-off things still wait for a rebuild),
  unlocking a door or chest and then disabling it keeps the
  unlocked state across cell revisits and saves, and the NPC and
  corpse crosshair picks now share the one arbitration helper with
  zero behaviour change. Saves unchanged at v8. Still deferred:
  far-tile live toggling (researched feasible: retain per-tile far
  placements and rebuild one tile's chunk; hitch unmeasured), the
  remaining pick decisions (activator inclusion, book ties,
  corpse-versus-living arbitration, spell reject-nearest, tie
  asymmetry), the map window pin (art and settings ready, no
  blocker), recast rebake for live-placed things, the light
  back-link, werewolf state, quickload key, shipped-skeleton
  Bounding Box confirmation. Details: `coverage_mwworld.md`.
- Batch-next17 wiring landed (Dec 2026, staged on top): far-off
  scenery and doors now toggle live too (disabling removes them
  from the merged distant chunk next frame, enabling brings them
  back, including things disabled at load), the map window can be
  pinned so it stays on screen while you play (pin state saves to
  settings and survives restart), and a dead duplicate input path
  behind the mood numbers was deleted with no behaviour change.
  Saves unchanged at v8. Still deferred: the pick decisions
  (activator inclusion, book ties, corpse-versus-living,
  spell reject-nearest, tie asymmetry), live pathfinding rebake
  for spawned things, the light back-link, pins for the other
  three windows, the far-rebuild hitch measurement, werewolf
  state, quickload key, shipped-skeleton Bounding Box
  confirmation. Details: `coverage_mwworld.md`, `coverage_mwgui.md`.
- Batch-next18 wiring landed (Dec 2026, staged on top): three
  crosshair-pick defects fixed (activators now count in the main
  activation pick, a book tied with a door loses the pick, and
  far-away teleport doors under a spell no longer teleport you —
  including the locked-and-trapped case that slipped through),
  things enabled live by script now join the pathfinding mesh in
  outdoor cells, and a thing's own lights go dark when it is
  disabled and relight when enabled. Saves unchanged at v8. Still
  deferred: activators at the book/NPC/corpse picks, the actor half
  of spell reject-nearest, corpse-versus-living arbitration, tie
  asymmetry, the disable-side pathfinding ghost, pins for the
  other three windows plus pin polish, werewolf state, quickload
  key, shipped-skeleton Bounding Box confirmation. Details:
  `coverage_mwworld.md`.
- Batch-next19 wiring landed (Dec 2026, staged on top): the other
  three HUD windows can pin like the map (stats, spells and
  inventory now stay on screen while you play, with the pin saved
  to settings), pinned windows hide while any other screen is open
  and come back when it closes, pinned windows keep updating while
  you play (the map tracks you, the character sheet refreshes
  twice a second, the spells strip and inventory tick along), pins
  restore on their own after a restart or a save load, and a
  retained window no longer steals clicks or typing while you
  play. Crosshair picks finished: a closer activator now blocks
  dialogue, book reading and corpse looting instead of being
  ignored (a book exactly as far away as the activator still
  opens). Saves unchanged at v8. Still deferred: the actor half
  of spell reject-nearest, corpse-versus-living arbitration, tie
  asymmetry, the disable-side pathfinding ghost, full single-pick
  activation-chain unification, inventory-mode co-visibility with
  the hidden-key parity, werewolf state, quickload key,
  shipped-skeleton Bounding Box confirmation. Details:
  `coverage_mwgui.md`, `coverage_mwworld.md`.
- Batch-next20 wiring landed (Dec 2026, staged on top): pressing
  E now makes one combined pick instead of asking five times,
  and a living person closer than a corpse on the same spot now
  wins over the corpse (before, the corpse always won, so you
  looted instead of talking). Turning a statue-like prop off by
  script now also clears it from the walking paths right away,
  and turning it back on puts it back exactly once. Pinned
  windows stay visible next to the inventory screen instead of
  hiding under it, and the pinned map keeps tracking you while
  the inventory is open. Saves unchanged at v8. Still deferred:
  the actor half of spell reject-nearest (next batch, on the new
  single pick), the aim tooltip ignoring activators (next batch,
  on the same pick), scripted activation on corpses, looting
  dead creatures, tie asymmetry, the [Windows] hidden keys
  behind a shown/allowed-model decision, werewolf state,
  quickload key, shipped-skeleton Bounding Box confirmation.
  Details: `coverage_mwworld.md`, `coverage_mwgui.md`.
- Batch-next21 wiring landed (Dec 2026, staged on top): corpses
  now behave like everyone else when you press E — a corpse with
  a script runs its script first, and a script that calls
  Activate opens the loot pane for you, while a script that
  holds back keeps the pane closed; unscripted corpses loot
  exactly as before. Dead creatures can be looted too, with
  whatever the creature record carries. The name under the
  crosshair now names whatever is actually in front: a nearer
  door, chest, item, activator or corpse shows its name (or
  nothing for an unnamed activator) instead of the person
  behind it. Pinned windows gained the hidden switch: plain
  double-click on a pane title hides that pane next to the
  inventory only (it still shows while you play), and
  double-click again brings it back. The spell-range actor
  half landed next (batch next22): a person or corpse past
  normal reach but inside spell reach now blocks the door or
  chest behind them instead of letting it win, and the saved
  hidden values are read at boot (a pane saved hidden still
  shows while you play; it only stays out of the way next to
  the inventory, and double-clicking an open pane brings it
  back). The character pane can also be maximized now like
  the other panes. The quickload key was decided and wired
  (original layout: F5 quicksave, F9 quickload; the debug
  toggles moved to an F11 debug window). Batch next23 then
  built four missing pieces: hiding a pane now saves to disk
  at once; the two moons (Masser and Secunda) hang in the sky
  with the right phase, shadow, and fading, and show in water
  reflections like the original; the journal sits as an open
  book with the page numbers in the bottom row; and sacks in
  the animated-containers pack now open by morphing their top
  open (their shape is stored as a changeable form, which the
  game can now read and play). The skeleton size question is
  settled too: your installed skeletons carry the size, so
  the shooting aim really uses it. Batch next24 then built
  swimming: you float at the surface instead of sinking, aim
  up and down to rise and sink (Space and Ctrl go back to jump
  and sneak), climb out onto shores, and breath only drains
  with your head under (never with Water Breathing). People
  and fish in the water hold their depth and swim at swim
  speed instead of crawling the lakebed, with the swim stroke
  when the model has it. Saves unchanged at v8.
  Still deferred: per-frame pick cost check (needs the F3
  numbers), werewolf state, controller-menus pin rule, sun
  glare, full 3D steering for swimmers. Details:
  `coverage_mwworld.md`, `coverage_mwgui.md`,
  `coverage_mwrender.md`, `coverage_mwclass_physics_dialogue.md`.
- The renderer is a partial counterpart: 27 of 42 mwrender rows are
  partial because our forward renderer deliberately differs from
  OpenMW's scene-graph design.
- World, cells, and containers are mostly partial (30 of 43 mwworld
  rows): the basics run; world containers are per-unit since wiring
  Pass 1, with the player inventory cut, ownership, save
  persistence slice 1, and per-actor stores landed since.
- Components are mostly partial at directory level: ESM3 loading,
  archives, navigation, and physics have counterparts; the script
  compiler and interpreter, localization, and ESM4 (a different game
  format, skipped by scope) do not.

Sweep caveats: components rows are directory-level, so large mixed
directories hide file-level splits inside PARTIAL; the mwlua script rows
classify a build copy, leaving 39 pin-source scripts unclassified (see
the provenance note in coverage_mwlua.md).

## Blocked on flee wiring (AIDT parsed)

The ESM AIDT row (fight, flee, alarm, hello, sneak) is parsed into EsmNpc,
and CREA records carry their AIDT fight and alarm plus NPDT stealth.
aiFlee feeds the vanilla flee rating; aiFight feeds isAggressive.
See docs/combat-ai.md.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| updateFleeing, startFleeing, stopFleeing, isFleeing | aicombat.cpp:363-467, 706-724 | Blind-run subset ported with rating-driven entry (1s re-aim, exit past fFleeDistance out of sight or healed) | Pathgrid destination pick (FleeState_RunToDestination) |
| vanillaRateFlee wiring | aicombataction.cpp:507-538 | Done: called from updateFleeing with health ratio, level, and fight distance bias over the aggro distance | — |
| makeFleeDecision wiring | aicombataction.cpp:540-554 | Done: entry gate in updateFleeing against the anti-flee rating | Summons branch needs a summoned-creature map |
| Detection ranges in updateHostility | actors.cpp:614-777 (engageCombat) | Done: hidden skip, isAggressive over fight plus distance and disposition bias, LOS, cached awareness roll, 1s engage timer scan | Leash de-aggro stays as a Java divergence (OpenMW ends combat through canFight) |

## Rating port leftovers

`weaponpriority.cpp` and `spellpriority.cpp` now have ledgers and their
rate functions are ported. What remains is input state, listed here.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| getBestActionRating | aicombataction.cpp:251-299 | Not ported as a function; single-target selector subsumes it | Multi-target selection only |
| prepareNextAction divergences | aicombataction.cpp:162-249 | Selector wired; melee availability-driven, creatures rate weapons only; player thrown shipped batch-next28 (hold/draw/release, doubled damage, speed band) | NPC thrown execution (deferred half named in docs/missing-systems.md); creature spells |
| ActionEnchantedItem execution | aicombataction.cpp:70-85 | Selection and cast-branch execution (NPC pooled charge spend) | Player WhenUsed activation surface |
| ActionSpell prepare and range | aicombataction.cpp:50-68 | Done: selected spell, draw state, range-typed stand-off | — |
| ActionWeapon prepare | aicombataction.cpp:99-118 | Done: gear repoint on selection | Visual equip pass |
| ActionWeapon ranged range | aicombataction.cpp:120-153 | Done: ranged stand-off uses getMaxAttackDistance | — |
| maxAttackDistance spell branch | aicombataction.cpp:315-426 | Done: canFightNow caller with target-effect speed | — |
| Per-instance item health and charge | weaponpriority.cpp:28,106-118 | Done pooled per record: ratings read real condition and raw charge | True per-unit identity (stacking rule, save persistence) |

## Blocked on movement plumbing

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| startCombatMove, updateCombatMove, stopCombatMove | aicombat.cpp:533-643 | Strafe dodge and ranged backing-up wired as subsets | Obstacle and cliff raycasts; real target weapon range |
| updateActorsMovement rotation | aicombat.cpp:469-483 | Yaw-only turning | Rotate the movement vector like OpenMW |
| rotateActorOnAxis epsilon split | aicombat.cpp:485-494 | Epsilons ported (0.5 ranged, 3 melee) | Gate movement and attacks on the not-turned result |

## Blocked on targeting and detection

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| General combat target | aicombat.cpp:49-57 (constructors) | Actors only fight the player | Needs target selection beyond the player |
| hitAttemptMatchesTarget | aicombat.cpp:40-44 | Hostile set on landed hits only | Track hit attempts when targeting exists |
| canFight medium and awareness gates | aicombataction.cpp:428-505 | Done: fresh awareness roll for hidden targets, WaterRules wading and swimming both sides, actor swim term in canMoveByZ | Water-walking physics test; swim locomotion |
| execute custom destination | aicombat.cpp:108-170 | No custom destination | Follows general targeting |

## Blocked on other subsystems

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| writeState | aicombat.cpp:496-505 | No save games | Lands with the save system |
| Attack voice lines | startAttackIfReady (aicombat.cpp:645-684), iVoiceAttackOdds | No voice lines | Needs voice audio hooks |
| startAttackIfReady cooldown formula | aicombat.cpp:645-684 | Done: fCombatDelay store with 0.25 flat steps on reaction ticks | Wind-up hold (updateAttack) |
| updateAttack wind-up strength | aicombat.cpp:686-695 | Sampled strength at the fire tick stands in for the release crossing | Swing wind-up timing with hold and release |
| stopAttack flag resets | aicombat.cpp:697-704 | Resets on stand or death only | Align with movement-flag cleanup |
| Aim lead update cadence | aicombat.cpp:751-816 | Done: last-target position refreshes on every reaction tick | Cast branch aim point still reads fire-time position |

## Hit contact leftovers

The cursed contact function is ported: bounds distance, sine arc, vertical
angles, and nearest-by-bounds selection all match. What remains is where
the extents and eye points come from. See the combat.cpp ledger.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Half extents source | combat.cpp:578-588 | Skeleton AABB per actor | Collision-box extents from NIF shapes |
| getHitContact eye points and swimming | combat.cpp:608-681 | One eye height for vertical checks and LOS; no swim locomotion | Physics eye points (0.9 above center) and swim movement |
| Blood hit position use | combat.cpp:688-707 | Hit position computed and stored, unused | Blood effect at the hit point |
| getAggroDistance caller | combat.cpp:550-576 | Done: aggro distance (2D or 3D by Z movement) feeds the fight distance bias in the flee rating | — |

## Item condition landed (pooled instances)

NPC owners carried one pooled ItemInstance per record until
Phase 8: each actor now owns an inventory-style ContainerStore
seeded from its leveled template, and wear, shield, armor,
recharge, rating, enchant spend, counts, and corpse contents
read-write exact units. The pooled ItemInstance remains only as
the null-unit fallback for unseeded, creature, and test actors
(deletions are Phase 4). The player migrated to true per-unit
identity in the Phase 3 cut (ContainerStore stacks; worn slots
hold exact units; wear writes the entry), and save persistence
of the per-unit body landed in Phase 9 slice 1. OpenMW stacking
(only full-health units stack, tiny floating-point tolerance)
remains a stated divergence risk to measure.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| reduceWeaponCondition | combat.cpp:410-444 | Done: per-unit condition on the player and on seeded NPC actors; wear writers both directions, break-unequip | Pooled fallback deletion (Phase 4) |
| Condition factor in adjustWeaponDamage | combat.cpp:446-470 | Done: real normalized health (per-unit player and NPC entries) in melee and ranged damage | Record-keyed rating collapse until CombatRules gains an ItemUnit overload |
| Shield durability loss on block | combat.cpp:150-156 | Done: int of post-resistance damage, break unequips | Pooled fallback deletion (Phase 4) |
| Armor wear on hit | combat/local.lua:182-206 | Done: floor delta to the weighted picked slot, clamped, unequip at zero | Skill-adjusted rating |
| Disintegrate condition | spelleffects.cpp | Remainder field carried, no writer | Effect landing sites |

## Combat.cpp leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| NPC on-strike enchantments | combat.cpp:49-69 | Done: NPC melee and ranged on-strike lines and shield burns wired | — |
| Arrow stored in victim inventory (25 percent) | combat.cpp:296-303 | Done: ranged hits store the arrow projectile in the victim inventory at the vanilla chance | — |
| Elemental shield scaleDamage fold-in | combat.cpp:398-399 | Armor reduction only at the melee sites | Use the MagicRules element resistance attribute for the attacker |
| Blocker fatigue and ready gates | combat.cpp:79-84 | Knockdown gates wired; paralyzed and ready-to-block states still missing | Add paralyzed and ready-to-block states |
| friendlyHit complain line | combat.cpp:730-731 | Counter wired, line not spoken | Needs the combat say line hook |

## Barter leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Gold haggle input | tradewindow.cpp:48-116, 381-386 | List-price piles only; Mercantile gain wired but scale 0 | Add a gold offer input to the barter window, then the roll engages |
| Stolen-item confiscation on sell-back | tradewindow.cpp:428-445 | Ground-take stolen registry landed (batch-next27); sell-back move not wired | Merchant/enchant transfer sites (deferred half named in docs/crime-factions.md) |
| Derived disposition formula | mechanicsmanagerimp.cpp:486-572 | Derivation ported and wired into barter prices and the haggle roll; same-race, faction reaction and rank, crime modifier, and bounty all read real state since batch-next27 | Charm reads first record-id match (accepted divergence in the mechanicsmanagerimp ledger) |
| Item health in effective value | tradewindow.cpp:38-46 | Done: normalized health scales the price (per-unit player entries); exact-entry transfer landed in Phase 8 | — |
| Exact-entry transfer and gold restock | tradeitemmodel.cpp:146-166; dialogue.cpp:525-541 | Done: items then gold between player and per-merchant stores; gold resets to base after fBarterGoldResetDelay at dialogue open; negative stacks restock as copies | Merchant gold held as gold_001 entries (upstream: CreatureStats pool) |

## Skill progression leftovers

Core progression (gains, requirements, counters, level-up math) is in.
What remains is class inputs, the level-up flow, and the use sites whose
systems do not exist yet.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Character class skill factors | playerskillhandlers.lua:20-38 | Every skill counts as misc | Character creation pass |
| Level-up application | npcstats.cpp:222-244 | Batch-next6: levelUp() called from the level-up screen OK (after applyBases); batch-next31: GMST total passed in, sleeping-only trigger, real multiplier table | In-game check |
| Level-up attribute gains | levelupdialog.cpp:117,205,254 | Batch-next6: spent coins applied through LevelUpRules.appliedBases on OK | In-game check |
| Skill-up sounds and messages | playerskillhandlers.lua:96-116 | Log lines only | UI message pass |
| Armor-hit training per hit | combat/local.lua:178-188 | Done: landed melee and ranged hits counted per hit; blocked and fully absorbed hits still skip | Blocked-hit damage events |
| Enchant UseMagicItem activation | spellcasting.cpp:338-342 | Missing for the player (NPC WhenUsed spends charge; CastOnStrike wired both ways) | Player WhenUsed item activation site |
| Alchemy CreatePotion training | alchemy.cpp:336 | Alchemy screen wired (spell-service pass); brews land potions, skill-gain site missing | Skill-gain counter on the stats use-skill path |
| Security, Speechcraft, Armorer, Recharge, CreateMagicItem training | security.cpp:68,119; pickpocketitemmodel.cpp:132; dialoguemanagerimp.cpp:547; repair.cpp:73; recharge.cpp:87; enchanting.cpp:87 | Dialogue services wired (training payment, repair, recharge, enchanting apply); skill-gain sites missing; lockpick UI still absent (sneak avoid-notice training landed with awareness; Acrobatics fall training landed with fall damage) | Skill-gain counter; lockpick/probe use flow already routes to equip |
| Jail skill changes | playerskillhandlers.lua:119-152 | Done app-side (batch-next27): jail rest plus per-day skill loss in JailFlow/JvmMwApp; batch-next31: sneak/security gain +1 per pick (was 0), effect timers burn per jail hour; the Lua handler itself remains unported | Lua player-handler port (app-side DIFFERS in the skillhandlers ledger) |
| Outdoor sleep interrupt | waitdialog.cpp:201-229,269-274 | Batch-next31: BNAM sleep lists parsed, roll/timing wired, creature spawn 220 ahead on wake | In-game check (creature placement has no raycast fallback) |
| Bulk actor rest | actors.cpp:843-911,1876-1919 | Batch-next31: every loaded actor rests on wait (per hour), jail, training, and exterior travel; actor encumbrance reads 0 | In-game check |
| Health from attributes at creation | npcstats.cpp:246-252 | ESM pools | Character creation pass |
| God-mode cast arm | spellcasting.cpp:392 | No god mode in Java | Add with a god-mode debug flag |

## Blocked on true per-unit items

The player inventory is per-unit since the Phase 3 cut (store
stacks; condition, charge, and soul on the entry), and NPC
actors are per-unit since Phase 8. Save persistence of the
player body landed in Phase 9 slice 1 (own .jvmsave v1 format,
not upstream XCHG/omwsave).

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Enchantment charge spend and check | spellcasting.cpp:303-336 | Done: NPC and player entries per-unit (strikes and timed recharge on the store) | Player WhenUsed surface |
| CastOnce item consumption | spellcasting.cpp:366-367 | Done for NPCs (one stack unit consumed); player item casts do not exist yet | Player item activation surface |
| Soul-gem recharge | recharge.cpp:39-108 | Recharge screen wired (spell-service pass); per-entry enchantment charge writes since the Phase 3 cut, gem spent on success (Azura excepted); creature soul parsed | — |
| Stacking and save persistence | containerstore.cpp:374-401; cellref.cpp XCHG | ContainerStore stacks by the upstream rules; world, NPC, and player inventories per-unit; player body persists in .jvmsave v1 (damaged/soul/refnum entries round-trip) | Merchant stock, placed-object state, and effect instances stay out of slice 1 |

## Missing effect kinds

These kinds land as inert instances in Java: they tick, expire, and occupy
the list, but change nothing.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Mark, Recall, Divine and Almsivi Intervention | spelleffects.cpp switch | Inert | Teleport system pass |
| Charm, Command, Calm, Frenzy, Demoralize, Turn Undead | spelleffects.cpp switch | Inert | AI package pass |
| Summons and bound items | spelleffects.cpp switch | Inert | Summon spawning pass |
| Lock and Open | spelleffects.cpp switch | Inert | Door lock resolution at cast site |
| Disintegrate weapon and armor | spelleffects.cpp switch | Inert; remainder field carried for the writer | Effect landing sites |
| Absorb lifesteal caster gain (health, magicka, fatigue, attribute, skill) | spelleffects.cpp:862-920 | Target side ported; caster gains nothing | Carry a caster stats reference on EffectInstance, or land a fortify line on the caster list at cast time |
| Flag_AffectsBaseValues fatigue branch (FortifyFatigue modDynamicStat) | spelleffects.cpp switch | Equipment and spell-store fortify fatigue aggregates through the bonus pool; base edits missing | Add the base branch for the three dynamic stats |

## Spell delivery leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Reflect and absorb against NPC casters | spelleffects.cpp:332-380 | Player strikes only; caster identity is threaded but bolt hits do not carry the caster actor, and protections roll only at application | Carry the caster actor to bolt hits; per-tick protection rolls |


## Movement leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Werewolf screen overlay and sounds | windowmanagerimp.cpp:2305-2312, character.cpp wolf sounds | Werewolf state landed (werewolf slice): flag, stat swap, claw and silver rules, rest and activation gates, v14 saves; no live screen fader or wolf sound play sites in the HUD | Draw the werewolfoverlay texture through a HUD fader; play WolfEquip/WolfSwing/WolfHit/WolfRun |
| Player sneak stance | character.cpp stance handling | Ctrl toggle, 0.75 speed, idlesneak pose when still | Directional sneak walk clips |
| Fall damage | character.cpp updateFall region | Player damage and knockdown ported (fatigue-softened, Acrobatics use) | NPC falls |
| Jump animation on the avatar | character.cpp JumpState | Plain jump clip while airborne | Weapon-group jump variants |

## Map window leftovers

From [apps_openmw_mwgui_mapwindow.cpp.md](apps_openmw_mwgui_mapwindow.cpp.md)
(map completion slice): PORTED 51, DIFFERS 5, MISSING 2. The totals at
the top of this file cover the twenty combat/barter/spell/movement/
skill ledgers and do not include this ledger.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Detection markers | mapwindow.cpp:507-532 (addDetectionMarkers) | No detect-effect reference listing | Port the detect-effect target stores (mwmechanics), then plot |
| Magic and mark markers | mapwindow.cpp:726-755 (updateMagicMarkers) | No marked-position state | Land Mark/recall position state with teleport spells |
| Local map imagery | localmap.cpp:707-777 (scene RTT) | CPU raster from LAND heights + static triangles (render/MapRaster.java) | Optional: live-scene top-down capture for textured roofs |
| Global overlay save | globalmap.cpp:413-452 (overlay PNG in REC_GMAP) | Regenerated from the explored set on load (save/MapSection.java v15) | None unless save sharing with OpenMW matters |
| Interior fog bounds change | localmap.cpp:349-386 (expand + shift segments) | Fog dropped when saved bounds/angle no longer match (esm/MapFog.java) | Port the expansion if mod cells change between sessions |

## Crafting gains leftovers

From the crafting ledgers (alchemy.cpp, enchanting.cpp, repair.cpp,
recharge.cpp, actioneat.cpp, actor.cpp; crafting gains slice): the
brew rolls and per-success trains, the landed-only ingredient train,
repair sounds, recharge train/gem-spend/sounds, and the self-enchant
roll with gem-first spend all landed. Counts across the six ledgers:
PORTED 49, DIFFERS 2, SKIPPED 9, MISSING 0. The totals at the top of
this file cover the twenty combat/barter/spell/movement/skill
ledgers and do not include these ledgers.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Batch self-enchant apply | enchanting.cpp:93-114 (count items per gem) | One item per creation; chance and price already use the batch count | Apply the enchantment to all counted thrown/ammo items |
| Lua itemConsumed event | actor.cpp:84 | No firing site in useFromInventory | Fire the Lua consumed event with consumable and actor objects |

## Vampire leftovers

From the vampire ledgers (disease.hpp, npcanimation.cpp, plus rows in
npc.cpp, creature.cpp, spelleffects.cpp, mechanicsmanagerimp.cpp;
vampire slice): disease spread, the script-driven clan lifecycle,
weather-true sun damage, PcVampire dialogue, the crime gate term,
and the player vampire head all landed. Counts across the two new
ledgers and the two added call-site rows: PORTED 4, DIFFERS 3.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| NPC vampire head swap on live flip | npcanimation.cpp:1132-1143 (setVampire rebuild) | Build-time selection only; clan NPC scripts add spells after build | Add a per-actor head re-attach or rebuild surface in the mannequin |
| Diseased looping particle on contraction | disease.hpp:68-84 | No play site on contract | Play the looping particle for the contracted actor |
| NPC-to-NPC disease contact | npc.cpp:705 / creature.cpp:347 (any victim) | Only carrier-to-player melee and corpse loot roll; actors never strike each other | Lands with any NPC-vs-NPC melee surface |

## Dialogue persuasion leftovers

From the dialogue slice (persuasion ratings/results in
mechanicsmanagerimp.cpp, DIAS save state in dialoguemanagerimp.cpp,
live filter surfaces in filter.cpp): known topics and changed
faction reactions persist in save v16, persuasion reads live GMSTs,
bribe gold credits the NPC pool, and player race/gender/cell,
modified skill/attribute, werewolf kills, weather, actor health
percent, and rank skill requirements read live in talkConditions.
Counts: PORTED 2 (getPersuasionRatings, getPersuasionDispositionChange
rows in the mechanicsmanagerimp ledger), DIFFERS 0 new.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| NPC script locals in dialogue filter (Function_Local/NotLocal) | filter.cpp:317-327, selectwrapper local reads | Neutral defaults; talkConditions has no CellRef surface to resolve mwHost locals | Carry the talk target CellRef into openDialogue/talkConditions |
| Death and friendly-hit counts (Function_Dead count, FriendlyHits) | filter.cpp:369, :374 | Untracked; conditions read 0 | Add a session death registry and friendly-hit counter |
| PcClothingModifier | filter.cpp clothing-quality sum | Reads 0 | Sum equipped clothing qualities when a surface exists |
| Creature-talk target (Function_CreatureTarget) | filter.cpp:553-566 | Reads 0 (no target) | Lands with creature conversation targets |
| Bribe credit for gold-less records | dialoguemanagerimp.cpp:562-563 (container add) | Credit only when the NPDT gold pool exists (>= 0) | Credit the runtime NPC container once per-actor stores exist |

## Fast travel leftovers

From the fast-travel slice (travelwindow.cpp ledger): NPC travel
is priced from live GMSTs with refusal gating, interior guild
trips are instant at the flat fare, exterior trips advance the
clock, and GetPCTraveling is wired. Counts: PORTED 4, DIFFERS 1,
SKIPPED 5, MISSING 0.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Creature carriers (silt striders, boats) | travelwindow.cpp:126-130 (creature transport lists) | No creature dialogue surface; only NPC transport lists open | Lands with creature conversation sessions |
| Follower fare and teleport | travelwindow.cpp:76-80, actionteleport.cpp getFollowers (800u, stayoutside rule) | Follower count stays 0; companions do not cross cells at all yet | Lands with companion cell-crossing persistence |
| Controller focus in travel window | travelwindow.cpp:261-304 | No counterpart | Skip unless controller menus land |

## Reading and crime leftovers

From the reading/crime slice (bookwindow.cpp/actionread.cpp,
mechanicsmanagerimp.cpp crime): book page/turn sounds wired,
skill-book used-flag made literal, loot-pane/book theft recorded,
crime GMSTs read live end to end, thief/intruder say lines seated,
and the OnMurder murdered flag seated. Counts: PORTED 2 rows
tightened (commitCrime/reportCrime, itemTaken), DIFFERS 0 new.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Scroll window skin (GM_Scroll layout/texture) | mwgui GM_Scroll mode, bookwindow scroll flag | Scrolls render in the book window | Add the scroll skin/layout switch |
| Murdered flag persistence | creaturestats.cpp:520 (CreatureStats save state) | Runtime only; rebuilt actors lose it on load | Persist per-actor murdered flags with creature state |
| sayActive fidelity | dialoguemanagerimp.cpp:632 (SoundManager voice-active) | 3-second per-actor window approximation | Track voice playback completion in the audio layer |
| Stolen registry persistence | ESM REC_STLN save record | Transient session map | Persist with the world state tail |

## Mods and configs leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Full settings catalog (489 entries) | settings.cpp `StaticValues::initDefaults`:177 | `SettingsCatalog.slice1()` registers 29; userconfig file values load | Port the upstream defaults list into `SettingsCatalog` |
| Additional-defaults chain (`settings.cfg` in global/local config dirs) | configurationmanager.cpp `loadConfig`:369 | Single userconfig dir, plus legacy cwd `settings.cfg` layered on top | Resolve the config-dir chain and load each dir's file |
| `config=` extra dirs, `replace=`, path vars (`?user-data?`, `?resources?`, `?data-local?`) | configurationmanager.cpp `processPath`:291, `addExtraConfigDirs`:168 | cfg `data=` dirs only, plain paths | Implement path-var expansion and extra config dirs |
| Multi-ESM world content (Tribunal/Bloodmoon/mod records) | `content=` load order | Single-ESM world; GMST merge only (`PluginGmsts.applyOverrides`) | World composition in content load order |
| Settings sanitizer/clamping | components/settings/sanitizer | Values pass through unclamped | Port sanitizer alongside the full catalog |

## OpenMW save import leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| FormId/Generated/Index inventory and spell entries | esmreader.cpp getRefIdImpl (RefIdType 3/4/5) | Dropped and counted (35 items in the abc.omwsave smoke) | Build a content-file index map to resolve them |
| World state (changed cells, actors, containers) | CSTA records, NPC_/CREA records | Not converted; cells reload from the ESM | Port cell-state application for imported saves |
| Quest stages | QUES records | Journal texts and known topics imported; stages left empty | Port QUES stage reading |
| Script locals and Lua state from .omwsave | PLAY locals/Lua subs | Skipped during import | Later pass with script-state import |
| Rotation mapping check | POS_ euler in PLAY | yaw = degrees(z) + 180, pitch = degrees(x) assumed | Confirm heading in-game against OpenMW |

## How to use this file

- One row per OpenMW function or behavior, grouped by what blocks it.
- When a parity pass ports an item, move it out of this file (or mark it
  PORTED with the Java location) and update the totals above.
- New ledgers under docs/parity add their missing rows here in the same
  change.
