# Audit draft: mwgui character/misc (function level)

Chunk: `mwgui-character-misc`. OpenMW pin `f4bec41444214a7903bebd178389ca22ca13f646` (read-only at `D:/coding/morrowind/openmw/apps/openmw/mwgui`). File-level statuses already exist in `docs/parity/coverage_mwgui.md`; this draft is the function-level pass for implementation. It agrees with that file on every chunk file (PARTIAL: console, debugwindow, hud, loadingscreen, statswindow; MISSING: the rest).

## Method and counting

- Inventory: regex `ClassName::method(` over each `.cpp`, then filtering to chunk-own classes. Five regex hits are base-class calls inside bodies, not definitions, and are excluded: `mapwindow.cpp:857,1170,1221,1310` (`LocalMapBase::` calls) and `messagebox.cpp:29` (`clear()` call in the destructor).
- Counted rows (677): 593 own-class `.cpp` definitions + 25 `.cpp` free/anonymous helpers (incl. 16 `settings.cpp` factories) + 59 header-inline methods (`hpp` rows). Header declarations whose definition is in `.cpp` are counted once, at the `.cpp` line.
- Java evidence: scoped files opened in full (`ui/CharacterScreen.java`, `ui/HudScreen.java`, `ui/UiStack.java`, `ui/UiScreen.java`, `debug/EngineConsole.java` command registry), plus `JvmMwApp.java` wiring sections, `actor/PlayerStats.java`, `esm/SkillRules.java`, `esm/EsmClass.java`, `esm/EsmRace.java`, `esm/EsmSkill.java`, `esm/EsmNpc.java`, `esm/EsmBodyPart.java`, `esm/EsmFile.java` parsers/maps, and tests `CharacterSheetTest`/`UiStackTest`. Whole-tree searches for chargen/race/class/birth/map/travel/wait/jail/save/quickkey/messagebox/mainmenu terms returned no UI hits (only unrelated matches noted per file).
- OpenMW bodies read in full or in the cited pure-logic ranges: timeadvancer, confirmationdialog, countdialog, jailscreen, statswatcher, travelwindow, levelupdialog coins, messagebox manager, waitdialog rest logic, loadingscreen/mainmenu flows, hud setters, console execute/complete, debugwindow, settings factories, charactercreation stage flow + question vote, birth spell categorization, race body-part filter, class getters, review setters, statswindow onFrame, savegamedialog slot info, quickkeys validate, mapwindow marker collection. Remaining MyGUI widget-construction bodies were classified from headers + call sites; see Unresolved in the handoff.

Headline: **functions inventoried=677 PORTED=0 PARTIAL=66 MISSING=506 SKIPPED=105**. No function in scope is fully ported; the closest equivalents are the PARTIAL rows (HudScreen bars/spell box, CharacterScreen lines, EngineConsole headless commands, loading gate/label).

Status key: PORTED = Java behavior matches. PARTIAL = Java exists; gap named in the cell. MISSING = no Java counterpart. SKIPPED = framework glue (gamepad/MyGUI chrome/OSG/Lua/destructor) with reason. All `onControllerButtonEvent`/`setActiveControllerWindow`/`getControllerButtons` rows are SKIPPED for one reason: Java has no gamepad input layer (`docs/ui-framework.md` non-goals); the keyboard/mouse path ports with each screen.

## statswindow.cpp

Java counterpart: `ui/CharacterScreen.java` (vitals/attrs/skills/worn flat lines via `JvmMwApp.appendStatsLines`, rebuilt on open in `openCharacterPane`). No grouped view, factions, effects, pin, or live refresh.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| StatsWindow::getIdealHeight() (hpp) | hpp:L17 | -- | SKIPPED -- MyGUI ideal-size constant; Scene2D Table pack() replaces |
| StatsWindow::getIdealWidth() (hpp) | hpp:L18 | -- | SKIPPED -- MyGUI ideal-size constant |
| StatsWindow::setReputation(int) (hpp) | hpp:L36 | -- | MISSING: no reputation state |
| StatsWindow::StatsWindow | L39 | ui/CharacterScreen.java:39 | PARTIAL: window+close+scroll list only; no attribute rows/tooltips, level bar, or pin |
| StatsWindow::setBounty(int) (hpp) | hpp:L42 | -- | MISSING: no bounty state |
| StatsWindow::onOpen() (hpp) | hpp:L50 | -- | SKIPPED -- resize hook; Scene2D layout automatic |
| StatsWindow::getWindowIdForLua() (hpp) | hpp:L52 | -- | SKIPPED -- Lua glue; no Lua in Java |
| StatsWindow::onMouseWheel | L95 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| StatsWindow::onWindowResize | L104 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| StatsWindow::setBar | L150 | ui/CharacterScreen.java:91 vitalsLine | PARTIAL: cur/max text only; no progress-bar widget |
| StatsWindow::setPlayerName | L163 | ui/CharacterScreen.java:60 | MISSING: no player-name state; sheet title hardcoded Character |
| StatsWindow::setAttribute | L168 | JvmMwApp.java:3297 appendStatsLines | PARTIAL: modified attribute values only; no damage/drain states or tooltips |
| StatsWindow::setValue | L184 | ui/CharacterScreen.java:96 sheetLines | PARTIAL: cur/max text; no tooltip caption |
| StatsWindow::setValue | L215 | -- | MISSING: generic string-value listener dispatch; no listener bus |
| StatsWindow::setValue | L225 | -- | MISSING: generic int-value listener dispatch; no listener bus |
| setSkillProgress(widget,progress,skillId) [free helper] | L235 | actor/SkillValue.java (pool has progress) | MISSING: skill progress text 0-100 not shown anywhere |
| StatsWindow::setValue | L253 | JvmMwApp.java:3304 appendStatsLines (skills) | PARTIAL: flat skill values only; no progress, states, or grouping |
| StatsWindow::configureSkills | L312 | actor/PlayerStats.java:156 | MISSING: major/minor flags never reach sheet (all-misc comment) |
| StatsWindow::onFrame | L332 | JvmMwApp.java:3327 openCharacterPane | PARTIAL: rebuild on open only; no live level-progress/X-mult detail or factions/sign/rep/bounty refresh |
| StatsWindow::setFactions | L384 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::setExpelled | L393 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::setBirthSign | L402 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::addSeparator | L411 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::addGroup | L423 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::addValueItem | L437 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::addItem | L469 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::addSkills | L490 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::updateSkillArea | L541 | ui/CharacterScreen.java | MISSING: grouped stats view absent; flat sheet only (JvmMwApp.appendStatsLines) |
| StatsWindow::onPinToggled | L717 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| StatsWindow::onTitleDoubleClicked | L724 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| StatsWindow::onControllerButtonEvent | L738 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| StatsWindow::setActiveControllerWindow | L746 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## statswatcher.cpp

Java counterpart: none as a class. `JvmMwApp` pushes vitals/spell/encumbrance every frame (:4328) and rebuilds the sheet on open. No change-detection bus, drowning fan-out, or name/race/class fan-out.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| StatsListener::~StatsListener() (hpp) | hpp:L19 | -- | SKIPPED -- interface dtor glue |
| StatsWatcher::StatsWatcher | L20 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsListener::setAttribute(...) (hpp) | hpp:L22 | -- | SKIPPED -- interface default no-op; Java calls directly |
| StatsListener::setValue(DynamicStat) (hpp) | hpp:L23 | -- | SKIPPED -- interface default no-op |
| StatsListener::setValue(string) (hpp) | hpp:L24 | -- | SKIPPED -- interface default no-op |
| StatsListener::setValue(int) (hpp) | hpp:L25 | -- | SKIPPED -- interface default no-op |
| StatsListener::setValue(SkillValue) (hpp) | hpp:L26 | -- | SKIPPED -- interface default no-op |
| StatsWatcher::watchActor | L27 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsListener::configureSkills(...) (hpp) | hpp:L27 | -- | SKIPPED -- interface default no-op |
| StatsWatcher::update | L32 | JvmMwApp.java:4328-4331 (per-frame push) | PARTIAL: push replaces watcher for H/M/F only; gap: change detection, drowning bar (fHoldBreathTime), name/race/class fan-out |
| StatsWatcher::addListener | L143 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::removeListener | L148 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::setAttribute | L153 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::setValue | L159 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::setValue | L165 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::setValue | L171 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::setValue | L177 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |
| StatsWatcher::configureSkills | L183 | -- | MISSING: no watcher/listener bus; direct push in JvmMwApp.java:4329 |

## charactercreation.cpp

Java counterpart: none. App boots at the census spawn with `PlayerStats.person()` fixed seed. Preview input exists (`NpcMannequin.buildPlayerAvatar`, `JvmMwApp.setupAvatarPreview`).

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| sGenerateClassSteps(number) [free helper] | L45 | -- | MISSING: Fallback Question_N_* texts + rollDice(6) answer shuffle; Java has no Fallback store |
| CharacterCreation::CharacterCreation | L84 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::setAttribute | L106 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::setValue | L113 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::setValue | L132 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::configureSkills | L139 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onFrame | L148 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::spawnDialog | L154 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onReviewDialogDone | L305 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onReviewDialogBack | L311 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onReviewActivateDialog | L320 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::selectPickedClass | L343 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onPickClassDialogDone | L360 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onPickClassDialogBack | L367 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onClassChoice | L375 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onNameDialogDone | L398 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::selectRace | L410 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onRaceDialogBack | L427 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onRaceDialogDone | L435 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::selectBirthSign | L442 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onBirthSignDialogDone | L453 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onBirthSignDialogBack | L460 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::selectCreatedClass | L468 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onCreateClassDialogDone | L502 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onCreateClassDialogBack | L509 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onClassQuestionChosen | L518 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::showClassQuestionDialog | L542 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::selectGeneratedClass | L678 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onGenerateClassBack | L690 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::onGenerateClassDone | L698 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |
| CharacterCreation::~CharacterCreation | L705 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| CharacterCreation::handleDialogDone | L707 | -- | MISSING: no chargen flow; app boots at census spawn with fixed seed stats |

