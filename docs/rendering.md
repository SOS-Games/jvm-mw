# Rendering

Agent reference for the forward renderer. Verified against `9485d74` (this doc does not change Java). Line numbers are that tree. If a phase spec disagrees with the code, the code wins. Two known drifts:

- [phase31-frustum-cull.md](phases/phase31-frustum-cull.md) says to rebuild the reflection frustum from the reflected `combined` matrix. `renderReflection` does the opposite on purpose (`ForwardRenderer.java:468`).
- [phase33-water-rtt.md](phases/phase33-water-rtt.md) says the main view stays frustum-only. [phase34-small-feature.md](phases/phase34-small-feature.md) added a 2px cull, and that is what `frustumCulled` does now.
- [phase33-water-rtt.md](phases/phase33-water-rtt.md) also says to keep the reflection map at 512×512. The reflection target is now half the window, same aspect as the screen. That rule is superseded.

OpenMW name pairs live in [NAME_MAP.md](NAME_MAP.md). This file is the Java behavior. Holes that are not in the renderer (shadows, occlusion, distant land, GPU skinning, post) are listed in [big-topics.md](big-topics.md).

Window: `Lwjgl3Launcher` requests GL 3.3, 1280×720, RGBA8, depth 24, no stencil, no MSAA, vsync (`lwjgl3/src/main/java/io/github/jvmmw/lwjgl3/Lwjgl3Launcher.java:19`). The scene depth is a float target, not that window buffer. libGDX is 1.14.0 (`gradle.properties`). Never `ModelBatch`.

## Where it lives

| Piece | Type | File |
| --- | --- | --- |
| Frame, scene FBO, 2 water FBOs | `ForwardRenderer` | `core/src/main/java/io/github/jvmmw/render/ForwardRenderer.java` |
| Water-plane occlusion query | `WaterOcclusion` | `render/WaterOcclusion.java` |
| Water plane mesh | `WaterMesh` | `render/WaterMesh.java` |
| CPU timings, draw counters, GPU ms | `FrameProfiler` | `debug/FrameProfiler.java` |
| Per-pass GPU timer queries | `GpuPassTimer` | `debug/GpuPassTimer.java` |
| Nested CPU spans | `PerfTrace` | `debug/PerfTrace.java` |
| VAO / material flags | `MeshGpu`, `MeshInstance` | `render/MeshGpu.java`, `render/MeshInstance.java` |
| Node tree | `SceneNode` | `render/SceneNode.java` |
| `.nif` → meshes | `NifSceneBuilder` | `render/NifSceneBuilder.java` |
| Shared textures and static VAOs | `GpuCache` | `render/GpuCache.java` |
| DDS decode and upload cache | engine-gl `DdsParser` + `TextureCache`; upload in `LwjglTextureBackend` | `render/GpuCache.java` (VFS reads and keys) |
| Land layers | `LandMesh` | `render/LandMesh.java` |
| Cell root, lights, water follow | `CellSceneBuilder` | `render/CellSceneBuilder.java` |
| CPU skin | `Skinning`, `NpcMannequin` | `nif/Skinning.java`, `render/NpcMannequin.java` |
| Fog, 8-light list | `CellLighting`, `CellLight` | `render/CellLighting.java` |
| Weather hour, blend, rain, thunder, regions | `ClearCycle`, `WeatherState`, `WeatherTable`, `RainEmitter`, `Thunder`, `RegionWeather`, `WeatherRegions` | `render/ClearCycle.java`, `render/WeatherState.java`, `render/WeatherTable.java`, `render/RainEmitter.java`, `render/Thunder.java`, `render/RegionWeather.java`, `render/WeatherRegions.java` |
| Sky domes | `SkyAtmosphere`, `SkyClouds`, `SkySun`, `SkyStars` | `render/Sky*.java` |
| App frame, HUD, F3 | `JvmMwApp` | `core/src/main/java/io/github/jvmmw/JvmMwApp.java` |

Shader source is Java text blocks at the bottom of `ForwardRenderer`, not separate files. The world fragment shader is compiled twice (solid, and cutout with `ALPHA_TEST`). Water and sky are one link each. All `#version 330`.

## Coordinates

NIF and ESM data are Z-up. One cell root, `buildingRoot`, is rotated −90° about X (`CellSceneBuilder.java:129`). Placed instance NIFs use `NifSceneBuilder.build(false)` (`NifSceneBuilder.java:69`, via `GpuCache.meshTemplate` at `GpuCache.java:96`) so they are not rotated again. A second −90°, or a transpose of the NIF 3×3, opens kit seams. Skin bind data is rotation, then translation, then scale (`Skinning.java:16`, `NifSceneBuilder` class comment).

After the cell root, GL Y is up. The water plane is GL `y = -1` (`WaterMesh.HEIGHT`).

| Space | From GL `(x, y, z)` |
| --- | --- |
| World shader, lights, clip plane, AABBs | GL, Y-up |
| Water shader `v_tesPos`, `u_cameraTes`, `u_sunDirTes` | `(x, -z, y)` (`1406`, `756`, `763`) |
| F3 `tes=` | `(eye.x, -eye.z, eye.y - eyeHeight)` (`JvmMwApp.java:1341`) |

The water shader's TES Z is the eye's GL Y. It is not the feet. The only underwater height is `WaterMesh.HEIGHT` (GL Y −1). The plane is not at Y 0. Java fog uses `WaterMesh.eyeBelow(eyeY)`, which is `eyeY < HEIGHT`. The shader uses `u_cameraTes.z < u_waterHeight`, and `u_waterHeight` is that same `HEIGHT` uploaded every water draw. `u_cameraTes.z` is the eye's GL Y. On the plane, both are above water.

`WaterMesh.follow` writes local translation `(eye.x, -eye.z, 0)` (`WaterMesh.java:45`). The node is a child of the −90° root, so the plane stays centered on the camera at GL y = −1. `attach`'s grid arguments are unused (`29`).

## What one frame does

`JvmMwApp.render` (`1217`):

1. `profiler.beginFrame()` zeros section totals and calls `PerfTrace.beginFrame()`.
2. Walk-grid pump (`WALK_STEP`), camera, `camera.update()` (`1230`). Perspective 50°, near 1 (`167`). Exterior far derives from the farthest loaded tile (`exteriorFar()`), floored at `60000`. Interior far `max(8000, 7168+256)` = 8000 (`858`). A bare mesh preview uses `max(8000, moveScale * 20)` (`843`).
3. Clear the default framebuffer to the cell fog color, or `(0.08, 0.09, 0.12)` if there is no mood (`1242`). The 3D pass then clears its own target, color the same way and depth to 0. `resetForScene2d` leaves the depth mask false (`1128`); libGDX 1.14 `SpriteBatch.end` sets it true again, and `stage.draw()` runs before the next frame. Skipping the HUD batch without setting the mask true skips the window depth clear. The scene clear does not use that mask path: it clears depth with `glClearBuffer`.
4. `ForwardRenderer.render(cam, root, mood)` if `root != null`.
5. `glGetError` once (`1250`). That call can wait for the GPU. It is inside `FRAME` and outside every named section.
6. `resetForScene2d` (`1124`), then HUD (`stage.act` / `stage.draw`).
7. `profiler.endFrame()`.

