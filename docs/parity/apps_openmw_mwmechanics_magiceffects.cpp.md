# Parity ledger: apps/openmw/mwmechanics/magiceffects.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| EffectParam::getMagnitude | 65-68 | NpcMannequin.effectAggregate (sum of lastRolled) | DIFFERS: OpenMW aggregates a base pool plus a 1/1024-truncated modifier pool and returns their sum; Java sums one rolled value per live instance with no truncation |
| EffectParam::add | 70-80 | NpcMannequin.effectAggregate | DIFFERS: same model difference; the per-add truncation to 1/1024 steps does not exist in Java |
| MagicEffects::count, empty, operator[] | 14-63 | NpcMannequin.effectAggregate returning 0 for absent kinds | PORTED in effect: absent kinds read as zero |

Counts for this file (3 rows): PORTED 1, DIFFERS 2, SKIPPED 0, MISSING 0.
