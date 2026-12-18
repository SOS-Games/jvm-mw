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
| ActionSpell::prepare | 50-59 | NpcMannequin.selectCombatAction | PORTED: sets the selected spell and spell draw state; the enchanted-item selection clears on a spell win, matching setSelectedEnchantItem(end) |
| ActionSpell::getCombatRange | 61-68 | NpcMannequin combatStep cast branch | PORTED: stand-off is suggestCombatRange over the selected spell's actual range types (touch 128, else 1024) |
| ActionEnchantedItem::prepare | 70-75 | NpcMannequin.selectCombatAction | DIFFERS: sets the selected item and spell draw state; execution rides the cast branch and pays pooled charge (spellcasting.cpp:303-336); the player has no WhenUsed item activation surface yet |
| ActionEnchantedItem::getCombatRange | 77-85 | NpcMannequin combatStep cast branch | DIFFERS: stand-off is suggestCombatRange over the enchantment's range types; the Java cast cooldown (2s) replaces the action cooldown |
| ActionPotion::getCombatRange | 87-92 | NpcMannequin.selectCombatAction | PORTED: the constant 600 has no gate in Java; potions drink at selection |
| ActionPotion::prepare | 94-97 | NpcMannequin.drinkPotion | PORTED: spends one stack unit and lands the potion effects on the actor at selection |
| ActionWeapon::prepare | 99-118 | NpcMannequin.equipSelectedWeapon | PORTED: repoints the held gear fields (unequip on fists) and sets weapon draw state; no ActionEquip visual pass |
| ActionWeapon::getCombatRange | 120-153 | NpcMannequin.actorReach (melee) and the ranged stand-off in combatStep | DIFFERS: melee formula matches (reach × fCombatDistance); the ranged stand-off now uses getMaxAttackDistance (fProjectileMaxSpeed × ammunition speed) instead of the old fixed 1200 walk-to range, but OpenMW stops movement at fProjectileMaxSpeed itself while Java keeps its leash and walk behavior |
| ActionWeapon::getWeapon | 155-160 | NpcActor.weaponObj | PORTED (equivalent) |
| prepareNextAction | 162-249 | NpcMannequin.selectCombatAction | DIFFERS: wired with the OpenMW loop order (potions and enchanted items, weapons, spells; strictly greater wins; potion and enchanted wins take float-max anti-flee, weapon and spell wins take their vanilla ratings) and the flee decision reads its anti-flee rating. Divergences: melee stays availability-driven inside reach instead of following the selection, thrown weapons swing as melee (no thrown execution), condition and charge pool per record, creatures rate weapons only |
| getBestActionRating | 251-299 | — | DIFFERS: not ported as a function; Java has one target (the player), so the selector subsumes it. Its potion omission is a faithful-port trap left noted here |
| getDistanceMinusHalfExtents | 301-313 | CombatRules.distanceMinusHalfExtents | PORTED |
| getMaxAttackDistance | 315-426 | CombatRules.maxAttackDistance, called from the ranged stand-off and canFightNow | PORTED: the spell-draw branch now has a caller in canFightNow (selected spell or enchantment target-effect speed) |
| canFight | 428-505 | CombatRules.canFight, called from NpcMannequin.canFightNow | DIFFERS: the gates are ported literally and wired at combatStep entry; hidden targets now need a fresh awareness roll and mediums read WaterRules against the player cell level. Remaining divergences: water walking reads effect plus feet-in-water (no Bullet water standing test), actors compute mediums without swim locomotion, and terrain height comes from the Bullet floor ray instead of the heightfield |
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
| fCombatDelayCreature = 0.1 | startAttackIfReady | CombatRules.COMBAT_DELAY_CREATURE |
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

Counts for this ledger (17 rows): PORTED 11, DIFFERS 6, SKIPPED 0, MISSING 0.