## birth.cpp

Java counterpart: none. `EsmFile.java` has no BIRTHSIGN parse (verified: no hits); `esm/EsmSpell.java` exists for the spell lists.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| BirthDialog::getBirthId() (hpp) | hpp:L20 | -- | MISSING: accessor ports with dialog |
| BirthDialog::exit() (hpp) | hpp:L26 | ui/UiStack.java handleEscape | PARTIAL: pops unconditionally; OpenMW exit() can refuse |
| BirthDialog::BirthDialog | L38 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::setNextButtonShow | L72 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onOpen | L94 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::setBirthId | L108 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onOkClicked | L127 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onAccept | L134 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onBackClicked | L142 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onSelectBirth | L147 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::updateBirths | L162 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::updateSpells | L195 | -- | MISSING: no dialog; BIRTHSIGN records unparsed in EsmFile.java |
| BirthDialog::onControllerButtonEvent | L289 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## race.cpp

Java counterpart: none as a dialog. Data is partial: `esm/EsmRace.java` (heights/weights/powers; RADT bonuses skipped at `EsmFile.java:1538`, no name/playable), `esm/EsmBodyPart.java` complete-ish, preview via `NpcMannequin.buildPlayerAvatar`.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| RaceDialog::RaceDialog | L36 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::getRaceId() (hpp) | hpp:L42 | -- | MISSING: accessor ports with dialog |
| RaceDialog::getGender() (hpp) | hpp:L43 | -- | MISSING: accessor ports with dialog |
| RaceDialog::setGender(Gender) (hpp) | hpp:L46 | -- | MISSING: setter ports with dialog |
| RaceDialog::exit() (hpp) | hpp:L52 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop; refusal semantics absent |
| RaceDialog::setNextButtonShow | L124 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onOpen | L146 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::setRaceId | L195 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onClose | L213 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onOkClicked | L225 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onBackClicked | L232 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onPreviewScroll | L237 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onHeadRotate | L250 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectPreviousGender | L258 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectNextGender | L266 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectPreviousFace | L274 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectNextFace | L280 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectPreviousHair | L286 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectNextHair | L292 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onSelectRace | L298 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::onAccept | L316 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::getBodyParts | L324 | esm/EsmBodyPart.java + EsmFile.java:1631 readBody | PARTIAL: bodypart data/flags ready; gap: playable-skin selector by race/gender/part |
| RaceDialog::recountParts | L346 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::updatePreview | L357 | render/NpcMannequin.java:742 buildPlayerAvatar; JvmMwApp.java:3374 setupAvatarPreview | PARTIAL: fixed census template only; gap: prototype swap (race/gender/head/hair) rebuild |
| RaceDialog::updateRaces | L379 | esm/EsmRace.java; EsmFile.java:1530 readRace | PARTIAL: heights/weights/powers only; RADT bonuses skipped (:1538), no name/playable flag |
| RaceDialog::updateSkills | L406 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |
| RaceDialog::updateSpellPowers | L440 | esm/EsmRace.java:25 powers | PARTIAL: power ids parsed; dialog list rendering absent |
| RaceDialog::onControllerButtonEvent | L473 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| RaceDialog::onControllerThumbstickEvent | L511 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| RaceDialog::getResult | L522 | render/NpcMannequin.java:742 (preview input only) | MISSING: no race dialog |

## class.cpp

Java counterpart: none as dialogs. `esm/EsmClass.java` parses CLDT (favored attrs, specialization, skill pairs, playable, services); no display name/description fields.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| InfoBoxDialog::exit() (hpp) | hpp:L33 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop |
| GenerateClassResultDialog::GenerateClassResultDialog | L41 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| GenerateClassResultDialog::setClassId | L69 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| GenerateClassResultDialog::exit() (hpp) | hpp:L79 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop |
| GenerateClassResultDialog::onControllerButtonEvent | L81 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| GenerateClassResultDialog::onOkClicked | L107 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| GenerateClassResultDialog::onBackClicked | L112 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::getClassId() (hpp) | hpp:L114 | esm/EsmClass.java | MISSING: accessor ports with dialog |
| PickClassDialog::PickClassDialog | L119 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::exit() (hpp) | hpp:L120 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop |
| PickClassDialog::setNextButtonShow | L161 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSpecializationDialog::getSpecializationId() (hpp) | hpp:L168 | -- | MISSING: accessor ports with dialog |
| PickClassDialog::onOpen | L183 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::setClassId | L199 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectAttributeDialog::getAttributeId() (hpp) | hpp:L202 | -- | MISSING: accessor ports with dialog |
| PickClassDialog::onOkClicked | L218 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::onBackClicked | L225 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::onAccept | L230 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSkillDialog::getSkillId() (hpp) | hpp:L236 | -- | MISSING: accessor ports with dialog |
| PickClassDialog::onSelectClass | L238 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| PickClassDialog::updateClasses | L253 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| DescriptionDialog::getTextInput() (hpp) | hpp:L271 | -- | MISSING: no text-input widget use in Java ui/ |
| DescriptionDialog::setTextInput(...) (hpp) | hpp:L272 | -- | MISSING: no text-input widget use in Java ui/ |
| PickClassDialog::updateStats | L291 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::exit() (hpp) | hpp:L293 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop |
| PickClassDialog::onControllerButtonEvent | L326 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| InfoBoxDialog::fitToText | L354 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::layoutVertically | L364 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::InfoBoxDialog | L384 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::setText | L398 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::getText | L405 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::setButtons | L410 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::onOpen | L441 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::onButtonClicked | L452 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| InfoBoxDialog::onControllerButtonEvent | L466 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| ClassChoiceDialog::ClassChoiceDialog | L506 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::CreateClassDialog | L523 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::~CreateClassDialog | L613 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| CreateClassDialog::update | L615 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getName | L627 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getDescription | L632 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getSpecializationId | L637 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getFavoriteAttributes | L642 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getMajorSkills | L650 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::getMinorSkills | L661 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::setNextButtonShow | L672 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onControllerButtonEvent | L694 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| CreateClassDialog::onDialogCancel | L730 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onSpecializationClicked | L738 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onSpecializationSelected | L746 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::setSpecialization | L754 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onAttributeClicked | L764 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onAttributeSelected | L773 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onSkillClicked | L792 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onSkillSelected | L801 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onDescriptionClicked | L822 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onDescriptionEntered | L830 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onOkClicked | L836 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| CreateClassDialog::onBackClicked | L843 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSpecializationDialog::SelectSpecializationDialog | L850 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSpecializationDialog::~SelectSpecializationDialog | L889 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| SelectSpecializationDialog::onSpecializationClicked | L893 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSpecializationDialog::onCancelClicked | L907 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSpecializationDialog::exit | L912 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| SelectSpecializationDialog::onControllerButtonEvent | L918 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| SelectAttributeDialog::SelectAttributeDialog | L930 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectAttributeDialog::onAttributeClicked | L973 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectAttributeDialog::onCancelClicked | L979 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectAttributeDialog::exit | L984 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| SelectAttributeDialog::onControllerButtonEvent | L990 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| SelectSkillDialog::SelectSkillDialog | L1019 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSkillDialog::~SelectSkillDialog | L1071 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| SelectSkillDialog::onSkillClicked | L1075 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSkillDialog::onCancelClicked | L1081 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| SelectSkillDialog::exit | L1086 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| SelectSkillDialog::onControllerButtonEvent | L1092 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| SelectSkillDialog::selectNextColumn | L1125 | -- | SKIPPED -- gamepad/keyboard column navigation; Java list layout differs |
| DescriptionDialog::DescriptionDialog | L1163 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| DescriptionDialog::~DescriptionDialog | L1183 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| DescriptionDialog::onOkClicked | L1187 | esm/EsmClass.java (data only) | MISSING: no class dialogs |
| setClassImage(imageBox,classId) [free helper] | L1192 | ui/MenuTextures.java | MISSING: class backdrop art by class id not loaded for dialogs |
| DescriptionDialog::onControllerButtonEvent | L1212 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## review.cpp

