# Audit: mwgui journal / dialogue / book (function level)

Scope (OpenMW pin f4bec41444214a7903bebd178389ca22ca13f646, read-only at
`D:\coding\morrowind\openmw\apps\openmw\mwgui`):
`journalwindow.cpp`, `journalviewmodel.cpp`, `journalbooks.cpp`,
`dialogue.cpp`, `bookwindow.cpp`, `bookpage.cpp`, `formatting.cpp`.

Java counterparts inspected in full:
`ui/JournalScreen.java`, `ui/DialogueScreen.java`, `ui/BookScreen.java`,
`esm/DialogueSelect.java`, `esm/DialogueScripts.java`, `esm/JournalEntry.java`,
plus their wiring in `JvmMwApp.java` (dialogue open/topic/choice ~:2993-3060,
:3926-3992; journal sink/open ~:2824-2902; book read ~:3286-3294) and
`ui/UiScreen.java`. File-level statuses already exist in
`docs/parity/coverage_mwgui.md`; this draft is function-level only.

## Method and counting rules

- One inventoried function = one definition in a scoped `.cpp` file
  (out-of-line `Class::method`, in-namespace impl-class method, or
  anonymous-namespace helper defined in the `.cpp`). Constructors and
  defaulted destructors defined in the `.cpp` count. Lambdas do not count.
- Header-only inline definitions are NOT counted (e.g. `Paginator`
  getters/setters/`operator<<` in `formatting.hpp:96-111`, `TextStyle` /
  `BlockStyle` ctors, `DialogueWindow::clear` / `getWindowIdForLua`,
  `BookWindow::onResChange`, `ResponseCallback` ctor `:32`). Two such
  items are noted where behaviour matters.
- `TextElement::currentFontHeight()` (`formatting.hpp:162`) is declared
  but never defined in the scoped tree (0 other hits) — dead declaration,
  not counted.
- Every Java candidate body named in a table was opened and read.
  Tree-wide searches found 0 hits for `KeywordSearch`/`parseHyperText`/
  `TypesetBook`/`BookTypesetter`/`Paginator`/`BookTextParser`/
  `fixDefines` in Java main sources.
- Status meanings: PORTED = same user-visible behaviour including side
  effects (sound, focus, enabling). PARTIAL = Java does part; the gap is
  named. MISSING = no Java counterpart. SKIPPED = MyGUI/framework glue
  with no direct Java analogue needed (libGDX actor tree / ScrollPane /
  UiStack replaces it), reason given. The strict PORTED bar is why so
  few qualify: no scoped Java screen plays any UI sound, none has
  in-text links, and none paginates.

## Totals

| File | Functions | PORTED | PARTIAL | MISSING | SKIPPED |
|---|---:|---:|---:|---:|---:|
| journalwindow.cpp | 46 | 0 | 6 | 31 | 9 |
| journalviewmodel.cpp | 21 | 0 | 3 | 13 | 5 |
| journalbooks.cpp | 23 | 0 | 3 | 20 | 0 |
| dialogue.cpp | 47 | 0 | 24 | 20 | 3 |
| bookwindow.cpp | 16 | 1 | 2 | 13 | 0 |
| bookpage.cpp | 87 | 0 | 2 | 44 | 41 |
| formatting.cpp | 22 | 0 | 0 | 22 | 0 |
| **Total** | **262** | **1** | **40** | **163** | **58** |

Java shape in one paragraph: the three screens are flat libGDX panes
(title/divider/ScrollPane/Close). `JournalScreen.show` lists
`JournalEntry{questId,stage,text}` flat with a `questId (stage N)`
header. `DialogueScreen` shows greeting+reply as one appended `Label`,
topic buttons on the right, `Choice` buttons under them
(`showChoices`), a disposition *label*, Goodbye. `BookScreen` shows
raw `bookText` in one wrapping label. `DialogueSelect` (DIAL/INFO
filter+condition scoring) and `DialogueScripts` (BNAM result-script
subset incl. Choice pause/resume) are real ports of *mwdialogue/mwbase*
logic, which is outside the seven scoped GUI files; they are not
counted as coverage of any scoped function below except where the
table says so.

## journalwindow.cpp (964 lines) — JournalWindowImpl + JournalWindow

