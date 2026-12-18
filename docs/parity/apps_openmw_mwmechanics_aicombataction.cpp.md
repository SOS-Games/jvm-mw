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
| ActionSpell::getCombatRange | 61-68 | NpcMannequin combatStep cast branch | DIFFERS: the cast stand-off now uses suggestCombatRange for a target spell (1024); Java only picks target-line spells, so touch-mixed spells do not take the touch branch (128) |
| ActionEnchantedItem::prepare | 70-75 | — | MISSING: actors never use enchanted items |
| ActionEnchantedItem::getCombatRange | 77-85 | — | MISSING: follows prepare |
| ActionPotion::getCombatRange | 87-92 | — | MISSING: actors never drink potions (constant is 600) |
| ActionPotion::prepare | 94-97 | — | MISSING: follows getCombatRange |
| ActionWeapon::prepare | 99-118 | NpcMannequin build/autoEquip | DIFFERS: gear equipped at build time; no per-fight equip switch |
| ActionWeapon::getCombatRange | 120-153 | NpcMannequin.actorReach (melee) and the ranged stand-off in combatStep | DIFFERS: melee formula matches (reach × fCombatDistance); the ranged stand-off now uses getMaxAttackDistance (fProjectileMaxSpeed × ammunition speed) instead of the old fixed 1200 walk-to range, but OpenMW stops movement at fProjectileMaxSpeed itself while Java keeps its leash and walk behavior |
| ActionWeapon::getWeapon | 155-160 | NpcActor.weaponObj | PORTED (equivalent) |
| prepareNextAction | 162-249 | NpcMannequin.combatStep and updateFleeing | DIFFERS: action choice stays the fixed melee, cast, then ranged order by availability, and potions and enchanted items are never rated; the flee decision is now wired, with vanillaRateWeaponAndAmmo and vanillaRateSpell as the anti-flee rating (no summoned-creature map, so the summons branch reads absent) |
| getBestActionRating | 251-299 | — | MISSING: the vanilla rating callees (vanillaRateWeaponAndAmmo, vanillaRateSpell) are now ported into CombatRules for the flee decision, but rateWeapon, rateSpell, ratePotion, rateMagicItem, and rateAmmo in weaponpriority.cpp and spellpriority.cpp are not, so best-action selection stays the fixed Java order |
| getDistanceMinusHalfExtents | 301-313 | CombatRules.distanceMinusHalfExtents | PORTED |
| getMaxAttackDistance | 315-426 | CombatRules.maxAttackDistance, called from the combatStep ranged branch | PORTED: the ranged stand-off uses it; the melee branch already matched through actorReach, and the spell-draw branch has no Java caller because casting stands on line-of-sight instead |
| canFight | 428-505 | — | MISSING: no awareness, LOS-plus-range, medium (water/fly), or levitate gates |
| vanillaRateFlee | 507-538 | CombatRules.vanillaRateFlee, called from NpcMannequin.updateFleeing | PORTED: wired as the flee entry rating with the AIDT flee setting, health ratio, record level, and fight distance bias over the aggro distance (2D when the actor moves by Z, else 3D); the player is never a werewolf in Java state |
| makeFleeDecision | 540-554 | CombatRules.makeFleeDecision, called from NpcMannequin.updateFleeing | PORTED: wired as the flee entry gate inside flee distance, against the anti-flee rating; the summons branch reads absent |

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
| fAIMeleeWeaponMult = 2 | weaponpriority.cpp:179 | CombatRules.AI_MELEE_WEAPON_MULT |
| fAIMeleeArmorMult = 1 | weaponpriority.cpp:180 | CombatRules.AI_MELEE_ARMOR_MULT |
| fAIRangeMeleeWeaponMult = 5 | weaponpriority.cpp:181 | CombatRules.AI_RANGE_MELEE_WEAPON_MULT |
| fAIMagicSpellMult = 3 | spellpriority.cpp:738 | CombatRules.AI_MAGIC_SPELL_MULT |
| fAIRangeMagicSpellMult = 5 | spellpriority.cpp:739 | CombatRules.AI_RANGE_MAGIC_SPELL_MULT |
| iVoiceAttackOdds = 10 | startAttackIfReady (aicombat.cpp) | MISSING: no combat voice lines |

ESM fields used by these files: Weapon data (reach, type, speed, slash /
chop / thrust averages), spell and enchantment effect lists (range, effect
id, magic-effect speed), creature health ratio and level, the flee AI
setting, and the summoned-creature map. The weapon fields, health ratio,
level, and the AIDT flee setting are read by the Java combat code; the
summoned-creature map has no Java counterpart yet. This pass also
corrected CombatRules.FIGHT_DISTANCE_MULTIPLIER, which held 0.002918186
instead of the Morrowind.esm value 0.005.

Counts for this ledger (17 rows): PORTED 6, DIFFERS 5, SKIPPED 0, MISSING 6.