Java counterpart: none. `ui/CharacterScreen.java` is the in-game sheet, not a creation review step.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| ReviewDialog::exit() (hpp) | hpp:L29 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop; OpenMW never exits via Esc |
| ReviewDialog::ReviewDialog | L36 | -- | MISSING: no creation review step |
| ReviewDialog::onOpen | L134 | -- | MISSING: no creation review step |
| ReviewDialog::onFrame | L140 | -- | MISSING: no creation review step |
| ReviewDialog::setPlayerName | L149 | -- | MISSING: no creation review step |
| ReviewDialog::setRace | L154 | -- | MISSING: no creation review step |
| ReviewDialog::setClass | L168 | -- | MISSING: no creation review step |
| ReviewDialog::setBirthSign | L175 | -- | MISSING: no creation review step |
| ReviewDialog::setHealth | L190 | ui/CharacterScreen.java:91 vitalsLine | PARTIAL: same cur/max text; gap: bar widget + description caption, review context |
| ReviewDialog::setMagicka | L200 | ui/CharacterScreen.java:91 vitalsLine | PARTIAL: same cur/max text; gap: bar widget + description caption |
| ReviewDialog::setFatigue | L210 | ui/CharacterScreen.java:91 vitalsLine | PARTIAL: same cur/max text; gap: bar widget + description caption |
| ReviewDialog::setAttribute | L220 | JvmMwApp.java:3298 appendStatsLines (attributes) | PARTIAL: values only; no increased/decreased states |
| ReviewDialog::setSkillValue | L233 | JvmMwApp.java:3304 appendStatsLines (skills) | PARTIAL: values only; no states/grouping |
| ReviewDialog::configureSkills | L255 | -- | MISSING: no creation review step |
| ReviewDialog::addSeparator | L275 | -- | MISSING: no creation review step |
| ReviewDialog::addGroup | L287 | -- | MISSING: no creation review step |
| ReviewDialog::addValueItem | L300 | -- | MISSING: no creation review step |
| ReviewDialog::addItem | L325 | -- | MISSING: no creation review step |
| ReviewDialog::addItem | L341 | -- | MISSING: no creation review step |
| ReviewDialog::addSkills | L357 | -- | MISSING: no creation review step |
| ReviewDialog::updateSkillArea | L404 | -- | MISSING: no creation review step |
| ReviewDialog::onOkClicked | L503 | -- | MISSING: no creation review step |
| ReviewDialog::onBackClicked | L508 | -- | MISSING: no creation review step |
| ReviewDialog::onNameClicked | L513 | -- | MISSING: no creation review step |
| ReviewDialog::onRaceClicked | L518 | -- | MISSING: no creation review step |
| ReviewDialog::onClassClicked | L523 | -- | MISSING: no creation review step |
| ReviewDialog::onBirthSignClicked | L528 | -- | MISSING: no creation review step |
| ReviewDialog::onMouseWheel | L533 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| ReviewDialog::onControllerButtonEvent | L542 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## mapwindow.cpp

Java counterpart: none. No map screen, local-map render target, fog/explored state, or marker store. `ui/HudScreen.java` has no minimap.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| MarkerUserData::MarkerUserData(...) (hpp) | hpp:L93 | -- | MISSING: map marker state; no map |
| MarkerUserData::isPositionExplored() (hpp) | hpp:L102 | -- | MISSING: fog-of-war explored check; no fog state |
| CustomMarkerCollection::addMarker | L116 | -- | MISSING: no map window, render target, or fog state |
| CustomMarkerCollection::deleteMarker | L123 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::MapEntry(...) (hpp) | hpp:L132 | -- | MISSING: per-cell map entry; no map |
| CustomMarkerCollection::updateMarker | L139 | -- | MISSING: no map window, render target, or fog state |
| CustomMarkerCollection::clear | L155 | -- | MISSING: no map window, render target, or fog state |
| CustomMarkerCollection::begin | L161 | -- | MISSING: no map window, render target, or fog state |
| CustomMarkerCollection::end | L166 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::notifyPlayerUpdate() (hpp) | hpp:L170 | -- | MISSING: empty hook; no map player arrow |
| CustomMarkerCollection::getMarkers | L171 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::customMarkerCreated() (hpp) | hpp:L173 | -- | MISSING: empty hook; no minimap markers |
| LocalMapBase::doorMarkerCreated() (hpp) | hpp:L174 | -- | MISSING: empty hook; no minimap markers |
| CustomMarkerCollection::size | L176 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::LocalMapBase | L183 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::~LocalMapBase | L192 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| LocalMapBase::addMapEntry | L197 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::init | L215 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::toggleFogOfWar | L232 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::applyFogOfWar | L239 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::getPosition | L253 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::getMarkerPosition | L261 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::getWindowIdForLua() (hpp) | hpp:L269 | -- | SKIPPED -- Lua glue |
| LocalMapBase::getMarkerCoordinates | L287 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::createDoorMarker | L295 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::centerView | L314 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateMarkerCoordinates | L322 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::currentDoorMarkersWidgets | L330 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateCustomMarkers | L335 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::setActiveCell | L378 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::requestMapRender | L499 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::redraw | L504 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::getWidgetSize | L510 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::setPlayerPos | L515 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::setPlayerDir | L533 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::addDetectionMarkers | L550 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::onFrame | L587 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateRequiredMaps | L613 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateDoorMarkers | L664 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateMagicMarkers | L726 | -- | MISSING: no map window, render target, or fog state |
| LocalMapBase::updateLocalMap | L757 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::MapWindow | L788 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onNoteEditOk | L872 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onNoteEditDelete | L885 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onNoteEditDeleteConfirm | L894 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onCustomMarkerDoubleClicked | L901 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onMapDoubleClicked | L909 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onMapZoomed | L942 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::zoomOnCursor | L1007 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::updateGlobalMap | L1019 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onChangeScrollWindowCoord | L1040 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setVisible | L1056 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::renderGlobalMap | L1075 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::~MapWindow | L1081 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| MapWindow::setCellName | L1083 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::createMarkerCoords | L1088 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::createMarker | L1100 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::addVisitedLocation | L1122 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::cellExplored | L1162 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onFrame | L1168 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setGlobalMapMarkerTooltip | L1174 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::getMarkerSize | L1196 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::resizeGlobalMap | L1204 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::worldPosToGlobalMapImageSpace | L1212 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::updateCustomMarkers | L1219 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onDragStart | L1228 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onMouseDrag | L1235 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onWorldButtonClicked | L1253 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onPinToggled | L1267 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| MapWindow::onTitleDoubleClicked | L1274 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| MapWindow::onOpen | L1284 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::globalMapUpdatePlayer | L1291 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::notifyPlayerUpdate | L1301 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::centerView | L1308 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setGlobalMapPlayerPosition | L1319 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setGlobalMapPlayerDir | L1326 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::ensureGlobalMapLoaded | L1335 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::clear | L1356 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::write | L1369 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::readRecord | L1381 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setAlpha | L1400 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| MapWindow::customMarkerCreated | L1408 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::doorMarkerCreated | L1417 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::asyncPrepareSaveMap | L1425 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::onControllerButtonEvent | L1430 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| MapWindow::shiftMap | L1456 | -- | MISSING: no map window, render target, or fog state |
| MapWindow::setActiveControllerWindow | L1474 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| EditNoteDialog::EditNoteDialog | L1499 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::showDeleteButton | L1518 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::getDeleteButtonShown | L1523 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::setText | L1528 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::getText | L1533 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::onOpen | L1538 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::onCancelButtonClicked | L1552 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::onOkButtonClicked | L1557 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::onDeleteButtonClicked | L1562 | -- | MISSING: no map window, render target, or fog state |
| EditNoteDialog::getControllerButtons | L1567 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| EditNoteDialog::onControllerButtonEvent | L1576 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## travelwindow.cpp

Java counterpart: none. Price input exists (`esm/BarterRules.java` buyPrice mirrors getBarterOffer); transport destinations, gold pools, rest, and teleport are absent.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| TravelWindow::getWindowIdForLua() (hpp) | hpp:L22 | -- | SKIPPED -- Lua glue |
| TravelWindow::TravelWindow | L31 | -- | MISSING: no travel service UI |
| TravelWindow::addDestination | L49 | -- | MISSING: no travel service UI |
| TravelWindow::clearDestinations | L108 | -- | MISSING: no travel service UI |
| TravelWindow::setPtr | L117 | -- | MISSING: no travel service UI |
| TravelWindow::onTravelButtonClick | L175 | -- | MISSING: no travel service UI |
| TravelWindow::onCancelButtonClicked | L232 | -- | MISSING: no travel service UI |
| TravelWindow::updateLabels | L237 | -- | MISSING: no travel service UI |
| TravelWindow::onReferenceUnavailable | L246 | -- | MISSING: no travel service UI |
| TravelWindow::onMouseWheel | L252 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| TravelWindow::onControllerButtonEvent | L261 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## countdialog.cpp

Java counterpart: none. Search of `ui/` finds no Slider/TextField use; inventory moves one unit at a time.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| CountDialog::CountDialog | L14 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::openCountDialog | L35 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::setCount | L60 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onCancelButtonClicked | L67 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onOkButtonClicked | L72 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onEnterKeyPressed | L81 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onEditValueChanged | L89 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onSliderMoved | L94 | -- | MISSING: no count picker; no Slider/TextField anywhere in ui/ |
| CountDialog::onControllerButtonEvent | L99 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## confirmationdialog.cpp

Java counterpart: none. `ui/UiStack.java` modals are whole screens; no yes/no prompt exists.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| ConfirmationDialog::ConfirmationDialog | L13 | -- | MISSING: no yes/no modal screen |
| ConfirmationDialog::askForConfirmation | L31 | -- | MISSING: no yes/no modal screen |
| ConfirmationDialog::exit | L57 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| ConfirmationDialog::onCancelButtonClicked | L64 | -- | MISSING: no yes/no modal screen |
| ConfirmationDialog::onOkButtonClicked | L69 | -- | MISSING: no yes/no modal screen |
| ConfirmationDialog::onControllerButtonEvent | L76 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## messagebox.cpp

