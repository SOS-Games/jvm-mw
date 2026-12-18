# Stage-1 integrator needs

Consolidated from stage-1 chunks (plumbing, inventory, journal, spell, char), the critic mechanical/spot-read pass, and the Morrowind.esm GMST verification. OpenMW citations are `@ f4bec41` in each new file's comments. No existing file was edited by stage-1; all 75 new files are untracked (`??`) under `core/src/{main,test}/java/io/github/jvmmw`.

## Per-chunk file counts (critic-verified)

| Chunk | Main | Test | Total |
| --- | ---: | ---: | ---: |
| plumbing | 9 | 9 | 18 |
| inventory | 5 | 5 | 10 |
| journal | 6 | 5 | 11 |
| spell | 8 | 8 | 16 |
| char | 10 | 10 | 20 |
| **Total** | **38** | **37** | **75** |

Critic: existence 75/75, 0 duplicates, untracked set == promised set, 0 tracked modifications. Spot-reads faithful for 6/38 classes (`MessageQueue`, `TravelRules`, `SpellMakingRules`, `ItemSortFilter`, `JournalModel.timestamp`, `LevelUpRules`); other 32 verified only for existence/ownership/citation presence.

## 0. Blocker: GMST numeric corrections (do first)

Verified against shipped `Morrowind.esm` (79,837,557 bytes; 48,296 records, 1,449 GMST; raw byte-search corroboration; no override in Tribunal/Bloodmoon for these names). Java `EsmReader` (255 lines) has only generic record/subrecord primitives — no GMST dispatch — so values are hardcoded named constants today; integrator should later swap in a GMST parser behind the same constants/injected constructor params.

**Change these 10 (+1 plumbing) constants and recompute test expectations:**

| Java constant | Current | Morrowind.esm | File |
| --- | --- | --- | --- |
| `SPELL_MAKING_VALUE_MULT` (`fSpellMakingValueMult`) | 10f | **7f** | `SpellMakingRules.java:35` |
| `ENCHANTMENT_VALUE_MULT` (`fEnchantmentValueMult`) | 10f | **1000f** | `EnchantingRules.java:37` |
| `ENCHANTMENT_MULT` (`fEnchantmentMult`) | 10f | **0.1f** (`cdcccc3d`) | `EnchantingRules.java:39` |
| `ENCHANTMENT_CHANCE_MULT` (`fEnchantmentChanceMult`) | 0.1f | **3f** | `EnchantingRules.java:33` |
| `ENCHANTMENT_CONSTANT_CHANCE_MULT` (`fEnchantmentConstantChanceMult`) | 0.2f | **0.5f** | `EnchantingRules.java:35` |
| `SOUL_AMOUNT_FOR_CONSTANT_EFFECT` (`iSoulAmountForConstantEffect`) | 200 | **400** | `EnchantingRules.java:41` |
| `POTION_T1_MAG_MULT` (`fPotionT1MagMult`) | 1f | **1.5f** | `AlchemyRules.java:28` |
| `POTION_T1_DUR_MULT` (`fPotionT1DurMult`) | 1f | **0.5f** | `AlchemyRules.java:30` |
| `REPAIR_AMOUNT_MULT` (`fRepairAmountMult`) | 0.1f | **3f** | `RepairRules.java:13` |
| `TRAINING_MOD` (`iTrainingMod`) | 25 | **10** | `TrainingRules.java:17` |
| `DEFAULT_TIME_PER_CHAR` (`fMessageTimePerChar`) | 0.05f | **0.1f** | `MessageQueue` (ui) |

Tests do not reference constant names; hand-computed expectations in `SpellMakingRulesTest` (e.g. `:119` price=33), `EnchantingRulesTest` (e.g. `:66` offer base=37), `AlchemyRulesTest`, `RepairRulesTest`, `TrainingRulesTest` must be recomputed from corrected values.

**Confirmed correct, no change:** `SPELL_VALUE_MULT` 10f, `ENCHANTMENT_CONSTANT_DURATION_MULT` 100f, `POTION_STRENGTH_MULT` 0.5f, `WORT_CHANCE_VALUE` 15f, `REPAIR_MULT` 1f; `TravelRules` `fMagesGuildTravel` 10 / `fTravelMult` 4000 / `fTravelTimeMult` 16000; sanity `iAlchemyMod` 2 == `MagicRules.ALCHEMY_MOD`.

Other hardcoded vanilla values still to back with GMST parser: `StatsWatcher` `fHoldBreathTime` 20.

---

## 1. Target: `EsmObject` (AADT) + `EsmFile` parses

Existing `EsmObject`/`EsmFile` lack the fields below (plan §9 inventory). Until added, new rules take them as parameters/records/`FilterInputs`/`BuildInputs`/`SortEntry` snapshots — integrator replaces those snapshots with direct store lookups.

