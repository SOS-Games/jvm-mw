# Parity ledger: apps/openmw/mwmechanics/spellcasting.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Magicka payment lives in
World::startSpellCast (worldimp.cpp:2815-2871): magicka is deducted before
the success roll, so failed casts still cost magicka, matching Java.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| CastSpell constructor | 120-126 | NpcMannequin cast sites and JvmMwApp cast flow (caster and target stats hand-built) | PORTED in effect: the same caster/target split drives Java applications |
| explodeSpell | 40-125 | NpcMannequin.splashArea via spellStrike, spellHitPlayer, touchStrike, spellExplodeAt | PORTED: area lines land in full on every other actor within area x 23 tes units of the hit point (spellcasting.cpp:95-97), caster and direct target excluded. Terrain bolt impacts splash too (ProjectilePool world-hit branch). Explosion visuals and sounds stay with the flash system |
| launchMagicBolt | 127-141 | ProjectilePool.spawnBolt; NpcMannequin.fireCast; JvmMwApp player cast | PORTED: speed is the OpenMW formula (GMST target-spell max capped against average effect speed, MagicRules.boltSpeed, covered in MagicRulesTest). Player bolts leave along the camera look direction; NPC bolts aim at the target with lead. The head-bone origin is approximated by the chest point |
| inflict | 143-259 | NpcMannequin.applyFiltered via applyPlayerSpell, spellStrike, spellHitPlayer, touchStrike | PORTED: range filtering, dead-target skip, hostile reaction, Temporary flags on delivered groups, and Stackable for potions and ingredients (spellcasting.cpp:375,450; threaded through applyPlayerSpell this pass). Explosion geometry lives in the explodeSpell row |
| cast (spell id) | 261-274 | JvmMwApp cast flow and NpcMannequin cast attempts | DIFFERS: same remaining gap as cast (spell): no god-mode arm |
| cast (item) | 276-383 | NpcMannequin.fireEnchantCast (NPC WhenUsed), applyWeaponEnchantLines and applyWeaponEnchantByPlayer (WhenStrikes), MagicRules.spendEnchantmentCharge | DIFFERS: the charge window (lazy fill, gate, spend, projectile bypass), CastOnce consumption for NPCs, timed recharge, and the Enchant trains now run over pooled per-record instances; the player still has no WhenUsed item activation surface (scrolls included), so player item casts, their CastOnce consumption, and the player Enchant_UseMagicItem train (338-342) do not exist yet; the train lands with that surface. NPC item casts no longer roll a cast chance, matching the window |
| cast (potion) | 385-390 | JvmMwApp.useFromInventory via CellSceneBuilder.applyPlayerSpell | PORTED: all ranges apply to the drinker as real effects (this pass replaced the old instant fixed restore) |
| cast (spell) | 385-443 | JvmMwApp castSelectedSpell (player) and NpcMannequin.fireCast (NPCs) | DIFFERS: magicka paid before the roll, school skill use on success, and 24-hour power stamps all match (stamps landed with the spells pass). Java has no god-mode arm, so the free-cast path OpenMW takes in god mode is missing |
| cast (ingredient) | 445-465 | JvmMwApp.useFromInventory via MagicRules.rollIngredientEffect | PORTED: the duration and magnitude formulas are now literal from spellutil.cpp:185-247 (see the spellutil ledger); the roll gate and Alchemy use on eating match |

Counts for this file (9 rows): PORTED 6, DIFFERS 3, SKIPPED 0, MISSING 0.