Java: `ui/JournalScreen.java` (106 lines) + `JvmMwApp.openJournalPane`
(:2824).

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `getWidget<T>` | 64 | — | SKIPPED MyGUI widget lookup; libGDX actors are fields |
| `setText<T>` | 72 | — | SKIPPED MyGUI caption helper |
| `setVisible(name,bool)` | 77 | — | SKIPPED MyGUI visibility helper |
| `adviseButtonClick` | 79 | — | SKIPPED MyGUI delegate wiring |
| `adviseKeyPress` | 84 | — | SKIPPED MyGUI delegate wiring |
| `getPage` | 90 | — | SKIPPED MyGUI widget lookup |
| `JournalWindowImpl` ctor | 92 | JournalScreen.java:42 | PARTIAL pane+Close only; no Options/Prev/Next/Journal/Topics/Quests/Cancel/ShowAll/ShowActive buttons, lists, index pages, questList/encoding branches |
| `onOpen` | 239 | JvmMwApp.java:2824, JournalScreen.java:78 | PARTIAL entries shown on open; OpenMW fast-forwards to last page, Java lists from top; empty text differs; no book stack |
| `onClose` | 269 | UiStack pop (JvmMwApp.java:3978) | PARTIAL no model unload / page-clear lifecycle (no model object exists) |
| `setVisible(bool)` | 282 | — | SKIPPED WindowBase show/hide; UiStack push/pop replaces |
| `setBookMode` | 284 | — | MISSING no book/options mode concept |
| `setOptionsMode` | 297 | — | MISSING no options overlay (index/quests) |
| `pushBook` | 331 | — | MISSING no book stack |
| `replaceBook` | 341 | — | MISSING |
| `popBook` | 349 | — | MISSING |
| `updateCloseJournalButton` | 356 | — | MISSING Close always shown; Journal/back button absent |
| `updateShowingPages` | 363 | JournalScreen.java:78 | PARTIAL all entries in one scroll list; no two-page spread, page numbers, prev/next visibility |
| `notifyKeyPress` | 415 | — | MISSING no ArrowUp/Down paging |
| `notifyTopicClicked` | 423 | — | MISSING no topic books or in-text links |
| `notifyTopicSelected` | 443 | — | MISSING no topics list |
| `notifyQuestClicked` | 452 | — | MISSING no quests list (quest id is header text only, JournalScreen.java:85) |
| `notifyOptions` | 471 | — | MISSING |
| `notifyJournal` | 494 | — | MISSING no back-to-journal navigation |
| `addControllerButtons` | 503 | — | MISSING gamepad focus list; no gamepad layer in Java UI |
| `notifyIndexLinkClicked` | 518 | — | MISSING no A–Z index |
| `notifyTopics` | 546 | — | MISSING |
| `AddNamesToList` ctor | 564 | — | MISSING list-fill helper for missing lists |
| `AddNamesToList::operator()` | 570 | — | MISSING |
| `SetNamesInactive` ctor | 574 | — | MISSING |
| `SetNamesInactive::operator()` | 580 | — | MISSING finished-quest inactive styling |
| `notifyQuests` | 589 | — | MISSING no quest list/sort/finished styling |
| `notifyShowAll` | 627 | — | MISSING |
| `notifyShowActive` | 633 | — | MISSING |
| `notifyCancel` | 639 | — | MISSING |
| `notifyClose` | 652 | JournalScreen.java:53 → JvmMwApp.java:3978 | PARTIAL Close pops pane; missing "book close" sound |
| `notifyMouseWheel` | 659 | UiScreen.java:31 hoverScrollFocus | PARTIAL wheel scrolls list; no page-turn semantics |
| `notifyNextPage` | 667 | — | MISSING no pagination ("book page" sound also absent) |
| `notifyPrevPage` | 686 | — | MISSING |
| `getControllerButtons` | 704 | — | MISSING gamepad |
| `setIndexControllerFocus` | 726 | — | MISSING gamepad index highlight (`setColour`) |
| `moveSelectedIndex` | 733 | — | MISSING pure index-navigation math not ported |
| `optionsModeButtonHandler` | 767 | — | MISSING gamepad |
| `onControllerButtonEvent` | 883 | — | MISSING gamepad |
| `setControllerFocusedQuest` | 932 | — | MISSING gamepad list focus/scroll |
| `JournalWindow::create` | 955 | JvmMwApp.java:3975 | SKIPPED factory glue; screen constructed directly |
| `JournalWindow` ctor | 961 | — | SKIPPED layout-name base glue; libGDX layout in code |

## journalviewmodel.cpp (303 lines) — JournalViewModelImpl

Java: `esm/JournalEntry.java` (questId/stage/text record),
`JvmMwApp.journalEntries` + `journalStages` + sink
(`JvmMwApp.java:2836-2858`). No view-model object exists.

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `JournalViewModelImpl` ctor | 30 | — | MISSING no model class; state is JvmMwApp fields |
| `~JournalViewModelImpl` | 32 | — | SKIPPED C++ lifetime glue |
| `load` | 34 | — | SKIPPED empty lifecycle hook; Java rebuilds on show, nothing to load |
| `unload` | 36 | — | SKIPPED clears keyword cache; Java has no cache to clear |
| `ensureKeyWordSearchLoaded` | 43 | — | MISSING no KeywordSearch/topic map (seed from journal topics + translation keywords) |
| `isEmpty` | 62 | JournalScreen.java:80 | PARTIAL empty check exists UI-side; message differs ("No journal entries yet.") |
| `BaseEntry` ctor | 75 | — | MISSING no Entry wrapper; JournalEntry is a flat record |
| `~BaseEntry` | 81 | — | SKIPPED C++ lifetime glue |
| `BaseEntry::ensureLoaded` | 95 | — | MISSING lazy keyword tokenisation/display-name substitution of entry text |
| `BaseEntry::body` | 131 | JournalScreen.java:88 | PARTIAL raw `entry.text` shown; substituted display text + topic spans missing |
| `BaseEntry::visitSpans` | 138 | — | MISSING no span visiting; no clickable topic links in journal text |
| `visitQuestNames` | 155 | — | MISSING quest *names* (deduped ci, finished = any same-name quest finished, activeOnly filter) never computed; Java keeps DIAL ids |
| `JournalEntryImpl` ctor | 191 | — | MISSING |
| `JournalEntryImpl::timestamp` | 196 | — | MISSING no day/month/day-of-month stamp; header is `questId (stage N)` (JournalScreen.java:85) |
| `visitJournalEntries` | 215 | JournalScreen.java:83 | PARTIAL insertion-order iteration only; no by-quest-name filter (name vs id conflated, same-name quests unmerged) |
| `visitTopicName` | 253 | — | MISSING no topic model |
| `visitTopicNamesStartingWith` | 259 | — | MISSING no ci first-letter (UTF-8) topic filter |
| `TopicEntryImpl` ctor | 280 | — | MISSING |
| `TopicEntryImpl::source` | 287 | — | MISSING topic-entry speaker name; Java records no topic entries |
| `visitTopicEntries` | 290 | — | MISSING |
| `JournalViewModel::create` | 298 | — | SKIPPED factory glue |

## journalbooks.cpp (320 lines) — JournalBooks + typesetter functors

