# Parity ledger: apps/openmw/mwworld/actioneat.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Companions:
[actor consume](apps_openmw_mwclass_actor.cpp.md),
[spellcasting](apps_openmw_mwmechanics_spellcasting.cpp.md).

Crafting gains slice (Dec 2026): eating an ingredient trains
Alchemy_UseIngredient only when the slot-0 cast lands; an empty slot or
a failed roll shows sNotifyMessage50 and trains nothing (previously
the train fired on any slotted effect). The unit is spent either way
(consume removes first, actor.cpp:85).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| ActionEat::executeImp | 11-15 | JvmMwApp.useFromInventory ingredient branch (this slice) | PORTED |
| ActionEat (ctor) | 17-20 | No Java counterpart needed | SKIPPED: trivial constructor |

Counts: PORTED 1, SKIPPED 1, DIFFERS 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| sNotifyMessage50 | spellcasting.cpp:464-470 | gmstString (probed "%s has no effect on you.") |
