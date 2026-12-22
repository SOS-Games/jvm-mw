# Parity ledger: apps/openmw/mwmechanics/mechanicsmanagerimp.cpp (barter scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the barter functions of this large file,
which is the target the user named ("barter"). The remaining functions in
mechanicsmanagerimp.cpp (movement, persuasion results, AI helpers) belong to
their own parity passes (persuasion results ported with the dialogue slice;
see the persuasion rows below). Vanilla GMST values were read from the installed
Morrowind.esm for this pass.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| MechanicsManager::getBarterOffer | 574-601 | BarterRules.buyPrice and sellPrice, wired in JvmMwApp.barterBuyPrice and barterSellPrice | PORTED: zero-price and creature-merchant early returns, capped terms, fatigue factors, and the one-gold floor now match; this pass added the fatigue terms, the creature early return, and the 75 percent offer caps from tradewindow.cpp updateOffer |
| MechanicsManager::getDerivedDisposition (callee) | 486-572 | BarterRules.derivedDisposition, fed by JvmMwApp.derivedDisposition into barter prices, the haggle roll, and (batch-next15) the aggro pull callback | DIFFERS: the derivation math is ported literally (crime modifier, same-race bonus, personality term, faction term, bounty term, disease, drawn weapon, charm magnitude, truncation, 0..100 clamp), and Java supplies personality, same-race (batch-next15: JvmMwApp.sameRace over both races, empty-guard only pre-chargen), faction reaction and rank, disease from spell-store instances, drawn weapon from a wielded weapon, and charm from active effects; since batch-next27 the crime modifier comes from the per-NPC witness store and the bounty from PlayerStats (save v9). One accepted divergence: the app-level charm reads the first record-id match instead of the actor's own effects, so duplicate placements could borrow a sibling's charm. The barter disposition delta still applies to the stored base disposition |
| MechanicsManager::commitCrime / reportCrime (crime tables, seen/reported gates, canReportCrime/canCommitCrimeAgainst) | 1147-1517, 1528-1577 | actor/CrimeRules.java (pure tables + reportOutcome seam), JvmMwApp.commitCrime (witness gather + application) | DIFFERS (batch-next27; reading/crime slice): tables, branch order, clamps, float32 truncations, bounty-only-if-reported, expulsion, and the assault-victim block are literal; witnesses are keyed by record id (cloned placements collide); GMSTs read live (CrimeRules.Gmsts via JvmMwApp.crimeGmsts, threaded to guard reaction, jail days, and dialogue globals); thief/intruder say lines seated (dialoguemanagerimp say: voice + subtitle); murder notifyMurder flag seated for OnMurder scripts (runtime only, not saved) |
| MechanicsManager::itemTaken (stolen registry + theft commit) | 1089-1145 | JvmMwApp.crimeRecordGroundTake (ground, loot-pane, book-take, and pickpocket transfers) | DIFFERS (reading/crime slice): all transfer sites record theft now (loot-pane units stamped with the pane CellRef or corpse owner); the registry is transient (upstream saves REC_STLN) |
| MechanicsManager::sleepInBed / unlockAttempted (+ isAllowedToUse/isOwned) | 88-116, 896-975 | JvmMwApp crime hooks (security attempt, bed callback) | DIFFERS: isAllowedToUse proxy covers the door/container/bed/item arms seen by the hooks (tooltip/activator/NPC-state arms have no Java equivalent); spell-effect unlock trespass deferred; werewolf refusal (:939-943) wired since the werewolf slice |
| MechanicsManager::setWerewolf / applyWerewolfAcrobatics | 1936-2044 | JvmMwApp.setPlayerWerewolf (player half), NpcMannequin actor flags (NPC half), PlayerStats.saveStats/setWerewolfStats/restoreStats | DIFFERS (werewolf slice): flag order, unequip-all plus werewolfrobe, temporary purge, stat snapshots with the fWerewolf* GMST tables (actor/WerewolfGmsts), force-hidden inventory, and the witness scan with sPCKnownWerewolf and iWereWolfBounty all literal; the spell draw-state reset and the red overlay have no Java seam (no draw state, no live screen fader) |
| MechanicsManager::actorAttacked / actorKilled | 1519-1610 | NpcMannequin CrimeListener at playerStrike/rangedStrike, JvmMwApp.crimeOnPlayerHit | DIFFERS: friendlyHit absorb precedes the listener (npc.cpp:720-728 order kept); aggressive/engaged/pursuit inputs are wasHostile-style proxies, while the werewolf victim term reads real state since the werewolf slice and the vampirism term reads the victim's live Vampirism aggregate since the vampire slice; murder whole gate (canCommit OR victim crimeId) kept |
| MechanicsManager::getPersuasionRatings (callee) | 57-86 | esm/PersuasionRules.getPersuasionRatings (Gmsts overload reads live settings; vanilla constants back the legacy signature), fed by JvmMwApp.dialoguePersuasion-persuade | PORTED (dialogue slice): personality/luck/reputation/level terms, fatigue factor, and the player-vs-NPC rating2/3 asymmetry literal; ratings read modified Speechcraft/Mercantile from live stats |
| MechanicsManager::getPersuasionDispositionChange | 608-755 | esm/PersuasionRules.getPersuasionDispositionChange, applied by DialogueManager.persuade (temp/perm disposition, Speechcraft use gain, bribe gold) | PORTED (dialogue slice): all six types, branch order, float floors, iPerMinChance floor, temp clamp, temp/perm derivation, and the Intimidate marginal-win OpenMW deviation (:688-692) literal; flee/fight AI shifts return as Result data (Java has no mutable AI-settings surface) and apply through the PersuasionStats seam; die roll arrives as the 0..99 parameter |