Java: none beyond the flat list in `JournalScreen.show`.

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `AddContent` ctor | 18 | — | MISSING typesetter-functor plumbing for missing pipeline |
| `AddSpan` ctor | 27 | — | MISSING |
| `AddSpan::operator()` | 32 | — | MISSING keyword spans → hot styles |
| `AddEntry` ctor | 50 | — | MISSING |
| `AddEntry::operator()` | 56 | — | MISSING (addContent + span walk) |
| `AddJournalEntry` ctor | 69 | — | MISSING |
| `AddJournalEntry::operator()` | 77 | JournalScreen.java:85-93 | PARTIAL header+body per entry; header is quest/stage not timestamp, no `sectionBreak(30)` pagination |
| `AddTopicEntry` ctor | 96 | — | MISSING |
| `AddTopicEntry::operator()` | 105 | — | MISSING `Name, "text"` quoting + end-quote content |
| `AddTopicName` ctor | 121 | — | MISSING |
| `AddTopicName::operator()` | 126 | — | MISSING |
| `AddQuestName` ctor | 133 | — | MISSING |
| `AddQuestName::operator()` | 140 | — | MISSING |
| `getCyrillicIndexPageCount` | 151 | — | MISSING pure logic (fontSize<18 ? 2 : 3), trivially portable, absent |
| `JournalBooks` ctor | 158 | — | MISSING no JournalBooks class; no WINDOWS_1251 encoding selection |
| `createEmptyJournalBook` | 165 | JournalScreen.java:81 | PARTIAL empty label only; OpenMW two-line header+body text |
| `createJournalBook` | 179 | JournalScreen.java:78 | PARTIAL flat list; no typeset book/timestamp headers/pagination |
| `createTopicBook` | 191 | — | MISSING |
| `createQuestBook` | 207 | — | MISSING |
| `createTopicIndexBook` | 222 | — | MISSING |
| `createLatinJournalIndex` | 232 | — | MISSING A–Z index, 2 columns of 13, centred |
| `createCyrillicJournalIndex` | 267 | — | MISSING 32-letter Cyrillic index (skips i=26,28), 2-or-3 columns by font size |
| `createTypesetter` | 314 | — | MISSING `BookTypesetter::create(240,320)`; no typesetter exists |

## dialogue.cpp (1013 lines) — DialogueWindow, PersuasionDialog, links

Java: `ui/DialogueScreen.java` (210 lines); wiring
`JvmMwApp.openDialogue` (:2993), topic/choice listeners (:3929-3956),
disposition store (:2944-2962, :3037). `DialogueSelect`/`DialogueScripts`
are ports of mwdialogue logic (out of scope), used by the wiring.

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `ResponseCallback::addResponse` | 39 | JvmMwApp.java:3941 → DialogueScreen.java:192 | PARTIAL direct setResponse on topic pick; no DialogueManager callback path (greeting/service/trade responses) |
| `ResponseCallback::updateTopics` | 44 | — | PARTIAL topics snapshot taken once at openDialogue; no re-evaluation after replies/side effects (OpenMW recomputes available topics) |
| `PersuasionDialog` ctor | 49 | — | MISSING whole dialog (Admire/Intimidate/Taunt/Bribe/Cancel) |
| `PersuasionDialog::adjustAction` | 97 | — | MISSING button layout by font size |
| `PersuasionDialog::onCancel` | 105 | — | MISSING |
| `PersuasionDialog::onPersuade` | 110 | — | MISSING no `MechanicsManager.persuade` call (rolls/disposition/gold) |
| `PersuasionDialog::onOpen` | 132 | — | MISSING gold-gated bribe enables + gold label sizing |
| `PersuasionDialog::getDefaultKeyFocus` | 172 | — | SKIPPED MyGUI key-focus glue |
| `PersuasionDialog::onControllerButtonEvent` | 177 | — | MISSING gamepad |
| `Response` ctor | 204 | — | PARTIAL no Response objects; history is one Label concatenated with `\n\n` |
| `Response::write` | 211 | DialogueScreen.java:192 | PARTIAL plain-text append; keyword hyperlinks, title style, needMargin breaks all missing |
| `Message` ctor | 279 | — | MISSING no message-box (notify-colour) history entries |
| `Message::write` | 284 | — | MISSING |
| `Choice::activated` | 295 | DialogueScreen.java:148 → JvmMwApp.java:3946 | PARTIAL buttons→onChoice→DialogueScripts.resume; missing "Menu Click" sound |
| `Topic::activated` | 301 | — | MISSING topics are side-list buttons, not in-text keyword links |
| `Goodbye::activated` | 307 | DialogueScreen.java:85 | PARTIAL Goodbye button path; in-text goodbye link + sound missing |
| `DialogueWindow` ctor | 318 | DialogueScreen.java:57 | PARTIAL history+topics+disposition+Goodbye built; no PersuasionDialog child, disposition is label not bar, no KeywordSearch |
| `onTradeComplete` | 360 | — | MISSING barter completion appends no `sBarterDialog5` line (0 hits in Java) |
| `exit` | 366 | JvmMwApp.java:3959-3973 | PARTIAL pop+clear exists; OpenMW blocks exit while `isInChoice`, Java clears pending choices unconditionally |
| `onWindowResize` | 381 | DialogueScreen.java:205 | PARTIAL recenter only; no topics redraw / history re-typeset on resize |
| `onMouseWheel` | 392 | UiScreen.java:31 | PARTIAL ScrollPane wheel; no scrollbar step/clamp logic |
| `onByeClicked` | 403 | DialogueScreen.java:86 | PARTIAL wired; delegates to unguarded exit (see `exit`) |
| `onSelectListItem` | 411 | JvmMwApp.java:3929 | PARTIAL handles topic + literal "Barter" only; sPersuasion/sCompanionShare/sSpells/sTravel/sSpellmaking/sEnchanting/sTraining/sRepair service routing + `checkServiceRefused` absent |
| `setPtr` | 471 | JvmMwApp.java:2993 | PARTIAL greeting/title/topics/disposition flow; missing same-actor history retention, link cleanup, no-greeting companion fallback, restock, focus reset |
| `restock` | 525 | — | MISSING merchant gold-pool 24h restock (`fBarterGoldResetDelay`) |
| `deleteLater` | 543 | — | SKIPPED C++ deferred link deletion glue |
| `onClose` | 548 | JvmMwApp.java:3966 | PARTIAL talk state cleared; Java history Label persists until next `show()` overwrites it |
| `setKeywords` | 556 | — | MISSING no keyword state, stale-check, KeywordSearch seeding |
| `redrawTopicsList` | 566 | DialogueScreen.java:118 | PARTIAL topics rebuilt in `show()` with widest-topic sizing; no resize adjust |
| `updateTopicsPane` | 574 | DialogueScreen.java:114, JvmMwApp.java:3004 | PARTIAL only "Barter" service prepended (services bit) vs Persuasion-always + 7 services + separator + per-topic Link/keyword registration |
| `updateHistory` | 649 | DialogueScreen.java:192,148 | PARTIAL Label append + separate choices Table; no full re-typeset, scrollbar sizing, or topics-disabled-in-choice / goodbye-enabled logic |
| `notifyLinkClicked` | 740 | — | MISSING no in-text links to click |
| `onTopicActivated` | 745 | JvmMwApp.java:3940 | PARTIAL best-INFO from stale snapshot; no `keywordSelected` (topic-entry recording, keyword learning) |
| `onChoiceActivated` | 754 | JvmMwApp.java:3946 | PARTIAL resume via DialogueScripts; OpenMW routes through DialogueManager.questionAnswered |
| `onGoodbyeActivated` | 765 | DialogueScreen.java:85 → JvmMwApp.java:3959 | PARTIAL button path pops; in-text link absent |
| `onScrollbarMoved` | 772 | — | SKIPPED MyGUI scrollbar glue; libGDX ScrollPane owns position |
| `addResponse` | 777 | DialogueScreen.java:192 | PARTIAL append only; no Response/title/margin objects |
| `addMessageBox` | 783 | — | MISSING |
| `updateDisposition` | 789 | DialogueScreen.java:200, JvmMwApp.java:3014 | PARTIAL label shows *base* snapshot disposition frozen at open; OpenMW bar+text shows *derived* disposition (Java derived exists in BarterRules but unused here), crime-modifier expiry, NPC-only visibility |
| `onReferenceUnavailable` | 821 | — | MISSING no per-frame actor-availability check |
| `onFrame` | 826 | — | PARTIAL no per-frame update; disposition label never refreshes after result-script changes, choices/goodbye polling absent (push-only) |
| `updateTopicFormat` | 840 | — | MISSING Specific/Exhausted topic skins (`mColorTopicEnable`, TopicType flags) |
| `updateTopics` | 876 | — | PARTIAL see `ResponseCallback::updateTopics`; no setKeywords short-circuit/format refresh |
| `isCompanion()` | 883 | — | MISSING no companion-script check |
| `isCompanion(actor)` | 888 | — | MISSING script local `companion` never read in dialogue path |
| `setControllerFocus` | 897 | — | MISSING gamepad |
| `onControllerButtonEvent` | 933 | — | MISSING gamepad |

