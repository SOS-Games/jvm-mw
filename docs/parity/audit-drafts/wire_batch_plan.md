# Wire batch plan — synthesis of the six `wire_*` specs

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Java root: `jvm-mw/core/src/main/java/io/github/jvmmw`.
Sources (all on disk, read in full for this synthesis):
`wire_dialogue.md` (369 lines), `wire_measurer.md` (412),
`wire_spelltriggers.md` (473), `wire_chargenboot.md` (486),
`wire_savesettings.md` (832), `wire_perunit.md` (785), plus prior-result
8 (FACTION layout, line-deep in `loadfact.hpp/cpp` @f4bec41) and
prior-result 7 (independent critic recount). Audit-only batch: no Java
was edited by any spec; this plan also edits no Java.

Ownership rule carried from every spec: implementers create **new files
only**; every edit to a pre-existing file is an integrator task, grouped
by file (§4). `JvmMwApp.java` is the single most contended file (§1 C-1)
and gets one integrator owner across all phases.

## 0. Corrected per-area tallies

Strict bar in all six specs: PORTED only when behaviour matches
including side effects.

| Area | Spec | Basis | PORTED | PARTIAL | MISSING | SKIPPED | Total |
|---|---|---|---|---|---|---|---|
| Dialogue manager + window | `wire_dialogue.md` §1 | rows (critic recount) | 0 | 83 | 25 | 9 | 117 rows |
| Dialogue, expanded functions | same | rows + multi-fn rows | 0 | 86 | 25 | 9 | 120 fns |
| Font measurer + books | `wire_measurer.md` §1 | rows, exact | 31 | 38 | 13 | 31 | 113 |
| Spell-service triggers | `wire_spelltriggers.md` §2 | rows → functions | 1 | 42 rows / 43 fns | 18 | 2 | 63 rows / 64 fns |
| Chargen + boot gate | `wire_chargenboot.md` §2 | rows, exact | 0 | 52 | 17 | 8 | 77 |
| Save/load + settings | `wire_savesettings.md` §2 | rows, exact | 0 | 25 | 101 | 16 | 142 |
| Per-unit item identity | `wire_perunit.md` §2 | units (rows group) | 1 | 48 | 84 | 71 | 204 units |

Correction to `wire_dialogue.md:176-178`: the spec claims
121 = 0/87/25/9 (core 67: 0/39/25/3; window 54: 0/48/0/6). The critic
recount (prior result 7) finds §1 holds **117 status rows =
0/83/25/9** — §1a 37 rows 0/16/18/3, §1b 18 rows 0/13/5/0, §1c 11 rows
0/9/2/0, §1d 51 rows 0/45/0/6. Expanding the combined rows
(`selectCompare` int/float/bool triple `wire_dialogue.md:107`,
Topic/Choice ctor pair `:141`) gives 120 functions / 86 PARTIAL, still
1 short of the claimed 121/87. MISSING 25 and SKIPPED 9 reproduce
exactly; only PARTIAL/total is overstated by 1 (function basis) to 4
(row basis). Use **120 fns = 0/86/25/9** below; the residual
1-function gap is unresolved (§5 U-1) and does not affect design.
Spell-triggers reconciles cleanly: 63 rows 1/42/18/2 + the combined
`pushGuiMode(mode)/(mode,arg)` row = 64 functions **1/43/18/2** (its
sole PORTED, `SpellBuyingWindow::playerHasSpell` → `Spells.hasSpell`,
is caveated: hardcoded player seeds, no SpellList base).

Naive sum on the function/unit basis (double-counts overlaps, §0.1):
**33 PORTED / 292 PARTIAL / 258 MISSING / 137 SKIPPED = 720**.
PORTED is concentrated where it should be: measurer typesetter core
(31, pure logic already ported) and two singletons (per-unit empty
`ItemStack()` `itemmodel.cpp:26-32`; spell `playerHasSpell`).

### 0.1 Overlaps — why the sum double-counts

The same OpenMW functions are inventoried by two specs by design
(mechanism vs trigger): `checkServiceRefused`
(`dialoguemanagerimp.cpp:595-623`), `Filter::list` invert
(`filter.cpp:737-780`), `DialogueWindow::onSelectListItem`
(`dialogue.cpp:411-469`), `updateTopicsPane`/`setPtr`/`restock`,
`pushGuiMode` (`windowmanagerimp.cpp:1383-1454`), NPC services
(`npc.cpp:1173-1182`). Dialogue counts them as manager/window
behaviour; spell-triggers counts them as opening triggers. Only one
implementation lands (§1 C-4). Measurer's journal-sizing slice
(`journalbooks.cpp`, 6 rows) likewise touches screens the dialogue
spec's typesetter rows (`Response::write` `dialogue.cpp:211-277`)
depend on. Treat 720 as inventoried-with-overlap, not distinct work.

### 0.2 New files and integrator tasks (claimed, before merges)

| Area | New main | New tests | Integrator tasks |
|---|---|---|---|
| Dialogue (§4a/4b) | 5 | 4 | 12 |
| Measurer (§4a/4b) | 4 | 0* | 9 |
| Spell-triggers (§5.1/5.2) | 4 | 4 | 7 items / 6 files |
| Chargenboot (§4.2/4.3) | 4 | 2 | 15 |
| Savesettings (§5.2/5.5) | 7 | 3 | 13 |
| Perunit (§4c/4d) | 5 | 3 | 43 |
| **Total** | **29** | **16** | **99 items** |

\*Measurer specifies no test files; its verification is in-game A/B
(§3 unverified pitch) plus existing fake-measurer tests. Two
integrator-owned additions surfaced after the specs: `EsmFaction`
parse holder (prior result 8, §1 C-13) and dialogue T8 translation
loader (§4b) — neither is in the 29 above. Integrator tasks merge
heavily by shared file (§4); 99 items become ~40 grouped edits.

