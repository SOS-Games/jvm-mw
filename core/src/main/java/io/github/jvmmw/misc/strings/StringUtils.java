package io.github.jvmmw.misc.strings;

import java.util.ArrayList;
import java.util.List;

/**
 * The two {@code Misc::StringUtils} helpers {@code fallback.cpp}
 * imports, ported from {@code components/misc/strings/conversion.hpp}
 * and {@code components/misc/strings/algorithm.hpp} @ f4bec41.
 *
 * <p>{@code toNumeric} targets the primary {@code std::from_chars}
 * branch (conversion.hpp:62-85): prefix parse, end pointer ignored,
 * so {@code "12abc"} parses as 12. The {@code istringstream}
 * specializations (conversion.hpp:96-132) exist only for
 * clang/Apple builds and are not ported. Open edge, flagged for the
 * parent: {@code inf}/{@code nan}/hex float spellings are not matched
 * here (null) pending verification against compiled OpenMW
 * {@code from_chars}; Java {@code Float.parseFloat} is only ever
 * called on the matched decimal prefix, never the whole string.
 * This class deliberately does not reuse the catch-to-zero helpers
 * in {@code mwscript/MwScanner} (they accept {@code +} and reject
 * trailing junk, which differs).
 */
public final class StringUtils {
    private StringUtils() {
    }

    // OpenMW components/misc/strings/conversion.hpp:62-74 @ f4bec41
    public static Integer toNumericInt(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        int i = s.charAt(0) == '-' ? 1 : 0;
        int digitStart = i;
        while (i < s.length() && isDigit(s.charAt(i))) {
            i++;
        }
        if (i == digitStart) {
            return null;
        }
        try {
            return Integer.parseInt(s.substring(0, i));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // OpenMW components/misc/strings/conversion.hpp:76-85 @ f4bec41
    public static int toNumericInt(String s, int defaultValue) {
        Integer numeric = toNumericInt(s);
        return numeric != null ? numeric : defaultValue;
    }

    // OpenMW components/misc/strings/conversion.hpp:62-74 @ f4bec41
    public static Float toNumericFloat(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        int len = s.length();
        int i = s.charAt(0) == '-' ? 1 : 0;
        // Binding exclusion: hex spellings are not matched.
        if (i + 1 < len && s.charAt(i) == '0' && (s.charAt(i + 1) == 'x' || s.charAt(i + 1) == 'X')) {
            return null;
        }
        int intStart = i;
        while (i < len && isDigit(s.charAt(i))) {
            i++;
        }
        int intDigits = i - intStart;
        int fracDigits = 0;
        if (i < len && s.charAt(i) == '.') {
            i++;
            int fracStart = i;
            while (i < len && isDigit(s.charAt(i))) {
                i++;
            }
            fracDigits = i - fracStart;
        }
        if (intDigits + fracDigits == 0) {
            return null;
        }
        int end = i;
        if (i < len && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            int j = i + 1;
            if (j < len && (s.charAt(j) == '+' || s.charAt(j) == '-')) {
                j++;
            }
            int expStart = j;
            while (j < len && isDigit(s.charAt(j))) {
                j++;
            }
            if (j > expStart) {
                end = j;
            }
        }
        try {
            float value = Float.parseFloat(s.substring(0, end));
            if (Float.isInfinite(value)) {
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // OpenMW components/misc/strings/conversion.hpp:76-85 @ f4bec41
    public static float toNumericFloat(String s, float defaultValue) {
        Float numeric = toNumericFloat(s);
        return numeric != null ? numeric : defaultValue;
    }

    // OpenMW components/misc/strings/algorithm.hpp:173-185 @ f4bec41
    public static List<String> split(String str, String delims) {
        List<String> cont = new ArrayList<>();
        int current = findFirstOf(str, delims, 0);
        int previous = 0;
        while (current != -1) {
            cont.add(str.substring(previous, current));
            previous = current + 1;
            current = findFirstOf(str, delims, previous);
        }
        cont.add(str.substring(previous));
        return cont;
    }

    private static int findFirstOf(String str, String delims, int from) {
        for (int i = from; i < str.length(); i++) {
            if (delims.indexOf(str.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
