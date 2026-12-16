# Trading and services

Buying, selling, and paying people for work. Breakdown of the
**Trading and services** row in [big-topics.md](big-topics.md).
Depends on [inventory and equipment](inventory-equipment.md) for
stocks and gold, and on [dialogue / journal](big-topics.md) for how
a conversation reaches a merchant. Price skill values come from
[Leveling / stats](big-topics.md) behind a plain reading interface.

## Where things stand

- Base `value` is parsed for every tradeable item type (weapons,
  books, misc, ingredients, potions, locks, probes, armor,
  clothing), and NPC records carry gold pool, services flag,
  mercantile/personality/luck, and inventory counts.
- Prices follow OpenMW's barter formula (fatigue at full),
  unit tested in `BarterRules`. Your mercantile, luck, and
  personality come from the player stats store (phase 76);
  mercantile seeds from `jvmmw.debug.mercantile` at start.
- Talking to a merchant offers a **Barter** topic. The barter
  window (phase 75) shows their sellable stock (your carry list
  minus worn gear) and your goods, builds buy and sell piles by
  clicking, and moves items and gold on **Offer**. A merchant
  too short on gold refuses the whole offer with a reason.
  Partial payment and haggling are not in yet.
- Training, repair, and spellmaking are parsed as services bits
  only; their verbs belong to stats, condition, and magic.

## Design

- **Stock is a carry list with a keeper.** A merchant's sellable
  goods are their inventory list (same type as the inventory spec's),
  minus what they wear. Stock counts sell down and refill only by
  the original game's restock rules, parsed from data where present
  and left as-is (no restock) where silent.
- **Gold sits on both sides.** Buyer and seller each hold the gold
  stack from the inventory spec. A trade moves items one way and
  gold the other; neither side can pay gold it does not hold.
- **Prices are one pure function.** Given base value, mercantile
  skill on each side, and item condition when that exists, it
  returns buy and sell prices. The function is unit tested without
  any UI. Until the stats row supplies skills, both sides read a
  neutral default from a debug var, never a hidden constant.
- **Services are purchases with a verb each.** Training raises a
  skill (stats row owns skill growth). Repair restores item
  condition (condition itself is an inventory subproblem, specced
  there when it comes). Spellmaking and enchanting belong to the
  magic row; this spec only prices the visit. A service the data
  does not offer is simply unavailable, with a nothing-to-offer
  answer, never a crash.
- **Who trades is data.** The services flag in `AIDT` plus stock
  presence decides. A person with no stock and no services flag
  answers dialogue normally and never opens barter.

## Slices

1. Merchant data: parse stock counts, merchant gold, and the
   services flag; a headless dump lists one merchant like the walk
   `probe` lists a spot. No transactions yet.
2. The price function and buy/sell transfers as pure rules over the
   two carry lists, unit tested headless: gold never goes negative,
   stock and gold move together, worn gear is not sellable stock.
3. The barter screen behind the HUD and menus topic, entered from
   dialogue, plus paid services one verb at a time as their owning
   rows land.

## Controls and readouts

- `jvmmw.debug.merchantGold=<n>` overrides merchant gold for tuning
  tests, in the style of the other debug vars.
- F3 needs nothing here; the dump command reports one merchant's
  stock, gold, and services on request.
- Failed trades (not enough gold, item not for sale) say why in the
  same last-action line the combat readouts use.

## Checks before calling it done

- Unit tests: price function monotonic in skill and value, trades
  conserve items plus gold, empty stock refuses cleanly.
- In game: buy a weapon and watch gold and stock change, sell
  loot until the merchant runs out of gold, walk to a non-merchant
  and confirm no barter opens.
- Crime hooks stay with the crime row: selling stolen goods and
  their flags are recorded here as an interface, enforced there.

## Non-goals

Auction or market simulation, merchant restocking schedules beyond
the data's own fields, haggling dialogue trees, and guild or
faction pricing. Training, repair, and spellmaking depth belong to
their owning rows; this spec owns the paying.