Persuasion rows (dialogue slice): the two persuasion functions in the
table above feed dialogue results, not prices; they were ported with
the dialogue pass and share this ledger's GMST table.

## GMST and constants

| GMST or constant | Vanilla value | Used in OpenMW at | Found in Java at |
|---|---|---|---|
| fCombatDistance | 128 | (not barter; listed in combat ledger) | CombatRules.COMBAT_DISTANCE |
| fBargainOfferBase | 50 | tradewindow.cpp:87 | BarterRules.BARGAIN_OFFER_BASE |
| fBargainOfferMulti | -4 | tradewindow.cpp:86 | BarterRules.BARGAIN_OFFER_MULTI |
| fDispositionMod | 1 | tradewindow.cpp:83 | BarterRules.DISPOSITION_MOD |
| iBarterSuccessDisposition | 1 | tradewindow.cpp:452 | BarterRules.BARTER_SUCCESS_DISPOSITION |
| iBarterFailDisposition | -1 | tradewindow.cpp:453 | BarterRules.BARTER_FAIL_DISPOSITION |
| Offer cap fraction 0.75 | hardcoded | tradewindow.cpp:624, 635 | BarterRules.OFFER_CAP_FRACTION |
| fDispRaceMod | 5 | mechanicsmanagerimp.cpp:498 | BarterRules.DISP_RACE_MOD |
| fDispPersonalityMult | 0.5 | mechanicsmanagerimp.cpp:502 | BarterRules.DISP_PERSONALITY_MULT |
| fDispPersonalityBase | 50 | mechanicsmanagerimp.cpp:503 | BarterRules.DISP_PERSONALITY_BASE |
| fDispFactionRankMult | 0.5 | mechanicsmanagerimp.cpp:548 | BarterRules.DISP_FACTION_RANK_MULT |
| fDispFactionRankBase | 1 | mechanicsmanagerimp.cpp:549 | BarterRules.DISP_FACTION_RANK_BASE |
| fDispFactionMod | 3 | mechanicsmanagerimp.cpp:550 | BarterRules.DISP_FACTION_MOD |
| fDispCrimeMod | 0 | mechanicsmanagerimp.cpp:553 | BarterRules.DISP_CRIME_MOD |
| fDispDiseaseMod | -10 | mechanicsmanagerimp.cpp:554 | BarterRules.DISP_DISEASE_MOD |
| fDispWeaponDrawn | -5 | mechanicsmanagerimp.cpp:559 | BarterRules.DISP_WEAPON_DRAWN |
| fPersonalityMod | 5 | mechanicsmanagerimp.cpp:64 | PersuasionRules.Gmsts (live read, vanilla fallback) |
| fLuckMod | 10 | mechanicsmanagerimp.cpp:66 | PersuasionRules.Gmsts |
| fReputationMod | 1 | mechanicsmanagerimp.cpp:67 | PersuasionRules.Gmsts |
| fLevelMod | 5 | mechanicsmanagerimp.cpp:69 | PersuasionRules.Gmsts |
| fBribe10Mod / fBribe100Mod / fBribe1000Mod | 35 / 75 / 150 | mechanicsmanagerimp.cpp:633-637 | PersuasionRules.Gmsts |
| iPerMinChance | 5 | mechanicsmanagerimp.cpp:641 | PersuasionRules.Gmsts |
| iPerMinChange | 10 | mechanicsmanagerimp.cpp:642 | PersuasionRules.Gmsts |
| fPerDieRollMult | 0.3 | mechanicsmanagerimp.cpp:643 | PersuasionRules.Gmsts |
| fPerTempMult | 1 | mechanicsmanagerimp.cpp:644 | PersuasionRules.Gmsts |
| iCrimeTresspass / iCrimePickPocket / iCrimeAttack / iCrimeKilling | 5 / 100 / 500 / 1000 | mechanicsmanagerimp.cpp:94-127 (ctor reads) | CrimeRules.Gmsts (live read, vanilla fallback) |
| fCrimeStealing | 1 | mechanicsmanagerimp.cpp:1318 | CrimeRules.Gmsts |
| iDispTresspass / iDispKilling / iDispAttackMod | -20 / -100 / -10 | mechanicsmanagerimp.cpp:1336-1344 | CrimeRules.Gmsts |
| fDispPickPocketMod / fDispAttacking / fDispStealing | -10 / -25 / -0.5 | mechanicsmanagerimp.cpp:1344-1356 | CrimeRules.Gmsts |
| iFightTrespass / iFightPickpocket / iFightAttacking / iFightAttack / iFightKilling | 30 / 25 / 50 / 80 / 100 | mechanicsmanagerimp.cpp:1489-1516 | CrimeRules.Gmsts |
| fFightStealing | 1 | mechanicsmanagerimp.cpp:1495 | CrimeRules.Gmsts |
| fAlarmRadius | 2000 | mechanicsmanagerimp.cpp:1164, :1288 (read live per call) | CrimeRules.Gmsts |
| iCrimeThreshold / iCrimeThresholdMultiplier | 1000 / 10 | mechanicsmanagerimp.cpp:94-127 (ctor reads); guard gate :1422-1440 | CrimeRules.Gmsts |
| fCrimeGoldDiscountMult / fCrimeGoldTurnInMult | 0.5 / 0.9 | worldimp.cpp:3456-3471 | CrimeRules.Gmsts |
| iDaysinPrisonMod | 100 | mechanicsmanagerimp.cpp:1024 | CrimeRules.Gmsts |
| fFightDispMult / iFightDistanceBase / fFightDistanceMultiplier | 0.2 / 20 / 0.005 | mechanicsmanagerimp.cpp:1389-1402 | CrimeRules.Gmsts |

