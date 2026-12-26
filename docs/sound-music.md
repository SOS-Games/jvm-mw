# Sound and music

Region music and ambient loops from the game's own data files.
Breakdown for the **Sound / music** row in
[big-topics.md](big-topics.md). Split into a phase before writing
Java, per that doc's rule.

## Where things stand

- No audio code exists. libGDX audio (`Gdx.audio`) is available on
  the desktop backend.
- Data files resolve through the same VFS the textures use: loose
  files under the data folders first, then `Morrowind.bsa`
  (`TestData.readBytes` reads either). Music and sound files in the
  data are mp3 and wav under `music/` and `sound/`.
- Exterior cells belong to named regions in the ESM. Interiors are
  not in a region.

## Design

A small audio package owns playback; the app only tells it where the
player is. Playback sits behind a two-method interface (play a named
track with a fade, stop) so the selection logic is testable without
a sound device, following the headless pattern used elsewhere.

- **Track files.** libGDX `Music` needs a real file, so a track is
  read from the VFS to bytes once, written to a temp file, and played
  from there. Tracks cache by VFS path. Nothing ships in the repo;
  all audio comes from the player's own data files, same rule as
  every other asset.
- **Music sets.** Each region maps to a set of tracks, the way the
  original game groups its explore music into per-area folders.
  Slicing by folder names found in the data at implementation time,
  with one shared explore set as the fallback when a region has no
  set of its own. Combat and special tracks are out of scope.
  Vanilla data has no per-region folders (one shared `music/explore/`
  set); a mod folder such as `music/bitter-coast/` is picked up
  automatically when a region of that name is supplied. Region names
  are not parsed from the ESM yet, so vanilla areas all use the
  shared set until that lands.
- **Playback.** One music voice. When a track ends, the next from the
  current set starts after a short gap. Crossing a region border
  crossfades over about three seconds. Interiors go quiet in v1.
- **Ambient loops.** Region ambient sounds loop at low volume under
  the music, one voice, same region lookups. Underwater swaps to a
  muffled gain instead of a new mix in v1.
- **Volume.** One master music gain and one ambient gain, set from
  debug vars so they can be tuned in game without a rebuild.

## Slices

1. Music streaming: VFS-to-temp loading, region sets, gapless next
   track, crossfade on region change, interior quiet. **Done**
   (shared vanilla set until regions parse).
2. Ambient loops under the music. **Done** (loops from the ambient
   wavs; the original timed them as one-shots from region data).
3. One-shot sounds only if a clear first use appears (doors are the
   obvious candidate). Footsteps need terrain-type material data and
   stay out until that exists. **Done** (doors/gates, then combat).
4. Positional one-shots. **Done**: `AudioBackend.playPositional`
   plays cached libGDX `Sound` buffers fire-and-forget with
   clamped gain/pan/pitch (pan is mono-only on the desktop
   backend; stereo sources stay centred, pitch still applies).
   `AudioBox.playOneShot(path, gain, pan, pitch)` forwards it;
   the flat overload keeps the retained-voice path. Wired:
   NPC combat plays (resolver pan/gain/swing pitch), door and
   container gate sounds and trap attempts (SOUN distance gain +
   facing pan at the ref), and pitch pass-through on the Lua and
   MWScript sound facades. Music and ambient loops stay flat on
   `Music`. Voice/`say`, footsteps, and combat stingers remain
   out (see Non-goals). Not yet verified in game.

## Controls and readouts

- `jvmmw.debug.music=0/1` and `jvmmw.debug.musicVolume`,
  `jvmmw.debug.ambientVolume` debug vars, read the same way as the
  other debug vars.
- F3 gains `music=<track name>` and `ambience=<name or ->` so a dump
  says what should be audible.
- Missing or undecodable files are silently skipped, never a crash;
  a bad track must not take the game down with it.

## Checks before calling it done

- In game: music starts outside, changes across a region border,
  stops in an interior, ambient loop audible outdoors, no hitches
  when a new track loads, silence with the debug toggle off.
- Frame time unchanged with music on (decoding is off the render
  thread in libGDX; verify no per-frame allocation in the update).
- Unit tests for region-to-set mapping and fallback with a fake file
  list; no audio device needed.

## Non-goals

Voice (`say`), combat stingers, footsteps, positional looping
sources, and any `.ess`-style audio state. Positional one-shot
playback shipped (slice 4); full 3D (listener/source positions
through OpenAL) remains out. Weather-driven audio waits for full
weather.
