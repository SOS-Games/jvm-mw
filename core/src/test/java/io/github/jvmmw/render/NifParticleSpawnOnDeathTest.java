package io.github.jvmmw.render;

import io.github.jvmmw.nif.NiParticleSystemController;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Spawn-on-death generation fields: retained verbatim, never played.
 *
 * <p>Premise check @ f4bec41: upstream parses the controller fields
 * (components/nif/controller.cpp:209-213) and each stored particle's
 * generation (components/nif/controller.cpp:176), but the loader
 * never reads them (handleParticleEmitter,
 * components/nifosg/nifloader.cpp:1296-1338; handleParticlePrograms,
 * :1171-1236; ParticleSystemController,
 * components/nifosg/controller.cpp:588-613). The PSys
 * NiPSysAgeDeathModifier record (components/nif/particle.cpp:286-292)
 * is Gamebryo material with no loader handler and no VER_MW presence.
 * So the pin-faithful playback decision is: spawn nothing. These
 * tests pin retention from the retained records into the definition
 * (hand values matching the NifParticleTest stream) and the fail-open
 * zero defaults when no controller data supplies the fields.
 */
class NifParticleSpawnOnDeathTest {

    @Test
    void fromControllerRetainsSpawnGenerationFieldsVerbatim() {
        NiParticleSystemController ctrl = new NiParticleSystemController();
        ctrl.numSpawnGenerations = 2;
        ctrl.percentageSpawned = 0.5f;
        ctrl.spawnMultiplier = 3;
        ctrl.spawnSpeedChaos = 0.125f;
        ctrl.spawnDirChaos = 0.375f;
        NiParticleSystemController.ParticleInfo info =
            new NiParticleSystemController.ParticleInfo();
        info.spawnGeneration = 1;
        ctrl.particles.add(info);

        NifParticleRules.Definition def = NifParticleRules.fromController(ctrl, null);

        assertEquals(2, def.numSpawnGenerations);
        assertEquals(0.5f, def.percentageSpawned, 1e-6f);
        assertEquals(3, def.spawnMultiplier);
        assertEquals(0.125f, def.spawnSpeedChaos, 1e-6f);
        assertEquals(0.375f, def.spawnDirChaos, 1e-6f);
        assertEquals(1, def.storedParticles.get(0).spawnGeneration);
    }

    @Test
    void pointDefinitionsDefaultToNoSpawnGenerations() {
        NifParticleRules.Definition def =
            NifParticleRules.point(0f, 1f, 0f, 10f, 100f, 100f, 1f, 1f, 1f, 1f);

        assertEquals(0, def.numSpawnGenerations);
        assertEquals(0f, def.percentageSpawned, 0f);
        assertEquals(0, def.spawnMultiplier);
        assertEquals(0f, def.spawnSpeedChaos, 0f);
        assertEquals(0f, def.spawnDirChaos, 0f);
    }

    @Test
    void emptyControllerResolvesToZeroGenerations() {
        NifParticleRules.Definition def =
            NifParticleRules.fromController(new NiParticleSystemController(), null);

        assertEquals(0, def.numSpawnGenerations);
        assertEquals(0f, def.percentageSpawned, 0f);
        assertEquals(0, def.spawnMultiplier);
        assertEquals(0f, def.spawnSpeedChaos, 0f);
        assertEquals(0f, def.spawnDirChaos, 0f);
    }
}
