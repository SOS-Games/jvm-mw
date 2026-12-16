# Phase 81: ranged rules

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows
[phase 80](phase80-melee-combat.md), which supplies the melee
strike paths, `ActorVitals.damage`, and the player's worn
slots. [Phase 79](phase79-combat-rules.md) supplies the pure
`CombatRules` formulas this phase extends. Flight, input, and
ammo consumption land in [phase 82](phase82-ranged-combat.md).

## Goal

`CombatRules` gains the pure ranged numbers: the Marksman
skill mapping, weapon-plus-ammo damage interpolated by draw
strength, the draw-strength curve from hold times, projectile
speeds, projectile gravity, and a no-block hit resolution
that reuses phase 79 `resolve`, including its `alwaysHit`
flag. Every roll stays caller-supplied and every formula is
unit tested at its edges, as in phase 79. No flight, no
collision, no input, no inventory changes, and no animation
playback this phase: the only animation item is the correct
group-name mapping, which phase 82 plays.

## Current state

Verified in this repo before writing:

- Parser: nothing is missing. Phase 79 reads the full 32
  byte `WPDT` for every `WEAP` record: `EsmObject` carries
  `weaponHealth`, `weaponSpeed`, `weaponReach`, `weaponFlags`,
  and chop, slash, and thrust min and max as ints
  (`EsmObject.java:53-63`). Ammunition records are ordinary
  `WEAP` records differing only by weapon type (12 arrow,
  13 bolt), so an arrow's damage is its chop pair and its
  "ammo type" is its weapon type. There is no separate ammo
  record and no missing damage or speed field to parse.
- Skill mapping: `CombatRules.weaponSkillFor` returns -1
  for types 9..13 with a melee-only comment
  (`CombatRules.java:315-329`). Marksman is skill index 23
  in `PlayerStats.SKILL_NAMES`, governed by Agility, but no
  constant names it in `CombatRules` or `PlayerStats`.
- Equip classification already exists and stays untouched:
  `EquipRules.slotFor` puts arrows and bolts in
  `SLOT_AMMUNITION` (18) and bows, crossbows, and thrown
  weapons in CarriedRight (`EquipRules.java:89-95`);
  `isAmmo` is types 12 and 13, `isThrown` is type 11, and
  `isTwoHanded` covers bow (9) and crossbow (10). No
  `ammoTypeFor` helper (bow to arrow, crossbow to bolt)
  exists anywhere.
- Damage plumbing: `weaponDamage` picks chop, slash, or
  thrust by attack type and scales by
  `0.5 + Strength * 0.01` through `meleeDamage`
  (`CombatRules.java:172-203`, constants at :44-46). Ranged
  damage in OpenMW uses the chop pair only, for the weapon
  and the ammo at once, so neither slash nor thrust nor a
  second Strength scaling may leak in.
- Hit resolution: `hitChance` is the same formula OpenMW
  rolls at projectile impact: attack term
  `(skill + Agility/5 + Luck/10) * fatigueTerm`, minus the
  defender's term, zeroed when unaware, unclamped
  (`CombatRules.java:160-168`). The `alwaysHit` overload of
  `resolve` exists for BBC mode (`DebugVars.balancedCombat`
  at the phase 80 call sites). The block branch needs a
  shield, a block arc, and a passing block roll; OpenMW
  projectiles are never blocked, so the ranged entry point
  must close that branch off by construction.
- Fatigue: `attackFatigueCost` is
  `2.0 + weaponWeight * attackStrength * 0.25`
  (`CombatRules.java:301-306`). OpenMW charges the same
  shape at arrow release with the draw fraction as the
  strength term; the vanilla encumbrance terms are zero
  and phase 79 already omits them.
- Animation names: `weaponAnimGroup` returns
  `weapononehand` for types 9, 10, and 11 today. The
  correct groups are `bowandarrow`, `crossbow`, and
  `throwweapon` respectively.
- Condition: `weaponHealth` is parsed but stored nowhere
  as a live pool, so OpenMW's bow-condition damage factor
  has no input here, exactly as phase 79 left condition
  scaling out. GMST records are parsed nowhere; phase 79
  sets the precedent of vanilla defaults as named
  constants, and this phase follows it.

## Design

### Constants (vanilla GMST defaults, named once)

- `SKILL_MARKSMAN = 23`.
- `PROJECTILE_MIN_SPEED = 400.0`, `PROJECTILE_MAX_SPEED =
  3000.0` TES units per second (bow and crossbow alike).
- `THROWN_MIN_SPEED = 300.0`, `THROWN_MAX_SPEED = 1000.0`.
- `PROJECTILE_GRAVITY = 62.7` TES units per second squared:
  OpenMW's `8.96 * 69.99125109 * 0.1`. This is deliberately
  not `BulletWorld.GRAVITY` (627, the character motor):
  projectiles drop at the OpenMW rate, characters fall at
  world rate. No drag term exists in either.

