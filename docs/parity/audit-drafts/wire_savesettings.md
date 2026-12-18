# Wire spec: save/load persistence + settings store

Area: `save/load persistence + settings store` (batch rows char-6 / char-17).
OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag `openmw-0.51.0`),
verified by `git -c safe.directory=... rev-parse HEAD` in `D:\coding\morrowind\openmw`.
All OpenMW citations are `<file>:<start>-<end> @ f4bec41`, paths relative to the
OpenMW root. Java citations are relative to `jvm-mw/`.

Verdict up front: **Java has no persistence at all.** There is no save writer,
no save reader, no slot/character scan, no quicksave/autosave, and no settings
store or settings file. What landed is two UI shells
(`ui/SaveGameScreen.java`, `ui/SettingsScreen.java`, neither referenced from
`JvmMwApp.java` — grep finds only their own declarations) plus `debug/DebugVars`
runtime knobs. Strict tally over the 142 status rows in §2 (mechanically counted):
**PORTED 0 / PARTIAL 25 / MISSING 101 / SKIPPED 16**. PARTIAL means a shell or
subset exists with behavior differences named in the reason column.

Implementation status addendum (Dec 2026, Phase 9 slice 1): the
pure layer is complete (SaveSnapshot/SaveFormat v1 with header
identity fields and the per-unit inventory body, SaveStore
character/slot storage, SettingsStore + SettingsCatalog) and
JvmMwApp now wires it: settings.cfg loads at boot with the tuned
music-volume default override and DebugVars-bound entries write
through; the settings screen is seated with true-staging Cancel
and persists on close; the save screen lists store slots
newest-first and saves/updates/deletes through SaveStore; F9
quicksaves (F5 stays the pathgrid toggle pending the U-8 owner
choice); loads parse detached and apply after the snapshot cell
loads (position, stats pools, vitals, inventory + worn links,
spells, journal, globals, dispositions). Remaining: autosave on
rest/wait (no wait UI is constructed in the app yet), quickload
key, quickkeys snapshot (no QuickKeys instance in the app), and
the calendar surface (epoch day/month/year are placeholders;
currentDay counts elapsed days).

Path correction to the dispatch text: there is no `apps/openmw/mwsave/` in
0.51.0. The save format entry points are
`apps/openmw/mwstate/{statemanagerimp,charactermanager,character,quicksavemanager}.cpp`,
`apps/openmw/mwbase/statemanager.hpp` (interface), and the `REC_SAVE` record in
`components/esm3/savedgame.{hpp,cpp}` + `components/esm3/formatversion.hpp`.
A second correction: **there is no cell-change autosave at this pin.** The only
autosave call site is rest/wait start; the only other `quickSave` caller is the
F5 action. §2E records both findings so nobody invents a cell-change hook.

Prior-batch rows read first: `mwgui_batch_plan.md` items 30–31 (§5), [char-6]
save/load behind the `SaveGameScreen` provider + autosave entries and the
settings-store note (§9, lines 498–502), and `stage3_wiring_needs.md` §5 rows
for `SaveGameScreen`/`SettingsScreen`/`WaitDialogScreen` plus §7 item 6
(provider interfaces with no backing store).

## 1. Mechanical inventory (every function, with line ranges)

### 1A. `apps/openmw/mwgui/savegamedialog.cpp` (580 lines) + `.hpp` (79)

| Function | Lines |
|---|---|
| `SaveGameDialog::SaveGameDialog` | `savegamedialog.cpp:40-72` |
| `onSlotActivated` | `savegamedialog.cpp:74-78` |
| `onSlotMouseClick` | `savegamedialog.cpp:80-86` |
| `confirmDeleteSave` | `savegamedialog.cpp:88-96` |
| `onDeleteSlotConfirmed` | `savegamedialog.cpp:98-119` |
| `onDeleteSlotCancel` | `savegamedialog.cpp:121-124` |
| `onSaveNameChanged` | `savegamedialog.cpp:126-131` |
| `onEditSelectAccept` | `savegamedialog.cpp:133-139` |
| `onClose` | `savegamedialog.cpp:141-146` |
| `onOpen` | `savegamedialog.cpp:148-257` |
| `setLoadOrSave` | `savegamedialog.cpp:259-275` |
| `onCancelButtonClicked` | `savegamedialog.cpp:277-280` |
| `onDeleteButtonClicked` | `savegamedialog.cpp:282-286` |
| `onConfirmationGiven` / `onConfirmationCancel` | `savegamedialog.cpp:288-296` |
| `accept` | `savegamedialog.cpp:298-348` |
| `onKeyButtonPressed` | `savegamedialog.cpp:350-354` |
| `onOkButtonClicked` | `savegamedialog.cpp:356-359` |
| `onCharacterSelected` | `savegamedialog.cpp:361-368` |
| `onCharacterAccept` | `savegamedialog.cpp:370-374` |
| `fillSaveList` | `savegamedialog.cpp:376-393` |
| `formatTimeplayed` (free function) | `savegamedialog.cpp:395-414` |
| `onSlotSelected` (incl. screenshot decode :484-528) | `savegamedialog.cpp:416-528` |
| `getControllerButtons` | `savegamedialog.cpp:530-534` |
| `onControllerButtonEvent` | `savegamedialog.cpp:536-579` |

Header-only surface: widgets/screenshot texture/`mSaving`/`mCurrentCharacter`/
`mCurrentSlot` members at `savegamedialog.hpp:57-74`; `setLoadOrSave` declared
`savegamedialog.hpp:25`.

### 1B. `apps/openmw/mwstate/statemanagerimp.cpp` (879 lines) + `.hpp` (101)

| Function | Lines |
|---|---|
| `StateManager::cleanup` | `statemanagerimp.cpp:53-78` |
| `buildContentFileIndexMap` | `statemanagerimp.cpp:80-99` |
| `StateManager` ctor | `statemanagerimp.cpp:101-108` |
| `requestQuit` / `hasQuitRequest` | `statemanagerimp.cpp:110-118` |
| `askLoadRecent` | `statemanagerimp.cpp:120-157` |
| `getState` | `statemanagerimp.cpp:159-162` |
| `newGame` | `statemanagerimp.cpp:164-197` |
| `endGame` / `resumeGame` | `statemanagerimp.cpp:199-209` |
| `saveGame` | `statemanagerimp.cpp:211-369` |
| `quickSave` | `statemanagerimp.cpp:371-397` |
| `loadGame(path)` | `statemanagerimp.cpp:399-415` |
| `SaveFormatVersionError`/`TooOld`/`TooNew` ctors | `statemanagerimp.cpp:417-449` |
| `loadGame(character, path)` (REC dispatch :487-598) | `statemanagerimp.cpp:451-689` |
| `printSavegameFormatError` | `statemanagerimp.cpp:691-704` |
| `quickLoad` | `statemanagerimp.cpp:706-715` |
| `deleteGame` | `statemanagerimp.cpp:717-728` |
| `getCurrentCharacter` | `statemanagerimp.cpp:730-733` |
| `characterBegin` / `characterEnd` | `statemanagerimp.cpp:735-743` |
| `update` (timePlayed + deferred requests) | `statemanagerimp.cpp:745-789` |
| `confirmLoading` | `statemanagerimp.cpp:791-852` |
| `writeScreenshot` | `statemanagerimp.cpp:854-879` |
| `requestNewGame` / `requestLoad` (inline) | `statemanagerimp.hpp:45-49` |

Interface: `apps/openmw/mwbase/statemanager.hpp:20-89` (`State` enum :20-25,
`saveGame` :61-64, `quickSave` :74-76, `quickLoad` :78-80).
Saves root construction: `apps/openmw/engine.cpp:725`
(`getUserDataPath() / "saves"` passed with content files).

### 1C. `character.cpp` (209), `charactermanager.cpp` (120), `quicksavemanager.cpp` (38)

`character.cpp`: `operator<(Slot)` :16-19; `operator<(Character)` :21-30;
`getFirstGameFile` :32-40; `addSlot(path,game)` :42-62; `addSlot(profile)`
:64-96; `Character` ctor :98-122; `cleanup` :124-137; `createSlot` :139-144;
`deleteSlot` :146-159; `updateSlot` :161-180; `begin`/`end` :182-190;
`getSignature` :192-204; `getPath` :206-209.
`charactermanager.cpp`: ctor :10-33; `getCurrentCharacter` :35-38;
`deleteSlot` :40-55; `createCharacter` :57-85; `findCharacter` :87-98;
`setCurrentCharacter` :100-110; `begin`/`end` :112-120.
`quicksavemanager.cpp`: ctor :3-9; `visitSave` :11-19; `isOldestSave` :21-26;
`shouldCreateNewSlot` :28-31; `getNextQuickSaveSlot` :33-38.
Structs: `Slot{path, profile, timestamp}` `character.hpp:11-16`;
reverse-iterator typedef `character.hpp:23`.

### 1D. Save format record

`components/esm3/savedgame.hpp:17-45` (`SavedGame` fields);
`components/esm3/savedgame.cpp`: `decompose` helper :11-15, `load` :17-44,
`save` :46-71, `getMissingContentFiles` :73-88.
Versions: `components/esm3/formatversion.hpp:24,31,34-37`
(`MaxSavedGameCellNameAsRefId=24`, `MaxActorId=34`, `CurrentSaveGameFormatVersion=37`,
`MinSupportedSaveGameFormatVersion=5`).

### 1E. Autosave / quicksave call sites

- Rest/wait autosave: `apps/openmw/mwgui/waitdialog.cpp:191-192` inside
  `WaitDialog::startWaiting` (`waitdialog.cpp:189-232`): gated on
  `Settings::saves().mAutosave`, calls `quickSave("Autosave")` before the fade.
- Dead declaration: `WaitDialog::autosave()` declared at
  `apps/openmw/mwgui/waitdialog.hpp:43`; no definition exists anywhere under
  `apps/openmw/` (verified by search). The real autosave is the inline call above.
- F5 quicksave: dispatch `apps/openmw/mwinput/actionmanager.cpp:127-128`,
  body `actionmanager.cpp:211-215` (modal-guarded `quickSave()`); F5 default
  binding `apps/openmw/mwinput/bindingsmanager.cpp:291`.
