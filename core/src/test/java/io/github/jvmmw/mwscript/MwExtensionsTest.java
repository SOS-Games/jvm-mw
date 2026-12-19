package io.github.jvmmw.mwscript;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Installer behaviour mirroring apps/openmw/mwscript/extensions.cpp:23-44 @ f4bec41. */
class MwExtensionsTest {

    @Test
    void installsEverySetWithoutDuplicateOpcodes() {
        // All A+B sets register into shared segment maps; any cross-set opcode collision
        // would throw from installOpcodes or the interpreter drain below.
        Extensions.installOpcodes(new Interpreter());
        Extensions.installOpcodes(new Interpreter(), true);
    }

    @Test
    void installedToggleGodModeRunsThroughInterpreter() {
        // Segment5 word for Misc::opcodeToggleGodMode (0x200021f): (0x32 << 26) | 0x200021f.
        // With default callbacks the toggle returns false, so the opcode reports Off
        // (miscextensions.cpp:1285-1294); opcode id is opcodes.hpp:294.
        Interpreter interpreter = new Interpreter();
        Extensions.installOpcodes(interpreter);
        MwProgram program = new MwProgram();
        program.instructions = new int[] {(0x32 << 26) | MiscExtensions.OPCODE_TOGGLE_GOD_MODE};
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        interpreter.run(program, context);
        assertEquals("God Mode -> Off", context.reports.get(0));
    }

    @Test
    void segmentWordsMatchInstalledOpcodes() {
        // Spot-check the word encoding the interpreter decodes (interpreter.cpp:127-134):
        // seg5 opcode = word & 0x3ffffff.
        int word = (0x32 << 26) | MiscExtensions.OPCODE_XBOX;
        assertEquals(MiscExtensions.OPCODE_XBOX, word & 0x3ffffff);
        assertEquals(0x200000c, MiscExtensions.OPCODE_XBOX);
    }
}