## 1. Semantic collisions between area designs, and resolutions

**C-1 `JvmMwApp.java` is claimed by all six areas.** Dialogue T1–T6,
spell T1–T5+T6, chargen J-1..J-7, savesettings tasks 1–7, perunit
T01–T12, measurer IT-7/IT-8: ~40 sub-tasks in one file. *Resolution:*
one integrator owns the file; phases (§3) land one area's sub-tasks
per commit series (§4.1 lists them in landing order). No chunk edits
it. Construction of screens (dialogue, 13 spell, 9 chargen, save,
settings, book/journal) happens once per screen in its owning phase;
later phases only seat listeners.

**C-2 Two designs for service refusal.** Dialogue: N1
`checkServiceRefused` over N2 `DialogueFilter.list(invert)`.
Spell-triggers: new `ServiceRefusal` scan + conditional
`DialogueSelect` Function_Choice case. Same OpenMW behaviour
(`filter.cpp:737-780`, Any-then-specific `dialogue.cpp:443-465`).
*Resolution:* N2 is the authority (faithful first-match + invert +
Info Refusal fallback). `ServiceRefusal` ships only as a thin adapter
(`ServiceType` enum + choice parameter → N2 list-invert call); the
spell spec's conditional `DialogueSelect` edit is dropped. Shipping
both scans would reintroduce the max-score/first-match divergence
both specs flag.

**C-3 `DialogueSelect` semantics: max-score vs first-match.**
Dialogue N2 replaces `DialogueSelect.best` (highest-specificity)
with OpenMW first-match (`filter.cpp:747-757`); unevaluable
conditions change from pass to fail. Spell-triggers R5 warns reusing
`best()` for refusal picks the wrong line. *Resolution:* freeze
`DialogueSelect` untouched during migration (dialogue §4a), migrate
callers to live-supplier N1/N2 in the dialogue switch phase, retire
`DialogueSelect` only when no caller remains. Expect visible reply
changes on real data — call it out in that commit.

**C-4 One dialogue switch, not two.** Dialogue T1 and spell T2 both
switch the live path `DialogueScreen` → `DialogueWindowScreen`
(spell: "do not do both"; dialogue: retire old screen in the same
edit). *Resolution:* single switch in the dialogue phase (§3 Ph.5),
with spell service routing (T2/T4 of spell spec) as sub-tasks of the
same `JvmMwApp` series. Interim "add labels to old screen" option is
rejected — it would be thrown away.

**C-5 Per-unit inventory vs spell wiring (the hard dependency).**
Spell T3/T4 as written writes pooled state: `ItemInstance` charge/
soul/health per record, gold via `playerLoot` counts, gem spend and
tool spend by id. Perunit Phases 1–2 replace exactly that substrate
(`playerLoot`/`playerItems`/`wornBySlot` → `ContainerStore` of
`ItemUnit`, slot→unit, literal mutate-then-report `remove`).
*Resolution (§2):* spell **pure** files land in Phase 0;
`JvmMwApp` T3/T4 apply-results land **after** perunit Phase 2 (player
store) and are written against `ItemUnit` from the start. If schedule
forces earlier spell wiring, pooled writes are disclosed deviation
(spell R1) and are redone — budget for the redo, do not fake per-unit
state. Pure rules bytecode (`AlchemyRules`, `EnchantingRules`, …)
is unaffected either way.

**C-6 Per-unit vs barter/restock dialogue.** Three specs touch
merchant gold: dialogue T5 (pool + `fBarterGoldResetDelay` timestamp,
remove anti-restock re-seed `JvmMwApp.java:2632-2634`), spell T5
(timestamp map), perunit T05/T34 (exact-entry transfer, merchant
`ContainerStore`, signed negative restock counts). *Resolution:*
perunit owns the merchant store shape; dialogue/spell own only the
restock *policy* call (`Provider.restock()` → reset pool entries to
base gold when timestamp expires). One timestamp map, one pool.
World-clock blocker is C-10.

**C-7 Measurer vs book/journal/dialogue swaps.** Dialogue window
typesetting (`Response::write`), journal index sizing, and book
pagination all consume `BookTypeset.Measurer`, today backed only by
test fakes (measurer §4c R1 gate). A dialogue swap onto a fake
measurer would ship wrong pagination. *Resolution:* measurer core
(Phase 0) + `MwFont`/`GameFonts` skin alignment (Phase 2) land
before the dialogue switch (Phase 5) and before any claim that
book/journal pagination is done. `JournalBooks` prod construction
with the real measurer is measurer IT-8, in the measurer wiring
phase — not part of the dialogue switch.

**C-8 `guiFontSize` + encoding have two proposed owners.**
Measurer IT-9 proposes a settings-surface/DebugVars knob;
savesettings §5.3 catalogues `GUI/font size` (12–18/16, store-only
slice 1) in its new `SettingsStore`. *Resolution:* savesettings
`SettingsStore` is the single owner (Phase 0 pure files, boot
construction early — §3 Ph.4). Measurer reads it via a live
supplier; `JournalBooks` snapshots at construction (upstream
ctor-time). Encoding (win1250/1251/1252, default 1252) is a
`TextEncoding` startup selection persisted, if at all, through the
same store; changing it requires restart (both specs agree), and
`EsmReader` is built once at boot — before chargen's census load —
so the choice must exist before Phase 5's first load. DebugVars
bridge is acceptable only as a fallback supplier, not a second store.

