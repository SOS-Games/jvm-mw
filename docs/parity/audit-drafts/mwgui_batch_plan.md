# mwgui batch plan — consolidated implementation plan for the five chunk audits

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Sources (all in this directory): `mwgui_inventory.md`, `mwgui_journal_dialogue.md`,
`mwgui_spell_services.md`, `mwgui_character_misc.md`, `mwgui_plumbing.md`.
Critic pass and the inventory header-inline gap-fill are applied throughout;
where a draft tally and a corrected tally differ, both are shown.

Ownership rule for the whole batch (unchanged from every draft): each chunk
creates **new files only**. Every edit to a pre-existing shared Java file is
an integrator task (Section 9). No chunk edits another chunk's file.

## 1. Corrected tallies (critic-applied)

| Chunk | Draft tally (inventoried = PORTED/PARTIAL/MISSING/SKIPPED) | After inline fold-in | After critic |
|---|---|---|---|
| inventory | 258 = 3/67/132/56 | 275 = 3/69/141/62 | 275 = **2**/70/141/62 |
| journal-dialogue | 262 = 1/40/163/58 | — (header inlines excluded by stated method) | 262 = 1/40/163/58 |
| spell-services | 196 = 1/7/150/38 | — | 196 = 1/7/150/38 (sole PORTED caveated) |
| character-misc | 677 = 0/66/506/105 | — (59 header-inlines already counted) | 677 = 0/66/506/105 |
| plumbing | 368 = 6/32/199/131 | — | 368 = **0**/38/199/131 |

Critic corrections applied:

- Plumbing all 6 PORTED → PARTIAL. `pushGuiMode` (×3 overloads),
  `popGuiMode`, `isGuiMode`, `getMode` vs `ui/UiStack.java` push/pop/
  modalOpen/currentName: Java lacks the GW_None guard, dedup/move-to-front,
  focus save/restore, `setPtr(arg)` try/catch, Lua notification, drag-finish,
  `forceExit` fan-out, and the console/postproc/message disjuncts. The
  plumbing draft's green `UiStackTest`/`UiScaleTest` proves Java behaviour,
  not OpenMW equivalence — that evidence claim (plumbing draft line 550) is
  withdrawn.
- Inventory `InventoryWindow::rebuildAvatar` PORTED → PARTIAL. OpenMW
  rebuilds an RTT preview (`inventorywindow.cpp:934-937`); Java re-dresses
  the in-world avatar (`JvmMwApp.refreshAvatarDressing`). No preview exists.
- The three surviving inventory/journal PORTED rows hold only under the
  narrow one-line-handler reading and inherit `popGuiMode` side-effect gaps
  (drag-finish, Lua `uiModeChanged`, focus save/restore, non-top erase):
  `ContainerWindow::onCloseButtonClicked`, `BookWindow::onCloseButtonClicked`,
  `TradeItemModel::abort`. Treat as PARTIAL-equivalent for planning.
- Spell sole PORTED `SpellBuyingWindow::playerHasSpell` → `Spells.hasSpell`
  holds semantically, caveated: Java has no live SpellList base layer and
  player spells are hardcoded seeds.
- Plumbing `windowResized` gap wording corrected: `JvmMwApp.resize()` does
  re-center existing windows; the true gaps are proportional/maximized rect
  restore and scaling-factor recompute.
- Spell `SpellWindow::cycle` PARTIAL gap list gains the omitted
  hitRecovery guard. Char `StatsWindow::setBar` PARTIAL holds (rounding/
  clamp diffs minor).
- Inventory header-inlines folded in (17 bodies, prior result 7):
  MISSING 9 (`SortFilterItemModel::setSortByType`, `ItemView::getModel`,
  `CompanionWindow::getItemView/getModel`, `ContainerWindow::getItemView/
  getModel`, `ItemSelectionDialog::getSortModel`,
  `ContainerWindow::treatNextOpenAsLoot`, `ToolTipInfo` ctor),
  PARTIAL 2 (`ItemView::getItemCount`, `ContainerWindow::clear`),
  SKIPPED 6 (`ItemModel::onClose` base, `getWindowIdForLua` ×3,
  `CompanionWindow::clear`, `ItemView::getControllerFocus`).
  `treatNextOpenAsLoot` is behavioural (loot vs pickpocket model choice,
  `container.cpp:159-168`), not glue — it lands with `ContainerWindow`.

Methodology warning carried into the batch: the journal draft states a
strict PORTED bar (incl. sound/focus) yet counts a close-button PORTED
without focus/Lua equivalence, and header-inlines are excluded in journal,
counted in char (59), and folded in here for inventory. Ledger updates in
Section 10 normalize the rows; do not re-derive tallies mid-batch.

## 2. Semantic collisions — resolutions (integrator merges, decided here)

File names across chunks are disjoint (critic mechanical union: 139 unique
incl. tests), but three designs collide semantically. Resolved as follows;
chunk file lists in Sections 4–8 mark merged files.

