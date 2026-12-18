# Audit draft: mwgui spell services (function-level)

OpenMW pin `f4bec41444214a7903bebd178389ca22ca13f646`. Scope files are the
`apps/openmw/mwgui/` copies only. Other same-name files
(`mwclass/repair.cpp`, `mwmechanics/repair.cpp`, `mwmechanics/recharge.cpp`,
`mwlua/types/repair.cpp`) exist and are out of scope.

Inventory rule: every `Class::method` definition in the `.cpp` (constructors,
destructors, overrides, static/anonymous-namespace helpers defined in the
file). Header-only inline methods are listed in a short annex per file and
not counted. Line = definition start line in the `.cpp` as read.

Totals: functions inventoried=196 PORTED=1 PARTIAL=7 MISSING=150 SKIPPED=38.
SKIPPED below means SDL-controller handling or MyGUI registration/sizing/
lifetime plumbing with no Java counterpart job (Java has no gamepad layer;
scene2d widgets replace MyGUI widgets). PORTED/PARTIAL cite the Java body
that was opened.

Java tree checked: `core/src/main/java/io/github/jvmmw/ui/` (17 files:
BarterScreen, BookScreen, CharacterScreen, DialogueScreen, FrameDrawable,
GameFonts, HudScreen, InventoryScreen, JournalScreen, LootScreen,
MenuTextures, MwFont, StripDrawable, TiledDrawable, UiScale, UiScreen,
UiStack — no spell/alchemy/enchant/training/repair screen exists),
`JvmMwApp.java` spell sections, `esm/MagicRules.java`, `esm/UseRules.java`,
plus supporting bodies cited per row (Spells, BarterRules, EsmSpell,
EsmEnchantment, EsmObject, ItemInstance, EffectInstance, EsmNpc, EsmRace,
PlayerStats). Headline fact: the only spell UI in Java is the HUD selected-
spell box (`ui/HudScreen.java:213 setSelectedSpell`) fed by `JvmMwApp`
G/H-key cast/cycle; every service dialog below is absent, matching the
file-level rows in `docs/parity/coverage_mwgui.md` (not redone here).

## spellcreationdialog.cpp (1125 lines, 46 functions)

Classes: `EditEffectDialog` (modal effect-line editor), `SpellCreationDialog`
(spellmaking window), `EffectEditorBase` (shared available/used effect
editor, also behind enchanting). Anonymous helpers: `sortMagicEffects`, `init`.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| (anon) sortMagicEffects | 38 | — | MISSING (name sort; fold into SpellMakingRules) |
| (anon) init | 43 | — | MISSING (zero an ENAM line; trivial default in new code) |
| EditEffectDialog::EditEffectDialog | 57 | — | MISSING (widget wiring; sliders/range/delete) |
| EditEffectDialog::setConstantEffect | 105 | — | MISSING (flag; suppress duration, force self range) |
| EditEffectDialog::onOpen | 110 | — | MISSING (center modal) |
| EditEffectDialog::exit | 116 | — | MISSING (cancel semantics: restore old line or remove new one) |
| EditEffectDialog::newEffect | 125 | — | MISSING (default line magn 1/1 dur 1 area 0; first allowed range) |
| EditEffectDialog::editEffect | 174 | — | MISSING (load line into sliders) |
| EditEffectDialog::setMagicEffect | 216 | — | MISSING (icon + name + store mgef) |
| EditEffectDialog::updateBoxes | 230 | — | MISSING (show/hide magnitude/duration/area per mgef flags) |
| EditEffectDialog::onRangeButtonClicked | 278 | — | MISSING (cycle range, skip disallowed by CastSelf/Touch/Target flags) |
| EditEffectDialog::onDeleteButtonClicked | 312 | — | MISSING |
| EditEffectDialog::onOkButtonClicked | 319 | — | MISSING |
| EditEffectDialog::onCancelButtonClicked | 324 | — | MISSING |
| EditEffectDialog::setSkill | 330 | — | MISSING (TargetSkill pick result) |
| EditEffectDialog::setAttribute | 336 | — | MISSING (TargetAttribute pick result) |
| EditEffectDialog::onMagnitudeMinChanged | 342 | — | MISSING (slider pos+1; re-clamp max) |
| EditEffectDialog::onMagnitudeMaxChanged | 352 | — | MISSING (clamp max >= min) |
| EditEffectDialog::onDurationChanged | 371 | — | MISSING |
| EditEffectDialog::onAreaChanged | 378 | — | MISSING (area = pos; self range forces 0) |
| EditEffectDialog::onControllerButtonEvent | 385 | — | SKIPPED (SDL controller; no gamepad layer) |
| EditEffectDialog::updateControllerFocus | 541 | — | SKIPPED (controller focus highlight) |
| SpellCreationDialog::SpellCreationDialog | 576 | — | MISSING |
| SpellCreationDialog::setPtr | 605 | — | MISSING (actor + gold label + startEditing) |
| SpellCreationDialog::onCancelButtonClicked | 620 | — | MISSING |
| SpellCreationDialog::onBuyButtonClicked | 625 | — | MISSING (validate effects/name/cost/gold; deduct; insert spell; add to player) |
| SpellCreationDialog::onAccept | 674 | — | MISSING (Enter in name edit = buy) |
| SpellCreationDialog::onOpen | 682 | — | MISSING |
| SpellCreationDialog::onReferenceUnavailable | 688 | — | SKIPPED (world-ref lifetime guard; Java screens hold snapshots) |
| SpellCreationDialog::notifyEffectsChanged | 694 | esm/MagicRules.java:484 effectCost, :827 baseCastChance | PARTIAL (PlayerSpell cost + base chance computable; fSpellMakingValueMult price and UI labels missing) |
| SpellCreationDialog::onControllerButtonEvent | 737 | — | SKIPPED (controller) |
| EffectEditorBase::EffectEditorBase | 755 | — | MISSING (wires EditEffectDialog events) |
| EffectEditorBase::~EffectEditorBase | 771 | — | SKIPPED (default destructor) |
| EffectEditorBase::startEditing | 773 | — | MISSING (known effects from player ST_Spell list, AllowSpellmaking/Enchanting flag filter, dedupe, sort by name) |
| EffectEditorBase::setWidgets | 846 | — | MISSING (bind list + used view) |
| EffectEditorBase::onSelectAttribute | 855 | — | MISSING (attribute picker result -> newEffect) |
| EffectEditorBase::onSelectSkill | 865 | — | MISSING (skill picker result -> newEffect) |
| EffectEditorBase::onAttributeOrSkillCancel | 875 | — | MISSING |
| EffectEditorBase::onAvailableEffectClicked | 883 | — | MISSING (8-effect cap; one-type duplicate guard; no-range guard) |
| EffectEditorBase::onEffectModified | 935 | — | MISSING |
| EffectEditorBase::onEffectRemoved | 942 | — | MISSING |
| EffectEditorBase::updateEffectsView | 948 | — | MISSING (rebuild used-effect rows; icon+text per line) |
| EffectEditorBase::onEffectAdded | 1001 | — | MISSING |
| EffectEditorBase::onEditEffect | 1009 | — | MISSING |
| EffectEditorBase::setConstantEffect | 1019 | — | MISSING (propagate; constant forces all ranges self) |
| EffectEditorBase::onControllerButtonEvent | 1028 | — | SKIPPED (controller) |