`ForwardRenderer.render`, when the water plane is visible and the eye is above it:

```mermaid
flowchart TD
  clear["JvmMwApp: clear default FB"]
  test["frustum plus the occlusion answer"]
  refl["reflection FBO, half the window"]
  sky["sky, depth write off"]
  land["pass 1 land"]
  opaque["pass 0 opaque"]
  query["water quad occlusion query"]
  copy["refraction copy of the window"]
  water["water plane samples both maps"]
  alpha["pass 2 alpha"]
  hud["Scene2D HUD"]
  clear --> test
  test -->|mirror| refl --> sky
  test -->|no mirror| sky
  sky --> land --> opaque --> query --> copy --> water --> alpha --> hud
```

If there is no water node, or the plane is outside the frustum, or the occlusion hold has run out, the reflection redraw and the refraction copy are skipped. The eye being under the plane skips the reflection redraw and still copies refraction when the plane is in view. The water plane still draws whenever a water node exists. Interiors never get a water node (`CellSceneBuilder.java:164`), so they skip both. Sky runs when a water node exists or `lighting.exterior`. An interior with no water draws no sky.

There is no mesh occlusion pass, no shadow pass, and no post pass. The water quad query only decides whether the mirror runs. Drawing passes can be timestamped while `debug.gpuTimers` is on (`GpuPassTimer`).

## Pass numbers

`drawNode` (`534`) buckets a mesh with:

```text
terrainPass ? 1 : alphaBlend ? 2 : 0
```

| Pass | When | What |
| --- | --- | --- |
| 1 | First world walk | Land. May be alpha-blended (`LandMesh`). Not the leaf pass. |
| 0 | Second | Opaque statics, actors, alpha-test (cutout) meshes. |
| 2 | After the water plane | `alphaBlend` meshes that are not land. |
| sky | Own program, before pass 1 | Not a `drawNode` pass. `skyShader` meshes are skipped in `drawNode` (`554`). |
| water | Own program, between pass 0 and pass 2 | `waterShader` only (`798`). |

Scene-graph order inside the alpha pass. Land and solid meshes are sorted front to back so the early depth test can drop hidden pixels. Cutout meshes (alpha test, no blend) draw after the solid ones. `noSorter` only changes whether a blended mesh writes depth.

One walk fills the pool, then one engine-3d flat list: material is the pass bucket above, shader 1 marks cutout, depth is the closest-point distance squared. The `FramePasses` terrain and opaque passes select and sort that list front to back with cutouts after solids and ties in walk order. The alpha pass selects in walk order with no distance sort, as the old alpha list drew. The main frame draws through those selections. The reflection walk is separate and does not keep alpha. There is no refraction scene walk. `render.passes` reports the ten passes in draw order (shadow depth, reflection sky/terrain/opaque, sky, terrain, opaque, refraction copy, water, alpha) and each pass's last selected item count. Sky, water, and the shadow depth pass draw no flat items through this list; they record real draw counts with `recordDraws` (reset at frame start) and report them as items, and their drawing code stays manual in `ForwardRenderer`. The refraction copy is a blit and records no draws. The shadow depth pass runs before the reflection block, into its own standard-depth target; the main passes keep reversed-Z. Step dumps (`build/step-*.png`, via `dumpSteps` or `render.steps`) report into the engine-3d `StepRegistry`, which `ForwardRenderer` registers its own step names into with the alpha step as latch; the PNG writer stays in `ForwardRenderer`, and `render.dumpTargets` remains the re-arm path.

### State set per world mesh (`573`)

- `u_mvp = drawCombined * node.world`, `u_model = node.world`. `drawCombined` is the reversed-Z projection times the view. `cam.combined` stays the normal matrix so the frustum does not change. `u_view` and lighting and fog are once per pass, not per mesh.
- Textures: unit 0 base, 1 dark, 2 detail, 3 glow, 4 blend map (only if `useBlendMap`). `bindUnit` binds a unit only when the texture changed, and sets wrap S/T only when that texture is not already in the requested mode (engine-gl `GlStateCache`, per texture id). Filter is set at upload, also through the cache. There are no sampler objects. Programs bind through the same cache; `render()` forgets only the program at frame start, because the HUD and libGDX bind programs between frames. Wrap memory survives that forget. Per-unit bindings stay in the renderer's own `unitTex[]` mirror rather than `GlStateCache.bindTexture`: the water and shadow passes bind some units with raw `glBindTexture` calls, which would desync the cache's unit memory the same way, and the cache's only reset is a full `invalidate()` that would also drop the wrap/filter memory. `dirtyTextureUnits()` clears the mirror at those pass boundaries instead. The cache is built for 5 units while land blending binds up to 16.
- Frame targets (scene, reflection, refraction) are engine-gl render targets made by the `FboBackend` in `ForwardRenderer`. A resize disposes and recreates the ids; every bind reads the current ids from the backend. Formats are unchanged: RGBA8 color, depth renderbuffers on scene and reflection, a sampled depth texture on refraction. Creation always sets filter and wrap (a fresh texture defaults to a mipmap min filter with no mipmaps, which samples black), records them in the cache, and backend dispose forgets the ids.
- Material uniforms and the lights upload only when the value changed since the previous mesh in that pass. `u_mvp` and `u_model` upload when the node changes. Locations are cached at startup. Solid and cutout are two programs; switching programs sends the mesh uniforms again.
- Up to eight lights whose doubled radius reaches the mesh AABB (`bindClosestLights`). A light that misses the box is not uploaded. The fragment shader still skips pixels outside `radius * 2`. Picking runs in engine-3d `LightSelector`; `CellLight`s are copied into engine `Light` structs once per frame (`fillEngineLights`), and the reach, tie, and skip-unchanged rules are the selector's, unchanged from the hand-rolled picker. `lights.stats` reports the cell count and pick averages.
- Cull on unless `mesh.cull` is false. Front face is `frontClockwise` (`MeshInstance`, default false → `GL_CCW`). Reflection flips it (`601`) because the mirror reverses winding.
- Depth test on if `depthTest || depthWrite`, function `mesh.depthFunc` (default `GL_GEQUAL`, `MeshGpu`) or `GL_ALWAYS` if the test flag is off.
- Blend off and depth mask = `depthWrite` for opaque. For blend: enable, `blendSrc`/`blendDst`, depth mask = `depthWrite` if `terrainPass`, else `noSorter && depthWrite`.
- `GL_POLYGON_OFFSET_FILL` factor −1, units −1, only when `terrainPass`. Negative, because reversed-Z treats a larger depth as closer.
- `glDrawElements` of `mesh.primitive` (triangles), `GL_UNSIGNED_SHORT`, `indexCount`.

