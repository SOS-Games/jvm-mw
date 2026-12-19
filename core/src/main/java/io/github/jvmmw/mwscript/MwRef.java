/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

/**
 * Explicit/implicit reference resolution (apps/openmw/mwscript/ref.hpp:13-25,
 * ref.cpp:10-25 @ f4bec41). There is no Java MWWorld::Ptr yet, so resolved
 * references travel as opaque handles ({@link Object}, null = empty) supplied
 * by a {@link ReferenceSource} (wiring: the world layer implements getPtr /
 * searchPtr by ref id).
 */
public final class MwRef {

    /** World lookup by ref id (mwbase/world.hpp getPtr/searchPtr, via ref.cpp:15-18 @ f4bec41). */
    public interface ReferenceSource {
        Object getPtr(String id, boolean activeOnly);

        Object searchPtr(String id, boolean activeOnly);
    }

    private MwRef() {
    }

    // OpenMW apps/openmw/mwscript/ref.hpp:13-18 @ f4bec41
    public static final class ExplicitRef {
        public static final boolean implicit = false;

        private ExplicitRef() {
        }

        // OpenMW apps/openmw/mwscript/ref.cpp:10-19 @ f4bec41
        public static Object resolve(MwRuntime runtime, ReferenceSource source,
                                     boolean required, boolean activeOnly) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();

            if (required) {
                return source.getPtr(id, activeOnly);
            } else {
                return source.searchPtr(id, activeOnly);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/ref.hpp:20-25 @ f4bec41
    public static final class ImplicitRef {
        public static final boolean implicit = true;

        private ImplicitRef() {
        }

        // OpenMW apps/openmw/mwscript/ref.cpp:21-25 @ f4bec41
        // activeOnly is unused there: getReference(required) takes no activeOnly.
        public static Object resolve(MwRuntime runtime, boolean required, boolean activeOnly) {
            MwContext context = runtime.getContext();
            if (!(context instanceof InterpreterContextImpl impl)) {
                throw new IllegalStateException("implicit reference requires InterpreterContextImpl");
            }
            return impl.getReference(required);
        }
    }
}
