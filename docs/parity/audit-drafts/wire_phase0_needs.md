# Phase 0 integrator needs (consolidated)

Phase 0 landed 46 new files, 0 existing files edited: dialogue 9 (5 main + 4 test, 42 tests),
measurer 5 (4+1, 18), spell 8 (4+4, 21), chargen 6 (4+2, 18), savesettings 10 (7+3, 36),
perunit 8 (5+3, 33). OpenMW pinned @ f4bec41444214a7903bebd178389ca22ca13f646.
Below: every integrator need from chunks 1–6 + critic/gap passes, grouped by the existing
file it lands in. Nothing here is optional wiring — new Phase 0 classes are unused until then.

## Compile blockers — fix before any central compile

- `esm/PersuasionRules.java:129`: `Type.ADMire` vs enum `ADMIRE` (:47) — javac-proven error,
  blocks the whole tree and dialogue's 42 tests. One-token rename; critic fixed nothing.
- `esm/DialogueFilterTest.java:134` `creatureGenericTopicsRejectedButRaceEarlyTrue`: expectation
  bug (Java `testActor` false-for-creature-before-race matches filter.cpp:92–102; test is wrong).
- Full-tree gradle compile/test has never run (offline distribution download denied in every
  chunk; savesettings' 36 tests were hand-computed, never executed; chargen controller is
  compile-verified only). First central step after the rename: full compile + all suites.

## `esm/PersuasionRules.java` / `esm/DialogueManager.java` / `esm/DialogueFilter.java` (dialogue)

- Rename above; no other defect found (formulas/GMST constants literal vs mechanicsmanagerimp.cpp:57-86,608-755).
- Phase 1: `EsmFaction` parse must feed `FactionReactionStore` base map (lowercase directed reactions).
  Rank requirements + derived-disposition faction inputs arrive via `DialogueFilter.Conditions` /
  `PersuasionStats` seams until then.
- Phase 5 (`JvmMwApp`): live `Conditions` supplier (globals/journal/inventory/locals/weather/deaths);
  `ActorState.derivedMinusCharm` (needs unclamped derived-disposition path, T9a);
  `JournalSink`/`ScriptEffects`/`PersuasionStats` (stats+gold pool); `GmstStrings` from GMST store
  (persuasion titles; `sServiceRefusal` fallback stays hardcoded vanilla); Translation loader
  (identity today); barter-permanence settings flag; SayEffects sound-path correction;
  restock world clock (C-10; `Provider.restock()` is no-op).
- `DialogueScripts` still lacks goodbye/addtopic (T8a); manager exposes `goodbye()/addTopic()/addChoice()`
  for that sink.
- Known conflations to accept or fix at integration: `EsmDial` has no separate `stringId`
  (`availableTopics()` uses `dial.id`); `clearInfoActor` takes `actorId String` not Ptr;
  `getFactionReactionOverrides()` returns unmodifiable copy, not live map; unknown faction ids unvalidated.
- Gap verdict (prior 8): refusal binding already exists — `DialogueManager.checkServiceRefused`
  does `new DialogueFilter(conditions,service.code,talkedTo).list(refusalDial,false,false,true)[0].info()`.
  Do NOT build a Snapshot→Conditions adapter; window Listener sequences Any-then-specific calls.

## `esm/ServiceRefusal.java` / `esm/ServiceTriggers.java` / `esm/SoulGemUse.java` / `esm/GeneratedRecords.java` (spell)

- Retire/rewire the dead seam: `ServiceRefusal.RefusalFinder(List,Snapshot,int)` has zero main-code
  callers and its `ServiceType` duplicates `DialogueManager.ServiceType` (same values -1,1..7).
  Authority is `DialogueManager.checkServiceRefused`; delete or rewire, keep `ServiceRefusalTest` gate tests.
- Phase 1 parse: `EsmCreature.services` + NPC/creature transport lists don't exist yet —
  `ServiceTriggers.canTravel` takes a boolean meanwhile. `servicesFor(autocalc, null class)` returns 0
  (OpenMW throws) — disclosed leniency, revisit with parse.
- `DialogueSelect.Snapshot` has no `serviceChoice` field (choice passed separately; no Snapshot edit made).
- `ItemInstance` soul/charge pooled per record, so `SoulGemUse.filledGem` reads pooled state
  until per-unit Phase 2/3.
