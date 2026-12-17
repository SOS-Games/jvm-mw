# Parity ledger: apps/openmw/mwmechanics/aicombat.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Java counterparts live in `NpcMannequin` (combatStep, updateHostility,
actorStrike, fireRanged, fireCast) and `CombatRules`.
Missing and differing items are rolled up in [missing-items.md](missing-items.md).

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| chooseBestAttack (anonymous) | 730-749 | CombatRules.chooseBestAttack | PORTED (weighted by damage averages; NPC weapon strikes only) |
| AimDirToMovingTarget (anonymous) | 751-816 | CombatRules.aimDirToMovingTarget | PORTED (ranged and cast aim lead; update cadence differs, see below) |
| hitAttemptMatchesTarget (anonymous) | 40-44 | — | MISSING: no hit-attempt refnum tracking; Java sets hostile on landed hits |
| AiCombat(actor) | 49-52 | — | MISSING: no general target; actors only fight the player |
| AiCombat(sequence) | 54-57 | — | MISSING: no combat package in the AI stack |
| init | 59 | — | SKIPPED: empty in OpenMW too |
| execute | 108-170 | NpcMannequin.combatStep | DIFFERS: no reaction-timer tick split, no path tolerance from attack range with LOS, no custom destination |
| attack | 172-348 | NpcMannequin.combatStep branches | DIFFERS: fixed melee/cast/ranged order instead of prepareNextAction ratings; no canFight gate; no-path turns flee in OpenMW, Java walks closer |
| updateLOS | 350-361 | NpcMannequin.standClear/shotClear | DIFFERS: checks every frame while standing, no 0.5s timer |
| updateFleeing | 363-467 | — | MISSING: no flee state machine (blocked on AIDT flee setting) |
| updateActorsMovement | 469-483 | NpcMannequin.turnToward | DIFFERS: yaw only, no rotated movement vector |
| rotateActorOnAxis | 485-494 | NpcMannequin.turnToward | DIFFERS: no 0.5/3 degree epsilon smooth-turn split for ranged/melee |
| writeState | 496-505 | — | MISSING: no save games |
| AiCombatStorage() | 507-531 | NpcActor fields | DIFFERS: partial field set (cooldowns, LOS-block timer); no flee/combat-move/reaction state |
| startCombatMove | 533-624 | — | MISSING: no strafe dodge or ranged back-up movement |
| updateCombatMove | 626-636 | — | MISSING: follows startCombatMove |
| stopCombatMove | 638-643 | — | MISSING: follows startCombatMove |
| startAttackIfReady | 645-684 | NpcMannequin.actorCooldown | DIFFERS: cooldown from weapon speed instead of fCombatDelay + roll; no AI_REACTION_TIME slicing; no attack voice line |
| updateAttack | 686-695 | NpcMannequin.actorStrike | DIFFERS: instant resolve at full strength; no wind-up strength tracking |
| stopAttack | 697-704 | NpcMannequin.beginStand/kill | DIFFERS: partial (movement flags reset on stand/death only) |
| startFleeing | 706-710 | — | MISSING: follows updateFleeing |
| stopFleeing | 712-719 | — | MISSING: follows updateFleeing |
| isFleeing | 721-724 | — | MISSING: follows updateFleeing |

## GMST and constants

| GMST or constant | used in OpenMW at | found in Java at |
|---|---|---|
| AI_REACTION_TIME (0.25, aitimer.hpp) | aicombat.cpp:261,682 | CombatRules.AI_REACTION_TIME |
| fCombatDistance | via callees in aicombataction.cpp | CombatRules.COMBAT_DISTANCE (128, Morrowind.esm value) |

Notes: AimDir storage updates on every attack() call that passes the cooldown
gate in OpenMW; Java updates the last-target position only when a shot or
bolt actually fires, so the implied target velocity spans the cooldown.
That cadence difference is deliberate for now and listed here, not hidden.
