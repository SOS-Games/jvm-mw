# wire_spelltriggers — spell-service trigger wiring audit (stage-4 integrator spec)

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
All OpenMW citations are `<file>:<start>-<end> @ f4bec41`.
Java root: `jvm-mw/core/src/main/java/io/github/jvmmw` (paths below are
relative to it unless stated).

Implementation status (Dec 2026, spell-service pass): T1/T2 seated —
all thirteen screens constructed in `JvmMwApp.buildUi`, dialogue
services route Any-then-specific into buying/travel/spellmaking/
enchanting/training/merchant-repair/companion-share, NPC+CREA
transport parsed. T3/T4 seated — inventory use dispatches through
`ServiceTriggers.classifyUse` (combat guards message via GMST keys),
applies land on pooled ItemInstance state and GeneratedRecords.
T5 restock and T6 station activation remain open (see
`../missing-items.md`). Prior batch context:
`mwgui_batch_plan.md` §7/§9 (spell chunk + integrator tasks spell-1..10)
and `stage3_wiring_needs.md` §4 (13 landed spell screens, unwired).

Scope (this area only): how every spell-service screen is *opened* —
dialogue service topics, inventory item-use routing, station/activator
activation — plus the `MWMechanics` entry points those triggers call.
Screen internals were audited in `mwgui_spell_services.md` and are not
re-inventoried here; a screen counts PARTIAL below when its stage-1/3
logic exists but its trigger is unwired.

Status bar (strict): PORTED only when behaviour incl. side effects
(message/sound/gold/teach/consume) matches. `PARTIAL` = Java logic
exists, trigger or side effect missing. `MISSING` = no Java counterpart.

## 0. Java state in one paragraph

Live today: the *old* `DialogueScreen` + `BarterScreen` pair.
`JvmMwApp.openDialogue` (`JvmMwApp.java:3000-3028`) appends one literal
`"Barter"` label when `(npc.services & BARTER_SERVICES=0x27FF) != 0`
(`JvmMwApp.java:169-172,3011-3014`); `onTopic` routes that index to
`openBarter()` (`JvmMwApp.java:4140-4144,2621-2643`). No other service
label exists in the live path. Inventory clicks route through
`InventoryWindow.Listener.onUseEquip/onDragItem`
(`JvmMwApp.java:4081-4117`) → `useEquipOne` (`JvmMwApp.java:3165-3185`)
→ book read / equip / `useFromInventory` (`JvmMwApp.java:3361-3405`,
potion + ingredient only; every other kind is consumed then re-added,
a net no-op). The 13 stage-3 spell screens and the stage-1 rules
(`SpellMakingRules`, `EnchantingRules`, `AlchemyRules`, `RepairRules`,
`RechargeRules`, `TrainingRules`) exist but are constructed and called
nowhere in `JvmMwApp` (grep: zero references). The stage-3
`DialogueWindowScreen` already implements the service pane
(`updateTopicsPane` `ui/DialogueWindowScreen.java:574-629`,
`onSelectListItem` `:506-533`, `Service` enum `:61-69`,
`ActorServices` `:180`, bit constants `:183-188`) and reports choices
via `Listener.onServiceSelected(Service)` (`:141-142`) — refusal
checks are explicitly integrator-side (`:505`). That seam is the
wiring target; the old `DialogueScreen` stays until it is switched.

## 1. Mechanical inventory (OpenMW functions, trigger scope)

Dialogue service routing (`mwdialogue` + `mwgui/dialogue.cpp`):

- `DialogueManager::checkServiceRefused` — `mwdialogue/dialoguemanagerimp.cpp:595-623`
- `Filter::Filter` (choice ctor) — `mwdialogue/filter.cpp:714-719`
- `Filter::list` (inverted-disposition service scan) — `mwdialogue/filter.cpp:737-780`
- `DialogueWindow::onSelectListItem` — `mwgui/dialogue.cpp:411-469`
- `DialogueWindow::updateTopicsPane` — `mwgui/dialogue.cpp:574-647`
- `DialogueWindow::setPtr` — `mwgui/dialogue.cpp:471-523`
- `DialogueWindow::restock` — `mwgui/dialogue.cpp:525-541`
- `DialogueWindow::onTradeComplete` — `mwgui/dialogue.cpp:360-364`
- `Npc::getServices` — `mwclass/npc.cpp:1173-1182`
- `Creature::getServices` — `mwclass/creature.cpp:610-613`

WindowManager dispatch (`mwgui/windowmanagerimp.cpp`, `mwgui/mode.hpp:6-49`):

- `WindowManager::pushGuiMode(mode)` — `windowmanagerimp.cpp:1383-1386`
- `WindowManager::pushGuiMode(mode,arg)` — `windowmanagerimp.cpp:1388-1391`
- `WindowManager::pushGuiMode(mode,arg,force)` — `windowmanagerimp.cpp:1398-1454`
- `WindowManager::forceLootMode` — `windowmanagerimp.cpp:1393-1396`
- `WindowManager::initUI` (GuiModeState registrations) — `windowmanagerimp.cpp:312-519` (service rows: 323-324 Recharge, 360 Barter, 377 SpellBuying, 381 Travel, 428 Alchemy, 446 SpellCreation, 450 Enchanting, 454 Training, 458 MerchantRepair, 462 Repair, 465 SoulgemDialog, 470 Companion)
- `WindowManager::showSoulgemDialog` — `windowmanagerimp.cpp:1848-1852`

Inventory item-use routing (`mwgui/inventorywindow.cpp` → `mwclass::*::use` → `mwworld::Action*`):

