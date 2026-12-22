# Parity ledger: apps/openmw/mwclass/creature.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers the movement speed functions of this
file plus the vampire slice's diseaseContact call row. Java homes are
MovementRules plus NpcMannequin wander/combat scales.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Creature::getMaxSpeed | 526-560 | MovementRules.creatureMaxSpeed, wired through NpcMannequin scales | PORTED: fly (record flag or levitate), swim, and walk branches match; normalized encumbrance reads 0 for Java creatures so the overencumbered zero never fires; live GMSTs ride MovementRules.Gmsts |
| Creature::getWalkSpeed | 899-907 | MovementRules.creatureWalkSpeed | PORTED |
| Creature::getRunSpeed | 909-912 | MovementRules.creatureWalkSpeed (run equals walk) | PORTED |
| Creature::getSwimSpeed | 914-920 | MovementRules.swimSpeed over the creature walk speed | PORTED |

| Creature::hitActor (diseaseContact call) | creature.cpp:347 | NpcMannequin.actorStrike diseaseContactPlayer (vampire slice) | PORTED: same carrier path as Npc::hitActor |

Counts for this file (5 rows): PORTED 5, DIFFERS 0, SKIPPED 0, MISSING 0.
