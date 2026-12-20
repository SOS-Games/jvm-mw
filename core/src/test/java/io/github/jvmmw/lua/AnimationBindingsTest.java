package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Animation table (animationbindings.cpp @ f4bec41) over fake callbacks. */
class AnimationBindingsTest {
    private int counter;
    private final List<String> calls = new ArrayList<>();

    private final AnimationBindings.Callbacks fake = new AnimationBindings.Callbacks() {
        @Override public boolean hasAnimation(long h) { return h == 1; }
        @Override public boolean isEnabled(long h) { return h == 1; }
        @Override public double textKeyTime(long h, String k) { return "idle".equals(k) ? 2.5 : -1; }
        @Override public boolean isLooping(long h, String g) { return "idle".equals(g); }
        @Override public void playQueued(long h, String g, long loops, double speed,
                                         String start, String stop, boolean force) {
            calls.add("queued:" + g + ":" + loops + ":" + speed + ":" + start + ":" + stop + ":" + force);
        }
        @Override public void playBlended(long h, String g, long loops, int[] priorities, int mask,
                                          boolean autoDisable, double speed, String start, String stop,
                                          double startPoint, boolean forceLoop) {
            calls.add("blended:" + g + ":" + loops + ":" + Arrays.toString(priorities) + ":" + mask
                    + ":" + autoDisable + ":" + startPoint + ":" + forceLoop);
        }
    };

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new AnimationBindings(fake).register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    @Test
    void constantsMatchOpenMwEnums() {
        // BlendMask_All = 1 | 2 | 4 | 8 = 15 (blendmask.hpp:17).
        assertEquals(15L, ((Number) eval("return openmw.animation.BLEND_MASK.All").get(0)).longValue());
        // Priority_Scripted is the 14th declared value: 0-based 13 (character.hpp:30-43).
        assertEquals(13L, ((Number) eval("return openmw.animation.PRIORITY.Scripted").get(0)).longValue());
        assertEquals(3L, ((Number) eval("return openmw.animation.BONE_GROUP.RightArm").get(0)).longValue());
    }

    @Test
    void negativeTimesAreNil() {
        // animationbindings.cpp:140-142 and 149-151.
        assertNull(eval("return openmw.animation.getTextKeyTime({handle=1}, 'nope')").get(0));
        assertEquals(2.5, ((Number) eval("return openmw.animation.getTextKeyTime({handle=1}, 'idle')")
                .get(0)).doubleValue(), 1e-9);
    }

    @Test
    void disabledAndMissingAnimationThrow() {
        // animationbindings.cpp:24-31 and 33-50.
        LuaScriptException disabled = assertThrows(LuaScriptException.class,
                () -> eval("openmw.animation.cancel({handle=2}, 'idle')"));
        assertTrue(disabled.getMessage().contains("Can't use a disabled object"), disabled.getMessage());
        LuaScriptException noAnim = assertThrows(LuaScriptException.class,
                () -> eval("openmw.animation.isPlaying({handle=9}, 'idle')"));
        assertTrue(noAnim.getMessage().contains("Object has no animation"), noAnim.getMessage());
    }

    @Test
    void playQueuedDefaults() {
        // No options: loops = int max 2147483647 (animationbindings.cpp:210-211).
        eval("openmw.animation.playQueued({handle=1}, 'idle')");
        // Options table: loops defaults to uint32 max = 4294967295 (199).
        eval("openmw.animation.playQueued({handle=1}, 'idle', {})");
        assertEquals(List.of(
                "queued:idle:2147483647:1.0:start:stop:false",
                "queued:idle:4294967295:1.0:start:stop:false"), calls);
    }

    @Test
    void playBlendedLowercasesGroupAndDefaults() {
        // Group lower-cased (225); loops 0, priorities all Default 0,
        // blendMask All 15, autoDisable true, startPoint 0; forceLoop becomes
        // true because the fake reports idle as looping (229).
        eval("openmw.animation.playBlended({handle=1}, 'IDLE', {})");
        assertEquals(List.of("blended:idle:0:[0, 0, 0, 0]:15:true:0.0:true"), calls);
    }

    @Test
    void defaultsHaveNoAnimation() {
        // Default-backed: hasAnimation false, so const queries throw
        // "Object has no animation" (animationbindings.cpp:43-50).
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new AnimationBindings().register(host);
        assertEquals(false, host.load("d1.lua", "return openmw.animation.hasAnimation({handle=1})")
                .returns().get(0));
        LuaScriptException ex = assertThrows(LuaScriptException.class,
                () -> host.load("d2.lua", "return openmw.animation.isPlaying({handle=1}, 'idle')"));
        assertTrue(ex.getMessage().contains("Object has no animation"), ex.getMessage());
    }
}
