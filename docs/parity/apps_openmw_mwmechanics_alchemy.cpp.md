# Parity ledger: apps/openmw/mwmechanics/alchemy.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Companion ledgers:
[actioneat](apps_openmw_mwworld_actioneat.cpp.md),
[enchanting](apps_openmw_mwmechanics_enchanting.cpp.md),
[spellcasting](apps_openmw_mwmechanics_spellcasting.cpp.md).

Brewing gains slice (Dec 2026): `create`/`createSingle` rolls and the
per-success Alchemy_CreatePotion train landed in `JvmMwApp` (the
integrator), with `AlchemyRules.brewSucceeds`/`alchemyFactor` the pure
cores. Every brew attempt spends its ingredients; a success adds one
potion and trains once. Window feedback (potion success/fail sounds
and `sPotionSuccess`/`sNotifyMessage8`) follows
alchemywindow.cpp:128-170.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Alchemy (ctor) | 53-56 | AlchemyScreen slot/tool state | PORTED |
| listEffects | 58-86 | AlchemyRules.listEffects | PORTED |
| applyTools | 88-145 | AlchemyRules tool-quality terms in computeBrew | PORTED |
| updateEffects | 147-281 | AlchemyRules.computeBrew | PORTED |
| removeIngredients | 283-295 | JvmMwApp onCreate debit + AlchemyScreen.afterBrew purge | PORTED |
| addPotion | 297-332 | GeneratedRecords.findOrInsertPotion + addLootUnits | PORTED |
| increaseSkill | 334-337 | JvmMwApp onCreate per-success playerSkillUsed (this slice) | PORTED |
| getAlchemyFactor | 339-346 | AlchemyRules.alchemyFactor | PORTED |
| countIngredients | 348-357 | AlchemyRules.countIngredients | PORTED |
| countPotionsToBrew | 359-376 | AlchemyRules.countPotionsToBrew | PORTED |
| setAlchemist | 378-417 | AlchemyScreen open (auto-best apparatus per type) | PORTED |
| begin/endTools, begin/endIngredients, begin/endEffects | 419-434, 505-513 | Screen lists read directly | SKIPPED: no iterator surface in Java |
| clear | 439-445 | AlchemyScreen open resets slots/tools/name | PORTED |
| setPotionName | 447-450 | AlchemyScreen name edit | PORTED |
| addIngredient | 452-476 | AlchemyScreen slot pick (duplicate rejected) | PORTED |
| removeIngredient | 478-485 | AlchemyScreen slot clear/purge | PORTED |
| addApparatus | 487-494 | AlchemyScreen tool pick | PORTED |
| removeApparatus | 496-503 | AlchemyScreen tool clear | PORTED |
| knownEffect | 515-524 | AlchemyRules.knownEffect | PORTED |
| getReadyStatus | 526-541 | AlchemyRules.readyStatus | PORTED |
| create | 543-569 | AlchemyScreen.onCreateClicked + JvmMwApp onCreate loop (this slice) | PORTED |
| createSingle | 571-593 | JvmMwApp onCreate per-attempt roll (this slice) | PORTED |
| suggestPotionName | 595-602 | AlchemyRules.suggestPotionName | PORTED |
| effectsDescription | 604-632 | AlchemyRules effect description (line 247) | PORTED |

Counts: PORTED 23, SKIPPED 1 (accessor group), DIFFERS 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fPotionStrengthMult | updateEffects | AlchemyRules.POTION_STRENGTH_MULT |
| fPotionT1MagMult | updateEffects | AlchemyRules.POTION_T1_MAG_MULT |
| fPotionT1DurMult | updateEffects | AlchemyRules.POTION_T1_DUR_MULT |
| iAlchemyMod | updateEffects | MagicRules.ALCHEMY_MOD |
| fWortChanceValue | knownEffect:518-524 | AlchemyRules.WORT_CHANCE_VALUE |
| sPotionSuccess | alchemywindow.cpp:147 | gmstString at brew success (probed "You created a potion") |
| sNotifyMessage8 | alchemywindow.cpp:154 | gmstString at brew failure (probed "Your potion failed.") |
| sNotifyMessage37/45/6a | alchemywindow.cpp:136-142 | AlchemyScreen status texts (hardcoded English) |
