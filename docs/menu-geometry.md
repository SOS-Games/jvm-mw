# OpenMW menu geometry reference

Every OpenMW menu/window: its data layout, tracked-window fractions,
widget tree with positions and padding properties, and the Java screen
that encodes the same geometry. Generated from the pinned OpenMW tree
(`f4bec41444214a7903bebd178389ca22ca13f646`) so the numbers below can be
checked against `openmw/files/data/mygui/*.layout` and
`openmw/files/settings-default.cfg` directly.

## How to read this

- Coordinates are MyGUI design units, y growing downward. `position` is
  `x y w h` relative to the parent widget.
- `align` names the stretch/anchor the C++ side honors on resize
  (for example `Right VStretch` keeps the right edge and stretches
  vertically). Widgets without `align` keep their layout rect unless
  the owning C++ code moves them.
- Padding and borders mostly live in the widget skins
  (`MW_Window_Pinnable`, `MW_Box`, ...), not in the layout files. The
  exceptions are captured in the notes column (`MinSize`, `Padding`,
  `Spacing`, `CanvasSize` properties).
- Tracked windows (stats, spells, map, inventory, and variants) take
  fractions of the screen from the table below; their content then
  reflows inside that rect. Everything else is packed at its layout size.
- Java encodes the same numbers as constants in each screen under
  `core/src/main/java/io/github/jvmmw/ui/` (see `MwWindow` for the shared
  frame, top-left tables, and grow-to-min/pack-fit sizing).

## Tracked-window fractions (`[Windows]` in settings-default.cfg)

| Window | x | y | w | h | maximized x/y/w/h |
|---|---:|---:|---:|---:|---|
| stats | 0.015 | 0.015 | 0.4275 | 0.45 | 0.255/0.275/0.4275/0.45 |
| spells | 0.63 | 0.39 | 0.36 | 0.51 | 0.32/0.02/0.36/0.88 |
| map | 0.63 | 0.015 | 0.36 | 0.37 | 0.015/0.02/0.97/0.875 |
| inventory | 0.015 | 0.54 | 0.45 | 0.38 | 0.015/0.02/0.97/0.875 |
| inventory container | 0.015 | 0.54 | 0.45 | 0.38 | 0.015/0.02/0.97/0.875 |
| inventory barter | 0.015 | 0.54 | 0.45 | 0.38 | 0.015/0.02/0.97/0.875 |
| inventory companion | 0.015 | 0.54 | 0.45 | 0.38 | 0.015/0.02/0.97/0.875 |
| dialogue | 0.15 | 0.5 | 0.7 | 0.45 | 0.015/0.02/0.97/0.875 |
| alchemy | 0.25 | 0.25 | 0.5 | 0.5 | 0.015/0.02/0.97/0.875 |
| console | 0.255 | 0.215 | 0.49 | 0.3125 | 0.015/0.02/0.97/0.875 |
| container | 0.49 | 0.54 | 0.39 | 0.38 | 0.015/0.02/0.97/0.875 |
| barter | 0.6 | 0.27 | 0.38 | 0.63 | 0.015/0.02/0.97/0.875 |
| companion | 0.6 | 0.27 | 0.38 | 0.63 | 0.015/0.02/0.97/0.875 |
| settings | 0.1 | 0.1 | 0.8 | 0.8 | 0.015/0.02/0.97/0.875 |
| postprocessor | 0.01 | 0.02 | 0.44 | 0.95 | 0.015/0.02/0.97/0.875 |
| debug | 0.70 | 0.00 | 0.30 | 1.00 | 0.015/0.02/0.97/0.875 |

`y` is measured from the top in OpenMW; the Java tracked rects flip it
(`UiScale.fractionRect`). `maximized` variants apply to the
`inventory*`, `map`, `spells`, and `stats` windows when maximized.

## Master table

| Layout | Java screen | Root widget |
|---|---|---|
| `openmw_alchemy_window.layout` | AlchemyScreen | `_Main` MW_Window_NoCaption `0 0 588 444` |
| `openmw_book.layout` | BookWindowScreen | `_Main`  `0 0 584 398` |
| `openmw_chargen_birth.layout` | BirthDialogScreen | `_Main` MW_Dialog `0 0 527 378` |
| `openmw_chargen_class.layout` | PickClassScreen | `_Main` MW_Dialog `0 0 491 316` |
| `openmw_chargen_class_description.layout` | PickClassScreen | `_Main` MW_DialogNoTransp `0 0 244 248` |
| `openmw_chargen_create_class.layout` | CreateClassScreen | `_Main` MW_Dialog `0 0 498 198` |
| `openmw_chargen_generate_class_result.layout` | ClassQuestionScreen | `_Main` MW_Dialog `0 0 289 256` |
| `openmw_chargen_race.layout` | RaceDialogScreen | `_Main` MW_Dialog `0 0 640 433` |
| `openmw_chargen_review.layout` | ReviewScreen | `_Main` MW_Dialog `0 0 541 428` |
| `openmw_chargen_select_attribute.layout` | CreateClassScreen | `_Main` MW_DialogNoTransp `0 0 247 231` |
| `openmw_chargen_select_skill.layout` | CreateClassScreen | `_Main` MW_DialogNoTransp `0 0 487 275` |
| `openmw_chargen_select_specialization.layout` | CreateClassScreen | `_Main` MW_DialogNoTransp `0 0 247 144` |
| `openmw_companion_window.layout` | CompanionWindow | `_Main` MW_Window `0 0 600 300` |
| `openmw_confirmation_dialog.layout` | ConfirmationScreen | `_Main` MW_DialogNoTransp `0 0 360 130` |
| `openmw_console.layout` | ConsoleScreen | `_Main` MW_Window `0 0 400 400` |
| `openmw_container_window.layout` | ContainerWindow | `_Main` MW_Window `0 0 600 300` |
| `openmw_controllerbuttons.layout` | ControllerButtons | `_Main` BlackBG `0 0 800 48` |
| `openmw_count_window.layout` | CountDialog | `_Main` MW_DialogNoTransp `0 0 600 128` |
| `openmw_debug_window.layout` | DebugWindowScreen | `_Main` MW_Window `0 0 400 400` |
| `openmw_dialogue_window.layout` | DialogueWindowScreen | `_Main` MW_Window `0 0 588 433` |
| `openmw_edit_effect.layout` | EffectEditPanel | `_Main` MW_DialogNoTransp `0 0 362 310` |
| `openmw_edit_note.layout` | EditNoteScreen | `_Main` MW_DialogNoTransp `0 0 336 242` |
| `openmw_enchanting_dialog.layout` | EnchantingScreen | `_Main` MW_Dialog `0 0 560 448` |
| `openmw_hud.layout` | HudScreen | `_Main`  `0 0 300 200` + `DrowningBar`  `0 0 300 200` |
| `openmw_infobox.layout` | ItemTooltip | `_Main` MW_Dialog `0 0 545 265` |
| `openmw_interactive_messagebox.layout` | MessageDialog | `_Main` MW_Dialog `0 0 500 400` |
| `openmw_interactive_messagebox_notransp.layout` | MessageDialog | `_Main` MW_DialogNoTransp `0 0 500 400` |
| `openmw_inventory_tabs.layout` | — | `_Main` MW_Dialog `0 0 800 48` |
| `openmw_inventory_window.layout` | InventoryWindow | `_Main` MW_Window_Pinnable `0 0 600 300` |
| `openmw_itemselection_dialog.layout` | ItemSelectionDialog | `_Main` MW_DialogNoTransp `0 0 380 285` |
| `openmw_jail_screen.layout` | JailScreen | `_Main` MW_Dialog `0 0 300 48` |
| `openmw_journal.layout` | JournalWindowScreen | `_Main`  `0 0 565 390` |
| `openmw_levelup_dialog.layout` | LevelUpScreen | `_Main` MW_Dialog `0 0 0 0` |
| `openmw_loading_screen.layout` | LoadingScreen | `_Main`  `0 0 300 300` + `Scene` ImageBox `0 0 300 300` + `Splash` ImageBox `0 0 300 300` |
| `openmw_magicselection_dialog.layout` | MagicSelectionScreen | `_Main` MW_DialogNoTransp `0 0 330 370` |
| `openmw_mainmenu.layout` | MainMenuScreen | `_Main`  `0 0 300 300` |
| `openmw_map_window.layout` | MapScreen | `_Main` MW_Window_Pinnable `0 0 300 300` |
| `openmw_merchantrepair.layout` | MerchantRepairScreen | `_Main` MW_Dialog `0 0 420 250` |
| `openmw_messagebox.layout` | MessageDialog | `_Main` HUD_Box `0 0 0 0` |
| `openmw_persuasion_dialog.layout` | PersuasionScreen | `_Main` MW_DialogNoTransp `0 0 220 192` |
| `openmw_postprocessor_hud.layout` | — | `_Main` MW_Window `0 0 500 500` |
| `openmw_quickkeys_menu.layout` | QuickKeysScreen | `_Main` MW_Dialog `0 0 380 224` |
| `openmw_quickkeys_menu_assign.layout` | QuickKeysScreen | `_Main` MW_DialogNoTransp `0 0 16 154` |
| `openmw_recharge_dialog.layout` | RechargeScreen | `_Main` MW_Dialog `0 0 330 385` |
| `openmw_repair.layout` | RepairScreen | `_Main` MW_Dialog `0 0 330 385` |
| `openmw_savegame_dialog.layout` | SaveGameScreen | `_Main` MW_DialogNoTransp `0 0 600 400` |
| `openmw_screen_fader.layout` | ScreenFader | `_Main` ImageBox `0 0 300 200` |
| `openmw_screen_fader_hit.layout` | ScreenFader | `_Main` ImageBox `0 0 300 200` |
| `openmw_scroll.layout` | BookWindowScreen | `_Main`  `0 0 512 372` |
| `openmw_settings_window.layout` | SettingsScreen | `_Main` MW_Window `0 0 400 485` |
| `openmw_spell_buying_window.layout` | SpellBuyingScreen | `_Main` MW_Dialog `0 0 450 290` |
| `openmw_spell_window.layout` | SpellListScreen | `_Main` MW_Window_Pinnable `0 0 300 600` |
| `openmw_spellcreation_dialog.layout` | SpellCreationScreen | `_Main` MW_Dialog `0 0 560 394` |
| `openmw_stats_window.layout` | CharacterScreen | `_Main` MW_Window_Pinnable `0 0 500 342` |
| `openmw_text_input.layout` | TextInputDialog | `_Main` MW_Dialog `0 0 320 97` |
| `openmw_tooltips.layout` | ItemTooltip | `_Main`  `0 0 300 300` |
| `openmw_trade_window.layout` | BarterScreen | `_Main` MW_Window `0 0 600 360` |
| `openmw_trainingwindow.layout` | TrainingScreen | `_Main` MW_Dialog `0 0 320 200` |
| `openmw_travel_window.layout` | TravelScreen | `_Main` MW_Dialog `0 0 500 250` |
| `openmw_wait_dialog.layout` | WaitDialogScreen | `_Main` MW_Dialog `0 0 600 200` |
| `openmw_wait_dialog_progressbar.layout` | WaitDialogScreen | `_Main` MW_Dialog `0 0 219 40` |

## Per-layout widget trees