## bookwindow.cpp (250 lines) — BookWindow

Java: `ui/BookScreen.java` (93 lines); `JvmMwApp.readFromInventory` (:3286).

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `BookWindow` ctor | 22 | BookScreen.java:37 | PARTIAL title/scroll/Close only; no Take/Next/Prev buttons, page numbers, two-page widgets |
| `onMouseWheel` | 76 | — | MISSING wheel turns pages in OpenMW; Java wheel scrolls text |
| `clearPages` | 84 | — | MISSING no pages list |
| `setPtr` | 89 | JvmMwApp.java:3286 | PARTIAL title+raw text from inventory only; no REC_BOOK validation, no take-button-by-ownership, no formatting/pagination, focus |
| `setTakeButtonShow` | 119 | — | MISSING |
| `onKeyButtonPressed` | 125 | — | MISSING ArrowUp/Down paging |
| `setInventoryAllowed` | 133 | — | MISSING |
| `onCloseButtonClicked` | 139 | BookScreen.java:48 | PORTED Close click pops the pane (OpenMW removes GM_Book; no sound either side) |
| `onTakeButtonClicked` | 144 | — | MISSING no Take-from-window ("Item Book Up" sound + ActionTake) |
| `onNextPageButtonClicked` | 154 | — | MISSING |
| `onPrevPageButtonClicked` | 159 | — | MISSING |
| `updatePages` | 164 | — | MISSING page numbers/visibility/paper offsets |
| `nextPage` | 202 | — | MISSING ("book page2" sound also absent) |
| `prevPage` | 213 | — | MISSING ("book page" sound also absent) |
| `getControllerButtons` | 225 | — | MISSING gamepad |
| `onControllerButtonEvent` | 234 | — | MISSING gamepad |

## bookpage.cpp (1425 lines) — TypesetBook, Typesetter, BookPage widget

