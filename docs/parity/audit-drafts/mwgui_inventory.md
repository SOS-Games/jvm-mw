# mwgui-inventory — function-level audit (OpenMW @ f4bec41 vs JVM-MW Java)

Chunk: inventory / containers / companions / item models / drag-and-drop / tooltips / item view.
OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (read-only at `D:\coding\morrowind\openmw\apps\openmw\mwgui`).
File-level statuses already exist in `docs/parity/coverage_mwgui.md`; this pass is function-level only.

## Method

- Mechanically extracted every `Class::method` definition in the 15 scoped `.cpp` files
  (PowerShell regex `^\s*[\w:<>,\*& ]*?(Class)::(\w+)\s*\(` per owner class), then read every body.
- Added 10 definitions the regex cannot see: `operator==` and anonymous-namespace helpers.
- For each function, searched the Java tree and **opened candidate bodies** before claiming coverage.
  Java files opened in full: `ui/InventoryScreen.java` (188 lines), `ui/LootScreen.java` (132),
  `ui/BarterScreen.java` (271), `esm/EquipRules.java` (299), `esm/BarterRules.java`, `esm/UseRules.java`,
  `esm/ItemInstance.java`, `esm/EsmObject.java`, `render/ContainerOpen.java`, `ui/UiScreen.java`, `ui/UiStack.java`.
  `JvmMwApp.java` (4933 lines) read at every inventory/loot/barter section (lines 815-855, 1869-1883,
  2620-2829, 3023-3345, 3859-4038). Whole-tree searches for `companion|pickpocket|tooltip|drag|borrow|sortfilter`
  returned no UI hits (only `ItemInstance.enchantCharge` / soul-effect constants elsewhere).

## Tally

**functions inventoried=258 PORTED=3 PARTIAL=67 MISSING=132 SKIPPED=56**

| OpenMW file | n | PORTED | PARTIAL | MISSING | SKIPPED |
|---|---:|---:|---:|---:|---:|
| inventorywindow.cpp | 47 | 1 | 17 | 13 | 16 |
| inventoryitemmodel.cpp | 11 | 0 | 8 | 3 | 0 |
| itemmodel.cpp | 20 | 0 | 3 | 14 | 3 |
| containeritemmodel.cpp | 14 | 0 | 8 | 6 | 0 |
| companionitemmodel.cpp | 6 | 0 | 0 | 6 | 0 |
| companionwindow.cpp | 20 | 0 | 0 | 12 | 8 |
| sortfilteritemmodel.cpp | 19 | 0 | 0 | 18 | 1 |
| itemview.cpp | 15 | 0 | 7 | 1 | 7 |
| itemwidget.cpp | 11 | 0 | 2 | 6 | 3 |
| tooltips.cpp | 30 | 0 | 1 | 27 | 2 |
| draganddrop.cpp | 6 | 0 | 0 | 6 | 0 |
| itemselection.cpp | 8 | 0 | 0 | 7 | 1 |
| container.cpp | 20 | 1 | 7 | 4 | 8 |
| itemchargeview.cpp | 15 | 0 | 1 | 8 | 6 |
| tradeitemmodel.cpp | 16 | 1 | 13 | 1 | 1 |

Statuses: **PORTED** = opened Java body does the same job. **PARTIAL** = counterpart exists, gap named.
**MISSING** = no Java counterpart. **SKIPPED** = framework glue (MyGUI factories, SDL controller menus,
window persistence, RTT preview sizing, lifecycle forwarding) with no Java analogue to build.

## Java baseline (what exists today)

- `ui/InventoryScreen.java`: text-row list (label + worn marker + Equip/Unequip/Use/Read buttons), rebuilt
  on open and after each action (`show`, line 112); static `summarize` grouping (line 175).
- `JvmMwApp.inventoryRows()` (line 3099): groups `playerLoot` (one id string per unit) by lowercase id,
  sets wornUnits/canEquip/canUse/canRead via `EquipRules` + `UseRules` + broken check.
  `equipFromInventory` (3216), `unequipFromInventory` (3225), `useFromInventory` (3240, potion/ingredient
  only), `readFromInventory` (3286), `pruneWorn` (3130), `refreshAvatarDressing` (3186).
- `ui/LootScreen.java` + `JvmMwApp.openLootPane/refreshLootPane` (3063/3073) + `render/ContainerOpen.take/takeAll`
  (149/162): whole-entry-per-row take, Take All, close animation. No put-back, no counts, no drag.
- `esm/EquipRules.java`: slot mapping, ring order, shield/two-handed swap, prune — well tested
  (`EquipRulesTest`). This chunk does not re-audit it except where windows call it.
- Barter piles in `JvmMwApp` (173-174, 2638-2821): `buyPile`/`sellPile` maps already implement most of
  `TradeItemModel` borrowing (see tradeitemmodel.cpp table).
- No Java anywhere in scope: companion window/model, pickpocket, count dialog, item-transfer (Alt-click),
  drag-and-drop, tooltips, sort/filter, item icons in inventory rows, charge/health bars, dispose-corpse.

## itemmodel.cpp (20)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ItemStack::ItemStack(base, creator, count)` | 12-24 | `esm/ItemInstance.java:33` | PARTIAL — pooled per-record instance; no creator, count, type, Bound flag |
| `ItemStack::ItemStack()` | 26-32 | — | SKIPPED — empty sentinel; Java uses null/id checks |
| `operator==(ItemStack, ItemStack)` | 34-54 | `JvmMwApp.java:3101` grouping | PARTIAL — stacks by lowercase id only; no `stacks()` charge/soul/enchant checks |
| `ItemModel::ItemModel()` | 56 | — | SKIPPED — empty base ctor |
| `ItemModel::moveItem` | 58-65 | `render/ContainerOpen.java:149` | PARTIAL — whole-entry take only; no partial count, copy-vs-transfer, autoEquip |
| `ItemModel::allowedToUseItems` | 67-70 | — | MISSING — no theft/use permission query anywhere |
| `ItemModel::onDropItem` | 72-75 | — | MISSING — hook only; no drop validation in Java |
| `ItemModel::onTakeItem` | 77-80 | — | MISSING — no itemTaken callback on take |
| `ProxyItemModel::allowedToUseItems` | 82-85 | — | MISSING — no proxy model class |
| `ProxyItemModel::copyItem` | 87-90 | — | MISSING |
| `ProxyItemModel::removeItem` | 92-95 | — | MISSING |
| `ProxyItemModel::mapToSource` | 97-107 | — | MISSING — rows rebuilt fresh; no index translation |
| `ProxyItemModel::mapFromSource` | 109-119 | — | MISSING |
| `ProxyItemModel::getIndex` | 121-124 | — | MISSING — Java looks up by id string directly |
| `ProxyItemModel::setSourceModel` | 126-129 | — | MISSING |
| `ProxyItemModel::onClose` | 131-134 | — | SKIPPED — lifecycle forwarding glue |
| `ProxyItemModel::onDropItem` | 136-139 | — | MISSING |
| `ProxyItemModel::onTakeItem` | 141-144 | — | MISSING |
| `ProxyItemModel::addItem` | 146-149 | — | MISSING |
| `ProxyItemModel::usesContainer` | 151-154 | — | MISSING |