**C-9 GMST: nobody owns a store, everybody hardcodes.**
Dialogue T7 tasks a GMST parse; spell/chargen/perunit specs each
hardcode vanilla constants (`BarterRules` fDisp*, `PersuasionRules`
N3, `PlayerBuildRules`, alchemy/enchanting constants) and flag batch
R3 divergence under GMST mods. Chargen additionally requires a
Morrowind.esm GMST dump before asserting values (none read). Settings
(`SettingsStore`) is **not** GMST. *Resolution:* Phase 1 parses GMST
maps (string/float/int) in `EsmFile` for the consumers that task it
now — dialogue `ServiceLabels`, `sServiceRefusal`, persuasion
titles. All other constants stay named-hardcoded behind existing
signatures this batch; a big-bang GMST plumbing of every rules file
is out of scope. Vanilla values for chargen GMSTs
(`fPCbaseMagickaMult`, `fAutoPCSpellChance`, `iAutoPCSpellMax`,
`iAutoSpellAttSkillMin`, `fEffectCostMult`) must be confirmed from a
dump before hardcoding (§5 U-5).

**C-10 No game clock; restock and save timestamps need one.**
Dialogue T5 needs a merchant clock; savesettings §4 names the game
clock as missing blocker #1 (only `TimeAdvancer` wait counting
exists); spell T5 cites a game-time source at `JvmMwApp.java:1980`
(powers) which is not a date/time clock. *Resolution:* Phase 4 adds
the minimal clock surface savesettings task 7 already implies
(accumulated in-game time while running, advanced by wait/rest) as
**one** integrator-owned field set in `JvmMwApp`, consumed by
restock and by save `TSTM/CDAY`. Until it lands, restock is a
disclosed no-op behind `Provider.restock()` (dialogue T5 first
slice). Do not substitute wall-clock time silently.

**C-11 Chargen boot vs save identity.** Chargen J-1 gates boot
behind `MainMenuScreen` + census pair load; its `PlayerIdentity`
(new file) is precisely the player name/race/class/birthsign state
savesettings §4 blocker #2 waits for (`PLNA/PLCL/PLCN`, character
dir from playerName vs `"default"` placeholder). Savesettings puts
identity joins at format v2. *Resolution:* `PlayerIdentity` pure
file lands Phase 0; chargen boot gate lands Phase 7; save
`JvmMwApp` wiring (collect/apply) lands Phase 9 **after** chargen,
so v1 `.jvmsave` headers carry real identity from day one and no
placeholder migration is needed. Chargen's Load/Options buttons
push shells until Phase 9 seats the real providers — disclosed
inert, not faked (chargen J-1/J-2). `StateManager::newGame` is
SKIPPED in savesettings and owned by chargenboot — consistent, no
duplicate state machine.

**C-12 Save body vs per-unit loot.** Savesettings v1 body persists
loot as ordered record-id list + slot→id worn map and explicitly
excludes pooled `playerItems` state; perunit replaces both with
`ContainerStore` + `InventoryStateCodec` (charge/soul/owner per
unit). *Resolution:* save wiring after perunit Phase 2 (Ph.9);
body inventory section is the `InventoryStateCodec` record set, not
the id list. The id-list form survives only as the Phase-2 rollback
loader (fresh untouched entries), per perunit §4e. Merchant stock/
gold and talked-to set stay excluded in v1 (all three specs agree);
world/cell object state exclusion is savesettings' largest disclosed
gap and stands.

