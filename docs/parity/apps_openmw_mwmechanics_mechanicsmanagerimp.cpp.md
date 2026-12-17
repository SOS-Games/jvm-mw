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
| MechanicsManager::getDerivedDisposition (callee) | 486-572 | JvmMwApp.dispositionBase | DIFFERS: Java returns the stored or record disposition clamped to 0..100; OpenMW derives it from base disposition plus Personality and Luck terms, faction reaction and rank, bounty, disease, drawn weapon, and the Charm magnitude. The full derivation belongs to the dialogue disposition pass |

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

Counts for this scoped ledger (2 rows): PORTED 1, DIFFERS 1, SKIPPED 0, MISSING 0.
