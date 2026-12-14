# Rest and waiting

Beds, waiting in place, and time passing on purpose. Breakdown of
the **Rest and waiting** row in [big-topics.md](big-topics.md).
Depends on the clock the lighting already keeps (hour slider) and
feeds level-up, merchant restock, and jail time.

## Where things stand

- The game has an hour of day for lighting mood only. Nothing
  advances time as a simulation; there is no day counter the world
  reads.
- Beds are placeable meshes. Activating one does nothing; `E`
  knows doors, containers, and taking only.
- No actor restores health, magicka, or fatigue over time, because
  no actor has those pools yet (combat core owns them).

## Design

- **A real clock, read by everyone.** One simulation time per
  session: day count plus hour. Lighting already consumes hour;
  this spec makes it authoritative and gives the world tick a
  time source. Time advances by play, by waiting, and by resting,
  through one `advanceTime(hours)` door.
- **Waiting is time without travel.** The wait action advances the
  clock in one step, ticks actors and effects for the elapsed
  span in bulk, then resumes. NPC packages do not pathfind during
  a wait; wanderers get new destinations after, as if time passed
  between frames.
- **Resting is waiting at a bed.** Bed activation offers rest,
  owned beds always allow it, rented and wild beds follow the
  crime row's trespass answer when that lands. Rest restores pools
  per hour at rates combat core exposes, and is the only path to
  level-up in the original rules.
- **Events ride the clock.** Merchant restock checks, effect
  expiry, and jail sentences all read simulation time, so waiting
  and resting move them identically.

## Slices

1. The authoritative clock and `advanceTime`, with lighting reading
   it. Today the hour slider still drives mood; both read one value
   after this slice.
2. Wait action with bulk ticking. Prove no actor tunneling or pool
   drift across a long wait in a busy cell.
3. Bed rest with pool restore and the level-up hook, once vitals
   and leveling exist.

## Controls and readouts

- `jvmmw.debug.hour` stays the mood override for screenshots; in
  simulation mode it reports the clock instead. The implementing
  phase picks one source and deletes the other reading.
- F3 gains `day=<n> hour=<h>` next to the existing hour readout, so
  a dump shows simulation time at a glance.

## Checks before calling it done

- Unit tests: advance by days lands on the same hour, effect expiry
  during a wait matches expiry during play, rest restore rates
  clamp at pool maxima.
- In game: wait six hours at noon and see evening lighting, rest
  at a bed and wake restored, wait in a crowded cell without
  actors appearing inside walls.
- Frame time during a wait shows one bulk tick, never a replay of
  per-frame updates.

## Non-goals

Dream sequences, sleepwalking events, hunger, and day-of-week
calendar rules beyond what data checks. Weather fronts reading the
clock belong to the weather row.