### `openmw_alchemy_window.layout` — AlchemyScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window_NoCaption | 0 0 588 444 | Center | MinSize 425 360 |
|   (textbox) | TextBox | SandText | 10 8 65 30 |  |  |
|   NameEdit | EditBox | MW_TextEdit | 70 8 492 30 | Top Left HStretch |  |
|   (textbox) | TextBox | SandText | 10 40 260 24 |  |  |
|   (widget) | Widget |  | 10 66 260 50 |  |  |
|     Apparatus1 | ItemWidget | MW_ItemIconBox | 0 0 50 50 |  |  |
|     Apparatus2 | ItemWidget | MW_ItemIconBox | 60 0 50 50 |  |  |
|     Apparatus3 | ItemWidget | MW_ItemIconBox | 120 0 50 50 |  |  |
|     Apparatus4 | ItemWidget | MW_ItemIconBox | 180 0 50 50 |  |  |
|   (textbox) | TextBox | SandText | 10 120 260 24 |  |  |
|   (widget) | Widget |  | 10 146 260 50 |  |  |
|     Ingredient1 | ItemWidget | MW_ItemIconBox | 0 0 50 50 |  |  |
|     Ingredient2 | ItemWidget | MW_ItemIconBox | 60 0 50 50 |  |  |
|     Ingredient3 | ItemWidget | MW_ItemIconBox | 120 0 50 50 |  |  |
|     Ingredient4 | ItemWidget | MW_ItemIconBox | 180 0 50 50 |  |  |
|   ItemView | ItemView | MW_ItemView | 10 206 552 132 | Left Top Stretch |  |
|   (textbox) | TextBox | SandText | 250 40 320 24 |  |  |
|   (widget) | Widget | MW_Box | 250 66 312 130 | Top Left HStretch |  |
|     CreatedEffects | Widget |  | 4 4 316 122 | HStretch |  |
|   (hbox) | HBox | MW_Box | 10 333 552 39 | Bottom HStretch | Padding 5 Spacing 10 |
|     FilterType | AutoSizedButton | MW_Button | 10 2 1 1 |  |  |
|     FilterValue | ComboBox | MW_ComboBox | 0 2 0 24 |  |  |
|   (hbox) | HBox |  | 10 374 552 28 | Bottom HStretch |  |
|     DecreaseButton | AutoSizedButton | MW_Button |  |  |  |
|     BrewCount | NumericEditBox | MW_TextEdit | 0 0 96 25 |  |  |
|     IncreaseButton | AutoSizedButton | MW_Button |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     CreateButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_book.layout` — BookWindowScreen

Parchment spread; the scroll variant is `openmw_scroll`.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window |  | 0 0 584 398 | Left Top |  |
|   JImage | ImageBox | ImageBox | -71 0 728 398 | Left Top |  |
|     (widget) | Widget |  | 71 0 584 398 | Left Top |  |
|       TakeButton | ImageButton | ImageBox | 40 358 64 32 |  |  |
|       PrevPageBTN | ImageButton | ImageBox | 205 358 48 32 |  |  |
|       NextPageBTN | ImageButton | ImageBox | 330 358 48 32 |  |  |
|       CloseButton | ImageButton | ImageBox | 488 358 48 32 |  |  |
|       LeftPageNumber | TextBox | NormalText | 30 358 250 16 |  |  |
|       RightPageNumber | TextBox | NormalText | 310 358 250 16 |  |  |
|       LeftPage | Widget |  | 30 15 250 328 |  |  |
|       RightPage | Widget |  | 310 15 250 328 |  |  |

### `openmw_chargen_birth.layout` — BirthDialogScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 527 378 | Center |  |
|   BirthsignList | ListBox | MW_List | 8 8 232 137 |  |  |
|   (widget) | Widget | MW_Box | 248 8 263 137 | Left Top |  |
|     BirthsignImage | ImageBox | ImageBox | 2 2 259 133 | Left Top |  |
|   SpellArea | ScrollView | MW_ScrollView | 8 160 507 170 | Left Top |  |
|   (hbox) | HBox |  | 0 338 511 28 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     BackButton | AutoSizedButton | MW_Button |  |  |  |
|     OKButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_chargen_class.layout` — PickClassScreen

Stock-class list with stats pane.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 491 316 | Center |  |
|   ClassList | ListBox | MW_List | 8 8 194 138 |  |  |
|   (widget) | Widget | MW_Box | 210 8 265 138 | Left Top |  |
|     ClassImage | ImageBox | ImageBox | 2 2 261 134 | Left Top |  |
|   (widget) | Widget |  | 8 156 484 178 | Left Top |  |
|     SpecializationT | TextBox | HeaderText | 0 0 166 18 | Left Top |  |
|     SpecializationName | TextBox | SandText | 0 18 166 18 | Left Top |  |
|     (vbox) | VBox |  | 0 39 166 76 | Stretch | Spacing 0 |
|       FavoriteAttributesT | AutoSizedEditBox | HeaderText | 0 0 166 22 | Left Top |  |
|       FavoriteAttribute0 | MWAttribute | MW_StatNameButton | 0 0 166 18 | Left Top |  |
|       FavoriteAttribute1 | MWAttribute | MW_StatNameButton | 0 0 166 18 | Left Top |  |
|     MajorSkillT | TextBox | HeaderText | 166 0 162 18 | Left Top |  |
|     MajorSkill0 | MWSkill | MW_StatName | 166 18 166 18 | Left Top |  |
|     MajorSkill1 | MWSkill | MW_StatName | 166 36 166 18 | Left Top |  |
|     MajorSkill2 | MWSkill | MW_StatName | 166 54 166 18 | Left Top |  |
|     MajorSkill3 | MWSkill | MW_StatName | 166 72 166 18 | Left Top |  |
|     MajorSkill4 | MWSkill | MW_StatName | 166 90 166 18 | Left Top |  |
|     MinorSkillT | TextBox | HeaderText | 332 0 166 18 | Left Top |  |
|     MinorSkill0 | MWSkill | MW_StatName | 332 18 166 18 | Left Top |  |
|     MinorSkill1 | MWSkill | MW_StatName | 332 36 166 18 | Left Top |  |
|     MinorSkill2 | MWSkill | MW_StatName | 332 54 166 18 | Left Top |  |
|     MinorSkill3 | MWSkill | MW_StatName | 332 72 166 18 | Left Top |  |
|     MinorSkill4 | MWSkill | MW_StatName | 332 90 166 18 | Left Top |  |
|   (hbox) | HBox |  | 0 276 475 28 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     BackButton | AutoSizedButton | MW_Button |  |  |  |
|     OKButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_chargen_class_description.layout` — PickClassScreen

Description/stats pane of the class list screen.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 244 248 | Center |  |
|   (widget) | Widget | MW_Box | 8 8 220 192 | Stretch |  |
|   TextEdit | EditBox | MW_TextBoxEdit | 10 10 218 190 | Left Top Stretch |  |
|   OKButton | AutoSizedButton | MW_Button | 171 208 57 24 |  |  |

### `openmw_chargen_create_class.layout` — CreateClassScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 498 198 | Center |  |
|   LabelT | TextBox | NormalText | 8 8 52 23 | Left Top |  |
|   EditName | EditBox | MW_TextEdit | 72 8 410 23 | HStretch Top |  |
|   (widget) | Widget |  | 8 38 480 116 | Stretch |  |
|     SpecializationT | TextBox | HeaderText | 0 0 156 18 | Left Top |  |
|     SpecializationName | Button | SandTextButton | 0 18 166 18 | Left Top |  |
|     (vbox) | VBox |  | 0 41 166 76 | Stretch | Spacing 0 |
|       FavoriteAttributesT | AutoSizedEditBox | HeaderText | 0 0 166 18 | Left Top |  |
|       FavoriteAttribute0 | MWAttribute | MW_StatNameButton | 0 0 166 18 | Left Top |  |
|       FavoriteAttribute1 | MWAttribute | MW_StatNameButton | 0 0 166 18 | Left Top |  |
|     MajorSkillT | TextBox | HeaderText | 166 0 166 18 | Left Top |  |
|     MajorSkill0 | MWSkill | MW_StatNameButton | 166 18 166 18 | Left Top |  |
|     MajorSkill1 | MWSkill | MW_StatNameButton | 166 36 166 18 | Left Top |  |
|     MajorSkill2 | MWSkill | MW_StatNameButton | 166 54 166 18 | Left Top |  |
|     MajorSkill3 | MWSkill | MW_StatNameButton | 166 72 166 18 | Left Top |  |
|     MajorSkill4 | MWSkill | MW_StatNameButton | 166 90 166 18 | Left Top |  |
|     MinorSkillT | TextBox | HeaderText | 332 0 166 18 | Left Top |  |
|     MinorSkill0 | MWSkill | MW_StatNameButton | 332 18 166 18 | Left Top |  |
|     MinorSkill1 | MWSkill | MW_StatNameButton | 332 36 166 18 | Left Top |  |
|     MinorSkill2 | MWSkill | MW_StatNameButton | 332 54 166 18 | Left Top |  |
|     MinorSkill3 | MWSkill | MW_StatNameButton | 332 72 166 18 | Left Top |  |
|     MinorSkill4 | MWSkill | MW_StatNameButton | 332 90 166 18 | Left Top |  |
|   (hbox) | HBox |  | 0 158 482 28 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     DescriptionButton | AutoSizedButton | MW_Button |  |  |  |
|     BackButton | AutoSizedButton | MW_Button |  |  |  |
|     OKButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_chargen_generate_class_result.layout` — ClassQuestionScreen

