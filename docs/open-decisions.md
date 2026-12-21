# Open decisions

Things that are waiting on a choice from the owner, plus things that are
waiting on data or on missing game systems. When you decide something,
tell me and I will move it to the decided list and wire it up.

## Waiting on you

Nothing right now. The quickload key was the last open choice (see
Decided below).

## Decided

- **Quickload keys (13 Dec 2026).** Use the original game layout: F5 is
  quicksave, F9 is quickload. The debug toggles that used those keys
  (pathgrid on F5, and the other overlay switches) moved into a debug
  window that opens with F11.

## Waiting on data or missing pieces (no decision needed from you yet)

- **Per-frame pick cost.** Pressing E and the crosshair name run a scan
  every frame. Whether that scan needs a shortcut depends on the frame
  numbers (F3, the hud line) in a busy spot. Send an F3 dump from a
  crowded view and I will check.
- **Skeleton size check. Done.** Your installed skeletons carry the
  size value (checked batch next23), so the shooting aim really
  uses it.
- **Werewolf state.** Becoming a werewolf changes stats and the model.
  That system does not exist yet, so it comes after the stats work.
- **Controller menus pin rule.** How pinned windows behave with a
  controller menu open. That menu does not exist yet.
- **Saving hidden toggles at once. Done.** Hiding a pane now writes
  to disk when you click (batch next23).
