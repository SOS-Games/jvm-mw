# Missing menus

A plain list of menus and menu modes the game does not have yet. This is
the short version. The file-by-file detail lives in the parity ledger
under [docs/parity](parity/coverage_mwgui.md) (72 PARTIAL, 1 MISSING,
8 SKIPPED, 1 DEEP of 82 OpenMW mwgui files). Layout numbers for the
menus that do exist live in [menu-geometry.md](menu-geometry.md).
Built-but-unwired classes are listed in [unconnected.md](unconnected.md).

Almost every OpenMW window has a Java counterpart, and the main ones
are wired in play: main menu, save/load, options, inventory, character,
spells, journal, map, dialogue, barter, book, container, chargen,
level-up, alchemy, enchanting, spellmaking, spell buying, training,
repair, recharge, travel, wait, jail, the debug window, a credits
text screen, and the death screen. What follows is the rest.

Labels match [missing-systems.md](missing-systems.md): **Small slice**
means a screen or wiring job in its own files. **Large single project**
means one focused project, not a side-by-side slice.

## Not built yet

Nothing currently sits in this section: every item that was here
is built (see the done notes below). Remaining partial modes are
listed under the next heading.

- **Credits video: done.** The Credits button plays
  `Video/mw_credits.bik` full screen (any key or click skips, the
  end of the stream closes). Installs without the file fall back
  to the text credits screen, which still exists.
- **Video playback: done.** A Bink (BIKi) decoder lives in engine-gl
  (`BinkHeader`, `BinkBitReader`, `BinkHuffman`, `BinkBundle`,
  `BinkTables`, `BinkDecoder`), ported from FFmpeg's bink decoder
  (LGPL 2.1, notices kept; this project is GPLv3). It matches
  FFmpeg frame for frame on the HD intro and the vanilla menu
  video. The player widget (`VideoWidget`, `VideoScreen`) shows
  the main-menu background loop (`Video/mw_menu.bik`) and the
  credits video. The boot path also plays the intro
  (`Video/mw_intro.bik`) over the main menu; any key or click skips
  it. Audio tracks decode and play with the video since Batch BP
  (real-device playback not yet auditioned here).
- **Gamepad menu navigation: done.** The desktop launcher polls
  the first standard-mapping gamepad through GLFW (already linked
  by the LWJGL3 backend). D-pad or left stick moves menu focus
  (with auto-repeat), A activates, B goes back or opens the menu
  in game. The mapping logic (`GamepadNav`) is unit-tested; real
  pad hardware was not exercised.

## Menu exists, one mode of it does not

- **Local-map fog of war: done.** The fog grids feed from the live
  map state and render as black overlays, as upstream. Click-to-travel
  on the world map is not a Morrowind feature (service travel goes
  through the travel menu, which works), so it is not chased here.
- **Resize cursors on window edges.** Custom cursors are installed
  (arrow at boot, drop-ground while dragging). Batch BO factored
  the exact upstream MW_Window border mapping into
  `MwCursors.resizeCursorAt` with tests, but no hover is wired:
  upstream binds the cursors to border widgets, and this port has
  move-only window dragging with single-drawable frames, so there
  is no resize drag to hover over yet. Wiring waits on an
  edge-resize drag in the engine window chrome; cosmetic only.

## Built but never opened

- **Text input dialog.** The engine's `TextInputDialog` is complete
  and has no caller, and none is needed: its two upstream jobs
  (chargen name entry, class description edit) are covered by
  dedicated screens with their own text fields.

## Adjacent gaps, not menus

- **ItemChargeView picker list.** The tooltip charge bar now renders
  (strike/use enchants show the bar). The `ItemChargeView` list widget
  itself is still unused, because the repair and recharge screens
  render their own rows.
- **Post-process HUD. Skipped by decision.** OpenMW has a debug HUD
  for editing post-process shaders. There is no post-process chain to
  edit, and the ledger marks it SKIPPED.

## Not missing (older notes are stale)

- `QuickKeysScreen` opens in play from the quick-key assignment flow,
  and `DebugWindowScreen` opens from its toggle key. Both are wired
  in `JvmMwApp`, even though [unconnected.md](unconnected.md) still
  lists them as never opened. Update that file when next touched.
- Pickpocketing opens its pane through the shared container window.
  The rules, gate, and item model all exist and are called.
