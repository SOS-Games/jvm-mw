# Phase 83: magic data and rules

Status: DONE (implemented and tested). Follows [phase 82](phase82-ranged-combat.md),
which supplies the pooled projectile flight a spell bolt reuses in
[phase 84](phase84-casting.md), and [phase 79](phase79-combat-rules.md),
whose pure-formula style (`CombatRules`, caller-supplied rolls) this
phase extends. The topic sketch is [combat-magic.md](../combat-magic.md);
slice 1 there (effect, spell, and enchantment data plus a dump
command, no casting) is this phase. This phase is pure data and
rules only: parsing, formulas, instance storage, and unit tests.
Nothing casts, ticks pools in the live game, or touches input,
animation, or the mannequin.

## Goal

The ESM reader loads the magic tables the game ships: `MGEF`
effect rows, `SPEL` spells, and `ENCH` enchantments, plus each
NPC and creature's known-spell list and each weapon and garment's
enchantment reference. A new pure `MagicRules` class carries the
numbers: effect and spell costs, cast chance, magnitude rolls,
resistance rolls, tick amounts, and bolt speed, every roll
caller-supplied as in `CombatRules`. One effect-instance type
stores a live effect on an actor (kind, rolled magnitude, time
left, source) with refresh-not-stack semantics and a pure tick
that moves `ActorVitals` pools. A headless `spell` dump lists one
spell's lines so phase 84 can resolve real starter spell ids.
Every formula is unit tested at its edges with the numbers below.

## Current state

Verified in this repo before writing:

- No magic record is parsed. `EsmFile.load` dispatches
  placeable objects, `DIAL`/`INFO`, `GLOB`, `SKIL`, `CLAS`, and
  `LEVC`/`LEVI`, and skips everything else (`EsmFile.java:78-104`).
  `loadInterior` (:106-151) and `loadExterior` (:185+) repeat the
  dispatch with their cell loaders in between. There is no
  `SPEL`, `MGEF`, or `ENCH` branch, map, or reader class anywhere.
- The map pattern to mirror is `LEVC`/`LEVI`: `LinkedHashMap`
  fields on `EsmFile` (:38-39), defaults of `Map.of()` on
  `LoadedCell` (:1801-1802), overwritten from the file maps in
  both copy blocks (:163-174 interior, :247-250 exterior), and a
  plain-field record class (`EsmLevc`) filled by a subrecord
  switch that ends with a lowercase-key `put`
  (`readLevc` :888-950).
- One effect line already parses: the `ALCH` `ENAM` case reads
  the 24 byte shape (effect id i16, skill i8, attribute i8, then
  range, area, duration, magnitude min and max as i32) into
  `EsmEffect` (:689-707; `EsmEffect.java:8-28` holds the eight
  ints). `SPEL` and `ENCH` lines use the identical shape, so the
  reader extracts one helper and both record types reuse it.
  The same `ENAM` case drops the string form today: on `WEAP`,
  `ARMO`, `CLOT`, and `BOOK` records `ENAM` holds the enchantment
  id as a string, and only the `ALCH` gate reads the subrecord
  at all. The numeric enchantment points beside it are also
  skipped (weapon `WPDT` at :638-640, armor `AODT` at :606-608);
  those are creation costs only and stay skipped.
- `EsmNpc` and `EsmCreature` carry attributes, skills, pools,
  and inventory, but no spell list (`EsmNpc.java:28-65`,
  `EsmCreature.java:26-43`). The repeated `NPCS` subrecord that
  lists known spells on both record types is dropped today.
- Pools exist with no modifiers: `ActorVitals` holds current and
  base health, magicka, and fatigue, with `damage` clamped at 0,
  a full `restore`, and `dead` (`ActorVitals.java:23-82`). There
  is no fortify bonus, no maximum above base, and no per-actor
  effect list. Regeneration exists only as caller-side +1/s
  under `DebugVars.balancedCombat`: the player in
  `JvmMwApp.tickCombatTimers` (:1775-1777) and actors in
  `NpcMannequin.update` (:774-777). This phase does not change
  either call site.
