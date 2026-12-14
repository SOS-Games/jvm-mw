# Combat magic: spells and effects

Cast spells, enchanted gear, and the effects they apply. Breakdown
of the **Combat magic** row in [big-topics.md](big-topics.md), and
the combat-facing half of the **Magic / alchemy / enchant** row
there. Depends on [combat core](combat-core.md) for damage, on
[combat ranged](combat-ranged.md) for bolt flight, and on
[combat melee](combat-melee.md) for touch-range delivery.

## Where things stand

- No spell, enchantment, or effect record is parsed. The ESM reader
  takes placeable objects, NPCs, creatures, books, and land; `SPEL`,
  `ENCH`, and `MGEF` records pass through unread.
- Actors have no magicka pool (see combat core). Cast animation
  groups exist in the data files but are never played.
- Alchemy ingredients are takeable meshes. Drinking or eating
  anything does nothing yet.

## Design

- **Effect data first.** Parse the effect table the game ships:
  one row per effect kind with its school, base cost, and flags.
  Spell and enchantment records then read as lists of effect lines:
  kind, magnitude range, duration, area, and range kind (self,
  touch, target). Nothing is invented where the data is silent.
- **One effect instance type.** When a spell lands, each effect line
  becomes a timed instance on the target: kind, strength, ticks
  left. Instances tick on the actor update, never per render frame,
  and expire back into core's pools. Harmful kinds subtract through
  the core damage entry point; helpful kinds (fortify, heal,
  restore) move pools the other direction through the same door.
- **Casting.** A cast spends magicka, checks fatigue, plays the cast
  group, and delivers by range kind: self applies at once, touch
  uses the melee reach arc, target launches a bolt on the ranged
  path with the effect list as payload. Failure at zero magicka
  plays the fizzle and spends nothing.
- **Enchanted gear.** A weapon or garment with an enchantment
  applies its effect lines on hit or while worn, through the same
  instance type. Charge is a later slice; v1 enchantments are
  constant-effect only.
- **Alchemy is the delivery cousin, not combat itself.** Potions
  apply their effect lines on use through this same instance type.
  Ingredient mixing and brewing stay with the alchemy half of the
  parent row and are specced apart when that slice comes.

## Slices

1. Effect, spell, and enchantment data parsing with a headless dump
   command listing a spell's lines, in the style of the `probe`
   walk command. No casting yet.
2. Target-range casting: magicka cost, cast group, bolt flight,
   effect instances on the victim ticking and expiring.
3. Self and touch casting, then constant enchantments on worn gear
   and held weapons, then potion use through the take-and-use path.

## Controls and readouts

- `jvmmw.debug.combat=0` (core) blocks harmful effects; helpful
  effects still apply so healing spells stay testable.
- F3 gains `effects=<count on player>` when nonzero, and the debug
  console can list one actor's live instances with ticks left.
- Cast failure reasons (no magicka, no target, interrupted) print
  to the same last-action line the swing readout uses.

## Checks before calling it done

- Unit tests with synthetic spell data: cost charged once, bolt
  delivers its lines on impact only, instances expire on schedule,
  reapplying refreshes instead of stacking past the data's cap.
- In game: a damage spell ticks a creature down through core,
  a heal spell raises the player pool, touch spells need reach the
  same way melee does, enchanted gear works worn and held.
- No per-frame allocation while instances tick; expiry writes back
  to pooled lists.

## Non-goals

Spell making UI, summoning and daedric entities, bound weapons,
effect visuals and particles beyond a debug tint, enchanting at a
mage guild altar, and alchemy crafting. Those belong to the parent
**Magic / alchemy / enchant** row or the full UI topic.
