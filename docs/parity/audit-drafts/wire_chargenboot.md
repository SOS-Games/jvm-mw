# wire_chargenboot — boot gate + chargen sequence wiring spec

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Java root: `jvm-mw/core/src/main/java/io/github/jvmmw`.

Implementation status (Dec 2026, chargen pass): S-1, V-1, P-1,
M-1/M-2 landed; ChargenController audited and fixed (create-class
Back getters, listener-driven picker pop, setStores late-feed,
start reset); J-1..J-7 and C-1 seated in `JvmMwApp` (boot gate,
ApplyCallback build apply, Esc veto overlay, loading overlay for
the census load). Save/settings shells stay inert; the chargen
door script exit and preview-by-actor remain open (see
`../missing-items.md`).

Prior rows read first: `mwgui_batch_plan.md` §§8-9 (char chunk, tasks
[char-1]/[char-7]) and `stage3_wiring_needs.md` §5 (chargen sequence rows).
Audit only: no Java edited. Strict bar: PORTED only when behaviour matches
including side effects (UiStack push/pop, store mutation, avatar rebuild,
sound). Pure sub-function ports inside `esm/ChargenRules.java` are credited
in the Reason column but do not by themselves make an orchestrating OpenMW
function PORTED.

## 0. Evidence

OpenMW bodies read in full: `mwgui/charactercreation.cpp` (1-723),
`mwgui/mainmenu.cpp` (1-382), `mwgui/birth.cpp` (1-314),
`mwgui/charactercreation.hpp`, `mwgui/mainmenu.hpp`, `mwgui/mode.hpp`,
`mwmechanics/mechanicsmanagerimp.cpp:121-247,414-484`,
`mwmechanics/autocalcspell.cpp` (1-326),
`mwmechanics/creaturestats.cpp:397-417`, `mwmechanics/npcstats.cpp:222-266`,
`mwstate/statemanagerimp.cpp:164-197`, `mwworld/worldimp.cpp:265-352,2215-2235`,
`mwgui/windowmanagerimp.cpp:551-565,723-739`,
`mwscript/guiextensions.cpp:213-242`, `components/esm3/loadspel.hpp:33-38`,
`components/esm3/loadmgef.hpp:34`.
Race/class/review/text-input sub-dialog bodies were inventoried in
`mwgui_character_misc.md` (677-row draft); §2E summarises their landed-screen
status without re-counting them here.
Java bodies read: `JvmMwApp.java` boot/load/skill/avatar sections,
`actor/PlayerStats.java` (full), `actor/ActorVitals.java` (full),
`actor/ActorStats.java`, `actor/Spells.java` (full),
`esm/ChargenRules.java` (full), `esm/EsmRace.java`, `esm/EsmClass.java`,
`esm/EsmBirthSign.java`, `esm/EsmSpell.java`, `esm/EsmNpc.java`,
`esm/EsmFile.java` parsers + `LoadedCell`, `ui/UiStack.java` + `ui/UiScreen.java`
(full), all nine landed chargen/main-menu screens (ctors, listeners, `show*`),
`ui/StatsSheetModel.java` Input, `render/NpcMannequin.java` avatar rebuild.

Headline (verified on disk, supersedes two stage-3 notes):

- The merged `UiStack` edit has landed: top layer, `containsMode`/
  `removeMode`, `canExit()` veto + `onFrame(dt)` on `UiScreen`, focus
  save/restore, `textFieldFocused` (`ui/UiStack.java:25,90,106,136`;
  `ui/UiScreen.java:55,60`). `stage3_wiring_needs.md` §0/§7.2 is stale here.
- `JvmMwApp` has zero references to any chargen screen or `ChargenRules`.
  Boot is `requestLoad(startupLoadKey(), false)` at `JvmMwApp.java:721`,
  defaulting to the exterior Seyda Neen grid (`:693`, `TestData.TOWN_GRID_*`),
  with `PlayerStats.person()` 40/5 seed (`:202`, `PlayerStats.java:78-90`)
  and hardcoded starter spells (`:240-246`). Nothing is wired yet.

## 1. Boot flow

### 1.1 OpenMW: menu before world, script-driven chargen

1. `State_NoGame` shows `GM_MainMenu` (`mwgui/mainmenu.cpp:124-148`):
   `updateMenu()` builds the state-dependent button set (return only when
   Running; savegame only when Running, `chargenstate == -1` and saving
   allowed, `:308-311`; loadgame only when a character exists, `:313-315`;
   credits only in NoGame). Background is `MenuVideo` (BIK) or static
   `textures\menu_morrowind.dds` (`:237-274`).
2. New game: `onNewGameConfirmed` (`:150-154`) removes `GM_MainMenu` and calls
   `StateManager::newGame()` (`mwstate/statemanagerimp.cpp:164-197`):
   `setNewGame(true)` (`mwgui/windowmanagerimp.cpp:551-565` — `disallowAll()`
   GW windows, fresh `CharacterCreation`, re-register as `StatsListener`),
   then `World::startNewGame(false)` (`mwworld/worldimp.cpp:265-352`):
   `setupPlayer()` (`:2215-2235`, Player NPC record), `chargenstate = 1`
   (`:289`), five global-script ticks (`:313-314`), optional new-game video.