Land polygon offset is negative so the ground sits slightly farther than a mesh on top of it. Later land layers use the same offset, so `GL_EQUAL` still matches.

Left body parts get `scale(-1, 1, 1)` and `frontClockwise = true` (`NpcMannequin.java:1641`). Other meshes stay CCW. Normals are `mat3(u_model) * a_normal` with no inverse-transpose (`1256`). A non-uniform scale skews them.

## Culling

`frustumCulled` (`649`) returns true to skip the draw.

1. Invalid local AABB (`localMin[0] > localMax[0]`, empty vertex list) always draws.
2. `debugDraw` nodes (pathgrid, navmesh carpet, Bullet shapes) are frustum-only. They are not submitted at all when `reflection || waterRtt` (`539`). Name checks also skip those nodes when the overlay is off (`542`).
3. Feature size, then distance, then frustum. A frustum miss returns before the other two flags are combined, but any of the three skips the draw and calls `addCulled`.

Feature test (`689`): bounding-sphere radius is half the AABB diagonal. Center is multiplied by `cam.view`. If `abs(viewZ) <= radius`, keep. Else

```text
pixels = radius * viewportPx / (abs(viewZ) * 2 * tan(fov/2))
```

`viewportPx` is the window height on the main view and the reflection map's height during that pass. Thresholds: `CAMERA_FEATURE_PIXELS = 2`, `WaterMesh.RTT_FEATURE_PIXELS = 20`. FOV is the camera's vertical 50°. Width is not used. Land (`terrainPass`) is exempt. During reflection, `cam.view` already includes `reflectMat`, so the center is mirrored by that multiply.

Distance (`717`): squared distance from the camera to the AABB, 0 if the camera is inside. Drop when it exceeds `exteriorViewDistance²` (`DebugVars.exteriorViewDistance`, default 7168). Land is exempt in the main view. A mesh whose longest world axis is ≥ 128 (`LANDMARK_EXTENT`, `709`) is exempt (trees, shacks). The test uses the unmirrored box and the real camera position. The camera is not moved for the reflection pass. In the reflection pass only, land farther than `reflectionDistance` (default 49152, about six cells) from the eye is skipped: the mirror is half resolution with a wobble normal map, so far-shore detail is not visible there, and at long view distances this was most of the reflection cost. Raise it toward `exteriorViewDistance` for exact far reflections. Far terrain also skips the per-mesh light search: when a mesh box sits beyond the longest light reach from the frame's whole light-bounds box, the pick is provably empty and the selector is handed zero lights instead of looping over every light (`bindClosestLights`).

Frustum: `MeshGpu.expandWorldAabb` transforms the 8 corners by `node.world` and tests the engine-3d `Frustum` mirrored from `cam.frustum` in `syncFrustum` (positive-vertex AABB test: false only when all 8 corners are outside one plane; decisions pinned against libGDX by captured-case tests). `syncFrustum` refreshes it before both walks every frame, because libGDX refreshes its own frustum in `camera.update()` and the folded copy otherwise goes stale on frames with no reflection pass. On the reflection pass the box is mirrored over `y = -1` first: `y' = 2*HEIGHT - y`. The frustum object stays the player frustum. `renderReflection` does not call `camera.update()` or `syncFrustum` until after the matrices are restored. Rebuilding the frustum from the reflected `combined` inverts the planes and culls everything but sky; that comment is the constraint.

Before that per-mesh test, each direct child of the cell root is a chunk with one world box (32 units of slack). The walk does not open a chunk outside the frustum. On the main view it also skips a chunk that is small and past 7168, or smaller than 2 pixels, using the same rules as a mesh. Land chunks stay once they touch the frustum. The reflection walk mirrors the chunk box and tests that against the player frustum, and it skips a chunk whose top is below `y = HEIGHT`. Meshes inside a skipped chunk are not visited. `ms.terrain` and `ms.rttReflect` include this walk; the draws themselves are the lists it fills. `tan(fov/2)` is computed once per walk.

Not culled: sky (`drawSkyNode` has no test), the water plane (`drawWaterNode` has no test).

No GPU occlusion. The reflection walk skips a mesh whose world box is entirely below `y = HEIGHT`. The clip keeps that side from either eye position. A box that touches the plane still draws, and `gl_ClipDistance` drops the fragments under the plane. There is no epsilon.

`drawsCulled` sums meshes the walk visited and rejected, main and reflection together. Meshes inside a skipped chunk are not counted. Actors are not visited on the reflection walk.

## Depth

The main view draws into a window-sized framebuffer: an RGBA8 color texture and a `GL_DEPTH_COMPONENT32F` depth renderbuffer. After alpha, that color is blitted to the window and the HUD draws with the depth test off. The window’s own depth stays 24-bit (`Lwjgl3Launcher`) and is not the scene depth. If the float target is incomplete, the frame draws to the window instead and the refraction depth stays 24-bit so the blit formats match.

Depth is reversed. Near is 1, far is 0, the clear is 0, and the test is `GL_GEQUAL` (`GL_EQUAL` on later land layers). The camera’s projection is not modified, so the frustum stays the normal [−1, 1] box. Draws use a copy, `drawCombined`.

`glClipControl(GL_LOWER_LEFT, GL_ZERO_TO_ONE)` is on for the 3D passes when the context is GL 4.5 or exposes `GL_ARB_clip_control`, and it is turned off again before the HUD. The reversed matrix is `M22 = near / (far - near)`, `M23 = far * near / (far - near)`. Without clip control, those two elements of the ordinary projection are negated, which still puts near at window depth 1 and far at 0. Both paths store the same window depth. The depth row is written by engine-3d `ReversedZProjection.applyReversedZ` on a copy of `cam.projection`, which stays untouched for the frustum and feature-size tests. The water shader converts a sample with:

```text
viewZ = (near * far) / (depth * (far - near) + near)
```

