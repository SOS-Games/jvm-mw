/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.nif;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads a Morrowind .nif into records (nodes, triangles, materials, skins).
 * Does not draw — NifSceneBuilder turns this into a scene.
 *
 * The root node (record 0, not the bone named bip01) is identity.
 */
public final class NifFile {
    public final List<NifRecord> records = new ArrayList<>();
    public final List<Integer> roots = new ArrayList<>();
    public int version;

    public static NifFile parse(byte[] data, String filename) {
        NifStream nif = new NifStream(data);
        String head = nif.getVersionString();
        if (!head.startsWith("NetImmerse File Format") && !head.startsWith("Gamebryo File Format")) {
            throw new IllegalArgumentException("Invalid NIF header: " + head + " in " + filename);
        }
        nif.version = nif.getI32();
        if (nif.version != NifStream.VER_MW && nif.version != NifStream.VER_4_0_0_0) {
            throw new IllegalArgumentException("Unsupported NIF version 0x" + Integer.toHexString(nif.version)
                + " in " + filename);
        }
        int recordsCount = nif.getI32();
        NifFile file = new NifFile();
        file.version = nif.version;
        for (int i = 0; i < recordsCount; i++) {
            String rec = nif.getSizedString();
            if (rec.isEmpty()) {
                throw new IllegalArgumentException("Blank record type at " + i + " in " + filename);
            }
            NifRecord r = create(rec);
            r.recordName = rec;
            r.recordIndex = i;
            try {
                readRecord(nif, r);
            } catch (RuntimeException e) {
                throw new IllegalStateException("NIF record " + i + " " + rec + " in " + filename, e);
            }
            file.records.add(r);
        }
        int rootsCount = nif.getI32();
        for (int i = 0; i < rootsCount; i++) {
            file.roots.add(nif.getI32());
        }
        return file;
    }

    public NifRecord get(int index) {
        if (index < 0 || index >= records.size()) {
            return null;
        }
        return records.get(index);
    }

    private static NifRecord create(String rec) {
        return switch (rec) {
            case "NiNode", "AvoidNode", "NiBSAnimationNode", "NiBSParticleNode", "NiCollisionSwitch",
                 "NiBillboardNode", "NiSortAdjustNode" -> new NiNode();
            case "NiAmbientLight", "NiDirectionalLight" -> new NiLight();
            case "NiPointLight" -> new NiPointLight();
            case "NiSpotLight" -> new NiSpotLight();
            case "NiSwitchNode" -> new NiSwitchNode();
            case "NiLODNode" -> new NiLODNode();
            case "NiFltAnimationNode" -> new NiFltAnimationNode();
            case "RootCollisionNode" -> {
                NiNode n = new NiNode();
                n.rootCollision = true;
                n.skipMeshes = true;
                yield n;
            }
            case "NiTriShape" -> new NiTriBasedGeom();
            // NiLines upstream: NiTriBasedGeom with no own read
            // (node.hpp:189-192 @ f4bec41); same AV+data+skin body.
            case "NiLines" -> {
                NiTriBasedGeom g = new NiTriBasedGeom();
                g.lines = true;
                yield g;
            }
            case "NiTriStrips" -> {
                NiTriBasedGeom g = new NiTriBasedGeom();
                g.strips = true;
                yield g;
            }
            case "NiTriShapeData" -> new NiTriShapeData();
            case "NiTriStripsData" -> {
                NiTriShapeData d = new NiTriShapeData();
                d.strips = true;
                yield d;
            }
            case "NiTexturingProperty" -> new NiTexturingProperty();
            case "NiSourceTexture" -> new NiSourceTexture();
            case "NiMaterialProperty" -> new NiMaterialProperty();
            case "NiAlphaProperty" -> new NiAlphaProperty();
            case "NiVertexColorProperty" -> new NiVertexColorProperty();
            case "NiZBufferProperty" -> new NiZBufferProperty();
            case "NiSpecularProperty" -> new NiSpecularProperty();
            case "NiStencilProperty" -> new NiStencilProperty();
            case "NiSkinInstance" -> new NiSkinInstance();
            case "NiSkinData" -> new NiSkinData();
            case "NiSequenceStreamHelper" -> new NiSequenceStreamHelper();
            case "NiTextKeyExtraData" -> new NiTextKeyExtraData();
            case "NiStringExtraData" -> new NiStringExtraData();
            case "NiKeyframeController" -> new NiKeyframeController();
            case "NiKeyframeData" -> new NiKeyframeData();
            case "NiWireframeProperty", "NiDitherProperty", "NiFogProperty", "NiShadeProperty" -> new PropertyStub(rec);
            case "NiExtraData", "NiVertWeightsExtraData",
                 "NiBinaryExtraData", "NiIntegerExtraData", "NiBooleanExtraData", "NiFloatExtraData",
                 "NiStringsExtraData" -> new ExtraStub(rec);
            case "NiVisController", "NiUVController", "NiAlphaController",
                 "NiMaterialColorController", "NiPathController",
                 "NiLookAtController", "NiLightColorController", "NiRollController" -> new ControllerStub(rec);
            // 4.0.0.2 registrations upstream (niffile.cpp:98,111,115,
            // 201-202,288-289,292 @ f4bec41) missing locally; readers below.
            case "NiCamera" -> new NiCamera();
            case "NiFlipController" -> new FlipControllerStub(rec);
            case "NiPalette" -> new PaletteData(rec);
            case "NiPixelData" -> new PixelData(rec);
            case "NiLinesData" -> new LinesData(rec);
            case "NiSkinPartition" -> new SkinPartitionData(rec);
            // Aliases upstream (controller.hpp:162 @ f4bec41; factory at
            // niffile.cpp:110 and :415 @ f4bec41): one retained class.
            case "NiParticleSystemController", "NiBSPArrayController" ->
                new NiParticleSystemController();
            case "NiGeomMorpherController" -> new MorpherControllerStub(rec);
            case "NiVisData", "NiUVData", "NiFloatData", "NiPosData" ->
                new ControllerDataStub(rec);
            case "NiColorData" -> new NiColorData();
            case "NiMorphData" -> new MorphData(rec);
            case "NiRotatingParticles", "NiParticles", "NiAutoNormalParticles" -> {
                NiParticleNode node = new NiParticleNode();
                node.skipMeshes = true;
                yield node;
            }
            case "NiRotatingParticlesData" -> new NiRotatingParticlesData();
            case "NiParticlesData", "NiAutoNormalParticlesData" -> new NiParticlesData();
            case "NiGravity" -> new NiGravity();
            case "NiParticleBomb" -> new NiParticleBomb();
            case "NiParticleColorModifier" -> new NiParticleColorModifier();
            case "NiParticleGrowFade" -> new NiParticleGrowFade();
            case "NiParticleRotation" -> new NiParticleRotation();
            case "NiPlanarCollider" -> new NiPlanarCollider();
            case "NiSphericalCollider" -> new NiSphericalCollider();
            // Gamebryo/Bethesda emitters (niffile.cpp:362-369 @ f4bec41);
            // BSPSysArrayEmitter constructs the plain volume emitter.
            case "NiPSysBoxEmitter" -> new NiPSysBoxEmitter();
            case "NiPSysCylinderEmitter" -> new NiPSysCylinderEmitter();
            case "NiPSysMeshEmitter" -> new NiPSysMeshEmitter();
            case "NiPSysSphereEmitter" -> new NiPSysSphereEmitter();
            case "BSPSysArrayEmitter" -> new NiPSysVolumeEmitter();
            case "NiAlphaAccumulator", "NiClusterAccumulator" -> new AccumulatorStub();
            case "NiTextureEffect" -> new NiTextureEffect();
            default -> throw new IllegalArgumentException("Unknown record type " + rec);
        };
    }

