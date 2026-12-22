# Dialogue and journal

Talking in topics: what an actor can say, what conditions gate it,
and what the journal remembers. Breakdown of the **Dialogue /
journal** row in [big-topics.md](big-topics.md). The window itself
follows [ui framework](ui-framework.md); quests that feed it belong
to [scripting and quests](scripting-quests.md).

## Where things stand

- Dialogue records are parsed (`DIAL`/`INFO` with filters,
  `SCVR` conditions, `DATA`, result script stored; `GLOB`
  defaults; NPC class, faction, disposition, and `AIDT` row).
  Built in [phase 70](phases/phase70-dialogue-window.md) and
  [phase 71](phases/phase71-dialogue-conditions.md); confirmed
  working in game.
- `E` on a person opens the conversation window: greeting text,
  offered topics, replies. Conditions are evaluated against a
  snapshot of today's honest state and the most specific
  matching line wins.
- Result scripts run a small subset ([phase 72](phases/phase72-dialogue-scripts.md)):
  `Journal`, `ModDisposition`/`SetDisposition`, `Player->AddItem`/
  `RemoveItem`, and `Set` for known globals. A `Choice` line
  pauses as buttons under the topics; picking one resumes the
  script and `if`/`elseif`/`else` on the Choice variable picks
  the branch. Other flow stops the script; everything else is
  counted ignored. Journal stages feed conditions live, global
  writes and disposition changes persist across talks. The
  right column stretches to the widest topic, and the window
  stays centered.
- The journal screen ([phase 73](phases/phase73-journal-screen.md))
  opens with **J**: append-only entries, quest and stage shown.
  F3 shows `journal=<stages>/<entries>` once any entry exists.
  Built together with phase 72; confirmed working in game
  (Hrisskar choice flow included). Book-format restyle of the
  journal screen is queued in [next-topics.md](next-topics.md).
- `jvmmw.debug.dialogue=0` restores the old behavior (`E` logs
  AI packages). F3 shows `talk=<actor id>` while talk is open.
- Persuasion (Admire, Intimidate, Taunt, three bribes) rolls live
  against modified Speechcraft/Personality with GMST settings read
  from the loaded data; successful bribes move gold to the NPC.
  Topics the player has heard stay known across conversations and
  across saves (save v16 dialogue tail); `player.dialogue` on the
  engine console dumps the count, weather code, and identity the
  filter reads.

## Design

- **Topics are data with conditions.** Parse dialogue records into
  topics, each holding response entries. An entry carries its
  speaker conditions (level, faction, quest stage, items held) and
  its result actions (journal add, stage change, disposition shift,
  package push). Conditions evaluate against plain snapshots, so
  the selection rules are testable with no actor present.
- **One conversation at a time.** Activating a person within the
  existing activate range opens talk if the greeting value allows
  and nobody is fighting. The screen lists offered topics; picking
  one shows its best matching response and runs its result
  actions. Services (barter, training) appear as topics the
  trading spec already expects.
- **The journal is a record list.** Each entry is quest, stage,
  and text, appended when result actions or scripts record one.
  Entries never edit or delete. The journal screen renders the
  list newest last, grouped by quest when the data groups them.
- **Disposition is one number per actor.** Greeting, gifts, and
  bribes move it inside clamped bounds. It gates which responses
  are offered and feeds the greeting roll. Crime row owns the
  legal side effects, never this number. Known topics are the
  player's, not the actor's: learned from response text, they
  persist for the whole game and into saves.
- **Speech text only.** No voice lines in v1, matching the sound
  spec, which lists voice as out of scope.

## Slices

1. Parse dialogue and journal records with a headless dump: one
   actor's offered topics under stated conditions. No window.
2. Condition evaluation and response selection as pure rules with
   unit tests over synthetic records and snapshots.
3. The conversation screen on the UI framework, journal recording
   from result actions, and greeting from the parsed `AIDT` row.

## Controls and readouts

- `jvmmw.debug.dialogue=0` makes activation on a person log
  packages again, the current behavior, for A/B testing.
- Console commands list one actor's topics and disposition, and
  the player's journal entries, in the `probe` dump style.
- F3 gains `talk=<actor id>` while a conversation is open.

## Checks before calling it done

- Unit tests: conditions gate exactly as data says, best response
  wins by the data's ordering, journal appends never rewrite,
  disposition clamps.
- In game: greet a guard and a merchant, exhaust a topic, earn a
  journal entry from a result action, confirm a fighting actor
  refuses talk.
- No allocations per frame while talking; topic lists are built
  on open, not per frame.

## Non-goals

Voice acting, persuasion mini-games beyond the disposition number,
topic generation from keywords typed by the player, and quest
authoring. Quests themselves belong to the scripting spec; this
one owns saying and remembering.
