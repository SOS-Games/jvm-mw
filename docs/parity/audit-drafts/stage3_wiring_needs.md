# Stage-3 wiring needs — stage-4 integrator checklist

OpenMW pin: `f4bec41` (all stage-3 files cite `@ f4bec41`). Consolidated from the
five stage-3 chunk results (plumbing, inventory, journal-dialogue, spell-services,
character-misc) plus the stage-3 critic pass. This file is the stage-4 worklist:
nothing here is wired yet — `JvmMwApp` still constructs only the old screens
(`InventoryScreen`, `LootScreen`, `JournalScreen`, `DialogueScreen`, `BookScreen`,
`CharacterScreen`, `BarterScreen`, `HudScreen`; `JvmMwApp.java:53-60,147-181,3854-3994`).

Evidence gaps carried into this file (see §9): the plumbing (prior result 1) and
inventory (prior result 2) result bodies were unavailable in the handoff
("belongs to another parent Run or Workflow"). Their rows below are reconstructed
from the landed files on disk (constructor/`Listener`/`Provider` signatures read
directly) cross-checked against `mwgui_batch_plan.md` §§4-5,9 and the critic's
disk/grep checks. Per-function fidelity for plumbing/inventory beyond the critic's
`MessageDialog`/`CountDialog` spot-reads remains unverified.

## Per-chunk file counts (critic-verified existence, 97 main + 41 tests)

| Chunk | Main | Test | Stage-3 run itself |
| --- | ---: | ---: | --- |
| plumbing | 16 | 11 | result body unavailable; file list per plan §4 |
| inventory | 15 (10 ui + 5 esm) | 6 | result body unavailable; file list per plan §5 |
| journal-dialogue | 10 (6 esm stage-1 + 4 ui) | 5 | 4 screens verified, 1 compile fix, 0 new tests |
| spell-services | 21 (8 rules stage-1 + 13 ui) | 8 | 13 files audited/fixed, 3232 lines, 0 new tests |
| character-misc | 35 (8 pure + 27 ui) | 11 | 25 main + 1 test (`CountDialogTest`, 4 tests) |
| **Total** | **97** | **41** | critic: 97/97 main + 41/41 tests exist, 0 missing |

Batch-plan merges already reflected in the landed tree (do not recreate):
`CountDialogScreen` → inventory `CountDialog` (+ static `clampCount`);
`InteractiveMessageBoxScreen` → plumbing `MessageDialog` interactive mode.
Char prior's "25 main" under-counts by `StatsSheetModel` + `ConsoleText`
(char items 9-10, stage-1 models) — critic reconciled to 27 ui + 8 pure = 35.

## 0. Global wiring (do these once, before any screen)

- **Skin triple.** Almost every screen takes `(Skin skin, Drawable background, Drawable divider)`
  — the same triple `JvmMwApp` already passes to the old screens (skin + `panel` +
  `menuTextures.divider()`). Exceptions are listed per screen below; do not invent
  new textures per screen.
- **One `MessageQueue`, three consumers.** Construct a single
  `ui/MessageQueue` (default or `MessageQueue(float timePerChar)`) and pass that
  same instance to `MessageDialog(skin, background, queue)`,
  `MessageBoxLayer(queue, skin)`, and drain/feed it from `JvmMwApp` per frame.
  A second queue splits status messages from interactive boxes (plan §2.2).
  `MessageBoxLayer`'s `MessageQueue` reference is the one plan-sanctioned
  plumbing reference in the char chunk (critic check 3).
- **One `DragAndDrop`.** Construct one `ui/DragAndDrop()` and pass it to
  `InventoryWindow`, `ContainerWindow`, `CompanionWindow` constructors; seat its
  `Listener` + `SoundHook` once; mount its ghost layer via the UiStack top layer (§0 UiStack a).
- **One `TextColours`.** Build via `TextColours.loadColours(resolvedMap)` (null-safe;
  integrator supplies the GMST colour-tag table — no tag engine exists yet) and pass
  to `DialogueWindowScreen` ctor and `StatRow.setTextColours(...)`.
- **Sound hooks are three distinct interfaces — implement all you use.**
  `BookWindowScreen.SoundHook.play(String)` (also reused by `JournalWindowScreen`
  ctor/`DialogueWindowScreen.setSoundHook`), `DragAndDrop.SoundHook.playUp/playDown(ItemStack)`.
  Zero UI sounds exist in Java today; first implementation may no-op, but the seams
  must be seated or sounds silently vanish (`book page`, `book page2`, `book close`,
  `Menu Click`, `Item Book Up`, `Item Gold Up`, `Mysticism Hit`, `enchant success`,
  `potion success`, `Repair`).
- **UiStack merged edit (plan §2.3, one edit, four features; no chunk owns it):**
  (a) top drag/tooltip layer [inventory]; (b) `containsMode`/`removeMode` + modal
  focus save/restore + keyboard-nav gate [plumbing]; (c) pop-veto + `onFrame(dt)`
  hook [journal]; (d) Esc-refusal on the same veto + TextField key ownership
  [char]. Until (c)/(d) land, screens that rely on `canExit()` (`DialogueWindowScreen`,
  `TrainingScreen`, `WaitDialogScreen`, `JailScreen`, `ReviewScreen`) will be
  Esc-popped regardless of their veto, and TextField typing falls through to
  camera/debug keys.
- **`UiScreen` base hooks.** Integrator adds/confirms the pop-veto (`canExit()`)
  and `onFrame(dt)` declarations backing UiStack (c); chunk screens only expose state.

## 1. Plumbing chunk (16 main + 11 tests)