Header-only annex (not counted): `SpellCreationDialog::clear`, `::onFrame`
(688-area lifetime check), `getWindowIdForLua` — SKIPPED glue.
Mechanics called from here (out of file scope): `MWMechanics::calcEffectCost`,
`calcSpellBaseSuccessChance`, `MechanicsManager::getBarterOffer`, ESMStore
`insert(mSpell)` — Java has cost/chance in MagicRules; no generated-record
insert and no getBarterOffer (see Inputs).

## enchantingdialog.cpp (411 lines, 20 functions)

Class `EnchantingDialog : EffectEditorBase(Enchanting)`, backed by
`MWMechanics::Enchanting` (mwmechanics/enchanting.hpp, out of scope).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| EnchantingDialog::EnchantingDialog | 34 | — | MISSING |
| EnchantingDialog::onOpen | 70 | — | MISSING |
| EnchantingDialog::setSoulGem | 76 | — | MISSING (gem slot set/clear) |
| EnchantingDialog::setItem | 93 | — | MISSING (item slot; name prefill) |
| EnchantingDialog::updateLabels | 112 | esm/MagicRules.java:555 effectiveEnchantmentCastCost, :571 enchantmentCharge | PARTIAL (cast cost + charge computable; enchant points/max value/chance/price and type button missing) |
| EnchantingDialog::setPtr | 149 | — | MISSING (NPC buy mode vs self-enchant mode; chance layout toggle) |
| EnchantingDialog::onReferenceUnavailable | 186 | — | SKIPPED (lifetime guard) |
| EnchantingDialog::resetReference | 192 | — | MISSING (clear item/gem/enchanter) — lumped with lifetime glue but has clear-state job |
| EnchantingDialog::onCancelButtonClicked | 201 | — | MISSING |
| EnchantingDialog::onSelectItem | 206 | — | MISSING (opens ItemSelectionDialog, Filter_OnlyEnchantable) |
| EnchantingDialog::onItemSelected | 224 | — | MISSING |
| EnchantingDialog::onItemCancel | 234 | — | MISSING |
| EnchantingDialog::onSoulSelected | 239 | — | MISSING (rejects 0-charge gem) |
| EnchantingDialog::onSoulCancel | 255 | — | MISSING |
| EnchantingDialog::onSelectSoul | 260 | — | MISSING (Filter_OnlyChargedSoulstones; clear path) |
| EnchantingDialog::notifyEffectsChanged | 282 | — | MISSING (push EffectList into Enchanting; update labels) |
| EnchantingDialog::onTypeButtonClicked | 289 | — | MISSING (nextCastStyle cycle CastOnce/Strikes/Used/Constant) |
| EnchantingDialog::onAccept | 296 | — | MISSING (Enter = buy/create) |
| EnchantingDialog::onBuyButtonClicked | 304 | — | MISSING (5 validations; stolen-item confiscation; create() success/fail, gem consumed on fail) |
| EnchantingDialog::onControllerButtonEvent | 394 | — | SKIPPED (controller) |

Header-only annex: `clear`, `onFrame`, destructor, `getWindowIdForLua` — SKIPPED glue.

## alchemywindow.cpp (631 lines, 28 functions)

