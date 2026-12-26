package io.github.jvmmw.nif;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.render.NifParticleRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Morrowind particle records retain their fields (no playback yet).
 *
 * <p>Upstream anchors @ f4bec41: components/nif/controller.hpp:111-162
 * and controller.cpp:180-223 (NiParticleSystemController, with
 * NiBSPArrayController as alias at controller.hpp:162);
 * components/nif/particle.hpp:12-149 and particle.cpp:8-165 (modifiers,
 * colliders, NiParticlesData/NiRotatingParticlesData);
 * components/nif/data.cpp:87-167 (geometry-data base);
 * components/nif/particle.hpp:200-491 and particle.cpp:273-631
 * (NiPSysModifier/emitter records, Gamebryo/Bethesda sections of
 * niffile.cpp:362-369); components/nif/node.hpp:194-197 (NiParticles);
 * components/nif/data.hpp:190-195 and data.cpp:312-316 (NiColorData,
 * one Vector4KeyMap per nifkey.hpp:62-122,229).
 *
 * <p>Streams are VER_MW, so bools are int32 (NifStream.getBool) and the
 * >= 4.2.0.2 / >= 10.1.0.0 / >= 10.4.0.1 gated fields are absent. A
 * trailing NiNode record in most streams proves byte alignment.
 */
class NifParticleTest {

    private static void sizedString(ByteBuffer buf, String value) {
        byte[] raw = value.getBytes(StandardCharsets.ISO_8859_1);
        buf.putInt(raw.length);
        buf.put(raw);
    }

    private static void indexList(ByteBuffer buf, int... indices) {
        buf.putInt(indices.length);
        for (int index : indices) {
            buf.putInt(index);
        }
    }

    private static void boolWord(ByteBuffer buf, boolean value) {
        buf.putInt(value ? 1 : 0); // VER_MW bool is int32
    }

    /** NiAVObject body (no bounding volume), as in NiLightTest. */
    private static void avObjectBody(ByteBuffer buf, String name, int extra, int controller) {
        sizedString(buf, name);
        buf.putInt(extra);
        buf.putInt(controller);
        buf.putShort((short) 0); // flags (u16)
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // translation
        for (int i = 0; i < 9; i++) {
            buf.putFloat(i % 4 == 0 ? 1f : 0f); // rotation
        }
        buf.putFloat(1f); // scale
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // velocity
        indexList(buf); // properties
        buf.putInt(0); // has bounding volume (i32 bool at VER_MW)
    }

    private static void particleNodeBody(ByteBuffer buf, String name, int controller, int data) {
        avObjectBody(buf, name, -1, controller);
        buf.putInt(data);
        buf.putInt(-1); // skin
    }

    private static NifFile finish(ByteBuffer buf) {
        buf.putInt(1); // roots
        buf.putInt(0);
        buf.flip();
        byte[] data = new byte[buf.remaining()];
        buf.get(data);
        return NifFile.parse(data, "particle-test.nif");
    }

