package io.github.jvmmw.esm;

import java.util.Comparator;
import java.util.List;

/**
 * {@code %name%} / {@code ^name} escape substitution in dialogue,
 * message-box and book text. Literal port of OpenMW
 * defines.cpp:99-168 (fixDefinesReal) with the dialogue entry point
 * at :174-177 @ f4bec41. In dialogue mode the first method of each
 * context pair wins (defines.cpp:50-63); outside dialogue the
 * second wins, and entries with no second method (nextpcrank,
 * faction, pcrank, rank) are consumed but append nothing (:88-93).
 *
 * <p>Everything the interpreter context supplied in OpenMW arrives
 * through the injected {@link Context}: speaker/player names, race,
 * class, faction and rank, the cell name, the PC bounty, action
 * bindings, and typed globals. A {@code null} context-method result
 * outside dialogue means "not available" and appends nothing, as
 * the null method pointer does in OpenMW.
 */
public final class DialogueDefines {
    /** Interpreter::Context stand-in for defines.cpp. */
    public interface Context {
        default String getPCNextRank() { return ""; }
        default String getNPCFaction() { return ""; }
        default String getPCClass() { return ""; }
        default String getPCName() { return ""; }
        default String getPCRace() { return ""; }
        default String getPCRank() { return ""; }
        default String getNPCClass() { return ""; }
        default String getCurrentCellName() { return ""; }
        default String getNPCRace() { return ""; }
        default String getNPCRank() { return ""; }
        default String getActorName() { return ""; }
        default int getPCBounty() { return 0; }
        default String getActionBinding(String binding) { return ""; }
        default List<String> getGlobals() { return List.of(); }
        /** 's', 'l' or 'f'; ' ' when the global does not exist. */
        default char getGlobalType(String name) { return ' '; }
        default int getGlobalShort(String name) { return 0; }
        default int getGlobalLong(String name) { return 0; }
        default float getGlobalFloat(String name) { return 0f; }
    }

    // defines.cpp:28-48 @ f4bec41, in table order.
    private static final String[][] ACTION_BINDINGS = {
        {"actionslideright", "#{sRight}"},
        {"actionreadymagic", "#{sReady_Magic}"},
        {"actionprevweapon", "#{sPrevWeapon}"},
        {"actionnextweapon", "#{sNextWeapon}"},
        {"actiontogglerun", "#{sAuto_Run}"},
        {"actionslideleft", "#{sLeft}"},
        {"actionreadyitem", "#{sReady_Weapon}"},
        {"actionprevspell", "#{sPrevSpell}"},
        {"actionnextspell", "#{sNextSpell}"},
        {"actionrestmenu", "#{sRestKey}"},
        {"actionmenumode", "#{sInventory}"},
        {"actionactivate", "#{sActivate}"},
        {"actionjournal", "#{sJournal}"},
        {"actionforward", "#{sForward}"},
        {"actioncrouch", "#{sCrouch_Sneak}"},
        {"actionjump", "#{sJump}"},
        {"actionback", "#{sBack}"},
        {"actionuse", "#{sUse}"},
        {"actionrun", "#{sRun}"},
    };

    private DialogueDefines() {
    }

    // OpenMW defines.cpp:174-177 @ f4bec41.
    public static String fixDefinesDialog(String text, Context context) {
        return fixDefinesReal(text, true, context);
    }

    // OpenMW defines.cpp:179-187 @ f4bec41.
    public static String fixDefinesMsgBox(String text, Context context) {
        return fixDefinesReal(text, false, context);
    }

    public static String fixDefinesBook(String text, Context context) {
        return fixDefinesReal(text, false, context);
    }

