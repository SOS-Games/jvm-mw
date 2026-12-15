# Phase 72 — Dialogue result scripts (executor subset) and journal state

Status: SHIPPED together with phase 73. User confirmed in-game:
dialogue choices (Hrisskar yes/no) run their branch and journal
entries land; journal text wrap fixed after the first check.
Follows [phase 71](phase71-dialogue-conditions.md).
Result scripts (`BNAM`) are parsed and stored but never run, so
the journal is always empty and disposition never moves. This
phase runs a deliberately small, honest subset and keeps the
state the conditions read. Counts below come from a scan of
Morrowind.esm (12,799 of 23,693 INFO lines carry a script).

## Change

### Executor (`DialogueScripts`, pure rules, unit-tested)

Line based, case-insensitive commands, arguments split on
whitespace/commas respecting double quotes. A line may carry a
target prefix (`Player->AddItem ...`, `"Name"->SetDisposition 20`,
spaces around `->` allowed). Supported, nothing else:

- `Journal <questId> <stage>` (also `Player->Journal`): when the
  stage beats the quest's current stage, append a journal entry
  and set the stage. Entry text comes from the journal `DIAL`
  info whose index equals the stage, else empty.
- `ModDisposition <n>` / `SetDisposition <n>`: speaker only
  (untargeted, or targeted at the speaker id), clamped 0..100.
- `Player->AddItem <id> <count>` / `Player->RemoveItem <id>
  <count>`: the taken-items list (count defaults to 1; removal
  takes at most what is held, case-insensitive).
- `Set <name> to <number>`: only when `<name>` is a known ESM
  global (the defaults map). Anything else counts as ignored.

A `Choice` line pauses the script and hands its options to the
window as buttons under the topics. Picking one resumes the
remaining lines with `Choice` set to that option's number, and
`if`/`elseif`/`else`/`endif` on the Choice variable pick the
branch (the Hrisskar "...hiding place" yes/no flow). Any other
flow line (`while`, `return`, an `if` on some other variable)
stops the script; the remaining lines count as skipped, not
run. Every other line counts ignored. `Goodbye` is counted
ignored in v1; the pane stays open for the player to close.

### State (app-owned, fed into the phase 71 snapshot)

- Journal stages (quest id lowercase → stage) and the entry list
  (quest, stage, text, append-only). Snapshot `journal` reads
  the real stages, so `Journal` conditions now gate live.
- Global overrides written by `Set`, laid over the ESM defaults
  in the snapshot `globals`.
- Disposition per actor id (lowercase), seeded from the NPC
  record byte on first use. Snapshot reads the stored value.

Scripts run on greeting (at open) and on each topic reply,
after the response text shows.

## Expected effect (to verify in game)

- Talking through a quest topic adds a journal entry; reopening
  talk shows lines gated on that stage now eligible or hidden
  correctly. `ModDisposition` replies move the value shown in
  the dialogue pane on the next talk.
- Gold/item rewards via `Player->AddItem` land in the inventory
  list. Scripts the subset cannot run change nothing and log
  nothing per frame.

## Tests

1. Executor unit tests on synthetic scripts: quoted ids with
   spaces, targeted commands (speaker match, other target,
   player target), journal stage only moving forward, item
   add/remove counts, global set only for known globals,
   flow-stop skips the rest, malformed lines ignored.
2. `:core:test` full pass; `:lwjgl3:compileJava` pass.

## In-game test (user runs it; F3 dump is the confirmation signal)

1. A quest-giver conversation that ends with a journal line:
   F3 `journal=` count grows (phase 73 readout); talking again
   shows the stage-gated follow-up where the data has one.
2. A disposition reply (`ModDisposition`): next talk shows the
   moved value in the pane header row.
3. `glError=0`; close paths unchanged.

## Non-goals

General script flow (conditions on variables other than
Choice, while loops), `Goodbye` auto-close, known-topic gating
(`AddTopic` stays ignored), and every other command (AI
packages, combat, factions, spells, ShowMap, StartScript).
Those wait for their own systems; the executor counts them
ignored (or stops) today.

## Landing checklist

- [x] Executor subset with unit tests.
- [x] Journal/stage, global override, disposition stores wired
      into the snapshot; greeting and topic scripts run.
- [x] `Set` global names fixed (`NAME` subrecord) with test.
- [x] `:core:test` and compile pass; dialogue doc updated.
- [x] Committed and pushed after the user confirms in-game.