| Screen/widget | Constructor | Listener/provider the integrator implements | Must supply / call |
| --- | --- | --- | --- |
| `MessageDialog` | `(skin, background, MessageQueue queue)` | `Listener.onButtonPressed(int)`, `onStaticCleared()` via `setListener` | `showInteractiveMessage(msg, buttons[, defaultFocus])`, `showInteractive()`, `showMessage(msg)` (modal single-OK extension, no OpenMW counterpart), `showStatic(msg)`/`hideStatic()`; `setDefaultFocusLabels(ok, yes)` (sOk/sYes scan) |
| `TextInputDialog` | `(skin, background)` | `Listener.onDone(String)`, `onEmptyInput()` via `setListener` | `setButtonCaptions(ok, next)`, `setNextButtonShow(bool)`, `setTextLabel`, `setTextInput`; push/pop on UiStack; controller hook is an accepted no-op stub |
| `MessageQueue` (model) | `()` / `(float timePerChar)` | `ButtonPressedListener.onButtonPressed(int)` via `setButtonPressedListener` | Feed `createMessageBox(msg[, stat])`, interactive/scheduled creation; call `onFrame` drain per frame; `setVisible`, `setLastButtonPressed`; semantics not re-read body-deep by critic — verify `pressButton` transfer before relying on it (§8) |
| `ScreenFader` | `(Drawable image)` or `()` | none (actor); model `ScreenFaderModel.Listener.onAlphaChanged(float, boolean)` via `setListener` | Per-frame `ScreenFader.onFrameStart`; queue `FadeOp`s (delay/snapshot/zero-time snap/repeat); `setFactor`, `setRepeat` |
| `StatRow` | `(skin)` | `Listener.onClicked(StatRow)` via `setListener` | `setTextColours`, `setStateColours(inc, dec, normal)`, `setSkillId(id, displayName)` / `setAttributeId(...)`, `setSkillValue(mod, base)` / `setAttributeValue(...)`, `setStateSelected(bool)` |
| `DynamicStatBar` | `(skin, TextureRegion white)` or `(skin)` | none | `setTitle`, `setValue(cur, max)`, `setFillColor(r,g,b)`; optional Hud/CharacterScreen rebuild target (plan §9) |
| `BackgroundImage` | `()` | none | `setBackgroundImage(region[, fixedRatio, stretch])`; no MenuTextures edit required (works with generated pixel) |
| `KeyboardNavigation` | `()` | none (engine) | `setRoot(root)`, `setGuiModeChecker(BooleanSupplier)`, `setModalWindow(window)`, `setEnabled`, `setDefaultFocus(window, focus)`; dispatch `injectKeyPress` from input; actor-collection path stays out of unit tests |
| `TextColours` (pure) | `Colour(r,g,b[,a])` record; `loadColours(map)` static | none | Build once from resolved GMST colour map (see §0); `loadColours(null)` is safe |
| `ControllerFocus` (pure) | static `wrap(index, max, delta)` | none | Model-only (no gamepad layer); call sites only if/when gamepad lands |
| `AspectFit` (pure) | static `fit(w, h, aspect)`, aspect 0 = stretch | none | Used by `BackgroundImage` |
| `CursorSpec` (pure) | `Entry(name, pointX, pointY, sizeW, sizeH, rotation, resource)`; Property-scan parse | none | Integrator owns cursor hotspot application from parsed spec |
| `PinState` (pure) | `setListener(Listener)` → `onPinToggled()`; `setPinned`, `setPinButtonVisible` | `PinState.Listener` | Wire to inventory pin button (old `InventoryScreen` pin was controller-path blocked; new `InventoryWindow` is the target) |
| `ControllerButtons` (pure) | `setButtons(Labels)`, `updateButton`, `isVisible`, `caption`, `isOverlayVisible`, `getHeight` | none | Model-only; `getHeight()` placeholder 0 accepted stub |
| `EffectLine` (pure) | `Params`/`MagicEffectInfo`/`Strings` records; `compose(...)` + `effectListFromEsm` | none | Canonical effect-string composer (plan §2.4); delegates MDT magnitude to stage-1 `EffectDisplayText`; integrator supplies `Strings` GMST values |
| `ScreenFaderModel` (pure) | see `ScreenFader` row | `Listener.onAlphaChanged` | Pure FadeOp queue behind the actor |

Tests (11, exist): `TextColoursTest`, `ControllerFocusTest`, `AspectFitTest`,
`CursorSpecTest`, `ScreenFaderModelTest`, `StatRowTest`, `EffectLineTest`,
`MessageQueueTest`, `KeyboardNavigationTest`, `PinStateTest`, `ControllerButtonsTest`.

## 2. Inventory chunk (15 main + 6 tests)

Shared prerequisites: push inventory + container together; Tab toggles;
route every row action through stage-1 `ItemTransferRules` partial counts
(count>1 via `CountDialog`; shift/ctrl/alt branches already encoded in the
window listeners); replace `JvmMwApp` `buyPile`/`sellPile` maps + handlers
(old `BarterScreen` wiring) with `TradeBorrow` + `ItemSortFilter`.
Per-unit identity (`ItemInstance` pooled per record) is the batch blocker R2:
copy/restack, Bound flag, per-stack charge/soul wait on that Phase-2 decision —
do not fake per-unit state in the integrator either.

