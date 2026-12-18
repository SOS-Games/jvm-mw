# Wire spec — dialogue manager provider

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
All OpenMW citations are `<file>:<start>-<end> @ f4bec41`. Scope: the
DialogueManager implementation and everything `DialogueWindowScreen.Provider`/
`Listener` needs from it, plus the `Filter`/`SelectWrapper` selection core and
the derived/persuasion disposition math the manager calls. The window itself
(`mwgui/dialogue.cpp`) is inventoried because its callbacks are the Provider's
consumers; its landed Java screen is `ui/DialogueWindowScreen.java` +
`ui/PersuasionScreen.java` (stage-3, unwired). The currently wired path is the
old `ui/DialogueScreen.java` driven from `JvmMwApp` talk state.

Strict bar: PORTED only when behaviour matches including side effects
(script execution, journal writes, disposition commits, gold moves, topic
learning). Narrow one-line handlers inherit their callees' gaps (batch-plan
critic rule), so nothing below is PORTED.

## 1. Mechanical inventory + status table

### 1a. `apps/openmw/mwdialogue/dialoguemanagerimp.cpp` — `MWDialogue::DialogueManager`

| OpenMW function | Lines @ f4bec41 | Java location today | Status / reason |
|---|---|---|---|
| `DialogueManager(extensions, translationStorage)` ctor | dialoguemanagerimp.cpp:57-71 | — (state scattered in `JvmMwApp` fields) | MISSING — no manager class; `mKnownTopics`, choice/goodbye state, disposition triple, faction overrides, keyword cache have no home |
| `clear()` | dialoguemanagerimp.cpp:73-82 | `JvmMwApp` onPaneClosed lambda :4176-4184 (clears talk fields only) | PARTIAL — no known-topics set, permanent-disposition reset, or keyword-cache invalidation exists to clear |
| `addTopic(topic)` | dialoguemanagerimp.cpp:84-87 | — (`DialogueScripts` has no AddTopic command) | MISSING — no learned-topic set at all |
| `getKeywordSearch()` (lazy global seed) | dialoguemanagerimp.cpp:89-103 | `esm/DialogueKeywords.java` (trie) | PARTIAL — trie ported; no manager-level lazy seed of every DIAL via `Translation::topicKeyword`, no mod-flag rebuild |
| `parseTopicIdsFromText(text)` | dialoguemanagerimp.cpp:105-115 | `DialogueKeywords.parseHyperText` :176-207 | PARTIAL — parse mechanism exists (window linking use); manager caller that turns matches into topic ids is unwired |
| `addTopicsFromText(text)` | dialoguemanagerimp.cpp:117-126 | — | MISSING — learning gated on `mActorKnownTopics` never happens in the wired path; topics are offered and forgotten |
| `updateOriginalDisposition()` | dialoguemanagerimp.cpp:128-140 | — | MISSING — no original/current disposition pair; script writes go straight to the single `actorDispositions` map (`JvmMwApp` :2868-2875) |
| `startDialogue(actor, callback)` | dialoguemanagerimp.cpp:142-197 | `JvmMwApp.openDialogue` :3000-3028 + `DialogueSelect.greeting` | PARTIAL — greeting picked once at open; gaps: dead-actor refusal, `fixDefinesDialog`, `addTopicsFromText`, `mLastTopic`, greeting sound (upstream TODO too), Lua notify |
| `compile(cmd, actor)` | dialoguemanagerimp.cpp:199-251 | `esm/DialogueScripts.java` (line interpreter) | PARTIAL — subset interpreter, not the MWScript compiler; unsupported lines stop/ignore instead of running arbitrary result-script code |
| `executeScript(script, actor)` | dialoguemanagerimp.cpp:253-269 | `JvmMwApp.runTalkScript` :2972-2977 | PARTIAL — same subset gap; supported: Journal/Mod+SetDisposition/Add+RemoveItem/Set-global only |
| `inJournal(topicId, infoId)` | dialoguemanagerimp.cpp:271-282 | — (`journalStages` quest map only) | MISSING — no per-topic INFO journal exists to query (drives Exhausted flag) |
| `executeTopic(topic, callback)` | dialoguemanagerimp.cpp:284-332 | `JvmMwApp` onTopic :4140-4154 + `DialogueSelect.best` | PARTIAL — gaps: Persuasion GMST-title synthesis, Info Refusal fallback, journal `addTopic`, `fixDefinesDialog`, `addTopicsFromText`, Lua |
| `searchDialogue(id)` | dialoguemanagerimp.cpp:334-337 | ad-hoc `loadedCell.dials` lookups (`JvmMwApp` :2853, `DialogueSelect`) | PARTIAL — lookup mechanism present, no manager surface |
| `updateGlobals()` | dialoguemanagerimp.cpp:339-342 | — | MISSING — snapshot copies globals once at open (`talkSnapshot` :3059-3062); result-script `Set` writes never refresh it, and OpenMW re-reads before every search |
| `updateActorKnownTopics()` | dialoguemanagerimp.cpp:344-396 | `DialogueSelect.offeredTopics` :149-161 (open-time only) | PARTIAL — no Specific/Exhausted flags, no exhausted-unexhaustion pass :377-395, no refresh after replies; generic topics wrongly offerable to creatures |
| `getAvailableTopics()` | dialoguemanagerimp.cpp:398-414 | `offeredTopics` labels (`JvmMwApp` :3005-3010) | PARTIAL — open-time snapshot, never refreshed; conflates DIAL NAME id with display string (no `mStringId`/translation split) |
| `getTopicFlag(topicId)` | dialoguemanagerimp.cpp:416-422 | `DialogueWindowScreen.Provider.topicFlag` default 0 | MISSING — flags never computed; `updateTopicFormat` colouring inert when wired |
| `keywordSelected(keyword, callback)` | dialoguemanagerimp.cpp:424-434 | `JvmMwApp` onTopic :4140-4154 | PARTIAL — `!isInChoice` guard absent on old screen (topics stay clickable during Choice); Topic-type check implicit |
| `isInChoice()` | dialoguemanagerimp.cpp:436-439 | `pendingChoices` field (`JvmMwApp` :167) | PARTIAL — exists in old path, not exposed to `DialogueWindowScreen.Provider.inChoice()` (default false) |
| `goodbyeSelected()` | dialoguemanagerimp.cpp:441-462 | — | MISSING — permanent-disposition commit (derived-minus-charm clamp) never happens on close |
| `questionAnswered(answer, callback)` | dialoguemanagerimp.cpp:464-509 | `DialogueScripts.resume` + `handleTalkResult` :2980-2993, :4157-4167 | PARTIAL — resumes script lines, but never re-searches the dialogue for the second INFO response text; no `updateActorKnownTopics` tail |
| `addChoice(text, choice)` | dialoguemanagerimp.cpp:511-515 | `DialogueScripts.parseChoices` :414-429 | PARTIAL — collected during script run; no manager choice list/`mIsInChoice` set at Choice-opcode time |
| `getChoices()` | dialoguemanagerimp.cpp:517-520 | `pendingChoices` | PARTIAL — present in old path, unwired to `Provider.choices()` |
| `isGoodbye()` | dialoguemanagerimp.cpp:522-525 | — | MISSING — `Goodbye` script command unsupported in `DialogueScripts` (falls to ignored default) |
| `goodbye()` | dialoguemanagerimp.cpp:527-531 | — | MISSING — same; no goodbye state to set |
| `persuade(type, callback)` | dialoguemanagerimp.cpp:533-581 | `PersuasionScreen` reports enum only | MISSING — no rolls, temp/perm split, Speechcraft use, bribe gold transfer, or result-topic execution |
| `applyBarterDispositionChange(delta)` | dialoguemanagerimp.cpp:583-593 | `JvmMwApp.offerBarter` disposition write :2781-2787 | PARTIAL — applied immediately+permanently; no temp/perm split, no `mBarterDispositionChangeIsPermanent` gate, no goodbye commit |
| `checkServiceRefused(callback, service)` | dialoguemanagerimp.cpp:595-623 | — (only Barter offered, :3011-3014) | MISSING — no Service Refusal dial search, inverted-disposition filter, or per-service routing |
| `say(actor, topic)` | dialoguemanagerimp.cpp:625-664 | — | MISSING — no ambient/creature speech path (subtitles, sound, script, busy/swim/knocked-down guards) |
| `countSavedGameRecords()` | dialoguemanagerimp.cpp:666-669 | — | SKIPPED — no save system; DIAS record has no consumer |
| `write(writer, progress)` | dialoguemanagerimp.cpp:671-683 | — | SKIPPED — no save writer |
| `readRecord(reader, type)` | dialoguemanagerimp.cpp:685-700 | — | SKIPPED — no save loader (known-topic validation on load deferred with persistence) |
| `modFactionReaction(f1, f2, diff)` | dialoguemanagerimp.cpp:702-712 | — | MISSING — no override map; derived-disposition faction term always neutral (`JvmMwApp` :2947 passes 0/0) |
| `setFactionReaction(f1, f2, abs)` | dialoguemanagerimp.cpp:714-722 | — | MISSING — same surface |
| `getFactionReaction(f1, f2)` | dialoguemanagerimp.cpp:724-743 | — | MISSING — no FACTION reaction base+override lookup (also blocks derived disposition + FacReaction filter functions) |
| `getFactionReactionOverrides(faction)` | dialoguemanagerimp.cpp:745-754 | — | MISSING — same surface |
| `clearInfoActor(actor)` | dialoguemanagerimp.cpp:756-763 | — | MISSING — no journal topic entries / `removeLastAddedTopicResponse` to call |