## inventoryitemmodel.cpp (11)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `InventoryItemModel::InventoryItemModel(actor)` | 19-22 | `JvmMwApp.java` `playerLoot` field | PARTIAL — global id list, no per-actor model object |
| `InventoryItemModel::getItem` | 24-31 | `ui/InventoryScreen.java:54` `Row` | PARTIAL — row by id; no bounds-throw contract |
| `InventoryItemModel::getItemCount` | 33-36 | `JvmMwApp.java:3105` | PARTIAL — counts-map size stands in |
| `InventoryItemModel::getIndex` | 38-48 | `JvmMwApp.java:3106` | PARTIAL — id grouping; no stack-equality search |
| `InventoryItemModel::addItem` | 50-55 | `JvmMwApp.java:831, 3863` | PARTIAL — appends units; no different-container guard, no autoEquip |
| `InventoryItemModel::copyItem` | 57-65 | — | MISSING — Java never copies a stack to a new ref |
| `InventoryItemModel::removeItem` | 67-95 | `JvmMwApp.java:3193` `consumeLootUnit` | PARTIAL — removes 1 unit, bool result; no count, throw, or re-equip search |
| `InventoryItemModel::moveItem` | 97-106 | `render/ContainerOpen.java:149` | PARTIAL — whole-entry move; Bound-item refusal absent (no Bound flag) |
| `InventoryItemModel::update` | 108-132 | `JvmMwApp.java:3099` `inventoryRows` | PARTIAL — rebuild incl. wornCount; no `showsInInventory` filter, no Equipped stack type |
| `InventoryItemModel::onTakeItem` | 134-144 | — | MISSING — no itemTaken/theft callback when looting live actors |
| `InventoryItemModel::usesContainer` | 146-149 | — | MISSING |

## containeritemmodel.cpp (14)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `stacks(left, right)` (anon) | 20-36 | `JvmMwApp.java:3077` | PARTIAL — entries pre-grouped by id; no charge/soul stacking |
| `ContainerItemModel::ContainerItemModel(sources, worldItems)` | 42-55 | `render/ContainerOpen.java:118` | PARTIAL — contents copy per placement; no multi-source/world items |
| `ContainerItemModel::ContainerItemModel(source)` | 57-62 | `render/ContainerOpen.java:136` `corpse` | PARTIAL — same copy mechanism for corpses |
| `ContainerItemModel::allowedToUseItems` | 64-75 | — | MISSING — LootScreen opens any container without permission check |
| `ContainerItemModel::getItem` | 77-84 | `ui/LootScreen.java:102` | PARTIAL — index into labels; no bounds throw |
| `ContainerItemModel::getItemCount` | 86-89 | `JvmMwApp.java:3078` | PARTIAL — contents size stands in |
| `ContainerItemModel::getIndex` | 91-101 | `JvmMwApp.java:3078` | PARTIAL — per-entry labels; no stack search |
| `ContainerItemModel::addItem` | 103-110 | — | MISSING — Java never puts items into a container |
| `ContainerItemModel::copyItem` | 112-120 | — | MISSING |
| `ContainerItemModel::removeItem` | 122-161 | `render/ContainerOpen.java:149` `take` | PARTIAL — removes whole entry; no partial count, restocking qty, world-item delete |
| `ContainerItemModel::update` | 163-216 | `JvmMwApp.java:3073` `refreshLootPane` | PARTIAL — labels rebuilt; no cross-source stack merge, no showsInInventory filter |
| `ContainerItemModel::onDropItem` | 217-253 | — | MISSING — no organic/capacity check (and no put-back path) |
| `ContainerItemModel::onTakeItem` | 255-270 | — | MISSING — no itemTaken callback |
| `ContainerItemModel::usesContainer` | 272-280 | — | MISSING |

## companionitemmodel.cpp (6)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `modifyProfit(actor, diff)` (anon) | 8-17 | — | MISSING — script local `minimumprofit` untouched in Java |
| `CompanionItemModel::CompanionItemModel` | 23-26 | — | MISSING — no companion model |
| `CompanionItemModel::addItem` | 28-34 | — | MISSING — no profit credit on give |
| `CompanionItemModel::copyItem` | 36-42 | — | MISSING |
| `CompanionItemModel::removeItem` | 44-50 | — | MISSING — no profit debit on take |
| `CompanionItemModel::hasProfit` | 52-58 | — | MISSING |

## companionwindow.cpp (20)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `getProfit(actor)` (anon) | 29-37 | — | MISSING |
| `CompanionWindow::CompanionWindow` | 44-71 | — | MISSING — no CompanionScreen exists |
| `CompanionWindow::onItemSelected` | 73-115 | — | MISSING — no count dialog, drag/transfer choice, Bound refusal |
| `CompanionWindow::onNameFilterChanged` | 117-121 | — | MISSING — no filter edit |
| `CompanionWindow::dragItem` | 123-126 | — | MISSING |
| `CompanionWindow::transferItem` | 128-131 | — | MISSING |
| `CompanionWindow::onBackgroundSelected` | 133-140 | — | MISSING |
| `CompanionWindow::setPtr` | 142-157 | — | MISSING — no companion carry list UI (NPC counts exist off-screen) |
| `CompanionWindow::onFrame` | 159-169 | — | SKIPPED — per-frame refresh glue; Java rebuilds on action |
| `CompanionWindow::updateEncumbranceBar` | 171-185 | — | MISSING — no companion encumbrance/profit labels |
| `CompanionWindow::onCloseButtonClicked` | 187-191 | — | MISSING — screen itself absent |
| `CompanionWindow::exit` | 193-206 | — | MISSING — negative-profit warning dialog absent |
| `CompanionWindow::onMessageBoxButtonClicked` | 208-216 | — | MISSING |
| `CompanionWindow::onReferenceUnavailable` | 218-221 | — | SKIPPED — reference-liveness glue, no Java system |
| `CompanionWindow::resetReference` | 223-229 | — | SKIPPED — same |
| `CompanionWindow::onInventoryUpdate` | 231-235 | — | SKIPPED — rebuild-on-action replaces updateNextFrame |
| `CompanionWindow::onOpen` | 237-240 | — | SKIPPED — UiStack push glue |
| `CompanionWindow::onClose` | 242-245 | — | SKIPPED — UiStack pop glue |
| `CompanionWindow::onControllerButtonEvent` | 247-267 | — | SKIPPED — no controller menus in Java UI |
| `CompanionWindow::setActiveControllerWindow` | 269-273 | — | SKIPPED — controller glue |

