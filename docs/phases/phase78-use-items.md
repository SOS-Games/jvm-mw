# Phase 78: use items

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows [phase 77](phase77-equipment-rules.md) and
[inventory-equipment.md](../inventory-equipment.md).

## Goal

Usable things in the pack can be used from the inventory:
potions restore vitals, ingredients roll their first effect,
and books open a read pane. One unit is consumed per use.
Everything else keeps its current behavior.

## Data findings

Verified against `Morrowind.esm` in this repo's parser work:

- `ALCH` effects are repeatable `ENAM` subrecords, 24 bytes:
  effect id i16 at 0, skill i8 at 2, attribute i8 at 3, range
  i32 at 4, area i32 at 8, duration i32 at 12, magnitude min
  i32 at 16, magnitude max i32 at 20. OpenMW applies every
  effect to the drinker regardless of range.
- `INGR` carries one `IRDT` subrecord, 56 bytes: weight f32 at
  0, value i32 at 4, effect ids i32x4 at 8, skill ids i32x4 at
  24, attribute ids i32x4 at 40. No magnitudes are stored;
  eating rolls only the first effect.
- Effect indices this phase acts on (confirmed from vanilla
  potion records): RestoreAttribute 74, RestoreHealth 75,
  RestoreMagicka 76, RestoreFatigue 77. Vanilla restore
  potions are over time (magnitude per second for the
  duration); this phase applies midpoint magnitude times
  duration once, clamped to the pool maximum, keeping the
  total and simplifying the pacing. True over-time effects
  belong to the magic phase.
- `BOOK` text is the `BNAM` subrecord. Skill books also carry
  a skill id in `BKDT`; raising skills from reading belongs to
  the skills phase, so this phase only opens the text.

Ingredient roll (OpenMW): with fatigue at full,
`x = Alchemy + 0.2*Intelligence + 0.1*Luck`; a roll of 0-99
above `x` finds no effect. The item is consumed either way.
On success the first effect applies. Magnitude and duration
come from the OpenMW roll against the effect's base cost in
its `MGEF` record; `MGEF` parsing is not in this phase, so a
successful ingredient restore applies a fixed small amount
recorded here as a clearly temporary rule, to be replaced when
`MGEF` data lands. Non-restore ingredient effects do nothing
visible yet beyond consuming the item.

## Work

- Parser: `ENAM` effect lists on `ALCH`, `IRDT` effect, skill,
  and attribute ids on `INGR`, and `BNAM` text on `BOOK`, all
  stored on `EsmObject` and covered by synthetic-record tests.
- `UseRules` (pure, unit tested): potion application to
  `ActorVitals` for the restore effects above; ingredient roll
  and first-effect application; use eligibility by record type.
- Inventory rows for potions and ingredients gain a Use button;
  books gain a Read button opening a read pane (title and
  wrapped text, Close button), following the journal pane's
  text handling. Using refreshes the inventory counts.

## Tests

- Synthetic `ENAM`, `IRDT`, and book text parse correctly.
- `UseRules`: potion restores clamp at pool maxima; ingredient
  roll succeeds and fails at the formula edges; one unit is
  consumed from the counts.
- Preview capture: inventory use buttons and the read pane.

## Out of scope

Spell effects over time, fortify/drain/damage/poison effects,
scroll casting and spell learning, skill raising from books,
`MGEF` base costs, alchemy crafting.

## Checklist

- [x] Effect and book data parsed, tested.
- [x] `UseRules` with unit tests for potion and ingredient rolls.
- [x] Inventory Use and Read controls plus the read pane wired.
- [x] `:core:test` passes; preview captures; docs updated.
- [ ] Committed and pushed after the user confirms in-game.