| Screen/widget | Constructor | Listener/provider the integrator implements | Must supply / call |
| --- | --- | --- | --- |
| `InventoryWindow` | `(skin, background, divider, DragAndDrop)` | `Listener`: `onCloseRequest`, `onUseEquip(stack,count)`, `onDropItem`, `onTransferItem`, `onSellItem`, `onDragItem`, `onSlotClicked(slotLabel)`; `MessageCallback.message(key)` | `setListener`, `setMessageCallback`, `setTrading(bool)`; feed model stacks; worn-slot buttons substitute for RTT preview picking (accepted deviation — no `rebuildAvatar` preview exists) |
| `ContainerWindow` | `(skin, background, divider, DragAndDrop)` | `Listener`: `onCloseRequest`, `onPaneClosed`, `onTakeItem`, `onDragItem`, `onTakeAll`, `onDisposeCorpse`; `MessageCallback.message(key)`; `DropValidator.canDrop(stack,count)` | `setListener/setMessageCallback/setDropValidator`; `setTreatNextOpenAsLoot(bool)` one-shot before open (loot vs pickpocket model choice); `setPtr(heading, stacks, isActor, dead, isNpc)` / `show(heading, stacks, mode, corpse)`; partial take/put-back needs `ContainerOpen.take(placed,index,count)` integrator edit |
| `CompanionWindow` | `(skin, background, divider, DragAndDrop)` | `Listener`: `onCloseRequest`, `onTakeItem`, `onDragItem`, `onNegativeProfitWarning`; `MessageCallback.message(key)`; `ProfitProvider.hasProfit()/profit()` | `setListener/setMessageCallback/setProfitProvider`; `setPtr(heading, stacks, encumbrance, capacity)`; `minimumprofit` script-local seam is integrator-side |
| `ItemSelectionDialog` | `(skin, background, divider, String label)` | `Listener.onItemSelected(ItemStack)`, `onDialogCanceled()` | `setListener`; `openContainer(stacks)`, `setCategory`, `setFilter` (Only* filters via `ItemSortFilter`); **also serves every spell-chunk picker** (§4) — wire once, reuse |
| `CountDialog` | `(skin, background, divider)` | `Listener.onOkClicked(count)`, `onCancelClicked()` | `setListener`; `openCountDialog(item, message, maxCount)`; `setCount` clamps via static `clampCount` (char clamp semantics folded in); critic spot-read PASS |
| `ItemView` | `(skin)` | `Listener.onItemClicked(index)`, `onBackgroundClicked()` | `setListener`, `setModel(List<ItemStack>)`, `setCellSkin`; wheel is vertical-only (accepted deviation) |
| `ItemWidget` | `(skin)` | none (cell; static pure `countString`) | `setItem(EsmObject, ItemState)` / `setItem(ItemStack)`, `setCount`, `setIcon(...)`, `setFrame`, `setLargeText` |
| `ItemChargeView` | `(skin)` | `Listener.onItemClicked(ItemStack)` | `setListener`, `setModel(stacks)`, `setDisplayMode(type)` |
| `ItemTooltip` | `(skin, background)` | `EffectFormatter.format(EsmEffect)` via `setEffectFormatter` | `setEnabled`, `setDelaySeconds`; `show(ToolTipInfo, owned, mouseX, mouseY, viewW, viewH)` — needs UiStack top layer + `ItemTooltipText.BuildInputs` from integrator data |
| `DragAndDrop` | `()` | `Listener`: `onBoundRefused(item)`, `onDropped(targetModel, item, count)`, `onFinished`; `SoundHook.playUp/playDown(item)` | Single shared instance (§0); seat both interfaces; bound-item refusal message `#{sBarterDialog12}` surfaces through `onBoundRefused` |

Esm pure rules (no constructors to seat; integrator routing only):
`ItemModel.ItemStack` (value + `stacksEqual`/`stackingKey` — `equals` intentionally
not overridden, grouping must use those helpers), `ItemTransferRules` (partial
add/copy/remove/move, companion-profit hook), `TradeBorrow`
(`borrowFromUs/borrowToUs/returnToUs/returnFromUs`, `adjustEncumbrance`,
`abort()`), `ItemSortFilter` (`setCategory/setFilter/setNameFilter/setEffectFilter/
setApparatusTypeFilter/setSortByType`, `FilterInputs`/`SortEntry` snapshots),
`ItemTooltipText` (`BuildInputs`, `toggleFullHelp`). Until the AADT/`EsmObject`
parses land (icon, soul, apparatus type, scroll flag, container organic/capacity),
these consume integrator-built snapshots — replace snapshots with store lookups
when the parse exists. `BarterRules.sellableStock` worn/services/Bound/equipped
filter fix is an integrator edit to the existing rules class.

Tests (6, exist): `ItemModelTest`, `ItemTransferRulesTest`, `TradeBorrowTest`,
`ItemSortFilterTest`, `ItemTooltipTextTest`, `ItemWidgetCountTest`.

## 3. Journal-dialogue chunk (4 stage-3 screens; esm providers are stage-1)

Font/sound prerequisites (integrator, `GameFonts`/`MwFont`): MwFont-backed
`BookTypeset.Measurer` + `FontResolver` answering true for the default font
(`createStyle` throws `IllegalStateException` otherwise), `"Journalbook <font>"`
variants, glyph-advance measurer. Pagination fidelity is only as good as this
measurer (risk R1) — fake-measurer tests already pass headless.

