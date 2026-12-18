# Parity ledger: apps/openmw/mwmechanics/weaponpriority.cpp

OpenMW commit: f4bec41444214a7903bebd178389ca22ca13f646 (openmw-0.51.0).
Target: `apps/openmw/mwmechanics/weaponpriority.cpp` (211 lines), read-only
reference in `D:\coding\morrowind\openmw`. Linked from
[missing-items.md](missing-items.md).

Callees read in full: `combat.cpp` adjustWeaponDamage (446-470),
isNormalWeapon (188-191), resistNormalWeaponDamage (193-207),
applyWerewolfDamageMult (209-222); `weapontype.cpp` statics (21-342) and
getWeaponType (377-420).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| rateWeapon | 22-144 | CombatRules.rateWeapon | PORTED: literal port over a WeaponRatingContext and WeaponRatingInput; the two HasHealth gates are distinct (broken check at :28, normalized-health scale inside adjustWeaponDamage), thrown and ammunition types carry neither. Caller inputs not yet supplied: enemy werewolf reads false (no werewolf state), normalized health reads 1.0 (no per-instance condition), underwater reads a boolean instead of the 0.75 fraction |
| rateAmmo (best pick) | 146-165 | CombatRules.rateAmmoPick | PORTED: strict greater-than scan over the retained inventory, mirroring the aicombataction.cpp:204-212 caller |
| rateAmmo (rating overload) | 167-171 | CombatRules.rateAmmo | PORTED |
| vanillaRateWeaponAndAmmo | 173-209 | CombatRules.vanillaRateWeaponAndAmmo | PORTED (earlier pass; used for the anti-flee rating) |

Weapon statics used by rateWeapon (weapontype.cpp @ f4bec41): types 0-8
melee, 9-10 ranged, 11 thrown, 12-13 ammunition; None (-1), Spell (-2),
HandToHand (-3), and PickProbe (-4) are melee; unknown types fall back to
ShortBlade. HasHealth covers record types 0-10 only. Java homes:
CombatRules.weaponClassFor, weaponHasHealth, usageSkillFor.

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fAIMeleeWeaponMult | 2 | weaponpriority.cpp:179 | CombatRules.AI_MELEE_WEAPON_MULT |
| fAIMeleeArmorMult | 1 | weaponpriority.cpp:180 | CombatRules.AI_MELEE_ARMOR_MULT |
| fAIRangeMeleeWeaponMult | 5 | weaponpriority.cpp:181 | CombatRules.AI_RANGE_MELEE_WEAPON_MULT |
| fDamageStrengthBase | 0.5 | combat.cpp:459 | CombatRules.DAMAGE_STRENGTH_BASE |
| fDamageStrengthMult | 0.1 | combat.cpp:459 | folded into CombatRules.DAMAGE_STRENGTH_PER_POINT (0.01) |
| fWereWolfSilverWeaponDamageMult | 1.5 | combat.cpp:218 | CombatRules.WEREWOLF_SILVER_MULT |

ESM fields used: weapon type, chop/slash/thrust min and max, speed,
health, flags (silver), enchantment id; ammunition type per launcher.
Java reads all of these from EsmObject today.

Counts for this ledger (4 rows): PORTED 4, DIFFERS 0, SKIPPED 0, MISSING 0.
