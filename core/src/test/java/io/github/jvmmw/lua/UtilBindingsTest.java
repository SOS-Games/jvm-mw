package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaHost;
import io.github.sosgames.engine.lua.LuaOutput;
import io.github.sosgames.engine.lua.LuaScriptException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** openmw.util (utilpackage.cpp + util.lua @ f4bec41) on a real LuaHost. */
class UtilBindingsTest {
    private int counter;

    private List<Object> eval(String source) {
        LuaHost host = new LuaHost();
        host.setOutput(LuaOutput.discard());
        new UtilBindings().register(host);
        return host.load("t" + (++counter) + ".lua", source).returns();
    }

    private Object first(String source) {
        return eval(source).get(0);
    }

    private static double asDouble(Object value) {
        return ((Number) value).doubleValue();
    }

    @Test
    void vectorFieldsAndSwizzles() {
        // utilpackage.cpp:191: vector2(3, 4) carries fields x/y.
        // Swizzle fields (82-137) are skipped: the "0"/"1" keys make
        // engine LuaValues.fromLua throw when the map crosses back
        // into Java (verified by probe; see UtilBindings javadoc).
        List<Object> values = eval("local v = openmw.util.vector2(3, 4)\n"
                + "return v.x, v.y, v.z, v.xy");
        assertEquals(3.0, asDouble(values.get(0)), 1e-9);
        assertEquals(4.0, asDouble(values.get(1)), 1e-9);
        assertEquals(null, values.get(2));
        assertEquals(null, values.get(3));
        Object v4 = first("return openmw.util.vector4(1, 2, 3, 4)");
        assertEquals(4.0, asDouble(((Map<?, ?>) v4).get("w")), 1e-9);
    }

    @Test
    void vectorMath() {
        // length2(2,3,6) = 4+9+36 = 49; length = sqrt(49) = 7.
        assertEquals(49.0, asDouble(first("return openmw.util.length2(openmw.util.vector3(2, 3, 6))")), 1e-9);
        assertEquals(7.0, asDouble(first("return openmw.util.length(openmw.util.vector3(2, 3, 6))")), 1e-6);
        // dot (utilpackage.cpp:149): (1,2,3).(4,5,6) = 4+10+18 = 32.
        assertEquals(32.0, asDouble(first(
                "return openmw.util.dot(openmw.util.vector3(1, 2, 3), openmw.util.vector3(4, 5, 6))")), 1e-9);
        // normalize (152-158): (3,4)/5 = (0.6, 0.8), second return 5.
        List<Object> norm = eval("local r = openmw.util.normalize(openmw.util.vector2(3, 4))\n"
                + "return r[1].x, r[1].y, r[2]");
        assertEquals(0.6, asDouble(norm.get(0)), 1e-6);
        assertEquals(0.8, asDouble(norm.get(1)), 1e-6);
        assertEquals(5.0, asDouble(norm.get(2)), 1e-6);
        // Zero vector normalizes to (zero, 0).
        List<Object> zero = eval("local r = openmw.util.normalize(openmw.util.vector2(0, 0))\n"
                + "return r[1].x, r[2]");
        assertEquals(0.0, asDouble(zero.get(0)), 1e-9);
        assertEquals(0.0, asDouble(zero.get(1)), 1e-9);
        // emul/ediv (159-170): (2*4, 3*5) = (8,15); (2/4, 3/5) = (0.5, 0.6).
        Object emul = first("return openmw.util.emul(openmw.util.vector2(2, 3), openmw.util.vector2(4, 5))");
        assertEquals(8.0, asDouble(((Map<?, ?>) emul).get("x")), 1e-9);
        assertEquals(15.0, asDouble(((Map<?, ?>) emul).get("y")), 1e-9);
        Object ediv = first("return openmw.util.ediv(openmw.util.vector2(2, 3), openmw.util.vector2(4, 5))");
        assertEquals(0.5, asDouble(((Map<?, ?>) ediv).get("x")), 1e-9);
        assertEquals(0.6, asDouble(((Map<?, ?>) ediv).get("y")), 1e-6);
        // cross (200-201): x cross y = z = (0*0-0*1, 0*0-1*0, 1*1-0*0) = (0,0,1).
        Object cross = first("return openmw.util.cross(openmw.util.vector3(1, 0, 0), openmw.util.vector3(0, 1, 0))");
        assertEquals(0.0, asDouble(((Map<?, ?>) cross).get("x")), 1e-9);
        assertEquals(1.0, asDouble(((Map<?, ?>) cross).get("z")), 1e-9);
        // rotate (mathutil.hpp:23-28): (1,0) by pi/2 -> (cos, sin) = (0, 1).
        Object rot = first("return openmw.util.rotate(openmw.util.vector2(1, 0), math.pi / 2)");
        assertEquals(0.0, asDouble(((Map<?, ?>) rot).get("x")), 1e-6);
        assertEquals(1.0, asDouble(((Map<?, ?>) rot).get("y")), 1e-6);
    }

