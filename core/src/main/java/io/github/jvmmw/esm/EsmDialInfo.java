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
    /** PNAM: previous INFO in the dialogue chain (loadinfo.cpp:26 @ f4bec41). */
    public String prev = "";
    /** NNAM: next INFO in the dialogue chain (loadinfo.cpp:27 @ f4bec41). */
    public String next = "";
    /** DELE sub present: this INFO is deleted (loadinfo.cpp:89-92 @ f4bec41). */
    public boolean deleted;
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
    /** QuestStatus QS_None (loadinfo.hpp:53-59 @ f4bec41). */
    public static final int QS_NONE = 0;
    /** QuestStatus QS_Name. */
    public static final int QS_NAME = 1;
    /** QuestStatus QS_Finished. */
    public static final int QS_FINISHED = 2;
    /** QuestStatus QS_Restart. */
    public static final int QS_RESTART = 3;
    /**
     * QSTN/QSTF/QSTR quest status, parsed by EsmFile.readInfo
     * (loadinfo.cpp:77-88 @ f4bec41); QS_NONE when none present.
     */
    public int questStatus = QS_NONE;
    public final List<EsmDialCondition> conditions = new ArrayList<>();
}