Result view inside the quiz screen.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_Dialog | 0 0 289 256 | Center | Padding 8 Spacing 8 |
|   (widget) | Widget | MW_Box | 8 8 265 138 | Left Top |  |
|     ClassImage | ImageBox | ImageBox | 2 2 261 134 | Left Top |  |
|   ReflectT | AutoSizedEditBox | SandText | 8 152 265 40 | Left Top |  |
|   ClassName | AutoSizedTextBox | SandText | 8 183 265 23 | Left Top |  |
|   (hbox) | HBox |  | 0 216 273 28 |  |  |
|     BackButton | AutoSizedButton | MW_Button |  |  |  |
|     OKButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_chargen_race.layout` — RaceDialogScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 640 433 | Center |  |
|   AppearanceT | TextBox | HeaderText | 8 16 241 18 | Left Top |  |
|   (widget) | Widget | MW_Box | 8 39 241 220 |  |  |
|     PreviewImage | ImageBox | ImageBox | 2 2 237 216 | Stretch |  |
|   HeadRotate | ScrollBar | MW_HScroll | 8 270 241 14 |  |  |
|   (widget) | Widget | MW_Box | 8 298 15 14 |  |  |
|     PrevGenderButton | Button | MW_ArrowLeft | 2 2 10 10 | Left VStretch |  |
|   GenderChoiceT | TextBox | HeaderText | 25 294 205 18 |  |  |
|   (widget) | Widget | MW_Box | 234 298 15 14 |  |  |
|     NextGenderButton | Button | MW_ArrowRight | 2 2 10 10 | Right VStretch |  |
|   (widget) | Widget | MW_Box | 8 320 15 14 |  |  |
|     PrevFaceButton | Button | MW_ArrowLeft | 2 2 10 10 | Left VStretch |  |
|   FaceChoiceT | TextBox | HeaderText | 25 316 205 18 |  |  |
|   (widget) | Widget | MW_Box | 234 320 15 14 |  |  |
|     NextFaceButton | Button | MW_ArrowRight | 2 2 10 10 | Right VStretch |  |
|   (widget) | Widget | MW_Box | 8 342 15 14 |  |  |
|     PrevHairButton | Button | MW_ArrowLeft | 2 2 10 10 | Left VStretch |  |
|   HairChoiceT | TextBox | HeaderText | 25 338 205 18 |  |  |
|   (widget) | Widget | MW_Box | 234 342 15 14 |  |  |
|     NextHairButton | Button | MW_ArrowRight | 2 2 10 10 | Right VStretch |  |
|   RaceT | TextBox | HeaderText | 261 16 160 18 | Left Top |  |
|   RaceList | ListBox | MW_List | 264 39 160 150 |  |  |
|   SpellPowerT | TextBox | HeaderText | 261 210 160 18 | Left Top |  |
|   SpellPowerList | Widget |  | 261 230 350 140 |  |  |
|   SkillsT | TextBox | HeaderText | 432 39 190 18 | Left Top |  |
|   SkillList | Widget |  | 432 59 190 360 |  |  |
|   (hbox) | HBox |  | 0 393 626 28 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     BackButton | AutoSizedButton | MW_Button | 471 397 53 23 |  |  |
|     OKButton | AutoSizedButton | MW_Button | 532 397 42 23 |  |  |

### `openmw_chargen_review.layout` — ReviewScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 541 428 | Center |  |
|   (widget) | Widget | MW_Box | 8 8 265 126 |  |  |
|     NameButton | Button | MW_Button | 8 8 64 23 |  |  |
|     RaceButton | Button | MW_Button | 8 37 56 23 |  |  |
|     ClassButton | Button | MW_Button | 8 66 56 23 |  |  |
|     SignButton | Button | MW_Button | 8 95 54 23 |  |  |
|     NameText | TextBox | SandTextRight | 97 10 161 18 |  |  |
|     RaceText | TextBox | SandTextRight | 97 39 161 18 |  |  |
|     ClassText | TextBox | SandTextRight | 97 68 161 18 |  |  |
|     SignText | TextBox | SandTextRight | 97 97 161 18 |  |  |
|   (widget) | Widget | MW_Box | 8 144 265 72 |  |  |
|     Health | MWDynamicStat | MW_DynamicStat_Red | 8 8 249 18 |  |  |
|     Magicka | MWDynamicStat | MW_DynamicStat_Blue | 8 27 249 18 |  |  |
|     Fatigue | MWDynamicStat | MW_DynamicStat_Green | 8 46 249 18 |  |  |
|   Attributes | Widget | MW_Box | 8 224 265 156 |  |  |
|   Skills | Widget | MW_Box | 281 7 244 372 | Left VStretch |  |
|     SkillView | ScrollView | MW_ScrollView | 8 6 232 362 | Stretch |  |
|   (hbox) | HBox |  | 0 388 525 24 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     BackButton | AutoSizedButton | MW_Button |  |  |  |
|     OKButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_chargen_select_attribute.layout` — CreateClassScreen

Favored-attribute sub-picker (PickerScreen modal).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 247 231 | Center |  |
|   (widget) | Widget |  | 14 14 216 204 | HCenter VStretch |  |
|     LabelT | TextBox | HeaderText | 0 0 216 18 | HCenter Top |  |
|     Attributes | ScrollView | MW_ScrollView | 0 28 216 144 | Left Top |  |
|     (hbox) | HBox |  | 0 175 216 28 |  |  |
|       (spacer) | Spacer |  |  |  |  |
|       CancelButton | AutoSizedButton | MW_Button |  | Right Bottom |  |

### `openmw_chargen_select_skill.layout` — CreateClassScreen

Major/minor skill sub-pickers (PickerScreen modals).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 487 275 | Center |  |
|   (widget) | Widget |  | 17 14 457 246 | Stretch |  |
|     LabelT | TextBox | HeaderText | 0 0 457 18 | HCenter Top |  |
|     CombatLabelT | TextBox | HeaderText | 0 32 154 18 | Left Top |  |
|     CombatSkills | ScrollView | MW_ScrollView | 0 50 154 168 | Left Top |  |
|     MagicLabelT | TextBox | HeaderText | 158 32 154 18 | Left Top |  |
|     MagicSkills | ScrollView | MW_ScrollView | 158 50 154 168 | Left Top |  |
|     StealthLabelT | TextBox | HeaderText | 316 32 131 18 | Left Top |  |
|     StealthSkills | ScrollView | MW_ScrollView | 316 50 154 168 | Left Top |  |
|     (hbox) | HBox |  | 0 218 457 28 |  |  |
|       (spacer) | Spacer |  |  |  |  |
|       CancelButton | AutoSizedButton | MW_Button |  | Right Bottom |  |

### `openmw_chargen_select_specialization.layout` — CreateClassScreen

Specialization sub-picker (PickerScreen modal).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 247 144 | Center |  |
|   (widget) | Widget |  | 14 14 216 116 | Stretch |  |
|     LabelT | TextBox | HeaderText | 0 0 216 18 | Center Top |  |
|     Specialization0 | Button | SandTextButton | 0 28 216 18 | Left Top |  |
|     Specialization1 | Button | SandTextButton | 0 46 216 18 | Left Top |  |
|     Specialization2 | Button | SandTextButton | 0 64 216 18 | Left Top |  |
|     (hbox) | HBox |  | 0 88 216 28 |  |  |
|       (spacer) | Spacer |  |  |  |  |
|       CancelButton | AutoSizedButton | MW_Button |  | Right Bottom |  |

### `openmw_companion_window.layout` — CompanionWindow

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 600 300 |  | MinSize 245 145 |
|   _Filter | HBox |  | 5 5 575 23 | Left Top HStretch |  |
|     FilterEdit | EditBox | MW_TextBoxEditWithBorder | 0 0 0 23 |  |  |
|   ItemView | ItemView | MW_ItemView | 5 33 575 197 | Left Top Stretch |  |
|   (hbox) | HBox |  | 5 235 575 24 | Bottom HStretch |  |
|     EncumbranceBar | MWDynamicStat | MW_ChargeBar_Blue | 8 8 212 24 | Left Top HStretch |  |
|     ProfitLabel | AutoSizedTextBox | SandText |  |  |  |
|     CloseButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_confirmation_dialog.layout` — ConfirmationScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 360 130 | Center |  |
|   Message | EditBox | MW_TextEditClient | 16 8 338 130 | Center Top |  |
|   (vbox) | VBox |  | 0 89 352 28 | Center Bottom |  |
|     (hbox) | HBox |  |  |  | Spacing 8 |
|       OkButton | AutoSizedButton | MW_Button |  | Center Bottom |  |
|       CancelButton | AutoSizedButton | MW_Button |  | Center Bottom |  |
|     (widget) | Widget |  |  |  |  |

### `openmw_console.layout` — ConsoleScreen

Upstream file is not well-formed XML (raw `<` in a caption); parsed leniently here.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 400 400 |  | MinSize 40 40 |
|   list_History | EditBox | MW_TextBoxEdit | 5 30 380 303 | Stretch |  |
|   (hbox) | HBox |  | 1 0 379 28 | Left Top HStretch |  |
|     button_Previous | Button | MW_Button | 0 0 28 28 | Top Right |  |
|     button_Next | Button | MW_Button | 0 0 28 28 | Top Right |  |
|     edit_SearchTerm | EditBox | MW_ConsoleCommand | 0 0 0 28 | Top Right |  |
|     button_CaseSensitive | Button | MW_Button | 0 0 28 28 | Top Right |  |
|     button_RegExSearch | Button | MW_Button | 0 0 28 28 | Top Right |  |
|   edit_Command | EditBox | MW_ConsoleCommand | 0 338 384 28 | HStretch Bottom |  |

### `openmw_container_window.layout` — ContainerWindow

Loot/dead-view share the window; the inventory window opens beside it.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 600 300 |  | MinSize 245 145 |
|   ItemView | ItemView | MW_ItemView | 5 5 575 225 | Left Top Stretch |  |
|   (hbox) | HBox |  | 0 235 580 28 | Right Bottom |  |
|     (spacer) | Spacer |  |  |  |  |
|     DisposeCorpseButton | AutoSizedButton | MW_Button |  | Right Bottom |  |
|     TakeButton | AutoSizedButton | MW_Button |  | Right Bottom |  |
|     CloseButton | AutoSizedButton | MW_Button |  | Right Bottom |  |

### `openmw_controllerbuttons.layout` — ControllerButtons

Controller hint overlay art.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | BlackBG | 0 0 800 48 | HStretch Bottom |  |
|   ButtonBox | HBox |  | 0 0 800 48 | Center Bottom | Padding 0 Spacing 16 |
|     (spacer) | Spacer |  |  |  |  |
|     BtnLStick | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnLStickImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnLStickText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnRStick | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnRStickImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnRStickText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnDpad | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnDpadImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnDpadText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnA | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnAImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnAText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnMenu | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnMenuImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnMenuText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnView | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnViewImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnViewText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnL1 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnL1Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnL1Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnR1 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnR1Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnR1Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnY | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnYImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnYText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnL3 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnL3Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnL3Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnR3 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnR3Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnR3Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnL2 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnL2Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnL2Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnR2 | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnR2Image | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnR2Text | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnX | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnXImage | ImageBox | ImageBox | 0 0 24 24 | Center |  |
|       BtnXText | AutoSizedTextBox | HeaderText |  |  |  |
|     BtnB | HBox |  |  |  | Padding 0 Spacing 0 |
|       BtnBImage | ImageBox | ImageBox | 0 0 24 24 |  |  |
|       BtnBText | AutoSizedTextBox | HeaderText |  |  |  |
|     (spacer) | Spacer |  |  |  |  |

### `openmw_count_window.layout` — CountDialog

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 600 128 | Center |  |
|   LabelText | TextBox | SandText | 0 4 592 24 | Left Top HStretch |  |
|   ItemText | TextBox | SandText | 12 36 471 24 | Left Top HStretch |  |
|   ItemEdit | NumericEditBox | MW_TextEdit | 485 36 100 24 | Right Top |  |
|   CountSlider | ScrollBar | MW_HScroll | 7 67 578 18 | Left Top HStretch |  |
|   (hbox) | HBox |  | 0 91 592 28 | Center Bottom HStretch |  |
|     (spacer) | Spacer |  |  |  |  |
|     OkButton | AutoSizedButton | MW_Button | 0 0 53 28 | Left Top |  |
|     CancelButton | AutoSizedButton | MW_Button | 0 0 86 28 | Right Top |  |
|     (spacer) | Spacer |  |  |  |  |

### `openmw_debug_window.layout` — DebugWindowScreen

Debug toggles live in DebugTogglesScreen.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 400 400 | Stretch |  |
|   Background | Widget | DialogBG | 0 0 1 1 | Stretch |  |
|   TabControl | TabControl | TabControl | 0 0 1 1 | Stretch |  |

### `openmw_dialogue_window.layout` — DialogueWindowScreen

History book page left, topics list right; persuasion is a separate dialog.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 588 433 |  | MinSize 380 230 |
|   (widget) | Widget | MW_Box | 8 8 381 381 | Stretch |  |
|   (widget) | Widget |  | 15 15 364 370 | Left Top Stretch |  |
|     History | BookPage | MW_BookPage | 0 0 364 370 | Left Top Stretch |  |
|   VScroll | ScrollBar | MW_VScroll | 370 13 14 371 | Right VStretch |  |
|   Disposition | ProgressBar | MW_Progress_Blue | 398 8 166 18 | Right Top |  |
|     DispositionText | TextBox | ProgressText | 0 0 166 14 | Right VCenter |  |
|   TopicsList | MWList | MW_SimpleList | 398 31 166 328 | Right VStretch |  |
|   ByeButton | Button | MW_Button | 398 366 166 23 | Right Bottom |  |

### `openmw_edit_effect.layout` — EffectEditPanel

Shared by spellmaking and enchanting (EffectEditorWidget).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 362 310 | Center |  |
|   EffectImage | ImageBox | ImageBox | 8 12 16 16 |  |  |
|   EffectName | TextBox | NormalText | 36 8 400 24 |  |  |
|   (autosizedtextbox) | AutoSizedTextBox | NormalText | 8 36 400 24 |  |  |
|   RangeButton | AutoSizedButton | MW_Button | 130 36 0 24 |  |  |
|   MagnitudeBox | Widget |  | 8 80 400 70 |  |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText | 0 0 400 24 |  |  |
|     MagnitudeMinValue | TextBox | SandText | 122 0 210 20 |  |  |
|     MagnitudeMinSlider | ScrollBar | MW_HScroll | 122 20 210 13 |  |  |
|     MagnitudeMaxValue | TextBox | SandText | 122 32 210 20 |  |  |
|     MagnitudeMaxSlider | ScrollBar | MW_HScroll | 122 52 210 13 |  |  |
|   DurationBox | Widget |  | 8 153 400 40 |  |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText | 0 20 400 24 |  |  |
|     DurationValue | TextBox | SandText | 122 0 210 20 |  |  |
|     DurationSlider | ScrollBar | MW_HScroll | 122 20 210 13 |  |  |
|   AreaBox | Widget |  | 8 197 400 40 |  |  |
|     AreaText | AutoSizedTextBox | NormalText | 0 20 400 24 |  |  |
|     AreaValue | TextBox | SandText | 122 0 210 20 |  |  |
|     AreaSlider | ScrollBar | MW_HScroll | 122 20 210 13 |  |  |
|   (hbox) | HBox |  | 8 266 336 24 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     DeleteButton | AutoSizedButton | MW_Button |  |  |  |
|     OkButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_edit_note.layout` — EditNoteScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 336 242 | Center |  |
|   (autosizedtextbox) | AutoSizedTextBox | SandText | 13 13 200 16 |  |  |
|   TextEdit | EditBox | MW_TextBoxEditWithBorder | 13 38 303 150 | Left Top Stretch |  |
|   (hbox) | HBox |  | 13 200 303 24 |  | Spacing 6 |
|     (spacer) | Spacer |  |  |  |  |
|     DeleteButton | AutoSizedButton | MW_Button |  |  |  |
|     OkButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_enchanting_dialog.layout` — EnchantingScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 560 448 | Center |  |
|   (hbox) | HBox |  | 12 9 273 30 |  | Spacing 8 |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|     NameEdit | EditBox | MW_TextEdit | 0 0 30 30 |  |  |
|     (widget) | Widget |  |  |  |  |
|   (hbox) | HBox |  | 12 48 265 59 |  | Spacing 8 |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|     ItemBox | ItemWidget | MW_ItemIconBox | 0 0 50 50 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|     SoulBox | ItemWidget | MW_ItemIconBox | 0 0 50 50 |  |  |
|   (vbox) | VBox |  | 320 7 222 96 |  |  |
|     (hbox) | HBox |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|       Enchantment | AutoSizedTextBox | SandText |  |  |  |
|     (hbox) | HBox |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|       CastCost | AutoSizedTextBox | SandText |  |  |  |
|     (hbox) | HBox |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|       Charge | AutoSizedTextBox | SandText |  |  |  |
|     ChanceLayout | HBox |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|       SuccessChance | AutoSizedTextBox | SandText |  |  |  |
|   (textbox) | TextBox | NormalText | 12 109 300 24 |  |  |
|   AvailableEffects | MWList | MW_SimpleList | 12 136 202 269 |  |  |
|   (textbox) | TextBox | NormalText | 226 109 300 24 |  |  |
|   (widget) | Widget | MW_Box | 226 136 316 269 |  |  |
|     UsedEffects | ScrollView | MW_ScrollViewH | 4 4 308 261 |  |  |
|   (hbox) | HBox |  | 0 392 558 60 |  | Padding 16 |
|     TypeButton | AutoSizedButton | MW_Button |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     PriceTextLabel | AutoSizedTextBox | NormalText |  |  |  |
|     PriceLabel | AutoSizedTextBox | SandText |  |  |  |
|     BuyButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_hud.layout` — HudScreen

