# Parity ledger: apps/openmw/mwmechanics/spellutil.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Vanilla GMST values were read
from the installed Morrowind.esm for this pass.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getTotalCost (anonymous namespace) | 10-49 | MagicRules.totalCost | PORTED |
| calcEffectCost | 51-84 | MagicRules.effectCost (GameSpell method) | PORTED |
| calcSpellCost | 86-102 | MagicRules.spellCost | PORTED |
| getEffectiveEnchantmentCastCost (float overload) | 104-118 | MagicRules.effectiveEnchantmentCastCost | DIFFERS: Enchanting skill adjustment ported, but the (0,1) floor edge is missing (OpenMW floors at 1 before the int cast). Audit flipped from PORTED |
| getEffectiveEnchantmentCastCost (enchantment overload) | 120-137 | MagicRules.effectiveEnchantmentCastCost, MagicRules.enchantmentCharge | DIFFERS: cost and charge math ported this pass, but enchantment charge is never spent in Java (items are counts, no per-instance charge) |
| getEnchantmentCharge | 139-166 | MagicRules.enchantmentCharge | DIFFERS: same blocker as above |
| getPotionValue | 168-183 | MagicRules.potionValue | DIFFERS: math ported this pass; barter never asks for it because Java does not parse the potion autocalc flag, so stored record values are used |
| rollIngredientEffect | 185-247 | MagicRules.rollIngredientEffect | DIFFERS: roll math ported this pass and wired into eating (JvmMwApp.useFromInventory); the duration and magnitude now come from OpenMW's formula, applied as a real effect line |
| calcSpellBaseSuccessChance | 249-265 | MagicRules.baseCastChance with lineSchoolTerm | PORTED |
| getSpellSuccessChance (float caster overload) | 267-303 | MagicRules.uncappedCastChance | PORTED: check order (power, silence, type, magicka, always) and the checkMagicka flag now match; Java has no god mode arm and powers never run out (see spells ledger) |
| getSpellSuccessChance (spell overload) | 305-330 | MagicRules.castChance | PORTED |
| getSpellSchool (float caster overload) | 332-354 | MagicRules.effectiveSchoolIndex | PORTED |
| getSpellSchool (spell overload) | 356-360 | MagicRules.effectiveSchoolIndex | PORTED |
| spellIncreasesSkill (float caster overload) | 362-365 | MagicRules.spellIncreasesSkill | PORTED: the skill progression system now exists and is fed on successful casts. Audit flipped from DIFFERS |
| spellIncreasesSkill (spell overload) | 367-370 | MagicRules.spellIncreasesSkill | PORTED: same as above |

## GMST and constants

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fEffectCostMult | 0.5 | spellutil.cpp:82 | MagicRules.EFFECT_COST_MULT |
| fFatigueBase | 1.25 | spellutil.cpp:228 | CombatRules.FATIGUE_BASE |
| fFatigueMult | 0.5 | spellutil.cpp:229 | CombatRules.FATIGUE_MULT |
| iAlchemyMod | 2 | spellutil.cpp:174 | MagicRules.ALCHEMY_MOD |
| iMagicItemChargeOnce | 1 | spellutil.cpp:151 | MagicRules.CHARGE_ONCE |
| iMagicItemChargeStrike | 10 | spellutil.cpp:156 | MagicRules.CHARGE_STRIKE |
| iMagicItemChargeUse | 5 | spellutil.cpp:161 | MagicRules.CHARGE_USE |
| iMagicItemChargeConst | 10 | spellutil.cpp:166 | MagicRules.CHARGE_CONST |
| fEnduranceMod | 0.1 | spellutil.cpp:213 | MagicRules.ENDURANCE_MOD |
| fIntelligenceMod | 0.2 | spellutil.cpp:217 | MagicRules.INTELLIGENCE_MOD |

Counts for this file (15 rows): PORTED 10, DIFFERS 5, SKIPPED 0, MISSING 0.