No fragment shader writes `gl_FragDepth`. That write disables the early depth test. The world shader is compiled twice. Solid meshes and land have no `discard`. Alpha-tested meshes use the other program, which discards, and they are drawn after the solid meshes. Land and solid draws are sorted front to back (closest point on the box, then tree order so land layers stay put). Alpha blend order is unchanged.

Sky depth writes stay off. The sky vertex shader pins clip z to the far plane (0 with clip control, −w otherwise), so the dome tests at window depth 0 and the clear color shows only where nothing else drew.

Land polygon offset is factor −1, units −1, so the ground is slightly farther than a building on it. Later layers use the same offset and `GL_EQUAL`. There is no log-depth bias.

Reflection depth is a 32-bit float renderbuffer, not sampled. Refraction depth is a 32-bit float texture when the scene target is float, nearest filter, compare mode `GL_NONE`, so the shader reads the stored reversed-Z value. The copy blit includes depth.

## Shaders

### World program

Attributes, all meshes (`MeshGpu.java:124`): location 0 `vec3` position, 1 `vec3` normal, 2 `vec2` uv, 3 `vec4` color. Stride 12 floats. Sky's vertex shader does not read location 1; the VAO still has it.

| Uniform | Set |
| --- | --- |
| `u_mvp`, `u_model` | Per mesh |
| `u_view` | Per pass |
| `u_clipPlane` | `(0,0,0,1)` on the main view. Refraction `(0,-1,0,HEIGHT)`. Reflection `(0,1,0,-HEIGHT)`. |
| `u_lightDir`, `u_ambientLight`, `u_sunDiffuse` | `bindLighting` |
| `u_pointCount`, `u_pointPos[8]`, `u_pointDiffuse[8]`, `u_pointAtten[8]` | Per mesh. `.xyz` of atten is constant, linear, quadratic. `.w` is radius. |
| `u_fogEnabled`, `u_fogStart`, `u_fogScale`, `u_fogColor` | `bindFog` |
| `u_base`..`u_glow`, `u_blendMap` | Samplers 0..4, set once per pass (`347`) |
| `u_useDark`, `u_useDetail`, `u_useGlow`, `u_useBlendMap` | Per mesh |
| `u_ambient`, `u_diffuse`, `u_emissive`, `u_matAlpha` | Per mesh |
| `u_colorMode` | 0 ignore vertex color, 1 emissive, 2 ambient+diffuse and alpha (`1334`) |
| `u_alphaTest`, `u_alphaFunc`, `u_alphaRef` | Cutout. Func 0..7 is always, `<`, `==`, `<=`, `>`, `!=`, `>=`, never (`1310`). Default func 3, ref 0.5 (`MeshGpu.java:68`). |
| `u_uvScale` | Land uses 16 (`LandMesh.TILE_COUNT`). Others 1. |
| `u_adjustCoverage` | 1 when alpha-test and not blending. Scales alpha by mip level. |
| `u_alphaTest` | Set from Java. The solid program has no `discard`. The cutout program discards when the alpha test fails. |

Fragment order: sample base, apply color mode, multiply alpha by material alpha, blend-map alpha, dark map multiply, coverage adjust, alpha test `discard` on the cutout program only, detail `* 2`, Lambert sun plus points, glow add, fog mix. Output `frag`. Depth is the reversed-Z value from the vertex shader.

Blend map UV is `v_uv * (16/17) + 0.5/17`, red channel (`1344`). That matches the 17×17 `GL_R8` image.

Point loop: the CPU uploads only lights that reach the mesh, at most eight. In the shader, skip if `dist > radius * 2`. Else `1/(c + l d + q d²) * (1 - quickstep(d/radius - 1))`. `quickstep` is two smoothstep-like squares.

Fog (`1384`): `clamp((abs(v_viewZ) - start) * scale, 0, 1)` mixed toward `u_fogColor`.

`gl_ClipDistance[0]` (`1259`): if `u_clipPlane.xyz` is ~0, the distance is 1 (pass). Else `dot(world, plane)`. The main view also disables `GL_CLIP_DISTANCE0` (`329`, constant `0x3000` at `45`). The zero plane is a second guard. Clip is evaluated on the GPU after the draw is submitted.

Clip keep region: reflection `world.y >= HEIGHT`, refraction `world.y <= HEIGHT`. No epsilon.

### Water program

Vertex outputs TES position and view z. No clip distance.

Samplers: 0 normal map, 1 reflection color, 2 refraction color, 3 refraction depth (`750`). `u_screenRes` is the window size, not 512 (`769`). `u_time` accumulates `getDeltaTime` (`294`). `u_sunVis` is `cycle.sunVis` outdoors and 1 otherwise (`765`).

`screenCoords = gl_FragCoord.xy / u_screenRes`. `u_screenRes` is the window size. The reflection map is half the window on each axis, so it has the same aspect as the screen. It is drawn with the window projection, and that screen UV is the mirror's UV. The refraction map is a 1:1 copy of the window, so the same UV is the screen pixel. Distortion offsets stay in that UV space (`REFL_BUMP` 0.10, `REFR_BUMP` 0.07).

Normal: six samples of `textures/omw/water_nm.png` (`assets/textures/omw/water_nm.png`, loaded `218`, linear, repeat). World NIFs do not use a normal map. Texture slots 3, 5, and 6 are logged and dropped (`NifSceneBuilder.java:454`). `NiSpecularProperty` is ignored (`358`).

Fresnel dielectric mixes refraction (0) toward reflection (1). IOR is `1.333` at or above `u_waterHeight` and `1/1.333` below it. Specular is a separate add from the sun direction, then optional fog. Depth is the reversed-Z projection, not a shader write. Alpha is 1. The plane is drawn with cull off, blend off, depth `GEQUAL`, depth write on.

Refraction color is shifted by the normal, then suppressed in shallow water. Depth tint toward `WATER_COLOR` `(0.090195, 0.115685, 0.12745)` applies when the eye is at or above `u_waterHeight`. Below it the refraction sample is multiplied by 1.5 and clamped. The refraction FBO is cleared to the same `WATER_COLOR`.

### Sky program

`u_pass`: 0 atmosphere (vertex alpha, `u_emission` = `cycle.sky`), 1 stars (`SkyStars.PASS`, texture × `u_opacity` = `nightFade`), 4 sun (`SkySun.PASS`, texture × `sunAlpha`), else clouds (`SkyClouds.PASS` is 2: scroll V by `u_scroll`, multiply by `cloudEmission`, mix with `u_fogColor`). Draw order in `drawSky` (`960`): atmosphere, stars, sun, clouds.

