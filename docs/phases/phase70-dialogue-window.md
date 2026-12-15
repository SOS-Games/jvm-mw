# Phase 70 — Dialogue window v1: greeting, topics, replies

Status: SHIPPED together with phase 71. User confirmed in-game:
talk opens, topics reply, hover scrolling works in the dialogue
history, topic list, and top-left window, window centered.
Builds on the design in [dialogue.md](../dialogue.md):
this phase lands its slices 1 and 3 in reduced form — parse the
records, show the conversation — and leaves conditions, result
scripts, journal, and disposition to later phases (slice 2 and
beyond). The `E` key on a person today only logs AI packages; after
this phase it opens talk.

## Change

### Records (parse)

- `DIAL`: `NAME` is the string id (the topic text, or `Greeting`,
  `Goodbye`, …). One `DATA` byte gives the type: 0 topic,
  1 voice, 2 greeting, 3 persuasion, 4 journal. `INFO` records
  follow the `DIAL` and belong to it until the next `DIAL`.
- `INFO`, the fields this phase reads: `INAM` id, `NAME` response
  text, and the reference filters (`ONAM` speaker actor, `RNAM`
  race, `CNAM` class, `FNAM` faction, `DNAM` player faction,
  `ANAM` cell — mapping per OpenMW's `loadinfo.cpp`). `BNAM`
  result scripts are parsed and stored but not run. `SCVR`
  condition blocks are skipped this phase.
- NPC records gain the fields the filters compare against: class
  id and faction id (plus rank if the record carries it cheaply).
  `EsmNpc` already has id, name, and race. The `AIDT` row stays
  unparsed; there is no greeting gate yet (see Non-goals).

### Selection (v1 rules, pure and unit-tested)

- An `INFO` matches an actor when every reference filter that is
  set equals the actor's value. Filters this phase cannot evaluate
  (player faction, cell) and `SCVR` conditions are ignored, so an
  `INFO` gated only by those still counts as matching. INFO `DATA`
  fields (gender, ranks, disposition) are ignored in v1.
- The first matching `INFO` in file order wins. Greeting text
  comes from the `Greeting` dialogue; a topic's reply comes from
  that topic's dialogue. A topic is offered when at least one of
  its `INFO` records matches the actor.
- Known limitation, accepted for v1: quest- or cell-gated lines
  may appear out of their intended order, and the first generic
  line always wins. Phase 71 territory: real conditions and
  specificity scoring, per the dialogue design doc.

### Screen and wiring

- New `DialogueScreen` pane on the existing UI framework, styled
  like the loot pane (thick border panel, title with the actor's
  name, `Close` button). Layout: response text at the top in a
  scrollable label, topic buttons below, greeting shown first.
  Picking a topic replaces the text with its reply. No voice, no
  face portrait in v1.
- Activation: `E` on a person in activate range pushes the pane
  through `UiStack` (mouse freed, re-caught on close, as with
  loot). `jvmmw.debug.dialogue=0` restores today's behavior (log
  AI packages) for A/B testing. F3 shows `talk=<actor id>` while
  the pane is open.
- Topic lists are built once on open, never per frame. The actor
  keeps updating while talk is open in v1 (no freeze, no facing
  rule).

## Expected effect (to verify in game)

- Talking to a Seyda Neen guard, merchant, or civilian shows a
  greeting and a topic list drawn from real game data. Replies
  change per topic. Close (button or `E`) returns control and
  the mouse, with no stuck states.
- No change to movement, combat-free wandering, or fps: parsing
  happens at load, lists at open.

## Tests

1. Unit tests over synthetic `DIAL`/`INFO` bytes: topic vs
   greeting types, actor/race filter match and mismatch, first
   match wins, topic offered only when an `INFO` matches,
   `SNAM`/`SCVR` skipped without breaking the parse.
2. `:core:test` full pass; `:lwjgl3:compileJava` pass.
3. UI preview mode gains the dialogue pane with sample data so
   the layout is eyeballable without the game; capture saved to
   `uitest/` like the other panes.

## In-game test (user runs it; F3 dump is the confirmation signal)

1. Talk to two different NPCs (a guard and a civilian): greeting
   text differs or is plausible, names in the title are right.
2. Pick two topics: reply text follows the topic. A topic with
   no matching line for that actor is not offered.
3. Close via button and via `E`: control and mouse return both
   times. `glError=0`, `talk=` present in F3 only while open.
4. With `jvmmw.debug.dialogue=0`: `E` logs packages again.

## Non-goals

`SCVR` conditions and match scoring, result scripts (journal
entries, disposition, stage changes — the journal screen stays
for its own phase), greeting gate from `AIDT`, persuasion,
services (barter/training buttons), goodbye lines, face
portraits, and freezing or turning the actor during talk.

## Landing checklist

- [x] `DIAL`/`INFO` parse with unit tests; NPC class/faction parsed.
- [x] Selection rules as above, unit-tested on synthetic records.
- [x] `DialogueScreen` pane, activation wiring, debug flag, F3 readout.
- [x] Preview capture in `uitest/`; `:core:test` and compile pass.
- [x] Topic doc ([dialogue.md](../dialogue.md)) status updated.
- [x] Committed and pushed after the user confirms in-game.