- Skills and attributes are stored-order arrays in
  `PlayerStats`: Destruction 10, Alteration 11, Illusion 12,
  Conjuration 13, Mysticism 14, Restoration 15
  (`PlayerStats.java:23-30`), Willpower attribute 2, Luck 7.
  No named school constants exist yet.
- `CombatRules` supplies the working pieces this phase reuses:
  `fatigueTerm(current, base)` = 1.25 - 0.5 * (1 - clamped
  ratio), 1.0 when base is at or under 0 (:161-167), and the
  caller-supplied-roll convention throughout. GMST records are
  parsed nowhere; phases 79 and 81 set the precedent of vanilla
  defaults as named constants, and this phase follows it.

## Design

### Records and maps

Three plain-field record classes in `io.github.jvmmw.esm`,
mirroring `EsmLevc`:

- `EsmMagicEffect`: `index` (the `INDX` i32), `id` (the `NAME`
  string), `school` (MEDT i32, 0 Alteration, 1 Conjuration,
  2 Destruction, 3 Illusion, 4 Mysticism, 5 Restoration),
  `baseCost` (float), `flags` (i32), `speed` (float, projectile
  speed). `MEDT` is 36 bytes: school, base cost, flags, three
  color i32, size X float, speed float, size cap float; the
  color and size fields are skipped. All other subrecords
  (`ITEX` through `DESC`) are skipped; nothing renders or plays
  sounds this phase.
- `EsmSpell`: `id`, `name` (`FNAM`), `type` and `storedCost`
  and `flags` from the 12-byte `SPDT` (i32 each), and
  `effects`, a `List<EsmEffect>` in file order. Spell type 0 is
  a normal spell; flags bit 1 is autocalc, bit 4 is always.
- `EsmEnchantment`: `id`, `type`, `cost`, `charge`, `flags`
  from the 16-byte `ENDT` (i32 each), and `effects` like the
  spell. Type 1 means when strikes; flags bit 1 is autocalc.

`EsmFile` gains `Map<String, EsmSpell> spells`,
`Map<String, EsmEnchantment> enchants`,
`Map<String, EsmMagicEffect> magicEffects` (id lowercase), and
`EsmMagicEffect[] magicEffectsByIndex` of length 143 (the
effect count; out-of-range indexes are dropped). `LoadedCell`
mirrors all four with `Map.of()` and a fresh empty array as
defaults, overwritten in the interior (:163-174) and exterior
(:247-250) copy blocks. Each of the three loaders (`load`,
`loadInterior`, `loadExterior`) gains `SPEL`, `ENCH`, and
`MGEF` branches beside `LEVC`/`LEVI`, so the dump command and
both cell loads see the same tables. Readers follow the
`readLevc` shape: sub switch, header-plus-typed-reads plus
`skipRestOfSub`, lowercase-key `put` only for a non-empty id.

Legacy flags: Morrowind-format `MEDT` flags carry only the
modifiable bits, so the reader masks what it read with
`0xE00` (allow spellmaking 0x200, allow enchanting 0x400,
negative light 0x800) and ORs in a hardcoded per-index table
copied verbatim from OpenMW `loadmgef.cpp:14-25` (143 entries,
held in `MagicRules.HARDCODED_FLAGS`). This port loads legacy
ESM only, so the mask applies unconditionally; a modern-format
check would need format-version plumbing that does not exist.

`EsmNpc` and `EsmCreature` each gain `List<String> spells`
(lowercase ids, file order), filled by a new `NPCS` case in
`readNpc` and `readCreature` reading one `getHString` per
subrecord. `EsmObject` gains `String enchantId` (empty
default): the `readObject` `ENAM` case learns the string form
for `WEAP`, `ARMO`, `CLOT`, and `BOOK` beside the existing
`ALCH` numeric form. The `WPDT` and `AODT` numeric enchantment
points stay skipped, exactly as today.

### MagicRules: costs