Class `AlchemyWindow`, backed by `MWMechanics::Alchemy` (mwmechanics/alchemy.hpp).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| AlchemyWindow::AlchemyWindow | 37 | — | MISSING (4 ingredient + 4 apparatus slots, brew count, name, filters) |
| AlchemyWindow::onAccept | 107 | — | MISSING (Enter = create) |
| AlchemyWindow::onCancelButtonClicked | 115 | — | MISSING |
| AlchemyWindow::onCreateButtonClicked | 120 | — | MISSING (name + min(countPotionsToBrew, brewCount)) |
| AlchemyWindow::createPotions | 128 | — | MISSING (result enum -> message/sound; purge emptied ingredient slots) |
| AlchemyWindow::initFilter | 172 | — | MISSING (ByName/ByEffect filter init) |
| AlchemyWindow::switchFilterType | 191 | — | MISSING |
| AlchemyWindow::updateFilters | 214 | — | MISSING (distinct ingredient names + effect descriptions via Alchemy::effectsDescription) |
| AlchemyWindow::applyFilter | 248 | — | MISSING |
| AlchemyWindow::onFilterChanged | 262 | — | MISSING |
| AlchemyWindow::onFilterEdited | 270 | — | MISSING |
| AlchemyWindow::onOpen | 275 | — | MISSING (clear brew, Filter_OnlyIngredients, seed apparatus slots from tools) |
| AlchemyWindow::onIngredientSelected | 314 | — | MISSING (click slot removes ingredient) |
| AlchemyWindow::onItemSelected | 321 | — | MISSING (apparatus pick by AADT type index) |
| AlchemyWindow::onItemCancel | 345 | — | MISSING |
| AlchemyWindow::onApparatusSelected | 350 | — | MISSING (empty slot -> picker Filter_OnlyAlchemyTools per type; filled slot -> remove) |
| AlchemyWindow::onSelectedItem | 398 | — | MISSING (addIngredient from item view) |
| AlchemyWindow::update | 412 | — | MISSING (suggested name, ingredient slots, effect preview with known/unknown) |
| AlchemyWindow::addRepeatController | 493 | — | SKIPPED (MyGUI ControllerRepeatClick plumbing) |
| AlchemyWindow::onIncreaseButtonPressed | 502 | — | MISSING (press = step + hold-repeat) |
| AlchemyWindow::onDecreaseButtonPressed | 508 | — | MISSING |
| AlchemyWindow::onRepeatClick | 514 | — | SKIPPED (repeat controller plumbing) |
| AlchemyWindow::onCountButtonReleased | 522 | — | SKIPPED (removes repeat controller) |
| AlchemyWindow::onCountValueChanged | 527 | — | MISSING (abs clamp) |
| AlchemyWindow::onIncreaseButtonTriggered | 532 | — | MISSING (+1, overflow guard) |
| AlchemyWindow::onDecreaseButtonTriggered | 543 | — | MISSING (-1 floor 1) |
| AlchemyWindow::filterListButtonHandler | 550 | — | SKIPPED (controller combo handling) |
| AlchemyWindow::onControllerButtonEvent | 576 | — | SKIPPED (controller) |

Header-only annex: `onResChange`, `getWindowIdForLua` — SKIPPED glue.

## spellbuyingwindow.cpp (294 lines, 13 functions)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| SpellBuyingWindow::SpellBuyingWindow | 27 | — | MISSING |
| SpellBuyingWindow::sortSpells | 47 | — | MISSING (case-insensitive name sort; trivial) |
| SpellBuyingWindow::addSpell | 52 | esm/MagicRules.java:744 spellCost | PARTIAL (spell cost computable; fSpellValueMult price, barter offer, affordable styling missing) |
| SpellBuyingWindow::clearSpells | 88 | — | MISSING |
| SpellBuyingWindow::setPtr | 98 | — | MISSING (delegates to offset overload) |
| SpellBuyingWindow::setPtr(actor, startOffset) | 103 | — | MISSING (merchant ST_Spell list minus racial powers minus already-known, sorted) |
| SpellBuyingWindow::playerHasSpell | 169 | actor/Spells.java:41 hasSpell | PORTED (known-spell check; Java normalizes ids to lowercase) |
| SpellBuyingWindow::onSpellButtonClick | 175 | — | MISSING (gold check, add spell, deduct gold, merchant gold pool += price) |
| SpellBuyingWindow::onCancelButtonClicked | 200 | — | MISSING |
| SpellBuyingWindow::updateLabels | 205 | — | MISSING (gold label) |
| SpellBuyingWindow::onReferenceUnavailable | 214 | — | SKIPPED (lifetime guard) |
| SpellBuyingWindow::onMouseWheel | 222 | — | SKIPPED (scroll offset; scene2d ScrollPane handles wheel) |
| SpellBuyingWindow::onControllerButtonEvent | 231 | — | SKIPPED (controller) |

Header-only annex: `onFrame`, `clear`, `onResChange`, `getWindowIdForLua` — SKIPPED glue.

## merchantrepair.cpp (222 lines, 7 functions)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| MerchantRepair::MerchantRepair | 23 | — | MISSING |
| MerchantRepair::setPtr | 40 | — | MISSING (weapon/armor with health<max; price from fRepairMult formula inline; sorted) |
| MerchantRepair::onMouseWheel | 132 | — | SKIPPED (scroll offset) |
| MerchantRepair::onOpen | 140 | — | MISSING (center, reset scroll) |
| MerchantRepair::onRepairButtonClick | 147 | — | MISSING (gold check; charge=max health; deduct; gold pool += price; refresh) |
| MerchantRepair::onOkButtonClick | 172 | — | MISSING |
| MerchantRepair::onControllerButtonEvent | 177 | — | SKIPPED (controller) |

