package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;

/**
 * One DIAL record: a dialogue topic (or greeting, persuasion,
 * journal) plus the INFO lines that belong to it, in file order.
 */
public final class EsmDial {
    public static final int TYPE_TOPIC = 0;
    public static final int TYPE_VOICE = 1;
    public static final int TYPE_GREETING = 2;
    public static final int TYPE_PERSUASION = 3;
    public static final int TYPE_JOURNAL = 4;
    public static final int TYPE_UNKNOWN = -1;

    public String id = "";
    public int type = TYPE_UNKNOWN;
    public final List<EsmDialInfo> infos = new ArrayList<>();
}
