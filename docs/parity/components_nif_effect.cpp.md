# Parity ledger: components/nif/effect.cpp (light family slice)

OpenMW commit: f4bec41444214a7903bebd178389ca22ca13f646

Scope of this slice: NiDynamicEffect / NiLight / NiPointLight /
NiSpotLight reads, plus the NiAmbientLight and NiDirectionalLight
record names. Found by inventory: ex_hlaalu_win_01 carries a
NiPointLight node and was the last mesh in the game log blocked by
an unknown record type (24 hits).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| NiDynamicEffect::read | effect.cpp:9-23 | nif/NifFile.java readRecord NiLight arm; nif/NiLight.java | PORTED |
| NiLight::read | effect.cpp:25-33 | nif/NifFile.java readRecord NiLight arm | PORTED |
| NiPointLight::read | effect.cpp:35-42 | nif/NifFile.java readRecord NiLight arm; nif/NiPointLight.java | PORTED |
| NiSpotLight::read | effect.cpp:44-52 | nif/NifFile.java readRecord NiLight arm; nif/NiSpotLight.java | PORTED |

Notes:

- Factory mapping (niffile.cpp:226-229 @ f4bec41): NiAmbientLight and
  NiDirectionalLight construct plain NiLight; NiPointLight and
  NiSpotLight construct their subclasses. There is no plain "NiLight"
  record name upstream, and none is added here.
- At VER_MW / 4.0.0.0 (the only versions the parser accepts) the
  version-range early-out (effect.cpp:12-13), the switch-state bool
  (>= 10.1.0.106), and the spot inner angle (>= 20.2.0.5) never fire.
  The Morrowind layout is: NiAVObject body, affected-node count and
  indices, dimmer, ambient, diffuse, specular, then the subclass
  floats.
- Light nodes are parsed but not rendered: scene lights still come
  from placed Light refs, as before. The parse fix only stops the
  host mesh from being skipped entirely.
- No GMST names or ESM fields. Numeric literals: the version
  compares above only.

Tests: render/NiLightTest.java (synthetic streams for point, spot,
ambient, and directional records with alignment rows). Headless
probe: ex_hlaalu_win_01 parses through the full VFS load path.
In-game check: Hlaalu window pieces load with their window geometry.