Bars, crosshair, weapon/spell icons; see the [HUD] settings for offsets.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Widget |  | 0 0 300 200 | Stretch |  |
|   EnemyHealth | ProgressBar | MW_EnergyBar_Yellow | 13 131 65 12 | Left Bottom |  |
|   HealthFrame | Button |  | 13 146 65 12 | Left Bottom |  |
|     Health | ProgressBar | MW_EnergyBar_Red | 0 0 65 12 | Left Bottom |  |
|   MagickaFrame | Button |  | 13 161 65 12 | Left Bottom |  |
|     Magicka | ProgressBar | MW_EnergyBar_Blue | 0 0 65 12 | Left Bottom |  |
|   FatigueFrame | Button |  | 13 176 65 12 | Left Bottom |  |
|     Stamina | ProgressBar | MW_EnergyBar_Green | 0 0 65 12 | Left Bottom |  |
|   WeaponSpellName | TextBox | SandText | 13 118 270 24 | Left Bottom HStretch |  |
|   WeapBox | Button |  | 82 146 36 41 | Left Bottom |  |
|     (widget) | Widget | HUD_Box | 0 0 36 36 |  |  |
|       (widget) | Widget |  | 2 2 32 32 |  |  |
|         WeapImage | ItemWidget | MW_ItemIconNoShadow | -5 -5 42 42 | Left Top |  |
|     WeapStatus | ProgressBar | MW_EnergyBar_Weapon | 0 36 36 6 | Left Bottom |  |
|   SpellBox | Button |  | 122 146 36 41 | Left Bottom |  |
|     (widget) | Widget | HUD_Box | 0 0 36 36 |  |  |
|       (widget) | Widget |  | 2 2 32 32 |  |  |
|         SpellImage | SpellWidget | MW_ItemIconNoShadow | -5 -5 42 42 | Left Top |  |
|     SpellStatus | ProgressBar | MW_EnergyBar_Magic | 0 36 36 6 | Left Bottom |  |
|   SneakBox | Button |  | 162 146 36 36 | Left Bottom |  |
|     (widget) | Widget | HUD_Box | 0 0 36 36 |  |  |
|       SneakImage | ImageBox | ImageBox | 2 2 32 32 | Left Top |  |
|   EffectBox | Widget | HUD_Box_Transparent | 199 168 20 20 | Right Bottom |  |
|   CellName | TextBox | SandText | 0 89 288 24 | Left Bottom HStretch |  |
|   MiniMapBox | Widget |  | 223 123 65 65 | Right Bottom |  |
|     (widget) | Widget | HUD_Box | 0 0 65 65 | Center |  |
|       MiniMap | ScrollView | MW_MapView | 2 2 61 61 | Left Bottom |  |
|         Compass | ImageBox | RotatingSkin | 0 0 32 32 | Bottom Left |  |
|         MiniMapButton | Button |  | 0 0 1 1 | Stretch |  |
|   Crosshair | ImageBox | HUD_Crosshair | 0 0 27 27 | Center Center |  |
| DrowningBar | Widget |  | 0 0 300 200 | Center Top |  |
|   DrowningFrame | Window | MW_Dialog | 0 36 230 58 | Center Top |  |
|     DrowningTitle | TextBox | SandText | 0 3 222 24 | Center Top HStretch |  |
|     BoundingBox | Widget | MW_Box | 11 29 200 10 | Stretch |  |
|     Drowning | ProgressBar | MW_Progress_Drowning_Full | 13 31 196 6 | Center Top |  |
|     Flash | Widget | MW_Progress_Drowning_Small | 15 33 192 2 | Center Top |  |

### `openmw_infobox.layout` — ItemTooltip

Tooltip box variant.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 545 265 | Center |  |
|   TextBox | Widget |  | 14 14 516 70 | Top HCenter |  |
|     Text | TextBox | SandText | 4 4 508 62 | Top HCenter |  |
|   ButtonBar | Widget |  | 72 98 450 150 | Top HCenter |  |

### `openmw_interactive_messagebox.layout` — MessageDialog

Interactive (button) message box.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 500 400 | Center |  |
|   message | EditBox | MW_TextEditClient | 10 10 490 20 | Left Top Stretch |  |
|   buttons | Widget |  | 0 0 500 400 | Stretch |  |

### `openmw_interactive_messagebox_notransp.layout` — MessageDialog

Opaque-background variant.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 500 400 | Center |  |
|   message | EditBox | MW_TextEditClient | 10 10 490 20 | Left Top Stretch |  |
|   buttons | Widget |  | 0 0 500 400 | Stretch |  |

### `openmw_inventory_tabs.layout`

Top tab strip (Map/Inventory/Spells...). No dedicated Java screen; tabs ride on the window manager layer.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 800 48 | HStretch Top |  |
|   TabBox | HBox |  | 0 0 800 48 | Center Center | Padding 0 Spacing 0 |
|     (spacer) | Spacer |  |  |  |  |
|     BtnL2Image | ImageBox | ImageBox | 0 0 24 24 | Stretch |  |
|     TabMap | Button | SandTextButton | 0 0 100 48 | Center |  |
|     TabInventory | Button | SandTextButton | 0 0 100 48 | Center |  |
|     TabSpells | Button | SandTextButton | 0 0 100 48 | Center |  |
|     TabStats | Button | SandTextButton | 0 0 100 48 | Center |  |
|     BtnR2Image | ImageBox | ImageBox | 0 0 24 24 | Stretch |  |
|     (spacer) | Spacer |  |  |  |  |

### `openmw_inventory_window.layout` — InventoryWindow

adjustPanes at runtime: left pane takes 2/3 width below 512px window width, 1/3 above; avatar image keeps 0.5 aspect.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window_Pinnable | 0 0 600 300 |  | MinSize 40 40 |
|   LeftPane | Widget |  | 0 0 224 223 | Left Top |  |
|     EncumbranceBar | MWDynamicStat | MW_ChargeBar_Blue | 8 8 212 24 | Left Top HStretch |  |
|     Avatar | Widget | MW_Box | 8 38 212 185 | Left Top Stretch |  |
|       AvatarImage | ImageBox | ImageBox | 3 3 206 158 | Stretch |  |
|       ArmorRating | TextBox | ProgressText | 0 161 212 24 | HStretch Bottom |  |
|   RightPane | Widget |  | 228 0 350 223 | Left Top |  |
|     ItemView | ItemView | MW_ItemView | 0 38 350 185 | Left Top Stretch |  |
|     Categories | HBox |  | 0 6 350 28 | Left Top HStretch |  |
|       BtnL1Image | ImageBox | ImageBox | 0 0 24 24 |  |  |
|       AllButton | AutoSizedButton | MW_Button | 0 0 60 24 |  |  |
|       WeaponButton | AutoSizedButton | MW_Button | 0 0 60 24 |  |  |
|       ApparelButton | AutoSizedButton | MW_Button | 0 0 60 24 |  |  |
|       MagicButton | AutoSizedButton | MW_Button | 0 0 60 24 |  |  |
|       MiscButton | AutoSizedButton | MW_Button | 0 0 60 24 |  |  |
|       BtnR1Image | ImageBox | ImageBox | 0 0 24 24 |  |  |
|       FilterEdit | EditBox | MW_TextBoxEditWithBorder | 0 0 0 23 |  |  |

