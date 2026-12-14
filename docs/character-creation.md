# New game and character creation

The front door: name, race, class, and birthsign chosen before the
census boat ride. Breakdown of the **New game and character
creation** row in [big-topics.md](big-topics.md). Depends on
[attributes and skills](attributes-skills.md) for what a choice
actually grants, and on the HUD and menus row for screens.

## Where things stand

- The player always starts at the fixed census spawn. The game
  loads the census interior exit and places the camera; nothing is
  chosen, named, or randomized.
- `EsmRace` is parsed only for male and female height, weight, and
  the beast flag. Race attribute and skill data, classes, and
  birthsigns are not parsed. No record of any of the three exists
  in the ESM reader.
- NPC dressing (`autoEquip`, body parts, race scale) already proves
  a chosen race can dress a body. The player has no body yet; that
  belongs to the first-person row.

## Design

- **Parse the three choice records.** Race data (attributes and
  skill bonuses), class data (primary and major skills, favored
  attributes), and birthsign data (effect lists, fed to the combat
  magic instance type). Unknown fields stay unparsed.
- **Choices are data, then numbers.** Picking race, class, and
  birthsign computes one starting character record: attributes,
  skills, magicka multiplier by race, starting gold and items from
  class data where present. The character record is the same shape
  NPC records already feed, so one code path dresses and stats
  both.
- **Screens last, rules first.** Slicing by rule proves the numbers
  headless before any screen is built. The question-and-answer
  creation flow is a presentation choice for the implementing
  phase; the spec only requires that any order of picks yields the
  same record.
- **New game is a reset, not a mode.** Starting over clears taken
  items, actor states, and time back to spawn defaults. Loading a
  saved character is the saves row's problem, never this spec's.

## Slices

1. Parse race, class, and birthsign records with a headless dump
   command listing one of each, in the style of the walk `probe`.
2. The character record computation with unit tests: every race and
   class combination yields legal numbers, birthsign effects list
   cleanly for the magic spec.
3. The creation screens on the HUD topic's framework, ending at the
   census spawn with the chosen record live.

## Controls and readouts

- `jvmmw.debug.newGame=<race>,<class>,<birthsign>` skips the
  screens and starts with a named combination, for testing slices
  one and two.
- F3 gains `char=<race>/<class>` once a character exists, so dumps
  name whose spawn this is.

## Checks before calling it done

- Unit tests over the full combination table from the data: no
  missing records, no negative pools, magicka multiplier applied
  once.
- In game: each race changes scale and starting pools as the data
  says, each birthsign's effects are listed, starting a second new
  game clears the first one's taken items.
- Census spawn still lands in Seyda Neen and the boat exit still
  works for every combination.

## Non-goals

Character editing after creation, importing `.ess` characters,
class-based dialogue or faction standing (crime row), and any
player body rendering. The record produced here feeds those rows;
it does not draw.