1. **Count dialog (inventory × char).** Canonical file:
   `ui/CountDialog.java` (inventory). Char's `ui/CountDialogScreen.java` is
   **not created**; its slider+numeric-field clamp semantics fold into
   `CountDialog` as a static `clampCount` helper. Char integrator task 16
   and inventory task 1 both wire the single `CountDialog`.
2. **Message infrastructure (plumbing × char × spell).** One stack:
   plumbing `ui/MessageQueue.java` (model) + `ui/MessageDialog.java`
   (modal/interactive/static rendering) + `ui/TextInputDialog.java` are
   canonical. Char `ui/MessageBoxLayer.java` is kept as the non-blocking
   on-stage view bound to the single `MessageQueue` (no second queue).
   Char `ui/InteractiveMessageBoxScreen.java` is **not created** — merged
   into `MessageDialog` interactive mode. Char `ConfirmationScreen.java`
   is kept as a thin OK/Cancel over `MessageDialog`. Spell integrator
   task 7 is thereby satisfied by this stack; the "inline labels as
   substitute" fallback is dropped. The stack must land before spell
   screens wire SoulGem/delete-spell/service-refusal confirms.
3. **UiStack (×4 designs).** One integrator edit with four features:
   (a) top drag/tooltip layer (inventory task 5); (b) `containsMode`/
   `removeMode` + modal focus save/restore + keyboard-nav gate (plumbing
   task 2); (c) pop-veto (`exit()` guard) + `onFrame(dt)` hook (journal
   task 6); (d) Esc-refusal keyed off the same veto + TextField key
   ownership so typing does not fall through to camera/debug keys (char
   task 10). Journal's veto and char's Esc-refusal are the same hook.
4. **Effect text (spell × plumbing), additional overlap.** Plumbing
   `ui/EffectLine.java` `compose(...)` is the canonical string composer.
   Spell `esm/EffectDisplayText.java` keeps only MDT magnitude formatting
   as the helper `EffectLine` delegates to; no second duration/range
   composer. Both files are still created (disjoint names), one contract.

Deviations flagged by the critic, carried as explicit decisions:

- Char integrator task 15 invents `EngineConsole` commands with no OpenMW
  counterpart (`chargen.generate`, `levelup.coins`, `travel.price`,
  `timeadvancer.tick`, `markers.dump`). **Hold**: land only if the owner
  approves debug-only commands; otherwise drop. Not required by any chunk
  screen.
- Char `CustomMarkers` returns `false` on delete/update miss where OpenMW
  throws. Keep the Java behaviour, comment-flagged (draft discloses).
- GMST hardcoding (char `TravelRules`, spell `price(cost, mult)`, others):
  divergences under GMST mods are disclosed in both drafts. Batch rule:
  named constants with OpenMW line refs now; a GMST parser, if added,
  replaces constants behind the same signatures. See risk R3.
- Inventory worn-slot buttons substitute for RTT preview picking, and
  `ItemView` wheel is vertical-only: self-disclosed deviations, accepted.
- Plumbing `TextInputDialog` controller hook no-op and
  `ControllerButtons.getHeight()` placeholder 0: accepted stubs.
- Char `SaveGameScreen`/`SettingsScreen` ship against provider interfaces
  defined in-file: accepted shells; persistence is integrator work.

## 3. Global sequencing (what must land before what)

- **Phase 0 — ledger + decisions.** Apply Section 10 draft corrections.
  Confirm the Section 2 merges and the held EngineConsole commands.
- **Phase 1 — pure logic, all chunks (parallel, headless, no wiring).**
  Every `esm/`/`actor/` rules class and plumbing pure model below. These
  take inputs as parameters, so they compile and test before any shared
  file changes.
- **Phase 2 — shared-file foundations (integrator, before screens show
  real data):** merged `UiStack`/`UiScreen` spec; `EsmFile`/`EsmReader`
  parses (icons/soul/apparatus/container flags, BIRTHSIGN, RADT, transport,
  encoding, GMST strings, translation keywords, quest registry);
  `EsmObject`/`EsmRace`/`EsmClass` fields (+ integrator-owned new
  `esm/EsmBirthSign.java`); `ItemInstance` per-unit decision (R2);
  `render/ContainerOpen` partial take/put-back; `BarterRules.sellableStock`
  worn fix; `GameFonts`/`MwFont` glyph measurer + UI sound hook;
  message stack (collision 2) — needed by spell confirms and char prompts.
- **Phase 3 — widgets and screens, per chunk in the internal order of
  Sections 4–8.** Plumbing actors first within the phase (other screens
  reuse `StatRow`/`EffectLine`/`DynamicStatBar`/`ScreenFader`).
- **Phase 4 — `JvmMwApp` wiring + retirements** (Section 9): construct/
  push each screen, route actions through the new rules, replace
  `InventoryScreen`/`LootScreen`/`JournalScreen`/`DialogueScreen`/
  `BookScreen` uses, retire old screens.
- **Phase 5 — ledger rollup** (Section 10): flip `coverage_mwgui.md` rows,
  refresh `coverage.md` counts, roll into `missing-items.md`.