### `openmw_itemselection_dialog.layout` — ItemSelectionDialog

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 380 285 | Center |  |
|   Label | TextBox | SandText | 8 8 300 18 |  |  |
|   ItemView | ItemView | MW_ItemView | 8 34 355 200 | Left Top Stretch |  |
|   CancelButton | AutoSizedButton | MW_Button | 340 240 24 24 |  |  |

### `openmw_jail_screen.layout` — JailScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 300 48 | Center |  |
|   LoadingText | TextBox | SandText | 16 4 260 18 | Stretch |  |
|   ProgressBar | ScrollBar | MW_ProgressScroll_Loading | 16 26 260 6 |  |  |

### `openmw_journal.layout` — JournalWindowScreen

Book pane (two 240x320 pages) plus options pane (index/topics/quests).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window |  | 0 0 565 390 | Left|Top |  |
|   JImage | ImageBox | ImageBox | -70 0 705 390 | Top|Right |  |
|     (widget) | Widget |  | 70 0 565 390 | Top|Right |  |
|       OptionsBTN | ImageButton | ImageBox | 40 350 64 32 |  |  |
|       PrevPageBTN | ImageButton | ImageBox | 205 350 48 32 |  |  |
|       NextPageBTN | ImageButton | ImageBox | 300 350 48 32 |  |  |
|       PageOneNum | TextBox | NormalText | 150 350 32 16 |  |  |
|       PageTwoNum | TextBox | NormalText | 410 350 32 16 |  |  |
|       CloseBTN | ImageButton | ImageBox | 460 350 48 32 |  |  |
|       JournalBTN | ImageButton | ImageBox | 460 350 64 32 |  |  |
|       LeftBookPage | BookPage | MW_BookPage | 30 22 240 320 |  |  |
|       RightBookPage | BookPage | MW_BookPage | 295 22 240 320 |  |  |
|   OptionsOverlay | ImageBox | ImageBox | 293 0 386 350 |  |  |
|     LeftTopicIndex | BookPage | MW_BookPage | 20 10 92 260 |  |  |
|     CenterTopicIndex | BookPage | MW_BookPage | 75 10 92 260 |  |  |
|     RightTopicIndex | BookPage | MW_BookPage | 130 10 92 260 |  |  |
|     ShowActiveBTN | ImageButton | ImageBox | 76 15 96 32 |  |  |
|     ShowAllBTN | ImageButton | ImageBox | 83 15 72 32 |  |  |
|     TopicsList | MWList | MW_QuestList | 8 40 226 212 | Right VStretch |  |
|     QuestsList | MWList | MW_QuestList | 8 40 226 212 | Right VStretch |  |
|     TopicsBTN | ImageButton | ImageBox | 20 265 56 32 |  |  |
|     QuestsBTN | ImageButton | ImageBox | 130 265 56 32 |  |  |
|     CancelBTN | ImageButton | ImageBox | 92 290 56 32 |  |  |

### `openmw_levelup_dialog.layout` — LevelUpScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_Dialog | 0 0 0 0 | Center | Padding 10 Spacing 8 |
|   (widget) | Widget | MW_Box | 28 14 391 198 |  |  |
|     ClassImage | ImageBox | ImageBox | 4 4 383 190 |  |  |
|   LevelText | AutoSizedTextBox | SandText | 28 218 391 24 |  |  |
|   LevelDescription | AutoSizedEditBox | SandText | 36 280 391 24 |  |  |
|   Coins | Widget |  | 0 0 150 16 |  |  |
|   AssignWidget | ScrollView | MW_ScrollView | 0 280 420 84 |  |  |
|   (hbox) | HBox |  | 0 0 330 24 |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     OkButton | AutoSizedButton | MW_Button | 0 0 0 24 |  |  |

### `openmw_loading_screen.layout` — LoadingScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Widget |  | 0 0 300 300 | Stretch |  |
|   LoadingBox | Window | MW_Dialog | 0 245 300 48 | Bottom HCenter |  |
|     LoadingText | TextBox | SandText | 16 5 260 18 | Stretch |  |
|     ProgressBar | ScrollBar | MW_ProgressScroll_Loading | 16 26 260 6 | Top HCenter |  |
| Scene | BackgroundImage | ImageBox | 0 0 300 300 | Stretch |  |
| Splash | BackgroundImage | ImageBox | 0 0 300 300 | Stretch |  |

### `openmw_magicselection_dialog.layout` — MagicSelectionScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 330 370 | Center |  |
|   (textbox) | TextBox | SandText | 8 8 292 24 |  |  |
|   MagicList | SpellView | MW_SpellView | 8 38 306 285 | Left Top Stretch |  |
|   CancelButton | AutoSizedButton | MW_Button | 284 330 32 24 | Right Bottom |  |

### `openmw_mainmenu.layout` — MainMenuScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Widget |  | 0 0 300 300 |  |  |
|   VersionText | EditBox | MW_TextBoxEdit | 0 250 280 50 | Bottom Right |  |

### `openmw_map_window.layout` — MapScreen

Global/local map views (GlobalMapView, LocalMapView).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window_Pinnable | 0 0 300 300 |  | MinSize 40 40 |
|   LocalMap | ScrollView | MW_MapView | 0 0 284 264 | Stretch |  |
|     CompassLocal | ImageBox | RotatingSkin | 0 0 32 32 | Top Left |  |
|     EventBoxLocal | Button |  | 0 0 1 1 | Stretch |  |
|   GlobalMap | ScrollView | MW_MapView | 0 0 284 264 | Stretch |  |
|     GlobalMapImage | ImageBox | ImageBox | 0 0 1 1 | Stretch |  |
|       GlobalMapOverlay | ImageBox | ImageBox | 0 0 1 1 | Stretch |  |
|     CompassGlobal | ImageBox | RotatingSkin | 0 0 32 32 | Top Left |  |
|     EventBoxGlobal | Button |  | 0 0 1 1 | Stretch |  |
|   WorldButton | AutoSizedButton | MW_Button | 213 233 61 22 | Bottom Right |  |

### `openmw_merchantrepair.layout` — MerchantRepairScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 420 250 | Center |  |
|   (textbox) | TextBox | NormalText | 0 3 412 24 | Right Top |  |
|   (textbox) | TextBox | SandText | 6 22 412 24 | Right Top |  |
|   (widget) | Widget | MW_Box | 6 42 400 165 | Left Stretch |  |
|     RepairView | ScrollView | MW_ScrollView | 4 3 381 145 | Left Top Stretch |  |
|   PlayerGold | TextBox | SandText | 6 212 300 24 | Right Top |  |
|   OkButton | AutoSizedButton | MW_Button | 350 212 56 24 | Right Top |  |

### `openmw_messagebox.layout` — MessageDialog

Plain message box.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | HUD_Box | 0 0 0 0 |  | Padding 10 |
|   message | AutoSizedEditBox | MW_TextEditClient | 0 0 300 0 | Left Top |  |

### `openmw_persuasion_dialog.layout` — PersuasionScreen

Opened from the dialogue window.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 220 192 | Center |  |
|   (textbox) | TextBox | NormalText | 0 4 220 24 | HCenter Top |  |
|   ActionsBox | Widget | MW_Box | 8 32 196 114 | Stretch Top |  |
|     AdmireButton | AutoSizedButton | SandTextButton | 4 0 0 18 |  |  |
|     IntimidateButton | AutoSizedButton | SandTextButton | 4 18 0 18 |  |  |
|     TauntButton | AutoSizedButton | SandTextButton | 4 36 0 18 |  |  |
|     Bribe10Button | AutoSizedButton | SandTextButton | 4 54 0 18 |  |  |
|     Bribe100Button | AutoSizedButton | SandTextButton | 4 72 0 18 |  |  |
|     Bribe1000Button | AutoSizedButton | SandTextButton | 4 90 0 18 |  |  |
|   GoldLabel | AutoSizedTextBox | SandText | 8 158 102 24 | Left Bottom |  |
|   CancelButton | AutoSizedButton | MW_Button | 204 154 0 24 | Right Bottom |  |

### `openmw_postprocessor_hud.layout`

Post-processing debug HUD art. No Java screen.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 500 500 | Stretch | MinSize 600 600 |
|   TabControl | TabControl | TabControl_NoBorder | 8 8 468 450 | Stretch |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText | 440 8 50 50 | Top Right |  |
|     Layout | VBox |  | 0 0.02 1 0.98 | Stretch | Padding 0 Spacing 8 |
|       (widget) | Widget |  | 0 0 0 300 |  |  |
|         (hbox) | HBox |  | 0 0 1 1 | Stretch |  |
|           (widget) | Widget |  |  |  |  |
|             (vbox) | VBox |  | 0 0 1 1 | Stretch |  |
|               (autosizedtextbox) | AutoSizedTextBox | NormalText | 0 0 50 50 | Top Right |  |
|               Filter | EditBox | MW_TextBoxEditWithBorder | 0 0 0 28 |  |  |
|               InactiveList | ListWrapper | MW_List |  |  |  |
|           (vbox) | VBox |  | 0 0 1 1 |  |  |
|             ButtonActivate | AutoSizedButton | MW_Button |  |  |  |
|               (widget) | Widget | MW_ArrowRight | 0 0 12 12 | Center |  |
|             ButtonDeactivate | AutoSizedButton | MW_Button |  |  |  |
|               (widget) | Widget | MW_ArrowLeft | 0 0 12 12 | Center |  |
|             (widget) | Widget |  | 0 0 15 25 |  |  |
|             ButtonUp | AutoSizedButton | MW_Button |  |  |  |
|               (widget) | Widget | MW_ArrowUp | 0 0 12 12 | Center |  |
|             ButtonDown | AutoSizedButton | MW_Button |  |  |  |
|               (widget) | Widget | MW_ArrowDown | 0 0 12 12 | Center |  |
|           (widget) | Widget |  |  |  |  |
|             (vbox) | VBox |  | 0 0 1 1 | Stretch |  |
|               (autosizedtextbox) | AutoSizedTextBox | NormalText | 0 0 50 50 | Top Right |  |
|               ActiveList | ListWrapper | MW_List |  |  |  |
|       (widget) | Widget | MW_Box |  |  |  |
|         (vbox) | VBox |  | 0 0 1 1 | Stretch | Padding 14 |
|           ConfigLayout | ScrollView | MW_ScrollView | 0 0 1 1 | Stretch |  |