`MagicRules` is a pure static class in `io.github.jvmmw.esm`,
the `CombatRules` shape. One named tuning constant:
`EFFECT_COST_MULT = 0.5`, the shipped `fEffectCostMult` GMST
value (confirmed against Morrowind.esm at phase 84; the 1.0
assumed while speccing was wrong). Modded GMST values are
ignored, as in phase 79.

- `effectCost(line, mgef)`: null mgef returns 0. Magnitude
  pair is 1 and 1 under the no-magnitude flag (0x8), else the
  line values clamped to at least 1. Duration is 1 under the
  no-duration flag (0x4), else the line duration clamped to at
  least 1 unless the applied-once flag (0x1000) is set. Cost is
  `0.5 * (min + max) * 0.1 * baseCost * duration +
  0.05 * max(0, area) * baseCost`, times `EFFECT_COST_MULT`.
  This is the game-spell method OpenMW uses for shipped spells
  and enchantments; the player-spellmaking variant (duration
  offset 1) does not exist here because neither does spell
  making.
- `spellCost(spell, mgefsByIndex)`: without the autocalc flag,
  the stored `SPDT` cost verbatim. With it, the rounded sum
  over lines of `effectCost`, each target-range (2) line
  multiplied by 1.5 before adding. `enchantCost` is the same
  sum over an enchantment's lines with its `ENDT` cost as the
  non-autocalc fallback. Rounding is `Math.round` on the float
  sum, as OpenMW casts it.

### MagicRules: cast chance

Inputs mirror OpenMW `spellutil` (verified against
`openmw/apps/openmw/mwmechanics/spellutil.cpp`): school skills
as an `int[6]` in MEDT school order, with
`SCHOOL_SKILL = {11, 13, 10, 12, 14, 15}` mapping school index
to the `PlayerStats` skill index, plus a ready array builder
for the player and a per-school lookup for NPCs in phase 84.

- Per effect, `x = duration * 0.1 * baseCost * 0.5 * (min +
  max) + area * 0.05 * baseCost`, duration clamped to at least
  1 unless applied-once, the whole term times 1.5 for target
  range and times `EFFECT_COST_MULT`. The effective school is
  the effect's school minimizing `2 * schoolSkill - x` (first
  effect wins a tie, strict less-than). `baseCastChance`
  returns `2 * effectiveSkill - spellCost + 0.2 * willpower +
  0.1 * luck`. The total spell cost enters, not `x`; that
  mismatch is in the shipped game and stays.
- `castChance(spell, mgefs, schoolSkills, willpower, luck,
  fatigueTerm, soundMagnitude, silenceMagnitude, magicka)`:
  type other than 0 returns 100; silence magnitude over 0
  returns 0; magicka under the spell cost returns 0 (callers
  in phase 84 check affordability before paying, so this arm
  is the rating path); the always flag returns 100; otherwise
  `clamp((baseChance - soundMagnitude) * fatigueTerm, 0,
  100)`. `fatigueTerm` arrives precomputed through
  `CombatRules.fatigueTerm`, so this port's settled fatigue
  curve drives it. A companion `uncappedCastChance` returns
  the same value before the 0..100 clamp (still after type,
  silence, magicka, and always arms), for the resistance roll.
  Success at cast time is the caller's roll: a roll from 0 to
  99 under the chance succeeds. `effectiveSchoolIndex`
  exposes the minimizing school.

### MagicRules: resistance, magnitude, tick amount, bolt speed

Resistance mirrors OpenMW `spellresistance.cpp`
(`getEffectResistance`, read at the pin). Two lookup tables
indexed by effect id, -1 for none, covering the kinds phase 84
applies: resist (FireDamage 14 to ResistFire 90, FrostDamage
16 to 91, ShockDamage 15 to 92, Poison 27 to 97,
DamageHealth 23, DamageMagicka 24, and DamageFatigue 25 to
ResistMagicka 93) and weakness (14 to WeaknessToFire 28, 16 to
29, 15 to 30, 27 to WeaknessToPoison 35, 23/24/25 to
WeaknessToMagicka 31). Elemental damage also adds the matching
shield kind (FireShield 4, LightningShield 5, FrostShield 6)
into the attribute sum. `resistanceAttr(list, effectId)` sums
live instance magnitudes: resist minus weakness, plus shield
for the three elemental kinds.