Java counterpart: none. Feedback is the debug/status label in `JvmMwApp`; no queue, static box, or interactive buttons.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| MessageBoxManager::MessageBoxManager | L20 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::~MessageBoxManager | L27 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| MessageBoxManager::getMessagesCount | L32 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::getInteractiveMessageBox() (hpp) | hpp:L34 | -- | MISSING: accessor ports with manager |
| MessageBoxManager::clear | L37 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::resetInteractiveMessageBox | L51 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::onButtonPressed(int) (hpp) | hpp:L53 | -- | MISSING: button event dispatch; no boxes |
| MessageBoxManager::setLastButtonPressed | L60 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::onFrame | L65 | -- | MISSING: status label only; no box queue/modal |
| MessageBox::getMessage() (hpp) | hpp:L76 | -- | MISSING: accessor ports with box |
| MessageBoxManager::createMessageBox | L97 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::exit() (hpp) | hpp:L102 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop; OpenMW blocks exit |
| MessageBoxManager::removeStaticMessageBox | L124 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::createInteractiveMessageBox | L130 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::isInteractiveMessageBox | L146 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::removeMessageBox | L151 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::getActiveMessageBoxes | L164 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::readPressedButton | L169 | -- | MISSING: status label only; no box queue/modal |
| MessageBoxManager::setVisible | L177 | -- | MISSING: status label only; no box queue/modal |
| MessageBox::MessageBox | L184 | -- | MISSING: status label only; no box queue/modal |
| MessageBox::update | L200 | -- | MISSING: status label only; no box queue/modal |
| MessageBox::getHeight | L210 | -- | MISSING: status label only; no box queue/modal |
| MessageBox::setVisible | L215 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::InteractiveMessageBox | L220 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::getDefaultKeyFocus | L399 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::mousePressed | L420 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::buttonActivated | L425 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::readPressedButton | L447 | -- | MISSING: status label only; no box queue/modal |
| InteractiveMessageBox::onControllerButtonEvent | L452 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## waitdialog.cpp

Java counterpart: none. `JvmMwApp.stepHour` (:4141) advances only the day-cycle visual; no rest resolution, clock advance, or level-up trigger.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| WaitDialogProgressBar::WaitDialogProgressBar | L32 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialogProgressBar::onOpen | L39 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::getSleeping() (hpp) | hpp:L41 | -- | MISSING: no sleeping state |
| WaitDialog::autosave() (hpp) | hpp:L43 | -- | MISSING: declared in header; no .cpp definition found (verify upstream) |
| WaitDialogProgressBar::setProgress | L44 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::getProgressBar() (hpp) | hpp:L45 | -- | MISSING: accessor ports with dialog |
| WaitDialog::getWindowIdForLua() (hpp) | hpp:L47 | -- | SKIPPED -- Lua glue |
| WaitDialog::WaitDialog | L53 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::setPtr | L87 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::exit | L118 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| WaitDialog::clear | L129 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onOpen | L139 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onUntilHealedButtonClicked | L177 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onWaitButtonClicked | L184 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::startWaiting | L189 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onCancelButtonClicked | L234 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onHourSliderChangedPosition | L239 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onKeyButtonPressed | L246 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onWaitingProgressChanged | L258 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onWaitingInterrupted | L269 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onWaitingFinished | L276 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::setCanRest | L292 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::onFrame | L315 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::getControllerButtons | L331 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| WaitDialog::onControllerButtonEvent | L347 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| WaitDialog::stopWaiting | L379 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |
| WaitDialog::wakeUp | L387 | JvmMwApp.java:4141 stepHour (day-cycle visual only) | MISSING: no wait/rest dialog or rest resolution |

## timeadvancer.cpp

Java counterpart: none. Debug `[`/`]` stepHour keys only.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| TimeAdvancer::TimeAdvancer | L11 | -- | MISSING: no ticker; debug stepHour keys only |
| TimeAdvancer::run | L20 | -- | MISSING: no ticker; debug stepHour keys only |
| TimeAdvancer::stop | L30 | -- | MISSING: no ticker; debug stepHour keys only |
| TimeAdvancer::onFrame | L35 | -- | MISSING: no ticker; debug stepHour keys only |
| TimeAdvancer::getHours | L65 | -- | MISSING: no ticker; debug stepHour keys only |
| TimeAdvancer::isRunning | L70 | -- | MISSING: no ticker; debug stepHour keys only |

## loadingscreen.cpp

Java counterpart: partial in `JvmMwApp` (`isLoading()` :969, `loaderCaption` :263/:1131, status text :4361). No splash wallpaper, progress bar, or frame pacing.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| LoadingScreen::LoadingScreen | L33 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::~LoadingScreen | L57 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| LoadingScreen::findSplashScreens | L59 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::setLabel | L78 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::setVisible | L96 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::getTargetFrameRate | L103 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| CopyFramebufferToTextureCallback::operator() [anon] | L121 | -- | SKIPPED -- OSG framebuffer copy; Java GL pipeline needs no copyback |
| CopyFramebufferToTextureCallback::reset() [anon] | L131 | -- | SKIPPED -- OSG callback glue |
| DontComputeBoundCallback::computeBound() [anon] | L141 | -- | SKIPPED -- OSG bounding-sphere suppression glue |
| LoadingScreen::loadingOn | L144 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::loadingOff | L175 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::changeWallpaper | L208 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::setProgressRange | L224 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::setProgress | L232 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::increaseProgress | L246 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::needToDrawLoadingScreen | L257 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::setupCopyFramebufferToTextureCallback | L280 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |
| LoadingScreen::draw | L318 | JvmMwApp.java:969 isLoading, :1131 setLoaderCaption | PARTIAL: gate+label only; no splash wallpaper, progress bar, or pacing |

## mainmenu.cpp

Java counterpart: none. App boots into world load; no menu, credits video, or boot gate.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| MenuVideo::run | L29 | -- | SKIPPED -- BIK menu-video thread; no video decoder in Java |
| MenuVideo::MenuVideo | L57 | -- | MISSING: no menu; app boots into world load |
| MenuVideo::resize | L73 | -- | SKIPPED -- MenuVideo resize; no video decoder |
| MenuVideo::~MenuVideo | L81 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| MainMenu::MainMenu | L95 | -- | MISSING: no menu; app boots into world load |
| MainMenu::onResChange | L114 | -- | MISSING: no menu; app boots into world load |
| MainMenu::setVisible | L124 | -- | MISSING: no menu; app boots into world load |
| MainMenu::onNewGameConfirmed | L150 | -- | MISSING: no menu; app boots into world load |
| MainMenu::onExitConfirmed | L156 | -- | MISSING: no menu; app boots into world load |
| MainMenu::onButtonClicked | L161 | -- | MISSING: no menu; app boots into world load |
| MainMenu::onControllerButtonEvent | L211 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| MainMenu::showBackground | L237 | -- | MISSING: no menu; app boots into world load |
| MainMenu::exit | L276 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| MainMenu::updateMenu | L287 | -- | MISSING: no menu; app boots into world load |

## jailscreen.cpp

Java counterpart: none. No arrest/jail flow, prison teleport, or jail rest.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| JailScreen::exit() (hpp) | hpp:L17 | ui/UiStack.java handleEscape | PARTIAL: unconditional pop; OpenMW blocks exit during jail fade |
| JailScreen::getWindowIdForLua() (hpp) | hpp:L19 | -- | SKIPPED -- Lua glue |
| JailScreen::JailScreen | L23 | -- | MISSING: no jail flow |
| JailScreen::goToJail | L36 | -- | MISSING: no jail flow |
| JailScreen::onFrame | L49 | -- | MISSING: no jail flow |
| JailScreen::onJailProgressChanged | L71 | -- | MISSING: no jail flow |
| JailScreen::onJailFinished | L78 | -- | MISSING: no jail flow |

## levelupdialog.cpp

Java counterpart: data only. `actor/PlayerStats.java:200 levelUp()` banks Endurance health and clears counters; its comment (:197) states attribute gains are applied by the OpenMW dialog and Java has none yet. Multipliers ported in `esm/SkillRules.java`.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| LevelupDialog::getWindowIdForLua() (hpp) | hpp:L18 | -- | SKIPPED -- Lua glue |
| LevelupDialog::LevelupDialog | L37 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::setAttributeValues | L106 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::resetCoins | L127 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::assignCoins | L147 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::onOpen | L171 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::onOkButtonClicked | L241 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::onAttributeClicked | L267 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::getLevelupClassImage | L284 | actor/PlayerStats.java:200 levelUp | MISSING: health banked only; attribute gains need dialog |
| LevelupDialog::onControllerButtonEvent | L384 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## savegamedialog.cpp

Java counterpart: none. No save system, slot/profile store, screenshots, or persistence.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| SaveGameDialog::SaveGameDialog | L40 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onSlotActivated | L74 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onSlotMouseClick | L80 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::confirmDeleteSave | L88 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onDeleteSlotConfirmed | L98 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onDeleteSlotCancel | L121 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onSaveNameChanged | L126 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onEditSelectAccept | L133 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onClose | L141 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onOpen | L148 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::setLoadOrSave | L259 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onCancelButtonClicked | L277 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onDeleteButtonClicked | L282 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onConfirmationGiven | L288 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onConfirmationCancel | L293 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::accept | L298 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onKeyButtonPressed | L350 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onOkButtonClicked | L356 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onCharacterSelected | L361 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::onCharacterAccept | L370 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::fillSaveList | L376 | -- | MISSING: no save system or slot/profile store |
| formatTimeplayed(seconds) [free helper] | L395 | -- | MISSING: pure duration formatting; needs l10n/GMST strings (absent) |
| SaveGameDialog::onSlotSelected | L416 | -- | MISSING: no save system or slot/profile store |
| SaveGameDialog::getControllerButtons | L530 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| SaveGameDialog::onControllerButtonEvent | L536 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## quickkeysmenu.cpp

