# Parity ledger: apps/openmw/mwmechanics/spellresistance.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getEffectMultiplier | 10-19 | Computed inline in EffectInstances.applyLines (1 - percent/100) | PORTED: self-casts roll resistance too (spelleffects.cpp:369-375); the OpenMW skip is Flag_Ignore_Resistances on spell-store effects, which lands with the activespells pass |
| getEffectResistance | 21-45 | MagicRules.resistancePercent | PORTED: formula, full 47-entry resist map (loadmgef.cpp:288-347), float roll in [0,100] (spellresistance.cpp:57), and the null-spell castChance 100 default (spellresistance.cpp:50-52) all match |
| getEffectResistanceAttribute | 47-72 | MagicRules.resistanceAttr | PORTED: resist minus weakness plus shield over the full 44-entry weakness map (loadmgef.cpp:365-420). Sums live instances until the aggregated pool store lands (magiceffects ledger) |

Counts for this file (3 rows): PORTED 3, DIFFERS 0, SKIPPED 0, MISSING 0.
