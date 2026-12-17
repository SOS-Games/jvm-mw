# Parity ledger: apps/openmw/mwmechanics/aicombataction.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Java counterparts live in `NpcMannequin` (combatStep, actorStrike, fireCast,
fireRanged, pickCastSpell) and `CombatRules`.
Missing and differing items are rolled up in [missing-items.md](missing-items.md).
GMST values below were read
from the installed Morrowind.esm / Tribunal.esm records.

| OpenMW function | lines | Java location | status |
|---|---|---|---|
| suggestCombatRange | 26-48 | CombatRules.suggestCombatRange | PORTED |
| ActionSpell::prepare | 50-59 | NpcMannequin.fireCast | DIFFERS: no persistent selected spell or draw state; cast uses the picked spell directly |
| ActionSpell::getCombatRange | 61-68 | — | DIFFERS: suggestCombatRange ported, but the cast branch stands on line-of-sight, not on this range |
| ActionEnchantedItem::prepare | 70-75 | — | MISSING: actors never use enchanted items |
| ActionEnchantedItem::getCombatRange | 77-85 | — | MISSING: follows prepare |
| ActionPotion::getCombatRange | 87-92 | — | MISSING: actors never drink potions (constant is 600) |
| ActionPotion::prepare | 94-97 | — | MISSING: follows getCombatRange |
| ActionWeapon::prepare | 99-118 | NpcMannequin build/autoEquip | DIFFERS: gear equipped at build time; no per-fight equip switch |
| ActionWeapon::getCombatRange | 120-153 | NpcMannequin.actorReach | DIFFERS: melee formula matches (reach × fCombatDistance); ranged returns the reach stat instead of fProjectileMaxSpeed, and the ranged branch walks to GOOD_SHOT_RANGE (1200) instead |
| ActionWeapon::getWeapon | 155-160 | NpcActor.weaponObj | PORTED (equivalent) |
| prepareNextAction | 162-249 | NpcMannequin.combatStep | DIFFERS: fixed melee, cast, then ranged order by availability; no potion/enchanted ratings, no flee decision |
| getBestActionRating | 251-299 | — | MISSING: rating callees live in weaponpriority.cpp and spellpriority.cpp, not yet ported |
| getDistanceMinusHalfExtents | 301-313 | CombatRules.distanceMinusHalfExtents | PORTED |
| getMaxAttackDistance | 315-426 | CombatRules.maxAttackDistance | PORTED (pure math; no caller wired yet) |
| canFight | 428-505 | — | MISSING: no awareness, LOS-plus-range, medium (water/fly), or levitate gates |
| vanillaRateFlee | 507-538 | CombatRules.vanillaRateFlee | PORTED (pure math; flee setting itself is unparsed, see below) |
| makeFleeDecision | 540-554 | CombatRules.makeFleeDecision | PORTED (pure math; no flee wiring yet) |

## GMST and constants

Values are from Morrowind.esm unless marked Tribunal.esm. Java homes are
all in CombatRules unless noted.

| GMST or constant | used in OpenMW at | found in Java at |
|---|---|---|
| fCombatDistance = 128 | aicombataction.cpp:31,128,415 | CombatRules.COMBAT_DISTANCE |
| fHandToHandReach = 1 | aicombataction.cpp:36,137,346 | CombatRules.HAND_TO_HAND_REACH |
| fProjectileMaxSpeed = 3000 | aicombataction.cpp:132,399 | CombatRules.PROJECTILE_MAX_SPEED |
| fProjectileMinSpeed = 400 | AimDirToMovingTarget (aicombat.cpp) | CombatRules.PROJECTILE_MIN_SPEED |
| fThrownWeaponMinSpeed = 300 | AimDirToMovingTarget | CombatRules.THROWN_MIN_SPEED |
| fThrownWeaponMaxSpeed = 1000 | AimDirToMovingTarget | CombatRules.THROWN_MAX_SPEED |
| fTargetSpellMaxSpeed = 1000 | aicombataction.cpp:391; AimDirToMovingTarget | MagicRules.TARGET_SPELL_MAX_SPEED |
| fFleeDistance = 3000 (Tribunal.esm) | updateFleeing (aicombat.cpp) | CombatRules.FLEE_DISTANCE |
| fCombatDelayNPC = 0.1 | startAttackIfReady (aicombat.cpp) | CombatRules.COMBAT_DELAY_NPC |
| fCombatDelayCreature = 0.1 | startAttackIfReady | CombatRules.COMBAT_DELAY_CREATURE (declared, unused) |
| fAIFleeHealthMult = 7 | vanillaRateFlee:517 | CombatRules.AI_FLEE_HEALTH_MULT |
| fAIFleeFleeMult = 0.3 | vanillaRateFlee:518 | CombatRules.AI_FLEE_FLEE_MULT |
| iWereWolfLevelToAttack = 20 (Tribunal.esm) | vanillaRateFlee:523 | CombatRules.WEREWOLF_LEVEL_TO_ATTACK |
| iWereWolfFleeMod = 100 (Tribunal.esm) | vanillaRateFlee:529 | CombatRules.WEREWOLF_FLEE_MOD |
| fCombatDistanceWerewolfMod = 0.3 (Tribunal.esm) | getMaxAttackDistance:416 | CombatRules.COMBAT_DISTANCE_WEREWOLF_MOD |
| iFightDistanceBase = 20 | getFightDistanceBias (combat.cpp:557) | CombatRules.FIGHT_DISTANCE_BASE |
| fFightDistanceMultiplier = 0.005 | getFightDistanceBias (combat.cpp:562) | CombatRules.FIGHT_DISTANCE_MULTIPLIER |
| iVoiceAttackOdds = 10 | startAttackIfReady (aicombat.cpp) | MISSING: no combat voice lines |

ESM fields used by these files: Weapon data (reach, type, speed, slash /
chop / thrust averages), spell and enchantment effect lists (range, effect
id, magic-effect speed), creature health ratio and level, the flee AI
setting, and the summoned-creature map. Of these, only the weapon fields
and health are read by the Java combat code today; the flee AI setting is
the AIDT row in docs/combat-ai.md and stays unparsed.
