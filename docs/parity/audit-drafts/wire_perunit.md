# Wire spec: per-unit item identity (R2)

Area: per-unit item identity — the Phase-2 decision left open by
`mwgui_batch_plan.md` §11 R2 and `stage3_wiring_needs.md` §2. This spec
inventories the OpenMW bodies that carry per-unit state, audits the Java
counterparts, and designs the migration. Audit only: no Java or OpenMW
edits are made by this document.

Implementation status (Dec 2026, Phase 3 player cut): T01–T12
seated. Player inventory is a ContainerStore; worn slots hold
exact ItemUnits; EquipRules gained unit helpers and
ItemModel.fromUnit; timed recharge runs on the store with a
restack rebind; barter moves net counts (exact-entry transfer
waits for Phase 8 merchant stores); NpcMannequin player wear
reads units first with the pooled fallback retained. NPC actor
stores and deletions (Phase 4) remain.

Implementation status addendum (Dec 2026, Phase 8): actor side
landed. NpcActor carries an inventory-style ContainerStore seeded
from the leveled ResolvedInventory (gold folds to gold_001);
wear/shield/armor/recharge/rating/enchant-spend/counts/corpse
read-write exact ItemUnits with the pooled ItemInstance kept
strictly as the null-unit fallback (unseeded/creature/test
actors). Barter commits exact entries between the player store
and the live per-merchant store (items then gold), negative
template stacks restock as fresh copies, and merchant gold
resets on the fBarterGoldResetDelay timer at dialogue open
(MerchantStoreRules). Deletions (Phase 4) remain: pooled
fallbacks, corpse ContItem projection losing per-unit state,
and CombatRules rating keyed by record id.

- OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag
  `openmw-0.51.0`), verified with
  `git -c safe.directory=D:/coding/morrowind/openmw -C openmw rev-parse HEAD`.
- Citations below are `<file>:<start>-<end> @ f4bec41` unless a Java file
  is named.
- Task-path corrections found during the audit: there is no
  `mwmechanics/inventory.cpp` (only the header template,
  `mwmechanics/inventory.hpp:16-38`), and `ContainerStore` lives in
  `mwworld/containerstore.cpp/.hpp`, not `mwbase/`. Per-unit item fields
  live on `MWWorld::CellRef` (`mwworld/cellref.cpp/.hpp`) wrapping
  `ESM::CellRef` (`components/esm3/cellref.hpp`), carried by
  `MWWorld::LiveCellRef<T>` (`mwworld/livecellref.cpp/.hpp`).

## 0. Java state today (the problem, in one paragraph per surface)

- `JvmMwApp.java:199` `playerLoot` is `List<String>`, one lowercase record
  id per unit; `:206` `playerItems` is `Map<String, ItemInstance>` pooled
  one instance per record id (its own comment at
  `esm/ItemInstance.java:16-19` admits two swords share condition and
  enchant charge). `wornBySlot` (`JvmMwApp.java:204`) is
  `Map<Integer,String>` slot → record id, so two identical rings are
  indistinguishable as worn objects.
- `esm/ItemInstance.java:21-43` already carries the per-unit fields
  (`charge` −1 sentinel, `remainder`, `enchantCharge` −1 sentinel,
  `soul`) — but pooled per record, so every field is last-writer-wins per
  record id. It has no `count`, `owner`, `faction`, `factionRank`,
  `globalVariable`, or refnum.
- `esm/ItemModel.java` (landed, stage 1) carries a per-unit `ItemStack`
  snapshot (`ref` identity token, `enchantCharge`, `soulId`,
  `hasItemHealth`, … at :50-64) and faithful ports of `stacks()` (:138)
  and `operator==` (:172), but callers fill it from counts, so the
  per-unit inputs sit at full/empty defaults and stacking reduces to
  record-id equality (class comment :10-16 says so).
- `render/NpcMannequin.java:6505` gives every NPC actor the same pooled
  `Map<String, ItemInstance>`; `:1374-1403` pool accessors mirror the
  player's.
- Placed containers (`render/ContainerOpen.java:46-51`) and templates
  (`esm/EsmObject.java:114-122`) hold `ContItem(item,count)` entries —
  count-without-identity. World ground items
  (`render/ItemTake.java:36-51`) hold only `refId`/`takeKey`.
- `esm/CellRef.java:12-26` (placement parse) has no charge/soul/owner/
  count fields, and `esm/EsmFile.java:1901-1953` `readRef` skips
  `XCHG/INTV/FLTV/XSOL/ANAM/CNAM/INDX/NAM9/BNAM` (`:1944-1945`), so a
  placed item's charge, soul, and count never enter Java at all.
- There is no Java save/load of per-unit state: `playerItems` charges are
  session-only (no hit in `ui/SaveGameScreen.java`; save format work is
  an integrator task below).

## Design decision (summary; detail in §4)

OpenMW's unit of identity is the *stack entry*: one `LiveCellRef<T>` per
physical stack, whose `CellRef` carries `mCount` plus the per-unit
fields (charge, enchant charge, soul, owner, faction, factionRank). A
partial move copies the entry (fresh refnum); a whole-stack move
transfers it. Java should mirror that exactly: one new `ItemUnit` class
the shape of `ItemInstance` plus `count/owner/faction/factionRank/
globalVariable/unitId`, held in ordered lists by one new
`ContainerStore` class per owner (player, NPC, placed container, ground
item). `ItemInstance` and both `playerLoot`/`playerItems` pools are
retired at cutover, not translated.

## Tally (rows in §2; PORTED is strict — behavior incl. side effects)

| Status | Units |
| --- | --- |
| PORTED | 1 |
| PARTIAL | 48 |
| MISSING | 84 |
| SKIPPED | 71 |
| Total inventoried | 204 |

The single PORTED row is the empty `ItemStack` sentinel constructor,
whose defaults Java reproduces exactly. Everything else either lacks the
state, the identity, or a side effect OpenMW performs.

## 1. Mechanical inventory of OpenMW functions

Every definition in the audited bodies, with line ranges. Grouped rows
say `×N`; the §2 tally counts units, not rows.

### 1a. `mwgui/itemmodel.cpp` + `itemmodel.hpp` (31 units)

- `ItemStack::ItemStack(base,creator,count)` itemmodel.cpp:12-24;
  `ItemStack::ItemStack()` :26-32; `operator==(ItemStack,ItemStack)` :34-54;
  `ItemModel::ItemModel()` :56; `ItemModel::moveItem` :58-65;
  `ItemModel::allowedToUseItems` :67-70; `ItemModel::onDropItem` :72-75;
  `ItemModel::onTakeItem` :77-80.
- `ProxyItemModel::allowedToUseItems` :82-85; `copyItem` :87-90;
  `removeItem` :92-95; `mapToSource` :97-107; `mapFromSource` :109-119;
  `getIndex` :121-124; `setSourceModel` :126-129; `onClose` :131-134;
  `onDropItem` :136-139; `onTakeItem` :141-144; `addItem` :146-149;
  `usesContainer` :151-154.
- Header-inline: `~ItemModel` itemmodel.hpp:47; `ItemModel::onClose`
  :71; `ProxyItemModel` ctor+dtor defaults :93-94 (×2).
