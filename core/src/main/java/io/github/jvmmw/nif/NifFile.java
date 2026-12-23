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
                 "NiLookAtController", "NiRollController", "NiParticleSystemController",
                 "NiBSPArrayController" -> new ControllerStub(rec);
            case "NiGeomMorpherController" -> new MorpherControllerStub(rec);
            case "NiVisData", "NiUVData", "NiFloatData", "NiPosData", "NiColorData" ->
                new ControllerDataStub(rec);
            case "NiMorphData" -> new MorphData(rec);
            case "NiRotatingParticles", "NiParticles", "NiAutoNormalParticles" -> {
                NiTriBasedGeom g = new NiTriBasedGeom();
                g.skipMeshes = true;
                yield g;
            }
            case "NiRotatingParticlesData", "NiParticlesData", "NiAutoNormalParticlesData" ->
                new ParticlesDataStub(rec);
            case "NiGravity", "NiParticleBomb", "NiParticleColorModifier", "NiParticleGrowFade",
                 "NiParticleRotation", "NiPlanarCollider", "NiSphericalCollider" ->
                new ParticleModifierStub(rec);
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
        if (r instanceof ParticlesDataStub pdata) {
            readParticlesData(nif, pdata);
            return;
        }
        if (r instanceof ParticleModifierStub mod) {
            readParticleModifier(nif, mod);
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
                nif.getI32(); // pixel data ptr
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
                nif.getI32(); // partition ptr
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
                 "NiRollController" -> nif.getI32();
            case "NiUVController" -> {
                nif.getU16();
                nif.getI32();
            }
            case "NiLookAtController" -> nif.getI32();
            case "NiParticleSystemController", "NiBSPArrayController" -> readParticleSystemController(nif);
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
            case "NiColorData" -> skipKeyMap(nif, 4, true, false);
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

    private static void readParticlesData(NifStream nif, ParticlesDataStub data) {
        int n = nif.getU16();
        if (nif.getBool()) {
            nif.skip(n * 12);
        }
        if (nif.getBool()) {
            nif.skip(n * 12);
        }
        nif.skip(16);
        if (nif.getBool()) {
            nif.skip(n * 16);
        }
        int numUVs = nif.getU16();
        if (!nif.getBool()) {
            numUVs = 0;
        }
        nif.skip(n * 8 * numUVs);
        nif.getU16(); // numParticles
        nif.getF32(); // radius
        nif.getU16(); // activeCount
        if (nif.getBool()) {
            nif.skip(n * 4);
        }
        if ("NiRotatingParticlesData".equals(data.kind) && nif.getBool()) {
            nif.skip(n * 16);
        }
    }

    private static void readParticleModifier(NifStream nif, ParticleModifierStub mod) {
        nif.getI32(); // next
        nif.getI32(); // controller
        switch (mod.kind) {
            case "NiParticleGrowFade" -> {
                nif.getF32();
                nif.getF32();
            }
            case "NiGravity" -> {
                nif.getF32();
                nif.getF32();
                nif.getI32();
                nif.skip(24);
            }
            case "NiParticleColorModifier" -> nif.getI32();
            case "NiParticleRotation" -> {
                nif.getI8();
                nif.skip(12);
                nif.getF32();
            }
            case "NiParticleBomb" -> {
                nif.getF32();
                nif.getF32();
                nif.getF32();
                nif.getF32();
                nif.getI32();
                nif.getI32();
                nif.skip(24);
            }
            case "NiPlanarCollider" -> {
                nif.getF32();
                nif.skip(8 + 12 * 4 + 4);
            }
            case "NiSphericalCollider" -> {
                nif.getF32();
                nif.getF32();
                nif.skip(12);
            }
            default -> throw new IllegalArgumentException("Particle modifier stub " + mod.kind);
        }
    }

    private static void readParticleSystemController(NifStream nif) {
        nif.getF32(); // speed
        nif.getF32();
        nif.getF32();
        nif.getF32();
        nif.getF32();
        nif.getF32();
        nif.skip(12); // initial normal
        nif.skip(16); // initial color
        nif.getF32();
        nif.getF32();
        nif.getF32();
        nif.getI8();
        nif.getF32();
        nif.getF32();
        nif.getF32();
        nif.getU16();
        nif.skip(12); // emitter dimensions
        nif.getI32(); // emitter
        nif.getU16();
        nif.getF32();
        nif.getU16();
        nif.getF32();
        nif.getF32();
        int numParticles = nif.getU16() & 0xFFFF;
        nif.getU16();
        nif.skip(numParticles * 40);
        nif.skip(4); // emitter modifier
        nif.getI32();
        nif.getI32();
        nif.getI8(); // static target bound (uint8)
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

    static final class ParticlesDataStub extends NifRecord {
        final String kind;

        ParticlesDataStub(String kind) {
            this.kind = kind;
        }
    }

    static final class ParticleModifierStub extends NifRecord {
        final String kind;

        ParticleModifierStub(String kind) {
            this.kind = kind;
        }
    }
}
