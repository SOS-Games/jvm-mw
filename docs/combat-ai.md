# Combat AI: who fights whom, and when

Detection, target choice, and the fight and flee behavior that
drives swings, shots, and casts. Breakdown of the **Combat AI** row
in [big-topics.md](big-topics.md). Depends on
[combat core](combat-core.md), [combat melee](combat-melee.md), and
[combat ranged](combat-ranged.md). Sits beside
[ai-packages.md](ai-packages.md), which owns the static package list.

## Where things stand

- `AiPackage` knows wander, travel, follow, escort, and activate.
  Combat is not a package kind; the runtime pushes it later in the
  original game, so nothing in the data names a fight directly.
- The `AIDT` row (hello, fight, flee, alarm, services) is not
  parsed. NPCs therefore have no aggression numbers.
- Actors run their front package only: wander with duration, travel
  within one cell, follow, escort. Phase 80 added a minimal fight
  step ahead of the packages, not a package kind: a creature turns
  hostile within 1024 of the player, an NPC turns hostile only
  after a landed player hit (blocked counts, a miss does not),
  both chase, face the player, and strike in reach, and both go
  passive again past 4096. The package stack is untouched, so
  ending a fight resumes the front package.
- Still missing: `AIDT` fight/flee/alarm numbers, detection
  distance and facing cone, awareness rolls, fleeing, packs, and
  hostile-versus-hostile fights. Actors only ever fight the
  player, and only the player can target actors.
- Actors still walk through walls and each other (leftover physics
  work), and use Detour paths for wander destinations.
- Parity pass (OpenMW `f4bec41`): the pure rating and aim math from
  aicombataction.cpp and aicombat.cpp now lives in `CombatRules`
  (`suggestCombatRange`, `maxAttackDistance`, `vanillaRateFlee`,
  `makeFleeDecision`, `fightDistanceBias`, weighted
  `chooseBestAttack`, and aim lead in `fireRanged`/`fireCast`), with
  `engine combat.ai` dumping the values. The fight step itself still
  differs: no action ratings, potions, fleeing, or combat movement.
  Ledgers: [aicombat](parity/apps_openmw_mwmechanics_aicombat.cpp.md),
  [aicombataction](parity/apps_openmw_mwmechanics_aicombataction.cpp.md).

## Design

- **Parse `AIDT`.** Hello, fight, flee, and alarm values per NPC.
  Creatures take their temperament from data where present and from
  a per-kind default otherwise. These numbers are the whole tuning
  surface; no behavior constants hide in code beyond ranges the
  debug vars expose.
- **Detection.** An actor notices another actor when the watcher is
  inside sharing range and view: distance cap tuned per watcher,
  facing cone, and a clear line from the Bullet world. Being struck
  is noticed instantly regardless of facing. Detection ticks at
  actor rate, staggered so a crowd never all tests on one frame.
- **Fight package.** A fight is a runtime package pushed ahead of
  the static list, the way the original game does it. It ends when
  the target is dead, fled out of range, or the fight value says
  the actor gives up. Underneath: follow the target on Detour
  paths, stop at weapon reach, swing or shoot or cast by range and
  gear, keep facing the target while busy.
- **Flee.** Below the flee threshold of current health, a creature
  or person turns and runs from the threat, using the same path
  following as wander. Reaching safety or regaining health ends it.
- **Alarm and crime.** Since batch-next27 the crime row owns this:
  guards with a bounty of 1000 or more pursue to arrest dialogue
  on sight (10000 attacks), and crime reports can turn witnesses
  hostile through this spec's engage path. The full AiPursue
  package driver remains deferred; the bounded chase lives in
  the mannequin beside hostility.
- **Creatures** use natural attacks from their data and the same
  fight and flee shell. Flying and swimming creatures keep their
  movement kinds; detection ranges shrink in water.

## Slices

1. `AIDT` parsing plus detection and debug readouts. Nobody fights
   yet; a watched actor reports noticed targets in the dump.
2. Fight package for melee actors against the player and each other:
   approach, swing, stop at death or give-up.
3. Flee by threshold, ranged and caster actors choosing by range,
   creature packs sharing a target, alarm raised toward the crime
   row.

## Controls and readouts

- `jvmmw.debug.combat=0` (core) means nobody can be hurt, so fights
  cannot start; detection still reports.
- F3 gains `foes=<actors fighting near player>` and the debug
  console lists one actor's state: package stack, target, pool
  percent.
- Target choice is explainable from the dump: who noticed whom, at
  what distance, is printed by the probe-style dump command.

## Checks before calling it done

- Unit tests with synthetic actors: detection respects distance and
  facing, a hit from behind registers, fight ends on target death,
  flee starts below threshold and ends at safety.
- In game: a wild creature attacks unprovoked in its range and
  ignores the player outside it; a struck guard fights back and
  stays fought until one side stops; fleeing rats break off at the
  authored threshold.
- Crowd cost measured with many actors in one cell; detection stays
  staggered and off the render thread path.

## Non-goals

Surrender and yielding, tactics packs and formation fighting,
mounted combat, stealth detection states, and any dialogue greeting
behavior. Those wait on their own rows. The guard arrest chase
is the crime row's bounded seam; guards, bounty, and jail stay
there, not in this spec.
