# Parity missing items and blockers

Rollup of every MISSING and DIFFERS item from the per-file ledgers in this
folder. OpenMW pin for the current pass: `f4bec41444214a7903bebd178389ca22ca13f646`
(tag openmw-0.51.0). Update this file in the same change whenever a ledger
status changes, and keep the counts honest.

Current totals across the twenty combat, barter, spell, movement, and
skill ledgers (180 functions): PORTED 113, DIFFERS 53, SKIPPED 6, MISSING 8.
Totals refreshed by the full audit of Dec 2026 (seven rows moved from
PORTED to DIFFERS on re-verification; see the ledgers), then topics 11-15
(combat knockdown and gates, tradewindow verification, derived
disposition, aicombataction flee and range wiring, skillhandlers fall
and armor training) and topics 16-20 (weaponpriority and spellpriority
ratings, best-action selection, canFight gates, attack cooldown).

## Port order (full audit, Dec 2026)

Ranked by blocker: portable now first, then needs-subsystem in dependency
order, then blocked. Three ledgers need no work: creature, class, and
physicssystem have no open rows.

1. spellresistance.cpp — done (full tables, gate dropped, float roll)
2. npc.cpp — done (actor inventory weight summed for speed)
3. magiceffects.cpp — done (EffectParam store with 1/1024 truncation)
4. spells.cpp — done (per-actor spell list, purge layer, TYPE_POWER fix)
5. activespells.cpp — done (purge/merge, caster identity, worn constant-effect scan)
6. spellcasting.cpp — done (flags, explode splash, bolt formula; item charge blocked)
7. character.cpp — done (sneak stance, plain jump clip, player fall damage)
8. aicombat.cpp — done (flee blind-run, combat-move subsets, LOS timer, turn epsilons)
9. spelleffects.cpp — done (cure and dispel purges, sun gate, fortify base branch)
10. spellutil.cpp — done (ingredient formula, cost floor, potion autocalc; charge spend blocked)
11. combat.cpp — done (knockdown timer, block gates, NPC enchant burns,
    projectile store; shield durability waits on the condition model)
12. tradewindow.cpp — verified (haggle gate and 75 percent caps already
    wired; condition, ownership, and borrowed-stack models block the rest)
13. mechanicsmanagerimp.cpp — done (derived disposition math ported and
    wired into prices and the haggle roll; race, faction, and bounty
    inputs gated until that state exists)
14. aicombataction.cpp — done (vanilla weapon and spell ratings ported,
    flee decision and attack ranges wired; full best-action selection
    waits on the rateWeapon and rateSpell ports)
15. skillhandlers.lua — done (fall training, per-hit armor training;
    service UIs, jail, and character creation remain)
16. weaponpriority.cpp — done (rateWeapon and rateAmmo ported; werewolf,
    per-instance health, and underwater fraction inputs gated)
17. spellpriority.cpp — done (rateEffect, rateEffects, rateSpell,
    ratePotion, rateMagicItem ported; summoned map and swim inputs gated)
18. aicombataction.cpp finish — done (prepareNextAction selector wired;
    getBestActionRating not ported as a function, single target only)
19. canFight — done (gates ported and wired with injected world answers;
    awareness, swim locomotion, and water queries remain)
20. aicombat leftovers — done (attack cooldown values wired; reaction
    slicing, wind-up, and voice lines remain)

## Blocked on flee wiring (AIDT parsed)

The ESM AIDT row (fight, flee, alarm, hello, sneak) is parsed into EsmNpc.
aiFlee now feeds the vanilla flee rating; aiFight is still unconsumed.
See docs/combat-ai.md.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| updateFleeing, startFleeing, stopFleeing, isFleeing | aicombat.cpp:363-467, 706-724 | Blind-run subset ported with rating-driven entry (1s re-aim, exit past fFleeDistance out of sight or healed) | Pathgrid destination pick (FleeState_RunToDestination) |
| vanillaRateFlee wiring | aicombataction.cpp:507-538 | Done: called from updateFleeing with health ratio, level, and fight distance bias over the aggro distance | — |
| makeFleeDecision wiring | aicombataction.cpp:540-554 | Done: entry gate in updateFleeing against the anti-flee rating | Summons branch needs a summoned-creature map |
| Detection ranges in updateHostility | canFight (aicombataction.cpp:428-505) | Invented 1024 / 4096 ranges | Replace with AIDT fight distance plus awareness checks |

## Rating port leftovers