`resistancePercent(effectId, resistAttr, noMagnitude,
targetWillpower, targetLuck, targetFatigueTerm,
casterUncappedChance, rollClosed)` returns 0 when the kind has
no resist entry. Otherwise `x = (willpower + 0.1 * luck) *
fatigueTerm`, scaled by `50 / casterUncappedChance` when that
chance is over 0. The caller's closed roll runs 0..100: under
no-magnitude the roll first drops by `resistAttr`; `x` at or
under the roll zeroes; else x becomes 100 (no-magnitude) or
`roll / min(x, 100)`. The result is `min(x + resistAttr, 100)`,
and the applied multiplier is `1 - percent / 100`. Willpower,
luck, and fatigue here are the target's; the uncapped chance
is the caster's. Constants are named once:
`RESIST_BASE_CHANCE = 50.0`.

- `magnitudeFor(line, mgef, rollInSpan)`: 1 under
  no-magnitude. Else the line minimum plus the roll clamped
  into `0..max(0, max - min)`. The caller rolls the span.
- `tickAmount(rolled, dt, timeLeft, appliedOnce)`: the full
  rolled value for an applied-once effect; otherwise
  `rolled * min(dt, timeLeft)`, floored at 0. Continuous kinds
  therefore land about `rolled * duration` over their life.
  One stated deviation from OpenMW: magnitude rolls once per
  application here, where OpenMW re-rolls every frame. The
  per-application roll is what the tests pin, and phase 84
  needs no second random source per frame.
- `averageMgefSpeed(lines, mgefs)`: mean of the `speed` field
  over lines with a known mgef, 1.0 when none resolve.
  `boltSpeed(gmstMaxSpeed, averageSpeed)` multiplies them.
  The GMST value arrives as an argument, as `drawStrength`
  takes its times in phase 81; phase 84 passes its named
  constant.

### Effect instances (storage and pure tick)

`io.github.jvmmw.actor.EffectInstance` is one live effect:
`effectId`, `skill`, `attribute`, `magnMin`, `magnMax`,
`lastRolled` (float, after the resistance multiplier),
`flags` (mgef snapshot), `harmful` (flag 0x10 cached),
`sourceId` (lowercase spell or enchantment id, empty for
none), `durationTotal`, `timeLeft`, and `appliedOnceDone`.
`EffectInstances` holds the list operations; every actor owns
one `List<EffectInstance>` (player list and per-actor lists
are wired in phase 84, since this phase touches no live loop).

- `applyLines(list, lines, mgefs, sourceId, caster, target,
  magnitudeRolls, resistRolls)`: per line, skip a null mgef.
  Duration total is 1 under no-duration, else the line
  duration. Roll the magnitude, then scale by the resistance
  multiplier unless the target is the caster or the kind has
  no resist entry; a multiplier of 0 creates nothing. Refresh
  rule: an entry with the same effect id, skill, attribute,
  and source id is overwritten in place (new bounds, rolled
  value, full duration, cleared applied-once mark) and never
  duplicated. A different source coexists, so two casters'
  burns sum. `caster` and `target` are small nested snapshots
  on `MagicRules` (willpower, luck, fatigue term, uncapped
  chance; target adds an is-caster flag).
  `magnitudeRolls` and `resistRolls` run parallel to `lines`,
  the slice `CombatRules` takes for its rolls.
- `tick(list, vitals, dt, harmfulOn)`: the whole application
  rule, pure over `ActorVitals`. First recompute fortify
  bonuses from live aggregates (below) and clamp pools. Then
  per instance, amount `tickAmount(lastRolled, dt, timeLeft,
  appliedOnce && !appliedOnceDone)`; an applied-once instance
  sets its done mark after applying. Damage kinds (14, 15,
  16, 23, 27 to health; 24 to magicka; 25 to fatigue) subtract
  through `vitals.damage` for health and clamped subtraction
  for the other pools, and apply nothing when `harmfulOn` is
  false. Restore kinds (75, 76, 77) add, clamped to the
  fortified maximum. Fortify kinds (80, 81, 82) move no pool
  directly; resist, weakness, shield, silence (46), and sound
  (48) kinds are passive aggregates with no tick application.
  Every other kind ticks time only. Finally advance:
  `timeLeft` drops by `dt` (floor 0) and expired entries are
  removed in place, then bonuses recompute and pools clamp
  again. A `dt` of 0 applies applied-once kinds in full and
  continuous kinds not at all, which is the forced first
  application phase 84 uses on delivery. Ticking allocates
  nothing: no streams, no new lists, iterator removal only.
