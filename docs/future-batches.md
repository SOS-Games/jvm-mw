# Future parallel batches

Forward queue of slice-sized pieces that fit the batch pattern: three or
four workers in one workflow, each on disjoint files, then one integrator
wires the shared file, runs the full suite, and updates the topic docs.
History lives in the git log and the topic docs, not here.

Rules every batch keeps:

- Verify first against the upstream pin (`D:\coding\SOS-games\openmw` at
  `f4bec41`) and the current Java path. A piece that already ships is
  reported, not rebuilt.
- Workers never edit `JvmMwApp.java`; the integrator wires those hooks.
- Lua stays off and last, by owner decision ([next-topics.md](next-topics.md)).
- Pieces tagged VISUAL need a GL run to confirm; headless tests cannot
  cover them.

## Suggested batches

### Batch 10 — shipped

Merchant stock now survives cell reloads, the gold restock delay reads
the live `fBarterGoldResetDelay` GMST with the epoch timer upstream
uses, the repair picker lists only hammers with a usable unit and
spends from that unit, and cast-on-use display cost matches the firing
cost with the armed item named in the HUD. Left behind: the
insufficient-charge failure sound resolves but stays silent until SKIL
school sounds are parsed.

### Batch 11 — shipped, with two corrections

Trainer services already shipped in an earlier batch
(`TrainingRules`/`TrainingScreen`, wired end to end); the batch
verified them and left them alone. Spent plain arrows and thrown
weapons now land in the victim's loot about one hit in four
(`SpentProjectileRules`), upstream-style. The other two pieces
corrected the pitch: upstream never refuses a pickup past carry
capacity, so `EncumbranceRules` landed as a dormant seam with
behavior unchanged; and upstream has no water current or data source
for one, so `WaterCurrentRules` composes a caller vector that is zero
today. Left behind: autocalc trainers offer zeroed template skills,
and `iTrainingMod` still ignores plugin GMST overrides.

### Batch 12 — shipped, with seams left

`AIDT` fight/flee/hello now parse for creatures (NPCs already did)
with upstream blank defaults, a 7168 processing gate, and the 4096
leash kept as a Java divergence. Fleeing is rating-based for NPCs and
creatures; forced flee when an actor cannot fight is pure-tested but
unwired. Hostile actors retaliate against each other, though
line-of-sight checks are still cached against the player. Activate
packages run: walk to the ref, activate in range through the player-E
seam, end when the target is gone. The activate method block was lost
in a parallel overwrite and re-landed at integration. Left behind:
greeting-range helpers unwired, live `actors-processing-range`
settings feed, per-frame activate, and pathgrid flee destinations.

### Batch 13 — shipped, with seams left

Knockdown is a health-damage roll upstream, not fatigue-zero; both
triggers ship for actors and the player (`KnockdownRules`, live
GMSTs, fixed 2.5s stand-in duration because upstream ends the state
with the animation). Gear condition wear now runs both ways with the
unarmed-creature exemption. NPC swing, hit, block, and thrown sounds
play at distance gain; pan and pitch wait on an engine backend
surface, and bow release sounds wait on NIF `sound:` key parsing.
Hold-to-charge swing timing exists as pure rules
(`SwingTimingRules`); wiring press, release, and hit moment into
player and NPC swings is deferred — it needs anim-segment splits and
hit-key detection. Left behind: knockout loop-restart while fatigue
stays zero, critical-hit sound at NPC sites, broken-armor visuals
until avatar rebuild, and spell-damage armor wear.

### Batch 14 — crafting stations

| Piece | What |
| --- | --- |
| Spellmaking rules | Pure cost/effect validation for made-to-order spells. |
| Spellmaking screen | The station UI: pick effects, magnitude, duration, target; pay gold; learn the spell. |
| Enchanting station | Put an enchantment on an item at a table: soul gem captured, charge sized, item stamped. Charge rules already ship. |
| Alchemy station flow | Brew at a station through the shipped potion rules; the flow and screens are the missing half. |

### Batch 15 — character creation and menus

| Piece | What |
| --- | --- |
| Chargen picks | Race, class, and birthsign choice at new game, feeding the player stats and starting gear. |
| Player body race/sex | The third-person body uses the chosen race and sex instead of a cloned NPC record. |
| Load-order screen | Pick which plugins load and in what order, replacing data-folder discovery alone. |
| Paper doll | Drag equipment onto body slots in the inventory preview; the worn-body preview already renders. |

### Batch 16 — world services and map

| Piece | What |
| --- | --- |
| Creature-carrier travel | Silt-strider and boat rides through creature dialogue, priced and clocked like guild travel. |
| Detect-spell map marks | Detect-life/enemy effects leave marks on the local map. |
| Book-format journal | Journal pages typeset like book pages instead of the list layout. |
| Actor capsules | Bullet capsules for actors, replacing floor-snap placement. |