3. The Morrowind.esm chargen script (not C++) drives step order via
   `EnableNameMenu`/`EnableRaceMenu`/`EnableClassMenu`/`EnableBirthMenu`/
   `EnableStatsReviewMenu` opcodes (`mwscript/guiextensions.cpp:215-219`),
   each an `OpShowDialogue` push of `GM_Name/GM_Race/GM_Class/GM_Birth/
   GM_Review`. `WindowManager::updateVisible` forwards the top mode to
   `CharacterCreation::spawnDialog` (`mwgui/windowmanagerimp.cpp:723-739`).
4. `spawnDialog` (`mwgui/charactercreation.cpp:154-303`) constructs the one
   dialog, sets Next-button visibility from the creation stage
   (`CSE_*`, `charactercreation.hpp:120-129`), and floors the stage
   (Race⇒NameChosen, Class/Pick/Create/Generate⇒RaceChosen,
   Birth⇒ClassChosen, Review⇒BirthSignChosen).
5. Each Done handler applies via `MechanicsManager::setPlayer*` (§1.2) then
   `handleDialogDone` (`:707-722`): pop; if `CSE_ReviewNext` push Review;
   else if stage already ≥ completed stage push the next mode (the
   post-review edit-return chain); else bank the stage and push nothing —
   the script's next `Enable*Menu` continues the first pass. Every Back
   handler also applies (`selectRace`/`selectPickedClass`/… run on Back
   too), then pop + push previous mode. Review row clicks set
   `CSE_ReviewNext` and jump; Review Done just pops. Review never exits
   via Esc (`review.hpp` exit()).
6. Apply mapping (each `setPlayer*` mutates the Player record/state, sets
   `mRaceSelected`/`mClassSelected`, calls `buildPlayer()`,
   `mwmechanics/mechanicsmanagerimp.cpp:414-484`):

| Step | Call @ f4bec41 | Effect |
|---|---|---|
| Name | `setPlayerName` :414-424 | Player NPC `mName`; `mUpdatePlayer` |
| Race | `setPlayerRace` :426-447 | `mRace/mHead/mHair/male`; `renderPlayer()`; `mRaceSelected=true` |
| Class (stock/generated) | `setPlayerClass(RefId)` :456-468 | Player NPC `mClass` |
| Class (custom) | `setPlayerClass(Class)` :470-484 | insert class record, then as above |
| Birthsign | `setPlayerBirthsign` :449-454 | `Player::setBirthSign` (no flag) |

7. `buildPlayer()` (`:121-247`) is a full recompute on every apply:
   `recalculateMagicka()`; reset level/stat pools from NPDT; clear spells;
   if race selected: attributes := RADT (sex-specific), skills := 5 + RADT
   bonus, add race powers; if sign set: add sign powers; if class selected:
   favored attributes +10, minor +10 / major +25, specialization skills +5;
   `updateHealth()`; `autoCalcPlayerSpells` (F_PCStart selection); dynamics
   current := modified; `unequipAll()` + `autoEquip()`. Attribute resets
   read NPDT skills at `:141` (upstream bug, §4.3 R-2).

### 1.2 Java today (contrast)

`create()` builds UI then immediately `requestLoad(startupLoadKey())`
(`JvmMwApp.java:713-722`); exterior default, census interior only via
`cell`/`interior` args or the `:1038-1041` census+prison-ship pair load.
No menu gate, no chargen stage machine, no player identity fields anywhere
(name/race/head/hair/class/birthsign absent from `PlayerStats` and
`JvmMwApp`), major/minor flags hardcoded false at
`JvmMwApp.java:2106` (see `PlayerStats.java:156-157` comment), vitals are
`ActorVitals.person()` placeholders 100/100/150, spells are the
`fireball`/`hearth heal`/`flame` seed. Avatar template is heuristic
(`NpcMannequin.pickAvatarTemplate:878-900` — any male Imperial/Nord/… NPC
in the cell), so race/gender/head/hair choices have nothing to bind to.

## 2. Inventory (77 functions)

Status key: PORTED = behaviour + side effects match. PARTIAL = landed Java
covers part (screen, pure helper, or approximation) but a named side effect
or wiring step is absent. MISSING = no Java equivalent. SKIPPED = no Java
counterpart by platform decision. All OpenMW cites `@ f4bec41`.

### 2A. `mwgui/charactercreation.cpp` (32)