Depth test `GEQUAL`, depth mask false, blend src-alpha / one-minus-src-alpha, cull off. Clip z is forced to the far plane so the dome sits at window depth 0. View translation is zeroed so the domes follow the camera. Sun is omitted when `reflection` is true, or when `sunAlpha <= 0.01`. Stars when not `cycle.night` or `nightFade <= 0.01`. `drawSkyNode` does not call `profiler.addDraw`.

Sky roots are owned by `ForwardRenderer`, not the cell tree. Atmosphere, clouds, and stars are NIFs built with `build(true)` (their own −90°). Sun is a generated quad (`SkySun`).

## Scene data

`MeshGpu` constructor (`86`) uploads an interleaved float VBO and a `short` index buffer. `dynamic == true` uses `GL_DYNAMIC_DRAW` (skinned parts only, `NifSceneBuilder.java:281`). Static meshes and land use `GL_STATIC_DRAW`. Index type is `GL_UNSIGNED_SHORT`. Land is 65×65 (`LandRecord.SIZE`); 64×64×6 indices fit in that type.

`GpuCache` interns DDS by VFS path through the engine-gl `TextureCache` (VFS reads stay here as the decode supplier; `LwjglTextureBackend` does the GL upload) and static NIF templates (`meshTemplate` → `build(false)`). `cloneTree` (`NpcMannequin.java:2002`) shares the `MeshGpu`. Material flags live on `MeshGpu`, not on the instance. Two placements of one chair share the VAO and the material. Skinned copies, land meshes, blend maps, and the water mesh are not in that cache. `GpuCache.dispose` runs from `ForwardRenderer.dispose` (`1120`). `CellSceneBuilder.dispose` releases land, water, and `NpcMannequin.ownedGpus` (`909`).

Engine-gl `DdsParser` decodes DXT1/3/5 or uncompressed RGB/RGBA into level buffers, and `LwjglTextureBackend` uploads them. Min filter stays `GL_LINEAR` and `GL_TEXTURE_MAX_LEVEL` stays 0 until every mip is uploaded, then max level is `count-1` and min filter becomes `GL_LINEAR_MIPMAP_LINEAR` if there is more than one mip. Setting a mipmap filter on an incomplete texture samples white. Blend maps repeat that rule (`LandMesh.java:251`): `GL_R8`, unpack alignment 1, 17×17, linear, clamp, max level 0, before `glTexImage2D`.

`flattenOnto` (`330`) walks ancestor properties onto the mesh. Alpha blend/test, blend factors, depth, stencil-both and alpha → `cull = false`. Dest blend `GL_DST_ALPHA` is rewritten to `GL_ONE` (`386`). Textures: slot 0 base, 1 dark, 2 detail, 4 glow (`465`). Missing source → 1×1 white (`GpuCache.whiteId`).

`NiTriStrips` are expanded to a triangle index list in `NifFile` (`76`, `431`). `skipMeshes` / root collision nodes are not drawn (`SceneNode.java:15`, `drawNode` `551`).

Land (`LandMesh.attach`): one 65×65 heightfield in local XZ (height in local Z, so GL Y after the cell root), one draw per distinct LTEX. UV 0..1 across the cell, `uvScale` 16. `terrainPass` set. If more than one texture, every layer is `alphaBlend` with a 17×17 mask. First layer `SRC_ALPHA, ZERO`, `GL_GEQUAL`. Later layers `SRC_ALPHA, ONE`, `GL_EQUAL`. All of them take the negative polygon offset. One texture: no blend map, opaque pass 1.

Actors: `placed.actor = true` (`288`, `378`). Reflection returns on that node and does not walk children. Skins are CPU `Skinning.apply` then `MeshGpu.updateVertices` (`MeshInstance.reskin`, `31`), which also rebuilds the local AABB. That runs in `NpcMannequin` during `CellSceneBuilder.update`, inside the `UPDATE` section (`update.skin`, `1894`), before `render`. No GPU skinning.

The renderer does not stream. It draws the `SceneNode` it is given. Exteriors are one root for the 5×5-minus-corners (`EsmFile.CELL_GRID_RADIUS = 2`, `inCellGrid` drops the four corners, `EsmFile.java:29` and `233`). One water plane for that root, not per land tile. Each exterior tile owns a subtree under the root holding its land and refs, so a walk recenter moves the overlapping tile subtrees into the new builder and builds only the entering strip; a teleport or interior swaps the whole root. Outside the active 5x5-minus-corners, a land-only far ring fills the rest of the square out to the ring radius ([phase61-far-land-rings.md](phases/phase61-far-land-rings.md), [phase62-view-distance.md](phases/phase62-view-distance.md)): far tiles carry no refs, bodies, or nav, and terrain meshes draw past the view-distance cull, which only applies to non-terrain meshes. Ring radius comes from `exteriorViewDistance` (default keeps the 7x7). `GpuCache` and the two water FBOs survive the swap. See [distant-land.md](distant-land.md) for what is still missing past the ring.

## Lighting and fog

`bindLighting` (`397`): sun direction, ambient, sun color. Null lighting uses a fixed sun and ambient and zero point lights. Exteriors: `ClearCycle.applyLighting` overwrites ambient, sun color, sun direction, and fog color every frame, and drives exterior fog depth from the weather blend (`configureFog(fog, fogDensity)`); Clear carries depth 0 (fog off, as shipped), Overcast .70, Rain .8, Thunderstorm 1.0 (batch next30; debug force `weatherForce`, 3 = Overcast, 4 = Rain, 5 = Thunderstorm, transitions on real seconds like upstream). Outdoor world and water shaders do not fog (fog still feeds the sky, clear color, and cloud pass). Rain is a persistent streak emitter (`RainEmitter`, one dynamic mesh in the alpha pool, skipped in reflection and underwater/interior) driven by the precipitation amount, which switches hard at the next weather's Rain_Threshold (0.6) with an alpha ramp. Thunder is colour only: per-weather flash envelopes (`Thunder`) sum across a transition and add to fog, ambient, and sun, with Thunder0-3 one-shots on strikes. Regional climate (slice 4): REGN chances seed `WeatherRegions` on cell enter (RGNN), picks expire together every 20 game hours, walking a border queues a blend, teleporting snaps, wait/rest/travel/train fast-forwards, and save v11 stores the whole state. The sky script opcodes `GetCurrentWeather`, `ChangeWeather`, and `ModRegion` call the same table. Cloud texture swap, Foggy/Snow/Blizzard/Ash/Blight rows, precipitation occlusion, and water ripples stay deferred.

Interiors: `configureFog(cell.fogColor, cell.fogDensity)` (`47`). `fogStart = viewDistance * (1 - density)`, `fogEnd = viewDistance` (the `exteriorViewDistance` debug var, 7168 by default), `fogScale = 1/(end-start)`. Density 0 disables fog.

