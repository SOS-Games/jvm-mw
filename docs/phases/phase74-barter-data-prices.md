# Phase 74 — Barter data and price rules

Status: DONE (implemented and tested; in-game check rides with
phase 75). First slice of [trading-services.md](../trading-services.md).
Groundwork only: parse what a merchant holds and what things are
worth, and make prices plus transfers pure, tested rules. No
window yet (phase 75).

## Change

### Parse (EsmFile)

- NPC record: gold pool (`NPDT` gold field, both forms), `AIDT`
  services bitfield, and for the 52-byte form the mercantile
  skill plus personality and luck attributes (other skills stay
  unread). `NPCO` inventory counts are kept (today only ids are).
- Item values for the tradeable record types that do not carry
  one yet: `WEAP`, `BOOK`, `MISC`, `INGR`, `ALCH`, `LOCK`,
  `PROB`, `APPA` (armor and clothing already parse theirs).
  Offsets follow OpenMW's record headers.

### Rules (`BarterRules`, pure, unit-tested)

- Prices follow OpenMW's `getBarterOffer` shape with fatigue
  terms at full (1.0): the player's term mixes disposition,
  mercantile, luck, and personality; the seller's term mixes
  their mercantile, luck, and personality. Buy price is the
  marked-up side, sell price the marked-down side; base value
  0 stays 0, everything else floors at 1 gold. Player
  mercantile comes from `jvmmw.debug.mercantile` (default 0)
  until a stats system exists; seller stats come from the NPC
  record, with named neutral defaults for autocalc records.
- Sellable stock is the inventory counts minus one worn copy
  per worn item id (the app supplies worn ids from dressing),
  dropping non-positive counts.
- Transfers move one unit and gold together: buying needs
  stock and buyer gold; selling needs the item and merchant
  gold. Any shortfall refuses with no change. Gold in the
  player list is the `gold_001` stack count.

## Expected effect (to verify in game)

Nothing visible. Data checks: a known merchant (Seyda Neen
trader) parses with stock counts, a gold pool, and services
bits set; the debug merchant dump (phase 75 readout) shows it.

## Tests

1. Parse tests on synthetic bytes: NPDT gold in both forms,
   services bits, mercantile/personality/luck offsets, NPCO
   counts, item value offsets per record type.
2. Rule tests: price monotonic in mercantile and disposition,
   zero base stays zero, floor at 1, worn exclusion, transfers
   conserve gold and refuse cleanly when short.

## In-game test (user runs it)

None this phase beyond "still starts" (phase 75 carries the
visible check).

## Non-goals

Restocking over time, haggle offers above/below the computed
balance, buying stolen goods rules (crime row), and any
training/repair/spellmaking verb.

## Landing checklist

- [x] NPC gold/services/stats and NPCO counts parsed, tested.
- [x] Item values parsed for the tradeable types, tested.
- [x] `BarterRules` prices and transfers with unit tests.
- [x] `:core:test` and compile pass; trading doc updated.
- [ ] Committed and pushed after the user confirms in-game.
