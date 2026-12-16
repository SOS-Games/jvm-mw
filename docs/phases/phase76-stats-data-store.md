# Phase 76: stats data and the player store

Status: DONE (implemented and tested; awaiting the user's in-game test). First slice of [attributes-skills.md](../attributes-skills.md).

## Goal

Every NPC carries its attribute and skill numbers, the player has
a real stats store, barter prices read the player's mercantile
from it, and the character sheet shows attributes and skills.
No training, leveling, or birthsigns yet.

## Data findings

NPC `NPDT` 52-byte form (offsets inside the subrecord, already
partly parsed for trading): level i16 at 0, attributes 8x u8 at
2-9 (Strength, Intelligence, Willpower, Agility, Speed,
Endurance, Personality, Luck), skills 27x u8 at 10-36
(Mercantile is index 24, which phase 74 already reads), padding
at 37, health/magicka/fatigue u16 at 38/40/42, disposition,
reputation, rank, padding, gold i32 at 48. The 12-byte form
stores only level, disposition, reputation, rank, and gold;
its numbers are derived at runtime in OpenMW (autocalc).

Skill governing attributes are not in `NPDT`. They live in
`SKIL` records: `INDX` i32 index, `SKDT` 24 bytes with
governing attribute i32 at 0 and specialization i32 at 4.
Vanilla governing table (for tests and the sheet fallback):
Strength: Armorer, BluntWeapon, LongBlade, Axe, Acrobatics;
Intelligence: Enchant, Conjuration, Alchemy, Security;
Willpower: Destruction, Alteration, Mysticism, Restoration;
Agility: Block, Sneak, LightArmor, Marksman; Speed:
Athletics, Unarmored, ShortBlade, HandToHand; Endurance:
MediumArmor, HeavyArmor, Spear; Personality: Illusion,
Mercantile, Speechcraft; Luck: none.

Class favored attributes and major/minor skills live in
`CLAS` records (`CLDT` 60 bytes: 2 favored attribute indices,
specialization, 5 [minor, major] skill pairs, playable,
services). Autocalc derivation from class, race, and level is
OpenMW formulas (`autoCalculateAttributes/Skills`); that
derivation is a later phase. This phase stores the class data
and marks autocalc NPCs so the derivation can land without
reparsing. Prices keep the current fallback numbers for
autocalc merchants until then.

## Work

- `EsmNpc` gains `attributes[8]`, `skills[27]`, and `autocalc`
  (true for the 12-byte form). The 52-byte branch fills all
  fields; the 12-byte branch fills level/disposition/gold as
  today and leaves the arrays zeroed.
- `SKIL` records parse into `EsmSkill` (index, governing
  attribute, specialization) held by `EsmFile` by index.
  `CLAS` records parse into `EsmClass` (favored attributes,
  specialization, 5 skill pairs, playable, services) by id.
- `PlayerStats` (actor package): attribute and skill arrays
  with named accessors and the vanilla name/governing tables.
  The player starts at the level-1 base before race and class
  choices exist: every attribute 40, every skill 5, except
  mercantile seeded from `jvmmw.debug.mercantile` so the old
  tuning knob keeps working until stats are set for real.
- Barter price feeds read player mercantile, luck, and
  personality from `PlayerStats` instead of the debug var and
  the fixed 40s.
- Character sheet gains an attributes block and a skills block
  (name, value, governing attribute), rebuilt on open as today.

## Tests

- Synthetic `NPDT` 52-byte and 12-byte records: all fields land
  in the right slots; mercantile index 24 agrees with phase 74.
- Synthetic `SKIL` and `CLAS` records parse their fields.
- `PlayerStats` defaults and accessors; price feed uses the
  store (a mercantile change moves the computed price).

## Out of scope

Autocalc derivation, training, leveling, birthsigns, race/class
selection, derived health from Endurance, skill raising.

## Checklist

- [x] Full NPC attributes/skills parsed, autocalc marked, tested.
- [x] `SKIL` and `CLAS` parsed, tested.
- [x] `PlayerStats` store feeds barter prices and the sheet.
- [x] `:core:test` passes; stats and trading docs updated.
- [ ] Committed and pushed after the user confirms in-game.
