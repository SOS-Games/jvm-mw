# JVM-MW

**JVM-MW** is a work-in-progress desktop Java reimplementation of *The Elder Scrolls III: Morrowind*.

It reads the ESM, BSA, meshes, and textures from your own Morrowind installation — none of that data is shipped in this repository. The project is unofficial and is not affiliated with OpenMW or Bethesda.

The game uses libGDX for the desktop window, input, and Scene2D interface, plus a custom OpenGL 3.3 renderer (never `ModelBatch`). Shared pieces live in the sibling [`jvm-engine`](https://github.com/SOS-Games/jvm-engine) repository: core utilities, the JSON console, GL state/render targets/DDS textures, the 3D pass list/frustum/lighting/shadows, and Bullet physics.

Parser behavior follows OpenMW tag **`openmw-0.51.0`** (`f4bec41444214a7903bebd178389ca22ca13f646`).

## Current features

- Exterior and interior cells, with Seyda Neen as the default view and walk streaming across exterior borders.
- Custom renderer with terrain and distant land, sky and time of day, fog, water reflection and refraction, dynamic lights, and sun shadows.
- Bullet-based movement and collision, doors, containers, loot, and animated actors.
- NPC and creature animation and AI, dialogue and journal, inventory and equipment, and barter.
- Melee, ranged, and magic combat; regional music and sound effects.

It is still incomplete rather than a full OpenMW replacement. Save games, general MWScript and quest flow, full weather, swimming movement, and fast travel are not finished. See [docs/big-topics.md](docs/big-topics.md) for the current gaps.

## Run

You need JDK 21, an OpenGL 3.3-capable GPU, and your own Morrowind **Data Files** folder. An OpenMW `navmesh.db` is optional but recommended for navigation. Full setup steps: [docs/setup.md](docs/setup.md).

Clone the engine beside this repository so Gradle can include it as a composite build:

```text
morrowind/
  jvm-mw/
  jvm-engine/
```

Point the game at your data in gitignored `local.properties`:

```properties
jvmmw.data=D:/Games/Morrowind/Data Files
```

Then run from the `jvm-mw` repo root:

```bat
.\gradlew.bat lwjgl3:run
```

On Linux or macOS, use `./gradlew lwjgl3:run`.

## Verify and debug

```bat
.\gradlew.bat :core:test :lwjgl3:compileJava
.\gradlew.bat :core:debugCli --args="help"
.\gradlew.bat :core:debugCli --args="engine render.passes"
```

In the viewer, **F3** writes `build/debug-snapshot.txt`. Coding-agent notes: [AGENTS.md](AGENTS.md).

## Docs

- [Setup](docs/setup.md) — data paths, keys, and troubleshooting.
- [Architecture](docs/architecture.md) — code map and engine integration.
- [Rendering](docs/rendering.md) — frame passes, coordinates, water, and depth.
- [Shadows](docs/shadows.md) and [distant land](docs/distant-land.md) — renderer features.
- [Next topics](docs/next-topics.md) — small pieces of work that can be picked next.

## License

[GPL-3.0](LICENSE). Ported files keep OpenMW copyright notices. libGDX is Apache 2.0 (not relicensed).