Base interface constants used above: `TopicType::Specific=1/Exhausted=2` and
`ServiceType` (`Any=-1, Barter=1, Repair=2, Spells=3, Training=4, Travel=5,
Spellmaking=6, Enchanting=7`) at `apps/openmw/mwbase/dialoguemanager.hpp:75-91`.
Java mirrors the topic flags (`DialogueWindowScreen.TOPIC_SPECIFIC/EXHAUSTED`);
the service enum exists only as the screen's `Service` routing enum
(`DialogueWindowScreen.java:61-70`, includes COMPANION_SHARE, no ANY).

### 1b. `apps/openmw/mwdialogue/filter.cpp` / `filter.hpp` — `MWDialogue::Filter`

Java counterpart today is `esm/DialogueSelect.java` (score-based `best()` over a
`Snapshot`). Two structural divergences colour every row: OpenMW `list()`/`search()`
return the **first** matching INFO in file order (`filter.cpp:747-757`), Java
returns the **highest-specificity** match (`DialogueSelect.best` :114-128); and
OpenMW fails an INFO on any unevaluable/failed select, Java passes unevaluable
conditions silently (`score` :102-110, `actualValue` nulls).

| OpenMW function | Lines @ f4bec41 | Java location today | Status / reason |
|---|---|---|---|
| `matchesStaticFilters(select, actor)` (anon ns) | filter.cpp:31-46 | `DialogueSelect.actualValue` cases 65, 79-83 :288, :304-314 | PARTIAL — NotId/NotFaction/NotClass/NotRace approximated as numeric 0/1 through the comparison digit; no static-vs-runtime split |
| `matchesStaticFilters(info, actor)` (anon ns) | filter.cpp:48-79 | — | PARTIAL — folded into score(); Local-var existence pre-check absent |
| `Filter(actor, choice, talkedToPlayer)` ctor | filter.cpp:714-719 | `DialogueSelect.Snapshot` fields | PARTIAL — snapshot carries talkedToActor; no live choice value (case 0 unevaluable) |
| `testActor(info)` | filter.cpp:82-163 | `DialogueSelect.score` filter block :77-100 | PARTIAL — gaps: creature generic-topic rejection :92-96, creature early-true race/class/faction :101-146 (no creature talk path in Java at all), primary-faction rank fallbacks :143-152 |
| `testPlayer(info)` | filter.cpp:165-206 | `score` pcFaction/cell :84-85 | PARTIAL — cell is exact match vs OpenMW prefix `ciStartsWith` :201; PC-rank-without-faction fallback to speaker faction :182-194 missing (single `playerFactionRank` int, never populated) |
| `testSelectStructs(info)` | filter.cpp:208-215 | `score` condition loop :102-110 | PARTIAL — loop exists; pass-on-unevaluable divergence above |
| `testDisposition(info, invert)` | filter.cpp:217-228 | `score` :91-93 | PARTIAL — compares snapshot **base** disposition (`JvmMwApp` :3044) vs OpenMW **derived**; inverted (service-refusal) mode missing |
| `testFunctionLocal(select)` | filter.cpp:230-264 | `actualValue` case 75 → null :233-235 | MISSING — actor script locals unreadable; Java passes silently where OpenMW returns false (no script/var) |
| `testSelectStruct(select)` | filter.cpp:266-297 | `score`/`evaluate` dispatch :193-215 | PARTIAL — Choice gate :268-270 and interior-weather gate :272-278 missing (both unevaluable→pass) |
| `testSelectStructNumeric(select)` | filter.cpp:299-350 | `actualValue` 74, 7, 8, 9, 64 | PARTIAL — Global: missing global compares 0.0 vs OpenMW ignore-pass :306-307; Local/NotLocal missing; Health_Percent (actor) missing |
| `getSelectStructInteger(select)` | filter.cpp:352-572 | `actualValue` switch :220-323 | PARTIAL — present: Journal, Item, AI settings (record base, not modified), attributes/skills (map never filled by `talkSnapshot`), Level, PcLevel/Gender/Reputation, FactionRankDifference. Fake zeros: PcClothingModifier, PcCrimeLevel. Missing: Choice, FriendHit, Dead (countDeaths; case 78 is a stub), RankRequirement, Weather, FacReactionLowest/Highest, CreatureTarget, PcWerewolfKills |
| `getSelectStructBoolean(select)` | filter.cpp:574-680 | `actualValue` 44-46, 63, 79-83 | PARTIAL — SameSex/SameRace/SameFaction/TalkedToPc/Not* approximated numerically; fake zeros: PcCommonDisease/PcBlightDisease/PcCorprus/PcVampire/PcExpelled; missing: Alarmed, Detected, Attacked, ShouldAttack, Werewolf |
| `getFactionRank(actor, factionId)` | filter.cpp:682-686 | — | MISSING — no player faction-rank state surface |
| `hasFactionRankSkillRequirements(...)` | filter.cpp:688-702 | — | MISSING — no FACTION rank skill/attribute requirements parsed |
| `hasFactionRankReputationRequirements(...)` | filter.cpp:704-712 | — | MISSING — no FACTION rank reputation requirements parsed |
| `search(dialogue, fallback)` | filter.cpp:721-730 | `DialogueSelect.best` :114-128 | PARTIAL — first-match vs max-score divergence; Info Refusal fallback absent |
| `couldPotentiallyMatch(info)` | filter.cpp:732-735 | — | MISSING — no caller/surface (static actor+filter pre-check) |
| `list(dialogue, fallback, searchAll, invert)` | filter.cpp:737-780 | — (`best`/`offeredTopics` only) | PARTIAL — no list/searchAll/invert modes; refusal fallback :760-777 absent |