- `aggregate(list, effectId, skill, attribute)`: sum of
  `lastRolled` over matching entries. Phase 84 reads silence
  and sound through it for cast chance, and resistance
  through it per kind above.
- `canRecast(list, spell, mgefs)`: false only when the spell
  has at least one line, every line's mgef carries the
  non-recastable flag (0x4000), and an instance with the
  spell's id is already live. Phase 84 checks it before
  paying magicka on a self cast; the refusal message is
  phase 84's.

Actor storage falls out of the same design: `ActorVitals`
gains `bonusHealth`, `bonusMagicka`, and `bonusFatigue`
floats (default 0), `maxHealth()` and siblings returning base
plus bonus, and `clampPools()` pulling each current value
down to its maximum. `restore()` fills to the fortified
maximum; phase 84 clears bonuses and instances before its
death respawn calls it, so the ordering is stated there, not
assumed here. Fortify expiry therefore only lowers the cap
and clamps current, a stated simplification of OpenMW's
modifier subtraction: the bonus is the live aggregate, never
a stored delta. Attribute and skill fortify, drain, and
absorb kinds get no store this phase (see Out of scope).

### Debug dump

`DebugCli` gains `spell <id>` beside `levc` in its switch
(`DebugCli.java:64-83`), loading Morrowind.esm through the
same path as `levc`. Formatting sits in a package-visible
static `spellDump(EsmFile, id)` returning text, so the test
pins it headless: a header line `spell <id> name=".." type=..
cost=<stored> flags=.. autocalc=<0|1> computed=<spellCost|- >`,
then one line per effect: index, effect id with mgef name,
school name, base cost, range name (self, touch, target),
area, duration, and magnitude low-high. An unknown id prints
one `spell not found` line; an unknown effect index prints
the number with a `?` name. Phase 84 runs this dump to resolve
its starter spell ids from real records.

## Files to touch

- `core/src/main/java/io/github/jvmmw/esm/EsmMagicEffect.java`
  (new), `EsmSpell.java` (new), `EsmEnchantment.java` (new):
  plain-field record classes.
- `core/src/main/java/io/github/jvmmw/esm/MagicRules.java`
  (new): school map, flags table, costs, cast chance,
  resistance, magnitude, tick amount, bolt speed, caster and
  target snapshots.
- `core/src/main/java/io/github/jvmmw/actor/EffectInstance.java`
  (new), `EffectInstances.java` (new): instance fields,
  apply-with-refresh, pure tick, aggregates, recast check.
- `core/src/main/java/io/github/jvmmw/esm/EsmFile.java`:
  four map fields, three dispatch sites, two copy blocks,
  `readMagicEffect`, `readSpell`, `readEnchantment`, a shared
  effect-line reader reused by the `ALCH` case, `NPCS` cases in
  `readNpc` and `readCreature`, string `ENAM` in `readObject`.
- `core/src/main/java/io/github/jvmmw/esm/EsmObject.java`:
  `enchantId` only.
- `core/src/main/java/io/github/jvmmw/esm/EsmNpc.java`,
  `EsmCreature.java`: `spells` lists only.
- `core/src/main/java/io/github/jvmmw/actor/ActorVitals.java`:
  bonus fields, fortified maxima, `clampPools`, `restore` to
  the maximum. No call-site changes.
- `core/src/main/java/io/github/jvmmw/debug/DebugCli.java`:
  `spell` command and `spellDump`.
- Tests: `esm/MagicParseTest.java` (new, `ItemParseTest`
  harness shape), `esm/MagicRulesTest.java` (new),
  `actor/EffectInstancesTest.java` (new).
