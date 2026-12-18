# Parity ledger: apps/openmw/mwmechanics/magiceffects.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| EffectParam::getMagnitude | 65-68 | actor/EffectParam.getMagnitude consumed through actor/MagicEffects.magnitudeOf | PORTED: base plus modifier pools, returned as their sum |
| EffectParam::operator+= / operator-= | 70-115 | actor/EffectParam.add/subtract with truncate (19-23) | PORTED: per-merge truncation to 1/1024 steps; base merges beside the modifier |
| MagicEffects::get / getOrDefault / add / modifyBase | 117-155 | actor/MagicEffects store rebuilt from live instances; absent kinds read zero | PORTED: first insert untruncated, merges truncated, absent kinds read as zero. Base-pool sources (abilities) land with the spelleffects pass |

Counts for this file (3 rows): PORTED 3, DIFFERS 0, SKIPPED 0, MISSING 0.
