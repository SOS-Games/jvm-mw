# Parity ledger: apps/openmw/mwmechanics/spells.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| add / remove / getSpells (known list) | 43-106 | actor/Spells (per-actor instances seeded from records) | PORTED: dedup add, remove, iteration. The shared SpellList base layer is skipped (Java has no dynamic base lists); lists seed from the record instead |
| getSelectedSpell / setSelectedSpell | 115-123 | actor/Spells selected id | PORTED: unverified set, empty when unset, cleared when the selected spell is removed |
| purgeCommonDisease / purgeBlightDisease / purgeCorprusDisease / purgeCurses | 142-190 | actor/Spells.purge* by spell type and corprus effect | PORTED as a seam: purge methods ported and tested; cure-kind call sites land with the spelleffects pass. (There is no purgePoison here; poison purges by effect kind.) |
| canUsePower / usePower | 192-209 | actor/Spells used-power stamps, wired in JvmMwApp.castSelectedSpell and NpcMannequin.fireCast | PORTED: 24-hour gate on the cycle clock; EsmSpell.TYPE_POWER fixed to 5 (loadspel.hpp) |

Counts for this file (4 rows): PORTED 4, DIFFERS 0, SKIPPED 0, MISSING 0.