`bindFog` (`415`): `fogOff` forces off (refraction passes `true`). Else if the eye is below `HEIGHT`, underwater fog is forced on. Start is `7168 * (1 - 2.5)` because `UNDERWATER_DAY_FOG` is 2.5 (`15`, `67`), so the start is negative and the eye is already partway into the ramp. Color is `UNDERWATER_COLOR` mixed 0.85 toward the cell fog color (`75`). Else the cell fog uniforms, or off.

Point lights: positions are GL world translations (`finishLights`). Attenuation stored as constant `0`, linear `3/radius`, quadratic `0`. A light is uploaded only when the distance from the light to the mesh AABB is within `radius * 2` (the shader’s cutoff). Among those, at most eight, the closest. Negative lights flip the diffuse RGB. Flicker updates in `CellLighting.updateFlicker` before the draw, from `JvmMwApp`.

Sun direction for the world shader is GL (`ClearCycle.lightDirGl`). The water shader is handed `(sunDir.x, -sunDir.z, sunDir.y)`.

## Water

```mermaid
flowchart TD
  subgraph gate ["see the water"]
    plane["water rectangle vs frustum edges"]
    occ["occlusion query from a few frames ago"]
    plane --> occ
  end
  gate --> mirror["reflection, half the window, only when the eye is above the plane"]
  mirror --> main["main view: sky, land, opaque"]
  main --> query["occlusion query of the water quad, color and depth writes off"]
  query --> copy["blit window color and depth into the refraction textures"]
  copy --> shade["water plane, then alpha"]
```

### Why the mirror is still a redraw

The water shader cannot sample the framebuffer it is drawing into. Refraction does not need its own scene: sky, land, and solid meshes are already in the window, and a blit copies that color and depth before the water plane is drawn. [phase59-main-refraction.md](phases/phase59-main-refraction.md) supersedes the phase 33 ban on removing that scene pass. Leaves and glass stay after the water plane, so they are not in the copy.

The reflection cannot be copied from the main frame. `reflectMat` is column-major Y scale −1 and Y translation `2 * HEIGHT` (−2). `cam.view` and `cam.combined` are multiplied by it for the reflection pass only. The camera position does not move. The reflected view sees mirrored, often off-screen geometry. Sun is skipped so the disc is not in the mirror; the shader still adds a sun specular. A mesh whose world box is entirely on the clipped side of the plane is not submitted.

The copy already contains whatever fog the world pass wrote. Above water, Town fog is off, and the water shader may still fog. Underwater, the water shader fogs too: the fresnel ring is the mirror, and that mirror is not in the copy. A distorted refraction sample whose depth is nearer than the water pixel is dropped, so the shore does not smear into the waves. Where land is closer than the plane, the water fragments fail `GEQUAL` and the main-pass pixel stays.

### Targets

Reflection color is half the window on each axis (`max(1, width / 2)` by `max(1, height / 2)`), RGBA8, linear, clamp. It is reallocated when the window size changes. The desc is created at 1x1 and sized per frame by `resize(width / 2, height / 2)` instead of `RenderTargetDesc.scale()`: `scale` sizes from a basis with round-half-up, so odd window sizes would differ by a pixel from integer `width / 2`, and the target exists before any window size is known (headless runs included). Same-aspect half-window sizing is what the screen-UV mirror sampling needs. This supersedes the fixed 512×512 rule in [phase33-water-rtt.md](phases/phase33-water-rtt.md). Reflection depth is a 32-bit float renderbuffer of that same size. Refraction color matches the window. Refraction depth is 32-bit float when the scene target is float, else 24-bit, and it is reallocated when the window size changes. The depth texture is nearest, compare mode none, so the shader reads the stored reversed-Z value. FBOs are checked complete. Contents stay until the next copy or reflection pass; a cell swap does not clear them.

`u_cameraNear` and `u_cameraFar` on the water draw are that frame’s camera planes. The scene depth was written with the same planes. Changing far between the scene and the water draw breaks the depth tint.

### Gate

`collectWater` fills `waterBox` from every `waterShader` mesh's world AABB.

- `waterPlaneInFrustum` tests the twelve frustum edges against the plane `y = HEIGHT` and keeps a hit that lands inside `waterBox` (1 unit of slack). The 80000×80000 box still overlaps a look straight up, so `boundsInFrustum` on that box is not the test. Pitch is clamped to ±89°, and at a steep look up every corner is above the plane, so this returns false.
- If the rectangle misses the frustum, `holdWater(false)`. That is the straight-up case.
- After land and solid meshes, the water quad is drawn into the main depth buffer with color writes and depth writes off. The depth test stays `GEQUAL`. A sample that passes means the plane is in front of the land. The query is `GL_ANY_SAMPLES_PASSED_CONSERVATIVE` when the context is 4.3 or newer, otherwise `GL_ANY_SAMPLES_PASSED`. If neither exists, the frustum test alone keeps the mirror.
- The result is not read on the frame that started it. Four query ids are kept. One is read only when it is at least three frames old and `GL_QUERY_RESULT_AVAILABLE` is true. `GL_QUERY_RESULT` is used only after that. A query still pending after eight frames is deleted and replaced, and its result is never read. A visible result sets `waterHold = 45` and `waterShown`. A hidden result calls `holdWater(false)`, which keeps the old answer until the hold reaches 0.

Until the first answer arrives, a plane inside the camera still draws the mirror, so the harbor does not wait on the GPU. The eye being under `WaterMesh.HEIGHT` skips the mirror even when the plane is visible. The refraction copy still runs in that case. When the hold expires because land covers the plane, both the mirror and the copy stop.

`ms.rttReflect == 0` means this frame did not redraw the mirror. `ms.rttRefract == 0` means this frame did not blit. `beginFrame` zeros a section that was not begun. `gpu.rttRefract` reaches 0 a frame or two later, when that skipped frame's timer slot is read. The occlusion read never waits, and neither does the timer read.

The plane is drawn either way. The gate skips the mirror redraw, and it skips the blit once the surface has been hidden. There is no coverage estimate and no Bullet ray in this test.

### Underwater

One threshold: `WaterMesh.HEIGHT` (GL Y −1). The plane is not at 0.

- Fog flag: `water && WaterMesh.eyeBelow(cam.position.y)`, and `eyeBelow` is `eyeY < HEIGHT`. That boolean is what `bindFog` receives for the world pass and the water pass.
- Shader: `u_cameraTes.z < u_waterHeight`. `u_waterHeight` is `HEIGHT`, uploaded in `drawWater`. `u_cameraTes.z` is the eye's GL Y. Strictly below is the underwater look (IOR `1/1.333`, refraction × 1.5, no depth tint). At or above is the above-water look.