### 1c. `apps/openmw/mwdialogue/selectwrapper.cpp` + disposition math the manager calls

| OpenMW function | Lines @ f4bec41 | Java location today | Status / reason |
|---|---|---|---|
| `SelectWrapper(select)` ctor | selectwrapper.cpp:42-45 | `EsmFile.parseCondition` :1502-1530ish | PARTIAL — SCVR parse exists; wrapper type/argument derivation is implicit in the `actualValue` switch |
| `getFunction()` | selectwrapper.cpp:47-50 | `EsmDialCondition.function` | PARTIAL — stored int; no enum |
| `getArgument()` | selectwrapper.cpp:52-150 | `EsmDialCondition.index`/`value` | PARTIAL — argument carried, not classified per function |
| `getType()` | selectwrapper.cpp:152-248 | — (switch structure) | PARTIAL — Integer/Numeric/Boolean/Inverted classification not materialised; Not* comparand handling differs (see 1b) |
| `selectCompare(int)` / `(float)` / `(bool)` | selectwrapper.cpp:250-263 | `DialogueSelect.evaluate` :193-215 | PARTIAL — digit comparison ported; float/int/bool overload semantics collapsed to double |
| `getName()` | selectwrapper.cpp:265-268 | `EsmDialCondition.variable` | PARTIAL — present |
| `getCellName()` | selectwrapper.cpp:270-273 | `variable` used directly | PARTIAL — present, no accessor split |
| `getId()` | selectwrapper.cpp:275-278 | `variable` | PARTIAL — present |
| `MechanicsManager::getDerivedDisposition(ptr, clamp)` | mechanicsmanagerimp.cpp:486-572 | `BarterRules.derivedDisposition` :54-74 + `JvmMwApp.derivedDisposition` :2918-2949 | PARTIAL — formula + GMST constants ported (hardcoded); caller passes neutral sameRace=false, factionReaction=0, factionRank=0, bounty=0, crimeMod=0; Java always clamps, OpenMW `clamp=false` path needed by `goodbyeSelected` |
| `getPersuasionRatings(stats, r1, r2, r3, player)` (anon ns) | mechanicsmanagerimp.cpp:57-86 | — | MISSING — no persuasion ratings anywhere in Java |
| `MechanicsManager::getPersuasionDispositionChange(...)` | mechanicsmanagerimp.cpp:608-755 | — | MISSING — includes roll, temp/perm split, Intimidate/Taunt AI flee/fight side effects, derived-disposition clamping of deltas |

### 1d. `apps/openmw/mwgui/dialogue.cpp` / `dialogue.hpp` — window side (landed screen, unwired)

All rows: Java = `ui/DialogueWindowScreen.java` / `ui/PersuasionScreen.java`
unless noted. The screen compiles against `Provider`/`Listener`; every
manager-fed value currently defaults to empty/no-op, so behaviour is PARTIAL
until Section 4 wires it. Gamepad rows are SKIPPED (no gamepad layer in Java).