- `GeneratedRecords`: caller must supply `dynamicIds` (lowercase keys; EsmFile has no static/dynamic
  split) + maps + `newId`; potion model/icon random roll unported — new potion model/icon left empty for caller.
  Spells: implemented `insertSpell` (always new, spellcreationdialog.cpp:665) vs spec name `findOrInsertSpell` — rename/reconcile.
- `classifyUse` adds `creatureFound` beyond spec 4-arg sketch (needed by actionsoulgem.cpp:41-46);
  player-only precondition is caller contract (no `isPlayer` param).
- Spec omission flagged: book/scroll combat refusal `sInventoryMessage4` (actionread.cpp:31-38) implemented; source governs over spec §5.1.

## `esm/EsmReader.java` / `ui/FontRegistry.java` / `ui/MwFontMeasurer.java` / `ui/RetainedFont.java` (measurer)

- Skin BMFont build (IT-1/IT-3): `FontRegistry` retains `RetainedFont.parsed()` but builds no libGDX
  BMFont; integrator must give `MwFont.build` Unicode char ids + zero-size glyphs and register skin
  fonts under plain and `Journalbook`-stripped names.
- `EsmReader.readString` still ISO-8859-1 (:253); thread `TextEncoding.decode(byte[])` (IT-5).
- Wiring (IT-7/IT-8): construct `FontRegistry.forDataEncoding(dataEncoding)`, load stems
  (slice 1: `magic_cards_regular`/`daedric_font`; fallback stems `Fonts_Font_0/2` have no Java store),
  pass ONE `MwFontMeasurer` (live guiFontSize `IntSupplier` clamped 12–18 internally — supply from
  `SettingsStore`, measurer never references it; VFS-exists predicate) as Measurer/FontResolver/
  Block/Face/ImageResolver into `JournalBooks` (russian = WINDOWS_1251), `DialogueWindowScreen`, `BookFormatter`.
  `exists()` collision resolved as union in the measurer — pass same instance for both slots.
- Unverified: formatter pitch/wrap vs MyGUI EditText (`TEXT_HEIGHT_EXTRA=0` behind one named constant;
  greedy wrap) — needs in-game A/B at 12/16/18 before claiming PORTED. Typesetter pitch is verified.
- Not ported (no consumer yet): TTF `.omwfont`, `overrideLineHeight`, standalone `utf8ToUnicode`, `getLegacyEnc`.

## `actor/ChargenController.java` / `esm/PlayerBuildRules.java` (chargen)

- `EsmSpell.PCSTART=0x2` + `pcStart()` (S-1); `PlayerBuildRules.PC_START` literal used meanwhile.
- Seat in J-5 wiring: `ChargenController.setPlayerRecord(EsmNpc)` + `setEffectsByIndex(EsmMagicEffect[])`
  or rebuilds seed zeros/level 1 and line costs read 0.
- Implement `ApplyCallback` in `JvmMwApp` (J-3): PlayerStats bases, Spells rebuild, ActorVitals bases
  from `BuildResult.healthBase/magickaBase` (via V-1), avatar rebuild; `currents:=modified` + re-equip
  have no surface in PlayerBuildRules. Needs `PlayerStats` bulk apply (P-1/C-14).
- Boot gate J-1/J-2/J-6/J-7: chargenstate, Esc-veto menu overlay, LoadingScreen; MainMenuScreen
  Load/Options/Credits/Exit delegate to default `ApplyCallback` methods (J-2).
- Per frame: integrator calls `ChargenController.closeHiddenPicker()` (screen hides picker root
  without popping UiStack).
- Confirm: custom-class id rides as typed name (upstream sets no RefId, charactercreation.cpp:472).
- GMST-modded data diverges behind named constants until Phase 1 GMST maps (C-9).
- Disclosed deviations (accepted, in code comments): R-1 script→linear flow; R-2 NPDT-attributes bug
  NOT replicated (attributes from `EsmNpc.attributes`); R-3 magicka derived after apply; create-class
  Back applies nothing + choices reset on revisit; quiz tally in screen, `stopSay` has no surface;
  name/mid-quiz Back are Java seams; no birth preselect of current sign; race Back head/hair from
  preview cache; review renders StatsSheetModel snapshot; `onGenerated` fires twice (discriminated by `quizResultShown`).
- No headless screen-driving test (R-5 deferred; navigation covered by `ChargenRulesTest`).

