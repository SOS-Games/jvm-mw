/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Formatter;
import java.util.List;
import java.util.function.Function;

/**
 * Message/report opcodes (components/interpreter/miscopcodes.hpp @ f4bec41).
 * The % placeholder scan ports components/misc/messageformatparser.cpp:26-97;
 * the {fmt}-style spec built at miscopcodes.hpp:53-102 becomes a
 * java.util.Formatter spec, so exotic float notations (a/A/G) may format
 * slightly differently from std::format. fixDefinesMsgBox ports
 * components/interpreter/defines.cpp (dialogue=false branch).
 */
public final class MiscOpcodes {

    private MiscOpcodes() {
    }

    private static final int STRING_PLACEHOLDER = 0;
    private static final int INTEGER_PLACEHOLDER = 1;
    private static final int FLOAT_PLACEHOLDER = 2;

    private static final int FLAG_POSITIVE_SPACE = 1;
    private static final int FLAG_POSITIVE_SIGN = 2;
    private static final int FLAG_ALIGN_LEFT = 4;
    private static final int FLAG_PREPEND_ZERO = 8;
    private static final int FLAG_ALTERNATE_FORM = 16;

    // OpenMW components/misc/messageformatparser.cpp:7-19 @ f4bec41
    private static int parseNumber(int[] i, String m, int fallback) {
        if (i[0] < m.length() && m.charAt(i[0]) >= '0' && m.charAt(i[0]) <= '9') {
            int start = i[0];
            while (i[0] < m.length() && m.charAt(i[0]) >= '0' && m.charAt(i[0]) <= '9') {
                i[0]++;
            }
            try {
                return Integer.parseInt(m.substring(start, i[0]));
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    // OpenMW components/interpreter/miscopcodes.hpp:17-121 @ f4bec41
    public static final class RuntimeMessageFormatter {
        private final StringBuilder formattedMessage = new StringBuilder();
        private final MwRuntime runtime;

        public RuntimeMessageFormatter(MwRuntime runtime) {
            this.runtime = runtime;
        }

        public String getFormattedMessage() {
            return formattedMessage.toString();
        }

        // OpenMW components/interpreter/miscopcodes.hpp:106 @ f4bec41
        private void visitedCharacter(char c) {
            formattedMessage.append(c);
        }

        // OpenMW components/interpreter/miscopcodes.hpp:114-118 @ f4bec41
        public void process(String message) {
            formattedMessage.setLength(0);
            // OpenMW components/misc/messageformatparser.cpp:26-97 @ f4bec41
            int[] i = {0};
            while (i[0] < message.length()) {
                if (message.charAt(i[0]) != '%') {
                    visitedCharacter(message.charAt(i[0]));
                    i[0]++;
                    continue;
                }
                i[0]++;
                if (i[0] == message.length()) {
                    break;
                }
                if (message.charAt(i[0]) == '%') {
                    visitedCharacter('%');
                    i[0]++;
                    continue;
                }
                int flags = 0;
                while (i[0] < message.length()) {
                    char fc = message.charAt(i[0]);
                    if (fc == '-') {
                        flags |= FLAG_ALIGN_LEFT;
                    } else if (fc == '+') {
                        flags |= FLAG_POSITIVE_SIGN;
                    } else if (fc == ' ') {
                        flags |= FLAG_POSITIVE_SPACE;
                    } else if (fc == '0') {
                        flags |= FLAG_PREPEND_ZERO;
                    } else if (fc == '#') {
                        flags |= FLAG_ALTERNATE_FORM;
                    } else {
                        break;
                    }
                    i[0]++;
                }
                int width = parseNumber(i, message, -1);
                if (i[0] < message.length()) {
                    int precision = -1;
                    if (message.charAt(i[0]) == '.') {
                        i[0]++;
                        precision = parseNumber(i, message, 0);
                    }
                    if (i[0] < message.length()) {
                        char conv = message.charAt(i[0]);
                        if (conv == 'S' || conv == 's') {
                            visitedPlaceholder(STRING_PLACEHOLDER, flags, width, precision, 'f');
                        } else if (conv == 'd' || conv == 'i') {
                            visitedPlaceholder(INTEGER_PLACEHOLDER, flags, width, precision, 'f');
                        } else if (conv == 'f' || conv == 'F') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'f');
                        } else if (conv == 'e') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'e');
                        } else if (conv == 'E') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'E');
                        } else if (conv == 'g') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'g');
                        } else if (conv == 'G') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'G');
                        } else if (conv == 'a') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'a');
                        } else if (conv == 'A') {
                            visitedPlaceholder(FLOAT_PLACEHOLDER, flags, width, precision, 'A');
                        } else {
                            visitedCharacter(conv);
                        }
                        i[0]++;
                    }
                }
            }
        }

        // OpenMW components/interpreter/miscopcodes.hpp:24-104 @ f4bec41
        private void visitedPlaceholder(int placeholder, int flags, int width, int precision, char notation) {
            if (placeholder == STRING_PLACEHOLDER) {
                int index = runtime.get(0).intValue;
                runtime.pop();
                String value = runtime.getStringLiteral(index);
                if (precision >= 0) {
                    value = value.substring(0, Math.min(precision, value.length()));
                }
                if (width < 0) {
                    formattedMessage.append(value);
                } else {
                    StringBuilder spec = new StringBuilder("%");
                    if ((flags & FLAG_PREPEND_ZERO) != 0) {
                        spec.append('0');
                    }
                    if ((flags & FLAG_ALIGN_LEFT) != 0) {
                        spec.append('-');
                    }
                    spec.append(width).append('s');
                    appendFormatted(spec.toString(), value);
                }
            } else {
                StringBuilder spec = new StringBuilder("%");
                if ((flags & FLAG_ALIGN_LEFT) != 0) {
                    spec.append('-');
                }
                if ((flags & FLAG_POSITIVE_SIGN) != 0) {
                    spec.append('+');
                } else if ((flags & FLAG_POSITIVE_SPACE) != 0) {
                    spec.append(' ');
                }
                if ((flags & FLAG_ALTERNATE_FORM) != 0) {
                    spec.append('#');
                }
                if ((flags & FLAG_PREPEND_ZERO) != 0) {
                    spec.append('0');
                }
                if (width >= 0) {
                    spec.append(width);
                }
                if (placeholder == FLOAT_PLACEHOLDER) {
                    if (precision >= 0) {
                        spec.append('.').append(precision);
                    }
                    spec.append(notation);
                } else {
                    precision = -1;
                    spec.append('d');
                }
                if (placeholder == FLOAT_PLACEHOLDER) {
                    float value = runtime.get(0).floatValue;
                    runtime.pop();
                    appendFormatted(spec.toString(), value);
                } else {
                    int value = runtime.get(0).intValue;
                    runtime.pop();
                    appendFormatted(spec.toString(), value);
                }
            }
        }

        private void appendFormatted(String spec, Object value) {
            try (Formatter formatter = new Formatter(formattedMessage)) {
                formatter.format(spec, value);
            }
        }
    }

    // OpenMW components/interpreter/miscopcodes.hpp:123-131 @ f4bec41
    public static String formatMessage(String message, MwRuntime runtime) {
        RuntimeMessageFormatter formatter = new RuntimeMessageFormatter(runtime);
        formatter.process(message);
        return fixDefinesMsgBox(formatter.getFormattedMessage(), runtime.getContext());
    }

    // OpenMW components/interpreter/miscopcodes.hpp:133-160 @ f4bec41
    public static final class OpMessageBox implements MwOpcode.Opcode1 {
        @Override
        public void execute(MwRuntime runtime, int arg0) {
            int index = runtime.get(0).intValue;
            runtime.pop();
            String message = runtime.getStringLiteral(index);
            List<String> buttons = new ArrayList<>();
            for (int btn = 0; btn < arg0; btn++) {
                index = runtime.get(0).intValue;
                runtime.pop();
                buttons.add(runtime.getStringLiteral(index));
            }
            Collections.reverse(buttons);
            String formattedMessage = formatMessage(message, runtime);
            runtime.getContext().messageBox(formattedMessage, buttons);
        }
    }

    // OpenMW components/interpreter/miscopcodes.hpp:162-177 @ f4bec41
    public static final class OpReport implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            int index = runtime.get(0).intValue;
            runtime.pop();
            String message = runtime.getStringLiteral(index);
            String formattedMessage = formatMessage(message, runtime);
            runtime.getContext().report(formattedMessage);
        }
    }

    // OpenMW components/interpreter/defines.cpp:27 @ f4bec41
    private static List<String> cachedGlobals = new ArrayList<>();

    // OpenMW components/interpreter/defines.cpp:28-48 @ f4bec41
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

    // OpenMW components/interpreter/defines.cpp:50-63 @ f4bec41
    private static final Object[][] CONTEXT_METHODS = {
        {"nextpcrank", (Function<MwContext, String>) MwContext::getPCNextRank, null},
        {"pcnextrank", (Function<MwContext, String>) MwContext::getPCNextRank, null},
        {"faction", (Function<MwContext, String>) MwContext::getNPCFaction, null},
        {"pcclass", (Function<MwContext, String>) MwContext::getPCClass,
            (Function<MwContext, String>) MwContext::getPCClass},
        {"pcname", (Function<MwContext, String>) MwContext::getPCName,
            (Function<MwContext, String>) MwContext::getPCName},
        {"pcrace", (Function<MwContext, String>) MwContext::getPCRace,
            (Function<MwContext, String>) MwContext::getPCRace},
        {"pcrank", (Function<MwContext, String>) MwContext::getPCRank, null},
        {"class", (Function<MwContext, String>) MwContext::getNPCClass,
            (Function<MwContext, String>) MwContext::getPCClass},
        {"cell", (Function<MwContext, String>) MwContext::getCurrentCellName,
            (Function<MwContext, String>) MwContext::getCurrentCellName},
        {"race", (Function<MwContext, String>) MwContext::getNPCRace,
            (Function<MwContext, String>) MwContext::getPCRace},
        {"rank", (Function<MwContext, String>) MwContext::getNPCRank, null},
        {"name", (Function<MwContext, String>) MwContext::getActorName,
            (Function<MwContext, String>) MwContext::getPCName},
    };

    // OpenMW components/interpreter/defines.cpp:16-25 @ f4bec41
    private static boolean check(String str, String escword, int[] i, int[] start) {
        boolean found = str.length() >= escword.length()
            && str.regionMatches(true, 0, escword, 0, escword.length());
        if (found) {
            i[0] += escword.length();
            start[0] = i[0] + 1;
        }
        return found;
    }

    // OpenMW components/interpreter/defines.cpp:70-97 @ f4bec41
    private static boolean findReplacement(String temp, int[] i, int[] start, MwContext context,
                                           StringBuilder retval, boolean dialogue) {
        for (String[] binding : ACTION_BINDINGS) {
            if (check(temp, binding[0], i, start)) {
                retval.append(context.getActionBinding(binding[1]));
                return true;
            }
        }
        if (check(temp, "pccrimelevel", i, start)) {
            retval.append(context.getPCBounty());
            return true;
        }
        for (Object[] entry : CONTEXT_METHODS) {
            @SuppressWarnings("unchecked")
            Function<MwContext, String> method = (Function<MwContext, String>)
                (dialogue ? entry[1] : entry[2]);
            if (check(temp, (String) entry[0], i, start)) {
                if (method != null) {
                    retval.append(method.apply(context));
                }
                return true;
            }
        }
        return false;
    }

    // OpenMW components/interpreter/defines.cpp:99-168 @ f4bec41
    private static String fixDefinesReal(String text, boolean dialogue, MwContext context) {
        int[] start = {0};
        StringBuilder retval = new StringBuilder();
        int[] i = {0};
        while (i[0] < text.length()) {
            char eschar = text.charAt(i[0]);
            if (eschar == '%' || eschar == '^') {
                retval.append(text, start[0], i[0]);
                String temp = text.substring(i[0] + 1);
                boolean found = false;
                try {
                    found = findReplacement(temp, i, start, context, retval, dialogue);
                    if (!found) {
                        if (cachedGlobals.isEmpty()) {
                            cachedGlobals = new ArrayList<>(context.getGlobals());
                            cachedGlobals.sort((a, b) -> Integer.compare(b.length(), a.length()));
                        }
                        for (String global : cachedGlobals) {
                            found = check(temp, global, i, start);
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
                } catch (RuntimeException e) {
                    found = false;
                }
                if (!found) {
                    i[0] += 1;
                    start[0] = i[0];
                    retval.append(eschar);
                }
            }
            i[0]++;
        }
        retval.append(text.substring(start[0]));
        return retval.toString();
    }

    // OpenMW components/interpreter/defines.cpp:174-177 @ f4bec41
    public static String fixDefinesDialog(String text, MwContext context) {
        return fixDefinesReal(text, true, context);
    }

    // OpenMW components/interpreter/defines.cpp:179-182 @ f4bec41
    public static String fixDefinesMsgBox(String text, MwContext context) {
        return fixDefinesReal(text, false, context);
    }

    // OpenMW components/interpreter/defines.cpp:184-187 @ f4bec41
    public static String fixDefinesBook(String text, MwContext context) {
        return fixDefinesReal(text, false, context);
    }
}