## sortfilteritemmodel.cpp (19)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `getTypeOrder(type)` (anon) | 32-63 | — | MISSING — no type ordering; rows keep first-seen order |
| `compareType` (anon) | 65-68 | — | MISSING |
| `Compare::operator()` (anon struct) | 70-172 | — | MISSING — no name/charge/condition/usage/value/weight tiebreaks |
| `SortFilterItemModel::SortFilterItemModel` | 179-186 | — | MISSING — no sort/filter model |
| `SortFilterItemModel::allowedToUseItems` | 188-191 | — | MISSING |
| `SortFilterItemModel::addDragItem` | 193-196 | — | MISSING — no drag state |
| `SortFilterItemModel::clearDragItems` | 198-201 | — | MISSING |
| `SortFilterItemModel::filterAccepts` | 203-336 | — | MISSING — no category/only-X/name/effect/apparatus filters |
| `SortFilterItemModel::getItem` | 338-345 | — | MISSING — unfiltered rows instead |
| `SortFilterItemModel::getItemCount` | 347-350 | — | MISSING |
| `SortFilterItemModel::setCategory` | 352-355 | — | MISSING |
| `SortFilterItemModel::setFilter` | 357-360 | — | MISSING |
| `SortFilterItemModel::setNameFilter` | 362-365 | — | MISSING |
| `SortFilterItemModel::setEffectFilter` | 367-370 | — | MISSING |
| `SortFilterItemModel::setApparatusTypeFilter` | 372-375 | — | MISSING |
| `SortFilterItemModel::update` | 377-405 | `ui/InventoryScreen.java:175` `summarize` | MISSING — grouping only; no drag subtraction or sort pass |
| `SortFilterItemModel::onClose` | 407-410 | — | SKIPPED — lifecycle forwarding glue |
| `SortFilterItemModel::onDropItem` | 412-415 | — | MISSING |
| `SortFilterItemModel::onTakeItem` | 417-420 | — | MISSING |

## itemview.cpp (15)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ItemView::ItemView` | 22-26 | `ui/InventoryScreen.java:76` | PARTIAL — ScrollPane+Table stand in; no icon grid |
| `ItemView::setModel` | 28-33 | `ui/InventoryScreen.java:112` `show` | PARTIAL — content replaced per show; no model object |
| `ItemView::initialiseOverride` | 35-44 | `ui/InventoryScreen.java:82` | SKIPPED — MyGUI glue; Java builds ScrollPane in ctor |
| `ItemView::layoutWidgets` | 46-100 | `ui/InventoryScreen.java:80` | PARTIAL — vertical text rows; gap: 42px column-flow icon layout |
| `ItemView::update` | 102-139 | `ui/InventoryScreen.java:112` | PARTIAL — rebuilds rows; gap: ItemWidgets, Equip/Barter states, count badges |
| `ItemView::resetScrollBars` | 141-149 | `ui/InventoryScreen.java:112` | PARTIAL — rebuild exists; gap: scroll offset never reset |
| `ItemView::onSelectedItem` | 151-155 | `ui/InventoryScreen.java:120` | PARTIAL — buttons dispatch actions; gap: click-to-drag/use semantics differ |
| `ItemView::onSelectedBackground` | 157-160 | — | MISSING — no background drop target |
| `ItemView::onMouseWheelMoved` | 162-169 | `ui/UiScreen.java:31` `hoverScrollFocus` | PARTIAL — vertical wheel only; gap: horizontal column scroll |
| `ItemView::setSize` | 171-177 | `ui/InventoryScreen.java:165` | SKIPPED — resize glue (`onResize`) |
| `ItemView::setCoord` | 179-185 | `ui/InventoryScreen.java:165` | SKIPPED — resize glue |
| `ItemView::registerComponents` | 187-190 | — | SKIPPED — MyGUI factory registration |
| `ItemView::setActiveControllerWindow` | 192-203 | — | SKIPPED — controller glue |
| `ItemView::onControllerButton` | 205-262 | — | SKIPPED — controller glue |
| `ItemView::updateControllerFocus` | 264-299 | — | SKIPPED — controller glue |

## itemwidget.cpp (11)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `getCountString(count)` (anon) | 20-50 | `ui/InventoryScreen.java:184` | PARTIAL — prints full `xN`; gap: k/m/b abbreviation thresholds |
| `ItemWidget::ItemWidget` | 57-64 | — | MISSING — no icon widget actor in inventory screens |
| `ItemWidget::registerComponents` | 66-70 | — | SKIPPED — MyGUI factory |
| `ItemWidget::initialiseOverride` | 72-94 | — | SKIPPED — MyGUI child-widget wiring |
| `ItemWidget::setControllerFocus` | 96-100 | — | SKIPPED — controller glue |
| `ItemWidget::setCount` | 102-107 | `JvmMwApp.java:3116` | PARTIAL — count in label text; gap: abbreviated badge form |
| `ItemWidget::setIcon(string)` | 109-120 | — | MISSING — rows are text-only; no icon texture set |
| `ItemWidget::setFrame` | 122-135 | — | MISSING — no menu_icon/_magic/_equip/_barter frames |
| `ItemWidget::setIcon(ptr)` | 137-152 | — | MISSING — no item icon path parsed; VFS fallback absent |
| `ItemWidget::setItem` | 154-219 | — | MISSING — icon+frame+state selection absent |
| `SpellWidget::setSpellIcon` | 221-236 | — | MISSING in this chunk — HUD spell icon exists at `JvmMwApp.java:1866` (other chunk) |

## draganddrop.cpp (6)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `DragAndDrop::DragAndDrop` | 19-27 | — | MISSING — no drag state holder |
| `DragAndDrop::startDrag` | 29-96 | — | MISSING — incl. immediate-to-player move quirk, ghost widget, pick-up sound |
| `DragAndDrop::drop` | 98-130 | — | MISSING — incl. Bound refusal `#{sBarterDialog12}`, put-down sound |
| `DragAndDrop::update` | 132-146 | — | MISSING — dragged count clamp absent |
| `DragAndDrop::onFrame` | 148-152 | — | MISSING — finish-at-zero logic absent |
| `DragAndDrop::finish` | 154-168 | — | MISSING |

