# Combat core: vitals and damage

The shared rules every other combat piece settles into: who has how
much health, what a hit does to it, and what death means. Breakdown
of the **Combat core** row in [big-topics.md](big-topics.md). This is
the foundation slice; without it, melee, ranged, magic, and actor AI
have nothing to agree on.

## Where things stand

- `ActorVitals` holds current and base health, magicka, and
  fatigue per actor and for the player (phase 76 stats plus the
  earlier vitals slice); the HUD bars read the player's pools.
- Phase 79 parses the combat numbers and adds the pure
  `CombatRules` formulas (hit chance, melee and hand-to-hand
  damage, shield block, armor reduction, fatigue costs):
  `WPDT` damage/speed/reach/health/flags and `AODT` rating/health
  on `EsmObject`, and level, attributes, combat stat, and the six
  attack numbers on `EsmCreature`.
- Phase 80 applies strikes through `ActorVitals.damage`: the
  player's left-click or **F** swing and actor strikes both
  resolve in `CombatRules`. A killed NPC freezes as a lootable
  corpse (E opens the loot pane); a killed creature is removed.
- BBC-style mode (`jvmmw.debug.balancedCombat`, on by default):
  every swing connects unless blocked (both directions), +20
  Speed as a stat (no walk-speed change), player Strength +1 per 5 weapon skill
  (cap 20), actors +10 Strength, and fatigue and magicka regen
  1 point per second. Missing BBC pieces are tracked in
  [balanced-combat.md](balanced-combat.md). Player death shows
  a message, refills the pools, clears hostility, and revives
  where they fell. Killed creatures stay as corpses like people
  (their loot is still missing).
- Phases 83-84 add the magic channel: effect instances tick
  through `ActorVitals` (damage, restore, and fortify bonuses
  on the maxima), and a tick death runs the same corpse,
  removal, and player-respawn paths as a strike death.
- Still missing: condition
  scaling (weapon and armor health parse but are unused), armor
  skill scaling, knockdown and true hand-to-hand fatigue
  routing, creature corpse loot, and NPC gold transfer on
  death.
- Actors play swing, flinch, and (people) death animations
  (`playGroup` segments in `NpcMannequin`); the player body in
  third person (**V**, on by default) plays swing, walk, and
  idle clips from the same groups.

## Design

A small vitals record per actor, owned by the actor system, not by
the mesh code:

- **Three pools per actor:** health, magicka, fatigue. Stored as
  current and base values. Base values come from the ESM stats data
  once parsed; until then a per-kind default (person, creature)
  stands in, set from data tables rather than tuned numbers in code.
- **One damage entry point:** `applyDamage(target, amount, kind,
  source)`. Kinds in v1: slash, chop, thrust, blunt from melee;
  shot from ranged; and one open-ended effect channel the magic spec
  fills. Everything (weapon hits, spells, creature attacks, falls
  later) goes through this one door.
- **Armor step:** worn armor rating reduces physical damage by the
  Morrowind formula shape (rating scaled against the hit). Armor
  values arrive with the weapon and armor data parsing in the melee
  spec; core only defines where the reduction plugs in.
- **Fatigue gates effort, not survival:** attacks and spell casts
  check and spend fatigue. At zero fatigue, swings slow and hits
  weaken, but nobody dies of it in v1.
- **Death is a state, not removal:** at zero health the actor stops,
  plays its death group if one exists, and stays as a corpse mesh.
  What happens to its inventory and whether it ever comes back is
  the outcomes slice below, owned here so the other specs can point
  at it.

## Slices

1. Parse the stats data for NPCs and creatures; per-actor vitals with
   defaults where data is missing. No damage yet. Prove the numbers
   with debug readouts. **Done**: NPDT pools parse for NPC (52-byte
   form) and creature records; autocalculated NPCs take person
   defaults. `ActorVitals` holds current/base pools per actor and
   for the player; the HUD bars read the player's.
2. The damage entry point with the armor step stubbed to pass
   through. A debug command applies damage to the nearest actor so
   the death state can be reached and seen before any weapon exists.
3. Death outcomes: corpse stays, inventory becomes lootable through
   the existing take path, player death shows a dead state instead
   of silently falling. Creature respawn on cell reload; named
   people stay dead. Crime and faction consequences stay with the
   [Crime / factions / rest](big-topics.md) row; core only records
   who struck the blow.

## Controls and readouts

- `jvmmw.debug.combat=0/1` turns damage off globally. With it off,
  death never triggers and pools never move.
- F3 gains `hp=<nearest actor health>` is wrong for a dump; instead
  the targeted actor readout (if any) and the player pool line:
  `vitals=<health>/<magicka>/<fatigue>` for the player once a player
  body exists, and debug-console actor queries for NPCs.
- A headless debug command prints one actor's pools and base values,
  the same style as the `probe` walk command.

## Checks before calling it done

- Unit tests: damage reduces health, armor step reduces physical
  kinds only, death at zero stops further pool changes, fatigue
  spending never drives health.
- In game: debug damage kills a creature and a person; corpses lie
  still, stay lootable, and do not resurrect on cell reload; the
  player death state shows and the game stays usable.
- Frame time unchanged with combat off; pools update on the actor
  tick, never per frame per actor when nothing changed.

## Non-goals

Skills and leveling (own big topic), creature and NPC combat
behavior (combat AI spec), knockback physics, dismembering or
ragdoll corpses, and any HUD beyond the debug readouts. A Morrowind
style health bar needs the full UI topic.