| OpenMW function | Lines | Java location | Status — reason |
|---|---|---|---|
| `sGenerateClassSteps` (anon) | 45-78 | `esm/ChargenRules.generateClassStep:65` | PARTIAL — 6-way shuffle + `vo\misc\chargen qaN.wav` path exact; dice roll injected (vs internal `rollDice(6)`), voice not played, Fallback texts injected |
| `CharacterCreation` ctor | 84-104 | — | MISSING — no stage/attribute/skill-map state; `PlayerStats.person()` 40/5 seed is not this |
| `setAttribute` | 106-111 | `ui/StatsSheetModel` (snapshot only) | PARTIAL — review feed exists as data; no live StatsListener store |
| `setValue(DynamicStat)` | 113-130 | — | MISSING — no HBar/MBar/FBar review routing |
| `setValue(SkillValue)` | 132-137 | `ui/StatsSheetModel` (snapshot only) | PARTIAL — as `setAttribute` |
| `configureSkills` | 139-146 | `ChargenRules` none; `StatsSheetModel.Input` lists | PARTIAL — major/minor lists modelled as inputs; no configure call site |
| `onFrame` | 148-152 | `UiScreen.onFrame:60` (hook landed) | PARTIAL — hook exists, chargen never ticks review |
| `spawnDialog` | 154-303 | nine `ui/*Screen.show*` + `ChargenRules.stageFloorFor:216` | PARTIAL — dialogs + floors exist; no spawn/push owner, Next-button rule unwired (`showNextButton:263` unused) |
| `onReviewDialogDone` | 305-309 | `ReviewScreen.Listener.onBegin` | PARTIAL — callback shape matches; no controller pop/externalisation |
| `onReviewDialogBack` | 311-318 | `ReviewScreen.Listener.onBack` | PARTIAL — callback exists; `CSE_ReviewBack`→Birth navigation unwired |
| `onReviewActivateDialog` | 320-341 | `ReviewScreen.Listener.onJumpTo` + `Section` | PARTIAL — jump targets modelled; `CSE_ReviewNext` return chain unwired |
| `selectPickedClass` | 343-358 | `PickClassScreen.Listener.onDone/onBack` | PARTIAL — id handed out; `setPlayerClass` apply + `mPlayerClass` cache absent |
| `onPickClassDialogDone` | 360-365 | `PickClassScreen.onDone` | PARTIAL — stage advance (`handleDialogDone`) unwired |
| `onPickClassDialogBack` | 367-373 | `PickClassScreen.onBack` | PARTIAL — back also selects in OpenMW; Java back applies nothing |
| `onClassChoice` | 375-396 | `ClassChoiceScreen.Listener` (4 callbacks) | PARTIAL — four-way choice modelled; mode pushes unwired |
| `onNameDialogDone` | 398-408 | `ChargenNameScreen.Listener.onDone` | PARTIAL — name handed out; `setPlayerName` apply absent |
| `selectRace` | 410-425 | `RaceDialogScreen.Listener.onDone` + `PreviewCallback` | PARTIAL — race/sex/head/hair handed out; store insert + `renderPlayer`/avatar rebuild absent |
| `onRaceDialogBack` | 427-433 | `RaceDialogScreen.onBack` | PARTIAL — back-also-selects semantics unwired |
| `onRaceDialogDone` | 435-440 | `RaceDialogScreen.onDone` | PARTIAL — stage advance unwired |
| `selectBirthSign` | 442-451 | `BirthDialogScreen.Listener.onDone` | PARTIAL — id handed out; `setPlayerBirthsign` apply absent |
| `onBirthSignDialogDone` | 453-458 | `BirthDialogScreen.onDone` | PARTIAL — stage advance unwired |
| `onBirthSignDialogBack` | 460-466 | `BirthDialogScreen.onBack` | PARTIAL — back-also-selects + push `GM_Class` unwired |
| `selectCreatedClass` | 468-500 | `CreateClassScreen.Listener.onDone` (indices) | PARTIAL — editor hands out spec/attrs/skills; record build (`mSkills[i][1]=major,[0]=minor`) + store insert absent; dialog kept alive on Back not modelled |
| `onCreateClassDialogDone` | 502-507 | `CreateClassScreen.onDone` | PARTIAL — stage advance unwired |
| `onCreateClassDialogBack` | 509-516 | `CreateClassScreen.onBack` | PARTIAL — OpenMW selects on Back for consistency; unwired |
| `onClassQuestionChosen` | 518-540 | `ClassQuestionScreen.choose:145` + `ChargenRules.tallyAnswer:105` | PARTIAL — tally exact; `stopSay()`, out-of-range→`GM_Class` pop/push unwired; screen auto-advances instead |
| `showClassQuestionDialog` | 542-676 | `ClassQuestionScreen.showQuiz/showResult` + `ChargenRules.generatedClassId:123` | PARTIAL — vote table (incl. unreachable Bard :611) exact, steps exact; InfoBox construction, result-dialog split, voice `say()` absent |
| `selectGeneratedClass` | 678-688 | `ClassQuestionScreen.Listener.onGenerated` | PARTIAL — generated id handed out; `setPlayerClass` + class cache absent |
| `onGenerateClassBack` | 690-696 | `ClassQuestionScreen.onBack` | PARTIAL — back-also-selects unwired |
| `onGenerateClassDone` | 698-703 | `ClassQuestionScreen.onGenerated` (Next on result) | PARTIAL — stage advance unwired |
| `~CharacterCreation` | 705 | — | SKIPPED — trivial default dtor; no Java resource to release |
| `handleDialogDone` | 707-722 | `ChargenRules.nextAfterDone:250` | PARTIAL — pure decision exact (ReviewNext / stage≥completed / bank); pop/push side effects unwired |

### 2B. `mwgui/mainmenu.cpp` (14)

