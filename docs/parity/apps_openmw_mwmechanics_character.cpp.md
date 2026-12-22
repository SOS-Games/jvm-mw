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
| CharacterController jump state handling (JumpState in update) | 496-540, 2205-2235 | NpcMannequin.updatePlayerAvatar (avatarJumpClip) | DIFFERS: the plain "jump" clip now owns the avatar pose while airborne and the jump impulse and air-control factor match; OpenMW also picks weapon-group jump variants (jump<group>), which Java does not select |
| Sneak stance movement (isSneaking branches) | 255-256, 2950 | JvmMwApp Ctrl toggle + MovementRules.npcMaxSpeed; NpcMannequin idlesneak pose | DIFFERS: the stance toggle, the 0.75 speed multiplier, the Athletics run gate, and the stationary idlesneak pose are wired; directional sneak walk clips (sneakforward/back/left/right) wait on move-direction plumbing in the avatar update. Sneak detection timers live in actors.cpp, outside this ledger |
| Fall damage handling | 281-312, 2237-2273 | MovementRules.fallDamage; JvmMwApp landing tracker; ActorStats knockdown timer | DIFFERS: player landings accumulate descent while airborne and take getFallDamage with live GMSTs (MovementRules.Gmsts), fatigue softening, and the Acrobatics fall use; falls past the threshold knock the player down (timer stand-in for the animation-driven clear). NPC landings are not damaged |

Counts for this file (5 rows): PORTED 2, DIFFERS 3, SKIPPED 0, MISSING 0.
