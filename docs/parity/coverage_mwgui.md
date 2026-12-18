# Coverage: apps/openmw/mwgui

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).

Status legend: PORTED = a Java counterpart covers the OpenMW job; PARTIAL = a counterpart exists with named gaps in the Note; MISSING = no counterpart found; SKIPPED = framework/OS plumbing with no gameplay job to port (reason in Note); DEEP = an existing function-level ledger in this folder covers the file (linked in the row, not re-audited here).

Mechanical count (Get-ChildItem `openmw/apps/openmw/mwgui/*.cpp`): 82 total .cpp (24 with base name a-h, 58 with base name i-z). This file merges the two drafts (a-h and i-z); `tradewindow.cpp` appeared as a DEEP row in both drafts and is counted once here (DEEP, starts with t, belongs to the i-z set). Rows below: 82, one per .cpp.

Counts: PORTED=0 PARTIAL=27 MISSING=46 SKIPPED=8 DEEP=1 total=82 (mechanical .cpp count: 82).

| OpenMW file | Job | Java counterpart | Status | Note |
|---|---|---|---|---|
| OpenMW file | Job | Java counterpart | Status | Note |
| alchemywindow.cpp | Alchemy station window: pick ingredients + apparatus, effect filters, brew potions | none | MISSING | No apparatus/createPotion UI (0 hits); only eat-ingredient/drink-potion paths in JvmMwApp. docs/alchemy-spellmaking.md: stations "do not exist" |
| backgroundimage.cpp | MyGUI BackgroundImage widget: aspect-fit background image child | libGDX Skin drawables (ui/FrameDrawable.java) | SKIPPED | MyGUI widget plumbing; scene2d window backgrounds replace it, no gameplay logic |
| birth.cpp | Birthsign choice dialog in character creation (list, effects, OK/back) | none | MISSING | docs/character-creation.md: birthsigns not parsed, nothing chosen; player fixed at census spawn |
| bookpage.cpp | BookPage widget: render one book page (page background, text, images) | ui/BookScreen.java | PARTIAL | BookScreen shows raw text in one wrapping, scrolling label; no pages, page art, or embedded images |
| bookwindow.cpp | Book window: page next/prev, close, take-book-from-container button | ui/BookScreen.java | PARTIAL | Open/read/close works (JvmMwApp pushes bookText); no paging and no Take button in the window |
| charactercreation.cpp | Orchestrates new-game creation: name, race, class/birthsign, review; dice rolls | none | MISSING | ui/CharacterScreen.java is a read-only vitals sheet, not creation; 0 hits for CharacterCreation/rollDice/new game |
| class.cpp | Class dialogs: pick/generated/create class, specialization/attribute/skill pickers | none (data only: esm/EsmClass.java) | MISSING | EsmClass parses CLDT fields; no PickClass/CreateClass/GenerateClassResult dialogs exist |
| companionitemmodel.cpp | Follower inventory item model with minimumprofit script-var accounting | none | MISSING | "companion" has 0 hits in Java; no follower inventory at all |
| companionwindow.cpp | Companion trade window: transfer items player↔follower, encumbrance | none | MISSING | No companion window or follower trading in Java |
| confirmationdialog.cpp | Modal OK/Cancel confirmation message (askForConfirmation) | none | MISSING | No yes/no modal among Java ui screens (UiStack modals are the fixed screen set) |
| console.cpp | In-game script console window + MWScript interpreter context, history/search/autocomplete | debug/EngineConsole.java + debug/DebugCli.java | PARTIAL | EngineConsole is a headless fixed debug-command registry ("No window"); no script interpreter, history, search, or selected-object context |
| container.cpp | Container/corpse window: item transfer, take all, dispose corpse, drop | ui/LootScreen.java | PARTIAL | Take (per row or Take All) works via ContainerOpen; no put-back, drag, drop, or dispose-corpse |
| containeritemmodel.cpp | Stack model behind container window: counts, take/drop moves, allowed-to-use check | render/ContainerOpen.java (contents + take/takeAll) | PARTIAL | Contents list with counts exists; no ownership/allowed-to-use check and no move-back/drop semantics |
| controllerbuttonsoverlay.cpp | Gamepad button-hint overlay (SDL controller labels/icons per action) | none | SKIPPED | Platform input plumbing; JVM port has no gamepad layer ("gamepad" 0 hits), keyboard/mouse only |
| controllers.cpp | MyGUI ControllerFollowMouse: widget follows mouse position (19 lines) | none | SKIPPED | MyGUI controller plumbing only; scene2d needs no equivalent |
| countdialog.cpp | Modal count picker (slider + numeric edit) for stack split/move counts | none | MISSING | No Slider/TextField anywhere in ui/; InventoryScreen states "One unit acts at a time" |
| cursor.cpp | MyGUI pointer fix: custom cursor image sets, hotspot, rotation | libGDX default cursor (JvmMwApp/UiStack setCursorCatched) | SKIPPED | MyGUI PointerManager resource plumbing; no custom cursor art ported, only catch/release |
| debugwindow.cpp | Debug window: scrolling log view + Lua/Bullet profiling panes | debug/FrameProfiler.java (+ F3/F4 overlay in JvmMwApp) | PARTIAL | Frame-section/GPU profiling counters exist headless/in-overlay; no log window and no Lua profile view |
| dialogue.cpp | Dialogue window (history, topics, choices, disposition) + PersuasionDialog | ui/DialogueScreen.java | PARTIAL | History/topics/choices/Goodbye/disposition covered; PersuasionDialog absent (admire/coax/bargain/intimidate 0 hits) |
| draganddrop.cpp | Drag-and-drop controller moving item stacks between windows | none | MISSING | Interactions are button clicks (Take/Equip/Use); "drag" has a single comment hit in Java |
| enchantingdialog.cpp | Enchanting dialog: item + soul gem + effect columns, buy/create enchantment | none | MISSING | Enchant charge/effect mechanics exist (MagicRules, EsmEnchantment) but no dialog; soulGem UI 0 hits |
| exposedwindow.cpp | Exposes MyGUI skin widgets by name (getSkinWidget(sByName), 24 lines) | none | SKIPPED | MyGUI skin-lookup glue; Java screens build widgets directly in code |
| formatting.cpp | Book markup parser: MW book HTML-like tags to widgets, pagination (BookTextParser) | none (BookScreen shows raw text) | MISSING | No parser/paginate/markup code (0 hits); AwtText.java is a loader-text rasterizer, not book formatting |
| hud.cpp | HUD: HMS bars, crosshair, weapon/spell boxes, minimap, enemy bar, cell name, status icons | ui/HudScreen.java | PARTIAL | HMS bars, crosshair, enemy bar, selected-spell and overencumbrance boxes exist; no minimap, weapon box, drowning bar, cell name, or clickable HUD icons (Touchable disabled) |
| tradewindow.cpp | Barter window: buy/sell offer pile, haggle, merchant gold | ui/BarterScreen.java + esm/BarterRules.java | DEEP | Function-level ledger already exists: docs/parity/apps_openmw_mwgui_tradewindow.cpp.md — linked, not re-audited. Note: starts with t, outside the a–h mechanical set |
| OpenMW file | Job | Java counterpart | Status | Note |
| inventoryitemmodel.cpp | ItemModel over player inventory store (add/copy/move/remove) | JvmMwApp playerLoot/playerCounts; ui/InventoryScreen | PARTIAL | Ops done on raw lists/maps; no typed ItemModel. |
| inventorytabsoverlay.cpp | Inventory category tabs overlay | none found | MISSING | InventoryScreen is one unfiltered list; no tabs. |
| inventorywindow.cpp | Main inventory window: icons, equip/use/drop/read, preview | ui/InventoryScreen + JvmMwApp.openInventoryPane | PARTIAL | Equip/use/read buttons work; no icons, drag-drop, preview, or tabs. |
| itemchargeview.cpp | Enchantment-charge picker list (repair/recharge) | none found (charge state in esm/ItemInstance) | MISSING | Charge tracked per instance; no charge/repair picker view. |
| itemmodel.cpp | Base ItemModel + ProxyItemModel mapping | JvmMwApp lists/maps; esm/EquipRules, UseRules | PARTIAL | Counts/slots computed ad hoc; no model/proxy interface. |
| itemselection.cpp | Pick-one-item dialog (category/filter) | none found | MISSING | No item-picker dialog in Java tree or docs search. |
| itemview.cpp | Scrollable item icon-grid view | ui/InventoryScreen, ui/LootScreen (text rows) | PARTIAL | Lists shown as text rows; no icon grid. |
| itemwidget.cpp | Single item icon+count widget | none found | MISSING | No item-icon widget; HUD icons are spell/weight only (ui/HudScreen). |
| jailscreen.cpp | Jail imprisonment screen (serve time) | none found | MISSING | No jail/arrest UI found; jail term absent from Java tree. |
| journalbooks.cpp | Typeset journal into paged quest/topic books | ui/JournalScreen (flat entries) | PARTIAL | Entries listed flat; no book typesetting, paging, or index. |
| journalviewmodel.cpp | Journal model: topics, quests, keyword search | esm/JournalEntry + JvmMwApp journal map; ui/JournalScreen | PARTIAL | Quest/stage list kept; no topic model or keyword search. |
| journalwindow.cpp | Journal window (books + topics/quests panes) | ui/JournalScreen | PARTIAL | Basic entry pane only; no books or navigation panes. |
| keyboardnavigation.cpp | Keyboard/controller focus navigation | none found (UiStack Esc only) | MISSING | No directional focus nav; mouse/Esc only. |
| layout.cpp | MyGUI layout loader/widget proxy | ui/* programmatic Scene2D tables | SKIPPED | MyGUI plumbing; Java builds layouts in code, no XML layouts needed. |
| levelupdialog.cpp | Level-up dialog (pick 3 attributes) | none found (progress in actor/PlayerStats) | MISSING | Only "level up ready" log in JvmMwApp; no dialog. Spec: docs/level-up.md. |
| loadingscreen.cpp | Loading splash (wallpaper+progress) | JvmMwApp async load + overlay label | PARTIAL | Load gate/label exist (isLoading); no splash/progress screen; OSG copy-back not needed under libGDX. |
| mainmenu.cpp | Main menu (new/load/exit, bg image/video) | none found | MISSING | App boots into world load; no menu screen. |
| mapwindow.cpp | Local/world map + custom markers/notes | none found | MISSING | Spec only (docs/map.md); no map screen in ui/. |
| merchantrepair.cpp | Merchant paid-repair dialog | none found | MISSING | Condition model exists; no repair-service dialog. |
| messagebox.cpp | MessageBox + manager/queue, interactive buttons | none found | MISSING | Status text only (BarterScreen/debug label); no modal boxes. |
| pickpocketitemmodel.cpp | Pickpocket victim-inventory model | none found | MISSING | No pickpocket/steal UI or model. |
| postprocessorhud.cpp | Post-process shader editor HUD (debug) | none found | SKIPPED | Debug-only tooling; Java has no post-process chain to edit. |
| quickkeysmenu.cpp | Quick-keys menu + magic selection | none found (H-cycle in JvmMwApp) | MISSING | Spells cycled by key; no assignable quickkeys UI. |
| race.cpp | RaceDialog creation picker + 3D preview | none found (esm/EsmRace data) | MISSING | Race records/body parts loaded; no creation dialog. Spec: docs/character-creation.md. |
| recharge.cpp | Recharge dialog (soul-gem item charging) | none found (passive tick in JvmMwApp) | MISSING | Timed recharge tick ported; no dialog or gem spending. |
| referenceinterface.cpp | Window world-reference validity guard | none found | SKIPPED | Lifetime plumbing; Java screens take snapshots and hold no world refs. |
| repair.cpp | Repair dialog (tools + skill) | none found (condition in esm/ItemInstance) | MISSING | Item health tracked/damaged; no repair UI. |
| resourceskin.cpp | Auto-sized MyGUI skin from menu textures | ui/MenuTextures + ui/FrameDrawable | PARTIAL | BSA frames loaded/drawn; no MyGUI skin/auto-size layer. |
| review.cpp | Creation review page (race/class/birth summary) | none found | MISSING | No creation flow; CharacterScreen is the in-game sheet, not a review step. |
| savegamedialog.cpp | Save/load dialog (slots, screenshots) | none found | MISSING | No save-game persistence/UI found. |
| screenfader.cpp | Full-screen fade queue/transitions | none found | MISSING | No fader; Fade hits are scrollbar fading only. |
| scrollwindow.cpp | Scroll reading window (take scroll) | ui/BookScreen via JvmMwApp.readFromInventory | PARTIAL | Book text shown; no scroll-specific take/rules split. |
| settings.cpp | Window rect/visibility persistence | none found | MISSING | Panes recentered each open; nothing persisted. |
| settingswindow.cpp | Options window (video/audio/gameplay) | none found (debug/DebugVars only) | MISSING | Debug vars/F3 only; no settings UI. |
| sortfilteritemmodel.cpp | Sort/filter item model decorator | none found | MISSING | Carry order kept (first-seen); no sort, filter, or categories. |
| soulgemdialog.cpp | Soul-gem picker dialog (enchanting) | none found | MISSING | Soul gem appears only as a test loot string. |
| spellbuyingwindow.cpp | Buy spells from trainer dialog | none found (actor/Spells list only) | MISSING | Spell list model exists; no buying UI or prices. |
| spellcreationdialog.cpp | Spellmaking + effect editor dialogs | none found | MISSING | No spellmaking UI; spec docs/alchemy-spellmaking.md. |
| spellicons.cpp | Active-effect HUD icon strip | ui/HudScreen (selected-spell icon) | PARTIAL | One spell icon shown; no effect-icon strip or tooltips. |
| spellmodel.cpp | Spell list model (spells/powers/items) | actor/Spells + JvmMwApp cycle | PARTIAL | Known-spell list/selection exist; no UI list model. |
| spellview.cpp | Grouped spell list widget | none found | MISSING | No spell list UI; H-key cycle substitutes selection only. |
| spellwindow.cpp | Spell window (select/cast/delete) | actor/Spells + JvmMwApp G/H keys; ui/HudScreen | PARTIAL | Cast plus HUD name/icon work; no window, no delete-spell UI. |
| statswatcher.cpp | Actor stats change watcher/notifier | none found (push in JvmMwApp) | MISSING | HUD pushed per frame, sheets rebuilt on open; no watcher class. |
| statswindow.cpp | Stats window (attrs/skills/factions/effects) | ui/CharacterScreen + JvmMwApp.openCharacterPane | PARTIAL | Vitals/attrs/skills/worn lines; no factions, effects, or pin UI. |
| textcolours.cpp | Load GUI text colours from settings | ui screens hardcode colours | PARTIAL | Palette hardcoded in skin/screens; no data-driven colour load. |
| textinput.cpp | Text entry dialog (label+OK) | none found | MISSING | No typed entry; amounts via pile clicks only. |
| timeadvancer.cpp | Wait/rest time animation driver | none found ([ ] stepHour debug) | MISSING | Hour stepping is debug keys; no wait/rest driver. Spec: docs/rest-waiting.md. |
| tooltips.cpp | Hover tooltips (items/spells/skills) | none found | MISSING | Term absent from Java tree; no tooltip layer. |
| tradeitemmodel.cpp | Barter borrow/transfer model | ui/BarterScreen + JvmMwApp piles; esm/BarterRules | PARTIAL | Piles/stock maps cover transfers; no typed borrow model, no haggle input. |
| trainingwindow.cpp | Trainer skill-training dialog | none found | MISSING | Skill-gain rules exist; no trainer/payment UI. |
| travelwindow.cpp | Travel service dialog (pay+teleport) | none found | MISSING | Travel hits are debug travelMode only; spec docs/trading-services.md. |
| videowidget.cpp | Movie/Bink playback widget | none found | MISSING | No video playback found in Java tree. |
| waitdialog.cpp | Rest/wait picker + rest resolution | none found | MISSING | No wait/rest dialog; spec only (docs/rest-waiting.md). |
| widgets.cpp | MWAttribute/DynamicStat/EffectList widgets | ui/HudScreen bars; ui/CharacterScreen lines | PARTIAL | Bars/text lines substitute; no reusable stat/effect widgets. |
| windowbase.cpp | WindowBase/Modal/Book base chrome | ui/UiScreen + ui/UiStack | PARTIAL | Modal stack/Esc pop covered; no drag or close animation. |
| windowmanagerimp.cpp | Window manager (owns all windows/modes) | JvmMwApp screen creation + ui/UiStack | PARTIAL | Eight screens stacked; most windows/modes absent (see own rows). |
| windowpinnablebase.cpp | Pinnable HUD window base | none found | MISSING | No pinning; UiStack is modal-only. |

## Judgment calls worth a second look

- console.cpp PARTIAL (not MISSING): EngineConsole + DebugCli are a real Java console
  executing commands, but headless and fixed-command only — no window, no MWScript
  interpreter context, history, search, or autocomplete.
- bookpage.cpp PARTIAL vs formatting.cpp MISSING: book text is displayed (degraded
  counterpart), but the markup parser and pagination themselves have no Java counterpart.
- SKIPPED set (backgroundimage, controllers, exposedwindow, cursor, controllerbuttonsoverlay)
  are MyGUI/SDL framework glue with no gameplay logic; cursor and controller-overlay rows
  note the user-visible art/hints that are consequently absent.
- PORTED=0 for a–h: every Java UI counterpart is a minimal slice with named gaps above.
- tradewindow.cpp was named DEEP for the a-h scope but starts with t; in this merged file it is the single DEEP row in the i-z range and is not duplicated.
