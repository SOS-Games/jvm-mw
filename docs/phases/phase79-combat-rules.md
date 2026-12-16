# Phase 79: combat rules

Status: DONE (implemented and tested; awaiting the user's in-game test). Follows
[phase 78](phase78-use-items.md). Combat slice 1 of 2: the pure
melee numbers. Inputs, cooldowns, death, and retaliation land in
[phase 80](phase80-melee-combat.md).

## Goal

`CombatRules` computes a melee strike the way OpenMW does: hit
chance, raw damage, shield block, and armor reduction. It is a
pure class in the `esm` package, like `UseRules`, with no GL, no
cell state, and no hidden randomness: every roll is passed in, so
each formula is unit tested at its edges. This phase also parses
the weapon and armor numbers the formulas eat. No input, no
animating swings, no spells, no ranged weapons yet.

## Current state

Verified in this repo before writing:

- No combat exists. Nothing damages an actor today:
  `ActorVitals` (actor package) holds health/magicka/fatigue
  over base pools with only `restore()` and `dead()`; its class
  comment still says damage arrives in a later slice. Callers
  mutate the pools directly (`UseRules` heals by field write).
- `EsmObject` carries `weaponType`, `armorType`, `weight`, and
  `value` only. The `WPDT` branch in `EsmFile` reads weight,
  value, and the weapon type, then skips the rest: chop, slash,
  and thrust damage, speed, reach, health, and flags are parsed
  nowhere. The `AODT` branch reads type, weight, and value; the
  armor rating at offset 20 is skipped.
- `CREA` `NPDT` parsing skips 40 bytes (type, level, and the 8
  attribute ints) and reads only the three pools. The combat
  stat and the six attack numbers are discarded. `EsmCreature`
  stores pools only.
- `PlayerStats` is ready to consume: attributes and skills in
  stored order with `attribute(i)` / `skill(i)` accessors.
  Indices this phase needs: Strength 0, Agility 3, Luck 7;
  Block 0, BluntWeapon 4, LongBlade 5, Axe 6, Spear 7,
  ShortBlade 22, HandToHand 26. NPC `EsmNpc` already stores
  `attributes[8]` and `skills[27]` for the 52-byte form;
  autocalc (12-byte) records leave them zeroed.
- `EquipRules` owns the worn slots (CarriedRight 16,
  CarriedLeft 17 shield) and already classifies two-handed,
  ammo, and thrown weapon types.
- There is no GMST parsing anywhere in `EsmFile`. OpenMW reads
  its tuning numbers from loaded ESMs at runtime; this port
  already hardcodes one vanilla GMST default the same way
  (`DoorSwing` uses `iMaxActivateDist`). This phase follows
  that precedent: vanilla defaults as named constants, modded
  GMST values ignored, said plainly here.

## Design

### Parser additions (data the formulas need)

- `WPDT` is 32 bytes: weight f32 at 0, value i32 at 4, type i16
  at 8 (already read), health u16 at 10, speed f32 at 12, reach
  f32 at 16, enchant u16 at 20, chop min/max u8 at 22, slash at
  24, thrust at 26, flags i32 at 28. `EsmObject` gains
  `weaponHealth`, `weaponSpeed`, `weaponReach`, `weaponFlags`,
  and chop/slash/thrust min and max as ints. Short subrecords
  keep today's behavior: read what fits, skip the rest.
- `AODT` is 24 bytes: type i32 at 0, weight f32 at 4, value i32
  at 8 (already read), health i32 at 12, enchant i32 at 16,
  armor rating i32 at 20. `EsmObject` gains `armorHealth` and
  `armorRating`. Both health fields are stored for later
  phases; condition scaling below does not use them yet.
- `CREA` `NPDT` is 96 bytes: type i32 at 0, level i32 at 4,
  attributes 8x i32 at 8, pools at 40/44/48 (already read),
  soul i32 at 52, combat i32 at 56, magic at 60, stealth at
  64, attacks 6x i32 at 68, gold at 92. `EsmCreature` gains
  `level`, `attributes[8]`, `combat`, and `attacks[6]`
  (min/max pairs for attack types 0, 1, 2). Records under 96
  bytes keep the current pools-only read.

### `CombatRules` (pure, unit tested)

Constants are the vanilla GMST defaults, named once at the top
of the class. A `Fighter` snapshot carries one side of a
strike, already assembled by the caller: attack skill,
Agility, Luck, Strength, Block skill, fatigue term, armor
rating, and whether a shield is in CarriedLeft. Callers build
it for the player from `PlayerStats`, `ActorVitals`, and the
worn map, and for actors from their records (phase 80). The
main entry is one call:

- `resolve(rawDamage, attacker, defender, unaware,
  blockAngleOk, defenderStill, critical, hitRoll, blockRoll)`
  returns a `Strike` with `hit`, `blocked`, health `damage`,
  attacker `fatigueCost`, and defender `blockFatigueCost`.
  Rolls are ints 0..99 supplied by the caller; phase 80 owns
  the `Random` and passes `rng.nextInt(100)`. Order follows
  OpenMW: fatigue cost is charged hit or miss; a failed hit
  roll deals nothing; a successful block zeroes the damage;
  otherwise the raw damage takes the critical multiplier,
  then armor reduction.
- `fatigueTerm(current, base)`: base at or under 0 gives 1.
  Otherwise `1.25 - 0.5 * (1 - clamp(current/base, 0, 1))`,
  so 1.25 at full fatigue and 0.75 at empty.
- Hit chance (no clamp in OpenMW; the roll decides): attack
  term is `(skill + Agility/5 + Luck/10) * fatigueTerm`;
  defense term is the defender's `(Agility/5 + Luck/10) *
  fatigueTerm`, or zero when the defender is unaware. Chance
  is `round(attack - defense)`; the hit lands when the roll
  is under the chance. Chance at or under 0 never hits;
  100 or more always hits. Block skill is not in this roll.
- `meleeDamage(min, max, attackStrength, strength)`: strength
  of swing clamped to 0..1, base damage interpolated
  `min + (max-min) * attackStrength`, scaled by
  `0.5 + Strength * 0.01` (Strength 50 is x1.0, 100 is x1.5).
  `weaponDamage(obj, attackType, ...)` picks chop, slash, or
  thrust (0, 1, 2; anything else is chop), and
  `creatureDamage(crea, attackType, ...)` picks the matching
  `attacks` pair, both feeding the same interpolation.
- `handToHandDamage(skill, attackStrength)`:
  `skill * (0.1 + 0.4 * attackStrength)`, swing clamped 0..1.
- Block chance (OpenMW clamps it): blocker term is
  `(Block + 0.2*Agility + 0.1*Luck) * (1 + attackStrength)`,
  times 1.25 when the blocker stands still, times the blocker
  fatigue term. Attacker term is `(skill + 0.2*Agility +
  0.1*Luck) * fatigueTerm`, with no swing multiplier. Chance
  is that difference truncated to int, clamped to 10..50;
  blocked when the roll is under it. `blockAngleOk(angle)`
  accepts -90..30 degrees, OpenMW's block arc, with the angle
  normalized to -180..180 by the caller.
- `armorRating(wornBySlot)`: weighted sum over the worn map
  (slot to `EsmObject`): cuirass x0.3, shield, helmet,
  greaves, boots, and each pauldron x0.1, each gauntlet (and
  bracer, which `EquipRules` slots as gauntlets) x0.05. Empty
  slots add nothing. `reduceByArmor(damage, rating)` keeps
  `damage * max(damage/(damage+rating), 0.25)`, floored at 1
  when the incoming damage is over 0. Non-positive damage
  stays 0.
- Fatigue costs: attack costs 2.0 plus weapon weight times
  swing times 0.25 with a weapon; blocking costs the defender
  4.0 plus the attacker's weapon weight times swing times
  1.0. The encumbrance terms of both formulas carry vanilla
  multipliers of 0 and there is no encumbrance store, so they
  are omitted, not approximated.
- `weaponSkillFor(weaponType)`: ShortBladeOneHand to 22,
  LongBlade types to 5, Blunt and two-handed blunt types to
  4, Spear to 7, Axe types to 6. Marksman, thrown, and ammo
  types (9..13) and unknown types return -1: this slice is
  melee only, and phase 80 treats them as unarmed.
- `meleeReach(hasWeapon, weaponReach)`: `128 * weaponReach`
  with a weapon, else 128 (the hand-to-hand reach multiplier
  is also 1.0). `attackCooldownSeconds(speed)`: `1/speed`,
  with speed at or under 0 treated as 1. `inArc(fwdX, fwdY,
  dx, dy)`: true when the target direction is within 60
  degrees of forward (OpenMW `fCombatAngleXY`), false on any
  zero-length input.

Simplifications, each forced by data this port does not have
yet: weapon and armor condition never scale damage or rating
(no condition store; the parsed health fields wait);
per-piece armor skill scaling and the unarmored empty-slot
term are omitted, so ratings are raw weighted sums; spell
terms (fortify attack, blind, sanctuary, chameleon,
invisibility) are zero, and the unaware flag is the caller's
to set; silver, resist-normal-weapons, werewolf, difficulty
scaling, and the knocked-down x1.5 multiplier are out because
those states and effects do not exist yet; the unarmed damage
routing to fatigue (OpenMW damages health from hands only
against knocked-down or paralyzed victims) is phase 80's to
apply, with the flag-free numbers here.

## Files to touch

- `core/src/main/java/io/github/jvmmw/esm/EsmObject.java`:
  weapon damage, speed, reach, health, flags; armor rating
  and health fields.
- `core/src/main/java/io/github/jvmmw/esm/EsmFile.java`:
  full `WPDT` and `AODT` reads; creature `NPDT` combat fields.
- `core/src/main/java/io/github/jvmmw/esm/EsmCreature.java`:
  level, attributes, combat, attacks.
- `core/src/main/java/io/github/jvmmw/esm/CombatRules.java`:
  new pure rules class.
- Tests: `core/src/test/java/io/github/jvmmw/esm/CombatRulesTest.java`
  (new), parser cases in the existing `esm` parse tests.

## Tests

- Parser: synthetic 32-byte `WPDT` lands every field at its
  offset; a short `WPDT` reads weight, value, type only and
  does not crash. Synthetic 24-byte `AODT` lands health at 12
  and rating at 20. Synthetic 96-byte creature `NPDT` lands
  attributes, combat at 56, attacks at 68, and the pools still
  land at 40/44/48; a 52-byte record reads pools only.
- `fatigueTerm`: full 1.25, empty 0.75, half 1.0, over-full
  clamped to full, zero base gives 1.
- Hit chance: skill 50, Agility 50, Luck 50 at term 1.0
  against the same defender is 50 (roll 49 hits, 50 misses);
  both at full fatigue is 63; unaware drops the defense term
  to zero; empty attacker fatigue against a fresh defender is
  30; a hopeless attacker goes negative and roll 0 still
  misses; a maximal attacker reaches 100+ and roll 99 hits.
- Damage: min 5, max 10 at swing 0 and Strength 50 is 5, at
  swing 1 is 10, at swing 0.5 and Strength 100 is 11.25;
  swing clamps outside 0..1. Hand-to-hand: skill 50 gives 5,
  15, 25 at swings 0, 0.5, 1.
- Block: mirrored 50s at swing 0 give the floor 10 (roll 9
  blocked, 10 not); standing still gives 16; full swing gives
  the cap 50; a fatigued attacker at term 0.75 gives 16.
  Angles: -90 and 30 pass, -91 and 31 fail.
- Armor: damage 10 against rating 0 stays 10, against 30 is
  2.5, against 90 is still 2.5 (the 25% floor), damage 2
  against 1000 floors at 1, damage 0 stays 0. Weighted sum:
  cuirass 40, helmet 10, boots 10, one pauldron 20, one
  gauntlet 10, shield 30 sums to 19.5; an empty map is 0.
- `resolve`: a miss charges fatigue and deals nothing; a hit
  with no shield deals the raw damage; a hit into a shield
  inside the arc with a passing block roll deals 0 and charges
  block fatigue; the same hit outside the arc connects; a
  critical hit quadruples before armor; armor floors a
  finishing hit at 1.
- `weaponSkillFor` for every weapon type 0..13 plus unknown;
  reach, cooldown, and both fatigue costs at weapon and
  unarmed values; `inArc` straight, at 60 degrees, past 60,
  behind, and zero-length.

## Out of scope

Spell and magical damage, enchantments, ranged and thrown
weapons, hand-to-hand fatigue routing and knockdown,
condition damage to weapons and armor on hit or block, armor
skill scaling, autocalc stat derivation, GMST record parsing,
skill gains from fighting, and all input or animation timing
(phase 80).

## Checklist

- [x] `WPDT`, `AODT`, and creature `NPDT` fields parsed, tested.
- [x] `CombatRules` formulas, clamps, and `resolve` tested.
- [x] `:core:test` passes; docs updated.
- [ ] Committed and pushed after the user confirms in-game
  (phase 80 together).