    // OpenMW defines.cpp:99-168 @ f4bec41. OpenMW caches the sorted
    // global-name list in a static on first use (:119-123); sorting
    // per call is observably identical while the global set is fixed.
    public static String fixDefinesReal(String text, boolean dialogue, Context context) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        StringBuilder retval = new StringBuilder();
        int start = 0;
        int i = 0;
        // i and start travel together exactly as in OpenMW: check()
        // advances i past the escape word and sets start = i + 1.
        int[] pos = {0, 0};
        for (i = 0; i < text.length(); i++) {
            char eschar = text.charAt(i);
            if (eschar == '%' || eschar == '^') {
                retval.append(text, start, i);
                String temp = text.substring(i + 1);
                pos[0] = i;
                pos[1] = start;
                boolean found = false;
                try {
                    found = findReplacement(temp, pos, context, retval, dialogue);
                    if (!found) {
                        List<String> globals = new java.util.ArrayList<>(context.getGlobals());
                        globals.sort(Comparator.comparingInt(String::length).reversed());
                        for (String global : globals) {
                            found = check(temp, global, pos);
                            if (found) {
                                char type = context.getGlobalType(global);
                                switch (type) {
                                    case 's':
                                        retval.append(context.getGlobalShort(global));
                                        break;
                                    case 'l':
                                        retval.append(context.getGlobalLong(global));
                                        break;
                                    case 'f':
                                        retval.append(context.getGlobalFloat(global));
                                        break;
                                    default:
                                        break;
                                }
                                break;
                            }
                        }
                    }
                } catch (RuntimeException exception) {
                    // OpenMW logs and falls through to not-found (:149-154).
                    found = false;
                }
                i = pos[0];
                start = pos[1];
                if (!found) {
                    i += 1;
                    start = i;
                    retval.append(eschar);
                }
            }
        }
        retval.append(text, start, text.length());
        return retval.toString();
    }

    // OpenMW defines.cpp:16-25 @ f4bec41. pos is {i, start} by ref.
    private static boolean check(String str, String escword, int[] pos) {
        boolean found = ciStartsWith(str, escword);
        if (found) {
            pos[0] += escword.length();
            pos[1] = pos[0] + 1;
        }
        return found;
    }

    // OpenMW defines.cpp:70-97 @ f4bec41. Table order is load-bearing:
    // action bindings, then pccrimelevel, then context methods.
    private static boolean findReplacement(String temp, int[] pos, Context context,
                                           StringBuilder retval, boolean dialogue) {
        for (String[] binding : ACTION_BINDINGS) {
            if (check(temp, binding[0], pos)) {
                retval.append(context.getActionBinding(binding[1]));
                return true;
            }
        }
        if (check(temp, "pccrimelevel", pos)) {
            retval.append(context.getPCBounty());
            return true;
        }
        // defines.cpp:50-63 @ f4bec41: {dialogueMethod, outsideMethod}.
        if (check(temp, "nextpcrank", pos)) {
            if (dialogue) {
                retval.append(nullToEmpty(context.getPCNextRank()));
            }
            return true;
        }
        if (check(temp, "pcnextrank", pos)) {
            if (dialogue) {
                retval.append(nullToEmpty(context.getPCNextRank()));
            }
            return true;
        }
        if (check(temp, "faction", pos)) {
            if (dialogue) {
                retval.append(nullToEmpty(context.getNPCFaction()));
            }
            return true;
        }
        if (check(temp, "pcclass", pos)) {
            retval.append(nullToEmpty(context.getPCClass()));
            return true;
        }
        if (check(temp, "pcname", pos)) {
            retval.append(nullToEmpty(context.getPCName()));
            return true;
        }
        if (check(temp, "pcrace", pos)) {
            retval.append(nullToEmpty(context.getPCRace()));
            return true;
        }
        if (check(temp, "pcrank", pos)) {
            if (dialogue) {
                retval.append(nullToEmpty(context.getPCRank()));
            }
            return true;
        }
        if (check(temp, "class", pos)) {
            retval.append(nullToEmpty(dialogue ? context.getNPCClass() : context.getPCClass()));
            return true;
        }
        if (check(temp, "cell", pos)) {
            retval.append(nullToEmpty(context.getCurrentCellName()));
            return true;
        }
        if (check(temp, "race", pos)) {
            retval.append(nullToEmpty(dialogue ? context.getNPCRace() : context.getPCRace()));
            return true;
        }
        if (check(temp, "rank", pos)) {
            if (dialogue) {
                retval.append(nullToEmpty(context.getNPCRank()));
            }
            return true;
        }
        if (check(temp, "name", pos)) {
            retval.append(nullToEmpty(dialogue ? context.getActorName() : context.getPCName()));
            return true;
        }
        return false;
    }

    // Misc::StringUtils::ciStartsWith over ASCII lowering, as in
    // DialogueKeywords (lower.hpp @ f4bec41).
    private static boolean ciStartsWith(String str, String escword) {
        if (escword.length() > str.length()) {
            return false;
        }
        for (int i = 0; i < escword.length(); i++) {
            if (BookTextParser.lowerAscii(str.charAt(i)) != BookTextParser.lowerAscii(escword.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
