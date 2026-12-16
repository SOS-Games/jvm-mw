# Attributes and skills

The numbers other systems read: eight attributes and the skill
list, per actor. Breakdown of the **Attributes and skills** row in
[big-topics.md](big-topics.md). Combat, trading, magic, and
character creation all read from here; level-up (next topic) owns
raising them over a career.

## Where things stand

- Phase 76 parses the full NPC numbers: all 8 attributes and
  27 skills from the 52-byte `NPDT`, with the 12-byte form
  marked autocalc (its numbers are derived at runtime in
  OpenMW; that derivation is still to come). `SKIL` records
  give each skill's governing attribute, and `CLAS` records
  carry favored attributes and major/minor skills.
- The player has a `PlayerStats` store: attributes start at
  40 and skills at 5, the level-1 base before race and class
  choices exist. Mercantile seeds from
  `jvmmw.debug.mercantile` so the old tuning knob still works.
  The character sheet shows attributes, skills, and worn gear.
- Barter prices read the player's mercantile, luck, and
  personality from the store. Autocalc merchants keep the
  fallback mercantile 25 until derivation lands. Nothing
  raises a skill, and no training exists.

## Design

- **One record per actor.** The eight attributes (strength,
  intelligence, willpower, agility, speed, endurance, personality,
  luck) plus the skill list, each skill with governing attribute
  and a level value. Stored values only; derived numbers (carry
  capacity, magicka pool size, hit bonuses) are computed by the
  reading system through helpers here, never stored twice.
- **Readings are an interface.** Other specs call
  `skill(level, kind)` or `attribute(name)` and receive a number
  or the documented neutral default while data is missing. Nobody
  else touches the record directly.
- **Data fills the record.** NPC and creature stats blocks parse
  into base values. Race and class modify the player record at
  character creation. Effects that temporarily raise or drain an
  attribute arrive through combat magic's instance type and are
  read as base plus active effects, recomputed on read.
- **Growth hooks, not growth.** Using a skill records usage toward
  the next point, accumulated here. Spending that usage into a
  level point is the level-up row's event, gated on rest.

## Slices

1. Parse NPC and creature stats into the record, with a headless
   dump printing one actor. Defaults stand in where data is absent.
2. The reading interface adopted by trading prices and combat rolls
   as those specs land, replacing neutral defaults per system.
3. Usage accumulation and effect-modified readings, proven against
   a fortify effect from combat magic.

## Controls and readouts

- `jvmmw.debug.skill=<kind>=<level>` overrides one reading for
  tuning tests, in the style of the other debug vars.
- F3 gains nothing by default; the console query prints one actor's
  attributes and top skills on request.
- Missing stats data falls back per kind and says so in the dump,
  never silently zeroes an actor.

## Checks before calling it done

- Unit tests: parsed records round-trip, effect-modified readings
  expire back to base, neutral defaults are exactly the documented
  values trading and combat tuned against.
- In game: a high-mercantile build gets better prices than a low
  one, a drained attribute lowers its readings while the effect
  lasts.
- No stored derived values to drift; readings are pure functions
  of record plus live effects.

## Non-goals

Level-up itself, skill training purchases (trading owns paying),
skill-governed dialogue outcomes (dialogue row), and birthsign
selection (character creation). This spec is the record and the
reading interface only.