Java: `ui/BookScreen.java` only (raw scrolling label). No typesetter,
document model, pagination or hit-testing exists (0 hits tree-wide).

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `getGlyphInfo` (anon) | 17 | — | SKIPPED MyGUI glyph-metric scaling; libGDX/MwFont metrics differ |
| `ucsLineBreak` | 32 | — | MISSING pure predicate needed by typesetter word-wrap |
| `ucsCarriageReturn` | 37 | — | MISSING pure predicate |
| `ucsSpace` | 44 | — | MISSING Unicode space table (incl. NBSP-is-glyph note) |
| `ucsBreakingSpace` | 76 | — | MISSING breaking-space table for wrap |
| `~Style` | 111 | — | SKIPPED C++ lifetime glue |
| `StyleImpl::match(font)` | 126 | — | MISSING style interning/dedup |
| `StyleImpl::match(name)` | 133 | — | MISSING |
| `StyleImpl::partialMatch` | 141 | — | MISSING |
| `TypesetBookImpl::setColour` | 181 | — | MISSING index-highlight recolours a run by section/line/run |
| `~TypesetBookImpl` | 193 | — | SKIPPED C++ lifetime glue |
| `TypesetBookImpl::addContent` | 195 | — | MISSING content-block storage |
| `pageCount` | 205 | — | MISSING no pages to count |
| `getSize` | 207 | — | MISSING document size (max line width × total height) |
| `visitRuns(font)` | 213 | — | MISSING run iteration by font |
| `visitRuns` | 233 | — | MISSING |
| `hitTestWithMargin` | 239 | — | MISSING interactive hit-test with 10px margin fallback |
| `hitTest` | 266 | — | MISSING section/line/run containment |
| `affectedFont` | 295 | — | MISSING style→font lookup for focus dirtying |
| `PartialText` ctor | 315 | — | MISSING wrap buffer entry |
| `Typesetter` ctor | 339 | — | MISSING |
| `~Typesetter` | 351 | — | SKIPPED C++ lifetime glue |
| `createStyle` | 353 | — | MISSING font+colour style factory ("Journalbook " prefix, dedup) |
| `createHotStyle` | 382 | — | MISSING hyperlink style factory (unique/dedup by id+colours) |
| `write(style,text)` | 403 | — | MISSING |
| `addContent(text,select)` | 410 | — | MISSING unlaid content blocks (`selectContent` target) |
| `selectContent` | 422 | — | MISSING |
| `write(style,begin,end)` | 429 | — | MISSING span writes into selected content |
| `lineBreak` | 441 | — | MISSING (margin must be 0; asserts otherwise) |
| `sectionBreak` | 451 | — | MISSING section margin accounting |
| `setSectionAlignment` | 466 | — | MISSING per-section L/C/R alignment |
| `complete` | 475 | — | MISSING alignment application + section-keeping pagination/splitting |
| `writeImpl` | 578 | — | MISSING word/space tokenisation with glyph advances |
| `add_partial_text` | 629 | — | MISSING wrap flush (page-width overflow drops to next line) |
| `appendRun` | 678 | — | MISSING run/line/section rect growth + run merging |
| `BookTypesetter::create` | 736 | — | MISSING factory |
| `RenderXform` ctor | 761 | — | SKIPPED MyGUI render-target transform/clip glue |
| `RenderXform::clip` | 779 | — | SKIPPED vertex clipping glue |
| `RenderXform::operator()` | 811 | — | SKIPPED NDC transform glue |
| `GlyphStream` ctor | 834 | — | SKIPPED vertex emission glue |
| `~GlyphStream` | 847 | — | SKIPPED C++ lifetime glue |
| `GlyphStream::end` | 849 | — | SKIPPED vertex cursor glue |
| `GlyphStream::reset` | 851 | — | SKIPPED vertex colour glue |
| `GlyphStream::emitGlyph` | 860 | — | SKIPPED glyph quad emission |
| `GlyphStream::emitSpace` | 882 | — | SKIPPED glyph advance glue |
| `GlyphStream::quad` | 891 | — | SKIPPED vertex quad glue |
| `GlyphStream::vertex` | 901 | — | SKIPPED vertex glue |
| `TextFormat` ctor | 932 | — | SKIPPED MyGUI draw-item glue |
| `TextFormat::createDrawItem(node)` | 941 | — | SKIPPED render-item glue |
| `TextFormat::destroyDrawItem(node)` | 952 | — | SKIPPED render-item glue |
| `TextFormat::doRender` | 963 | — | SKIPPED render dispatch glue |
| `TextFormat::createDrawItem(tex,node)` stub | 967 | — | SKIPPED empty framework stub |
| `TextFormat::destroyDrawItem()` stub | 968 | — | SKIPPED empty framework stub |
| `PageDisplay::resetPage` | 971 | — | MISSING page-state reset logic |
| `PageDisplay::setPage` | 977 | — | MISSING |
| `PageDisplay::isPageDifferent` | 983 | — | MISSING |
| `PageDisplay::getAdjustedPos` | 985 | — | MISSING hit-test coordinate adjustment (pure-ish) |
| `PageDisplay` ctor | 1016 | — | SKIPPED MyGUI subwidget ctor glue |
| `dirtyFocusItem` | 1026 | — | MISSING focus-item re-render invalidation |
| `PageDisplay::onMouseLostFocus` | 1039 | — | MISSING focus/active reset on focus loss |
| `PageDisplay::onMouseMove` | 1053 | — | MISSING hover/active hit-test transitions |
| `PageDisplay::onMouseButtonPressed` | 1085 | — | MISSING press hit-test + active set |
| `PageDisplay::onMouseButtonReleased` | 1100 | — | MISSING click only if press/release hit same interactive item |
| `PageDisplay::showPage` | 1122 | BookScreen.java:74 | PARTIAL whole text shown in scroll pane; no per-page window, active-format rebuild |
| `CreateActiveFormat` ctor | 1191 | — | SKIPPED vertex-count preallocation glue |
| `CreateActiveFormat::operator()` | 1196 | — | SKIPPED vertex-count glue |
| `createActiveFormats` | 1216 | — | SKIPPED render-format glue |
| `PageDisplay::setVisible` | 1225 | — | SKIPPED MyGUI visibility/focus-reset glue |
| `PageDisplay::createDrawItem` | 1247 | — | SKIPPED layer-node glue |
| `RenderRun` ctor | 1260 | — | SKIPPED glyph emission glue |
| `RenderRun::operator()` | 1266 | — | SKIPPED glyph emission (focus colour pick: normal/hot/active) |
| `PageDisplay::doRender(TextFormat&)` | 1298 | — | SKIPPED vertex rendering glue |
| `PageDisplay::doRender()` stub | 1322 | — | SKIPPED empty framework stub |
| `PageDisplay::_updateView` | 1324 | — | SKIPPED MyGUI view glue |
| `PageDisplay::_correctView` | 1333 | — | SKIPPED MyGUI view glue |
| `PageDisplay::destroyDrawItem` | 1342 | — | SKIPPED layer-node glue |
| `BookPageImpl` ctor | 1355 | — | SKIPPED MyGUI widget ctor glue |
| `BookPageImpl::showPage` | 1360 | BookScreen.java:74 | PARTIAL delegates to whole-text show; no page parameter |
| `BookPageImpl::adviseLinkClicked` | 1365 | — | MISSING no link-click callback exists |
| `BookPageImpl::unadviseLinkClicked` | 1370 | — | MISSING |
| `BookPageImpl::setFocusItem` | 1375 | — | MISSING controller choice-focus highlight |
| `BookPageImpl::initialiseOverride` | 1382 | — | SKIPPED MyGUI subwidget lookup glue |
| `BookPageImpl::onMouseLostFocus` | 1396 | — | SKIPPED one-line delegate to PageDisplay |
| `BookPageImpl::onMouseMove` | 1403 | — | SKIPPED one-line delegate |
| `BookPageImpl::onMouseButtonPressed` | 1405 | — | SKIPPED one-line delegate |
| `BookPageImpl::onMouseButtonReleased` | 1410 | — | SKIPPED one-line delegate |
| `BookPage::registerMyGUIComponents` | 1418 | — | SKIPPED MyGUI factory registration glue |