- Quickload: `actionmanager.cpp:130-131` dispatch, `:205-209` body.
- Cell-change autosave: **absent**. No `quickSave`/`saveGame` call exists under
  `apps/openmw/mwworld/` at this pin (verified by search); cell changes never save.

### 1F. Settings store core — `components/settings/`

`settings.cpp` (558 lines): `parseNumberFromSetting<T>` :28-42 (+ float/double
fallback specializations :46-83); `serialize<T>` :84-90;
`toString(LightingMethod)` :92-103; `toInt(HrtfMode)` :105-119;
`Manager::clear` :127-134; `Manager::load` :136-193; `saveUser` :195-199;
`getString` :201-214; `getStringArray` :216-230; typed getters
`getFloat` :232-235, `getDouble` :237-240, `getInt` :242-245,
`getUInt64` :247-250, `getSize` :252-255, `getUnsigned` :257-260,
`getUnsignedLong` :262-265, `getUnsignedLongLong` :267-270; `getBool` :272-276;
`getVector2` :278-297; `getVector3` :299-319; `setString` :321-335;
`setStringArray` :337-354; typed setters `setInt` :356-361, `setUInt64`
:363-368, `setFloat` :370-375, `setDouble` :377-382, `setBool` :384-387,
`setVector2` :389-394, `setVector3` :396-401; `getPendingChanges` :403-414
(both overloads); `resetPendingChanges` :416-427 (both); 16 `Manager::set`
overloads :429-512; `recordInit` :514-517; `parseGyroscopeAxis` :519-535;
`parseNavMeshRenderMode` :537-545; `parseLightingMethod` :547-557.
Header: `settings.hpp:36-132` (statics, load/save/pending API), typed
`get<T>`/`getOrDefault<T>` :80-87, enum `getImpl` specializations :234-273.
`parser.cpp` (360): `loadSettingsFile` :14-84; `saveSettingsFile` :86-344;
`skipWhiteSpace` :346-353; `fail` :355-360. Header `parser.hpp:1-32`.
`settingvalue.hpp` (462): 22 `getSettingValueType<T>` specializations :54-184;
type names :186-236; `Index::insert` :292-297, `insertOrAssign` :299-302;
`BaseSettingValue` ctor/move :308-325; `SettingValue` ctors :331-354,
`set` :366-372, `reset` :374, `sanitize` :406-424; `Index::find` :427-438,
`get` :440-447. `values.hpp:37-66` (`Values` struct, 25 category members),
accessors `camera()`…`postProcessing()` :97-220, `find`/`get` :222-232;
`values.cpp`: `initDefaults` :11-17, `init` :19-24, `clear` :26-31.
`sanitizerimpl.cpp`: kind structs `Max` :19-30, `MaxStrict` :32-45 (+`Vec3f`
:47-64), `Clamp` :66-79, `ClampStrictMax` :88-101, `Enum` :103-123,
`EqualOrMax` :125-143; 14 factories :146-209. Declarations
`sanitizerimpl.hpp:16-40`.

Categories/entries (`components/settings/categories/*.hpp`, `SettingValue<`
count per file): camera 7, cells 14, fog 12, game 41, general 10,
groundcover 6, gui 22, hud 1, input 14, lua 8, map 7, models 24,
navigator 36, physics 2, postprocessing 4, saves 3, shaders 24, shadows 20,
sound 12, stereo 6, stereoview 24, terrain 14, video 11, water 9,
windows 152 — **489 entries total** across 25 categories. Defaults for all of
them live in `files/settings-default.cfg` (483 `name = value` lines; the
remainder are covered by ctor default-value overloads / comments).

### 1G. Settings window — `apps/openmw/mwgui/settingswindow.cpp` (1141) + `.hpp` (132)

Anonymous helpers: `textureFilteringToStr` :46-63; `lightingMethodToStr`
:65-80; `sortResolutions` :82-87; `getSettingType` :92-95; `getSettingName`
:97-100; `getSettingCategory` :102-105; `getSettingValueType` :107-110;
`getSettingMinMax` :112-122 (defaults min 0 / max 1); `updateMaxLightsComboBox`
:124-135; `updateSliderLabel` :137-147.
Methods: `configureWidgets` :152-223; `onFrame` :225-233; `getSliderLabel`
:235-245; ctor :247-464; `onTabChanged` :466-469; `onOkButtonClicked`
:471-474; `onResolutionSelected` :476-487; `onResolutionAccept` :489-499;
`onResolutionCancel` :501-504; `highlightCurrentResolution` :506-522;
`onRefractionButtonClicked` :524-530; `onWaterTextureSizeChanged` :532-543;
`onWaterReflectionDetailChanged` :545-549; `onWaterRainRippleDetailChanged`
:551-555; `onLightingMethodButtonChanged` :557-570; `onLanguageChanged`
:572-593 (wrappers `settingswindow.hpp:96-97`);
`onGmstOverridesL10nChanged` :595-599; `onVSyncModeChanged` :601-608;
`onWindowModeChanged` :610-634; `onMaxLightsChanged` :636-641;
`onLightsResetButtonClicked` :643-670; `onButtonToggled` :672-694;
`onTextureFilteringChanged` :696-717; `onResChange` :719-723;
`onSliderChangePosition` :725-771; `apply` :773-782;
`onKeyboardSwitchClicked` :784-793; `onControllerSwitchClicked` :795-804;
`updateControlsBox` :806-847; `updateLightSettings` :849-870;
`updateWindowModeSettings` :872-926; `updateVSyncModeSettings` :928-931;
`layoutControlsBox` :933-951; `renderScriptSettings` :953-1000;
`onScriptFilterChange` :1002-1005; `onScriptListSelection` :1007-1016;
`onRebindAction` :1018-1028; `onInputTabMouseWheel` :1030-1037;
`onResetDefaultBindings` :1039-1046; `onResetDefaultBindingsAccept`
:1048-1055; `onOpen` :1057-1067; `onClose` :1069-1075; `onWindowResize`
:1077-1080; `computeMinimumWindowSize` :1082-1106; `resetScrollbars`
:1108-1112; `onControllerButtonEvent` :1114-1139.
Layout bindings (widget → setting, min/max, value type) are data in
`files/data/mygui/openmw_settings_window.layout`: Preferences tab
`menu transparency`/`tooltip delay` Float 0..1 (defaults), `difficulty`
Integer −100..100, `actors processing range` Integer 3584..7168, CheckButtons
`Saves/autosave`, `Game/best attack`, `GUI/subtitles`, `HUD/crosshair`
(:16-140); Audio tab 5 Float volumes 0..1 default range (:150-198); Controls
tab CheckButtons `invert x/y axis`, `enable controller`, slider
`camera sensitivity` Float 0.2..5.0 (:224-265); Video tab combos + CheckButtons
`window border`, `Post Processing/enabled`, sliders `field of view` 30..110,
`gamma` 0.1..3.0 (:301-365), DetailLevel `anisotropy` (no value-type/min/max →
raw-int branch), `viewing distance` Float 2500..7168 and Cell 2500..81920
(:394-427), Water CheckButtons + 3 combos (:448-558), Lights tab
`max lights` Integer (hidden scrollbar; combo 8..64 step 8), CheckButtons
`force per pixel lighting`/`classic falloff`/`clamp lighting`/
`match sunlight to sun`, sliders `maximum light distance` 0..8192,
`light fade start` 0..1, `light bounds multiplier` 0..5,
`minimum interior brightness` (no min/max → 0..1) (:587-766), Scripts tab
(:785-825), Language tab combos + `gmst overrides l10n` CheckButton (:826-857).

### 1H. Window-rect factories — `apps/openmw/mwgui/settings.cpp` (311)

16 factories, each binding regular + maximized rects (x/y/w/h) + `isMaximized`
from the `Windows` category: Alchemy :7-24, Barter :26-43, Companion :45-62,
Console :64-81, Container :83-100, Debug :102-119, Dialogue :121-138,
Inventory :140-157, InventoryBarter :159-176, InventoryCompanion :178-195,
InventoryContainer :197-214, Map :216-233, Postprocessor :235-252,
Settings :254-271, Spells :273-290, Stats :292-309. Structs at
`apps/openmw/mwgui/settings.hpp:8-21`.

## 2. Status table (strict: PORTED requires matching behavior incl. side effects)

Java locations shorthand: `SaveGameScreen` =
`core/src/main/java/io/github/jvmmw/ui/SaveGameScreen.java`;
`SettingsScreen` = `.../ui/SettingsScreen.java`;
`DebugVars` = `.../debug/DebugVars.java`;
`JvmMwApp` = `.../JvmMwApp.java`. Grouped rows state their grouping; §1 lists
every function individually.

