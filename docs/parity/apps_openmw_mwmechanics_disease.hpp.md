# Parity ledger: apps/openmw/mwmechanics/disease.hpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Companions:
[npc](apps_openmw_mwclass_npc.cpp.md),
[creature](apps_openmw_mwclass_creature.cpp.md),
[spelleffects](apps_openmw_mwmechanics_spelleffects.cpp.md).

Vampire slice (Dec 2026): disease transmission did not exist in Java
(diseases ticked as instances but nothing spread them). `diseaseContact`
is now ported as pure rules in `DiseaseRules` plus mannequin call sites:
melee swings that land (npc.cpp:705 placement, contact even when the
swing is blocked) and corpse loot opens (actionopen.cpp:28). The
player never carries disease onward, as upstream (disease.hpp:28-29).
Vampire infection rides on this: vampire NPCs carry the "Vampire Blood
<clan>" disease spells (applied by their clan scripts), and the
contracted disease starts the VampireCheck incubation script.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| diseaseContact | 26-86 | esm/DiseaseRules.java (resistFactor/contracts) + NpcMannequin.diseaseContactPlayer | DIFFERS: skip/resist/roll/message/learn match; the diseased looping particle (68-84) has no play site, and NPC victims have no surface (Java actors only strike the player, so only carrier-to-player melee and corpse loot roll) |

Call sites: Npc::hitActor (npc.cpp:705) and Creature::hitActor
(creature.cpp:347) rows live in the npc/creature ledgers;
ActionOpen::executeImp (actionopen.cpp:28) is covered by the corpse
contact above.

Counts: PORTED 0, DIFFERS 1, SKIPPED 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fDiseaseXferChance | disease.hpp:31-35 | DiseaseRules.DISEASE_XFER_CHANCE (2.5 probed from Morrowind.esm), overridden by the live GMST at the call site |
| sMagicContractDisease | disease.hpp:79 | gmstString (probed "You have contracted %s") |