## formatting.cpp (562 lines) — BookTextParser, BookFormatter, Paginator

Java: none. `BookScreen` shows raw text; no parser/pagination code
exists (0 hits). Note OpenMW `handleFont` ignores the `size` attribute
(`:442-445` TODO) — port that faithfully, do not invent it.

| OpenMW function | Def line | Java location | Status |
|---|---:|---|---|
| `BookTextParser` ctor | 26 | — | MISSING incl. `fixDefinesBook` substitution, `\r` strip, shrink-after-last-`<br>/<p>` |
| `registerTag` | 66 | — | MISSING tag→event registry (br/p/img/div/font) |
| `getReadyText` | 71 | — | MISSING |
| `BookTextParser::next` | 76 | — | MISSING event machine; `[pagebreak]\n`, Br/P newline suppression, unterminated-tag error |
| `flushBuffer` | 150 | — | MISSING |
| `getAttributes` | 156 | — | MISSING |
| `isClosingTag` | 161 | — | MISSING |
| `parseTag` | 166 | — | MISSING quoted/unquoted attribute parsing, missing-quote error |
| `BookFormatter::markupToWidget(w,h)` | 229 | — | MISSING full pipeline (elements, div/font, inline-image indent, pagebreak pages, leading-empty-line suppression, missing-image warning) |
| `BookFormatter::markupToWidget(parent)` | 395 | — | MISSING widget-sized overload |
| `resetFontProperties` | 401 | — | MISSING |
| `handleDiv` | 406 | — | MISSING `align` center/left/right (ci) |
| `handleFont` | 422 | — | MISSING `color` hex + `face`→font (size ignored upstream) |
| `GraphicElement` ctor | 449 | — | MISSING pagination base |
| `GraphicElement::paginate` | 456 | — | MISSING page-split loop over `getHeight()` |
| `GraphicElement::pageSplit` | 469 | — | MISSING default split = startTop+pageHeight |
| `TextElement` ctor | 475 | — | MISSING EditBox creation replaced by measured text blocks; height/wrap behaviour missing |
| `TextElement::getHeight` | 497 | — | MISSING |
| `TextElement::pageSplit` | 502 | — | MISSING line-height split + leading-empty-line flagging |
| `ImageElement` ctor | 529 | — | MISSING `img://` inline (50×50 default) vs bookart path correction + align offset |
| `ImageElement::getHeight` | 550 | — | MISSING |
| `ImageElement::pageSplit` | 555 | — | MISSING oversize-image fallback |

Out-of-scope neighbours (not counted): `scrollwindow.cpp` reading is a
different chunk (`coverage_mwgui.md:71`); Java reads scrolls through
the same raw-text path (`readFromInventory`). `MWGui::wrap`
(`journalwindow.cpp:847,860` uses) lives in `windowbase.cpp`.

# IMPLEMENTATION

Ownership rule applied: the chunk creates only NEW files below.
Every edit to an existing shared file is listed under
"Integrator tasks" and is NOT part of the chunk. Chunk code must be
written against small injected interfaces (measurer, image resolver,
sound/keyword providers) so it compiles and tests headless before the
integrator wires it.

## New Java files to create (chunk-owned)

Pure-logic / rules files (`esm/`, no libGDX imports, headless-testable):

1. `core/src/main/java/io/github/jvmmw/esm/BookTextParser.java` —
   `formatting.cpp` `BookTextParser`: ctor(text, shrinkTextAtLastTag,
   definesFixer), `next()` events (None/EOF/Br/P/Img/Div/Font/
   PageBreak), `getReadyText`, `getAttributes`, `isClosingTag`
   (private registerTag/flushBuffer/parseTag). Throws on unterminated
   tag / unterminated quote, matching OpenMW messages.
2. `core/src/main/java/io/github/jvmmw/esm/BookTypeset.java` —
   `bookpage.cpp` document model + typesetter only (no rendering):
   `Style` (font name, normal/hot/active colours, interactiveId,
   match/partialMatch interning), `TypesetBook` (sections/lines/runs,
   `pageCount`, `getSize`, `setColour`, `hitTest`,
   `hitTestWithMargin`, `visitRuns`), `Typesetter` (`createStyle`,
   `createHotStyle`, both `write`s, `addContent`/`selectContent`,
   `lineBreak`, `sectionBreak`, `setSectionAlignment`, `complete()`
   pagination/alignment, `writeImpl`/`addPartialText`/`appendRun`),
   `ucs*` predicates. Text metrics behind injected
   `Measurer { int advance(String font, int codePoint); int fontHeight(String font); }`
   (bearing folded into advance, as OpenMW sums advance+bearingX).
