# Parity ledger: apps/openmw/mwclass/actor.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Crafting gains slice (Dec 2026): this ledger covers `consume`, the
shared drink/eat path. Removal, effect casting, and invisibility
break all match; the one gap is the Lua `itemConsumed` event, which
has no firing site in `useFromInventory` yet.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| adjustPosition | 22-25 | — | SKIPPED: outside this slice; no parity claim made here |
| insertObject | 27-33 | — | SKIPPED: outside this slice; no parity claim made here |
| useAnim | 35-38 | — | SKIPPED: outside this slice; no parity claim made here |
| getRotationVector | 40-48 | — | SKIPPED: outside this slice; no parity claim made here |
| getEncumbrance | 50-58 | — | SKIPPED: outside this slice; no parity claim made here |
| allowTelekinesis | 60-63 | — | SKIPPED: outside this slice; no parity claim made here |
| isActor | 65-68 | Type checks throughout | PORTED |
| getCurrentSpeed | 70-77 | — | SKIPPED: outside this slice; no parity claim made here |
| consume | 79-92 | JvmMwApp.useFromInventory (potion + ingredient branches) | DIFFERS: remove-first, cast, and invisibility break ported; Lua itemConsumed event (actor.cpp:84) not yet fired |

Counts: PORTED 1, DIFFERS 1, SKIPPED 7, MISSING 0.
