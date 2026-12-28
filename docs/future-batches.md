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
today. Left behind: `iTrainingMod` still ignores plugin GMST
overrides. (Autocalc trainer skills shipped in Batch U below.)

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
greeting-range helpers unwired and pathgrid flee destinations.
(The live settings feed and per-frame activate shipped in Batch U.)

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
detect marks plot per-kind procedural glyphs (real DDS icons still
to load; Batch U),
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

### Armor/knockout/GMST batch — shipped

Broken worn armor refreshes dressing immediately, knockout pose
loops while fatigue stays zero, forced flee wired with upstream
conditions. Melee-enchant area lines splash around the hit point
(chest fallback; no tracked contact point on melee paths).
Spellmaking, buying, and training prices read live GMSTs;
the projectiles-enchant multiplier reads the Game setting
(default 0, catalog-registered); a ready brew breaks
invisibility. Premise correction: upstream does not wear armor
from spell damage, so no spell-wear entry was added.

### Sounds batch — shipped

School failure sounds (synthesized per-school table wired at the
cast-on-use refusal), critical-hit sounds at both player strike
sites (melee and ranged, upstream attacker==player gates), bolt
hit sounds from effect hit fields at the impact point, and player
weapon equip/sheathe sounds by weapon type. Bowstring draw/loose
sounds have no record source upstream — they ride KF `sound:`
text keys, which are not dispatched yet (next slice below). No
proximity greeting trigger exists, so the greeting-range helpers
remain unwired until a greeting system is built.

### Batch U — shipped, with seams left

Live `actors processing range` (INT 3584..7168, read per gate
evaluation, catalogued on the Gameplay tab), per-frame activate
packages (the once-per-arrival latch is gone; upstream refires
every frame in range), autocalc trainer skill derivation
(class/race/level formula, round-half-even), per-kind detect
glyphs on the local map (procedural silhouettes; the DDS icons
are named in `DetectMarksRules.iconTexture`), the full-screen
`Pass::Sunglare` wash after present (identity-camera quad,
emission colour, no texture upstream), and actor water-ripple
impulses fed and ticked every water draw. Left behind: trainer
values are bases (upstream default reads modified values); the
wash and glyphs are VISUAL-unverified. (Actor impulse visibility
shipped in Batch V.)

### Batch V — shipped, with seams left

The water shader now consumes actor ripple impulses: the latest
tick's triples upload as `u_actorRipples[32]` and `WATER_FRAG`
draws `u_time`-phased rings on the wave normal and specular
(upstream reads a persistent RipplesSurface RTT instead; ours
re-reads the parked tick while actors wade). Rain ripple detail
level 2 stays behind: upstream is three extra shader layers, not
a rules change. Trap touch lines now land on the activator
(`TrapTouchRules.decideTrapTouch`; the app routes player
activators through `applyPlayerSpell` and NPC activators through
`touchStrike` by ref), and `AiActivate` threads the actor ref
through `RefActivator`. NPC autocalc stats derive upstream-style
(`TrainingRules.autocalcAttributes`/`autocalcStats`: race-by-sex
base, favored and spec bonuses, governing-skill level scaling,
health multiplier, magicka/fatigue pools) and seed at spawn for
autocalc NPCs only. Left behind: area touch lines do not splash
bystanders around a player activator yet; the range-0 self arm
still lands on the player (upstream: the trap source); autocalc
combat snapshot rolls keep their 40/20/10 fallbacks; the water
rings are VISUAL-unverified.

### Batch W — shipped, with seams left

Rain ripple detail 2 ships behind the bound `Water/rain ripple
detail` setting (INT 0..2, default 1): three dense layers added
to the unchanged detail-1 base in `WATER_FRAG`, gated by the
`u_rainRippleDetail` uniform read live from `DebugVars` (upstream
injects a compile-time define instead). Detail 0's ring-only
branch stays unimplemented. The creature minor-lines premise was
partly false: upstream rates every spell with no distance input
and only then sets combat range from the pick's bits, so there is
no range-band preference to add; the live rating-only path
already matches. The correction that did land is in the dormant
`CreatureCast.choose` seam: band eligibility now tests full
rangeTypes bitfield membership instead of primary-delivery
equality, so a mixed-range spell counts in every band it carries
a line for. Plugin LTEX deletes now erase the flat compat map
per index, mirroring the SKIL/MGEF merge. Left behind: `WATER_FRAG`
detail-2 compilation is VISUAL-unverified, and `CreatureCast.choose`
stays unwired by design (upstream has no band re-pick).

### Batch X — shipped, with seams left