| OpenMW function | Lines | Java location | Status — reason |
|---|---|---|---|
| `MenuVideo::run` | 29-55 | — | SKIPPED — BIK playback thread; no decoder (batch-plan decision) |
| `MenuVideo` ctor | 57-71 | — | SKIPPED — same; `MainMenuScreen` mounts no background art |
| `MenuVideo::resize` | 73-79 | `MainMenuScreen.onResize:100` (pane only) | SKIPPED — video stretch rule has no surface |
| `MenuVideo` dtor | 81-93 | — | SKIPPED — thread/widget teardown, no counterpart |
| `MainMenu` ctor | 95-112 | `ui/MainMenuScreen:36` | PARTIAL — column exists; version text, animated-menu probe (`video/menu_background.bik` exists), controller-menu flag absent |
| `onResChange` | 114-122 | `MainMenuScreen.onResize:100` | PARTIAL — recentres pane; no `updateMenu` rebuild, no video resize |
| `setVisible` | 124-148 | `UiStack.push` + screen `show` conventions | PARTIAL — no main-menu-vs-in-game distinction, no key-focus-to-load/new rule, background gating absent |
| `onNewGameConfirmed` | 150-154 | `MainMenuScreen.Listener.onNewGame` | PARTIAL — callback exists; `removeGuiMode` + `StateManager::newGame` chain absent (boot gate, §4) |
| `onExitConfirmed` | 156-159 | `MainMenuScreen.Listener.onExit` | PARTIAL — callback exists; quit request unwired |
| `onButtonClicked` | 161-209 | `MainMenuScreen` buttons + `Listener` | PARTIAL — New/Load/Options/Credits/Exit mapped; return/savegame buttons, in-game confirm dialogs (`#{OMWEngine:*Confirmation}`), `Menu Click` sound, credits BIK absent |
| `onControllerButtonEvent` | 211-235 | — | SKIPPED — no gamepad layer |
| `showBackground` | 237-274 | — (`BackgroundImage` widget exists, unmounted here) | PARTIAL — static-texture path portable but not mounted; stretch setting absent |
| `exit` | 276-285 | `UiScreen.canExit` (default true) | PARTIAL — veto algebra differs: settings-open closes settings first; NoGame refuses pop (Esc→nothing/false). Java `MainMenuScreen` does not override `canExit` |
| `updateMenu` | 287-381 | `MainMenuScreen.captions:90` (fixed column) | PARTIAL — fixed New/Load/Options/Credits/Exit; state-dependent set (return/savegame/load gating, version visibility, 64px image-button layout, bottom-vs-centre anchoring) absent |

### 2C. Apply + spawn points (19)

| OpenMW function | Lines | Java location | Status — reason |
|---|---|---|---|
| `MechanicsManager::buildPlayer` | mechanicsmanagerimp.cpp:121-247 | — | MISSING — no equivalent anywhere; `PlayerStats.person()` seed + `ActorVitals.person()` placeholders do not recompute race/class/sign/spells/vitals/equip |
| `MechanicsManager::setPlayerName` | :414-424 | — | MISSING — no player name field to set |
| `MechanicsManager::setPlayerRace` | :426-447 | — | MISSING — no race/sex/head/hair state; `buildPlayer` + `renderPlayer` absent |
| `MechanicsManager::setPlayerBirthsign` | :449-454 | — | MISSING — no birthsign state; sign powers never granted |
| `MechanicsManager::setPlayerClass(RefId)` | :456-468 | — | MISSING — no class state, no major/minor flags |
| `MechanicsManager::setPlayerClass(Class)` | :470-484 | — | MISSING — custom class never materialised as a record |
| `autoCalcNpcSpells` | autocalcspell.cpp:29-137 | — | SKIPPED — NPC autocalc is outside player-build scope (own area when NPC stats derive) |
| `autoCalcPlayerSpells` | :139-216 | — | MISSING — F_PCStart selection unimplemented (no `weakest`/`autoCalc` hits in Java); `MagicRules.spellCost:744` exists as a dependency |
| `attrSkillCheck` | :218-247 | — | MISSING — TargetSkill/TargetAttribute gate unimplemented |
| `calcWeakestSchool` | :249-299 | — | MISSING — per-effect cost/skill-term walk unimplemented |
| `calcAutoCastChance` | :301-325 | — | MISSING — chance formula unimplemented (player path passes empty school) |
| `StateManager::newGame` | statemanagerimp.cpp:164-197 | — (`JvmMwApp.create:721` direct load) | MISSING — no state machine (NoGame/Running), no cleanup/failure-to-menu path |
| `World::startNewGame` | worldimp.cpp:265-352 | — | MISSING — no Player-record setup, `chargenstate` global, script ticks, or new-game video gate |
| `World::setupPlayer` | :2215-2235 | cell loads only (`JvmMwApp:1038-1041,3497`) | MISSING — Census/Prison cells load, but no canonical Player record binding/avatar template source |
| `WindowManager::setNewGame` | windowmanagerimp.cpp:551-565 | — | MISSING — no disallowAll/chargen-listener lifecycle (Java equivalent: GW gating n/a; controller lifetime, §4) |
| `installOpcodes` (chargen segment) | guiextensions.cpp:213-242 (215-219) | — | MISSING — no `Enable*Menu` script execution; Java chargen script does not run (see §4.3 R-1) |
| `NpcStats::levelUp` | npcstats.cpp:222-244 | `PlayerStats.levelUp:200`, `LevelUpRules` | PARTIAL — progress/health/level core matches; dialog-side attribute application is separate area (`LevelUpScreen` landed, unwired) |
| `NpcStats::updateHealth` | :246-252 | — | PARTIAL — formula absent; `ActorVitals` bases are placeholders, not `floor(0.5*(Str+End))` |
| `CreatureStats::recalculateMagicka` | creaturestats.cpp:397-417 | — | PARTIAL — absent; magicka base placeholder 100, no PC-mult × Intelligence derivation |

### 2D. `mwgui/birth.cpp` (12)