Header-only annex: `getWindowIdForLua` — SKIPPED glue. Note the repair price
formula lives in this file (lines 69-83), not in mechanics: `p=max(1,value)`,
`r=max(1,int(maxDurability/p))`, `x=int(fRepairMult*int((max-durability)/r))`
floored at 1, then barter offer. `ItemInstance.charge` (-1 = full) is the
Java condition state this must read/write.

## repair.cpp — mwgui copy (171 lines, 10 functions)

Class `Repair`, backed by `MWMechanics::Repair` (mwmechanics/repair.hpp:
`setTool`, `repair(item)`; formula out of file scope).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Repair::Repair | 26 | — | MISSING (ItemChargeView health mode, tool icon) |
| Repair::onOpen | 48 | — | MISSING (Filter_OnlyRepairable model) |
| Repair::setPtr | 61 | — | MISSING (tool item; play sound) |
| Repair::updateRepairView | 77 | — | MISSING (uses = tool health; quality from REPA base; hide empty tool box) |
| Repair::onSelectItem | 113 | — | MISSING (picker Filter_OnlyRepairTools) |
| Repair::onItemSelected | 123 | — | MISSING |
| Repair::onItemCancel | 137 | — | MISSING |
| Repair::onCancel | 142 | — | MISSING |
| Repair::onRepairItem | 147 | — | MISSING (guards empty tool; MWMechanics::Repair::repair) |
| Repair::onControllerButtonEvent | 157 | — | SKIPPED (controller) |

Header-only annex: `getWindowIdForLua` — SKIPPED glue.

## recharge.cpp — mwgui copy (157 lines, 10 functions)

