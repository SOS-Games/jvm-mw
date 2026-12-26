package io.github.jvmmw.render;

import io.github.jvmmw.esm.EsmMagicEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Impact-sound forwarding mirrors burst forwarding: one sink call
// per forwardBurst at the GL hit point with the slot element and
// effect lines, fired even with no bursts wired. A null sink keeps
// the pre-hook behaviour (no call, no throw). Headless like
// ProjectilePoolFxTest: forwardBurst on a bare slot touches no GL
// (the bursts pool spawns GL-free until attached).
class ProjectilePoolImpactSoundTest {
    private static final class RecordingSink implements ProjectilePool.ImpactSoundSink {
        int calls;
        float px;
        float py;
        float pz;
        int element;
        EsmMagicEffect[] mgefs;

        @Override
        public void onImpact(float px, float py, float pz, int element, EsmMagicEffect[] mgefs) {
            calls++;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.element = element;
            this.mgefs = mgefs;
        }
    }

    private static ProjectilePool.Slot slotAt(float px, float py, float pz, int element,
                                              EsmMagicEffect[] mgefs) {
        ProjectilePool.Slot slot = new ProjectilePool.Slot();
        slot.px = px;
        slot.py = py;
        slot.pz = pz;
        slot.element = element;
        slot.mgefs = mgefs;
        return slot;
    }

    @Test
    void sinkFiresOncePerForwardBurstWithHitData() {
        EsmMagicEffect fire = new EsmMagicEffect();
        fire.hitSound = "fire hit";
        EsmMagicEffect[] mgefs = {fire};
        ProjectilePool pool = new ProjectilePool();
        RecordingSink sink = new RecordingSink();
        pool.setImpactSoundSink(sink);
        ProjectilePool.Slot slot = slotAt(11f, 22f, 33f, 0, mgefs);

        pool.forwardBurst(slot);

        assertEquals(1, sink.calls);
        assertEquals(11f, sink.px, 1e-6f);
        assertEquals(22f, sink.py, 1e-6f);
        assertEquals(33f, sink.pz, 1e-6f);
        assertEquals(0, sink.element);
        assertSame(mgefs, sink.mgefs);
        assertSame(fire, sink.mgefs[0]);

        pool.forwardBurst(slot);
        assertEquals(2, sink.calls);
    }

    @Test
    void sinkFiresAlongsideWiredBursts() {
        ProjectilePool pool = new ProjectilePool();
        ParticleBursts bursts = new ParticleBursts();
        pool.setBursts(bursts);
        RecordingSink sink = new RecordingSink();
        pool.setImpactSoundSink(sink);

        pool.forwardBurst(slotAt(-5f, 6f, -7f, 2, null));

        assertEquals(1, sink.calls);
        assertEquals(-5f, sink.px, 1e-6f);
        assertEquals(6f, sink.py, 1e-6f);
        assertEquals(-7f, sink.pz, 1e-6f);
        assertEquals(2, sink.element);
        assertNull(sink.mgefs);
        assertTrue(bursts.liveParticleCount() > 0);
    }

    @Test
    void nullSinkIsNoOp() {
        ProjectilePool pool = new ProjectilePool();
        // Never wired: forwarding stays silent and never throws,
        // with or without bursts wired.
        pool.forwardBurst(slotAt(1f, 2f, 3f, 4, null));
        pool.setBursts(new ParticleBursts());
        pool.forwardBurst(slotAt(1f, 2f, 3f, 4, null));

        // Wired then cleared: silent again.
        RecordingSink sink = new RecordingSink();
        pool.setImpactSoundSink(sink);
        pool.setImpactSoundSink(null);
        pool.forwardBurst(slotAt(1f, 2f, 3f, 4, null));
        assertEquals(0, sink.calls);
    }
}