| OpenMW function | Lines | Java location | Status — reason |
|---|---|---|---|
| `sortBirthSigns` (anon) | 27-31 | `BirthDialogScreen.show:107` sort | PARTIAL — order differs: Java `CASE_INSENSITIVE_ORDER` vs C++ byte-wise `std::string` compare |
| `BirthDialog` ctor | 38-70 | `ui/BirthDialogScreen:50` | PARTIAL — list/detail exist; birthsign image widget, double-click accept, key focus absent |
| `setNextButtonShow` | 72-92 | — (screen Next always shown) | PARTIAL — OK/Next/Done caption rule (`sOK`/`sNext`/`sDone`) unwired; `ChargenRules.showNextButton` unused |
| `onOpen` | 94-106 | `BirthDialogScreen.show:105` | PARTIAL — sorts + opens; preselect-current-sign from `Player` + key focus absent |
| `setBirthId` | 108-123 | `BirthDialogScreen.getBirthId` (+ internal select) | PARTIAL — selection exists; external preselect-by-id entry point absent |
| `onOkClicked` | 127-132 | `BirthDialogScreen` Next handler :63 | PARTIAL — none-selected guard equivalent; unwired in app |
| `onAccept` | 134-140 | — | PARTIAL — double-click/Enter accept absent (list rows are buttons) |
| `onBackClicked` | 142-145 | `BirthDialogScreen.onBack` | PARTIAL — callback only; navigation unwired |
| `onSelectBirth` | 147-158 | `BirthDialogScreen` row select + `categorize` | PARTIAL — detail refresh exists; same-id early-out equivalent only |
| `updateBirths` | 162-193 | `BirthDialogScreen.show:105` | PARTIAL — sorted list matches modulo comparator; empty-current→first-sign default differs (Java selects index 0 always) |
| `updateSpells` | 195-287 | `BirthDialogScreen.rebuild/categorize` | PARTIAL — ability/power/spell split matches; texture image, GMST category labels (`sBirthsignmenu1`/`sPowers`/`sBirthsignmenu2`), effect widgets, canvas sizing absent; missing spell records skipped in both |
| `onControllerButtonEvent` | 289-313 | — | SKIPPED — no gamepad layer |

### 2E. Sub-dialogs inventoried in the character-misc draft (not re-counted)

`mwgui/race.cpp`, `mwgui/class.cpp` (pick/create/generate-result/choice),
`mwgui/review.cpp`, `mwgui/textinput.cpp`, `InfoBoxDialog` bodies are
inventoried function-by-function in `mwgui_character_misc.md` with all rows
MISSING at draft time. Landed Java now provides the screens
(`RaceDialogScreen`, `PickClassScreen`, `CreateClassScreen`+`PickerScreen`,
`ClassQuestionScreen`, `ClassChoiceScreen`, `ReviewScreen`,
`ChargenNameScreen`); every row therefore moves MISSING→PARTIAL on wiring
grounds alone (callbacks exist, app side effects do not), except gamepad
handlers (SKIPPED) and the noted deviations: 3D race preview is an
integrator callback, race detail prints raw skill indices (no name map),
review renders via `StatsSheetModel` lines instead of live setters.
`ReviewScreen.canExit()==false` (`:137`) correctly carries
`review.hpp:29` Esc refusal — effective only once the controller pushes it
and `JvmMwApp` honours the veto (§4 J-6). No fidelity claim beyond the
draft + screen-header citations is made in this spec.

**Tallies (77 = 0 PORTED / 52 PARTIAL / 17 MISSING / 8 SKIPPED).**
2A: 0/29/2/1 · 2B: 0/9/0/5 · 2C: 0/3/15/1 · 2D: 0/11/0/1.
PORTED is legitimately zero under the strict bar: every orchestrating
function's side effects (stack push/pop, store insert, `buildPlayer`,
avatar rebuild, voice/sound) are absent in Java. Exact pure sub-ports that
do exist: vote table, question shuffle/tally, stage floors,
`nextAfterDone`, `showNextButton`, body-part filter
(all `esm/ChargenRules.java`, test-backed by `ChargenRulesTest`).

## 3. GMST / constants / ESM fields touched

Java has no GMST store and no Fallback store (verified: no matches outside
comments/constants in `esm/`). Vanilla values below must be confirmed
against a Morrowind.esm GMST dump before hardcoding — this spec asserts
keys and roles, not values.