- `InventoryWindow::onItemSelectedFromSourceModel` — `inventorywindow.cpp:286-381`
- `InventoryWindow::useItem` — `inventorywindow.cpp:610-692`
- `Apparatus::use` → `ActionAlchemy` — `mwclass/apparatus.cpp:111-114`; `mwworld/actionalchemy.cpp:16-28`
- `Repair::use` → `ActionRepair` — `mwclass/repair.cpp:136-139`; `mwworld/actionrepair.cpp:15-27`
- `Miscellaneous::use` → `ActionSoulgem` — `mwclass/misc.cpp:233-239`
- `Miscellaneous::isSoulGem` — `mwclass/misc.cpp:260-263`
- `ActionSoulgem::executeImp` — `mwworld/actionsoulgem.cpp:21-49`
- `SoulgemDialog::show` — `mwgui/soulgemdialog.cpp:11-19`
- `SoulgemDialog::onButtonPressed` — `mwgui/soulgemdialog.cpp:21-31`
- `Ingredient::use` → `ActionEat` — `mwclass/ingredient.cpp:72-81`
- `Potion::use` → `ActionApply` — `mwclass/potion.cpp:123-132`
- `Weapon::use` → `ActionEquip` — `mwclass/weapon.cpp:309-316`
- `Armor::use` → `ActionEquip` — `mwclass/armor.cpp:400-407`
- `Clothing::use` → `ActionEquip` — `mwclass/clothing.cpp:231-238`
- `Book::use` → `ActionRead` — `mwclass/book.cpp:155-158`

Station / activator activation (`mwclass`):

- `Activator::activate` — `mwclass/activator.cpp:116-131`
- `Apparatus::activate` (`defaultItemActivate`) — `mwclass/apparatus.cpp:49-52`

Service-window open paths (`mwgui`, `setPtr`/`onOpen`):

- `AlchemyWindow::onOpen` — `mwgui/alchemywindow.cpp:275-312`
- `EnchantingDialog::setPtr` — `mwgui/enchantingdialog.cpp:149-184`
- `SpellBuyingWindow::setPtr(actor)` — `mwgui/spellbuyingwindow.cpp:98-101`
- `SpellBuyingWindow::setPtr(actor,offset)` — `mwgui/spellbuyingwindow.cpp:103-167`
- `SpellBuyingWindow::playerHasSpell` — `mwgui/spellbuyingwindow.cpp:169-173`
- `SpellBuyingWindow::onSpellButtonClick` — `mwgui/spellbuyingwindow.cpp:175-198`
- `MerchantRepair::setPtr` — `mwgui/merchantrepair.cpp:40-130`
- `Repair::onOpen` — `mwgui/repair.cpp:48-59`; `Repair::setPtr` — `mwgui/repair.cpp:61-75`
- `Recharge::onOpen` — `mwgui/recharge.cpp:48-59`; `Recharge::setPtr` — `mwgui/recharge.cpp:61-71`
- `TrainingWindow::setPtr` — `mwgui/trainingwindow.cpp:61-151`
- `SpellCreationDialog::setPtr` — `mwgui/spellcreationdialog.cpp:605-618`
- `TradeWindow::setPtr` — `mwgui/tradewindow.cpp:199-234`

Mechanics entry points (`mwmechanics`):

- `Alchemy::create` — `mwmechanics/alchemy.cpp:543-569`
- `Alchemy::createSingle` — `mwmechanics/alchemy.cpp:571-593`
- `Alchemy::getReadyStatus` — `mwmechanics/alchemy.cpp:526-541`
- `Alchemy::setAlchemist` (auto-best apparatus) — `mwmechanics/alchemy.cpp:378-417`
- `Enchanting::create` — `mwmechanics/enchanting.cpp:64-117`
- `Enchanting::nextCastStyle` — `mwmechanics/enchanting.cpp:119-186`
- `Enchanting::getEnchantPrice(int)` — `mwmechanics/enchanting.cpp:285-305`
- `Enchanting::getGemCharge` — `mwmechanics/enchanting.cpp:307-319`
- `Enchanting::getMaxEnchantValue` — `mwmechanics/enchanting.cpp:321-330`
- `Enchanting::getEnchantChance` — `mwmechanics/enchanting.cpp:353-371`
- `Enchanting::payForEnchantment` — `mwmechanics/enchanting.cpp:405-416`
- `Repair::repair` — `mwmechanics/repair.cpp:20-113`
- `rechargeItem(item,gem)` — `mwmechanics/recharge.cpp:39-108`
- `rechargeItem(item,maxCharge,duration)` (passive tick) — `mwmechanics/recharge.cpp:23-37`
- `isPlayerInCombat` — `mwmechanics/actorutil.cpp:21-24`

Enum/constant anchors (not functions): `ServiceType`
(`mwbase/dialoguemanager.hpp:81-91`: Any=-1, Barter=1, Repair=2,
Spells=3, Training=4, Travel=5, Spellmaking=6, Enchanting=7);
`ESM::NPC::Services` bits (`components/esm3/loadnpc.hpp:35-61`:
AllItems=0x27FF, Spells=0x800, Training=0x4000, Spellmaking=0x8000,
Enchanting=0x10000, Repair=0x20000); `GuiMode` (`mwgui/mode.hpp:6-49`);
`Function_Choice` SCVR byte 50 (`components/esm3/dialoguecondition.hpp:70`,
consumed at `mwdialogue/filter.cpp:373-375`, auto-fail at `:268`).

