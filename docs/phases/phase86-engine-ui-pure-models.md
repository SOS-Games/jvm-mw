# Phase 86: engine-ui pure models

Status: DONE (implemented and unit-tested in both repos;
no in-game check needed. Uncommitted pending review).
Slice 1 of
[phase 85](phase85-engine-split-overview.md). Creates the
engine-ui module with its first real code.

## Goal

Create `engine-ui` in jvm-engine and move the nine pure
logic classes into it. No behavior change anywhere. These
classes have no libGDX and no Morrowind types, so they are
the lowest-risk first step.

The nine: AspectFit, ConsoleText, ControllerButtons,
ControllerFocus, CursorSpec, MessageQueue, PinState,
ScreenFaderModel, TextColours.

## Moves to jvm-engine

- New subproject `engine-ui`, with all of this scaffolding
  in the same change:
  - `settings.gradle`: add `include "engine-ui"`.
  - `engine-ui/build.gradle`: new file. Depends only on
    engine-core and engine-console. It declares no libGDX
    dependency yet. The Scene2D compile dependency arrives
    in slice 3, when the first widgets move. Until then
    engine-ui classes import no libGDX types.
  - `docs/engine-ui.md`: new file (see Docs below).
  - `docs/architecture.md`: engine-ui row moves from
    planned modules to the starter slice table.
- The nine classes above, package
  `io.github.sosgames.engine.ui`.
- Their unit tests: AspectFitTest, ConsoleTextTest,
  ControllerButtonsTest, ControllerFocusTest, CursorSpecTest,
  MessageQueueTest, PinStateTest, ScreenFaderModelTest,
  TextColoursTest.

## Changes in jvm-mw

- Delete the nine originals from the ui package.
- Repoint imports in callers. No shim classes left behind.
- Nothing else changes. ScreenFader actor and MessageBoxLayer
  views stay in jvm-mw for now, built over the moved models.

## Docs to update

- jvm-engine `docs/architecture.md`: move engine-ui from
  planned modules to the starter slice table.
- jvm-engine `docs/engine-ui.md`: new file. States the
  dependency rules, the libGDX-free model rule, and that
  commands arrive in slice 5 (phase 90).
- jvm-engine `settings.gradle`: included in the scaffolding
  above, same change.

## Tests

- Moved tests run in jvm-engine with no GL context and no
  test harness. Pure JUnit only.
- jvm-mw `:core:test` stays green after the import repoint.

## In-game check

None required. No call-site behavior changes. A quick
`engine help` sanity check is enough.

## Out of scope

- UiScale and KeyboardNavigation. Those are slice 2.
- Any ui.* console command. Those arrive in slice 5.