Hard prerequisites: UiStack top layer before drag/tooltip rendering;
pop-veto before `DialogueWindowScreen` Esc/Goodbye and any
Esc-refusing char screen; font measurer before journal/book pagination
can match rendering; `ContainerOpen` partial before `ContainerWindow`
put-back; `TradeBorrow` extraction before barter rewiring;
`EsmFile` BIRTHSIGN/RADT before `BirthDialogScreen`/`RaceDialogScreen`
show real data; message stack before spell service confirms.

## 4. Chunk: plumbing (16 new main + 11 tests; 8 integrator tasks)

Internal order: pure models → actors/dialogs → tests.

1. `core/src/main/java/io/github/jvmmw/ui/TextColours.java` — 15-colour holder, "R G B"/"#RRGGBB" parse (colours injected).
2. `ui/ControllerFocus.java` — pure `wrap(index,max,delta)` incl. quirks.
3. `ui/AspectFit.java` — pure letterbox `fit(w,h,aspect)`, aspect 0 = stretch.
4. `ui/CursorSpec.java` — cursor.xml Property-scan parser + hotspot offset.
5. `ui/ScreenFaderModel.java` — pure FadeOp queue (delay, snapshot, zero-time snap, repeat).
6. `ui/PinState.java` — pure pin toggle, change-only listener.
7. `ui/ControllerButtons.java` — pure button table + visibility count (model only).
8. `ui/MessageQueue.java` — pure scheduled/static/interactive queue model (canonical, Section 2.2).
9. `ui/EffectLine.java` — pure effect-string composer + `effectListFromEsm` (canonical composer, Section 2.4).
10. `ui/ScreenFader.java` — libGDX actor over the model.
11. `ui/StatRow.java` — skill/attribute row actor + pure `valueState`.
12. `ui/DynamicStatBar.java` — reusable clamped bar actor.
13. `ui/BackgroundImage.java` — aspect-fit background actor over `AspectFit`.
14. `ui/KeyboardNavigation.java` — focus engine (`switchFocus` rules, `injectKeyPress`).
15. `ui/MessageDialog.java` — one queue message rendered modal/interactive/static (absorbs char interactive screen).
16. `ui/TextInputDialog.java` — label + TextField + OK/Next dialog.

Deliberately not created: `VideoWidget` (no BIK decoder), `PostProcessorHud`
(no technique registry), controller overlay actors (no gamepad), MyGUI
layout/skin analogues (SKIPPED).

Headless pure logic: items 1–9 above (`KeyboardNavigation` rect-list
`switchFocus` if rects modelled as floats; actor collection stays out of
unit tests). Tests: `TextColoursTest`, `ControllerFocusTest`,
`AspectFitTest`, `CursorSpecTest`, `ScreenFaderModelTest`, `StatRowTest`,
`EffectLineTest`, `MessageQueueTest`, `KeyboardNavigationTest`,
`PinStateTest`, `ControllerButtonsTest` (all under `ui/` test tree).

## 5. Chunk: inventory (15 new main + 6 tests; 9 integrator tasks)

Corrected tally 275 = PORTED 2 / PARTIAL 70 / MISSING 141 / SKIPPED 62.

Internal order: model → transfer/borrow/sort/tooltip-text rules → icon
widget/view → dialogs/drag/charge/tooltip → windows.

1. `esm/ItemModel.java` — `ItemStack` value + stacking key.
2. `esm/ItemTransferRules.java` — partial add/copy/remove/move, container drop checks, companion profit hook.
3. `esm/TradeBorrow.java` — borrow piles extracted from `JvmMwApp` maps; `abort()` is a surviving narrow PORTED.
4. `esm/ItemSortFilter.java` — `Compare` port + `filterAccepts(...)` incl. all Only* filters. Home of header-inline `setSortByType` (sort-by-type flag; sole caller `inventorywindow.cpp:888`).
5. `esm/ItemTooltipText.java` — tooltip string builders + `position(...)` geometry. Home of `ToolTipInfo` defaults.
6. `ui/ItemWidget.java` — 42px icon cell + static pure `countString`.
7. `ui/ItemView.java` — ScrollPane icon grid; home of inline `getModel`/`getItemCount` semantics (model/count accessors on the new view).
8. `ui/CountDialog.java` — canonical count picker (Section 2.1); static `clampCount` absorbs char clamp semantics.
9. `ui/ItemChargeView.java` — health/charge line list.
10. `ui/ItemTooltip.java` — hover tooltip actor over `ItemTooltipText`.
11. `ui/DragAndDrop.java` — ghost-widget drag controller.
12. `ui/InventoryWindow.java` — main window (worn-slot buttons, filters, encumbrance).
13. `ui/ContainerWindow.java` — container partner window; home of inline `treatNextOpenAsLoot` one-shot flag and `clear` → `resetReference`.
14. `ui/CompanionWindow.java` — companion window; home of inline `getItemView`/`getModel`.
15. `ui/ItemSelectionDialog.java` — modal picker; home of inline `getSortModel`. Also serves spell-chunk pickers (spell task 8).

