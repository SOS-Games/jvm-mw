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
| attack | 172-348 | NpcMannequin.combatStep branches | DIFFERS: fixed melee/cast/ranged order instead of prepareNextAction ratings; no canFight gate; the no-path flee (aicombat.cpp:330-339) is not wired. Flee entry now keys on the AIDT flee percent instead of ActionFlee ratings |
| updateLOS | 350-361 | NpcMannequin.losBlockedNow via standClear and updateFleeing | PORTED: sight segment and shot sweep cache behind the same 0.5s timer |
| updateFleeing | 363-467 | NpcMannequin.updateFleeing | DIFFERS: blind-run subset ported (1s re-aim away from the target, exit past fFleeDistance out of sight or healed). The pathgrid destination pick (FleeState_RunToDestination) is replaced by a navmesh away-goal 384 units out, chains of pathgrid points included |
| updateActorsMovement | 469-483 | NpcMannequin.turnToward | DIFFERS: yaw only, no rotated movement vector |
| rotateActorOnAxis | 485-494 | NpcMannequin.turnToward eps split | DIFFERS: the 0.5 degree ranged and 3 degree melee epsilons now drive combat turns (covered in NpcMannequinCombatTest), but smoothTurn's not-turned result does not gate movement or attacks the way mRotateMove does |
| writeState | 496-505 | — | MISSING: no save games |
| AiCombatStorage() | 507-531 | NpcActor fields | DIFFERS: flee, combat-move, and LOS-timer state now exist alongside the cooldowns; reaction timer, current action, and ready-to-attack state still absent |
| startCombatMove | 533-624 | NpcMannequin.combatStep (strafe in the melee branch, shouldBackUp/backUpStep in the cast and ranged branches) | DIFFERS: dodge sidesteps (flank past 45 degrees for 0.2s, quarter-chance inside reach for 0.1-0.2s) and ranged backing-up are wired, but the obstacle and cliff raycasts are skipped and the actor's own reach stands in for the target weapon range |
| updateCombatMove | 626-636 | NpcMannequin.combatStep timer decrement | PORTED: the combat-move timer counts down and stops the move at zero |
| stopCombatMove | 638-643 | NpcMannequin.combatStep timer expiry | PORTED: expiry zeroes the strafe sign (OpenMW zeroes mPosition[0]) |
| startAttackIfReady | 645-684 | NpcMannequin.combatStep reaction ticks with actorCooldown and rangedCooldown | DIFFERS: cooldown store (fCombatDelay plus the 0.to99 roll) and the 0.25s flat tick steps are wired, with attack decisions gated on DeviatingPeriodicTimer ticks; the wind-up hold (updateAttack) and attack voice lines remain, so strength samples at the fire tick |
| updateAttack | 686-695 | NpcMannequin.actorStrike | DIFFERS: no wind-up hold yet; the sampled strength (mStrength roll at the fire tick, creature fallback) stands in for the release crossing |
| stopAttack | 697-704 | NpcMannequin.stopAttack | DIFFERS: the strafe-only helper is wired at flee entry, canFight stops, leash loss, and kill; Java also zeroes cooldowns at leash loss and kill, which OpenMW stopAttack does not |
| startFleeing | 706-710 | NpcActor.fleeing set in updateFleeing | PORTED: entry sets the flee state (the flee voice line has no Java counterpart) |
| stopFleeing | 712-719 | NpcActor.fleeing cleared in updateFleeing | PORTED: exit clears the flee state |
| isFleeing | 721-724 | NpcActor.fleeing | PORTED: state check |

Counts for this file (23 rows): PORTED 8, DIFFERS 10, SKIPPED 1, MISSING 4.

## GMST and constants

| GMST or constant | used in OpenMW at | found in Java at |
|---|---|---|
| AI_REACTION_TIME (0.25, aitimer.hpp) | aicombat.cpp:261,682 | CombatRules.AI_REACTION_TIME |
| fCombatDistance | via callees in aicombataction.cpp | CombatRules.COMBAT_DISTANCE (128, Morrowind.esm value) |

Notes: AimDir storage updates on every attack() call that passes the cooldown
gate in OpenMW; Java refreshed it only on firing shots, and now refreshes
the last-target position on every reaction tick, which matches the gate
cadence. The cast branch still reads the fire-time position.