3. `core/src/main/java/io/github/jvmmw/esm/BookFormatter.java` —
   `formatting.cpp` `BookFormatter` + `Paginator` + element split
   arithmetic, decomposed from MyGUI widgets: `markupToPages(markup,
   pageW, pageH, shrink)` returning ordered blocks (text runs with
   style/align, images with resolved src+size) plus `Page` ranges;
   `handleDiv`/`handleFont`/`resetFontProperties`; `paginate`/
   `pageSplit` equivalents driven by an injected
   `BlockMeasurer` (text height + line-info widths) and
   `ImageResolver { boolean exists(String path); int[] correctedSize(...); }`.
   Image/text *widget creation* is left to the UI file below.
4. `core/src/main/java/io/github/jvmmw/esm/DialogueKeywords.java` —
   `KeywordSearch` port needed by `Response::write` and
   `BaseEntry::ensureLoaded`: `seed(keyword, topicId)`,
   `clear()`, `parseHyperText(text) → List<Match{begin,end,topicId,displayName}>`
   with display-name substitution offsets recomputed exactly as
   `dialogue.cpp:236-256` / `journalviewmodel.cpp:108-125`.
   Keyword variants come from an injected provider interface
   (see Inputs — translation storage does not exist in Java yet).
5. `core/src/main/java/io/github/jvmmw/esm/JournalModel.java` —
   `journalviewmodel.cpp` logic as a pure model over plain records:
   stamped entries (quest name, quest id, info id, day, month,
   dayOfMonth, text), topic entries (topic, speaker/source, text),
   `isEmpty`, `visitSpans` (via DialogueKeywords cache),
   `visitQuestNames(activeOnly)` (ci dedupe by name, finished if any
   same-name quest finished, skip empty names),
   `visitJournalEntries(questName)`, `visitTopicName`,
   `visitTopicNamesStartingWith` (Unicode lower first char),
   `visitTopicEntries`, `timestamp(entry, monthNamer, dayTag)`,
   plus pure journal-window navigation math from
   `journalwindow.cpp` (`moveSelectedIndex` wrap/column logic,
   page ±2 bounds, last-page even alignment) as static helpers.
6. `core/src/main/java/io/github/jvmmw/esm/JournalBooks.java` —
   `journalbooks.cpp` builders over `BookTypeset`:
   `createEmptyJournalBook`, `createJournalBook`, `createTopicBook`
   (incl. `, "` begin/end-quote content), `createQuestBook`,
   `createTopicIndexBook`, Latin index (A–Z, 13+13),
   Cyrillic index (32 letters, skip 26/28, `getCyrillicIndexPageCount`
   from injected fontSize + encoding flag), `createTypesetter(240,320)`,
   header/body styles (`journalHeaderColour` 0.60/0/0).

New screens (`ui/`, libGDX; chunk-owned, constructed by integrator):

7. `core/src/main/java/io/github/jvmmw/ui/BookWindowScreen.java` —
   `bookwindow.cpp` + `BookPage` rendering: two page actors rendered
   from `BookTypeset` runs (per-run labels positioned by line rects,
   focus colour normal/hot/active), page numbers
   (`current*2+1/+2`), Prev/Next visibility, Close, Take
   (visible iff show&&allowed), wheel/ArrowUp/Down paging, sounds via
   injected `SoundHook` (no-op default). API: `show(book, takeShown)`,
   `setInventoryAllowed(boolean)`, Listener{onClose, onTake}.
8. `core/src/main/java/io/github/jvmmw/ui/JournalWindowScreen.java` —
   `journalwindow.cpp`: book stack (push/replace/pop), two-page
   spread fast-forwarded to last page on open, Options overlay
   (topic-index pages 2-or-3 by `JournalBooks` page count, topics
   list, quests list sorted with finished-inactive styling,
   ShowAll/ShowActive), Journal/back button vs Close, Cancel,
   mouse-wheel/key paging. Gamepad handlers intentionally NOT ported
   (no input layer — see Inputs); structure keeps them addable.
9. `core/src/main/java/io/github/jvmmw/ui/DialogueWindowScreen.java` —
   `dialogue.cpp` window minus gamepad: typeset history actor
   (runs with clickable topic/choice/goodbye links via
   `BookTypeset.hitTestWithMargin`, press/release-same-item click,
   hover active colours; Message entries in notify colour distinct
   from Response), topics list built by `updateTopicsPane` rules
   (service entries + separator + keywords, Specific/Exhausted
   styling hook), disposition bar+text, Goodbye enable/disable
   (`!inChoice||goodbye`, topics disabled in choice/goodbye),
   `exit()` veto when a choice is pending. Listener mirrors existing
   `DialogueScreen.Listener` plus service/persuasion callbacks.
10. `core/src/main/java/io/github/jvmmw/ui/PersuasionScreen.java` —
    `PersuasionDialog`: Admire/Intimidate/Taunt/Bribe10/100/1000/
    Cancel, bribe buttons enabled by gold, gold caption, height by
    font size. Listener reports the `PersuasionType` enum; the
    chunk does NOT implement persuade rolls (no mechanics input yet).

Rendering note: the SKIPPED glyph-vertex functions stay skipped. The
new screens render runs as positioned libGDX labels measured through
the same `Measurer` the typesetter used (integrator supplies the
MwFont-backed implementation), so line breaks match pagination.

## Tests to add (chunk-owned, headless)

New test files under `core/src/test/java/io/github/jvmmw/esm/`:

- `BookTextParserTest.java` — tag events order, attributes (quoted/
  unquoted/closing), `[pagebreak]`, Br/P newline suppression before/
  after pagebreak, shrink-at-last-tag truncation, `\r` stripping,
  defines-fixer hook, both throw cases.
- `BookTypesetTest.java` — wrap at page width (fake measurer with
  known advances), space tables (`ucsSpace` vs `ucsBreakingSpace`
  NBSP/figure-space differences), style dedup vs unique hot styles,
  content/select span writes, section-break margins, alignment
  L/C/R offsets in `complete()`, section-keeping pagination and
  long-section splitting, `setColour` bounds, hit-test + margin.