On the plane both are above water. They are computed from the same eye Y in the same frame, so they flip together. The near plane does not move the cut. It is 1 unit in front of the eye along the look (`camera.near = 1`), not 1 unit of height. Sitting exactly on the surface (`eyeY == -1`) keeps both flags off: above-water fog and the above-water shader. The surface passes through the eye, and the near clip hides the first unit along the look, so the water you see starts about 1 unit ahead and is still shaded as above water. A step strictly below −1 turns fog and the shader on that same frame, even if you are looking up and the near plane is already in the air.

The world pass and the water pass receive the underwater fog flag. The mirror pass does not run while the eye is under the plane, so `draws.rtt` and `ms.rttReflect` stay 0. Looking straight up stays inside the dark window (the fog-colored sky in the copy). The shader replaces the mirror sample with the underwater fog, so a stale reflection cannot paint a lighter ceiling. The sun and clouds stay off while the eye is below the plane. The glint is off. The copied view is the underwater fog.

F3 prints `eyeY`, `waterY`, `fogUnder`, and `shaderUnder`. In Town, dip the eye just under the surface: `waterY=-1.000`, and both flags are 1 only when `eyeY` is below that. On the surface both are 0.

## Profiling and F3

`FrameProfiler` sections: `walkStep`, `update`, `rttRefract`, `rttReflect`, `sky`, `terrain`, `opaque`, `water`, `alpha`, `hud`, plus `FRAME` which is not in `NAMES`. `begin`/`end` store `System.nanoTime` deltas. A section is CPU time around the submits, including driver time spent inside those calls, not GPU completion. The fattest overlay name is the max among `NAMES` only, and it stays a CPU time. Timing storage and window math live in engine-core `FrameTimingCore`; `FrameProfiler` delegates and syncs its public fields, and its one `SECTION_NAMES` list feeds both the core and the cumulative `SectionProfiler` bridge. The perf HUD text and scene counts rebuild every 6th frame, not per frame.

`GpuPassTimer` is off unless `DebugVars.gpuTimers` is on (`jvmmw.debug.gpuTimers=1`, default off). Bracketing each pass with `GL_TIME_ELAPSED` made the first pass of the frame wait on the GPU: F3 showed refraction at about 2 ms on the GPU and tens of milliseconds on the CPU. Timers now write a `GL_TIMESTAMP` at the start and end of refraction, reflection, sky, terrain, opaque, water, and transparent, and read it back with the 64-bit getter. The pairs are slots in `engine-gl`'s `GpuTimer` (`LwjglTimestampQueries`). `gl.timers` reads the ready prefix and the drop count, and does not wait. Headless `engine gl.timers` has no ring. Four frames of stamps are kept. The scan uses the newest frame that is at least three frames old and whose stamps are ready. `GL_QUERY_RESULT` is used only after `GL_QUERY_RESULT_AVAILABLE` is true, and a stamp younger than three frames is not asked about at all. A stamp still pending after eight frames is discarded and counted. It is not stored as 0 ns, so it cannot hide a later sample. Once a finished frame drew the water cameras, the overlay’s GPU half and the `gpu.*` line stay on that frame until a newer look at the water replaces it. `gpu.water=1` marks that line. The CPU half (`ms.*`, and the left number in `refract 9.5/1.8`) is still the current frame. Toggle off, or no timer support, leaves the overlay without those lines and writes `gpu=off`. The debug line shows `gpuTimers=0` or `1`. Slot harvest logic lives in engine-gl `GpuPassTimerHost` over `LwjglTimestampQueries`; jvm-mw `GpuPassTimer` is a thin adapter mapping FrameProfiler sections to host labels. The renderer builds it lazily on the first gpuTimers-on frame, so with timers off nothing binds for `gl.timers`.

`addDraw` (`126`): while `setRtt(true)`, increment `draws.rtt` and return (no tri count). Else `draws` and `tris`, and bucket pass 1 / 2 / 0. Pass `-1` (the water plane) counts in `draws` and `tris` only. Sky draws are uncounted. `drawsCulled` is unbucketed.

`fps` is `1000 / mean(frameMs)` over up to 60 frames (`97`). `n` in the overlay is `histCount`. Treat fps as settled at `n=60`.

F3 and the Dump button call `debugSnapshot`: clipboard, log, and `build/debug-snapshot.txt`. Text is camera, fog, `underwater=` (the fog flag), then `eyeY` / `waterY` / `fogUnder` / `shaderUnder`, Bullet, nav, `glError`, then `profiler.appendDump`. The dump does not include `waterHold` or whether the mirror ran. `PerfTrace` adds nested spans (`water.query`, `water.occlude`, `update.skin`, `load.*`) and keeps spans over 50 ms. The occlusion read is `water.query`. The quad draw is `water.occlude`. Neither is supposed to show up in `traceSlow`.

The headless `debugCli` does not create a GL context. It cannot validate a shader or a pass.

## Invariants

- Solid, cutout, water, and sky programs, plus a tiny program used only to draw the water quad into the occlusion query. A float scene target and two water FBOs. The HUD is the only pass on the default framebuffer. No MRT, no MSAA resolve.
- Pass order on the main view is sky, land, opaque, water, alpha. Solid meshes draw before alpha-tested ones. Land and solid are front to back. Alpha is last because it blends against what is already in the color buffer. Land blending happens in pass 1, before opaque, with its own blend func and `GL_EQUAL` on later layers.
- `glClipControl` zero-to-one is on only for the 3D pass, and only when the driver has it. It is off again before the HUD.
- Do not write `gl_FragDepth` into the scene or the refraction depth. That disables the early depth test and will not match reversed-Z.
- `GL_CLIP_DISTANCE0` is enabled only around the RTT world draws (`475`, `508`) and forced off before the HUD (`1125`). Sky in the reflection pass is drawn with clip disabled (`470`).
- Do not rebuild the reflection frustum from the reflected matrix (`468`).
- Do not frustum-cull sky or the water plane.
- The reflection map is half the window, same aspect as the screen. [phase33-water-rtt.md](phases/phase33-water-rtt.md) said to keep it at 512×512; that rule is superseded. The separate refraction scene pass is gone: [phase59-main-refraction.md](phases/phase59-main-refraction.md) supersedes that other rule in the same phase doc. Refraction is a window-sized copy.
- Shared `MeshGpu` means shared materials. Per-placement data is the `SceneNode` transform and `MeshInstance.frontClockwise` / skin fields.
- DDS and blend maps must be complete before the first sample or the first outdoor frame flashes white (engine-gl `DdsParser`/`TextureCache`, `LandMesh.java:34`).
- `glGetError` after `render` is the frame's `glError=` (`1250`). A non-zero value is a failed invariant, not a profiler section.