`weaponpriority.cpp` and `spellpriority.cpp` now have ledgers and their
rate functions are ported. What remains is input state, listed here.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| getBestActionRating | aicombataction.cpp:251-299 | Not ported as a function; single-target selector subsumes it | Multi-target selection only |
| prepareNextAction divergences | aicombataction.cpp:162-249 | Selector wired; melee availability-driven, thrown swings as melee, creatures rate weapons only | Thrown execution; creature spells |
| ActionEnchantedItem execution | aicombataction.cpp:70-85 | Selection and cast-branch execution; charge never spent | Per-instance charge model |
| ActionSpell prepare and range | aicombataction.cpp:50-68 | Done: selected spell, draw state, range-typed stand-off | — |
| ActionWeapon prepare | aicombataction.cpp:99-118 | Done: gear repoint on selection | Visual equip pass |
| ActionWeapon ranged range | aicombataction.cpp:120-153 | Done: ranged stand-off uses getMaxAttackDistance | — |
| maxAttackDistance spell branch | aicombataction.cpp:315-426 | Done: canFightNow caller with target-effect speed | — |
| Per-instance item health and charge | weaponpriority.cpp:28,106-118 | Inputs read full and unfired | Condition and charge models |

## Blocked on movement plumbing

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| startCombatMove, updateCombatMove, stopCombatMove | aicombat.cpp:533-643 | Strafe dodge and ranged backing-up wired as subsets | Obstacle and cliff raycasts; real target weapon range |
| updateActorsMovement rotation | aicombat.cpp:469-483 | Yaw-only turning | Rotate the movement vector like OpenMW |
| rotateActorOnAxis epsilon split | aicombat.cpp:485-494 | Epsilons ported (0.5 ranged, 3 melee) | Gate movement and attacks on the not-turned result |

## Blocked on targeting and detection

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| General combat target | aicombat.cpp:49-57 (constructors) | Actors only fight the player | Needs target selection beyond the player |
| hitAttemptMatchesTarget | aicombat.cpp:40-44 | Hostile set on landed hits only | Track hit attempts when targeting exists |
| canFight medium and awareness gates | aicombataction.cpp:428-505 | No gates beyond range and arc | Needs awareness checks and swim/fly mediums |
| execute custom destination | aicombat.cpp:108-170 | No custom destination | Follows general targeting |

## Blocked on other subsystems

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| writeState | aicombat.cpp:496-505 | No save games | Lands with the save system |
| Attack voice lines | startAttackIfReady (aicombat.cpp:645-684), iVoiceAttackOdds | No voice lines | Needs voice audio hooks |
| startAttackIfReady cooldown formula | aicombat.cpp:645-684 | Weapon-speed cooldown | GMST constants declared; switch after ratings land |
| updateAttack wind-up strength | aicombat.cpp:686-695 | Instant full-strength resolve | Needs swing wind-up timing |
| stopAttack flag resets | aicombat.cpp:697-704 | Resets on stand or death only | Align with movement-flag cleanup |
| Aim lead update cadence | aicombat.cpp:751-816 | Updates only when a shot fires | Update on the attack-cycle gate like OpenMW |

## Hit contact leftovers

The cursed contact function is ported: bounds distance, sine arc, vertical
angles, and nearest-by-bounds selection all match. What remains is where
the extents and eye points come from. See the combat.cpp ledger.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Half extents source | combat.cpp:578-588 | Skeleton AABB per actor | Collision-box extents from NIF shapes |
| getHitContact eye points and swimming | combat.cpp:608-681 | One eye height for vertical checks and LOS; no swim locomotion | Physics eye points (0.9 above center) and swim movement |
| Blood hit position use | combat.cpp:688-707 | Hit position computed and stored, unused | Blood effect at the hit point |
| getAggroDistance caller | combat.cpp:550-576 | Done: aggro distance (2D or 3D by Z movement) feeds the fight distance bias in the flee rating | — |

## Blocked on the item condition model

Java weapons and shields carry no condition or health, so wear can neither
reduce damage nor break items.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| reduceWeaponCondition | combat.cpp:410-444 | Missing | Add weapon condition to inventory items, then port |
| Condition factor in adjustWeaponDamage | combat.cpp:446-470 | Ported with the Strength factor; normalized health reads 1.0 | Follows reduceWeaponCondition |
| Shield durability loss on block | combat.cpp:150-156 | Missing | Follows the condition model |

## Combat.cpp leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| NPC on-strike enchantments | combat.cpp:49-69 | Done: NPC melee and ranged on-strike lines and shield burns wired | — |
| Arrow stored in victim inventory (25 percent) | combat.cpp:296-303 | Done: ranged hits store the arrow projectile in the victim inventory at the vanilla chance | — |
| Elemental shield scaleDamage fold-in | combat.cpp:398-399 | Armor reduction only at the melee sites | Use the MagicRules element resistance attribute for the attacker |
| Blocker fatigue and ready gates | combat.cpp:79-84 | Knockdown gates wired; paralyzed and ready-to-block states still missing | Add paralyzed and ready-to-block states |
| friendlyHit complain line | combat.cpp:730-731 | Counter wired, line not spoken | Needs the combat say line hook |