    private static ByteBuffer startStream(int records) {
        ByteBuffer buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("NetImmerse File Format\n".getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(NifStream.VER_MW);
        buf.putInt(records);
        return buf;
    }

    private static void trailingNode(ByteBuffer buf, String name) {
        sizedString(buf, "NiNode");
        avObjectBody(buf, name, -1, -1);
        indexList(buf); // children
        indexList(buf); // effects
    }

    /** Empty NiParticlesData body: no arrays present. */
    private static void minimalParticlesDataBody(ByteBuffer buf) {
        buf.putShort((short) 0); // numVertices
        boolWord(buf, false); // vertices
        boolWord(buf, false); // normals
        buf.position(buf.position() + 16); // bounding sphere
        boolWord(buf, false); // colors
        buf.putShort((short) 0); // dataFlags
        boolWord(buf, false); // has UVs
        buf.putShort((short) 0); // numParticles
        buf.putFloat(0f); // radius
        buf.putShort((short) 0); // activeCount
        boolWord(buf, false); // sizes
    }

    private static void particleInfoBody(ByteBuffer buf, float[] velocity, float[] axis,
                                         float age, float lifespan, float lastUpdate,
                                         int spawnGeneration, int code) {
        buf.putFloat(velocity[0]).putFloat(velocity[1]).putFloat(velocity[2]);
        buf.putFloat(axis[0]).putFloat(axis[1]).putFloat(axis[2]);
        buf.putFloat(age).putFloat(lifespan).putFloat(lastUpdate);
        buf.putShort((short) spawnGeneration);
        buf.putShort((short) code);
    }

    private static void controllerBody(ByteBuffer buf) {
        // NiTimeController base (controller.cpp:19-29 @ f4bec41).
        buf.putInt(91); // next
        buf.putShort((short) 0x18); // flags: BSP array at node | at vertex
        buf.putFloat(1.5f); // frequency
        buf.putFloat(0.25f); // phase
        buf.putFloat(0.5f); // timeStart
        buf.putFloat(9.5f); // timeStop
        buf.putInt(0); // target
        buf.putFloat(10f); // speed
        buf.putFloat(1.25f); // speedVariation
        buf.putFloat(2.5f); // declination
        buf.putFloat(0.25f); // declinationVariation
        buf.putFloat(3.5f); // planarAngle
        buf.putFloat(0.75f); // planarAngleVariation
        buf.putFloat(0f).putFloat(0f).putFloat(1f); // initialNormal
        buf.putFloat(1f).putFloat(0.5f).putFloat(0.25f).putFloat(0.75f); // initialColor
        buf.putFloat(4.5f); // initialSize
        buf.putFloat(1.5f); // emitStartTime
        buf.putFloat(5.5f); // emitStopTime
        buf.put((byte) 1); // resetParticleSystem (uint8)
        buf.putFloat(20.5f); // birthRate
        buf.putFloat(2.5f); // lifetime
        buf.putFloat(0.5f); // lifetimeVariation
        buf.putShort((short) 1); // emitFlags: no auto adjust
        buf.putFloat(2f).putFloat(3f).putFloat(4f); // emitterDimensions
        buf.putInt(3); // emitter (the trailing NiNode)
        buf.putShort((short) 2); // numSpawnGenerations
        buf.putFloat(0.5f); // percentageSpawned
        buf.putShort((short) 3); // spawnMultiplier
        buf.putFloat(0.125f); // spawnSpeedChaos
        buf.putFloat(0.375f); // spawnDirChaos
        buf.putShort((short) 2); // numParticles
        buf.putShort((short) 1); // numValid
        particleInfoBody(buf, new float[] {1f, 2f, 3f}, new float[] {0f, 1f, 0f},
            0.1f, 2f, 0.2f, 1, 7);
        particleInfoBody(buf, new float[] {4f, 5f, 6f}, new float[] {1f, 0f, 0f},
            0.3f, 3f, 0.4f, 0, 9);
        buf.putInt(77); // emitter modifier link
        buf.putInt(78); // modifier chain head
        buf.putInt(79); // collider chain head
        buf.put((byte) 1); // staticTargetBound (uint8)
    }

    @Test
    void parseControllerRetainsFieldsAndLinksNode() {
        // NiBSPArrayController is the same class upstream
        // (controller.hpp:162 @ f4bec41), so both names retain alike.
        for (String ctrlName : new String[] {"NiParticleSystemController", "NiBSPArrayController"}) {
            ByteBuffer buf = startStream(4);
            sizedString(buf, "NiParticles");
            particleNodeBody(buf, "fx", 1, 2);
            sizedString(buf, ctrlName);
            controllerBody(buf);
            sizedString(buf, "NiParticlesData");
            minimalParticlesDataBody(buf);
            trailingNode(buf, "emitter");

            NifFile parsed = finish(buf);
            NiParticleNode node = (NiParticleNode) parsed.records.get(0);
            assertEquals("NiParticles", node.recordName, ctrlName);
            assertTrue(node.skipMeshes, ctrlName);
            assertEquals(1, node.controller, ctrlName);
            assertEquals(2, node.data, ctrlName);
            assertEquals("emitter", ((NiAvObject) parsed.get(3)).name, ctrlName);

            NiParticleSystemController pc = (NiParticleSystemController) parsed.records.get(1);
            assertEquals(ctrlName, pc.recordName);
            assertEquals(91, pc.next);
            assertEquals(0x18, pc.flags);
            assertEquals(1.5f, pc.frequency, 1e-6f);
            assertEquals(0.25f, pc.phase, 1e-6f);
            assertEquals(0.5f, pc.timeStart, 1e-6f);
            assertEquals(9.5f, pc.timeStop, 1e-6f);
            assertEquals(0, pc.target);
            assertEquals(10f, pc.speed, 1e-6f);
            assertEquals(1.25f, pc.speedVariation, 1e-6f);
            assertEquals(2.5f, pc.declination, 1e-6f);
            assertEquals(0.25f, pc.declinationVariation, 1e-6f);
            assertEquals(3.5f, pc.planarAngle, 1e-6f);
            assertEquals(0.75f, pc.planarAngleVariation, 1e-6f);
            assertArrayEquals(new float[] {0f, 0f, 1f}, pc.initialNormal, 1e-6f);
            assertArrayEquals(new float[] {1f, 0.5f, 0.25f, 0.75f}, pc.initialColor, 1e-6f);
            assertEquals(4.5f, pc.initialSize, 1e-6f);
            assertEquals(1.5f, pc.emitStartTime, 1e-6f);
            assertEquals(5.5f, pc.emitStopTime, 1e-6f);
            assertTrue(pc.resetParticleSystem);
            assertEquals(20.5f, pc.birthRate, 1e-6f);
            assertEquals(2.5f, pc.lifetime, 1e-6f);
            assertEquals(0.5f, pc.lifetimeVariation, 1e-6f);
            assertEquals(1, pc.emitFlags);
            assertTrue(pc.noAutoAdjust());
            assertTrue(pc.emitAtVertex());
            assertArrayEquals(new float[] {2f, 3f, 4f}, pc.emitterDimensions, 1e-6f);
            assertEquals(3, pc.emitter);
            assertEquals(2, pc.numSpawnGenerations);
            assertEquals(0.5f, pc.percentageSpawned, 1e-6f);
            assertEquals(3, pc.spawnMultiplier);
            assertEquals(0.125f, pc.spawnSpeedChaos, 1e-6f);
            assertEquals(0.375f, pc.spawnDirChaos, 1e-6f);
            assertEquals(2, pc.numParticles);
            assertEquals(1, pc.numValid);
            assertEquals(2, pc.particles.size());
            NiParticleSystemController.ParticleInfo first = pc.particles.get(0);
            assertArrayEquals(new float[] {1f, 2f, 3f}, first.velocity, 1e-6f);
            assertArrayEquals(new float[] {0f, 1f, 0f}, first.rotationAxis, 1e-6f);
            assertEquals(0.1f, first.age, 1e-6f);
            assertEquals(2f, first.lifespan, 1e-6f);
            assertEquals(0.2f, first.lastUpdate, 1e-6f);
            assertEquals(1, first.spawnGeneration);
            assertEquals(7, first.code);
            NiParticleSystemController.ParticleInfo second = pc.particles.get(1);
            assertArrayEquals(new float[] {4f, 5f, 6f}, second.velocity, 1e-6f);
            assertEquals(9, second.code);
            assertEquals(77, pc.emitterModifier);
            assertEquals(78, pc.modifier);
            assertEquals(79, pc.collider);
            assertEquals(1, pc.staticTargetBound);
        }
    }

    @Test
    void parseParticleNodeKindsStayDistinctAndSkipMeshes() {
        for (String recName : new String[] {"NiParticles", "NiRotatingParticles",
                "NiAutoNormalParticles"}) {
            ByteBuffer buf = startStream(1);
            sizedString(buf, recName);
            particleNodeBody(buf, "kind", -1, 5);
            NifFile parsed = finish(buf);

            NiParticleNode node = (NiParticleNode) parsed.records.get(0);
            assertEquals(NiParticleNode.class, node.getClass(), recName);
            assertEquals(recName, node.recordName);
            assertTrue(node.skipMeshes, recName);
            assertEquals(5, node.data, recName);
            assertEquals("kind", node.name, recName);
        }
    }

    @Test
    void parseEachModifierRetainsFieldsAndStaysAligned() {
        ByteBuffer buf = startStream(8);
        // NiParticleGrowFade (particle.cpp:21-26 @ f4bec41).
        sizedString(buf, "NiParticleGrowFade");
        buf.putInt(61).putInt(51);
        buf.putFloat(0.3f).putFloat(0.8f);
        // NiGravity (particle.cpp:42-52 @ f4bec41).
        sizedString(buf, "NiGravity");
        buf.putInt(62).putInt(52);
        buf.putFloat(0.9f).putFloat(-627f).putInt(1);
        buf.putFloat(1f).putFloat(2f).putFloat(3f);
        buf.putFloat(0f).putFloat(0f).putFloat(-1f);
        // NiParticleColorModifier (particle.cpp:28-33 @ f4bec41).
        sizedString(buf, "NiParticleColorModifier");
        buf.putInt(63).putInt(53);
        buf.putInt(5);
        // NiParticleRotation (particle.cpp:100-107 @ f4bec41).
        sizedString(buf, "NiParticleRotation");
        buf.putInt(64).putInt(54);
        buf.put((byte) 1);
        buf.putFloat(0f).putFloat(1f).putFloat(0f);
        buf.putFloat(2.5f);
        // NiParticleBomb (particle.cpp:54-66 @ f4bec41).
        sizedString(buf, "NiParticleBomb");
        buf.putInt(65).putInt(55);
        buf.putFloat(10f).putFloat(1f).putFloat(50f).putFloat(0.5f);
        buf.putInt(2).putInt(1);
        buf.putFloat(4f).putFloat(5f).putFloat(6f);
        buf.putFloat(0f).putFloat(1f).putFloat(0f);
        // NiPlanarCollider (particle.cpp:68-90 @ f4bec41).
        sizedString(buf, "NiPlanarCollider");
        buf.putInt(66).putInt(56);
        buf.putFloat(0.4f);
        buf.putFloat(3f).putFloat(4f);
        buf.putFloat(7f).putFloat(8f).putFloat(9f);
        buf.putFloat(1f).putFloat(0f).putFloat(0f);
        buf.putFloat(0f).putFloat(1f).putFloat(0f);
        buf.putFloat(0f).putFloat(0f).putFloat(1f);
        buf.putFloat(12f);
        // NiSphericalCollider (particle.cpp:68-98 @ f4bec41).
        sizedString(buf, "NiSphericalCollider");
        buf.putInt(67).putInt(57);
        buf.putFloat(0.6f).putFloat(5f);
        buf.putFloat(1f).putFloat(1f).putFloat(1f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiParticleGrowFade gf = (NiParticleGrowFade) parsed.records.get(0);
        assertEquals(61, gf.next);
        assertEquals(51, gf.controller);
        assertEquals(0.3f, gf.growTime, 1e-6f);
        assertEquals(0.8f, gf.fadeTime, 1e-6f);

        NiGravity grav = (NiGravity) parsed.records.get(1);
        assertEquals(62, grav.next);
        assertEquals(52, grav.controller);
        assertEquals(0.9f, grav.decay, 1e-6f);
        assertEquals(-627f, grav.force, 1e-6f);
        assertEquals(NiGravity.FORCE_POINT, grav.type);
        assertArrayEquals(new float[] {1f, 2f, 3f}, grav.position, 1e-6f);
        assertArrayEquals(new float[] {0f, 0f, -1f}, grav.direction, 1e-6f);

        NiParticleColorModifier cm = (NiParticleColorModifier) parsed.records.get(2);
        assertEquals(63, cm.next);
        assertEquals(53, cm.controller);
        assertEquals(5, cm.data);

        NiParticleRotation rot = (NiParticleRotation) parsed.records.get(3);
        assertEquals(64, rot.next);
        assertEquals(54, rot.controller);
        assertTrue(rot.randomInitialAxis);
        assertArrayEquals(new float[] {0f, 1f, 0f}, rot.initialAxis, 1e-6f);
        assertEquals(2.5f, rot.rotationSpeed, 1e-6f);

        NiParticleBomb bomb = (NiParticleBomb) parsed.records.get(4);
        assertEquals(65, bomb.next);
        assertEquals(55, bomb.controller);
        assertEquals(10f, bomb.range, 1e-6f);
        assertEquals(1f, bomb.duration, 1e-6f);
        assertEquals(50f, bomb.strength, 1e-6f);
        assertEquals(0.5f, bomb.startTime, 1e-6f);
        assertEquals(NiParticleBomb.DECAY_EXPONENTIAL, bomb.decayType);
        assertEquals(NiParticleBomb.SYMMETRY_CYLINDRICAL, bomb.symmetryType);
        assertArrayEquals(new float[] {4f, 5f, 6f}, bomb.position, 1e-6f);
        assertArrayEquals(new float[] {0f, 1f, 0f}, bomb.direction, 1e-6f);

        NiPlanarCollider planar = (NiPlanarCollider) parsed.records.get(5);
        assertEquals(66, planar.next);
        assertEquals(56, planar.controller);
        assertEquals(0.4f, planar.bounceFactor, 1e-6f);
        assertFalse(planar.spawnOnCollision);
        assertFalse(planar.dieOnCollision);
        assertArrayEquals(new float[] {3f, 4f}, planar.extents, 1e-6f);
        assertArrayEquals(new float[] {7f, 8f, 9f}, planar.position, 1e-6f);
        assertArrayEquals(new float[] {1f, 0f, 0f}, planar.xVector, 1e-6f);
        assertArrayEquals(new float[] {0f, 1f, 0f}, planar.yVector, 1e-6f);
        assertArrayEquals(new float[] {0f, 0f, 1f}, planar.planeNormal, 1e-6f);
        assertEquals(12f, planar.planeDistance, 1e-6f);

        NiSphericalCollider spherical = (NiSphericalCollider) parsed.records.get(6);
        assertEquals(67, spherical.next);
        assertEquals(57, spherical.controller);
        assertEquals(0.6f, spherical.bounceFactor, 1e-6f);
        assertEquals(5f, spherical.radius, 1e-6f);
        assertArrayEquals(new float[] {1f, 1f, 1f}, spherical.center, 1e-6f);

        assertEquals("after", ((NiAvObject) parsed.records.get(7)).name);
    }

    @Test
    void parseParticlesDataRetainsArrays() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiParticlesData");
        buf.putShort((short) 2); // numVertices
        boolWord(buf, true);
        buf.putFloat(1f).putFloat(2f).putFloat(3f).putFloat(4f).putFloat(5f).putFloat(6f);
        boolWord(buf, true);
        buf.putFloat(0f).putFloat(0f).putFloat(1f).putFloat(0f).putFloat(1f).putFloat(0f);
        buf.position(buf.position() + 16); // bounding sphere
        boolWord(buf, true);
        buf.putFloat(1f).putFloat(0f).putFloat(0f).putFloat(1f);
        buf.putFloat(0f).putFloat(1f).putFloat(0f).putFloat(0.5f);
        buf.putShort((short) 2); // dataFlags = UV set count at VER_MW
        boolWord(buf, true); // has UVs
        buf.putFloat(0f).putFloat(0f).putFloat(0.5f).putFloat(0.5f); // UV set 1 (retained)
        buf.putFloat(9f).putFloat(9f).putFloat(8f).putFloat(8f); // UV set 2 (skipped)
        buf.putShort((short) 3); // numParticles
        buf.putFloat(2.5f); // radius
        buf.putShort((short) 2); // activeCount
        boolWord(buf, true); // sizes
        buf.putFloat(1.5f).putFloat(2.5f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiParticlesData data = (NiParticlesData) parsed.records.get(0);
        assertFalse(data instanceof NiRotatingParticlesData);
        assertEquals(2, data.numVertices);
        assertArrayEquals(new float[] {1f, 2f, 3f, 4f, 5f, 6f}, data.vertices, 1e-6f);
        assertArrayEquals(new float[] {0f, 0f, 1f, 0f, 1f, 0f}, data.normals, 1e-6f);
        assertArrayEquals(new float[] {1f, 0f, 0f, 1f, 0f, 1f, 0f, 0.5f}, data.colors, 1e-6f);
        assertArrayEquals(new float[] {0f, 0f, 0.5f, 0.5f}, data.uvs, 1e-6f);
        assertEquals(2, data.dataFlags);
        assertEquals(3, data.numParticles);
        assertArrayEquals(new float[] {2.5f}, data.radii, 1e-6f);
        assertEquals(2, data.activeCount);
        assertArrayEquals(new float[] {1.5f, 2.5f}, data.sizes, 1e-6f);
        assertEquals(0, data.rotations.length);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseRotatingParticlesDataRetainsRotations() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiRotatingParticlesData");
        buf.putShort((short) 2); // numVertices
        boolWord(buf, false); // vertices
        boolWord(buf, false); // normals
        buf.position(buf.position() + 16); // bounding sphere
        boolWord(buf, false); // colors
        buf.putShort((short) 0); // dataFlags
        boolWord(buf, false); // has UVs
        buf.putShort((short) 1); // numParticles
        buf.putFloat(1f); // radius
        buf.putShort((short) 1); // activeCount
        boolWord(buf, false); // sizes
        boolWord(buf, true); // rotations (rotating data only)
        buf.putFloat(1f).putFloat(0f).putFloat(0f).putFloat(0f);
        buf.putFloat(0f).putFloat(1f).putFloat(0f).putFloat(0f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiRotatingParticlesData data = (NiRotatingParticlesData) parsed.records.get(0);
        assertEquals("NiRotatingParticlesData", data.recordName);
        assertArrayEquals(new float[] {1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f}, data.rotations, 1e-6f);
        assertEquals(0, data.vertices.length);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    /** NiPSysModifier + NiPSysEmitter body at VER_MW (no radiusVariation). */
    private static void psysEmitterBody(ByteBuffer buf, String name, int target, boolean active,
                                        float speed, float lifespan) {
        sizedString(buf, name);
        buf.putInt(1000); // order: Emitter
        buf.putInt(target);
        boolWord(buf, active);
        buf.putFloat(speed).putFloat(0.5f);
        buf.putFloat(0.25f).putFloat(0.05f);
        buf.putFloat(1.5f).putFloat(0.15f);
        buf.putFloat(1f).putFloat(0.5f).putFloat(0.25f).putFloat(1f); // initialColor
        buf.putFloat(2.5f); // initialRadius
        buf.putFloat(lifespan).putFloat(0.75f);
    }

    @Test
    void parsePSysEmittersRetainFieldsAndStayAligned() {
        ByteBuffer buf = startStream(6);
        sizedString(buf, "NiPSysBoxEmitter");
        psysEmitterBody(buf, "box", -1, true, 5f, 3f);
        buf.putFloat(7f).putFloat(8f).putFloat(9f); // width, height, depth
        sizedString(buf, "NiPSysCylinderEmitter");
        psysEmitterBody(buf, "cyl", -1, true, 6f, 4f);
        buf.putFloat(6f).putFloat(11f); // radius, height
        sizedString(buf, "NiPSysSphereEmitter");
        psysEmitterBody(buf, "sph", -1, true, 7f, 5f);
        buf.putFloat(4.5f); // radius
        sizedString(buf, "NiPSysMeshEmitter");
        psysEmitterBody(buf, "mesh", 78, false, 8f, 6f);
        indexList(buf, 9, 10); // emitterMeshes
        buf.putInt(2).putInt(1); // initialVelocityType, emissionType
        buf.putFloat(0f).putFloat(0f).putFloat(1f); // emissionAxis
        sizedString(buf, "BSPSysArrayEmitter");
        psysEmitterBody(buf, "bsarray", -1, true, 9f, 7f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiPSysBoxEmitter box = (NiPSysBoxEmitter) parsed.records.get(0);
        assertEquals("box", box.name);
        assertEquals(1000, box.order);
        assertEquals(-1, box.target);
        assertTrue(box.active);
        assertEquals(5f, box.speed, 1e-6f);
        assertEquals(0.5f, box.speedVariation, 1e-6f);
        assertEquals(0.25f, box.declination, 1e-6f);
        assertEquals(1.5f, box.planarAngle, 1e-6f);
        assertArrayEquals(new float[] {1f, 0.5f, 0.25f, 1f}, box.initialColor, 1e-6f);
        assertEquals(2.5f, box.initialRadius, 1e-6f);
        assertEquals(0f, box.radiusVariation, 1e-6f); // gated >= 10.4.0.1, absent at VER_MW
        assertEquals(3f, box.lifespan, 1e-6f);
        assertEquals(0.75f, box.lifespanVariation, 1e-6f);
        assertEquals(-1, box.emitterObject); // gated >= 10.1.0.0, absent at VER_MW
        assertEquals(7f, box.width, 1e-6f);
        assertEquals(8f, box.height, 1e-6f);
        assertEquals(9f, box.depth, 1e-6f);

        NiPSysCylinderEmitter cyl = (NiPSysCylinderEmitter) parsed.records.get(1);
        assertEquals("cyl", cyl.name);
        assertEquals(6f, cyl.radius, 1e-6f);
        assertEquals(11f, cyl.height, 1e-6f);

        NiPSysSphereEmitter sph = (NiPSysSphereEmitter) parsed.records.get(2);
        assertEquals("sph", sph.name);
        assertEquals(4.5f, sph.radius, 1e-6f);

        NiPSysMeshEmitter mesh = (NiPSysMeshEmitter) parsed.records.get(3);
        assertEquals("mesh", mesh.name);
        assertEquals(78, mesh.target);
        assertFalse(mesh.active);
        assertEquals(8f, mesh.speed, 1e-6f);
        assertEquals(List.of(9, 10), mesh.emitterMeshes);
        assertEquals(2, mesh.initialVelocityType);
        assertEquals(1, mesh.emissionType);
        assertArrayEquals(new float[] {0f, 0f, 1f}, mesh.emissionAxis, 1e-6f);

        // BSPSysArrayEmitter constructs the plain volume emitter
        // upstream (niffile.cpp:369 @ f4bec41): no dimension floats.
        NiPSysVolumeEmitter bs = (NiPSysVolumeEmitter) parsed.records.get(4);
        assertEquals(NiPSysVolumeEmitter.class, bs.getClass());
        assertEquals("bsarray", bs.name);
        assertEquals(9f, bs.speed, 1e-6f);
        assertEquals(7f, bs.lifespan, 1e-6f);

        assertEquals("after", ((NiAvObject) parsed.records.get(5)).name);
    }

    private static void colorKey(ByteBuffer buf, float time, float r, float g, float b, float a) {
        buf.putFloat(time);
        buf.putFloat(r).putFloat(g).putFloat(b).putFloat(a);
    }

    @Test
    void parseColorDataRetainsLinearKeysInOrder() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(3); // count
        buf.putInt(NifKeyMap.LINEAR);
        colorKey(buf, 0f, 1f, 0f, 0f, 1f);
        colorKey(buf, 0.5f, 0f, 1f, 0.5f, 0.75f);
        colorKey(buf, 1.5f, 0.25f, 0.5f, 1f, 0f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals("NiColorData", data.recordName);
        assertEquals(NifKeyMap.LINEAR, data.keyMap.interpolation);
        assertEquals(4, data.keyMap.stride);
        assertFalse(data.keyMap.empty());
        assertArrayEquals(new float[] {0f, 0.5f, 1.5f}, data.keyMap.times, 1e-6f);
        assertArrayEquals(new float[] {
            1f, 0f, 0f, 1f, 0f, 1f, 0.5f, 0.75f, 0.25f, 0.5f, 1f, 0f},
            data.keyMap.values, 1e-6f);
        assertEquals(0, data.keyMap.inTan.length);
        assertEquals(0, data.keyMap.outTan.length);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataRetainsSingleConstantKey() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(1);
        buf.putInt(NifKeyMap.CONSTANT);
        colorKey(buf, 0.25f, 0.2f, 0.4f, 0.6f, 0.8f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(NifKeyMap.CONSTANT, data.keyMap.interpolation);
        assertArrayEquals(new float[] {0.25f}, data.keyMap.times, 1e-6f);
        assertArrayEquals(new float[] {0.2f, 0.4f, 0.6f, 0.8f}, data.keyMap.values, 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataRetainsQuadraticTangents() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(1);
        buf.putInt(NifKeyMap.QUADRATIC);
        colorKey(buf, 0.25f, 1f, 0f, 0f, 1f); // time + value
        buf.putFloat(0.1f).putFloat(0.2f).putFloat(0.3f).putFloat(0.4f); // in-tangent
        buf.putFloat(0.5f).putFloat(0.6f).putFloat(0.7f).putFloat(0.8f); // out-tangent
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(NifKeyMap.QUADRATIC, data.keyMap.interpolation);
        assertArrayEquals(new float[] {0.25f}, data.keyMap.times, 1e-6f);
        assertArrayEquals(new float[] {1f, 0f, 0f, 1f}, data.keyMap.values, 1e-6f);
        assertArrayEquals(new float[] {0.1f, 0.2f, 0.3f, 0.4f}, data.keyMap.inTan, 1e-6f);
        assertArrayEquals(new float[] {0.5f, 0.6f, 0.7f, 0.8f}, data.keyMap.outTan, 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataGeneratesTcbTangents() {
        // TCB params all 0 give A=B=C=D=1 (nifkey.hpp:165-168 @ f4bec41),
        // so each generated tangent is the neighbour delta * 1.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(2);
        buf.putInt(NifKeyMap.TCB);
        colorKey(buf, 0f, 0f, 0f, 0f, 0f);
        buf.putFloat(0f).putFloat(0f).putFloat(0f); // tension, continuity, bias
        colorKey(buf, 1f, 1f, 0.5f, 0.25f, 1f);
        buf.putFloat(0f).putFloat(0f).putFloat(0f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        float[] both = {1f, 0.5f, 0.25f, 1f, 1f, 0.5f, 0.25f, 1f}; // delta for both keys
        assertEquals(NifKeyMap.TCB, data.keyMap.interpolation);
        assertArrayEquals(new float[] {0f, 1f}, data.keyMap.times, 1e-6f);
        assertArrayEquals(new float[] {0f, 0f, 0f, 0f, 1f, 0.5f, 0.25f, 1f},
            data.keyMap.values, 1e-6f);
        assertArrayEquals(both, data.keyMap.inTan, 1e-6f);
        assertArrayEquals(both, data.keyMap.outTan, 1e-6f);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataEmptyCurveRetainsNothing() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(0); // count 0: no interpolation word follows (nifkey.hpp:82-83)
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(0, data.keyMap.interpolation);
        assertTrue(data.keyMap.empty());
        assertEquals(0, data.keyMap.values.length);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseWithoutColorDataLeavesModifierDangling() {
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiParticleColorModifier");
        buf.putInt(-1).putInt(51); // next, controller
        buf.putInt(-1); // data: no NiColorData record in this file
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiParticleColorModifier cm = (NiParticleColorModifier) parsed.records.get(0);
        assertEquals(-1, cm.data);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
        for (NifRecord rec : parsed.records) {
            assertFalse(rec instanceof NiColorData);
        }
    }

    @Test
    void parseColorDataUnknownInterpolationFailsOpen() {
        // Upstream throws here (nifkey.hpp:115-119 @ f4bec41); the Java
        // reader fails open to an empty map. The fixture lays the keys
        // out as plain pairs, which the best-effort resync skips.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(2);
        buf.putInt(99);
        colorKey(buf, 0f, 1f, 1f, 1f, 1f);
        colorKey(buf, 1f, 0f, 0f, 0f, 0f);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(99, data.keyMap.interpolation);
        assertTrue(data.keyMap.empty());
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataTruncatedCurveFailsOpen() {
        // Claimed count cannot fit in the remaining stream and the
        // fixture carries no key bytes, so the reader consumes nothing
        // past the interpolation word and the next record stays aligned.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(100000);
        buf.putInt(NifKeyMap.LINEAR);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(NifKeyMap.LINEAR, data.keyMap.interpolation);
        assertTrue(data.keyMap.empty());
        assertEquals(0, data.keyMap.values.length);
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    @Test
    void parseColorDataXyzFailsOpen() {
        // XYZ reads no keys upstream (nifkey.hpp:106-114 @ f4bec41).
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(2);
        buf.putInt(NifKeyMap.XYZ);
        trailingNode(buf, "after");

        NifFile parsed = finish(buf);
        NiColorData data = (NiColorData) parsed.records.get(0);
        assertEquals(NifKeyMap.XYZ, data.keyMap.interpolation);
        assertTrue(data.keyMap.empty());
        assertEquals("after", ((NiAvObject) parsed.records.get(1)).name);
    }

    // ---- Colour-key playback (ParticleColorAffector,
    // particle.cpp:269-279 @ f4bec41, over ValueInterpolator,
    // controller.hpp:96-160 @ f4bec41) ----

    private static NifKeyMap colorMap(int interpolation, float[] times, float[] values) {
        return colorMap(interpolation, times, values, new float[0], new float[0]);
    }

    private static NifKeyMap colorMap(int interpolation, float[] times, float[] values,
                                      float[] inTan, float[] outTan) {
        NifKeyMap map = new NifKeyMap();
        map.interpolation = interpolation;
        map.stride = 4;
        map.times = times;
        map.values = values;
        map.inTan = inTan;
        map.outTan = outTan;
        return map;
    }

    @Test
    void interpVec4LinearMidpointClampsAndSplitsAlpha() {
        // (1,0,0,0.2) -> (0,1,0.5,0.8) over [0,1]: plain lerp per channel.
        NifKeyMap map = colorMap(NifKeyMap.LINEAR, new float[] {0f, 1f},
            new float[] {1f, 0f, 0f, 0.2f, 0f, 1f, 0.5f, 0.8f});
        float[] out = new float[4];
        map.interpVec4(0.5f, out);
        assertArrayEquals(new float[] {0.5f, 0.5f, 0.25f, 0.5f}, out, 1e-6f);
        map.interpVec4(0.25f, out);
        assertArrayEquals(new float[] {0.75f, 0.25f, 0.125f, 0.35f}, out, 1e-6f);
        // Out-of-range clamps to the end keys (controller.hpp:103,125).
        map.interpVec4(-1f, out);
        assertArrayEquals(new float[] {1f, 0f, 0f, 0.2f}, out, 0f);
        map.interpVec4(2f, out);
        assertArrayEquals(new float[] {0f, 1f, 0.5f, 0.8f}, out, 0f);
    }

    @Test
    void interpVec4ConstantHoldsNearerKey() {
        // CONSTANT: fraction > 0.5 picks the high key (controller.hpp:138).
        NifKeyMap map = colorMap(NifKeyMap.CONSTANT, new float[] {0f, 1f},
            new float[] {1f, 0f, 0f, 1f, 0f, 0f, 1f, 0.5f});
        float[] out = new float[4];
        map.interpVec4(0.49f, out);
        assertArrayEquals(new float[] {1f, 0f, 0f, 1f}, out, 0f);
        map.interpVec4(0.5f, out);
        assertArrayEquals(new float[] {1f, 0f, 0f, 1f}, out, 0f);
        map.interpVec4(0.51f, out);
        assertArrayEquals(new float[] {0f, 0f, 1f, 0.5f}, out, 0f);
        map.interpVec4(1f, out);
        assertArrayEquals(new float[] {0f, 0f, 1f, 0.5f}, out, 0f);
    }

    @Test
    void interpVec4QuadraticHermiteSpotValues() {
        // Every channel: 0 -> 1 over [0,1], outTan(0)=1, inTan(1)=0.
        // Hermite (controller.hpp:148-155): f = v0*b1 + v1*b2 + out0*b3 + in1*b4
        // t=0.5: b=(0.5,0.5,0.125,-0.125) -> 0.5 + 0.125 = 0.625.
        // t=0.25: b=(0.84375,0.15625,0.140625,-0.046875) -> 0.15625+0.140625 = 0.296875.
        NifKeyMap map = colorMap(NifKeyMap.QUADRATIC, new float[] {0f, 1f},
            new float[] {0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f},
            new float[] {0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f},
            new float[] {1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f});
        float[] out = new float[4];
        map.interpVec4(0.5f, out);
        assertArrayEquals(new float[] {0.625f, 0.625f, 0.625f, 0.625f}, out, 1e-6f);
        map.interpVec4(0.25f, out);
        assertArrayEquals(new float[] {0.296875f, 0.296875f, 0.296875f, 0.296875f}, out, 1e-6f);
    }

    @Test
    void interpVec4TcbHermiteSpotValue() {
        // TCB plays the same Hermite spline over its generated tangents
        // (controller.hpp:139-140); hand-set tangents as in the Quadratic
        // case so the value differs from LINEAR (0.5 at the midpoint).
        NifKeyMap map = colorMap(NifKeyMap.TCB, new float[] {0f, 1f},
            new float[] {0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f},
            new float[] {0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f},
            new float[] {1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f});
        float[] out = new float[4];
        map.interpVec4(0.5f, out);
        assertArrayEquals(new float[] {0.625f, 0.625f, 0.625f, 0.625f}, out, 1e-6f);
    }

    @Test
    void parsedTcbCurvePlaysGeneratedTangents() {
        // Keys (0,0,0,0)@0, (1,1,1,1)@1, (1,1,1,1)@2, TCB params all 0
        // (A=B=C=D=1, nifkey.hpp:165-168 @ f4bec41). Generated tangents:
        // key0 out=1, key1 in=out=0.5, key2 = 0 (nifkey.hpp:177-203).
        // Segment [0,1] at t=0.5: 0.5 + 1*0.125 + 0.5*(-0.125) = 0.5625.
        ByteBuffer buf = startStream(2);
        sizedString(buf, "NiColorData");
        buf.putInt(3);
        buf.putInt(NifKeyMap.TCB);
        colorKey(buf, 0f, 0f, 0f, 0f, 0f);
        buf.putFloat(0f).putFloat(0f).putFloat(0f);
        colorKey(buf, 1f, 1f, 1f, 1f, 1f);
        buf.putFloat(0f).putFloat(0f).putFloat(0f);
        colorKey(buf, 2f, 1f, 1f, 1f, 1f);
        buf.putFloat(0f).putFloat(0f).putFloat(0f);
        trailingNode(buf, "after");

        NiColorData data = (NiColorData) finish(buf).records.get(0);
        float[] out = new float[4];
        data.keyMap.interpVec4(0.5f, out);
        assertArrayEquals(new float[] {0.5625f, 0.5625f, 0.5625f, 0.5625f}, out, 1e-6f);
    }

    private static NifParticleRules.Definition pointDefWithColor(float[] initial) {
        NifParticleRules.Definition def = NifParticleRules.point(
            0f, 1f, 0f, 10f, 100f, 100f, initial[0], initial[1], initial[2], initial[3]);
        return def;
    }

    @Test
    void colorAtHonorsCurveAndAgeFraction() {
        // time = age/life (particle.cpp:272); alpha interpolates into
        // out[3], the slot the player writes as vertex alpha upstream
        // of the alpha-range split (particle.cpp:274-278).
        NifParticleRules.Definition def = pointDefWithColor(new float[] {0.2f, 0.4f, 0.6f, 0.8f});
        def.colorKeys = colorMap(NifKeyMap.LINEAR, new float[] {0f, 1f},
            new float[] {1f, 0f, 0f, 0.2f, 0f, 1f, 0.5f, 0.8f});
        float[] out = new float[4];
        NifParticleRules.colorAt(def, 1f, 2f, out); // t = 0.5
        assertArrayEquals(new float[] {0.5f, 0.5f, 0.25f, 0.5f}, out, 1e-6f);
        NifParticleRules.colorAt(def, 2f, 2f, out); // t = 1: last key
        assertArrayEquals(new float[] {0f, 1f, 0.5f, 0.8f}, out, 0f);
    }

    @Test
    void colorAtEmptyOrZeroLifeFallsBackToInitialColor() {
        float[] initial = {0.2f, 0.4f, 0.6f, 0.8f};
        float[] out = new float[4];

        NifParticleRules.Definition noCurve = pointDefWithColor(initial);
        NifParticleRules.colorAt(noCurve, 0.5f, 1f, out);
        assertArrayEquals(initial, out, 0f);

        NifParticleRules.Definition emptyCurve = pointDefWithColor(initial);
        emptyCurve.colorKeys = colorMap(NifKeyMap.LINEAR, new float[0], new float[0]);
        NifParticleRules.colorAt(emptyCurve, 0.5f, 1f, out);
        assertArrayEquals(initial, out, 0f);

        NifParticleRules.Definition curve = pointDefWithColor(initial);
        curve.colorKeys = colorMap(NifKeyMap.LINEAR, new float[] {0f, 1f},
            new float[] {1f, 0f, 0f, 1f, 0f, 1f, 0f, 1f});
        NifParticleRules.colorAt(curve, 0.5f, 0f, out); // life 0: no fraction
        assertArrayEquals(initial, out, 0f);
    }

    /** Hand-built node/controller/modifier records; colorDataIndex -1 = no NiColorData record. */
    private static List<NifRecord> bindRecords(int modifierData, NiColorData colorData) {
        NiParticleNode node = new NiParticleNode();
        node.controller = 1;
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.modifier = 2;
        ctrl.initialColor[0] = 0.2f;
        ctrl.initialColor[1] = 0.4f;
        ctrl.initialColor[2] = 0.6f;
        ctrl.initialColor[3] = 0.8f;
        NiParticleColorModifier mod = new NiParticleColorModifier();
        mod.next = -1;
        mod.data = modifierData;
        List<NifRecord> records = new ArrayList<>(List.of(node, ctrl, mod));
        if (colorData != null) {
            records.add(colorData);
        }
        return records;
    }

    @Test
    void bindResolvesColorCurveAndPlaysIt() {
        NiColorData colorData = new NiColorData();
        colorData.keyMap = colorMap(NifKeyMap.LINEAR, new float[] {0f, 1f},
            new float[] {1f, 0f, 0f, 1f, 0f, 1f, 0.5f, 0f});
        List<NifRecord> records = bindRecords(3, colorData);
        NifParticleRules.Definition def = NifParticleRules.bind(records, (NiParticleNode) records.get(0));
        assertNotNull(def);
        assertEquals(3, def.colorModifierData);
        assertNotNull(def.colorKeys);
        assertArrayEquals(new float[] {0f, 1f}, def.colorKeyTimes, 0f);
        assertArrayEquals(new float[] {1f, 0f, 0f, 1f, 0f, 1f, 0.5f, 0f}, def.colorKeyColors, 0f);
        assertNotSame(colorData.keyMap.times, def.colorKeyTimes);

        float[] out = new float[4];
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertArrayEquals(new float[] {0.5f, 0.5f, 0.25f, 0.5f}, out, 1e-6f);
    }

    @Test
    void bindQuadraticCurvePlaysHermiteThroughColorAt() {
        NiColorData colorData = new NiColorData();
        colorData.keyMap = colorMap(NifKeyMap.QUADRATIC, new float[] {0f, 1f},
            new float[] {0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f},
            new float[] {0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f},
            new float[] {1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f});
        List<NifRecord> records = bindRecords(3, colorData);
        NifParticleRules.Definition def = NifParticleRules.bind(records, (NiParticleNode) records.get(0));
        assertNotNull(def);
        float[] out = new float[4];
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertArrayEquals(new float[] {0.625f, 0.625f, 0.625f, 0.625f}, out, 1e-6f);
    }

    @Test
    void bindColorCurveFailsOpen() {
        float[] initial = {0.2f, 0.4f, 0.6f, 0.8f};
        float[] out = new float[4];

        // Dangling index past the record list.
        List<NifRecord> dangling = bindRecords(99, null);
        NifParticleRules.Definition def = NifParticleRules.bind(dangling, (NiParticleNode) dangling.get(0));
        assertNotNull(def);
        assertNull(def.colorKeys);
        assertNull(def.colorKeyTimes);
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertArrayEquals(initial, out, 0f);

        // Index resolves to a non-NiColorData record (the node itself).
        List<NifRecord> wrongType = bindRecords(0, null);
        def = NifParticleRules.bind(wrongType, (NiParticleNode) wrongType.get(0));
        assertNotNull(def);
        assertNull(def.colorKeys);
        assertNull(def.colorKeyTimes);
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertArrayEquals(initial, out, 0f);

        // NiColorData present but its curve is empty (count 0 / truncated).
        NiColorData empty = new NiColorData();
        empty.keyMap = new NifKeyMap();
        List<NifRecord> emptyRecs = bindRecords(3, empty);
        def = NifParticleRules.bind(emptyRecs, (NiParticleNode) emptyRecs.get(0));
        assertNotNull(def);
        assertNull(def.colorKeys);
        assertNull(def.colorKeyTimes);
        NifParticleRules.colorAt(def, 0.5f, 1f, out);
        assertArrayEquals(initial, out, 0f);
    }
}


