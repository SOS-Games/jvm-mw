# Phase 71 — Dialogue conditions and best-match scoring

Status: SHIPPED together with phase 70. User confirmed in-game
(see phase 70).
Follows [phase 70](phase70-dialogue-window.md). Phase 70
matches replies by reference filters alone and takes the first match.
This phase makes the choice honest: spoken-line conditions (`SCVR`)
gate the lines and the most specific matching line wins. Result
scripts still do not run; journal and persuasion stay later phases,
per [dialogue.md](../dialogue.md). Player-initiated talk always
opens in activate range (there is no refusal gate); the `AIDT` row
is parsed and stored for AI use, not consumed here.

## Change

### Records (parse, on top of phase 70)

- `SCVR` condition blocks on each `INFO`: function code,
  comparison char (`0` equal, `1` not equal, `2` greater,
  `3` greater-or-equal, `4` less, `5` less-or-equal), value
  (int or float), variable string, index.
  Field order follows OpenMW's `dialoguecondition.cpp`.
- `GLOB` defaults: name plus numeric value, into a global map the
  snapshot reads. Unknown names read as 0.
- NPC additions: `AIDT` row (hello, fight, flee, alarm) and the
  disposition byte from the stats block. Class and faction id
  arrive with phase 70.

### Snapshot (what conditions may read)

One plain value object built when talk opens, from game state that
exists today: actor id, race, class, faction, gender, disposition,
cell; player race, gender, level, reputation (0 until a reputation
system exists), played attributes/skills as the character sheet
holds them, inventory item ids (the loot list), journal stages
(empty until result scripts run), globals, and whether this actor
has been talked to before.

### Evaluation and scoring (pure rules, unit-tested)

- Reference filters work as in phase 70. INFO `DATA` now counts:
  gender must match when set, and a positive disposition value
  requires the actor's disposition to reach it.
- Every `SCVR` condition that the snapshot can answer must pass.
  Functions with no honest answer today (weather, detected,
  alarmed, attacked, choice, werewolf and similar) pass silently
  in v1 and add no score; the evaluable set is listed in code.
  Journal, global, item, and talked-to conditions always have
  honest answers (empty journal, defaulted globals, real loot
  list, real talk flag).
- Among lines that pass, the most specific wins: score is the
  count of evaluable conditions passed plus the count of set
  reference filters. Ties go to the first line in file order.
  This approximates Morrowind's preference for the entitled line
  (a faction greeting beats the generic one) without copying any
  one engine's weights.

### Disposition source

- An actor's starting disposition comes from the NPC record byte
  (present in both `NPDT` forms), defaulting to 50 when a record
  carries none. Nothing moves disposition in this chunk; result
  scripts and persuasion verbs come later, so it is static per
  actor for now. It gates lines only through the INFO disposition
  requirement above.

## Expected effect (to verify in game)

- Faction and race greetings beat generic ones. Quest-gated lines
  stay hidden while their journal stage is unmet (all stages are
  0 until scripts run, so gated flavor lines simply never show
  yet — honest, not wrong).
- `talk=<actor id>` in F3 only while the pane is open;
  `jvmmw.debug.dialogue=0` still restores the package log.

## Tests

1. Unit tests on synthetic records and snapshots: each evaluable
   condition family (journal, global, item, same-race/gender/
   faction, talked-to, player level/reputation, disposition,
   gender filter), unevaluable functions pass, scoring picks the
   specific line and breaks ties by file order, disposition
   requirement gates lines at the boundary values.
2. `:core:test` full pass; `:lwjgl3:compileJava` pass.

## In-game test (user runs it; F3 dump is the confirmation signal)

1. Seyda Neen civilians and guards: greetings fit who they are
   (race/faction lines where the data has them), topics follow
   phase 70 behavior with gated lines now hidden.
2. `talk=` in F3 only while open; `glError=0`; close paths from
   phase 70 unchanged.

## Non-goals

Running result scripts, journal recording, persuasion verbs,
disposition changes, reputation/crime effects, services, and any
condition whose answer needs a system that does not exist yet
(weather, detection, combat state). Those arrive with their own
phases; until then they pass silently as documented above.

## Landing checklist

- [x] `SCVR`, `GLOB` defaults, `AIDT`, disposition byte parsed.
- [x] Snapshot, evaluation, scoring as pure rules with unit tests.
- [x] Disposition wired from NPC record into the snapshot.
- [x] `:core:test` and compile pass; dialogue doc status updated.
- [x] Committed and pushed after the user confirms in-game.
