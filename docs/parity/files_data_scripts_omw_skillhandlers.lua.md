# Parity ledger: files/data/scripts/omw/skillhandlers.lua (skill progression)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: progression is split in OpenMW between the generic Lua
mechanism (`skillhandlers.lua`, loaded for every actor), the player
default handlers (`files/data-mw/scripts/omw/playerskillhandlers.lua`),
and the C++ state in `mwmechanics/npcstats.cpp` plus `SKIL` record data
in `components/esm3/loadskil`. Java has one `SkillRules` math class, the
state on `PlayerStats`, and the trigger points in `JvmMwApp` and
`NpcMannequin`. Progress is player-only in OpenMW too (npcstats.hpp:27:
"SkillValue.mProgress used by the player only"), so NPCs gain nothing.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| skillUsed (gain compute) | skillhandlers.lua:49-74 | SkillRules.skillGain; PlayerStats.skillUsed | PORTED |
| skillLevelUp (dispatch) | skillhandlers.lua:76-83 | PlayerStats.skillLevelUp | PORTED |
| getSkillProgressRequirement | playerskillhandlers.lua:20-38; npcstats.cpp:170-210 | SkillRules.progressRequirement | DIFFERS: formula matches, but Java has no character class yet, so every skill takes the misc factor and never the specialization factor |
| skillUsedHandler | playerskillhandlers.lua:154-171 | PlayerStats.skillUsed | PORTED (the werewolf early return has no counterpart; Java has no werewolf system) |
| skillLevelUpHandler | playerskillhandlers.lua:70-117 | PlayerStats.skillLevelUp + skillLevelUpFromSource | DIFFERS: base, counters, and progress reset match (usage resets the pool, trainer/book do not; batch-next31); the raise sound and messages are only a log line in Java |
| getSkillLevelUpOptions | playerskillhandlers.lua:40-68 | SkillRules.levelUpProgress, levelUpAttributeIncrease; jail branch in actor/JailFlow.jailSkillDelta | PORTED (the jail branch is implemented app-side since batch-next27; the Lua handler itself remains unported) |
| NpcStats::levelUp | npcstats.cpp:222-244 | PlayerStats.levelUp(vitals, total) | PORTED (batch-next31): called from the level-up screen OK with the GMST total; counters clear and Endurance-base health gain match |
| getLevelupAttributeMultiplier | npcstats.cpp:254-266 | SkillRules.levelUpAttributeMultiplier | PORTED (batch-next31: the app converts raw counts through it when opening the dialog; was passing counts through) |
| get/setLevelProgress, skill-increase counters | npcstats.cpp:212-220, 268-293 | PlayerStats levelProgress and increase arrays | PORTED |
| updateHealth | npcstats.cpp:246-252 | None | MISSING: character creation does not exist in Java yet, so health still comes from the ESM pools |
| SKIL record data (SKDT use values) | loadskil.hpp:82-89; loadskil.cpp:47-81 | EsmSkill.useValue; EsmFile.readSkill | PORTED |
| Weapon_SuccessfulHit trigger | npc.cpp:668-673; combat.cpp:274-275 | JvmMwApp melee swing and ranged shot result | PORTED: player only, no scale, fires on any passed hit roll including blocked ones |
| Block_Success trigger | combat.cpp:172-173 | NpcMannequin pending block hits, drained in JvmMwApp | PORTED |
| Armor_HitByOpponent trigger | combat/local.lua:178-188 | JvmMwApp armor-hit drain; SkillRules.armorSkill | DIFFERS: hits are now counted per landed melee and ranged hit, so several hits in one frame each train; blocked hits and hits fully absorbed to zero damage still do not trigger, where OpenMW trains on any positive pre-armor health damage |
| Spellcast_Success trigger | spellcasting.cpp:429-430 | JvmMwApp cast, after the success roll | PORTED: school skill only, only when the spell increases a skill |
| Enchant triggers (UseMagicItem, CastOnStrike) | spellcasting.cpp:338-352 | CastOnStrike wired at the weapon-enchant hit site in JvmMwApp | DIFFERS: UseMagicItem has no site; Java never activates a WhenUsed enchantment by hand |
| Acrobatics_Jump trigger | physicssystem.cpp:71 | JvmMwApp grounded jump | PORTED |
| Acrobatics_Fall trigger | character.cpp:2262-2273 | JvmMwApp.applyFallDamage | PORTED: survived falls train Acrobatics; falls harder than the skill knock the player down |
| Athletics run/swim triggers | character.cpp:2133-2153 | JvmMwApp second accumulators | PORTED: player only, whole seconds while moving, running requires the run key and not swimming |
| Alchemy triggers (CreatePotion, UseIngredient) | alchemy.cpp:336; actioneat.cpp:14 | UseIngredient wired at the Java ingredient eat site | DIFFERS: CreatePotion has no site; Java has no alchemy crafting UI |
| Mercantile_Success trigger | tradewindow.cpp:99-113 | JvmMwApp offerBarter acceptance | DIFFERS: wired with the haggle percent as scale, but Java offers at list prices, so the scale is 0 until a gold haggle input exists |
| Security, Sneak, Speechcraft, Armorer, Recharge, CreateMagicItem triggers | security.cpp:68,119; actors.cpp:1987; pickpocketitemmodel.cpp:132; dialoguemanagerimp.cpp:547; repair.cpp:73; recharge.cpp:87; enchanting.cpp:87 | None | MISSING: Java has a sneak stance but no sneak-avoid-notice training trigger, and no lockpick or trap UI, no dialogue service actions, and no repair, recharge, or enchanting UI |
| jailTimeServed | playerskillhandlers.lua:119-152 | JvmMwApp.crimeJailTimeServed + actor/JailFlow (batch-next27) | DIFFERS: the app-side core shipped (rest days*24, one random skill loss per day with security/sneak spared, release message); the Lua handler stays unported and the message text approximates the l10n strings |
| NPC skill progression | npcstats.hpp:27 | None | SKIPPED: OpenMW only advances the player; NPC skillUsageSucceeded events have no handlers |

