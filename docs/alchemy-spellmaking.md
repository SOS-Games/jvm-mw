# Alchemy, spellmaking and enchanting stations

Making potions, making spells, and charging gear at stations.
Breakdown of the **Alchemy, spellmaking and enchanting stations**
row in [big-topics.md](big-topics.md). The combat half (drinking,
casting, enchanted wear) is specced in
[combat magic](combat-magic.md); this spec owns crafting.

## Where things stand

- Crafting screens and pure rules landed with the mwgui batch and
  were wired in the spell-service pass (Dec 2026): using an
  apparatus item opens alchemy with the best owned tools, brews
  consume ingredients and insert generated potion records;
  spellmaking at a SPELLMAKING-service NPC inserts a generated
  spell and teaches it; enchanting (NPC service or filled soul gem)
  inserts a generated enchantment on a cloned item record.
- Crafting skill gains landed (crafting gains slice, Dec 2026):
  each successful brew trains Alchemy (failed rolls still spend the
  ingredients), eating an ingredient trains only when its effect
  lands, a good repair trains Armorer, charging with a soul gem
  trains Enchant either way and always spends the gem, and making
  your own enchantment rolls against your Enchant skill (a failed
  roll destroys the gem). Buying the service trains nobody, as in
  the original. The Acrobatics skill index was also repaired
  (jump and fall training now reach Acrobatics, not Sneak).
- Still missing: station activation at the alembic set and altars
  (script-driven upstream), batch self-enchanting of thrown items
  (one item at a time for now), the Lua item-consumed event on
  drinking and eating, and the per-unit player inventory cut
  (condition, charge, and soul stay pooled per record until then).
- Alchemy, enchanting, and spellmaking skill values exist on the
  player stats (attributes and skills row).

## Design

- **Ingredients carry effects.** Parse the effect lines each
  ingredient and finished potion carries. A potion is data: effect
  lines plus magnitude rules, created by brewing, stored as an
  inventory entry through the inventory spec. Drinking applies the
  lines through combat magic's instance type, already specced.
- **Brewing checks the apparatus.** Mortar, alembic, calcinator,
  and retort tiers gate which effects a brew can keep, following
  the data's tier rules where present. Failed brews produce the
  data's failure result, never a crash and never silent loss.
- **Spellmaking writes a spell record.** Chosen effect lines,
  resolved by the magic spec's cost rules, become a spell the
  caster knows. The record is generated data held in memory, same
  shape as parsed spells, so casting needs no second path.
- **Enchanting writes gear.** Effect lines plus a soul gem charge
  become an enchantment on one item, held as generated data on the
  inventory entry. Worn and held effects already flow through
  combat magic; this spec owns creating them, at the altar, with
  the right apparatus nearby.

## Slices

1. Ingredient and potion effect data parsing, with brewing as a
   pure data rule: inputs plus apparatus tier in, potion lines or
   failure out. Headless tests, no screens.
2. Spellmaking producing a castable generated spell, reusing combat
   magic casting exactly.
3. Enchanting at the altar with soul gem charge, then apparatus
   purchase through trading.

## Controls and readouts

- `jvmmw.debug.craft=0` disables crafting results (brews fail
  soft), so other systems test without stations.
- The dump command prints one ingredient's lines and one generated
  spell's cost breakdown, in the `probe` style.
- Station use goes through the existing `E` activation verb; no
  new input path.

## Checks before calling it done

- Unit tests: apparatus tiers gate effects as data says, generated
  spells cost what the parsed rules compute, enchanting consumes
  exactly one charged gem.
- In game: brew a known recipe and drink it, make a spell and cast
  it, enchant a blade and watch its effect land on hits.
- No allocations per frame from crafting state; generated records
  are created on the crafting action only.

## Non-goals

Grand soul gem tiers beyond what data carries, scroll and potion
mass production balance, and any crafting UI beyond the screens
the HUD row provides. Effect *rules* stay in combat magic; this
spec owns producing the inputs.
