package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One INFO record: a single spoken line under a DIAL topic, its
 * speaker filters, its conditions, and its (still unrun) result
 * script. Empty filter strings mean the filter is unset.
 */
public final class EsmDialInfo {
    public String id = "";
    public String response = "";
    public String resultScript = "";
    public String sound = "";
    public String actor = "";
    public String race = "";
    public String classId = "";
    public String faction = "";
    public String pcFaction = "";
    public String cell = "";
    /** DATA disposition (or journal index for journal lines). */
    public int disposition;
    /** DATA bytes. -1 when unset. Gender: 0 male, 1 female. */
    public int rank = -1;
    public int gender = -1;
    public int pcRank = -1;
    /** True when the FNAM filter is the "FFFF" sentinel (factionless speakers only). */
    public boolean factionLess;
    public final List<EsmDialCondition> conditions = new ArrayList<>();
}
