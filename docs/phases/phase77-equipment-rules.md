# Phase 77: equipment rules

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows [phase 76](phase76-stats-data-store.md) and
[inventory-equipment.md](../inventory-equipment.md).

## Goal

The player can equip and unequip what they carry. Worn gear is
tracked per slot, shown in the inventory and on the character
sheet, and stays consistent through barter. NPC dressing keeps
its current visual auto-equip; this phase is the player's worn
set, following OpenMW's manual equip model (the player never
auto-equips).

## Slots and data findings

OpenMW worn slots (19): Helmet, Cuirass, Greaves, LeftPauldron,
RightPauldron, LeftGauntlet, RightGauntlet, Boots, Shirt,
Pants, Skirt, Robe, LeftRing, RightRing, Amulet, Belt,
CarriedRight (weapon), CarriedLeft, Ammunition. Slot for an
item comes from its record type fields, not body parts:

- `ARMO` by `AODT` type (Helmet 0, Cuirass 1, LeftPauldron 2,
  RightPauldron 3, Greaves 4, Boots 5, LeftGauntlet 6,
  RightGauntlet 7, Shield 8, LeftBracer 9, RightBracer 10):
  slots 0, 1, 3, 4, 2, 7, 5, 6, 17, 5, 6 in that order.
- `CLOT` by `CTDT` type (Pants 0, Shoes 1, Shirt 2, Belt 3,
  Robe 4, RightGlove 5, LeftGlove 6, Skirt 7, Ring 8,
  Amulet 9): slots 9, 7, 8, 15, 11, 6, 5, 10, 12 or 13, 14.
- `WEAP` by `WPDT` type (ShortBladeOneHand 0, LongBladeOneHand
  1, LongBladeTwoHand 2, BluntOneHand 3, BluntTwoClose 4,
  BluntTwoWide 5, SpearTwoWide 6, AxeOneHand 7, AxeTwoHand 8,
  MarksmanBow 9, MarksmanCrossbow 10, MarksmanThrown 11,
  Arrow 12, Bolt 13): Arrow and Bolt go to Ammunition (18);
  thrown weapons to CarriedRight stacking; all others to
  CarriedRight. Two-handed types (2, 4, 5, 6, 8, 9, 10) block
  the shield slot.

Parser additions this phase: `WPDT` type i16 at offset 8 and
weight f32 at offset 0 (weight also read for the other item
heads at their known offsets), stored on `EsmObject` as
`weaponType` and `weight`.

## Rules

`EquipRules` (pure, unit tested) works on the player's owned
counts (id to units, gold excluded) and a worn map (slot to
item id). One worn unit per slot, drawn from the owned counts;
carried totals do not change on equip or unequip.

- `equip`: item must be owned and equippable into its slot.
  Rings take LeftRing, then RightRing, then refuse. A shield
  refuses while a two-handed weapon is worn; a two-handed
  weapon refuses while a shield is worn. Equipping into an
  occupied slot swaps the old item back to carried-only. Ammo
  equips as a stack (no count change beyond worn marking).
- `unequip`: clears the slot.
- After any other loot change (take, drop, barter), worn units
  beyond the owned count are pruned, lowest slot first.
- Equipped items remain sellable in barter (their unit leaves
  the owned counts and the worn mark prunes with it).

## UI

- Inventory rows gain Equip or Unequip buttons on rows that can
  equip, and a worn marker on equipped rows. The pane rebuilds
  after each action, as it already does on open.
- Character sheet gains a worn list (slot name and item name).

## Tests

- `EquipRules` unit tests: slot mapping for every armor and
  clothing type, ring order, shield and two-handed refusal both
  ways, swap on occupied slot, ammo marking, prune after loss.
- Parser test: synthetic `WPDT` type and weight land correctly.
- Preview capture: inventory with equip buttons and worn marks.

## Out of scope

Item condition, enchantment effects, armor rating numbers,
NPC re-equip on trade, paper-doll visuals, weight limits.

## Checklist

- [x] `WPDT` type and item weights parsed, tested.
- [x] `EquipRules` with unit tests for the cases above.
- [x] Inventory equip controls and sheet worn list wired.
- [x] `:core:test` passes; preview capture; docs updated.
- [ ] Committed and pushed after the user confirms in-game.