## 2. Status table (64 functions: 1 PORTED / 43 PARTIAL / 18 MISSING / 2 SKIPPED)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `DialogueManager::checkServiceRefused` | dialoguemanagerimp.cpp:595-623 | — (only a comment at ui/DialogueWindowScreen.java:505) | MISSING: no "Service Refusal" dial scan, no Any+specific double check, no sServiceRefusal response/script side effects |
| `Filter::Filter` (choice) | filter.cpp:714-719 | esm/DialogueSelect.java:16-50 (Snapshot, no choice field) | MISSING: Snapshot has no service-choice value; `evaluate` has no case 50 (Function_Choice returns null=pass) |
| `Filter::list` inverted | filter.cpp:737-780 | esm/DialogueSelect.java:91-93 (disposition as hard reject) | MISSING: refusal needs disposition-*inverted* listing (candidates failing disposition, first wins); Java implements the opposite polarity only |
| `DialogueWindow::onSelectListItem` | dialogue.cpp:411-469 | ui/DialogueWindowScreen.java:506-533 | PARTIAL: label→Service mapping ported, reports via listener; OpenMW's Any-then-specific refusal gate + pushGuiMode side effects absent; live path still old DialogueScreen |
| `DialogueWindow::updateTopicsPane` | dialogue.cpp:574-647 | ui/DialogueWindowScreen.java:574-629 | PARTIAL: bit order/labels mirror OpenMW; `ActorServices` source unwired (creature services + transport missing, §3), live dialogue is the old screen |
| `DialogueWindow::setPtr` | dialogue.cpp:471-523 | JvmMwApp.java:3000-3028 (old screen) | PARTIAL: greeting/topic snapshot exists once at open; no per-reply topic refresh, no restock call, no companion-direct fallback |
| `DialogueWindow::restock` | dialogue.cpp:525-541 | JvmMwApp.java:2628-2635 (seed-once) | MISSING: merchant gold seeded once, never restocked by timestamp; `DialogueWindowScreen.Provider.restock()` hook is a default no-op |
| `DialogueWindow::onTradeComplete` | dialogue.cpp:360-364 | — | MISSING: no sBarterDialog5 history line after a completed trade in either dialogue path |
| `Npc::getServices` | npc.cpp:1173-1182 | EsmFile.java:1353-1368 (AIDT parse); EsmClass.java:26-27 (CLDT parse) | PARTIAL: both bitfields parsed, but autocalc→class-services fallback never applied; JvmMwApp.java:3011 reads npc.services directly |
| `Creature::getServices` | creature.cpp:610-613 | — | MISSING: EsmCreature has no services field; CREA AIDT parse skips the services word (EsmFile.java:982-993) |
| `pushGuiMode(mode)` / `(mode,arg)` | windowmanagerimp.cpp:1383-1391 | ui/UiStack.java push (JvmMwApp.java:2641 pattern) | PARTIAL: stack push exists; no mode dedup/move-to-front, no setPtr fan-out (per batch-plan UiStack correction) |
| `pushGuiMode(mode,arg,force)` | windowmanagerimp.cpp:1398-1454 | ui/UiStack.java | PARTIAL: same gaps + no Lua uiModeChanged, no focus save/restore; spell modes never pushed at all |
| `forceLootMode` | windowmanagerimp.cpp:1393-1396 | — | SKIPPED: container-loot mode forcing belongs to the container area, not spell-service triggers |
| `initUI` mode registrations | windowmanagerimp.cpp:323-470 | — (13 screens constructed nowhere) | MISSING as wiring: GuiMode→window table has no Java counterpart; screens exist unwired |
| `showSoulgemDialog` | windowmanagerimp.cpp:1848-1852 | ui/SoulGemScreen.java (unwired) | MISSING: no caller; SoulGemScreen.onRechargeChosen/onEnchantChosen (SoulGemScreen.java:23-29) never seated |
| `InventoryWindow::onItemSelectedFromSourceModel` | inventorywindow.cpp:286-381 | JvmMwApp.java:4081-4117 | PARTIAL: count-loop over useEquipOne only; no shift/ctrl/count-dialog/trading branches, no Bound/sell refusal (sBarterDialog9/4), no attack-draw guard |
| `InventoryWindow::useItem` | inventorywindow.cpp:610-692 | JvmMwApp.java:3165-3185,3361-3405 | PARTIAL: book/equip/potion/ingredient branches live; REPA/APPA/soul-gem branches fall through to consume+re-add no-op; no script OnPCEquip locals, no drag-drop finish/update distinction |
| `Apparatus::use` | apparatus.cpp:111-114 | — (esm/UseRules.java:12-22 has no APPA check) | MISSING: record kind exists (EsmObject.java:126 APPA takeable) but no use branch opens alchemy |
| `ActionAlchemy::executeImp` | actionalchemy.cpp:16-28 | — | MISSING: player-only + !inCombat guard (sInventoryMessage3) + push GM_Alchemy all absent |
| `Repair::use` | repair.cpp:136-139 | — | MISSING: no REPA use branch (EsmObject.toolQuality/toolUses parsed at EsmObject.java:94-96, unused for opening) |
| `ActionRepair::executeImp` | actionrepair.cpp:15-27 | — | MISSING: !inCombat guard (sInventoryMessage2) + push GM_Repair(tool) absent |
| `Miscellaneous::use` | misc.cpp:233-239 | — | MISSING: soul-gem use falls through to no-op; non-gem MISC correctly no-ops in OpenMW too |
| `Miscellaneous::isSoulGem` | misc.cpp:260-263 | — (only integrator boolean FilterInputs.chargedSoulstone, esm/ItemSortFilter.java:57) | MISSING: no `misc_soulgem` prefix predicate on EsmObject.id anywhere in Java |
| `ActionSoulgem::executeImp` | actionsoulgem.cpp:21-49 | — | MISSING: !inCombat guard (sInventoryMessage5), empty-soul sNotifyMessage32, creature-found check all absent |
| `SoulgemDialog::show` | soulgemdialog.cpp:11-19 | ui/SoulGemScreen.java:21-29 | PARTIAL: two-choice prompt ported as plain screen; OpenMW uses interactive message box (sDoYouWantTo) over MessageBoxManager |
| `SoulgemDialog::onButtonPressed` | soulgemdialog.cpp:21-31 | ui/SoulGemScreen.java:23-29 | PARTIAL: callbacks exist, unwired; button 0→GM_Recharge(gem), else→GM_Enchanting(gem) never executed |
| `Ingredient::use` | ingredient.cpp:72-81 | JvmMwApp.java:3375-3398 | PARTIAL: slot-0-only roll + eat-training match; missing "Swallow" sound + NullAction when slot 0 empty is matched only for effects[0]>=0 |
| `Potion::use` | potion.cpp:123-132 | JvmMwApp.java:3366-3374 | PARTIAL: effect application matches; missing "Drink" sound |
| `Weapon::use` | weapon.cpp:309-316 | JvmMwApp.java:3174-3183,3337-3344 | PARTIAL: equip + broken-guard (playerItemBroken:3328-3335) match; missing equip sound + script locals |
| `Armor::use` | armor.cpp:400-407 | JvmMwApp.java:3174-3183 | PARTIAL: as Weapon::use |
| `Clothing::use` | clothing.cpp:231-238 | JvmMwApp.java:3174-3183 | PARTIAL: as Weapon::use |
| `Book::use` | book.cpp:155-158 | JvmMwApp.java:3170-3173,3407-3415 | PARTIAL: read path live via old BookScreen; PCSkipEquip script side effect absent |
| `Activator::activate` | activator.cpp:116-131 | render/CellSceneBuilder.java:991-1019 (no activator branch) | MISSING: E-pick knows door/container/item/actor only; scripted station altars (NullAction+script in OpenMW) have no Java activation path |
| `Apparatus::activate` | apparatus.cpp:49-52 | render/ItemTake (via EsmObject.java:126) | PARTIAL: world apparatus is takeable/pickup, matching defaultItemActivate; correct that it does NOT open alchemy from the world |
| `AlchemyWindow::onOpen` | alchemywindow.cpp:275-312 | ui/AlchemyScreen.java:194 (open) | PARTIAL: screen + OnlyIngredients filter ported; never opened; auto-best-apparatus seeding (setAlchemist) not supplied |
| `EnchantingDialog::setPtr` | enchantingdialog.cpp:149-184 | ui/EnchantingScreen.java:230,300 | PARTIAL: actor-vs-gem mode split encoded (open(npcMode,…)+setSoulGem); throws on invalid arg in OpenMW, Java silently accepts |
| `SpellBuyingWindow::setPtr(actor)` | spellbuyingwindow.cpp:98-101 | ui/SpellBuyingScreen.java:101 | PARTIAL: unwired delegate |
| `SpellBuyingWindow::setPtr(actor,offset)` | spellbuyingwindow.cpp:103-167 | ui/SpellBuyingScreen.java:101 | PARTIAL: ST_Spell-only/race-power/known exclusions are integrator-supplied list filtering, not yet computed anywhere |
| `SpellBuyingWindow::playerHasSpell` | spellbuyingwindow.cpp:169-173 | actor/Spells.java:41-43 | PORTED*: semantic match (batch-plan sole spell PORTED, caveated: no SpellList base layer, player seeds hardcoded JvmMwApp.java:242-243) |
| `SpellBuyingWindow::onSpellButtonClick` | spellbuyingwindow.cpp:175-198 | ui/SpellBuyingScreen.java:36 (onBuySpell callback) | PARTIAL: callback exists unwired; teach+gold+pool+refresh+sound side effects (§5) not implemented |
| `MerchantRepair::setPtr` | merchantrepair.cpp:40-130 | ui/MerchantRepairScreen.java:99 | PARTIAL: damaged-list open ported; price via integrator BarterRules.buyPrice(fRepairMult base) not yet bound |
| `Repair::onOpen` | repair.cpp:48-59 | ui/RepairScreen.java:128 | PARTIAL: OnlyRepairable filter (esm/ItemSortFilter.java:315-320) exists; screen unwired, CasterStats source integrator-side |
| `Repair::setPtr` | repair.cpp:61-75 | ui/RepairScreen.java:140 | PARTIAL: setTool ported; "Item Repair Up" sound absent (no UI sound hook seated) |
| `Recharge::onOpen` | recharge.cpp:48-59 | ui/RechargeScreen.java:124 | PARTIAL: unwired |
| `Recharge::setPtr` | recharge.cpp:61-71 | ui/RechargeScreen.java:136 | PARTIAL: setGem ported; throws on invalid arg in OpenMW only |
| `TrainingWindow::setPtr` | trainingwindow.cpp:61-151 | ui/TrainingScreen.java:117 + esm/TrainingRules.java:40,76 | PARTIAL: best-3/base-price rules exist; snapshot computation (trainer values, iTrainingMod, barter offer) integrator-side, unwired |
| `SpellCreationDialog::setPtr` | spellcreationdialog.cpp:605-618 | ui/SpellCreationScreen.java:163 | PARTIAL: open() ported; gold label + actor binding integrator-side |
| `TradeWindow::setPtr` | tradewindow.cpp:199-234 | JvmMwApp.java:2621-2643 (old BarterScreen) | PARTIAL: barter is the one live service, but on the legacy screen/model (buyPile/sellPile maps), not TradeWindow/TradeBorrow semantics |
| `Alchemy::getReadyStatus` | alchemy.cpp:526-541 | esm/AlchemyRules.java:332 | PARTIAL: pure ready-status ported; window messages (sNotifyMessage37/45/6a/8) integrator-side via message stack |
| `Alchemy::setAlchemist` | alchemy.cpp:378-417 | ui/AlchemyScreen.java:240 (manual setTool) | PARTIAL: OpenMW auto-picks best-quality apparatus per type on open; Java screen takes manual tools — integrator must auto-select |
| `Alchemy::create` | alchemy.cpp:543-569 | esm/AlchemyRules.java:280,332,378 | PARTIAL: computeBrew/brewSucceeds ported; no apply step (consume ingredients, insert potion record, add to inventory, purge slots) |
| `Alchemy::createSingle` | alchemy.cpp:571-593 | esm/AlchemyRules.java:378 | PARTIAL: per-potion roll ported; skill-up (Alchemy_CreatePotion) exists as playerSkillUsed but is not chained to brew results |
| `Enchanting::create` | enchanting.cpp:64-117 | esm/EnchantingRules.java:250 (createSucceeds only) | MISSING: no apply — gem removal (Azura re-add), enchantment insert/dedup, applyEnchantment item swap, NPC payment all absent |
| `Enchanting::nextCastStyle` | enchanting.cpp:119-186 | esm/EnchantingRules.java:260 | PARTIAL: pure cycle ported (incl. iSoulAmountForConstantEffect gate); unwired |
| `Enchanting::getEnchantPrice` | enchanting.cpp:285-305 | esm/EnchantingRules.java:196,207 | PARTIAL: offer-base × count × type-multiplier ported as pure rules; barter-offer binding integrator-side |
| `Enchanting::getGemCharge` | enchanting.cpp:307-319 | esm/EnchantingRules.java:146 + EsmCreature.java:39 (soul) | PARTIAL: pure gemCharge(soulValue) ported; soul lookup via ItemInstance.soul→creature record not yet chained |
| `Enchanting::getMaxEnchantValue` | enchanting.cpp:321-330 | esm/EnchantingRules.java:134 | PARTIAL: pure port; item enchant-points source (EsmObject enchantment points) integrator-side |
| `Enchanting::getEnchantChance` | enchanting.cpp:353-371 | esm/EnchantingRules.java:233 | PARTIAL: pure port; self-enchant roll + messages/sounds integrator-side |
| `Enchanting::payForEnchantment` | enchanting.cpp:405-416 | esm/BarterRules.java:86-100 (buyPrice) | PARTIAL: pricing exists; gold deduct + merchant-pool credit not implemented for enchanting |
| `Repair::repair` | repair.cpp:20-113 | esm/RepairRules.java:72 + ui/RepairScreen.java:35 | PARTIAL: attempt math ported and screen spends tool locally; real health write, tool-use spend/removal+replacement, skill-up, messages integrator-side |
| `rechargeItem(item,gem)` | recharge.cpp:39-108 | esm/RechargeRules.java:75 + ui/RechargeScreen.java:35 | PARTIAL: transfer math ported; charge write, gem spend (Azura re-add), skill-up, sounds integrator-side |
| `rechargeItem(item,max,dur)` | recharge.cpp:23-37 | — | SKIPPED: passive per-second recharge is a mechanics-tick behaviour, not a service/inventory/station trigger |
| `isPlayerInCombat` | actorutil.cpp:21-24 | — (no query; JvmMwApp combat grep finds no equivalent) | MISSING: exact missing surface — a player-in-combat predicate over NpcMannequin combat states; blocks all three Action* guards |

