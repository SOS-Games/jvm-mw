# Coverage: apps/openmw/mwgui



OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).



Status legend: PORTED = a Java counterpart covers the OpenMW job; PARTIAL = a counterpart exists with named gaps in the Note; MISSING = no counterpart found; SKIPPED = framework/OS plumbing with no gameplay job to port (reason in Note); DEEP = an existing function-level ledger in this folder covers the file (linked in the row, not re-audited here).



Mechanical count (Get-ChildItem `openmw/apps/openmw/mwgui/*.cpp`): 82 total .cpp (24 with base name a-h, 58 with base name i-z). This file merges the two drafts (a-h and i-z); `tradewindow.cpp` appeared as a DEEP row in both drafts and is counted once here (DEEP, starts with t, belongs to the i-z set). Rows below: 82, one per .cpp.



Counts: PORTED=0 PARTIAL=72 MISSING=1 SKIPPED=8 DEEP=1 total=82 (mechanical .cpp count: 82). (Batch-next, Dec 2026: pickpocketitemmodel MISSING→PARTIAL; video widget remains the only MISSING row.)



mwgui batch (2026-12): 97 new files landed (38 pure-logic + 59 screen/widget files) plus 41 tests; inventory + container windows and the message stack are wired in JvmMwApp; remaining screens are landed but unwired behind missing DialogueManager/save/settings/measurer surfaces (PARTIAL, not PORTED). Gui-scale pass (Dec 2026): viewport gui scale plus tracked fractions for stats/inventory/spells/map/container (see the windowbase row).



| OpenMW file | Job | Java counterpart | Status | Note |

|---|---|---|---|---|

| OpenMW file | Job | Java counterpart | Status | Note |

| alchemywindow.cpp | Alchemy station window: pick ingredients + apparatus, effect filters, brew potions | none | PARTIAL | No apparatus/createPotion UI (0 hits); only eat-ingredient/drink-potion paths in JvmMwApp. docs/alchemy-spellmaking.md: stations "do not exist" Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated; inventory APPA use opens it (combat-guarded), brews consume ingredients and insert generated potions; station activation still missing. Gui-scale pass (Dec 2026): tracked fraction deferred (recentered upstream); packed layout kept. |

| backgroundimage.cpp | MyGUI BackgroundImage widget: aspect-fit background image child | libGDX Skin drawables (ui/FrameDrawable.java) | SKIPPED | MyGUI widget plumbing; scene2d window backgrounds replace it, no gameplay logic |

| birth.cpp | Birthsign choice dialog in character creation (list, effects, OK/back) | none | PARTIAL | docs/character-creation.md: birthsigns not parsed, nothing chosen; player fixed at census spawn Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| bookpage.cpp | BookPage widget: render one book page (page background, text, images) | ui/BookWindowScreen.java | PARTIAL | Paginated render from BookFormatter pages wired (wiring batch Pass 1); page art absent and no prod ImageProvider (formatter images fall back to captions); measure/render drift disclosed (in-game A/B pending) |

| bookwindow.cpp | Book window: page next/prev, close, take-book-from-container button | ui/BookWindowScreen.java | PARTIAL | Wired (wiring batch Pass 1): inventory reads push BookWindowScreen with BookFormatter over MwFontMeasurer; paging works; Take button present but hidden on inventory reads (takeShown=false), definesFixer identity Batch 6 slice 1 (Dec 2026): world reads open the book with Take shown (lookedBookItem arbitration, takePlaced consumes the unit); container double-click read still deferred. Reading/crime slice (Dec 2026): page/turn and item-up sounds wired (SoundHook to playUiSound), Take records theft like any ground take. |

| charactercreation.cpp | Orchestrates new-game creation: name, race, class/birthsign, review; dice rolls | none | PARTIAL | ui/CharacterScreen.java is a read-only vitals sheet, not creation; 0 hits for CharacterCreation/rollDice/new game Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (chargen, Dec 2026): boot gate seated; menu before census load, controller over eight screens, build applies bases/spells/vitals/avatar; door script exit and saving remain. |

| class.cpp | Class dialogs: pick/generated/create class, specialization/attribute/skill pickers | none (data only: esm/EsmClass.java) | PARTIAL | EsmClass parses CLDT fields; no PickClass/CreateClass/GenerateClassResult dialogs exist Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| companionitemmodel.cpp | Follower inventory item model with minimumprofit script-var accounting | none | PARTIAL | "companion" has 0 hits in Java; no follower inventory at all Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. Batch 6 slice 1 (Dec 2026): SCPT parse (EsmScript SCHD/SCVR/SCTX) + NPC SCRI landed; hasProfit checks declared minimumprofit and transfers debit the store. Morrowind.esm declares it nowhere (Tribunal scripts do), so profit stays inert until Tribunal loads. ||

