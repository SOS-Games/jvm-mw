# Plugins and load order

Which data files load, in what order, and what wins when they
disagree. Breakdown of the **Plugins and load order** row in
[big-topics.md](big-topics.md). This is launch tooling, not gameplay.

## Where things stand

- The game loads exactly one master, `Morrowind.esm`, plus loose
  files from extra data folders configured out of band. The VFS
  mounts the BSA and the extra folders; first hit wins for loose
  files.
- No plugin file (`.esp` or additional `.esm`) is opened. Record
  conflict rules, master dependencies, and load order do not exist
  because there is nothing to order.
- Data folder configuration lives in the user's own properties,
  never committed, same rule as every asset path.

## Design

- **Plugin list is configuration.** A named, ordered list in the
  same user properties pattern the data folders already use: master
  first, then plugins in order. Nothing about the list ships in
  the repo beyond the documented shape.
- **Later wins, record by record.** Each plugin's records override
  same-id records from earlier files, field state included where
  the record kind carries it. Cell references merge by the data's
  own rules; this spec states the conflict principle, the parsing
  phases already in the reader supply the mechanics.
- **Missing masters fail loudly once.** A plugin whose master is
  absent or out of order stops launch with the plugin named, the
  same one-message style the loader already uses for a missing
  game file. Partial loading never happens silently.
- **Loose files stay first hit.** Extra folders keep today's
  first-hit behavior for loose assets. Plugin order governs ESM
  records only, and the two rules are documented side by side so
  they are never confused.

## Slices

1. The configured plugin list and multi-file record loading for the
   record kinds the reader already parses, with a headless dump
   printing merge outcome for a chosen record id.
2. Dependency checks and the fail-loud launch path.
3. A load-order screen in the launcher or menus, once the HUD
   topic's framework exists. File picking stays out of the game
   window until then.

## Controls and readouts

- `jvmmw.debug.plugins=<comma list>` overrides the configured list
  for tests, in the style of the other debug vars.
- Launch prints the resolved order once, like the existing
  `vfs extra=` lines, so a dump of startup output is the audit.

## Checks before calling it done

- Unit tests with synthetic mini-plugins: later record wins, cell
  refs merge, missing master names the plugin and stops.
- In game: a test plugin that moves one object shows the move;
  removing it from the list restores the base world; extra-folder
  loose files behave exactly as before.
- No plugin file is ever committed; fixtures are generated at
  test time.

## Non-goals

Plugin creation tools, BSA writing, load-order auto sorting,
doctor tools for dirty mods, and OpenMW cfg compatibility. The
list shape is ours; the data's own fields still win inside records.
