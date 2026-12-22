# Parity ledger: apps/openmw/mwmechanics/combat.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Vanilla GMST values below were
read from the installed Morrowind.esm (and Tribunal.esm where noted) for this
pass, not assumed.

This file is the melee and projectile hit resolution layer: hit chance, block,
knockout damage, normal-weapon resistance, elemental shields, hand-to-hand
damage, fatigue costs, and the cursed reach and hit-contact geometry. The AI
that decides to swing lives in aicombat.cpp and aicombataction.cpp (separate
ledgers).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| signedAngleRadians (anonymous namespace) | 39-42 | NpcMannequin.attackAngleDeg (atan2 difference, normalized to -180..180) | PORTED |
| applyOnStrikeEnchantment | 49-69 | NpcMannequin.applyWeaponEnchantLines (both directions: player path, NPC melee in actorStrike, NPC projectiles in rangedStrike) | PORTED: melee pays charge through the cast window and refuses without spending; projectiles fire free; charges pool per record on the owner (counted inventory has no per-unit identity yet) |
| blockMeleeAttack | 71-178 | CombatRules.blockChance, blockAngleOk, resolve block branch; applied in NpcMannequin.playerStrike and actorStrike with the ActorStats knockdown gate | DIFFERS: chance formula, block fatigue, Block skill usage on success, the knocked-down blocker gate, and shield durability loss (int of post-resistance damage, combat.cpp:150-156) all wired; paralyzed and hit-recovery gates and ready-to-block state still missing (animation states) |
| isNormalWeapon | 180-191 | CombatRules.isNormalWeapon (weapon flags plus enchanted flag) | PORTED |
| resistNormalWeapon | 193-207 | CombatRules.resistNormalWeaponDamage, wired in CombatRules.resolve before the knockout multiplier | DIFFERS: damage math ported; the "target resists weapons" message box for a fully resisting target is not shown |
| applyWerewolfDamageMult | 209-222 | CombatRules.applyWerewolfSilverMult, wired at JvmMwApp player melee and NpcMannequin actorStrike (werewolf slice) | PORTED: silver check (missing flags read as silver when Tribunal absent) and the 1.5 damage mult literal; the projectile hit path does not apply it yet |
| projectileHit | 224-308 | CombatRules.resolveRanged via NpcMannequin.rangedStrike, rangedHitPlayer, and ProjectilePool impacts | DIFFERS: hit roll, bow-plus-ammo damage with bow condition, knockout multiplier, shield burns, NPC projectile enchantments, the 25 percent arrow-in-inventory chance (CombatRules.projectileStoredInInventory), and bow wear on hits, misses, and world impacts all wired; ranged normal-weapon resistance still reads the launcher flags instead of the ammo nuance in OpenMW, and a shot expiring in flight wears nothing. Batch-next28 exercised the same path for player thrown weapons (weapon counts as its own projectile: doubled chop damage, thrown speed band, one unit consumed per throw); NPC thrown stays deferred |
| getHitChance | 310-344 | CombatRules.hitChance | PORTED: fatigue gate, evasion plus sanctuary, invisibility terms, and FortifyAttack minus Blind all ported this pass; OpenMW's awarenessCheck plus knocked-down and paralyzed split is folded into the single Java unaware flag |
| applyElementalShields | 346-408 | CombatRules.elementalShieldDamage, wired via NpcMannequin.burnAttackerWithShields at playerStrike, actorStrike, rangedStrike, and rangedHitPlayer | DIFFERS: save roll math ported and shields now trigger on ranged hits in both directions; the final scaleDamage step is approximated with armor reduction only (element resistance attribute fold-in pending a MagicRules accessor), no god-mode guard (Java has no god mode) |
| reduceWeaponCondition | 410-444 | CombatRules.reducedWeaponCondition; wired at player melee (JvmMwApp), NPC melee, and bow impacts (NpcMannequin.rangedStrike, ProjectilePool world hits) | PORTED: wear arithmetic, miss quirk, and break-unequip wired in both directions; condition pools per record on the owner until the inventory gains per-unit identity. God mode has no Java state, so the wear skip arm reads false |
| adjustWeaponDamage | 446-470 | CombatRules.adjustWeaponDamage and weaponDamage/rangedDamage normalized overloads | PORTED: both factors ported (normalized health gates on HasHealth types, then the Strength factor); callers now pass the real pooled normalized health |
| getHandToHandDamage | 472-524 | CombatRules.handToHandDamage (skill, strength, attackStrength, healthdmg) | DIFFERS: strength-over-40 scaling and the health-damage tenth ported, and healthdmg now reads the real knocked-down state alongside paralysis (ActorStats); werewolf claw terms wired since the werewolf slice (player and NPC attackers, sWerewolfClawMult read live) |
| applyFatigueLoss | 526-548 | CombatRules.attackFatigueCost, charged in resolve at every swing site | PORTED: encumbrance term kept literally (fFatigueAttackMult is 0 in vanilla data, so the term is zero today; Fighter.encumbranceNormalized is ready for a real encumbrance source) |
| getFightDistanceBias | 550-569 | CombatRules.fightDistanceBias | PORTED (earlier aicombataction pass) |
| getAggroDistance | 571-576 | CombatRules.aggroDistance; the 2D/3D choice feeds isAggressive in NpcMannequin.updateHostility | PORTED: inlined at the hostility scan over the same canMoveByZ test; console samples unchanged |
| getDistanceToBounds | 578-588 | CombatRules.distanceToBounds, subtract in NpcMannequin.meleeTarget and the combatStep strike gate | DIFFERS: gates now subtract half extents as OpenMW does, but the extents come from skeleton AABBs in Java, not from collision shapes |
| getMeleeWeaponReach | 590-600 | CombatRules.meleeReach | PORTED |
| isInMeleeReach | 602-606 | CombatRules.isInMeleeReach, wired in meleeTarget and the strike gate | PORTED (the extents feeding it carry the getDistanceToBounds caveat above) |
| getHitContact | 608-710 | NpcMannequin.meleeTarget (player) and the combatStep strike gate (NPCs) | DIFFERS: bounds distance, sine arc tolerance, vertical head and feet checks, nearest-by-bounds selection, and the randomized hit position are ported literally; remaining gaps are the half-extents source, LOS eye points (Java uses one eye height for both checks), no swim locomotion for the Z-axis exemption, and the hit position has no blood-effect consumer yet |
| friendlyHit | 712-733 | NpcMannequin.playerStrike (follow and escort followers of the player only) | DIFFERS: the four-free-hits counter is wired this pass; OpenMW's siding-with set (followers plus summons) is approximated by follow/escort packages targeting the player, and the complain dialogue line ("hit") is not spoken |