| companionwindow.cpp | Companion trade window: transfer items player↔follower, encumbrance | none | PARTIAL | No companion window or follower trading in Java Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind COMPANION_SHARE; instant take moves counted units; profit script local stays zero. Batch 6 slice 1 (Dec 2026): profit provider reads the minimumprofit store; negative-profit close shows the interactive warning box (button 0 leaves). |

| confirmationdialog.cpp | Modal OK/Cancel confirmation message (askForConfirmation) | none | PARTIAL | No yes/no modal among Java ui screens (UiStack modals are the fixed screen set) Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| console.cpp | In-game script console window + MWScript interpreter context, history/search/autocomplete | debug/EngineConsole.java + debug/DebugCli.java | PARTIAL | EngineConsole is a headless fixed debug-command registry ("No window"); no script interpreter, history, search, or selected-object context |

| container.cpp | Container/corpse window: item transfer, take all, dispose corpse, drop | ui/LootScreen.java | PARTIAL | Take (per row or Take All) works via ContainerOpen; no put-back, drag, drop, or dispose-corpse ContainerWindow now wired (take/partial take/put-back/drag/dispose empties corpse); world-drop spawn still open (pickpocket model built Dec 2026; activation wiring open). Gui-scale pass (Dec 2026): container fraction (.49,.54,.39,.38) shared by loot and dead-view. ||

| containeritemmodel.cpp | Stack model behind container window: counts, take/drop moves, allowed-to-use check | render/ContainerOpen.java (contents + take/takeAll) | PARTIAL | Contents list with counts exists; no ownership/allowed-to-use check and no move-back/drop semantics |

| controllerbuttonsoverlay.cpp | Gamepad button-hint overlay (SDL controller labels/icons per action) | none | SKIPPED | Platform input plumbing; JVM port has no gamepad layer ("gamepad" 0 hits), keyboard/mouse only |

| controllers.cpp | MyGUI ControllerFollowMouse: widget follows mouse position (19 lines) | none | SKIPPED | MyGUI controller plumbing only; scene2d needs no equivalent |

| countdialog.cpp | Modal count picker (slider + numeric edit) for stack split/move counts | none | PARTIAL | No Slider/TextField anywhere in ui/; InventoryScreen states "One unit acts at a time" Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. CountDialog wired inside inventory/container windows. ||

| cursor.cpp | MyGUI pointer fix: custom cursor image sets, hotspot, rotation | libGDX default cursor (JvmMwApp/UiStack setCursorCatched) | SKIPPED | MyGUI PointerManager resource plumbing; no custom cursor art ported, only catch/release |

| debugwindow.cpp | Debug window: scrolling log view + Lua/Bullet profiling panes | debug/FrameProfiler.java (+ F3/F4 overlay in JvmMwApp) | PARTIAL | Frame-section/GPU profiling counters exist headless/in-overlay; no log window and no Lua profile view |

| dialogue.cpp | Dialogue window (history, topics, choices, disposition) + PersuasionDialog | ui/DialogueWindowScreen.java + ui/PersuasionScreen.java | PARTIAL | Wired (Pass 2 dialogue switch): DialogueManager provider seated (first-match via DialogueFilter, goodbye commit on every exit, persuasion rolls/gold, service-refusal speech); barter routed, spell-service screens pending the spell phase; restock no-op (no world clock), translation identity, TextColours DEFAULT fallback; DialogueScreen retired. Gui-scale pass (Dec 2026): tracked fraction (.15,.5,.7,.45) deferred. Batch 6 slice 2 (Dec 2026): fraction anchor landed (position-only at the rect top-left, clamped on-screen; fixed content taller than the rect bottom-clamps at 800x600; re-anchors when history/topics change height). Detected-condition fix (Dec 2026): talkConditions now supplies awarenessCheck (filter.cpp:660-662) via NpcMannequin.playerDetectedBy; the default false let Greeting 1's Detected==0 "Who's there?" INFO hijack greetings (Sellus Gravius included) and open conversations in goodbye state. |

| draganddrop.cpp | Drag-and-drop controller moving item stacks between windows | none | PARTIAL | Interactions are button clicks (Take/Equip/Use); "drag" has a single comment hit in Java Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. DragAndDrop wired as the shared singleton across both windows. ||