- Untouched, verified above: `UseRules` (potions keep their
  instant path; phase 84 scope), `CombatRules` (formulas are
  reused, not edited), `PlayerStats`.

## Tests

Parse (`MagicParseTest`, synthetic records through
`EsmFile.load`):

- `MGEF` with `INDX` 14 and a 36-byte `MEDT` (school 2, base
  3.0, stored flags 0xFFFF, speed 1.5) lands at
  `magicEffectsByIndex[14]` with school 2, base 3.0, speed
  1.5, and flags `(0xFFFF & 0xE00) | 0x1F0` = 0xFF0 (the
  hardcoded entry for index 14). Index 0 gives table value
  0x11C8; an out-of-range index (200) puts nothing.
- `SPEL` `test spell` with `SPDT` (type 0, cost 99, flags 1)
  and two `ENAM` lines (14, skill -1, attribute -1, range 2,
  area 0, duration 10, magn 5-15; and 75, range 0, duration
  5, magn 10-20) lands in `spells` keyed lowercase, with name,
  stored cost, and both lines field-exact.
- `ENCH` with `ENDT` (type 1, cost 20, charge 100, flags 1)
  and one `ENAM` line lands likewise.
- A synthetic `NPC_` record with `NPCS` subs `Fire Bite` and
  `Heal` fills `spells` with both ids lowercase, in order.
- A synthetic `WEAP` record with string `ENAM` `fire ench`
  lands `enchantId` `fire ench`; an `ALCH` record with a
  numeric `ENAM` still lands an effect line and an empty
  `enchantId`.
- `spellDump` on the synthetic file prints the header with
  `computed=41` for the two-line spell above (see costs) and
  both effect rows; an unknown id prints the not-found line.

Costs (`MagicRulesTest`, factory mgefs):

- `effectCost`: base 3.0, magn 5-15, duration 10, area 0
  gives 15; area 10 gives 15.75. No-magnitude gives 1.5.
  No-duration with stored duration 99 gives 1.5. Magn 0-0
  clamps to 1-1 and gives 1.5 at duration 10. Applied-once with
  duration 0 and area 0 gives 0. Null mgef gives 0.
- `spellCost`: the two-line spell above (fire effect 15 at
  target range, so 22.5 after the 1.5 multiplier; restore base
  5.0, magn 10-20, duration 5, self, so 18.75) computes 41
  with autocalc set, and returns the stored 99 with autocalc
  clear. `enchantCost` mirrors on the same lines.

Cast chance (same factories; Destruction skill 50 unless
stated, Willpower 40, Luck 40, fatigue term 1.0):

- One self Destruction line (base 3.0, magn 5-15, duration
  10): cost 15, effective school Destruction (2), chance 97.
  Roll 96 succeeds, roll 97 fails. Fatigue term 0.5 gives 48.5.
  Sound magnitude 10 gives 87. Silence magnitude 1 gives 0.
  Magicka 14 gives 0; magicka 15 gives 97.
- Two lines (the Destruction line plus a Restoration line,
  base 1.0, magn 1-1, duration 1, Restoration skill 10):
  effective school index 5 (Restoration), cost 15, chance 17.
- Always flag gives 100 at skill 0. Spell type 1 gives 100.
- `SCHOOL_SKILL` reads {11, 13, 10, 12, 14, 15}.

Resistance (effect 14 unless stated; target Willpower 40,
Luck 40, fatigue term 1.0):

- Uncapped chance 100 (x = 44 * 0.5 = 22), attribute 0, roll
  10 gives 10/22 (delta 1e-9). Roll 22 gives 0. Attribute 30
  at roll 10 gives 10/22 + 30. Attribute 30 at roll 22 gives
  30 (the zeroed roll still adds the attribute). Attribute
  -20 at roll 10 gives 10/22 - 20.
- Uncapped chance 50 gives x 44, so roll 10 gives 10/44.
  Uncapped chance 0 skips the scale, also 10/44.
