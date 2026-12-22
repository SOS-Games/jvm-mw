# Vampire clans

Becoming a vampire in Morrowind is spell and script work, not an
engine flag: vampire NPCs carry the "Vampire Blood <clan>" disease
(added by their clan scripts), a landed melee hit or a looted corpse
can pass it on, and a three-day incubation script then applies the
clan spell set and sets the `PCVampire` and `VampClan` globals. There
is no hunger drain and no feeding mechanic in the base game; the
hunger script only cancels rest healing while you sleep and shows
dreams. The cure script removes the set and marks you immune forever.

## Where things stand

- Disease spread landed here (`DiseaseRules`, disease.hpp): carrier
  disease, blight, and corprus spells roll against the victim's
  resist-minus-weakness factor at `fDiseaseXferChance`. Melee
  contacts roll on any landed swing; looting a diseased corpse
  rolls too. Contracting one shows "You have contracted ..." and
  learns the disease.
- The clan spell set (attributes, skills, immunities, sun damage,
  touch, clan specials) applies as ordinary permanent spells, so
  the transformation, hunger, and cure ESM scripts drive the whole
  lifecycle through the script host.
- Sun damage reads the live weather: the risen percentage from the
  weather cycle curve, visibility from the current weather, floored
  by `fMagicSunBlockedMult`. Outdoors or in quasi-exterior cells
  only.
- Readers wired: the PcVampire dialogue condition, the crime gate
  for vampire victims, and the vampire head (the head re-dresses
  when your Vampirism effect flips).
- Saves need no new version: the clan spells ride the known-spells
  list, and their instances rebuild on load like every other
  ability and disease.

## Testing

- In-game console: `player.vampire` reports the flag and clan;
  `player.vampire on berne` (or `aundae`/`quarra`) applies the set,
  `player.vampire off` removes it.
- Step outside in daylight as a vampire and watch health drain;
  step under cover or indoors and it stops.
- Fight a clan vampire (Berne and Quarra hideouts) and watch for
  the contracted message; sleep three days to incubate.

## Deferred

- NPC vampire heads: clan NPCs get their spells from a first-tick
  script, after their bodies are built, and the mannequin has no
  per-actor rebuild yet, so they keep normal heads. Their sun
  damage and stats still apply.
- The diseased looping particle on contraction has no play site.
- NPC-to-NPC disease spread has no surface: actors only strike the
  player, so only carrier-to-player melee and corpse loot roll.