| enchantingdialog.cpp | Enchanting dialog: item + soul gem + effect columns, buy/create enchantment | none | PARTIAL | Enchant charge/effect mechanics exist (MagicRules, EsmEnchantment) but no dialog; soulGem UI 0 hits Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated for NPC enchanting and self-enchanting from the soul-gem prompt; buys insert a generated enchantment on a cloned item record and spend the gem (Azura excepted); station activation still missing. |

| exposedwindow.cpp | Exposes MyGUI skin widgets by name (getSkinWidget(sByName), 24 lines) | none | SKIPPED | MyGUI skin-lookup glue; Java screens build widgets directly in code |

| formatting.cpp | Book markup parser: MW book HTML-like tags to widgets, pagination (BookTextParser) | esm/BookTextParser.java + esm/BookFormatter.java | PARTIAL | Counterpart landed in the mwgui batch and wired behind BookWindowScreen in wiring Pass 1 (MwFontMeasurer BlockMeasurer); textHeight pitch unverified against MyGUI EditText |

| hud.cpp | HUD: HMS bars, crosshair, weapon/spell boxes, minimap, enemy bar, cell name, status icons | ui/HudScreen.java | PARTIAL | HMS bars, crosshair, enemy bar, selected-spell and overencumbrance boxes exist; no minimap, weapon box, drowning bar, cell name, or clickable HUD icons (Touchable disabled) Batch 6 slice 1 (Dec 2026): spell box clickable, toggles the spell window (hud.cpp:278). Batch 6 slice 2 (Dec 2026): weapon box (equipped CarriedRight name/icon, click toggles inventory; hidden unarmed), breath bar with drowning (actors.cpp:984-1023: 20s pool, then 3/s, instant refill), cell-name toast (5s top-left, once per cell key), and the active-effect icon strip (live player effects) landed; minimap and clickable vitals icons remain, and the character sheet still has no effects row. |

| tradewindow.cpp | Barter window: buy/sell offer pile, haggle, merchant gold | ui/BarterScreen.java + esm/BarterRules.java | DEEP | Function-level ledger already exists: docs/parity/apps_openmw_mwgui_tradewindow.cpp.md — linked, not re-audited. Note: starts with t, outside the a–h mechanical set. Batch 6 slice 2 (Dec 2026): barter fraction anchor (.6,.27,.38,.63) landed position-only (right-clamped at 800x600; re-anchors on show() content rebuild). |

| OpenMW file | Job | Java counterpart | Status | Note |

| inventoryitemmodel.cpp | ItemModel over player inventory store (add/copy/move/remove) | JvmMwApp playerLoot/playerCounts; ui/InventoryScreen | PARTIAL | Ops done on raw lists/maps; no typed ItemModel. |

| inventorytabsoverlay.cpp | Inventory category tabs overlay | none found | PARTIAL | InventoryScreen is one unfiltered list; no tabs. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| inventorywindow.cpp | Main inventory window: icons, equip/use/drop/read, preview | ui/InventoryScreen + JvmMwApp.openInventoryPane | PARTIAL | Equip/use/read buttons work; no icons, drag-drop, preview, or tabs. InventoryWindow now wired (icon grid, filters, encumbrance/armor labels, shared DragAndDrop); RTT preview replaced by worn-slot buttons, world drop has no spawn path yet. Layout parity pass (Dec 2026): openmw_inventory_window.layout geometry (600x300, filter tabs top, encumbrance bar, empty avatar box with armor rating), caption plate shows readied weapon else sHandToHand, black 0.84 panel chrome shared with all windows. Icon fix (Dec 2026): ESM ITEX names .tga files under icons\ subfolders while the archive ships .dds, so ItemWidget resolution now tries icons\ first and the .dds spelling (previously every cell fell back to the default icon), and ItemView columns now stack from the top like itemview.cpp. Fractional placement landed in the gui-scale pass (Dec 2026): inventory fraction (.015,.54,.45,.38) with adjustPanes relayout (left pane from the 0.5 avatar aspect against window height, UiScale.inventoryLeftWidth) at the viewport gui scale; RTT avatar preview remains. Batch-next19 (Dec 2026): pin button landed (WindowPinnableBase analogue, [Windows] inventory pin, boot-restore; retained ticks via the UiStack.onFrame forward). ||