### `openmw_quickkeys_menu.layout` — QuickKeysScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 380 224 | Center |  |
|   (textbox) | TextBox | SandText | 8 7 356 18 |  |  |
|   InstructionLabel | EditBox | SandText | 23 26 354 18 | Left Top VStretch |  |
|   (widget) | Widget |  | 20 49 332 128 | Left Bottom HCenter |  |
|     QuickKey1 | ItemWidget | MW_ItemIconBox | 0 0 60 60 |  |  |
|     QuickKey2 | ItemWidget | MW_ItemIconBox | 68 0 60 60 |  |  |
|     QuickKey3 | ItemWidget | MW_ItemIconBox | 136 0 60 60 |  |  |
|     QuickKey4 | ItemWidget | MW_ItemIconBox | 204 0 60 60 |  |  |
|     QuickKey5 | ItemWidget | MW_ItemIconBox | 272 0 60 60 |  |  |
|     QuickKey6 | ItemWidget | MW_ItemIconBox | 0 68 60 60 |  |  |
|     QuickKey7 | ItemWidget | MW_ItemIconBox | 68 68 60 60 |  |  |
|     QuickKey8 | ItemWidget | MW_ItemIconBox | 136 68 60 60 |  |  |
|     QuickKey9 | ItemWidget | MW_ItemIconBox | 204 68 60 60 |  |  |
|     QuickKey10 | ItemWidget | MW_ItemIconBox | 272 68 60 60 |  |  |
|   OKButton | AutoSizedButton | MW_Button | 330 185 32 24 | Right Bottom |  |

### `openmw_quickkeys_menu_assign.layout` — QuickKeysScreen

Assign mode of the same screen.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_DialogNoTransp | 0 0 16 154 |  |  |
|   Label | TextBox | SandText | 8 8 0 18 |  |  |
|   ItemButton | Button | MW_Button | 8 28 0 24 |  |  |
|   MagicButton | Button | MW_Button | 8 56 0 24 |  |  |
|   UnassignButton | Button | MW_Button | 8 84 0 24 |  |  |
|   CancelButton | Button | MW_Button | 8 112 0 24 |  |  |

### `openmw_recharge_dialog.layout` — RechargeScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_Dialog | 0 0 330 385 | Center | Padding 8 Spacing 8 |
|   Label | AutoSizedTextBox | SandText |  |  |  |
|   Box | ItemChargeView | MW_ItemChargeView |  | Left Stretch |  |
|   (hbox) | HBox |  |  |  |  |
|     GemIcon | ItemWidget | MW_ItemIconBox | 0 0 44 44 |  |  |
|     GemBox | HBox |  |  |  |  |
|       ChargeLabel | AutoSizedTextBox | SandText |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_repair.layout` — RepairScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_Dialog | 0 0 330 385 | Center | Padding 8 Spacing 8 |
|   Label | AutoSizedTextBox | SandText |  |  |  |
|   RepairBox | ItemChargeView | MW_ItemChargeView |  | Left Stretch |  |
|   (hbox) | HBox |  |  |  |  |
|     ToolIcon | ItemWidget | MW_ItemIconBox | 0 0 44 44 |  |  |
|     ToolBox | HBox |  |  |  |  |
|       (vbox) | VBox |  |  |  |  |
|         UsesLabel | AutoSizedTextBox | SandText |  |  |  |
|         QualityLabel | AutoSizedTextBox | SandText |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_savegame_dialog.layout` — SaveGameScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_DialogNoTransp | 0 0 600 400 | Center | Padding 8 Spacing 8 |
|   SelectCharacter | ComboBox | MW_ComboBox | 0 0 0 24 |  |  |
|   (hbox) | HBox |  |  |  | Spacing 8 |
|     (vbox) | VBox |  |  |  | Spacing 8 |
|       SaveList | ListBox | MW_List | 0 0 200 200 |  |  |
|     (vbox) | VBox |  |  |  | Spacing 8 |
|       (widget) | Widget | MW_Box | 0 0 263 137 |  |  |
|         Screenshot | ImageBox | ImageBox | 2 2 259 133 |  |  |
|       CellName | AutoSizedEditBox | NormalText | 0 0 263 0 |  |  |
|       InfoText | AutoSizedEditBox | SandText | 0 0 263 0 |  |  |
|   (hbox) | HBox |  |  |  | Spacing 4 |
|     DeleteButton | AutoSizedButton | MW_Button |  |  |  |
|     SaveNameEdit | EditBox | MW_TextEdit |  |  |  |
|     OkButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_screen_fader.layout` — ScreenFader

Full-screen fade layer.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | ImageBox | ImageBox | 0 0 300 200 | Stretch |  |

### `openmw_screen_fader_hit.layout` — ScreenFader

Hit-test layer of the fader.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | ImageBox | ImageBox | 0 0 300 200 | Stretch |  |

### `openmw_scroll.layout` — BookWindowScreen

Scroll variant of the book window (single column, CanvasSize scrolling).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window |  | 0 0 512 372 |  |  |
|   ScrollImage | ImageBox | ImageBox | 0 0 1 1 |  |  |
|     TakeButton | ImageButton | ImageBox | 12 14 128 32 |  |  |
|     CloseButton | ImageButton | ImageBox | 415 20 128 32 |  |  |
|     TextView | ScrollView | MW_ScrollView | 60 84 410 235 |  | CanvasSize 410 900 |

### `openmw_settings_window.layout` — SettingsScreen

Upstream file has a duplicate attribute on one widget; parsed leniently here.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 400 485 |  | MinSize 640 550 |
|   SettingsTab | TabControl | TabControl | 8 8 368 405 | Stretch |  |
|     (tabitem) | TabItem |  |  |  |  |
|       (widget) | Widget |  | 4 4 352 54 | Left Top HStretch |  |
|         (textbox) | TextBox | NormalText | 0 0 352 16 | Left Top |  |
|         (scrollbar) | ScrollBar | MW_HScroll | 0 20 352 14 | Left Top HStretch |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Left Top |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Right Top |  |
|       (widget) | Widget |  | 4 64 352 54 | Left Top HStretch |  |
|         (textbox) | TextBox | NormalText | 0 0 352 16 | Left Top |  |
|         (scrollbar) | ScrollBar | MW_HScroll | 0 20 352 14 | Left Top HStretch |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Left Top |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Right Top |  |
|       (widget) | Widget |  | 4 124 352 54 | Left Top HStretch |  |
|         DifficultyText | TextBox | NormalText | 0 0 352 16 | Left Top |  |
|         (scrollbar) | ScrollBar | MW_HScroll | 0 20 352 14 | Left Top HStretch |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Left Top |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Right Top |  |
|       (widget) | Widget |  | 4 184 400 54 | Left Top HStretch |  |
|         ActorProcessingText | TextBox | NormalText | 0 0 400 16 | Left Top |  |
|         (scrollbar) | ScrollBar | MW_HScroll | 0 20 352 14 | Left Top HStretch |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Left Top |  |
|         (textbox) | TextBox | SandText | 0 38 352 16 | Right Top |  |
|       (hbox) | HBox |  | 4 250 340 28 |  |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 95 16 | Left Top |  |
|       (hbox) | HBox |  | 4 280 340 28 |  |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 89 16 | Left Top |  |
|       (hbox) | HBox |  | 4 310 340 28 |  |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 71 16 | Left Top |  |
|       (hbox) | HBox |  | 4 340 340 28 |  |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 80 16 | Left Top |  |
|     (tabitem) | TabItem |  |  |  |  |
|       (textbox) | TextBox | NormalText | 4 4 352 18 | Left Top |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 28 352 18 | HStretch Top |  |
|       (textbox) | TextBox | NormalText | 4 54 352 18 | Left Top |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 78 352 18 | HStretch Top |  |
|       (textbox) | TextBox | NormalText | 4 104 352 18 | Left Top |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 128 352 18 | HStretch Top |  |
|       (textbox) | TextBox | NormalText | 4 154 352 18 | Left Top |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 178 352 18 | HStretch Top |  |
|       (textbox) | TextBox | NormalText | 4 204 352 18 | Left Top |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 228 352 18 | HStretch Top |  |
|     (tabitem) | TabItem |  |  |  |  |
|       (hbox) | HBox |  | 4 4 360 28 |  | Padding 0 Spacing 4 |
|         KeyboardButton | AutoSizedButton | MW_Button |  |  |  |
|         ControllerButton | AutoSizedButton | MW_Button |  |  |  |
|       (widget) | Widget | MW_Box | 4 38 352 154 | Stretch |  |
|         ControlsBox | ScrollView | MW_ScrollView | 4 4 344 146 | Stretch |  |
|       ResetControlsButton | AutoSizedButton | MW_Button | 4 198 137 24 | Left Bottom |  |
|       (hbox) | HBox |  | 4 228 600 28 | Left Bottom |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 56 4 78 16 | Left Bottom |  |
|       (textbox) | TextBox | NormalText | 4 258 352 18 | Left Bottom |  |
|       (scrollbar) | ScrollBar | MW_HScroll | 4 282 352 18 | HStretch Bottom |  |
|       (textbox) | TextBox | SandText | 4 306 352 18 | Left Bottom |  |
|       (textbox) | TextBox | SandText | 4 306 352 18 | Right Bottom |  |
|       (hbox) | HBox |  | 4 328 352 28 | Left Bottom |  |
|         (autosizedbutton) | AutoSizedButton | MW_Button | 0 0 24 24 | Left Bottom |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 78 16 | Left Bottom |  |
|     (tabitem) | TabItem |  |  |  |  |
|       (tabcontrol) | TabControl | TabControlInner | 4 4 352 390 | Stretch |  |
|         (tabitem) | TabItem |  |  |  |  |
|           ResolutionList | ListBox | MW_List | 0 4 195 225 | Left Top |  |
|           (textbox) | TextBox | NormalText | 207 4 250 18 | Left Top |  |
|           (hbox) | HBox |  | 207 24 400 24 |  |  |
|             WindowModeList | ComboBox | MW_ComboBox | 0 0 200 24 | Left Top |  |
|           (textbox) | TextBox | NormalText | 207 54 250 18 | Left Top |  |
|           (hbox) | HBox |  | 207 74 400 28 |  |  |
|             VSyncModeList | ComboBox | MW_ComboBox | 0 0 200 24 | Left Top |  |
|           (hbox) | HBox |  | 207 108 300 28 |  |  |
|             WindowBorderButton | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|             (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 48 16 | Left Top |  |
|           (hbox) | HBox |  | 207 142 300 28 |  |  |
|             WindowBorderButton | AutoSizedButton | MW_Button | 0 0 24 24 | Left Top |  |
|             (autosizedtextbox) | AutoSizedTextBox | SandText | 28 4 48 16 | Left Top |  |
|           (autosizedtextbox) | AutoSizedTextBox | SandText | 207 174 300 32 | Left Top |  |
|           WindowModeHint | AutoSizedTextBox | SandText | 207 216 300 32 | Left Top |  |
|           FovText | TextBox | NormalText | 0 238 352 18 | Left Top |  |
|           (scrollbar) | ScrollBar | MW_HScroll | 0 262 352 18 | HStretch Top |  |
|           (textbox) | TextBox | SandText | 0 286 352 18 | Left Top |  |
|           (textbox) | TextBox | SandText | 0 286 352 18 | Right Top |  |
|           GammaText | TextBox | NormalText | 0 308 352 18 | Left Top |  |
|           GammaSlider | ScrollBar | MW_HScroll | 0 332 352 18 | HStretch Top |  |
|           GammaTextDark | TextBox | SandText | 0 356 352 18 | Left Top |  |
|           GammaTextLight | TextBox | SandText | 0 356 352 18 | Right Top |  |
|         (tabitem) | TabItem |  |  |  |  |
|           (autosizedtextbox) | AutoSizedTextBox | NormalText |  | Left Top |  |
|           TextureFilteringButton | ComboBox | MW_ComboBox | 0 28 200 24 | Left Top |  |
|           AnisotropyLabel | AutoSizedTextBox | NormalText | 0 58 200 18 |  |  |
|           (scrollbar) | ScrollBar | MW_HScroll | 0 80 352 18 | HStretch Top |  |
|           RenderDistanceLabel | AutoSizedTextBox | NormalText | 0 104 0 18 | Left Top |  |
|           RenderingDistanceSlider | ScrollBar | MW_HScroll | 0 126 352 18 | HStretch Top |  |
|           LargeRenderingDistanceSlider | ScrollBar | MW_HScroll | 0 126 352 18 | HStretch Top |  |
|           (textbox) | TextBox | SandText | 0 148 352 18 | Left Top |  |
|           (textbox) | TextBox | SandText | 0 148 352 18 | Right Top |  |
|         (tabitem) | TabItem |  |  |  |  |
|           (vbox) | VBox |  | 0 0 1 1 | Stretch |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               WaterRefractionButton | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               SunlightScatteringButton | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               WobblyShoresButton | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|               (spacer) | Spacer |  |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               WaterTextureSize | ComboBox | MW_ComboBox | 0 0 200 24 | Left Top |  |
|               (spacer) | Spacer |  |  |  |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|               (spacer) | Spacer |  |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               WaterReflectionDetail | ComboBox | MW_ComboBox | 0 0 200 24 | Left Top |  |
|               (spacer) | Spacer |  |  |  |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|               (spacer) | Spacer |  |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               WaterRainRippleDetail | ComboBox | MW_ComboBox | 0 0 200 24 | Left Top |  |
|               (spacer) | Spacer |  |  |  |  |
|         (tabitem) | TabItem |  |  |  |  |
|           (vbox) | VBox |  | 0 0 1 1 | Stretch |  |
|             (widget) | Widget |  | 0 0 0 60 | Top HStretch |  |
|               (textbox) | TextBox | NormalText | 0 4 250 18 | Left Top |  |
|               LightingMethodButton | ComboBox | MW_ComboBox | 0 28 250 24 | Left Top |  |
|               MaxLightsText | TextBox | NormalText | 258 4 350 18 | Left Top |  |
|               (scrollbar) | ScrollBar |  | 0 0 0 0 |  |  |
|               MaxLights | ComboBox | MW_ComboBox | 258 28 250 24 | Left Top |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               (autosizedbutton) | AutoSizedButton | MW_Button |  |  |  |
|               (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|             (widget) | Widget |  | 0 0 0 0 | Top Left HStretch |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               MaxLightDistanceText | TextBox | NormalText | 0 0 1 1 | Stretch |  |
|             (scrollbar) | ScrollBar | MW_HScroll | 0 0 0 18 | HStretch Top |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               LightFadeMultiplierText | TextBox | NormalText | 0 0 1 1 | Stretch |  |
|             (scrollbar) | ScrollBar | MW_HScroll | 0 0 0 18 | HStretch Top |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               BoundingSphereMultText | TextBox | NormalText | 0 0 1 1 | Stretch |  |
|             (scrollbar) | ScrollBar | MW_HScroll | 0 0 0 18 | HStretch Top |  |
|             (widget) | Widget |  | 0 0 0 18 | Top Left HStretch |  |
|               MinimumBrightnessText | TextBox | NormalText | 0 0 1 1 | Stretch |  |
|             (scrollbar) | ScrollBar | MW_HScroll | 0 0 0 18 | HStretch Top |  |
|             (widget) | Widget |  | 0 0 0 8 | Top Left HStretch |  |
|             (hbox) | HBox |  |  | Stretch |  |
|               LightsResetButton | AutoSizedButton | MW_Button |  |  |  |
|               (spacer) | Spacer |  |  |  |  |
|     (tabitem) | TabItem |  |  |  |  |
|       ScriptDisabled | EditBox | SandText | 0 0 1 1 | HStretch Top |  |
|       (hbox) | HBox |  | 0 0 1 0.99 | Stretch | Padding 0 Spacing 0 |
|         (vbox) | VBox |  |  | Left VStretch |  |
|           ScriptFilter | EditBox | MW_TextEdit | 0 0 300 28 |  |  |
|           ScriptList | ListBox | MW_List |  | Left VStretch |  |
|         ScriptBox | Widget |  |  | Stretch |  |
|           ScriptView | ScrollView | MW_ScrollViewVH |  | Stretch |  |
|             ScriptAdapter | LuaAdapter |  |  |  |  |
|     (tabitem) | TabItem |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | SandText | 4 4 300 32 | Left Top |  |
|       (textbox) | TextBox | NormalText | 4 28 250 18 | Left Top |  |
|       PrimaryLanguage | ComboBox | MW_ComboBox | 4 52 250 24 | Left Top |  |
|       (textbox) | TextBox | NormalText | 262 28 250 18 | Left Top |  |
|       SecondaryLanguage | ComboBox | MW_ComboBox | 262 52 250 24 | Left Top |  |
|       (hbox) | HBox |  | 4 84 500 32 |  |  |
|         GmstOverridesL10nButton | AutoSizedButton | MW_Button |  |  |  |
|         (autosizedtextbox) | AutoSizedTextBox | SandText |  |  |  |
|   OkButton | AutoSizedButton | MW_Button | 320 420 56 24 | Right Bottom |  |

### `openmw_spell_buying_window.layout` — SpellBuyingScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 450 290 | Center |  |
|   (textbox) | TextBox | NormalText | 0 6 442 18 | Center Top |  |
|   (textbox) | TextBox | SandText | 6 25 450 18 | Right Top |  |
|   (widget) | Widget | MW_Box | 6 42 430 205 | Left Stretch |  |
|     SpellsView | ScrollView | MW_ScrollView | 4 3 425 197 | Left Top Stretch |  |
|   PlayerGold | TextBox | SandText | 6 253 24 24 | Right Top |  |
|   CancelButton | AutoSizedButton | MW_Button | 376 253 60 24 | Right Top |  |

### `openmw_spell_window.layout` — SpellListScreen

Powers/spells/scrolls list (the tracked `spells` window).

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window_Pinnable | 0 0 300 600 |  | MinSize 40 40 |
|   (widget) | Widget | MW_Box | 8 8 268 23 | Left Top HStretch |  |
|     EffectsBox | Widget |  | 2 1 264 20 | Left Top Stretch |  |
|   SpellView | SpellView | MW_SpellView | 8 38 268 490 | Left Top Stretch |  |
|   (hbox) | HBox |  | 8 535 268 23 | Right Bottom HStretch |  |
|     (spacer) | Spacer |  |  |  |  |
|     DeleteSpellButton | AutoSizedButton | MW_Button | 8 535 0 23 | Right Bottom |  |
|   FilterEdit | EditBox | MW_TextBoxEditWithBorder | 8 535 268 23 | Left Bottom HStretch |  |

### `openmw_spellcreation_dialog.layout` — SpellCreationScreen

Uses openmw_edit_effect for effect rows.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 560 394 | Center |  |
|   (hbox) | HBox |  | 12 12 250 30 |  |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|     NameEdit | EditBox | MW_TextEdit | 0 0 30 30 |  |  |
|     (widget) | Widget |  |  |  |  |
|   (textbox) | TextBox | NormalText | 280 0 300 24 |  |  |
|   MagickaCost | TextBox | SandText | 280 0 258 24 |  |  |
|   (textbox) | TextBox | NormalText | 280 24 300 24 |  |  |
|   SuccessChance | TextBox | SandText | 280 24 258 24 |  |  |
|   (textbox) | TextBox | NormalText | 12 48 300 24 |  |  |
|   AvailableEffects | MWList | MW_SimpleList | 12 76 202 269 |  |  |
|   (textbox) | TextBox | NormalText | 226 48 300 24 |  |  |
|   (widget) | Widget | MW_Box | 226 76 316 269 |  |  |
|     UsedEffects | ScrollView | MW_ScrollViewH | 4 4 308 261 |  |  |
|   (hbox) | HBox |  | 0 336 558 60 |  | Padding 16 |
|     PlayerGoldTextBox | AutoSizedTextBox | NormalText |  |  |  |
|     PlayerGold | AutoSizedTextBox | SandText |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText |  |  |  |
|     PriceLabel | AutoSizedTextBox | SandText |  |  |  |
|     BuyButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_stats_window.layout` — CharacterScreen