## `save/*` / `settings/*` (savesettings)

- Construct `SettingsStore` (seed music-volume default override 0.24 via ctor map) + `SaveStore`
  at `Gdx.files.local(saves)`; wire Saves/character hook to `store.setString`; DebugVars write-through
  for bound entries (`exteriorViewDistance`, `musicVolume`, hud candidate); screen providers for
  `SaveGameScreen`/`SettingsScreen`; F5 quicksave vs pathgrid conflict decision; `.gitignore` settings.cfg + saves/.
- Missing surfaces the snapshot already carries: `PlayerStats` restore (`setLevel` + skill-increase
  setters + pool restore incl. damage/modifier/progress) and `Spells.usedPowers` accessor — both absent today.
  Also: game clock for TSTM epoch/CDAY/journal stamps; plumbed `PlayerIdentity` for PLNA/PLCL/PLCN;
  collect/apply `SaveSnapshot` in `JvmMwApp`.
- Disclosed deviations: `.jvmsave` v1, not `.omwsave` v37 (no screenshot/9-owner writers/world state);
  parse-then-apply load; canonical settings rewrite vs order-preserving; `defaults.bin` omitted;
  three `MaxStrict(0)` as non-strict MAX(0); difficulty clamp -500..500 not layout -100..100.

## `esm/ItemUnit.java` / `esm/ContainerStore.java` / `esm/InventoryStateCodec.java` (perunit)

- Phase 1: `CellRef` per-unit fields + `EsmFile.readRef` parse of ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/NAM9
  (T38–T40) still missing — placed-item `ItemUnit` construction (T39) pending. `EsmObject.isGoldId` (T43)
  not added; alias/move `ContainerStore.isGoldId` (gold_001/005/010/025/100 verified).
- All caller wiring unchanged (T01–T37, T41–T42): `JvmMwApp`/`NpcMannequin`/`ContainerOpen`/`ItemTake`/
  `EquipRules`/`ItemModel`/`ItemTransferRules`/`BarterRules`/`TradeBorrow`/`CombatRules`/`MagicRules` —
  new classes currently unused by callers.
- `CombatRules.hasItemHealth/maxItemHealth` cover WEAP/ARMO only; LOCK/PROB/REPA tools need health
  clause extension (lockpick.hpp:71, probe.hpp:66, repair.cpp:88-98) — currently unconditional.
- `rechargeItems(dt, enchantmentOf, maxChargeOf, rechargePerSecond)`: pass existing
  `MagicRules.MAGIC_ITEM_RECHARGE_PER_SECOND=0.05f` (no GMST store yet; no numeric hardcoded in new files).
- No Java surface yet for `add()` script attach/`onpcadd`/`inventoryUpdated` (listener seam only,
  suppressed on inventory-style stores) and bound-item registry (`Bound` always false).
- Caller contracts: pre-check `count(id)` for atomic refusal (remove mutates-then-reports verbatim);
  `moveItem` assumes count ≤ abs(source count).

## Cross-chunk compile risks (summary)

1. `PersuasionRules.ADMire` typo — hard blocker, fix first.
2. `ServiceRefusal`↔`DialogueFilter` seam mismatch resolved by retiring the seam (above);
   `DialogueManager.checkServiceRefused` is the binding. Duplicate `ServiceType` enums must collapse to one.
3. `MwFontMeasurer`→`SettingsStore`: only via caller-supplied `IntSupplier` (12–18 clamp inside
   measurer, gui.hpp:22); constructing measurer without live supplier silently freezes font size.
4. `ChargenController`→`EsmNpc`/`EsmMagicEffect[]` seating and `PlayerBuildRules.PC_START`→`EsmSpell.pcStart()`
   must land together or chargen rebuilds read zeros.
5. `SaveSnapshot`→`PlayerStats`/`Spells` restore surface doesn't exist; savesettings tests (36) never executed —
   treat as hand-verified only until central run.
6. `ContainerStore` health/recharge clauses depend on `CombatRules`/`MagicRules` extensions above;
   per-unit `ItemUnit` depends on Phase 1 `CellRef`/`EsmFile` parse — compile-clean today, inert until wired.
7. Critic verified existence/disjointness only (46/46 present, 0 tracked mods, OpenMW untouched);
   chunk JUnit claims were NOT re-executed except gap-check subset (15/16, 1 test-expectation bug).