Headless pure logic: items 1–5 + `ItemWidget.countString`. Tests:
`esm/ItemModelTest`, `esm/ItemTransferRulesTest`, `esm/TradeBorrowTest`,
`esm/ItemSortFilterTest`, `esm/ItemTooltipTextTest`,
`ui/ItemWidgetCountTest`. Relied on, not edited: `EquipRulesTest`,
`ContainerTakeTest`, `InventorySummarizeTest`.

## 6. Chunk: journal-dialogue (10 new main + 5 tests; 8 integrator tasks)

Internal order: parser → typesetter document model → formatter/journal
books → keywords/journal model → screens. Measurer/image/sound providers
are injected interfaces; the `MwFont`-backed measurer is integrator work.

1. `esm/BookTextParser.java` — tag-event parser; throws on unterminated tag/quote as OpenMW.
2. `esm/BookTypeset.java` — `Style`/`TypesetBook`/`Typesetter` document model + pagination, behind injected `Measurer`.
3. `esm/BookFormatter.java` — `markupToPages(...)` blocks + page ranges, behind injected `BlockMeasurer`/`ImageResolver`.
4. `esm/JournalBooks.java` — journal/topic/quest book builders + Latin/Cyrillic indexes over `BookTypeset`.
5. `esm/DialogueKeywords.java` — `KeywordSearch` port with display-name substitution offsets.
6. `esm/JournalModel.java` — stamped-entry/topic model + journal navigation math as static helpers.
7. `ui/BookWindowScreen.java` — two-page book actor; Take visibility, paging keys, injected `SoundHook`.
8. `ui/JournalWindowScreen.java` — book-stack journal with Options overlay (topics/quests).
9. `ui/DialogueWindowScreen.java` — typeset history with clickable links, topics pane, disposition bar; `exit()` veto via merged UiStack hook.
10. `ui/PersuasionScreen.java` — Admire/Intimidate/Taunt/Bribe/Cancel; reports enum only (no rolls).

Headless pure logic: items 1–6 (all behind fake measurer/resolver in
tests). Tests: `BookTextParserTest`, `BookTypesetTest`,
`BookFormatterTest`, `DialogueKeywordsTest`, `JournalModelTest` (esm test
tree). Untouched: `DialogueSelectTest`/`DialogueScriptsTest`/`DialParseTest`.

## 7. Chunk: spell-services (21 new main + 8 tests; 10 integrator tasks)

Internal order: pure rules first (screens delegate every price/cost/
validity decision to them), then shared editor widgets, then screens.
Implementation must read the MWMechanics bodies (`alchemy.cpp`,
`enchanting.cpp`, `repair.cpp`, `recharge.cpp`) — signatures are
inventoried in the draft, bodies were out of audit scope (risk R4).

1. `esm/SpellMakingRules.java` — known effects, default line, range validity, cost order, price, buy-validation enum.
2. `esm/EnchantingRules.java` — points/max, gem charge, chance, price, cast cost/style cycle, create roll.
3. `esm/AlchemyRules.java` — add/remove, apparatus tiers, gated effect lists, brew count, create result.
4. `esm/RepairRules.java` — merchant price, repairable/tool predicates, tool repair amount.
5. `esm/RechargeRules.java` — gem-spending charge transfer, charged-stone predicate.
6. `esm/TrainingRules.java` — best-3 selection, base-price formula, refusal reasons.
7. `esm/EffectDisplayText.java` — MDT magnitude formatting + duration suffix (helper to plumbing `EffectLine`, Section 2.4).
8. `actor/SpellListModel.java` — grouped rows, filter/sort, cycle `nextIndex` with enchanted-stack skip.
9. `ui/EffectEditorWidget.java` — shared available/used effect editor (spellmaking + enchanting modes).
10. `ui/EffectEditPanel.java` — modal single-effect editor (range/magnitude/duration/area).
11. `ui/SpellCreationScreen.java` — spellmaking window over the editor widget.
12. `ui/EnchantingScreen.java` — enchanting window, NPC-buy vs self-enchant modes.
13. `ui/AlchemyScreen.java` — ingredient/apparatus slots, filters, preview, create.
14. `ui/SpellBuyingScreen.java` — purchasable spell list with prices.
15. `ui/MerchantRepairScreen.java` — merchant repair list.
16. `ui/RepairScreen.java` — self-repair with tool slot.
17. `ui/RechargeScreen.java` — gem slot + rechargeable list.
18. `ui/SoulGemScreen.java` — Recharge/Enchant two-button prompt (confirm via Section 2.2 message stack).
19. `ui/TrainingScreen.java` — best-3 trainer options.
20. `ui/SpellListScreen.java` — grouped spell/power/item rows, delete flow.
21. `ui/ActiveEffectsStrip.java` — live effect icon strip for the HUD.

