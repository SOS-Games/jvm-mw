# Phase 59: Main-frame refraction

This slice supersedes the [phase33-water-rtt.md](phase33-water-rtt.md) rule that forbids removing the separate refraction scene pass. Reflection stays a 512 redraw. The refraction texture becomes a copy of the main frame after sky, land, and opaque meshes.

## Goal

Same viewer. Town is still the default load. Harbor water still shows the seafloor through the waves, a reflection of the docks and sky, and a clean change when the eye goes below `WaterMesh.HEIGHT`.

`ms.rttRefract` is the copy, near 0. `draws.rtt` counts only the reflection redraw. `ms.opaque` and `ms.alpha` drop because each mesh no longer resets texture wrap and unchanged uniforms, and the main scene is walked once.

## In scope

- `bindUnit` binds a texture only when that unit does not already have it, and sets wrap only when that texture's wrap is not already what this mesh wants.
- Per-mesh uniforms upload only when the value changed since the previous mesh in that pass. Uniform locations stay cached.
- One walk builds the land, opaque, and alpha lists. Each pass draws its list. The reflection walk is separate, because its cull is the mirrored box, 20 px on 512, and no actors.
- In the reflection walk, skip a mesh whose world box is entirely below the plane. The clip keeps that side from either eye position. A box that touches the plane still draws. No added epsilon.
- After sky, land, and opaque, blit the window color and depth into the refraction target, then draw the water plane. The refraction textures match the window size. A wave sample that lands nearer than the water surface is rejected, so the shore does not smear into the water. Underwater, the copy already has the fog, so the water shader does not fog it again.

## Out of scope

- Dropping the reflection redraw, or shrinking it below 512
- Occlusion, shadows, merging land draws, keeping overlapping tiles
- Reordering alpha in front of the water plane

## Pass / fail

Town, look at the harbor, `n=60`. `glError=0`. `ms.rttRefract` near 0, `draws.rtt` well below the previous harbor figure (that figure counted both scene redraws), `ms.opaque` and `ms.alpha` down. Waves still show the bottom. The mirror still shows docks and sky. Dipping the camera strictly below `y = -1` still switches fog and the shader together, and the view through the surface stays readable.

## Other-LLM claims

None.