    private static void readRecord(NifStream nif, NifRecord r) {
        if (r instanceof NiNode node) {
            readAvObject(nif, node);
            readIndexList(nif, node.children);
            readIndexList(nif, node.effects);
            if (node.recordIndex == 0 && !"bip01".equalsIgnoreCase(node.name)) {
                node.transform.identity();
            }
            if (node.rootCollision) {
                node.skipMeshes = true;
            }
            if ("NiSortAdjustNode".equals(node.recordName)) {
                nif.getI32(); // sorting mode
                nif.getI32(); // sub-sorter ptr (MW version <= 20.0.0.3)
            }
            // OpenMW components/nif/node.cpp:427-463 @ f4bec41.
            if (node instanceof NiSwitchNode sw) {
                if (nif.getVersion() >= NifStream.generateVersion(10, 1, 0, 0)) {
                    sw.switchFlags = nif.getU16();
                }
                sw.initialIndex = nif.getI32();
                if (node instanceof NiLODNode lod) {
                    if (nif.getVersion() > NifStream.generateVersion(10, 0, 1, 0)) {
                        nif.getI32(); // NiLODData ptr, unsupported (node.cpp:448)
                    } else {
                        if (nif.getVersion() >= NifStream.VER_MW) {
                            nif.getVec3(lod.lodCenter, 0);
                        }
                        int levels = nif.getI32();
                        for (int i = 0; i < levels; i++) {
                            lod.lodLevels.add(new float[] {nif.getF32(), nif.getF32()});
                        }
                    }
                } else if (node instanceof NiFltAnimationNode flt) {
                    flt.duration = nif.getF32();
                }
            }
            return;
        }
        // OpenMW components/nif/effect.cpp:9-52 @ f4bec41. Accepted
        // versions are VER_MW/4.0.0.0 only (parse above), so the
        // version-range and FO4 early-outs never fire here; the reads
        // below are the Morrowind layout: affected-node list, dimmer,
        // three colors, then per-subclass floats.
        if (r instanceof NiLight light) {
            readAvObject(nif, light);
            if (nif.getVersion() >= NifStream.generateVersion(10, 1, 0, 106)) {
                light.switchState = nif.getBool();
            }
            int affected = nif.getI32();
            for (int i = 0; i < affected; i++) {
                light.affectedNodes.add(nif.getI32());
            }
            light.dimmer = nif.getF32();
            nif.getVec3(light.ambient, 0);
            nif.getVec3(light.diffuse, 0);
            nif.getVec3(light.specular, 0);
            if (light instanceof NiPointLight pl) {
                pl.constantAttenuation = nif.getF32();
                pl.linearAttenuation = nif.getF32();
                pl.quadraticAttenuation = nif.getF32();
            }
            if (light instanceof NiSpotLight sl) {
                sl.outerSpotAngle = nif.getF32();
                if (nif.getVersion() >= NifStream.generateVersion(20, 2, 0, 5)) {
                    sl.innerSpotAngle = nif.getF32();
                }
                sl.exponent = nif.getF32();
            }
            return;
        }
        if (r instanceof NiTriBasedGeom geom) {
            readAvObject(nif, geom);
            geom.data = nif.getI32();
            geom.skin = nif.getI32();
            if ("NiRotatingParticles".equals(geom.recordName) || "NiParticles".equals(geom.recordName)
                || "NiAutoNormalParticles".equals(geom.recordName)) {
                geom.skipMeshes = true;
            }
            return;
        }
        if (r instanceof NiCamera cam) {
            readCamera(nif, cam);
            return;
        }
        if (r instanceof NiParticlesData pdata) {
            readParticlesData(nif, pdata);
            return;
        }
        if (r instanceof NiParticleModifier mod) {
            readParticleModifier(nif, mod);
            return;
        }
        if (r instanceof NiPSysModifier mod) {
            readPSysModifier(nif, mod);
            return;
        }
        if (r instanceof NiParticleSystemController pc) {
            readParticleSystemController(nif, pc);
            return;
        }
        // LinesData extends NiTriShapeData for the shared geometry
        // prefix fields; it must dispatch before the tri branch.
        if (r instanceof LinesData lines) {
            readLinesData(nif, lines);
            return;
        }
        if (r instanceof NiTriShapeData data) {
            readGeometryData(nif, data);
            return;
        }
        if (r instanceof NiTexturingProperty tex) {
            readObjectNet(nif, tex);
            tex.flags = nif.getU16();
            tex.applyMode = nif.getI32();
            int n = nif.getI32();
            for (int i = 0; i < n; i++) {
                tex.textures.add(readTextureSlot(nif));
                if (i == 5 && tex.textures.get(5).enabled) {
                    nif.skip(4 * 2 + 4 * 4); // env luma + bump matrix
                }
            }
            return;
        }
        if (r instanceof NiSourceTexture src) {
            readObjectNet(nif, src);
            src.external = nif.getI8() != 0;
            boolean hasData = false;
            if (!src.external) {
                hasData = nif.getI8() != 0;
            }
            if (src.external) {
                src.file = nif.getSizedString();
            }
            if (hasData) {
                // NiPixelData ptr (texture.cpp:20-21 @ f4bec41; retained
                // for the embedded-texture consumer, batch BD).
                src.pixelData = nif.getI32();
            }
            nif.getI32(); // pixel layout
            nif.getI32(); // mip
            nif.getI32(); // alpha
            nif.getI8(); // isStatic
            return;
        }
        if (r instanceof NiMaterialProperty mat) {
            readObjectNet(nif, mat);
            mat.flags = nif.getU16();
            nif.getVec3(mat.ambient, 0);
            nif.getVec3(mat.diffuse, 0);
            nif.getVec3(mat.specular, 0);
            nif.getVec3(mat.emissive, 0);
            mat.glossiness = nif.getF32();
            mat.alpha = nif.getF32();
            return;
        }
        if (r instanceof NiAlphaProperty alpha) {
            readObjectNet(nif, alpha);
            alpha.flags = nif.getU16();
            alpha.threshold = nif.getI8() & 0xFF;
            return;
        }
        if (r instanceof NiVertexColorProperty vc) {
            readObjectNet(nif, vc);
            vc.flags = nif.getU16();
            vc.vertexMode = nif.getI32();
            vc.lightingMode = nif.getI32();
            return;
        }
        if (r instanceof NiZBufferProperty z) {
            readObjectNet(nif, z);
            z.flags = nif.getU16();
            return;
        }
        if (r instanceof NiSpecularProperty spec) {
            readObjectNet(nif, spec);
            spec.enable = (nif.getU16() & 1) != 0;
            return;
        }
        if (r instanceof NiStencilProperty st) {
            readObjectNet(nif, st);
            st.flags = nif.getU16();
            st.enabled = nif.getI8() != 0;
            nif.getI32(); // test function
            nif.getI32(); // ref
            nif.getI32(); // mask
            nif.getI32(); // fail
            nif.getI32(); // zfail
            nif.getI32(); // pass
            st.drawMode = nif.getI32();
            return;
        }
        if (r instanceof NiSkinInstance skin) {
            skin.data = nif.getI32();
            skin.root = nif.getI32();
            readIndexList(nif, skin.bones);
            return;
        }
        if (r instanceof NiSequenceStreamHelper seq) {
            readObjectNet(nif, seq);
            return;
        }
        if (r instanceof NiTextKeyExtraData text) {
            text.extra = nif.getI32();
            nif.getI32();
            int n = nif.getI32();
            for (int i = 0; i < n; i++) {
                text.keys.add(new NiTextKeyExtraData.Key(nif.getF32(), nif.getSizedString()));
            }
            return;
        }
        if (r instanceof NiStringExtraData str) {
            str.extra = nif.getI32();
            nif.getI32();
            str.data = nif.getSizedString();
            return;
        }
        if (r instanceof NiKeyframeController kf) {
            kf.next = nif.getI32();
            kf.flags = nif.getU16();
            kf.frequency = nif.getF32();
            kf.phase = nif.getF32();
            kf.timeStart = nif.getF32();
            kf.timeStop = nif.getF32();
            kf.target = nif.getI32();
            kf.data = nif.getI32();
            return;
        }
        if (r instanceof NiKeyframeData data) {
            data.rotations = NifKeyMap.read(nif, 4, true);
            if (data.rotations.interpolation == NifKeyMap.XYZ) {
                data.axisOrder = nif.getI32();
                data.xRot = NifKeyMap.read(nif, 1, false);
                data.yRot = NifKeyMap.read(nif, 1, false);
                data.zRot = NifKeyMap.read(nif, 1, false);
            }
            data.translations = NifKeyMap.read(nif, 3, false);
            data.scales = NifKeyMap.read(nif, 1, false);
            return;
        }
        if (r instanceof NiSkinData data) {
            data.transform.readPacked(nif);
            int numBones = nif.getI32();
            if (nif.version >= NifStream.VER_MW && nif.version <= NifStream.generateVersion(10, 1, 0, 0)) {
                data.partition = nif.getI32();
            }
            for (int i = 0; i < numBones; i++) {
                NiSkinData.Bone bone = new NiSkinData.Bone();
                bone.transform.readPacked(nif);
                nif.skip(16); // bound sphere
                int n = nif.getU16();
                for (int w = 0; w < n; w++) {
                    bone.weights.add(new NiSkinData.Weight(nif.getU16(), nif.getF32()));
                }
                data.bones.add(bone);
            }
            return;
        }
        if (r instanceof PropertyStub stub) {
            readPropertyStub(nif, stub);
            return;
        }
        if (r instanceof ControllerStub ctrl) {
            readControllerStub(nif, ctrl);
            return;
        }
        if (r instanceof ControllerDataStub data) {
            readControllerDataStub(nif, data);
            return;
        }
        if (r instanceof MorphData data) {
            readMorphData(nif, data);
            return;
        }
        if (r instanceof NiColorData data) {
            readColorData(nif, data);
            return;
        }
        if (r instanceof FlipControllerStub flip) {
            readFlipController(nif, flip);
            return;
        }
        if (r instanceof PaletteData palette) {
            readPalette(nif, palette);
            return;
        }
        if (r instanceof PixelData pixel) {
            readPixelData(nif, pixel);
            return;
        }
        if (r instanceof SkinPartitionData partitions) {
            readSkinPartition(nif, partitions);
            return;
        }
        if (r instanceof MorpherControllerStub stub) {
            readMorpherController(nif, stub);
            return;
        }
        if (r instanceof ExtraStub extra) {
            readExtraStub(nif, extra);
            return;
        }
        if (r instanceof AccumulatorStub) {
            return;
        }
        if (r instanceof NiTextureEffect) {
            readTextureEffect(nif, (NiAvObject) r);
            return;
        }
        throw new IllegalStateException("Unhandled " + r.recordName);
    }