## Divergence

Useful if a change is about to chase the C++ viewer. This renderer is one forward pass with CPU skinning, a half-window reflection, Clear-day hour only, no mesh occlusion, no interior water plane (water is attached only when `!cell.interior`). The water plane itself is tested with an occlusion query so a hidden surface does not redraw the mirror. Reflection always skips actor roots; that is not a setting. Exterior mesh fog is off. Depth is reversed-Z in a float target. Shaders do not write `gl_FragDepth`.

## Proposals

Not implemented, except (a), which has shipped. Do not start the rest inside an unrelated change. (c) and anything in (e) that shrinks an RTT or skips refraction need a new phase doc that supersedes [phase33-water-rtt.md](phases/phase33-water-rtt.md). Read the local OpenMW pin before copying a constant from it. Do not fetch that tree from GitHub.

(a) Shipped as [phase58-gpu-timers.md](phases/phase58-gpu-timers.md). Pass times are `GL_TIMESTAMP` pairs, off unless `gpuTimers` is on. They do not replace F3. `glGetError` still runs once after `render`, outside the named sections.

(b) Shipped for the reflection walk in [phase59-main-refraction.md](phases/phase59-main-refraction.md). A world box entirely on the clipped side of the plane is not submitted. There is no plane epsilon.

(c) Shipped in that same phase. After sky, land, and opaque, the window color and depth are blitted into window-sized refraction textures. A distorted sample nearer than the water pixel is rejected. Underwater fog is not applied a second time. The reflection redraw remains.

(d) Partly shipped in that same phase. `bindUnit` skips a bind and a wrap change when they are already set. Per-mesh uniforms, the model matrix, and the eight lights upload only when the value changed inside the pass. The main scene is walked once. Draws are still in tree order, not sorted by texture.

(e) Shipped for the half-window reflection and the underwater skip. Actors were already skipped. The reflection cull is still 20px, now on the half-window map. Still open: a higher reflection-only pixel threshold.

(f) Shipped for the occlusion query. The five Bullet rays are gone. The query says whether any of the water quad passed the depth test. It does not scale reflection quality from how much of the plane is visible. A look that leaves the plane outside the frustum still ends the hold.

(g) Shipped. Reversed-Z in a float depth target, with `glClipControl` when the driver has it. Fragment shaders do not write `gl_FragDepth`. The window depth buffer is still 24-bit and is not the scene depth.

(h) Update the reflection map on a fraction of frames, as a quality option. Today, when `seeWater` is true, both maps are redrawn every frame. The gate turns them off after the hold when the plane leaves the frustum.

(i) Long-term: screen-space planar reflections, with the sky or a low-detail planar pass where the mirror looks off screen. Nothing in the tree gathers screen-space reflection. Not worth doing first: oblique near-plane clipping. Clip is `gl_ClipDistance` in world space. An oblique projection would change the reversed-Z near plane and would have to be kept in sync with `reflectMat`.

## How to change it

1. Read the method you are editing and the pass table above. Phase docs record what a slice intended. `renderReflection`'s frustum comment overrides phase 31.
2. A new full-screen pass belongs in `ForwardRenderer.render`, with the same state restore the pass you copied ends with (`GL_CLIP_DISTANCE0` off, front face CCW, viewport back to the window, `resetForScene2d` still safe for the HUD).
3. A pass that draws into the scene target or the refraction depth texture must use the reversed-Z projection and must not write `gl_FragDepth`. A different depth value will not line up with what is already in those buffers. Restore `glClipControl` to the default range before the HUD if you turned zero-to-one on.
4. Calling `drawNode` again re-walks the tree, re-culls, and adds to `drawsCulled` / `draws` or `draws.rtt`. That is the current pattern. A shared visible list is proposal (d), not a silent refactor inside a feature.
5. Do not enable `GL_CLIP_DISTANCE0` on the main view. The shader's zero-plane guard is not a license to leave the clip enable on; sky and the HUD do not set `gl_ClipDistance`.
6. Do not sample the framebuffer you are drawing into. The water maps exist for that reason.
7. New profiler sections mean editing `FrameProfiler` `NAMES`, `SECTION_COUNT`, and `appendDump` together. A new GPU pass also goes in `GPU_SECTIONS` so the overlay and the `gpu.*` line stay in step. Dump text is what agents compare across runs. Leave `n=60` as the settle point. Leave `ms.*` as one float per name.
8. F3 after a change: `glError=0`, and the `ms.*` / `draws.*` lines still parse. `ms.rttRefract=0` means the gate skipped the pass, not that the GPU was fast. `gpu.water=1` means the `gpu.*` numbers are from a frame that did draw the water cameras, even when this dump’s `draws.rtt` is 0. `gpu.rttRefract=0` with `gpu.water=0` means no water frame has been read yet. `gpu=off` means `gpuTimers` is off or the driver has no timer queries. `debug.gpuTimers` on the debug line is the toggle.
9. `gradlew.bat :core:debugCli` does not compile or run these shaders.
10. Cell-root rotation, NIF 3×3 copy, and skin packed order are load-time. A render-pass change that "corrects" them will open seams or flatten actors. Those rules are in the `NifSceneBuilder` and `Skinning` class comments.
11. The reflection map stays half the window, same aspect as the screen. Refraction is the window-sized copy from phase 59, not a second scene.
12. Never `ModelBatch`.

## Glossary

| Term | In this tree |
| --- | --- |
| Pass 0 / 1 / 2 | Opaque / land / alpha-blend, `drawNode`'s third argument. |
| RTT | The reflection framebuffer, or the window-sized refraction copy. |
| `seeWater` | `collectWater` and `waterInView`. Gates the RTTs, not the water plane draw. |
| `waterRtt` | True during the reflection pass. Switches the feature cull to 20px on that map's height. |
| `reflectMat` | Y-up mirror through `y = -1`, applied to the view. Draws rebuild from that view. `cam.combined` stays the player matrix so the frustum does not flip. |
| Reversed-Z | Window depth 1 at the near plane and 0 at the far plane. The early depth test can run because shaders do not write `gl_FragDepth`. |
| `draws` | Submitted main-view draws, including the water plane, excluding sky and RTTs. |
| `draws.rtt` | Submitted draws inside either RTT. Sky not included. Tris not included. |
| `drawsCulled` | Skipped mesh submissions, all walks, this frame. |
| `n` | Frames in the 60-wide CPU frame-time window. |
