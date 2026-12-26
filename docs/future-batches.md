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
play at distance gain, pan, and swing pitch (positional audio
backend shipped on libGDX Sound; door/container and trap sounds
positional too), and bow release sounds wait on NIF `sound:` key
parsing.
Hold-to-charge swing timing exists as pure rules
(`SwingTimingRules`); wiring press, release, and hit moment into
player and NPC swings is deferred — it needs anim-segment splits and
hit-key detection. Left behind: knockout loop-restart while fatigue
stays zero, critical-hit sound at NPC sites, broken-armor visuals
until avatar rebuild, and spell-damage armor wear.

### Batch 14 — shipped, mostly already there

Spellmaking rules, screen, and dialogue service already shipped in
an earlier batch; verified end to end, nothing added. Enchanting
screen and self-enchant flow also already shipped; the batch added
`EnchantingStationRules` (eligibility matrix, gem gates) and wired
its plan so thrown/ammo creations split the gem charge per item.
Alchemy screen, potion math, and inventory entry already shipped;
the batch added `AlchemyStationRules` and wired previous-tool
retention, the NO_EFFECTS one-set spend, the plan-driven brew loop,
and fresh-potion mesh/icon fill. Upstream has no placed-station
activation for any of the three, so none was added. Left behind:
brewing while invisible does not break invisibility (no seam),
spellmaking price multiplier ignores plugin GMSTs, slider maxima
unverified against upstream layout bounds, and the settings
projectiles-enchant multiplier is hardcoded at 1.

### Batch 15 — shipped, mostly already there

Chargen picks already shipped in an earlier batch (`ChargenController`
over the race, class, birthsign, and question dialogs, with
`PlayerBuildRules` applying the build); verified end to end, with only
the missing `RACE` dispatch in the generic `EsmFile.load()` added. The
third-person body now uses the chosen race and sex (`PlayerBodyRules`
plus a `CellSceneBuilder` identity feed wired at interior load,
exterior load, walk swap, and save load; no feed or empty race falls
back to the old heuristic unchanged). The load-order screen ships:
discovery enumerates the cfg data dirs plus the test data root with
header `MAST` parsing, the screen opens from the main menu Data Files
button, and enable/order changes persist to the `[Game]` content list
in `settings.cfg`. The paper doll ships: drops onto the avatar preview
resolve to slot rects (`PaperDollRules`), clicking a worn rect
unequips, and the authoritative equip re-resolves broken and
already-worn cases at integration. Left behind: records proper still
load single-file (multi-plugin loading in saved order is future work),
the GMST merge still reads `openmw.cfg` content order directly, no
Socucius dialogue sequencing (dialogs are pushed directly), `BODY`
records still undispatched in generic `load()`, paper-doll rects map
over the whole avatar box pending a visual pass, and the count-dialog
drag route bypasses the paper doll. All four pieces are VISUAL-
unverified in a GL run.

### Batch 16 — shipped, with seams left

Travel offers now open from NPCs and creature carriers alike: the
dialogue gate reads the transport lists (`CreatureTravelRules`) and
creature dialogue opens for the travel service, with pricing and
clocking shared. Detect Animal/Enchantment/Key effects mark matching
references on the local map (`DetectMarksRules` feed). Actors near
the player carry solid hull bodies (`ActorHullRules` in
`BulletWorld`: mesh-derived cylinder or box, kinematic, removed when
far or dead) while floor placement stays raycast. Digit quickkeys
dispatch for spells and items, the F1 assignment menu assigns items
and spells, and slots persist in saves; the book-format journal
already shipped, freeing its slot. Left behind: creature dialogue
has no greeting/disposition and neutral seller pricing terms,
detect marks reuse the door diamond until per-kind glyphs land,
magic-item quickkey assignment has no picker (restored slots work),
NPC-versus-NPC hull collision does not run, and the quickkey
USE_ITEM equip sequencing for worn equippables is approximate. All
four pieces are VISUAL-unverified in a GL run.

### Batch 17 — shipped, with seams left