Class `Recharge` (soul-gem charging). Mechanics: `MWMechanics::rechargeItem`
(mwmechanics/recharge.hpp; only the timed tick is ported in Java).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Recharge::Recharge | 27 | — | MISSING (ItemChargeView enchant-charge mode, gem icon) |
| Recharge::onOpen | 48 | — | MISSING (Filter_OnlyRechargable model) |
| Recharge::setPtr | 61 | — | MISSING (gem item) |
| Recharge::updateView | 73 | — | MISSING (charge label = creature soul of gem's soul; hide empty gem box) |
| Recharge::onCancel | 102 | — | MISSING |
| Recharge::onSelectItem | 107 | — | MISSING (picker Filter_OnlyChargedSoulstones) |
| Recharge::onItemSelected | 117 | — | MISSING |
| Recharge::onItemCancel | 129 | — | MISSING |
| Recharge::onItemClicked | 134 | — | MISSING (MWMechanics::rechargeItem(item, gem); refresh on success) |
| Recharge::onControllerButtonEvent | 143 | — | SKIPPED (controller) |

Declared but never defined (not counted): `Recharge::onMouseWheel`
(recharge.hpp:53) has no `.cpp` body. Annex: `getWindowIdForLua` — SKIPPED glue.

## soulgemdialog.cpp (33 lines, 2 functions)

Class `SoulgemDialog`: two-button prompt (Recharge / Make Enchantment) shown
when a soul gem is used. Depends on MessageBoxManager (absent in Java).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| SoulgemDialog::show | 11 | — | MISSING (interactive message box with 2 buttons) |
| SoulgemDialog::onButtonPressed | 21 | — | MISSING (0 -> push GM_Recharge, else GM_Enchanting, with gem) |

Header-only annex: constructor (soulgemdialog.hpp:14) — SKIPPED (stores manager pointer).

## trainingwindow.cpp (281 lines, 12 functions)

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| TrainingWindow::TrainingWindow | 28 | — | MISSING |
| TrainingWindow::onOpen | 48 | — | MISSING (progress-bar vs options visibility during 2h training) |
| TrainingWindow::setPtr | 61 | — | MISSING (trainer best-3 skills; price = base*iTrainingMod via barter offer) |
| TrainingWindow::onReferenceUnavailable | 153 | — | SKIPPED (lifetime guard) |
| TrainingWindow::onCancelButtonClicked | 158 | — | MISSING |
| TrainingWindow::onTrainingSelected | 163 | — | MISSING (gold check; trainer>player base else message; skill<governing attribute else message; level up; deduct; 2h time advancer + fade) |
| TrainingWindow::onTrainingProgressChanged | 213 | — | MISSING (progress bar) |
| TrainingWindow::onTrainingFinished | 218 | — | MISSING (rest 2h, advance time, close) |
| TrainingWindow::getSkillForTraining | 231 | — | MISSING (setting chooses base vs modified skill value) |
| TrainingWindow::onFrame | 238 | — | MISSING (time advancer tick; lifetime check is SKIPPED part) |
| TrainingWindow::exit | 244 | — | MISSING (blocked while training runs) |
| TrainingWindow::onControllerButtonEvent | 249 | — | SKIPPED (controller) |

Header-only annex: `clear`, `getProgressBar`, `getWindowIdForLua` — SKIPPED glue.
TimeAdvancer/WaitDialogProgressBar are separate mwgui files (other chunks);
TrainingScreen needs only a 2-hour consume callback from the integrator.

## spellwindow.cpp (339 lines, 16 functions)

Class `SpellWindow : WindowPinnableBase, NoDrop`. Java substitutes today:
`JvmMwApp.castSelectedSpell` (:1937), `cycleSpellSelected` (:1819, next-only,
spells only, guards dead/loading/modal only), `selectedSpellName/Icon`
(:1844/:1856), `ui/HudScreen.setSelectedSpell` (:213).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| SpellWindow::SpellWindow | 37 | ui/HudScreen.java:41 (spell box only) | MISSING (no magic window; filter edit + delete button + SpellView + SpellIcons) |
| SpellWindow::onPinToggled | 71 | — | SKIPPED (pinnable-window setting; no pinning in Java) |
| SpellWindow::onTitleDoubleClicked | 78 | — | SKIPPED (window maximize/visibility chrome) |
| SpellWindow::onOpen | 88 | — | MISSING (reset filter focus; updateSpells) |
| SpellWindow::onFrame | 98 | — | MISSING (0.5s incremental list update; active-effect icons while unpaused) |
| SpellWindow::updateSpells | 113 | — | MISSING (rebuild SpellModel with filter text) |
| SpellWindow::onEnchantedItemSelected | 120 | — | MISSING (equip if equippable, set selected enchanted item) |
| SpellWindow::askDeleteSpell | 153 | — | MISSING (racial/birthsign/power guard; confirmation dialog) |
| SpellWindow::onModelIndexSelected | 189 | — | MISSING (dispatch enchanted item vs spell; Shift = delete) |
| SpellWindow::onFilterChanged | 205 | — | MISSING |
| SpellWindow::onDeleteClicked | 210 | — | MISSING |
| SpellWindow::onSpellSelected | 221 | JvmMwApp.java:1830 (setSelectedSpell via cycle) | PARTIAL (selection set exists; success-chance carry and enchanted-selection clear missing) |
| SpellWindow::onDeleteSpellAccept | 232 | actor/Spells.java:66 remove | MISSING as UI flow (remove + clear selection + refresh; mechanic exists) |
| SpellWindow::cycle | 246 | JvmMwApp.java:1819 cycleSpellSelected | PARTIAL (forward spell cycle only; missing prev direction, enchanted items, stack-skip rule, paralyzed/knocked-down/attacking guards) |
| SpellWindow::onControllerButtonEvent | 305 | — | SKIPPED (controller) |
| SpellWindow::setActiveControllerWindow | 315 | — | SKIPPED (controller layout) |

Header-only annex: `getWindowIdForLua` — SKIPPED glue.

## spellmodel.cpp (198 lines, 8 functions)

Class `SpellModel` + row struct `Spell` (spellmodel.hpp:10). Pure list logic:
ST_Power/ST_Spell rows (cost/chance column for spells), WhenUsed/CastOnce
enchanted-item rows (cost/charge column; unequippable WhenUsed items with
empty equipment slots skipped), name/effect substring filter, stable sort
by type then name.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| (anon) sortSpells | 22 | — | MISSING (type then case-insensitive name) |
| SpellModel::SpellModel(actor, filter) | 34 | — | MISSING |
| SpellModel::SpellModel(actor) | 40 | — | MISSING |
| SpellModel::matchingEffectExists | 45 | — | MISSING (filter vs full magic-effect string incl. skill/attribute) |
| SpellModel::update | 71 | actor/Spells.java:41-106 (list/selection state only) | MISSING (row building, filter, cost/charge columns; mechanics spellCost/castChance/effectiveEnchantmentCastCost/enchantmentCharge exist in MagicRules) |
| SpellModel::getItemCount | 172 | — | MISSING |
| SpellModel::getSelectedIndex | 177 | actor/Spells.java:104 selectedIndex | PARTIAL (spell-only selection index; no enchanted-item rows) |
| SpellModel::getItem | 191 | — | MISSING (bounds-checked row access) |

Header-only annex: `Spell` struct default ctor (spellmodel.hpp:28) — SKIPPED (data holder).

## spellview.cpp (455 lines, 21 functions)

Class `SpellView` (MyGUI list widget over SpellModel): group headers
Powers/Spells/Magic Item (+ Cost/Chance or Cost/Charge), name + count suffix,
right-aligned cost column, selected highlighting, spell/enchanted-item tooltips.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| SpellView::LineInfo::LineInfo | 22 | — | SKIPPED (row data holder) |
| SpellView::initialiseOverride | 30 | — | SKIPPED (MyGUI widget init) |
| SpellView::registerComponents | 41 | — | SKIPPED (MyGUI factory registration) |
| SpellView::setModel | 46 | — | MISSING (takes model, full update) |
| SpellView::getModel | 52 | — | MISSING |
| SpellView::setShowCostColumn | 57 | — | MISSING (toggle cost column) |
| SpellView::setHighlightSelected | 66 | — | MISSING |
| SpellView::update | 75 | — | MISSING (build grouped rows with skins/tooltips) |
| SpellView::incrementalUpdate | 144 | — | MISSING (cheap per-frame refresh; full rebuild on structural change) |
| SpellView::layoutWidgets | 198 | — | MISSING as requirement (two-column split, canvas size); MyGUI sizing itself SKIPPED |
| SpellView::addGroup | 238 | — | MISSING as requirement (group header + separator rows); widget creation SKIPPED |
| SpellView::setSize | 270 | — | SKIPPED (MyGUI sizing hook) |
| SpellView::setCoord | 278 | — | SKIPPED (MyGUI sizing hook) |
| SpellView::adjustSpellWidget | 286 | — | MISSING as requirement (tooltip tagging ItemPtr vs Spell); widget wiring SKIPPED |
| SpellView::getSpellModelIndex | 305 | — | SKIPPED (widget user-string plumbing) |
| SpellView::onSpellSelected | 310 | — | MISSING (fire selection event with model index) |
| SpellView::onMouseWheelMoved | 315 | — | SKIPPED (scroll offset) |
| SpellView::resetScrollbars | 324 | — | SKIPPED (scroll reset plumbing) |
| SpellView::setActiveControllerWindow | 329 | — | SKIPPED (controller) |
| SpellView::onControllerButton | 336 | — | SKIPPED (controller) |
| SpellView::updateControllerFocus | 418 | — | SKIPPED (controller) |

Header-only annex: `SpellView()` ctor (spellview.hpp:31) — SKIPPED.

## spellicons.cpp (169 lines, 3 functions)

Class `SpellIcons`: active-effect icon strip for the magic window
(one icon per effect id, position-ordered, fade near expiry via
`fMagicStartIconBlink`, tooltip text = source display name + skill/attribute
suffix + magnitude display + optional duration).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| (anon) createIcon | 29 | ui/HudScreen.java:190 (icon texture cache) | SKIPPED (MyGUI ImageBox factory; texture caching already exists) |
| (anon) printEffectMagnitude | 50 | — | MISSING (MDT_None/TimesInt/Percentage/Feet/Level/Points formatting; pure logic) |
| SpellIcons::updateWidgets | 88 | ui/HudScreen.java:213 setSelectedSpell | PARTIAL (single selected-spell icon only; no active-effect strip, stacking, fade, or tooltips) |

Header-only annex: none beyond the class declaration.

## IMPLEMENTATION

Ownership rule applied: this chunk creates only NEW files below. Edits to
existing shared files are listed separately as integrator tasks and are not
designed into chunk files. Chunk screens expose listener/callback interfaces
so the integrator (and the itemselection chunk's picker) can be wired in
without editing chunk screens.

### New Java files to create (chunk-owned, 21)

UI screens/widgets (`core/src/main/java/io/github/jvmmw/ui/`):
1. `SpellCreationScreen.java` — SpellCreationDialog: name edit, magicka cost,
   success chance, price, player gold, Buy/Cancel; owns EffectEditorWidget in
   Spellmaking mode. Buy validation delegated to SpellMakingRules.
2. `EnchantingScreen.java` — EnchantingDialog: item + soul-gem slots, name,
   points/max, charge, chance, cast cost, price, type cycle button,
   Buy/Create; EffectEditorWidget in Enchanting mode; NPC-buy vs self-enchant
   modes via `open(merchanter, gemOrNull)` overloads mirroring setPtr.
3. `EffectEditorWidget.java` — EffectEditorBase shared part: available-effects
   list (built by SpellMakingRules.knownEffects), used-effects list, add/edit
   flow, 8-effect cap, one-type guard, TargetSkill/TargetAttribute pick
   callbacks (listener interface; integrator supplies picker dialogs).
4. `EffectEditPanel.java` — EditEffectDialog as modal panel: range cycle,
   magnitude min/max, duration, area sliders with the min<=max clamp and
   flag-driven box visibility; fires added/modified/removed callbacks.
5. `AlchemyScreen.java` — AlchemyWindow: ingredient item view with ByName/
   ByEffect filter, 4 ingredient slots, 4 apparatus slots, brew count
   stepper, name edit, created-effects preview (known greyed), Create/Cancel.
6. `SpellBuyingScreen.java` — SpellBuyingWindow: sorted purchasable list with
   prices, affordable/disabled styling, gold label, buy on click.
7. `MerchantRepairScreen.java` — MerchantRepair: damaged weapon/armor list
   with prices, gold label, repair on click (delegates price to RepairRules).
8. `RepairScreen.java` — Repair: tool slot (uses/quality labels), repairable
   item list with health bars, click to repair.
9. `RechargeScreen.java` — Recharge: gem slot (charge label), enchant-charge
   item list, click to recharge.
10. `SoulGemScreen.java` — SoulgemDialog: two-button prompt (Recharge /
    Enchant); result via listener, integrator pushes the chosen screen.
11. `TrainingScreen.java` — TrainingWindow: best-3 skill options with prices,
    gold label, train click with message-on-refusal, progress state while the
    integrator's 2h timer runs.
12. `SpellListScreen.java` — SpellWindow + SpellView: filter edit, grouped
    Powers/Spells/Magic Item rows with cost column, count suffixes, delete
    button, Shift-click delete, active-effects strip host. Cycle logic lives
    in SpellListModel.nextIndex (pure) for the integrator's key handling.
13. `ActiveEffectsStrip.java` — SpellIcons: horizontal icon strip over the
    player's live EffectInstances (deduped by effect, fade near expiry),
    text built by EffectDisplayText.

Pure-logic rules (`core/src/main/java/io/github/jvmmw/esm/` unless noted) —
all headless-unit-testable, no libGDX types:
14. `SpellMakingRules.java` — knownEffects(spells, byIndex, mode) with
    AllowSpellmaking/AllowEnchanting flag filter + dedupe + name sort;
    defaultLine(mgef, constant) and nextRange(line, mgef, constant) range
    validity; spellCost(lines) replicating notifyEffectsChanged order
    (per line max(1, PlayerSpell cost), target lines x1.5 after adding);
    price(cost, mult) with fSpellMakingValueMult + floor 1; buy validation
    enum (NO_EFFECTS/NO_NAME/ZERO_COST/NO_GOLD/OK).
15. `EnchantingRules.java` — port of MWMechanics::Enchanting queries used by
    the dialog: points/max value, gem charge, chance, price, cast-cost
    (via MagicRules.effectiveEnchantmentCastCost), cast-style cycling per
    item type, create() success roll + effect assembly. Implementation must
    read `mwmechanics/enchanting.cpp` (out of this audit's file scope).
16. `AlchemyRules.java` — port of MWMechanics::Alchemy queries used by the
    window: ingredient add/remove, apparatus tiers, listEffects with
    known-by-skill gating (MagicRules.rollIngredientEffect already ported),
    effectsDescription, suggestPotionName, countPotionsToBrew, create()
    result enum. Implementation must read `mwmechanics/alchemy.cpp`.
17. `RepairRules.java` — merchant price formula (from merchantrepair.cpp:69-83,
    fRepairMult), repairable/tool predicates, tool repair amount (port
    MWMechanics::Repair::repair from mwmechanics/repair.cpp).
18. `RechargeRules.java` — rechargeItem(item, gem) gem-spending transfer
    (port mwmechanics/recharge.cpp gem overload; timed tick already in
    MagicRules.rechargedCharge), charged-soulstone predicate.
19. `TrainingRules.java` — best-3 trainer skills (stable top-3 by
    base-or-modified per setting), price = playerBase*iTrainingMod floored
    at 1, refusal reasons (trainer not better / at governing attribute).
20. `EffectDisplayText.java` — printEffectMagnitude port: MDT formatting
    (None/TimesInt x0.1 with 1 decimal/Percentage/Feet/Level(s)/Point(s))
    + duration suffix builder.
21. `actor/SpellListModel.java` — SpellModel port: rows for powers/spells
    (cost/chance) and WhenUsed/CastOnce enchanted items (cost/charge,
    unequippable-skip rule), case-insensitive name+effect filter, stable
    sort, selected/active/count flags, nextIndex for cycle incl. the
    enchanted-stack skip rule. Inputs are plain snapshots (spell ids +
    records, inventory instances + enchant records, selected ids).

### Tests to add (chunk-owned, under core/src/test/java/io/github/jvmmw/)

- `esm/SpellMakingRulesTest.java` — range cycling skips disallowed ranges;
  constant forces self + hides duration; cost accumulates target x1.5 in
  line order; price floor; validation enum order (effects before name
  before cost before gold, matching onBuyButtonClicked).
- `esm/EnchantingRulesTest.java` — cast-style cycle respects item
  equippability; points cap refusal; 0-charge gem refusal; price only in
  NPC mode.
- `esm/AlchemyRulesTest.java` — <2 ingredients and no-mortar results;
  apparatus tier drops gated effects; countPotionsToBrew limited by scarcest
  ingredient; suggested name from first ingredient.
- `esm/RepairRulesTest.java` — merchant price formula incl. max(1,...)
  floors; full-health items excluded; tool uses decrement.
- `esm/RechargeRulesTest.java` — partial transfer caps at max charge;
  gem soul decreases; empty gem predicate.
- `esm/TrainingRulesTest.java` — best-3 stable ordering with ties by skill
  order; price uses player base (not trainer); both refusal branches.
- `actor/SpellListModelTest.java` — type/name sort; filter matches effect
  names; CastOnce row is 100/100 inactive; unequippable WhenUsed skipped;
  cycle skips stacking enchanted duplicates; selected index -1 case.
- `esm/EffectDisplayTextTest.java` — each MDT branch incl. singular/plural
  Level/Point and TimesInt formatting.

Existing tests reused: MagicRulesTest (cost/chance/charge), SpellsTest,
BarterRulesTest (buyPrice for service offers).

### Integrator tasks (shared-file edits — NOT chunk-owned, 10)

1. `JvmMwApp.java`: instantiate the 10 chunk screens, `uiStack.push(...)` on
   station activation (alchemy/spellmaking/enchanting altars via existing E
   activation) and on dialogue service choices; wire screen listeners to
   game state. UiStack itself needs no edit (push/pop/Esc already generic).
2. `JvmMwApp.java`: service gold moves — deduct player gold and credit
   `merchantGoldStore` on spell buy, spellmaking, training, merchant repair,
   NPC enchanting; pass prices through BarterRules.buyPrice (the Java
   getBarterOffer equivalent) instead of raw formula prices.
3. `JvmMwApp.java`: applying results — generated spell into `loadedCell.spells`
   + `knownSpells.add`; generated enchantment/potion records onto inventory
   instances; delete-spell inherent guard (race powers via EsmRace.powers);
   training 2h time advance + skill level-up (PlayerStats) after TrainingScreen
   confirms.
4. `JvmMwApp.java` + `InventoryScreen.java` listener: route REPA tool use to
   RepairScreen and filled soul-gem use to SoulGemScreen (then RechargeScreen
   or EnchantingScreen per choice); expose per-instance charge/health rows.
5. `DialogueScreen.java`: add service entries (Train / Spells to Buy / Repair
   / Enchant Item) driven by EsmNpc.services bits alongside the existing
   Barter label (`JvmMwApp.openDialogue:3004` pattern; services bitfield is
   parsed, EsmNpc.java:41).
6. `HudScreen.java`: mount ActiveEffectsStrip beside the spell box
   (setSelectedSpell stays for the box; strip reads player effects per frame).
7. Modal message/confirm infra: Java has no MessageBox/ConfirmationDialog
   (coverage_mwgui.md messagebox/confirmationdialog rows). Integrator either
   adds a shared modal screen (needed for SoulGemScreen buttons, delete-spell
   confirm, service refusal texts) or approves chunk screens' inline status
   labels as the substitute.
8. Item picker wiring: chunk screens (Repair/Recharge/Enchanting/Alchemy
   apparatus) emit pick requests via listener interfaces; integrator connects
   the itemselection chunk's picker screen (filters: OnlyEnchantable,
   OnlyChargedSoulstones, OnlyRepairable, OnlyRepairTools, OnlyRechargable,
   OnlyIngredients, OnlyAlchemyTools+type, OnlyChargedSoulstones).
9. `EsmFile.java`/`EsmObject.java` parse edits: capture AADT type (apparatus)
   and quality (repair tool) — currently skipped at EsmFile.java:741-749
   (`skip(8)`); add fields the chunk rules classes read.
10. `ItemInstance.java`: add per-instance soul (gem creature ref) field —
    required by Recharge/Enchanting; note instances are pooled per record
    (ItemInstance.java:16-19), so true per-unit gem state may need the
    counted-inventory rebuild first (see Inputs).

## Inputs Java cannot supply yet

- AADT type+quality: `EsmFile.java:745` skips both; `EsmObject` has no
  apparatus-type or repair-quality field. Blocks Alchemy apparatus slots/
  tiers and RepairScreen quality label + repair amount.
- Magic-effect capability bits: `MagicRules` names only NoMagnitude/
  NoDuration/Harmful/AppliedOnce/NonRecastable flags. CastSelf/CastTouch/
  CastTarget, AllowSpellmaking/AllowEnchanting, TargetSkill/TargetAttribute
  bit values exist inside raw `EsmMagicEffect.flags` but are unnamed in Java;
  chunk rules must define them from loadmgef. `magnitudeDisplayType` (MDT)
  is not parsed into `EsmMagicEffect` at all — blocks EffectDisplayText
  branch selection.
- GMSTs: no GMST parser; MagicRules hardcodes vanilla defaults. Missing
  values used here: fSpellMakingValueMult, fSpellValueMult, fRepairMult,
  iTrainingMod, fMagicStartIconBlink (fade time).
- Soul gems: `ItemInstance` has no soul field and inventories pool one
  instance per record id, so per-gem soul/charge identity (Recharge,
  Enchanting, SoulGemScreen) cannot be represented faithfully yet.
  `EsmCreature.soul` (soul value) IS parsed (EsmFile.java:912).
- Generated records: no ESM-store insert in Java; `loadedCell.spells` /
  `enchants` are parse-result maps. Created spells/enchantments/potions
  must be synthesized as EsmSpell/EsmEnchantment/EsmObject instances by
  the integrator (shapes exist and are mutable).
- Birthsign: player birthsign and its powers are not parsed/stored in Java
  (player spells are hardcoded seeds, JvmMwApp.java:235-238) — blocks the
  delete-spell inherent guard's birthsign branch and true known-spell
  seeding (race/class/birthsign) for SpellListModel/SpellMakingRules.
  Race powers DO exist (`EsmRace.powers`, EsmNpc.race).
- NPC trainer data: `EsmNpc.skills` int[27] exists but the 12-byte NPDT
  form derives values from class/race/level later (EsmNpc.java:47-48) —
  best-3 accuracy limited until derivation lands. Merchant spell lists DO
  exist (`EsmNpc.spells`).
- Mechanics formulas outside this audit's files: MWMechanics::Alchemy,
  ::Enchanting, ::Repair::repair, rechargeItem(gem), and
  getBarterOffer-equivalent service pricing must be ported from
  mwmechanics/*.cpp during implementation (signatures inventoried above;
  bodies not audited here). Java has the leaf math: MagicRules.effectCost/
  spellCost/castChance/potionValue/enchantmentCharge/spendEnchantmentCharge/
  rechargedCharge/rollIngredientEffect, BarterRules.buyPrice.
- Shared UI absent (other chunks/integrator): item-selection picker,
  count dialog, tooltips (spell/item/skill hover text used by
  SpellBuying/SpellView/Training/Alchemy), message/confirmation modals,
  text entry for spell/potion/enchant names (chunk screens use libGDX
  TextField directly — no shared dialog needed).
- Text: all `#{...}` game-setting strings and sounds ("Menu Click",
  "potion success", etc.) have no Java string/sound table yet; chunk
  screens will need a GMST-string lookup supplied by the integrator or
  hardcoded English fallbacks as in existing screens.