    private static void readObjectNet(NifStream nif, NifRecord r) {
        r.name = nif.getSizedString();
        r.extra = nif.getI32();
        r.controller = nif.getI32();
    }

    private static void readAvObject(NifStream nif, NiAvObject av) {
        readObjectNet(nif, av);
        av.flags = nif.getU16();
        av.transform.read(nif);
        nif.getVec3(av.velocity, 0);
        readIndexList(nif, av.properties);
        if (nif.getBool()) {
            readBoundingVolume(nif, av);
        }
        if (av.hidden()) {
            av.skipMeshes = true;
        }
    }

    private static void readIndexList(NifStream nif, List<Integer> list) {
        int n = nif.getI32();
        for (int i = 0; i < n; i++) {
            list.add(nif.getI32());
        }
    }

    // Box layout (node.cpp:88-93 @ f4bec41): center, axes, extents.
    // Consumption is byte-identical to the old skip, so stream
    // alignment holds for every following record. Union children are
    // inline volumes with no owning av (av == null: store nothing).
    private static void readBoundingVolume(NifStream nif, NiAvObject av) {
        int type = nif.getI32();
        if (av != null) {
            av.boundsType = type;
        }
        switch (type) {
            case 0xFFFFFFFF -> {
            }
            case 0 -> nif.skip(16); // sphere
            case 1 -> {
                if (av != null) {
                    nif.getVec3(av.boxCenter, 0);
                } else {
                    nif.skip(12);
                }
                nif.skip(36); // axes, never stored
                if (av != null) {
                    nif.getVec3(av.boxExtents, 0);
                } else {
                    nif.skip(12);
                }
            }
            case 2 -> nif.skip(12 + 12 + 8); // capsule
            case 3 -> {
                nif.getF32(); // radius
                nif.skip(12 + 12 + 12); // center + 2 axes (no extents on < 4.2.1.0)
            }
            case 4 -> {
                int n = nif.getI32();
                for (int i = 0; i < n; i++) {
                    readBoundingVolume(nif, null);
                }
            }
            case 5 -> nif.skip(16); // plane only on MW
            default -> throw new IllegalArgumentException("Unhandled BoundingVolume type " + type);
        }
    }

    /**
     * First {@code Bounding Box} node's extents, mirroring upstream
     * bulletnifloader.cpp:84-107 @ f4bec41: roots in order, the first
     * name match stops the search (valid only when boundsType == 1 and
     * all extents > 0), NiNode children recurse in order. Null when
     * absent everywhere or the first match is invalid.
     */
    public static float[] findBoundingBoxExtents(NifFile nif) {
        if (nif == null) {
            return null;
        }
        float[][] out = new float[1][];
        for (int root : nif.roots) {
            if (findInto(nif, root, out)) {
                return out[0];
            }
        }
        return null;
    }

