package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MwKeywordBridgeTest {

    private static CompilerContext contextWith(KeywordRegistry registry) {
        return new CompilerContext() {
            @Override
            public boolean canDeclareLocals() {
                return true;
            }

            @Override
            public KeywordRegistry getExtensions() {
                return registry;
            }

            @Override
            public char getGlobalType(String name) {
                return ' ';
            }

            @Override
            public MemberType getMemberType(String name, String id) {
                return MemberType.NONE;
            }

            @Override
            public boolean isId(String id) {
                return false;
            }
        };
    }

    @Test
    void allExtensionKeywordsRegister() {
        KeywordRegistry registry = MwKeywords.create();
        // OpenMW's keyword map is keyed by name, so duplicate rows
        // across sets collapse to one entry (extensions.cpp:16-23).
        java.util.Set<String> expected = new java.util.HashSet<>();
        StatsExtensions.keywords().forEach(k -> expected.add(k.name));
        ContainerExtensions.keywords().forEach(k -> expected.add(k.name));
        DialogueExtensions.keywords().forEach(k -> expected.add(k.name));
        AiExtensions.keywords().forEach(k -> expected.add(k.name));
        AnimationExtensions.keywords().forEach(k -> expected.add(k.name));
        MiscExtensions.keywords().forEach(k -> expected.add(k.name));
        CellExtensions.keywords().forEach(k -> expected.add(k.name));
        ControlExtensions.keywords().forEach(k -> expected.add(k.name));
        GuiExtensions.keywords().forEach(k -> expected.add(k.name));
        SkyExtensions.keywords().forEach(k -> expected.add(k.name));
        SoundExtensions.keywords().forEach(k -> expected.add(k.name));
        TransformationExtensions.keywords().forEach(k -> expected.add(k.name));
        java.util.List<String> names = new java.util.ArrayList<>();
        registry.listKeywords(names);
        assertEquals(expected.size(), names.size(), "keyword bridge: unique name count mismatch");
        assertTrue(registry.searchKeyword("journal") < 0, "journal not registered");
        assertTrue(registry.searchKeyword("getdistance") < 0, "getdistance not registered");
        assertTrue(registry.searchKeyword("getstrength") < 0, "getstrength not registered");
        assertEquals(0, registry.searchKeyword("definitelynotaword"),
            "unknown keyword must miss");
    }

    @Test
    void compilesExtensionInstructionAndFunction() {
        KeywordRegistry registry = MwKeywords.create();
        CompilerContext ctx = contextWith(registry);
        MwProgram journal = MwCompiler.compile("test",
            "journal \"testquest\" 10\n", ctx);
        assertNotNull(journal, "journal compile failed");
        assertTrue(journal.instructions.length > 0, "journal emitted no code");
        assertTrue(java.util.Arrays.asList(journal.strings).contains("testquest"),
            "journal quest literal missing");
        MwProgram dist = MwCompiler.compile("test2",
            "Begin Test2\nShort x\nset x to getdistance player\nEnd Test2\n", ctx);
        assertNotNull(dist, "getdistance compile failed");
        assertNotEquals(0, dist.instructions.length, "getdistance emitted no code");
        assertEquals(1, dist.locals.get('s').size(), "local declaration not extracted");
    }

    @Test
    void installsOpcodeSetsWithoutCollision() {
        Interpreter interpreter = new Interpreter();
        Extensions.installOpcodes(interpreter, false, new Extensions.Callbacks());
    }
}