- **Inventory (`ItemModel`, `ItemSortFilter`, `ItemTooltipText`):** icon path; soul-gem soul ref (`soul`); apparatus type; scroll flag; container organic + capacity; light usage time; misc gold/key flags; script id; armour equipment-skill type text + skill-adjusted rating; normalized enchant charge; live item health; usable-action predicate; ingredient effect descriptions; owner/faction/stolen/global per-ref data; `minimumprofit` script local. Normalized-charge computation has no `MagicRules` helper yet — add one.
- **Spell services (`SpellMakingRules`, `EnchantingRules`, `AlchemyRules`, `RepairRules`, `RechargeRules`):** apparatus type + quality; repair-tool quality; item enchant points (today `maxEnchantValue` takes it as a parameter — no Java `getEnchantmentPoints`); per-effect base cost/range/duration (already via `EsmEffect` where present).
- **Char (`ChargenRules`, `TravelRules`, `QuickKeys`, `StatsSheetModel`):** `EsmBodyPart` store list (`bodyPartsFor`); chargen question/answer texts + roll source (today caller-injected, no Fallback store); transport destination parse for `TravelScreen`; `BIRTHSIGN`/`RADT` parses (integrator `EsmFile` task); race display name (`EsmRace` has no name field — `StatsWatcher` derives via `EsmClass.skillPairs`); class display name; faction store (`FactionRow` is defined in-file in `StatsSheetModel` since Java has none).

## 2. Target: `ItemInstance` / item-stack identity

- **`ItemInstance` per-instance soul field** (spell chunk): rules take charges/souls as parameters until it exists.
- **Tool quality arrays:** `RepairRules`/`AlchemyRules` take quality/charge as parameters or `NaN`-indexed `float[4]` tool arrays until `EsmObject` quality fields land (§1).
- **Inventory:** `ItemStack` optionally carries resolved `EsmObject` + ref identity token. `TradeBorrow` piles key by ref token when both stacks carry one, else by record id (per-unit rebuild deferred). `ItemModel.stacksEqual`/`stackingKey` collapse OpenMW per-container-store checks into the single `ContainerStore::stacks` rule (conservative on asymmetric no-health clause; partially-used/scripted units keyed uniquely per ref token). `ItemStack.equals/hashCode` intentionally not overridden — grouping code must use `stacksEqual`/`stackingKey`.
- **Containers/trade execution (integrator/screen work, not stage-1 rules):** `transferItems` execution; `TradeItemModel.update` merchant/services/Bound/equipped filtering; `ProxyItemModel` index mapping; per-owner container stores if the collapsed stacking rule is ever split.

## 3. Target: GMST store + `EsmReader`

- Add GMST dispatch to `EsmReader` (`loadgmst.cpp:13-14` + `variant.cpp:89-115`: `NAME` id, then `FLTV` float32 / `INTV` int32 / `STRV`) and a typed store; replace hardcoded constants in §0.
- **String GMSTs / l10n lookups (integrator-supplied today via injected params/`Strings` records, `null` = GMST default `{}`):**
  - `EffectLine.Strings`: `spoint`/`spercent`/`sXTimesINT` etc.
  - `EffectDisplayText`: unit strings + duration unit words; `unitKey` already exposes GMST keys. Plan §2.4 wants plumbing `EffectLine` as canonical composer delegating only MDT formatting to `EffectDisplayText` — integrator may drop `durationString` (kept per draft item 20) and/or extend `EffectDisplayText` with a range API (see §7).
  - `StatsSheetModel`: caption strings are hardcoded GMST defaults (no `s*` string store).
  - `ItemTooltipText`: duration units are English literals; float formatting is Java `%.2f` half-up vs `std::format` exact-binary (documented deviation).
  - `JournalModel`/`JournalBooks`: month names + `sDay` GMST for `timestamp(monthNamer, dayTag)`; translation keywords + `topicStandardForm` (Translation storage absent; identity overload exists).
  - `TextColours`: build from settings/GMST tag table when a tag engine lands (`loadColours` takes resolved map today).
  - `AlchemyRules.suggestPotionName`: takes a name lookup (no `EffectKey` text in Java); `revealedEffectIds` returns ids, not display strings.

## 4. Target: `JournalEntry` + quest/topic registries

- **`esm/JournalEntry.java` has no stamp fields** (journal jrnl-5): add day/month/dayOfMonth so integrator can build `JournalModel` records (`StampedEntry`/`QuestInfo`/`TopicInfo`).
- Quest registry: names / finished flags / infoIds; journal stamps.
- `JournalModel` deviations to preserve or consciously change: `Span` carries `TopicInfo.id`, topic hot-style `interactiveId` is `topicId.hashCode()` (upstream `Topic*` pointer); `visitTopicName/Entries` select by topic id; `lastPageStart(0)=0` guard vs upstream `size_t` underflow.
- **Screens not created (outside stage-1 file list):** `BookWindowScreen` / `JournalWindowScreen` / `DialogueWindowScreen` / `PersuasionScreen` (plan §6 items 7–10).