| OpenMW function | Lines @ f4bec41 | Status / reason |
|---|---|---|
| `ResponseCallback::addResponse` | dialogue.cpp:39-42 | PARTIAL — no callback object; integrator calls `addResponse` directly |
| `ResponseCallback::updateTopics` | dialogue.cpp:44-47 | PARTIAL — folded into Listener flow; no direct call |
| `ResponseCallback(DialogueWindow*, needMargin)` ctor (hpp) | dialogue.hpp:32-36 | PARTIAL — margin flag carried on `Response` entries instead |
| `PersuasionDialog` ctor | dialogue.cpp:49-95 | PARTIAL — `PersuasionScreen` ctor :66-100; Table layout vs MyGUI coords, no controller captions |
| `PersuasionDialog::adjustAction` | dialogue.cpp:97-103 | PARTIAL — fontSize+2 row heights reproduced via Table (:74-84) |
| `PersuasionDialog::onCancel` | dialogue.cpp:105-108 | PARTIAL — hide + `onCancel` report (:173-178); OpenMW only hides |
| `PersuasionDialog::onPersuade` | dialogue.cpp:110-130 | PARTIAL — reports `Action` enum; `persuade()` + `updateTopics()` are integrator-side (missing, §1a) |
| `PersuasionDialog::onOpen` | dialogue.cpp:132-170 | PARTIAL — gold enables/caption ported (`applyGold` :144-151); width-widening approximated by pack; controller focus list absent |
| `PersuasionDialog::getDefaultKeyFocus` | dialogue.cpp:172-175 | SKIPPED — no key-focus widget concept in Java UI |
| `PersuasionDialog::onControllerButtonEvent` | dialogue.cpp:177-200 | SKIPPED — no gamepad layer |
| `Response(text, title, needMargin)` ctor | dialogue.cpp:204-209 | PARTIAL — `Response` entry class :207-216 |
| `Response::write(typesetter, search, links)` | dialogue.cpp:211-277 | PARTIAL — `writeResponse` :760-790; tokens whose topicId has no link are dropped (OpenMW keeps plain text run — equivalent visually, noted) |
| `Message(text)` ctor | dialogue.cpp:279-282 | PARTIAL — `Message` entry :218-222 |
| `Message::write(...)` | dialogue.cpp:284-291 | PARTIAL — `writeMessage` :793-797 |
| `Choice::activated()` | dialogue.cpp:295-299 | PARTIAL — `notifyLinkClicked` CHOICE arm :891-893 + "Menu Click" sound hook |
| `Topic::activated()` | dialogue.cpp:301-305 | PARTIAL — TOPIC arm :888-889 |
| `Goodbye::activated()` | dialogue.cpp:307-311 | PARTIAL — GOODBYE arm :894-895 |
| `Topic(id)` / `Choice(id)` ctors (hpp) | dialogue.hpp:89-92, :100-103 | PARTIAL — replaced by `Link` record :196-197 |
| `DialogueWindow` ctor | dialogue.cpp:318-358 | PARTIAL — screen ctor :278-349; embedded `PersuasionScreen` child (same instance pushed, per stage-3 checklist) |
| `DialogueWindow::onTradeComplete()` | dialogue.cpp:360-364 | PARTIAL — :477-479; caller (barter completion) unwired |
| `DialogueWindow::exit()` | dialogue.cpp:366-379 | PARTIAL — `canExit()` :461-467 vetoes in choice; `resetReference`+`goodbyeSelected` effects deferred to integrator pop path (missing §1a) |
| `DialogueWindow::onWindowResize` | dialogue.cpp:381-390 | PARTIAL — no resize listener; `onResize` recentres only |
| `DialogueWindow::onMouseWheel` | dialogue.cpp:392-401 | PARTIAL — libGDX ScrollPane owns wheel scrolling |
| `DialogueWindow::onByeClicked` | dialogue.cpp:403-409 | PARTIAL — `onByeClicked` :470-474 → `onCloseRequest` |
| `DialogueWindow::onSelectListItem` | dialogue.cpp:411-469 | PARTIAL — :506-533 routes via `Service` enum; refusal checks + `pushGuiMode` targets integrator-side (missing §1a) |
| `DialogueWindow::setPtr(actor)` | dialogue.cpp:471-523 | PARTIAL — `openConversation` :415-443; greeting lookup, dead/companion fallbacks, key focus integrator-side |
| `DialogueWindow::restock()` | dialogue.cpp:525-541 | PARTIAL — delegated to `Provider.restock()` (no-op default); no gold-pool/timestamp state (§2) |
| `DialogueWindow::deleteLater()` | dialogue.cpp:543-546 | SKIPPED — GC; links rebuilt per `updateHistory` |
| `DialogueWindow::onClose()` | dialogue.cpp:548-554 | PARTIAL — `onExit` :980-985 clears history; `containsMode` guard approximated by stack pop semantics |
| `DialogueWindow::clear()` (hpp inline) | dialogue.hpp:159 | PARTIAL — `clear()` :988-995 (resetReference form) |
| `DialogueWindow::getWindowIdForLua()` (hpp inline) | dialogue.hpp:165 | SKIPPED — no Lua window-id surface |
| `DialogueWindow::setKeywords(keyWords)` | dialogue.cpp:556-564 | PARTIAL — `setKeywords` :552-562 (companion flag from `ActorServices`, not script local) |
| `DialogueWindow::redrawTopicsList()` | dialogue.cpp:566-572 | PARTIAL — `redrawTopicsList` :674-676 (format only; Table reflow implicit) |
| `DialogueWindow::updateTopicsPane()` | dialogue.cpp:574-647 | PARTIAL — :574-629; service bits/travel/companion arrive precomputed in `ActorServices` (computation missing §2) |
| `DialogueWindow::updateHistory(scrollbar)` | dialogue.cpp:649-738 | PARTIAL — `updateHistory` :703-757; scrollbar-visibility dance dropped (ScrollPane), starts at bottom like range-1 |
| `DialogueWindow::notifyLinkClicked(link)` | dialogue.cpp:740-743 | PARTIAL — :881-900 `notifyLinkClicked(long)` |
| `DialogueWindow::onTopicActivated(topicId)` | dialogue.cpp:745-752 | PARTIAL — :903-910 → `Listener.onTopicActivated` (manager side missing §1a) |
| `DialogueWindow::onChoiceActivated(id)` | dialogue.cpp:754-763 | PARTIAL — :913-921 → `Listener.onChoiceActivated` |
| `DialogueWindow::onGoodbyeActivated()` | dialogue.cpp:765-770 | PARTIAL — :925-929 → `Listener.onGoodbyeActivated` (goodbyeSelected+pop integrator-side) |
| `DialogueWindow::onScrollbarMoved` | dialogue.cpp:772-775 | PARTIAL — ScrollPane implicit |
| `DialogueWindow::addResponse(title, text, needMargin)` | dialogue.cpp:777-781 | PARTIAL — :482-485 |
| `DialogueWindow::addMessageBox(text)` | dialogue.cpp:783-787 | PARTIAL — :492-495 |
| `DialogueWindow::updateDisposition()` | dialogue.cpp:789-819 | PARTIAL — :934-955; crime-disposition expiry :797-801 delegated to Provider state (npc crime fields missing §2) |
| `DialogueWindow::onReferenceUnavailable()` | dialogue.cpp:821-824 | PARTIAL — `onFrame` reference check :961-966 → `onCloseRequest` |
| `DialogueWindow::onFrame(dt)` | dialogue.cpp:826-838 | PARTIAL — `onFrame` :960-976; `deleteLater` dropped, choice/goodbye change detection present |
| `DialogueWindow::updateTopicFormat()` | dialogue.cpp:840-874 | PARTIAL — :681-697 label colours vs MyGUI skins (disclosed deviation); driven by `Provider.topicFlag` (missing) |
| `DialogueWindow::updateTopics()` | dialogue.cpp:876-881 | PARTIAL — :565-569 via `Provider.availableTopics()` (missing) |
| `DialogueWindow::isCompanion()` | dialogue.cpp:883-886 | PARTIAL — `ActorServices.companion` input |
| `DialogueWindow::isCompanion(actor)` | dialogue.cpp:888-895 | PARTIAL — script-local `companion` int unreadable in Java (§2 missing surface) |
| `DialogueWindow::setControllerFocus` | dialogue.cpp:897-931 | SKIPPED — no gamepad layer |
| `DialogueWindow::onControllerButtonEvent` | dialogue.cpp:933-1012 | SKIPPED — no gamepad layer |