**C-13 FACTION parse (was dialogue's open gap; now resolved).**
Prior result 8 verified `loadfact.cpp:61-121` @f4bec41 line-deep:
NAME/FNAM/RNAM×≤10/FADT(240B = 60 i32: attributes[2], rankData[10]×5,
skills[7], isHidden)/ANAM+INTV reactions (directed, min-on-duplicate)
/DELE; consumers `dialoguemanagerimp.cpp:702-754`,
`filter.cpp:688-712`, `npcstats.cpp:336-366`. Java today skips
FACTION wholesale (`EsmFile.java:90-124` → `skipRecord`). Dialogue
T7 is therefore implementable verbatim. *Resolution:* Phase 1 adds
`EsmFaction` (lowercase-keyed, mirroring `readClass` CLDT pattern
`EsmFile.java:1694-1711`); N5 `FactionReactionStore` consumes base
reactions, overrides stay runtime. One integrator decision flagged
by prior result 8, adopted here: follow **Java leniency** (skip
unknown subrecords, drop empty id) over OpenMW strict-fail, unless
the integrator explicitly wants strictness.

**C-14 `PlayerStats`/`Spells` restore APIs are tasked twice.**
Chargen P-1 (bulk bases + class flags) and savesettings task 10
(restore setters incl. pools/progress) both edit `PlayerStats`;
savesettings task 11 (`Spells.usedPowers` accessor) meets spell T4
teach and chargen J-3 spell rebuild. *Resolution:* one combined
`PlayerStats` edit (Phase 4, before both consumers): bulk
apply/restore for bases+pools+progress+level counters, class-flag
storage on `PlayerIdentity` (chargen's preferred owner, P-1 note).
`Spells` gets the `usedPowers` snapshot/restore in the same phase.
Chargen J-4 (`playerSkillUsed` real major/minor/sameSpec) drops in
with the chargen JvmMwApp series.

**C-15 Equipment/avatar seam: chargen × perunit × spell R2.**
Chargen M-1/M-2 (synthetic template NPC, worn-seed preservation) and
perunit T13–T19 (NPC stores, wear exact units) both rewrite
`render/NpcMannequin.java`; spell R2 needs a new player-in-combat
predicate over the same file's combat states; chargen J-3 auto-equip
seeding writes the same worn maps perunit T11 replaces.
*Resolution:* perunit NPC-store phase (Ph.8) lands the store/wear
rewrites first; chargen M-1/M-2 and the in-combat predicate are
sub-tasks of the same `NpcMannequin` series after it (single owner,
§4.5). Chargen J-3's auto-equip then runs on stores, not pools.

**C-16 Creature talk/services scope.** Dialogue scopes `say()` and
creature topics out (no `EsmCreature` activation path); spell R6
notes `lookedNpc` returns NPCs only, so creature merchants are
unreachable even after parsing; perunit Phase 3 gives creatures
stores first. *Resolution:* Phase 1 parses CREA AIDT services +
transport (both specs task it), but the batch ships **no** creature
dialogue: `ActorServices.canTravel` may read the parsed transport
flag for NPCs; creature service triggers stay MISSING and are named
as such. Transport subrecord spellings must be verified in
`loadnpc.cpp`/`loadcrea.cpp` @f4bec41 before coding (spell §5.2 —
only the `Transport` member was inspected).

**C-17 Generated-record inserts must sync two map sets.**
Spell `GeneratedRecords` writes `EsmFile.spells/enchants/objects`
public maps; live play reads `LoadedCell` copies
(`EsmFile.java:2149-2150`). Chargen custom-class insert is the same
shape. *Resolution:* the find-or-insert helper (spell file, Phase 0)
takes caller-supplied ids (spell R4: prefix+counter, integrator owns
collision avoidance); its `JvmMwApp` call sites (Ph.6) write both
`EsmFile` and live `LoadedCell` maps in the same edit.

**C-18 Sound/message side effects are uniformly absent.**
Every trigger spec discloses zero seated UI sounds and raw
`#{gmst}` keys rendering as literals (`JvmMwApp.java:3102-3109`).
*Resolution:* accepted batch-wide as PARTIAL (spell R7, dialogue
§4d, chargen R-4/R-6). The message *text* path must be seated before
spell T2/T4 and dialogue service routing so refusal/result lines
render from `ServiceLabels`/defaults instead of raw keys; sounds do
not gate sequencing.

## 2. Global sequencing — what must land before what

Direct answers to the three posed dependencies:

- **Per-unit inventory vs spell wiring:** perunit Phase 0 (classes)
  and Phase 1 (world side) are independent and land early. Spell
  *pure* files land Phase 0 with them. Spell `JvmMwApp` T3/T4
  (inventory triggers + apply results) land **after perunit
  Phase 2** (player store cut) and target `ItemUnit`; spell T1/T2
  (screen construction, dialogue services) land with the dialogue
  switch (Ph.5), which itself needs the merchant store from
  perunit Phase 2 for gold moves (C-6). Perunit Phase 3 (NPC
  stores) gates chargen avatar work (C-15), not spell triggers
  except enchanting NPC-mode payment.
- **Measurer vs book/journal/dialogue swaps:** measurer core +
  skin alignment (Ph.2) before **both** the journal/book prod
  wiring (measurer IT-8, Ph.4) and the dialogue switch (Ph.5,
  needs non-null default font per IT-8). Dialogue pure files
  (manager/filter/rules) are parallel from Phase 0; only the
  screen swap waits. `EsmReader` decode switch (IT-5) is in the
  Phase 1 parse consolidation — book text codepoints must be
  Unicode before any typeset test means anything.
- **Save store vs chargen/boot:** `SettingsStore` construction at
  boot is early (Ph.4, consumers need `guiFontSize`/colour flags);
  chargen boot gate is Ph.7; save collect/apply wiring is **last**
  (Ph.9) because it needs chargen `PlayerIdentity` (C-11), perunit
  `InventoryStateCodec` (C-12), the Phase 4 clock (C-10), and the
  `PlayerStats` restore API (C-14). Save *pure* files
  (`SaveStore`, `SaveFormat`, `QuickSavePicker`, `SaveSnapshot`)
  land Phase 0 and are developed against fake snapshots meanwhile.

Dependency chain (arrows = must land first):

```text
Ph0 pure files (all six areas, parallel)
  -> Ph1 ESM parse consolidation (EsmFile/EsmReader/CellRef/...)
  -> Ph2 perunit world side + measurer skin (MwFont/GameFonts/FontRegistry wiring)
  -> Ph3 perunit player store  [gates spell T3/T4, chargen J-3, save body]
  -> Ph4 foundations in JvmMwApp: SettingsStore boot, game clock,
        PlayerStats/Spells restore APIs, measurer screen wiring (IT-6..8)
  -> Ph5 dialogue switch (Manager seated) + spell T1/T2 services
  -> Ph6 spell inventory triggers T3/T4 on ItemUnit; station T6 last
  -> Ph7 chargen boot gate J-1..J-7 (needs Ph3 equip, Ph4 identity consumers)
  -> Ph8 perunit NPC stores + chargen NpcMannequin M-1/M-2 + combat predicate
        (Ph7 J-3 avatar rebuild waits for Ph8 if sequenced strictly; see §3 note)
  -> Ph9 save/settings screen wiring; perunit Ph4 deletions only after
        in-game comparison passes (may exit the batch)
```

Strictness note: Ph7 before Ph8 is acceptable if J-3's avatar/equip
writes go through the perunit Phase-2 player-store bridge facades
(T31) and are re-cut in Ph8 — but the recommended order is Ph8's
`NpcMannequin` store rewrite **inside** Ph7's JvmMwApp series, since
one owner edits both files (§4.5). Either way, do not land chargen
M-1/M-2 against pooled `NpcMannequin` maps and then redo them.

## 3. Phased implementation stages (disjoint file ownership per chunk)

Each phase lists its owning chunk(s); a chunk owns its new files in
exactly one phase and existing-file edits only as integrator tasks
in §4. Exit gate = that phase's tests + build green; no phase edits
a file owned by a later phase's chunk.

**Phase 0 — pure new files only (six chunks in parallel, no existing-file edits).**
Dialogue: `esm/DialogueManager.java`, `esm/DialogueFilter.java`,
`esm/PersuasionRules.java`, `esm/DialogueDefines.java`,
`esm/FactionReactionStore.java` + 4 tests. Measurer:
`esm/TextEncoding.java`, `ui/RetainedFont.java`, `ui/FontRegistry.java`,
`ui/MwFontMeasurer.java`. Spell: `esm/ServiceRefusal.java` (thin
adapter per C-2), `esm/ServiceTriggers.java`, `esm/SoulGemUse.java`,
`esm/GeneratedRecords.java` + 4 tests. Chargen: `esm/PlayerBuildRules.java`,
`actor/PlayerIdentity.java`, `actor/ChargenController.java`,
`esm/ChargenQuestionTexts.java` + 2 tests. Savesettings:
`save/SaveFormat.java`, `save/SaveStore.java`, `save/QuickSavePicker.java`,
`save/SaveSnapshot.java`, `settings/SettingsStore.java`,
`settings/SettingsCatalog.java`, `settings/SettingsFileParser.java`
+ 3 tests. Perunit: `esm/ItemUnit.java`, `esm/ContainerStore.java`,
`esm/ItemRefNum.java`, `esm/InventoryStateCodec.java`,
`esm/ItemStoreFill.java` + 3 tests. (29 main + 16 tests; perunit
Phase 0 = this chunk alone, rollback = delete files.)

**Phase 1 — ESM parse consolidation (one integrator, §4.2).**
`EsmFile`/`EsmReader`/`CellRef`/`EsmNpc`/`EsmCreature`/`EsmSpell`/
`EsmBirthSign`/`EsmObject` edits + new `esm/EsmFaction.java`
(integrator-owned, C-13): GMST maps, FACTION, CREA services,
transport lists (verify subrecords first, C-16), NPC `SCRI`, CellRef
per-unit fields (ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/NAM9), placed-item
`ItemUnit` construction, `F_PCStart=0x2`, birthsign texture
(optional, chargen B-1), `TextEncoding` threading (decode at
`EsmReader.java:253`), gold id set (perunit T43 — implementation-time
lookup, §5 U-6). Gate: parse tests over bundled ESM data; no behaviour
change for existing paths (decode default win1252 ≡ today's Latin-1
for ASCII range).

**Phase 2 — world-side stores + measurer skin (two chunks, disjoint files).**
Perunit Phase 1: `render/ContainerOpen.java`, `render/ItemTake.java`
(+ `CellSceneBuilder` signature tasks T20/T21 — coordinate single
owner with §4.4). Measurer: `ui/MwFont.java` IT-1/IT-2 (Unicode char
ids, zero-size glyphs, short-`.tex` warn), `ui/GameFonts.java`
IT-3/IT-4 (delegate to `FontRegistry`, retain `Parsed`, scale by
`guiFontSize/fileFontSize`). Gate: book/journal rendering smoke with
real measurer behind `BookWindowScreen`; perunit world items carry
entries (player still receives ids at the seam).

**Phase 3 — perunit player store (the behavioural cut).**
Perunit T01–T12, T27–T37, T41-bridge (§4.3): player `ContainerStore`,
slot→unit worn, barter exact-entry transfer, `ItemTransferRules`
facades over the store, `EquipRules`/`CombatRules`/`MagicRules`
`ItemUnit` overloads, merchant stock as store. `remove()` contract
changes to literal mutate-then-report — update encoding tests in the
same phase (perunit §5). Gate: two same-record swords with different
condition wear/break independently; filled+empty soul gems coexist.
This phase gates Ph.6 spell apply and Ph.7 chargen J-3 (C-5/C-15).

**Phase 4 — boot foundations (one integrator, `JvmMwApp` + `actor/`).**
Construct `SettingsStore` (+catalog seed from `DebugVars` statics,
savesettings task 1 — music-volume default stays the tuned 0.24);
game-clock/play-time fields (C-10); `PlayerStats` bulk
apply/restore + `Spells.usedPowers` snapshot (C-14); measurer wiring
IT-6 (`BookWindowScreen` render align + prod `ImageProvider`), IT-7
(registry at startup), IT-8 (`JournalBooks` with real measurer,
`russian` from encoding, clamped `guiFontSize`). Gate: journal/book
paginate with real fonts at font sizes 12/16/18; settings survive
restart (store-only entries disclosed).

**Phase 5 — dialogue switch + spell services (one integrator series).**
Dialogue T1–T6 and spell T1–T2 merged (§4.1): construct
`DialogueWindowScreen`+`PersuasionScreen` with N1 as `Provider`,
live supplier (no frozen snapshot), goodbye-commit exit paths,
`ActorServices` via `ServiceTriggers.servicesFor`, refusal via C-2
adapter, service routing to barter/spell screens/travel/companion,
restock policy (C-6/C-10), retire `DialogueScreen` + `DialogueSelect`
callers. Construct the 13 spell screens (spell T1) here. Gate:
first-match reply changes playtested as expected-diffs (C-3);
service refusal speaks INFO and opens nothing; persuasion rolls move
gold/disposition with temp/perm split.

**Phase 6 — spell inventory triggers + applies (one integrator).**
Spell T3/T4 on `ItemUnit` (classify-before-consume; REPA/APPA/gem
branches; teach/insert/charge/health/gold applies via
`GeneratedRecords` + dual-map sync C-17), then T5 restock hookup with
Ph.5, and T6 station activation **last** (`CellSceneBuilder` ACTI pick
branch + known-station-script special-case, spell R3 disclosed).
Gate: each of the 13 trigger-table rows (spell §4) opens its screen
with guards (combat predicate from Ph.8 — if Ph.8 not yet landed,
T3 ships behind the predicate task brought forward into this phase;
see §4.5). Sequencing inside the phase: predicate → T3 → T4 → T6.

**Phase 7 — chargen boot gate (one integrator series).**
Chargen J-1..J-7 (§4.6): menu-before-world boot, nine screens +
`ChargenController` seated, `ApplyCallback` (identity, `BuildResult`
→ `PlayerStats`/`Spells`/`ActorVitals`, avatar rebuild), Esc-veto
overlay (J-6; `UiStack` hooks already landed — verify only),
`LoadingScreen` mount (J-7). Debug bypass modes keep today's
`startupLoadKey()` behaviour (chargen §4.1). Gate: new game runs
name→race→class→birth→review with back-also-selects; review Esc
vetoes to menu overlay; bypass modes unchanged.

**Phase 8 — NPC stores + avatar/combat seam (one integrator).**
Perunit T13–T20 (NPC `ContainerStore`s, wear/health/recharge per
unit) + chargen M-1/M-2 (synthetic template) + player-in-combat
predicate (spell R2) — single `NpcMannequin` owner (C-15). If Ph.7
landed first, this phase re-cuts J-3 avatar writes onto stores;
recommended: land Ph.8's `NpcMannequin` rewrite immediately before
Ph.7's J-3 sub-task. Gate: NPC worn-item condition independent per
unit; combat guards refuse inventory triggers (sInventoryMessage2/3/5).

**Phase 9 — save/settings wiring + deletions.**
Savesettings tasks 2–7 (collect/apply snapshot with
`InventoryStateCodec` body + `PlayerIdentity` header, C-11/C-12;
`SaveGameScreen`/`SettingsScreen` providers; wait-autosave;
quicksave key — F5 conflict needs explicit owner choice, §5 U-8),
then perunit Phase 4 deletions (`ItemInstance`, facades, pooled
maps) only after in-game comparison on the same save (perunit §4e).
Gate: savesettings §5.6 acceptance sketch passes; deletion phase is
revertable only by reverting Ph.3+Ph.8 — do not rush it to close the
batch.

## 4. Integrator tasks grouped by shared file

99 claimed items merge into the grouped edits below (one owner per
file per phase; § references are to the owning spec). Files with no
edit: `esm/BookTypeset.java`, `esm/BookFormatter.java`,
`esm/JournalBooks.java` (measurer seams complete), `ui/UiStack.java`/
`ui/UiScreen.java` (hooks landed, chargen §0 — verify only),
`actor/ActorVitals.java` bases via V-1 only, `esm/JournalEntry.java`,
`ui/WaitDialogScreen.java` (autosave hook lives in `JvmMwApp`).

### 4.1 `JvmMwApp.java` — one owner, landed in phase order

- Ph.2 seam only: none (world-side projection at `ItemTake` callers).
- Ph.3 (perunit T01–T12): player store replaces `playerLoot`/
  `playerItems`/`wornBySlot`; pickup/take/script-sink add entries;
  counts/gold from store; barter exact-entry commit; inventory
  window stacks from `liveEntries()`; equip/use on clicked unit;
  worn-weapon helpers; recharge tick → `rechargeItems`; encumbrance
  loops; worn seed/prune by entry.
- Ph.4 (savesettings task 1; measurer IT-7/IT-8; clock C-10):
  construct `SettingsStore`+`SaveStore`, seed catalog from
  `DebugVars`; `TextEncoding`+`FontRegistry` once at startup; pass
  measurer/resolver/`"DefaultFont"` to `JournalBooks`/
  `DialogueWindowScreen`/`BookFormatter`; game-clock + play-time
  accumulator fields.
- Ph.5 (dialogue T1–T6 ≡ spell T1–T2, merged): construct
  `DialogueWindowScreen`+`PersuasionScreen`+13 spell screens, seat
  N1 `Provider` and listeners; live supplier replaces frozen
  snapshot; goodbye-commit on every exit; service routing via C-2
  refusal adapter; `ActorServices` computation; restock policy;
  retire `DialogueScreen`. Spell-buy spell lists + training
  snapshots computed here (spell T2).
- Ph.6 (spell T3/T4, then T5/T6): `classifyUse` before consume in
  `useEquipOne`; listener applies (teach/gold/charge/health/gem
  spend/Azura re-add/training advance) on `ItemUnit`; station
  activation last.
- Ph.7 (chargen J-1..J-7): boot gate, nine chargen screens +
  `ChargenController`/`PlayerIdentity` construction, `ApplyCallback`,
  real major/minor/sameSpec in `playerSkillUsed` (J-4), store
  snapshots after first pump (J-5), Esc-veto overlay (J-6),
  `LoadingScreen` (J-7). Retire `seededPlayerSpells()` on this path
  only (J-3/R-7 — bypass modes keep it).
- Ph.9 (savesettings tasks 2–7): `collectSnapshot`/`applySnapshot`
  (cell → `placeEye` → stats/vitals/store loot/spells/journal/maps),
  `SaveGameScreen`/`SettingsScreen` providers, wait-autosave hook,
  quicksave/quickload keys (F5 decision U-8), play-time stamp +
  `Saves/character` writes.

### 4.2 `esm/EsmFile.java` + `esm/EsmReader.java` (+ new `esm/EsmFaction.java`) — Ph.1, one pass

Merged parse list (dialogue T7 + spell parse + perunit T38/T39 +
chargen S-1/B-1 + measurer IT-5): GMST string/float/int maps;
FACTION records → `EsmFaction` (C-13 layout: NAME/FNAM/RNAM/FADT
60×i32/ANAM+INTV min-on-duplicate; lenient parse); CREA AIDT services
word; NPC+CREA transport destinations (verify subrecords C-16);
NPC `SCRI` script id field (with `esm/EsmNpc.java` T7b + transport
list; `esm/EsmCreature.java` services+transport fields);
`readRef` per-unit subrecords ANAM/BNAM/XSOL/CNAM/INDX/XCHG/INTV/NAM9
→ `esm/CellRef.java` fields (perunit T40; FLTV/KNAM/TNAM/UNAM stay
skipped, door scope); placed-item construction builds `ItemUnit`
(perunit T39, call sites in Ph.2); `esm/EsmSpell.java` `PCSTART=0x2`
(S-1); `esm/EsmBirthSign.java` texture field (B-1, optional);
`EsmReader` decode via `TextEncoding` (IT-5, replaces fixed
ISO-8859-1 `EsmReader.java:253`; `readName` stays ASCII);
`esm/EsmObject.java` `isGoldId` set (perunit T43).
`LoadedCell` copies must carry new fields (C-17). Savesettings needs
no `EsmFile` edit slice 1 (its §5.5 verified-no-edit) — the Phase 1
pass must not break that assumption for header fields.

### 4.3 Item-store rules files — Ph.3 (bridge) / Ph.9 (deletion)

`esm/ItemTransferRules.java` (perunit T31–T33: facades over
`ContainerStore` in Ph.3, deleted Ph.9; `remove` becomes literal
mutate-then-report — callers pre-check `count(id)`),
`esm/ItemModel.java` (T29/T30: `ref`=unitId, builders fill per-unit
fields), `esm/EquipRules.java` (T27/T28: slot→unit, prune by entry),
`esm/BarterRules.java` (dialogue T9a unclamped `derivedDisposition`
overload + perunit T34 entry transfer + spell T1 `buyPrice` binding
— one edit series), `esm/TradeBorrow.java` (T35 entry sets),
`esm/CombatRules.java` (T36) and `esm/MagicRules.java` (T37)
`ItemUnit` overloads (bridge-delegate, deleted Ph.9),
`esm/ItemInstance.java` (T41 `fromUnit` bridge, class deleted Ph.9),
`debug/EngineConsole.java` (T42: condition helpers → unit; `items.dump`
needs owner approval per batch §9 char-15 hold).

### 4.4 World/pick files — Ph.2, Ph.6, Ph.8 (single owner each)

`render/ContainerOpen.java` (perunit T22–T24: `Placed.contents` →
store via `ItemStoreFill`, take=`unstack`, putBack=`addImp`),
`render/ItemTake.java` (T25/T26: `Placed` carries unit from CellRef
fields, `activate` hands unit to caller),
`render/CellSceneBuilder.java` (perunit T20/T21 signatures Ph.2;
spell ACTI pick branch + `lookedNpc`-style accessor Ph.6 — one
`activateLooking` rewrite covering door/container/item/actor/
activator, do not stack two partial rewrites).

### 4.5 `render/NpcMannequin.java` — Ph.8 single series (C-15)

Perunit T13–T19 (per-actor stores, wear exact units incl. shield/
armour normalized health, recharge tick over entries,
`setPlayerItemState(ContainerStore)`, slot→unit worn) + chargen
M-1/M-2 (synthetic template from `PlayerIdentity` honouring chosen
head/hair, worn-seed preservation, auto-equip re-run) + spell R2
player-in-combat predicate. If Ph.6 spell T3 needs the predicate
first, pull **only the predicate** forward into Ph.6 (read-only over
combat states) and land the store rewrite in Ph.8.

### 4.6 Actor/screen files by phase

Ph.4: `actor/PlayerStats.java` (chargen P-1/P-2 + savesettings
task 10 merged: bulk apply/restore incl. pools, progress, level
counters; `person()` mercantile seed overwritten on chargen path
only), `actor/Spells.java` (savesettings task 11 `usedPowers`
snapshot/restore; chargen J-3 uses existing list API),
`actor/ActorVitals.java` (chargen V-1 `applyDerivedBases`:
health `floor(0.5*(Str+End))`, magicka PC-mult×Int — constant
pending U-5 confirmation). Ph.5–6 screens need no edits (landed
stage-3 shells; listeners seated in `JvmMwApp`).
Ph.7: `ui/CharacterScreen.java` (chargen C-1 sheet feed, once).
Ph.9: `ui/SaveGameScreen.java` (savesettings task 8: mode discipline,
overwrite-confirm, extended `Slot`), `ui/SettingsScreen.java`
(task 9 Cancel contract — decision U-9 before touching),
`debug/DebugVars.java` (task 12: no new knobs; align only if
catalog-clamp-wins chosen), `jvm-mw/.gitignore` (task 13:
`settings.cfg`, `saves/` — verify launch-dir roots first).
Frozen: `esm/DialogueSelect.java` (C-3; spell's conditional
Function_Choice edit dropped), `esm/DialogueScripts.java` gets
dialogue T8a (`goodbye`/`addtopic` commands + sink) in Ph.5.

### 4.7 Integrator-owned new files beyond the 29

`esm/EsmFaction.java` (Ph.1, C-13; + test recommended);
dialogue T8 translation loader (`topicKeyword`/`topicStandardForm`
seeding — identity stub acceptable slice 1, disclosed);
dialogue T9 settings/world-time surface **merged into**
savesettings `SettingsStore` + Ph.4 clock (C-8/C-10) — do not create
a second store. Total batch new files: 29 + 2 = 31 main, 16–17 tests.

## 5. Risks and unresolved register

Consolidated from all six specs + prior results 7/8; nothing here is
silently resolved by this plan.

- **U-1 Dialogue tally residual (prior result 7).** Claimed
  121/87 vs 120 fns/86 PARTIAL expanded (117 rows/83). Source of the
  remaining 1 unidentifiable from spec tables; integrator corrects
  the tally line when §4 lands. Design unaffected.
- **U-2 MyGUI-external measurer semantics (measurer §3).**
  `BlockMeasurer.textHeight` pitch (candidates `guiFontSize+2` /
  font `defaultHeight` / `guiFontSize`) and `EditText` wrap
  comparison are unverifiable from this tree; `IFont.getDefaultHeight`
  for TTF and `FontManager` default-font name likewise (assumed
  `"DefaultFont"` from `formatting.hpp:17`). Settle with in-game
  OpenMW A/B at font sizes 12/16/18 before claiming formatter PORTED.
  Measure/render split (measurer §4d, highest risk) persists as
  disclosed drift until A/B.
- **U-3 Creature dialogue absent (C-16).** `say()`, creature topics/
  services/transport travel entry have no activation path; scoped
  out, not faked. Revisit needs a creature-talk design.
- **U-4 UiStack body depth.** `canExit` veto + `onFrame` verified by
  signature/citation (dialogue §4c, chargen §0), not body-read in
  either audit. Ph.5/Ph.7 verify behaviourally at the Esc paths.
- **U-5 Vanilla GMST values unconfirmed.** Chargen GMSTs
  (`fPCbaseMagickaMult`, `fAutoPCSpellChance`, `iAutoPCSpellMax`,
  `iAutoSpellAttSkillMin`, `fEffectCostMult`) asserted as keys only;
  `MagicRules.spellCost:744` mult handling vs `autocalcspell`
  `fEffectCostMult` path flagged for `PlayerBuildRules` verification.
  No GMST dump was read by any spec — confirm before hardcoding.
- **U-6 Perunit implementation-time lookups.** OpenMW `isGold` id set
  (T43, Ph.1) and `getRemainingUsageTime` for non-light items
  (assumed 0, perunit §4b) not read/audited; verify against
  `mwclass` at implementation. Bound-item registry has no Java
  surface: `Flag_Bound` stays always-false, disclosed (unfixable
  this batch). Script attach/`onpcadd`/listener notifications have
  no Java surface (seam only); lazy container resolution not ported.
- **U-7 Chargen fidelity limits.** Race/class/review/text-input
  sub-dialog bodies inventoried via `mwgui_character_misc.md` +
  landed-screen citations, not re-read in full (chargen §2E);
  `ChargenController` headless screen-driving test deferred (needs
  libGDX stage). Deviations R-1 (script→linear), R-2 (NPDT bug at
  `mechanicsmanagerimp.cpp:141` deliberately not replicated), R-3
  (magicka recompute order) stand as disclosed in chargen §4.4.
- **U-8 F5 key conflict (savesettings §5.4a).** Java F5 = pathgrid
  toggle (`JvmMwApp.java:748`); upstream F5 = quicksave. Owner-visible
  choice required in Ph.9 (move toggle or pick another key); picking
  wrong silently breaks one feature.
- **U-9 Settings Cancel semantics (savesettings §5.4b).** Upstream
  has no Cancel (live-apply, save on close); Java shell applies live
  but claims discard. Decide (drop Cancel vs true staging) before
  Ph.9 task 9. Related open choices: HUD/crosshair binding to
  `DebugVars.hud` master toggle vs store-only (savesettings §5.3).
- **U-10 Transport subrecords + combat predicate (spell §5.2/R2).**
  Transport destination subrecord names in `loadnpc.cpp`/
  `loadcrea.cpp` not inspected (member/getter only) — pre-coding
  verification in Ph.1. Player-in-combat predicate not body-read in
  `NpcMannequin` (no equivalent in `JvmMwApp`); exact missing surface
  named, built Ph.8 (or pulled into Ph.6, §4.5).
- **U-11 Save-format honesty limits (savesettings §5.4).**
  `.jvmsave` v1 is deliberately not `.omwsave` v37 (nine record-owner
  writers do not exist); snapshot excludes pooled item state (until
  Ph.9 codec), merchant stock/gold, talked-to set, effect instances,
  and all world/cell object state — placed-object changes, dead
  actors, container contents reset on load. Canonical settings
  rewrite vs upstream comment-preserving save; strict store bool vs
  lenient `DebugVars` bool co-exist by design slice 1.
- **U-12 Behaviour-change PRs need playtest expectations.** Dialogue
  first-match switch (C-3) and perunit `remove()` contract change
  (§4.3) alter visible behaviour on real data; both must land with
  called-out expected diffs, not as silent fixups. Perunit Ph.4
  deletions are irreversible without reverting Ph.3+Ph.8.

### Batch acceptance (one line per area)

Dialogue: topics learn/refresh, goodbye commits, persuasion rolls,
refusal blocks services, barter temp-disposition commits at goodbye.
Measurer: real measurer behind book/journal/dialogue at 12/16/18,
Unicode book text, Cyrillic journal index. Spell: all 13 trigger
rows open with guards and applies on `ItemUnit`. Chargen: menu-first
boot, full creation sequence, bypass modes intact. Save/settings:
savesettings §5.6 sketch incl. corrupt/too-new handling. Perunit:
two same-record swords independent, gems independent, recharge-to-
full restack, signed restock counts — matching OpenMW on same save
before deletions (Ph.9).


