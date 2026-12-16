# Balanced combat mode (BBC-style)

Our built-in version of Better Balanced Combat (Nexus 46596),
controlled by `jvmmw.debug.balancedCombat` (default on, also on
the engine console). Breakdown of the **Combat core** row in
[big-topics.md](big-topics.md). Unlike the mod, this is a runtime
toggle, not ESM edits: game data is untouched and one variable
turns vanilla rules back on.

## Included

- 100% hit chance for player, NPCs, and creatures. Swings still
  cost fatigue, and a shield block roll can still stop a hit.
- +20 Speed as a stat. Walk speed does not scale with it:
  normal pace sits close to NPC speed, and fast movement is
  the separate dev travel mode (`jvmmw.debug.travelMode`,
  off by default).
- Player Strength +1 per 5 weapon skill levels with a weapon
  drawn, capped at +20.
- NPCs and creatures +10 Strength.
- Magicka regen 1 point per second; fatigue regen 1 point per
  second (our vanilla baseline is no regen).

## Missing pieces

From the BBC description, still to build here:

- **Spell and effect rewrites.** Fortify Attack effects become
  mild Strength, Sanctuary becomes Fortify Block, Blind becomes
  Drain Block, and those effects leave spellmaking/enchanting.
  Blocked on spells and enchantments existing at all; when magic
  lands, these are effect mappings in spell resolution, not data
  edits. Ranged weapons shipped in phases 81-82, and BBC's
  guaranteed hit already applies to projectile resolution.
- **Weapon data rebalance.** BBC ships Chantox's range fixes and
  damage rebalance as ESM edits. Ours would be load-time
  adjustments over parsed weapon records; needs a decision on
  how much of the table to carry.
- **Burden offsets.** Player Burden 5 per 5 skill levels and
  actor Burden 50 even out the Strength carry-weight buff.
  Blocked on an encumbrance/carry-weight system, which does not
  exist yet.
- **Actor Speed in locomotion.** Actor move and chase speeds are
  debug constants, not derived from the Speed attribute, so the
  +20 Speed boost does not quicken actors yet.
- **AI swing pacing around guaranteed hits.** BBC fixes knock-on
  issues from setting hit chance to 100% (skill-gain pacing,
  combat messages). We have no skill gains from combat, no
  enchantment charges, and no knockdown yet; revisit when those
  systems arrive.