Core-area tally (§1a–1c, 67 functions): PORTED 0 / PARTIAL 39 / MISSING 25 /
SKIPPED 3. Window tally (§1d, 54 functions): PORTED 0 / PARTIAL 48 /
MISSING 0 / SKIPPED 6. Grand total inventoried: 121 = 0/87/25/9.

## 2. GMST / constant / ESM-field touchpoints vs Java presence

No GMST store exists in Java (no `GMST` parse in `esm/EsmFile.java`; grep for
`sPersuasion|sServiceRefusal|fBarterGoldResetDelay|sBarterDialog5` over
`core/src/main/java` is empty). Every string below reaches the landed screen
only as hardcoded English defaults in `DialogueWindowScreen.ServiceLabels`
(:156-177) or `PersuasionScreen` literals.

| Touchpoint | OpenMW site @ f4bec41 | Java presence |
|---|---|---|
| `fDispRaceMod`, `fDispPersonalityMult`, `fDispPersonalityBase` | mechanicsmanagerimp.cpp:498-503 | PRESENT as hardcoded constants `BarterRules.DISP_*` :29-34 (vanilla values; diverges under GMST mods, batch risk R3) |
| `fDispFactionRankMult/Base`, `fDispFactionMod` | mechanicsmanagerimp.cpp:548-550 | PRESENT as constants :35-40; inputs always neutral (see §1c) |
| `fDispCrimeMod`, `fDispDiseaseMod`, `fDispWeaponDrawn` | mechanicsmanagerimp.cpp:553-559 | PRESENT as constants :41-46; crime/bounty inputs neutral |
| `fBribe10Mod`, `fBribe100Mod`, `fBribe1000Mod` | mechanicsmanagerimp.cpp:632-637 | ABSENT — no persuade code |
| `iPerMinChance`, `iPerMinChange`, `fPerDieRollMult`, `fPerTempMult` | mechanicsmanagerimp.cpp:641-644 | ABSENT |
| `fPersonalityMod`, `fLuckMod`, `fReputationMod`, `fLevelMod` | mechanicsmanagerimp.cpp:63-69 | ABSENT |
| `fBarterGoldResetDelay` | dialogue.cpp:531-532 | ABSENT — no restock timer state |
| `sPersuasion`, `sCompanionShare`, `sBarter`, `sSpells`, `sTravel`, `sEnchanting`, `sServiceTrainingTitle`, `sRepair` | dialogue.cpp:421-429, :596-620 | ABSENT as GMSTs; English defaults in `ServiceLabels` |
| Spellmaking title — TWO spellings in OpenMW itself: pane adds `sSpellmakingMenuTitle` (dialogue.cpp:608) but selection compares `sSpellMakingMenuTitle` (dialogue.cpp:426, :454) | dialogue.cpp:426, :608 | ABSENT as GMST; `ServiceLabels.spellmaking` default "Spellmaking" used for both sides in Java — the mismatch is normalised away (disclosed deviation; matching OpenMW exactly would need both keys compared as-is) |
| `sGoodbye` | dialogue.cpp:700-701 | ABSENT as GMST; default "Goodbye" |
| `sBarterDialog5` | dialogue.cpp:362 | ABSENT as GMST; default "Thank you for your patronage." |
| `sGold` | dialogue.cpp:143 (PersuasionDialog::onOpen) | ABSENT as GMST; `ServiceLabels.gold` default "Gold" |
| `sServiceRefusal` (title) | dialoguemanagerimp.cpp:615 | ABSENT — no refusal path |
| Persuasion result GMSTs `sAdmireSuccess/Fail`, `sIntimidateSuccess/Fail`, `sTauntSuccess/Fail`, `sBribeSuccess/Fail` (synthesised `"s"+topic` minus spaces) | dialoguemanagerimp.cpp:297-312 | ABSENT — no persuade-topic execution |
| `sJournalEntry` (adjacent; journalimp.cpp:114) | journalimp.cpp:114 | ABSENT — quest journal writes add entries silently |
| DIAL `NAME`→id/stringId, `DATA` type byte | EsmFile.readDial :1407-1427 | PRESENT (`EsmDial.id/type`); id and display string conflated (see §1a `getAvailableTopics`) |
| INFO `INAM/ONAM/RNAM/CNAM/FNAM(+FFFF sentinel)/DNAM/ANAM/NAME/BNAM/SNAM/DATA/SCVR+INTV/FLTV` | EsmFile.readInfo :1429-1493 | PRESENT — all subrecords parsed into `EsmDialInfo`/`EsmDialCondition` |
| NPC services bits (AllItems=0x27FF incl. Spells=0x800, Training=0x4000, Spellmaking=0x8000, Enchanting=0x10000, Repair=0x20000) | loadnpc.hpp:34-60; `Npc::getServices` npc.cpp:1173-1183 (autocalc → class services) | PARTIAL — `EsmNpc.services` from AIDT only; autocalc class fallback NOT applied (`JvmMwApp` :3011 reads raw bits; `ActorServices` computation is integrator task T7) |
| Creature services / transport destinations | `Creature::getServices` creature.cpp:610-613; dialogue.cpp:588-590 | MISSING — no transport field on `EsmCreature`; creatures cannot talk in Java today |
| Base gold (NPC NPDT gold, creature DATA gold) | `Npc::getBaseGold` npc.cpp:1314-1318; `Creature::getBaseGold` creature.cpp:829-832 | PARTIAL — `EsmNpc.gold` present; runtime gold pool + `mLastRestock` (creaturestats.hpp:69-73) absent; `openBarter` re-seeds the pool from the record on every open (`JvmMwApp` :2632-2634), which is anti-restock |
| Base disposition byte | NPC NPDT | PRESENT — `EsmNpc.disposition`, fallback 50 in `dispositionBase` :2952-2961 (OpenMW seeds from record likewise; runtime per-actor override map `actorDispositions` :196 is session-only) |
| Crime disposition state (`mCrimeId`, `mCrimeDispositionModifier`, player crime id) | npcstats.hpp:26-30; dialogue.cpp:797-801 | MISSING — no crime fields; `derivedDisposition` crime terms neutral |
| Faction reactions + rank requirements (FACTION record) | loadfact; filter.cpp:688-712; dialoguemanagerimp.cpp:724-754 | MISSING — no FACTION parse surface for reactions/rank data |
| Actor script id + `companion` local | dialogue.cpp:888-895 | MISSING — `EsmNpc` has no scriptId field (only `EsmObject.scriptId` :87-88 for objects); no locals reader for NPC instances |
| Player gold (bribe enables, PersuasionDialog) | dialogue.cpp:137 | PRESENT — `playerGoldNow()` `JvmMwApp` :2606 (counted from `playerLoot`) |
| Talked-to-player runtime flag | creaturestats.hpp:54,205-208 | PARTIAL — session `talkedActorIds` :160; not per-actor persisted, no save |
| Translation `topicKeyword` / `topicStandardForm` | translation.cpp:88ff; keywordsearch.cpp:168 | MISSING — `Provider` defaults (identity/name); `DialogueKeywords` takes injected standard-form fn |
| Settings: `gui.mColorTopicEnable`, `gui.mSubtitles`, `game.mBarterDispositionChangeIsPermanent` | dialogue.cpp:842, dialoguemanagerimp.cpp:655, :590 | PARTIAL — color flag setter exists on screen (`setColorTopicsEnabled`); no settings store backs any of the three |
| World timestamp (restock) | dialogue.cpp:535-539 | MISSING — no world clock surface for merchants (cell time exists for render only) |

