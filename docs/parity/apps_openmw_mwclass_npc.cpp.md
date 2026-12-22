# Parity ledger: apps/openmw/mwclass/npc.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Vanilla GMST values were read
from the installed Morrowind.esm for this pass.

Scope note: this ledger covers only the movement speed and jump functions of
this file. Java homes are MovementRules (pure formulas) plus the player and
NPC wiring in JvmMwApp and NpcMannequin.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Npc::getMaxSpeed | 919-960 | MovementRules.npcMaxSpeed, wired for the player in JvmMwApp and for actors through NpcMannequin wander/combat scales | PORTED: paralyzed/knocked/dead and overencumbered zeroes, levitate, swim, run, and walk branches match; the werewolf run multiplier reads fWereWolfRunMult for the player since the werewolf slice and sneaking is always false (no player sneak stance) |
| Npc::getWalkSpeed | 1424-1435 | MovementRules.npcWalkSpeed | PORTED |
| Npc::getRunSpeed | 1437-1446 | MovementRules.npcRunSpeed | PORTED |
| Npc::getSwimSpeed | 1448-1455 | MovementRules.swimSpeed | PORTED |
| Actor::getSwimSpeedImpl | actor.hpp:28-34 | MovementRules.swimSpeed (shared tail) | PORTED |
| Npc::getJump | 962-998 | MovementRules.npcJump, wired for the player in JvmMwApp | PORTED: formula and gates match; Java actors never jump |
| Npc::getCapacity | 1057-1065 | MovementRules.capacity (Strength x fEncumbranceStrMult) | PORTED for the player |
| Npc::getEncumbrance (inventory weight) | npc.cpp:1068-1073, actor.cpp:50-58 | MovementRules.encumbrance wired in NpcMannequin.actorEncumbranceWeight (inventory sum minus Feather plus Burden, floored at 0); player sum in JvmMwApp | PORTED: NPCs now read their rolled inventory weight, so overencumbered NPCs stop. The werewolf zero branch (npc.cpp:1072) zeroes the player speed input since the werewolf slice |
| Npc::activate (player branch) | npc.cpp:869-898 | actor/PickpocketGate.decide + JvmMwApp E chain (knocked-down and sneaking open the pickpocket pane, combat refuses with sActorInCombat, werewolf target silent, else dialogue) | PORTED (pickpocket slice, in-game confirmation pending): branch order literal; the knocked-down permission reads not-in-combat only (the mAlwaysAllowStealingFromKnockedOutActors launcher setting has no Java home); dead actors loot through the existing corpse path |

| Npc::hitActor (diseaseContact call) | npc.cpp:705 | NpcMannequin.actorStrike diseaseContactPlayer (vampire slice) | PORTED: contact rolls on landed swings, blocked or not; NPC-vs-player arm only (no NPC-vs-NPC melee surface) |

Counts for this file (10 rows): PORTED 10, DIFFERS 0, SKIPPED 0, MISSING 0.

Deviation note: the player wiring clamps encumbrance above 1 back to 1 in
JvmMwApp.playerMoveSpeed, so the player trudge-walks at full load instead
of stopping. Deliberate user-requested deviation from getMaxSpeed's zero;
NPCs keep the hard stop. The formula row above stays PORTED.