### 2A. SaveGameDialog → `SaveGameScreen` (24 rows, 25 functions)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| ctor | `mwgui/savegamedialog.cpp:40-72` | `SaveGameScreen:61-149` | PARTIAL — list/detail/name/delete built; no character combo, no screenshot widget, no controller-button map, no delete-key-focus guard |
| `onSlotActivated` | `savegamedialog.cpp:74-78` | — | PARTIAL — no double-click/Enter activation; Load button is the only accept path (`SaveGameScreen:86-94`) |
| `onSlotMouseClick` (shift = delete) | `savegamedialog.cpp:80-86` | — | MISSING — no shift-click delete |
| `confirmDeleteSave` | `savegamedialog.cpp:88-96` | `SaveGameScreen:96-118` | PARTIAL — embedded `ConfirmationScreen` confirm exists, but only via Delete button and with hardcoded English text |
| `onDeleteSlotConfirmed` | `savegamedialog.cpp:98-119` | `SaveGameScreen:99-104` | PARTIAL — calls `Provider.delete` + refresh; missing last-slot character collapse and focus restore (:105-118 upstream) |
| `onDeleteSlotCancel` | `savegamedialog.cpp:121-124` | `SaveGameScreen:107-108` | MISSING — cancel is a no-op; upstream restores key focus to the list |
| `onSaveNameChanged` | `savegamedialog.cpp:126-131` | `nameField` :68 (no listener) | PARTIAL — typing does not deselect the slot; every `refresh()` overwrites the field from the selected slot (:193) |
| `onEditSelectAccept` | `savegamedialog.cpp:133-139` | — | MISSING — Enter in the name field does not accept |
| `onClose` | `savegamedialog.cpp:141-146` | — | MISSING — no deselect-on-close |
| `onOpen` | `savegamedialog.cpp:148-257` | `SaveGameScreen.show` :161-165 | PARTIAL — show+refresh only; missing controller-mode default name (:153-174), focus choice (:175-178), character combo fill with signature titles (:204-254), `Saves.character` preselect (:237-239) |
| `setLoadOrSave` | `savegamedialog.cpp:259-275` | — | MISSING — no load/save mode; Save and Load buttons always both shown (:75-94) |
| `onCancelButtonClicked` | `savegamedialog.cpp:277-280` | Close button :119-127 | PARTIAL — reports `onCloseRequest`; hiding/popping is integrator work, not in screen |
| `onDeleteButtonClicked` | `savegamedialog.cpp:282-286` | `SaveGameScreen:110-118` | PARTIAL — selected-slot guard matches; confirm path differs (see above) |
| `onConfirmationGiven/Cancel` | `savegamedialog.cpp:288-296` | — | MISSING — no overwrite/load confirmation wiring at all |
| `accept` | `savegamedialog.cpp:298-348` | Save/Load buttons :76-94 | PARTIAL — direct provider/listener calls; missing overwrite-confirm (:303-312), empty-name error (:313-317), load-confirm while running (:324-333), hide + `GM_MainMenu` removal before save/load (:336-347) |
| `onKeyButtonPressed` (Delete key) | `savegamedialog.cpp:350-354` | — | MISSING — no Delete-key delete |
| `onOkButtonClicked` | `savegamedialog.cpp:356-359` | Save/Load buttons | PARTIAL — delegates to `accept` upstream; Java buttons skip all `accept` gates |
| `onCharacterSelected` | `savegamedialog.cpp:361-368` | — | MISSING — no character picker (flat slot list instead) |
| `onCharacterAccept` | `savegamedialog.cpp:370-374` | — | MISSING — follows the missing combo |
| `fillSaveList` | `savegamedialog.cpp:376-393` | `refresh` :167-194 | PARTIAL — rebuilds rows; upstream auto-selects slot 0 when loading (:386-392), Java keeps a stale index and starts at −1 |
| `formatTimeplayed` | `savegamedialog.cpp:395-414` | — (`Slot.timePlayedText` is caller-formatted :28) | MISSING — no duration formatter (0 → `DurationSecond{0}` edge included) |
| `onSlotSelected` | `savegamedialog.cpp:416-528` | `detailText` :197-202 | PARTIAL — one-line detail vs upstream conditional lines (name only if ≠ signature :450-451, day>0 :455, health>0 :458, timePlayed>0 :474), separate cell caption (:481), file-timestamp line (:479), name fill only when saving (:430-431), missing-slot throw (:441-442), screenshot decode (:484-528) all absent; Java invents `healthPercent` (:200) for upstream `int(cur)/int(max)` (:459-460) |
| `getControllerButtons` | `savegamedialog.cpp:530-534` | — | SKIPPED — no controller-menus surface in Java (`GUI/controller menus` absent, §3) |
| `onControllerButtonEvent` | `savegamedialog.cpp:536-579` | — | SKIPPED — same surface absent |

A-count: PARTIAL 12 / MISSING 10 / SKIPPED 2.

### 2B. StateManager → (no Java counterpart)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `cleanup` | `mwstate/statemanagerimp.cpp:53-78` | — | MISSING — no clear-everything surface (sound/dialogue/journal/scripts/world/input/mechanics + character/timePlayed/lastSavegame reset); `JvmMwApp` has no reset-to-NoGame path |
| `buildContentFileIndexMap` | `statemanagerimp.cpp:80-99` | — | SKIPPED — Java loads one fixed ESM set at boot; no per-save content-file index remapping surface |
| ctor | `statemanagerimp.cpp:101-108` | — | MISSING — no manager holding saves root + content files + `mTimePlayed`/`mLastSavegame` |
| `requestQuit`/`hasQuitRequest` | `statemanagerimp.cpp:110-118` | — | SKIPPED — OS window close owns exit in the libGDX launcher (`lwjgl3/.../Lwjgl3Launcher.java:31-42`); no deferred-quit flag needed first slice |
| `askLoadRecent` | `statemanagerimp.cpp:120-157` | `Listener.onLoad` shell only | MISSING — no last-save Yes/No prompt at boot (`MainMenuScreen` is unwired) |
| `getState` | `statemanagerimp.cpp:159-162` | — | MISSING — no NoGame/Ended/Running state surface |
| `newGame` | `statemanagerimp.cpp:164-197` | — | SKIPPED — chargen lifecycle, owned by the chargen/boot area, not persistence |
| `endGame`/`resumeGame` | `statemanagerimp.cpp:199-209` | — | SKIPPED — death/end lifecycle pair; no Java surface |
| `saveGame` | `statemanagerimp.cpp:211-369` | `Provider.save` stub point :36 | MISSING — no profile build (:232-260), screenshot (:260), slot create/update (:262-265), record-count estimate (:289-298), memory-buffer-then-file write (:272-340), failure cleanup (:351-368), `Saves.character` + `mLastSavegame` stamps (:342-343) |
| `quickSave` | `statemanagerimp.cpp:371-397` | — | MISSING — no Running/charGen/isSavingAllowed gate (:373-380), no `QuickSaveManager` recycling (:382-396) |
| `loadGame(path)` | `statemanagerimp.cpp:399-415` | — | MISSING — no path→character resolution |
| format-error structs (3 ctors) | `statemanagerimp.cpp:417-449` | — | MISSING — no save-format-version errors |
| `loadGame(character,path)` | `statemanagerimp.cpp:451-689` | `Listener.onLoad` :43 | MISSING — cleanup-first (:455), version gate (:462-466), content mapping (:468-474), REC dispatch (:487-598), missing-content confirm (:498-505), progress (:592-597), post-load setup/cell restore (:607-661) all absent |
| `printSavegameFormatError` | `statemanagerimp.cpp:691-704` | — | MISSING — no load-failure → cleanup + main-menu + message path |
| `quickLoad` | `statemanagerimp.cpp:706-715` | — | MISSING — no newest-slot deferred load |
| `deleteGame` | `statemanagerimp.cpp:717-728` | `Provider.delete` :38 | MISSING — no lastSavegame fixup (:721-727) or character removal |
| `getCurrentCharacter` | `statemanagerimp.cpp:730-733` | — | MISSING — no current-character concept |
| `characterBegin/End` | `statemanagerimp.cpp:735-743` | — | MISSING — no character iteration |
| `update` | `statemanagerimp.cpp:745-789` | — | MISSING — no `mTimePlayed += duration` (:747) and no deferred ask-recent/new/load processing (:750-788) |
| `confirmLoading` | `statemanagerimp.cpp:791-852` | — | SKIPPED — missing-plugin confirm (12-cap, Copy button at :804,842-845); Java has no content-selection surface to be missing files from |
| `writeScreenshot` | `statemanagerimp.cpp:854-879` | capture precedent `JvmMwApp:4614-4615` | MISSING — Java dumps full-frame PNG to `build/` for tests; no 518×266 JPEG into the profile (:856-878) |
| `requestNewGame`/`requestLoad` | `statemanagerimp.hpp:45-49` | — | MISSING — no deferred-request pattern (load executes next `update`) |

B-count: MISSING 17 / SKIPPED 5 (22 rows).

### 2C. Character / CharacterManager / QuickSaveManager (25 rows, all MISSING)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `operator<(Slot)` | `mwstate/character.cpp:16-19` | — | MISSING — no timestamp-ordered slot list |
| `operator<(Character)` | `character.cpp:21-30` | — | MISSING — no character ordering (empty-last, then newest slot) |
| `getFirstGameFile` | `character.cpp:32-40` | — | MISSING — no first `.esm`/`.omwgame` (case-insensitive) picker |
| `addSlot(path,game)` | `character.cpp:42-62` | — | MISSING — no header-only `REC_SAVE` scan; invalid and wrong-game files ignored upstream (:51-59) |
| `addSlot(profile)` | `character.cpp:64-96` | — | MISSING — no sanitized filename (alnum kept, else `_`, multibyte → `_` :75-79), unique `" - N"` suffix (:85-90), `.omwsave` extension (:81-82) |
| `Character` ctor | `character.cpp:98-122` | — | MISSING — no per-character directory scan + sort |
| `Character::cleanup` | `character.cpp:124-137` | — | MISSING — no empty-directory removal with re-check (:131-134) |
| `createSlot` | `character.cpp:139-144` | — | MISSING |
| `deleteSlot` | `character.cpp:146-159` | — | MISSING — no bounds-throw + file-remove + erase |
| `updateSlot` | `character.cpp:161-180` | — | MISSING — no move-to-back on overwrite (:175-179) |
| `begin`/`end` (reverse) | `character.cpp:182-190` | — | MISSING — newest-first iteration absent |
| `getSignature` | `character.cpp:192-204` | — | MISSING — no max-by-(level,timestamp) signature; `Slot` record has per-slot level only |
| `getPath` | `character.cpp:206-209` | — | MISSING — no character directory path concept |
| `CharacterManager` ctor | `mwstate/charactermanager.cpp:10-33` | — | MISSING — no saves-root subdir scan, empty characters skipped (:27-28), sorted (:31) |
| `getCurrentCharacter` | `charactermanager.cpp:35-38` | — | MISSING |
| `deleteSlot` (manager) | `charactermanager.cpp:40-55` | — | MISSING — no last-slot character collapse + current clear (:46-54) |
| `createCharacter` | `charactermanager.cpp:57-85` | — | MISSING — no sanitized unique character dir name |
| `findCharacter` | `charactermanager.cpp:87-98` | — | MISSING — no identity lookup / `invalid character` throw |
| `setCurrentCharacter` | `charactermanager.cpp:100-110` | — | MISSING |
| `begin`/`end` | `charactermanager.cpp:112-120` | — | MISSING |
| `QuickSaveManager` ctor | `mwstate/quicksavemanager.cpp:3-9` | — | MISSING — no visited-count/oldest tracker |
| `visitSave` | `quicksavemanager.cpp:11-19` | — | MISSING — description-match counting absent |
| `isOldestSave` | `quicksavemanager.cpp:21-26` | — | MISSING — `<=` timestamp compare absent |
| `shouldCreateNewSlot` | `quicksavemanager.cpp:28-31` | — | MISSING — `visited < maxSaves` absent |
| `getNextQuickSaveSlot` | `quicksavemanager.cpp:33-38` | — | MISSING |