| Key / field | OpenMW use @ f4bec41 | Java presence |
|---|---|---|
| GMST `sName` | name-dialog label, charactercreation.cpp:165 | Absent — `ChargenNameScreen` hardcodes "Enter your name" |
| GMST `sOK`/`sNext`/`sDone` | dialog OK captions, birth.cpp:58,72-92 (pattern in all chargen dialogs) | Absent — screens hardcode Next/Back |
| GMST `sBirthsignmenu1`/`sPowers`/`sBirthsignmenu2` | birth category labels, birth.cpp:245 | Absent — `BirthDialogScreen` uses own labels |
| Fallback `Question_1..10_Question/AnswerOne/AnswerTwo/AnswerThree` (40 strings) | quiz texts, charactercreation.cpp:49-53 | Absent — injected via `ChargenRules.QuestionStep`; no text supplier exists |
| Fallback `Movies_New_Game` | new-game video gate, worldimp.cpp:334 | Absent — no video path (SKIPPED class) |
| GMST `fPCbaseMagickaMult` | player magicka base, creaturestats.cpp:405; autocalc baseMagicka, autocalcspell.cpp:144-147 | Absent — `ActorVitals` placeholder 100 |
| GMST `fAutoPCSpellChance` | PCStart chance gate, autocalcspell.cpp:172-175 | Absent |
| GMST `iAutoPCSpellMax` | PCStart count cap, :208-211 | Absent |
| GMST `iAutoSpellAttSkillMin` | attr/skill gate, :225-244 | Absent |
| GMST `fEffectCostMult` | weakest-school cost, :273-283 | Absent (contrast `MagicRules.spellCost:744` — verify its mult handling when wiring PlayerBuildRules) |
| GMST `iLevelUpTotal`, `fLevelUpHealthEndMult`, `iLevelUp01..10Mult` | level-up application, npcstats.cpp:226,237,263 | Partially — hardcoded counterparts in `SkillRules`/`LevelUpRules` (separate area; build only needs the health formula) |
| ESM NPC `NPDT` (level, 27 skills, 8 attributes) | buildPlayer reset seed, mechanicsmanagerimp.cpp:133-141 | Present — `EsmNpc.level/attributes/skills` (`EsmNpc.java:30,45-47`), but Player record is never bound (`setupPlayer` missing) |
| ESM RACE `RADT` (7 skill bonuses, 16 attrs, heights/weights, flags) + `NPCS` powers | race apply, :152-171 | Present — `EsmRace.attributeValues/skillBonuses/powers/playable` (`EsmRace.java:24-42`), parsed `EsmFile.java:1591-1615` |
| ESM BSGN `NAME/FNAM/DESC/NPCS` (+ texture) | birthsign apply + image, :181-184, birth.cpp:214-215 | Powers present (`EsmBirthSign.java:22`, `EsmFile.java:1625-1645`); **texture field absent** — exact missing surface for the birth image |
| ESM CLAS `CLDT` (2 favored attrs, spec, 5×[minor,major], playable) | class apply + custom build, :192-215, charactercreation.cpp:475-492 | Present — `EsmClass.favoredAttributes/specialization/skillPairs` (`EsmClass.java:19-39`), parsed `EsmFile.java:1694-1711` |
| ESM SKILL `SKDT` specialization; school via MGEF | +5 spec bonus :211-215; weakest school autocalcspell.cpp:289-291 | Present — `EsmSkill.specialization` parsed `EsmFile.java:1666`; school on `EsmMagicEffect.school:21` |
| ESM SPEL `SPDT` flags/type | F_PCStart=2 selection, autocalcspell.cpp:159; type filter :157 | **Partial — `F_PCStart` constant absent**: `EsmSpell.java:18-20` defines only AUTOCALC 0x1 / ALWAYS 0x4 (loadspel.hpp:35-37) |
| ESM MGEF `MEDT` flags (TargetSkill 0x1 / TargetAttribute), base cost, magnitude/duration flags | autocalcspell.cpp:231-283 | Partial — `EsmMagicEffect.flags/school` present (`:21,23`); Target* constants unverified in Java — define in PlayerBuildRules |
| ESM BODY parts (playable/skin/gender/first-person/race) | race head/hair lists, race.cpp via ChargenRules | Present — `EsmBodyPart` + `ChargenRules.bodyPartsFor:271`; `LoadedCell.bodies` (`EsmFile.java:2158`) |
| Store order (SPEL iteration) | autocalc traversal sensitivity, autocalcspell.cpp:55-56 comment | Present — `EsmFile.spells` is `LinkedHashMap` (file order); `LoadedCell.spells` carries it (`EsmFile.java:2149`) |
| Global `chargenstate` (-1/1) | save-button gate mainmenu.cpp:309; new-game mark worldimp.cpp:289-292 | Absent — no globals store; Java Load button always shown |

## 4. Implementation

### 4.1 Design (boot flow)

Menu-before-world-load, OpenMW-shaped: `buildUi()` already runs before
`requestLoad` (`JvmMwApp.java:713-721`). Boot gate pushes `MainMenuScreen`
immediately, then loads the Census Office + Prison Ship pair behind it
(the `:1038-1041` key) so chargen opens over the loaded chargen cell —
the Java analogue of `startNewGame` placing the player before
`EnableNameMenu`. New is inert until the pump finishes (gate on
`isLoading()`); Load/Options push their landed shells (no persistence /
no settings store — inert, disclosed); Exit quits. Debug entry modes
(`shotMode`, `tpMode`, `cell`/`interior` args, `uiPreview`,
`avatarPreview`) bypass menu + chargen entirely, preserving current
`startupLoadKey()` behaviour.

Chargen controller owns the stage machine (`ChargenRules.CreationStage`
+ floors + `nextAfterDone`). First pass: Done applies, pops, controller
pushes next dialog (emulating the chargen script's next `Enable*Menu`;
R-1). Back applies then pushes previous (OpenMW back-also-selects).
Review jumps set `CSE_ReviewNext`; the next Done anywhere returns to
Review per `nextAfterDone`. Review Begin ends creation: pop all chargen
screens, enable normal play. Esc on a vetoing screen (Review) follows
`exitCurrentGuiMode` (windowmanagerimp.cpp:755-779): push `MainMenuScreen`
as overlay instead of popping.

Apply mapping onto Java state (per `buildPlayer` order, §1.1 step 7):

| Choice | Identity state | `PlayerStats` bases | `Spells` (`knownSpells`) | Vitals / avatar |
|---|---|---|---|---|
| Name | `name` | — | — | sheet title only |
| Race+sex+head+hair | `raceId,female,headId,hairId` | attrs := `EsmRace.attributeValue(i,male)` ×8; skills := 5 + RADT bonus | + `race.powers` | synthetic template NPC (race/sex/head/hair) → `rebuildPlayerAvatar`; height/weight via race |
| Class (stock/picked/generated/custom) | `EsmClass` snapshot | favored attrs +10; minor +10, major +25; spec skills +5; store major/minor sets (§4.3 P-1) | — | — |
| Birthsign | `birthsignId` | — | + `sign.powers` | — |
| Every apply | — | rebuild from NPDT seed each time (5-base reset, then race, then class) | clear + race powers + sign powers + `autoCalcPlayerSpells` selection | health := `floor(0.5*(Str+End))`; magicka := PC-mult × Int; currents := bases; auto-equip re-run |

