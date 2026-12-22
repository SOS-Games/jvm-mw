# Crime and factions

Bounty for witnessed crimes, and standing with the groups of the
world. Breakdown of the **Crime and factions** row in
[big-topics.md](big-topics.md). Depends on combat AI for witnesses,
on dialogue for faction responses, and on saves for persistence.
Resting is specced apart in [rest and waiting](rest-waiting.md).

## Where things stand

- Bounty, witness memory, guard arrest, and jail are implemented
  (batch-next27), following upstream literally: one global bounty
  scalar on the player, per-NPC witness crime id plus crime
  disposition modifier, and paid-only calming with no timer.
  Faction standing (ranks, reputations, expulsion) shipped earlier
  and still lives on the player stats.
- Locks, keys, and traps are implemented (placement parse,
  activation gate, pick and probe attempts with sounds, save v8
  placed-lock state).
- Pickpocketing is implemented pending an in-game pass: sneak
  or knocked-down **E** opens the victim's pockets through the
  shared item model, with hidden stacks, per-take and finish
  detection rolls, the pickpocket crime, Sneak training, and
  stolen-owner stamps.
- Also still missing: container and corpse loot-pane theft
  crimes, spell-effect unlock trespass, sell-back confiscation,
  the full AiPursue package driver (guards use a bounded chase
  to dialogue instead), and stolen-registry persistence across
  saves.

## Design (as built, matching upstream)

- **One bounty number.** The player carries a single scalar bounty
  (`PlayerStats`), not per-jurisdiction records; the earlier
  per-jurisdiction sketch below is superseded. Crimes add to it
  only when reported (a witness with Alarm at least 100 who can
  report); seen-but-unreported crimes still move dispositions.
- **Witnesses remember two numbers.** Each NPC stamps a crime id
  and a disposition modifier when a report touches them (guard at
  alarm 100, fight-engaged, or disposition applied). Permanent
  disposition damage stays after payment; the crime modifier
  clears when the paid crime id covers the witness. There is no
  expiry or decay.
- **Guards react to the number.** At bounty 1000 a guard who sees
  the player pursues to arrest dialogue; at 10000 they attack.
  Below 1000 they ignore the player unless a fresh crime is seen.
- **Jail is two-phase.** GoToJail zeroes the bounty, records the
  crime paid, confiscates registered stolen goods to the
  `stolen_goods` chest, then next frame teleports the player to
  the nearest prisonmarker destination and serves `days * 24`
  rest hours with one random skill loss per day. No exit teleport.
- **Factions are standings.** Ranks, reputations, and expulsion
  live on the player stats; a reported crime expels from the
  victim's primary faction (or the crime's faction) when the
  player belongs to it.

Superseded earlier sketch (kept for history): crime records per
jurisdiction with per-place totals — upstream has no such records,
so none exist here either.

## Lockpicking (as built, matching upstream)

- Placement lock level, key, and trap parse from the ESM ref
  (`FLTV`/`KNAM`/`TNAM`), with the locked flag derived on load
  (content files read locked when keyed or level above 0) and
  the state persisted per placement in save v8.
- Door and container activation runs the shared gate upstream
  (`door.cpp:158-239`, `container.cpp:177-217`): a held key
  unlocks, clears any trap, and names the key; a trapped ref
  fires its spell at the actor and still refuses the open; a
  locked ref without its key refuses silently with the locked
  sound. Upstream `FailedAction` carries no message on either
  arm, so neither does Java.
- Picking and probing are swing actions with the tool wielded
  (`character.cpp:1731-1749`): the charge drops on every attempt
  including impossible ones, the tool is removed at zero uses,
  success unlocks or disarms and trains Security, and the
  attempt reports trespassing on an owned locked or trapped
  target (`mechanicsmanagerimp.cpp:964-975`). The rolls are the
  literal `security.cpp:29-128` ports in `SecurityRules` at the
  frozen vanilla GMSTs.
- The attempt result sounds (`Open Lock`, failure and disarm
  variants) play through the same SOUN lookup as the gate
  sounds since the pickpocket slice.

## Pickpocketing (as built, pending in-game confirmation)