- Pure-virtual declarations, no body in these files: `getItem`,
  `getItemCount`, `getIndex`, `update`, `usesContainer`, `addItem`,
  `copyItem`, `removeItem` itemmodel.hpp:52-80 (×7 counted; `usesContainer`
  body is `ProxyItemModel`'s :151-154 above, ItemModel-side is pure).

### 1b. `mwworld/containerstore.cpp` core (58 units)

Anonymous-namespace helpers `:33-78`: `addScripts` :33-46,
`getTotalWeight<T>` :48-60, `searchId<T>` :62-78.
`ResolutionListener::~ResolutionListener` :81-91.
`getState<T>` :93-112, `storeEquipmentState` :114-119,
`readEquipmentState` :121-126, `index` :128-134, `storeState<T>` :136-140,
`storeStates<T>` :142-157.
Ctors/assigns: default :161-164, copy :166-185, move :187-206,
copy-assign :208-231, move-assign :233-254.
Iterators: `cbegin` :256-259, `cend` :261-264, const `begin` :266-269,
const `end` :271-274, `begin` :276-279, `end` :281-284.
`count` :286-293, `updateRefNums` :295-303, `getContListener` :305-308,
`setContListener` :310-313.
`unstack` :315-334, `restack` :336-364, `stacks` :366-401.
`add(RefId)` :403-407, `add(Ptr)` :409-471, `addImp` :473-523,
`addNewStack` :525-589.
`setSelectedEnchantItem` :591-594, `getSelectedEnchantItem` :596-599,
const overload :601-604.
`rechargeItems` :606-622, `updateRechargingItems` :624-646.
`remove(RefId)` :648-662, `hasVisibleItems` :664-673, `remove(Ptr)` :675-707.
`fill` :709-718, `fillNonRandom` :720-730, `addInitialItem` :732-755,
`addInitialItemImp` :757-786.
`clear` :788-795, `flagAsModified` :797-801, `isResolved` :803-806,
`resolve` :808-820, `resolveTemporarily` :822-842, `unresolve` :844-858.
`getWeight` :860-883, `getType` :885-928, `findReplacement` :930-950,
`search` :952-1028, `addItems` :1030-1036, `subtractItems` :1038-1044,
`writeState` :1046-1063, `readState` :1065-1125.

### 1c. `containerstore.cpp` iterator plumbing + header-inline (40 units)

Iterator definitions: `copy` :1127-1179, `incType` :1181-1193,
`nextType` :1195-1206, `resetIterator` :1208-1275, `incIterator` :1277-1344,
`isEqual` :1346-1387, `operator->` :1389-1394, `operator*` :1396-1447,
pre `operator++` :1449-1459, post `operator++` :1461-1467,
`operator=` :1469-1478, `getType` :1480-1484, `getContainerStore` :1486-1490,
end ctor :1492-1498, mask ctor :1500-1512, twelve per-type ctors
:1514-1632 (×12), `operator==` :1634-1638, `operator!=` :1640-1644 (29 units).
Header-inline (containerstore.hpp): `clone` :331-336, `getPtr` :339,
`setPtr` :340, `isStorableType` :252-263 (×2 overloads),
`ResolutionListener` ctor :53-56, `ResolutionHandle` ctors :65-69 (×2),
`ContainerStoreListener` default virtuals :75-76 (×2), iterator converting
ctor :188-193 (11 units).
Explicit template instantiations :1646-1669 are not functions and are
not counted.

### 1d. `mwworld/cellref.cpp/.hpp` per-unit subset (44 units)

Ctors (ESM3/ESM4-Reference/ESM4-ActorCharacter) cellref.cpp:18-31 (×3).
Refnum: `getRefNum` :33-41, `getOrAssignRefNum` :43-67, `setRefNum` :69-77,
`unsetRefNum` cellref.hpp:39.
Enchant charge: `getEnchantmentCharge` cellref.cpp:136-144,
`getNormalizedEnchantmentCharge` :146-161, `setEnchantmentCharge` :163-176.
Item charge: `getCharge` cellref.hpp:101-110, `getChargeFloat` :111-120,
`getChargeIntRemainder` :121-130, `setCharge` cellref.cpp:178-186,
`applyChargeRemainderToBeSubtracted` :188-207, `setChargeIntRemainder`
:209-217, `setChargeFloat` :219-227.
Soul: `getSoul` cellref.hpp:152-163, `setSoul` cellref.cpp:277-289.
Owner/faction/global: `getOwner` cellref.hpp:139-143, `setOwner`
cellref.cpp:264-275, `getFaction` cellref.hpp:167-177, `setFaction`
cellref.cpp:291-303, `getFactionRank` cellref.hpp:181-190, `setFactionRank`
cellref.cpp:253-262, `getGlobalVariable` :229-237, `resetGlobalVariable`
:239-251.
Count/state: `getCount` cellref.hpp:234-246, `getAbsCount` :248-257,
`setCount` cellref.cpp:380-394, `writeState` :396-404, `hasChanged`
cellref.hpp:265.
Remaining accessors (scale/position/doorDest/destCell/teleport/lockLevel/
isLocked/lock/unlock/setLocked/key/trap getters+setters, ×12) are door/
container-body state, owned by their own drafts; inventoried here as one
SKIPPED group.

### 1e. `mwworld/livecellref.cpp/.hpp` (21 units)

`LiveCellRefBase` ctors ×3 livecellref.cpp:20-39, move ctor :41-47,
dtor :49-53, move-assign :55-62, `loadImp` :64-104, `saveImp` :106-117,
`checkStateImp` :119-122, `getType` :124-127, `isDeleted` :129-132,
`operator==(base,RefNum)` livecellref.hpp:95-98, `dynamicCast` ×2 :102-118,
`LiveCellRef<T>` ctors ×3 :129-145, `load/save/checkState` wrappers ×3
:177-193, `getTypeDescription` :158-167.

### 1f. `components/esm3/cellref.cpp` load/save (7 units)

`loadId`, `load`, `loadData`, `save`, `blank`, `skipLoadCellRef` (:282),
`makeBlankCellRef` (:290). Field/subrecord mapping is §3; the load/save
bodies are the ESM3 wire format for every field in §3.

### 1g. Annexes (3 units)

`MWMechanics::modifyBaseInventory<T>` mwmechanics/inventory.hpp:16-38 (×1;
template, instantiated for NPC/Creature template inventories).
`InventoryStore::stacks` inventorystore.cpp:547-565 (×1) and its
equip-replacement `remove` override :567+ (×1, counted for the
`findReplacement` interaction only).

## 2. Status table

Java paths are under `jvm-mw/core/src/main/java/io/github/jvmmw/`.
`—` means no Java location exists. Reason strings name the exact missing
surface where one is missing.

### 2a. `itemmodel` (31 units: PORTED 1 / PARTIAL 7 / MISSING 17 / SKIPPED 6)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| `ItemStack(base,creator,count)` | 12-24 | `esm/ItemModel.java:75-93` | PARTIAL — flags arrive as resolved booleans; no class queries (`getEnchantment`), no mechanics-manager bound registry, `ref` token never set by ctor |
| `ItemStack()` | 26-32 | `esm/ItemModel.java:67-68` | PORTED — Normal/0/null/0 defaults match |
| `operator==` | 34-54 | `esm/ItemModel.java:172-183` `stacksEqual` | PARTIAL — both-ways container-store dance collapsed to one `stacks()`; same-base needs caller-set `ref` |
| `ItemModel()` | 56 | — | SKIPPED — empty body; Java `ItemModel` is a final utility |
| `ItemModel::moveItem` | 58-65 | `esm/ItemTransferRules.java:133-148` | PARTIAL — counts only; whole-vs-copy is an enum, no entry identity moves |
| `allowedToUseItems` | 67-70 | — | MISSING — no model hierarchy; use-gating lives in screen listeners |
| `onDropItem` (base) | 72-75 | `ui/DragAndDrop` listener seam (stage-3) | PARTIAL — drop validation is an integrator predicate, not a model virtual |
| `onTakeItem` (base) | 77-80 | — | MISSING — no take hook |
| `Proxy::allowedToUseItems` | 82-85 | — | MISSING — no proxy model class |
| `Proxy::copyItem` | 87-90 | `esm/ItemTransferRules.java:93-95` | PARTIAL — counts copy; wrong-container guard absent |
| `Proxy::removeItem` | 92-95 | `esm/ItemTransferRules.java:102-123` | PARTIAL — refusal differs: Java returns false pre-mutation, OpenMW throws post-mutation |
| `Proxy::mapToSource` | 97-107 | — | MISSING — identity index search by base ref not exposed (`sameBase` only) |
| `Proxy::mapFromSource` | 109-119 | — | MISSING — as above |
| `Proxy::getIndex` | 121-124 | — | MISSING — no model index space |
| `Proxy::setSourceModel` | 126-129 | — | SKIPPED — `unique_ptr` ownership glue |
| `Proxy::onClose` | 131-134 | — | MISSING — no model close forwarding |
| `Proxy::onDropItem` | 136-139 | — | MISSING |
| `Proxy::onTakeItem` | 141-144 | — | MISSING |
| `Proxy::addItem` | 146-149 | `esm/ItemTransferRules.java:80-86` | PARTIAL — counts add; container guard absent |
| `Proxy::usesContainer` | 151-154 | — | MISSING |
| `~ItemModel` | hpp:47 | — | SKIPPED — defaulted dtor |
| `ItemModel::onClose` | hpp:71 | — | SKIPPED — empty default body |
| `ProxyItemModel` ctor/dtor | hpp:93-94 | — | SKIPPED ×2 — defaulted |
| Pure-virtual decls ×7 | hpp:52-80 | — | MISSING ×7 — no Java `ItemModel` hierarchy; operations live in `ItemTransferRules`, lists in windows |

### 2b. `containerstore` core (58 units: PARTIAL 23 / MISSING 34 / SKIPPED 1)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| `addScripts` (anon) | 33-46 | — | MISSING — no per-unit script locals; resolve path absent |
| `getTotalWeight<T>` | 48-60 | `JvmMwApp.java:4451-4457` | PARTIAL — same sum over positive counts; no per-entry count>0 form |
| `searchId<T>` | 62-78 | — | MISSING — no first-entry-by-id with state |
| `ResolutionListener::~` | 81-91 | — | MISSING — no temporary-resolve scope |
| `getState<T>` | 93-112 | — | MISSING — no ObjectState load; dropped/unknown refs not handled |
| `storeEquipmentState` | 114-119 | — | MISSING — no selected-enchant index in saved state |
| `readEquipmentState` | 121-126 | — | MISSING — as above |
| `index` | 128-134 | — | MISSING — no positional index over typed lists |
| `storeState<T>` | 136-140 | — | MISSING — no ObjectState save |
| `storeStates<T>` | 142-157 | — | MISSING — as above; count==0 skip is implicit (entries erased) |
| `ContainerStore()` | 161-164 | — | SKIPPED — field defaults only; no store class yet |
| copy ctor | 166-185 | — | MISSING — no store copy; selected-enchant remap by index absent |
| move ctor | 187-206 | — | MISSING |
| copy-assign | 208-231 | — | MISSING |
| move-assign | 233-254 | — | MISSING |
| `cbegin/cend/begin/end` ×6 | 256-284 | list/map iteration in `JvmMwApp`, `ContainerOpen` | PARTIAL ×6 — untyped iteration; zero-count skipping and type masks not modelled |
| `count(id)` | 286-293 | `JvmMwApp.java:2595-2604`, `esm/ItemTransferRules.java:62-74` | PARTIAL — sums signed Java counts; OpenMW sums absolute `getCount()` (negative restock stacks differ) |
| `updateRefNums` | 295-303 | — | MISSING — no RefNum, no Lua-script clear on clone |
| `getContListener` | 305-308 | — | MISSING — no store listener interface |
| `setContListener` | 310-313 | — | MISSING |
| `unstack` | 315-334 | — | MISSING — core R2 deliverable; no entry split exists |
| `restack` | 336-364 | `esm/ItemTransferRules.java:80-86` (unconditional merge) | PARTIAL — counts merge by id; `stacks()` gate and zeroing the donor entry absent |
| `stacks` | 366-401 | `esm/ItemModel.java:138-166` | PARTIAL — predicate ported, but inputs default full (pooled state), both-ways equipped check absent (§2g) |
| `add(id)` | 403-407 | `JvmMwApp.java:2878-2882` (script sink), `:838` | PARTIAL — fresh untouched units assumed; no ManualRef copy path |
| `add(ptr)` | 409-471 | `JvmMwApp.java:838`, `:3131`, `:4031` | PARTIAL — reset side-effects absent because fields absent: position zero, owner/faction clear, factionRank −2, script attach + `onpcadd`, listener, inventory-updated |
| `addImp` | 473-523 | `esm/ItemTransferRules.java:80-95` | PARTIAL — no equipped-skip (InventoryStore), no `gold_100→gold_001` normalisation; gold is counted per `gold_001` unit in `playerGoldNow` :2606-2614 |
| `addNewStack` | 525-589 | — | MISSING — every Java add merges; no forced-new-entry path |
| `setSelectedEnchantItem` | 591-594 | — | MISSING — no selected-enchant-item state |
| `getSelectedEnchantItem` ×2 | 596-604 | — | MISSING ×2 |
| `rechargeItems` | 606-622 | `JvmMwApp.java:4496-4513`, `render/NpcMannequin.java:1573-1584` | PARTIAL — timed tick over pooled entries; restack-on-full absent |
| `updateRechargingItems` | 624-646 | inline in the two tick sites above | PARTIAL — WhenUsed/WhenStrikes filter present; missing-enchantment warning absent; list rebuilt per frame |
| `remove(id)` | 648-662 | `esm/ItemTransferRules.java:102-123,179-218` | PARTIAL — plan-first refusal vs OpenMW mutate-then-throw (documented in that class) |
| `hasVisibleItems` | 664-673 | `esm/ItemTransferRules.java:57-59` (predicate only) | PARTIAL — `showsInInventory` exists; no store-level any-visible query |
| `remove(ptr)` | 675-707 | `JvmMwApp.java:3136-3145,3314-3322` | PARTIAL — removes by id, first match; unit identity and selected-enchant clear absent |
| `fill` | 709-718 | — | MISSING — template fill with seeded RNG + owner absent; Java seeds counts directly (`BarterRules.java:179` reads template counts) |
| `fillNonRandom` | 720-730 | — | MISSING |
| `addInitialItem` | 732-755 | — | MISSING — scripted items split one-by-one; count==0 restock skip only incidental |
| `addInitialItemImp` | 757-786 | — | MISSING — leveled-item roll at fill absent |
| `clear` | 788-795 | `JvmMwApp.java:2811` (list clear + rebuild) | PARTIAL — Java erases entries; OpenMW zeroes counts and retains entries |
| `flagAsModified` | 797-801 | — | MISSING — no dirty/cache invalidation; weight recomputed per call |
| `isResolved` | 803-806 | — | MISSING — no lazy container resolution |
| `resolve` | 808-820 | — | MISSING |
| `resolveTemporarily` | 822-842 | — | MISSING |
| `unresolve` | 844-858 | — | MISSING |
| `getWeight` | 860-883 | `JvmMwApp.java:3215-3227` (display), `:4451` | PARTIAL — recomputed; cached-weight fields absent, result equal for positive stacks |
| `getType` | 885-928 | `esm/EsmObject.java:124-130` `isTakeable` | PARTIAL — storable-type set differs (BOOK handled apart); Java never throws for non-storable |
| `findReplacement` | 930-950 | — | MISSING — lowest-health unit preference absent; equip picks by id (`EquipRules`) |
| `search` | 952-1028 | — | MISSING — no mutable first-unit lookup by id |
| `addItems` | 1030-1036 | plain `+` at merge sites | PARTIAL — negative-is-infectious arithmetic absent (matters only for restock negatives) |
| `subtractItems` | 1038-1044 | plain `-`; ad-hoc offset in `ItemTransferRules.java:194-196` | PARTIAL — as above |
| `writeState` | 1046-1063 | — | MISSING — no inventory save state |
| `readState` | 1065-1125 | — | MISSING — no inventory load; unknown-ref drop/warn absent |

### 2c. `containerstore` iterator + header-inline (40 units: PARTIAL 2 / MISSING 8 / SKIPPED 30)

All 29 iterator-plumbing units (`copy` :1127-1179 through `operator!=`
:1640-1644, incl. the 12 per-type ctors :1514-1632) are SKIPPED ×29 —
Java iterates plain lists; there are no per-type lists, masks, or
count-skipping iterator semantics to reproduce. Header-inline:
`clone` containerstore.hpp:331-336 MISSING (copy + `updateRefNums`
unset-refnum side effect — needed by the new store's clone);
`getPtr` :339 / `setPtr` :340 MISSING ×2 (no holder pointer);
`isStorableType` :252-263 PARTIAL ×2 (see `getType` row);
`ResolutionListener` ctor :53-56 MISSING; `ResolutionHandle` ctors
:65-69 MISSING ×2; `ContainerStoreListener` defaults :75-76 MISSING ×2
(no `itemAdded/itemRemoved` consumers; UI refresh is manual);
converting ctor :188-193 SKIPPED. (29 iterator + 1 converting = 30
SKIPPED; clone/getPtr/setPtr/ResolutionListener/ResolutionHandle×2/
listener×2 = 8 MISSING; isStorableType×2 = 2 PARTIAL.)

### 2d. `cellref` per-unit subset (44 units: PARTIAL 10 / MISSING 19 / SKIPPED 15)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| Ctors ×3 | 18-31 | `esm/CellRef.java:12-26` | SKIPPED ×3 — ESM4 variants; Java has one placement class |
| `getRefNum` | 33-41 | — | MISSING — Java `CellRef.frmr` is a placement index, not a RefNum; no refnum field anywhere |
| `getOrAssignRefNum` | 43-67 | — | MISSING — no generated-refnum counter (negative content-file scheme absent) |
| `setRefNum` | 69-77 | — | MISSING |
| `unsetRefNum` | hpp:39 | — | MISSING — needed by clone/unstack/copy paths |
| `getEnchantmentCharge` | 136-144 | `esm/MagicRules.java:595-597` | PARTIAL — reads pooled `ItemInstance.enchantCharge`; −1 sentinel present, unit wrong |
| `getNormalizedEnchantmentCharge` | 146-161 | `esm/MagicRules.java:604-612` | PARTIAL — arithmetic ported; input is the pooled charge |
| `setEnchantmentCharge` | 163-176 | `esm/MagicRules.java:633-639`; tick writes in `JvmMwApp.java:4511`, `NpcMannequin.java:1583` | PARTIAL — direct field writes on the pooled entry; no `mChanged` tracking |
| `getCharge` | hpp:101-110 | `esm/CombatRules.java:819-825` | PARTIAL — via pooled `inst.charge`; −1 = full preserved |
| `getChargeFloat` | hpp:111-120 | — | MISSING — light remaining-time per unit absent (`EsmObject.lightUsageTime` is the record max only) |
| `getChargeIntRemainder` | hpp:121-130 | `esm/ItemInstance.java:29` (field) | PARTIAL — field exists, never read by any writer/reader |
| `setCharge` | 178-186 | `inst.charge =` in `NpcMannequin.java:1444,1479,1500,1541,1565`, `JvmMwApp.java:2319` | PARTIAL — writes pooled entry; all units of the record wear together |
| `setChargeFloat` | 219-227 | — | MISSING — light charge writer absent |
| `applyChargeRemainderToBeSubtracted` | 188-207 | — | MISSING — fractional wear never applied; Java wear truncates via `(int)` cast (`CombatRules.java:846`) |
| `setChargeIntRemainder` | 209-217 | — | MISSING — no caller |
| `getSoul` | hpp:152-163 | `esm/ItemInstance.java:37` (pooled field) | PARTIAL — field present; two gems of one record share one soul |
| `setSoul` | 277-289 | — | MISSING — no production writer populates `ItemInstance.soul` |
| `getOwner` | hpp:139-143 | — | MISSING — no owner field on `ItemInstance`/`ContItem`/`CellRef` |
| `setOwner` | 264-275 | — | MISSING — `add()` owner-clear and `fill` owner-stamp both absent |
| `getFaction` | hpp:167-177 | — | MISSING |
| `setFaction` | 291-303 | — | MISSING |
| `getFactionRank` | hpp:181-190 | — | MISSING — incl. the −2 default `add()` stamps |
| `setFactionRank` | 253-262 | — | MISSING |
| `getGlobalVariable` | 229-237 | — | MISSING — bed-rent temporary-use name absent |
| `resetGlobalVariable` | 239-251 | — | MISSING — `add()` reset side-effect absent |
| `getCount` | hpp:234-246 | derived: `playerLoot` size, `ContItem.count` | PARTIAL — unsigned-by-construction in Java; signed/absolute distinction absent |
| `getAbsCount` | hpp:248-257 | — | MISSING — no absolute-count accessor (negative restock stacks) |
| `setCount` | 380-394 | list add/remove; `ContItem` replace (`ContainerOpen.java:168,188`) | PARTIAL — no `mChanged`, no remove-ref-script at zero |
| `writeState` | 396-404 | — | MISSING — no ObjectState writer |
| `hasChanged` | hpp:265 | — | MISSING — no change tracking |
| Remaining accessors ×12 | passim | partial (`CellRef.java` pos/rot/scale/teleport) | SKIPPED ×12 — door/container-body scope, owned elsewhere |

### 2e. `livecellref` (21 units: PARTIAL 2 / MISSING 2 / SKIPPED 17)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| Base ctors ×3 | 20-39 | — | SKIPPED ×3 — ESM4 variants |
| Move ctor | 41-47 | — | SKIPPED — GC references; no registry transfer needed in Java |
| Dtor | 49-53 | — | SKIPPED — deregister side-effect; no Ptr registry (but see `updateRefNums`) |
| Move-assign | 55-62 | — | SKIPPED |
| `loadImp` | 64-104 | `esm/EsmFile.java:1901-1953` `readRef` (placement subset) | PARTIAL — placement fields only; script-locals load and soul-creature validation (:96-101) absent |
| `saveImp` | 106-117 | — | MISSING — no ObjectState save |
| `checkStateImp` | 119-122 | — | SKIPPED — always true by construction |
| `getType` | 124-127 | `EsmObject.rec` string | SKIPPED — record-type string replaces the Class* type |
| `isDeleted` | 129-132 | `esm/CellRef.java:16` `deleted`; entry erasure | PARTIAL — two unconnected sources; no unified deleted-by-content-or-count check |
| `operator==(base,RefNum)` | hpp:95-98 | — | MISSING — no RefNum identity |
| `dynamicCast` ×2 | hpp:102-118 | rec-string switches | SKIPPED ×2 |
| `LiveCellRef<T>` ctors ×3 | hpp:129-145 | — | SKIPPED ×3 |
| `load/save/checkState` wrappers ×3 | hpp:177-193 | — | SKIPPED ×3 — delegate to `loadImp/saveImp` rows above |
| `getTypeDescription` | hpp:158-167 | — | SKIPPED |

### 2f. `components/esm3/cellref` load/save (7 units: PARTIAL 3 / MISSING 2 / SKIPPED 2)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| `loadId` | cellref.cpp (loadId) | `esm/EsmFile.java:1906-1909` (FRMR+NAME) | PARTIAL — wide-refnum form absent |
| `load` / `loadData` | cellref.cpp | `esm/EsmFile.java:1911-1951` `readRef` | PARTIAL ×2 counted as 2 — parses XSCL/DATA/DODT/DNAM/DELE; skips UNAM/ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/NAM9/FLTV/KNAM/TNAM at :1944-1945 |
| `save` | cellref.cpp:202-245 | — | MISSING ×1 — no ESM/ObjectState writer (save-format decision in §4) |
| `blank` | cellref.cpp | field defaults in `esm/CellRef.java:13-22` | SKIPPED |
| `skipLoadCellRef` (:282) | :282-288 | skip branches in `readRef` | SKIPPED — behavior approximated by skipHSub |
| `makeBlankCellRef` (:290) | :290-296 | — | MISSING ×1 — blank-ref factory for ManualRef-style creation |

### 2g. Annexes (3 units: PARTIAL 1 / MISSING 2)

| OpenMW function | Lines | Java location | Status |
| --- | --- | --- | --- |
| `modifyBaseInventory<T>` | inventory.hpp:16-38 | — | MISSING — no template-inventory mutation; `EsmNpc.inventoryCounts` is read-only in Java (`JvmMwApp.java:2630`) |
| `InventoryStore::stacks` | inventorystore.cpp:547-565 | — | MISSING — equipped-aware stacking absent; `ItemStack.type=Equipped` exists on display stacks (`ItemTransferRules.java:305-307`) but `ItemModel.stacks` never reads it |
| `InventoryStore::remove` (equip replacement) | inventorystore.cpp:567+ | `esm/EquipRules.java` prune (`JvmMwApp.java:3253`) | PARTIAL — prune drops worn marks for unowned ids; no replacement search (`findReplacement` semantics) |

## 3. GMSTs, constants, and ESM fields touched

### 3a. GMSTs (reached via callees of the audited bodies)

No GMST is read directly in `itemmodel.cpp`, `containerstore.cpp`,
`cellref.cpp`, or `livecellref.cpp`. The callee chain reads:

| GMST | Used in OpenMW at | Java presence |
| --- | --- | --- |
| `iMagicItemChargeOnce` | spellutil.cpp:129 (`getEnchantmentCharge`, via `stacks`/`updateRechargingItems`) | MISSING as data — `MagicRules` hardcodes vanilla charge math (`CHARGE_*` constants, `esm/MagicRules.java:45+`); diverges under GMST mods (batch risk R3) |
| `iMagicItemChargeStrike` | spellutil.cpp:134 | as above |
| `iMagicItemChargeUse` | spellutil.cpp:139 | as above |
| `fEffectCostMult` | spellutil.cpp:61-66 (via `getTotalCost`) | MISSING as data — hardcoded in `MagicRules` cost paths |
| `fMagicItemRechargePerSecond` | mwmechanics/recharge.cpp (via `ContainerStore::rechargeItems` :606-622) | Hardcoded vanilla value `MAGIC_ITEM_RECHARGE_PER_SECOND` (`esm/MagicRules.java:46-47`) |
| `fWeaponDamageMult` | mwclass/combat wear (via pooled `setCharge` writers) | Hardcoded `WEAPON_DAMAGE_MULT` (`esm/CombatRules.java:176-177`) |

There is no GMST store in Java; every row above is a vanilla-value
hardcode. The new store must take max-charge as a parameter (as
`ItemModel.ItemStack.maxEnchantCharge` already does) so a future GMST
parse swaps in without touching stacking code.

### 3b. Constants in the audited bodies

| Constant | OpenMW at | Java presence |
| --- | --- | --- |
| `sGoldId = "gold_001"` | containerstore.cpp:159; normalisation :488-502 | Present as literal `"gold_001"` (`JvmMwApp.java:2599,2609,2818`); normalisation of other gold ids absent |
| `Type_Potion…Type_Weapon`, `Type_All=0xffff`, `Type_Last` | containerstore.hpp:233-248 | MISSING as masks — Java dispatches on `EsmObject.rec` strings (`EsmObject.java:124-130`); masks only matter if typed iteration is ever needed (SKIPPED §2c) |
| `Flag_Enchanted=1`, `Flag_Bound=2` | itemmodel.hpp:30-31 | Present (`esm/ItemModel.java:37-39`); Bound always false in practice (no registry) |
| `Type_Barter/Equipped/Normal` | itemmodel.hpp:22-25 | Present (`esm/ItemModel.java:30-34`); Barter type never assigned by builders found |
| Charge sentinel `−1` (enchant + item) | cellref.hpp:90,98-100; cellref.cpp:153 | Present (`ItemInstance.java:27,31`) |
| `factionRank = −2` stamped by `add()` | containerstore.cpp:436 | MISSING — no factionRank field |
| Negative-count arithmetic (`addItems/subtractItems`) | containerstore.cpp:1030-1044 | PARTIAL — plain Java `+`/`-`; infectious-sign rule absent |
| `mSelectedEnchantItem` index in saved state | containerstore.cpp:114-126,1046-1125 | MISSING — no saved state at all |

### 3c. ESM3 `CellRef` fields (`components/esm3/cellref.hpp:29-92`)

Java placement class is `esm/CellRef.java`; the parse is
`esm/EsmFile.java:1901-1953`. "Java presence" names the exact field or
absence.

| Field (subrecord) | OpenMW | Java presence |
| --- | --- | --- |
| `mRefNum` (FRMR) | cellref.hpp:31 | `frmr` int (`CellRef.java:13`) — placement index only; no content-file/index RefNum, no generated-refnum scheme |
| `mRefID` (NAME) | :33 | `refId` (`CellRef.java:14`) — present |
| `mScale` (XSCL) | :35 | `scale` (`CellRef.java:15`), clamped 0.5–2.0 at parse (`EsmFile.java:1916`) — matches |
| `mOwner` (ANAM) | :38 | MISSING — skipped (`EsmFile.java:1944`) |
| `mGlobalVariable` (BNAM) | :43 | MISSING — skipped |
| `mSoul` (XSOL) | :46 | MISSING — skipped; soul exists only as pooled `ItemInstance.soul` (:37) with no writer |
| `mFaction` (CNAM) | :50 | MISSING — skipped |
| `mFactionRank` (INDX) | :53 | MISSING — skipped |
| `mChargeInt` (INTV) | :59-63 (union) | MISSING on `CellRef`; pooled `ItemInstance.charge` only |
| `mChargeFloat` (FLTV is lock level; light charge rides the union) | :62 | MISSING — no light per-unit charge |
| `mChargeIntRemainder` | :64 | MISSING on `CellRef`; pooled field only (`ItemInstance.java:29`), never applied |
| `mEnchantmentCharge` (XCHG) | :67 | MISSING on `CellRef`; pooled `ItemInstance.enchantCharge` only |
| `mCount` (NAM9) | :69 | MISSING — skipped; counts synthesized from `ContItem.count`/list length |
| `mTeleport` (DODT) | :73 | `teleport` (`CellRef.java:17`) — present |
| `mDoorDest` (DODT) | :76 | `destPos/destRot` (`CellRef.java:21-22`) — present |
| `mDestCell` (DNAM) | :79 | `destCell` (`CellRef.java:18`) — present |
| `mLockLevel` (FLTV) / `mIsLocked` | :82-83 | MISSING — skipped (door scope) |
| `mKey` (KNAM) / `mTrap` (TNAM) | :84 | MISSING — skipped (door scope) |
| `mReferenceBlocked` (UNAM) | :89 | MISSING — skipped |
| `mPos` (DATA) | :92 | `pos/rot` (`CellRef.java:19-20`) — present |

Per-unit fields the new `ItemUnit` must carry (from §3c + cellref.cpp):
`chargeInt`, `chargeFloat`, `chargeIntRemainder`, `enchantmentCharge`,
`soul`, `owner`, `faction`, `factionRank`, `globalVariable`, `count`,
plus identity (`unitId` token + `refNum`). Placement fields
(pos/scale/door/lock) stay on `CellRef` — they are not inventory state.

## 4. Implementation

### 4a. Representation: one entry per stack, fields on the entry

Mirror OpenMW's shape exactly. A `LiveCellRef<T>` is one physical stack:
identity = the object, state = its `CellRef`, multiplicity = `mCount`.
Java's new `ItemUnit` is that entry:

- identity: `long unitId` (store-assigned, monotonic; the Java analogue
  of object identity and of `ItemStack.ref`), `ItemRefNum refNum`
  (content-file index + FRMR where known; unset = generated).
- record: `String recordId` (lowercase), `EsmObject obj` (resolved,
  refreshable like `ItemInstance.obj`).
- per-unit state: `int count` (signed; negative = restocking/trading
  stacks, per `addItems/subtractItems`), `int chargeInt` (−1 sentinel),
  `float chargeFloat` (union partner: lights), `float chargeIntRemainder`,
  `float enchantmentCharge` (−1 sentinel), `String soul`, `String owner`,
  `String faction`, `int factionRank` (default −2 on add), `String
  globalVariable`.
- `copy()` deep-copies state with a fresh `unitId` and unset refnum —
  the Java form of the `LiveCellRef` copy that `addNewStack`/`unstack`/
  partial `moveItem` rely on (containerstore.cpp:527-530 comment).

`ItemInstance` is exactly this class minus identity/count/owner/faction;
it is replaced, not extended in place, so the pooled maps have nowhere
to hide during migration.

### 4b. Store semantics (port of containerstore.cpp core)

`ContainerStore` holds `List<ItemUnit>` in insertion order, one instance
per owner (player, NPC actor, placed container, ground item via
`ItemTake`). Deviation disclosed: OpenMW iterates its twelve per-type
lists in type order (:256-284, :1046-1063); a single insertion-ordered
list changes `writeState` ordering and first-match `search` across
types. Cross-type first-match is observable only for same-id entries,
which cannot span types, so the deviation is confined to saved-state
order.

- `stacks(a,b)` — the seven clauses of containerstore.cpp:366-401,
  resolved from `EsmObject` inputs: same record id; enchanted ⇒ both
  charges full (−1 reads as max, max injected as a parameter per §3a);
  soul equal; remaining usage equal (light `chargeFloat`, else 0);
  both scriptless (`EsmObject.scriptId` empty — already parsed,
  `EsmFile.java:624`); health clause as written (left-side
  `hasItemHealth` gate kept literal, as `ItemModel.stacks` does);
  `a != b` by unit identity. The inventory variant
  (inventorystore.cpp:547-565) adds: neither entry currently worn in a
  non-stackable slot — the store takes a `wornUnits` set predicate.
- `addImp` — gold normalisation first (:488-502): any gold record id
  folds into the `gold_001` entry by count, else a fresh `gold_001`
  entry. Prerequisite: pin OpenMW's `isGold` id set at implementation
  time (T43). Then first `stacks()` match merges via `addItems`
  (infectious-sign arithmetic :1030-1044); equipped entries skipped on
  inventory stores (:508-510); else `addNewStack`.
- `add` side-effects (:409-471) that Java can honor: owner/faction
  cleared, factionRank set −2, globalVariable cleared, placement fields
  zeroed (no placement fields on `ItemUnit` — satisfied by
  construction). Script attach/`onpcadd` (:438-463) and the
  itemAdded/inventoryUpdated notifications (:466-468) have no Java
  surface: disclosed deviations, not silently dropped — the store
  exposes a listener seam (`itemAdded/itemRemoved`, containerstore.hpp
  :72-78) for the future script/UI consumers.
- `moveItem` whole-vs-copy (itemmodel.cpp:58-65): remove first; if the
  source entry's count reaches 0 the entry object itself transfers
  (identity, refnum, and charges preserved); otherwise a `copy()` with
  the moved count lands (fresh unitId, refnum unset). This is the
  semantic `ItemTransferRules.moveItem`'s enum currently only names.
- `unstack` (:315-334): source count ≤ n ⇒ no-op; else new copied entry
  with `count−n` (subtractItems), fresh identity, source reduced.
- `restack` (:336-364): first `stacks()` partner absorbs the donor via
  `addItems`, donor count set 0; throws/missing-entry contract becomes
  `IllegalArgumentException` (Java style in this codebase).
- `remove(id,count)` / `remove(unit,count)`: port literally —
  mutate-as-you-go, return actually-removed, clear selected-enchant
  when its count hits 0 (:689-690). This reverses `ItemTransferRules`'
  documented plan-first refusal; callers needing refusal check
  `count(id)` first (disclosed behavior change, §5).
- `rechargeItems(dt, maxChargeOf)`: refresh the WhenUsed/WhenStrikes
  list (:624-646), tick each, restack on reaching exactly max (:618-620).
- `count(id)`: sum of absolute counts (:286-293) — note this counts
  negative restock stacks by magnitude.
- `search`/`findReplacement`: first entry with count≠0; lowest-health
  preference with the zero-health tiebreak verbatim (:930-950).
- Zero-count entries are retained in the list (OpenMW retains them;
  iterators skip them :1450-1459) and filtered by `liveEntries()`;
  `writeState` skips them (:148). Erasure happens only at explicit
  store rebuild points.
- Lazy resolution (`resolve/resolveTemporarily/unresolve`, :808-858) is
  NOT ported: Java fills placed containers eagerly at placement
  (`ContainerOpen.java:118-129`). The store exposes `isResolved()=true`
  semantics; disclosed deviation (perf/memory only).

### 4c. New files to create (8: 5 main + 3 test, all disjoint)

Main, under `jvm-mw/core/src/main/java/io/github/jvmmw/esm/`:

1. `ItemUnit.java` — entry state + identity (§4a), sentinels, `copy()`,
   `applyChargeRemainderToBeSubtracted` port (cellref.cpp:188-207).
2. `ContainerStore.java` — §4b operations port.
3. `ItemRefNum.java` — RefNum value (contentFile+index) + generated
   counter port (cellref.cpp:43-67, negative content-file scheme).
4. `InventoryStateCodec.java` — `writeState/readState` over plain
   records (entry fields + selected-enchant index), incl. unknown-ref
   drop and soul-creature validation on load (livecellref.cpp:96-101).
5. `ItemStoreFill.java` — `fill/fillNonRandom/addInitialItem*`
   (containerstore.cpp:709-786): template `ContItem` lists → entries,
   scripted-item one-by-one split, leveled-item roll behind an injected
   roll function.

Tests, under `jvm-mw/core/src/test/java/io/github/jvmmw/esm/`:

6. `ContainerStoreTest.java` — each `stacks` clause falsified in turn;
   gold folding; equipped-skip; unstack/restack identities; signed
   counts; recharge-restack.
7. `ItemUnitTest.java` — sentinel reads, remainder application crossing
   −1, copy independence (mutating the copy leaves the source).
8. `InventoryStateCodecTest.java` — round-trip incl. soul/owner/charge;
   unknown record dropped; dead soul cleared; selected index restored.

### 4d. Integrator tasks, grouped by existing file (43 tasks)

`JvmMwApp.java` (12):

- T01 Replace `playerLoot` (:199), `playerItems` (:206), `wornBySlot`
  (:204) with a player `ContainerStore` and slot→`ItemUnit` worn map.
- T02 Pickup paths add entries, not ids: `consumeTakenItem` (:838),
  container take (:3131), take-all (:4031), script `addItem` sink (:2880).
- T03 `playerCounts()`/`playerGoldNow()` (:2595-2614) derive from the
  store (absolute-count semantics, §4b).
- T04 Script `removeItem` sink (:2885-2896) → `store.remove(id,count)`.
- T05 Barter commit (:2797-2820): transfer exact entries between player
  and merchant stores; delete the counts-rebuild loop (:2811-2819).
- T06 `refreshInventoryWindow` (:3205-3248): stacks from
  `store.liveEntries()` with `ref`=entry, per-unit fields filled,
  Equipped type for the worn entry.
- T07 Equip/use/read paths (:3165-3415) take the clicked `ItemUnit`;
  `playerItemBroken` (:3328-3335) checks that unit; consumption removes
  that unit.
- T08 `wearPlayerHeldWeapon` (:2312-2329) and the normalized-health
  helpers (:2287-2305) operate on the worn unit.
- T09 Recharge tick (:4496-4513) → `playerStore.rechargeItems(...)`
  incl. restack-on-full.
- T10 Encumbrance/gold/snapshot loops (:3063-3065, :3453-3461,
  :4452-4457) → store queries.
- T11 `seedAvatarWorn`/`pruneWorn` (:3251-3304): fresh entries via
  `store.add`, worn pruning by entry presence.
- T12 `setPlayerItemState` call (:4411) passes the store; inventory
  save/load wired through `InventoryStateCodec` (no save surface exists
  today — see §0).

`render/NpcMannequin.java` (7):

- T13 `NpcActor.itemInstances` (:6505) → per-actor `ContainerStore`;
  `lootCounts` (:6518) becomes the store's fill source.
- T14 Pool accessors `instanceFor`/`playerInstanceFor` (:1374-1403) →
  `store.search(id)` / worn-unit lookup; delete both.
- T15 `wearActorWeapon`/`wearPlayerWeapon` (:1437-1489) wear the exact
  carried-right unit.
- T16 `wearActorShield`/`wearPlayerShield` (:1492-1520) likewise.
- T17 `wearActorArmor`/`wearPlayerArmor` + `normalizedHealthMap`
  (:1406-1414, :1527-1570): per-unit normalized health for armor rating.
- T18 `tickInstanceRecharge` (:1573-1584) → iterate store entries.
- T19 `setPlayerItemState` (:1058-1066) signature → `ContainerStore`;
  `playerWornSlots` (:296) → slot→unit.

`render/CellSceneBuilder.java` (2):

- T20 `setPlayerItemState` delegation (:1358) → store signature.
- T21 `consumeTakenItem` (:107-111) returns the taken `ItemUnit`.

`render/ContainerOpen.java` (3):

- T22 `Placed.contents` (:51) → `ContainerStore` filled via
  `ItemStoreFill`; `add`/`corpse` (:118-146) copies become entry copies.
- T23 `take`/`takeAll` (:149-208) return `List<ItemUnit>` (partial take
  = `unstack` semantics, not entry splitting by count arithmetic).
- T24 `putBack` (:181-193) → `store.addImp` stacking merge.

`render/ItemTake.java` (2):

- T25 `Placed` (:36-51) carries an `ItemUnit` built from the `CellRef`
  per-unit fields (T38/T39); `add` (:62-66) signature change.
- T26 `activate` (:104-122) hands the unit to the caller instead of
  only logging the id.

`esm/EquipRules.java` (2):

- T27 Worn map values `String`→`ItemUnit`; `equip` selects the exact
  unit (lowest-health preference is store-side, `findReplacement` §4b);
  swap returns the displaced unit.
- T28 `prune` checks entry presence in the store, not counts.

`esm/ItemModel.java` (2):

- T29 Builders set `ItemStack.ref` from `ItemUnit.unitId`;
  `stackingKey`'s `unitTag` (:213-216) uses it.
- T30 `ItemTransferRules.buildStacks` mapping moves here as
  store→stacks projection filling every per-unit field (§2a).

`esm/ItemTransferRules.java` (3):

- T31 Counts facades (`countOf/addToCounts/removeFromCounts/moveItem`
  :62-148) reimplemented over `ContainerStore` for the bridge phase,
  deleted at cutover.
- T32 `moveItem` whole-vs-copy by entry identity (§4b).
- T33 `removeFromContents` negative-restock handling (:194-196) via
  signed store counts.

`esm/BarterRules.java` (1):

- T34 `buy`/`sell` (:210, :229) transfer entries between stores;
  merchant stock becomes a `ContainerStore`.

`esm/TradeBorrow.java` (1):

- T35 Borrow piles become entry sets moved between stores (no count
  arithmetic); `abort()` returns the same entry objects.

`esm/CombatRules.java` (1):

- T36 `itemHealthCurrent`/`itemHealthNormalized` (:819-834) gain
  `ItemUnit` overloads; `ItemInstance` overloads delegate during the
  bridge, deleted at cutover.

`esm/MagicRules.java` (1):

- T37 `rawEnchantCharge`/`spendEnchantmentCharge` (:595-641) gain
  `ItemUnit` overloads, same bridge treatment.

`esm/EsmFile.java` (2):

- T38 `readRef` (:1944-1945): parse ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/
  NAM9 into `CellRef` (FLTV/KNAM/TNAM/UNAM stay skipped — door scope).
- T39 Placed-item construction builds the `ItemUnit` from those fields
  (call sites in `CellSceneBuilder`/`ItemTake`, T25).

`esm/CellRef.java` (1):

- T40 Add fields: `chargeInt`, `chargeFloat`, `chargeIntRemainder`,
  `enchantmentCharge`, `soul`, `owner`, `faction`, `factionRank`,
  `globalVariable`, `count`.

`esm/ItemInstance.java` (1):

- T41 Bridge factory `fromUnit(ItemUnit)` for the transition phases,
  then delete the class at cutover (all pooled maps gone).

`debug/EngineConsole.java` (1):

- T42 `conditionInstance` helpers (:765-793) → `ItemUnit`; add an
  `items.dump` parity command printing store entries (id, count,
  charges, soul). Note: batch plan §9 char-15 holds invented console
  commands pending owner approval — this one needs that approval.

`esm/EsmObject.java` (1):

- T43 Gold id set for `addImp` normalisation (§4b prerequisite): pin
  OpenMW's `isGold` ids (`gold_001` family) at implementation time and
  expose `isGoldId(String)`; template `ContItem` (:114-122) stays as
  the fill source.

### 4e. Sequencing, staging, rollback

Bridge-then-cut, per subsystem. A hard cutover of all 43 tasks in one
change is not recommended: `JvmMwApp` and `NpcMannequin` each touch the
pooled maps from a dozen sites, and a single failure would not localize.

- **Phase 0 — new classes only.** Create the 5 main files + 3 tests
  (§4c). No caller changes. Rollback: delete unused files.
- **Phase 1 — world side.** T38–T40 (parse), T25–T26 (`ItemTake`
  units), T22–T24 (`ContainerOpen` store). Placed items and containers
  carry entries; the player still receives ids (projection
  `unit.recordId` at T21's caller). Rollback: revert phase; entries
  become inert.
- **Phase 2 — player store (the behavioral cut).** T01–T12, T27–T37,
  T41 (bridge only). `ItemTransferRules` counts facades stay as
  signatures over the store (T31) so `BarterScreen`/tests keep
  compiling; `ItemInstance` overloads delegate to entry fields.
  Rollback: revert the phase commit — pools return because T41's
  bridge is deleted only in Phase 4. Saves written in this phase carry
  codec records; pre-phase saves (counts-only, if the save format ever
  shipped one) load as fresh untouched entries via `InventoryStateCodec`.
- **Phase 3 — NPC stores.** T13–T20, T34–T35. Rollback as Phase 2.
- **Phase 4 — deletion.** Remove `ItemInstance`, the counts facades,
  `playerLoot`/`playerItems` remnants, and the delegating overloads.
  Irreversible without reverting Phases 2–3; do it only after in-game
  comparison (two same-record swords with different condition worn/
  broken independently; a filled and an empty soul gem side by side;
  recharge-to-full restack) matches OpenMW on the same save.

Prerequisites before Phase 2: T43 (gold ids), T42 approval if the dump
command is wanted for verification, and the §3a decision that max
charge stays an injected parameter (no GMST store exists).

## 5. Risks and disclosed deviations

- **Bound flag unfixable in this migration.** `Flag_Bound`
  (itemmodel.cpp:22-23) needs OpenMW's mechanics-manager bound-item
  registry (active bound effects); Java has no such registry, so
  `ItemStack.bound` stays false and bound-item barter/drag refusals
  stay absent. Noted here so Phase 2 does not claim it.
- **Scripted items.** `stacks()` already reads `scriptId` correctly,
  but per-unit script locals, `onpcadd`, and script-driven
  add/remove side-effects (containerstore.cpp:438-463) cannot exist
  until Java has per-unit script state. The store's listener seam is
  the only provision.
- **`remove` semantics change.** Literal port (§4b) removes
  partially then reports; today's `ItemTransferRules` refuses
  atomically. Any caller relying on atomic refusal must pre-check
  `count(id)`. Tests encoding plan-first behavior will need updating
  at Phase 2 — that is a contract change, not a bug fix.
- **Signed counts.** Negative restock stacks become representable in
  the player store too (today only `ContItem` carries them). Display
  layers must filter by `liveEntries()`/visible predicates, or negative
  entries will render. `count(id)` by magnitude (§4b) is the OpenMW
  behavior and will surprise callers expecting signed sums.
- **Worn identity.** Two same-record rings in two slots become
  distinguishable only via slot→entry identity (T27). Any code still
  keying worn state by record id (e.g. `NpcMannequin.playerWornObject`
  :1416-1422) must move to entries in the same phase or it will
  silently re-pool.
- **Iteration order deviation** (§4b) is confined to saved-state order,
  but a byte-identical OpenMW save comparison will differ there.
- **Performance.** Per-entry loops replace per-id map merges;
  `DebugVars.startAllWeapons` seeds 500 gold/ammo entries as one entry
  with count 500 (not 500 entries), so no blow-up is expected. The
  recharge tick iterates entries per frame like today's pooled loop.
- **Unresolved evidence.** OpenMW's exact `isGold` id set (T43) and
  `getRemainingUsageTime` source for non-light items (assumed 0 in
  §4b; verify against mwclass at implementation time) were not read in
  this audit; both are implementation-time lookups, flagged rather
  than guessed.