## 3. GMST / constant / ESM-field presence

Java has **no GMST store**: rules hardcode vanilla values as named
constants (e.g. `AlchemyRules.java:26-32`, `EnchantingRules.java:31-41`,
`RepairRules.java:11-13`, `TrainingRules.java:17`,
`BarterRules.java:17-46`). Display strings requested as `#{gmst}` pass
through `queueMessage` with the braces stripped
(`JvmMwApp.java:3102-3109`), so today they render as raw keys.

| Touched name | OpenMW use | Java presence |
|---|---|---|
| `sServiceRefusal` | refusal title, dialoguemanagerimp.cpp:615 | absent (no GMST lookup) |
| `sPersuasion`,`sCompanionShare`,`sBarter`,`sSpells`,`sTravel`,`sSpellMakingMenuTitle`,`sEnchanting`,`sServiceTrainingTitle`,`sRepair`,`sGoodbye` | pane labels, dialogue.cpp:421-429,596-620 | ui/DialogueWindowScreen.java:156-177 (English defaults, integrator-suppliable) |
| `sBarterDialog5` | trade-complete line, dialogue.cpp:362 | absent (label field exists, never shown) |
| `fBarterGoldResetDelay` | restock interval, dialogue.cpp:531-535 | absent; seed-once only (JvmMwApp.java:2632-2634) |
| `sgp`, `sGold` | price/gold captions, merchantrepair.cpp:87, trainingwindow.cpp:133 | absent as suffix (stage-3 screens omit `#{sgp}`) |
| `sInventoryMessage2/3/5` | combat guards, actionrepair.cpp:22 / actionalchemy.cpp:23 / actionsoulgem.cpp:28 | absent (guard itself missing) |
| `sNotifyMessage32` | empty soul gem, actionsoulgem.cpp:37 | absent |
| `sNotifyMessage37/45/6a/8`, `sPotionSuccess` | brew results, alchemywindow.cpp:136-155 | absent (AlchemyRules.Result exists, messages integrator-side) |
| `sNotifyMessage10/11/18/29/30/34/49/51/52`, `sEnchantmentMenu8/11/12` | enchanting/spellmaking refusals + results, enchantingdialog.cpp:308-383, spellcreationdialog.cpp:629-663 | absent (validateBuy enums exist in rules) |
| `sDoYouWantTo`,`sRechargeEnchantment`,`sMake Enchantment` | soul-gem prompt, soulgemdialog.cpp:15-17 | SoulGemScreen button labels (hardcoded, unwired) |
| `sRepairSuccess`,`sRepairFailed` | repair outcomes, repair.cpp:76,81 | absent |
| `sServiceTrainingWords`,`sNotifyMessage17` | training refusals, trainingwindow.cpp:182,190 | absent (TrainingRules.Refusal ported) |
| `fRepairMult` | merchant price base, merchantrepair.cpp:73 | `RepairRules.REPAIR_MULT=1` (RepairRules.java:11) |
| `fRepairAmountMult` | self-repair amount, repair.cpp:45 | `REPAIR_AMOUNT_MULT=3` (RepairRules.java:13) |
| `iTrainingMod` | training base price, trainingwindow.cpp:119 | `TRAINING_MOD=10` (TrainingRules.java:17) |
| `fEnchantmentValueMult`,`fEnchantmentMult`,`fEnchantmentChanceMult`,`fEnchantmentConstantChanceMult`,`iSoulAmountForConstantEffect` | enchanting.cpp:127,299,329,361-362 | constants EnchantingRules.java:31-41 |
| `fPotionStrengthMult`,`iAlchemyMod`,`fPotionT1MagMult`,`fPotionT1DurMult`,`fWortChanceValue` | alchemy.cpp:165,170,187,196,519 | constants AlchemyRules.java:26-32 |
| `fMagicItemRechargePerSecond` | recharge.cpp:32 (SKIPPED row) | absent |
| AIDT services (NPC) | loadnpc.hpp:35-61 via npc.cpp:1173-1182 | parsed EsmFile.java:1365 → EsmNpc.java:41 |
| CLDT services (class, autocalc fallback) | npc.cpp:1178-1179 | parsed EsmFile.java:1708 → EsmClass.java:27; fallback unapplied |
| AIDT services (creature) | creature.cpp:610-613 | **not parsed**: EsmCreature lacks field; EsmFile.java:982-993 skips word |
| Transport destinations (NPC+creature) | dialogue.cpp:588-590 (`getTransport()` non-empty) | **absent**: no transport field on EsmNpc/EsmCreature, no parse (OpenMW `components/esm3/loadnpc.hpp:106-108`, `loadcrea.hpp:91-93`) |
| NPCS spell list (merchant spells) | spellbuyingwindow.cpp:112 | EsmNpc.java:67 / EsmCreature.java:52 (parsed) |
| Race powers (spell-buy exclusion) | spellbuyingwindow.cpp:123-127 | EsmRace.java:33 `powers` (parsed) |
| NPDT soul value | recharge.cpp:67-69, enchanting.cpp:314-316 | EsmCreature.java:39 `soul` (parsed) |
| AADT type+quality (APPA) | alchemy.cpp:400,412 | EsmObject.java:90-92 (parsed) |
| RIDT quality+uses (REPA) | repair.cpp (mwgui) updateRepairView | EsmObject.java:94-96 `toolQuality/toolUses` (parsed) |
| MISC id (`misc_soulgem*` prefix) | misc.cpp:262 | EsmObject.id (string present; predicate missing) |
| CellRef soul (filled gem) | actionsoulgem.cpp:33, recharge.cpp:66 | ItemInstance.java:37 `soul` — **pooled per record**, not per unit (ItemInstance.java:16-19) |
| CellRef charge / enchantCharge | repair.cpp:33,85; recharge.cpp:75 | ItemInstance.java:27,31 `charge/enchantCharge` (pooled, same caveat) |
| SPEL/ENCH/ALCH record maps | store.insert dedup, spellcreationdialog.cpp:665, enchanting.cpp:101-103, alchemy.cpp:327-329 | EsmFile.java:41,43 public `spells`/`enchants` maps + objects map; **no generated-insert helper**, and LoadedCell copies (EsmFile.java:2149-2150) must be kept in sync by integrator |
| Enchantment id on item | enchanting.cpp:106-107 applyEnchantment | EsmObject.java:73 `enchantId` (readable; no apply/write path) |
| Gold item `gold_001` count | containerstore sGoldId throughout | JvmMwApp.java:2606-2614 `playerGoldNow()`; removal via `removeLootUnits` (used JvmMwApp.java:4091) |
| Merchant gold pool | setGoldPool+price (spellbuyingwindow.cpp:193 etc.) | `merchantGoldStore` seeded in openBarter (JvmMwApp.java:2634); no credit helper for services yet |