- No-magnitude at attribute 30, roll 50 gives 100 (roll drops
  to 20 first, then the full-resist arm caps at 100).
- `resistanceAttr` on a list holding ResistFire rolled 50
  and WeaknessToFire rolled 20 reads 30 for effect 14, and 50
  with FireShield rolled 20 also live reads 50. Effect 75
  (no resist entry) percent is 0 at any roll.

Magnitude, tick amount, bolt speed:

- `magnitudeFor`: magn 5-15 with span roll 7 gives 12; roll
  99 clamps to 15; no-magnitude gives 1.
- `tickAmount`: rolled 10 at dt 0.25 with time left 5 gives
  2.5; dt 2 with time left 0.5 gives 5; applied-once at dt
  0.25 gives 10; dt 0 continuous gives 0.
- `averageMgefSpeed` over speeds 1.0 and 2.0 gives 1.5; over
  no known mgef gives 1.0. `boltSpeed(2000, 1.5)` gives 3000.

Instances and tick (`EffectInstancesTest`, person vitals
100/100/150 unless stated; caster equals target, so no
resist roll):

- Continuous damage: FireDamage magn 5-5, duration 10,
  source `test spell`. One tick of 1.0 gives health 95; nine
  more ticks give health 50 and an empty list. An eleventh
  tick changes nothing.
- Applied-once: a DamageHealth line under an applied-once
  mgef, magn 7-7, duration 0. Tick at dt 0 removes 7 health
  and empties the list; a second tick removes nothing more.
- Restore: health set to 50, RestoreHealth magn 10-10,
  duration 5. Tick 1.0 gives 60; tick 4.0 more gives 100
  (clamped) and an empty list.
- Fortify: FortifyHealth magn 20-20, duration 10. After a
  tick, bonus 20 and maximum 120 with current still 100.
  Direct-set health 120, tick 10 to expire: bonus 0, maximum
  100, current clamped to 100.
- Gate: damage instance with `harmfulOn` false over its full
  duration leaves health 100 and still expires. Restore
  under the same gate still heals 50 to 60.
- Refresh, not stack: damage magn 2-2 duration 30 source A;
  tick 5.0 (health 90, time left 25). Reapply source A at
  magn 8-8: one entry, time left 30. Tick 1.0 gives health
  82. Apply source B magn 3-3: two entries; `aggregate`
  reads 11; tick 1.0 removes 11 more (health 71).
- Resist at creation: live ResistFire rolled 50 on the
  target, caster uncapped 100, source other than target.
  Fire magn 10-10 with resist roll 11 (percent 100 with the
  attribute) creates no entry. With resist roll 22 the
  percent is 50 (attribute floor), so the entry's rolled
  value is 5.
- Recast: a spell whose only line's mgef carries 0x4000,
  already live under its id, reads `canRecast` false.
  Adding a second line without the flag reads true. An
  inactive id reads true.
- `:core:test` passes.

## Out of scope

Casting, input, and animation; delivery by range kind and
bolt flight (phase 84); calling `tick` from any live loop
(phase 84 wires the player and actor paths); area-of-effect
explosions; reflect and spell absorption; drain, absorb, and
attribute or skill kinds (damage, restore, and fortify to
attributes and skills) — parsed and costed, never applied;
summoning, bound weapons, and the other utility kinds beyond
the passive silence and sound aggregates; potion and
ingredient rework (`UseRules` untouched); GMST record parsing
(the two named constants stand in, as in phases 79 and 81);
spellmaking cost variants; charge and item-condition stores.

## Checklist

- [x] `MGEF`, `SPEL`, and `ENCH` parse into all three loaders
  and both copy blocks; legacy flags pinned by test.
- [x] `NPCS` known spells and weapon `enchantId` parse.
- [x] `MagicRules` costs, chance, resistance, magnitude,
  tick amount, and bolt speed tested at the numbers above.
- [x] Instance refresh, aggregates, recast check, and the
  pure tick tested, including the harmful gate and fortify
  clamp; ticking allocates nothing.
- [x] `spell` dump prints a real spell's lines headless.
- [x] `:core:test` passes; docs updated.