C-count: MISSING 25.

### 2D. `SavedGame` record + versions (5 rows, all MISSING)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `decompose` (EpochTimeStamp split) | `components/esm3/savedgame.cpp:11-15` | — | MISSING — Java has no epoch/game-clock type at all (§4) |
| `SavedGame::load` | `savedgame.cpp:17-44` | — | MISSING — subrecords `PLNA PLLE PLCL PLCN PLCE TSTM TIME DESC DEPE* SCRN CDAY CHLT MHLT` unread; version ≤24 `PLCE`-as-RefId branch (:25-28) absent |
| `SavedGame::save` | `savedgame.cpp:46-71` | — | MISSING — incl. `PLCL`-iff-classId-else-`PLCN` branch (:51-54) |
| `getMissingContentFiles` | `savedgame.cpp:73-88` | — | MISSING — case-insensitive dependency check absent |
| format-version constants | `components/esm3/formatversion.hpp:24,31,34-37` | — | MISSING — no Java save-version constants (Current 37 / Min 5 / cell-name-as-RefId ≤24 / actor-id ≤34) |

### 2E. Autosave / quicksave call sites (4 rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `WaitDialog::startWaiting` autosave | `mwgui/waitdialog.cpp:191-192` | `ui/WaitDialogScreen.java:26-38,71-86` | MISSING — screen reports `onWait(hours)` after starting its ticker; no `Saves.autosave` read, no `quickSave("Autosave")` hook (integrator owns it per stage3 §5, unbuilt) |
| `WaitDialog::autosave()` declaration | `mwgui/waitdialog.hpp:43` | — | SKIPPED — dead declaration, no definition at this pin; do not port the name, port the inline call |
| cell-change autosave | — (absent upstream) | — | SKIPPED — does not exist at f4bec41 (no caller under `mwworld/`); inventing one would be a deviation |
| `ActionManager::quickSave` (F5) | `mwinput/actionmanager.cpp:211-215` (+:127-128) | `JvmMwApp:748` (F5 = pathgrid toggle) | MISSING — and key-conflicting: Java F5 already toggles the pathgrid (`JvmMwApp:131`), upstream F5 is quicksave (`bindingsmanager.cpp:291`) |

E-count: MISSING 2 / SKIPPED 2.

### 2F. Settings `Manager` — `components/settings/settings.cpp` (20 grouped rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `parseNumberFromSetting<T>` (+float/double fallback) | `settings/settings.cpp:28-83` | `DebugVars.f` :387-397 | MISSING — upstream throws `system_error` on bad numbers (:34-39); Java silently falls back to the default. Different contract, no store behind it |
| `serialize<T>` + `setString` map core | `settings.cpp:84-90,321-335` | — | MISSING — no string-map backing store; `DebugVars` fields are direct statics. No-op-if-unchanged (:326-328) and changed-marking (:334) have no analog |
| `toString(LightingMethod)` / `parseLightingMethod` | `settings.cpp:92-103,547-557` | — | SKIPPED — no lighting-method setting surface in Java; parse fallback is "shaders compatibility" + warning (:554-556) |
| `toInt(HrtfMode)` / `getImpl<HrtfMode>` | `settings.cpp:105-119`; `settings.hpp:239-248` | — | SKIPPED — no HRTF backend setting in Java audio |
| `Manager::clear` | `settings.cpp:127-134` | — | MISSING — no clearable maps / static values |
| `Manager::load` (layering) | `settings.cpp:136-193` | `DebugVars.value` :399-417 | MISSING — upstream: base64 `defaults.bin`, earlier dirs' `settings.cfg` as extra defaults, last dir as user file, uninitialized-default check throws (:188-190). Java precedence is env > sysprop > `local.properties` at class-init only; no defaults layer, no completeness check |
| `saveUser` | `settings.cpp:195-199` | — | MISSING — runtime writes never persist; `DebugVars` writers mutate statics only |
| `getString` (user→default→throw) | `settings.cpp:201-214` | — | MISSING — no layered lookup |
| `getStringArray` | `settings.cpp:216-230` | — | MISSING — comma-split+trim, empty→empty |
| typed getters (8: int/float/double/uint64/size/unsigned/long/ulonglong) | `settings.cpp:232-270` | — | MISSING — no typed store reads |
| `getBool` | `settings.cpp:272-276` | `DebugVars.b` :378-385 | PARTIAL — upstream is exactly `ciEqual(value,"true")`; Java also accepts `1`/`yes`/`on`, and reads process env/props instead of a store |
| `getVector2`/`getVector3` | `settings.cpp:278-319` | — | MISSING — whitespace-split numeric parse with throw |
| `setStringArray` | `settings.cpp:337-354` | — | MISSING — trimmed comma-join |
| typed setters (7: setInt/UInt64/Float/Double/Bool/Vector2/Vector3) | `settings.cpp:356-401` | `DebugVars` writers :208-332 | MISSING — writers exist for ~14 named knobs only, each hand-clamped; no generic typed setters, no changed-tracking |
| `Manager::set` overloads (16, incl. Colour/enums) | `settings.cpp:429-512` | — | MISSING — no overload surface; enum int mappings (`WindowMode`/`VSyncMode` out-of-range→default, `settings.hpp:250-266`) absent |
| `getPendingChanges` (both) | `settings.cpp:403-414` | — | MISSING — no pending-changes set; `SettingsScreen` applies per-widget immediately |
| `resetPendingChanges` (both) | `settings.cpp:416-427` | — | MISSING — no consumer/reset cycle (upstream `apply()` consumes then resets, §2I) |
| `recordInit` | `settings.cpp:514-517` | — | MISSING — no initialized-tracking set |
| `parseGyroscopeAxis` | `settings.cpp:519-535` | — | SKIPPED — no gyroscope input in Java |
| `parseNavMeshRenderMode` | `settings.cpp:537-545` | — | SKIPPED — no navmesh render-mode setting surface |

F-count: PARTIAL 1 / MISSING 15 / SKIPPED 4.

### 2G. Settings file parser — `components/settings/parser.cpp` (4 rows, all MISSING)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `loadSettingsFile` | `settings/parser.cpp:14-84` | `DebugVars.localProperties` :419-437 | MISSING — `java.util.Properties` cannot read `[Category]` headers, fails nothing on duplicates (upstream fails :81-82), and has no base64 `defaults.bin` mode (:23-33), line-numbered errors, or override-existing mode (:79-82) |
| `saveSettingsFile` | `parser.cpp:86-344` | — | MISSING — comment/order/blank-preserving rewrite, missing-key append at category end (:172-188,274-284), new-category append (:314-333), write-only-if-changed (:336-343), new-file header comment (:288-308) — no writer exists |
| `skipWhiteSpace` | `parser.cpp:346-353` | — | MISSING — helper of the two above; no standalone counterpart |
| `fail` | `parser.cpp:355-360` | — | MISSING — no line-numbered parse errors |

### 2H. Typed values, index, sanitizers (11 grouped rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| `SettingValue` ctors (read+sanitize; default-value variant) | `settings/settingvalue.hpp:331-346` | — | MISSING — no typed wrapper reading through a store at construction |
| `SettingValue::set` / `reset` | `settingvalue.hpp:366-374` | `DebugVars` writers :208-332 | PARTIAL — mutable knobs can be set via engine-console writers, but the plain `float` knobs (`wanderSpeed`, `wanderTurn`, … `DebugVars:25-45,136`) are `final` and unsettable at all; no equal-value no-op, no store write-through, no `reset()` |
| `sanitize` (warn-on-change, throw-wrap) | `settingvalue.hpp:406-424` | writer clamps :208-327 | PARTIAL — Java clamps silently (e.g. view distance 4096..163840 :212, mercantile 0..100 :223) and ignores unparseable input; upstream logs the old→new value (:413-416) and wraps sanitizer exceptions as `runtime_error` (:419-422) |
| `Index::insert`/`insertOrAssign` (+duplicate throw) | `settingvalue.hpp:292-302` | `DebugVars.registerEngine` :168-206 | MISSING — hand-written registration list, no duplicate-definition check |
| `Index::find`/`get` (type-check) | `settingvalue.hpp:427-447` | — | MISSING — no type-mismatch `invalid_argument` surface |
| `BaseSettingValue` ctor/move + `WithIndex` | `settingvalue.hpp:308-325,449-459` | — | MISSING — compile-time self-registration pattern absent (first slice: explicit table, §5) |
| `SettingValueType` enum + type names/descriptions (22 types) | `settingvalue.hpp:25-254` | `SettingEntry` float-only :30 | MISSING — Java provider contract carries only `float` (+toggle flag); string/int/enum/vector entry kinds unrepresentable |
| `StaticValues::initDefaults/init/clear` | `settings/values.cpp:11-31` | — | MISSING — no two-phase defaults→values construction; double-init `logic_error` (:13-14) absent |
| `Values` struct (25 categories) + accessors + `find`/`get` | `settings/values.hpp:37-66,97-232` | — | MISSING — no category registry; §3 enumerates all 489 entries |
| sanitizer kinds `apply` (Max/MaxStrict/Clamp/ClampStrictMax/Enum/EqualOrMax) | `settings/sanitizerimpl.cpp:19-143` | scattered writer clamps | PARTIAL — Max and Clamp appear ad hoc (`rangedSpeedMult` floor :260, volume clamps :311,323); MaxStrict (`nextafter` :40), ClampStrictMax (:96), Enum-throw (:115-121), EqualOrMax (:139-142) absent |
| sanitizer factories (14 `make*`) | `sanitizerimpl.cpp:146-209` | — | MISSING — no factory surface; bounds would be table data in slice 1 |

H-count: PARTIAL 3 / MISSING 8.

