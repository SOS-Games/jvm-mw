# Parity ledger: apps/openmw/mwphysics/physicssystem.cpp (movement scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the jump handling of this file. The
Bullet step itself is engine work (jvm-engine CharacterMotor), fed with
speeds from MovementRules.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| handleJump | 61-90 | JvmMwApp movement block (jump impulse) plus MovementRules.jumpFatigueLoss | PORTED: impulse, ground and swimming gates, fatigue loss (unclamped, physicssystem.cpp:83), and the Acrobatics skill use all match |
| prepareSimulation / stepSimulation / moveActors (movement application) | 644, 695, 733 | jvm-engine CharacterMotor.move fed by MovementRules speeds | SKIPPED: collision stepping is the engine motor's job in both stacks; only the fed speeds are parity-relevant here; the motor slope limit is 46 degrees = Constants::sMaxSlope (movementsolver.hpp:30-34, constants.hpp:44), while motor step heights (34/62) have no OpenMW counterpart (the solver has no step constant) |

Counts for this file (2 rows): PORTED 1, DIFFERS 0, SKIPPED 1, MISSING 0.
