# Parity ledger: apps/openmw/mwclass/npc.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Vanilla GMST values were read
from the installed Morrowind.esm (fWereWolfRunMult: 1.3 in Bloodmoon.esm,
1.5 in Tribunal.esm) for this pass.

Scope note: this ledger covers only the movement speed and jump functions of
this file. Java homes are MovementRules (pure formulas) plus the player and
NPC wiring in JvmMwApp and NpcMannequin.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Npc::getMaxSpeed | 919-960 | MovementRules.npcMaxSpeed (Gmsts overload), wired for the player in JvmMwApp and for actors through NpcMannequin wander/combat scales | PORTED: paralyzed/knocked/dead and overencumbered zeroes, levitate, swim, run, and walk branches match with live GMSTs; the werewolf run multiplier (npc.cpp:956-957) sits inside the formula gated on draw state Nothing |
| Npc::getWalkSpeed | 1424-1435 | MovementRules.npcWalkSpeed | PORTED |
| Npc::getRunSpeed | 1437-1446 | MovementRules.npcRunSpeed | PORTED |
| Npc::getSwimSpeed | 1448-1455 | MovementRules.swimSpeed | PORTED: run base whenever running; sneaking enters only through getWalkSpeed (npc.cpp:1436-1437, :1450-1454) |
| Actor::getSwimSpeedImpl | actor.hpp:28-34 | MovementRules.swimSpeed (shared tail) | PORTED |
| Npc::getJump | 962-998 | MovementRules.npcJump, wired for the player in JvmMwApp | PORTED: formula and gates match; Java actors never jump |
| Npc::getCapacity | 1057-1065 | MovementRules.capacity (Strength x fEncumbranceStrMult) | PORTED: live fEncumbranceStrMult for player and actors |
| Npc::getEncumbrance (inventory weight) | npc.cpp:1068-1073, actor.cpp:50-58 | MovementRules.encumbrance wired in NpcMannequin.actorEncumbranceWeight (inventory sum minus Feather plus Burden, floored at 0); player sum in JvmMwApp | PORTED: NPCs now read their rolled inventory weight, so overencumbered NPCs stop. The werewolf zero branch (npc.cpp:1072) zeroes the player speed input since the werewolf slice, and actorEncumbranceWeight zeroes werewolf actors the same way |
| Npc::activate (player branch) | npc.cpp:869-898 | actor/PickpocketGate.decide + JvmMwApp E chain (knocked-down and sneaking open the pickpocket pane, combat refuses with sActorInCombat, werewolf target silent, else dialogue) | PORTED (pickpocket slice, in-game confirmation pending): branch order literal; the knocked-down permission reads not-in-combat only (the mAlwaysAllowStealingFromKnockedOutActors launcher setting has no Java home); dead actors loot through the existing corpse path |

| Npc::hitActor (diseaseContact call) | npc.cpp:705 | NpcMannequin.actorStrike diseaseContactPlayer (vampire slice) | PORTED: contact rolls on landed swings, blocked or not; NPC-vs-player arm only (no NPC-vs-NPC melee surface) |

Counts for this file (10 rows): PORTED 10, DIFFERS 0, SKIPPED 0, MISSING 0.

Movement GMSTs, read live through MovementRules.Gmsts (built per use in
JvmMwApp.movementGmsts and injected into NpcMannequin per frame; VANILLA
backs the legacy overloads and the `movement.speeds` probe):

| GMST | Used in OpenMW at | Java at |
|---|---|---|
| fMinWalkSpeed, fMaxWalkSpeed | npc.cpp:1431-1433 (getWalkSpeed) | Gmsts.minWalkSpeed/maxWalkSpeed |
| fEncumberedMoveEffect | npc.cpp:945, :1434; creature.cpp:551 | Gmsts.encumberedMoveEffect |
| fSneakSpeedMultiplier | npc.cpp:1437 | Gmsts.sneakSpeedMultiplier |
| fAthleticsRunBonus, fBaseRunMultiplier | npc.cpp:1446-1447 (getRunSpeed) | Gmsts.athleticsRunBonus/baseRunMultiplier |
| fMinFlySpeed, fMaxFlySpeed | npc.cpp:943-944; creature.cpp:549-550 | Gmsts.minFlySpeed/maxFlySpeed |
| fSwimRunBase, fSwimRunAthleticsMult | actor.hpp:32-33 (getSwimSpeedImpl) | Gmsts.swimRunBase/swimRunAthleticsMult |
| fMinWalkSpeedCreature, fMaxWalkSpeedCreature | creature.cpp:899-912 | Gmsts.minWalkSpeedCreature/maxWalkSpeedCreature |
| fJumpEncumbranceBase, fJumpEncumbranceMultiplier | npc.cpp:974-975 (getJump) | Gmsts.jumpEncumbranceBase/jumpEncumbranceMultiplier |
| fJumpAcrobaticsBase, fJumpAcroMultiplier, fJumpRunMultiplier | npc.cpp:985-992 | Gmsts.jumpAcrobaticsBase/jumpAcroMultiplier/jumpRunMultiplier |
| fFatigueJumpBase, fFatigueJumpMult | physicssystem.cpp:80-81 (handleJump) | Gmsts.fatigueJumpBase/fatigueJumpMult |
| fFallDamageDistanceMin, fFallAcroBase, fFallAcroMult, fFallDistanceBase, fFallDistanceMult | character.cpp:281-312 (getFallDamage) | Gmsts.fallDamageDistanceMin/fallAcroBase/fallAcroMult/fallDistanceBase/fallDistanceMult |
| fEncumbranceStrMult | npc.cpp:1060-1065 (getCapacity) | Gmsts.encumbranceStrMult |
| fWereWolfRunMult | npc.cpp:957 (getMaxSpeed) | Gmsts.werewolfRunMult |

Deviation note: the player wiring clamps encumbrance above 1 back to 1 in
JvmMwApp.playerMoveSpeed, so the player trudge-walks at full load instead
of stopping. Deliberate user-requested deviation from getMaxSpeed's zero;
NPCs keep the hard stop. The formula row above stays PORTED.