### 2I. SettingsWindow → `SettingsScreen` (26 grouped rows)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| widget user-string getters (`getSettingType/Name/Category/ValueType`) | `mwgui/settingswindow.cpp:92-110` | — | MISSING — Java entries are provider-built records; no widget→setting binding mechanism |
| `getSettingMinMax` (default 0..1) | `settingswindow.cpp:112-122` | `SettingEntry` min/max :30 | PARTIAL — bounds carried per entry, but toggle convention `min==max==1` (:29) replaces the missing-minmax default; no parse of absent bounds |
| `configureWidgets` (recursive init) | `settingswindow.cpp:152-223` | `SettingsScreen.rebuild` :121-167 | PARTIAL — rebuilds toggle/slider rows per tab; missing recursive widget walk, Float/Integer/Cell label formatting (:175-205), init-vs-refresh listener distinction, hidden `max lights` scrollbar handling |
| `updateSliderLabel`/`getSliderLabel` | `settingswindow.cpp:137-147,235-245` | — | MISSING — sliders show no live value label |
| `onSliderChangePosition` | `settingswindow.cpp:725-771` | slider listener :149-162 | PARTIAL — applies on change like upstream, but Java `Slider` already spans min..max so the normalized remap (:734-738), Integer truncation (:754), Cell scaling (:742-744) and 10000-step quantization are absent; upstream also calls `apply()` fan-out (:769) |
| `onButtonToggled` | `settingswindow.cpp:672-694` | toggle buttons :140-148 | PARTIAL — flips 0/1 and applies; caption is hardcoded `On`/`Off` vs localized `Interface:On/Off` (:674-686), no `CheckButton`-type guard (:688) |
| `apply` (pending → 5 managers → reset) | `settingswindow.cpp:773-782` | `Provider.apply` per widget | MISSING — no pending set, no `processChangedSettings` consumers (world/sound/window/input/mechanics); immediate per-widget apply is a substitute with different side-effect timing |
| ctor (wiring + resolutions + languages + script wiring) | `settingswindow.cpp:247-464` | `SettingsScreen` ctor :57-103 | PARTIAL — tabs + OK/Cancel built; missing every combo/list binding, SDL resolution enumeration (:353-371), water/lighting combo init (:376-394), locale enumeration (:408-459), non-Windows gamma hide (:294-306) |
| `onOpen` | `settingswindow.cpp:1057-1067` | `show` :114-119 | PARTIAL — opens on Video tab (upstream opens on Preferences/:8 layout tab 1; Java `Tab.VIDEO` first is a shell invention to disclose) + rebuild; missing highlight/controls/light/windowmode/vsync/scrollbar/script refresh and OK focus |
| `onClose` (save settings + Lua storage + bindings) | `settingswindow.cpp:1069-1075` | `onOk/onCancel` :40-46 | MISSING — nothing persists on close. Deviation to fix or accept: upstream has **no Cancel** (OK just closes, :471-474, and all changes already live-applied + saved); Java invents Cancel with "staged values discarded" (:44) while its sliders already applied live — the comment is false today |
| `onTabChanged` + `resetScrollbars` | `settingswindow.cpp:466-469,1108-1112` | tab buttons :123-135 | PARTIAL — tab switch rebuilds; no scroll-position reset |
| `onOkButtonClicked` | `settingswindow.cpp:471-474` | OK button :70-78 | PARTIAL — reports `onOk`; upstream toggles the window closed itself, Java leaves popping to the integrator |
| resolution group (selected/accept/cancel/highlight) | `settingswindow.cpp:476-522` | — | MISSING — no resolution list; launcher hardcodes 1280×720 (800×600 in ui mode) `Lwjgl3Launcher.java:20-24`; confirm-before-apply (:481-486) absent |
| water group (refraction + 3 detail combos) | `settingswindow.cpp:524-555` | — | MISSING — no water widgets; refraction gating sunlight/wobbly (:528-529,390-392) absent |
| lighting group (method combo, max-lights combo, updates) | `settingswindow.cpp:124-135,557-570,636-641,849-870` (+`lightingMethodToStr` :65-80) | — | MISSING — no lighting-method/max-lights widgets; restart-required message (:564-565) absent |
| `onLightsResetButtonClicked` | `settingswindow.cpp:643-670` | — | MISSING — no grouped reset-to-defaults (10 `reset()` calls :652-661) |
| language group | `settingswindow.cpp:572-599` | — | MISSING — no locale combos, no restart-required messages |
| vsync group | `settingswindow.cpp:601-608,928-931` | — | MISSING — launcher `useVsync(true)` fixed (`Lwjgl3Launcher.java:19`) |
| window-mode group | `settingswindow.cpp:610-634,872-926` | — | MISSING — fixed windowed mode; fullscreen fallback-resolution logic (:893-919) absent |
| texture-filtering group | `settingswindow.cpp:46-63,696-717` | — | MISSING — no filtering combo; the 3 `General` texture strings would be store-only |
| `onResChange` | `settingswindow.cpp:719-723` | `onResize` :192-196 | PARTIAL — centers the window; no resolution re-highlight |
| controls/bindings group (7 funcs) | `settingswindow.cpp:784-847,933-951,1018-1055` | `Tab.CONTROLS` dials only | MISSING — no binding list, rebind capture, keyboard/controller switch, or reset-bindings confirm; Java has no bindings surface to list |
| script-settings group (render/filter/select + `onFrame`) | `settingswindow.cpp:225-233,953-1016` | — | SKIPPED — no Lua script-settings pages exist in Java (Lua UI absent) |
| `computeMinimumWindowSize` | `settingswindow.cpp:1082-1106` | fixed 380×280 pane :98 | MISSING — no tab-bar-driven minimum width |
| `onWindowResize` | `settingswindow.cpp:1077-1080` | — | MISSING — no controls relayout trigger |
| `onControllerButtonEvent` | `settingswindow.cpp:1114-1139` | — | SKIPPED — controller menus absent |

I-count: PARTIAL 9 / MISSING 15 / SKIPPED 2.

### 2J. Window-rect factories (1 grouped row)

| OpenMW function | Lines @ f4bec41 | Java location | Status + reason |
|---|---|---|---|
| 16 `make*WindowSettingValues` factories | `mwgui/settings.cpp:7-309` | `placeWindow` preview-only per screen | SKIPPED — Java windows are not movable/resizable/persisted; batch plan §9 already classifies these SKIPPED. Revisit only if a draggable-window surface lands |

### Totals

PARTIAL 25 (A12+F1+H3+I9) / MISSING 101 (A10+B17+C25+D5+E2+F15+G4+H8+I15) /
SKIPPED 16 (A2+B5+E2+F4+I2+J1) / PORTED 0 — 142 rows.
Java-only inventions with no OpenMW row (not counted): `SaveGameScreen.Slot`
record + `detailText` health-percent format, `SettingsScreen.Tab` 4-tab set
(upstream layout has 7 top tabs: Preferences/Audio/Controls/Video/Scripts/
Language + nested Video sub-tabs), `SettingsScreen` Cancel button.

## 3. GMSTs, constants, ESM fields, settings entries touched

### 3A. GMSTs (only the wait/autosave-adjacent ones; save code itself reads none)

| GMST | Used in OpenMW at | Java presence |
|---|---|---|
| `fSleepRandMod` | `mwgui/waitdialog.cpp:214-216` (interrupt roll vs `rollDice(hours)`) | MISSING in wait flow — no sleep-interrupt roll in Java (`WaitDialogScreen` has no interrupt-at computation); check `EsmFile` GMST map before integrator assumes absence |
| `fSleepRestMod` | `waitdialog.cpp:218-220` (interrupt hour remaining) | MISSING — same flow absent |
| `iLevelUpTotal` | `waitdialog.cpp:286` (level-up trigger on finish) | PARTIAL — hardcoded `SkillRules.LEVEL_UP_TOTAL = 10` (`esm/SkillRules.java:20`), used at `PlayerStats.java:201`, `JvmMwApp.java:2109`; correct only at vanilla value, no GMST read |

No other GMST is read by any file in §1. In particular the save path reads no
GMST: profile fields come from live actor/world/settings state, not defaults.

### 3B. `REC_SAVE` subrecords (`components/esm3/savedgame.cpp:17-71`)

| Subrecord | Type / source upstream | Java presence |
|---|---|---|
| `PLNA` player name | string; NPC record name (`statemanagerimp.cpp:240`) | MISSING — no player-name field in Java (§4) |
| `PLLE` player level | int32; `NpcStats::getLevel` (:241) | PRESENT — `PlayerStats.level` (`actor/PlayerStats.java:62,125-128`) |
| `PLCL` player class id | RefId, only if class is in store (:243-247) | MISSING — no player class id field |
| `PLCN` player class name | string, only for dynamic/custom class (:244-245) | MISSING — same |
| `PLCE` player cell name | string, cell display name not id (:251); ≤v24 RefId (:25-28) | PARTIAL — `EsmFile.LoadedCell.name` + grid (`esm/EsmFile.java:2109-2112`), but no single "cell name" getter for exterior (grid) vs interior (name) |
| `TSTM` in-game time | `EpochTimeStamp{gameHour,day,month,year}` composite (:252) | MISSING — no game clock/epoch type in Java (§4) |
| `TIME` time played | double seconds, `mTimePlayed` accumulated in `update` (:253,747) | MISSING — no session play-time accumulator |
| `DESC` description | user save name (:254) | PRESENT as UI text — `SaveGameScreen.Slot.saveName` (:26) |
| `DEPE` ×N content files | `World::getContentFiles` (:238) | MISSING — Java has no content-file list surface for saves (boot loads fixed ESM set) |
| `SCRN` screenshot | raw JPEG bytes (:260, `writeScreenshot` 518×266) | MISSING — capture precedent writes full-frame PNG to `build/` (`JvmMwApp:4614-4615`) |
| `CDAY` current day-of-month | int32 (:255) | MISSING — no clock (journal stamps exist but are never populated from a clock; `JvmMwApp:2864` uses the 3-arg ctor, stamps stay 0) |
| `CHLT` current health | float, `CreatureStats` health current (:256) | PRESENT — `ActorVitals.health` (`actor/ActorVitals.java:23`) |
| `MHLT` maximum health | float, health modified (:257) | PRESENT — `ActorVitals.maxHealth()` (:70-72) = base+bonus |

