# Phase 87: engine-ui scale and focus

Status: DONE (implemented and unit-tested in both repos;
uncommitted pending review). KeyboardNavigation moved as
split: pure core to engine-ui, Scene2D actor layer stays
in jvm-mw until slice 3. Slice 2 of
[phase 85](phase85-engine-split-overview.md). Follows
[phase 86](phase86-engine-ui-pure-models.md).

## Goal

Move the GUI scale math and the keyboard focus engine into
engine-ui. Both are generic. The only Morrowind touch is
one overload that takes a saved window rect type.

## Moves to jvm-engine

- UiScale float math: guiScale, viewSize, fraction math,
  fitWindow. No libGDX imports.
- KeyboardNavigation in full: the pure rect-list focus core
  and its Scene2D actor layer. The split seam already
  exists in the class.
- UiScaleTest and KeyboardNavigationTest pure parts.

## Changes in jvm-mw

- Delete the moved originals. Repoint imports.
- Keep `fractionRect(WindowRect)` in jvm-mw as a thin
  adapter. It converts the Morrowind settings rect to the
  engine-core rect DTO (x, y, w, h fractions) and calls the
  engine-ui math. The DTO itself lands in engine-core with
  this slice, since slice 4 needs it too.
- KeyboardNavigation callers repoint to engine-ui. No
  behavior change.

## Docs to update

- jvm-engine `docs/engine-ui.md`: scale and focus sections.
- jvm-engine `docs/engine-core.md`: rect DTO fields
  (x, y, w, h as fractions) and who owns conversion.
- jvm-mw `docs/ui-framework.md`: note that scale math now
  lives in engine-ui and the rect overload is an adapter.

## Tests

- UiScaleTest and KeyboardNavigationTest run headless in
  jvm-engine. The Scene2D actor layer tests run through
  the jvm-mw mock-GL harness until slice 3 moves it.
- jvm-mw `:core:test` green.

## In-game check

Tracked windows sit in the same places as before. Compare
window rects in an F3 snapshot before and after.

## Out of scope

- WindowChrome and rect saving. Slice 4.
- Font loading. Slice 9.