| itemchargeview.cpp | Enchantment-charge picker list (repair/recharge) | none found (charge state in esm/ItemInstance) | PARTIAL | Charge tracked per instance; no charge/repair picker view. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| itemmodel.cpp | Base ItemModel + ProxyItemModel mapping | JvmMwApp lists/maps; esm/EquipRules, UseRules | PARTIAL | Counts/slots computed ad hoc; no model/proxy interface. Typed esm/ItemModel.ItemStack landed and used by both windows; per-unit identity still pooled (R2). | Wiring Pass 2 (per-unit player cut, Dec 2026): player stacks built from ItemUnit entries (ItemModel.fromUnit); worn slots hold exact units. |

| itemselection.cpp | Pick-one-item dialog (category/filter) | none found | PARTIAL | No item-picker dialog in Java tree or docs search. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated as the shared picker for ingredients, apparatus, enchant item/soul, repair tool, recharge gem, and editor skill/attribute picks. |

| itemview.cpp | Scrollable item icon-grid view | ui/InventoryScreen, ui/LootScreen (text rows) | PARTIAL | Lists shown as text rows; no icon grid. ItemView icon grid wired inside both windows. ||

| itemwidget.cpp | Single item icon+count widget | none found | PARTIAL | No item-icon widget; HUD icons are spell/weight only (ui/HudScreen). Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| jailscreen.cpp | Jail imprisonment screen (serve time) | none found | PARTIAL | No jail/arrest UI found; jail term absent from Java tree. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| journalbooks.cpp | Typeset journal into paged quest/topic books | esm/JournalBooks.java | PARTIAL | Wired behind JournalWindowScreen (Pass 1); topic responses are recorded by DialogueManager since the dialogue switch but JournalModel topics fed from recorded topic entries since Batch 6 slice 1 (Dec 2026), response text + actor stored at record time; month names are vanilla GMST literals, TextColours DEFAULT fallback |

| journalviewmodel.cpp | Journal model: topics, quests, keyword search | esm/JournalEntry + JvmMwApp journal map; ui/JournalScreen | PARTIAL | Quest/stage list kept; topic model fed by JvmMwApp topicJournalEntries since Batch 6 slice 1 (Dec 2026); keyword search (DialogueKeywords) still not consulted by the journal index. |

| journalwindow.cpp | Journal window (books + topics/quests panes) | ui/JournalWindowScreen.java | PARTIAL | Wired on J (wiring batch Pass 1): JournalBooks over a JournalModel built from journalEntries (quests grouped by id, name=id); topics pane empty until dialogue topics land (Pass 2) Batch 6 slice 1 (Dec 2026): topics pane lists learned topics with recorded responses. Batch-next23 (Dec 2026): open-book chrome restyled to the layout anchors (LeftBookPage 30 22, RightBookPage 295 22 with a 25px gutter, page numbers in the bottom row with Prev/Next at their layout slots; presentation only, handlers byte-identical) plus a JournalModel.spreadStarts helper; the options bookmark geometry and cover placement stay deferred. |

