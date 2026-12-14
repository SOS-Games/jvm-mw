# Inventory and equipment

The carry list every actor owns: what they hold, what they wear, and
what using an item does. Breakdown of the **Inventory and
equipment** row in [big-topics.md](big-topics.md). This is data
plumbing, not screens; the character and paper-doll displays belong
to [Magic and stats sheets](big-topics.md). Combat, magic, and
trading all build on this spec.

## Where things stand

- NPC inventory is parsed: `EsmNpc.inventory` is the list of item
  ids from the ESM, and `autoEquip` dresses people from it, preferring
  armor over clothes and higher value within a kind. Body-part slots
  (`PRT_*`) and armor and clothing types are already modeled on
  `EsmObject`, along with a base `value`.
- The player has no carry list. Taking an item records its ref key
  in `takenKeys` so it stays gone across cell swaps, and unparents
  the mesh. Nothing remembers owning it, and there are no counts.
- There is no gold anywhere: no balance, no gold item, no prices
  beyond the raw `value` field.
- Containers play a lid animation only. Nothing inside a container
  is listed, movable, or takeable as a group.

## Design

- **One list type for everyone.** People, creatures, the player,
  and containers all hold the same structure: entries of item id
  plus count. Stacks merge by id. Gold is a stack of the gold item
  itself, so no second currency variable exists to disagree with
  the list.
- **Take becomes transfer.** Picking up a world item moves its count
  into the taker's list and keeps the `takenKeys` record, so the
  world side and the carry side can never double-spawn an item.
  Dropping runs the transfer the other way and re-places the mesh.
- **Equip is a view, not a copy.** The equipped set is derived from
  the list plus the slots the body already knows (`autoEquip` rules
  generalized): one weapon, armor by body part, clothes under
  armor. Equipping never removes the entry, only marks it. The
  worn mesh follows the existing part system.
- **Use is a verb per kind.** Drink and eat apply magic effects
  (combat magic spec). Reading opens text (book content is its own
  later slice). Wielding sets the combat weapon. Using a tool
  (probe, lockpick, repair) waits for the systems that consume it.
- **Weight is a sum, capacity is not ours.** The list reports total
  weight once item weight is parsed. How much weight encumbers is a
  stats question owned by [Leveling / stats](big-topics.md); this
  spec only hands it the number.

## Slices

1. The shared list type and take-as-transfer for the player, with a
   headless dump command listing the carry list and gold, in the
   style of the `probe` walk command.
2. Equip and use for the player: worn weapon and armor from the
   list, potion drinking through the magic effect entry point.
3. Gold as a stack, total weight readout, drop and re-pickup, and
   container lists using the same type behind the existing lid
   animation.

## Controls and readouts

- Debug vars gain nothing here; the dump command owns reporting.
- F3 gains `carry=<entry count> gold=<n>` once slice 1 lands, so a
  dump proves taking and dropping worked.
- `jvmmw.debug.combat=0` does not apply here; inventory always works,
  it is storage, not damage.

## Checks before calling it done

- Unit tests: stacks merge and split, transfer never duplicates,
  equip derives from the list without consuming entries, gold is
  just a stack.
- In game: take an item and find it in the dump list, swap cells
  and confirm it stays taken and carried, drink a potion and see
  its effect, drop and retake the same item.
- Headless checks reuse the item-pick path the take button already
  uses; no new picking code.

## Non-goals

Inventory screens and the paper doll (stats sheets row), merchant
prices and barter (trading spec), item condition and repair wear,
and stack splitting UI beyond what the rules need. Encumbrance
movement effects belong to the stats row, fed by the weight sum.