| Screen | Constructor | Listener/provider the integrator implements | Must supply / call |
| --- | --- | --- | --- |
| `BookWindowScreen` | `(skin, background, divider, SoundHook)` or `(…, SoundHook, BookFormatter formatter, ImageProvider images, int pageWidth, int pageHeight)` | `Listener.onCloseRequest/onTake`; `SoundHook.play(id)`; `ImageProvider.drawableFor(src,w,h)` | `setListener`; `show(TypesetBook, title, takeShown)` or `showMarkup(title, markup, takeShown, shrinkTextAtLastTag)`; `setTakeButtonShow`, `setInventoryAllowed`. Integrator-side behind those params: REC_BOOK validation, take-by-ownership choice, `BookFormatter` instances (`BlockMeasurer`, `ImageResolver` with VFS bookart + 50×50 `img://`, `FaceResolver`) |
| `JournalWindowScreen` | `(skin, background, divider, SoundHook, boolean questList)` | `Listener.onCloseRequest`; `TopicResolver.topicIdFor(long interactiveId)` via `setTopicResolver` | `setListener`; `open(JournalBooks, JournalModel, journalEmpty)` (fast-forwards via `JournalModel.lastPageStart`), `pushBook/replaceBook/popBook`, `openTopic(topicId)`, `openQuest(name)`; lifecycle: `JournalModel.load()/unload()` around open/pop, stamped entries (day/month/dayOfMonth), `JournalBooks` construction (`WINDOWS_1251` choice, `guiFontSize` for Cyrillic 2-vs-3 index columns) |
| `DialogueWindowScreen` | `(skin, background, divider, TextColours colours, ServiceLabels labels, BookTypeset.Measurer measurer, BookTypeset.FontResolver fonts, String defaultFontName, PersuasionScreen persuasion)` | `Provider` (integrator's DialogueManager answers: availableTopics, topicFlag Specific/Exhausted, choices/isGoodbye/inChoice, derived — not base — disposition, referenceAvailable, merchant restock, playerGold, Translation topicKeyword/topicStandardForm, learned-keyword seeding) via `setProvider`; `Listener`: `onTopicActivated(topicId)`, `onChoiceActivated(choiceId)`, `onGoodbyeActivated`, `onCloseRequest`, `onServiceSelected(service)`, `onPersuasionAction(action)`, `onPaneClosed` | `setListener/setProvider`; `setSoundHook(BookWindowScreen.SoundHook)`, `setColorTopicsEnabled(bool)` (flag source integrator-side), `setDisposition`, `openConversation(actorName, services, …)`, `setChoices`, `setGoodbye`, `updateTopics()`, `updateDisposition()`; service routing: companion-share + refusal checks before opening service screens, `onTradeComplete` → `sBarterDialog5`, topic refresh after each reply (today open-time snapshot), restock on open; companion `PersuasionScreen` instance in ctor is the same instance pushed |
| `PersuasionScreen` | `(skin, background, divider)` or `(…, int fontSize)` (gui fontSize source is integrator settings) | `Listener.onPersuade(Action)`, `onCancel()` — reports the enum only; no rolls in-screen | `setListener`; `show(gold)` / `showDialog()`, `setGold`, `setGoldCaption`. Integrator: persuade rolls, disposition change, gold deduction for bribe tiers |

Gamepad handlers are not ported in `BookWindowScreen`/`JournalWindowScreen`
(disclosed in-file). `DialogueWindowScreen` is the one journal screen with a
plumbing constructor dependency (`TextColours`) — planned injection, ctor param
at `DialogueWindowScreen.java:278`.

## 4. Spell-services chunk (13 stage-3 screens; rules are stage-1)

Shared integrator obligations for every row: construct/push on station
activation (E-key altars) and dialogue service choices; bind each
`setBarterOffer` to `BarterRules.buyPrice` with correct mercantile/merchant
args; move gold (player deduct + merchant pool credit); insert generated
spell/enchantment/potion records before teaching/equipping. All 13 screens
have zero plumbing references by design — confirms/refusals go through the
integrator's message stack (§0), not screen-to-plumbing calls. Item pickers
(`ItemSelectionDialog`, §2) serve Enchanting/Repair/Recharge/Alchemy slots:
connect OnlyEnchantable/OnlyChargedSoulstones/OnlyRepairTools/
OnlyRechargable/OnlyIngredients/OnlyAlchemyTools(+type) filters and call the
`setItem/setSoulGem/setTool/setGem/setIngredient` setters below.

| Screen | Constructor | Listener/provider the integrator implements | Must supply / call |
| --- | --- | --- | --- |
| `EffectEditorWidget` (embedded, not a screen) | `(skin, background)` | `Listener`: `onEffectsChanged(List<EsmEffect>)`, `onSkillPickRequested(effectId)`, `onAttributePickRequested(effectId)`, `onAddRefused(tag)` | Integrator handles skill/attribute pickers (none in this chunk), then calls `addEffectWithSkill/addEffectWithAttribute/cancelEffectPick` — OpenMW opens the edit panel only after the pick |
| `EffectEditPanel` (modal, embedded) | `(skin, background)` | `Listener`: `onEffectConfirmed(EsmEffect)`, `onEffectDeleted()`, `onEffectCancelled()` | `SpellMakingRules.nextRange` drives cycling; edits apply on OK (OpenMW fires per-slider-move — live cost labels lag until confirm, disclosed deviation) |
| `SpellCreationScreen` | `(skin, background, divider)` | `Listener.onCloseRequest`, `onBuy(name, effects, price)` | `setListener`, `setBarterOffer(IntUnaryOperator)`; `open(knownSpells, magicEffects, gold, …)`, `setPlayerGold`. Integrator: insert generated spell record, teach it, move gold |
| `EnchantingScreen` | `(skin, background, divider)` | `Listener`: `onCloseRequest`, `onPickItemRequest`, `onPickSoulRequest`, `onBuyCreate(name, effects, castStyle, price)` | `setListener/setBarterOffer`; `open(npcMode, knownSpells, magicEffects, gold, …)`, `setItem(name, kind, weaponClass, points)`, `setSoulGem(name, soulValue)`, `setBatchInputs(projectilesMult, ownedCount)` (thrown-ammo batch, recomputed from rules), `setPlayerGold`, `setShowEnchantChance` (default shown — hide in self mode). Self-enchant roll is integrator's: `EnchantingRules.createSucceeds(chance, roll)`, gem consumed either way, item on success, NPC-mode stolen-item confiscation, success/failure messages+sounds |
| `AlchemyScreen` | `(skin, background, divider)` | `Listener`: `onCloseRequest`, `onIngredientPickRequest(slot)`, `onApparatusPickRequest(toolType)`, `onCreate(name, effects, brewCount, potionValue)` | `setListener`; `open(ingredientList, magicEffects, …)`, `setTool(toolType, quality)`. Integrator: roll `AlchemyRules.brewSucceeds` per potion, consume ingredients, then call `afterBrew(acceptedCount)` to purge emptied slots. Filter is free-text substring vs OpenMW combo (disclosed) |
| `SpellBuyingScreen` | `(skin, background, divider)` | `Listener.onCloseRequest`, `onBuySpell(spellId, price)` | `setListener/setBarterOffer`; `open(merchantSpells, magicEffects, gold)`, `setPlayerGold`; teach spell + gold move integrator-side |
| `MerchantRepairScreen` | `(skin, background, divider)` | `Listener.onCloseRequest`, `onRepairItem(itemId, price)` | `setListener/setBarterOffer`; `open(damagedItems, gold)`, `setPlayerGold`; apply health + gold integrator-side (caption keeps health/max parenthetical — disclosed extra, no tooltip layer yet) |
| `RepairScreen` | `(skin, background, divider)` | `Listener`: `onCloseRequest`, `onPickToolRequest`, `onRepairAttempt(itemId, RepairAttempt, toolUsesAfter)`; `CasterStats`: `strength/luck/armorerSkill/fatigueTerm/nextRoll0to99` via `setCasterStats` | `setListener`; `open(repairableItems)`, `setTool(name, uses, quality)`. Integrator: apply new health to the real item, spend tool use (screen already spent it locally per click) |
| `RechargeScreen` | `(skin, background, divider)` | `Listener`: `onCloseRequest`, `onPickGemRequest`, `onRechargeAttempt(itemId, RechargeAttempt)`; `CasterStats`: `enchantSkill/intelligence/luck/fatigueTerm/nextRoll0to99` via `setCasterStats` | `setListener`; `open(rechargeableItems)`, `setGem(name, soulValue, count)`. Integrator: spend the real gem / apply new charge (screen clears its local gem slot after any attempt) |
| `SoulGemScreen` | `(skin, background, divider)` | `Listener`: `onRechargeChosen`, `onEnchantChosen`, `onCloseRequest` (plain screen, deliberately no `MessageDialog` ref) | `setListener`; route REPA-tool → `RepairScreen`, filled gem → this prompt, from inventory use |
| `TrainingScreen` | `(skin, background, divider)` | `Listener`: `onCloseRequest`, `onTrainSelected(skillIndex, price)`, `onTrainingFinished` | `setListener/setBarterOffer`; `open(trainerOptions, gold)`, `setPlayerGold`, `setProgress(fraction)`, `finishTraining()`. Integrator: supply best-3 snapshots + offer, run the 2h `TimeAdvancer` calling `setProgress`, then `finishTraining()` — but pop the screen in `onTrainingFinished` handling (screen reopens options; OpenMW closes — critic minor deviation, §8) |
| `SpellListScreen` | `(skin, background, divider)` | `Listener`: `onSpellSelected(spellId)`, `onEnchantedItemSelected(itemId)`, `onSpellDeleteRequested(spellId)`, `onCloseRequest`; `SpellListProvider`: `spells()`, `items()`, `selectedSpellId()`, `selectedItemId()`, `activeEffects()`, `sourceDisplayName(id)`, `showEffectDuration()` (last three added this pass) via `setProvider` | `setListener`; `open()`. Delete flow is integrator-owned: inherent guard (race powers via `EsmRace.powers` + birthsign powers + ST_Power), confirmation prompt, `Spells.remove` + selection clear. Screen enables delete for any non-item row incl. powers |
| `ActiveEffectsStrip` (HUD widget) | `(skin)` | `Function<Integer,TextureRegion>` icon provider via `setIconProvider`; `Function<String,String>` unit text via `setUnitText` | `setSkillNames(String[])`, `setAttributeNames(String[])` (numeric fallback when unset), `update(activeEffects, byIndex, …)` per frame. Mount in `HudScreen` beside selected-spell box with its own feed — `SpellListScreen.onFrame` only delivers while it is the top modal. `descriptions()` map is the tooltip text until a tooltip layer exists; magnitude text falls back to MDT_POINTS until `EsmMagicEffect` gains a display-type field |

Known text/sound gaps across this chunk (message-stack pass replaces):
refusal/status strings are hardcoded English fallbacks where OpenMW uses
`messageBox #{gmst}` or sounds; `SpellBuyingScreen`/`MerchantRepairScreen`/
`TrainingScreen` captions omit the trailing `#{sgp}` gold suffix.
`SpellCreationScreen`/`EnchantingScreen` call `onEnter()` inside `open()` —
harmless double-call if the integrator also pushes (see §7).

## 5. Character-misc chunk (25 stage-3 main + `CountDialogTest`)

All `(skin, background, divider)` unless noted. `MessageBoxLayer(MessageQueue, Skin)`
is the exception (no background/divider). Zero `JvmMwApp` references in chunk;
every row below is integrator construction + listener seating.

| Screen | Constructor | Listener/provider the integrator implements | Must supply / call |
| --- | --- | --- | --- |
| `MessageBoxLayer` | `(MessageQueue queue, Skin skin)` | none (view over the queue) | Mount once on stage; route status messages through the single queue (§0); per-frame queue `onFrame` |
| `ConfirmationScreen` | standard triple | `Listener.onOk/onCancel` | `setListener`; standalone by instruction (no `MessageDialog` ref — stricter than plan's "over MessageDialog"; integrator may bridge, screen does not require it) |
| `WaitDialogScreen` | standard triple | `Listener`: `onWait(hours)`, `onWaitUntilHealed`, `onFinished`, `onInterrupted` | `setListener`; `show(dateTimeText)` — date line, `canRest` flags, until-healed hours, per-hour resolution, autosave hook, interrupt roll/spawn, level-up trigger are all integrator callbacks the screen only ticks around (`TimeAdvancer`). **No Cancel button** (critic PARTIAL, §8) |
| `JailScreen` | standard triple | `Listener.onFinished` | `setListener`; integrator: fade + `prisonmarker` teleport + rest after finish |
| `LevelUpScreen` | standard triple | `Listener.onOk(spentAttributes, appliedBases)` | `setListener`; `show(names, bases, multipliers)`. Class image (`LevelUpRules.levelupClassImage`) inputs are per-spec skill-increase counts tracked outside the screen — integrator computes/displays |
| `TravelScreen` | standard triple | `Listener.onTravel(Destination)`, `onCloseRequest` | `setListener`; `show(destinations, playerGold)` — prices/hours are integrator-computed `TravelRules` rows; execution (gold, hours, teleport + followers) integrator-side |
| `ChargenNameScreen` | standard triple | `Listener.onDone(name)`, `onBack` | `setListener`; `show(initialName)`; first TextField screen — needs UiStack key ownership (§0d) |
| `RaceDialogScreen` | standard triple | `Listener.onDone(raceId, female, headId, hairId)`, `onBack`; `PreviewCallback.onPreview(...)` via `setPreviewCallback` | `setListener`; `show(allRaces, bodies, raceId, female)`. 3D preview rebuild (race/gender/head/hair) is integrator work; detail prints raw skill indices — no skill-name map is passed in |
| `ClassChoiceScreen` | standard triple | `Listener`: `onGenerate/onPick/onCreate/onBack` | `setListener` |
| `PickClassScreen` | standard triple | `Listener.onDone(classId)`, `onBack` | `setListener`; `show(allClasses, attributeNames, skillNames)` |
| `CreateClassScreen` (+ nested `PickerScreen`) | standard triple; picker `(skin, background)` | `Listener.onShowPicker(UiScreen)`, `onBack`; `PickerListener.onPicked(index)`, `onCancel` via `setListener` on each picker | `setListener`; `show(attributeNames, skillNames)`; integrator pushes pickers from `onShowPicker` and answers `onPicked/onCancel` (Cancel button added this pass so `onCancel` is reachable) |
| `ClassQuestionScreen` | standard triple | `Listener`: `onAnswer(step, responseIndex)`, `onGenerated(classId)`, `onBack` | `setListener`; `showQuiz(steps)`, `showResult(classId, className, description)` |
| `BirthDialogScreen` | standard triple | `Listener.onDone(birthsignId)`, `onBack` | `setListener`; `show(signs, spellsById)` — needs integrator-owned `EsmBirthSign` parse (`EsmFile` BIRTHSIGN) populated |
| `ReviewScreen` | standard triple | `Listener`: `onJumpTo(Section)`, `onBegin`, `onBack` | `setListener`; `show(playerName, raceName, className, birthSignName, …)` over `StatsSheetModel.build` lines; `canExit=false` per review.hpp (needs UiStack veto, §0c) |
| `MapScreen` | standard triple | `Listener.onEditMarker(Marker)`, `onCloseRequest` | `setListener`; `show(cellMarkers, worldMode)`; map imagery/fog/visited labels/door+detection markers have no render target yet — integrator supplies `LocalMapView` captions |
| `LocalMapView` | `(skin)` only | none | Shared actor: also mount as HUD minimap; `show(...)` redraws (label-leak fixed this pass) |
| `EditNoteScreen` | standard triple | `Listener`: `onOk(marker, newNote)`, `onDelete(marker)`, `onCancel` | `setListener` |
| `QuickKeysScreen` | standard triple | `Listener`: `onAssignItemRequest(slot)`, `onAssignMagicRequest(slot)`, `onUnassign(slot)`, `onCloseRequest` | `setListener`; `show(QuickKeys)` (11 slots: 0-9 + H); integrator: keys 1-0 executing `QuickKeys` descriptors, item picker wiring |
| `MagicSelectionScreen` | standard triple | `Listener.onPicked(SpellOption)`, `onCancel` | `setListener` |
| `SaveGameScreen` | standard triple | `Provider`: `slots()`, `save(slotId, saveName)`, `delete(slotId)` via `setProvider` (delete-confirm already embedded via `ConfirmationScreen`); `Listener.onLoad(Slot)`, `onCloseRequest` | `setListener/setProvider`; real persistence does not exist — integrator builds the store (also backs autosave) |
| `SettingsScreen` | standard triple | `Provider`: `entries(Tab)`, `apply(settingId, value)` via `setProvider`; `Listener.onOk/onCancel` | `setListener/setProvider`; settings store is integrator-owned (new config; first slice may wrap `debug/DebugVars` knobs, plan §9). Also the source for `guiFontSize`/`colorTopicsEnabled` consumed by journal/char screens |
| `MainMenuScreen` | standard triple | `Listener`: `onNewGame/onLoad/onOptions/onCredits/onExit` | `setListener`; boot gate: show before world load (BIK background SKIPPED) |
| `LoadingScreen` | standard triple | none | Show on `isLoading()` gate with `pumpLoad` progress; static `clampFraction` helper |
| `ConsoleScreen` | standard triple | none (no `setListener`) | `setCommandNames(List<String>)`, `show()`; execution is `EngineConsole.run` + `ConsoleText.complete/Finder` — MWScript registry is integrator's; char-invented `EngineConsole` commands are HELD pending owner approval (plan §2) |
| `DebugWindowScreen` | standard triple | `LogProvider.logLines()`, `ProfilerProvider.profilerRows()` via `setLogProvider/setProfilerProvider` | No log-capture hook exists — integrator supplies both; Lua tab omitted (SKIPPED) |

Chargen sequence (integrator replaces the census-spawn seed): name →
race → class choice → pick/create/questions → birth → review, then
apply-to-player + avatar rebuild. StatsWatcher feed per frame; route
`CharacterScreen` through `StatsSheetModel` (§6). No UI sounds anywhere in
this chunk — sound hook is integrator work (§0).

## 6. Old-screen retirements (last step per replacement, plan R9)

Keep each old screen alive until its replacement is wired and clickable;
retire in the same `JvmMwApp` edit that switches construction. Current
`JvmMwApp` uses (grep-verified): imports `:53-60`, fields `:147-181`,
construction `:3854-3994` (`new LootScreen/CharacterScreen/InventoryScreen/
DialogueScreen/JournalScreen/BookScreen/BarterScreen(skin, panel, divider)`).

| Old screen (still wired in `JvmMwApp`) | Replacement | Retirement condition / notes |
| --- | --- | --- |
| `InventoryScreen` (+ `InventoryScreen.Row`, `inventoryRows()` `:3099`) | `InventoryWindow` (§2) | Retire after window + container push/together + Tab wiring; spell-chunk repair/gem routing moves to its listener; canonical `CountDialog` replaces split invocation; pin button via `PinState` (plumbing) |
| `LootScreen` | `ContainerWindow` | Retire after `setTreatNextOpenAsLoot` + partial `ContainerOpen` take/put-back land; corpse/dispose path included |
| `JournalScreen` | `JournalWindowScreen` | Retire after J-key wiring + stamped journal sink + `JournalModel.load/unload` lifecycle |
| `DialogueScreen` | `DialogueWindowScreen` + `PersuasionScreen` | Retire after service routing past refusal checks, derived disposition, restock-on-open, topic refresh per reply; do not add spell service entries to the old screen (superseded) |
| `BookScreen` | `BookWindowScreen` | Retire after world book activation + Take→inventory; interim Take-button edit to old screen is wasted work (superseded) |
| `CharacterScreen` | routed through `StatsSheetModel` (keep or replace) | C-key sheet fed by `StatsSheetModel.build`; optional `StatRow` actors with state colours, keep `sheetLines` fallback (`:3338,3547` call sites) |
| `BarterScreen` | **keep** — rewire internals | Replace `buyPile/sellPile` maps + handlers with `TradeBorrow` + `ItemSortFilter`; `BarterRules.sellableStock` worn fix in existing rules class |
| `HudScreen` | **keep** — mount new widgets | Mount `ActiveEffectsStrip` (own per-frame feed), `LocalMapView` minimap; optional `DynamicStatBar` rebuild (plumbing) |

Merged-away names to never construct: `CountDialogScreen`,
`InteractiveMessageBoxScreen` (absent from disk, confirmed by critic).

## 7. Compile-risk notes (stage-1/phase-2 symbols that may not exist or match)

Central compile of all 97 files + 41 tests has **not** been run by any chunk
or the critic — it is the stage-4 gate. Known risk points, in order:

1. **No whole-tree compile evidence.** Spell chunk: `javac --release 21` subset
   compile of its 13 files only, exit 0 (after fixing invalid `@Override`
   pref-size methods and FOR-loop captures). Journal chunk: one signature-grep
   fix (`BookTextParser.lowerAscii` package-private → local copy) — never
   compiled. Char chunk: 5 targeted fixes (RaceDialog prev-cycle, LocalMapView
   label leak, SettingsScreen slider rebuild, SaveGameScreen delete-confirm,
   CreateClassScreen picker Cancel), each verified by signature grep against
   landed stage-1/phase-2 APIs — never compiled. Plumbing/inventory: result
   bodies unavailable, compile state unknown (see §9). Expect first-central-compile
   errors in exactly these seams; budget a fix pass, do not preemptively edit chunk files.
2. **`UiStack`/`UiScreen` merged hooks may not exist yet** (`containsMode`,
   `removeMode`, pop-veto, `onFrame(dt)`, top drag/tooltip layer, focus
   save/restore, TextField key ownership — plan §2.3/§9). Screens compile
   against `canExit()`/frame state they expose, but the veto is inert until
   the base class + stack honor it. Verify signatures in `UiScreen.java`/
   `UiStack.java` before seating listeners that assume Esc-refusal.
3. **`MessageQueue` internals unverified body-deep** (critic): `pressButton`
   immediate/deferred transfer, eviction, scheduled drain were existence-checked
   only. `MessageDialog`'s PASS verdict depends on the queue semantics claimed
   by stage-1/plan. Read `MessageQueue.java` bodies before wiring interactive
   buttons; same for `createInteractiveMessageBox` consumption order.
4. **Integrator-owned parses/fields the screens consume as parameters:**
   `EsmBirthSign` record + `EsmFile` BIRTHSIGN map (plan §9 reserves the filename
   to the integrator; `BirthDialogScreen` verified field names against it);
   `EsmRace` RADT bases/bonuses/display/playable + `skillBonuses[i][0]` (race
   detail prints indices — no name map passed); `EsmClass` display text;
   `EsmObject` AADT apparatus type/quality, icon/soul/scroll/container flags;
   `EsmMagicEffect` MDT display-type (absent → `ActiveEffectsStrip` fallback);
   `JournalEntry` stamp fields (absent → `JournalModel` records built integrator-side);
   `ItemInstance` per-instance soul (absent → rules take values as parameters).
   If any of these landed differently in phase 2, the chunk files' snapshot/record
   params are the mismatch surface.
5. **Font measurer contract.** `BookTypeset.createStyle` throws if the
   `FontResolver` lacks a font — a null/empty resolver compiles but crashes at
   first typeset. `BookTypeset.Measurer`/`FontResolver`, `BookFormatter`
   `BlockMeasurer`/`ImageResolver`/`FaceResolver`, `BookWindowScreen.ImageProvider`
   are all integrator implementations; none exist in disk form to compile against
   beyond the interfaces themselves.
6. **Provider interfaces with no backing store:** `SaveGameScreen.Provider`
   (no persistence), `SettingsScreen.Provider` (no settings store),
   `DebugWindowScreen` log/profiler providers (no log-capture hook),
   `DialogueWindowScreen.Provider` (no `DialogueManager` surface: learned topics,
   topic flags, choice state, restock). These compile as interfaces; wiring them
   to stubs that return empty lists will make screens open but inert — expected
   for first slice, track as shells, not done.
7. **Double `onEnter()` call.** `SpellCreationScreen`/`EnchantingScreen` call
   `onEnter()` inside `open()`; if the integrator also calls it on push, hooks
   fire twice. Check for idempotence or remove one call site during wiring.
8. **`TextColours` constructor capture.** `DialogueWindowScreen` takes
   `TextColours` + `ServiceLabels` + measurer/resolver/default-font +
   `PersuasionScreen` in one 9-arg ctor — passing null for any (esp. colours or
   persuasion) will NPE on open, not at construction. `loadColours(null)` is the
   safe colours source; there is no safe-null for persuasion.
9. **Two `SoundHook` types.** `BookWindowScreen.SoundHook` (`play(String)`) and
   `DragAndDrop.SoundHook` (`playUp/playDown`) are unrelated interfaces with the
   same simple name — import/qualify carefully in `JvmMwApp`; a single lambda
   cannot satisfy both.
10. **Hardcoded GMST constants** in stage-1 rules behind the screens
    (`SpellMakingRules`, `EnchantingRules`, `RepairRules`, `TrainingRules`,
    `TravelRules`, `FADE_TIME`): correct under vanilla values, divergent under
    GMST mods (plan R3). No compile risk, correctness risk only — stage-1
    integrator doc §0 lists corrected constants to apply before judging prices.

## 8. Critic findings carried forward (verify-only pass; nothing was fixed)

- **WaitDialogScreen PARTIAL:** no Cancel button (OpenMW `CancelButton`;
  Java has Wait/UntilHealed only — Esc pop covers keyboard users). Stage-4:
  add the button or explicitly accept Esc-only close. Rest/sleep semantics
  (canRest refusals, autosave/fade/interrupt, per-hour rest+death, calendar)
  are integrator-deferred and disclosed in-file.
- **TrainingScreen PASS-minor:** unaffordable rows not visually disabled
  (click still no-ops silently); `finishTraining` reopens options vs OpenMW
  closes the window — integrator pops in `onTrainingFinished` (§4).
- **MessageDialog PASS-core + extension:** modal single-OK `showMessage` has
  no OpenMW counterpart (timed non-interactive box upstream is
  `createMessageBox`); keep as plan §2.3 merged-hook adaptation, don't cite
  as OpenMW behaviour. One-line vs stacked layout uses a pref-width ≤400
  approximation of OpenMW's branch.
- **Cross-chunk PASS with one planned exception:** spell chunk has zero
  plumbing references (incl. comments); char chunk's sole hit is
  `MessageBoxLayer`→`MessageQueue` (plan-canonical). `ConfirmationScreen`
  shipped standalone (0 `MessageDialog` refs) — stricter than plan.
- **CountDialog PASS** (`countdialog.cpp:35-97`): width formula
  `max(text+160,320)` replaced by pack (disclosed).
- **PersuasionScreen / BookWindowScreen PASS** spot-reads vs
  `dialogue.cpp:97-170` / `bookwindow.cpp:119-223` `@ f4bec41` (gamepad and
  key-focus swap dropped/disclosed).
- Remaining 91 screens were not spot-read (brief required 6): existence,
  ownership, and citation presence only. Per-function fidelity for
  plumbing/inventory beyond `MessageDialog`/`CountDialog` is unverified (§9).

## 9. Unresolved evidence gaps

- **Prior results 1 (plumbing) and 2 (inventory) unreadable** via the handoff
  ("result belongs to another parent Run or Workflow"). Their claimed fixes,
  file-by-file evidence, and any compile they ran could not be audited.
  Mitigation used here: ctor/listener/setter signatures read directly from
  landed files (§§1-2), file lists + integrator tasks from
  `mwgui_batch_plan.md` §§4-5,9, existence/cross-refs from the critic pass.
  Effect on conclusions: §§1-2 signatures are disk-verified; chunk-internal
  fidelity claims (which OpenMW bodies were matched, which tests pass) for
  plumbing/inventory rest on the batch plan and critic spot-reads only.
- **Central compile remains the gate** (§7.1): no chunk ran Gradle; only the
  spell 13-file `javac` subset is compile-verified.
- **`MessageQueue` body semantics** (§7.3) and the other 91 un-spot-read
  screens (§8) are named gaps, not passes.
- Journal/char/spell rows above rest on their full prior-result evidence
  (read via handoff parts for results 3, 4, 5, 6) plus the signature sweep
  used for §§1-2; where a prior summarized a `Provider` in prose
  (`DialogueWindowScreen.Provider`), this file carries the prose list, not
  invented signatures.
