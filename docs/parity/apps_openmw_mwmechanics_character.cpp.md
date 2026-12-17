# Parity ledger: apps/openmw/mwmechanics/character.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the movement-facing functions of this
large controller file. Animation, combat, and AI rows belong to their own
passes.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| CharacterController::getMovementDirection | 1257-1279 | JvmMwApp movement block (yaw sin/cos input mapping) | PORTED: forward is yaw-rotated input, strafing adds the right vector, backward flips |
| CharacterController::updateWaterLogging | 1281-1304 | JvmMwApp swim state via WaterMesh.eyeBelow | PORTED in effect: the swimming flag comes from the eye being under the water surface |
| CharacterController jump state handling (JumpState in update) | update region | None | DIFFERS: the player jump impulse is wired, but the avatar never plays a jump animation |
| Sneak stance movement (isSneaking branches) | stance regions | None | MISSING: Java has no player sneak stance, so the sneak speed multiplier and stance never apply |
| Fall damage handling | updateFall region | None | MISSING: Java landings deal no fall damage |

Counts for this file (5 rows): PORTED 2, DIFFERS 1, SKIPPED 0, MISSING 2.