- `BookFormatterTest.java` — paginate/pageSplit arithmetic with fake
  measurer (text split, oversize image fallback, leading-empty-line
  suppression), div align, font colour/face, inline `img://` 50×50
  default, missing-image skip.
- `DialogueKeywordsTest.java` — seed/parse offsets, display-name
  substitution recomputation, no-match passthrough, ci matching.
- `JournalModelTest.java` — quest-name dedupe/finished/activeOnly,
  entries filtered by quest name (same-name merge), topic-names-
  starting-with (ci + non-ASCII first letter), timestamp format,
  span visiting order, `moveSelectedIndex` wrap math,
  `getCyrillicIndexPageCount` (17→2, 18→3), Latin/Cyrillic index
  letter sequences (incl. skips 26/28) via `JournalBooks`.

Existing `DialogueSelectTest` / `DialogueScriptsTest` /
`DialParseTest` stay untouched (already cover out-of-scope logic the
wiring depends on). `UiPixelTest` preview captures are integrator
territory (they construct screens in `JvmMwApp` preview modes).

## Integrator tasks (shared-file edits — NOT chunk-owned)

1. `JvmMwApp.java` journal: construct `JournalWindowScreen`, push on
   J, feed `JournalModel` stamped entries; extend sink `journal()`
   (:2836) to record quest name + stamp and stop conflating quest id
   with DIAL id.
2. `JvmMwApp.java` book: replace `BookScreen` construction/use
   (:3984, :3286) with `BookWindowScreen`; add world-placed book
   activation (today inventory-only), Take→add-to-inventory,
   `setInventoryAllowed` gating.
3. `JvmMwApp.java` dialogue: replace `DialogueScreen` (:3926) with
   `DialogueWindowScreen` + `PersuasionScreen`; rewire
   openDialogue/onTopic/onChoice; route service topics (Persuasion,
   CompanionShare, Spells, Travel, Spellmaking, Enchanting,
   Training, Repair) past `checkServiceRefused` equivalents; hook
   keyword-selected → topic-entry recording; refresh topics after
   each reply instead of the open-time snapshot; call
   `onTradeComplete` line after barter completion; restock on open.
4. `JvmMwApp.java` disposition: dialogue must show derived (not
   base) disposition and refresh it after result scripts
   (`derivedDisposition` :2911 exists but is unused by dialogue).
5. `esm/JournalEntry.java` (existing file): add stamp fields
   (day/month/dayOfMonth) or migrate callers to `JournalModel`
   records. Either way this is an edit to a shared existing file.
6. `ui/UiScreen.java` + `ui/UiStack.java`: add optional pop-veto
   (dialogue `exit()` in-choice guard on Esc/Goodbye) and an
   `onFrame(dt)` hook (disposition refresh, reference-available
   close). Chunk screens expose the state; stack plumbing is shared.
7. `esm/EsmReader.java` / `esm/EsmFile.java`: encoding selection
   (WINDOWS_1251) replacing fixed ISO-8859-1 (`EsmReader.java:253`),
   GMST string exposure (sPersuasion/sBarter/sTravel/sGoodbye/
   sBarterDialog5/...), translation topic-keyword storage, quest
   name/finished registry. Chunk code consumes these via interfaces.
8. `ui/GameFonts.java` / `ui/MwFont.java` + sound: expose
   "Journalbook \<font\>" variants and a glyph-advance measurer;
   add a UI sound hook for "book page"/"book page2"/"book close"/
   "Menu Click"/"Item Book Up" (0 sound calls exist in Java UI today).
   Also retire/redirect the `ui journal|dialogue|book` preview
   constructors in `JvmMwApp` (:3601-3650) and old
   `JournalScreen`/`DialogueScreen`/`BookScreen` uses.

Count: 8 integrator tasks. The chunk must not edit
`JvmMwApp.java`, `UiStack.java`, `UiScreen.java`, any existing
`ui/*Screen.java`, `esm/JournalEntry.java`, `esm/EsmReader.java`,
`esm/EsmFile.java`, `ui/GameFonts.java` or `ui/MwFont.java`.

## Inputs Java cannot supply yet

- Keyword-search data: `Translation::Storage.topicKeyword(topic)` per
  topic and the learned-topics set (`journal->getTopics()` with
  speaker entries). Java loads DIAL ids/INFOs only; no translation
  storage, no topic-entry recording exists.
- Journal stamps and names: day/month/dayOfMonth at entry time
  (DateTimeManager + month names + `sDay`), quest *names* and
  finished flags (Tribunal quest-book names). `JournalEntry` today:
  questId/stage/text only.
- Book resources: VFS existence + `correctBookartPath` sizing for
  `<img>` tags, `img://` inline textures; `fixDefinesBook` script-
  define expansion for book text (empty-context variant).
- Font metrics + settings: per-font glyph advance/bearing at the
  configured font size for "Journalbook" fonts; `Settings::gui`
  fontSize (drives Cyrillic column count) has no wired Java source.
- DialogueManager surface: `getAvailableTopics`, `getTopicFlag`
  (Specific/Exhausted), `isInChoice`, manager `getChoices`,
  `isGoodbye`, `checkServiceRefused`, `keywordSelected`/
  `questionAnswered` side effects, `startDialogue` no-greeting case.
- Persuasion mechanics: `MechanicsManager.persuade` (admire/
  intimidate/taunt/bribe rolls, disposition deltas, gold costs).
- Merchant state: gold pool, base gold, last-restock timestamp
  (`restock`), full NPC services beyond the barter bit.
- Companion state: actor script local `companion`.
- Platform: SDL gamepad input + controller-button overlays (all
  `onControllerButtonEvent`/`getControllerButtons` rows), UI sound
  playback, ESM text encoding selection (WINDOWS_1251 Russian).
- Derived-disposition inputs are *partially* supplied already
  (personality/disease/drawn/charm in `JvmMwApp.derivedDisposition`);
  race/faction/rank/bounty terms are neutral — integrator item 4.




