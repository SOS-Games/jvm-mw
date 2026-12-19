/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Compile-time environment (components/compiler/context.hpp:14-44
 * @ f4bec41). The Java implementation supplies no script store of its
 * own; callers answer global/member existence and type questions and
 * may attach a {@link KeywordRegistry} (OpenMW Extensions).
 */
public interface CompilerContext {

    /** Result of a member-variable lookup (context.hpp:36-39). */
    final class MemberType {
        /** 'l' long, 's' short, 'f' float, ' ' does not exist. */
        public final char type;
        /** True when the member lives in the script of a reference. */
        public final boolean reference;

        public static final MemberType NONE = new MemberType(' ', false);

        public MemberType(char type, boolean reference) {
            this.type = type;
            this.reference = reference;
        }
    }

    // OpenMW components/compiler/context.hpp:26-27 @ f4bec41
    boolean canDeclareLocals();

    // OpenMW components/compiler/context.hpp:29-31 @ f4bec41
    KeywordRegistry getExtensions();

    // OpenMW components/compiler/context.hpp:33-34 @ f4bec41
    // 'l': long, 's': short, 'f': float, ' ': does not exist.
    char getGlobalType(String name);

    // OpenMW components/compiler/context.hpp:36-39 @ f4bec41
    MemberType getMemberType(String name, String id);

    // OpenMW components/compiler/context.hpp:42-43 @ f4bec41
    boolean isId(String id);
}