    private static boolean findInto(NifFile nif, int index, float[][] out) {
        NifRecord rec = nif.get(index);
        if (rec == null) {
            return false;
        }
        if (rec instanceof NiAvObject av && av.name != null
                && av.name.equalsIgnoreCase("Bounding Box")) {
            if (av.boundsType == 1 && av.boxExtents[0] > 0f && av.boxExtents[1] > 0f
                    && av.boxExtents[2] > 0f) {
                out[0] = av.boxExtents.clone();
            }
            return true;
        }
        if (rec instanceof NiNode node) {
            for (int child : node.children) {
                if (child >= 0 && findInto(nif, child, out)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void readGeometryData(NifStream nif, NiTriShapeData data) {
        readGeometryDataPrefix(nif, data);
        readGeometryDataTail(nif, data);
    }

    // NiGeometryData base (data.cpp:87-167 @ f4bec41) at VER_MW / 4.0.0.0:
    // vertices, normals, bounding sphere, colors, dataFlags-as-UV-count,
    // UV sets. Shared by tri data and NiLinesData (data.cpp:204-209).
    private static void readGeometryDataPrefix(NifStream nif, NiTriShapeData data) {
        data.numVertices = nif.getU16();
        if (nif.getBool()) {
            data.vertices = new float[data.numVertices * 3];
            for (int i = 0; i < data.vertices.length; i++) {
                data.vertices[i] = nif.getF32();
            }
        }
        if (nif.getBool()) {
            data.normals = new float[data.numVertices * 3];
            for (int i = 0; i < data.normals.length; i++) {
                data.normals[i] = nif.getF32();
            }
        }
        nif.skip(16); // bounding sphere
        if (nif.getBool()) {
            data.colors = new float[data.numVertices * 4];
            for (int i = 0; i < data.colors.length; i++) {
                data.colors[i] = nif.getF32();
            }
        }
        int numUVs = nif.getU16();
        if (!nif.getBool()) {
            numUVs = 0;
        }
        if (numUVs > 0) {
            data.uvs = new float[data.numVertices * 2];
            for (int i = 0; i < data.uvs.length; i++) {
                data.uvs[i] = nif.getF32();
            }
            for (int set = 1; set < numUVs; set++) {
                nif.skip(data.numVertices * 8);
            }
        }
    }

    private static void readGeometryDataTail(NifStream nif, NiTriShapeData data) {
        int numTriangles = nif.getU16();
        if (data.strips) {
            int numStrips = nif.getU16();
            int[] lengths = new int[numStrips];
            for (int i = 0; i < numStrips; i++) {
                lengths[i] = nif.getU16();
            }
            for (int i = 0; i < numStrips; i++) {
                short[] strip = new short[lengths[i]];
                for (int j = 0; j < strip.length; j++) {
                    strip[j] = nif.getI16();
                }
                data.stripList.add(strip);
            }
            data.triangles = stripsToTriangles(data.stripList);
        } else {
            int numIndices = nif.getI32();
            data.triangles = new short[numIndices];
            for (int i = 0; i < numIndices; i++) {
                data.triangles[i] = nif.getI16();
            }
            int groups = nif.getU16();
            for (int g = 0; g < groups; g++) {
                int count = nif.getU16();
                nif.skip(count * 2);
            }
        }
        if (numTriangles != 0 && !data.strips && data.triangles.length / 3 != numTriangles) {
            // Morrowind stores both; trust index buffer length.
        }
    }

    private static short[] stripsToTriangles(List<short[]> strips) {
        List<Short> out = new ArrayList<>();
        for (short[] strip : strips) {
            if (strip.length < 3) {
                continue;
            }
            short b = strip[0];
            short c = strip[1];
            for (int i = 2; i < strip.length; i++) {
                short a = b;
                b = c;
                c = strip[i];
                if (a == b || b == c || a == c) {
                    continue;
                }
                if ((i % 2) == 0) {
                    out.add(a);
                    out.add(b);
                    out.add(c);
                } else {
                    out.add(a);
                    out.add(c);
                    out.add(b);
                }
            }
        }
        short[] tri = new short[out.size()];
        for (int i = 0; i < out.size(); i++) {
            tri[i] = out.get(i);
        }
        return tri;
    }

    private static NiTexturingProperty.TextureSlot readTextureSlot(NifStream nif) {
        NiTexturingProperty.TextureSlot slot = new NiTexturingProperty.TextureSlot();
        slot.enabled = nif.getBool();
        if (!slot.enabled) {
            return slot;
        }
        slot.source = nif.getI32();
        slot.clamp = nif.getI32();
        slot.filter = nif.getI32();
        slot.uvSet = nif.getI32();
        nif.skip(4); // PS2
        nif.skip(2); // unknown <= 4.1.0.12
        return slot;
    }

    /** Morrowind environment-map effect. The bytes are consumed so the rest of the file stays aligned. */
    private static void readTextureEffect(NifStream nif, NiAvObject fx) {
        readAvObject(nif, fx);
        int affected = nif.getI32();
        nif.skip(affected * 4);
        nif.skip(9 * 4); // projection rotation
        nif.skip(3 * 4); // projection position
        nif.getI32(); // filter
        nif.getI32(); // clamp
        nif.getI32(); // texture type
        nif.getI32(); // coord gen
        nif.getI32(); // source texture
        nif.getI8(); // clip plane flag
        nif.skip(16); // clip plane
        nif.skip(4); // PS2
        nif.skip(2); // unknown, version <= 4.1.0.12
    }

    private static void readPropertyStub(NifStream nif, PropertyStub stub) {
        readObjectNet(nif, stub);
        switch (stub.kind) {
            case "NiWireframeProperty", "NiDitherProperty", "NiShadeProperty" -> nif.getU16();
            case "NiFogProperty" -> {
                nif.getU16();
                nif.getF32();
                nif.skip(12);
            }
            default -> throw new IllegalArgumentException("Property stub " + stub.kind);
        }
    }

    private static void skipTimeController(NifStream nif) {
        nif.getI32(); // next
        nif.getU16(); // flags
        nif.getF32(); // frequency
        nif.getF32(); // phase
        nif.getF32(); // start
        nif.getF32(); // stop
        nif.getI32(); // target
    }

    private static void readControllerStub(NifStream nif, ControllerStub stub) {
        skipTimeController(nif);
        switch (stub.kind) {
            case "NiKeyframeController", "NiVisController", "NiAlphaController", "NiMaterialColorController",
                 "NiLightColorController", "NiRollController" -> nif.getI32();
            case "NiUVController" -> {
                nif.getU16();
                nif.getI32();
            }
            case "NiLookAtController" -> nif.getI32();
            case "NiPathController" -> {
                nif.getI32();
                nif.getF32();
                nif.getF32();
                nif.getU16();
                nif.getI32();
                nif.getI32();
            }
            default -> throw new IllegalArgumentException("Controller stub " + stub.kind);
        }
    }

    private static final int INTERP_LINEAR = 1;
    private static final int INTERP_QUADRATIC = 2;
    private static final int INTERP_TCB = 3;
    private static final int INTERP_XYZ = 4;
    private static final int INTERP_CONSTANT = 5;

    private static int skipKeyMap(NifStream nif, int valueFloats, boolean quadraticTangents, boolean morph) {
        int count = nif.getI32();
        if (count == 0 && !morph) {
            return 0;
        }
        int interp = nif.getI32();
        if (interp == INTERP_XYZ) {
            return interp;
        }
        boolean tangents = quadraticTangents && interp == INTERP_QUADRATIC;
        boolean tcb = interp == INTERP_TCB;
        if (count != 0 && interp != INTERP_LINEAR && interp != INTERP_QUADRATIC && interp != INTERP_TCB
            && interp != INTERP_CONSTANT && interp != 0) {
            throw new IllegalArgumentException("Unhandled interpolation type " + interp);
        }
        int valueBytes = valueFloats * 4;
        for (int i = 0; i < count; i++) {
            nif.getF32();
            nif.skip(valueBytes);
            if (tangents) {
                nif.skip(valueBytes * 2);
            }
            if (tcb) {
                nif.skip(12);
            }
        }
        return interp;
    }

    private static void readControllerDataStub(NifStream nif, ControllerDataStub data) {
        switch (data.kind) {
            case "NiKeyframeData" -> {
                int rotInterp = skipKeyMap(nif, 4, false, false);
                if (rotInterp == INTERP_XYZ) {
                    nif.getI32();
                    skipKeyMap(nif, 1, true, false);
                    skipKeyMap(nif, 1, true, false);
                    skipKeyMap(nif, 1, true, false);
                }
                skipKeyMap(nif, 3, true, false);
                skipKeyMap(nif, 1, true, false);
            }
            case "NiVisData" -> {
                int n = nif.getI32();
                for (int i = 0; i < n; i++) {
                    nif.getF32();
                    nif.getI8();
                }
            }
            case "NiUVData" -> {
                for (int i = 0; i < 4; i++) {
                    skipKeyMap(nif, 1, true, false);
                }
            }
            case "NiFloatData" -> skipKeyMap(nif, 1, true, false);
            case "NiPosData" -> skipKeyMap(nif, 3, true, false);
            // NiColorData has its own retained record (readColorData).
            case "NiMorphData" -> {
                // Real parse lives in readMorphData; this stub arm is
                // unreachable (own record kind now).
                throw new IllegalArgumentException("NiMorphData dispatched to stub");
            }
            default -> throw new IllegalArgumentException("Controller data stub " + data.kind);
        }
    }

    // OpenMW components/nif/data.cpp:524-532 @ f4bec41 (NiMorphData::read).
    private static void readMorphData(NifStream nif, MorphData data) {
        data.numMorphs = nif.getI32();
        data.numVerts = nif.getI32();
        data.relativeTargets = nif.getI8() != 0; // uint8, not NIF bool
        for (int i = 0; i < data.numMorphs; i++) {
            data.keyFrames.add(NifKeyMap.readMorph(nif));
            float[] verts = new float[data.numVerts * 3];
            for (int k = 0; k < verts.length; k++) {
                verts[k] = nif.getF32();
            }
            data.vertices.add(verts);
        }
    }

    // OpenMW components/nif/data.cpp:312-316 @ f4bec41 (NiColorData::read
    // delegates to its Vector4KeyMap, nifkey.hpp:229) and
    // nifkey.hpp:62-122 (KeyMapT::read): count, interpolation, then
    // (time, RGBA) pairs with in/out tangents for Quadratic or TCB
    // coefficients for TCB. Mirrors NifKeyMap.readInternal (stride 4,
    // non-quaternion) for well-formed curves, but fails open: a
    // malformed curve (implausible count/interpolation, or a curve
    // that cannot fit in the remaining stream) yields an empty map
    // instead of aborting the load. VER_MW records carry no
    // size, so resync past a truncated curve is best-effort only:
    // unknown interpolations skip a linear-stride curve when it fits.
    private static void readColorData(NifStream nif, NiColorData data) {
        NifKeyMap map = new NifKeyMap();
        map.stride = 4;
        data.keyMap = map;
        try {
            int count = nif.getI32();
            if (count <= 0) {
                return; // 0 = upstream early-out (nifkey.hpp:82-83)
            }
            int interp = nif.getI32();
            map.interpolation = interp;
            if (interp == NifKeyMap.XYZ) {
                return; // no keys read upstream (nifkey.hpp:106-114)
            }
            boolean quadratic = interp == NifKeyMap.QUADRATIC;
            boolean tcb = interp == NifKeyMap.TCB;
            boolean known = interp == 0 || interp == NifKeyMap.LINEAR || quadratic || tcb
                || interp == NifKeyMap.CONSTANT;
            if (!known) {
                long skip = (long) count * 20L; // time + RGBA per plain pair
                if (skip <= nif.remaining()) {
                    nif.skip((int) skip);
                }
                return;
            }
            int floatsPerKey = 4 + (quadratic ? 8 : 0) + (tcb ? 3 : 0);
            if ((long) count * (floatsPerKey * 4L + 4L) > nif.remaining()) {
                return; // truncated curve: fail open, consume nothing more
            }
            map.times = new float[count];
            map.values = new float[count * 4];
            if (quadratic || tcb) {
                map.inTan = new float[count * 4];
                map.outTan = new float[count * 4];
            }
            float[] tcbA = tcb ? new float[count] : null;
            float[] tcbB = tcb ? new float[count] : null;
            float[] tcbC = tcb ? new float[count] : null;
            float[] tcbD = tcb ? new float[count] : null;
            for (int i = 0; i < count; i++) {
                map.times[i] = nif.getF32();
                int o = i * 4;
                for (int k = 0; k < 4; k++) {
                    map.values[o + k] = nif.getF32();
                }
                if (quadratic) {
                    for (int k = 0; k < 4; k++) {
                        map.inTan[o + k] = nif.getF32();
                    }
                    for (int k = 0; k < 4; k++) {
                        map.outTan[o + k] = nif.getF32();
                    }
                }
                if (tcb) {
                    float tension = nif.getF32();
                    float continuity = nif.getF32();
                    float bias = nif.getF32();
                    tcbA[i] = (1f - tension) * (1f - continuity) * (1f + bias);
                    tcbB[i] = (1f - tension) * (1f + continuity) * (1f - bias);
                    tcbC[i] = (1f - tension) * (1f + continuity) * (1f + bias);
                    tcbD[i] = (1f - tension) * (1f - continuity) * (1f - bias);
                }
            }
            if (tcb && count > 1) {
                generateColorTcbTangents(map, tcbA, tcbB, tcbC, tcbD);
            }
        } catch (RuntimeException e) {
            map.times = new float[0];
            map.values = new float[0];
            map.inTan = new float[0];
            map.outTan = new float[0];
        }
    }

    // TCB tangent generation, nifkey.hpp:171-204 @ f4bec41 (as in
    // NifKeyMap.generateTcbTangents, stride fixed at 4 here).
    private static void generateColorTcbTangents(NifKeyMap map, float[] a, float[] b,
                                                 float[] c, float[] d) {
        int n = map.times.length;
        float[] delta = new float[4];
        for (int k = 0; k < 4; k++) {
            delta[k] = map.values[4 + k] - map.values[k];
            map.inTan[k] = delta[k] * ((a[0] + b[0]) * 0.5f);
            map.outTan[k] = delta[k] * ((c[0] + d[0]) * 0.5f);
        }
        for (int i = 1; i < n - 1; i++) {
            float span = map.times[i + 1] - map.times[i - 1];
            if (span == 0f) {
                continue;
            }
            int o = i * 4;
            float inF = (map.times[i] - map.times[i - 1]) / span;
            float outF = (map.times[i + 1] - map.times[i]) / span;
            for (int k = 0; k < 4; k++) {
                float prev = map.values[o + k] - map.values[o - 4 + k];
                float next = map.values[o + 4 + k] - map.values[o + k];
                map.inTan[o + k] = (prev * a[i] + next * b[i]) * inF;
                map.outTan[o + k] = (prev * c[i] + next * d[i]) * outF;
            }
        }
        int last = (n - 1) * 4;
        int prev = (n - 2) * 4;
        for (int k = 0; k < 4; k++) {
            float dlt = map.values[last + k] - map.values[prev + k];
            map.inTan[last + k] = dlt * ((a[n - 1] + b[n - 1]) * 0.5f);
            map.outTan[last + k] = dlt * ((c[n - 1] + d[n - 1]) * 0.5f);
        }
    }

    // OpenMW components/nif/controller.cpp:389-421 @ f4bec41 (4.0.0.2
    // takes the mData path only; no interpolators/weights).
    private static void readMorpherController(NifStream nif, MorpherControllerStub stub) {
        skipTimeController(nif);
        stub.dataIndex = nif.getI32();
        nif.getI8();
    }

    private static void readExtraStub(NifStream nif, ExtraStub extra) {
        extra.name = "";
        extra.extra = nif.getI32();
        int recordSize = nif.getI32();
        extra.controller = -1;
        switch (extra.kind) {
            case "NiStringExtraData" -> nif.getSizedString();
            case "NiExtraData" -> nif.skip(recordSize);
            case "NiVertWeightsExtraData" -> nif.skip(nif.getU16() * 4);
            case "NiTextKeyExtraData" -> {
                int n = nif.getI32();
                for (int i = 0; i < n; i++) {
                    nif.getF32();
                    nif.getSizedString();
                }
            }
            case "NiBinaryExtraData" -> {
                int n = nif.getI32();
                nif.skip(n);
            }
            case "NiIntegerExtraData" -> nif.getI32();
            case "NiBooleanExtraData" -> nif.getBool();
            case "NiFloatExtraData" -> nif.getF32();
            case "NiStringsExtraData" -> {
                int n = nif.getI32();
                for (int i = 0; i < n; i++) {
                    nif.getSizedString();
                }
            }
            default -> throw new IllegalArgumentException("Extra stub " + extra.kind);
        }
    }

    // NiCamera (node.cpp:395-418 @ f4bec41): AVObject, frustum, viewport,
    // scene link, unused word. Camera flags / orthographic are gated
    // >= 10.1.0.0 and the >= 4.2.1.0 unused word absent at both
    // supported versions (4.0.0.0 / VER_MW 4.0.0.2).
    private static void readCamera(NifStream nif, NiCamera cam) {
        readAvObject(nif, cam);
        cam.left = nif.getF32();
        cam.right = nif.getF32();
        cam.top = nif.getF32();
        cam.bottom = nif.getF32();
        cam.nearDist = nif.getF32();
        cam.farDist = nif.getF32();
        cam.vLeft = nif.getF32();
        cam.vRight = nif.getF32();
        cam.vTop = nif.getF32();
        cam.vBottom = nif.getF32();
        cam.lodAdjust = nif.getF32();
        cam.scene = nif.getI32();
        nif.skip(4); // unused
    }

    // NiFlipController (controller.cpp:446-457 @ f4bec41): a
    // NiFloatInterpController, so the NiSingleInterpController chain
    // runs first (controller.cpp:144-159): NiTimeController fields
    // (retained here for the consumer: next/flags drive the chain and
    // isActive, frequency/phase/start/stop/target drive the upstream
    // ControllerFunction), then mManagerControlled in
    // 10.1.0.104..108 and mInterpolator at >= 10.1.0.104. Both gates
    // are unreachable at the accepted versions (VER_MW / 4.0.0.0,
    // parse rejects the rest), so the interpolator stays -1 and byte
    // consumption is identical to the old skip. Then texture slot,
    // flip start (overwrites inherited mTimeStart, base.hpp:39-42)
    // and delta (<= 10.1.0.103, always present at supported
    // versions), then the source list.
    private static void readFlipController(NifStream nif, FlipControllerStub flip) {
        flip.next = nif.getI32();
        flip.flags = nif.getU16();
        flip.frequency = nif.getF32();
        flip.phase = nif.getF32();
        flip.timeStart = nif.getF32();
        flip.timeStop = nif.getF32();
        flip.target = nif.getI32();
        int version = nif.getVersion();
        if (version >= NifStream.generateVersion(10, 1, 0, 104)
            && version <= NifStream.generateVersion(10, 1, 0, 108)) {
            flip.managerControlled = nif.getBool();
        }
        if (version >= NifStream.generateVersion(10, 1, 0, 104)) {
            flip.interpolator = nif.getI32();
        }
        flip.texSlot = nif.getI32();
        if (version <= NifStream.generateVersion(10, 1, 0, 103)) {
            flip.flipStart = nif.getF32();
            flip.delta = nif.getF32();
        }
        readIndexList(nif, flip.sources);
    }

    // NiPalette (data.cpp:555-567 @ f4bec41): uint8 useAlpha, uint32 count,
    // count uint32 colors; only the first 256 are stored upstream, with an
    // opaque alpha mask OR-ed in when useAlpha is false.
    private static void readPalette(NifStream nif, PaletteData palette) {
        palette.useAlpha = nif.getI8() != 0;
        long numEntries = nif.getU32();
        palette.numEntries = numEntries;
        int alphaMask = palette.useAlpha ? 0 : 0xFF000000;
        int stored = (int) Math.min(numEntries, 256);
        palette.colors = new int[stored];
        for (long i = 0; i < numEntries; i++) {
            int color = nif.getI32();
            if (i < 256) {
                palette.colors[(int) i] = color | alphaMask;
            }
        }
    }

    // NiPixelData (data.cpp:294-305 @ f4bec41) at supported versions:
    // pre-10.4.0.1 pixel format (data.cpp:254-264; pixel tiling gated
    // >= 10.1.0.0 absent), palette link, mipmap table, then numPixels
    // bytes (numFaces gated >= 10.4.0.2 absent, defaults to 1,
    // data.hpp:183).
    private static void readPixelData(NifStream nif, PixelData pixel) {
        pixel.format = nif.getI32();
        for (int i = 0; i < pixel.colorMasks.length; i++) {
            pixel.colorMasks[i] = nif.getI32();
        }
        pixel.bitsPerPixel = nif.getI32();
        for (int i = 0; i < pixel.compareBits.length; i++) {
            pixel.compareBits[i] = nif.getI32();
        }
        pixel.palette = nif.getI32();
        long mipmaps = nif.getU32();
        if (mipmaps > nif.remaining() / 12) {
            throw new IllegalStateException("NiPixelData mipmap table truncated");
        }
        pixel.bytesPerPixel = nif.getI32();
        for (long i = 0; i < mipmaps; i++) {
            PixelData.Mipmap m = new PixelData.Mipmap();
            m.width = nif.getI32();
            m.height = nif.getI32();
            m.offset = nif.getI32();
            pixel.mipmaps.add(m);
        }
        long numPixels = nif.getU32();
        if (numPixels > nif.remaining()) {
            throw new IllegalStateException("NiPixelData pixel data truncated");
        }
        pixel.data = new byte[(int) numPixels];
        for (int i = 0; i < pixel.data.length; i++) {
            pixel.data[i] = nif.getI8();
        }
    }

    // NiLinesData (data.cpp:204-231 @ f4bec41): geometry prefix, then one
    // connectivity flag byte per vertex; derived line index pairs follow
    // upstream (flag bit 0 connects i to i+1, last wraps to 0).
    private static void readLinesData(NifStream nif, LinesData data) {
        readGeometryDataPrefix(nif, data);
        data.connectFlags = new byte[data.numVertices];
        for (int i = 0; i < data.connectFlags.length; i++) {
            data.connectFlags[i] = nif.getI8();
        }
        if (data.numVertices < 2) {
            return;
        }
        List<Short> lines = new ArrayList<>();
        for (int i = 0; i < data.numVertices - 1; i++) {
            if ((data.connectFlags[i] & 1) != 0) {
                lines.add((short) i);
                lines.add((short) (i + 1));
            }
        }
        if ((data.connectFlags[data.numVertices - 1] & 1) != 0) {
            lines.add((short) (data.numVertices - 1));
            lines.add((short) 0);
        }
        data.lines = new short[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            data.lines[i] = lines.get(i);
        }
    }

    // NiSkinPartition (data.cpp:446-463,465-522 @ f4bec41) at supported
    // versions: presence flags gated >= 10.1.0.0 absent, so vertex map,
    // weights and strips/triangles always follow; SSE/Bethesda tails
    // absent. Element types per data.hpp:280-287. Derived true
    // strips/triangles (data.cpp:505-521) retained via vertexMap.
    private static void readSkinPartition(NifStream nif, SkinPartitionData out) {
        long numPartitions = nif.getU32();
        if (numPartitions > nif.remaining()) {
            throw new IllegalStateException("NiSkinPartition table truncated");
        }
        for (long p = 0; p < numPartitions; p++) {
            SkinPartitionData.Partition part = new SkinPartitionData.Partition();
            part.numVertices = nif.getU16();
            part.numTriangles = nif.getU16();
            part.numBones = nif.getU16();
            part.numStrips = nif.getU16();
            part.bonesPerVertex = nif.getU16();
            long weighted = (long) part.numVertices * part.bonesPerVertex;
            if (weighted > nif.remaining()) {
                throw new IllegalStateException("NiSkinPartition weights truncated");
            }
            part.bones = new short[part.numBones];
            for (int i = 0; i < part.bones.length; i++) {
                part.bones[i] = nif.getI16();
            }
            part.vertexMap = new short[part.numVertices];
            for (int i = 0; i < part.vertexMap.length; i++) {
                part.vertexMap[i] = nif.getI16();
            }
            part.weights = new float[(int) weighted];
            for (int i = 0; i < part.weights.length; i++) {
                part.weights[i] = nif.getF32();
            }
            int[] stripLengths = new int[part.numStrips];
            for (int i = 0; i < stripLengths.length; i++) {
                stripLengths[i] = nif.getU16();
            }
            if (part.numStrips > 0) {
                for (int s : stripLengths) {
                    short[] strip = new short[s];
                    for (int i = 0; i < s; i++) {
                        strip[i] = nif.getI16();
                    }
                    part.strips.add(strip);
                }
            } else {
                part.triangles = new short[part.numTriangles * 3];
                for (int i = 0; i < part.triangles.length; i++) {
                    part.triangles[i] = nif.getI16();
                }
            }
            if (nif.getI8() != 0) {
                part.boneIndices = new byte[(int) weighted];
                for (int i = 0; i < part.boneIndices.length; i++) {
                    part.boneIndices[i] = nif.getI8();
                }
            }
            part.trueTriangles = remap(part.triangles, part.vertexMap);
            for (short[] strip : part.strips) {
                part.trueStrips.add(remap(strip, part.vertexMap));
            }
            out.partitions.add(part);
        }
    }

    private static short[] remap(short[] indices, short[] vertexMap) {
        short[] out = new short[indices.length];
        for (int i = 0; i < indices.length; i++) {
            int idx = indices[i];
            out[i] = idx >= 0 && idx < vertexMap.length ? vertexMap[idx] : indices[i];
        }
        return out;
    }

    // OpenMW components/nif/data.cpp:87-167 @ f4bec41 (NiGeometryData
    // base; at VER_MW the u16 after colors is mDataFlags, which doubles
    // as the UV-set count) and particle.cpp:109-165 @ f4bec41. Byte
    // consumption is identical to the former discarding reader.
    private static void readParticlesData(NifStream nif, NiParticlesData data) {
        data.numVertices = nif.getU16();
        int n = data.numVertices;
        if (nif.getBool()) {
            data.vertices = new float[n * 3];
            for (int i = 0; i < data.vertices.length; i++) {
                data.vertices[i] = nif.getF32();
            }
        }
        if (nif.getBool()) {
            data.normals = new float[n * 3];
            for (int i = 0; i < data.normals.length; i++) {
                data.normals[i] = nif.getF32();
            }
        }
        nif.skip(16); // bounding sphere, not retained (as in NiTriShapeData)
        if (nif.getBool()) {
            data.colors = new float[n * 4];
            for (int i = 0; i < data.colors.length; i++) {
                data.colors[i] = nif.getF32();
            }
        }
        data.dataFlags = nif.getU16();
        int numUVs = data.dataFlags;
        if (!nif.getBool()) {
            numUVs = 0;
        }
        if (numUVs > 0) {
            data.uvs = new float[n * 2];
            for (int i = 0; i < data.uvs.length; i++) {
                data.uvs[i] = nif.getF32();
            }
            for (int set = 1; set < numUVs; set++) {
                nif.skip(n * 8);
            }
        }
        data.numParticles = nif.getU16();
        data.radii = new float[] {nif.getF32()}; // one radius at VER_MW
        data.activeCount = nif.getU16();
        if (nif.getBool()) {
            data.sizes = new float[n];
            for (int i = 0; i < n; i++) {
                data.sizes[i] = nif.getF32();
            }
        }
        if (data instanceof NiRotatingParticlesData && nif.getBool()) {
            data.rotations = new float[n * 4];
            for (int i = 0; i < data.rotations.length; i++) {
                data.rotations[i] = nif.getF32();
            }
        }
    }

    // OpenMW components/nif/particle.cpp:8-107 @ f4bec41. Byte
    // consumption is identical to the former discarding reader; the
    // collider spawn/die bools (version >= 4.2.0.2) are not stored at
    // VER_MW, so they stay false.
    private static void readParticleModifier(NifStream nif, NiParticleModifier mod) {
        mod.next = nif.getI32();
        mod.controller = nif.getI32();
        if (mod instanceof NiParticleGrowFade gf) {
            gf.growTime = nif.getF32();
            gf.fadeTime = nif.getF32();
        } else if (mod instanceof NiGravity grav) {
            grav.decay = nif.getF32();
            grav.force = nif.getF32();
            grav.type = nif.getI32();
            nif.getVec3(grav.position, 0);
            nif.getVec3(grav.direction, 0);
        } else if (mod instanceof NiParticleColorModifier cm) {
            cm.data = nif.getI32();
        } else if (mod instanceof NiParticleRotation rot) {
            rot.randomInitialAxis = nif.getI8() != 0;
            nif.getVec3(rot.initialAxis, 0);
            rot.rotationSpeed = nif.getF32();
        } else if (mod instanceof NiParticleBomb bomb) {
            bomb.range = nif.getF32();
            bomb.duration = nif.getF32();
            bomb.strength = nif.getF32();
            bomb.startTime = nif.getF32();
            bomb.decayType = nif.getI32();
            bomb.symmetryType = nif.getI32();
            nif.getVec3(bomb.position, 0);
            nif.getVec3(bomb.direction, 0);
        } else if (mod instanceof NiPlanarCollider planar) {
            planar.bounceFactor = nif.getF32();
            nif.getVec2(planar.extents, 0);
            nif.getVec3(planar.position, 0);
            nif.getVec3(planar.xVector, 0);
            nif.getVec3(planar.yVector, 0);
            nif.getVec3(planar.planeNormal, 0);
            planar.planeDistance = nif.getF32();
        } else if (mod instanceof NiSphericalCollider spherical) {
            spherical.bounceFactor = nif.getF32();
            spherical.radius = nif.getF32();
            nif.getVec3(spherical.center, 0);
        } else {
            throw new IllegalArgumentException("Particle modifier " + mod.recordName);
        }
    }

    // OpenMW components/nif/particle.cpp:273-279 (modifier base),
    // :558-574 (emitter), :576-631 (volume/box/cylinder/sphere) and
    // :608-617 (mesh) @ f4bec41, with their version gates. These
    // records belong to the Gamebryo/Bethesda particle system; in
    // Morrowind (4.0.0.2) files the emitter is the controller's
    // mEmitter AVObject link instead (see NiParticleSystemController).
    private static void readPSysModifier(NifStream nif, NiPSysModifier mod) {
        mod.name = nif.getSizedString();
        mod.order = nif.getI32();
        mod.target = nif.getI32();
        mod.active = nif.getBool();
        if (mod instanceof NiPSysEmitter em) {
            em.speed = nif.getF32();
            em.speedVariation = nif.getF32();
            em.declination = nif.getF32();
            em.declinationVariation = nif.getF32();
            em.planarAngle = nif.getF32();
            em.planarAngleVariation = nif.getF32();
            nif.getVec4(em.initialColor, 0);
            em.initialRadius = nif.getF32();
            if (nif.getVersion() >= NifStream.generateVersion(10, 4, 0, 1)) {
                em.radiusVariation = nif.getF32();
            }
            em.lifespan = nif.getF32();
            em.lifespanVariation = nif.getF32();
        }
        if (mod instanceof NiPSysVolumeEmitter vol) {
            if (nif.getVersion() >= NifStream.generateVersion(10, 1, 0, 0)) {
                vol.emitterObject = nif.getI32();
            }
            if (vol instanceof NiPSysBoxEmitter box) {
                box.width = nif.getF32();
                box.height = nif.getF32();
                box.depth = nif.getF32();
            } else if (vol instanceof NiPSysCylinderEmitter cyl) {
                cyl.radius = nif.getF32();
                cyl.height = nif.getF32();
            } else if (vol instanceof NiPSysSphereEmitter sph) {
                sph.radius = nif.getF32();
            }
        } else if (mod instanceof NiPSysMeshEmitter mesh) {
            readIndexList(nif, mesh.emitterMeshes);
            mesh.initialVelocityType = nif.getI32();
            mesh.emissionType = nif.getI32();
            nif.getVec3(mesh.emissionAxis, 0);
        }
    }

    // OpenMW components/nif/controller.cpp:180-223 @ f4bec41 (base at
    // :19-29, NiParticleInfo at :168-178). Byte consumption is identical
    // to the former discarding reader.
    private static void readParticleSystemController(NifStream nif, NiParticleSystemController pc) {
        pc.next = nif.getI32();
        pc.flags = nif.getU16();
        pc.frequency = nif.getF32();
        pc.phase = nif.getF32();
        pc.timeStart = nif.getF32();
        pc.timeStop = nif.getF32();
        pc.target = nif.getI32();
        pc.speed = nif.getF32();
        pc.speedVariation = nif.getF32();
        pc.declination = nif.getF32();
        pc.declinationVariation = nif.getF32();
        pc.planarAngle = nif.getF32();
        pc.planarAngleVariation = nif.getF32();
        nif.getVec3(pc.initialNormal, 0);
        nif.getVec4(pc.initialColor, 0);
        pc.initialSize = nif.getF32();
        pc.emitStartTime = nif.getF32();
        pc.emitStopTime = nif.getF32();
        pc.resetParticleSystem = nif.getI8() != 0;
        pc.birthRate = nif.getF32();
        pc.lifetime = nif.getF32();
        pc.lifetimeVariation = nif.getF32();
        pc.emitFlags = nif.getU16();
        nif.getVec3(pc.emitterDimensions, 0);
        pc.emitter = nif.getI32();
        pc.numSpawnGenerations = nif.getU16();
        pc.percentageSpawned = nif.getF32();
        pc.spawnMultiplier = nif.getU16();
        pc.spawnSpeedChaos = nif.getF32();
        pc.spawnDirChaos = nif.getF32();
        pc.numParticles = nif.getU16();
        pc.numValid = nif.getU16();
        for (int i = 0; i < pc.numParticles; i++) {
            NiParticleSystemController.ParticleInfo info = new NiParticleSystemController.ParticleInfo();
            nif.getVec3(info.velocity, 0);
            nif.getVec3(info.rotationAxis, 0);
            info.age = nif.getF32();
            info.lifespan = nif.getF32();
            info.lastUpdate = nif.getF32();
            info.spawnGeneration = nif.getU16();
            info.code = nif.getU16();
            pc.particles.add(info);
        }
        pc.emitterModifier = nif.getI32();
        pc.modifier = nif.getI32();
        pc.collider = nif.getI32();
        pc.staticTargetBound = nif.getI8() & 0xFF;
    }

    public String debugSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("records=").append(records.size()).append(" roots=").append(roots).append('\n');
        for (NifRecord r : records) {
            sb.append(r.recordIndex).append(' ').append(r.recordName).append(" name=")
                .append(r.name).append('\n');
        }
        return sb.toString();
    }

    static final class NiTextureEffect extends NiAvObject {
    }

    static final class PropertyStub extends NifRecord {
        final String kind;

        PropertyStub(String kind) {
            this.kind = kind;
        }
    }

    static final class ExtraStub extends NifRecord {
        final String kind;

        ExtraStub(String kind) {
            this.kind = kind;
        }
    }

    static final class AccumulatorStub extends NifRecord {
    }

    static final class ControllerStub extends NifRecord {
        final String kind;

        ControllerStub(String kind) {
            this.kind = kind;
        }
    }

    static final class ControllerDataStub extends NifRecord {
        final String kind;

        ControllerDataStub(String kind) {
            this.kind = kind;
        }
    }

    /**
     * NiMorphData (data.cpp:524-532 @ f4bec41): per-morph weight
     * keyframes and vertex targets, retained for sack containers
     * (batch next23 slice 4). Vertices are {@code numVerts * 3}
     * floats per morph, absolute or relative per {@link #relativeTargets}.
     */
    public static final class MorphData extends NifRecord {
        public int numMorphs;
        public int numVerts;
        public boolean relativeTargets;
        public final java.util.List<NifKeyMap> keyFrames = new java.util.ArrayList<>();
        public final java.util.List<float[]> vertices = new java.util.ArrayList<>();

        MorphData(String kind) {
        }
    }

    /** NiGeomMorpherController (controller.cpp:389-421 @ f4bec41): keeps its data link. */
    public static final class MorpherControllerStub extends NifRecord {
        public int dataIndex = -1;

        MorpherControllerStub(String kind) {
        }
    }

    /** NiCamera (node.hpp:205-218 @ f4bec41): frustum, viewport, scene link. */
    public static final class NiCamera extends NiAvObject {
        public float left;
        public float right;
        public float top;
        public float bottom;
        public float nearDist;
        public float farDist;
        public float vLeft;
        public float vRight;
        public float vTop;
        public float vBottom;
        public float lodAdjust;
        public int scene = -1;
    }

    /**
     * NiFlipController (controller.hpp:298-306 @ f4bec41): slot, flip
     * timing, sources, plus the retained NiTimeController base
     * (base.hpp:24-50) and the single-interpolator link
     * (controller.hpp:74-81). {@code interpolator} is -1 at the
     * supported versions: the field is only read at >= 10.1.0.104
     * (controller.cpp:157-158), which parse rejects. The consumer's
     * delta==0 fallback therefore sees upstream's empty
     * FloatInterpolator (default value 0) on every accepted file.
     * {@code flipStart} is the effective mTimeStart after the flip
     * read overwrites the inherited one; {@code timeStart} keeps the
     * inherited value the base read stored first.
     */
    public static final class FlipControllerStub extends NifRecord {
        public int next = -1;
        public int flags;
        public float frequency;
        public float phase;
        public float timeStart;
        public float timeStop;
        public int target = -1;
        public boolean managerControlled;
        public int interpolator = -1;
        public int texSlot;
        public float flipStart;
        public float delta;
        public final List<Integer> sources = new ArrayList<>();

        /** NiTimeController.isActive (base.hpp:48 @ f4bec41). */
        public boolean isActive() {
            return (flags & 0x8) != 0;
        }

        FlipControllerStub(String kind) {
        }
    }

    /** NiPalette (data.hpp:350-353 @ f4bec41): first 256 entries, alpha mask applied. */
    public static final class PaletteData extends NifRecord {
        public boolean useAlpha;
        public long numEntries;
        public int[] colors = new int[0];

        PaletteData(String kind) {
        }
    }

    /** NiPixelData (data.hpp:168-188 @ f4bec41): format header, mipmaps, pixel bytes. */
    public static final class PixelData extends NifRecord {
        public int format;
        public final int[] colorMasks = new int[4];
        public int bitsPerPixel;
        public final int[] compareBits = new int[2];
        public int palette = -1;
        public int bytesPerPixel;
        public final List<Mipmap> mipmaps = new ArrayList<>();
        public byte[] data = new byte[0];

        PixelData(String kind) {
        }

        public static final class Mipmap {
            public int width;
            public int height;
            public int offset;
        }
    }

    /**
     * NiLinesData (data.hpp:64 @ f4bec41): geometry prefix fields inherited
     * from NiTriShapeData storage, plus per-vertex connectivity flags and
     * the derived line index pairs. {@code triangles} stays empty, so
     * triangle consumers skip it.
     */
    public static final class LinesData extends NiTriShapeData {
        public byte[] connectFlags = new byte[0];
        public short[] lines = new short[0];

        LinesData(String kind) {
        }
    }

    /** NiSkinPartition (data.hpp:278-301 @ f4bec41): per-partition skinning tables. */
    public static final class SkinPartitionData extends NifRecord {
        public final List<Partition> partitions = new ArrayList<>();

        SkinPartitionData(String kind) {
        }

        public static final class Partition {
            public int numVertices;
            public int numTriangles;
            public int numBones;
            public int numStrips;
            public int bonesPerVertex;
            public short[] bones = new short[0];
            public short[] vertexMap = new short[0];
            public float[] weights = new float[0];
            public final List<short[]> strips = new ArrayList<>();
            public short[] triangles = new short[0];
            public final List<short[]> trueStrips = new ArrayList<>();
            public short[] trueTriangles = new short[0];
            public byte[] boneIndices = new byte[0];
        }
    }
}