Headless pure logic: items 1–8. Tests: `esm/SpellMakingRulesTest`,
`esm/EnchantingRulesTest`, `esm/AlchemyRulesTest`, `esm/RepairRulesTest`,
`esm/RechargeRulesTest`, `esm/TrainingRulesTest`,
`esm/EffectDisplayTextTest`, `actor/SpellListModelTest`. Reused:
`MagicRulesTest`, `SpellsTest`, `BarterRulesTest`.

## 8. Chunk: character-misc (37 draft files → 35 created after merges + 11 tests; 17 integrator tasks)

Internal order: pure rules → sheet/console models → shared dialogs
(merged per Section 2) → timed flows (wait/jail/level-up/travel) →
chargen sequence → map → quickkeys → save/settings/menu/loading/console/
debug shells.

Pure logic (`esm/` unless noted):

1. `esm/ChargenRules.java` — class vote table, question-step model, `CSE_*` stage table, body-part filter, custom-class validity.
2. `esm/LevelUpRules.java` — coin model, preview caps, apply increments, class-image vote.
3. `esm/TravelRules.java` — interior/exterior price + travel hours (GMST constants, R3).
4. `actor/TimeAdvancer.java` — 1/60s-per-hour ticker with interrupt.
5. `esm/CustomMarkers.java` — per-cell marker multimap (false-on-miss deviation, Section 2).
6. `esm/MapMath.java` — grid/image transforms, marker coords/size, zoom/pan math.
7. `actor/StatsWatcher.java` — change-detection fan-out (attrs, pools, drowning, skills, level, identity).
8. `actor/QuickKeys.java` — 10-slot model, validate/unassign/activate descriptors.

UI files (`ui/`):

9. `ui/StatsSheetModel.java` — pure snapshot builder feeding `CharacterScreen` (counted pure; no Scene2D types).
10. `ui/ConsoleText.java` — pure completion/find helpers (counted pure).
11. `ui/MessageBoxLayer.java` — non-blocking queue view over plumbing `MessageQueue` (kept, Section 2.2).
12. `ui/ConfirmationScreen.java` — OK/Cancel over `MessageDialog` (kept, Section 2.2).
13. `ui/WaitDialogScreen.java` — rest/wait picker over `TimeAdvancer`.
14. `ui/JailScreen.java` — jail progress over `TimeAdvancer`.
15. `ui/LevelUpScreen.java` — 3-coin picker over `LevelUpRules`.
16. `ui/TravelScreen.java` — destination/price list over `TravelRules`.
17. `ui/ChargenNameScreen.java` — name entry (first TextField in `ui/`).
18. `ui/RaceDialogScreen.java` — race/gender/face/hair cycling.
19. `ui/ClassChoiceScreen.java` — generate/pick/create/back choice.
20. `ui/PickClassScreen.java` — stock class list + stats pane.
21. `ui/CreateClassScreen.java` — custom class editor with nested sub-pickers.
22. `ui/ClassQuestionScreen.java` — 10-question quiz + generated-class result.
23. `ui/BirthDialogScreen.java` — birthsign list + spell categorisation.
24. `ui/ReviewScreen.java` — creation review over `StatsSheetModel`.
25. `ui/MapScreen.java` — world/local map modes over `MapMath`/`CustomMarkers`.
26. `ui/LocalMapView.java` — shared local-map actor (also HUD minimap once mounted).
27. `ui/EditNoteScreen.java` — map-note editor.
28. `ui/QuickKeysScreen.java` — slot assignment UI over `actor/QuickKeys`.
29. `ui/MagicSelectionScreen.java` — spell picker for quickkey assignment.
30. `ui/SaveGameScreen.java` — slot list/detail vs in-file provider interface (shell).
31. `ui/SettingsScreen.java` — tabbed options vs in-file provider interface (shell).
32. `ui/MainMenuScreen.java` — new/load/exit/credits/options column.
33. `ui/LoadingScreen.java` — splash + progress overlay.
34. `ui/ConsoleScreen.java` — console window over `EngineConsole` + `ConsoleText`.
35. `ui/DebugWindowScreen.java` — log + profiler tabs.

Merged away (do not create): `ui/CountDialogScreen.java` → inventory
`ui/CountDialog.java` (item 8 of Section 5, with `clampCount`);
`ui/InteractiveMessageBoxScreen.java` → plumbing `ui/MessageDialog.java`
interactive mode. Draft count 29 UI (incl. pure `StatsSheetModel` and
`ConsoleText`) + 8 pure = 37; minus the 2 merges = **35 files created**
(27 UI-listed + 8 pure).

Headless pure logic: items 1–10. Tests (11): `esm/ChargenRulesTest`,
`esm/LevelUpRulesTest`, `esm/TravelRulesTest`, `actor/TimeAdvancerTest`,
`actor/StatsWatcherTest`, `actor/QuickKeysTest`, `esm/CustomMarkersTest`,
`esm/MapMathTest`, `ui/StatsSheetModelTest`, `ui/ConsoleTextTest`, plus
static-helper screen tests (`CountDialogTest` clamp bounds, on the merged
canonical dialog).

