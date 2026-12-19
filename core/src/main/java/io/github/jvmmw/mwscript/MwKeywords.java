/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Feeds every extension set's keyword table into a compiler
 * {@link KeywordRegistry} (components/compiler/extensions0.cpp
 * registrations + mwscript/extensions.cpp @ f4bec41). The extension
 * slices recorded their rows as nested Keyword records mirroring
 * the C++ registerFunction/registerInstruction calls; this bridge
 * replays them in registration order.
 */
public final class MwKeywords {

    private MwKeywords() {
    }

    // OpenMW apps/openmw/mwscript/extensions.cpp:installOpcodes @ f4bec41
    public static KeywordRegistry create() {
        KeywordRegistry registry = new KeywordRegistry();
        for (StatsExtensions.Keyword k : StatsExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (ContainerExtensions.Keyword k : ContainerExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (DialogueExtensions.Keyword k : DialogueExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (AiExtensions.Keyword k : AiExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (AnimationExtensions.Keyword k : AnimationExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (MiscExtensions.Keyword k : MiscExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (CellExtensions.Keyword k : CellExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (ControlExtensions.Keyword k : ControlExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (GuiExtensions.Keyword k : GuiExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (SkyExtensions.Keyword k : SkyExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (SoundExtensions.Keyword k : SoundExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        for (TransformationExtensions.Keyword k : TransformationExtensions.keywords()) {
            add(registry, k.name, k.function, k.returnType, k.args, k.code, k.codeExplicit);
        }
        return registry;
    }

    private static void add(KeywordRegistry registry, String name, boolean function,
                            char returnType, String args, int code, int codeExplicit) {
        if (function) {
            registry.registerFunction(name, returnType, args, code, codeExplicit);
        } else {
            registry.registerInstruction(name, args, code, codeExplicit);
        }
    }
}