| MechanicsManager::awarenessCheck | 1612-1683 | CombatRules.awarenessCheck, wired via NpcMannequin.awarenessOfPlayer with the per-observer 5s cached roll (creaturestats.cpp:657-674) | PORTED: sneak, distance, facing, chameleon, invisibility, blind, and fatigue terms literal at vanilla GMSTs; the moving sneak animation stands in with the stance (no directional sneak clips) |
| MechanicsManager::isSneaking | 383-394 | CombatRules.isSneaking | PORTED: stance plus animation evidence, airborne fallback included |
| MechanicsManager::isAggressive (with getFightDispositionBias 47-55) | 1864-1909 | CombatRules.isAggressive and fightDispositionBias, wired in NpcMannequin.updateHostility over the 1s engage timer; batch-next15 pulls the derived disposition from JvmMwApp.derivedDisposition (stored base, race, faction) via NpcMannequin.setDerivedDispositionFn and CellSceneBuilder's forwarder, recomputed per engage tick exactly like upstream at :1890 (no reaction cache) | PORTED: calm, already-in-combat, distance and disposition bias literal, derived term now the shared app derivation when wired (batch-next17 deleted the dead per-frame push channel; the unwired fallback passes the former defaults as literals: personality 40, not diseased, weapon lowered); enemy-werewolf terms read the player flag since the werewolf slice (rating context and flee ratings), while the guard-vs-werewolf aggression terms have no Java path; crime modifier and bounty read real state since batch-next27 (see getDerivedDisposition row) |

Counts for this scoped ledger (12 rows): PORTED 6, DIFFERS 6, SKIPPED 0, MISSING 0.