Counts for this file (24 rows): PORTED 13, DIFFERS 8, SKIPPED 1, MISSING 2.

## GMSTs and constants

All values scanned from Morrowind.esm (stored names are lowercased in
the file: `iLevelupTotal`, `iLevelupMajorMult`, and so on).

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fMiscSkillBonus = 1.25 | playerskillhandlers.lua:26; npcstats.cpp:177 | SkillRules.MISC_SKILL_BONUS |
| fMinorSkillBonus = 1 | playerskillhandlers.lua:30; npcstats.cpp:183 | SkillRules.MINOR_SKILL_BONUS |
| fMajorSkillBonus = 0.75 | playerskillhandlers.lua:28; npcstats.cpp:188 | SkillRules.MAJOR_SKILL_BONUS |
| fSpecialSkillBonus = 0.8 | playerskillhandlers.lua:34; npcstats.cpp:202 | SkillRules.SPECIAL_SKILL_BONUS |
| iLevelUpTotal = 10 | playerskillhandlers.lua:111; npcstats.cpp:226 | SkillRules.LEVEL_UP_TOTAL |
| iLevelUpMajorMult = 1 | playerskillhandlers.lua:52 | SkillRules.LEVEL_UP_MAJOR_MULT |
| iLevelUpMajorMultAttribute = 1 | playerskillhandlers.lua:53 | SkillRules.LEVEL_UP_MAJOR_MULT_ATTRIBUTE |
| iLevelUpMinorMult = 1 | playerskillhandlers.lua:49 | SkillRules.LEVEL_UP_MINOR_MULT |
| iLevelUpMinorMultAttribute = 1 | playerskillhandlers.lua:50 | SkillRules.LEVEL_UP_MINOR_MULT_ATTRIBUTE |
| iLevelupMiscMultAttriubte = 1 (spelled so in the data) | playerskillhandlers.lua:46 | SkillRules.LEVEL_UP_MISC_MULT_ATTRIBUTE |
| iLevelupSpecialization = 1 | playerskillhandlers.lua:65 | SkillRules.LEVEL_UP_SPECIALIZATION |
| iLevelUp01Mult..iLevelUp10Mult = 2,2,2,2,3,3,3,4,4,5 | npcstats.cpp:261-265 | SkillRules.LEVEL_UP_MULT_BY_COUNT |
| fLevelUpHealthEndMult = 0.1 | npcstats.cpp:237 | SkillRules.LEVEL_UP_HEALTH_END_MULT |
| iBootsWeight 20, iCuirassWeight 30, iGreavesWeight 15, iHelmWeight 5, iGauntletWeight 5, iPauldronWeight 10, iShieldWeight 15 | combat/local.lua:31-43 | SkillRules.ARMOR_TYPE_WEIGHTS |
| fLightMaxMod = 0.5986213, fMedMaxMod = 0.9 | combat/local.lua:64-67 | SkillRules.LIGHT_MAX_MOD, MED_MAX_MOD |
