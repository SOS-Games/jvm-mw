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
- What is still missing: pickpocket activation (no render entry
  point exists, so its crime wiring cannot fire in game yet),
  container and corpse loot-pane theft crimes, spell-effect unlock
  trespass, sell-back confiscation, the full AiPursue package
  driver (guards use a bounded chase to dialogue instead), and
  stolen-registry persistence across saves.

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
- Frame cost nil in Seyda Neen at the usual view: records change
  on events; the calm tick scans the small witness map per frame.

## Non-goals

Faction quest lines (scripting row), vampire and werewolf faction
states (werewolf bounty exemption stays a false seam), and any
thieves-guild fence economy beyond confiscation of registered
stolen goods.
