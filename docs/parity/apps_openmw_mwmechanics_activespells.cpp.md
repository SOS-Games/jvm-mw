# Parity ledger: apps/openmw/mwmechanics/activespells.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| update / updateActiveSpell | 235-376, 376-520 | EffectInstances.tick and NpcMannequin tick sites | DIFFERS: durations tick and expire the same way; OpenMW re-rolls each continuous magnitude every frame (ported this pass with the per-tick roll), but Java keeps the resistance multiplier fixed at application instead of re-rolling resistance per tick, and there is no want-to-sleep timing |
| addToSpells | 135-233 | EffectInstances.applyLines (same-source refresh) | DIFFERS: Java refreshes an existing same-source instance instead of merging parameters, and never removes then re-adds on duration-class change |
| mergeActiveSpells / removeEffectsWithType | 83-133 | None | DIFFERS: no merge pass and no type-based purge exists (purge lands with the cure kinds) |
| initActorSpells / updateInitialEffects (equipment effects) | 522-620 | None | MISSING: constant-effect enchantments on worn items are never applied in Java |
| getActiveEffects | 620-710 | NpcMannequin.effectAggregate consumers | DIFFERS: aggregates read live instances, but attribute and skill passive kinds are inert (see spelleffects ledger), so their magnitudes never reach any stat |
| absorbSpell / reflect handling entry points | 291 region callees | NpcMannequin.applyFiltered | DIFFERS: wired for player strikes this pass; see spelleffects ledger |

Counts for this file (6 rows): PORTED 0, DIFFERS 5, SKIPPED 0, MISSING 1.