Callee ported with getHitChance: CreatureStats::getFatigueTerm
(creaturestats.cpp, `getFatigueTerm`). Java CombatRules.fatigueTerm now matches
it literally: a modified maximum whose floor is zero counts as fully rested,
and the current-to-max ratio is floored at zero but never capped above.

## GMST and constants

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fCombatInvisoMult | 0.2 | combat.cpp:329 | CombatRules.COMBAT_INVISO_MULT |
| fCombatKODamageMult | 1.5 | combat.cpp:283 | CombatRules.KO_DAMAGE_MULT (was CRITICAL_STRIKE_MULT 4.0, fixed this pass) |
| fHandtoHandHealthPer | 0.1 | combat.cpp:505 | CombatRules.HAND_TO_HAND_HEALTH_PER |
| fElementalShieldMult | 0.1 | combat.cpp:391 | CombatRules.ELEMENTAL_SHIELD_MULT |
| fMinHandToHandMult | 0.1 | combat.cpp:476 | CombatRules.HAND_TO_HAND_MIN_MULT |
| fMaxHandToHandMult | 0.5 | combat.cpp:477 | CombatRules.HAND_TO_HAND_MAX_MULT |
| fHandToHandReach | 0.7460938 | combat.cpp:598 | CombatRules.HAND_TO_HAND_REACH (was 1, corrected from the Morrowind.esm scan this pass) |
| fDamageStrengthBase | 0.5 | combat.cpp:457 | CombatRules.DAMAGE_STRENGTH_BASE |
| fDamageStrengthMult | 0.1 | combat.cpp:462 | CombatRules.DAMAGE_STRENGTH_PER_POINT is Strength x 0.1 x 0.1 written as 0.01 per point, equal at the vanilla value |
| fWeaponDamageMult | 0.1 | combat.cpp:429 | CombatRules.WEAPON_DAMAGE_MULT |
| fFatigueAttackBase | 2 | combat.cpp:531 | CombatRules.ATTACK_FATIGUE_BASE |
| fFatigueAttackMult | 0 | combat.cpp:532 | CombatRules.ATTACK_FATIGUE_ENC_MULT (zero in vanilla data) |
| fFatigueBlockBase | 4 | combat.cpp:158 | CombatRules.BLOCK_FATIGUE_BASE |
| fFatigueBlockMult | 0 | combat.cpp:159 | CombatRules.BLOCK_FATIGUE_ENC_MULT (zero in vanilla data) |
| fWeaponFatigueMult | 0.25 | combat.cpp:533 | CombatRules.ATTACK_FATIGUE_WEAPON_MULT |
| fWeaponFatigueBlockMult | 1 | combat.cpp:160 | CombatRules.BLOCK_FATIGUE_WEAPON_MULT |
| fSwingBlockBase | 1 | combat.cpp:114 | CombatRules.SWING_BLOCK_BASE |
| fSwingBlockMult | 1 | combat.cpp:113 | CombatRules.SWING_BLOCK_MULT |
| fBlockStillBonus | 1.25 | combat.cpp:120 | CombatRules.BLOCK_STILL_BONUS |
| fCombatBlockLeftAngle | -90 | combat.cpp:100 | CombatRules.BLOCK_LEFT_ANGLE |
| fCombatBlockRightAngle | 30 | combat.cpp:103 | CombatRules.BLOCK_RIGHT_ANGLE |
| fCombatAngleXY | 60 | combat.cpp:620 | CombatRules.COMBAT_ANGLE_XY (sine tolerance for hit contact; the older 60 degree tangent-squared inArc still serves cast and ranged gates) |
| fCombatAngleZ | 60 | combat.cpp:621 | CombatRules.COMBAT_ANGLE_Z |
| fFightDistanceMultiplier | 0.002918186 | combat.cpp:562-566 | CombatRules.FIGHT_DISTANCE_MULTIPLIER (was 0.005, corrected from the Morrowind.esm scan this pass) |
| iFightDistanceBase | 20 | combat.cpp:557-561 | CombatRules.FIGHT_DISTANCE_BASE |
| fWereWolfSilverWeaponDamageMult | 1.5 (Tribunal.esm) | combat.cpp:220 | SKIPPED with applyWerewolfDamageMult |
| fProjectileThrownStoreChance | 25 | combat.cpp:299 | CombatRules.projectileStoredInInventory (25 literal) |
| iBlockMinChance | 10 | combat.cpp:134 | CombatRules.BLOCK_MIN_CHANCE |
| iBlockMaxChance | 50 | combat.cpp:134 | CombatRules.BLOCK_MAX_CHANCE |
| fCombatDistance | 128 | combat.cpp:594 | CombatRules.COMBAT_DISTANCE |
| fFatigueBase | 1.25 | creaturestats.cpp getFatigueTerm | CombatRules.FATIGUE_BASE |
| fFatigueMult | 0.5 | creaturestats.cpp getFatigueTerm | CombatRules.FATIGUE_MULT |

Counts for this file (20 rows): PORTED 12, DIFFERS 8, SKIPPED 0, MISSING 0.
