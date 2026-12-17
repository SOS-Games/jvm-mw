package io.github.jvmmw.render;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.SharedLibraryLoader;
import io.github.sosgames.engine.threed.Frustum;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/** Engine Frustum decisions match libGDX boundsInFrustum over a third-person pitch sweep. */
public class FrustumEquivalenceTest {
    @BeforeAll
    static void natives() {
        new SharedLibraryLoader().load("gdx");
    }

    @Test
    public void pitchSweepMatchesLibgdx() {
        PerspectiveCamera cam = new PerspectiveCamera(50f, 1920, 1080);
        cam.near = 1f;
        cam.far = 100000f;
        Frustum engine = new Frustum();
        BoundingBox bb = new BoundingBox();
        // Character at origin, feet y=0. Boxes: legs, torso, head, whole body.
        float[][] boxes = {
            {-20, 0, -20, 20, 85, 20},
            {-25, 80, -25, 25, 135, 25},
            {-15, 130, -15, 15, 180, 15},
            {-30, 0, -30, 30, 185, 30},
        };
        String[] names = {"legs", "torso", "head", "whole"};
        StringBuilder out = new StringBuilder();
        Vector3 dir = new Vector3();
        // tmpHead = eye (feet+96) minus 12
        for (float yawDeg : new float[] {0f, 37f, 180f, 271f}) {
            for (int pitch = -85; pitch <= 85; pitch++) {
                float radYaw = (float) Math.toRadians(yawDeg);
                float radPitch = (float) Math.toRadians(pitch);
                float cp = (float) Math.cos(radPitch);
                dir.set(cp * (float) Math.sin(radYaw), (float) Math.sin(radPitch), cp * (float) Math.cos(radYaw));
                float dist = 256f;
                cam.position.set(0f - dir.x * dist, 84f - dir.y * dist + dist * 0.22f, 0f - dir.z * dist);
                cam.lookAt(dir.x * 128f, 84f + dir.y * 128f, dir.z * 128f);
                cam.up.set(0, 1, 0);
                cam.update();
                engine.set(cam.combined.val);
                for (int i = 0; i < boxes.length; i++) {
                    float[] b = boxes[i];
                    bb.set(new Vector3(b[0], b[1], b[2]), new Vector3(b[3], b[4], b[5]));
                    boolean lib = cam.frustum.boundsInFrustum(bb);
                    boolean eng = engine.intersectsAabb(b[0], b[1], b[2], b[3], b[4], b[5]);
                    if (lib != eng) {
                        out.append("yaw=").append(yawDeg).append(" pitch=").append(pitch)
                            .append(' ').append(names[i])
                            .append(" lib=").append(lib).append(" eng=").append(eng).append('\n');
                    }
                }
            }
        }
        if (out.length() > 0) {
            fail("mismatches:\n" + out);
        }
    }
}