TES3 header written around the record (`statemanagerimp.cpp:276-300`):
masters with size 0 (:278-279), `setFormatVersion(37)` (:281), version/type 0,
author/description empty (:284-287), estimated record count (:289-298).
Load-side dispatch (`statemanagerimp.cpp:487-598`) routes 40+ record types to
9 owners (Journal `REC_JOUR/QUES`, Dialogue `REC_DIAS`, World 25 types,
WindowManager `GMAP/KEYS/ASPL/MARK`, Mechanics `DCOU/STLN`, Input `REC_INPU`,
Lua `REC_LUAM`, GlobalScripts `REC_GSCR`, `REC_CAM_` FIRS bool) — Java has
readers/writers for **none** of these; §5's snapshot is a deliberate subset.
Numeric constants touched: screenshot `259*2 × 133*2` (:856); missing-plugin
display limit `12` (:804); quicksave default names `"Quicksave"`/`"Autosave"`
(`statemanagerimp.cpp:371`, `waitdialog.cpp:192`); max-lights combo `8..64`
step 8 (`settingswindow.cpp:126-128,638`); water RTT sizes `512/1024/2048`
(`settingswindow.cpp:376-382,534-540`).

### 3C. Settings entries touched by this area (defaults from `files/settings-default.cfg`)

| Category/entry | Touched at (OpenMW @ f4bec41) | Default | Java presence |
|---|---|---|---|
| `Saves/character` (string) | set `statemanagerimp.cpp:342,604`; read `savegamedialog.cpp:202,237-239`; decl `categories/saves.hpp:21` | `""` | MISSING — no store |
| `Saves/autosave` (bool) | gate `waitdialog.cpp:191`; decl `saves.hpp:22`; layout CheckButton :103-105 | `true` | MISSING — no autosave hook |
| `Saves/max quicksaves` (int ≥1) | `statemanagerimp.cpp:383`; decl `saves.hpp:23` (`makeMaxSanitizerInt(1)`) | `1` | MISSING — no quicksave |
| `GUI/controller menus` (bool) | `savegamedialog.cpp:153,189`; `waitdialog.cpp:84`; decl `categories/gui.hpp:26` | `false` | MISSING — no controller surface |
| `GUI/font size` (int 12..18) | decl `gui.hpp:22`; layoutControlsBox `settingswindow.cpp:935` | `16` | MISSING — journal/char screens expect integrator font size (stage3 §5) |
| `GUI/menu transparency` (float 0..1), `tooltip delay` (float ≥0) | layout sliders :16-41; decl `gui.hpp:23-24` | `0.84`, `0.0` | MISSING |
| `GUI/color topic enable` (bool) + 6 topic colours | decl `gui.hpp:38-44` | `false` + colours | MISSING — `colorTopicsEnabled` consumer noted in stage3 §5, no store source |
| `Game/difficulty` (int clamp −500..500; layout −100..100) | layout :59-65; decl `categories/game.hpp:27` | `0` | MISSING — no difficulty consumer found in `JvmMwApp` |
| `Game/actors processing range` (int 3584..7168) | layout :83-90; decl `game.hpp:30-31` | `7168` | MISSING |
| `Game/best attack` (bool) | layout :113-115; decl `game.hpp:26` | `false` | MISSING in settings sense (combat has its own logic; no setting read) |
| `HUD/crosshair` (bool) | layout :133-135; decl `categories/hud.hpp` (sole entry) | `true` | PARTIAL analog — `DebugVars.hud` gates HUD+crosshair together (`DebugVars.java:89`); no crosshair-only knob |
| `Sound/master/voice/sfx/footsteps/music volume` (float 0..1) | layout :150-198; decl `categories/sound.hpp` | `1.0/0.8/1.0/0.2/0.5` | PARTIAL — only music has a knob, and at a Java-tuned default: `DebugVars.musicVolume` 0.24 (`DebugVars.java:86`, "30% of the old 0.8"); `ambientVolume` 0.12 (:158) has **no** OpenMW counterpart entry |
| `Video/resolution x/y` (int ≥1), `screen` (int ≥0) | `settingswindow.cpp:494-495,888-918`; decl `categories/video.hpp:23-26` | `800×600`, `0` | MISSING — launcher fixed sizes (`Lwjgl3Launcher.java:20-24`) |
| `Video/window mode` (enum 0..2), `vsync mode` (enum 0..2) | `settingswindow.cpp:606,615,632`; decl `video.hpp:25,30` | `2`, `0` | MISSING — fixed windowed + `useVsync(true)` |
| `Video/window border` (bool) | layout :301-303; decl `video.hpp:28` | `true` | MISSING |
| `Video/gamma` (float >0; layout 0.1..3.0) | layout :357-365; decl `video.hpp:33` | `1.0` | MISSING — no gamma consumer |
| `Camera/viewing distance` (float >0; layout 2500..7168 / Cell ..81920) | layout :407-427; decl `categories/camera.hpp` | (cfg value) | PARTIAL — `DebugVars.exteriorViewDistance` default 7168 (`DebugVars.java:62`) but writer clamps 4096..163840 (:212), diverging from both layout ranges |
| `Camera/field of view` (float 1..179; layout 30..110) | layout :335-343; decl `camera.hpp` | (cfg value) | MISSING — no FOV knob in `DebugVars` |
| `Input/invert x axis`, `invert y axis`, `enable controller` (bools); `camera sensitivity` (float >0; layout 0.2..5.0) | layout :224-265; decl `categories/input.hpp` | `false/false/true`, `1.0` | MISSING — no settings read in mouse-look path found |
| `General/anisotropy` (int 0..16; raw-int slider branch) | layout :394-399; decl `categories/general.hpp` | (cfg value) | MISSING |
| `General/texture mag filter/min filter/mipmap` (enum strings) | `settingswindow.cpp:374,702-704`; decl `general.hpp` | (cfg values) | MISSING — renderer filtering not setting-driven |
| `General/preferred locales` (string array), `gmst overrides l10n` (bool) | `settingswindow.cpp:426,582-592,595-599`; decl `general.hpp` | `en`-fallback (:427-428) | MISSING — no locale surface |
| `Water/shader, refraction, sunlight scattering, wobbly shores` (bools) + `rtt size/reflection detail/rain ripple detail` (ints) | `settingswindow.cpp:390-392,541-553`; layout :448-558 | (cfg values) | MISSING |
| `Shaders/*` layout entries (force per pixel lighting, classic falloff, clamp lighting, match sunlight to sun, maximum light distance, light fade start, light bounds multiplier, minimum interior brightness, max lights, lighting method) | layout :587-766; resets :652-661 | (cfg values) | MISSING — shadows exist via `DebugVars.shadows` (bool :65) but that is the `Shadows` category surface, not these entries |
| `Post Processing/enabled` (bool) | layout :311-313; decl `categories/postprocessing.hpp` | (cfg value) | MISSING |
| `Windows/*` (152 entries: per-window x/y/w/h + maximized rect + pin/hidden/maximized) | factories `mwgui/settings.cpp:7-309` | (cfg values) | MISSING — §2J SKIPPED |

Untouched-by-this-area categories (cells, fog, groundcover, lua, map, models,
navigator, physics, shadows, stereo, stereoview, terrain) still need store
entries if the store is ever whole — §5 scopes slice 1 to the rows above and
says so. Whole-store coverage is 489 entries (§1F); slice 1 proposes ~30.

## 4. Java state surface worth persisting (exact fields; missing surfaces named)

All in `core/src/main/java/io/github/jvmmw/JvmMwApp.java` unless noted.
Fields are private to `JvmMwApp`; the integrator needs collect/apply methods
there (§5) — there is no existing snapshot API anywhere.

| State | Java location | Persist as |
|---|---|---|
| Attributes/skills bases | `PlayerStats.attributes[8]`, `skills[27]` public arrays (`actor/PlayerStats.java:55-57`), mirrored into pools | base ×35 |
| Attribute/skill pools | `ActorStats.attributes/skills` via `stats()` (`PlayerStats.java:59,93-95`); `AttributeValue` base/modifier/damage (`actor/AttributeValue.java:10-12`, getters :26-43); `SkillValue.progress` (:9,21-28) | damage+modifier pools and skill progress; without them drains/fortify and skill-use progress silently reset on load |
| Level / progress / counters | `PlayerStats.level` :62 (getter :125-128, **no setter**), `levelProgress` :64 (setter `setLevelProgress` :136-138 exists), `skillIncreasesForAttribute[8]` :66, `skillIncreasesForSpecialization[3]` :68 (getters only :141-150) | all five; needs new restore setters (§5) |
| Vitals | `playerVitals` `JvmMwApp:200`; public currents+bases+bonuses (`actor/ActorVitals.java:23-32`) | current/base/bonus ×3 (no edit needed) |
| Inventory | `playerLoot` `JvmMwApp:199` (one id per unit, order = acquisition; gold is derived by counting `gold_001` :3453-3458) | ordered id list verbatim |
| Worn gear | `wornBySlot` :204 (`Map<Integer,String>`) | slot→id map |
| Pooled item state | `playerItems` :206 (per-record `ItemInstance`, **not** per-unit — batch-plan R2) | EXCLUDE slice 1: restoring pooled condition/charge onto a counted list is lossy; disclosed omission |
| Spells | `knownSpells` :240 (`actor/Spells.java` list+selected :21-23, getters :81-101); `usedPowers` private map :22, **no getter** | list+selected; usedPowers needs a new accessor |
| Quickkeys | `actor/QuickKeys.java` — `SlotSnapshot(type,id)` :51-52, class doc defers save to integrator `snapshot()` :11-13 | optional body section (type+id ×10) if signature confirmed at integration |
| Journal | `journalEntries` :192 + `journalStages` :190; entry fields (`esm/JournalEntry.java:10-20` incl. stamps) | both structures (stages gate future appends, `JvmMwApp:2843-2849`); stamps currently always 0 via 3-arg ctor :2864 |
| Script globals / dispositions | `scriptGlobals` :194, `actorDispositions` :196 | both maps, values as float/int |
| Position + facing | `eye` :306, `yaw`/`pitch` :281-282; TES feet = `(eye.x, −eye.z, eye.y−EYE_HEIGHT)`, `EYE_HEIGHT=96` (`render/BulletWorld.java:52`, conversion only inline at :4632-4634) | feet xyz + yaw/pitch; restore via `placeEye` :1701 (endorse existing door-arrival path :1660-1673) |
| Current cell | `loadedCell` :146; `name/interior/gridX/gridY` (`esm/EsmFile.java:2109-2112`); loaders `loadExterior` :217 / interior-by-name :190ff | interior bool + name + grid; exterior reloads by grid, interior by name |
| Camera mode | `thirdPerson` :253, `camDist` :254 | bool (+dist optional; upstream saves only `FIRS` first-person bool, `statemanagerimp.cpp:555-557,616-617`) |
| Merchant stock/gold | `merchantStock`/`merchantGoldStore` :175-176 | EXCLUDE slice 1 (session-seeded trade state; upstream persists via world records Java lacks) — disclosed omission |
| Talked-to set | `talkedActorIds` :160 | EXCLUDE slice 1 (session dialogue gate; revisit with dialogue persistence) |