## 5. Target: font / book-layout infrastructure

Journal chunk injects all of these; integrator supplies real implementations:

- `BookTypeset.Measurer` backed by `MwFont` + `'Journalbook <font>'` variants + `FontResolver` registry.
- `BookFormatter.BlockMeasurer` (EditBox height/line widths), `ImageResolver` (bookart VFS incl. `correctBookartPath` size-suffix fallback; `img://` prefix stripped only today, VFS normalization deferred), `FaceResolver` (FontLoader).
- `LinkColours` from `TextColours`; gui fontSize for Cyrillic columns (`JournalBooks.getCyrillicIndexPageCount`); `WINDOWS_1251` encoding selection; `fixDefinesBook` script-define expansion (injected `DefinesFixer`, identity default).
- Deviations: char indices vs OpenMW byte indices (agree on ASCII; non-ASCII differs internally); `BookTypeset` line height from `Measurer.fontHeight(font)` vs single `mFontSize`; `Style.match` by font name vs `IFont*` pointer.

## 6. Target: `PlayerStats` / `ActorVitals` / skill & magic rules

- **`StatsWatcher`:** feed `update()` per frame from `PlayerStats`/`ActorVitals` + breath timer + level; supply race/class display names (§1); drowning fan-out currently via `StatsListener` defaults (`setDrowningBarVisibility`/`setDrowningTimeLeft`) instead of `WindowManager`; no watching-actor identity state in Java yet.
- **`LevelUpRules`:** multipliers from `SkillRules.levelUpAttributeMultiplier` (caller-supplied); `appliedBases` returns fresh array — integrator applies before `PlayerStats.levelUp`; `coinCount==0` toggle is guarded no-op vs C++ `mSpentAttributes[-1]` (unreachable upstream).
- **`StatsSheetModel`:** per-skill progress requirement must be supplied in `SkillRow` (integrator computes via `SkillRules.progressRequirement` once major/minor/same-spec flags exist); `PlayerStats` major/minor flags still integrator-owned. Vitals truncate like C++ `(int)` casts (differs from `CharacterScreen.vitalsLine` rounding).
- **`TimeAdvancer`:** `getCurHour()` added for progress displays (OpenMW: callback only).
- **`QuickKeys`:** integrator implements in-file `InventoryProvider`/`ActivationContext`; MagicItem equip-and-recheck (`quickkeysmenu.cpp:423-430`) left to integrator behind `SELECT_ENCHANT_ITEM`; save `write`/`readRecord` deferred — `snapshot()` exposes `(type,id)` for integrator serializer.

## 7. Target: barter / merchant / spell-service callers

- **Barter terms:** spell + travel prices are returned **pre-barter-offer**; caller must apply `BarterRules.buyPrice` (`SpellMakingRules`, `RepairRules`, `TravelRules.offerPrice`). Followers count + merchant cell/distance inputs are caller-supplied for `TravelRules`.
- **`SpellListModel` snapshots:** `SpellInput.successChance`; `ItemInput` effectiveCastCost/maxCharge/equipped/skip-test halves; `nextIndex` `stacksWithCurrent` predicate supplies container-stack test; cycle guards (attacking/paralyzed/knocked-down/dead/hitRecovery) stay with caller.
- **`AlchemyRules.computeBrew`** throws `IllegalArgumentException` on non-positive base cost (OpenMW `runtime_error`).
- **World side effects (not rules outcomes):** stolen-item confiscation (`enchantingdialog.cpp:347-372`); gem consumption / Azura re-add (`recharge.cpp:87-105`, `enchanting.cpp:74-79`); sound/message side effects; delete-spell inherent guard; `ItemTooltipText` bespoke bodies not emitted (weapon damage/skill/two-handed, reach/speed settings, clothing/book/ingredient/light/lockpick/probe/repair/apparatus `getToolTipInfo`) — integrator supplies inputs/bodies; `enchantCastLine()` exposed for ui tooltip actor; `createToolTip` leading-newline stripping stays with rendering actor. `ItemTooltipText.position` adds `mouseY` param omitted by draft (required by `tooltips.cpp:334`).

## 8. Target: UI wiring / app actors (`JvmMwApp`)