Entry follows `Npc::activate` (`npc.cpp:869-898`) literally:
dead actors loot as today; a knocked-down actor opens the
container window when not in combat with the player; a
sneaking player opens it when not in combat; otherwise talk;
in combat with the player the activation refuses with
`#{sActorInCombat}` instead of dialogue.

The window runs over the victim's live inventory store in a
pickpocket model (`pickpocketitemmodel.cpp`):

- At open, each visible stack is hidden when a 0..99 roll beats
  the player's Sneak skill (skipped whole for knocked-down
  victims). Equipped (worn) stacks never list; bound stacks
  never list either (no bound units exist in stores today, so
  that filter is inert until they do).
- Taking from a knocked-down victim is free. Any other take
  rolls `Pickpocket::pick` (`pickpocket.cpp:63-74`): detected
  commits the pickpocket crime (`iCrimePickPocket` bounty,
  victim-aware), closes the window, and keeps the item; clean
  takes move the units, train Sneak (pickpocket use), and stamp
  the victim as owner for the stolen registry. Take-all rolls
  per stack in order and stops at the first detection.
- Closing without detection still rolls `finish()` (value term
  0) once; detection there commits the same crime. Closing an
  already-detected session does not roll twice.
- Dropping items into the victim (reverse pickpocket) is
  refused.

Seams to add: builder reads for the victim's live store, worn
unit set, knocked-down state, and in-combat-with-player state;
a shared-store pane holder for living NPCs; the E-chain entry
gates above (plus the combat refusal); session state in the app
(hidden units, victim snapshot for stats, detected flag)
enforced in the loot pane refresh, the take paths, and pane
close.

## Slices

1. Done (batch-next27): bounty scalar, crime tables, seen/reported
   gates, expulsion, hooks for strikes, lock work, owned-bed
   sleep, and ground takes; save v9 tail.
2. Done (batch-next27): witness store, disposition application,
   paid-calm tick, dialogue Alarmed condition.
3. Done (batch-next27): guard reaction branch, arrest chase to
   dialogue, the five crime dialogue globals, pay-fine outcomes.
4. Done (batch-next27): two-phase jail, confiscation to the
   destination chest (same-cell destinations; cross-cell deferred
   with a log line), teleport, sentence rest, jail skill loss.
5. Done (batch-next27): `jvmmw.debug.crime` kill-switch, F3
   `bounty=<n>` token, character-sheet bounty row, `crime`
   engine-console command.
6. Done in code (pickpocket slice, in-game confirmation
   pending): E-chain gates (knocked-down and sneaking open,
   combat refusal), shared-store pane over the living victim,
   hidden-stack and worn-stack filtering through the shared
   `PickpocketItemModel`.
7. Done in code (same slice): per-take detection with
   close-on-detect, finish roll on close, Sneak training,
   stolen-owner stamps, reverse-drop refusal.
8. Done in code (same slice): attempt sounds play. The
   in-game pass over equip, pick, probe, key, trap, and
   pickpocket flows is the confirmation step.

## Controls and readouts

- `jvmmw.debug.crime=0` stops recording and enforcement, for
  testing the other systems without a price on the player's head.
- F3 gains `bounty=<n>` when nonzero; the character sheet shows
  the bounty line; `engine crime` reports bounty, crime ids, and
  witness/stolen counts as JSON.

## Checks before calling it done

- In game: steal witnessed vs alone (bounty moves only when
  reported), assault unseen (fight, no bounty) vs seen by an
  alarm-100 guard (bounty 40), pay a fine and watch a witness
  calm, serve a jail sentence at the Seyda Neen prisonmarker,
  save/load keeps bounty and witness memory.
- In game (pickpocket slice): equip a lockpick and swing at a
  locked door or chest (charge drops, sounds play, success
  unlocks persistently); probe a trapped chest (trap clears or
  fires); carry a key and open with **E**; sneak up and press
  **E** on a person (pockets open, worn gear hidden, some stacks
  hidden), take cleanly and watch Sneak train; get caught and
  watch the window slam with the pickpocket bounty on F3;
  knocked-down target takes freely; combat target refuses.
- Frame cost nil in Seyda Neen at the usual view: records change
  on events; the calm tick scans the small witness map per frame.

## Non-goals

Faction quest lines (scripting row), vampire faction states
(the werewolf and vampire victim gates read real state since those
slices), and any thieves-guild fence economy beyond confiscation
of registered stolen goods.