The tracked `stats` window: level/race/class, attributes, skills.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window_Pinnable | 0 0 500 342 |  | MinSize 244 114 |
|   LeftPane | Widget |  | 0 0 220 342 |  |  |
|     (widget) | Widget | MW_Box | 8 8 212 62 | Left Top HStretch |  |
|       Health | Widget |  | 4 4 204 18 | Left Top HStretch |  |
|         Health_str | TextBox | NormalText | 0 0 70 18 | Left Top HStretch |  |
|         HBar | ProgressBar | MW_Progress_Red | 74 0 130 18 | Right Top |  |
|           HBarT | TextBox | ProgressText | 0 0 130 14 | Right VCenter |  |
|       Magicka | Widget |  | 4 22 204 18 | Left Top HStretch |  |
|         Magicka_str | TextBox | NormalText | 0 0 70 18 | Left Top HStretch |  |
|         MBar | ProgressBar | MW_Progress_Blue | 74 0 130 18 | Right Top |  |
|           MBarT | TextBox | ProgressText | 0 0 130 14 | Right VCenter |  |
|       Fatigue | Widget |  | 4 40 204 18 | Left Top HStretch |  |
|         Fatigue_str | TextBox | NormalText | 0 0 70 18 | Left Top HStretch |  |
|         FBar | ProgressBar | MW_Progress_Green | 74 0 130 18 | Right Top |  |
|           FBarT | TextBox | ProgressText | 0 0 130 14 | Right VCenter |  |
|     (widget) | Widget | MW_Box | 8 78 212 62 | Top HStretch |  |
|       (hbox) | HBox |  | 4 4 204 18 | Top HStretch |  |
|         Level_str | AutoSizedTextBox | NormalText | 0 0 200 18 | Left Top |  |
|         LevelText | TextBox | SandTextRight | 200 0 40 18 | Right Top |  |
|       (hbox) | HBox |  | 4 24 204 18 | Top HStretch |  |
|         Race_str | AutoSizedTextBox | NormalText | 0 0 95 18 | Left Top |  |
|         RaceText | TextBox | SandTextRight | 104 0 200 18 | Left Top |  |
|       (hbox) | HBox |  | 4 42 204 18 | Top HStretch |  |
|         Class_str | AutoSizedTextBox | NormalText | 0 0 95 18 | Left Top |  |
|         ClassText | TextBox | SandTextRight | 104 0 200 18 | Left Top |  |
|     (widget) | Widget | MW_Box | 8 148 212 152 | Left Top Stretch |  |
|       AttributeView | Widget |  | 4 4 204 144 | Left Top Stretch |  |
|   RightPane | Widget |  | 220 0 280 342 |  |  |
|     Skills | Widget | MW_Box | 8 8 248 292 | Left Stretch |  |
|       SkillView | ScrollView | MW_ScrollView | 4 4 240 284 | Left Top Stretch |  |

### `openmw_text_input.layout` — TextInputDialog

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 320 97 | Center |  |
|   LabelT | TextBox | ProgressText | 6 6 300 18 | Left Top |  |
|   TextEdit | EditBox | MW_TextEdit | 6 28 300 30 | Left Top |  |
|   OKButton | AutoSizedButton | MW_Button | 264 60 42 23 |  |  |

### `openmw_tooltips.layout` — ItemTooltip

