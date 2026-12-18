# Parity ledger: apps/openmw/mwworld/class.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the movement-related base-class
functions of this file.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Class::getNormalizedEncumbrance | 479-496 | MovementRules.normalizedEncumbrance | PORTED: zero encumbrance reads 0, zero capacity with weight reads just over 1 |
| Class::getWalkSpeed / getRunSpeed (base, return 0) | 556-565 | MovementRules npc and creature variants | PORTED in effect: Java never calls the base versions |
| Class::getCapacity (base, throws) | 218 | MovementRules.capacity | SKIPPED: base class throws by design; the NPC override is the ported one |

| Class::getItemHealth / getItemNormalizedHealth / getItemMaxHealth | 81-109 | CombatRules.itemHealthCurrent, itemHealthNormalized, maxItemHealth, hasItemHealth | PORTED: -1 reads maximum, zero maximum reads normalized 0; reads run over pooled per-record instances |

Counts for this file (4 rows): PORTED 3, DIFFERS 0, SKIPPED 1, MISSING 0.
