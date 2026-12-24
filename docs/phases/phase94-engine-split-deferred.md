# Phase 94: engine split deferred pieces

Status: SPEC (not started, own plan when picked). Slice 9
of [phase 85](phase85-engine-split-overview.md). Nothing in
this doc moves until its gate is met. No empty subprojects
and no new modules are created by this spec.

## Goal

Name the pieces that stay behind after slices 1 to 8, and
what each one needs before it can move. This doc is the
parking lot with entry conditions, not a promise to move
them all.

## Font chain

Pieces: FontRegistry, RetainedFont, MwFont, GameFonts,
MenuTextures, plus the JvmMwApp skin assembly that uses
them. There is no Theme class to move; the skin factory
lives inside the 15,000-line app class.

Gate: decide the generic seams first. FontRegistry takes a
ByteReader today, which is already a clean seam, but its
font names and text encoding are Morrowind-specific.
MenuTextures loads Morrowind.bsa pieces by stem name and
carries its own DDS decoder, which duplicates the
engine-gl DdsParser. Pixel-check the two decoders on real
menu pieces before unifying anything. Decompose the skin
assembly in jvm-mw before anything about it moves.

Pixel-check done synthetically (still uncommitted with
slices 1-8): the new MenuTexturesDecodeTest pins
decodeDds pixel-for-pixel on hand-built DXT1 (four-color
and transparent-index), DXT3 nibble alpha, DXT5
interpolated alpha, and raw 32-bit masked files, with
every expected channel computed by hand. It also checks
engine-gl DdsParser slices the same files byte-identical
level 0 payloads. Finding: the two paths are different
kinds, not duplicates. MenuTextures decodes CPU-side to
RGBA, first mip only; DdsParser slices compressed bytes
for GPU upload and never decodes pixels. Unifying means
a shared CPU decoder in engine-gl passing these tests,
not routing one through the other today. The skin
assembly decomposition and seam decision stay open.

Shared decoder landed (still uncommitted with slices
1-8): engine-gl gained DdsDecode, a CPU decode of level
0 to RGBA with the same expansion and truncation rules,
and DdsImage now carries the channel masks. The pinned
pixel tests pass against it in engine-gl, and
MenuTextures.decodeDds now delegates to DdsParser plus
DdsDecode with its own decoder deleted; the mw pixel
tests pass unchanged through the new path. The skin
assembly decomposition and seam decision stay open.

Decided (still uncommitted): fonts and skin stay in
jvm-mw. The skin assembly block moved out of JvmMwApp
into MwSkinFactory in io.github.jvmmw.ui, behavior
identical. A generic engine-ui font seam stays deferred
until the factory boundaries prove out in game.

## Sheet and effect DTOs

Pieces: StatsSheetModel and EffectLine. Both are pure
code, but typed with Morrowind records (player stats,
skill rules, effect display text).

Gate: plain input records in engine-core that carry names,
values, and colors as strings and numbers, with no
Morrowind types in signatures. The Morrowind builders stay
in jvm-mw and fill the DTOs. Reviews and chargen screens
follow only after the DTOs prove out.

DTOs landed (still uncommitted with slices 1-8):
engine-core gained SheetData (identity, vitals, parallel
attribute lists, titled skill groups, factions, level
values as numbers) and EffectLineData (the three plain
records EffectLine used to nest). The mw builder is
StatsSheetModel.toSheetData, a pure reshape of its Input;
the sheet formatter and screens still read Input for now.
EffectLine.compose stays in jvm-mw on the core records,
since it reads MagicRules constants and EffectDisplayText
formatting. Screen adoption is the follow-on.

CharacterScreen adopted (still uncommitted): its pane
show now takes SheetData, the app wraps its snapshot
builder at the call sites, and the DTO row id is the
looked-up skill id so tooltip keys stay identical.
ReviewScreen and the line formatter still read Input;
they are the remaining follow-on.

ReviewScreen adopted too: StatsSheetModel gained a
SheetData formatter with identical line output, the
Input formatter delegates to it, and the chargen review
wraps its builder at the call site. Input now remains
only as the builder-side Morrowind type inside jvm-mw.

Moved back (still uncommitted): SheetData and
EffectLineData now live in jvm-mw under
io.github.jvmmw.ui with their DTO tests, and the
engine-core copies are deleted. UiScreen, UiStack, and
the generic dialogs stay in engine-ui. The notes above
describe the interim engine-core state.

## Debug overlay split