- **Plumbing:** wire `MessageDialog` (plumbing item 15) + `MessageBoxLayer` (char) to canonical `MessageQueue.pressButton/onFrame/readPressedButton`; `#{tag}` resolution is caller's job (length measured on passed string); blocking interactive loop (`windowmanagerimp.cpp:787-819`) not ported — dialog drives `onFrame`; evicting static box clears static slot (OpenMW dangling-pointer UB documented); input-mode change on interactive transfer dropped; `ScopeGuarded` lock dropped (single-threaded model).
- **ScreenFader:** actor (plumbing item 10, parallel) must bind `ScreenFaderModel` listener `(effectiveAlpha, visible)` pairs, incl. applyAlpha-always-visible vs notify-hide-at-0; `notifyOperationFinished` on empty queue is no-op guard (C++ UB).
- **CursorSpec:** apply `Uint8` hotspot cast (`windowmanagerimp.cpp:2457-2458`) when creating real cursors; resource names stay strings. `TextColours.Colour.parse` failure semantics assumed (MyGUI binary lib; malformed → white `(1,1,1,1)`) — confirm against MyGUI source if exact behaviour matters.
- **ControllerButtons:** `getHeight()` placeholder `0` (plan-accepted stub); `ControllerFollowMouse` not ported (needs live mouse — belongs with integrator/`KeyboardNavigation` wiring); SDL ids from SDL2 header enum order in code.
- **EffectLine/EffectDisplayText (cross-chunk, verified compiles against landed signature):** `EffectLine` delegates TimesInt numbers to `EffectDisplayText.formatMagnitude(float,int)` + `MDT_*` constants only; range join/unit wording stays literal because `EffectDisplayText` is spellicons-shaped single-value (`': N'`, magnitude>1 plurality, no range) vs `widgets.cpp:395-440` min..max without colon. Full delegation needs a new `EffectDisplayText` range API. `EffectLine` keeps floored duration local (immutable `Params`; OpenMW writes back — output-identical); icon/width widget parts omitted; `effectListFromEsm(null)` → empty (C++ dereferences).
- **Char screens:** `GuiMode` subset enum in `ChargenRules` — integrator maps onto `UiStack` screens; `MapMath` caller inputs (interior normalized coords, global-image cell bounds/size, widget size/grid); `onMapZoomed` min/max clamps not ported (need Settings/widget sizes); `ConsoleText.Finder` covers search state only — history widget, selection marking, scroll positioning stay with integrator `ConsoleScreen`; invalid regex = miss (C++ throws); `CustomMarkers` delete/update miss returns `false` vs OpenMW throw (plan §2, flagged for integrator review).
- **Inventory deviations to note:** OpenMW remove/unborrow throws become boolean/`REFUSED` with no mutation (`ItemTransferRules`, `TradeBorrow`); `companionRemove` keeps profit-before-remove order (refused remove still debited — documented); sort-filter name+effect mutual exclusion + over-drag still throw `IllegalStateException` with literal C++ messages.

## 9. Compile-risk notes

1. **Central gradle compile + test run still pending for all chunks.** Journal chunk alone reports a standalone `javac 21` + JUnit pass (52/52; scratch removed). Char chunk verified brace balance only. Plumbing/inventory/spell state "parent compiles centrally". Critic performed no gradle run.
2. **Cross-chunk references that must exist at compile time:**
   - `ui/EffectLine` → `esm/EffectDisplayText.formatMagnitude(float,int)` + `MDT_*` constants (verified in landed file by plumbing chunk).
   - `esm/LevelUpRules` → `SkillRules.levelUpAttributeMultiplier`; `ui/StatsSheetModel` → `SkillRules.progressRequirement` (callers supply results until flags exist — compile needs the methods to exist or call sites updated).
   - `esm/TravelRules`, `esm/SpellMakingRules`, `esm/RepairRules` → `BarterRules.buyPrice` applied by callers (rules return pre-barter prices; no direct dependency inside rules).
   - `esm/JournalBooks`/`JournalModel` → `ui/TextColours` `LinkColours`; `BookFormatter` injected resolvers (§5).
   - `actor/QuickKeys` in-file interfaces (`InventoryProvider`, `ActivationContext`) need integrator implementations before wiring, not before compile.
   - Existing-tree symbols assumed: `EsmEffect` fields (int indices for effect/skill/attribute in `EffectLine`), `EsmClass.skillPairs` (`StatsWatcher` name derivation), `MagicRules`, `BarterRules`, `PlayerStats`, `ActorVitals`.
3. **GMST test fallout (§0):** after constant fixes, recompute expectations in `SpellMakingRulesTest`, `EnchantingRulesTest`, `AlchemyRulesTest`, `RepairRulesTest`, `TrainingRulesTest` (and `MessageQueueTest` if `0.05f→0.1f` applied). Do not edit the 5 confirmed MATCH constants.
4. **Minor:** `TradeBorrowTest` snapshot-isolation test relies on Java `var`. `BookTextParser` throws `IllegalStateException` with OpenMW messages (C++ `runtime_error`); `getAttributes` returns unmodifiable live view.
5. **Pre-existing untracked:** `docs/parity/audit-drafts/` 6 `.md` plan drafts (now + this file) — not chunk output; do not treat as stage-1 deliverable.