### Batch 17 — creature and projectile leftovers

| Piece | What |
| --- | --- |
| Creature school skills | Capture `NPDT` magic skills in the creature parser so casters rate schools from data, not fallbacks. |
| Bolt hit centering | Bolt impact at the exact hit point instead of the stepped swept point. |
| Trap-touch bystander flag | A trapped touch strike reports the player-bystander case upstream distinguishes. |
| Quickkeys item path | Select cast-on-use items through quickkeys, mirroring the spell quickkey path. |

## Lua batch (owner-gated, runs last)

Lua is off by default for development until the other systems land
([next-topics.md](next-topics.md)). Then, in order:

| Piece | What |
| --- | --- |
| Load-failure triage | 904 script load failures at cell (6,-11), mostly missing APIs. Group by missing API, fill the largest groups. |
| REPL contexts | `luam` / `luap` / `luag` / `luas` console contexts over the live containers. |
| `reloadlua` | Hot-reload scripts without a restart. |
| Kinematic movers | Script/Lua-driven kinematic bodies for animated mod objects; needs the Lua movers first. |

## Piece pool by system

Unbundled leftovers, ready to form new batches. Each also appears in its
topic row in [big-topics.md](big-topics.md) or [next-topics.md](next-topics.md).

### Combat and magic

- Bow and projectile sounds (draw, loose, hit) for player and NPCs.
- Arrow sticking in targets and the world, VISUAL.
- Rain and dust world particles, VISUAL. Spell-hit bursts already ship.
- Creature minor lines for mixed-range spell lists (batch 7 deferral).
- SKIL school failure sounds (parser): `MagicSchool.mFailureSound` per
  school, which un-silences the cast-on-use refusal sound from batch 10.
- Rain ripple detail level 2 and actor-caused ripple impulses
  (`WaterRipples` is still unwired), VISUAL.
- Visual confirmations left open by batches 8–9:
  rain-ripple shader boot compile, storm dome rotation direction,
  enemy throw animation. These are GL checks, not builds.

### AI, dialogue, and quests

- General MWScript flow: attached object scripts and locals beyond the
  dialogue-result subset.
- Quest stage logic helpers beyond journal stage writes.
- Dialogue service entry-point completeness (remaining services beyond
  barter, repair, travel, training).

### Rendering, world, and physics

- Sunglare: sun glare and flash. Deferred whole; needs the rain
  occlusion term first.
- Precip occlusion: rain and particles hidden behind roofs and terrain.
- NIF particle emitter playback. Blocked on parser support.
- Simple-water fallback mode (shader-off water as a setting).
- First-person depth-cleared pass with its own field of view, VISUAL.
- GPU skinning. CPU reskin per actor today; this is a renderer project.
- Postprocessing chain (AA, AO). Renderer project.
- General object occlusion. Own project; OpenMW 0.51 does not do it.
- Parked frame-rate levers in [fps-improvement.md](fps-improvement.md).

### Sound

- Voice and greetings at the actor, positional.
- Full ambient mix parity beyond region music and FX gains.

### Saves and configuration

- OpenMW save import gaps beyond the read-only v1 conversion
  (writes stay disabled by design).
- New-game reset paths that clear per-run state, audited against the
  merchant map clearing added in batch 9.

## After batch 17

The queue above drains in slices. Past it sit bigger projects that need
their own design first, plus a discovery loop that mints new slices.

Big projects, not slices:

- General scene occlusion. Own project, and upstream 0.51 does not do
  it, so parity gives no target.
- GPU skinning and the postprocessing chain (AA, AO). Renderer
  projects; CPU reskin and the plain passes ship today.
- NIF particle emitter playback. Parser support first, then playback
  slices per emitter kind.
- Precip occlusion, then sunglare. Sunglare waits on the rain
  occlusion term.
- Kinematic bodies for animated mod objects. Lua-gated, above.
- Full MWScript flow (attached scripts, locals) on the Lua VM states.
  Rolls into the Lua era rather than one batch.

Discovery loop, mints new slices forever:

- Load-failure triage and API parity sweeps against upstream. Each
  sweep produces a fresh slice list, as the earlier parity ledgers did.
- In-game confirmation backlog. Many shipped pieces await a GL or
  hands-on check (pickpocketing, rain ripples, storm dome rotation,
  enemy throw animation, sack and basket clips). Each failed check
  becomes a fix slice.
- Shared engine work in `jvm-engine` when Lua resumes (engine-lua and
  engine-3d surfaces the game binds to).

Sizing honesty: batches 10–17 are small to medium. Trainer service,
chargen picks, the spellmaking screen, and actor capsules may each
split into two slices when specced. A batch stays three or four slices
either way.