## 3. Provider/Listener method → implementable Java source or missing surface

`DialogueWindowScreen.Provider` (:77-126) answers reads; `Listener` (:128-149)
reports activations. Today neither is seated anywhere (`DialogueWindowScreen`
is never constructed in `JvmMwApp`; the wired screen is `DialogueScreen`).

| Surface method | OpenMW origin @ f4bec41 | Java source today | Verdict |
|---|---|---|---|
| `Provider.choices()` | `getChoices` dialoguemanagerimp.cpp:517-520 | `JvmMwApp.pendingChoices` (`DialogueScripts.Choice` text/id) :167, :2985-2988 | SOURCE EXISTS, unwired — adapt `List<DialogueScripts.Choice>` → `List<DialogueWindowScreen.Choice>` in manager |
| `Provider.isGoodbye()` | `isGoodbye` :522-525 | — | MISSING SURFACE: goodbye flag (needs `Goodbye` command in `DialogueScripts`, task T5) |
| `Provider.inChoice()` | `isInChoice` :436-439 | `pendingChoices != null` derivable | SOURCE EXISTS, unwired — must become manager state set at Choice execution, not UI residue |
| `Provider.derivedDisposition()` | `getDerivedDisposition` mechanicsmanagerimp.cpp:486-572 | `JvmMwApp.derivedDisposition(talkNpc)` :2918-2949 over `BarterRules.derivedDisposition` | SOURCE EXISTS (PARTIAL inputs §1c) — crime-expiry side effect (dialogue.cpp:797-801) currently absent; screen shows "Disposition N/100" text only |
| `Provider.referenceAvailable()` | `checkReferenceAvailable` (windowbase) via dialogue.cpp:828 | `talkNpc != null` | PARTIAL — no dead/despawn check; dead-actor talk entry also unchecked at open |
| `Provider.topicKeyword(name)` | `Translation::Storage::topicKeyword` translation.cpp:88 | — (screen falls back to topic name :620-621) | MISSING SURFACE: translation storage (task T8) |
| `Provider.topicStandardForm()` | `topicStandardForm` (keywordsearch.cpp:168 consumer) | identity default | MISSING SURFACE: same storage |
| `Provider.availableTopics()` | `getAvailableTopics` :398-414 | `DialogueSelect.offeredTopics(loadedCell.dials, snapshot)` at open only :3005 | PARTIAL SOURCE — must recompute per reply (manager `updateActorKnownTopics` + known-topics gate); today frozen `talkTopics`/`talkSnapshot` |
| `Provider.topicFlag(topicId)` | `getTopicFlag` :416-422 | — (default 0) | MISSING SURFACE: Specific/Exhausted computation (§1a) |
| `Provider.playerGold()` | dialogue.cpp:137 | `playerGoldNow()` :2606 | SOURCE EXISTS |
| `Provider.restock()` | `DialogueWindow::restock` dialogue.cpp:525-541 | — (no-op default) | MISSING SURFACE: per-actor gold pool + last-restock timestamp + world clock; also remove anti-restock re-seed at :2632-2634 |
| `Listener.onTopicActivated(id)` | `keywordSelected` :424-434 | old-screen onTopic :4140-4154 (`best`+`setResponse`+`runTalkScript`) | REWIRE — route to manager `executeTopic`; replace `setResponse` with `DialogueWindowScreen.addResponse(title,text)`; add learning + topic refresh |
| `Listener.onChoiceActivated(id)` | `questionAnswered` :464-509 | onChoice :4157-4167 (`DialogueScripts.resume`) | REWIRE + GAP — resume continues script; manager must additionally re-search dialogue with choice=answer for the follow-up INFO text and journal it when Topic-type |
| `Listener.onGoodbyeActivated()` | `goodbyeSelected` + pop, dialogue.cpp:765-770 | — | MISSING — commit permanent disposition then pop (task T3) |
| `Listener.onCloseRequest()` | `exit()` true path, dialogue.cpp:366-379 | onCloseRequest :4170-4174 (pop only) | REWIRE — pop path must run `goodbyeSelected` before `clear()`; `UiStack.pop()` already honours `canExit()` veto (ui/UiStack.java:60-62) |
| `Listener.onServiceSelected(service)` | `onSelectListItem` dialogue.cpp:411-469 | barter-only index hack :4141-4144 | REWIRE — per service: `checkServiceRefused(cb, service)` first (manager, §1a; ANY check first per :443), then push service screen. Targets: BarterScreen (wired), spell-service screens + TravelScreen + CompanionWindow (landed stage-3, unwired) |
| `Listener.onPersuasionAction(action)` | `persuade` :533-581 via dialogue.cpp:110-130 | — (`PersuasionScreen` reports only) | MISSING — `PersuasionRules` rolls (§4 N3) + gold transfer + result-topic execution + `updateTopics` |
| `Listener.onPaneClosed()` | `onClose` dialogue.cpp:548-554 | onPaneClosed :4177-4184 (clears talk fields) | REWIRE — manager `clear()` semantics (§1a); ensure goodbye commit precedes clear on every exit path |

