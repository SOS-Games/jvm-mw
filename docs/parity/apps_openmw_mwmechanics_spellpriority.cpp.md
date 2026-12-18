# Parity ledger: apps/openmw/mwmechanics/spellpriority.cpp

OpenMW commit: f4bec41444214a7903bebd178389ca22ca13f646 (openmw-0.51.0).
Target: `apps/openmw/mwmechanics/spellpriority.cpp` (758 lines), read-only
reference in `D:\coding\morrowind\openmw`. Linked from
[missing-items.md](missing-items.md).

All ratings port as pure functions in MagicRules over a RateState
snapshot (actor and enemy pools, skills, attributes, encumbrance, draw
states, dispel counts, active-effect lists) assembled by
NpcMannequin.rateStateFor. Inputs Java cannot supply yet read neutral
and are named per row.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| numEffectsToDispel | 33-70 | MagicRules.numEffectsToDispel | PORTED: unfiltered counts take plain spell sources only; filtered counts ignore the harmful flag, as in C++ |
| getSpellDuration | 71-88 | MagicRules.getSpellDuration | PORTED |
| isSpellActive (caster form) | 90-97 | MagicRules.isSpellActive | PORTED |
| getRestoreMagickaPriority | 99-113 | MagicRules.getRestoreMagickaPriority | PORTED |
| getRangeTypes | 117-130 | MagicRules.getRangeTypes | PORTED |
| ratePotion | 132-139 | MagicRules.ratePotion | PORTED |
| rateSpell | 141-167 | MagicRules.rateSpell | PORTED: success chance supplied by the caller with cap and magicka check, per getSpellSuccessChance defaults |
| rateMagicItem | 169-208 | MagicRules.rateMagicItem | PORTED: the function is literal; callers pass the record charge unfired until per-instance charge lands |
| rateEffect | 210-704 | MagicRules.rateEffect | PORTED: branch order and early returns literal. Neutral inputs: summoned-creature map reads absent, actor underwater reads false (no swim locomotion) |
| rateEffects | 706-731 | MagicRules.rateEffects | PORTED |
| vanillaRateSpell | 733-757 | CombatRules.vanillaRateSpell | PORTED (earlier pass) |

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fAIMagicSpellMult | 3 | spellpriority.cpp:721-726 | CombatRules.AI_MAGIC_SPELL_MULT |
| fAIRangeMagicSpellMult | 5 | spellpriority.cpp:723-724 | CombatRules.AI_RANGE_MAGIC_SPELL_MULT |

ESM fields used: spell type, effect id, range, magnitude min/max,
duration, area, skill, attribute; magic-effect flags (harmful, no
magnitude) and base cost. Java reads all of these from EsmSpell,
EsmEffect, and EsmMagicEffect today. Racial powers now parse from the
RACE NPCS subrecords (EsmRace.powers).

Counts for this ledger (11 rows): PORTED 11, DIFFERS 0, SKIPPED 0, MISSING 0.
