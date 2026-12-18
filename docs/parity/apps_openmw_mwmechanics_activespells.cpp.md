# Parity ledger: apps/openmw/mwmechanics/activespells.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| update / updateActiveSpell | 235-376, 376-520 | EffectInstances.tick and NpcMannequin tick sites | DIFFERS: per-tick resistance now scales the stored range every tick against live totals (spelleffects.cpp:370-389), compounding like OpenMW; reflect and absorption still roll only at application (OpenMW re-rolls them per tick at spelleffects.cpp:330-363), and there is no want-to-sleep timing |
| addToSpells | 487-512 | EffectInstances.applyLinesEx with Ctx identity | PORTED: groups key on source, caster, and item; a non-temporary re-application keeps the live group, a temporary one merges only missing line indexes, a clash zeroes the old group for next-tick reversal, and stackable (potion, ingredient) applications always add a group. Line identity is effect plus skill plus attribute, standing in for OpenMW's per-line effect index. Legacy applyLines refresh remains for test and console callers |
| mergeActiveSpells / removeEffectsWithType | 38-78, 644-670 | EffectInstances.purgeByCaster, removeEffectsBySourceSpellId, purgeEffect | PORTED: purge helpers mirror purge(caster) 667-670, removeEffectsBySourceSpellId 644-647, and purgeEffect 654-665 including the landed-only predicate, all reversing landed writes. Cure-kind call sites still land with the spelleffects pass; the helpers are ready |
| initActorSpells / updateInitialEffects (equipment effects) | 245-262, 298-349, 476-485 | EffectInstances.refreshEquipment, refreshSpellStore; called per tick from NpcMannequin (actors and player) with JvmMwApp worn items | PORTED: unworn equipment groups and stale spell-store groups are removed with reversal; worn constant-effect items and known ability, blight, disease, and curse spells land their self-range lines. Player scan reads wornBySlot; NPC scan reads armorBySlot plus held weapons |
| getActiveEffects | 620-710 | NpcMannequin.effectAggregate consumers | PORTED: aggregates read live instances and attribute/skill passive kinds now land (applyKind pool writes with stats at both tick sites). Audit flipped from DIFFERS: the old reason contradicted current bodies |
| absorbSpell / reflect handling entry points | 291 region callees | NpcMannequin.applyFiltered | DIFFERS: wired for player strikes; caster and item identity now ride on every delivered instance (Ctx) and reflected copies block re-absorption, but protections still roll only at application and the absorbed magicka gain to the caster still lands with the spelleffects pass; see spelleffects ledger |

Counts for this file (6 rows): PORTED 4, DIFFERS 2, SKIPPED 0, MISSING 0.

Audit note: the function names and lines in rows 3-5 are stale at f4bec41
(no initActorSpells/updateInitialEffects/getActiveEffects/
mergeActiveSpells/removeEffectsWithType symbols; the equipment scan lives
in update 312-349 plus initParams 476-485, addToSpells is 487-506). Rows
were matched by behavior.