### Skill and type mapping

- `weaponSkillFor`: types 9, 10, and 11 map to
  `SKILL_MARKSMAN`. Types 12 and 13 (the ammo itself) and
  unknown types keep returning -1. The melee-only comment
  goes away.
- `isRangedWeaponType(weaponType)`: true only for 9 and 10.
- `isThrownWeaponType(weaponType)`: true only for 11.
  Tests assert both agree with `EquipRules.isThrown` and
  `isAmmo` over types 0..13 so the two homes cannot drift.
- `ammoTypeFor(weaponType)`: 9 returns 12, 10 returns 13,
  everything else returns -1. Type 11 returns -1 with the
  documented meaning "the thrown weapon is its own ammo";
  phase 82 defers thrown firing, so no caller consumes
  that case yet.
- `weaponAnimGroup`: add 9 to `bowandarrow`, 10 to
  `crossbow`, 11 to `throwweapon`. Types 12 and 13 keep
  the default; their groups are never played.

### Damage, draw, speed, drop

All interpolation clamps the draw fraction to 0..1 through
the existing private `clamp01`. One private helper,
`chopInterp(min, max, draw)`, returns
`min + (max - min) * clamp01(draw)`.

- `rangedDamage(weapon, ammo, draw, strength)`: null
  weapon returns 0. Base damage is the weapon's chop
  interpolation plus the ammo's chop interpolation at the
  same draw, times the one Strength scale
  `0.5 + strength * 0.01` (the existing
  `DAMAGE_STRENGTH_*` constants, applied once to the sum,
  never per record). Slash, thrust, and reach are ignored.
  A null ammo contributes 0; that path is defensive only,
  because phase 82 refuses to fire a bow or crossbow with
  no matching ammo in inventory.
- `thrownDamage(weapon, draw, strength)`: defined as
  `rangedDamage(weapon, weapon, draw, strength)`, the
  weapon counted twice, mirroring OpenMW passing the
  thrown weapon as both weapon and projectile. The
  formula and tests land now; firing lands later.
- `drawStrength(elapsedSeconds, minAttackSeconds,
  maxAttackSeconds)`: when `maxAttackSeconds >
  minAttackSeconds`, returns
  `clamp01((elapsed - min) / (max - min))`, so 0 at or
  before the min-attack time and 1 at or after the
  max-attack time. When `max <= min`, returns 1 once
  `elapsed >= maxAttackSeconds`, else 0. Phase 82 passes
  `min = 0` and `max = attackCooldownSeconds(weaponSpeed)`
  as its timer fallback; animation text-key times can
  replace those arguments later with no API change.
  A tap (elapsed near 0) therefore resolves to draw 0,
  the minimum draw.
- `projectileSpeed(draw, thrown)`: draw clamped 0..1,
  then `min + (max - min) * draw` over the constants
  above (thrown selects the thrown pair). The weapon's
  `WPDT` speed is not a factor (in OpenMW it only paces
  the animation), and Strength is not a factor either;
  Strength reaches the shot only through the damage
  scale. There is no spread cone: the caller aims exactly.
- `projectileDrop(seconds)`: `0.5 * PROJECTILE_GRAVITY *
  seconds * seconds`, and 0 for negative seconds. This
  names the drop magnitude for tests and later aim work;
  phase 82 flight integrates velocity decrement by
  decrement with the same constant.

### Hit resolution

- `resolveRanged(rawDamage, attacker, defender, unaware,
  critical, hitRoll, alwaysHit)` delegates to the existing
  `resolve` overload with `blockAngleOk` false,
  `defenderStill` false, and block roll 0. The block
  branch then cannot fire whatever shield or Block skill
  the defender snapshot carries, and the returned
  `blockFatigueCost` is always 0. OpenMW rolls this same
  hit chance at impact, after the projectile physically
  arrives; phase 82 therefore calls this at impact, never
  at release.
- The attacker snapshot's `attackStrength` field carries
  the draw fraction, so the returned `fatigueCost` equals
  the release charge `attackFatigueCost(attacker)`:
  `2.0 + weaponWeight * draw * 0.25`. Phase 82 charges it
  once at release and ignores `Strike.fatigueCost` and
  `Strike.blockFatigueCost` at impact. Charging both
  would double-charge the shooter.
- `alwaysHit` passes straight through. BBC mode
  (`DebugVars.balancedCombat`) is the caller's to supply,
  as in phase 80; this pure class reads no debug state.
  When set, the impact roll connects regardless of
  `hitRoll`, still with no block branch.
