# Parity ledger: apps/openmw/mwrender/npcanimation.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: slice-scoped to the vampire type and head handling. The
rest of this large file (body part selection, equipment layers,
animations) is covered by the character/render ledgers and the
werewolf slice; no claim is made here.

Vampire slice (Dec 2026): the vampire head swap (vampire-flagged skin
head for race and sex) runs at build time in the mannequin, and the
player avatar re-dresses when the Vampirism effect flips on or off.
NPCs have no per-actor rebuild surface in the mannequin, so a clan NPC
whose script adds the spells on its first tick keeps its normal head
until a later rebuild (none exists); the mechanics (sun damage, stats)
still apply.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getVampireHead (search in rebuild) | 63-78 | NpcMannequin.vampireHeadMesh | PORTED |
| rebuild (vampire head arm) | 480-488 | NpcMannequin.build head resolution | PORTED |
| getNpcType (vampire arm) | 225-235 | Player flip check in JvmMwApp.tickCombatTimers; NPCs read their live effects only at build | DIFFERS: no live NPC type flip or rebuild; werewolf still wins over vampire where both read (build head gate) |
| setVampire | 1132-1143 | Player: avatar rebuild on flip. NPCs: no seam | DIFFERS: player re-dress matches (rebuildPlayerAvatar); NPC live swap deferred with the rebuild surface |

Counts: PORTED 2, DIFFERS 2, SKIPPED 0, MISSING 0.