Batch totals: plumbing 16 + inventory 15 + journal 10 + spell 21 + char 35
created = **97 new main files** (drafts claimed 99; −2 merges, Section 2),
plus 41 new test files (11+6+5+8+11). The critic mechanically verified the
draft union is disjoint by filename (139 unique incl. tests); the merges
above are the only reductions, and no created file duplicates another.

## 9. Integrator tasks — every shared-file edit, grouped by file

Per-draft counts: inventory 9, journal 8, spell 10, char 17, plumbing 8
= 52 task items. Below they are grouped by target file so each file is
edited once. Tags: [inv-n], [jrnl-n], [spell-n], [char-n], [plumb-n] refer
to the numbered lists in the draft IMPLEMENTATION sections.

### `JvmMwApp.java` (the bulk of the batch; sequence last, Phase 4)

- Inventory: [inv-1] construct/wire `InventoryWindow`, `ContainerWindow`,
  `CompanionWindow`, `ItemSelectionDialog`, `CountDialog`, `DragAndDrop`,
  `ItemTooltip`, `ItemChargeView`; push inventory+container together; Tab
  toggles. [inv-2] route row actions through `ItemTransferRules` partial
  counts (count>1 via `CountDialog`, shift/ctrl/alt), weapon-cycle key,
  drop-to-world, `pickUpObject` gates. [inv-3] replace `buyPile`/`sellPile`
  maps + handlers with `TradeBorrow`+`ItemSortFilter`. [inv-4] companion
  activation + `minimumprofit` script-local seam.
- Journal/dialogue: [jrnl-1] `JournalWindowScreen` on J + stamped sink.
  [jrnl-2] replace `BookScreen` with `BookWindowScreen`, world book
  activation, Take→inventory. [jrnl-3] replace `DialogueScreen` with
  `DialogueWindowScreen`+`PersuasionScreen`; service-topic routing past
  refusal checks; topic refresh after each reply (today open-time
  snapshot); `onTradeComplete`; restock on open. [jrnl-4] derived (not
  base) disposition, refreshed after result scripts.
- Spells/services: [spell-1] instantiate 10 screens, push on station
  activation (E-key altars) and dialogue service choices. [spell-2] gold
  moves via `BarterRules.buyPrice`. [spell-3] apply results: generated
  spell/enchantment/potion records, delete-spell inherent guard, training
  2h advance + level-up. [spell-4] REPA tool → `RepairScreen`, filled gem
  → `SoulGemScreen` routing; per-instance charge/health rows (with
  `InventoryScreen` listener).
- Character: [char-1] chargen sequence replacing census-spawn seed; real
  major/minor flags. [char-2] rest/per-hour resolution, clock, `canRest`,
  until-healed, sleep-interrupt, autosave hook, level-up trigger.
  [char-3] jail execution (fade, `prisonmarker` teleport, rest).
  [char-4] travel execution (gold, hours, teleport with followers).
  [char-5] quickkey keys 1–0 executing `QuickKeys` descriptors.
  [char-6] save/load behind `SaveGameScreen` provider + autosave entries.
  [char-7] boot gate: `MainMenuScreen` before world load. [char-8] mount
  `LoadingScreen` on `isLoading()` gate with `pumpLoad` progress.
  [char-9] mount `MessageBoxLayer`, route status messages through it.
  [char-13] feed `StatsWatcher` per frame; route HUD/sheet updates
  through its listener.
- Plumbing: [plumb-1] construct `TextColours`; per-frame
  `ScreenFader.onFrameStart` + fade calls; push/pop `TextInputDialog`/
  `MessageDialog`; drain `MessageQueue`; `KeyboardNavigation` dispatch;
  `CursorSpec` hotspot; `containsMode` migration where touched.

### `ui/UiStack.java` — one merged edit (Section 2.3)

[a] top drag/tooltip layer [inv-5]; [b] `containsMode`/`removeMode` +
modal focus save/restore + keyboard-nav gate [plumb-2]; [c] pop-veto +
`onFrame(dt)` [jrnl-6]; [d] Esc-refusal on the same veto + TextField key
ownership [char-10]. No chunk screen edits this file.

### `ui/UiScreen.java`

Optional pop-veto/`onFrame` hook declarations backing UiStack [c]
[jrnl-6]; optional hidden→visible `setVisible` guard [plumb-3]. Chunk
screens only expose state (`canExit`, frame needs).

### `esm/EsmFile.java`

[inv-8] icon TEX/ITEX, BNBK soul, AADT apparatus type, CNDT container
flags/capacity, scroll flag. [spell-9] AADT type+quality (today `skip(8)`
at :741-749). [char-14] BIRTHSIGN map, RACE `RADT` bases/bonuses (today
skipped :1538) + display name/Playable, CLAS display text (verify first),
transport destinations. [jrnl-7, ESM half] GMST string exposure,
translation topic-keyword storage, quest name/finished registry.

### `esm/EsmReader.java`

