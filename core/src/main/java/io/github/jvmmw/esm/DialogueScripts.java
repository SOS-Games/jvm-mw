package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs the small subset of Morrowind INFO result scripts (BNAM text)
 * that dialogue needs: journal advances, disposition changes, player
 * item changes, and writes to known globals.
 *
 * <p>Commands are case-insensitive and may carry a target prefix such
 * as {@code Player->AddItem "x" 1} or
 * {@code "Sul-Matuul"->SetDisposition 50} (spaces around the arrow are
 * allowed). Lines run top to bottom. An active {@code Choice} line
 * appends its options (to {@link Result#pendingChoices} and the sink)
 * and execution continues (dialoguemanagerimp.cpp:511-515 @ f4bec41);
 * {@link Result#remainingLines} stays empty. {@link #resume} (passing
 * the chosen id as the Choice variable) remains for direct callers.
 * {@code if} / {@code elseif} / {@code else} / {@code endif} lines on
 * the Choice variable are then evaluated against that value in
 * {@link #resume}; in {@link #run} (no choice value yet) such a line
 * stops the script as unsupported flow. Lines inside an untaken
 * branch count as skippedFlow. Every other flow line ({@code while},
 * {@code return}, ...) and every unsupported condition still stops
 * the script: that line and every remaining non-empty, non-comment
 * line are counted as skipped and execution stops. Every other
 * unsupported or malformed line is counted as ignored and execution
 * continues with the next line.
 *
 * <p>A {@code null} sink is allowed: lines are still parsed and
 * counted, supported commands count as executed, but no sink calls
 * are made. For {@code Set} the known-global check is skipped then.
 */
public final class DialogueScripts {
    /** Receives the effects of supported commands. */
    public interface Sink {
        void journal(String questId, int stage);
        void modDisposition(int delta);
        void setDisposition(int value);
        void addItem(String itemId, int count);
        void removeItem(String itemId, int count);
        void setGlobal(String name, float value);
        boolean isGlobal(String name);
        /** Result-script `Choice` options, delivered live (dialoguemanagerimp.cpp:511-515 @ f4bec41). */
        default void addChoice(String text, int choiceId) {
        }
        /** Result-script `Goodbye` command (plan T8a). */
        default void goodbye() {
        }
        /** Result-script `AddTopic "topic"` command (plan T8a). */
        default void addTopic(String topic) {
        }
    }

    /** One {@code Choice} option: display text and its Choice id. */
    public static final class Choice {
        public final String text;
        public final int id;

        public Choice(String text, int id) {
            this.text = text;
            this.id = id;
        }
    }

    /** Outcome counts for one {@link #run} or {@link #resume} call. */
    public static final class Result {
        /** Supported commands run. */
        public int executed;
        /** Lines skipped as unsupported, malformed, or wrong target. */
        public int ignored;
        /** Lines not run because of flow (stopped, paused-branch, ...). */
        public int skippedFlow;
        /** All Choice options emitted during the run (execution continues past Choice); else empty. */
        public final List<Choice> pendingChoices;
        /** Raw lines after a pausing Choice line; always empty since tier-1 (kept for direct callers). */
        public final List<String> remainingLines;

        public Result() {
            this.pendingChoices = new ArrayList<>();
            this.remainingLines = new ArrayList<>();
        }

        public Result(List<Choice> pendingChoices,
                      List<String> remainingLines) {
            this.pendingChoices = pendingChoices == null
                ? new ArrayList<>() : new ArrayList<>(pendingChoices);
            this.remainingLines = remainingLines == null
                ? new ArrayList<>() : new ArrayList<>(remainingLines);
        }
    }

    /** One open if/elseif/else/endif frame. */
    private static final class Frame {
        final boolean parentActive;
        boolean branchTaken;
        boolean active;

        Frame(boolean parentActive, boolean active) {
            this.parentActive = parentActive;
            this.active = active;
            this.branchTaken = active;
        }
    }

    private static final Pattern CHOICE_CONDITION = Pattern.compile(
        "(?i)^choice\\s*(==|!=|>=|<=|>|<)\\s*(-?\\d+)\\s*$");

    private DialogueScripts() {
    }

    public static Result run(String script, String speakerId, Sink sink) {
        if (script == null || script.isEmpty()) {
            return new Result();
        }
        List<String> lines = new ArrayList<>();
        for (String line : script.split("\r?\n", -1)) {
            lines.add(line);
        }
        return execute(lines, null, speakerId, sink);
    }

    /**
     * Executes {@code lines} with the Choice variable set to
     * {@code choiceValue}. Pauses again if another active Choice
     * line is reached.
     */
    public static Result resume(List<String> lines, int choiceValue,
                                String speakerId, Sink sink) {
        if (lines == null || lines.isEmpty()) {
            return new Result();
        }
        return execute(lines, choiceValue, speakerId, sink);
    }

    private static Result execute(List<String> lines, Integer choiceValue,
                                  String speakerId, Sink sink) {
        Result result = new Result();
        String speaker = speakerId == null ? "" : speakerId;
        List<Frame> stack = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String line = raw == null ? "" : raw.trim();
            if (line.isEmpty() || line.startsWith(";")) {
                continue;
            }
            String[] parsed = splitTarget(line);
            if (parsed == null) {
                if (isActive(stack)) {
                    result.ignored++;
                } else {
                    result.skippedFlow++;
                }
                continue;
            }
            String commandPart = parsed[1];
            String command = commandWord(commandPart);
            switch (command) {
                case "if": {
                    boolean parentActive = isActive(stack);
                    Boolean evaluated = null;
                    if (parentActive) {
                        if (choiceValue == null) {
                            result.skippedFlow += 1 + countRemaining(lines, i);
                            return result;
                        }
                        evaluated = evaluateCondition(
                            afterCommandWord(commandPart), choiceValue);
                        if (evaluated == null) {
                            result.skippedFlow += 1 + countRemaining(lines, i);
                            return result;
                        }
                    }
                    boolean active = parentActive
                        && Boolean.TRUE.equals(evaluated);
                    stack.add(new Frame(parentActive, active));
                    break;
                }
                case "elseif": {
                    if (stack.isEmpty()) {
                        // No frame to attach to: treat as an unsupported
                        // flow-stop (this line + the rest skipped) rather
                        // than guessing a branch state.
                        result.skippedFlow += 1 + countRemaining(lines, i);
                        return result;
                    }
                    Frame frame = stack.get(stack.size() - 1);
                    if (!frame.parentActive) {
                        frame.active = false;
                    } else if (frame.branchTaken) {
                        frame.active = false;
                    } else {
                        if (choiceValue == null) {
                            result.skippedFlow += 1 + countRemaining(lines, i);
                            return result;
                        }
                        Boolean evaluated = evaluateCondition(
                            afterCommandWord(commandPart), choiceValue);
                        if (evaluated == null) {
                            result.skippedFlow += 1 + countRemaining(lines, i);
                            return result;
                        }
                        frame.active = evaluated;
                        frame.branchTaken = evaluated;
                    }
                    break;
                }
                case "else": {
                    if (stack.isEmpty()) {
                        // Same choice as empty-stack elseif above.
                        result.skippedFlow += 1 + countRemaining(lines, i);
                        return result;
                    }
                    Frame frame = stack.get(stack.size() - 1);
                    frame.active = frame.parentActive && !frame.branchTaken;
                    frame.branchTaken = true;
                    break;
                }
                case "endif":
                    if (!stack.isEmpty()) {
                        stack.remove(stack.size() - 1);
                    }
                    break;
                case "choice": {
                    if (!isActive(stack)) {
                        result.skippedFlow++;
                        break;
                    }
                    List<Choice> choices = parseChoices(
                        afterCommandWord(commandPart));
                    if (choices == null) {
                        result.skippedFlow += 1 + countRemaining(lines, i);
                        return result;
                    }
                    result.pendingChoices.addAll(choices);
                    // OpenMW dialoguemanagerimp.cpp:511-515 + dialogueextensions.cpp:137-158
                    // @ f4bec41: each option is appended live through addChoice
                    // and execution CONTINUES past the Choice line (tier-1:
                    // no pause, no remaining-lines capture). pendingChoices
                    // mirrors the VM runner's Result shape for direct callers.
                    if (sink != null) {
                        for (Choice option : choices) {
                            sink.addChoice(option.text, option.id);
                        }
                    }
                    break;
                }
                case "while":
                case "endwhile":
                case "return":
                case "stopscript":
                case "goto":
                    if (!isActive(stack)) {
                        result.skippedFlow++;
                        break;
                    }
                    result.skippedFlow += 1 + countRemaining(lines, i);
                    return result;
                default:
                    if (!isActive(stack)) {
                        result.skippedFlow++;
                        break;
                    }
                    executeSupported(result, parsed, speaker, sink);
                    break;
            }
        }
        return result;
    }

    private static void executeSupported(Result result, String[] parsed,
                                         String speaker, Sink sink) {
        List<String> tokens = tokenize(parsed[1]);
        if (tokens.isEmpty()) {
            result.ignored++;
            return;
        }
        String command = tokens.get(0).toLowerCase(Locale.ROOT);
        List<String> args = tokens.subList(1, tokens.size());
        switch (command) {
            case "journal":
                if (args.size() < 2
                    || !(parsed[0].isEmpty()
                        || parsed[0].equalsIgnoreCase("player"))) {
                    result.ignored++;
                } else {
                    try {
                        int stage = Integer.parseInt(args.get(1));
                        if (sink != null) {
                            sink.journal(args.get(0), stage);
                        }
                        result.executed++;
                    } catch (NumberFormatException e) {
                        result.ignored++;
                    }
                }
                break;
            case "goodbye":
                if (sink != null) {
                    sink.goodbye();
                }
                result.executed++;
                break;
            case "addtopic":
                if (args.isEmpty()) {
                    result.ignored++;
                } else {
                    // The topic name is the rest of the line joined
                    // back (topics contain spaces; tokenize split them).
                    StringBuilder topic = new StringBuilder(args.get(0));
                    for (int i = 1; i < args.size(); i++) {
                        topic.append(' ').append(args.get(i));
                    }
                    if (sink != null) {
                        sink.addTopic(topic.toString()
                            .replaceAll("^\"|\"$", ""));
                    }
                    result.executed++;
                }
                break;
            case "moddisposition":
            case "setdisposition":
                if (args.isEmpty()
                    || !dispositionTargetOk(parsed[0], speaker)) {
                    result.ignored++;
                } else {
                    try {
                        int value = Integer.parseInt(args.get(0));
                        if (sink != null) {
                            if (command.equals("moddisposition")) {
                                sink.modDisposition(value);
                            } else {
                                sink.setDisposition(value);
                            }
                        }
                        result.executed++;
                    } catch (NumberFormatException e) {
                        result.ignored++;
                    }
                }
                break;
            case "additem":
            case "removeitem":
                if (!parsed[0].equalsIgnoreCase("player")
                    || args.isEmpty()) {
                    result.ignored++;
                } else {
                    try {
                        int count = args.size() >= 2
                            ? Integer.parseInt(args.get(1)) : 1;
                        if (count < 1) {
                            count = 1;
                        }
                        if (sink != null) {
                            if (command.equals("additem")) {
                                sink.addItem(args.get(0), count);
                            } else {
                                sink.removeItem(args.get(0), count);
                            }
                        }
                        result.executed++;
                    } catch (NumberFormatException e) {
                        result.ignored++;
                    }
                }
                break;
            case "set":
                if (args.size() < 3
                    || !args.get(1).equalsIgnoreCase("to")) {
                    result.ignored++;
                } else {
                    try {
                        float value = Float.parseFloat(args.get(2));
                        if (sink == null || sink.isGlobal(args.get(0))) {
                            if (sink != null) {
                                sink.setGlobal(args.get(0), value);
                            }
                            result.executed++;
                        } else {
                            result.ignored++;
                        }
                    } catch (NumberFormatException e) {
                        result.ignored++;
                    }
                }
                break;
            default:
                result.ignored++;
                break;
        }
    }

    /** Leading letter word of a command part, lowercased ("" if none). */
    private static String commandWord(String commandPart) {
        int end = 0;
        while (end < commandPart.length()
            && Character.isLetter(commandPart.charAt(end))) {
            end++;
        }
        return commandPart.substring(0, end).toLowerCase(Locale.ROOT);
    }

    private static String afterCommandWord(String commandPart) {
        int end = 0;
        while (end < commandPart.length()
            && Character.isLetter(commandPart.charAt(end))) {
            end++;
        }
        return commandPart.substring(end);
    }

    /**
     * Evaluates {@code Choice <op> <int>} with optional surrounding
     * parentheses. Returns null for any unsupported condition form.
     */
    private static Boolean evaluateCondition(String text, int choiceValue) {
        String condition = text.trim();
        while (condition.length() >= 2
            && condition.startsWith("(") && condition.endsWith(")")) {
            condition = condition.substring(1, condition.length() - 1).trim();
        }
        Matcher matcher = CHOICE_CONDITION.matcher(condition);
        if (!matcher.matches()) {
            return null;
        }
        int expected;
        try {
            expected = Integer.parseInt(matcher.group(2));
        } catch (NumberFormatException e) {
            return null;
        }
        switch (matcher.group(1)) {
            case "==":
                return choiceValue == expected;
            case "!=":
                return choiceValue != expected;
            case ">=":
                return choiceValue >= expected;
            case "<=":
                return choiceValue <= expected;
            case ">":
                return choiceValue > expected;
            case "<":
                return choiceValue < expected;
            default:
                return null;
        }
    }

    /** Parses alternating Choice text/id tokens; null when malformed. */
    private static List<Choice> parseChoices(String argsText) {
        List<String> tokens = tokenize(argsText);
        if (tokens.isEmpty() || tokens.size() % 2 != 0) {
            return null;
        }
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i += 2) {
            try {
                choices.add(new Choice(tokens.get(i),
                    Integer.parseInt(tokens.get(i + 1))));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return choices;
    }

    private static boolean isActive(List<Frame> stack) {
        for (Frame frame : stack) {
            if (!frame.active) {
                return false;
            }
        }
        return true;
    }

    /** Returns {target, commandPart}, or null for a malformed quoted prefix. */
    private static String[] splitTarget(String line) {
        if (line.startsWith("\"")) {
            int close = line.indexOf('"', 1);
            if (close < 0) {
                return null;
            }
            String rest = line.substring(close + 1).trim();
            if (!rest.startsWith("->")) {
                return null;
            }
            return new String[] {
                line.substring(1, close), rest.substring(2).trim()
            };
        }
        int arrow = line.indexOf("->");
        if (arrow >= 0) {
            return new String[] {
                line.substring(0, arrow).trim(),
                line.substring(arrow + 2).trim()
            };
        }
        return new String[] {"", line};
    }

    private static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == ',') {
                i++;
            } else if (c == '"') {
                int close = text.indexOf('"', i + 1);
                if (close < 0) {
                    tokens.add(text.substring(i + 1));
                    break;
                }
                tokens.add(text.substring(i + 1, close));
                i = close + 1;
            } else {
                int start = i;
                while (i < text.length()) {
                    char ch = text.charAt(i);
                    if (Character.isWhitespace(ch) || ch == ','
                        || ch == '"') {
                        break;
                    }
                    i++;
                }
                tokens.add(text.substring(start, i));
            }
        }
        return tokens;
    }

    private static int countRemaining(List<String> lines, int index) {
        int count = 0;
        for (int j = index + 1; j < lines.size(); j++) {
            String raw = lines.get(j);
            String line = raw == null ? "" : raw.trim();
            if (!line.isEmpty() && !line.startsWith(";")) {
                count++;
            }
        }
        return count;
    }

    private static boolean dispositionTargetOk(String target, String speaker) {
        return target.isEmpty() || target.equalsIgnoreCase(speaker);
    }
}