Old-screen-only behaviours with no `DialogueWindowScreen` equivalent to
preserve during rewiring: `DialogueScreen.showChoices` (choice buttons under
topics) is superseded by in-history choice links; `setDisposition` base-value
display :3021 is superseded by derived display (batch-plan [jrnl-4]).

## 4. Implementation — new files, integrator tasks, sequencing, risks

Ownership rule (batch-wide): new files only below; every edit to a
pre-existing file is an integrator task (§4b), grouped by file.

### 4a. NEW files to create (5 main + 4 tests, disjoint from the landed 97)

| # | Path | Contents (OpenMW origin @ f4bec41) |
|---|---|---|
| N1 | `core/src/main/java/io/github/jvmmw/esm/DialogueManager.java` | The manager: known-topics set, actor-known-topics+flags, choice/goodbye state, original/current/permanent disposition triple, faction-reaction overrides (delegating base reactions to N5 store). Methods per §1a (startDialogue, executeTopic, keywordSelected, questionAnswered with second-response re-search, goodbyeSelected commit, checkServiceRefused, persuade glue, applyBarterDispositionChange, say). Implements `DialogueWindowScreen.Provider`; emits responses through a small `ResponseSink` (title,text,needMargin) the integrator forwards to `DialogueWindowScreen.addResponse/addMessageBox` — the `ResponseCallback` analogue (dialogue.cpp:39-47). Depends on N2 (filter), N3 (persuasion), N4 (defines), injected live-state supplier (no snapshot copies for globals/journal/inventory — fixes stale-snapshot gap §1a `updateGlobals`). |
| N2 | `core/src/main/java/io/github/jvmmw/esm/DialogueFilter.java` | Faithful `Filter` port: `list/search/couldPotentiallyMatch`, testActor/testPlayer/testSelectStructs/testDisposition (incl. invert), first-match order, Info Refusal fallback, SelectWrapper type dispatch. Runtime reads behind an injected `Conditions` interface (globals, journal index, inventory counts, derived disposition, faction ranks/reactions, locals, weather, deaths…). `DialogueSelect` stays untouched for compat; integrator migrates callers (T2) — do not fork semantics in both. |
| N3 | `core/src/main/java/io/github/jvmmw/esm/PersuasionRules.java` | Pure rolls: `getPersuasionRatings` (mechanicsmanagerimp.cpp:57-86) + `getPersuasionDispositionChange` (:608-755) as value-in/value-out (roll injected). GMSTs as named constants with line refs (batch R3 rule) behind the same signatures. AI flee/fight deltas returned as data for the integrator to apply (no live AI-settings surface today). |
| N4 | `core/src/main/java/io/github/jvmmw/esm/DialogueDefines.java` | `fixDefinesDialog` port (defines.cpp:174-177 → `fixDefinesReal(dialogue=true)`): `%PCName%`-style substitution against speaker/player names+race/class/faction from injected context. Applied to every response text before display/journal/learning. |
| N5 | `core/src/main/java/io/github/jvmmw/esm/FactionReactionStore.java` | Base faction reactions (from integrator FACTION parse, T4) + override map: `get/mod/setFactionReaction`, `getFactionReactionOverrides` (dialoguemanagerimp.cpp:702-754). Pure map logic; parse itself is integrator-owned. |

Tests (headless, fake suppliers): `esm/DialogueManagerTest` (learning gate,
flags incl. unexhaustion, choice→second-response, goodbye commit clamp),
`esm/DialogueFilterTest` (first-match order, disposition invert, Info Refusal
fallback, creature generic rejection), `esm/PersuasionRulesTest` (Admire/
Intimidate/Taunt/Bribe temp+perm incl. clamp edges), `esm/DialogueDefinesTest`.
Existing `DialogueSelectTest`/`DialogueScriptsTest`/`DialParseTest` untouched.

