# Parity ledger: apps/openmw/mwmechanics/spelleffects.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: applyActorMagicEffect is one 500-line switch. Its kinds are
grouped below by family; each family row names the Java behavior for every
kind in it.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| roll | 47-55 | MagicRules.magnitudeFor | PORTED |
| adjustDynamicStatData / adjustDynamicStat | 57-86 | ActorVitals pool writes in EffectInstances.applyKind | PORTED |
| modDynamicStat | 88-99 | EffectInstances.recomputeBonuses | DIFFERS: OpenMW moves both base and current for fortify effects; Java recomputes a bonus pool and restores it on expiry, which differs when the pool is drained mid-effect |
| damageAttribute / restoreAttribute / fortifyAttribute helpers | 87-114; stat.cpp:119-189 (AttributeValue) | actor/AttributeValue.java, actor/ActorStats.java, EffectInstances.applyKind | PORTED: pools and conversion match stat.cpp, and the Flag_AffectsBaseValues branch now ports for equipment and spell-store fortifies (base edits with base reversal on expiry, covered in EffectInstancesTest). Drain kinds correctly skip the base branch |
| damageSkill / restoreSkill / fortifySkill helpers | 116-137; stat.cpp:190-215 (SkillValue) | actor/SkillValue.java, actor/ActorStats.java, EffectInstances.applyKind | PORTED: same base-branch port as attributes. Creatures skip skill kinds (isNpc guard), matching OpenMW |
| absorbSpell | 291-330 | NpcMannequin.applyFiltered (absorb branch) | DIFFERS: the absorbed-magnitude cap and magicka restore are wired for player strikes; where the caster is an NPC bolt the restore is skipped because Java does not carry the caster actor to the hit site |
| applyProtections | 332-380 | NpcMannequin.applyFiltered (reflect and absorb branches) | DIFFERS: per-effect rolls ported this pass; reflect only fires where Java knows the caster effect list (player strikes), never against NPC casters |
| onMagicEffectRemoved | 382-410 | EffectInstances.tick expiry (cleanup runs before removal) | PORTED |
| applyMagicEffect (pool damage and restore kinds: fire, frost, shock, sun, poison, health, magicka, fatigue) | 1230-1420 (switch) | EffectInstances.applyKind | PORTED: kinds and continuous scaling match, and Sun Damage applies scaled by exterior daylight (spelleffects.cpp:750-766; vampire slice: risen percentage and visibility read the live weather cycle) |
| applyActorMagicEffect (attribute and skill kinds) | 713-740, 819-859, 898-920; removal 1145-1197 | EffectInstances.applyKind and tick expiry reversal; readers in PlayerStats, NpcMannequin.snapshot | DIFFERS: Damage caps at the modified value, Drain and Absorb do not cap, Fortify writes the modifier pool (or base for equipment and spell-store sources), Restore drains the damage pool, and expiry reverses Drain, Fortify, and Absorb once, but Absorb Attribute and Skill do not raise the caster, because a live instance carries no caster stats reference; the health, magicka, and fatigue absorb kinds share that gap (tracker row "Absorb lifesteal"). Barter seller stats still read record values, so a drained merchant keeps vanilla prices. Audit counts rows with verified DIFFERS caveats as DIFFERS |
| applyActorMagicEffect (cure, dispel, teleport, AI, summon, bound, lock, disintegrate, absorb-lifesteal, and miscellaneous kinds) | switch body | EffectInstances.purgeForCure (cure and dispel kinds) | MISSING: Cure Common/Blight/Corprus/Poison/Paralyzation, Remove Curse, and Dispel now purge (spelleffects.cpp:439-469, covered in EffectInstancesTest). Mark/Recall/Interventions, Charm/Command/Calm/Frenzy/Demoralize/Turn Undead, summons and bound items, Lock/Open, Disintegrate, absorb-lifesteal, and the remaining utility kinds still do nothing in Java |

Counts for this file (11 rows): PORTED 6, DIFFERS 4, SKIPPED 0, MISSING 1.

Audit note: rows led PORTED but carrying verified DIFFERS caveats (damage
and fortify attribute helpers, skill helpers, attribute/skill applyActor
kinds) count as DIFFERS in this semantic recount.
