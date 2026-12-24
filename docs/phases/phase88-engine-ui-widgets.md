# Phase 88: engine-ui widgets

Status: DONE (implemented and unit-tested; ui goldens
unverified here, user-run capture check pending.
Uncommitted pending review). Deviation: UiTestSupport
stays in jvm-mw tests until slice 4, because it is typed
on UiScreen, which moves in slice 4. Slice 3 of
[phase 85](phase85-engine-split-overview.md). Follows
[phase 87](phase87-engine-ui-scale-and-focus.md).

## Goal

Move the generic widgets and drawables into engine-ui.
They use Scene2D only, with art injected by the caller.
The game screens that use them stay in jvm-mw.

Moves: Divider, FrameDrawable, StripDrawable,
TiledDrawable, ClippedGroup, DynamicStatBar, ScreenFader,
MessageBoxLayer, StatRow, TitlePlate, BackgroundImage,
GeometryBatch.

## Changes in jvm-mw

- First, in jvm-mw only: make the Texture-owning
  constructors lazy or injected. DynamicStatBar and
  BackgroundImage each build a white or black Texture in
  the constructor today. Generic constructors in engine-ui
  must not own textures, so the texture arrives from the
  caller or builds on first draw.
- Then delete the twelve originals from jvm-mw and repoint
  imports. MenuTextures stays in jvm-mw and keeps supplying
  the drawables, exactly as today.
- GeometryBatch moves as-is. Its scissor query is the only
  direct GL call in the ui package and stays null-guarded.
  Geometry mode still needs a real GL batch at capture time.
- CharacterScreen, HudScreen, and the Item views keep their
  own white textures. They are game screens and do not move.

## Docs to update

- jvm-engine `docs/engine-ui.md`: widget list, the rule
  that Scene2D is allowed in widgets, and the rule that
  generic constructors take textures injected or build them
  lazily.
- jvm-mw `docs/ui-framework.md`: note which widgets now
  come from engine-ui.

## Tests

- UiTestSupport moves to engine-ui as test support. It is
  the mock-GL headless harness (one headless app per JVM,
  stub GL proxy, 1280x720 mock graphics) that lets Scene2D
  widgets run in JUnit with no window.
- Widget tests (StatRow, ScreenFader, MessageQueue views,
  drawable construction) run green in engine-ui through
  that harness.
- jvm-mw `:core:test` green.

## In-game check

Run the ui captures once: `ui shots goldens` through the
lwjgl3 launcher. Geo and gray PNGs must match the goldens,
apart from lazy texture timing if that changes first paint.

## Out of scope

- UiScreen and UiStack. Slice 4.
- MenuTextures and font loading. Slice 9.
