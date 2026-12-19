/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sky opcodes (apps/openmw/mwscript/skyextensions.cpp:22-128 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:334-348 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:335-345 @ f4bec41.
 *
 * <p>World/ESMStore services with no Java source yet sit behind {@link Callbacks}
 * (default no-op/zero); wiring replaces that one install call.
 */
public final class SkyExtensions {

    // OpenMW components/compiler/opcodes.hpp:337-344 @ f4bec41
    public static final int OPCODE_TOGGLE_SKY = 0x2000021;
    public static final int OPCODE_TURN_MOON_WHITE = 0x2000022;
    public static final int OPCODE_TURN_MOON_RED = 0x2000023;
    public static final int OPCODE_GET_MASSER_PHASE = 0x2000024;
    public static final int OPCODE_GET_SECUNDA_PHASE = 0x2000025;
    public static final int OPCODE_GET_CURRENT_WEATHER = 0x200013f;
    public static final int OPCODE_CHANGE_WEATHER = 0x2000140;
    public static final int OPCODE_MOD_REGION = 0x20026;

    /** World and region-store services (no Java source yet). Region ids are RefId strings. */
    public interface Callbacks {
        // skyextensions.cpp:27: World::toggleSky
        default boolean toggleSky() {
            return false;
        }

        // skyextensions.cpp:38,47: World::setMoonColour(red)
        default void setMoonColour(boolean red) {
        }

        // skyextensions.cpp:56,65: World::getMasserPhase / getSecundaPhase
        default int getMasserPhase() {
            return 0;
        }

        default int getSecundaPhase() {
            return 0;
        }

        // skyextensions.cpp:74: World::getCurrentWeatherScriptId
        default int getCurrentWeatherScriptId() {
            return 0;
        }

        // skyextensions.cpp:89-91: ESMStore Region::search existence, then World::changeWeather.
        default boolean regionExists(String regionId) {
            return false;
        }

        default void changeWeather(String regionId, int id) {
        }

        // skyextensions.cpp:114: World::modRegion (chances already clamped by the opcode)
        default void modRegion(String regionId, List<Integer> chances) {
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private SkyExtensions() {
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:22-31 @ f4bec41
    public static final class OpToggleSky implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleSky(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleSky();
            runtime.getContext().report(enabled ? "Sky -> On" : "Sky -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:33-40 @ f4bec41
    public static final class OpTurnMoonWhite implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTurnMoonWhite(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.setMoonColour(false);
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:42-49 @ f4bec41
    public static final class OpTurnMoonRed implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTurnMoonRed(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.setMoonColour(true);
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:51-58 @ f4bec41
    public static final class OpGetMasserPhase implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetMasserPhase(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getMasserPhase());
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:60-67 @ f4bec41
    public static final class OpGetSecundaPhase implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetSecundaPhase(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getSecundaPhase());
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:69-76 @ f4bec41
    public static final class OpGetCurrentWeather implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetCurrentWeather(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getCurrentWeatherScriptId());
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:78-95 @ f4bec41
    public static final class OpChangeWeather implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpChangeWeather(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String region = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int id = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.regionExists(region)) {
                callbacks.changeWeather(region, id);
            } else {
                runtime.getContext().report("Warning: Region \"" + region + "\" was not found");
            }
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:97-116 @ f4bec41
    public static final class OpModRegion implements MwOpcode.Opcode1 {
        private final Callbacks callbacks;

        public OpModRegion(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String region = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            List<Integer> chances = new ArrayList<>();
            int remaining = arg0;
            while (remaining > 0) {
                chances.add(Math.max(0, Math.min(runtime.get(0).intValue, 100)));
                runtime.pop();
                remaining--;
            }
            callbacks.modRegion(region, chances);
        }
    }

    // OpenMW apps/openmw/mwscript/skyextensions.cpp:118-128 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_TOGGLE_SKY, new OpToggleSky(callbacks));
        put5(segment5, OPCODE_TURN_MOON_WHITE, new OpTurnMoonWhite(callbacks));
        put5(segment5, OPCODE_TURN_MOON_RED, new OpTurnMoonRed(callbacks));
        put5(segment5, OPCODE_GET_MASSER_PHASE, new OpGetMasserPhase(callbacks));
        put5(segment5, OPCODE_GET_SECUNDA_PHASE, new OpGetSecundaPhase(callbacks));
        put5(segment5, OPCODE_GET_CURRENT_WEATHER, new OpGetCurrentWeather(callbacks));
        put5(segment5, OPCODE_CHANGE_WEATHER, new OpChangeWeather(callbacks));
        put3(segment3, OPCODE_MOD_REGION, new OpModRegion(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:334-348 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("togglesky", false, '\0', "", OPCODE_TOGGLE_SKY, -1));
        keywords.add(new Keyword("ts", false, '\0', "", OPCODE_TOGGLE_SKY, -1));
        keywords.add(new Keyword("turnmoonwhite", false, '\0', "", OPCODE_TURN_MOON_WHITE, -1));
        keywords.add(new Keyword("turnmoonred", false, '\0', "", OPCODE_TURN_MOON_RED, -1));
        keywords.add(new Keyword("changeweather", false, '\0', "Sl", OPCODE_CHANGE_WEATHER, -1));
        keywords.add(new Keyword("getmasserphase", true, 'l', "", OPCODE_GET_MASSER_PHASE, -1));
        keywords.add(new Keyword("getsecundaphase", true, 'l', "", OPCODE_GET_SECUNDA_PHASE, -1));
        keywords.add(new Keyword("getcurrentweather", true, 'l', "", OPCODE_GET_CURRENT_WEATHER, -1));
        keywords.add(new Keyword("modregion", false, '\0', "S/llllllllllX", OPCODE_MOD_REGION, -1));
        return keywords;
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
