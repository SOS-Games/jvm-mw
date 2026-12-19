package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.mwscript.Locals.Declarations;
import io.github.jvmmw.mwscript.Locals.SavedLocals;
import io.github.jvmmw.mwscript.Locals.SavedType;
import io.github.jvmmw.mwscript.Locals.SavedVariable;

/** Locals storage + compiler declarations: configure, by-name/index access, conversions, save round-trips. */
class MwLocalsTest {

    /** declarations: shorts [a, b], longs [counter], floats [rate, ratio]. */
    private static Declarations sample() {
        Declarations declarations = new Declarations();
        declarations.declare('s', "A");
        declarations.declare('s', "b");
        declarations.declare('l', "counter");
        declarations.declare('f', "rate");
        declarations.declare('f', "ratio");
        return declarations;
    }

    private static Locals.Source source(Map<String, Declarations> byId, Map<String, Locals> globals) {
        return new Locals.Source() {
            @Override
            public Declarations declarationsFor(String scriptId) {
                return byId.get(scriptId);
            }

            @Override
            public Locals globalLocalsFor(String scriptId) {
                return globals == null ? null : globals.get(scriptId);
            }
        };
    }

    private static Locals configured(Declarations declarations) {
        Map<String, Declarations> byId = new HashMap<>();
        byId.put("s1", declarations);
        Locals locals = new Locals(source(byId, null));
        locals.configure("s1", declarations);
        return locals;
    }

    @Test
    void declarationsLowercaseAndLookupOrder() {
        Declarations declarations = sample();
        // declare lowercases (compiler/locals.cpp:99): "A" stored as "a".
        assertEquals("a", declarations.get('s').get(0));
        // getType probes s, then l, then f (compiler/locals.cpp:61-71).
        assertEquals('s', declarations.getType("a"));
        assertEquals('l', declarations.getType("counter"));
        assertEquals('f', declarations.getType("ratio"));
        assertEquals(' ', declarations.getType("nope"));
        // getIndex is the index inside its own type list (compiler/locals.cpp:73-86).
        assertEquals(1, declarations.getIndex("b"));
        assertEquals(0, declarations.getIndex("counter"));
        assertEquals(1, declarations.getIndex("ratio"));
        assertEquals(-1, declarations.getIndex("nope"));
        // searchIndex is type-scoped.
        assertEquals(0, declarations.searchIndex('f', "rate"));
        assertEquals(-1, declarations.searchIndex('l', "rate"));
        assertTrue(declarations.search('s', "b"));
        assertFalse(declarations.search('f', "b"));
    }

    @Test
    void configureZeroSizesAndSecondConfigureKeepsValues() {
        Declarations declarations = sample();
        Locals locals = configured(declarations);
        // 2 shorts + 1 long + 2 floats = 5 slots, all zero.
        assertEquals(5, locals.getSize("s1"));
        assertEquals(2, locals.mShorts.length);
        assertEquals(1, locals.mLongs.length);
        assertEquals(2, locals.mFloats.length);
        assertFalse(locals.isEmpty());

        locals.mLongs[0] = 41;
        // Already initialised: configure returns false and keeps state (locals.cpp:34-35).
        assertFalse(locals.configure("s1", declarations));
        assertEquals(41, locals.mLongs[0]);
        assertEquals("s1", locals.getScriptId());
    }

    @Test
    void configureCopiesGlobalArrays() {
        Declarations declarations = sample();
        Locals global = configured(declarations);
        global.mShorts[1] = 9;
        global.mLongs[0] = 123456;
        global.mFloats[0] = 2.5f;

        Map<String, Declarations> byId = Map.of("s1", declarations);
        Map<String, Locals> globals = Map.of("s1", global);
        Locals locals = new Locals(source(byId, globals));
        assertTrue(locals.configure("s1", declarations));
        // Vector copy semantics: equal values, distinct arrays (locals.cpp:41-43).
        assertEquals(9, locals.mShorts[1]);
        assertEquals(123456, locals.mLongs[0]);
        assertEquals(2.5f, locals.mFloats[0]);
        assertNotSame(global.mLongs, locals.mLongs);
    }

    @Test
    void byNameRoundTripWithTruncatingCasts() {
        Locals locals = configured(sample());
        assertTrue(locals.hasVar("s1", "a"));
        assertFalse(locals.hasVar("s1", "nope"));

        // (short)(double)7.9 truncates toward zero -> 7.
        assertTrue(locals.setVar("s1", "a", 7.9));
        assertEquals(7, locals.getIntVar("s1", "a"));
        assertEquals(7.0, locals.getVarAsDouble("s1", "a"));

        // (int)(double)-13.7 truncates toward zero -> -13 (not -14).
        assertTrue(locals.setVar("s1", "counter", -13.7));
        assertEquals(-13, locals.getIntVar("s1", "counter"));

        // (short)(double)40000.0: 40000 - 65536 = -25536 in int16 wrap.
        assertTrue(locals.setVar("s1", "b", 40000.0));
        assertEquals(-25536, locals.getIntVar("s1", "b"));

        assertTrue(locals.setVar("s1", "rate", 2.5));
        assertEquals(2.5f, locals.getFloatVar("s1", "rate"));

        // setVarByInt delegates to setVar (locals.hpp:47).
        assertTrue(locals.setVarByInt("s1", "counter", 99));
        assertEquals(99, locals.getIntVar("s1", "counter"));
    }

