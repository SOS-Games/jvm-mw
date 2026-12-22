# Werewolf form

The player transformation from Tribunal and Bloodmoon: the flag,
the stat swap, and everything that reads the flag. OpenMW drives
the change from game scripts (`BecomeWerewolf` and
`UndoWerewolf` script instructions, the Lua `types.NPC` setter,
and `SetWerewolfAcrobatics`), so the work here is the mechanics
those calls land in, plus the rules that already took a werewolf
flag.

## Where things stand

- The flag and kill count live on the stat pools
  (`ActorStats`, `npcstats.cpp:378-403`): turning werewolf resets
  kills, turning back keeps them.
- `PlayerStats` carries the transformation swap
  (`mwworld/player.cpp:67-127`): modified values snapshot first,
  then every pool re-bases to its werewolf GMST value with damage
  and modifier cleared, health current becomes base times
  `fWereWolfHealth`, and Acrobatics swaps only through
  `applyWerewolfAcrobatics`. Turning back replays the snapshot.
- `JvmMwApp.setPlayerWerewolf` is `MechanicsManager::setWerewolf`
  (mechanicsmanagerimp.cpp:1936-2034): unequip everything, wear
  `werewolfrobe`, purge temporary effects, swap stats, close the
  inventory pane, then scan witnesses. A seen transformation sets
  the `sPCKnownWerewolf` global; a reporting witness adds the
  `iWereWolfBounty` bounty.
- The body re-dresses on the `werewolf` race record in third and
  first person, and re-applies after every cell load.
- Readers wired: claw damage and the `sWerewolfClawMult` global,
  silver weapon ratings and melee damage, no sleeping in the rest
  gate, bed refusal, activation refusal and werewolf NPCs not
  talking, crime gates, flee ratings, werewolf actors rating no
  weapon or spell, run speed multiplier, no encumbrance, and the
  Werewolf dialogue condition.
- Saves are v14: flag, kills, and the snapshots ride a tail
  section; older saves read as not a werewolf. The swapped pools
  ride the main body as before.

## Testing

- In-game console: `player.werewolf` reports the flag and kills;
  `player.werewolf on` and `player.werewolf off` transform.
- F3 shows `wolf=1 wolfKills=N` while transformed.
- A Bloodmoon save or a script calling `BecomeWerewolf` takes
  the same path.

## Deferred

- The red werewolf screen overlay: the HUD has no live screen
  fader yet, so `setWerewolfOverlay` is documented, not drawn.
- Wolf sounds (equip, swing, hit, run loop) have no play sites.
- Silver damage from projectiles: melee applies the multiplier;
  the projectile hit path does not yet.
- NPC werewolf bodies keep their human mesh until a rebuild seam
  exists; the flag, combat, and dialogue rules already apply.
- Werewolf kill counts for NPC werewolves and for magic kills
  are not counted; the player's melee kills are.
- Disease spread itself is the generic disease system; the
  transformation timing scripts in the ESM data drive the change
  through the opcodes above.
- Vampirism landed with the vampire slice: its crime-gate input now
  reads the victim's live Vampirism aggregate.
