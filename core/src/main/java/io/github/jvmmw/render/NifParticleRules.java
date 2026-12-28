package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiAlphaProperty;
import io.github.jvmmw.nif.NiAvObject;
import io.github.jvmmw.nif.NiGravity;
import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiParticleBomb;
import io.github.jvmmw.nif.NiParticleCollider;
import io.github.jvmmw.nif.NiPlanarCollider;
import io.github.jvmmw.nif.NiSphericalCollider;
import io.github.jvmmw.nif.NiColorData;
import io.github.jvmmw.nif.NiParticleColorModifier;
import io.github.jvmmw.nif.NiParticleGrowFade;
import io.github.jvmmw.nif.NiParticleModifier;
import io.github.jvmmw.nif.NiParticleRotation;
import io.github.jvmmw.nif.NiParticleNode;
import io.github.jvmmw.nif.NiParticleSystemController;
import io.github.jvmmw.nif.NiParticlesData;
import io.github.jvmmw.nif.NiSourceTexture;
import io.github.jvmmw.nif.NiTexturingProperty;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NifKeyMap;
import io.github.jvmmw.nif.NifRecord;
import io.github.jvmmw.nif.PixelDataImage;
import io.github.sosgames.engine.gl.DdsImage;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Pure simulation rules for playing retained NIF particle data
 * (P1 parser retention: NiParticleSystemController +
 * NiParticlesData + modifier chains), with the emitter mathematics
 * of OpenMW's loader quoted at the pin. No GL and no LibGDX types:
 * {@link NifParticlePlayer} owns the pooled storage and the shared
 * SceneNode/MeshGpu draw path (the ParticleBursts pattern), this
 * class owns definitions and per-particle curves so headless tests
 * can drive both without a GL context (the one GL-touching entry
 * point is the embedded-texture upload half,
 * {@link #embeddedTextureId}). Randomness is injected by
 * the caller (seeded in tests, {@code new Random()} at runtime),
 * matching RainEmitter's constructor seam.
 *
 * <p>Played this slice: constant-rate emission (birth rate or the
 * loader auto-rate), box-placer spawn offsets, cone shooter
 * velocity, lifetime with variation, grow/fade size, wind/point
 * gravity, particle-bomb force windows, NiColorData colour-key
 * curves over particle age (constant initial colour as fallback),
 * and the stored initial particle state carried by the
 * controller/data records.
 * Colliders play as bounce operators (upstream
 * handleParticlePrograms, nifloader.cpp:1219-1235 @ f4bec41;
 * PlanarCollider/SphericalCollider operate,
 * particle.cpp:646-739 @ f4bec41): {@link #applyPlanarCollider}
 * and {@link #applySphericalCollider} mirror the reflect-by-
 * bounceFactor math as post-integration corrections (position
 * pushed to the contact point/surface) — upstream operators
 * only rewrite velocity, pre-integration. The
 * spawnOnCollision/dieOnCollision fields stay retained-only:
 * upstream parses them only at version >= 4.2.0.2
 * (particle.cpp:73-77 @ f4bec41) and no reader outside
 * components/nif ever plays them, so a bounce never spawns or
 * kills here either. Retained but exposed only (see
 * {@link Definition}): the BSPArrayController at-vertex geometry
 * emitter, and PSys emitter records (unreachable in VER_MW
 * files). Rotation modifiers are presence-only: the parser
 * retains NiParticleRotation (particle.hpp:111-118,
 * particle.cpp:100-107 @ f4bec41) and bind copies just
 * {@link Definition#hasRotation}; the axis and speed fields
 * are never read, matching the pin loader's explicit no-op
 * branch (nifloader.cpp:1212-1215 @ f4bec41). The
 * spawn-on-death generation
 * fields are likewise exposed only, and that matches the pin:
 * upstream parses them (NiParticleSystemController fields,
 * components/nif/controller.cpp:209-213 @ f4bec41; the PSys
 * NiPSysAgeDeathModifier/NiPSysSpawnModifier records,
 * components/nif/particle.cpp:286-292,431-443 @ f4bec41) but
 * the loader never plays them (handleParticleEmitter,
 * components/nifosg/nifloader.cpp:1296-1338 @ f4bec41;
 * handleParticlePrograms, :1171-1236 @ f4bec41;
 * ParticleSystemController, components/nifosg/controller.cpp:
 * 588-613 @ f4bec41); the fields have no reader outside
 * components/nif. Spawning child particles on particle death
 * would be Gamebryo behaviour the pin does not implement, and
 * actor death spawns no particle effect upstream either
 * (Actors::killDeadActors, apps/openmw/mwmechanics/actors.cpp:
 * 1783-1838 @ f4bec41). Where MW data lacks a field the loader
 * leaves the upstream default in place; the two Java-side pool
 * caps in NifParticlePlayer are marked provisional.
 */
public final class NifParticleRules {

    private NifParticleRules() {
    }

    /** One retained NiGravity, copied by value (particle.hpp:37-66 @ f4bec41). */
    public static final class GravitySpec {
        public float decay;
        public float force;
        public int type;
        public final float[] position = new float[3];
        public final float[] direction = new float[3];

        GravitySpec(NiGravity src) {
            decay = src.decay;
            force = src.force;
            type = src.type;
            System.arraycopy(src.position, 0, position, 0, 3);
            System.arraycopy(src.direction, 0, direction, 0, 3);
        }
    }

    /**
     * One retained NiParticleBomb, copied by value
     * (particle.hpp:68-80 @ f4bec41). The bomb is a timed force
     * operator on existing particles, never an emitter: upstream
     * runs it in its own ModularProgram window
     * (nifloader.cpp:1198-1200 @ f4bec41) and
     * {@link #bombDeltaVel} mirrors the operate() math
     * (particle.cpp:384-425 @ f4bec41).
     */
    public static final class BombSpec {
        public float range;
        public float duration;
        public float strength;
        public float startTime;
        public int decayType;
        public int symmetryType;
        public final float[] position = new float[3];
        public final float[] direction = new float[3];

        BombSpec(NiParticleBomb src) {
            range = src.range;
            duration = src.duration;
            strength = src.strength;
            startTime = src.startTime;
            decayType = src.decayType;
            symmetryType = src.symmetryType;
            System.arraycopy(src.position, 0, position, 0, 3);
            System.arraycopy(src.direction, 0, direction, 0, 3);
        }
    }

    /**
     * One retained NiPlanarCollider, copied by value
     * (particle.hpp:92-101 @ f4bec41; bounce and the
     * version-gated spawn/die flags from the
     * NiParticleCollider base, particle.hpp:82-89,
     * particle.cpp:68-78 @ f4bec41). Only the bounce plays
     * (particle.cpp:646-671 @ f4bec41); spawn/die are carried
     * for fidelity and never acted on, exactly as upstream.
     */
    public static final class PlanarColliderSpec {
        public float bounceFactor;
        public boolean spawnOnCollision;
        public boolean dieOnCollision;
        public final float[] extents = new float[2];
        public final float[] position = new float[3];
        public final float[] xVector = new float[3];
        public final float[] yVector = new float[3];
        public final float[] planeNormal = new float[3];
        public float planeDistance;

        PlanarColliderSpec(NiPlanarCollider src) {
            bounceFactor = src.bounceFactor;
            spawnOnCollision = src.spawnOnCollision;
            dieOnCollision = src.dieOnCollision;
            System.arraycopy(src.extents, 0, extents, 0, 2);
            System.arraycopy(src.position, 0, position, 0, 3);
            System.arraycopy(src.xVector, 0, xVector, 0, 3);
            System.arraycopy(src.yVector, 0, yVector, 0, 3);
            System.arraycopy(src.planeNormal, 0, planeNormal, 0, 3);
            planeDistance = src.planeDistance;
        }
    }

    /**
     * One retained NiSphericalCollider, copied by value
     * (particle.hpp:103-109 @ f4bec41; base bounce/spawn/die as
     * {@link PlanarColliderSpec}). Bounce only, as upstream
     * (particle.cpp:699-739 @ f4bec41).
     */
    public static final class SphericalColliderSpec {
        public float bounceFactor;
        public boolean spawnOnCollision;
        public boolean dieOnCollision;
        public float radius;
        public final float[] center = new float[3];

        SphericalColliderSpec(NiSphericalCollider src) {
            bounceFactor = src.bounceFactor;
            spawnOnCollision = src.spawnOnCollision;
            dieOnCollision = src.dieOnCollision;
            radius = src.radius;
            System.arraycopy(src.center, 0, center, 0, 3);
        }
    }

    /**
     * One retained flip-controller source texture, in source order
     * (nifloader.cpp:1152-1161 @ f4bec41): external path and/or the
     * decoded embedded image, resolved external-first at the mesh
     * sites exactly like {@link Definition#texturePath} /
     * {@link Definition#embeddedTexture}.
     */
    public static final class FlipSource {
        /** External source file ("" when internal/absent), as retained. */
        public String path = "";
        /** Decoded embedded NiPixelData, or null (external/absent/invalid). */
        public PixelDataImage.Image embedded;
        /** Embedded NiPixelData record index behind {@link #embedded}, -1 = none. */
        public int embeddedPixelData = -1;
        /** GpuCache key for the embedded upload ("" = derive at upload). */
        public String embeddedKey = "";
    }

    /**
     * Immutable-ish emitter definition: plain fields resolved once
     * at bind time from the retained records (or supplied directly
     * by a migrating caller such as the burst/weather worker via
     * {@link #point}). Angles are radians, sizes/lengths are NIF
     * units, and the cone is the pin's ParticleShooter cone
     * (particle.cpp:203-217 @ f4bec41).
     */
    public static final class Definition {
        /** Particles per second (loader counter, nifloader.cpp:1306-1313 @ f4bec41). */
        public float rate;
        public float speedMin;
        public float speedMax;
        public float planarAngle;
        public float planarAngleVariation;
        public float declination;
        public float declinationVariation;
        public float lifetime;
        public float lifetimeVariation;
        /** Template size every fresh particle starts from (nifloader.cpp:1401-1402 @ f4bec41). */
        public float initialSize;
        public final float[] initialColor = new float[] {1f, 1f, 1f, 1f};
        /** Half extents of the box placer (emitterDimensions / 2, nifloader.cpp:1331-1333 @ f4bec41). */
        public final float[] halfExtents = new float[3];
        /** Pool quota hint: data particle count when present, else stored count (nifloader.cpp:1246,1251 @ f4bec41); 0 = unknown. */
        public int quota;
        /** One-shot burst count hint (stored active count when present, else quota sources); 0 = caller default. */
        public int burstCount;
        /** Grow/fade times; both 0 when no NiParticleGrowFade is chained (affector no-op, particle.cpp:249-252 @ f4bec41). */
        public float growTime;
        public float fadeTime;
        /** Played gravity modifiers, in chain order (particle.cpp:314-347 @ f4bec41). */
        public final List<GravitySpec> gravities = new ArrayList<>();
        /** Played particle bombs, in chain order; each fires only inside its [startTime, startTime+duration) window (nifloader.cpp:1198-1200, particle.cpp:384-425 @ f4bec41). */
        public final List<BombSpec> bombs = new ArrayList<>();
        /** NiColorData record index from NiParticleColorModifier, -1 = none. Resolved at bind time into {@link #colorKeys} (plus the flat copies below) when the record is a NiColorData with keys; dangling, wrong-type, or empty stays constant initialColor (fail-open). */
        public int colorModifierData = -1;
        /** Resolved NiColorData key map (reference, as storedParticles); null = no playable colour curve. Carries the interpolation type and Quadratic/TCB tangents {@link #colorAt} evaluates. */
        public NifKeyMap colorKeys;
        /** Flat copies of the resolved curve (times ascending, RGBA flattened); null = constant initialColor. Set by bind, or directly by a hand-supplied caller (played LINEAR). */
        public float[] colorKeyTimes;
        public float[] colorKeyColors;
        // Retained-but-not-played (pin-faithful: upstream parses the
        // generation fields and never plays them, see class javadoc).
        // hasBomb mirrors !bombs.isEmpty() for boolean-only callers.
        public boolean hasBomb;
        /** Presence of a chained NiParticleRotation; axis/speed stay on the parsed record (upstream branch unused, nifloader.cpp:1212-1215 @ f4bec41). */
        public boolean hasRotation;
        /** Played planar colliders, in chain order (particle.cpp:646-671 @ f4bec41). */
        public final List<PlanarColliderSpec> planarColliders = new ArrayList<>();
        /** Played spherical colliders, in chain order (particle.cpp:699-739 @ f4bec41). */
        public final List<SphericalColliderSpec> sphericalColliders = new ArrayList<>();
        /** Mirrors a chained collider record of any kind, including a bare NiParticleCollider with no playable geometry (fail-open: lists stay empty, trajectories unchanged). */
        public boolean hasCollider;
        public int emitterIndex = -1;
        public int emitterModifierIndex = -1;
        public boolean atVertexEmitter;
        public int numSpawnGenerations;
        public float percentageSpawned;
        public int spawnMultiplier;
        public float spawnSpeedChaos;
        public float spawnDirChaos;
        /** Material hints resolved from the node properties at bind time (nearest ancestor texturing property when the node itself has none, see {@link #bind}). */
        public String texturePath = "";
        /**
         * Embedded NiPixelData decoded at bind time through
         * {@link PixelDataImage} (batch BD decoder), or null when the
         * source texture is external, dataless, or invalid (fail-open:
         * resolution then keeps the prior external/white behavior).
         * Upstream routes particles through the same source-texture
         * handling as geometry (handleSourceTexture ->
         * handleInternalTexture, nifloader.cpp:567-579,1919 @ f4bec41,
         * for particles via drawable properties at :1438-1440).
         */
        public PixelDataImage.Image embeddedTexture;
        /** Embedded NiPixelData record index behind {@link #embeddedTexture}, -1 = none. */
        public int embeddedPixelData = -1;
        /** GpuCache key for the embedded upload ("" = derive at upload). */
        public String embeddedTextureKey = "";
        /**
         * Retained NiFlipController for the node texturing property
         * (reference, as storedParticles), or null = no flip swap.
         * Upstream applies texturing properties to every node before
         * particle handling (applyNodeProperties, nifloader.cpp:788
         * then :790-791 @ f4bec41; handleTextureProperty :2068;
         * FlipController StateSet attach :1162-1164 @ f4bec41), so
         * particle systems flip exactly like geometry; the gate
         * (active, >= 2 source records, last qualifying wins) is
         * {@link NifSceneBuilder#flipControllerFor}'s. Null keeps
         * every synthesis site byte-identical to pre-flip behavior.
         */
        public NifFile.FlipControllerStub flip;
        /** Retained float-interpolator keys, or null (always null at VER_MW: the link is absent below 10.1.0.104). */
        public NifKeyMap flipInterp;
        /** Flip source textures in controller order; empty iff {@link #flip} is null. */
        public final List<FlipSource> flipSources = new ArrayList<>();
        /** Alpha blending from the node's own NiAlphaProperty, else the nearest ancestor's (see {@link #bind}); default true when none anywhere. The only alpha field retained: consumers derive blendDst from it, and alpha-test/blend-factor fields stay on the retained record, as for own-property binds before ancestor inheritance. */
        public boolean alphaBlend = true;
        /** Stored initial state for seeding (references, not copies): controller ParticleInfo list + data vertex/size arrays. */
        public List<NiParticleSystemController.ParticleInfo> storedParticles;
        public NiParticlesData particlesData;
    }

    /**
     * Loader auto-rate (nifloader.cpp:1312-1313 @ f4bec41): stored
     * particle count over mean lifetime. Zero-lifetime systems emit
     * nothing (nifloader.cpp:1309-1310 @ f4bec41).
     */
    // OpenMW components/nifosg/nifloader.cpp:1307-1313 @ f4bec41
    public static float emissionRate(NiParticleSystemController ctrl) {
        if (ctrl.noAutoAdjust()) {
            return ctrl.birthRate;
        }
        if (ctrl.lifetime == 0f && ctrl.lifetimeVariation == 0f) {
            return 0f;
        }
        return ctrl.particles.size() / (ctrl.lifetime + ctrl.lifetimeVariation / 2f);
    }

    /**
     * Definition from the controller alone (the VER_MW emitter is
     * the controller itself; there is no emitter record type at
     * 4.0.0.2). Speed range is speed ± variation/2 and the cone
     * angles pass through unchanged (nifloader.cpp:1317-1320
     * @ f4bec41); quota falls back to the stored count when no
     * data record is given (nifloader.cpp:1246 @ f4bec41).
     */
    public static Definition fromController(NiParticleSystemController ctrl, NiParticlesData data) {
        Definition def = new Definition();
        def.rate = emissionRate(ctrl);
        def.speedMin = ctrl.speed - ctrl.speedVariation * 0.5f;
        def.speedMax = ctrl.speed + ctrl.speedVariation * 0.5f;
        def.planarAngle = ctrl.planarAngle;
        def.planarAngleVariation = ctrl.planarAngleVariation;
        def.declination = ctrl.declination;
        def.declinationVariation = ctrl.declinationVariation;
        def.lifetime = ctrl.lifetime;
        def.lifetimeVariation = ctrl.lifetimeVariation;
        def.initialSize = ctrl.initialSize;
        System.arraycopy(ctrl.initialColor, 0, def.initialColor, 0, 4);
        for (int i = 0; i < 3; i++) {
            def.halfExtents[i] = ctrl.emitterDimensions[i] / 2f;
        }
        def.quota = data != null && data.numParticles > 0
            ? data.numParticles : ctrl.particles.size();
        def.burstCount = data != null && data.activeCount > 0 ? data.activeCount
            : ctrl.numParticles > 0 ? ctrl.numParticles : ctrl.particles.size();
        def.emitterIndex = ctrl.emitter;
        def.emitterModifierIndex = ctrl.emitterModifier;
        def.atVertexEmitter = ctrl.emitAtVertex();
        def.numSpawnGenerations = ctrl.numSpawnGenerations;
        def.percentageSpawned = ctrl.percentageSpawned;
        def.spawnMultiplier = ctrl.spawnMultiplier;
        def.spawnSpeedChaos = ctrl.spawnSpeedChaos;
        def.spawnDirChaos = ctrl.spawnDirChaos;
        def.storedParticles = ctrl.particles;
        def.particlesData = data;
        return def;
    }

    /**
     * Plain point-emitter definition for callers that already know
     * their numbers (bursts/weather migration): no NIF records, no
     * box volume, full-sphere cone in the ParticleBursts v1 mould
     * (horizontal spread PI, vertical PI/2 — provisional Java kind,
     * kept so migrated bursts keep today's look). Rate 0 with
     * {@link NifParticlePlayer#emitBurst} gives one-shot bursts.
     */
    public static Definition point(float rate, float lifetime, float lifetimeVariation,
                                   float size, float speedMin, float speedMax,
                                   float r, float g, float b, float a) {
        Definition def = new Definition();
        def.rate = rate;
        def.lifetime = lifetime;
        def.lifetimeVariation = lifetimeVariation;
        def.initialSize = size;
        def.speedMin = speedMin;
        def.speedMax = speedMax;
        def.planarAngleVariation = (float) Math.PI;
        def.declinationVariation = (float) (Math.PI / 2);
        def.initialColor[0] = r;
        def.initialColor[1] = g;
        def.initialColor[2] = b;
        def.initialColor[3] = a;
        return def;
    }

    /**
     * Full bind from a parsed file: finds the node's particle
     * controller in its controller chain (nifloader.cpp:1372-1380
     * @ f4bec41), resolves the data record, walks the modifier and
     * collider chains, and pulls texture/alpha hints from the node
     * properties. Each hint falls back independently to the
     * nearest ancestor carrying that property kind when the node
     * itself has none: texturing (texturePath/embedded/flip) via
     * ancestor StateSet inheritance (applyNodeProperties
     * nifloader.cpp:788 then particle handling :790-791
     * @ f4bec41) and alphaBlend via drawable-property collection
     * (collectDrawableProperties :123-144, applied for particles
     * at :1438-1440 @ f4bec41); own property wins, fail-open.
     * Returns null when the node carries no particle
     * controller. Only NiKeyframeController links can be followed
     * past (the other retained controller kind); an unknown link
     * stops the walk, mirroring "no playable controller found".
     */
    public static Definition bind(List<NifRecord> records, NiParticleNode node) {
        if (records == null || node == null) {
            return null;
        }
        NiParticleSystemController ctrl = null;
        int idx = node.controller;
        int guard = 0;
        while (idx >= 0 && idx < records.size() && guard++ <= records.size()) {
            NifRecord rec = records.get(idx);
            if (rec instanceof NiParticleSystemController particle) {
                ctrl = particle;
                break;
            }
            if (rec instanceof NiKeyframeController keyframe) {
                idx = keyframe.next;
            } else {
                break;
            }
        }
        if (ctrl == null) {
            return null;
        }
        NiParticlesData data = node.data >= 0 && node.data < records.size()
            && records.get(node.data) instanceof NiParticlesData particles
            ? particles : null;
        Definition def = fromController(ctrl, data);
        applyModifierChain(records, ctrl.modifier, def);
        applyModifierChain(records, ctrl.collider, def);
        resolveColorCurve(records, def);
        applyMaterialHints(records, node, def);
        return def;
    }

    private static void applyModifierChain(List<NifRecord> records, int head, Definition def) {
        int idx = head;
        int guard = 0;
        while (idx >= 0 && idx < records.size() && guard++ <= records.size()) {
            NifRecord rec = records.get(idx);
            if (rec instanceof NiParticleGrowFade growFade) {
                def.growTime = growFade.growTime;
                def.fadeTime = growFade.fadeTime;
            } else if (rec instanceof NiGravity gravity) {
                def.gravities.add(new GravitySpec(gravity));
            } else if (rec instanceof NiParticleColorModifier color) {
                def.colorModifierData = color.data;
            } else if (rec instanceof NiParticleBomb bomb) {
                def.hasBomb = true;
                def.bombs.add(new BombSpec(bomb));
            } else if (rec instanceof NiParticleRotation) {
                // Presence only: upstream parses the fields
                // (particle.cpp:100-107 @ f4bec41) but its loader
                // branch is an explicit no-op
                // (nifloader.cpp:1212-1215 @ f4bec41); axis and
                // speed stay on the retained record.
                def.hasRotation = true;
            } else if (rec instanceof NiPlanarCollider planar) {
                def.hasCollider = true;
                def.planarColliders.add(new PlanarColliderSpec(planar));
            } else if (rec instanceof NiSphericalCollider spherical) {
                def.hasCollider = true;
                def.sphericalColliders.add(new SphericalColliderSpec(spherical));
            } else if (rec instanceof NiParticleCollider) {
                def.hasCollider = true;
            } else if (rec instanceof NiParticleModifier) {
                // Unknown retained modifier kind: exposed only.
            } else {
                break;
            }
            idx = ((NiParticleModifier) rec).next;
        }
    }

    /**
     * Resolves the colour-modifier data link to its NiColorData
     * curve (nifloader.cpp:1203-1210 @ f4bec41): the key map is
     * kept by reference for interpolation/tangents, with flat
     * copies in colorKeyTimes/colorKeyColors. Fail-open: a
     * dangling index, a non-NiColorData record, or an empty or
     * truncated map (the parser retains those as empty) leaves
     * the constant initial colour in place.
     */
    private static void resolveColorCurve(List<NifRecord> records, Definition def) {
        int idx = def.colorModifierData;
        if (idx < 0 || idx >= records.size()
                || !(records.get(idx) instanceof NiColorData colorData)
                || colorData.keyMap == null || colorData.keyMap.empty()
                || colorData.keyMap.values.length < colorData.keyMap.times.length * 4) {
            return;
        }
        def.colorKeys = colorData.keyMap;
        def.colorKeyTimes = Arrays.copyOf(colorData.keyMap.times, colorData.keyMap.times.length);
        def.colorKeyColors = Arrays.copyOf(colorData.keyMap.values, colorData.keyMap.values.length);
    }

    private static void applyMaterialHints(List<NifRecord> records, NiParticleNode node, Definition def) {
        boolean ownTexturing = false;
        boolean ownAlpha = false;
        for (int propIdx : node.properties) {
            if (propIdx < 0 || propIdx >= records.size()) {
                continue;
            }
            NifRecord prop = records.get(propIdx);
            if (prop instanceof NiTexturingProperty texturing) {
                ownTexturing = true;
                applyTexturingHint(records, texturing, def);
            } else if (prop instanceof NiAlphaProperty alpha) {
                ownAlpha = true;
                applyAlphaHint(alpha, def);
            }
        }
        if (ownTexturing && ownAlpha) {
            // Both channels own-resolved: identical to the
            // pre-inheritance loop above, and to geometry
            // flattening where a nearer property displaces the
            // inherited binding (NifSceneBuilder.flattenOnto
            // last-wins along the path; upstream clearBoundTextures,
            // nifloader.cpp:2072-2073 @ f4bec41 for texturing).
            return;
        }
        // Each unresolved channel falls back independently to the
        // nearest ancestor carrying that property kind: texturing
        // via ancestor StateSet inheritance (applyNodeProperties
        // nifloader.cpp:788, then :790-791 @ f4bec41) and alpha via
        // drawable-property collection, which recurses to the
        // parent first so nearer properties apply last and win
        // (collectDrawableProperties :123-144, NiAlphaProperty
        // case :137; applied for particles at :1438-1440
        // @ f4bec41). Upstream keeps the channels separate
        // (NiAlphaProperty is handled as a drawable property,
        // :495, never in applyNodeProperties), so own texturing
        // must not suppress ancestor alpha and vice versa.
        // Fail-open: a channel with no ancestor property keeps
        // today's hints (default alphaBlend true).
        boolean needTexturing = !ownTexturing;
        boolean needAlpha = !ownAlpha;
        for (NiAvObject ancestor : NifSceneBuilder.ancestorChain(records, node)) {
            if (needTexturing) {
                boolean inherited = false;
                for (int propIdx : ancestor.properties) {
                    if (propIdx < 0 || propIdx >= records.size()) {
                        continue;
                    }
                    if (records.get(propIdx) instanceof NiTexturingProperty texturing) {
                        applyTexturingHint(records, texturing, def);
                        inherited = true;
                    }
                }
                if (inherited) {
                    needTexturing = false;
                }
            }
            if (needAlpha) {
                boolean inherited = false;
                for (int propIdx : ancestor.properties) {
                    if (propIdx < 0 || propIdx >= records.size()) {
                        continue;
                    }
                    if (records.get(propIdx) instanceof NiAlphaProperty alpha) {
                        applyAlphaHint(alpha, def);
                        inherited = true;
                    }
                }
                if (inherited) {
                    needAlpha = false;
                }
            }
            if (!needTexturing && !needAlpha) {
                return;
            }
        }
    }

    /**
     * Alpha-blend retention from one NiAlphaProperty: the only
     * alpha field {@link Definition} carries (consumers derive
     * blendDst from it in NifParticlePlayer/ParticleBursts;
     * alpha-test and blend-factor fields stay on the retained
     * record, as they were for own-property binds). Applied in
     * property order, so a later alpha property on the same node
     * wins, exactly as upstream applyDrawableProperties
     * overwrites per property (nifloader.cpp:2753-2760
     * @ f4bec41).
     */
    private static void applyAlphaHint(NiAlphaProperty alpha, Definition def) {
        def.alphaBlend = alpha.blending();
    }

    /**
     * Slot-texture and flip retention from one texturing property:
     * slot 0 of a non-empty texture list hints the diffuse
     * (external path and/or decoded embedded image), and the flip
     * half retains regardless (flip-only texturing, upstream
     * base-slot condition nifloader.cpp:2080 @ f4bec41). Extraction
     * of the former inline own-node branches, applied in the same
     * order, so own-property binds stay byte-identical. Fail-open
     * per source: dangling/wrong-typed links and undecodable
     * embedded data leave prior hints untouched.
     */
    private static void applyTexturingHint(List<NifRecord> records, NiTexturingProperty texturing, Definition def) {
        if (!texturing.textures.isEmpty()) {
            int src = texturing.textures.get(0).source;
            if (src >= 0 && src < records.size()
                    && records.get(src) instanceof NiSourceTexture texture) {
                if (texture.external) {
                    def.texturePath = texture.file == null ? "" : texture.file;
                }
                // Embedded pixel data (upstream handleSourceTexture
                // internal branch, nifloader.cpp:574-575 @ f4bec41):
                // the parser only sets pixelData for internal
                // sources, so parsed files never carry both branches
                // (NifFile NiSourceTexture read); hand-built records
                // with both keep both, and the resolution sites
                // prefer external (NifSceneBuilder.resolveSource
                // order, batch BD). Fail-open: an invalid table
                // decodes to null and leaves prior hints untouched.
                if (texture.pixelData >= 0) {
                    PixelDataImage.Image decoded = decodeEmbedded(records, texture);
                    if (decoded != null) {
                        def.embeddedTexture = decoded;
                        def.embeddedPixelData = texture.pixelData;
                        def.embeddedTextureKey = embeddedKey(records, texture);
                    }
                }
            }
        }
        applyFlipHint(records, texturing, def);
    }

    /**
     * Retains the texturing property's NiFlipController (the
     * {@link NifSceneBuilder#attachFlipTextures} seam,
     * nifloader.cpp:1119-1169 @ f4bec41) onto the definition:
     * controller by reference, source textures in order with
     * external paths and decoded embedded images (external-first
     * resolution at the mesh sites, as for the slot texture).
     * Fail-open: no qualifying controller (inactive, fewer than
     * two source records, dangling chain) leaves any prior flip
     * hints untouched, exactly as the slot hints above; an invalid
     * embedded source still counts (its entry resolves to the
     * white fallback at synthesis, as in
     * NifSceneBuilder.resolveSourceTexture).
     */
    private static void applyFlipHint(List<NifRecord> records, NiTexturingProperty texturing, Definition def) {
        // flipControllerFor reads through a NifFile; bind carries the
        // same record list without the file shell (one shallow copy).
        NifFile shim = new NifFile();
        shim.records.addAll(records);
        NifFile.FlipControllerStub flip = NifSceneBuilder.flipControllerFor(shim, texturing);
        if (flip == null) {
            return;
        }
        List<FlipSource> sources = new ArrayList<>();
        for (int idx : flip.sources) {
            if (idx < 0 || idx >= records.size()
                    || !(records.get(idx) instanceof NiSourceTexture texture)) {
                continue;
            }
            FlipSource src = new FlipSource();
            if (texture.external) {
                src.path = texture.file == null ? "" : texture.file;
            }
            if (texture.pixelData >= 0) {
                PixelDataImage.Image decoded = decodeEmbedded(records, texture);
                if (decoded != null) {
                    src.embedded = decoded;
                    src.embeddedPixelData = texture.pixelData;
                    src.embeddedKey = embeddedKey(records, texture);
                }
            }
            sources.add(src);
        }
        if (sources.size() < 2) {
            return;
        }
        def.flip = flip;
        // No NiFloatInterpolator record type exists locally and the
        // link is absent at VER_MW, so the delta==0 branch always
        // sees upstream's empty interpolator (default 0) today
        // (NifSceneBuilder.attachFlipTextures, same note).
        def.flipInterp = null;
        def.flipSources.clear();
        def.flipSources.addAll(sources);
    }

    /**
     * Decodes the embedded NiPixelData behind a source texture through
     * {@link PixelDataImage} (same pixel/palette record lookup as
     * NifSceneBuilder.embeddedTexture, batch BD); null when the link
     * is dangling, the records are wrong-typed, or the table is
     * invalid (fail-open).
     */
    public static PixelDataImage.Image decodeEmbedded(List<NifRecord> records, NiSourceTexture texture) {
        if (records == null || texture == null || texture.pixelData < 0
                || texture.pixelData >= records.size()) {
            return null;
        }
        if (!(records.get(texture.pixelData) instanceof NifFile.PixelData pixel)) {
            return null;
        }
        NifFile.PaletteData palette = pixel.palette >= 0 && pixel.palette < records.size()
            && records.get(pixel.palette) instanceof NifFile.PaletteData p ? p : null;
        return PixelDataImage.decode(pixel, palette);
    }

    private static String embeddedKey(List<NifRecord> records, NiSourceTexture texture) {
        Object pixel = texture.pixelData >= 0 && texture.pixelData < records.size()
            ? records.get(texture.pixelData) : texture;
        return "nif-embedded:" + System.identityHashCode(pixel) + ":" + texture.pixelData;
    }

    /**
     * GpuCache key for a definition's embedded upload: the bind-time
     * key when present, else one derived from the hand-supplied
     * decoded image. "" when the definition carries no embedded
     * texture. Derived keys are per-image-object, so a hand-supplied
     * definition reuses one upload while the same object serves it.
     */
    public static String embeddedCacheKey(Definition def) {
        if (def == null || def.embeddedTexture == null) {
            return "";
        }
        if (def.embeddedTextureKey != null && !def.embeddedTextureKey.isEmpty()) {
            return def.embeddedTextureKey;
        }
        return "nif-embedded:particle:" + def.embeddedPixelData
            + ":" + System.identityHashCode(def.embeddedTexture);
    }

    /**
     * Uploads the definition's embedded texture through
     * {@link GpuCache#textureImage} (batch BD cache entry; same
     * DdsImage wrapping as NifSceneBuilder.embeddedTexture); 0 when
     * the definition carries no embedded texture or the upload fails
     * (fail-open: callers keep their prior external/white result).
     * GL half: only call from a GL context (the mesh-building sites);
     * with no embedded texture it returns 0 without touching GL, so
     * absent/invalid embedded data stays byte-identical to before.
     * Resolution order at the sites: external texture first, then
     * this embedded upload, then the prior white/procedural fallback
     * (NifSceneBuilder.resolveSource order, batch BD; upstream
     * handleSourceTexture checks the external branch first,
     * nifloader.cpp:567-575 @ f4bec41).
     */
    public static int embeddedTextureId(Definition def) {
        if (def == null || def.embeddedTexture == null) {
            return 0;
        }
        return uploadEmbedded(def.embeddedTexture, embeddedCacheKey(def));
    }

    /** Uploads one decoded embedded image under {@code key}; 0 on failure (fail-open). GL half, as above. */
    private static int uploadEmbedded(PixelDataImage.Image decoded, String key) {
        List<ByteBuffer> levels = new ArrayList<>(decoded.levels.size());
        for (byte[] level : decoded.levels) {
            ByteBuffer buf = ByteBuffer.allocateDirect(level.length);
            buf.put(level);
            buf.flip();
            levels.add(buf);
        }
        DdsImage image = new DdsImage(decoded.width, decoded.height, decoded.levels.size(),
            decoded.compressed, decoded.format, decoded.bpp, 0, 0, 0, 0, levels);
        return GpuCache.textureImage(key, image);
    }

    /**
     * Resolves one retained flip source (GL half: only call from a
     * GL context, the mesh-building sites): external path first,
     * then the embedded upload, as at the slot-texture sites
     * (NifSceneBuilder.resolveSource order). 0 when neither
     * resolves; with no path and no embedded image it returns 0
     * without touching GL.
     */
    public static int flipSourceTextureId(FlipSource src) {
        if (src == null) {
            return 0;
        }
        if (!src.path.isEmpty()) {
            int tex = GpuCache.texture(src.path);
            if (tex != 0) {
                return tex;
            }
        }
        if (src.embedded != null) {
            String key = src.embeddedKey != null && !src.embeddedKey.isEmpty()
                ? src.embeddedKey
                : "nif-embedded:particle-flip:" + src.embeddedPixelData
                    + ":" + System.identityHashCode(src.embedded);
            return uploadEmbedded(src.embedded, key);
        }
        return 0;
    }

    /**
     * Resolved flip texture ids in source order for
     * {@link MeshGpu#flipTex}, or null when the definition carries
     * no qualifying flip (null flip, or fewer than two sources —
     * the attachFlipTextures gate, nifloader.cpp:1152-1161 @
     * f4bec41). Unresolved entries fall back to the white texture
     * (never 0: the renderer repoints baseTex to a non-negative
     * swap result), matching resolveSourceTexture's white tail.
     * GL half, as {@link #flipSourceTextureId}.
     */
    public static int[] flipTextureIds(Definition def) {
        if (def == null || def.flip == null || def.flipSources.size() < 2) {
            return null;
        }
        int[] ids = new int[def.flipSources.size()];
        int white = 0;
        boolean whiteResolved = false;
        for (int i = 0; i < ids.length; i++) {
            int tex = flipSourceTextureId(def.flipSources.get(i));
            if (tex == 0) {
                if (!whiteResolved) {
                    white = GpuCache.whiteId();
                    whiteResolved = true;
                }
                tex = white;
            }
            ids[i] = tex;
        }
        return ids;
    }

    /**
     * Attaches a definition's retained flip data to a synthesized
     * particle mesh, by reference exactly as
     * {@code MeshGpu.dynamicCopy} shares flip fields: the renderer
     * ({@code ForwardRenderer.tickFlipTexture}) then swaps the
     * diffuse texture per frame via {@link FlipTextureRules}.
     * No-op (mesh byte-identical to before) when the definition
     * carries no qualifying flip. GL half via
     * {@link #flipTextureIds}; call only from the mesh-building
     * sites, once per mesh.
     */
    public static void attachFlip(MeshGpu mesh, Definition def) {
        if (mesh == null || def == null || def.flip == null) {
            return;
        }
        int[] ids = flipTextureIds(def);
        if (ids == null) {
            return;
        }
        mesh.flip = def.flip;
        mesh.flipInterp = def.flipInterp;
        mesh.flipTex = ids;
    }

    /**
     * Cache discriminator for flip-carrying synthesized meshes:
     * "" when the definition carries no flip (cache keys stay as
     * before), else the controller identity plus each source's
     * path/embedded key, so differently-flipping definitions
     * never share one cached mesh. Identity is stable while a
     * mesh caches the controller by reference.
     */
    public static String flipCacheKey(Definition def) {
        if (def == null || def.flip == null || def.flipSources.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(System.identityHashCode(def.flip));
        for (FlipSource src : def.flipSources) {
            sb.append('\n').append(src.path).append('\n');
            if (src.embeddedKey != null && !src.embeddedKey.isEmpty()) {
                sb.append(src.embeddedKey);
            } else {
                sb.append(System.identityHashCode(src.embedded));
            }
        }
        return sb.toString();
    }

    // ---- Pure shooter / affector math (pin-quoted) ----

    /** std::numeric_limits&lt;float&gt;::epsilon() (particle.cpp:215-216 @ f4bec41). */
    public static final float LIFE_EPSILON = 1.1920929E-7f;
    /** osgParticle gravity magic (particle.cpp:316 @ f4bec41). */
    public static final float GRAVITY_MAGIC = 1.6f;

    // OpenMW components/nifosg/particle.cpp:211 @ f4bec41
    public static float shooterSpeed(float min, float max, float roll) {
        return min + (max - min) * roll;
    }

    /**
     * ParticleShooter cone (particle.cpp:205-209 @ f4bec41):
     * dir = Quat(vdir, Y) * Quat(hdir, Z) * (0,0,1), angles centred
     * on the base angles with (2*roll-1) spread. Composed here as
     * two plain rotations on the base vector, in pin order.
     */
    public static void coneDirection(float hAngle, float vAngle, float hSpread,
                                     float vSpread, float rollH, float rollV,
                                     float[] out) {
        float hdir = hAngle + hSpread * (2f * rollH - 1f);
        float vdir = vAngle + vSpread * (2f * rollV - 1f);
        // Rotate (0,0,1) about Z by hdir, then about Y by vdir.
        float cosH = (float) Math.cos(hdir);
        float sinH = (float) Math.sin(hdir);
        float x = 0f;
        float y = 0f;
        float z = 1f;
        float xr = x * cosH - y * sinH;
        float yr = x * sinH + y * cosH;
        x = xr;
        y = yr;
        float cosV = (float) Math.cos(vdir);
        float sinV = (float) Math.sin(vdir);
        out[0] = x * cosV + z * sinV;
        out[1] = y;
        out[2] = -x * sinV + z * cosV;
    }

    // OpenMW components/nifosg/particle.cpp:215-216 @ f4bec41:
    // variation is ADDED (not ±half), floored at float epsilon.
    public static float burstLifetime(float lifeBase, float lifeVar, float roll) {
        return Math.max(LIFE_EPSILON, lifeBase + lifeVar * roll);
    }

    // OpenMW components/nifosg/particle.cpp:246-254 @ f4bec41
    public static float growFadeSize(float base, float age, float life,
                                     float growTime, float fadeTime) {
        float size = base;
        if (age < growTime && growTime != 0f) {
            size *= age / growTime;
        }
        if (life - age < fadeTime && fadeTime != 0f) {
            size *= (life - age) / fadeTime;
        }
        return size;
    }

    /** Uniform offset inside the box placer volume (nifloader.cpp:1331-1333 @ f4bec41). */
    public static void boxOffset(Definition def, Random rng, float[] out) {
        out[0] = (rng.nextFloat() * 2f - 1f) * def.halfExtents[0];
        out[1] = (rng.nextFloat() * 2f - 1f) * def.halfExtents[1];
        out[2] = (rng.nextFloat() * 2f - 1f) * def.halfExtents[2];
    }

    /**
     * Gravity velocity delta for one particle (particle.cpp:314-347
     * @ f4bec41): wind blows along the normalised direction, point
     * pulls toward the position; optional exponential decay by
     * distance to the gravity plane (wind) or point. Positions and
     * direction must already be in the integrator's space (the
     * player transforms the local spec once at spawn, as upstream
     * caches world pos/dir in beginOperate, particle.cpp:307-311
     * @ f4bec41).
     */
    public static void gravityDeltaVel(float force, int type, float decay,
                                       float gx, float gy, float gz,
                                       float dx, float dy, float dz,
                                       float px, float py, float pz,
                                       float dt, float[] out) {
        float factor = 1f;
        float ux = dx;
        float uy = dy;
        float uz = dz;
        if (type == NiGravity.FORCE_POINT) {
            ux = gx - px;
            uy = gy - py;
            uz = gz - pz;
            float len = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (len <= 1e-9f) {
                out[0] = out[1] = out[2] = 0f;
                return;
            }
            if (decay != 0f) {
                factor = (float) Math.exp(-decay * len);
            }
            ux /= len;
            uy /= len;
            uz /= len;
        } else {
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len <= 1e-9f) {
                out[0] = out[1] = out[2] = 0f;
                return;
            }
            ux /= len;
            uy /= len;
            uz /= len;
            if (decay != 0f) {
                float dist = Math.abs((px - gx) * ux + (py - gy) * uy + (pz - gz) * uz);
                factor = (float) Math.exp(-decay * dist);
            }
        }
        float scale = force * dt * factor * GRAVITY_MAGIC;
        out[0] = ux * scale;
        out[1] = uy * scale;
        out[2] = uz * scale;
    }

    /**
     * Bomb decay factor by distance (particle.cpp:393-406 @ f4bec41;
     * DecayType particle.hpp:43-48 @ f4bec41): None = 1, Linear =
     * 1 - distance/range, Exponential = exp(-distance/range).
     * Callers treat a non-positive decay as no force (the upstream
     * early-out at particle.cpp:405-406).
     */
    public static float bombDecay(int decayType, float distance, float range) {
        switch (decayType) {
            case NiParticleBomb.DECAY_LINEAR:
                return 1f - distance / range;
            case NiParticleBomb.DECAY_EXPONENTIAL:
                return (float) Math.exp(-distance / range);
            default:
                return 1f;
        }
    }

    /**
     * Bomb velocity delta for one particle (ParticleBomb::operate,
     * particle.cpp:384-425 @ f4bec41): explosion direction by
     * symmetry (Spherical = away from the bomb position,
     * Cylindrical = perpendicular to the cached axis, Planar =
     * along the cached axis, flipped to the particle's side),
     * scaled by strength * decay * dt. Unlike gravity there is no
     * 1.6 magic (particle.cpp:424). The bomb direction is the
     * cached world direction (beginOperate normalises it,
     * particle.cpp:377-381 @ f4bec41); positions must already be in
     * the integrator's space. The caller gates on the bomb window
     * [startTime, startTime+duration) (nifloader.cpp:1198-1200).
     */
    public static void bombDeltaVel(int decayType, int symmetryType, float range,
                                    float strength,
                                    float bx, float by, float bz,
                                    float dx, float dy, float dz,
                                    float px, float py, float pz,
                                    float dt, float[] out) {
        float dirX = px - bx;
        float dirY = py - by;
        float dirZ = pz - bz;
        float distance = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (distance > 0f) {
            dirX /= distance;
            dirY /= distance;
            dirZ /= distance;
        }
        float decay = bombDecay(decayType, distance, range);
        if (decay <= 0f) {
            out[0] = out[1] = out[2] = 0f;
            return;
        }
        float ex = 0f;
        float ey = 0f;
        float ez = 0f;
        switch (symmetryType) {
            case NiParticleBomb.SYMMETRY_SPHERICAL:
                ex = dirX;
                ey = dirY;
                ez = dirZ;
                break;
            case NiParticleBomb.SYMMETRY_CYLINDRICAL: {
                float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 0f) {
                    dx /= len;
                    dy /= len;
                    dz /= len;
                }
                float dot = dx * dirX + dy * dirY + dz * dirZ;
                ex = dirX - dx * dot;
                ey = dirY - dy * dot;
                ez = dirZ - dz * dot;
                float elen = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (elen > 0f) {
                    ex /= elen;
                    ey /= elen;
                    ez /= elen;
                } else {
                    ex = ey = ez = 0f;
                }
                break;
            }
            case NiParticleBomb.SYMMETRY_PLANAR: {
                float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 0f) {
                    dx /= len;
                    dy /= len;
                    dz /= len;
                }
                float sign = (dx * dirX + dy * dirY + dz * dirZ) < 0f ? -1f : 1f;
                ex = dx * sign;
                ey = dy * sign;
                ez = dz * sign;
                break;
            }
            default:
                break;
        }
        float scale = strength * decay * dt;
        out[0] = ex * scale;
        out[1] = ey * scale;
        out[2] = ez * scale;
    }

    /**
     * Velocity reflected about a surface normal and scaled by
     * the collider bounce factor (particle.cpp:668-669 planar,
     * :733-734 spherical @ f4bec41): out = (v - 2(v.n)n) *
     * bounce with n normalised here. Fail-open: a degenerate
     * or non-finite normal or bounce copies the velocity
     * through unchanged (upstream would propagate the garbage;
     * retained records from corrupt files must not poison the
     * integrator).
     */
    public static void reflectVelocity(float vx, float vy, float vz,
                                       float nx, float ny, float nz,
                                       float bounceFactor, float[] out) {
        out[0] = vx;
        out[1] = vy;
        out[2] = vz;
        if (!Float.isFinite(bounceFactor)) {
            return;
        }
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(len > 1e-9f) || !Float.isFinite(len)) {
            return;
        }
        float ux = nx / len;
        float uy = ny / len;
        float uz = nz / len;
        float dot = vx * ux + vy * uy + vz * uz;
        out[0] = (vx - 2f * dot * ux) * bounceFactor;
        out[1] = (vy - 2f * dot * uy) * bounceFactor;
        out[2] = (vz - 2f * dot * uz) * bounceFactor;
    }

    private static boolean finite(float... values) {
        for (float value : values) {
            if (!Float.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Planar collider response for one integrator step
     * (PlanarCollider::operate, particle.cpp:646-671 @ f4bec41,
     * adapted to post-integration correction): the particle
     * moved from (prevX,prevY,prevZ) to pos[3] under vel[3];
     * when that step crosses the plane (through centre
     * (cx,cy,cz) with normal n, bounded by the x/y axes at
     * half extents, exactly the upstream bounds test) moving
     * against the normal, pos is pushed back to the crossing
     * point on the plane and vel is reflected * bounceFactor.
     * Upstream tests the pre-integration position against the
     * (negated-normal) plane and only rewrites velocity; the
     * crossing interpolation here is the same hit, found after
     * the move. Returns true when a bounce fired. Fail-open:
     * degenerate/non-finite geometry or state, a particle
     * already behind the plane, moving away, or missing the
     * rectangle leaves pos/vel untouched. All vectors must
     * already be in the integrator's space (the player maps
     * the local spec once at spawn, as upstream caches world
     * geometry in beginOperate, particle.cpp:631-644).
     */
    public static boolean applyPlanarCollider(float bounceFactor,
        float nx, float ny, float nz,
        float cx, float cy, float cz,
        float xx, float xy, float xz,
        float yx, float yy, float yz,
        float extentX, float extentY,
        float prevX, float prevY, float prevZ,
        float[] pos, float[] vel) {
        if (pos == null || vel == null || pos.length < 3 || vel.length < 3
                || extentX < 0f || extentY < 0f
                || !finite(bounceFactor, nx, ny, nz, cx, cy, cz,
                    xx, xy, xz, yx, yy, yz, extentX, extentY,
                    prevX, prevY, prevZ,
                    pos[0], pos[1], pos[2], vel[0], vel[1], vel[2])) {
            return false;
        }
        float nLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        float xLen = (float) Math.sqrt(xx * xx + xy * xy + xz * xz);
        float yLen = (float) Math.sqrt(yx * yx + yy * yy + yz * yz);
        if (!(nLen > 1e-9f) || !(xLen > 1e-9f) || !(yLen > 1e-9f)) {
            return false;
        }
        float ux = nx / nLen;
        float uy = ny / nLen;
        float uz = nz / nLen;
        if (vel[0] * ux + vel[1] * uy + vel[2] * uz >= 0f) {
            return false;
        }
        float sPrev = (prevX - cx) * ux + (prevY - cy) * uy + (prevZ - cz) * uz;
        float sNew = (pos[0] - cx) * ux + (pos[1] - cy) * uy + (pos[2] - cz) * uz;
        if (sPrev < 0f || sNew >= 0f) {
            return false;
        }
        float t = sPrev / (sPrev - sNew);
        float crossX = prevX + (pos[0] - prevX) * t;
        float crossY = prevY + (pos[1] - prevY) * t;
        float crossZ = prevZ + (pos[2] - prevZ) * t;
        float relX = crossX - cx;
        float relY = crossY - cy;
        float relZ = crossZ - cz;
        float ax = relX * (xx / xLen) + relY * (xy / xLen) + relZ * (xz / xLen);
        float ay = relX * (yx / yLen) + relY * (yy / yLen) + relZ * (yz / yLen);
        if (Math.abs(ax) > extentX * 0.5f || Math.abs(ay) > extentY * 0.5f) {
            return false;
        }
        float vx = vel[0];
        float vy = vel[1];
        float vz = vel[2];
        reflectVelocity(vx, vy, vz, ux, uy, uz, bounceFactor, vel);
        pos[0] = crossX;
        pos[1] = crossY;
        pos[2] = crossZ;
        return true;
    }

    /**
     * Spherical collider response for one integrator step
     * (SphericalCollider::operate, particle.cpp:699-739 @
     * f4bec41, adapted like {@link #applyPlanarCollider}): the
     * swept quadratic finds the entry contact along the
     * step's motion; on a hit within dt the position is
     * pushed to the contact point and the velocity reflected
     * about the contact normal * bounceFactor. A particle
     * starting the step inside the sphere is pushed out to
     * the surface (and reflected when still moving inward;
     * upstream reflects about the exit point unconditionally,
     * which would flip an outward-moving particle back in).
     * Returns true when a bounce/push-out fired. Fail-open on
     * degenerate/non-finite geometry or state (radius and dt
     * must be positive), leaving pos/vel untouched. Centre
     * must already be in the integrator's space (beginOperate,
     * particle.cpp:692-697 @ f4bec41).
     */
    public static boolean applySphericalCollider(float bounceFactor,
        float cx, float cy, float cz, float radius,
        float prevX, float prevY, float prevZ, float dt,
        float[] pos, float[] vel) {
        if (pos == null || vel == null || pos.length < 3 || vel.length < 3
                || !(radius > 0f) || !(dt > 0f)
                || !finite(bounceFactor, cx, cy, cz, radius,
                    prevX, prevY, prevZ, dt,
                    pos[0], pos[1], pos[2], vel[0], vel[1], vel[2])) {
            return false;
        }
        float relX = prevX - cx;
        float relY = prevY - cy;
        float relZ = prevZ - cz;
        float dist2 = relX * relX + relY * relY + relZ * relZ;
        float radius2 = radius * radius;
        if (dist2 <= radius2) {
            if (!(dist2 > 1e-18f)) {
                return false;
            }
            float len = (float) Math.sqrt(dist2);
            float ux = relX / len;
            float uy = relY / len;
            float uz = relZ / len;
            pos[0] = cx + ux * radius;
            pos[1] = cy + uy * radius;
            pos[2] = cz + uz * radius;
            if (vel[0] * ux + vel[1] * uy + vel[2] * uz < 0f) {
                reflectVelocity(vel[0], vel[1], vel[2], ux, uy, uz,
                    bounceFactor, vel);
            }
            return true;
        }
        float a = vel[0] * vel[0] + vel[1] * vel[1] + vel[2] * vel[2];
        if (!(a > 0f)) {
            return false;
        }
        float b = 2f * (relX * vel[0] + relY * vel[1] + relZ * vel[2]);
        if (b >= 0f) {
            return false;
        }
        float c = dist2 - radius2;
        float disc = b * b - 4f * a * c;
        if (disc < 0f) {
            return false;
        }
        float k = (-b - (float) Math.sqrt(disc)) / (2f * a);
        if (k < 0f || k > dt) {
            return false;
        }
        float contactX = prevX + vel[0] * k;
        float contactY = prevY + vel[1] * k;
        float contactZ = prevZ + vel[2] * k;
        float vx = vel[0];
        float vy = vel[1];
        float vz = vel[2];
        reflectVelocity(vx, vy, vz,
            contactX - cx, contactY - cy, contactZ - cz,
            bounceFactor, vel);
        pos[0] = contactX;
        pos[1] = contactY;
        pos[2] = contactZ;
        return true;
    }

    /**
     * Colour at an age fraction (ParticleColorAffector,
     * particle.cpp:269-279 @ f4bec41): the NiColorData curve at
     * time = age/life, honouring its interpolation type
     * (CONSTANT nearest key, QUADRATIC/TCB cubic Hermite over the
     * retained tangents, otherwise linear;
     * controller.hpp:96-160 @ f4bec41). Upstream splits the
     * interpolated alpha into the particle alpha range and forces
     * colour alpha to 1 (particle.cpp:274-278); here out[3] carries
     * that alpha (the player writes it as vertex alpha) and no
     * size fade interacts (GrowFade is size-only,
     * particle.cpp:246-254). Hand-supplied flat key arrays without
     * a resolved map play LINEAR. Without a playable curve (or a
     * non-positive life) this is the constant initial colour.
     */
    public static void colorAt(Definition def, float age, float life, float[] out) {
        if (life <= 0f) {
            System.arraycopy(def.initialColor, 0, out, 0, 4);
            return;
        }
        float t = age / life;
        NifKeyMap keys = def.colorKeys;
        if (keys != null && !keys.empty()) {
            keys.interpVec4(t, out);
            return;
        }
        float[] times = def.colorKeyTimes;
        float[] colors = def.colorKeyColors;
        if (times == null || colors == null || times.length == 0) {
            System.arraycopy(def.initialColor, 0, out, 0, 4);
            return;
        }
        int last = times.length - 1;
        if (t <= times[0]) {
            System.arraycopy(colors, 0, out, 0, 4);
            return;
        }
        if (t >= times[last]) {
            System.arraycopy(colors, last * 4, out, 0, 4);
            return;
        }
        int i = 0;
        while (i < last && times[i + 1] < t) {
            i++;
        }
        float span = times[i + 1] - times[i];
        float f = span > 0f ? (t - times[i]) / span : 0f;
        for (int c = 0; c < 4; c++) {
            out[c] = colors[i * 4 + c] + (colors[(i + 1) * 4 + c] - colors[i * 4 + c]) * f;
        }
    }
}