### 4b. Integrator tasks (edits to existing files, grouped by file)

**`JvmMwApp.java`** (bulk; sequence last):
- T1. Replace `DialogueScreen` construction/listener (:4137-4185) with
  `DialogueWindowScreen` (+ embedded `PersuasionScreen` instance) seated with
  N1 as `Provider` and a `Listener` forwarding to N1 (`executeTopic`,
  `questionAnswered`, `goodbyeSelected`+pop, service routing, `persuade`).
  Construct `ServiceLabels` from the GMST store (T4) instead of defaults;
  `setSoundHook` ("Menu Click"); `setColorTopicsEnabled` from settings (T9).
- T2. Retire open-time snapshot reuse: `talkSnapshot()` builder feeds N1/N2 a
  **live** supplier (globals/journal/inventory read current maps per search);
  delete frozen `talkTopics` index logic (:4141-4154) and the barter
  index-hack (:3011-3014). Refresh topics after every reply (manager-driven).
- T3. Exit paths: `onCloseRequest`/goodbye/pop all run
  `goodbyeSelected()` before `clear()`; keep `talkSink` but repoint its
  disposition writes into N1's triple (script Mod/SetDisposition must hit
  current-disposition + `updateOriginalDisposition` resync, not the flat map).
- T4. Service routing: `onServiceSelected` → `checkServiceRefused` (ANY then
  specific) → push Barter / spell-service screens / Travel / CompanionShare;
  `onTradeComplete` → `DialogueWindowScreen.onTradeComplete()` after barter
  completes. Barter disposition delta → `applyBarterDispositionChange`
  (remove immediate `storeDisposition` at :2786-2787).
- T5. Restock state: per-actor gold pool + last-restock timestamp seeded from
  record gold; `Provider.restock()` applies `fBarterGoldResetDelay`; stop
  re-seeding pool on every `openBarter` (:2632-2634). Needs a world-clock
  reading (T9 surface) — until then restock is a no-op behind the interface.
- T6. `ActorServices` computation at open: services (autocalc class fallback,
  T7), `isNpc`, `canTravel` (transport non-empty, T7), `companion` (script
  local, T7); derived disposition via existing `derivedDisposition()` with
  real same-race/faction/bounty inputs as those surfaces land (T4/T9).

**`esm/EsmFile.java`** (+ `esm/EsmReader.java` encoding if needed):
- T7. Parses: GMST store (string/float/int maps); FACTION reactions + rank
  requirements (skills/attributes/reputation per rank); NPC `SCRI` script id;
  CLAS services for autocalc fallback; creature transport destinations +
  creature gold. (Translation file loading is T8, not here.)

**`esm/EsmNpc.java`**: T7b. `scriptId` field (+ `autocalc` already present).

**`esm/DialogueScripts.java`**: T8a. Add `goodbye` and `addtopic` commands
(sink methods `goodbye()`, `addTopic(String)`) so result scripts can set
Provider goodbye state and learn topics; wire sink in `talkSink` (T3 file).

**`esm/BarterRules.java`**: T9a. `derivedDisposition(..., boolean clamp)`
overload (unclamped path for `goodbyeSelected`); delegate existing method.

**Integrator-owned NEW store files** (not chunk files): T8. Translation
storage loader (`topicKeyword`/`topicStandardForm`, seeded from translation
files; feeds N1/N2 keyword seeding) and T9. Settings/world-time surface
(`mColorTopicEnable`, `mBarterDispositionChangeIsPermanent`, merchant clock).
First slice may stub identity/no-op behind the same interfaces.

### 4c. Sequencing prerequisites

1. N2 `DialogueFilter` + N4 `DialogueDefines` (pure, parallel) → N1 manager.
2. N3 `PersuasionRules` + N5 `FactionReactionStore` (pure, parallel with N2).
3. T7 parses (GMST/FACTION/SCRI/transport) before N1 can consume real ranks,
   reactions, services, companion; T8 translation before keyword learning is
   faithful (identity stub acceptable first slice, disclosed).
4. T9a unclamped derived overload before T3 goodbye commit.
5. `JvmMwApp` T1–T6 last, behind old screen until clickable (batch R9);
   retire `DialogueScreen` in the same edit that switches construction.
   `UiStack.canExit()` veto + `onFrame` already landed (ui/UiStack.java:60-62,
   :128-131) — verify only, no edit needed for the Esc veto.

### 4d. Risks / deviations disclosed

- **First-match switch changes visible replies.** Migrating from
  `DialogueSelect.best` (max-score) to N2 first-match will change which INFO
  lines play on real data. Intentional parity fix; call it out in the
  change that lands T2 so playtest diffs are expected, not bugs.
- **Snapshot staleness fix.** N1 reads globals/journal/inventory live; script
  `Set` writes mid-conversation become visible immediately (OpenMW-correct,
  differs from today's frozen snapshot).
- **Creature talk** (`say`, creature topics, transport travel entry) needs an
  activation path for `EsmCreature` that does not exist; scoped OUT of T1–T6
  except the `ActorServices.canTravel` input. Flagged, not faked.
- **Lua `onDialogueResponse`** notifications (every manager response site)
  SKIPPED — no Lua dialogue surface; disclosed, revisit with mwscript/Lua.
- **Save persistence** (DIAS known-topics/overrides) SKIPPED until a save
  system exists; session sets diverge across restarts (today's behaviour).
- **GMST hardcoding** in N3 (and existing `BarterRules` fDisp*) follows batch
  R3: named constants now, store swap behind same signatures later.
- **Persuasion AI side effects** (flee/fight adjustments,
  mechanicsmanagerimp.cpp:671-681, :716-721) returned as data by N3; applying
  them needs mutable per-actor AI settings (runtime copies, not `EsmNpc`
  record fields) — integrator gap inside T6, do not write record fields.
- **`questionAnswered` second response**: OpenMW re-searches with the choice
  filter; Java's script-resume alone shows no follow-up line. N1 must do both
  (resume for side effects, re-search for text/journal) — sequence: display
  follow-up text, then resume remaining script lines.





