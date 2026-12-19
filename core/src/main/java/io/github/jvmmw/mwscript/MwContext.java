/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.List;

/**
 * Engine interface for script opcodes (components/interpreter/context.hpp:11-93
 * @ f4bec41). ESM::RefId object ids travel as plain strings (the
 * stringRefId form used by the member opcodes); string_view becomes String
 * and buttons become List&lt;String&gt;.
 */
public interface MwContext {

    String getTarget();

    int getLocalShort(int index);

    int getLocalLong(int index);

    float getLocalFloat(int index);

    void setLocalShort(int index, int value);

    void setLocalLong(int index, int value);

    void setLocalFloat(int index, float value);

    void messageBox(String message, List<String> buttons);

    // OpenMW components/interpreter/context.hpp:32-36 @ f4bec41
    default void messageBox(String message) {
        messageBox(message, List.of());
    }

    void report(String message);

    int getGlobalShort(String name);

    int getGlobalLong(String name);

    float getGlobalFloat(String name);

    void setGlobalShort(String name, int value);

    void setGlobalLong(String name, int value);

    void setGlobalFloat(String name, float value);

    List<String> getGlobals();

    char getGlobalType(String name);

    String getActionBinding(String action);

    String getActorName();

    String getNPCRace();

    String getNPCClass();

    String getNPCFaction();

    String getNPCRank();

    String getPCName();

    String getPCRace();

    String getPCClass();

    String getPCRank();

    String getPCNextRank();

    int getPCBounty();

    String getCurrentCellName();

    int getMemberShort(String id, String name, boolean global);

    int getMemberLong(String id, String name, boolean global);

    float getMemberFloat(String id, String name, boolean global);

    void setMemberShort(String id, String name, int value, boolean global);

    void setMemberLong(String id, String name, int value, boolean global);

    void setMemberFloat(String id, String name, float value, boolean global);
}
