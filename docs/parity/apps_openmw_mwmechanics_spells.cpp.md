# Parity ledger: apps/openmw/mwmechanics/spells.cpp

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| add / remove / getSpells (known list) | 127-175 region | JvmMwApp knownSpells list | PORTED in effect: the known list and its add/remove behavior match |
| getSelectedSpell / setSelectedSpell | 193-205 | JvmMwApp selectedSpellId | PORTED |
| purgeDisease / purgeCorprus / purgePoison | 207-243 | None | MISSING: cure effects do nothing in Java, so nothing purges |
| canUsePower / usePower | 245-255 | None | MISSING: powers always read as ready in Java; there is no once-per-day tracking |

Counts for this file (4 rows): PORTED 2, DIFFERS 0, SKIPPED 0, MISSING 2.
