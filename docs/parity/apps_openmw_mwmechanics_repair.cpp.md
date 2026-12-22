# Parity ledger: apps/openmw/mwmechanics/repair.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Crafting gains slice (Dec 2026): the Armorer_Repair train already
landed with the repair screen; this slice adds the three sound play
sites (Repair / Repair Fail / Item Repair Up) through the shared
one-shot helper and replaces the literal skill index with
`PlayerStats.SKILL_ARMORER`. Roll and amount math were already literal
in `RepairRules`.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Repair::repair | 20-113 | RepairRules.repairAttempt/usesAfterAttempt + JvmMwApp repair listener (roll via RepairScreen CasterStats) | PORTED |

Counts: PORTED 1, DIFFERS 0, SKIPPED 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fRepairAmountMult | repair.cpp:42-46, 56 | RepairRules.REPAIR_AMOUNT_MULT |
| sRepairSuccess | repair.cpp:76 | Hardcoded vanilla text (probed "Your repair succeeded!") |
| sRepairFailed | repair.cpp:81 | Hardcoded vanilla text (probed "Your repair failed!") |
| sNotifyMessage51 | repair.cpp:91-96 | gmstString (probed "The %s has been used up.") |
| Sound "Repair" / "Repair Fail" / "Item Repair Up" | repair.cpp:75, 80, 107 | JvmMwApp.playUiSound (this slice) |
