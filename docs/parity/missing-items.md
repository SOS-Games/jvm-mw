# Parity missing items and blockers

Rollup of every MISSING and DIFFERS item from the per-file ledgers in this
folder. OpenMW pin for the current pass: `f4bec41444214a7903bebd178389ca22ca13f646`
(tag openmw-0.51.0). Update this file in the same change whenever a ledger
status changes, and keep the counts honest.

Current totals across the eighteen combat, barter, spell, movement, and
skill ledgers (165 functions): PORTED 75, DIFFERS 58, SKIPPED 6, MISSING 26.
Totals refreshed by the full audit of Dec 2026 (seven rows moved from
PORTED to DIFFERS on re-verification; see the ledgers).

## Port order (full audit, Dec 2026)

Ranked by blocker: portable now first, then needs-subsystem in dependency
order, then blocked. Three ledgers need no work: creature, class, and
physicssystem have no open rows.

1. spellresistance.cpp — done (full tables, gate dropped, float roll)
2. npc.cpp — done (actor inventory weight summed for speed)
3. magiceffects.cpp — done (EffectParam store with 1/1024 truncation)
4. spells.cpp — done (per-actor spell list, purge layer, TYPE_POWER fix)
5. activespells.cpp — done (purge/merge, caster identity, worn constant-effect scan)
6. spellcasting.cpp — Temporary/Stackable flags, power tracking; explode,
   bolt, and ingredient subsets ready now
7. character.cpp — sneak stance, jump animation, fall damage
8. aicombat.cpp — combat targeting first, then flee and combat-move state
9. spelleffects.cpp — portable subsets first (cure purge, sun gate);
   misc kinds wait on summon/AI systems
10. spellutil.cpp — the charge model blocks two rows; ingredient and
    floor fixes ready now
11. combat.cpp — item condition model and knocked-down state block the rest
12. tradewindow.cpp — condition and ownership models block full parity
13. mechanicsmanagerimp.cpp — derived disposition inputs (crime, factions,
    disease)
14. aicombataction.cpp — rating ports first, then action selection
15. skillhandlers.lua — service UIs, jail, character creation

## Blocked on flee wiring (AIDT parsed)

The ESM AIDT row (fight, flee, alarm, hello, sneak) is parsed into EsmNpc,
but nothing consumes aiFlee or aiFight yet. See docs/combat-ai.md.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| updateFleeing, startFleeing, stopFleeing, isFleeing | aicombat.cpp:363-467, 706-724 | No flee at all | AIDT parsed into the NPC record; port the flee state machine and call the ported rating math |
| vanillaRateFlee wiring | aicombataction.cpp:507-538 | Math ported in CombatRules, no caller | Needs the flee setting input from AIDT |
| makeFleeDecision wiring | aicombataction.cpp:540-554 | Math ported, no caller | Follows flee |
| Detection ranges in updateHostility | canFight (aicombataction.cpp:428-505) | Invented 1024 / 4096 ranges | Replace with AIDT fight distance plus awareness checks |

## Blocked on the rating ports

The rating functions live in separate OpenMW files that have no parity
ledger yet: `weaponpriority.cpp` and `spellpriority.cpp`, plus their
callee `combat.cpp` helpers.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| getBestActionRating | aicombataction.cpp:251-299 | Missing | Parity-pass weaponpriority.cpp and spellpriority.cpp first |
| prepareNextAction (full) | aicombataction.cpp:162-249 | Fixed melee, cast, ranged order | Follows getBestActionRating |
| ActionPotion prepare and range | aicombataction.cpp:87-97 | Actors never drink | Needs a drink action in the fight step |
| ActionEnchantedItem prepare and range | aicombataction.cpp:70-85 | Actors never use enchanted items | Needs item-use actions |
| ActionSpell prepare and range wiring | aicombataction.cpp:50-68 | Math ported (`suggestCombatRange`), cast stands on line of sight | Needs selected-spell and draw state |
| ActionWeapon prepare | aicombataction.cpp:99-118 | Equipped once at build | Needs mid-fight equip switching |
| ActionWeapon ranged range | aicombataction.cpp:120-153 | Reach stat used; Java walks to 1200 | Use fProjectileMaxSpeed once ratings land |
| maxAttackDistance wiring | aicombataction.cpp:315-426 | Math ported, no caller | Follows action selection |

## Blocked on movement plumbing

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| startCombatMove, updateCombatMove, stopCombatMove | aicombat.cpp:533-643 | Actors stand and swing | Needs combat-move flags in the movement pipeline |
| updateActorsMovement rotation | aicombat.cpp:469-483 | Yaw-only turning | Rotate the movement vector like OpenMW |
| rotateActorOnAxis epsilon split | aicombat.cpp:485-494 | One turn rate | Port the 0.5 / 3 degree smooth-turn split |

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
| updateLOS timing | aicombat.cpp:350-361 | Checked every frame while standing | Add the 0.5 second timer |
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
| getAggroDistance caller | combat.cpp:550-576 | Helper ported; fight bias sampled by the console only | Wire the bias into flee ratings |

## Blocked on the item condition model

Java weapons and shields carry no condition or health, so wear can neither
reduce damage nor break items.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| reduceWeaponCondition | combat.cpp:410-444 | Missing | Add weapon condition to inventory items, then port |
| Condition factor in adjustWeaponDamage | combat.cpp:446-470 | Strength factor only | Follows reduceWeaponCondition |
| Shield durability loss on block | combat.cpp:150-156 | Missing | Follows the condition model |

