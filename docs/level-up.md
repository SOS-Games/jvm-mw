# Level-up

Turning accumulated skill use into a higher level, at rest.
Breakdown of the **Level-up** row in [big-topics.md](big-topics.md).
Depends on [attributes and skills](attributes-skills.md) for the
record and on [rest and waiting](rest-waiting.md) for the gate.

## Where things stand

- No actor has a level. Nothing accumulates skill use, and resting
  does not exist as an action yet.
- Attributes and skills are specced to accumulate usage hooks
  without spending them. This spec spends them.

## Design

- **Level is derived, then stored.** Level counts major and minor
  skill gains since birth. It is stored on the character record
  once earned and never recomputed downward; effects that drain
  skills do not un-level anyone.
- **The gate is rest.** Accumulated major and minor gains are
  banked, not spent, until the player rests. Waking from rest with
  at least ten banked gains offers the level-up: choose attribute
  increases by the usual multipliers from how much each governing
  skill grew, capped per the data's rules where present.
- **Health follows endurance.** Maximum health gain per level uses
  the endurance rule the data sets; the combat core pool record
  reads the new maximum, current health unchanged by the event
  except through rest restore.
- **NPCs level by their own road.** Creatures and people from mods
  carry leveled variants in data (leveled lists already exist for
  creatures). This spec levels the player only; actor variants
  spawn as found.

## Slices

1. Usage banking and the rest gate, with level-up offered as a
   debug-confirmed event. No attribute choices yet: gains apply
   the middle multiplier as a stand-in, marked temporary.
2. The attribute choice with multipliers from governing growth,
   endurance-based health gain, and the choice screen on the HUD
   topic's framework.
3. Birthsign and class interactions from character creation data,
   proven by unit tests over synthetic records.

## Controls and readouts

- `jvmmw.debug.level=<n>` sets the player level for testing,
  recomputing nothing else; pools clamp to their maxima after.
- F3 gains `level=<n> banked=<n>` once slice 1 lands, so a dump
  shows progress toward the next gate.

## Checks before calling it done

- Unit tests: gains below ten never level, rest with ten levels
  exactly once, multipliers cap as data says, health maximum rises
  without healing.
- In game: train major skills, rest, level up, and see readings
  change in trading and combat; rest without gains offers nothing.
- No level event fires during play, only waking from rest.

## Non-goals

Level scaling of the world (leveled lists already spawn as data
says), prestige or titles beyond the level number, and NPC
leveling. Attribute values themselves belong to the previous spec.