Pieces: ActorsPathsDebug, RecastMeshDebug, DebugMeshPacking
(pure data), DebugMeshGl, ActorsPathsGlDebug,
RecastMeshGlDebug, PathgridDebug, BulletColliderDebug,
NavmeshDebug (GL halves), and the two publishers.

Gates, in order:

1. Trace publish frequency from JvmMwApp. Per-call
   allocations are known. Per-frame cost is not.

   Traced (still uncommitted with slices 1-8): hidden
   overlays cost nothing, because the render loop only
   calls the publishers while an overlay is attached.
   Visible actors-paths republishes every frame, one
   fresh path array per walking actor. Visible recast
   mesh also republishes every frame, and its dedupe
   ran over every retained tile each time even when
   nothing changed. That dedupe is now cached per tile
   instance in RecastMeshPublisher, which matches the
   existing generation contract. Both GL refreshes
   still read private state reflectively every frame
   while visible (gate 2 below).
2. Replace the reflective reads of private overlay state
   with a version counter on the pure sources.

   Done (still uncommitted with slices 1-8):
   ActorsPathsDebug and RecastMeshDebug bump a version
   on every stored-path or stored-tile change, and the
   GL halves read entries through a package-private
   typed accessor. Refresh now returns early when the
   version is unchanged, so no snapshot is built per
   frame. No reflection remains in either GL half.
3. Genericize the interleaved vertex layout, which is the
   MeshGpu contract today.

   Done (still uncommitted with slices 1-8): engine-3d
   gained VertexLayout (ordered attributes, summed stride,
   named offsets), and POSITION_NORMAL_UV_COLOR is now
   the single definition. DebugMeshPacking and MeshGpu
   both derive stride and offsets from it; packed bytes
   are unchanged, pinned by the existing packing tests.
   Whether the pure overlay halves move to engine-3d
   (gate 4) stays open.
4. Only then consider an engine-3d home for the pure
   halves. The GL halves need a GL context by design and
   would drag MeshGpu with them.

   Decided (still uncommitted): leave ActorsPathsDebug,
   RecastMeshDebug, and DebugMeshPacking in jvm-mw.
   Only DebugMeshPacking is generic enough to move someday,
   and only if another consumer needs it.

## PerfTrace pooling

Gate: pooled span objects and int keys replacing the
per-span allocation and boxed map merges verified in
audit. The result must keep the >=50 ms slow list, the
>=100 ms log line, and the load.* sums that F3 prints.
Move to engine-core only after pooling, and only with
names injected like slice 6.

Pooling done in place (still uncommitted with slices
1-8): open spans come from a per-thread pool, the frame
and load counters are bare long cells instead of boxed
merges, and the stat lookup has a fast get path. The
slow list, log lines, and load sums are unchanged, and
the new PerfTraceTest covers the sealed frame line, the
slow list, the load sums, and nested pooled spans. The
move to engine-core stays gated as above.

## DebugWindowScreen

Gate: wire its log and profiler providers in jvm-mw first.
Audit found no construction site and no provider callers,
so the shell is dormant. An unwired shell does not move
to engine-ui. Once JvmMwApp (or a debug menu) actually
opens it with providers bound, it becomes a plain slice 5
style move.

Wired in jvm-mw (still uncommitted): RingBufferLogger
tees app logs into a bounded 500-line LogRingBuffer,
FrameProfiler.profilerRows feeds the Profiler tab, and
the F11 debug toggles window opens the screen through
the UiStack with refresh throttled to every 15th frame
while visible. The shell stays in jvm-mw until the
in-game check passes; the engine-ui move follows after.

## AwtText

Gate: confirm headless behavior of AWT text rendering in
the engine test environment. It sits in the root package
today and was missed by the first debug inventory pass.

Confirmed (still uncommitted with slices 1-8): the new
AwtTextTest renders two lines and finds ink pixels. It
passes in the normal test JVM and again with
-Djava.awt.headless=true forced. The class touches only
BufferedImage and Graphics2D, so no display is needed.
Its only caller is the loader caption in JvmMwApp, so
whether it ever moves is a loader decision, not a font
decision. It stays in jvm-mw for now.

## Docs to update when a piece starts

- jvm-engine module doc for whichever module takes the
  piece, in the same change.
- jvm-mw `docs/ui-framework.md` or `docs/rendering.md` for
  the piece that used to live there.
- This doc loses the piece, with a link to the phase that
  took it.

## Tests and in-game checks

None until a piece is picked. Each picked piece gets its
own spec revision with headless tests and an in-game check
at that time.

## Out of scope forever here

- Game screens, the JvmMwApp skin factory as a whole, and
  the realistic renderer. Those stay in jvm-mw by the
  engine rules in phase 85.
