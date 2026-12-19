/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One parsed SCPT record (components/esm3/loadscpt.cpp:19-80 @ f4bec41):
 * id and local counts from SCHD, variable names from SCVR, source text
 * from SCTX. The bytecode (SCDT) and string table stay unparsed until
 * the script VM lands; declaration checks read the SCVR names, which
 * the loader builds as shorts, then longs, then floats.
 */
public final class EsmScript {
    public String id = "";
    public String text = "";
    public int numShorts;
    public int numLongs;
    public int numFloats;
    public final List<String> varNames = new ArrayList<>();

    /** Locals hasVar check (companionitemmodel.cpp:29-37 @ f4bec41). */
    public boolean declaresVar(String name) {
        if (name == null) {
            return false;
        }
        for (String var : varNames) {
            if (name.equalsIgnoreCase(var)) {
                return true;
            }
        }
        return false;
    }

    public String lowerId() {
        return id.toLowerCase(Locale.ROOT);
    }
}