Java counterpart: none. `JvmMwApp` cycles the selected spell by key (`spells.setSelectedSpell` :237, cycle :1830); no assignable 0-9 quickkeys.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| QuickKeysMenu::onResChange() (hpp) | hpp:L27 | -- | SKIPPED -- center-on-resize glue; UiScreen.onResize app-called |
| QuickKeysMenu::QuickKeysMenu | L38 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::getWindowIdForLua() (hpp) | hpp:L49 | -- | SKIPPED -- Lua glue |
| QuickKeysMenu::clear | L69 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::validate | L81 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onOpen | L110 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onClose | L128 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::unassign | L140 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onQuickKeyButtonClicked | L173 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onOkButtonClicked | L204 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onItemButtonClicked | L209 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onMagicButtonClicked | L224 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onUnassignButtonClicked | L236 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onCancelButtonClicked | L242 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::assignItem | L247 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onAssignItem | L266 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onAssignItemCancel | L272 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onAssignMagicItem | L277 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onAssignMagic | L305 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onAssignMagicCancel | L343 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::updateActivatedQuickKey | L348 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::activateQuickKey | L357 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::onControllerButtonEvent | L468 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| QuickKeysMenuAssign::QuickKeysMenuAssign | L503 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenuAssign::onControllerButtonEvent | L547 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| QuickKeysMenu::write | L575 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| QuickKeysMenu::readRecord | L616 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| MagicSelectionDialog::MagicSelectionDialog | L688 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| MagicSelectionDialog::onCancelButtonClicked | L709 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| MagicSelectionDialog::exit | L714 | ui/UiStack.java handleEscape/pop | PARTIAL: unconditional pop; canExit refusal semantics absent |
| MagicSelectionDialog::onOpen | L720 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| MagicSelectionDialog::onModelIndexSelected | L727 | JvmMwApp.java spell cycle | MISSING: no assignable quickkeys; keys only cycle spells |
| MagicSelectionDialog::onControllerButtonEvent | L736 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |
| MagicSelectionDialog::setActiveControllerWindow | L746 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## settingswindow.cpp

Java counterpart: none. `debug/DebugVars.java` knobs + F3/F4 overlays only; no settings store, tabs, keybinds, or apply fan-out.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| SettingsWindow::onPrimaryLanguageChanged() (hpp) | hpp:L96 | -- | MISSING: delegates to onLanguageChanged; no language settings |
| SettingsWindow::onSecondaryLanguageChanged() (hpp) | hpp:L97 | -- | MISSING: delegates to onLanguageChanged |
| SettingsWindow::configureWidgets | L152 | -- | SKIPPED -- MyGUI widget-tree scaffolding; Scene2D Table replaces |
| SettingsWindow::onFrame | L225 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::getSliderLabel | L235 | -- | SKIPPED -- MyGUI slider-label lookup glue |
| SettingsWindow::SettingsWindow | L247 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onTabChanged | L466 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onOkButtonClicked | L471 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResolutionSelected | L476 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResolutionAccept | L489 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResolutionCancel | L501 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::highlightCurrentResolution | L506 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onRefractionButtonClicked | L524 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onWaterTextureSizeChanged | L532 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onWaterReflectionDetailChanged | L545 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onWaterRainRippleDetailChanged | L551 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onLightingMethodButtonChanged | L557 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onLanguageChanged | L572 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onGmstOverridesL10nChanged | L595 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onVSyncModeChanged | L601 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onWindowModeChanged | L610 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onMaxLightsChanged | L636 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onLightsResetButtonClicked | L643 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onButtonToggled | L672 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onTextureFilteringChanged | L696 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResChange | L719 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onSliderChangePosition | L725 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::apply | L773 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onKeyboardSwitchClicked | L784 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onControllerSwitchClicked | L795 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::updateControlsBox | L806 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::updateLightSettings | L849 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::updateWindowModeSettings | L872 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::updateVSyncModeSettings | L928 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::layoutControlsBox | L933 | -- | SKIPPED -- MyGUI layout glue |
| SettingsWindow::renderScriptSettings | L953 | -- | SKIPPED -- Lua script-settings page; no Lua in Java |
| SettingsWindow::onScriptFilterChange | L1002 | -- | SKIPPED -- Lua script filter; no Lua in Java |
| SettingsWindow::onScriptListSelection | L1007 | -- | SKIPPED -- Lua script list; no Lua in Java |
| SettingsWindow::onRebindAction | L1018 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onInputTabMouseWheel | L1030 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResetDefaultBindings | L1039 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onResetDefaultBindingsAccept | L1048 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onOpen | L1057 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onClose | L1069 | debug/DebugVars.java (knobs only) | MISSING: no settings store/UI |
| SettingsWindow::onWindowResize | L1077 | -- | SKIPPED -- MyGUI scroll/resize chrome; Scene2D ScrollPane/Table layout replaces |
| SettingsWindow::computeMinimumWindowSize | L1082 | -- | SKIPPED -- MyGUI minimum-size glue |
| SettingsWindow::resetScrollbars | L1108 | -- | SKIPPED -- MyGUI scrollbar glue; ScrollPane replaces |
| SettingsWindow::onControllerButtonEvent | L1114 | -- | SKIPPED -- no gamepad input layer in Java (ui-framework.md non-goals); keyboard/mouse path ports with screen |

## settings.cpp

Java counterpart: none. Panes recenter on open; nothing persists window rects.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| makeAlchemyWindowSettingValues() [free factory] | L7 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeBarterWindowSettingValues() [free factory] | L26 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeCompanionWindowSettingValues() [free factory] | L45 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeConsoleWindowSettingValues() [free factory] | L64 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeContainerWindowSettingValues() [free factory] | L83 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeDebugWindowSettingValues() [free factory] | L102 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeDialogueWindowSettingValues() [free factory] | L121 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeInventoryWindowSettingValues() [free factory] | L140 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeInventoryBarterWindowSettingValues() [free factory] | L159 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeInventoryCompanionWindowSettingValues() [free factory] | L178 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeInventoryContainerWindowSettingValues() [free factory] | L197 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeMapWindowSettingValues() [free factory] | L216 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makePostprocessorWindowSettingValues() [free factory] | L235 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeSettingsWindowSettingValues() [free factory] | L254 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeSpellsWindowSettingValues() [free factory] | L273 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |
| makeStatsWindowSettingValues() [free factory] | L292 | -- | SKIPPED -- window-rect persistence factory; Java recenters panes, no config store |

## hud.cpp

Java counterpart: `ui/HudScreen.java` partial (H/M/F bars, crosshair, enemy bar, selected-spell name+icon, overencumbrance icon; fed per frame at `JvmMwApp.java:4328`). No weapon box, minimap, cell-name banner, drowning bar, sneak/effect indicators, or clickable boxes.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| HUD::HUD | L35 | ui/HudScreen.java:53 | PARTIAL: bars/crosshair/spell/enemy/encumbrance exist; gap: HMS frames, weapon box, minimap, cell-name, effect row, drowning bar |
| HUD::getSelectedEnchantItem() (hpp) | hpp:L44 | ui/HudScreen.java | MISSING: no enchant-item state |
| HUD::getWorldMouseOver() (hpp) | hpp:L56 | -- | MISSING: no world-mouse-over state |
| HUD::getEffectBox() (hpp) | hpp:L58 | -- | MISSING: no effect-icons box |
| HUD::~HUD | L105 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| HUD::setValue | L112 | ui/HudScreen.java:275 applyValues | PARTIAL: bar fractions only; gap: cur/max tooltip captions (fatigue-negative handled by clamp) |
| HUD::setDrowningTimeLeft | L145 | -- | MISSING: no breath/drowning timer state (WaterRules tracks swimming only) |
| HUD::setDrowningBarVisible | L158 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::dropDraggedItem | L163 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onWorldClicked | L174 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onWorldMouseOver | L213 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onWorldMouseLostFocus | L241 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onHMSClicked | L247 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onMapClicked | L252 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onWeaponClicked | L257 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::onMagicClicked | L269 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::setCellName | L281 | -- | MISSING: no 5-second cell-name banner in HudScreen |
| HUD::onFrame | L293 | JvmMwApp.java:4328-4331 | PARTIAL: values/spell/encumbrance pushed per frame; gap: 5s name/weapon timers, effect icons, drowning flash |
| HUD::setSelectedSpell | L332 | ui/HudScreen.java:213 setSelectedSpell | PARTIAL: name + first-effect icon done; gap: success-chance % bar, 5s timer, tooltip |
| HUD::setSelectedEnchantItem | L365 | -- | MISSING: no enchant-item box or charge % |
| HUD::setSelectedWeapon | L385 | -- | MISSING: no weapon box or durability % |
| HUD::unsetSelectedSpell | L406 | ui/HudScreen.java:213 setSelectedSpell | PARTIAL: empty name hides box; gap: None caption flash and status reset |
| HUD::unsetSelectedWeapon | L424 | -- | MISSING: no weapon box to unset; hand-to-hand icon absent |
| HUD::setCrosshairVisible | L454 | ui/HudScreen.java:68 (crosshair actor) | PARTIAL: crosshair always drawn; no visibility toggle |
| HUD::setCrosshairOwned | L459 | -- | MISSING: no owned-crosshair state/skin |
| HUD::setHmsVisible | L471 | -- | MISSING: no HMS visibility toggle (DebugVars.hud only) |
| HUD::setWeapVisible | L479 | -- | MISSING: no weapon-box visibility |
| HUD::setSpellVisible | L485 | ui/HudScreen.java:237 | PARTIAL: spell box shown only when a spell is selected; no explicit toggle |
| HUD::setSneakVisible | L491 | -- | MISSING: no sneak indicator |
| HUD::setEffectVisible | L497 | -- | MISSING: no active-effects box |
| HUD::setMinimapVisible | L503 | -- | MISSING: no minimap |
| HUD::updatePositions | L509 | ui/HudScreen.java:156 onResize | PARTIAL: existing elements positioned; gap: weapon/effect/minimap/cell-name anchors |
| HUD::updateEnemyHealthBar | L548 | ui/HudScreen.java:263 showEnemy; JvmMwApp.java:4125 | PARTIAL: fraction+fade only; gap: enemy name label-parity |
| HUD::setEnemy | L568 | JvmMwApp.java:4126-4138 | PARTIAL: no stored-enemy setter; app pushes fraction/alpha directly |
| HUD::clear | L582 | JvmMwApp.java:4329 (per-frame push) | PARTIAL: push supersedes most resets; gap: sneak/effect/minimap clears |
| HUD::customMarkerCreated | L608 | ui/HudScreen.java | MISSING: HUD element absent |
| HUD::doorMarkerCreated | L613 | ui/HudScreen.java | MISSING: HUD element absent |