    @Test
    void colorConstructors() {
        // utilpackage.cpp:246-248 + color.cpp:13-16 clamp to 0..1.
        Map<?, ?> clamped = (Map<?, ?>) first("return openmw.util.color.rgba(2, -1, 0.5, 1)");
        assertEquals(1.0, asDouble(clamped.get("r")), 1e-9);
        assertEquals(0.0, asDouble(clamped.get("g")), 1e-9);
        assertEquals(0.5, asDouble(clamped.get("b")), 1e-9);
        Map<?, ?> rgb = (Map<?, ?>) first("return openmw.util.color.rgb(1, 0.5, 0)");
        assertEquals(1.0, asDouble(rgb.get("a")), 1e-9);
        // hex F22: 0xFF/255 = 1, 0x22/255 = 34/255 (color.cpp:25-41).
        Map<?, ?> hex = (Map<?, ?>) first("return openmw.util.color.hex('FF2222')");
        assertEquals(1.0, asDouble(hex.get("r")), 1e-9);
        assertEquals(34.0 / 255.0, asDouble(hex.get("g")), 1e-6);
        LuaScriptException shortHex = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.util.color.hex('FFF')"));
        assertTrue(shortHex.getMessage().contains("Invalid hex color: FFF"), shortHex.getMessage());
        // asHex (color.cpp:53-67): (int)(1*255)=255 -> 'ff', 0 -> '00'.
        assertEquals("ff0000", first("return openmw.util.color.asHex(openmw.util.color.rgb(1, 0, 0))"));
    }

    @Test
    void commaStringColor() {
        // utilpackage.cpp:249-270: '255, 128, 0' -> (1, 128/255, 0, 1)
        // with the missing alpha appended as "255".
        Map<?, ?> color = (Map<?, ?>) first("return openmw.util.color.commaString('255, 128, 0')");
        assertEquals(1.0, asDouble(color.get("r")), 1e-9);
        assertEquals(128.0 / 255.0, asDouble(color.get("g")), 1e-6);
        assertEquals(0.0, asDouble(color.get("b")), 1e-9);
        assertEquals(1.0, asDouble(color.get("a")), 1e-9);
        // Four channels: alpha 128/255.
        Map<?, ?> color4 = (Map<?, ?>) first("return openmw.util.color.commaString('255,0,0,128')");
        assertEquals(128.0 / 255.0, asDouble(color4.get("a")), 1e-6);
        LuaScriptException badChar = assertThrows(LuaScriptException.class,
                () -> eval("return openmw.util.color.commaString('255,x,0')"));
        assertTrue(badChar.getMessage().contains("Invalid comma-separated color: 255,x,0"), badChar.getMessage());
        // Two channels is neither 3 nor 4.
        assertThrows(LuaScriptException.class, () -> eval("return openmw.util.color.commaString('1,2')"));
    }

    @Test
    void luaUtilFunctions() {
        // util.lua:4-19.
        // remap(5, 0,10, 0,100) = 0 + 5*100/10 = 50.
        assertEquals(50.0, asDouble(first("return openmw.util.remap(5, 0, 10, 0, 100)")), 1e-9);
        // remap(2.5, 0,10, -1,1) = -1 + 2.5*2/10 = -0.5.
        assertEquals(-0.5, asDouble(first("return openmw.util.remap(2.5, 0, 10, -1, 1)")), 1e-9);
        // round: floor(2.5+0.5)=3; ceil(-2.5-0.5)=-3; floor(2.4+0.5)=2.
        assertEquals(3.0, asDouble(first("return openmw.util.round(2.5)")), 1e-9);
        assertEquals(-3.0, asDouble(first("return openmw.util.round(-2.5)")), 1e-9);
        assertEquals(2.0, asDouble(first("return openmw.util.round(2.4)")), 1e-9);
        assertEquals(10.0, asDouble(first("return openmw.util.clamp(15, 0, 10)")), 1e-9);
        assertEquals(0.0, asDouble(first("return openmw.util.clamp(-5, 0, 10)")), 1e-9);
        // normalizeAngle(0) = (0.5 - 0 - 0.5) * 2pi = 0;
        // normalizeAngle(3pi/2): fullTurns = 0.75+0.5 = 1.25 -> -pi/2.
        assertEquals(0.0, asDouble(first("return openmw.util.normalizeAngle(0)")), 1e-9);
        assertEquals(-Math.PI / 2, asDouble(first("return openmw.util.normalizeAngle(3 * math.pi / 2)")), 1e-9);
    }

    @Test
    void bitFunctions() {
        // utilpackage.cpp:403-418 unsigned folds.
        // bitOr(1,2,4) = 0b111 = 7; bitAnd(7,3) = 3; bitXor(5,3): 101^011 = 110 = 6.
        assertEquals(7L, ((Number) first("return openmw.util.bitOr(1, 2, 4)")).longValue());
        assertEquals(3L, ((Number) first("return openmw.util.bitAnd(7, 3)")).longValue());
        assertEquals(6L, ((Number) first("return openmw.util.bitXor(5, 3)")).longValue());
        // bitNot in 32 bits: ~0 = 4294967295.
        assertEquals(4294967295L, ((Number) first("return openmw.util.bitNot(0)")).longValue());
    }

    @Test
    void makeReadOnlyIdentity() {
        assertEquals(1.0, asDouble(first("return openmw.util.makeReadOnly({a=1}).a")), 1e-9);
        assertEquals(2.0, asDouble(first("return openmw.util.makeStrictReadOnly({a=2}).a")), 1e-9);
    }
}
