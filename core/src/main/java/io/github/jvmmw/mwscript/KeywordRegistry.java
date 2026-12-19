/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Collection of compiler extensions
 * (components/compiler/extensions.hpp:39-109,
 * extensions.cpp:11-206 @ f4bec41). Keywords must be registered
 * lower-case and unique; each registration takes the next negative
 * keyword index (-1, -2, ...), which is what the scanner delivers.
 * Only segment 3 and segment 5 codes are supported.
 */
public final class KeywordRegistry {

    /** A registered function (extensions.hpp:42-49). */
    public static final class FunctionDef {
        public final char returnType;
        public final String argumentType;
        public final int code;
        public final int codeExplicit;
        public final int segment;

        FunctionDef(char returnType, String argumentType, int code,
                    int codeExplicit, int segment) {
            this.returnType = returnType;
            this.argumentType = argumentType;
            this.code = code;
            this.codeExplicit = codeExplicit;
            this.segment = segment;
        }
    }

    /** A registered instruction (extensions.hpp:51-57). */
    public static final class InstructionDef {
        public final String argumentType;
        public final int code;
        public final int codeExplicit;
        public final int segment;

        InstructionDef(String argumentType, int code, int codeExplicit, int segment) {
            this.argumentType = argumentType;
            this.code = code;
            this.codeExplicit = codeExplicit;
            this.segment = segment;
        }
    }

    private int nextKeywordIndex = -1;
    private final Map<String, Integer> keywords = new TreeMap<>();
    private final Map<Integer, FunctionDef> functions = new HashMap<>();
    private final Map<Integer, InstructionDef> instructions = new HashMap<>();

    // OpenMW components/compiler/extensions.cpp:11-14 @ f4bec41
    public KeywordRegistry() {
    }

    // OpenMW components/compiler/extensions.cpp:16-23 @ f4bec41
    public int searchKeyword(String keyword) {
        Integer index = keywords.get(keyword);
        return index == null ? 0 : index;
    }

    // OpenMW components/compiler/extensions.cpp:25-38 @ f4bec41
    public FunctionDef functionDef(int keyword) {
        return functions.get(keyword);
    }

    // OpenMW components/compiler/extensions.cpp:40-51 @ f4bec41
    public InstructionDef instructionDef(int keyword) {
        return instructions.get(keyword);
    }

    // OpenMW components/compiler/extensions.cpp:53-81 @ f4bec41
    public void registerFunction(String keyword, char returnType,
                                 String argumentType, int code) {
        registerFunction(keyword, returnType, argumentType, code, -1);
    }

    // OpenMW components/compiler/extensions.cpp:53-81 @ f4bec41
    public void registerFunction(String keyword, char returnType,
                                 String argumentType, int code, int codeExplicit) {
        int segment;
        if (argumentType.indexOf('/') < 0) {
            segment = 5;
            if (code < 33554432 || code > 67108863
                || !(codeExplicit == -1
                    || (codeExplicit >= 33554432 && codeExplicit <= 67108863))) {
                throw new IllegalArgumentException("segment 5 code out of range");
            }
        } else {
            segment = 3;
            if (code < 0x20000 || code > 0x2ffff
                || !(codeExplicit == -1
                    || (codeExplicit >= 0x20000 && codeExplicit <= 0x2ffff))) {
                throw new IllegalArgumentException("segment 3 code out of range");
            }
        }
        int keywordIndex = nextKeywordIndex--;
        keywords.put(keyword, keywordIndex);
        functions.put(keywordIndex,
            new FunctionDef(returnType, argumentType, code, codeExplicit, segment));
    }

    // OpenMW components/compiler/extensions.cpp:83-110 @ f4bec41
    public void registerInstruction(String keyword, String argumentType, int code) {
        registerInstruction(keyword, argumentType, code, -1);
    }

    // OpenMW components/compiler/extensions.cpp:83-110 @ f4bec41
    public void registerInstruction(String keyword, String argumentType,
                                    int code, int codeExplicit) {
        int segment;
        if (argumentType.indexOf('/') < 0) {
            segment = 5;
            if (code < 33554432 || code > 67108863
                || !(codeExplicit == -1
                    || (codeExplicit >= 33554432 && codeExplicit <= 67108863))) {
                throw new IllegalArgumentException("segment 5 code out of range");
            }
        } else {
            segment = 3;
            if (code < 0x20000 || code > 0x2ffff
                || !(codeExplicit == -1
                    || (codeExplicit >= 0x20000 && codeExplicit <= 0x2ffff))) {
                throw new IllegalArgumentException("segment 3 code out of range");
            }
        }
        int keywordIndex = nextKeywordIndex--;
        keywords.put(keyword, keywordIndex);
        instructions.put(keywordIndex,
            new InstructionDef(argumentType, code, codeExplicit, segment));
    }

    // OpenMW components/compiler/extensions.cpp:112-155 @ f4bec41
    public void generateFunctionCode(int keyword, List<Integer> code,
                                     MwLiterals literals, String id,
                                     int optionalArguments) {
        FunctionDef function = functions.get(keyword);
        if (function == null) {
            throw new IllegalStateException("unknown custom function keyword");
        }
        if (optionalArguments != 0 && function.segment != 3) {
            throw new IllegalStateException(
                "functions with optional arguments must be placed into segment 3");
        }
        if (id != null && !id.isEmpty()) {
            if (function.codeExplicit == -1) {
                throw new IllegalStateException("explicit references not supported");
            }
            int index = literals.addString(id);
            Generator.pushInt(code, literals, index);
        }
        switch (function.segment) {
            case 3:
                if (optionalArguments >= 256) {
                    throw new IllegalStateException(
                        "number of optional arguments is too large for segment 3");
                }
                code.add(Generator.segment3(
                    id == null || id.isEmpty() ? function.code : function.codeExplicit,
                    optionalArguments));
                break;
            case 5:
                code.add(Generator.segment5(
                    id == null || id.isEmpty() ? function.code : function.codeExplicit));
                break;
            default:
                throw new IllegalStateException("unsupported code segment");
        }
    }

    // OpenMW components/compiler/extensions.cpp:157-200 @ f4bec41
    public void generateInstructionCode(int keyword, List<Integer> code,
                                        MwLiterals literals, String id,
                                        int optionalArguments) {
        InstructionDef instruction = instructions.get(keyword);
        if (instruction == null) {
            throw new IllegalStateException("unknown custom instruction keyword");
        }
        if (optionalArguments != 0 && instruction.segment != 3) {
            throw new IllegalStateException(
                "instructions with optional arguments must be placed into segment 3");
        }
        if (id != null && !id.isEmpty()) {
            if (instruction.codeExplicit == -1) {
                throw new IllegalStateException("explicit references not supported");
            }
            int index = literals.addString(id);
            Generator.pushInt(code, literals, index);
        }
        switch (instruction.segment) {
            case 3:
                if (optionalArguments >= 256) {
                    throw new IllegalStateException(
                        "number of optional arguments is too large for segment 3");
                }
                code.add(Generator.segment3(
                    id == null || id.isEmpty() ? instruction.code : instruction.codeExplicit,
                    optionalArguments));
                break;
            case 5:
                code.add(Generator.segment5(
                    id == null || id.isEmpty() ? instruction.code : instruction.codeExplicit));
                break;
            default:
                throw new IllegalStateException("unsupported code segment");
        }
    }

    // OpenMW components/compiler/extensions.cpp:202-206 @ f4bec41
    public void listKeywords(List<String> keywords) {
        keywords.addAll(this.keywords.keySet());
    }
}