## Barter leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Gold haggle input | tradewindow.cpp:48-116, 381-386 | List-price piles only; Mercantile gain wired but scale 0 | Add a gold offer input to the barter window, then the roll engages |
| Stolen-item confiscation on sell-back | tradewindow.cpp:428-445 | No ownership tracking | Lands with item ownership |
| Derived disposition formula | mechanicsmanagerimp.cpp:486-572 | Derivation ported and wired into barter prices and the haggle roll; same-race, faction reaction and rank, and bounty inputs read neutral | Player race, faction standing, and bounty state |
| Item health in effective value | tradewindow.cpp:38-46 | Record value only | Follows the item condition model |

## Skill progression leftovers

Core progression (gains, requirements, counters, level-up math) is in.
What remains is class inputs, the level-up flow, and the use sites whose
systems do not exist yet.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Character class skill factors | playerskillhandlers.lua:20-38 | Every skill counts as misc | Character creation pass |
| Level-up application | npcstats.cpp:222-244 | Counters bank, levelUp() has no caller | Rest and level-up dialog pass |
| Level-up attribute gains | levelupdialog.cpp:117,205,254 | Multiplier ported, never applied | Rest and level-up dialog pass |
| Skill-up sounds and messages | playerskillhandlers.lua:96-116 | Log lines only | UI message pass |
| Armor-hit training per hit | combat/local.lua:178-188 | Done: landed melee and ranged hits counted per hit; blocked and fully absorbed hits still skip | Blocked-hit damage events |
| Enchant UseMagicItem activation | spellcasting.cpp:338-342 | Missing (CastOnStrike wired) | WhenUsed item activation site |
| Alchemy CreatePotion training | alchemy.cpp:336 | Missing | Alchemy crafting UI |
| Security, Sneak, Speechcraft, Armorer, Recharge, CreateMagicItem training | security.cpp:68,119; actors.cpp:1987; pickpocketitemmodel.cpp:132; dialoguemanagerimp.cpp:547; repair.cpp:73; recharge.cpp:87; enchanting.cpp:87 | Missing (sneak stance landed; Acrobatics fall training landed with fall damage) | Lockpick UI, detection-based sneak training, dialogue services, repair, recharge, and enchanting UIs |
| Jail skill changes | playerskillhandlers.lua:119-152 | Missing | Jail system |
| Health from attributes at creation | npcstats.cpp:246-252 | ESM pools | Character creation pass |
| God-mode cast arm | spellcasting.cpp:392 | No god mode in Java | Add with a god-mode debug flag |

## Blocked on per-instance items

Java inventory stacks are counts by record id, with no per-instance charge,
condition, or ownership.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Enchantment charge spend and check | spellcasting.cpp:336-364 | Charge deferred | Needs per-instance charge |
| CastOnce item consumption | spellcasting.cpp:366-367 | Not consumed | Needs per-instance items |

## Missing effect kinds

These kinds land as inert instances in Java: they tick, expire, and occupy
the list, but change nothing.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Mark, Recall, Divine and Almsivi Intervention | spelleffects.cpp switch | Inert | Teleport system pass |
| Charm, Command, Calm, Frenzy, Demoralize, Turn Undead | spelleffects.cpp switch | Inert | AI package pass |
| Summons and bound items | spelleffects.cpp switch | Inert | Summon spawning pass |
| Lock and Open | spelleffects.cpp switch | Inert | Door lock resolution at cast site |
| Disintegrate weapon and armor | spelleffects.cpp switch | Inert | Item condition model |
| Absorb lifesteal caster gain (health, magicka, fatigue, attribute, skill) | spelleffects.cpp:862-920 | Target side ported; caster gains nothing | Carry a caster stats reference on EffectInstance, or land a fortify line on the caster list at cast time |
| Flag_AffectsBaseValues fatigue branch (FortifyFatigue modDynamicStat) | spelleffects.cpp switch | Equipment and spell-store fortify fatigue aggregates through the bonus pool; base edits missing | Add the base branch for the three dynamic stats |

## Spell delivery leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Reflect and absorb against NPC casters | spelleffects.cpp:332-380 | Player strikes only; caster identity is threaded but bolt hits do not carry the caster actor, and protections roll only at application | Carry the caster actor to bolt hits; per-tick protection rolls |


## Movement leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Werewolf encumbrance zero branch | npc.cpp:1068-1073 | No werewolves in Java | Add with werewolf form support |
| Player sneak stance | character.cpp stance handling | Ctrl toggle, 0.75 speed, idlesneak pose when still | Directional sneak walk clips |
| Fall damage | character.cpp updateFall region | Player damage and knockdown ported (fatigue-softened, Acrobatics use) | NPC falls |
| Jump animation on the avatar | character.cpp JumpState | Plain jump clip while airborne | Weapon-group jump variants |

## How to use this file

- One row per OpenMW function or behavior, grouped by what blocks it.
- When a parity pass ports an item, move it out of this file (or mark it
  PORTED with the Java location) and update the totals above.
- New ledgers under docs/parity add their missing rows here in the same
  change.