## itemselection.cpp (8)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ItemSelectionDialog::ItemSelectionDialog` | 15-35 | — | MISSING — no picker dialog screen |
| `ItemSelectionDialog::exit` | 37-41 | — | MISSING — cancel event absent (generic UiStack.pop exists) |
| `ItemSelectionDialog::openContainer` | 43-51 | — | MISSING |
| `ItemSelectionDialog::setCategory` | 53-57 | — | MISSING |
| `ItemSelectionDialog::setFilter` | 59-63 | — | MISSING |
| `ItemSelectionDialog::onSelectedItem` | 65-69 | — | MISSING |
| `ItemSelectionDialog::onCancelButtonClicked` | 71-74 | — | MISSING — dialog absent |
| `ItemSelectionDialog::onControllerButtonEvent` | 76-84 | — | SKIPPED — controller glue |

## container.cpp (20)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ContainerWindow::ContainerWindow` | 37-67 | `ui/LootScreen.java:45` | PARTIAL — title/list/TakeAll/Close; gap: no drop target, dispose button, draggable window |
| `ContainerWindow::onItemSelected` | 69-110 | `ui/LootScreen.java:110` | PARTIAL — Take button takes whole entry; gap: count dialog, shift/ctrl, drag, Bound message |
| `ContainerWindow::dragItem` | 112-123 | — | MISSING |
| `ContainerWindow::transferItem` | 125-136 | `render/ContainerOpen.java:149` | PARTIAL — instant take is the only path; gap: Alt-click distinction, theft callback, sound |
| `ContainerWindow::dropItem` | 138-147 | — | MISSING — no put-into-container |
| `ContainerWindow::onBackgroundSelected` | 149-153 | — | MISSING |
| `ContainerWindow::setPtr` | 155-193 | `JvmMwApp.java:3063` `openLootPane` | PARTIAL — opens by title/contents; gap: pickpocket-vs-loot model choice, invalid-arg throw |
| `ContainerWindow::resetReference` | 195-201 | `ui/LootScreen.java:95` `onExit` | PARTIAL — `onPaneClosed` clears `lootPlaced`; gap: model/view nulling |
| `ContainerWindow::onOpen` | 203-206 | — | SKIPPED — ItemTransfer target registry glue |
| `ContainerWindow::onClose` | 208-222 | `JvmMwApp.java:3881` `onPaneClosed` | PARTIAL — close animation + clear; gap: model/mechanics onClose hooks |
| `ContainerWindow::onCloseButtonClicked` | 224-227 | `ui/LootScreen.java:66` | PORTED — Close pops the stack (`JvmMwApp.java:3874`) |
| `ContainerWindow::onTakeAllButtonClicked` | 229-278 | `ui/LootScreen.java:57` | PARTIAL — Take All moves all; gaps: unequip-first loop, per-item theft/sound break, OpenMW closes window (Java stays open on Empty) |
| `ContainerWindow::onDisposeCorpseButtonClicked` | 280-341 | — | MISSING — no dispose-corpse, death-counter, summon purge |
| `ContainerWindow::onReferenceUnavailable` | 343-346 | — | SKIPPED — reference-liveness glue |
| `ContainerWindow::onDeleteCustomData` | 348-352 | — | SKIPPED — custom-data deletion events absent |
| `ContainerWindow::getControllerButtons` | 354-361 | — | SKIPPED — controller glue |
| `ContainerWindow::onControllerButtonEvent` | 363-392 | — | SKIPPED — controller glue |
| `ContainerWindow::setActiveControllerWindow` | 394-398 | — | SKIPPED — controller glue |
| `ContainerWindow::onFrame` | 400-409 | — | SKIPPED — rebuild-on-action replaces updateNextFrame |
| `ContainerWindow::onInventoryUpdate` | 411-415 | — | SKIPPED — same |

## itemchargeview.cpp (15)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ItemChargeView::ItemChargeView` | 28-32 | — | MISSING — no charge/health list screen |
| `ItemChargeView::registerComponents` | 34-37 | — | SKIPPED — MyGUI factory |
| `ItemChargeView::initialiseOverride` | 39-48 | — | SKIPPED — MyGUI glue |
| `ItemChargeView::setModel` | 50-53 | — | MISSING |
| `ItemChargeView::setDisplayMode` | 55-59 | — | MISSING — Health vs EnchantmentCharge modes absent |
| `ItemChargeView::update` | 61-140 | — | MISSING — line reuse + caption sort absent (charge inputs exist: `CombatRules.itemHealthCurrent`, `MagicRules.rawEnchantCharge`) |
| `ItemChargeView::layoutWidgets` | 142-165 | — | MISSING — icon+bar rows absent |
| `ItemChargeView::resetScrollbars` | 167-176 | — | MISSING — scroll never reset on rebuild |
| `ItemChargeView::setSize` | 178-184 | — | SKIPPED — resize glue |
| `ItemChargeView::setCoord` | 186-192 | — | SKIPPED — resize glue |
| `ItemChargeView::updateLine` | 194-224 | — | MISSING — health/enchant bar values never shown in UI |
| `ItemChargeView::onIconClicked` | 226-229 | — | MISSING |
| `ItemChargeView::onMouseWheelMoved` | 231-238 | `ui/UiScreen.java:31` | PARTIAL — vertical ScrollPane wheel; gap: offset reset at top |
| `ItemChargeView::onControllerButton` | 240-260 | — | SKIPPED — controller glue |
| `ItemChargeView::updateControllerFocus` | 262-286 | — | SKIPPED — controller glue |