| keyboardnavigation.cpp | Keyboard/controller focus navigation | none found (UiStack Esc only) | PARTIAL | No directional focus nav; mouse/Esc only. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| layout.cpp | MyGUI layout loader/widget proxy | ui/* programmatic Scene2D tables | SKIPPED | MyGUI plumbing; Java builds layouts in code, no XML layouts needed. |

| levelupdialog.cpp | Level-up dialog (pick 3 attributes) | `ui/LevelUpScreen.java` + `esm/LevelUpRules.java`, wired in `JvmMwApp` | PARTIAL | Batch-next6 (Dec 2026): constructed in buildUi; wait-finish opens it when progress >= iLevelUpTotal (GMST else SkillRules default 10); OK applies bases before levelUp() (post-increase Endurance health) then removeMode. Deferred per tests: screen resize dispatch added; no other gap known. Spec: docs/level-up.md. ||

| loadingscreen.cpp | Loading splash (wallpaper+progress) | JvmMwApp async load + overlay label | PARTIAL | Load gate/label exist (isLoading); no splash/progress screen; OSG copy-back not needed under libGDX.  Wiring Pass 2 (chargen, Dec 2026): mounted for the census-under-menu first load only. Batch 6 slice 2 (Dec 2026): real fraction from the load pump (background parse = first quarter, then CellSceneBuilder land 0-.3 / models .3-.8 / collision .8-1 of the build phase) drives both the in-game loader bar and LoadingScreen.setProgress; wallpaper splash still absent. |

| mainmenu.cpp | Main menu (new/load/exit, bg image/video) | none found | PARTIAL | App boots into world load; no menu screen. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (chargen, Dec 2026): seated as the boot gate; New runs chargen, Load/Options open inert shells, Credits is a no-op, Exit quits. |

| mapwindow.cpp | Local/world map + custom markers/notes | ui/MapScreen.java + ui/LocalMapView.java + ui/GlobalMapView.java | PARTIAL | Spec only (docs/map.md); no map screen in ui/. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. Layout parity pass (Dec 2026): MapScreen constructed (300x300, caption = cell name, Local/World toggle bottom-right, M key via UiStack) and fed a 3x3 local grid + player arrow + plotted custom markers on open; terrain tiles, fog/visited cells, world map, and marker note editing remain. Gui-scale pass (Dec 2026): map fraction (.63,.015,.36,.37); markers re-plot on resize via setMapData. Batch-next17 (Dec 2026): the map window is pinnable — pin button (MenuTextures pinUp/pinDown art) toggles PinState, persists `[Windows] map pin` via WindowRectSettings.savePin with an immediate settings flush, and a pinned map stays on screen after Esc/M-close (UiStack retention, below). Batch-next19 (Dec 2026): stats/spells/inventory pins landed (same pattern), boot-restore landed (persisted pins retain at the first playable frame), the retained map feeds per frame (JvmMwApp.feedMapData extracted from openMapPane; plotted markers still refresh on reopen only), and pinned windows hide under modals and reappear in game mode (UiStack.onFrame pinned-layer derive). Still deferred: terrain tiles, fog/visited cells, world map, marker note editing, retained-marker refresh. Batch-next20 (Dec 2026): inventory-mode co-visibility landed — pinned windows stay visible beside the inventory modal (:708-718) and their feed keeps running under it. Map completion (Dec 2026): per-file ledger apps_openmw_mwgui_mapwindow.cpp.md (PORTED 51, DIFFERS 5, MISSING 2). Real cell pictures (CPU raster), fog of war + explored cells with save v15 persistence, WNAM world map with explored overlay, door markers, drag pan + wheel zoom with mode hand-offs, and note create/edit/delete all landed. Still deferred: detection/magic markers (detect-effect stores, marked position). ||

| merchantrepair.cpp | Merchant paid-repair dialog | none found | PARTIAL | Condition model exists; no repair-service dialog. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind REPAIR service; pooled condition restored to max on payment. |

| messagebox.cpp | MessageBox + manager/queue, interactive buttons | none found | PARTIAL | Status text only (BarterScreen/debug label); no modal boxes. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. MessageQueue + MessageBoxLayer wired (status lines); modal MessageDialog/TextInputDialog landed unwired. Gui-scale pass (Dec 2026): layer anchors bottom-center on resize. ||

| pickpocketitemmodel.cpp | Pickpocket victim-inventory model | `esm/PickpocketItemModel.java` | PARTIAL | Batch-next (Dec 2026): pure-logic model ported and unit-tested over PickpocketRules (hide rolls, bound/equipped/hidden filtering, steal/finish outcomes). Pickpocket slice (Dec 2026): wired into the loot pane over the victim's live store with the crime, skill, and close listener in JvmMwApp; in-game confirmation pending. |

| postprocessorhud.cpp | Post-process shader editor HUD (debug) | none found | SKIPPED | Debug-only tooling; Java has no post-process chain to edit. |

| quickkeysmenu.cpp | Quick-keys menu + magic selection | none found (H-cycle in JvmMwApp) | PARTIAL | Spells cycled by key; no assignable quickkeys UI. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| race.cpp | RaceDialog creation picker + 3D preview | none found (esm/EsmRace data) | PARTIAL | Race records/body parts loaded; no creation dialog. Spec: docs/character-creation.md. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| recharge.cpp | Recharge dialog (soul-gem item charging) | none found (passive tick in JvmMwApp) | PARTIAL | Timed recharge tick ported; no dialog or gem spending. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated from filled soul gems and the gem prompt; pooled charge writes, gem spent on success. |

| referenceinterface.cpp | Window world-reference validity guard | none found | SKIPPED | Lifetime plumbing; Java screens take snapshots and hold no world refs. |

| repair.cpp | Repair dialog (tools + skill) | none found (condition in esm/ItemInstance) | PARTIAL | Item health tracked/damaged; no repair UI. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| resourceskin.cpp | Auto-sized MyGUI skin from menu textures | ui/MenuTextures + ui/FrameDrawable | PARTIAL | BSA frames loaded/drawn; no MyGUI skin/auto-size layer. |

| review.cpp | Creation review page (race/class/birth summary) | none found | PARTIAL | No creation flow; CharacterScreen is the in-game sheet, not a review step. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| savegamedialog.cpp | Save/load dialog (slots, screenshots) | none found | PARTIAL | No save-game persistence/UI found. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (chargen, Dec 2026): shell seated behind menu Load; inert until the saves phase. |

| screenfader.cpp | Full-screen fade queue/transitions | none found | PARTIAL | No fader; Fade hits are scrollbar fading only. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| scrollwindow.cpp | Scroll reading window (take scroll) | ui/BookScreen via JvmMwApp.readFromInventory | PARTIAL | Book text shown; no scroll-specific take/rules split. |

| settings.cpp | Window rect/visibility persistence | settings/SettingsStore.java | PARTIAL | SettingsStore (slice-1 catalog) constructed at boot (wiring Pass 1); guiFontSize live for the measurer. Window rect/visibility persistence and cfg file load still absent (Pass 2 saves/settings) |

| settingswindow.cpp | Options window (video/audio/gameplay) | none found (debug/DebugVars only) | PARTIAL | Debug vars/F3 only; no settings UI. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (chargen, Dec 2026): shell seated behind menu Options; inert (no provider) until the saves/settings phase. Gui-scale pass (Dec 2026): tracked fraction (.1,.1,.8,.8) deferred. Batch 6 slice 2 (Dec 2026): fraction anchor landed (position-only; content does not stretch to the rect). Batch-next2 (Dec 2026): `settings/WindowRectSettings` model built (cfg defaults, load/save/maximize/pin); screen seating still deferred. Batch-next3 (Dec 2026): all eight tracked screens seated from `[Windows]` rects (loaded once in buildUi via setSettingsStore; never reloaded on resize); maximize/pin buttons and drag-save still deferred (no drag seam). |

| sortfilteritemmodel.cpp | Sort/filter item model decorator | none found | PARTIAL | Carry order kept (first-seen); no sort, filter, or categories. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ItemSortFilter landed and drives both windows. ||

| soulgemdialog.cpp | Soul-gem picker dialog (enchanting) | none found | PARTIAL | Soul gem appears only as a test loot string. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind filled-gem inventory use; routes to recharge or self-enchanting. |

| spellbuyingwindow.cpp | Buy spells from trainer dialog | none found (actor/Spells list only) | PARTIAL | Spell list model exists; no buying UI or prices. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind SPELLS service; buys teach the spell and move gold. |

| spellcreationdialog.cpp | Spellmaking + effect editor dialogs | none found | PARTIAL | No spellmaking UI; spec docs/alchemy-spellmaking.md. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind SPELLMAKING service; buys insert a generated spell record and teach it; editor skill/attribute picks forward to a name picker. |

| spellicons.cpp | Active-effect HUD icon strip | ui/HudScreen (selected-spell icon) | PARTIAL | One spell icon shown; no effect-icon strip or tooltips. |

| spellmodel.cpp | Spell list model (spells/powers/items) | actor/Spells + JvmMwApp cycle | PARTIAL | Known-spell list/selection exist; no UI list model. |

| spellview.cpp | Grouped spell list widget | none found | PARTIAL | No spell list UI; H-key cycle substitutes selection only. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| spellwindow.cpp | Spell window (select/cast/delete) | actor/Spells + JvmMwApp G/H keys; ui/HudScreen | PARTIAL | Cast plus HUD name/icon work; no window, no delete-spell UI.  Wiring Pass 2 (spell services, Dec 2026): SpellListScreen seated with a live provider (select/delete wired); no inventory entry button yet. Layout parity pass (Dec 2026): openmw_spell_window.layout geometry (300x600, school filter row with icons\k\magic_<school>.dds icons, caption plate = selection else "None", no Close button); still no in-game entry point. Gui-scale pass (Dec 2026): spells fraction (.63,.39,.36,.51) with relayout. Batch 6 slice 1 (Dec 2026): in-game entry point via clickable HUD spell box (hud.cpp:278). Batch-next19 (Dec 2026): pin button landed ([Windows] spells pin, boot-restore; the retained spells strip ticks via the UiStack.onFrame forward). |

| statswatcher.cpp | Actor stats change watcher/notifier | none found (push in JvmMwApp) | PARTIAL | HUD pushed per frame, sheets rebuilt on open; no watcher class. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| statswindow.cpp | Stats window (attrs/skills/factions/effects) | ui/CharacterScreen + JvmMwApp.openCharacterPane | PARTIAL | Vitals/attrs/skills/worn lines; no factions or sheet effects rows (pin UI landed batch-next19, Dec 2026: [Windows] stats pin, boot-restore, 0.5s retained feed). StatsSheetModel landed; CharacterScreen routing deferred. Layout parity pass (Dec 2026): pane layout at openmw_stats_window.layout geometry (500x342: vitals bars, level/race/class, attributes, grouped skills scroll, sign/reputation/bounty), caption plate = player name, fed from StatsSheetModel.Input via characterSheetInput() (C key); faction detail and pinnable placement remain (Batch 6 slice 2: active-effect icons landed on the HUD strip; the sheet effects row itself is still absent). Gui-scale pass (Dec 2026): stats fraction (.015,.015,.4275,.45) with the 0.44 statsPanes split relayout. Batch-next22 (Dec 2026): shift-double-click maximize landed like the other panes (statswindow.cpp:724-736); factions and the sheet effects row remain absent. ||

| textcolours.cpp | Load GUI text colours from settings | ui screens hardcode colours | PARTIAL | Palette hardcoded in skin/screens; no data-driven colour load. |

| textinput.cpp | Text entry dialog (label+OK) | none found | PARTIAL | No typed entry; amounts via pile clicks only. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| timeadvancer.cpp | Wait/rest time animation driver | none found ([ ] stepHour debug) | PARTIAL | Hour stepping is debug keys; no wait/rest driver. Spec: docs/rest-waiting.md. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ||

| tooltips.cpp | Hover tooltips (items/spells/skills) | none found | PARTIAL | Term absent from Java tree; no tooltip layer. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. ItemTooltip actor landed unwired (no hover layer seated yet). ||

| tradeitemmodel.cpp | Barter borrow/transfer model | ui/BarterScreen + JvmMwApp piles; esm/BarterRules | PARTIAL | Piles/stock maps cover transfers; no typed borrow model, no haggle input. |

| trainingwindow.cpp | Trainer skill-training dialog | none found | PARTIAL | Skill-gain rules exist; no trainer/payment UI. Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. | Wiring Pass 2 (spell services, Dec 2026): seated behind TRAINING service; payment raises base skill by one and advances two hours instantly. |

| travelwindow.cpp | Travel service dialog (pay+teleport) | esm/TravelRules.java, ui/TravelScreen.java, JvmMwApp.travelEntries/onTravel | PARTIAL | Wiring Pass 2 (spell services, Dec 2026): seated behind TRAVEL service from parsed NPC transport destinations; payment teleports via door arrival. Fast-travel slice (Dec 2026): live GMST reads, interior flat fare + instant guild trips + mysticism-cast sound, feet-based distance, unknown-cell destination filtering, region-name labels, GetPCTraveling flag; see the travelwindow ledger. Deferred: creature carriers (no creature dialogue), follower fare/teleport (companions do not cross cells yet). |

| videowidget.cpp | Movie/Bink playback widget | none found | MISSING | No video playback found in Java tree. |

| waitdialog.cpp | Rest/wait picker + rest resolution | ui/WaitDialogScreen.java | PARTIAL | No wait/rest dialog; spec only (docs/rest-waiting.md). Batch mwgui 2026-12: Java counterpart landed (see audit-drafts/mwgui_batch_plan.md); wiring state in Note. Batch-next4 (Dec 2026): wired in JvmMwApp (T key + bed ShowRestMenu path, RestGate gate, per-hour restore+calendar advance, until-healed); enemies/noSleep/werewolf inputs fixed false, no region sleep list, level-up screen absent. Batch-next5 (Dec 2026): enemies (any-hostile), no-sleep cell flag, and stunted-magicka duration wired; shift+double-click maximize wired on Map/Inventory/Spells; level-up screen still unwired. Batch-next6 (Dec 2026): wait button notifies the listener before any startWaiting (screen no longer self-starts; the app owns autosave + start); autosave "Autosave" (single slot, [Saves] autosave bool) fires in onWait/onWaitUntilHealed before startWaiting, never in the hour tick; level-up screen wired on finish. Batch-next31 (Dec 2026): level-up opens only after sleeping (not plain waiting), attribute coins use the real multiplier table (SkillRules.levelUpAttributeMultiplier), EnableLevelupMenu wired. |

| widgets.cpp | MWAttribute/DynamicStat/EffectList widgets | ui/HudScreen bars; ui/CharacterScreen lines | PARTIAL | Bars/text lines substitute; no reusable stat/effect widgets. StatRow/DynamicStatBar/EffectLine actors landed unwired (HUD rebuild deferred). ||

| windowbase.cpp | WindowBase/Modal/Book base chrome | ui/UiScreen + ui/UiStack | PARTIAL | Modal stack/Esc pop covered; no drag or close animation. Gui-scale pass (Dec 2026): tracked placement fractions (UiScale.fractionRect) and the viewport gui scale (clamp([GUI] scaling factor, 0.5, 8) times int(drawableW/windowW), virtual size truncated); fractions reapply on every resize (upstream: open/mode-change only). Batch 6 slice 2 (Dec 2026): dialogue/barter/settings fraction anchors landed position-only (UiScale.fractionRect top-left, clamped; sizes stay packed, so content larger than the rect clamps at the screen edge); alchemy fraction still deferred. |

| windowmanagerimp.cpp | Window manager (owns all windows/modes) | JvmMwApp screen creation + ui/UiStack | PARTIAL | Eight screens stacked; most windows/modes absent (see own rows). UiStack gained top layer, contains/removeMode, focus save/restore, pop-veto, onFrame; app still constructs screens directly. Batch-next17 (Dec 2026): UiStack gained a pinned layer — popping a screen whose isPinned() is true retains it visibly below modals instead of detaching (no onExit; forcePop still detaches; removePinned/isRetained added; re-push reparents), the analogue of game-mode pinned visibility. Map is the first pinnable window (see mapwindow.cpp row). Batch-next19 (Dec 2026): all four HUD windows pinnable (stats/spells/inventory landed); retained screens are touchable-disabled with keyboard focus released (InputBlocker analogue), the pinned layer hides under any modal and shows again in game mode (onFrame derive; inventory co-visibility deferred), retained screens receive per-frame ticks, and persisted pins restore at boot via retainRestored behind a first-playable-frame latch. Batch-next20 (Dec 2026): the pinned layer also stays visible when the top modal is the inventory (inventory-mode co-show, windowmanagerimp.cpp:708-718) while still hiding under every other modal; the retained feed runs under inventory too. Batch-next21 (Dec 2026): the [Windows] hidden flag landed too — a hidden pinned pane disappears only beside the inventory (game mode keeps showing it, so nothing can brick out of sight) and plain double-click on a pane title toggles it in-session; Batch-next22 (Dec 2026): boot seeding landed — each screen seeds hidden from cfg beside its pin load (updatePinnedWindows, windowmanagerimp.cpp:2214-2241; assignment equals the hidden XOR mShown given the default-false field), safe because game mode ignores hidden (nothing bricks out of sight; a cfg edit or the unconditional writer recovers). The character pane also gained the shift-double-click maximize listener the other three screens carry (statswindow.cpp:724-736), so all four panes maximize. Batch-next23 (Dec 2026): hidden toggles now flush settings at once (hiddenToggleCallback per screen wired to saveSettingsUser beside the pin registrations, like pin toggles). Still deferred: the HUD-icon toggleVisible route and the controller-menus branch. ||

| windowpinnablebase.cpp | Pinnable HUD window base | ui/PinState + per-screen pin buttons | PARTIAL | All four HUD windows pinnable (map batch-next17; stats/spells/inventory batch-next19, Dec 2026): PinState mirrors windowpinnablebase.cpp:11-36, [Windows] pin load/save per screen, PinUp/PinDown skin swap on toggle. Still deferred: [Windows] hidden XOR (no shown/allowed window-flag model) and the controller-mode map-only pin restriction (no controller-menus mode). ||



## Judgment calls worth a second look



- console.cpp PARTIAL (not MISSING): EngineConsole + DebugCli are a real Java console

  executing commands, but headless and fixed-command only — no window, no MWScript

  interpreter context, history, search, or autocomplete.

- bookpage.cpp PARTIAL: book text is displayed through the real
  markup parser and pagination (BookTextParser/BookFormatter behind
  BookWindowScreen since wiring Pass 1); gaps are page art, a prod
  ImageProvider, and unverified measure/render drift.



- SKIPPED set (backgroundimage, controllers, exposedwindow, cursor, controllerbuttonsoverlay)

  are MyGUI/SDL framework glue with no gameplay logic; cursor and controller-overlay rows

  note the user-visible art/hints that are consequently absent.

- PORTED=0 for a–h: every Java UI counterpart is a minimal slice with named gaps above.

- tradewindow.cpp was named DEEP for the a-h scope but starts with t; in this merged file it is the single DEEP row in the i-z range and is not duplicated.

