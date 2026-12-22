# Parity ledger: apps/openmw/mwmechanics/recharge.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Companion:
[enchanting](apps_openmw_mwmechanics_enchanting.cpp.md).

Crafting gains slice (Dec 2026): the gem-spend path now trains
Enchant_Recharge on every attempt, spends the gem on success and
failure alike (Azura's Star re-added after the used-up notice), and
plays Enchant Success/Fail. Roll math was already literal in
`RechargeRules`; the timed tick lives in `MagicRules`.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| rechargeItem (timed) | 23-37 | MagicRules rechargedCharge tick | PORTED |
| rechargeItem (gem) | 39-108 | RechargeRules.rechargeFromGem + JvmMwApp recharge listener (this slice) | PORTED |

Counts: PORTED 2, DIFFERS 0, SKIPPED 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fMagicItemRechargePerSecond | recharge.cpp:29-33 | MagicRules.MAGIC_ITEM_RECHARGE_PER_SECOND |
| sNotifyMessage51 | recharge.cpp:92-97 | gmstString (probed "The %s has been used up.") |
| Sound "Enchant Success" / "Enchant Fail" | recharge.cpp:78, 84 | JvmMwApp.playUiSound (this slice) |