## tradeitemmodel.cpp (16)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `TradeItemModel::TradeItemModel` | 13-17 | `JvmMwApp.java:173` piles | PARTIAL — pile maps stand in; no source-model wrapper |
| `TradeItemModel::allowedToUseItems` | 19-22 | — | SKIPPED — constant-true hook, no Java analogue needed |
| `TradeItemModel::getItem` | 24-31 | `JvmMwApp.java:2643` | PARTIAL — row ids rebuilt in `refreshBarter`; no bounds throw |
| `TradeItemModel::getItemCount` | 33-36 | `JvmMwApp.java:2649` | PARTIAL — list/map sizes stand in |
| `TradeItemModel::borrowImpl` | 38-52 | `JvmMwApp.java:2695` `addToPile` | PARTIAL — merge +1 with availability guard; gap: count arg, stack identity |
| `TradeItemModel::unborrowImpl` | 54-73 | `JvmMwApp.java:2722` `removeFromPile` | PARTIAL — decrement/remove; gap: over-return throw replaced by index guard |
| `TradeItemModel::borrowItemFromUs` | 75-80 | `JvmMwApp.java:4001` `onSellRow` | PARTIAL — always 1 unit; gap: count dialog |
| `TradeItemModel::borrowItemToUs` | 82-87 | `JvmMwApp.java:3996` `onBuyRow` | PARTIAL — always 1 unit; gap: count dialog |
| `TradeItemModel::returnItemBorrowedToUs` | 89-93 | `JvmMwApp.java:4006` `onPileRow(true)` | PARTIAL — remove 1; gap: count arg |
| `TradeItemModel::returnItemBorrowedFromUs` | 95-99 | `JvmMwApp.java:4006` `onPileRow(false)` | PARTIAL — remove 1; gap: count arg |
| `TradeItemModel::adjustEncumbrance` | 101-114 | — | MISSING — barter pane shows no borrow-adjusted encumbrance |
| `TradeItemModel::updateBorrowed` | 116-133 | `JvmMwApp.java:2649` | PARTIAL — availability recomputed per refresh; gap: stale piles not clamped/erased |
| `TradeItemModel::abort` | 135-139 | `JvmMwApp.java:4016, 4025` | PORTED — Cancel and pane-close both clear both piles |
| `TradeItemModel::getItemsBorrowedToUs` | 141-144 | `JvmMwApp.java:2669` | PARTIAL — buy pile exposed as rows; no stack list |
| `TradeItemModel::transferItems` | 146-166 | `JvmMwApp.java:2791` `offerBarter` | PARTIAL — piles executed via `BarterRules.buy/sell`; gaps: moveItem auto-equip, mPreventMerchantEquipping |
| `TradeItemModel::update` | 168-227 | `JvmMwApp.java:2638` `refreshBarter` | PARTIAL — gold skip + borrowed subtraction mirror; gaps: canSell(services), Bound filter, per-stack equipped skip |

## tooltips.cpp (30)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `ToolTips::ToolTips` | 35-60 | — | MISSING — no tooltip actor/screen in Java UI |
| `ToolTips::setEnabled` | 62-65 | — | MISSING |
| `ToolTips::onFrame` | 67-70 | — | SKIPPED — frame-duration store glue |
| `ToolTips::update` | 72-319 | — | MISSING — hover delay, focus walking, all ToolTipTypes; Java has only `hoverScrollFocus` |
| `ToolTips::position` | 321-336 | — | MISSING — pure geometry (+32y, proportional x-shift, clamp/flip), implementable headless |
| `ToolTips::clear` | 338-351 | — | MISSING |
| `ToolTips::setFocusObject` | 353-358 | — | MISSING |
| `ToolTips::getToolTipViaPtr` | 360-383 | — | MISSING — per-class `getToolTipInfo` absent; Java shows names only |
| `ToolTips::checkOwned` | 385-395 | — | MISSING — no isAllowedToUse; owned skin absent |
| `ToolTips::createToolTip` | 397-642 | — | MISSING — caption/text/notes/effects/enchant-charge rendering absent |
| `ToolTips::toString(float)` | 644-653 | — | MISSING — `%.2f` trim helper; no tooltip strings exist |
| `ToolTips::toString(int)` | 655-658 | — | SKIPPED — `String.valueOf` idiom, no logic |
| `ToolTips::getWeightString` | 660-665 | — | MISSING — weight available (`EsmObject.weight`) but never formatted for items |
| `ToolTips::getPercentString` | 667-672 | — | MISSING |
| `ToolTips::getValueString` | 674-679 | — | MISSING — value available but not shown per item in inventory |
| `ToolTips::getMiscString` | 681-686 | — | MISSING |
| `ToolTips::getCountString` | 688-693 | `ui/InventoryScreen.java:184` | PARTIAL — `xN` labels; gap: tooltip `(N)` suffix form |
| `ToolTips::getSoulString` | 695-707 | — | MISSING — no soul-creature ref on soul gems in Java |
| `ToolTips::getCellRefString` | 709-746 | — | MISSING — no owner/faction/stolen/global per-ref data |
| `ToolTips::getDurationString` | 748-803 | — | MISSING — no duration formatter (effect durations exist as ints) |
| `ToolTips::toggleFullHelp` | 805-809 | — | MISSING |
| `ToolTips::getFullHelp` | 811-814 | — | MISSING |
| `ToolTips::setFocusObjectScreenCoords` | 816-820 | — | MISSING |
| `ToolTips::createSkillToolTip` | 822-839 | — | MISSING in this chunk (character-sheet chunk owns the sheet) |
| `ToolTips::createAttributeToolTip` | 841-854 | — | MISSING in this chunk |
| `ToolTips::createSpecializationToolTip` | 856-879 | — | MISSING in this chunk |
| `ToolTips::createBirthsignToolTip` | 881-930 | — | MISSING in this chunk |
| `ToolTips::createRaceToolTip` | 932-938 | — | MISSING in this chunk |
| `ToolTips::createClassToolTip` | 940-955 | — | MISSING in this chunk |
| `ToolTips::createMagicEffectToolTip` | 957-974 | — | MISSING — effect icon parsed (`EsmMagicEffect.icon`) but no tooltip builder |

## inventorywindow.cpp (47)