- `unaware` and `critical` stay caller decisions. Phase 82
  mirrors `playerStrike`: a passive NPC victim is unaware
  and the first-hit critical multiplier applies; creatures
  and NPC-shooter shots are neither.

Simplifications, each forced by data this port does not
have yet: the bow condition factor is omitted (no
condition store; the parsed `weaponHealth` waits, as in
phase 79), so a worn bow hits at full factor; enchantment
on strike, silver and resist-normal-weapons checks, and
the knocked-down damage multiplier are out because those
effects and states do not exist yet; the encumbrance terms
of the fatigue cost are zero in vanilla and stay omitted;
modded GMST values are ignored, as in phase 79.

## Files to touch

- `core/src/main/java/io/github/jvmmw/esm/CombatRules.java`:
  new constants, skill and type mapping, `rangedDamage`,
  `thrownDamage`, `drawStrength`, `projectileSpeed`,
  `projectileDrop`, `resolveRanged`, `weaponAnimGroup`
  cases.
- Tests: `core/src/test/java/io/github/jvmmw/esm/CombatRulesTest.java`
  (additions); one ammo-record case in the existing `esm`
  parse tests if weapon type 12 chop coverage is missing.
- Untouched, verified above: `EsmObject`, `EsmFile`,
  `EquipRules`, `PlayerStats`. No parser work.

## Tests

- Mapping: `weaponSkillFor` gives 23 for types 9, 10, 11
  and -1 for 12, 13, 14, and -1 (phase 79 cases for 0..8
  stay). `ammoTypeFor`: 9 to 12, 10 to 13, 11, 12, 13, 0 to
  -1. `isRangedWeaponType` true only at 9 and 10;
  `isThrownWeaponType` true only at 11; both checked
  against `EquipRules.isAmmo` and `isThrown` for 0..13.
  `weaponAnimGroup`: 9 `bowandarrow`, 10 `crossbow`, 11
  `throwweapon`.
- `rangedDamage`: weapon chop 5-15 plus ammo chop 2-6 at
  Strength 50 gives 7 at draw 0, 14 at draw 0.5, 21 at
  draw 1; at Strength 100 draw 1 gives 31.5. Draw clamps:
  -0.5 gives the draw 0 value, 2 gives the draw 1 value.
  Null ammo at draw 1 and Strength 50 gives 15; null
  weapon gives 0. Slash and thrust 99-99 on both records
  change nothing.
- `thrownDamage`: chop 4-10 at Strength 50 gives 8 at
  draw 0, 14 at 0.5, 20 at 1.
- `drawStrength`: with min 0.2 and max 1.0, elapsed -1
  and 0 give 0, 0.2 gives 0, 0.6 gives 0.5, 1.0 gives 1,
  2.5 gives 1. Degenerate min equal max at 0.5: 0.4 gives
  0, 0.5 gives 1. Min 0 and max 1: 0.25 gives 0.25.
- `projectileSpeed`: bow at draws 0, 0.5, 1 gives 400,
  1700, 3000, and clamps outside 0..1; thrown gives 300,
  650, 1000.
- `projectileDrop`: 0 gives 0, 1 gives 31.35, 2 gives
  125.4 (delta 1e-9).
- `resolveRanged`: attacker skill 50, Agility 50, Luck
  50, fatigue term 1.0, weapon weight 3, attackStrength
  0.5, against the same defender carrying a shield and
  Block 50 with armor 0: raw 14 at hit roll 49 hits
  unblocked for 14 with fatigue cost 2.375 and block
  fatigue 0; roll 50 misses for 0 (chance is 50);
  `alwaysHit` at roll 99 hits. Unaware: roll 64 hits,
  65 misses (chance 65). Armor 30 with raw 21 at roll 49
  deals 21 times 21/51 (delta 1e-9). Critical with raw
  10 and armor 0 deals 40.
- Parser regression: a synthetic 32-byte `WPDT` weapon
  type 12 record lands its chop pair in `chopMin` and
  `chopMax`, only if that coverage is not already present.
- `:core:test` passes.

## Out of scope

Projectile flight, swept collision, and pooling; draw
input and release timing; ammo lookup and consumption;
NPC archer choice and aim; animation playback beyond the
group-name mapping; thrown-weapon firing (formula only,
above); spell projectiles; weapon condition wear and the
bow condition damage factor; enchantments, silver, and
resist-normal-weapons; GMST record parsing; skill gains
from shooting.

## Checklist

- [x] Skill, type, and ammo mapping added and tested.
- [x] `rangedDamage`, `thrownDamage`, `drawStrength`,
  `projectileSpeed`, and `projectileDrop` tested at the
  numbers above.
- [x] `resolveRanged` (no block, `alwaysHit` pass-through)
  tested.
- [x] `:core:test` passes; docs updated.
- [x] Committed and pushed after the user confirms in-game
  (phase 82 together).
