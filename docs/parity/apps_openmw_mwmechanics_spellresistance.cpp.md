# Parity ledger: apps/openmw/mwmechanics/spellresistance.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getEffectMultiplier | 10-19 | Computed inline in EffectInstances.applyLines (1 - percent/100) | PORTED |
| getEffectResistance | 21-45 | MagicRules.resistancePercent | PORTED: formula matches exactly (fatigue-scaled save, 50/cast-chance scaling, no-magnitude handling). One granularity note: OpenMW rolls a float in [0,100], Java rolls an int in [0,100] |
| getEffectResistanceAttribute | 47-72 | MagicRules.resistanceAttr | PORTED: resist minus weakness plus shield, summed over the target's live effects |

Counts for this file (3 rows): PORTED 3, DIFFERS 0, SKIPPED 0, MISSING 0.
