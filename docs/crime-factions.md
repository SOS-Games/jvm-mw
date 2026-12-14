# Crime and factions

Bounty for witnessed crimes, and standing with the groups of the
world. Breakdown of the **Crime and factions** row in
[big-topics.md](big-topics.md). Depends on combat AI for witnesses,
on dialogue for faction responses, and on saves for persistence
later. Resting is specced apart in [rest and waiting](rest-waiting.md).

## Where things stand

- No bounty, crime record, or faction standing exists anywhere.
  Taking items just unparents meshes, and killing people just
  will not be possible until combat lands.
- Combat AI is specced to raise an alarm when a crime is witnessed;
  that hook is the only crime-shaped thing designed so far.
- Faction records are not parsed. NPC faction membership is not
  read, and services never check standing.

## Design

- **Crimes are records, not feelings.** A witnessed theft, assault,
  or killing appends one record: kind, witness, place, bounty
  value. Unwitnessed acts record nothing, matching the original
  game's see-no-crime rule. Records live on the player state.
- **Bounty is a price, guards are a behavior.** Bounty totals per
  jurisdiction. Guard actors gain a fight package with arrest as
  its outcome (combat AI owns the fighting; this spec owns when
  arrest replaces it and what paying does to the records).
- **Factions are standings.** Each faction record parsed gives a
  name and rank ladder. Standing moves by quests (scripting row),
  donations, and kills of members; thresholds gate services,
  training discounts, and dialogue greeting. Numbers come from data
  where present, flat defaults where silent.
- **Jail is a place, not a screen.** Paying bounty clears records
  at a guard. Failing to pay goes to the jail cell of the place,
  via the existing door travel, with time passing through the rest
  spec's clock.

## Slices

1. Parse faction records and the player-side crime record type,
   with a headless dump printing standings and records. No behavior
   change yet.
2. Witness recording from combat outcomes and taking, bounty
   totals, pay-at-guard clearing. Guards still fight normally.
3. Arrest instead of kill for guards, jail travel, and faction
   standing effects on trading prices and dialogue greetings.

## Controls and readouts

- `jvmmw.debug.crime=0` stops recording and enforcement, for
  testing the other systems without a price on the player's head.
- F3 gains `bounty=<n>` when nonzero, and the dump command lists
  records and standings for one actor or the player.

## Checks before calling it done

- Unit tests: unwitnessed acts record nothing, records total bounty
  per kind, paying clears only that jurisdiction, standing clamps
  at ladder ends.
- In game: steal in front of a guard and gain bounty, steal alone
  and gain none, pay and walk free, refuse and be jailed, joined
  faction services change price.
- Frame cost nil: records change on events, never per frame.

## Non-goals

Faction quest lines (scripting row), vampire and werewolf faction
states, disposition modeling beyond the thresholds services read,
and any thieves-guild fence economy beyond the trading spec's
stolen-goods hook.