[jrnl-7] WINDOWS_1251 encoding selection replacing fixed ISO-8859-1 (:253).

### `esm/EsmObject.java`

[inv-7] icon path, soul ref, apparatus type, scroll flag, organic +
capacity, light usage time, up/down sound ids. [spell-9] apparatus
type/quality fields read by chunk rules.

### `esm/EsmRace.java` / `esm/EsmClass.java` (+ new integrator-owned `esm/EsmBirthSign.java`)

[char-14] race bases/bonuses/display/Playable; class display fields;
new `EsmBirthSign` record + `birthSigns` map. Filename reserved to the
integrator — no chunk creates it (critic-verified nonexistent today).

### `esm/ItemInstance.java`

[spell-10] per-instance soul field. Larger decision R2: instances are
pooled per record (:16-19), so true per-unit charge/soul/condition needs
the counted-inventory rebuild shared with inventory inputs. Decide in
Phase 2; inventory pure rules already take per-unit values as parameters.

### `esm/JournalEntry.java`

[jrnl-5] stamp fields (day/month/dayOfMonth) or migrate callers to
`JournalModel` records.

### `esm/BarterRules.java`

[inv-3] `sellableStock` worn handling per slot + services/Bound/equipped
filters from `TradeItemModel::update`.

### `render/ContainerOpen.java`

[inv-9] partial `take(placed,index,count)` + in-place put-back (today
whole-entry only, :149/:162).

### `ui/GameFonts.java` / `ui/MwFont.java`

[jrnl-8] "Journalbook \<font\>" variants + glyph-advance measurer backing
`BookTypeset.Measurer`; UI sound hook ("book page", "Menu Click", … —
0 sound calls exist in Java UI today).

### `ui/HudScreen.java`

[spell-6] mount `ActiveEffectsStrip`. [char-12] weapon box, cell banner,
drowning bar, sneak/effect visibility, clickable HMS/map, mount
`LocalMapView` minimap. [plumb-6, optional] rebuild bars on
`DynamicStatBar`; drowning hooks.

### `ui/CharacterScreen.java`

[char-11] route C-key sheet through `StatsSheetModel` (or replace).
[plumb-7, optional] `StatRow` actors with state colours; keep
`sheetLines` fallback.

### `ui/InventoryScreen.java`

[inv-6] retire after `InventoryWindow` wiring. [spell-4] listener routing
for repair/gem use. [char-16] invoke canonical `CountDialog` for splits
(merged dialog, Section 2.1). [plumb-4] pin button via `PinState`; tab
hook (controller path blocked).

### `ui/LootScreen.java` / `ui/BookScreen.java` / `ui/JournalScreen.java` / `ui/DialogueScreen.java`

Retire/replace: [inv-6] `LootScreen` → `ContainerWindow`.
[jrnl-8] `JournalScreen`/`DialogueScreen`/`BookScreen` + preview
constructors → new screens. Interim-only edits if sequencing requires:
[plumb-5] `BookScreen` Take button (superseded by `BookWindowScreen`);
[spell-5] `DialogueScreen` service entries (superseded by
`DialogueWindowScreen` service routing [jrnl-3] — land journal dialogue
first, or add entries twice).

### `ui/MenuTextures.java`

[plumb-8, optional] "black" fullscreen region for `BackgroundImage`/
`ScreenFader` (both work with a generated pixel; no edit required).

### `debug/EngineConsole.java`

[char-15] **HELD** — invented commands, owner approval required
(Section 2). No chunk screen depends on them.

### Settings store (new integrator-owned config, backing `char-17`)

New store + window-rect persistence replacing SKIPPED `settings.cpp`
factories; first slice may wrap `debug/DebugVars` knobs. `SettingsScreen`
provider binds to it. Integrator-owned file(s), not chunk files.

## 10. Ledger files to create/update

Create:

- `docs/parity/audit-drafts/mwgui_batch_plan.md` — this plan.

Update the five drafts (Phase 0 corrections, no re-audit):

- `mwgui_plumbing.md`: 6 PORTED rows → PARTIAL; `windowResized` gap text →
  proportional-restore/scaling-recompute; withdraw line-550 test-evidence
  claim; tally → PORTED 0 / PARTIAL 38.
- `mwgui_inventory.md`: fold in the 17 header-inline rows (Section 1);
  `rebuildAvatar` → PARTIAL; tally → 275 = 2/70/141/62; remove the
  "not counted" unresolved bullet.
- `mwgui_spell_services.md`: `cycle` gap += hitRecovery guard.
- `mwgui_journal_dialogue.md`: note narrow-reading caveat on the sole
  PORTED row; note 12 gamepad rows move MISSING→SKIPPED if gamepad is
  scoped out permanently (R5).
- `mwgui_character_misc.md`: flag task 15 commands as held/deviant.

Update the ledgers (Phase 5, same change as code):