## 4. Trigger table (every screen × trigger × preconditions)

Dialogue triggers share one gate sequence (dialogue.cpp:443-465):
topic label must be a service string, then `checkServiceRefused(Any)`
must pass, then `checkServiceRefused(<specific>)` must pass, else the
refusal INFO (if any) is spoken and no window opens. Companion Share
and Persuasion bypass refusal. Inventory triggers share the
`useItem`→`use()` dispatch (inventorywindow.cpp:655-668) and each
`Action*` adds its own guard. `force` (drag-to-avatar/script) bypasses
combat guards only.

| Screen (Java) | Trigger | Preconditions (in order) | Java today |
|---|---|---|---|
| BarterScreen (legacy, live) | dialogue `sBarter` | services&AllItems; refusal Any+Barter(1) | **Wired, refusal-free**: JvmMwApp.java:3011-3014,4141-4143,2621-2643 |
| SpellBuyingScreen | dialogue `sSpells` | services&Spells(0x800); refusal Any+Spells(3); arg=actor | unwired |
| SpellCreationScreen | dialogue `sSpellMakingMenuTitle` | services&Spellmaking(0x8000); refusal Any+Spellmaking(6); arg=actor | unwired |
| EnchantingScreen (NPC mode) | dialogue `sEnchanting` | services&Enchanting(0x10000); refusal Any+Enchanting(7); arg=actor (isActor branch, enchantingdialog.cpp:156-167) | unwired |
| MerchantRepairScreen | dialogue `sRepair` | services&Repair(0x20000); refusal Any+Repair(2); arg=actor | unwired |
| TrainingScreen | dialogue `sServiceTrainingTitle` | services&Training(0x4000); refusal Any+Training(4); arg=actor | unwired |
| TravelScreen (char chunk, adjacent) | dialogue `sTravel` | transport non-empty (NPC or creature); refusal Any+Travel(5); arg=actor | unwired here; transport unparsed (§3) |
| AlchemyScreen | inventory use of APPA (any apparatus) | player; !inCombat unless force (sInventoryMessage3); no service bit, no station needed | missing (falls through no-op) |
| RepairScreen | inventory use of REPA tool | player; !inCombat unless force (sInventoryMessage2); arg=tool instance | missing |
| SoulGemScreen | inventory use of filled soul gem | player; !inCombat (sInventoryMessage5); MISC id starts `misc_soulgem`; soul≠∅ (else sNotifyMessage32, no consume); creature record found (else warn+return) | missing |
| RechargeScreen | SoulGemScreen button 0 (`sRechargeEnchantment`) | arg=filled gem (soulgemdialog.cpp:25) | unwired (SoulGemScreen callback exists) |
| EnchantingScreen (self mode) | SoulGemScreen button 1 (`sMake Enchantment`) | arg=filled gem; isActor=false branch pre-seeds gem (enchantingdialog.cpp:170-176) | unwired |
| (no screen) station altars | E-activation of scripted ACTI | script OnActivate (Activator::activate is NullAction, activator.cpp:130) | missing: no ACTI pick branch, no ACTI script execution |
| (no screen) world APPA | E-activation of apparatus object | defaultItemActivate = pickup (apparatus.cpp:51) | works as pickup; must NOT open alchemy |
| SpellListScreen | GW_Magic/Tab magic pane (not a service) | player spell list | stage-3 unwired; out of trigger scope, listed for completeness |

