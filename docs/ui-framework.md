# UI framework: approach, lessons, and debugging

How game screens are built, what broke along the way, and how to
see what a screen is doing without guessing. Per-menu layout
numbers (widget trees, positions, tracked-window fractions) live
in [menu-geometry.md](menu-geometry.md); screen-specific rules
live in their owning specs. This document owns the shared
machinery: one stage, one input owner, one sizing policy.

## Approach

- **Keep libGDX Scene2D, add a thin recipe layer.** Early windows
  hand-rolled table trees and hit libGDX defaults one by one
  (centering, overflow, no group clipping). Instead of switching
  frameworks, `ui/MwWindow` encodes the safe pattern once and
  screens adopt it. Framework defaults are the trap; the recipe
  is the fix.
- **Data in, events out.** A screen receives a plain snapshot of
  what it shows (health values, inventory entries, topic list)
  and returns player choices as events. Screens never reach into
  cell builders, physics bodies, or actor internals. The same
  snapshot types feed headless tests.
- **One screen at a time on the stage.** Opening a screen
  releases the mouse from camera look and pauses camera input;
  closing returns both. Debug overlays stay available under
  screens, never above them. `Esc` unwinds one screen at a time.
- **Outer boxes pack to their contents, always.** Windows and
  containers size to their insides via `MwWindow.packFit`
  (floored at the OpenMW design minimum, capped at the stage).
  Exact pixel sizes belong only to leaf elements with nothing
  inside that could stretch them: buttons, bars, icons, the map
  canvas. Packed boxes survive stage and window resizes;
  exact-pixel outer sizes crush or spill instead.