| OpenMW function | lines | Java location | status |
|---|---:|---|---|
| `isRightHandWeapon(item)` (anon) | 53-59 | `esm/EquipRules.java:89` `slotFor` | PARTIAL — slotFor identifies CarriedRight weapons; gap: no predicate over owned items |
| `getModeSettings(mode)` (anon) | 67-80 | — | SKIPPED — window-rect settings persistence glue |
| `InventoryWindow::InventoryWindow` | 83-159 | `ui/InventoryScreen.java:76` + `JvmMwApp.java:3897` | PARTIAL — title/list/Close only; gaps: avatar pane, filter buttons/edit, encumbrance bar, armor label, pin |
| `InventoryWindow::adjustPanes` | 161-168 | — | SKIPPED — MyGUI pane geometry glue |
| `InventoryWindow::updatePlayer` | 170-204 | `JvmMwApp.java:3089` `openInventoryPane` | PARTIAL — rebuild on open; gaps: model reuse preserving filters, preview rebuild |
| `InventoryWindow::clear` | 206-212 | — | SKIPPED — model lifecycle glue; Java screen persists |
| `InventoryWindow::toggleMaximized` | 214-231 | — | SKIPPED — window management glue |
| `InventoryWindow::setGuiMode` | 233-258 | `ui/UiStack.java:29` | PARTIAL — separate screens per mode vs one window switching modes |
| `InventoryWindow::getSortFilterModel` | 260-263 | — | MISSING — no sort model to hand out |
| `InventoryWindow::getTradeModel` | 265-268 | — | MISSING |
| `InventoryWindow::getModel` | 270-273 | — | MISSING — DragAndDrop/container take-all have no model to query |
| `InventoryWindow::onBackgroundSelected` | 275-279 | — | MISSING — no background drop |
| `InventoryWindow::onItemSelected` | 281-284 | `ui/InventoryScreen.java:120` | PARTIAL — buttons dispatch; gap: sort-index→source mapping |
| `InventoryWindow::onItemSelectedFromSourceModel` | 286-381 | `JvmMwApp.java:3216, 3240, 3286` | PARTIAL — equip/use/read one unit; gaps: count dialog + shift/ctrl/alt, trading branch, attacking-weapon guard, drag/transfer |
| `InventoryWindow::ensureSelectedItemUnequipped` | 383-414 | `JvmMwApp.java:3130` `pruneWorn` | PARTIAL — prune/unequip exist; gap: unequip-by-quantity + restack index fixup |
| `InventoryWindow::dragItem` | 416-421 | — | MISSING |
| `InventoryWindow::transferItem` | 423-428 | — | MISSING — no Alt-click instant transfer between windows |
| `InventoryWindow::sellItem` | 430-452 | `esm/BarterRules.java:229` `sell` | PARTIAL — immediate one-unit sale at offer; gaps: two-phase borrow, Barter-stack return, up-sound |
| `InventoryWindow::dropItem` | 454-465 | — | MISSING — no drop-to-world from inventory |
| `InventoryWindow::equipItem` | 467-484 | `JvmMwApp.java:3216` `equipFromInventory` | PARTIAL — equips one unit; gaps: drag-then-avatar flow, count>1 partial equip (Java Unequip button covers toggle) |
| `InventoryWindow::updateItemView` | 486-493 | `JvmMwApp.java:3122` `refreshInventoryPane` | PARTIAL — refresh exists; gap: spell-window refresh for enchanted items |
| `InventoryWindow::onOpen` | 495-511 | `JvmMwApp.java:3089` | PARTIAL — show+push+resize; gaps: filter-focus reset, transfer-target register |
| `InventoryWindow::onClose` | 513-516 | — | SKIPPED — transfer-target glue; UiStack pop generic |
| `InventoryWindow::onWindowResize` | 518-541 | `ui/InventoryScreen.java:165` `onResize` | SKIPPED — centering glue; rect persistence absent |
| `InventoryWindow::updateArmorRating` | 543-552 | — | MISSING display — `CombatRules.armorRating` computed for damage (`JvmMwApp.java:2232`), never labelled in inventory |
| `InventoryWindow::updatePreviewSize` | 554-562 | — | SKIPPED — RTT preview glue |
| `InventoryWindow::onNameFilterChanged` | 564-568 | — | MISSING — no filter edit box |
| `InventoryWindow::onFilterChanged` | 570-591 | — | MISSING — no All/Weapon/Apparel/Magic/Misc buttons |
| `InventoryWindow::onPinToggled` | 593-598 | — | SKIPPED — pin window glue |
| `InventoryWindow::onTitleDoubleClicked` | 600-608 | — | SKIPPED — window chrome glue |
| `InventoryWindow::useItem` | 610-692 | `JvmMwApp.java:3240` `useFromInventory` | PARTIAL — potion/ingredient + broken-weapon refusal (`playerItemBroken:3207`); gaps: script equip locals, canBeEquipped message, scroll/tool/light actions, partial-equip excess |
| `InventoryWindow::onAvatarClicked` | 694-729 | `ui/InventoryScreen.java:121` Unequip | PARTIAL — buttons cover equip/unequip; gap: preview-coordinate slot picking |
| `InventoryWindow::getAvatarSelectedItem` | 731-749 | — | MISSING — no preview slot picking (worn map could supply slot→item) |
| `InventoryWindow::updateEncumbranceBar` | 751-759 | `JvmMwApp.java:1870` | PARTIAL — encumbrance computed + HUD icon; gap: in-window bar/value, trade-borrow adjustment |
| `InventoryWindow::onFrame` | 761-780 | — | SKIPPED — per-frame refresh glue |
| `InventoryWindow::setTrading` | 782-785 | — | MISSING — barter is a separate pane; no trading flag on inventory |
| `InventoryWindow::dirtyPreview` | 787-792 | `JvmMwApp.java:3186` `refreshAvatarDressing` | PARTIAL — avatar re-dressed in world; gap: RTT preview + rating refresh |
| `InventoryWindow::notifyContentChanged` | 794-802 | `JvmMwApp.java:3122` | PARTIAL — pane+avatar refresh; gaps: spell window, worn constant-effect magic updates (`docs/inventory-equipment.md:27`) |
| `InventoryWindow::pickUpObject` | 804-872 | `JvmMwApp.java:829` | PARTIAL — activation pickup appends id; gaps: type allowlist, gold count×value, invisibility break, paralyzed/dead gates, itemTaken, Alt-vs-drag branch |
| `InventoryWindow::cycle` | 874-932 | — | MISSING — no weapon-cycle selection (whole-tree search: no cycle/switch-weapon code) |
| `InventoryWindow::rebuildAvatar` | 934-937 | `JvmMwApp.java:3186` | PORTED — worn set re-dressed (`rebuildPlayerAvatar`); in-world dressing instead of RTT preview |
| `InventoryWindow::onInventoryUpdate` | 939-943 | — | SKIPPED — updateNextFrame glue |
| `InventoryWindow::getPreviewViewportSize` | 945-952 | — | SKIPPED — RTT glue |
| `InventoryWindow::mapPreviewWindowToViewport` | 954-963 | — | SKIPPED — RTT glue (pure math; only feeds missing slot picking) |
| `InventoryWindow::getControllerButtons` | 965-996 | — | SKIPPED — controller glue |
| `InventoryWindow::onControllerButtonEvent` | 998-1075 | — | SKIPPED — controller glue |
| `InventoryWindow::setActiveControllerWindow` | 1077-1111 | — | SKIPPED — controller glue |

## IMPLEMENTATION

Ownership: this chunk creates **new files only**. Every edit to an existing shared file
(`JvmMwApp.java`, `UiStack.java`, `InventoryScreen.java`, `LootScreen.java`, `EsmObject.java`,
`EsmFile.java`, `ContainerOpen.java`) is listed under Integrator tasks and is **not** chunk work.
Codebase style to follow: pure rules return `boolean`/counts (no exceptions — cf. `EquipRules`,
`ContainerOpen.take`); screens are dumb (rows pushed in, clicks reported via Listener, rebuilt on
action, never per frame — cf. `InventoryScreen`, `LootScreen`, `BarterScreen`).

### New Java files to create (chunk-owned, 15)

Pure logic, `core/src/main/java/io/github/jvmmw/esm/` (headless-testable, no Gdx types):