Major/minor flag source: the chosen `EsmClass.skillPairs[slot][0]` =
minor, `[1]` = major (loadclas order; confirmed by
charactercreation.cpp:490-491 and `EsmClass.java:22-23`). Same-spec at
use time: `loadedCell.skillsByIndex[i].specialization == class.specialization`.
`PlayerStats.skillUsed(...,major,minor,sameSpec)` already takes the three
booleans (`PlayerStats.java:159-160`); today `JvmMwApp:2106` passes
`false,false,false`. `StatsSheetModel` major/minor/misc grouping consumes
the same sets.

### 4.2 New files (disjoint; 4 main + 2 tests = 6)

1. `esm/PlayerBuildRules.java` — pure `buildPlayer` equivalent:
   `BuildInputs` (NPDT seed arrays, `EsmRace`, `EsmClass` or null,
   `EsmBirthSign` or null, ordered `List<EsmSpell>`, effects-by-index,
   `EsmSkill[]`) → `BuildResult` (attr bases, skill bases, ordered spell
   adds). Ports race/class/sign application plus
   `autoCalcPlayerSpells`+`attrSkillCheck`+`calcWeakestSchool`+
   `calcAutoCastChance` (autocalcspell.cpp:139-325) behind vanilla-GMST
   named constants with OpenMW line refs. Headless-testable.
2. `actor/PlayerIdentity.java` — mutable holder: `name, raceId, female,
   headId, hairId, birthsignId, EsmClass clazz` (stock ref or built
   custom value). Derives `isMajor/isMinor(skillIdx)`,
   `majorSkillIndices()/minorSkillIndices()` from `clazz.skillPairs`;
   `displayName(race/class/sign maps)` helpers for Review/sheet.
3. `actor/ChargenController.java` — stage machine + screen seating.
   Ctor takes `UiStack`, the nine screens, store snapshots
   (races/classes/bodies/spells/skillsByIndex lists+maps), question
   steps, and an `ApplyCallback` (`onName/onRace/onClass/onBirthsign/
   onBuild(identity, PlayerBuildRules.BuildResult)/onFinished`) the
   integrator implements in `JvmMwApp`. Implements every screen
   `Listener` (incl. `RaceDialogScreen.PreviewCallback` →
   `ApplyCallback.onPreview`, `CreateClassScreen` picker push/pop),
   owns `CreationStage`, floors, `nextAfterDone` navigation, and
   back-also-selects. Builds custom `EsmClass` values per
   charactercreation.cpp:468-500 (`[1]=major,[0]=minor`).
4. `esm/ChargenQuestionTexts.java` — the 40 Fallback question/answer
   strings as data + `buildSteps(Random)` producing 10
   `ChargenRules.QuestionStep`s via `generateClassStep` (roll 0..5).
   Single supplier so the absent-Fallback deviation lives in one file.
5. Test: `esm/PlayerBuildRulesTest.java` — race-only, race+class,
   +birthsign, PCStart cap/weakest-swap, chance/baseMagicka refusals,
   major/minor/spec deltas (fake spell/effect fixtures).
6. Test: `actor/PlayerIdentityTest.java` — major/minor derivation for
   stock + custom classes, null-class defaults. (Controller navigation
   decisions are already covered by `ChargenRulesTest`; screen-driving
   tests need a headless stage and are deferred — R-5.)

### 4.3 Integrator tasks by existing file (15)

`JvmMwApp.java` (7):
- J-1 Boot gate: in `create()`, when not in a bypass mode, push
  `MainMenuScreen` after `buildUi()` and `requestLoad` the census key
  (reuse the `:1038-1041` pair) instead of `startupLoadKey()`; keep
  `chargeState` boolean mirroring `chargenstate` (menu Load/save gating
  is inert until persistence exists — disclose, do not fake).
- J-2 Construct the nine chargen screens with the standard
  `(skin,panel,divider)` triple (screens already built for preview
  wiring patterns at `:4017-4204` show the seam), construct
  `ChargenController` + `PlayerIdentity`, seat `MainMenuScreen.Listener`
  (New→`controller.start()` once loaded; Load→push `SaveGameScreen`
  shell; Options→`SettingsScreen` shell; Credits→status text no-op;
  Exit→`Gdx.app.exit()`).
- J-3 `ApplyCallback` implementation: write identity; on build, apply
  `BuildResult` via `PlayerStats.setAttribute/setSkill` loops, rebuild
  `knownSpells` (`removeAllSpells` + race/sign powers + PCStart picks;
  select first spell or `""`), recompute `ActorVitals` bases, rebuild
  avatar from synthetic template, re-run auto-equip seeding
  (`avatarSeeded` path). Retire `seededPlayerSpells()` on this path only.
- J-4 `playerSkillUsed` (`:2098-2113`): pass real
  major/minor/sameSpec from identity (`skill.specialization` vs class).
- J-5 Feed `loadedCell` store snapshots into the controller after first
  pump completes (`races/classes/bodies/spells/skillsByIndex`,
  `EsmFile.java:2149-2158`); chargen `show*` calls happen only after.
- J-6 Esc path (`:726-736`): if `uiStack.handleEscape()` fails due to
  veto (`canExit()==false`, e.g. Review) push `MainMenuScreen` overlay
  (unless top is already the menu); TextField focus already owned by
  `UiStack.textFieldFocused()` — keep camera keys gated on it during
  chargen (verify `chargen-name` typing does not fall through).