## console.cpp

Java counterpart: `debug/EngineConsole.java` + `debug/DebugCli.java` headless fixed commands (combat.ai, barter.prices, magic.spell/attributes/resistance/spells/active, skill.progression, combat.contact, movement.speeds + engine modules). No in-game window, MWScript compile/execute, history/search/autocomplete UI, or selected-object context.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| ConsoleInterpreterContext::getSelectedObject() (hpp) | hpp:L27 | -- | MISSING: no selected-object console context |
| ConsoleInterpreterContext::ConsoleInterpreterContext | L55 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| ConsoleInterpreterContext::report | L61 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::compile | L66 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::onFrame(dt) (hpp) | hpp:L67 | -- | SKIPPED -- checkReferenceAvailable glue (ReferenceInterface) |
| Console::getConsoleMode() (hpp) | hpp:L72 | -- | MISSING: no console mode state |
| Console::report | L95 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::report | L104 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::listNames | L109 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::Console | L156 | debug/EngineConsole.java:59 build | PARTIAL: headless registry only; gap: window widgets + command-history file |
| Console::~Console | L196 | -- | SKIPPED -- destructor teardown; Java GC, no OSG/MyGUI objects |
| Console::onOpen | L202 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::print | L210 | debug/EngineConsole.java:49 run | PARTIAL: returns one JSON string; gap: in-window colored log lines |
| Console::printOK | L215 | debug/EngineConsole.java CommandResult | PARTIAL: ok/error results exist; gap: window success color |
| Console::printError | L220 | debug/EngineConsole.java CommandResult | PARTIAL: error results exist; gap: window error color |
| Console::execute | L225 | debug/EngineConsole.java:53 execute | PARTIAL: fixed commands (combat.ai, barter.prices, magic.*, skill.progression, combat.contact, movement.speeds + engine modules); gap: arbitrary MWScript/Lua + selected-object context |
| Console::executeFile | L265 | debug/DebugCli.java:173 | MISSING: CLI executes stdin lines; no execute-file with per-line error reporting |
| Console::clear | L281 | debug/EngineConsole.java:59 | PARTIAL: fresh registry per run; gap: window history clear + reference reset |
| Console::commandBoxKeyPress | L286 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::acceptCommand | L374 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::toggleCaseSensitiveSearch | L401 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::toggleRegExSearch | L413 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::acceptSearchTerm | L432 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findNextOccurrence | L459 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findPreviousOccurrence | L464 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findOccurrence | L469 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findInHistoryText | L524 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findWithRegex | L544 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::findWithStringSearch | L577 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::markOccurrence | L603 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::complete | L636 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::updateSelectedObjectPtr | L781 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::setSelectedObject | L787 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::updateConsoleTitle | L803 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::setConsoleMode | L813 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::onReferenceUnavailable | L819 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::resetReference | L824 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |
| Console::initConsoleHistory | L830 | debug/EngineConsole.java (headless only) | MISSING: no in-game console window or script execution |

## debugwindow.cpp

Java counterpart: `debug/FrameProfiler.java` section/GPU counters and the F4 overlay in `JvmMwApp`. No log capture, Lua profiler (no Lua), or Bullet profile tree text.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| bulletDumpRecursive(...) [anon helper] | L20 | debug/FrameProfiler.java | MISSING: Bullet CProfile tree text formatter absent |
| bulletDumpAll(stream) [anon helper] | L80 | debug/FrameProfiler.java | MISSING: Bullet profile dump entry absent |
| DebugWindow::DebugWindow | L96 | debug/FrameProfiler.java; JvmMwApp F4 overlay | PARTIAL: counters exist as overlay text; gap: 3-tab window |
| DebugWindow::startLogRecording | L134 | debug/FrameProfiler.java (counters only) | MISSING: no log/profile window |
| DebugWindow::updateLogView | L191 | debug/FrameProfiler.java (counters only) | MISSING: no log/profile window |
| DebugWindow::updateLuaProfile | L225 | -- | SKIPPED -- Lua profiler pane; Java has no Lua runtime |
| DebugWindow::updateBulletProfile | L235 | debug/FrameProfiler.java | PARTIAL: section counters headless; gap: Bullet profile tree text |
| DebugWindow::onFrame | L250 | JvmMwApp F4 overlay (FrameProfiler) | PARTIAL: gap: 0.25s tabbed refresh |

## Implementation

Ownership for the coming batch: this chunk creates **new files only** (new `ui/*Screen.java` plus its own new `esm/`/`actor/` rules files and new tests). Every edit to an existing shared file is an integrator task, listed separately at the end of this section; none is designed into a chunk-owned file. Screens follow the established pattern in [`ui-framework.md`](../ui-framework.md) and [`CharacterScreen.java`](../../core/src/main/java/io/github/jvmmw/ui/CharacterScreen.java): extend `UiScreen`, data in through a snapshot/`show(...)` call, choices out through a `Listener`, static pure helpers exposed for headless tests (the `vitalsLine`/`sheetLines` precedent in `CharacterSheetTest`).

Existing specs to implement against (already in `docs/`): `character-creation.md`, `map.md`, `rest-waiting.md`, `level-up.md`, `trading-services.md`, `inventory-equipment.md`, `dialogue.md`, `alchemy-spellmaking.md`, `ui-framework.md`.

### New UI files (chunk-owned)

All under `core/src/main/java/io/github/jvmmw/ui/`:

1. `ChargenNameScreen.java` — name entry for GM_Name (libGDX `TextField`; Java `ui/` has no text field yet). Listener: done(name)/back. Ports `CharacterCreation::onNameDialogDone` flow.
2. `RaceDialogScreen.java` — playable race list, gender/face/hair cycling with wrap, race skill-bonus and power lists, preview callbacks. Ports `RaceDialog` list/cycle/update methods; preview rebuild stays an integrator callback (see Inputs).
3. `ClassChoiceScreen.java` — generate/pick/create/back four-way choice. Ports `ClassChoiceDialog` + `CharacterCreation::onClassChoice`.
4. `PickClassScreen.java` — playable class list + specialization/favored-attribute/skill stats pane. Ports `PickClassDialog` (`updateClasses`/`updateStats`).
5. `CreateClassScreen.java` — custom class editor: name, description, specialization, 2 favored attributes, 5 major + 5 minor skills, with sub-pickers for specialization/attribute/skill/description as nested modal screens pushed on `UiStack`. Ports `CreateClassDialog` + `SelectSpecializationDialog` + `SelectAttributeDialog` + `SelectSkillDialog` + `DescriptionDialog`. Selection model (distinct favorites/majors/minors) lives in `esm/ChargenRules.java` so it is testable without widgets.
6. `ClassQuestionScreen.java` — 10-question chargen quiz (message + 3 answer buttons) and the generated-class result view. Ports `InfoBoxDialog` (generic text+buttons, reused shape) + `GenerateClassResultDialog` + the `showClassQuestionDialog` flow.
7. `BirthDialogScreen.java` — birthsign list sorted by name, sign image, abilities/powers/spells categorization. Ports `BirthDialog::updateBirths/updateSpells` (type split via `EsmSpell` type).
8. `ReviewScreen.java` — creation review page: name/race/class/sign rows (click to jump back), vitals, attributes, grouped skills. Ports `ReviewDialog` setters + `updateSkillArea` text layout by reusing `StatsSheetModel` below.
9. `StatsSheetModel.java` — pure snapshot builder (no Scene2D types): player name/race/class/sign lines, vitals, attributes, major/minor/misc skill groups with progress, factions with current/next rank requirements, reputation/bounty, level-progress and X-multiplier detail text. Feeds the existing `CharacterScreen` (integrator routes it; importing the model is the only coupling). Ports the data half of `StatsWindow::updateSkillArea`/`onFrame` and `ReviewDialog::updateSkillArea`.
10. `CountDialogScreen.java` — slider + numeric field count picker, clamp 1..maxCount. Ports `CountDialog` (all methods except controller).
11. `ConfirmationScreen.java` — message + OK/Cancel modal. Ports `ConfirmationDialog::askForConfirmation`.
12. `MessageBoxLayer.java` — non-blocking queue actor: `message(text, stat)`, expiry `len * timePerChar`, cap 3 boxes, static-box exemption. Ports `MessageBoxManager` + `MessageBox`.
13. `InteractiveMessageBoxScreen.java` — blocking message with buttons, default focus, pressed-button result. Ports `InteractiveMessageBox` + manager interactive half.
14. `WaitDialogScreen.java` — rest/wait picker: date-time line, hour slider 1..24, until-healed button, progress bar. Ports `WaitDialog` widget half; rest-per-hour effects arrive via integrator callbacks.
15. `JailScreen.java` — jail progress bar over fade/teleport callbacks. Ports `JailScreen` widget half.
16. `LevelUpScreen.java` — 3-coin attribute picker (toggle, replace-oldest when full), multiplier previews, class image by specialization vote. Ports `LevelupDialog` widget half against `esm/LevelUpRules.java`.
17. `TravelScreen.java` — destination list with prices, gold label, affordability disabling. Ports `TravelWindow` widget half against `esm/TravelRules.java`.
18. `MapScreen.java` — world-map and local-map modes: zoom/pan, player arrow, door/magic/detection/custom markers, visited-location labels, note double-click. Ports `MapWindow` widget half against `esm/MapMath.java` + `esm/CustomMarkers.java`.
19. `LocalMapView.java` — shared local-map rendering actor (cell tiles, fog overlay, markers, compass/player arrow) used by `MapScreen` and, once the integrator mounts it, the HUD minimap. Ports `LocalMapBase` rendering half; the OSG render target is replaced by integrator-supplied map imagery (see Inputs).
20. `EditNoteScreen.java` — map-note text editor with optional delete. Ports `EditNoteDialog`.
21. `QuickKeysScreen.java` — 10 quickkey slots (+ hand-to-hand slot 10), assign-item/magic/unassign flows. Ports `QuickKeysMenu` widget half against `actor/QuickKeys.java`.
22. `MagicSelectionScreen.java` — known-spell picker for quickkey magic assignment. Ports `MagicSelectionDialog`.
23. `SaveGameScreen.java` — slot list, character picker, slot detail (level/day/health/date/time-played), save-name edit, delete-with-confirmation. Ports `SaveGameDialog` against a slot-provider interface defined in this file; persistence itself is an input gap (see Inputs) so the screen ships wired to the interface, not to storage.
24. `SettingsScreen.java` — tabbed options (video/audio/gameplay/controls) against a settings-provider interface defined in this file. Ports the widget half of `SettingsWindow`; the store and apply fan-out are integrator-owned (see Inputs). First slice may bind only existing `DebugVars` knobs.
25. `MainMenuScreen.java` — new/load/exit/credits/options button column over a static background image (no BIK). Ports `MainMenu` minus `MenuVideo`.
26. `LoadingScreen.java` — splash wallpaper + label + progress bar overlay. Ports `LoadingScreen` minus OSG copyback/pacing.
27. `ConsoleScreen.java` — in-game console window: history log, command field, search field with next/previous + case/regex toggles, completion. Ports `Console` widget half over `debug/EngineConsole` execution (headless registry reused as-is) + `ui/ConsoleText.java`.
28. `ConsoleText.java` — pure text helpers: `complete()` prefix extraction (explicit-ref strip, quote/space handling) and find-in-text (string/regex × case-sensitive). Ports `Console::complete/find*` logic.
29. `DebugWindowScreen.java` — Log Viewer tab + Bullet Profiler tab (Lua tab omitted per SKIPPED). Ports `DebugWindow` widget half; log capture needs the integrator hook (see Inputs).