Main tooltip layout.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Widget |  | 0 0 300 300 |  |  |
|   DynamicToolTipBox | Widget | HUD_Box_NoTransp | 0 0 300 300 | Stretch |  |
|   TextToolTipOneLine | VBox | HUD_Box_NoTransp | 0 0 300 300 | Stretch | Padding 8 |
|     TextOneLine | AutoSizedTextBox | SandText | 8 8 284 284 | Left Top |  |
|   TextToolTip | VBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 6 |
|     Text | AutoSizedEditBox | SandText | 8 8 268 0 | Left Top |  |
|   FactionToolTip | VBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 8 |
|     FactionText | AutoSizedEditBox | SandText | 8 8 436 0 | Left Top |  |
|   RaceToolTip | VBox | HUD_Box_NoTransp | 0 0 0 56 | Stretch | Padding 8 Spacing 8 |
|     CenteredCaption | AutoSizedTextBox | NormalText | 8 8 0 18 | Left Top |  |
|     CenteredCaptionText | AutoSizedEditBox | SandText | 8 30 430 18 | Left Top |  |
|   SpecializationToolTip | VBox | HUD_Box_NoTransp | 0 0 0 56 | Stretch | Padding 8 |
|     Caption | AutoSizedTextBox | NormalText | 8 8 140 18 | Left Top |  |
|     ColumnText | AutoSizedEditBox | SandText | 0 30 140 18 | Left Top |  |
|   ClassToolTip | VBox | HUD_Box_NoTransp | 0 0 0 78 | Stretch | Padding 8 Spacing 8 |
|     ClassName | AutoSizedTextBox | NormalText | 8 8 0 18 | Left Top HStretch |  |
|     ClassDescription | AutoSizedEditBox | SandText | 8 30 430 18 | Left Top |  |
|     ClassSpecialisation | AutoSizedTextBox | SandText | 8 52 0 18 | Left Bottom |  |
|   HandToHandToolTip | HBox | HUD_Box_NoTransp | 0 0 300 300 | Stretch | Padding 6 |
|     (vbox) | VBox |  |  |  |  |
|       HandToHandImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       (spacer) | Spacer |  |  |  |  |
|     HandToHandText | AutoSizedTextBox | SandText | 44 8 248 284 | Left Top |  |
|   HealthToolTip | HBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 14 Spacing 8 |
|     (vbox) | VBox |  |  |  |  |
|       HealthImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       (spacer) | Spacer |  |  |  |  |
|     HealthDescription | AutoSizedEditBox | SandText | 44 8 392 0 | Left Top |  |
|   AttributeToolTip | VBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 8 Spacing 8 |
|     (hbox) | HBox |  |  |  | Spacing 8 |
|       AttributeImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       AttributeName | AutoSizedTextBox | NormalText | 44 8 0 32 | Left Top |  |
|     AttributeDescription | AutoSizedEditBox | SandText | 8 44 436 248 | Left Top |  |
|   SkillToolTip | VBox | HUD_Box_NoTransp | 0 0 0 98 | Stretch | Padding 8 |
|     (hbox) | HBox |  |  |  | Spacing 8 |
|       SkillImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       (vbox) | VBox |  |  |  |  |
|         SkillName | AutoSizedTextBox | NormalText | 44 8 0 16 | Left Top |  |
|         SkillAttribute | AutoSizedTextBox | SandText | 44 24 0 16 | Left Top |  |
|     (widget) | Widget |  | 0 0 0 2 | Left Top |  |
|     SkillDescription | AutoSizedEditBox | SandText | 8 44 430 0 | Left Top |  |
|     (widget) | Widget |  | 0 0 0 2 | Left Top |  |
|     SkillMaxed | AutoSizedTextBox | SandText | 8 48 200 18 | Left Bottom |  |
|     SkillProgressVBox | VBox |  |  |  |  |
|       (autosizedtextbox) | AutoSizedTextBox | NormalText | 8 48 200 18 | Left Bottom |  |
|       SkillProgress | ProgressBar | MW_Progress_Red | 50 70 200 20 | HCenter Bottom |  |
|         SkillProgressText | TextBox | ProgressText | 0 0 200 16 | Stretch |  |
|   SkillNoProgressToolTip | VBox | HUD_Box_NoTransp | 0 0 0 52 | Stretch | Padding 8 |
|     (hbox) | HBox |  |  |  | Spacing 8 |
|       SkillNoProgressImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       (vbox) | VBox |  |  |  |  |
|         SkillNoProgressName | AutoSizedEditBox | NormalText | 44 8 0 16 | Left Top |  |
|         SkillNoProgressAttribute | AutoSizedTextBox | SandText | 44 24 0 16 | Left Top |  |
|     (widget) | Widget |  | 0 0 0 2 | Left Top |  |
|     SkillNoProgressDescription | AutoSizedEditBox | SandText | 8 44 430 0 | Left Top |  |
|   LevelToolTip | VBox | HUD_Box_NoTransp | 0 0 300 58 | HStretch | Padding 8 |
|     (autosizedtextbox) | AutoSizedTextBox | NormalText | 8 8 284 18 | Left Top |  |
|     LevelProgress | ProgressBar | MW_Progress_Red | 50 30 180 20 | HCenter Bottom |  |
|       LevelProgressText | TextBox | ProgressText | 0 0 180 20 | HCenter |  |
|     LevelDetailText | AutoSizedTextBox | SandText | 0 0 0 0 | Left Top |  |
|   BirthSignToolTip | VBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 10 |
|     (widget) | Widget | MW_Box | 18 13 263 137 | Top HCenter |  |
|       BirthSignImage | ImageBox | ImageBox | 2 2 259 133 | Top |  |
|     BirthSignName | AutoSizedTextBox | NormalText |  | Top |  |
|     BirthSignDescription | AutoSizedEditBox | SandText | 0 0 400 100 | Top |  |
|     BirthSignAbilities | AutoSizedTextBox | NormalText |  | Top |  |
|     BirthSignPowers | AutoSizedTextBox | NormalText |  | Top |  |
|     BirthSignSpells | AutoSizedTextBox | NormalText |  | Top |  |
|   MagicEffectToolTip | VBox | HUD_Box_NoTransp | 0 0 0 0 | Stretch | Padding 8 |
|     (hbox) | HBox |  |  |  | Spacing 8 |
|       MagicEffectImage | ImageBox | ImageBox | 8 8 32 32 | Left Top |  |
|       (vbox) | VBox |  |  |  |  |
|         MagicEffectName | AutoSizedTextBox | NormalText | 44 8 404 16 | Left Top |  |
|         MagicEffectSchool | AutoSizedTextBox | SandText | 44 24 404 16 | Left Top |  |
|     MagicEffectDescription | AutoSizedEditBox | SandText | 8 44 436 0 | Left Top |  |

### `openmw_trade_window.layout` — BarterScreen

Merchant stock left, player items right, offer piles below.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Window | 0 0 600 360 |  | MinSize 428 245 |
|   Categories | HBox |  | 8 8 566 24 | Left Top HStretch |  |
|     BtnL1Image | ImageBox | ImageBox | 0 0 24 24 |  |  |
|     AllButton | AutoSizedButton | MW_Button |  |  |  |
|     WeaponButton | AutoSizedButton | MW_Button |  |  |  |
|     ApparelButton | AutoSizedButton | MW_Button |  |  |  |
|     MagicButton | AutoSizedButton | MW_Button |  |  |  |
|     MiscButton | AutoSizedButton | MW_Button |  |  |  |
|     BtnR1Image | ImageBox | ImageBox | 0 0 24 24 |  |  |
|     FilterEdit | EditBox | MW_TextBoxEditWithBorder | 0 0 0 23 |  |  |
|   ItemView | ItemView | MW_ItemView | 8 38 566 185 | Left Top Stretch |  |
|   BottomPane | Widget |  | 8 231 566 92 | Left Bottom HStretch |  |
|     (hbox) | HBox |  | 0 0 566 24 | Left Top HStretch |  |
|       IncreaseButton | Button | MW_Button | 0 0 40 24 | Left Top |  |
|       TotalBalanceLabel | AutoSizedTextBox | SandText | 48 0 140 24 | Left Top |  |
|       (spacer) | Spacer |  |  |  |  |
|       PlayerGold | AutoSizedTextBox | SandText | 0 0 374 24 | Right Top |  |
|     (hbox) | HBox |  | 0 28 566 28 | Left Top HStretch |  |
|       DecreaseButton | Button | MW_Button | 0 0 40 24 | Left Top |  |
|       TotalBalance | NumericEditBox | MW_TextEdit | 48 0 140 24 | Left Top |  |
|       (spacer) | Spacer |  |  |  |  |
|       MerchantGold | AutoSizedTextBox | SandText | 0 0 374 24 | Right Top |  |
|     (hbox) | HBox |  | 0 60 566 28 | Left Bottom HStretch |  |
|       MaxSaleButton | AutoSizedButton | MW_Button |  |  |  |
|       (spacer) | Spacer |  |  |  |  |
|       OfferButton | AutoSizedButton | MW_Button |  |  |  |
|       CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_trainingwindow.layout` — TrainingScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 320 200 | Center |  |
|   Select | TextBox | NormalText | 6 3 300 24 | Right Top |  |
|   Travel | TextBox | SandText | 6 22 300 24 | Right Top |  |
|   TrainingOptions | Widget | MW_Box | 6 42 300 115 | Left Top |  |
|   PlayerGold | TextBox | SandText | 6 161 200 24 | Right Top |  |
|   OkButton | AutoSizedButton | MW_Button | 246 161 60 24 | Right Top |  |

### `openmw_travel_window.layout` — TravelScreen

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 500 250 | Center |  |
|   Travel | TextBox | NormalText | 0 3 490 24 | Center Top |  |
|   Select | TextBox | SandText | 6 22 490 24 | Right Top |  |
|   (widget) | Widget | MW_Box | 6 42 480 165 | Left Stretch |  |
|     DestinationsView | ScrollView | MW_ScrollView | 4 3 472 160 | Left Top Stretch |  |
|   PlayerGold | TextBox | SandText | 6 211 24 24 | Right Top |  |
|   CancelButton | AutoSizedButton | MW_Button | 425 212 60 24 | Right Top |  |

### `openmw_wait_dialog.layout` — WaitDialogScreen

Rest/wait dialog.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | VBox | MW_Dialog | 0 0 600 200 | Center | Padding 8 Spacing 8 |
|   DateTimeText | AutoSizedTextBox | SandText |  |  |  |
|   RestText | AutoSizedTextBox | SandText |  |  |  |
|   HourText | AutoSizedTextBox | SandText |  |  |  |
|   HourSlider | ScrollBar | MW_HScroll | 0 0 0 18 |  |  |
|   (hbox) | HBox |  |  |  |  |
|     (spacer) | Spacer |  |  |  |  |
|     UntilHealedButton | AutoSizedButton | MW_Button |  |  |  |
|     WaitButton | AutoSizedButton | MW_Button |  |  |  |
|     CancelButton | AutoSizedButton | MW_Button |  |  |  |

### `openmw_wait_dialog_progressbar.layout` — WaitDialogScreen

Progress-bar variant used while time passes.

| Widget | Type | Skin | Position (x y w h) | Align | Notes |
|---|---|---|---|---|---|
| _Main | Window | MW_Dialog | 0 0 219 40 | Center |  |
|   ProgressBar | ProgressBar | MW_Progress_Blue | 5 6 199 20 |  |  |
|     ProgressText | TextBox | ProgressText | 0 0 199 16 | Right VCenter |  |

