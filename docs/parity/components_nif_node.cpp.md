# Parity ledger: components/nif/node.cpp (switch-node slice)

OpenMW commit: f4bec41444214a7903bebd178389ca22ca13f646

Scope of this slice: the NiSwitchNode / NiLODNode / NiFltAnimationNode
records only. The rest of node.cpp was already ported in earlier work
and is not re-audited here. Found in-game: Vivec canton pieces
(ex_vivec_pd_*, ex_vivec_c_*) failed to parse at all ("Unknown record
type NiSwitchNode"), so they never rendered.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| NiSwitchNode::read | node.cpp:427-434 | nif/NifFile.java readRecord NiNode arm; nif/NiSwitchNode.java | PORTED |
| NiLODNode::LODRange::read | node.cpp:436-440 | nif/NifFile.java readRecord NiLODNode arm | PORTED |
| NiLODNode::read | node.cpp:442-456 | nif/NifFile.java readRecord NiLODNode arm; nif/NiLODNode.java | PORTED |
| NiFltAnimationNode::read | node.cpp:458-463 | nif/NifFile.java readRecord NiFltAnimationNode arm; nif/NiFltAnimationNode.java | PORTED |
| Switch single-child display | nifosg/nifloader.cpp:535 | render/NifSceneBuilder.java buildAv; render/CollisionMesh.java walk | PORTED |

Notes:

- Morrowind files are version 4.0.0.2 (VER_MW), so the u16 switch
  flags (version >= 10.1.0.0) are never read in practice, and the LOD
  branch always reads center + ranges (version is not > 10.0.1.0).
  Both branches are still translated literally.
- OpenMW turns NiLODNode into an osg::LOD with distance ranges
  (nifloader.cpp handleLodNode). Java has no LOD-range selection, so
  LOD nodes follow the switch rule (initial child only). Morrowind
  LOD nodes carry one real level plus empty ranges in practice; this
  matches what the meshes use.
- No GMST names, ESM fields, or numeric literals beyond the version
  compares above (10.1.0.0, 10.0.1.0, VER_MW 0x04000002).

Tests: render/NiSwitchNodeTest.java (parse layout for all three
records through NifFile.parse on synthetic streams; collision walk
keeps only the initial child, with clamp rows). In-game check:
Vivec canton pieces render at the derived viewpoint; see the slice
report.

## Remaining known gap (inventory 2026-12-22)

Static diff of the OpenMW record table (276 names) against
NifFile.create (76 names after this slice): 203 names are unknown
to us. 44 are Havok (bhk*/hk*), 63 are Fallout 3 / Oblivion BS*
types, 39 are the newer NiPSys* particle system, and 50 are other
Ni* types (interpolators, palettes, NiCamera, NiLines, the NiLight
family, NiTransformController/Data aliases). Our parser only accepts
VER_MW / 4.0.0.0 files (NifFile.java:29-32), so the Havok, BS*, and
newer-particle types can never occur in files that reach the record
reader.

Empirical check over jvm-mw.log (378,290 lines): exactly three
unknown types ever blocked a mesh — NiLODNode and NiSwitchNode
(fixed above), and NiPointLight (24 hits, one mesh:
ex_hlaalu_win_01). NiLight family parse (NiAmbientLight,
NiDirectionalLight, NiPointLight, NiSpotLight; node.cpp NiLight
reads) is the one remaining load-blocking gap worth closing.
