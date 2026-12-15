# Phase 73 — Journal screen

Status: SHIPPED together with phase 72 (see its note). Book-format
restyle queued in [next-topics.md](../next-topics.md).
Follows [phase 72](phase72-dialogue-scripts.md),
which records journal entries. This phase only shows them.
Layout follows the other panes (thick border panel from
[MenuTextures](../dialogue.md) styling, title, divider,
scrollable list, Close button).

## Change

- New `JournalScreen` pane on the UI framework: title "Journal",
  divider, a scrollable list (hover wheel focus, like every
  pane), one block per entry in append order: a header line
  `QuestId (stage N)` then the entry text wrapped at pane
  width. Empty journal shows one line, "No journal entries yet."
- Open with **J** (toggle, like C for the character sheet),
  close with the Close button, J again, E, or Esc. Pushes
  through `UiStack` like the other panes (mouse freed on open,
  re-caught on close).
- Lines are pushed in on open only; nothing rebuilds per frame.
- F3 gains `journal=<stages>/<entries>` while any entry exists.
- Preview: `ui journal` launcher mode shows the pane with two
  sample entries; capture lands in `uitest/ui-journal.png` and
  gets the usual gold-band pixel test.

## Expected effect (to verify in game)

- Pressing J after a journal-adding conversation shows that
  entry, newest last. Quest header lines name the quest and
  stage. Wheel scrolls the list on hover.

## Tests

1. `:core:test` full pass including the journal pixel bands.
2. Dialogue pixel tests unchanged (preview composition for the
   other modes untouched).

## In-game test (user runs it; F3 dump is the confirmation signal)

1. Earn a journal entry in talk, press J: entry visible with
   quest id and stage. Close by J, by E, and by button.
2. F3 shows `journal=` counts matching the pane.
3. `glError=0`.

## Non-goals

Quest grouping or filtering, active-quest markers, Tribunal
quest-status lines (name/finished/restart), and editing or
deleting entries (the journal is append-only by design).

## Landing checklist

- [x] `JournalScreen` pane with J toggle and stack wiring.
- [x] F3 `journal=` readout; `ui journal` preview + pixel test.
- [x] `:core:test` and compile pass; dialogue doc updated.
- [x] Committed and pushed after the user confirms in-game.