## Combat.cpp leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| NPC on-strike enchantments | combat.cpp:49-69 | Player weapon enchantments only | Call applyWeaponEnchantByActor from actorStrike and NPC ranged hits |
| Arrow stored in victim inventory (25 percent) | combat.cpp:296-303 | Missing | Add to rangedStrike hit path |
| Elemental shield scaleDamage fold-in | combat.cpp:398-399 | Armor reduction only at the melee sites | Use the MagicRules element resistance attribute for the attacker |
| Blocker fatigue and ready gates | combat.cpp:79-84 | hasShield and angle only | Add knocked, paralyzed, and ready-to-block states |
| friendlyHit complain line | combat.cpp:730-731 | Counter wired, line not spoken | Needs the combat say line hook |

## Barter leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Gold haggle input | tradewindow.cpp:48-116, 381-386 | List-price piles only; Mercantile gain wired but scale 0 | Add a gold offer input to the barter window, then the roll engages |
| Stolen-item confiscation on sell-back | tradewindow.cpp:428-445 | No ownership tracking | Lands with item ownership |
| Derived disposition formula | mechanicsmanagerimp.cpp:486-572 | Stored or record disposition | Full derivation with the dialogue disposition pass |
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
| Armor-hit training per hit | combat/local.lua:178-188 | Once per frame with drained damage | Per-hit damage events |
| Enchant UseMagicItem activation | spellcasting.cpp:338-342 | Missing (CastOnStrike wired) | WhenUsed item activation site |
| Alchemy CreatePotion training | alchemy.cpp:336 | Missing | Alchemy crafting UI |
| Acrobatics fall training | character.cpp:2262-2273 | Missing | Fall damage system |
| Security, Sneak, Speechcraft, Armorer, Recharge, CreateMagicItem training | security.cpp:68,119; actors.cpp:1987; pickpocketitemmodel.cpp:132; dialoguemanagerimp.cpp:547; repair.cpp:73; recharge.cpp:87; enchanting.cpp:87 | Missing | Lockpick UI, sneak stance, dialogue services, repair, recharge, and enchanting UIs |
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
| Potion autocalc value in barter | spellutil.cpp:168-183 | Stored record value | Parse the potion autocalc flag |

## Missing effect kinds

These kinds land as inert instances in Java: they tick, expire, and occupy
the list, but change nothing.

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Cure disease, poison, paralyzation, corprus | spelleffects.cpp switch | Inert | Purge matching test effects on application |
| Dispel | spelleffects.cpp switch | Inert | Remove the caster's other effects |
| Mark, Recall, Divine and Almsivi Intervention | spelleffects.cpp switch | Inert | Teleport system pass |
| Charm, Command, Calm, Frenzy, Demoralize, Turn Undead | spelleffects.cpp switch | Inert | AI package pass |
| Summons and bound items | spelleffects.cpp switch | Inert | Summon spawning pass |
| Lock and Open | spelleffects.cpp switch | Inert | Door lock resolution at cast site |
| Disintegrate weapon and armor | spelleffects.cpp switch | Inert | Item condition model |
| Absorb lifesteal caster gain (health, magicka, fatigue, attribute, skill) | spelleffects.cpp:862-920 | Target side ported; caster gains nothing | Carry a caster stats reference on EffectInstance, or land a fortify line on the caster list at cast time |
| Flag_AffectsBaseValues attribute branch | spelleffects.cpp switch | Ability base edits missing (equipment and spell-store sources land; they do not edit base values) | Add the setBase branch |
| Flag_AffectsBaseValues skill branch | spelleffects.cpp switch | Ability base edits missing | Same flag for skills |
| Sun Damage sunlight gate | spelleffects.cpp:750-766 | No-op (no SunDamage case in Java) | Add the case with the sunlight gate |

## Spell delivery leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Area explosion for target spells | spellcasting.cpp:128-218 | Single-target only | Area pass around the hit point |
| Reflect and absorb against NPC casters | spelleffects.cpp:332-380 | Player strikes only; caster identity is threaded but bolt hits do not carry the caster actor, and protections roll only at application | Carry the caster actor to bolt hits; per-tick protection rolls |
| Ingredient effect formula | spellutil.cpp:195-210 | Wiring matches, duration and magnitude math differs | Rewrite rollIngredientEffect to the OpenMW formula |
| Enchantment cast cost floor | spellutil.cpp (float overload) | (0,1) results not floored to 1 | Floor at 1 before the int cast |

## Movement leftovers

| Item | OpenMW source | Java now | Next step |
|---|---|---|---|
| Werewolf encumbrance zero branch | npc.cpp:1068-1073 | No werewolves in Java | Add with werewolf form support |
| Player sneak stance | character.cpp stance handling | Always standing | Sneak toggle with the 0.75 speed multiplier |
| Fall damage | character.cpp updateFall region | None | Landing velocity check in the motor hand-off |
| Jump animation on the avatar | character.cpp JumpState | Impulse only | Trigger the jump clip on takeoff |

## How to use this file

- One row per OpenMW function or behavior, grouped by what blocks it.
- When a parity pass ports an item, move it out of this file (or mark it
  PORTED with the Java location) and update the totals above.
- New ledgers under docs/parity add their missing rows here in the same
  change.