1. `esm/ItemModel.java` — `ItemStack` value (recordId, count, type Normal/Equipped/Barter,
   enchanted/bound flags) + stacking key (id + enchant charge + soul key when inputs exist).
   Covers `ItemStack` ctors and `operator==`/`stacks` (id-only until per-unit inputs land).
2. `esm/ItemTransferRules.java` — partial-count `add/copy/remove/move` over
   `Map<String,Integer>` counts and `List<ContItem>` container contents; whole-vs-copy rule from
   `ItemModel::moveItem` (move ref when stack empties); companion profit adjust hook
   (`IntConsumer` for `minimumprofit`, gated by a `hasProfit` boolean input);
   `canDropIntoContainer(contents, item, count, organic, capacity, weightOf)` porting
   `ContainerItemModel::onDropItem` organic/capacity checks. Covers inventory/container/companion
   model add/copy/remove/move/update semantics.
3. `esm/TradeBorrow.java` — borrow piles extracted from `JvmMwApp` maps: `borrowFromUs/borrowToUs/
   returnToUs/returnFromUs(count)`, `updateBorrowed(actualCounts)` clamp, `adjustEncumbrance(float,
   weightOf)`, `abort()`, `borrowedToUs()` snapshot. Ports `TradeItemModel` borrow family.
4. `esm/ItemSortFilter.java` — `Compare` port (type order 32-63, then stack type, lowercase name,
   enchant charge % / constant-effect 101, condition, remaining usage, value, weight, refId) and
   `filterAccepts(...)` port (categories, OnlyIngredients name/effect mutual exclusion, OnlyEnchanted,
   OnlyChargedSoulstones, OnlyRepairTools, OnlyEnchantable incl. scroll rule, OnlyUsableItems via a
   `Predicate<EsmObject>` input, OnlyRepairable, OnlyRechargable, OnlyAlchemyTools+apparatus type,
   name substring). Inputs arrive as parameters (charge %, health, soul-present, enchanted flag).
5. `esm/ItemTooltipText.java` — `ToolTips` string builders (`toString(float/int)`, weight/percent/
   value/misc/count/soul/cellRef/duration strings) + `buildText(...)` returning caption/body/extra
   lines and effect/charge line data for one item, + static `position(x, y, w, h, viewW, viewH,
   mouseX)` geometry port. Duration units are English literals (Java UI has no l10n catalogue yet).

Screens/widgets, `core/src/main/java/io/github/jvmmw/ui/` (libGDX actors, `UiScreen` subclasses
where modal):

6. `ui/ItemWidget.java` — 42px icon cell: icon `Image` (with `textures\menu_icon[_magic][_equip|_barter]`
   frame drawable chosen by state+enchanted), count badge via static pure
   `countString(int, largeText)` port of the anon helper (k/m/b thresholds), `setItem(obj, state, count)`.
   Icon texture resolved from the new `EsmObject` icon input; falls back to a placeholder until parsed.
7. `ui/ItemView.java` — `ScrollPane` grid of `ItemWidget`s with column-flow layout (42px cells,
   `layoutWidgets` port), `setModel(List<ItemStack>)`, click + background-click listeners,
   horizontal wheel, `resetScrollBars()`. Wheel stays vertical-only simplification noted in table.
8. `ui/ItemChargeView.java` — line list (small icon + name + charge bar) for Health and
   EnchantmentCharge display modes; values from `ItemInstance` via injected accessors; click listener.
9. `ui/ItemTooltip.java` — hover tooltip actor: delay timer, `ItemTooltipText.position` placement,
   caption/body/effects/charge rendering, owned-tint flag input. Fed by `ItemView` hover.
10. `ui/CountDialog.java` — modal count picker (label, message, max, OK/Cancel with int result);
    required by every `onItemSelected` count>1 branch in inventory/container/companion windows.
11. `ui/DragAndDrop.java` — drag controller: owns ghost `ItemWidget` following the pointer,
    `startDrag(stack, count)`, `drop(target)`, `update()` count clamp, `finish()`; Bound-item refusal
    via a message callback. Immediate-to-player move quirk stays integrator-side (needs live models).
12. `ui/InventoryWindow.java` — full inventory window: title, worn-slot button column (paper-doll
    substitute for RTT preview picking; slot click = equip/unequip/use), filter buttons
    All/Weapon/Apparel/Magic/Misc, name-filter `TextField`, encumbrance bar + armor-rating labels,
    `ItemView`, `CountDialog` hook. Listener mirrors `onItemSelectedFromSourceModel` branches
    (use/equip, drop, transfer, sell-in-trading-mode flag).
13. `ui/ContainerWindow.java` — partner window: `ItemView` of container contents, Take All,
    Dispose Corpse (corpse mode only), Close; drag target + background drop. Replaces `LootScreen`
    once wired.
14. `ui/CompanionWindow.java` — companion contents `ItemView`, name filter, encumbrance bar,
    profit label, close-with-negative-profit confirm callback.
15. `ui/ItemSelectionDialog.java` — modal picker: label, `ItemView`, category/filter setters,
    select/cancel listeners (ports `itemselection.cpp`).

### Tests to add (new test files, chunk-owned)

- `core/src/test/java/io/github/jvmmw/esm/ItemModelTest.java` — stacking equality by id/charge key,
  stack type/flags from `EsmObject.enchantId`.
- `core/src/test/java/io/github/jvmmw/esm/ItemTransferRulesTest.java` — partial move empties vs copies,
  remove-too-many refusal, container partial take + put-back, organic/capacity drop refusals,
  companion profit credit/debit gated by hasProfit.
- `core/src/test/java/io/github/jvmmw/esm/TradeBorrowTest.java` — borrow/return counts, over-return
  refusal, `updateBorrowed` clamp+erase, encumbrance adjust clamped at 0, abort clears both piles.
- `core/src/test/java/io/github/jvmmw/esm/ItemSortFilterTest.java` — type order, name/charge/condition/
  value/weight tiebreaks, constant-effect charge 101, category matrix, each Only* filter, ingredient
  name+effect mutual exclusion, apparatus type filter.
- `core/src/test/java/io/github/jvmmw/esm/ItemTooltipTextTest.java` — float trim (`1.00`→`1`), zero
  suppression for weight/percent/value/misc, count `(N)` form, duration unit ladder, position()
  clamp/flip cases.
- `core/src/test/java/io/github/jvmmw/ui/ItemWidgetCountTest.java` — `countString` thresholds for both
  font-size branches (static pure method; no Gdx needed).

Existing coverage relied on, not edited: `EquipRulesTest`, `ContainerTakeTest`, `InventorySummarizeTest`.

### Existing Java files to edit — INTEGRATOR-OWNED (9 tasks, not chunk work)