Creature casters now rate schools from the parsed `NPDT` magic field
instead of a flat fallback. Bolt splash centers on the exact hit
point for both actor and player impacts, with the chest center kept
as the no-point fallback. Trap touch strikes run as non-player
strikes: the player can splash as a bystander and takes no false
hostility or crime blame, while player touch casts are unchanged.
The quickkey magic dialog now also lists carried cast-on-use and
cast-once enchanted items for `MAGIC_ITEM` assignment. Left behind:
trap touch still reaches the looked-at actor rather than the
activator upstream targets, melee-enchant splash is not hit-point
centered, the magic dialog keeps feed order without icons or costs,
and all four pieces are VISUAL-unverified in a GL run.

## Lua batch (owner-gated, runs last)

Lua is off by default for development until the other systems land
([next-topics.md](next-topics.md)). Then, in order:

| Piece | What |
| --- | --- |
| Load-failure triage | 904 script load failures at cell (6,-11) with details exposed and 313 APIs bound; grouping failures by missing API and recounting on a fresh boot remain. |
| REPL contexts | `luam` / `luap` / `luag` / `luas` console contexts over the live containers; no omw/console builtin, no dispatch, and the mode setter is a no-op today. |
| `reloadlua` | End-to-end reload ships; script-data preservation, prototype-cache invalidation, and the MWScript opcode remain. |
| Kinematic movers | Platforms ship by teleporting static bodies; engine kinematic targets exist but Lua/mod movers never call them. |

## Piece pool by system

Unbundled leftovers, ready to form new batches. Each also appears in its
topic row in [big-topics.md](big-topics.md) or [next-topics.md](next-topics.md).

### Combat and magic

- Bow and projectile sounds (draw, loose, hit) for player and NPCs.
- Rain and storm particles ship as substitutes; true NIF emission remains, VISUAL. Dust has no upstream system.
- Creature minor lines for mixed-range spell lists (batch 7 deferral).
- SKIL school failure sounds: fill the school sound table with the
  synthesized failure names upstream builds; the resolver ships but
  the caller passes an empty table, so batch 10 refusals stay silent.
  No SKIL school subrecord exists upstream to parse.
- Rain ripple detail level 2 and actor-caused ripple impulses
  (`WaterRipples` is still unwired), VISUAL.
- Visual confirmations left open by batches 8–9:
  rain-ripple shader boot compile, storm dome rotation direction,
  enemy throw animation. These are GL checks, not builds.

### AI, dialogue, and quests

- General MWScript flow: attached cell scripts run per frame with
  per-ref locals; player-held inventory scripts are deferred and
  identical takeKeys share locals.

### Rendering, world, and physics

- Sunglare shipped: sunflash quad with upstream fade factors
  and occlusion-query visibility ratio (`SkyGlareRules`,
  `SunVisibility`); the full-screen glare wash (upstream
  Pass::Sunglare quad) remains.
- Precip occlusion shipped (CPU form): rain and storm spawns
  test terrain height plus a downward Bullet ray at spawn
  (`PrecipOccluder`). Particles that drift under a roof after
  spawn stay visible; upstream retests per frame via depth map.
- NIF particle remainders: colour-key curves (parser still
  discards NiColorData keys), bombs, rotation, colliders,
  spawn-on-death playback, PSys records, textured billboards,
  animated-placement follow for ambient players. Point
  playback itself shipped (see particles-effects-visuals.md).
- Simple-water fallback mode (shader-off water as a setting).
- First-person depth-cleared pass with its own field of view, VISUAL.
- GPU skinning: NPC/player shipped (uniform array + CPU
  fallback behind `jvmmw.debug.gpuSkinning`); creatures remain
  on CPU reskin.
- Postprocessing: MSAA + SSAO shipped (`jvmmw.debug.msaa`,
  `jvmmw.debug.ssao`); bloom/eye-adaptation/FXAA unbuilt,
  SSAO radius/strength untuned in game.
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

- Postprocessing chain shipped (MSAA + SSAO, both on by
  default with toggles). GPU skinning shipped for NPC/player;
  creatures remain CPU.
- NIF particle remainders above. Point playback shipped;
  the modifier family and colour curves are the next slices
  if a consumer needs them.
- Precip occlusion and sunglare shipped (CPU spawn test and
  flash quad with visibility queries). Remaining: the
  full-screen glare wash and per-frame precip retest.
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

Sizing honesty: batches 10–17 are small to medium. Actor capsules may
split into two slices when specced. A batch stays three or four slices
either way.