Window-internal buy/create preconditions (checked after opening, for
the integrator's listener implementations): spellmaking
effects>0, name≠∅, cost>0, gold≥price (spellcreationdialog.cpp:627-653);
enchanting effects>0, name≠∅, soul≠∅, item≠∅, points≤max, NPC-mode
gold≥price + stolen-item confiscation (enchantingdialog.cpp:306-372);
spell-buy price≤gold (spellbuyingwindow.cpp:180-181); merchant-repair
price≤gold enables row (merchantrepair.cpp:98-113); training
price≤gold, trainer>player base, player<governing attribute
(trainingwindow.cpp:176-192); alchemy ready-status chain
(alchemy.cpp:526-541) then per-potion roll (alchemy.cpp:580-584).

## 5. IMPLEMENTATION

### 5.1 New files to create (disjoint; no existing file edited by the implementer)

Main (4):

1. `esm/ServiceRefusal.java` — pure refusal gate. `ServiceType` enum
   mirroring mwbase/dialoguemanager.hpp:81-91; `refusalFor(dialInfos,
   snapshot, service)` implementing the inverted-disposition scan
   (filter.cpp:737-780 with invert=true) + Function_Choice(byte 50)==
   service match, returning the first matching INFO + refusal title
   key `sServiceRefusal`. Takes `DialogueSelect.Snapshot` fields
   read-only; the choice value is a parameter, not a Snapshot edit.
2. `esm/ServiceTriggers.java` — pure trigger decisions. (a)
   `servicesFor(EsmNpc, EsmClass-or-null)` applying the autocalc
   fallback (npc.cpp:1173-1182); `canTravel(transportNonEmpty)`.
   (b) `classifyUse(EsmObject, soulPresent, inCombat, force)` →
   `{READ, EQUIP, DRINK, EAT, OPEN_ALCHEMY, OPEN_REPAIR,
   SOULGEM_PROMPT, EMPTY_GEM_MESSAGE, COMBAT_REFUSAL(msgKey), NOOP}`
   encoding mwclass use() dispatch + Action* guards + misc.cpp:260-263
   prefix rule. Holds the combat message-key mapping
   (sInventoryMessage2/3/5) since Java has no in-combat query (§5.3 R2).
3. `esm/SoulGemUse.java` — `isSoulGemId(String)` (prefix rule),
   `gemCharge(creatureSoul)` via EsmCreature.soul lookup supplied by
   caller, `filledGem(ItemInstance)` (soul≠∅ + creature found),
   Azura-star special-case id constant (recharge.cpp:101-104,
   enchanting.cpp:77-79).
4. `esm/GeneratedRecords.java` — find-or-insert mirroring
   ESMStore::insert dedup (alchemy.cpp:239-329 pattern): 
   `findOrInsertSpell(map,name,effects)`, `findOrInsertEnchantment`,
   `findOrInsertPotion(objects,…)` returning the live record/id,
   writing into the public EsmFile maps (EsmFile.java:41,43). Pure
   map logic; id generation is caller-supplied (see R4).

Tests (4, under the existing test tree): `esm/ServiceRefusalTest`,
`esm/ServiceTriggersTest`, `esm/SoulGemUseTest`,
`esm/GeneratedRecordsTest`. Headless, no wiring needed.

### 5.2 Integrator tasks (edits to existing files, grouped by file)

`JvmMwApp.java` (bulk; do last in each sub-step):

- T1 Construct the 13 stage-3 spell screens once in the existing
  construction block (skin/panel/divider triple, cf. `JvmMwApp.java:4071,4137`),
  seat every Listener from stage3_wiring_needs §4, bind each
  `setBarterOffer` to `BarterRules.buyPrice(...)` with
  mercantile/personality/luck/fatigue terms (pattern:
  `barterBuyPrice` call sites `JvmMwApp.java:2661-2662,2785`).
- T2 Dialogue services: switch the live path from old `DialogueScreen`
  to `DialogueWindowScreen` OR (interim) add service labels to the old
  screen — do not do both. On `onServiceSelected`: run
  `ServiceRefusal` Any-then-specific (dialogue.cpp:443-465 order);
  on refusal, speak the INFO response through the dialogue history
  and open nothing; on pass, push the screen with the talking actor
  (generalise `openBarter` JvmMwApp.java:2621-2643: seed
  `merchantGoldStore` once per actor, check restock by timestamp).
  Compute `ActorServices` via `ServiceTriggers.servicesFor` +
  transport flag + companion flag; supply spell lists
  (ST_Spell ∩ ≠race-powers ∩ ≠known, spellbuyingwindow.cpp:116-133)
  and training snapshots (TrainingRules.bestSkills:40).
- T3 Inventory triggers: in `useEquipOne` (JvmMwApp.java:3165-3185),
  classify via `ServiceTriggers.classifyUse` *before* any consume:
  REPA→open RepairScreen+setTool (no unit consumed);
  APPA→open AlchemyScreen with auto-best tools (Alchemy::setAlchemist
  semantics, alchemy.cpp:378-417); filled gem→SoulGemScreen;
  empty gem→sNotifyMessage32 message, no consume; combat refusal→
  message only. Supply `inCombat` from the new predicate (R2) and
  `force=false` on click paths.
- T4 Apply results (each listener): spell-buy teach
  (`knownSpells.add`, Spells.java:56) + gold move; spellmaking insert
  via `GeneratedRecords` + teach; enchanting apply via
  `GeneratedRecords` + item-id swap in playerLoot + gem spend/Azura
  re-add + NPC-mode `payForEnchantment` gold move + stolen check
  before create; alchemy consume-per-brewCount + potion add +
  `afterBrew` purge; merchant-repair health write to ItemInstance +
  gold move; self-repair health/tool writes (screen already spent
  tool locally — mirror to ItemInstance, remove tool at 0 and
  auto-replace same-id tool, repair.cpp:85-112); recharge charge
  write + gem spend/Azura; training 2h TimeAdvancer then base+1 and
  close (pop in onTrainingFinished — stage-3 deviation note §4).
  Gold moves everywhere: deduct `gold_001` units from playerLoot,
  credit `merchantGoldStore[actor]`.
- T5 Restock: timestamp check at dialogue open (dialogue.cpp:525-541)
  resetting `merchantGoldStore[actor]` to base gold; needs a
  last-restock timestamp map (new field in JvmMwApp) + game-time
  source already used for powers (JvmMwApp.java:1980).

`esm/EsmFile.java`: CREA AIDT services word (after aiAlarm skip
padding+read i32, mirroring NPCS parse at :1365); transport
destination lists for NPC and CREA (verify subrecord names in
components/esm3/loadnpc.cpp/loadcrea.cpp @ f4bec41 before coding —
only the `Transport` member/getter was inspected here).

`esm/EsmCreature.java`: add `services` + transport list fields.
`esm/EsmNpc.java`: add transport list field. (`EsmClass.services`
already exists.)

`esm/DialogueSelect.java`: add Function_Choice case (byte 50) to
`evaluate` returning a snapshot choice value (add `serviceChoice`
field to Snapshot, default -1 = Any semantics per filter.cpp:268);
needed only if `ServiceRefusal` reuses `score` — otherwise keep the
scan inside the new file and skip this edit.

`render/CellSceneBuilder.java`: add activator nearest-hit branch to
`activateLooking` (:991-1019) + `lookedNpc`-style accessor. Java-side
station semantics are script-driven in OpenMW (R3); the pick branch
alone enables the T6 JvmMwApp task below.

`JvmMwApp.java` (T6, station activation; separate sub-step): E-key on
ACTI pick → if the placed ACTI's script is a known station script,
open the matching screen; otherwise no-op (matching NullAction
default). Requires ACTI placement/script surfacing in
CellSceneBuilder (today ACTI objects have no pick kind).

### 5.3 Sequencing prerequisites

1. Pure new files first (parallel, headless): `ServiceRefusal`,
   `ServiceTriggers`, `SoulGemUse`, `GeneratedRecords` + their tests.
   No shared-file edits required (EsmFile maps are public).
2. Parse edits: `EsmFile` CREA services + transport lists,
   `EsmCreature`/`EsmNpc` fields. Transport subrecord spelling must
   be verified in loadnpc.cpp/loadcrea.cpp before parsing (only the
   `Transport` member was inspected in this audit).
3. `JvmMwApp` T2 (dialogue services on the openBarter pattern) —
   independent of T3; both need T1 construction first.
4. `JvmMwApp` T3+T4 (inventory triggers + apply results) — needs the
   R2 in-combat predicate and R1 pooled-state decision (below).
5. `CellSceneBuilder` pick branch + T6 station activation — last;
   lowest value (R3). Message stack (batch plan §2.2) must be seated
   before T2/T4 so refusal/result texts render instead of raw keys.

### 5.4 Risks and disclosed deviations

- R1 Pooled per-record state: `ItemInstance` is one pooled instance
  per record id (`ItemInstance.java:16-19`), so per-unit soul/charge/
  tool-uses cannot be represented faithfully (two filled gems with
  different souls, a half-used hammer stack). Batch-plan Phase-2
  decision (counted inventory rebuild) gates exact fidelity; until
  then T3/T4 write pooled state and disclose the deviation. Do not
  fake per-unit state in the integrator.
- R2 No player-in-combat surface: OpenMW guards read
  `Player::isInCombat()` (actorutil.cpp:21-24). No Java equivalent was
  found in JvmMwApp/NpcMannequin during this audit (exact missing
  surface: a predicate over live actor combat states). Integrator
  must add it (e.g. any actor currently targeting/attacking the
  player) or the three inventory triggers will open in combat —
  a visible behaviour difference, not a silent one.
- R3 Station activation is script-driven in OpenMW:
  `Activator::activate` returns NullAction (activator.cpp:130);
  vanilla altars/stations open windows from their OnActivate scripts,
  which Java does not execute for ACTI placements. The reliable Java
  triggers are inventory APPA/REPA use (as in OpenMW); ACTI E-pick
  support (T6) can at best special-case known station script ids.
  Disclose as deviation; do not claim altar parity.
- R4 Generated record ids: OpenMW `ESMStore::insert` assigns ids for
  dynamic records (dedup find-first never reuses a content-file id,
  alchemy.cpp:254-257). Java maps are keyed by lowercase id with no
  dynamic-id allocator; `GeneratedRecords` takes caller-supplied ids
  so the integrator owns collision avoidance (suggest: prefix +
  counter, skip-if-present = dedup semantics).
- R5 Refusal INFO selection: Java `DialogueSelect.score` is a
  specificity-score picker, OpenMW Filter is first-match in file
  order with disposition inversion for service refusal. Porting the
  scan faithfully (new ServiceRefusal) matters: reusing `best()`
  would pick a different refusal line and could false-pass when a
  Choice condition (byte 50) silently evaluates null.
- R6 Creature dialogue: Java `lookedNpc` returns NPCs only
  (CellSceneBuilder.java:1050-1063), so creature merchants/services
  (Creature::getServices, transport creatures) cannot be reached by
  E-talk today even after parsing. T2 scope is NPC actors; creature
  service triggers remain MISSING until a creature-talk path exists.
- R7 Sound/message side effects: every trigger above carries a sound
  ("Mysticism Hit", "enchant success", "potion success", "Repair",
  "Item Repair Up", …) and messageBox text. Zero UI sounds are seated
  in Java today (stage3_wiring_needs §0); wiring triggers without the
  sound hook is accepted as PARTIAL, matching the batch plan.

Counts: 64 inventoried functions = 1 PORTED / 43 PARTIAL / 18 MISSING /
2 SKIPPED (§2). New main files: 4 (§5.1) + 4 tests. Integrator tasks:
7 grouped edits — JvmMwApp T1–T5 (1 file, 5 sub-tasks), EsmFile parse,
EsmCreature fields, EsmNpc field, DialogueSelect choice case
(conditional), CellSceneBuilder pick branch, JvmMwApp T6 station
activation (same file as T1–T5, sequenced last).