    @Test
    void missingVarReadsZeroAndWritesFalse() {
        Locals locals = configured(sample());
        assertEquals(0.0, locals.getVarAsDouble("s1", "ghost"));
        assertEquals(0, locals.getIntVar("s1", "ghost"));
        assertFalse(locals.setVar("s1", "ghost", 5.0));
    }

    @Test
    void ensureAutoConfiguresOnFirstAccess() {
        Map<String, Declarations> byId = Map.of("s1", sample());
        Locals locals = new Locals(source(byId, null));
        // Unconfigured: empty arrays, so isEmpty is true (locals.cpp:62-65 edge).
        assertTrue(locals.isEmpty());
        assertFalse(locals.isInitialised());
        // First by-name access ensures configuration (locals.cpp:17-25).
        assertEquals(0, locals.getIntVar("s1", "a"));
        assertTrue(locals.isInitialised());
        assertEquals(5, locals.getSize("s1"));
    }

    @Test
    void writeEmitsShortsLongsFloatsInOrder() {
        Locals locals = configured(sample());
        locals.mShorts[0] = 3;
        locals.mShorts[1] = -4;
        locals.mLongs[0] = 40000;
        locals.mFloats[0] = 1.5f;
        locals.mFloats[1] = -0.25f;

        SavedLocals saved = new SavedLocals();
        assertTrue(locals.write(saved, "s1"));
        // Order s, l, f; shorts and longs save as VT_Int, floats as VT_Float (locals.cpp:137-177).
        assertEquals(5, saved.mVariables.size());
        assertEquals("a", saved.mVariables.get(0).mName);
        assertEquals(SavedType.VT_Int, saved.mVariables.get(0).mType);
        assertEquals(3, saved.mVariables.get(0).getInteger());
        assertEquals(-4, saved.mVariables.get(1).getInteger());
        assertEquals(40000, saved.mVariables.get(2).getInteger());
        assertEquals(SavedType.VT_Float, saved.mVariables.get(3).mType);
        assertEquals(1.5f, saved.mVariables.get(3).getFloat());
        assertEquals(-0.25f, saved.mVariables.get(4).getFloat());
    }

    @Test
    void writeUninitialisedWritesNothing() {
        Map<String, Declarations> byId = Map.of("s1", sample());
        Locals locals = new Locals(source(byId, null));
        SavedLocals saved = new SavedLocals();
        assertFalse(locals.write(saved, "s1"));
        assertEquals(0, saved.mVariables.size());
    }

    @Test
    void readByNameIgnoresUnknownAndCastsAcrossKinds() {
        Locals locals = configured(sample());
        SavedLocals saved = new SavedLocals();
        saved.mVariables.add(SavedVariable.ofInt("counter", 777));
        saved.mVariables.add(SavedVariable.ofInt("rate", 9)); // float var saved as int: getFloat casts 9 -> 9.0f
        SavedVariable ghost = SavedVariable.ofInt("ghost", 5);
        saved.mVariables.add(ghost);
        SavedVariable ratioAsFloat = SavedVariable.ofFloat("ratio", 3.9f);
        saved.mVariables.add(ratioAsFloat); // float var: stored as-is

        locals.read(saved, "s1");
        assertEquals(777, locals.mLongs[0]);
        assertEquals(9.0f, locals.mFloats[0]);
        // (int)3.9f truncates to 3, but ratio is float-typed so read keeps 3.9f via getFloat.
        assertEquals(3.9f, locals.mFloats[1]);
        // Shorts untouched.
        assertEquals(0, locals.mShorts[0]);
    }

    @Test
    void readLegacyUnnamedMatchesOpenMwIndexBug() {
        // Declarations: 1 short [a], 1 long [counter], 1 float [rate].
        Declarations declarations = new Declarations();
        declarations.declare('s', "a");
        declarations.declare('l', "counter");
        declarations.declare('f', "rate");
        Locals locals = configured(declarations);

        SavedLocals saved = new SavedLocals();
        SavedVariable first = new SavedVariable("", SavedType.VT_Short);
        first.mIntValue = 5;
        saved.mVariables.add(first);
        saved.mVariables.add(SavedVariable.ofInt("", 60000));
        saved.mVariables.add(SavedVariable.ofFloat("", 2.25f));

        locals.read(saved, "s1");
        // OpenMW never increments the legacy index (locals.cpp:199-250 @ f4bec41),
        // so every unnamed entry targets index 0: numshorts=1, numlongs=1, index 0 < 1
        // takes the short branch each time: 5 -> (short)60000 = 60000-65536 = -5536 ->
        // (short)(int)2.25f = 2. Final: shorts[0]=2, longs/floats untouched.
        assertEquals(2, locals.mShorts[0]);
        assertEquals(0, locals.mLongs[0]);
        assertEquals(0.0f, locals.mFloats[0]);
    }

    @Test
    void writeReadRoundTrip() {
        Declarations declarations = sample();
        Locals sourceLocals = configured(declarations);
        sourceLocals.mShorts[0] = -12;
        sourceLocals.mLongs[0] = 987654;
        sourceLocals.mFloats[1] = 7.75f;

        SavedLocals saved = new SavedLocals();
        assertTrue(sourceLocals.write(saved, "s1"));

        Locals target = configured(declarations);
        target.read(saved, "s1");
        assertEquals(-12, target.mShorts[0]);
        assertEquals(987654, target.mLongs[0]);
        assertEquals(7.75f, target.mFloats[1]);
    }
}
