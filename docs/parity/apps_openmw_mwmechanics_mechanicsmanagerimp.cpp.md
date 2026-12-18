# Parity ledger: apps/openmw/mwmechanics/mechanicsmanagerimp.cpp (barter scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the barter functions of this large file,
which is the target the user named ("barter"). The remaining functions in
mechanicsmanagerimp.cpp (movement, persuasion results, AI helpers) belong to
their own parity passes. Vanilla GMST values were read from the installed
Morrowind.esm for this pass.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| MechanicsManager::getBarterOffer | 574-601 | BarterRules.buyPrice and sellPrice, wired in JvmMwApp.barterBuyPrice and barterSellPrice | PORTED: zero-price and creature-merchant early returns, capped terms, fatigue factors, and the one-gold floor now match; this pass added the fatigue terms, the creature early return, and the 75 percent offer caps from tradewindow.cpp updateOffer |
| MechanicsManager::getDerivedDisposition (callee) | 486-572 | BarterRules.derivedDisposition, fed by JvmMwApp.derivedDisposition into barter prices and the haggle roll | DIFFERS: the derivation math is now ported literally (crime modifier, same-race bonus, personality term, faction term, bounty term, disease, drawn weapon, charm magnitude, truncation, 0..100 clamp), and Java supplies personality, disease from spell-store instances, drawn weapon from a wielded weapon, and charm from active effects; same-race, faction reaction and rank, and bounty read neutral because Java stores no player race, faction standing, or bounty yet. The barter disposition delta still applies to the stored base disposition |

Out of scope here: getPersuasionRatings (lines 57-86) feeds dialogue
persuasion results, not prices. It gets its own ledger with the persuasion
pass.

## GMST and constants

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fCombatDistance | 128 | (not barter; listed in combat ledger) | CombatRules.COMBAT_DISTANCE |
| fBargainOfferBase | 50 | tradewindow.cpp:87 | BarterRules.BARGAIN_OFFER_BASE |
| fBargainOfferMulti | -4 | tradewindow.cpp:86 | BarterRules.BARGAIN_OFFER_MULTI |
| fDispositionMod | 1 | tradewindow.cpp:83 | BarterRules.DISPOSITION_MOD |
| iBarterSuccessDisposition | 1 | tradewindow.cpp:452 | BarterRules.BARTER_SUCCESS_DISPOSITION |
| iBarterFailDisposition | -1 | tradewindow.cpp:453 | BarterRules.BARTER_FAIL_DISPOSITION |
| Offer cap fraction 0.75 | hardcoded | tradewindow.cpp:624, 635 | BarterRules.OFFER_CAP_FRACTION |
| fDispRaceMod | 5 | mechanicsmanagerimp.cpp:498 | BarterRules.DISP_RACE_MOD |
| fDispPersonalityMult | 0.5 | mechanicsmanagerimp.cpp:502 | BarterRules.DISP_PERSONALITY_MULT |
| fDispPersonalityBase | 50 | mechanicsmanagerimp.cpp:503 | BarterRules.DISP_PERSONALITY_BASE |
| fDispFactionRankMult | 0.5 | mechanicsmanagerimp.cpp:548 | BarterRules.DISP_FACTION_RANK_MULT |
| fDispFactionRankBase | 1 | mechanicsmanagerimp.cpp:549 | BarterRules.DISP_FACTION_RANK_BASE |
| fDispFactionMod | 3 | mechanicsmanagerimp.cpp:550 | BarterRules.DISP_FACTION_MOD |
| fDispCrimeMod | 0 | mechanicsmanagerimp.cpp:553 | BarterRules.DISP_CRIME_MOD |
| fDispDiseaseMod | -10 | mechanicsmanagerimp.cpp:554 | BarterRules.DISP_DISEASE_MOD |
| fDispWeaponDrawn | -5 | mechanicsmanagerimp.cpp:559 | BarterRules.DISP_WEAPON_DRAWN |

| MechanicsManager::awarenessCheck | 1612-1683 | CombatRules.awarenessCheck, wired via NpcMannequin.awarenessOfPlayer with the per-observer 5s cached roll (creaturestats.cpp:657-674) | PORTED: sneak, distance, facing, chameleon, invisibility, blind, and fatigue terms literal at vanilla GMSTs; the moving sneak animation stands in with the stance (no directional sneak clips) |
| MechanicsManager::isSneaking | 383-394 | CombatRules.isSneaking | PORTED: stance plus animation evidence, airborne fallback included |
| MechanicsManager::isAggressive (with getFightDispositionBias 47-55) | 1864-1909 | CombatRules.isAggressive and fightDispositionBias, wired in NpcMannequin.updateHostility over the 1s engage timer | PORTED: calm, already-in-combat, distance and disposition bias literal; werewolf terms skipped (no werewolf state) |

Counts for this scoped ledger (5 rows): PORTED 4, DIFFERS 1, SKIPPED 0, MISSING 0.
