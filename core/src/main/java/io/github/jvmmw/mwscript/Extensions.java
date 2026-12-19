/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.HashMap;
import java.util.Map;

/**
 * Extension installer (apps/openmw/mwscript/extensions.cpp:23-44 @ f4bec41): base opcodes,
 * then the Cell, Misc, Gui, Sound, Sky, Stats, Container, Ai, Control, Dialogue, Animation
 * and Transformation sets in that order. The Console and User sets (consoleOnly) are outside
 * this slice's owned files and are not registered. Each set installs into segment maps
 * (slice A/B contract); this class drains them into the {@link Interpreter}.
 *
 * <p>Wiring: the world/window/input layers supply the per-set {@link Callbacks} through
 * {@link Callbacks}; the no-callbacks overload installs the default no-op callbacks.
 */
public final class Extensions {

    /** Per-set callback bundle; fields default to the no-op {@code Callbacks} implementations. */
    public static final class Callbacks {
        public CellExtensions.Callbacks cell = new CellExtensions.Callbacks() {
        };
        public MiscExtensions.Callbacks misc = new MiscExtensions.Callbacks() {
        };
        public GuiExtensions.Callbacks gui = new GuiExtensions.Callbacks() {
        };
        public SoundExtensions.Callbacks sound = new SoundExtensions.Callbacks() {
        };
        public SkyExtensions.Callbacks sky = new SkyExtensions.Callbacks() {
        };
        public StatsExtensions.Callbacks stats = new StatsExtensions.Callbacks() {
        };
        public ContainerExtensions.Callbacks container = new ContainerExtensions.Callbacks() {
        };
        public AiExtensions.Callbacks ai = new AiExtensions.Callbacks() {
        };
        public ControlExtensions.Callbacks control = new ControlExtensions.Callbacks() {
        };
        public DialogueExtensions.Callbacks dialogue = new DialogueExtensions.Callbacks() {
        };
        public AnimationExtensions.Callbacks animation = new AnimationExtensions.Callbacks() {
        };
        public TransformationExtensions.Callbacks transformation = new TransformationExtensions.Callbacks() {
        };
    }

    private Extensions() {
    }

    // OpenMW apps/openmw/mwscript/extensions.cpp:23-44 @ f4bec41
    public static void installOpcodes(Interpreter interpreter, boolean consoleOnly, Callbacks callbacks) {
        Opcodes.installOpcodes(interpreter);
        Map<Integer, MwOpcode.Opcode0> segment5 = new HashMap<>();
        Map<Integer, MwOpcode.Opcode1> segment3 = new HashMap<>();
        CellExtensions.installOpcodes(segment5, segment3, callbacks.cell);
        MiscExtensions.installOpcodes(segment5, segment3, callbacks.misc);
        GuiExtensions.installOpcodes(segment5, segment3, callbacks.gui);
        SoundExtensions.installOpcodes(segment5, segment3, callbacks.sound);
        SkyExtensions.installOpcodes(segment5, segment3, callbacks.sky);
        StatsExtensions.installOpcodes(segment5, segment3, callbacks.stats);
        ContainerExtensions.installOpcodes(segment5, segment3, callbacks.container);
        AiExtensions.installOpcodes(segment5, segment3, callbacks.ai);
        ControlExtensions.installOpcodes(segment5, segment3, callbacks.control);
        DialogueExtensions.installOpcodes(segment5, segment3, callbacks.dialogue);
        AnimationExtensions.installOpcodes(segment5, segment3, callbacks.animation);
        TransformationExtensions.installOpcodes(segment5, segment3, callbacks.transformation);
        if (consoleOnly) {
            // Console::installOpcodes and User::installOpcodes are outside the owned
            // B-slice files (userextensions/consoleextensions); nothing to register yet.
        }
        for (Map.Entry<Integer, MwOpcode.Opcode0> entry : segment5.entrySet()) {
            interpreter.installSegment5(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<Integer, MwOpcode.Opcode1> entry : segment3.entrySet()) {
            interpreter.installSegment3(entry.getKey(), entry.getValue());
        }
    }

    public static void installOpcodes(Interpreter interpreter, boolean consoleOnly) {
        installOpcodes(interpreter, consoleOnly, new Callbacks());
    }

    // OpenMW apps/openmw/mwscript/extensions.hpp:16 @ f4bec41 (consoleOnly defaults to false)
    public static void installOpcodes(Interpreter interpreter) {
        installOpcodes(interpreter, false);
    }
}
