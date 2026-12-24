# Phase 89: engine-ui windows

Status: DONE (implemented and unit-tested in both repos;
uncommitted pending review). Batch-next19/21 markers
accepted as implemented history and moved verbatim.
Modal decision: ConfirmationScreen, MessageDialog,
TextInputDialog, and CountDialog all moved to engine-ui
as ordinary UiStack modal screens. UiTestSupport moved
to engine-ui test fixtures. Slice 4 of
[phase 85](phase85-engine-split-overview.md). Follows
[phase 88](phase88-engine-ui-widgets.md).

## Goal

Move the window framework into engine-ui: UiScreen,
UiStack, WindowChrome, WindowMaximizeGesture, and
MwWindow renamed to the game-neutral UiWindow on the
move.
Today these use Scene2D only, but rect saving goes through
Morrowind settings types. This slice cuts that cord with
the engine-core rect DTO from phase 87 and an injected
rect store.

## Blocker first

UiScreen carries a Batch-next21 marker and UiStack carries
a Batch-next19 marker. Their hidden-flag and retained-layer
semantics are still settling. Settle or explicitly accept
those semantics before the move. Do not port unsettled
behavior by accident.

## Moves to jvm-engine

- UiScreen, UiStack, UiWindow (renamed from MwWindow),
  WindowChrome, WindowMaximizeGesture.
- Neutral-name audit for every class moved in slices 1
  to 8: no game-specific prefixes (Mw and similar) enter
  the engine-ui package. Audit result: UiWindow is the
  only rename needed. The pure nine, UiScale,
  KeyboardNavigation, and the slice 3 widgets are clean.
- A RectStore interface in engine-ui: get and save fraction
  rects by screen name. The game implements it.
- UiStackTest, UiScreensTest, WindowChromeTest parts that
  need no Morrowind data.

## Changes in jvm-mw

- Delete the five originals. Repoint imports, and rename
  every MwWindow reference to UiWindow in the same change,
  including MwWindowTest, which moves as UiWindowTest.
- jvm-mw implements RectStore over WindowRectSettings. The
  tracked screens (Barter, Character, Container, Dialogue,
  Inventory, Map, Settings, SpellList) swap their direct
  settings calls for the adapter. Saved rects on disk do
  not change format, so old saves load identically.
- Decide modal ownership here for ConfirmationScreen,
  MessageDialog, TextInputDialog, and CountDialog. They
  are generic dialogs waiting on this slice. Each one
  either moves to engine-ui in this slice or stays in
  jvm-mw with the reason written in engine-ui.md.

## Docs to update

- jvm-engine `docs/engine-ui.md`: screen lifecycle, stack
  rules (modal, pinned, top layer), RectStore contract.
- jvm-engine `docs/engine-core.md`: rect DTO fields if not
  already landed in phase 87.
- jvm-mw `docs/ui-framework.md`: window section now points
  at engine-ui, with the adapter note.

## Tests

- UiStackTest, UiScreensTest, WindowChromeTest green in
  engine-ui, pure and mock-GL parts.
- jvm-mw `:core:test` green. Window rect save and load
  round-trip test through the adapter.

## In-game check

Drag, pin, and maximize each tracked window. Close and
reopen Inventory and Character: positions must match the
saved rects. Open the F11 debug window and a modal dialog:
focus must restore to the screen underneath on close.

## Out of scope

- The game screens themselves. They stay in jvm-mw.
- Console and debug shells. Slice 5.