Simple-water fallback ships behind the bound `Water/simple water`
setting: upstream `[Water] shader=false` selects an unlit
transparent material (alpha 0.75, fog through generic shaders),
and ours draws the water mesh with a minimal unlit program plus
the normal fog tail, fail-open back to the full shader. Our flat
colour omits upstream's animated surface flipbook. Vampire NPC
heads: placed NPC builds now pass the vampire flag computed from
the record's permanent spell-store grants (`PlayerBodyRules.
isVampireNpc`; werewolf races excluded, unknown state fails open
to the normal head); a live in-place swap on later grants stays
deferred. Magic dialogs: used-effect rows now show the MGEF icon
and a per-line cost split (`SpellMakingRules.iconPath`,
`lineCostContributions`) — icons are upstream; per-line costs are
derived here because upstream shows totals only. Left behind: the
simple-water program and dialog icons are VISUAL-unverified, and
simple-water frames still fill the reflection/refraction
targets (the weak-hardware saving is only partial).

### Batch Y — shipped, with seams left

KF `sound:` text-key dispatch now plays during animation advance
for NPCs and the player avatar (retention already existed;
`KfFile.crossedSoundIds` windows fire through a raw-id positional
play at the actor, loop-wrap included). The segment-begin burst
at an exact segment start is not wired. Quickkey `USE_ITEM`
sequencing now matches upstream: a worn equippable is a silent
no-op, a refused equip consumes nothing, and a landed equip is
the use (no remove-and-re-add churn). Ring cycle-shift on full
ring slots and partial-equip excess unequip remain unmodeled.
Werewolf NPC meshes at build time mirror upstream form swaps:
wolf skeleton skin first, custom model ignored, WerewolfHead and
WerewolfHair bodyparts, no racial skins; the player form gets the
same meshes through the existing identity seam. A runtime
transform re-dress for placed NPCs is not wired. Left behind:
`soundgen:` dispatch, and werewolf bodypart existence is
fail-open until real ESM data confirms the ids.

### Batch Z — shipped, with seams left

The bow NIF-sound premise was false: upstream has no separate
weapon-NIF sound channel (one winning animation source per group,
keys only from its KF), and shipped bow NIFs carry no text keys
at all — the release sounds live in `xbase_anim.kf` and already
fire through Batch Y dispatch. One real gap did surface and
landed: the segment-begin burst, so a key exactly at a segment
start (bowshoot at release start) fires when the segment begins.
The werewolf overlay ships in the HUD: fullscreen fader gated on
player werewolf form and the bound `GUI/werewolf overlay` setting
(default on), fail-open without the Bloodmoon texture. Debug
probes now read merged content: disk-loading probes go through
`ProbeContent`, bound to the merged load and its live reloads,
failing open to the old single-file read when unbound. Left
behind: the headless `DebugCli` path stays single-file until
merged discovery is bound there; overlay pixels are
VISUAL-unverified.

### Batch AA — shipped, with seams left

Hostile-versus-hostile LOS is per-target now: the cache slot keys
by target identity (null = player), a switch refreshes
immediately on the upstream 0.5s cadence, and combat callers
raycast to the actual foe. Player-sense behavior is unchanged.
Awareness rolls for actor-versus-actor senses remain
player-coupled (pre-existing). Groundcover and avatar caches now
carry content stamps: a stale groundcover store rebuilds in
place on the next exterior load, the inventory preview avatar
drops and reseeds at the reload swap, and the GPU/part caches
record the generation without clearing (their path keys are
load-order invariant). Wolf sounds: the transform itself is
silent upstream; the real sounds are the WolfEquip one-shot on
weapon-type change while werewolf (wired for player and NPCs)
and the WolfRun loop while running unarmed — the loop lifecycle
needs voice management and stays in the pool.

### Batch AB — shipped, with seams left

Swing timing is wired for both sides: NPC swings run the full
wind-up, release, hit-key, and follow segments at weapon speed
with the sampled strength, and the player swing now charges on
hold and strikes at the hit key with the sampled strength
instead of a flat 1.0 at press. Reach is gated at swing start
only (upstream re-checks at prepareHit; not ported). The vampire
contraction particle premise was false: upstream plays no
particle at the vampirism edge (rebuild only), and the generic
per-effect hit particle already covers first application.
Projectile silver ships: silver projectiles multiply werewolf
victim damage in upstream order (after normal-weapon resist,
before the knockout multiplier), through the new 10-arg
`resolveRanged`. Left behind: timing feel is headless-verified
only, and projectile silver does not feed armor wear.

### Batch AC — shipped, with seams left

Pathgrid flee destinations ship the upstream pick: a uniform
roll over every point in the closest node's connected component
(no farthest-node scoring exists upstream), held until arrival;
the blind straight-line run remains the no-pathgrid and
pure-water fallback. New-game reset: the audit found merchant
clearing was save-load only, and per-run state leaked across a
second chargen (latent until return-to-menu lands). Both reset
groups are wired (run-state maps, player stats/spells/inventory,
calendar and script globals reseeded), plus a save-load
`stolenRegistry` clear found in passing. NiColorData keys are
retained by the parser (times, RGBA, tangents, TCB generated
tangents; fail-open on malformed curves); playback is the next
slice. Left behind: new-game clears take full effect only with
a census-cell reload; colour playback needs the particle color
binding and a Vec4 interpolation entry point.

### Batch AD — shipped, with seams left

Particle bombs ship as the force modifier they are upstream
(NiParticleBomb, not an emitter): retained specs play in burst
step and in the ambient player, windowed by start time and
duration. The proximity greeting trigger is wired end to end:
0.25s polls, hello range from AIDT times the greet multiplier,
two qualifying polls dispatch the hello line through the existing
say path, with upstream reset semantics. Footsteps ship as a
pure resolution layer plus dispatch in the KF advance: strides
are `soundgen:` text keys resolved by ground condition and boots
weight class (no surface materials upstream), positional for
NPCs and the avatar. Creature footsteps stay silent until
SOUND_GEN rows are parsed, and run-stance/water-depth splits are
approximated. Left behind: greeting turn-to-player between polls
and GMST-fed greet values are not wired; bomb and footstep
playback are VISUAL-unverified.

### Batch AE — shipped, with seams left

Colour-key playback: bound `NiColorData` curves now evaluate
(alpha split out, upstream affector math) with constant, linear,
quadratic, and TCB interpolation, and ambient particles re-tint
mid-life only on quantized colour change. Ambient particle
players follow animated placements: emission re-anchors from the
holder node's current transform each frame while live particles
keep world-space trajectories (upstream default mode). Bloom
ships as an LDR adaptation of the upstream omwfx bloom shader
(bright pass, separable blur, additive composite) behind bound
Video settings, fail-open like SSAO. Left behind: `RELATIVE_RF`
particle systems are not glued to their node; bloom and colour
playback are VISUAL-unverified, and bloom taps the pre-AO frame
on the composite path.

### Batch AF — shipped, with seams left

Creature GPU skinning: creature instances now attach the same
skin buffers as NPCs and feed each tick behind the existing
flag; over-cap or failed skins keep the CPU reskin, and flag-off
builds are unchanged. Precipitation occlusion retests live
particles (new XZ column or every 30 frames, budgeted per
emitter) and kills drops that wrap under roofs; the flag-off
spawn-only path is byte-identical. Socucius sequencing:
script-driven `Enable*Menu` advances now bank completions and
spawn chargen dialogs in feed order, and MWScript ticks during
chargen so the ESM intro scripts can sequence. Left behind: the
quiz question feed is still pre-rolled once instead of lazily
per question; creature skinning and the script-paced intro are
VISUAL-unverified.

### Batch AG — shipped, with seams left

Textured billboards for burst particles: textured definitions
draw camera-facing tinted quads (octahedron fallback without a
resolved texture); ambient-player particles still draw
tinted octahedra. Eye adaptation ships behind bound Video
settings (default on): smoothed tile-average exposure tap on
the resolved scene color, fail-open to exposure 1.0. WolfRun
loops end to end: a keyed loop lifecycle in the audio box, the
player want per frame, and positional NPC wants through a new
loop sink; transform-off stops (upstream leaks it). Left behind:
`RELATIVE_RF` particles, ambient billboards, and all three
visuals are VISUAL-unverified; eye defaults may want tuning
after sighting.

### Batch AH — shipped, with seams left

Creature talk: a living, not-knocked creature now opens dialogue on
activation regardless of travel service, with the upstream greeting
search over a creature speaker state (own-id INFO terms, derived
disposition hidden, NPC-guarded writes). Creature barter still never
opens, so the neutral seller pricing remainder stays in the pool.
Grass instanced draws: groundcover bake emits one instanced batch
per model and tile submesh behind a fail-open gate (morph and skin
templates keep the merged draw), drawn through a dedicated instanced
cutout program whose carrier box unions every placed instance for
culling. Chargen quiz rolls lazily per question from the shared
combat source, so interleaved draws shift only later questions.
Left behind: grass wind, shadow casting, and reflection pieces plus
batch eviction on cell unload; the instanced GL draw is
VISUAL-unverified until a GL run confirms divisor state.

### Batch AI — shipped, with seams left

NPC-versus-NPC hull collision: path steps now clip against every
other living actor hull already computed in the cell, with the
upstream contact stop, margin backoff, and tangent slide; pairs
whose hulls are not yet computed (beyond the near-player range)
pass through. Positional voice: dialogue and script Say lines play
their INFO sound file at the actor over the voice GMST ranges
instead of being looked up as SOUN records (they were silent);
the player flattens to 2D, and the dialogue-open greeting voice
stays unplayed as upstream. Grass batches now evict by model and
tile prefix when the cell builder disposes, so instanced buffers
no longer leak across cell loads. Left behind: voice-type volume
folding and per-actor voice interruption; hulls computed on demand
for far pairs; all three are VISUAL-unverified in a GL run.

### Batch AJ — shipped, with seams left

Creature barter opens: the Barter row now trades with creature
merchants at base price (haggle rejected), stock from the live
creature store or a template-seeded fallback, and gold settled
against the NPDT gold pool with timed restock at dialogue open
(the creature record now parses its trailing gold int). Ambient
mix: weather ambient and rain loops follow the upstream
transition dip, region SNAM one-shots fire on the environmental
timer, and the underwater loop plays by immersion; the legacy
keyword wind loop is retired. Spawn-on-death playback was
premise-false: the pin parses generation-spawn fields but never
plays them, and actor death spawns no effect, so the comments now
record the pin-faithful no-spawn decision. Left behind: the
near-water loop (terrain-grid sampling), voice-type volume, and
all of it VISUAL-unverified until a GL run.

### Batch AK — shipped, with seams left

Colliders: static mesh colliders already shipped end to end, so
the true gaps closed were the named Bounding Box resolution
(extents plus center, first-match stop) feeding actor hull shape
picks, inactive collision-switch subtrees contributing nothing,
and NiFltAnimationNode collision taking its first child. Rotation
modifiers closed premise-false: the pin parses them but the
loader branch is an explicit no-op, so retention stays
presence-only (the modifier/collider chain split stays open). The
near-water loop now samples the terrain grid inside the outdoor
tolerance and plays by submerged-point share. Left behind: hull
body center-offset posing, NCC-camera and AvoidNode body routing,
skinned-geometry collision shapes; all VISUAL-unverified.

### Batch AL — shipped, with seams left

Grass wind: the instanced vertex shader now displaces by world
position and time under the weather wind speed, stomps flat near
the player (mode/intensity debug settings, off by default), and
fades by euclidean depth to the rendering distance; zero wind and
unwired fade keep the previous still look, and shadow depth does
not yet displace. MWScript flow: attached scripts already ran per
frame with per-ref locals, so the true gaps closed were
player-held inventory scripts ticking per frame (locals survive
cell changes, forgotten only on removal) and host caches
reconfiguring when a ref's script changes. Save import: faction
reputation (FARE) now converts instead of being read and dropped.
Left behind: grass shadow casting and reflection, cell-qualified
locals keys, the save families beyond PLAY/GLOB/JOUR/WTHR, and
everything VISUAL-unverified until a GL run.

### Batch AM — shipped, with seams left

Grass shadow casting closed faithful: the pin's groundcover
nodes set castShadow false and shadow maps take no groundcover
casters at all, so the existing skip stands (depth wind parity
stays open). Grass reflection: the pass collection gates are now
one predicate matching upstream — transparent and far meshes
always skip, groundcover joins the mirror only at reflection
detail 5 (default 2, so the shipped look is unchanged). Hull
center posing: Hull carries the scaled Bounding Box center, hull
bodies pose with that offset, and the creature box path now
applies the record scale as upstream does. Left behind: NCC-camera
and AvoidNode body routing, skinned-geometry collision shapes,
depth wind parity; all VISUAL-unverified until a GL run.

### Batch AN — shipped, with seams left

MWScript remainders: locals are now cell-qualified (identical
takeKeys in different cells no longer share locals), and ticking
honors the scripts-enabled toggle plus the upstream pause rule
(paused alone still ticks; paused in the main menu does not).
Save import converts QUES quest stages (the SSCR pool wording was
wrong: saved script state is GSCR). Collider routing: NCC files
and empty root collision nodes classify as camera-only, NC as
visual-only, AvoidNode triangles collect separately, and the
camera pull-in query uses the camera mask. Left behind: recast
avoid-area consumption, skinned-geometry collision shapes, the
remaining save families, and the Lua era below. The slice pool
is now drained.

### Batch AO — Lua era opens (still off by default)

MWScript init is decoupled from the Lua gate: with Lua off the
script host previously never started, and scripts now tick
(upstream MWScript never touches Lua states; the Lua bridge is
data-only locals exposure, modeled as a dormant dispatch seam).
Kinematic bodies: upstream placed objects never get kinematic
bodies (teleport re-pose only, as here); the true gap is animated
compound shapes, so motion classification rules landed and the
bake delegates to them. Discovery sweep fixed SNDG parsing:
creature SOUND_GEN rows now load and creature KF sounds resolve
(they were silent). Left behind: animated compound shapes and
re-pose skip, DOOR sounds, and the sweep-minted small slices in
the pool below.

### Batch AP — shipped, with seams left

Collision followers now skip re-pose and AABB updates when the
pose is unchanged (exact-equality gate, fail-open), and animated
meshes are flagged at bake with per-geometry slices retained
(tris byte-identical). DOOR records parse their SNAM/ANAM sounds
and play positionally at activation, before the swing. Left
behind: compound-shape cooking and per-step child re-pose,
teleport-door non-positional playback, door start-offset/fade
(backend lacks both), and the remaining pool below.

### Batch AQ — shipped, with seams left

Save import converts DIAS dialogue state (known topics plus
changed faction reactions, merged with JOUR). Plugin GMST
walking applies DELE erasures mirroring the main parser (a
deliberate local divergence: upstream GMST records cannot be
deleted) and counts partial files in the result and logs.
AvoidNode triangles now ride separate recast snaps through
snapshot, live append, disable removal, and rebake enqueue.
Left behind: NavmeshBaker blocked-area stamping (its input
provider has no per-triangle area channel), skinned-geometry
collision shapes, and the remaining pool below.

### Batch AR — shipped, with seams left

Animated meshes now cook true compound shapes (one child per
baked geometry slice, fail-open to flat cooking); LAND records
retain DATA flags plus VNML/VCLR byte arrays (terrain shading
stays VHGT-derived by design); save import converts GSCR global
script state (locals blobs included, content-file remapping of
targets deferred). Left behind: per-step child re-pose with
node-path retention, terrain consumption of authored normals,
and the remaining pool below.

### Batch AS — shipped, with seams left

Animated collision children re-pose per step (exact-change gate,
delta in baked root space) with record-index node stamps
preferred over name resolution; save import converts CSTA
disabled refs and placed locks (deleted/spawned/moved refs,
water level, respawn timers, and fog have no sinks yet); content
loading tracks unknown subrecords in strict mode (lenient
parsing unchanged, counts logged, SNDG/placeable/LAND readers
wired). Left behind: non-uniform child scale fidelity, the
remaining reader families for strict notes, CSTA sink remainders,
and the pool below.

### Batch BV — shipped, with seams left

The dialogue window resizes like upstream: dragging the
border re-typesets the conversation at the new width and the
topic list takes the grown height (Goodbye now anchors at
the column bottom at packed size too). Barter lists reflow
into a grown frame with an explicit column budget; the
single-grid ItemView upstream uses stays deferred because
the app drives barter by priced rows. The companion window
adopted border resize with persisted rects. Exterior marks
gained a pure worldspace re-derivation helper; it activates
when content exposes a cell parent worldspace. Left behind:
barter ItemView migration, alchemy/settings/debug resize
adoption, non-default worldspace end to end, and the pool
below.

### Batch BU — shipped, with seams left

Moved corpses come back dead: a ref that changed cells now
restores its death flag and time of death from the source-cell
stamp at load, so the respawn pass fires on it like any placed
corpse. Inventory-held leveled markers turned out to carry no
usable identity upstream (no pose is saved for held refs), so
the converter now skips their SPAW/RESP tail exactly instead
of breaking the item boundary. The journal remembers its
grown size across sessions, the stats fallback re-shows at
the grown size, and the container window adopted border
resize with a grid that reflows into the grown frame (its
buttons sit closer to the upstream bottom-right than before).
Left behind: dialogue and barter resize (both need layout
rework first), the exterior Mark worldspace, and the pool
below.

### Batch BT — shipped, with seams left

Converted saves now bring their Mark and their leveled spawns:
the converter reads the player MARK position and the per-marker
SPAW/RESP state, the levlist rows ride the native v21 tail so a
native re-save keeps them, and the respawn pass feeds the saved
mSpawn into its decision instead of a literal false. A respawn
also finishes the job upstream does: the actor returns to its
placement pose with packages re-armed, an NPC inventory re-rolls
from its template, and the actor's cached script locals are
forgotten. The book pitch question closed on paper: upstream
line height and our measurer pitch are both the GUI font size,
so the extra-height candidate stays zero. The stats and spells
windows adopted resize drags like the map and inventory before
them. Left behind: moved-in dead stamps, SPAW/RESP on
inventory-held refs, the exterior Mark worldspace, resize
adoption for the remaining windows, and the pool below.

### Batch BS — shipped, with seams left

Converted saves now remember the dead: the converter captures
per-ref AFLG/DTIM death stamps into the remainders (v20 tail,
after the marked-position tail), placement restores dead
actors with their stamps, and the actor pass respawns or
clears them after a load. Leveled-list markers got their
respawn branch (spawn flips on missing/zero counts without a
clock, waits the shorter corpse delay when spawned-dead) and
moved-here actors their clear-only branch, with stats/effects
reset on respawn; the moved set stays unwired until origin
coverage exists. The mark persists: player saves carry it
(v20), loads drop marks whose cell is gone, and Recall
teleports to the mark through the existing door machinery.
Window borders finally receive hits on uncovered strips
(engine frame hit routing), and the map window adopted
resize drags with persisted rects. Left behind: converter
PLAY MARK population, SPAW/RESP capture, moved-dead restore,
script-reset wiring on respawn, resize adoption elsewhere,
and the pool below.

### Batch BR — shipped, with seams left

The actor respawn pass went live: NPC and creature records
carry their header flags, kills stamp the time of death from
the game clock through a builder seam, and the pass prefers
actor stamps and reads the real persistent flag, so respawn
and corpse clearing fire in game. The Mark spell now marks:
casting Mark stores the position on the player (player target
only, teleporting always enabled here) and the local map plots
the smark glyph when the marked worldspace matches the active
cell, fed on every map refresh. The walk swap spread landed:
kept-tile commit and leaving-collision removal pump across
frames behind the hitch-smooth gate (the old root renders
while kept children move; removal and dispose finish in a
deferred pump), gate-off identical to legacy. The inventory
adopted resize-by-edge drags and hover cursors (full grown
layout, rect persisted), suppressed during item drags.
Left behind: DTIM save capture and dead-state restore, the
levlist/moved-here respawn branches, Mark save persistence and
Recall, border hit coverage on touchable-children windows,
and the pool below.

### Batch BQ — shipped, with seams left

Actors gained their respawn pass: the ungated sibling of the
container pass decides respawn and corpse clearing from the
per-kind record flags and corpse delays (72h GMST defaults,
inclusive due boundaries), live-wired at cell load next to the
container call. It stays inert until death stamps exist,
because Java tracks no time of death yet, and persistent
actors clear as non-persistent until records grow the flag.
Adjusted ref numbers now retain the upstream way in both
branches: parent-slot refs mask to 24 bits, addition refs keep
their index verbatim including the top byte, with an
end-to-end regression through the Lua registry. Windows grew
the resize groundwork: the engine chrome knows edge zones,
drag deltas, and min/view clamps; the journal adopts it
(grow-only above packed size, hover suppressed during item
drags) and shows the matching cursors. The mapwindow deep
ledger was recounted row by row against the pin (detection
markers PORTED, marked-position PARTIAL, no MISSING rows).
Left behind: death stamps and the persistent flag, marked-
position plotting, resize adoption beyond the journal, and
the pool below.

### Batch BP — shipped, with seams left

Bink videos now have sound: an audio decoder ported from
FFmpeg's binkaudio (both the RDFT and DCT variants) matches
FFmpeg PCM to under a sample on the vanilla and HD intros, and
the video widget streams it through the audio device loosely
synced to the frame clock, dropping backlog instead of drifting.
Book buttons took their upstream art: Take/Prev/Next/Close load
the tx_menubook idle/over/pressed plates (with the next strip
cropped the upstream way) and fall back to text buttons per
button when art is missing. Converted-save scene bodies
finished their remainders: exterior fog textures decode and
merge at snapshot apply, spawned and moved refs resolve
levelled creatures too, moved refs join through the same
owner-gated append spawned refs use, and CSTA suppression plus
remainders now seed before the snapshot cell loads so the
first load already sees saved water, spawns, and respawns.
Static single-file readers retain adjusted ref owners per cell
the way a one-file load does. Left behind: audible-device
confirmation, the book pitch A/B, actor respawn's missing pass
site, the masked-vs-verbatim refnum nuance, and the pool below.

### Batch BO — shipped, with seams left

The journal now fits the smallest stage: its book, index, and
topic/quest bodies shrink like barter's (floors under the design
heights, expand propagation from a clamped window), mode
switches recenter on the last stage size instead of the live one,
and containment probes cover 640x480 plus a short-stage case.
Books gained a production image provider: formatter images load
through the menu texture path (VFS-corrected, cached, DDS
fallback) and paint at markup size instead of caption boxes,
and book pages render the measurer's own wrapped lines at the
pitch pagination split on, so breaks match measurement by
construction. The resize-cursor border mapping upstream skins
use is now a tested pure function, with hover deliberately
unwired because our windows only move, never resize. The mwgui
parity ledger was recounted against current code (video widget
PARTIAL with audio/aspect gaps named, keyboard navigation
PORTED, no MISSING rows left). Left behind: book button art,
the in-game pitch check, resize hover waiting on an edge-resize
drag, video audio, and the pool below.

### Batch BN — shipped, with seams left

The loader now remembers each merged object's adjusted
reference number — the exact owner file and index it was
merged under — so the app can fill the live name index at
save-load time with correct owners instead of guesses.
Addressed Lua events after a converted save now resolve
through all three tiers: saved state first, converter
identity second, and the live index third, which covers
plain untouched objects for the first time. Skinned draws
use their partition connectivity when a mesh carries it:
the stored indices are already global, strips become
triangles the upstream way, and meshes without partitions
draw exactly as before; skins over the bone limit and
partition-only meshes with almost no plain triangles still
wait. Particles inherit alpha settings from their parent
nodes too, independently of texture inheritance, so the
ancestor walk now covers texture, flipbook, and alpha.
Left behind: the walk-swap spread, partitioned-draw
remainders, and the pool below.

### Batch BM — shipped, with seams left

Particles now inherit texture and flipbook settings from
their parent nodes when they carry none of their own, the
way upstream applies node properties down the tree before
particle handling; the nearest ancestor with a texturing
property wins, and a particle with its own property (even an
empty one) keeps ignoring ancestors exactly as before. Alpha
settings do not inherit yet. Skin weight extraction now
honours skin partitions: each vertex only blends bones its
partition allows, on top of the existing top-four rule; the
partition weight numbers themselves stay unused, matching
upstream, which reads influences from the skin data only.
Drawing partitioned connectivity is still owed. The live
object-name index for addressed events is built and tested:
a registry-side map from saved reference numbers to object
keys, deleted objects excluded and disabled ones included,
ready to sit behind the decoded and fallback rows. Wiring it
into the running app waits on the loader retaining each
merged reference's adjusted owner file — guessed owners
would misroute events, so that slice comes first. Left
behind: the index wiring, partitioned draws, particle alpha
inheritance, the walk-swap spread, and the pool below.

### Batch BL — shipped, with seams left

The active-ring flush now chunks under the hitch gate too,
the same way the far flush learned to in BK: placements
append into retained groups inside the slice budget, merged
chunks emit in the legacy order, and hiding the originals
happens only after their replacement is fully built, so a
yielded flush never shows both copies at once (an overflow
chunk built mid-append is the one deliberate exception). Left
behind on this lever: the walk-swap spread. Particle meshes
built outside the normal model path now carry their flipbook
animation as well: the definition keeps the source texture
list, the player octahedra and burst billboards attach it,
and meshes with no flip source stay exactly as before.
Addressed Lua events after a converted save load now also
reach objects that had no saved Lua state, using the identity
the converter already retained (spawned and moved objects,
script locals); upstream queues every addressed event and
drops it only if no script has attached by delivery time,
which the host already mirrors. Plain untouched objects
still have no name to resolve and keep skipping. Left
behind: the walk-swap spread, full coverage for untouched
objects, and the pool below.

### Batch BK — shipped, with seams left

The far flush now chunks under the hitch gate: placements
append one at a time inside the slice budget and the grouped
meshes emit only once every placement is in, so a pre-empted
flush resumes exactly where it stopped — same meshes, same
order — while the gate-off path stays the legacy single shot.
The active-ring flush stays single-shot for now: its chunked
form needs retained group state and a strip-after-emit reorder
the far flush did not need, so it waits for its own slice.
Skinned line meshes render through both skinning paths (the
line index pairs ride the existing per-vertex skinning, and
the draw primitive follows the geometry), so rigged wireframe
overlays move with their bones. Merged far and active chunks
now keep their flip animation: the merge signature separates
meshes whose flip settings differ and the copy carries the
flip fields across, matching the upstream rule that only
geometries sharing one animation may merge. Left behind: the
chunked active flush, the walk-swap spread, and the pool below.
Particle flip attach still has no seam (the particle builders
synthesize their meshes without source controllers), and the
skinned-line draw plus merged flip swap await a visual check.

### Batch BJ — shipped, with seams left

Hitch smoothing phase two: the prep stage splits into
resumable substages with budget checks between them, the water
mesh upload defers into the first budgeted slice, and the
unbounded collision-attach branch gains the same capped,
resumable fill as its sibling — all behind the same gate, all
byte-identical when off. Flip controllers now animate: the
time-controller base is retained, texture lists resolve through
the controller chain, and the diffuse texture swaps per frame
by the upstream delta/index math (merged meshes keep their
bind-time picture; GL swap owed a visual check). Benign
activators join the active-ring merge — hidden carriers keep
their pick boxes, so activation still works; scripted activators
and beds stay individual. Left behind: chunked flushes, the
walk-swap spread, and the pool below.

### Batch BI — shipped, with seams left

Addressed Lua events now find their targets after a converted
save loads: a resolver over the decoded per-object script
holder maps saved reference numbers to object keys (player
included), wired at the restore site; refs without saved Lua
state still skip, documented. Hitch smoothing (lever 3) landed
as rules plus pre-unit admission in the cell builder behind
`jvmmw.debug.hitchSmooth` (default off): a unit whose predicted
cost would overrun the slice budget waits for the next slice,
while the first unit always runs; the app's boot/play budgets
now single-source from the same constants. Line meshes render:
NiLines geometries upload as line primitives with merge and
decimation guards (skinned lines keep prior dropped behaviour;
GL draw owed). Left behind: lever-3 unbounded seams, activator
merging, the flip controller, and the pool below.

### Batch BH — shipped, with seams left

Converted saves now place spawned and moved objects outdoors
too: appended refs parent to the land tile covering their saved
position and read active there (far-ring owners keep the
visual-only far routing; refs outside the loaded grid skip).
The app's interior-only guard is lifted. Static merging grew
one ring inward behind `jvmmw.debug.mergeActiveStatics`
(default off): plain static placements on the outermost active
ring bake into per-tile chunks at full geometry, with collision
and lights untouched via meshless carriers; activators and all
interactive objects stay individual. Alternate-frame reflection
landed behind `jvmmw.debug.reflectionAlternateFrame` (default
off): the mirror renders on even frames and is reused on odd
frames, with forced refreshes on resize or water re-entry.
Left behind: lever 3, activator merging, the addressed-event
resolver, and the pool below.

### Batch BG — shipped, with seams left

The stride-8 far-land tier is engaged: tiles carry a tier
(fine / coarse-4 / coarse-8 by ring), slot v2 is live, and the
tile-reuse check compares tiers — inert at default view
distance, where every tile stays fine exactly as before.
The Lua reference-number generator has a runtime owner
(`LuaRefNumGeneratorHolder`), registered with the host so
converted saves seed it and native saves re-emit the slot.
Saved Lua timers re-arm on load (absolute simulation/game
times, callback-by-name firing while unpaused) and queued
events redeliver — global events directly, addressed events
only where a destination resolver can name the target (the
app passes none yet). Live `openmw.async` timer creation
remains impossible host-side (Lua functions cannot cross into
Java) and is documented as such. Left behind: exterior
placement, alternate-frame reflection, and the pool below.

### Batch BF — shipped, with seams left

Converted saves now place their spawned objects in interior
cells: synthesized refs join the loaded cell before placement,
with deleted duplicates excluded and re-appends idempotent.
Moved objects resolve through the same path — retained bodies
directly, the rest via a source-cell ESM lookup (the app loads
the source cell and matches by reference number); unresolved
entries stay out, fail-open. Exterior placement remains gated
off: appended refs sit past the tile ranges and read as
inactive until tile parenting learns to route them by position.
Particles now bounce off their collision planes and spheres
with the model's bounce factor (upstream bounce-only semantics;
spawn/die-on-collision stay parsed-but-unplayed, as upstream).
Left behind: exterior placement, the pool below.

### Batch BE — shipped, with seams left

The container respawn pass is wired: at each cell load, flagged
containers the player has opened are emptied back to their
template contents once enough in-game months have passed
(stamp-first, upstream order; the app supplies the calendar
clock and the months game-setting). Particle systems now use
embedded model-file pictures through the same decoder as static
meshes (external file first, embedded second, blank fallback
last — the upstream order). Quarter-resolution water reflection
landed behind `jvmmw.debug.reflectionQuarter` (default off;
half resolution unchanged when off, shot protocol owed before
enabling). Left behind: alternate-frame reflection, container
script removal (no Java surface), and the pool below.

### Batch BD — shipped, with seams left

Container respawn rules landed (premise corrected: upstream
clears touched flagged containers' custom data, refill is lazy;
verbatim template reset is the Java equivalent) with the pass
site spec'd — `Placed` still needs an unfill/reset surface.
FPS lever 4 stride-8 tier landed as rules+codec+v2 slots
(upstream lod 3; v1 codepoints identical) with engagement
unwired (needs GridTile tier + pop checks). Embedded textures
now decode: `NiPixelData`/`NiPalette` wire to a pure decoder
(mip slicing, palette expansion, BGR swap, DXT passthrough)
behind the existing white-texture fail-open; GL upload half
compiles but is unexercised headless. Left behind: respawn pass
wiring, tier engagement, particle-system embedded textures,
and the pool below.

### Batch BC — shipped, with seams left

Converter tags widened (format v19): spawned refs retain DATA
rotation + clamped XSCL scale with POS_ override applied at
capture; changed moved refs retain source bodies keyed to the
MVRF tag so descriptors resolve without ESM fallback. Synthesis
now uses real rot/scale. Slot consumers landed: `loadAll`
applies `_simulationTime` through the new CoreSeam setter (wired
to `timePlayedSeconds` in the app) and `saveAll` re-emits slots,
so converted slots survive native re-saves; RefNum seeding API
exists with no generator owner yet. FPS lever 5 landed gated off:
horizon culling inside the water reflection via un-mirrored
geometry (`jvmmw.debug.reflectionHorizon`, default off; GL shot
protocol owed before enabling). Left behind: placement wiring,
RefNum generator owner, container respawn pass, and the pool.

### Batch BB — shipped, with seams left

Spawned-ref synthesis and moved-ref target descriptors landed as
pure rules (upstream spawned OBJE is a full ObjectState; the AV
tag keeps pos only, so rot/scale use blank() defaults pending a
converter widening; moved bodies resolve only from source-cell
spawned/deleted records, content-file tags stay ESM-owed).
Placement wiring deferred: appended refs need exterior tile
parenting checks + a GL pass. Lua sim-time/last-generated now
ride as native map slots (`_simulationTime`/`_lastGeneratedRef`,
no wire change) and fold in at conversion; restore consumers
(sim-time setter, RefNum generator) and timer/event re-arm
remain. Left behind: placement wiring, slots consumers, the
container respawn pass, and the pool below.

### Batch BA — shipped, with seams left

Decoded Lua state now remaps RefNums from save master order to
the local load order (misses keep the saved ref, upstream
save-path semantics — premise corrected from the content-file
adjustRefNums), and per-ref LUAD decodes into native local state
keyed by the Lua pipe object key, folded in at conversion beside
globals. `CellRespawnState` scaffold seeds stamps at snapshot
apply (no live container respawn pass exists yet, so consult/
stamp remain integrator-owned). Left behind: sim-time/last-gen/
timer/event native slots, CSTA scene bodies, the container
respawn pass, and the pool below.

### Batch AZ — shipped, with seams left

LUAD decoding landed with a premise correction: LUAD blobs are
upstream `LuaUtil::serialize` (version byte 0, tags 0x00..0x80),
not the native LuaStateSection wire. `LuaInputWindowDecoder`
translates them (vectors/colors/transforms/RefNums as marker
forms) and the app folds decoded globals into the snapshot
luaState at conversion. Per-ref local Lua scripts now capture
into the holder keyed cell+takeKey (CSTA + PLAY + inventory).
Fog FTEX (PNG in-gate) decodes to MapFog alpha via
`FogTextureDecoder` and merges over native fog at apply
(orientation rests on upstream's flip pair; VISUAL owed). Left
behind: RefNum order remap in decoded state, sim-time/last-gen/
timers/events native slots, CSTA scene bodies, live respawn,
and the pool below.

### Batch AY — shipped, with seams left

CSTA scalar rules landed (`effectiveWaterLevel` wired at cell
load — saved interior water wins upstream-style; `respawnDue`/
`fogPresent` rules ready, live respawn state and FTEX→MapFog
decode pending). The LUAM record now imports verbatim (premise
corrected: Lua state IS saved upstream, version-branched at 36/37;
input bindings and open-window state are not saved upstream —
INPU/GMAP/KEYS/ASPL/MARK held raw), plus a real desync fix in
per-ref LUAS timer consumption. Precip occlusion retest now hides
instead of kills, so drops re-emerge when uncovered (upstream
non-destructive model; VISUAL still owed). Left behind: LUAD
decode, per-ref local Lua capture, fog/respawn live state, and
the pool below.

### Batch AX — shipped, with seams left

HLOC locals now flow end to end: PLAY-self and inventory HLOC
parse alongside CSTA refs, `HlocLocalsSink` maps entries to
snapshot script locals (deleted refs dropped, script ids resolved
from the ESM record, fail-open), folded into the pending snapshot
at conversion. Lua bridge discovery resolves `CUSTOM:
mwscript/<id>.lua` config entries (the on-demand tag; autostart
variants deliberately ignored so chunks never load twice) and the
loader `loadAll`s discovered ids after config discovery. Left
behind: CSTA scene bodies/water/respawn/fog live application,
Lua/input/window save state, and the pool below.

### Batch AW — shipped, with seams left

CSTA remainders now persist in native saves (format v18 tail) and
apply at snapshot load: deleted/moved refs suppress placement;
spawned bodies, moved retarget scene creation, and water/respawn/
fog live application remain. Per-ref HLOC locals parse into
`CellRefScriptLocals` on the converter Result (held app-side;
script-id resolution from the ESM ref is the pending sink; PLAY/
inventory HLOC still skipped). GSCR FRMR targets remap from save
master order to the local load order (`GscrRemapRules`, first
case-insensitive match; misses clear the target, row kept) and the
app passes its content list when settings are loaded. Left behind:
HLOC sink, spawned/moved scene bodies, Lua/input/window save
state, and the pool below.

### Batch AV — shipped, with seams left

Skinned tris are promoted into the static collision bake (appended
slices satisfy BulletWorld tiling unchanged; partitioned geoms emit
true triangles and triangulated true strips; placement gate accepts
skinned-only meshes). CSTA remainders (deleted/spawned/moved refs,
water level, respawn timestamp, fog BOUN/ANGL/CNTR/FTEX) parse
verbatim into `CellStateRemainders` on the converter Result, held
app-side in `pendingOmwCstaRemainders` (application sinks pending).
`MwScriptLuaBridgeLoader` loads `mwscript/<id>` bridge chunks
fail-open per script and is constructed gated after `luaHost.init()`
(null provider today: no in-tree bridge sources yet). Left behind:
CSTA app sinks, bridge source discovery, and the pool below.

### Batch AU — shipped, with seams left

Skinned geometry now retains bind-pose tris in separate
`skinnedTris`/`skinnedAvoidTris` channels (upstream never excludes
skinned from collision; only `mAnimated` is cleared) with the
partition pointer and derived true strips/triangles retained.
Save import gained its version gate (31..37; families vary below,
invariant inside; refused saves fail open to normal boot). The
dormant LuaStateExecutor is wired through `MwScriptHost`/`Manager`
dispatch and `JvmMwApp` (gated null when Lua off; bridge scripts
claim ticks by id). Left behind: static-bake promotion of the
skinned channel, bridge-script loading, and the pool below.

### Batch AT — shipped, with seams left

Avoid areas now stamp blocked in baked navmeshes (convex-volume
stamps on both runtime and TES rebake paths; empty avoid bakes
byte-identical). The NIF audit corrected its premise: both
engines throw on unknown blocks (skipping is impossible at MW
versions), and the 8 MW-relevant missing types now register
retention-only; the other 221 upstream types are version-gated
out. Strict subrecord notes cover every remaining reader family
(deliberately unnoted: rec-guarded fallthroughs, second-phase
dispatch, partial-read discards). Left behind: skinned-geometry
collision shapes, consumption of the newly retained NIF types,
and the pool below.

## Piece pool by system

Unbundled leftovers, ready to form new batches. Refreshed inventory
(after the first-person pass, GPU skinning, and postprocessing all
shipped); each item is re-verified against the code before a batch
claims it. S = one small slice, M = medium slice. Items tagged
VISUAL need a GL run to confirm.

### Combat and magic


### AI, dialogue, and quests


### Rendering, world, and physics

- CSTA remainders shipped BS (DTIM capture, dead restore,
  levlist branch, moved-here clear-only, stats reset), BT
  (converter PLAY MARK + SPAW/RESP capture, v21 native tail,
  mSpawn fed to the pass, respawn pose reset + inventory
  reseed + script forget), and BU (moved-in dead-stamp
  restore; SPAW/RESP on held refs proven unkeyable upstream
  and exact-skipped). Left: the GL routing check for
  appended moved refs. S VISUAL
- Marked position shipped BR; persistence and Recall shipped
  BS; converter PLAY MARK capture shipped BT; pure
  worldspace re-derivation helper shipped BV. Left: content
  cell parent/worldspace tracking so the helper can resolve
  non-default worldspaces. S
- (Exterior placement shipped BH; GL routing check still owed.)
- (Alternate-frame reflection gated BH.)
- Parked frame-rate levers in [fps-improvement.md](fps-improvement.md)
  (levers 2, 4, 5 landed gated/engaged BC–BG; lever 1 outermost
  active ring incl. benign activators gated BH/BJ; lever 3
  admission + seams gated BI/BJ, chunked far/active flushes
  BK/BL; walk-swap spread shipped BR behind the gate, GL
  confirmation under hitchSmooth still owed).
- GL confirmations owed (checks, not builds): rain-ripple shader
  boot compile, storm dome rotation direction, enemy throw
  animation, sunglare flash, precip occlusion, GPU skinning,
  MSAA/SSAO look, first-person pass, grass instancing. VISUAL

### User interface

- Book pitch: paper check shipped BT proves upstream height
  pitch equals the GUI font size (extra height stays zero);
  an in-game A/B look is still owed. S VISUAL
- Resize adoption: journal (BQ, rect persistence BU),
  inventory (BR), map (BS), stats and spells (BT, plain-lines
  fallback refresh BU), container (BU), dialogue with
  history re-typeset (BV), barter column reflow (BV), and
  companion (BV) adopted. Left: barter single-grid ItemView
  migration, alchemy/settings/debug adoption; book rejected
  as fixed-layout. Cosmetic only. S VISUAL
- Gamepad hardware check: the mapping logic is unit-tested but
  no real pad has driven the menus; confirm D-pad, stick, and
  buttons on hardware. S

### Sound



### Systems and correctness

- OpenMW save import gaps beyond the read-only v1 conversion:
  CSTA scene-body placement complete BB–BH (GL routing check
  owed); container respawn pass wired BE;
  decoded-Lua remainders above (faction AL, quest AN, dialogue
  AQ, globals AR, CSTA core
  AS, version gate 31..37 AU, CSTA parse+sinks AV/AW + water AY,
  HLOC parse+sink AW/AX incl. PLAY/inventory, GSCR remap AW;
  writes stay disabled by design). M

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
- Precip occlusion and sunglare shipped (CPU spawn test, flash
  quad with visibility queries, full-screen wash; retest hides
  instead of kills since AY — VISUAL confirmation owed).
- Kinematic bodies for animated mod objects. Correction
  (Batch AO): upstream placed objects never use kinematic bodies;
  the work is animated compound shapes (pool above). A true
  kinematic push/carry body is a divergent design needing its
  own owner decision.
- Full MWScript flow (attached scripts, locals) on the Lua VM states.
  Correction (Batch AO): upstream MWScript never runs on Lua
  states; the bridge is data-only locals exposure. Dormant
  dispatch seam landed; a LuaStateExecutor remains future work.
  MWScript init no longer depends on the Lua gate.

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