- **Tracked-window fractions anchor, they do not size.** OpenMW
  tracked windows carry fraction rects from the settings file.
  We keep them as position anchors (top-left corner at the
  rect's top-left, clamped on-stage) and as minimum-size
  floors. The one exception is a scroll viewport, which cannot
  size itself from unbounded content: the fraction budgets the
  pane split, then the window packs around the result.
- **The top stack is three rows, nothing overlapping.** Panel
  top border (outer border), caption row (20px design: centered
  title plate, pin button at the right), body whose thin ring
  top edge forms the caption row's bottom border. This mirrors
  OpenMW's MW_Window skin. The book window is the exception: its
  parchment fills the window, so it has no caption row.
- **OpenMW layout numbers are the spec.** Sizes, gaps, and
  paddings come from the `.layout` files inventoried in
  [menu-geometry.md](menu-geometry.md), at the pinned commit.
  Where OpenMW rebuilds panes at window size (inventory
  adjustPanes, stats pane split), we rebuild at the packed
  size instead of the fraction rect.
- **Fonts and textures come from the player's data.** Font files
  load through the VFS like every other asset; missing files
  fall back and say so in the log. The bitmap font runs at its
  native size setting — stretching it larger only blurs.
  Screens lay out at one logical size and scale to the window,
  so a screenshot at any window size shows the same arrangement.

## Components

- engine-ui `UiWindow` (renamed from `MwWindow` in slice 4) —
  frame recipe (`frame`, `captionCells`, `packFit`,
  `clampPosition`), top-left table defaults (`tl()`). Screens
  sit on engine-ui `UiScreen`/`UiStack`; saved rects persist
  through a `WindowRectStore` adapter over settings.
- engine-ui `FrameDrawable` — nine-patch panel/ring/plate art with
  border-thickness control. Reports no minimum size; callers
  must size cells explicitly where it matters.
- engine-ui `TitlePlate` — caption label over the head-block plate;
  lives in the caption row, never as an overlay.
- engine-ui `Divider` + `TiledDrawable` — the menu_divider strip as
  a row component. Reports its natural size, tiles both ways.
  OpenMW has no separator widget; this is vanilla texture
  heritage, kept because it reads as the reference windows do.
- engine-ui `ClippedGroup` — scissor-clips children to its rect, for
  page containers whose text fragments overflow by design.
- `ui/ItemView` — the 42px icon grid. Its ring is a padded
  pane table; the scroll view sits inside the ring insets so
  icons and the scrollbar never paint over the border.
- engine-ui `GeometryBatch` — capture batch behind the geo/gray
  screenshot modes; honors the GL scissor scroll panes set.
- `ui/MenuTextures` — loads menu art from data (panels, rings,
  plates, divider, pin art) with flat-color fallbacks.
- Engine-ui (jvm-engine) — the pure models (slice 1), the
  `UiScale` math (slice 2), and the generic widgets above
  (slice 3) sit there now. Tracked screens convert their
  saved rect to the engine-core `WindowRect` DTO at the call
  site. KeyboardNavigation lives there in full since slice 3.
  MenuTextures still loads the art here and injects it.

## Lessons learned

Each of these cost a capture round-trip or a user report:

- **libGDX tables center by default.** Content blocks shifted
  right by half the leftover width. `MwWindow.tl()` (top-left)
  is now mandatory for window tables.
- **Packed windows can exceed the stage.** `packFit` caps the
  window rect at the stage and floors it at the design
  minimum, then positions clamp whole. Without the cap a tall
  scroll pane pushes the window off-screen.
- **Pack floors leave slack; bodies must expand to take it.**
  A floored window is bigger than its content pref. Without
  `bodyCell().expand().fill()` the slack sits unused and
  expanding cells (scroll views) collapse.
- **Pack before relayout feeds back.** Packing reads cell
  sizes from the previous layout, so a window can never grow
  past its last size. Scroll viewports break the loop by
  budgeting the pane split from the fraction rect first, then
  packing around the result.
- **Bounds must be valid right after resize.** `packFit`
  validates the hierarchy before returning; callers read child
  rects immediately (title plates, pane splits, tests).
- **Groups do not clip.** Split book/journal text fragments
  painted outside their pages. `ClippedGroup` scissors them.
- **libGDX's `TiledDrawable` reports no minimum size**, so
  divider rows collapsed to zero height, and taller rows
  anchored upward over the content above. Ours reports the
  strip's natural size; never force a height on a raw strip.
- **Frame art reports zero minimum size.** The pin button
  collapsed to 0 width in its caption cell and showed only its
  borders. Cells for such art need explicit sizes.
- **Padding inside a border reads as a margin.** The panel
  carried 4px padding inside its 4px border, leaving a black
  gap between the outer border and the caption row and inner
  ring. Removed: outer border meets both directly.
- **Overlaid captions overlap.** Title plates and pin buttons
  floated over a stretched thick top border, always slightly
  misaligned. The three-row stack (border / caption row /
  ring) replaced the overlay entirely; nothing is positioned
  by hand any more.
- **Pane math must subtract the ring insets.** Panes sized to
  the full client height hung below the body, over the ring's
  bottom line. Children size to the area inside the ring.
- **A scroll pane's background is painted over by its own
  content.** ItemView's ring, drawn as the scroll pane
  background, was covered by icons and the horizontal
  scrollbar — the bottom border vanished. The pane table
  inset fixed it.
- **Null art zeroes every inset.** Tests built with null
  panels cannot see inset-driven overflow at all. Geometry and
  containment tests now build with mock panels (below).
- **Stretching the bitmap font only blurs.** A +2pt size hack
  inflated every preferred size and poisoned layout. The font
  runs at its native setting; sizes come from the setting.
- **Section boxes are not optional.** Stats groups look like
  layout boxes in the OpenMW layouts, but the reference
  screenshot shows MW_Box borders. When in doubt, the picture
  wins over the layout file.
- **A divider under the ring reads as part of the frame.** At
  natural size the strip sits directly under the inner ring
  and merges with it. Zoomed crops, not full-screen views,
  settled whether it paints.

## Testing and debugging

Four layers, cheapest first. Run them in this order when a
screen looks wrong.

### 1. Containment and geometry tests (headless)

`.\gradlew.bat :core:test` runs the UI suite in
`core/src/test/java/io/github/jvmmw/ui`:

- **Containment tests** (`ScreenContainmentTest`, plus the
  inventory and character copies in `InventoryInteractionTest`)
  fail when any actor leaks outside its parent or its window
  frame, or intrudes into a container border: parent and
  window bounds shrink by their background insets, so an
  element crossing a box border fails even inside the parent
  rect (a deliberate-intrusion probe pins this). Checked at
  1280x720 and 800x600, plus the 640x480 preview stage for
  barter and dialogue (both overflowed there: barter lists
  now shrink instead of pushing Offer/Cancel over the bottom
  border, dialogue history shrinks instead of covering the
  right border). A short-stage probe pins barter shrink
  below packed height regardless of font metrics. Book text
  has its own pin: visible page labels must sit inside the
  readable area (page rect shrunk by the text margins from
  the upstream book layout). Scroll-pane content and
  scissor-clipped page fragments are exempt by rule, not by
  omission: they overflow their viewport by design.
- **Geometry regression tests** (`InventoryWindowGeometryTest`)
  pin specific numbers: scroll area follows pane size on
  resize, pane bottoms stay inside the ring, the scroll view
  sits inside the pane ring insets.
- **Mock insets.** Geometry-sensitive constructions build with
  `UiTestSupport.mockPanel()` (4px border, the real panel
  insets) and `mockThinPanel()` (2px ring) instead of null art.
  Null art zeroes every inset and hides whole bug classes.
  Pure behavior tests keep null art; they do not check layout.
- **Interaction tests** drive screens through a real stage
  with synthetic input (clicks, drags, pin toggles).

Containment checks bounds, not paint order. A scrollbar that
paints over a border inside its parent's inner rect has
perfectly contained bounds — that class of bug is caught by
captures (below), not by these tests. Bounds against the
border itself are checked (the inset shrink above).

### 2. Screenshot tours (one command)

`.\gradlew.bat :lwjgl3:run --args="ui shots"` captures every
screen twice in one launch:

- `uitest/geo-<screen>.png` — pure geometry: colorized widget
  rects with black center dots, no textures. Overlaps and
  leaks are visible as wrong-colored regions crossing borders.
- `uitest/gray-<screen>.png` — real textures and icons on gray.
  This is the mode that looks like the game.

Single screens capture the same way (`ui geo <screen>`,
`ui gray <screen>`). Zoomed crops settle the small stuff:
2px lines and flush borders are invisible at full-screen size.

The tour also covers the boot main menu, the options window
(default Video tab), and the save dialog (over synthetic
slots, never the real save store): `ui-mainmenu`,
`ui-settings`, `ui-savegame` (likewise single-screen args).

`ui overlap` runs the same tour once, drawing real textures
with the geo borders stroked on top in the same frame:
`uitest/overlap-<screen>.png`. Borders sitting off texture
edges expose geometry/texture scaling drift directly — the
one-frame version of diffing a geo capture against its gray
twin. Single screens work too (`ui overlap <screen>`).

### 3. Tree dumps (text layout numbers)

Every capture also writes `uitest/tree-<screen>.txt`: the
actor tree as indented text — class, name, x/y/w/h, preferred
and minimum sizes, table padding, label text (coordinates
parent-relative). Layout numbers can be read, searched, and
diffed without opening images. When a capture looks wrong,
the tree says which actor is misplaced and by how much
before anyone guesses.

### 4. Golden gate

Geo/gray/overlap captures compare against `uitest/golden/` (small
pixel tolerance); a missing or differing golden fails the
run with a nonzero exit. After an intentional layout change,
refresh with `--args="ui shots goldens"`, view the changed
captures, and only then commit the new goldens. The gate is
deterministic on a given machine: same code, same pixels.

### In game

- Boot menu first (chargen boot): New starts character
  creation, Load opens the save dialog, Options opens the
  settings window. In game, Esc opens the same main menu in
  its running form: Return (close, re-catches the mouse),
  New, Save, Load (only when saves exist), Options, Data
  Files, Exit. Opening it pauses gameplay input like other
  mode screens.
- Options has five tabs: Video, Audio, Gameplay, Controls,
  and Custom. Custom carries our own DebugVars settings
  (render levers, groundcover, combat toggles, Lua off by
  default, and friends); every bound key is persisted to the
  user settings layer on OK/Cancel-close and re-applied at
  boot, with catalog defaults equal to the DebugVars
  defaults so an untouched profile boots unchanged.
- `jvmmw.debug.ui=<name>` opens one screen by name, with
  synthetic snapshot data, for exercising a screen without
  playing to it.
- F3 dumps include `screen=<name or ->`, so a report says what
  was open.

## Checks before calling it done

- Headless tests: stack open and close order, data snapshot
  conversion, font fallback path with a missing file list.
- Containment at both stage sizes, with mock insets.
- In game: mouse look releases and re-locks cleanly around a
  screen, `Esc` unwinds one screen at a time, resize keeps
  layout, F3 dumps work with a screen open.
- Frame cost: stage draw stays in the HUD pass with its current
  budget; screens add no per-frame allocation.

## Non-goals

A MyGUI port, screen-by-screen specs, animation of windows, and
touch or gamepad layouts. Each screen's rules belong to its owning
spec; this one owns only the stage they stand on.