### New pure-logic files (chunk-owned, headless-testable)

Under `core/src/main/java/io/github/jvmmw/esm/` unless noted. Each mirrors the existing `*Rules.java` style (named GMST constants with OpenMW line refs, static pure functions, no Scene2D/AWT types in signatures):

1. `esm/ChargenRules.java` — (a) generated-class vote table verbatim from `CharacterCreation::showClassQuestionDialog` (combat/magic/stealth counts → Warrior/Mage/Thief/Rogue/…/Pilgrim, including the unreachable Bard branch at `charactercreation.cpp:611`); (b) question-step model for `sGenerateClassSteps` (question text + 3 answers with specializations + sound path; texts injected by the integrator since Java has no Fallback store — shuffle via injected roll in 1..6); (c) creation-stage enum (`CSE_*`) and next-dialog table from `spawnDialog`/`handleDialogDone`; (d) `bodyPartsFor(bodies, raceId, female, part)` filter from `RaceDialog::getBodyParts` (playable + skin + gender + not-first-person + race); (e) custom-class selection validity (2 distinct favored attributes, 5 distinct majors, 5 distinct minors, no overlap).
2. `esm/LevelUpRules.java` — coin model from `LevelupDialog`: `coinCount = min(3, attributes with base < 100)`, toggle select, replace-oldest when full (`onAttributeClicked`), preview value `base + multiplier` capped at 100 with multiplier capped at `100 - base` (`setAttributeValues`/`onOpen`), apply-on-OK increments (`onOkButtonClicked`, clamp 100), and `getLevelupClassImage` vote table (specialization increase counts → image id). Integrator applies gains, then calls the existing `PlayerStats.levelUp`.
3. `esm/TravelRules.java` — from `TravelWindow::addDestination/onTravelButtonClick`: interior flat `fMagesGuildTravel`; exterior `dist / fTravelMult` (fallback `dist` when mult is 0); multiply by `1 + followers`; floor at 1; then merchant offer via existing `BarterRules.buyPrice`; travel hours `dist / fTravelTimeMult` (2D distance, truncated). GMSTs as named constants per house style.
4. `actor/TimeAdvancer.java` — ticker from `timeadvancer.cpp`: `run(hours, interruptAt)`, `1/60s` per hour step in `onFrame(dt)`, progress/interrupted/finished callbacks (Java listener interface or `Runnable` triple defined in-file). Used by `WaitDialogScreen` and `JailScreen`.
5. `esm/CustomMarkers.java` — per-cell marker multimap from `CustomMarkerCollection`: add/delete/update/clear/size/by-cell. Deviation decision: OpenMW throws when delete/update miss; Java returns `false` (log-free) — flag in code comment for integrator review.
6. `esm/MapMath.java` — pure transforms from `mapwindow.cpp`: `getPosition`/`getMarkerPosition`/`getMarkerCoordinates` (cell grid ↔ widget), `worldPosToGlobalMapImageSpace`, `createMarkerCoords`, `getMarkerSize(aggregatedWeight)`, local viewing-distance clamp (`CellGridRadius`..max). Zoom/pan state math (`zoomOnCursor` factor) included as static helpers.
7. `actor/StatsWatcher.java` — change-detection fan-out from `statswatcher.cpp`: snapshot of attributes, H/M/F pools, drowning (`fHoldBreathTime`, `-1.0` sentinel at init), skills, level, and (for NPC records) name/race/class with class-change derivation of major/minor lists from `EsmClass.skillPairs`. Listener interface defined in-file mirrors `StatsListener`. Integrator feeds it from `PlayerStats`/`ActorVitals` (see integrator tasks).
8. `actor/QuickKeys.java` — 10-slot model from `quickkeysmenu.cpp`: types Unassigned/HandToHand(slots 10)/Item/Magic/MagicItem, `validate(index, inventoryProvider)` replacement search, `unassign`, `activate(index)` → action descriptor (item id / spell id / hand-to-hand) for the integrator to execute. Save write/read (`write`/`readRecord`) deferred behind the save-format input gap; model exposes plain getters for the integrator's serializer.

### Tests to add (chunk-owned, new files)

Under `core/src/test/java/io/github/jvmmw/` mirroring existing test style (`CharacterSheetTest`, `UiStackTest`, `*RulesTest`):

1. `esm/ChargenRulesTest.java` — vote table: every `>7` branch, combat 4/5/6/7 sub-branches (stealth 1/3 splits), magic 4/5/6/7 defaults, stealth 3/5/6/7 defaults; body-part filter exclusions (not-playable, non-skin, wrong gender, first-person, wrong race); custom-class validity (duplicate favorite, major/minor overlap, wrong counts).
2. `esm/LevelUpRulesTest.java` — coin count with 0/2/8 attributes below 100; toggle off frees a coin; fourth pick replaces oldest; preview/multiplier caps at base 99 and base 100 (disabled); apply clamps at 100; image vote boundaries (0/0/0 → acrobat default path, ties).
3. `esm/TravelRulesTest.java` — interior price ignores distance; exterior distance/mult; mult=0 fallback; follower multiplier `(1+n)`; price floor 1; hours truncation; affordability edge (gold == price).
4. `actor/TimeAdvancerTest.java` — fractional `dt` accumulation (no tick before 1/60s total), multi-hour catch-up in one frame, `interruptAt` stops with interrupted callback and no finish, `run` resets hour counter, `stop` halts callbacks.
5. `actor/StatsWatcherTest.java` — first pass emits everything (empty-cache semantics), unchanged values emit nothing, single skill change emits only that skill, drowning hidden at `>= fHoldBreathTime` and at `-1.0`, shown below; class change derives major/minor in `[minor,major]` pair order.
6. `actor/QuickKeysTest.java` — validate keeps held item, swaps in replacement when count hits 0, leaves magic untouched; unassign slot 10 yields HandToHand vs slot 0..9 Unassigned; activate empty slot yields no-action.
7. `esm/CustomMarkersTest.java` — add/list-by-cell ordering, delete/update hit and miss (false, no throw), clear empties all cells.
8. `esm/MapMathTest.java` — world→global-image axes, marker coordinate centering, marker size monotonic in weight, viewing-distance clamp at both ends.
9. `ui/StatsSheetModelTest.java` — major/minor/misc partition (incl. unknown-skill skip), skill progress text, faction current/next-rank line shape, level detail `Name xN` lines only for multiplier > 1 (capped), reputation/bounty lines.
10. `ui/ConsoleTextTest.java` — `complete` prefix cases from `console.cpp:636` (leading `->` strip, unterminated quote, terminated quote + trailing word, empty input lists all names); find string/regex × case on/off, next/previous wrap.
11. Screen static-helper tests in the `CharacterSheetTest` style where screens expose statics (e.g. `CountDialogScreenTest` for clamp bounds via its static `clampCount`), avoiding any widget construction in headless tests.

### Integrator tasks (shared-file edits — not chunk-owned)

The integrator owns every edit to an existing file. Chunk screens/rules above are designed to compile against current APIs plus the small provider/callback interfaces defined inside the new files themselves; the wiring below is what those interfaces need:

1. `JvmMwApp.java` — chargen entry: replace the fixed census-spawn seed with the `ChargenNameScreen → RaceDialogScreen → ClassChoiceScreen/PickClassScreen/CreateClassScreen/ClassQuestionScreen → BirthDialogScreen → ReviewScreen` sequence on `UiStack`; apply results (name, race/gender/head/hair, class or custom class, birthsign) to player state and rebuild the avatar via `NpcMannequin.rebuildPlayerAvatar`. Also set real major/minor flags so `PlayerStats.skillUsed` stops treating every skill as misc (see its :156 comment).
2. `JvmMwApp.java` — rest/wait execution: per-hour rest resolution (vitals regen), game-clock advance, `canRest` flags (underwater/in-air/enemies/bed), until-healed hours, sleep-interrupt creature spawn, autosave hook, and level-up trigger (`levelProgress >= SkillRules.LEVEL_UP_TOTAL` after sleeping → push `LevelUpScreen`; apply `LevelUpRules` gains before `PlayerStats.levelUp()`).
3. `JvmMwApp.java` — jail execution: arrest entry → fade → teleport to `prisonmarker` → `JailScreen` progress → rest `days*24` + clock advance on finish.
4. `JvmMwApp.java` — travel execution: gold removal + merchant gold-pool credit, travel-hours rest, teleport (with followers) on `TravelScreen` confirmation.
5. `JvmMwApp.java` — quickkey activation keys (1–0) executing `actor/QuickKeys` descriptors (use item / cast spell / hand-to-hand), replacing/augmenting the current spell-cycle key.
6. `JvmMwApp.java` — save/load system behind `SaveGameScreen` slot provider (see Inputs) and autosave/quick-save entry points.
7. `JvmMwApp.java` — boot gate: `MainMenuScreen` before world load (new game → chargen sequence; load → `SaveGameScreen`; options → `SettingsScreen`; exit → quit), replacing direct world boot.
8. `JvmMwApp.java` — mount `LoadingScreen` on the existing `isLoading()` gate (:969) with progress plumbed from `pumpLoad`, superseding/augmenting `loaderCaption` (:263).
9. `JvmMwApp.java` — mount `MessageBoxLayer` on the stage and route current status-label messages (and future script/dialogue messages) through it; interactive prompts via `InteractiveMessageBoxScreen` on `UiStack`.
10. `ui/UiStack.java` + `JvmMwApp.java` — Esc-refusal support (`canExit` guard so wait-while-running/jail/review screens cannot be popped by Esc the way OpenMW `exit()` refuses), and text-field key ownership (typing in `TextField`s must not fall through to camera/debug keys).
11. `ui/CharacterScreen.java` (via `JvmMwApp.openCharacterPane`) — route C-key sheet through `ui/StatsSheetModel` grouped lines (or replace the screen); chart decision is integrator's.
12. `ui/HudScreen.java` — weapon box (name/icon/durability %), cell-name banner (5s), drowning bar+flash, sneak/effect visibility, clickable HMS/map boxes, and mounting `ui/LocalMapView` as the minimap.
13. `JvmMwApp.java` — stats-watcher swap: feed `actor/StatsWatcher` each frame from `PlayerStats`/`ActorVitals` and route HUD/sheet updates through its listener instead of direct `hud.applyValues` pushes (:4329) (either may remain for validation during migration).
14. `esm/EsmFile.java` (+ new `esm/EsmBirthSign.java`, fields on `esm/EsmRace.java`/`esm/EsmClass.java`) — parse additions: BIRTHSIGN records (id/name/texture/powers) into a new `birthSigns` map; RACE `RADT` attribute bases + skill bonuses (currently skipped at :1538) plus display name and Playable flag; CLAS display name/description if the ESM carries them; NPC/creature transport destination lists for `TravelScreen`.
15. `debug/EngineConsole.java` — parity commands for the new rules (`chargen.generate`, `levelup.coins`, `travel.price`, `timeadvancer.tick`, `markers.dump`), following the existing command-class pattern.
16. `ui/InventoryScreen.java` (cross-chunk) — invoke `CountDialogScreen` for stack split/move counts once the screen exists; chunk supplies only the dialog.
17. Settings store (new integrator-owned config, backing `ui/SettingsScreen.java` provider) + window-rect persistence replacing the SKIPPED `settings.cpp` factories; first slice may wrap `debug/DebugVars` knobs.

## Inputs Java cannot supply yet

Everything below blocks the noted rows; chunk screens/rules must take these as injected data/interfaces until the integrator lands them. No chunk file should fake the data.

1. **Birthsign records** — no BIRTHSIGN parse or map in `esm/EsmFile.java` (verified zero hits). Blocks all of `birth.cpp` + review/statswindow sign rows.
2. **Race RADT detail** — attribute bases and skill bonuses are skipped (`EsmFile.java:1538` `skip(7*8 + 16*4)`); `EsmRace` also lacks display name and Playable flag. Blocks `RaceDialog::updateRaces/updateSkills` fidelity.
3. **Class display text** — `EsmClass` carries id/CLDT only (no name/description). Blocks pick/review class captions beyond ids.
4. **Player identity state** — no name, race id, head/hair/gender, class (stock or custom), or birthsign on the player; `PlayerStats.person()` is a fixed 40/5 seed (:78). Blocks chargen results, review, statswindow title/tooltips.
5. **Major/minor/same-spec skill flags** — always false today (`PlayerStats.java:156`). Blocks skill grouping, progress requirements, and sheet states.
6. **Faction state + records** — no faction store, player ranks, expelled set, reputation, or bounty (only dialogue-filter params in `DialogueSelect`). Blocks statswindow faction section and next-rank requirements.
7. **GMST/string stores** — no GameSetting store (rules hardcode vanilla constants), no `s*` GMST strings, no Fallback map (chargen questions `Question_N_*`, level-up descriptions `Level_Up_LevelN`), no l10n (save-dialog durations). `ChargenRules`/`LevelUpRules` therefore take texts as injected data.
8. **Game clock + calendar** — no advancing clock (`stepHour` moves only the day-cycle visual, `JvmMwApp.java:4141`); no date/time formatting, month names, or `getHoursToRest` equivalent. Blocks wait-dialog date line and until-healed.
9. **Rest resolution** — per-hour health/magicka/fatigue regen, `canRest` flags (underwater/in-air/enemies/bed), region sleep-interrupt lists (`fSleepRandMod`/`fSleepRestMod`). Blocks wait/jail/travel time effects; level-progression counters exist in `PlayerStats`/`SkillRules`.
10. **Teleport/followers** — no player teleport, follower enumeration, or cell-transition fade (travel, jail `prisonmarker`, dialog `teleportToClosestMarker` equivalents).
11. **Merchant gold pools** — `BarterRules.buyPrice` exists, but per-merchant gold pool state does not (`DebugVars.merchantGold` knob only). Blocks travel price crediting.
12. **Transport destinations** — no NPC/creature transport-dest parse found in `esm/` (verified zero hits). Blocks `TravelWindow::setPtr` destination lists.
13. **Map imagery + fog state** — no local/global map render target, explored-cell/fog state, door/detection marker data, or visited-location store. `LocalMapView` needs integrator-supplied imagery; `esm/MapMath` and `esm/CustomMarkers` are ready headless.
14. **Save system** — no slots/profiles (name/level/day/health/time-played/timestamp), screenshots, ESM save write/read, or autosave flag. Blocks `SaveGameScreen` persistence, quickkey/map-marker save records, and wait autosave.
15. **Settings/config store** — no resolution/lighting/audio/gameplay values, keybinds, or window rects (`debug/DebugVars` knobs only). Blocks `SettingsScreen` binding beyond the DebugVars slice and all of `settings.cpp`.
16. **MWScript + Lua** — no script compiler/interpreter for the in-game console (`DialogueScripts` is dialogue-only), no Lua manager. Blocks `Console::execute/compile` generality, `DebugWindow` Lua pane (SKIPPED), and settings script pages (SKIPPED).
17. **Log capture hook** — no log-listener/circular-buffer source for `DebugWindowScreen` log tab; Bullet `CProfile` tree shape differs from `FrameProfiler` counters.
18. **Video decoding** — no BIK playback for main-menu background/credits (`MenuVideo` SKIPPED); static background image only.
19. **VFS listing API** — `TestData` has no public listing (noted in `audio/VfsFileLister.java:18`); splash-screen discovery for `LoadingScreen` needs the same BSA/loose-walk treatment `VfsFileLister` uses for audio.
20. **Gamepad layer** — no controller input at all (all controller rows SKIPPED); revisit when apad support lands.
21. **Tooltip system** — no tooltip rendering anywhere in Java `ui/` (verified zero hits); statswindow/review/race/birth skill/spell/attribute/race/class/sign tooltips all wait on it.
22. **Breath/drowning + sneak state** — no breath timer (`fHoldBreathTime` consumer in watcher), no sneak indicator state. Blocks HUD drowning/sneak rows.
23. **Selected weapon/enchant HUD state** — worn items exist (`wornBySlot`) but no weapon-box durability % or enchant-item charge % selection state. Blocks `setSelectedWeapon/setSelectedEnchantItem`.
24. **Race preview prototype swap** — `NpcMannequin.buildPlayerAvatar` builds a fixed census template; rebuilding an arbitrary race/gender/head/hair prototype for `RaceDialogScreen` preview is integrator work (avatar camera exists in `setupAvatarPreview`).

Unresolved evidence notes: (a) `WaitDialog::autosave()` is declared (`waitdialog.hpp:43`) with no definition found in `waitdialog.cpp` — counted MISSING; verify upstream whether it is dead or defined elsewhere. (b) Whether CLAS records carry display name/description subrecords Java should parse was not verified against `loadclas` — listed under Inputs for the integrator to confirm. (c) `EsmCreature` transport destinations were not separately inspected (whole-`esm/` search for transport returned zero hits).