- J-7 Mount landed `LoadingScreen` on `isLoading()` (plan [char-8]) so
  the census-under-menu load has progress feedback; menu stays on top.

`actor/PlayerStats.java` (2):
- P-1 Store class flags: `boolean[27] major/minor` + `int specialization`
  with `setClassFlags(EsmClass)`, `isMajor/isMinor`, `sameSpec(EsmSkill)`
  (or delegate entirely to `PlayerIdentity` — pick one owner; spec
  prefers `PlayerIdentity` + J-4 read, P-1 then reduces to a bulk
  `applyBases(int[] attrs,int[] skills)` setter task).
- P-2 `person()` mercantile debug seed (`:88`) is overwritten by the
  chargen build on the new-game path (disclose: barter debug lever
  survives only in bypass modes).

`actor/ActorVitals.java` (1):
- V-1 `applyDerivedBases(float strength, float endurance, float intel)`
  setting `baseHealth=floor(0.5f*(Str+End))`,
  `baseMagicka=PC_MULT*Int` (vanilla constant, §3), fatigue base kept
  from Player NPDT when parsed else 150 placeholder (disclosed); then
  `restore()` (buildPlayer sets current:=modified).

`render/NpcMannequin.java` (2):
- M-1 Build a synthetic `EsmNpc` template from `PlayerIdentity`
  (race/female/head/hair/class-less) and thread it into
  `buildAvatar`/`rebuildPlayerAvatar` instead of
  `pickAvatarTemplate` heuristic, honouring chosen head/hair ids over
  template defaults.
- M-2 Preserve current worn-seed behaviour (`avatarSeedIds`) across
  race-change rebuilds; re-run `autoEquip` on the synthetic template
  (buildPlayer unequipAll+autoEquip analogue).

`esm/EsmSpell.java` (1):
- S-1 Add `PCSTART = 0x2` + `pcStart()` (loadspel.hpp:36).

`esm/EsmBirthSign.java` + `esm/EsmFile.java` (1, optional):
- B-1 Parse birthsign texture subrecord into a new `texture` field
  (loadbsgn) for `BirthDialogScreen` image; deferrable — screen works
  without it. No other `EsmFile` edit: maps already flow to `LoadedCell`.

`ui/CharacterScreen.java` (1):
- C-1 Feed the C-key sheet from `StatsSheetModel.build` with identity
  major/minor lists (shared with plan [char-11]; land once).

No edit: `ui/UiStack.java`, `ui/UiScreen.java` (merged hooks landed,
§0), `actor/Spells.java` (API sufficient), `debug/EngineConsole.java`
(`chargen.generate` remains HELD per plan §2). `ui/StatsWatcher` feed
(plan [char-13]) is a separate area; chargen review uses snapshot
inputs, not live watch events.

Sequencing: S-1 → PlayerBuildRules (+test) → PlayerIdentity (+test) →
ChargenQuestionTexts → ChargenController → M-1/M-2 template →
V-1/P-1 → J-1..J-7 (boot gate last; J-5 after first-load pump exists) →
C-1. Prerequisites already satisfied: ESM parses/maps, all nine screens,
`ChargenRules`, UiStack hooks, census pair load.

### 4.4 Risks / deviations (disclosed)

- R-1 Script-driven → linear: OpenMW order comes from the ESM chargen
  script's `Enable*Menu` calls (not ported; no script runner for it).
  Controller emulates first-pass order + `handleDialogDone` return
  chain. Vanilla-equivalent for stock data; modded chargen scripts
  would diverge (accepted, named).
- R-2 Upstream bug not replicated: buildPlayer seeds attributes from
  `mNpdt.mSkills` (mechanicsmanagerimp.cpp:141). Spec seeds from NPDT
  attributes (`EsmNpc.attributes`). Impact ~nil once race is selected
  (attributes overwritten); differs only for pre-race rebuilds.
- R-3 `recalculateMagicka` order: upstream runs it on pre-reset stats
  (:128) and never recomputes base after race/class apply in the same
  call (final loop sets current:=modified only). Spec computes magicka
  after apply (correct-order deviation, disclosed); visible only if
  Intelligence changes mid-chargen.
- R-4 No GMST/Fallback stores: values hardcoded as named constants
  (confirm from GMST dump, §3); GMST-modded data diverges (plan R3).
  Question voice lines (`say chargen qaN.wav`) not played — no voice
  hook seated; texts ship in ChargenQuestionTexts.
- R-5 Avatar fidelity: synthetic-template rebuild approximates
  `renderPlayer`; beast-race head/hair, height scaling, and re-equip
  edge cases (buildPlayer comment :241-246) need playtest evidence.
  Controller has no headless screen-driving test (needs a stage);
  navigation logic is covered at the `ChargenRules` level only.
- R-6 Menu incompleteness accepted for slice 1: no return/savegame
  buttons, no version text, no BIK/static background mount, no
  `sCharGenState` gating, Load/Options are shells, Credits inert,
  no `Menu Click` sound (global UI-sound seam still open).
- R-7 Debug-mode coupling: `person()` mercantile seed and
  `seededPlayerSpells()` remain load-bearing for shot/preview/bypass
  modes and barter tests; J-3/P-2 must not remove them globally.
- R-8 Census staging: chargen overlays the loaded Census cell
  off-screen (camera parked); if the census pair load is slow/failing
  the gate must fail visible (loading caption), never soft-lock New.