- `docs/parity/coverage_mwgui.md` — mark the 25 char-chunk files plus the
  inventory (15), journal (7), spell (13), plumbing (20) files DEEP with
  links to their drafts during the batch; flip rows to PORTED/PARTIAL as
  chunks land; refresh the counts line (line 9). Note `tradewindow.cpp`
  keeps its existing DEEP ledger (`apps_openmw_mwgui_tradewindow.cpp.md`).
- `docs/parity/coverage.md` — refresh the mwgui row + totals from
  `coverage_mwgui.md`.
- `docs/parity/missing-items.md` — roll up remaining mwgui MISSING items
  (its same-change rule: update whenever a ledger status changes).

No Java code is edited by this plan itself.

## 11. Risks and sequencing constraints

- **R1 — Font measurer fidelity.** Journal/book pagination is only as
  correct as the `MwFont` glyph-advance implementation behind
  `BookTypeset.Measurer` [jrnl-8]. Fake-measurer tests pass headless;
  visual parity cannot be claimed until the real measurer lands. Land
  Phase 2 measurer before Phase 3 journal screens are judged done.
- **R2 — Per-unit item identity (batch-wide blocker).** `playerLoot` is
  one id per unit and `ItemInstance` pools one instance per record.
  Blocks inventory copy/restack, Bound flag, per-stack charge/soul;
  spell soul-gem/recharge/enchant per-unit state [spell-10]; char
  quickkey validate replacement search. Pure rules are parameterized to
  land first, but faithful screens wait on the Phase 2 decision. Do not
  fake per-unit state in chunk screens.
- **R3 — GMST hardcode vs parse.** No GMST parser exists; drafts hardcode
  vanilla constants (`fSpellMakingValueMult`, `fSpellValueMult`,
  `fRepairMult`, `iTrainingMod`, travel mults, `fMagicStartIconBlink`).
  Correct under vanilla values, divergent under GMST mods. Decision
  needed in Phase 2; signatures already isolate the swap.
- **R4 — Unread mechanics bodies (spell chunk).** `EnchantingRules`,
  `AlchemyRules`, `RepairRules`, `RechargeRules` must port
  `mwmechanics/enchanting.cpp`, `alchemy.cpp`, `repair.cpp`,
  `recharge.cpp` formulas at implementation time; only mwgui signatures
  were audited. Budget a read pass before writing these four classes.
- **R5 — Gamepad scope.** Java has no gamepad layer. Journal classified
  its 12 gamepad rows MISSING, char/plumbing mostly SKIPPED, inventory
  SKIPPED by convention. If gamepad stays out permanently, normalize
  journal's 12 to SKIPPED in Phase 0; controllers (`ControllerFocus`,
  `ControllerButtons`) remain model-only either way.
- **R6 — Missing ESM data.** Birthsign powers, race RADT, class display
  text, transport destinations, translation keywords, quest names/
  finished flags, journal stamps, bookart VFS, NPC trainer skill
  derivation, MDT/`EsmMagicEffect` capability bits — all Phase 2 parses.
  Screens must consume injected data/interfaces until then; several char
  screens (save/settings) and `PersuasionScreen` rolls stay shells/
  callbacks by design.
- **R7 — DialogueManager surface.** Learned topics, topic flags
  (Specific/Exhausted), choice state, service refusal, restock, persuade
  mechanics do not exist in Java. [jrnl-3] wiring is the largest single
  integrator task; `DialogueWindowScreen` compiles against listener
  interfaces first.
- **R8 — Collision drift.** If chunks land before the Section 2 merges
  are enforced, duplicate count-dialog/message queue will ossify. Land
  canonical `CountDialog`/`MessageQueue`/`MessageDialog` in Phase 1–2
  and delete the merged-away names from build lists.
- **R9 — App wiring concentration.** `JvmMwApp.java` carries ~20 of the
  52 integrator items. Land wiring chunk-by-chunk behind the new
  screens' listener interfaces; keep old screens alive until their
  replacement is wired (retirements in Section 9 are last-step edits).
- **R10 — Unverified inputs.** CLAS display name/description existence
  unverified against `loadclas`; `EsmCreature` transport destinations
  uninspected; `WaitDialog::autosave()` declared (waitdialog.hpp:43)
  with no definition found — verify upstream before implementing an
  autosave hook. Large-dialog bodies (map rendering internals, settings
  tabs, save slots, class sub-pickers) were classified from headers +
  call sites + spot reads; expect detail gaps on first implementation
  pass, caught by the new headless tests where logic is pure.

Unresolved evidence carried from the drafts (not re-litigated here):
inventory out-of-scope bodies (`ItemTransfer`/`CountDialog` C++/
`PickpocketItemModel`/`TradeWindow`) and unopened docs
(`ui-framework.md`, `dialogue.md`, `alchemy-spellmaking.md`,
`trading-services.md`); journal header-inline exclusions and dead
`TextElement::currentFontHeight` declaration; spell generated-record
synthesis shapes; char EngineConsole sampled (not exhaustive) reads;
plumbing `windowmanagerimp.cpp` spot-read classification and
`postprocessorhud.cpp` past L130 unread (MISSING by absence).