1. `JvmMwApp.java` — construct and wire `InventoryWindow` (replacing `InventoryScreen` at line 3897),
   `ContainerWindow` (replacing `LootScreen` at line 3859), `CompanionWindow`, `ItemSelectionDialog`,
   `CountDialog`, `DragAndDrop`, `ItemTooltip`, `ItemChargeView`; push inventory + container windows
   together so drag/transfer between them works; Tab key toggles the new inventory window.
2. `JvmMwApp.java` — route inventory/loot/companion row actions through `ItemTransferRules` partial
   counts (equip/use/read/drop/transfer/take branches, count>1 via `CountDialog`, shift/ctrl/alt
   modifiers); add weapon-cycle key binding (`InventoryWindow::cycle`); drop-to-world spawning;
   `pickUpObject` gates at the activation site (line 829: type allowlist via `EsmObject.isTakeable`,
   paralyzed/knocked/dead checks, gold count×value).
3. `JvmMwApp.java` — replace `buyPile`/`sellPile` maps (lines 173-174) and their handlers
   (`addToPile` 2695, `removeFromPile` 2722, `refreshBarter` 2638, `offerBarter` 2740, cancel 4016)
   with `TradeBorrow` + `ItemSortFilter`; fix `BarterRules.sellableStock` worn handling to use worn
   counts per slot and add the services/Bound/equipped filters from `TradeItemModel::update`.
4. `JvmMwApp.java` — companion activation path: open `CompanionWindow` for companions, read/write the
   `minimumprofit` script local through the script-locals seam (feeds `ItemTransferRules` profit hook
   and the negative-profit exit confirm).
5. `ui/UiStack.java` — top-layer support so the drag ghost and tooltip render above the top modal
   (e.g. a dedicated drag/tooltip layer group added last to the container).
6. `ui/InventoryScreen.java` / `ui/LootScreen.java` — retire the old screens once the new windows are
   wired (remove construction and dead code; keep `InventoryScreen.summarize` only if still referenced).
7. `esm/EsmObject.java` — add fields: item icon path, soul-gem soul creature ref, apparatus type,
   scroll flag, container organic flag + capacity, light remaining-usage time, up/down sound ids.
   (Chunk-owned pure rules take these as parameters until then.)
8. `esm/EsmFile.java` — parse those fields from the item/container subrecords (icon TEX/ITEX per record
   kind, BNBK soul, AADT apparatus type, CNDT container flags/capacity, book scroll flag).
9. `render/ContainerOpen.java` — partial `take(placed, index, count)` and put-back that mutates
   `Placed.contents` in place (today only whole-entry `take`/`takeAll` at lines 149/162).

## Inputs Java cannot supply yet

- **Per-unit item identity.** `playerLoot` is one id string per unit (`JvmMwApp.java` field);
  `esm/ItemInstance.java:16-19` documents one pooled instance per record (two swords share condition
  and enchant charge). Blocks: `copyItem` restack semantics, Bound flag, per-stack charge in
  sort/compare and `ItemChargeView`, `removeItem` re-equip/restack index fixup, soul/owner per stack.
- **Item icon path.** `EsmObject` has no icon field (verified full field list, lines 39-94); only
  magic-effect icons parse (`EsmFile.java:1105` ITEX). Blocks `ItemWidget.setIcon(ptr)`, tooltip image.
- **Soul ref on soul gems.** No soul field on `EsmObject`/`ItemInstance` (creature soul *value* exists:
  `EsmCreature.java:38`). Blocks `ToolTips::getSoulString`, `Filter_OnlyChargedSoulstones`.
- **Owner/faction/stolen/global per-ref data.** Counts-based inventory carries none. Blocks
  `ToolTips::getCellRefString`, `checkOwned` owned tint, `allowedToUseItems`, `onTakeItem` theft.
- **Script locals.** No `minimumprofit` / `pcskipequip` / `onpcequip` read-write seam in this chunk's
  Java. Blocks companion profit and the `useItem` script branches.
- **Merchant services + canSell.** No services flags consulted when building barter stock
  (`BarterRules.sellableStock` approximates with worn-1). Blocks `TradeItemModel::update` filtering.
- **Container organic/capacity.** Not parsed into `EsmObject`. Blocks `ContainerItemModel::onDropItem`.
- **Class predicates.** No Java `showsInInventory` / `hasToolTip` equivalents (only
  `EsmObject.isTakeable` at line 97). Blocks model `update()` filtering and `pickUpObject` tooltip gate.
- **Apparatus type, scroll flag, light usage time.** Not on `EsmObject`. Blocks apparatus filter,
  enchantable-scroll rule, remaining-usage sort tiebreak.
- **l10n catalogue.** Java UI strings are English literals; OpenMW tooltip/message text uses `#{...}`
  keys and `Duration*` messages. `ItemTooltipText` uses literals until a catalogue exists.
- **UI sounds.** No up/down sound ids on items and no play-in-UI calls in the opened screens. Blocks
  drag/drop/sell/take sounds (chunk callbacks can be wired later).
- **RTT avatar preview + slot picking.** Java re-dresses the in-world avatar instead
  (`rebuildPlayerAvatar`). `getAvatarSelectedItem` stays MISSING; worn-slot buttons substitute.
- **Controller menu system.** Every `onControllerButton*` / `setActiveControllerWindow` is SKIPPED;
  revisit only if gamepad navigation is added to `UiStack`.
- **Enchantment record by id for charge %.** `MagicRules.enchantmentCharge(enchant, byIndex)` and
  `rawEnchantCharge(inst)` exist, so charge inputs are available where an `EsmEnchantment` is resolved;
  sort/tooltip code must receive the resolved enchant (or its max charge) as a parameter.
- **Dispose-corpse machinery.** No death-animation-finished flag, summon purge, or persistent-actor
  check in the opened Java; `ContainerWindow.onDisposeCorpseButtonClicked` needs that owner's inputs.

## Not inspected / unresolved

- `.hpp` inline members (e.g. `SortFilterItemModel::setSortByType` used at inventorywindow.cpp:888,
  `ItemView::getItemCount`/`getControllerFocus`) have no `.cpp` bodies; not counted, not classified.
- `ItemTransfer` / `CountDialog` / `PickpocketItemModel` / `TradeWindow` bodies are outside the 15
  scoped files; named only where scoped functions call them.
- `JvmMwApp` sections outside inventory/loot/barter (render loop, combat, magic) were searched for
  keywords but not read in full; a counterpart hiding there under an unrelated name would be missed.
- `docs/ui-framework.md`, `docs/dialogue.md`, `docs/alchemy-spellmaking.md`, `docs/trading-services.md`
  were not opened; screen-pattern claims rest on the screen sources themselves.







