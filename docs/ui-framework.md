# UI framework

The shared machinery every game screen stands on: one stage, one
input owner, one way to ask for data. Breakdown for the UI and
audio section of [big-topics.md](big-topics.md); screen-specific
rules live in their owning specs (dialogue, map, trading, and so
on), never here.

## Where things stand

- Scene2D exists: one `Stage` with a programmatic `Skin` and
  libGDX's default bitmap font. It carries the loading label, the
  position readout, help text, and the hour label.
- Mouse look locks the cursor on click; `Esc` unlocks. The stage
  and the camera both want input today, and debug keys (F3 dumps,
  F4 to F7 overlays) share the keyboard with play.
- No game fonts, no window widgets beyond labels, and no screen
  besides the always-on debug overlay. Nothing remembers explored
  state for a map to draw later.

## Design

- **One screen at a time on the stage.** A screen is a Scene2D
  group with an enter and exit. Opening a screen releases the
  mouse from camera look and pauses camera input; closing returns
  both. Debug overlays stay available under screens, never above
  them.
- **Data in, events out.** A screen receives a plain snapshot of
  what it shows (health values, inventory entries, topic list) and
  returns player choices as events. Screens never reach into cell
  builders, bullet bodies, or actor internals. The same snapshot
  types feed headless tests.
- **Game fonts from data.** Font files load through the VFS like
  every other asset and build the skin once. Falls back to the
  default font only when a file is missing, and says so in the
  log. No font ships in the repo.
- **UI textures from data.** Menu and window art loads through the
  VFS from the player's own data files, like terrain and mesh
  textures. No UI art ships in the repo, and hand-drawn art never
  substitutes for a missing texture; a missing one falls back to
  flat color and says so in the log.
- **Fixed logical resolution.** Screens lay out at one logical
  size and scale to the window, so a screenshot at any window size
  shows the same arrangement. The 3D view is untouched by this.
- **Keyboard ownership is explicit.** While a screen is open it
  owns its keys; `Esc` closes the top screen first. The `E`
  activate verb and camera keys stop reaching the world. Debug
  dump keys keep working everywhere, they are the safety net.

## Slices

1. Screen stack on the existing stage, camera input released while
   open, game font loading with fallback. No new screens: the debug
   overlay moves onto the stack so behavior is provably unchanged.
   **Done.**
2. The HUD bars screen reading combat core pools, opening the
   pattern every later screen follows. **Done**: bars plus crosshair
   in `ui/HudScreen`, fed by `ActorVitals` (combat-core slice 1).
3. One real screen end to end (loot pane or barter) proving data
   snapshots and event return, after its owning spec lands.

## Windows: the MwWindow recipe

New tracked windows build through `ui/MwWindow` instead of
hand-rolling a table tree. The recipe encodes the traps the
early windows hit one by one:

- `MwWindow.frame(skin, panel, thin)` makes the window: panel
  background outside, thin inner border on the body table, body
  as the top-left cell of the window. That is the double border
  with the title strip between the rings. The book window is
  the exception: its parchment fills the whole window, so it
  passes no thin ring.
- `MwWindow.tl()` tables are top-left aligned. A libGDX table
  centers its content block by default, which silently shifted
  whole panes right by half the leftover width.
- Sizing has two shapes. Fraction-tracked windows grow their
  rect to a minimum design size with `MwWindow.growToMin`
  (never crushed, never off stage). Fixed-content windows
  `packFit` to the stage and clamp their position on top.
- Page containers that let split text fragments overflow by
  design use `ClippedGroup`, which scissors children to the
  page rect (libGDX 1.14 groups have no clipping switch).

Adopted by inventory, character, container, journal, dialogue,
barter, and book windows.

## Testing windows

- **Interaction tests** drive screens through a real stage with
  synthetic input (`InventoryInteractionTest` and friends in
  `core/src/test/java/io/github/jvmmw/ui`).
- **Containment tests** fail when any actor leaks outside its
  parent or its window frame at 1280x720 and 800x600
  (`ScreenContainmentTest`, plus the inventory and character
  checks). Scroll-pane content and scissor-clipped page
  fragments are exempt by rule, not by omission.
- **Screenshot tours** capture every screen twice in one launch:
  `.\gradlew.bat :lwjgl3:run --args="ui shots"` writes
  `uitest/geo-*.png` (pure geometry, no textures) and
  `uitest/gray-*.png` (real textures on gray).
- **Golden gate**: geo/gray captures compare against
  `uitest/golden/` (small pixel tolerance); a missing or
  differing golden fails the run with a nonzero exit. After an
  intentional layout change, refresh with
  `--args="ui shots goldens"` and review the picture diffs
  before committing the new goldens.

## Controls and readouts

- `jvmmw.debug.ui=<name>` opens one screen by name for screenshot
  testing, including with synthetic snapshot data.
- F3 gains `screen=<name or ->` so a dump says what was open.
- A screen that throws on open logs its name and closes; the game
  never stays inputless because of UI.

## Checks before calling it done

- Headless tests: stack open and close order, data snapshot
  conversion, font fallback path with a missing file list.
- In game: mouse look releases and re-locks cleanly around a
  screen, `Esc` unwinds one screen at a time, resize keeps layout,
  F3 dumps work with a screen open.
- Frame cost: stage draw stays in the HUD pass with its current
  budget; screens add no per-frame allocation.

## Non-goals

A MyGUI port, screen-by-screen specs, animation of windows, and
touch or gamepad layouts. Each screen's rules belong to its owning
spec; this one owns only the stage they stand on.
