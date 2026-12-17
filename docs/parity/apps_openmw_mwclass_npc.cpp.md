# Parity ledger: apps/openmw/mwclass/npc.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Vanilla GMST values were read
from the installed Morrowind.esm for this pass.

Scope note: this ledger covers only the movement speed and jump functions of
this file. Java homes are MovementRules (pure formulas) plus the player and
NPC wiring in JvmMwApp and NpcMannequin.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Npc::getMaxSpeed | 919-960 | MovementRules.npcMaxSpeed, wired for the player in JvmMwApp and for actors through NpcMannequin wander/combat scales | PORTED: paralyzed/knocked/dead and overencumbered zeroes, levitate, swim, run, and walk branches match; the werewolf run multiplier is skipped (no werewolves in Java) and sneaking is always false (no player sneak stance) |
| Npc::getWalkSpeed | 1424-1435 | MovementRules.npcWalkSpeed | PORTED |
| Npc::getRunSpeed | 1437-1446 | MovementRules.npcRunSpeed | PORTED |
| Npc::getSwimSpeed | 1448-1455 | MovementRules.npcSwimSpeed | PORTED |
| Actor::getSwimSpeedImpl | actor.hpp:28-34 | MovementRules.npcSwimSpeed (shared tail) | PORTED |
| Npc::getJump | 962-998 | MovementRules.npcJump, wired for the player in JvmMwApp | PORTED: formula and gates match; Java actors never jump |
| Npc::getCapacity | 1057-1065 | MovementRules.capacity (Strength x fEncumbranceStrMult) | PORTED for the player |
| Npc::getEncumbrance (inventory weight) | (inventory store) | JvmMwApp carried weight sum over the loot list | DIFFERS: the player's carried weight is summed live; NPC encumbrance reads 0, so overencumbered NPCs still move |

Counts for this file (8 rows): PORTED 7, DIFFERS 1, SKIPPED 0, MISSING 0.