**Missing surfaces (exact blockers, integrator must create or await owning area):**

1. **Game clock** — no year/month/day/gameHour/day-of-month state exists
   anywhere in `core` (only `TimeAdvancer` wait-hour counting,
   `actor/TimeAdvancer.java:34,58`). Blocks `TSTM`/`CDAY` and real journal stamps.
2. **Player identity** — no player name/race/class/birthsign/gender fields on
   `JvmMwApp` (grep finds only other actors' `classId`, :3040). Owned by the
   chargen/boot area; blocks `PLNA`/`PLCL`/`PLCN`.
3. **Play-time accumulator** — no `mTimePlayed` analog (upstream
   `statemanagerimp.cpp:747`). Trivial integrator add (sum dt while running).
4. **`PlayerStats` restore API** — no `setLevel`, no setters for the two
   skill-increase arrays, no pool bulk-restore. Bases-only restore is possible
   today via `setAttribute`/`setSkill` (:223-236) but loses damage/progress.
5. **`Spells.usedPowers` accessor** — private, no getter/restore.
6. **Current-character concept** — no character dir/name state; `Saves/character`
   has nothing to store yet. Slice 1 derives it from the snapshot's playerName
   (or `"default"` until identity lands — disclosed placeholder).
7. **Content-file list** — no save-header dependency list surface; boot ESM set
   is loader-internal. Slice 1 records only what boot can report, or omits
   `DEPE` with the missing-content confirm staying SKIPPED (§2B).

## 5. Implementation (new files + integrator tasks; no Java created by this spec)

### 5.1 Design: minimal honest store

Disk layout (app defaults; both roots are constructor `Path` parameters so
tests use temp dirs — precedent: `DebugVars` reads `local.properties` from the
working dir, `DebugVars.java:423`; `JvmMwApp` writes `uitest/`/`build/` the
same way, :3546,4771):

```
<savesRoot>/                          default: Gdx.files.local("saves")
  <CharacterDir>/                     sanitized playerName (character.cpp:75-79:
                                      keep [0-9A-Za-z] ASCII, else '_'; unique " - N")
    <Description>.jvmsave             sanitized description, same rule;
                                      collision suffix " - 1", " - 2", ...
<savesRoot>/../settings.cfg           default: local "settings.cfg" beside local.properties
```

**Deviation, disclosed in the format itself:** files are `.jvmsave`, not
`.omwsave`. A Java v1 file is not an OpenMW v37 `TES3`+`REC_SAVE` stream and
OpenMW must never be handed one (it would ignore it as invalid per
`character.cpp:51-52`, after listing the directory). When/if the nine
record-owner writers exist, a v2 `.omwsave` exporter is a separate spec.

File contract (integrator-finalized layout, these properties are mandatory):
binary, length-prefixed UTF-8 strings (no 64K `writeUTF` cap); first block is a
**header readable without parsing the body** — magic, formatVersion=1,
description, playerName, playerLevel, playerClassName, cellName (interior name
or `"gridX,gridY"` for exterior), dayOfMonth, currentHealth, maximumHealth,
timePlayedSeconds — mirroring the `SavedGame` fields Java actually has (§3B).
Slot scan reads headers only, skips corrupt/wrong-version files silently
(mirror `character.cpp:107-121` try/catch), orders newest-first by file mtime
(mirror `operator<` + reverse iterators), signature = max by (level, mtime)
(`character.cpp:197-203`). Body (present-state only, §4): the five
`PlayerStats` groups, vitals ×9 floats, loot, worn, spells+selected (+usedPowers
once accessor exists), journal entries+stages, scriptGlobals, dispositions,
feet+yaw+pitch+thirdPerson, cell descriptor, optional QuickKeys snapshots.
Write path mirrors upstream atomicity: serialize fully in memory, then temp
file + atomic move over the target (`statemanagerimp.cpp:272-340`); on failure
the old file stays and no slot entry appears (:362-367). Load path: parse
fully into a detached snapshot first, apply only on success (deviation from
upstream's cleanup-then-stream, §5.4). Version gate mirrors upstream:
`>1` too-new / `<1` too-old errors surface as one message each
(`statemanagerimp.cpp:462-466,663-688`).

Settings file: `[Category]` + `name = value` INI exactly as
`parser.cpp:14-84` loads (comments `#`, trim both sides, duplicate =
load failure with line number). Save is a **canonical rewrite** (categories
sorted, entries in catalog order, unknown user keys preserved) — deviation
from upstream's comment/order-preserving writer (`parser.cpp:86-344`),
disclosed; values are the user-map strings only (defaults never written, as
upstream). Typed access mirrors `Manager`: `getString` user→default→throw,
`getBool` is strict `ciEqual "true"` (`settings.cpp:272-276` — note this is
*tighter* than `DebugVars`' 1/yes/on; the store wins for catalog entries),
numbers throw on parse failure, setters no-op-if-equal and record pending
changes, sanitizers from the catalog table (Max/Clamp kinds only in slice 1;
Enum/MaxStrict deferred with their entries).

### 5.2 New files (disjoint; integrator creates — 7 main + 3 test)

| # | Path | Contents |
|---|---|---|
| 1 | `core/src/main/java/io/github/jvmmw/save/SaveFormat.java` | Version consts (`CURRENT=1`, min), error types (too-new/too-old/bad-magic), name sanitization (`character.cpp:75-79` rule over code points), unique-name suffixing, header/body (de)serialization (§5.1 contract) |
| 2 | `core/src/main/java/io/github/jvmmw/save/SaveStore.java` | Root `Path` injection; character/slot scan with header-only reads; newest-first + signature ordering; create/update/delete slot with temp+atomic-move; character collapse + empty-dir cleanup; current character + last-savegame state; `Saves/character` write hook (via callback to settings store, no hard dependency cycle) |
| 3 | `core/src/main/java/io/github/jvmmw/save/QuickSavePicker.java` | Pure port of `quicksavemanager.cpp:3-38`: visit matched-description slots, oldest by `<=`, create-vs-recycle decision |
| 4 | `core/src/main/java/io/github/jvmmw/save/SaveSnapshot.java` | Detached data records (header + §4 body groups) + collect/apply **contracts** as interfaces/records; no `JvmMwApp` types referenced (testable headless) |
| 5 | `core/src/main/java/io/github/jvmmw/settings/SettingsStore.java` | Defaults map + user map, layered `getString`/typed getters (strict bool, throwing numbers), no-op-if-equal setters + pending set + reset (+filtered), catalog sanitizers, `load`/`saveUser` |
| 6 | `core/src/main/java/io/github/jvmmw/settings/SettingsCatalog.java` | Slice-1 entry table (§5.3): category, name, kind, default string (from `settings-default.cfg`), sanitizer bounds, `SettingsScreen.Tab`bucket, optional `DebugVars` binding key |
| 7 | `core/src/main/java/io/github/jvmmw/settings/SettingsFileParser.java` | `loadSettingsFile` port (`parser.cpp:14-84`: comments, categories, trim, duplicate-fail with line numbers); canonical-rewrite save (deviation §5.1) |
| 8 | `core/src/test/java/io/github/jvmmw/save/SaveStoreTest.java` | Sanitize+unique naming; header scan skips corrupt files; signature picks max(level,mtime); delete-last-slot collapses character; failed write leaves old file intact; snapshot round-trip on a fake snapshot |
| 9 | `core/src/test/java/io/github/jvmmw/save/QuickSavePickerTest.java` | Recycle-oldest at cap (incl. `<=` tie), create-new below cap, non-matching descriptions ignored — values from `quicksavemanager.cpp:11-38` by hand |
| 10 | `core/src/test/java/io/github/jvmmw/settings/SettingsStoreTest.java` | Defaults→user override; duplicate-entry load failure; strict-bool (`"True"` passes, `"1"` does not); no-op set leaves pending empty; pending reset/filtered; canonical save preserves unknown keys; catalog defaults equal `settings-default.cfg` slice values |

(JUnit 5 is already wired: `core/build.gradle:17-18,21-24`, tests run from the
repo root. Parser is file #7, so main files are #1–#7 = **7 new main files**,
tests #8–#10 = **3 new test files**, 10 total. The evidence count reports
main=7, test=3.)

### 5.3 Settings first slice: catalog entries mapped to `SettingsScreen` tabs

`DebugVars`-bound entries write through the existing engine-console writers
(`DebugVars.java:208-332`) so console and options screen agree. Everything
else is store-only (persisted, applied nowhere yet — disclosed per row).
Int entries round-trip through the screen's float contract by rounding in the
provider (§5.5), matching upstream Integer-slider truncation
(`settingswindow.cpp:754`).

| Tab | Entry (id) | Kind / bounds / default | Consumer slice 1 |
|---|---|---|---|
| VIDEO | `Camera/viewing distance` | float, writer clamp 4096..163840, default `7168` | **Bound**: `DebugVars.exteriorViewDistance` (writer wins; layout 2500..7168 divergence disclosed §3C) |
| VIDEO | `Video/gamma` | float, layout 0.1..3.0, default `1.0` | store-only (no gamma consumer) |
| VIDEO | `GUI/menu transparency` | float clamp 0..1, default `0.84` | store-only |
| VIDEO | `HUD/crosshair` | bool, default `true` | **Bound with disclosure**: maps to `DebugVars.hud` master toggle (no crosshair-only knob exists); or store-only — integrator picks, one line either way |
| AUDIO | `Sound/music volume` | float clamp 0..1, default `0.5` upstream — **Java default stays 0.24** (`DebugVars.java:86`, user-tuned, do not revert per AGENTS) | **Bound**: `DebugVars.musicVolume`. Catalog default must not override the tuned static on first load; integrator seeds catalog default from the static, not the cfg |
| AUDIO | `Sound/master volume`, `sfx volume`, `voice volume`, `footsteps volume` | float clamp 0..1, defaults `1.0/1.0/0.8/0.2` | store-only (audio gains not yet split by bus) |
| GAMEPLAY | `Saves/autosave` | bool, default `true` | **Bound**: wait-flow gate (§5.5) |
| GAMEPLAY | `Saves/max quicksaves` | int max(1), default `1` | **Bound**: `QuickSavePicker` cap |
| GAMEPLAY | `Game/difficulty` | int, layout −100..100, default `0` | store-only |
| GAMEPLAY | `Game/best attack` | bool, default `false` | store-only |
| GAMEPLAY | `GUI/font size` | int clamp 12..18, default `16` | store-only until journal/char screens consume it (stage3 §5 source) |
| CONTROLS | `Input/camera sensitivity` | float, layout 0.2..5.0, default `1.0` | store-only |
| CONTROLS | `Input/invert x axis`, `invert y axis` | bool, default `false` | store-only |
| (no tab) | `Saves/character` | string, default `""` | internal: written by save/load, read for preselect; never shown as a dial |
| (no tab) | `GUI/controller menus`, `GUI/color topic enable` | bool, defaults `false` | store-only (proves bool round-trip; consumers absent) |

Explicitly **not** in slice 1: `DebugVars.ambientVolume` (no OpenMW entry —
stays debug-only), all `final` DebugVars floats (unbindable — §2H), every
combo/list/language/binding/script entry (§2I MISSING groups), all other
categories (§3C tail).

### 5.4 Sequencing prerequisites + risks/deviations

Order: (1) `SettingsFileParser` + `SettingsStore` + `SettingsCatalog`
(no prerequisites; unblocks `guiFontSize`/`colorTopicsEnabled` consumers).
(2) `SaveFormat` + `QuickSavePicker` (pure, headless-testable).
(3) `SaveStore` + `SaveSnapshot` contracts. (4) `JvmMwApp` collect/apply +
screen wiring **last** (batch-plan Phase-4 pattern). Identity/clock keys join
the format at v2 when chargenboot/clock land — v1 readers must already reject
`>1` cleanly so v2 files degrade to the too-new message, not corruption.

Deviation register (all deliberate, all disclosed above; none silent):
`.jvmsave`≠`.omwsave` v37 (no 9-owner record writers); no screenshot (upstream
tolerates absence, `savegamedialog.cpp:492-497`); atomic parse-then-apply load
vs upstream cleanup-then-stream (Java failure leaves the running world intact
instead of dropping to NoGame+menu — safer, different); canonical settings
rewrite vs comment-preserving save; strict store bool vs lenient DebugVars
bool (both kept, catalog entries use strict); catalog clamps deferred to
existing DebugVars writers where bound (view distance); excluded body state:
`playerItems` pooled condition/charge, merchant stock/gold, talked-to set,
effect instances, active spells on actors, world/cell object state (upstream
`World::write` — Java cells are reloaded from ESM, so placed-object changes,
dead actors, and container contents reset on load; this is the largest honest
gap and must be said in-game via the load path, not hidden).

Risks: (a) F5 collision — Java F5 toggles pathgrid (`JvmMwApp:748`), upstream
F5 is quicksave; picking wrong silently breaks a debug aid or the save key.
Needs an explicit integrator/owner choice (§5.5). (b) Cancel semantics (§2I):
upstream has no Cancel and live-applies; Java's Cancel currently lies. Fixing
it changes user-visible behavior — decide before touching `SettingsScreen`.
(c) Working-dir-relative roots mean saves/settings land in the launch dir
(repo root under gradle `:core` tests, `build.gradle:23`); shipping layout
must gitignore both (§5.5). (d) `eye`→feet conversion must reuse the
`snapshotText` formula (:4632-4634) exactly, or loads land 96 units off /
mirrored in Y. (e) Journal text may contain any Unicode — length-prefixed
UTF-8 is mandatory; sanitization over code points keeps surrogate pairs as one
`_` per code point (upstream consumes UTF-8 code points the same way,
`character.cpp:71-79`).

### 5.5 Integrator tasks, grouped by existing file (13 tasks)

**`core/src/main/java/io/github/jvmmw/JvmMwApp.java`** (bulk; sequence last):
1. Boot: construct `SettingsStore` (load `settings.cfg` if present), seed
   catalog defaults from bound `DebugVars` statics (§5.3 music-volume note),
   then `SaveStore` at `Gdx.files.local("saves")`; apply bound entries.
2. Add `collectSnapshot()` / `applySnapshot(SaveSnapshot)`: read every §4
   present-field; apply order = cell load (exterior by grid / interior by
   name) → `placeEye(feet, yaw)` (:1701) → stats/vitals/loot/worn/spells/
   journal/maps → prune/refresh HUD. Pitch + third-person restored here.
3. Wire `SaveGameScreen`: provider `slots()` from `SaveStore` headers
   (newest-first; `healthPercent = (int)(100f*cur/max)`, disclosed derivation;
   `dateText` from header day/month + file mtime; `timePlayedText` via a
   `formatTimeplayed` port of `savegamedialog.cpp:395-414`), `save()` →
   collect+store (empty name rejected in screen task below), `delete()` →
   store; `onLoad` sets a pending-load flag consumed at frame top (deferred,
   mirror `statemanagerimp.hpp:46-49` + `update` :776-788) — never load
   mid-click.
4. Wire `SettingsScreen`: `entries(tab)` from catalog (toggle: value 0/1,
   min=max=1 per its convention :29; int entries rounded), `apply()` →
   `SettingsStore.set` + bound `DebugVars` writer; **on either OK or Cancel,
   call `saveUser`** (upstream saves on close, `settingswindow.cpp:1069-1075`)
   pending the Cancel decision in task 9. Also expose `guiFontSize` /
   `colorTopicsEnabled` getters for journal/char screens (stage3 §5).
5. Autosave hook: in the wait listener's `onWait` path, **before** starting
   the advancer/fade, if `Saves/autosave` then quick-save as `"Autosave"`
   (order mirrors `waitdialog.cpp:191-196`). Quick-save gate mirrors
   `statemanagerimp.cpp:373-380` as far as Java state allows (running-world
   check only; charGen/isSavingAllowed have no Java analogs — disclosed).
6. Quicksave/quickload keys: resolve the F5 conflict explicitly (move pathgrid
   toggle **or** pick another key — owner-visible choice, §5.4a); quickload =
   deferred load of newest slot (`statemanagerimp.cpp:706-715`).
7. Accumulate play time: `timePlayedSeconds += dt` each frame while a world
   is loaded (feeds `TIME`); stamp `Saves/character` + last-savegame on every
   successful save/load (`statemanagerimp.cpp:342-343,603-605`).

**`core/src/main/java/io/github/jvmmw/ui/SaveGameScreen.java`**:
8. Add mode discipline: overwrite-confirm (reuse embedded `ConfirmationScreen`
   pattern :96-109) when saving onto a selected slot, empty-name rejection,
   auto-select-first on load-mode show, and extend `Slot` with
   current/max health, file timestamp, and cell name so `detailText` can
   reproduce upstream's conditional lines (`savegamedialog.cpp:444-482`)
   instead of the invented one-liner. Keep both-buttons layout only if the
   integrator explicitly accepts the `setLoadOrSave` deviation.

**`core/src/main/java/io/github/jvmmw/ui/SettingsScreen.java`**:
9. Fix the Cancel contract: either matching upstream (drop Cancel semantics —
   rename listener to close-only, save on close in `JvmMwApp`) or implement
   true staging (snapshot entry values on `show()`, restore on Cancel).
   Current code applies live on drag (:152-160) so "discarded" (:44) is false.

**`core/src/main/java/io/github/jvmmw/actor/PlayerStats.java`**:
10. Add restore surface: `setLevel`, setters (or one bulk restore) for
    `skillIncreasesForAttribute`/`...Specialization`, and pool restore
    (base/modifier/damage per attribute+skill, progress per skill) via
    existing pool accessors.

**`core/src/main/java/io/github/jvmmw/actor/Spells.java`**:
11. Expose `usedPowers` snapshot getter + restore (list+selected already have
    accessors :81-101).

**`core/src/main/java/io/github/jvmmw/debug/DebugVars.java`**:
12. No new knobs. Only align if the integrator chooses catalog-clamp-wins for
    bound entries (view distance) — otherwise leave untouched (defaults are
    user-tuned; AGENTS forbids reverting them).

**`jvm-mw/.gitignore`**:
13. Add `settings.cfg` and `saves/` (working-dir roots, §5.4c) — verify actual
    launch-dir placement first; `local.properties` (:10) is the precedent.

Verified no-edit files: `actor/ActorVitals.java` (public fields suffice),
`esm/JournalEntry.java` (all fields present), `ui/WaitDialogScreen.java`
(autosave belongs in the `JvmMwApp` listener, task 5), `lwjgl3` launcher
(fixed window/vsync are the disclosed §2I deviations, not slice-1 work),
`esm/EsmFile.java` (`LoadedCell` fields suffice for slice 1).

### 5.6 What "done" means for slice 1 (acceptance sketch)

Save from the options/save screen → file appears under the character dir →
restart → slot lists with correct level/health/date → load restores stats,
vitals, loot, worn, spells, journal, globals, position/cell → settings survive
restart and bound knobs (music volume, view distance, shadows-adjacent hud)
move with the sliders → autosave fires once at wait start when enabled →
corrupt `.jvmsave` is skipped in the list, newer-version file shows the
too-new message and leaves the running world untouched. Everything in the
deviation register stays explicitly out.








