# Parity ledger: apps/openmw/mwmechanics/spellcasting.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Magicka payment lives in
World::startSpellCast (worldimp.cpp:2815-2871): magicka is deducted before
the success roll, so failed casts still cost magicka, matching Java.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| CastSpell constructor | 120-126 | NpcMannequin cast sites and JvmMwApp cast flow (caster and target stats hand-built) | PORTED in effect: the same caster/target split drives Java applications |
| explodeSpell | 128-218 | None | MISSING: Java has no area explosion pass; area lines on target spells never splash |
| launchMagicBolt | 220-235 | ProjectilePool bolts (fireCast and player bolts) | DIFFERS: bolts fly, but the no-direction fallback uses caster facing instead of OpenMW's head-tracked direction, and bolt speed comes from the Java projectile table |
| inflict | 237-310 | NpcMannequin.applyFiltered via applyPlayerSpell, spellStrike, spellHitPlayer, touchStrike | DIFFERS: range filtering, dead-target skip, and hostile reaction match; the Temporary and Stackable flag distinction does not exist (all Java effects refresh duration), and delivery is direct application instead of explosion geometry |
| cast (spell id) | 312-316 | JvmMwApp cast flow and NpcMannequin cast attempts | DIFFERS: same blocker list as cast (spell) below |
| cast (item) | 318-383 | JvmMwApp useFromInventory (potions, ingredients) and applyWeaponEnchantByPlayer (weapons) | DIFFERS: enchantment charge is never spent or checked, CastOnce items are not consumed, and Enchant_UseMagicItem (WhenUsed activation) has no site; Enchant_CastOnStrike trains Enchant since the skill progression pass |
| cast (potion) | 385-390 | JvmMwApp.useFromInventory via CellSceneBuilder.applyPlayerSpell | PORTED: all ranges apply to the drinker as real effects (this pass replaced the old instant fixed restore) |
| cast (spell) | 392-443 | JvmMwApp cast flow (player) and NpcMannequin.castSpellAttempt (NPCs) | DIFFERS: magicka paid before the roll and the school skill use on success match; powers never run out, and there is no god-mode arm |
| cast (ingredient) | 445-465 | JvmMwApp.useFromInventory via MagicRules.rollIngredientEffect | DIFFERS: wiring matches (roll gate, Alchemy use on eating), but the duration and magnitude formulas differ from spellutil.cpp:195-210. Audit flipped from PORTED |

Counts for this file (9 rows): PORTED 2, DIFFERS 6, SKIPPED 0, MISSING 1.
