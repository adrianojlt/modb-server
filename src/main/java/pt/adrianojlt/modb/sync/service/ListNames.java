package pt.adrianojlt.modb.sync.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import pt.adrianojlt.modb.common.exception.InvalidListNameException;

/** Rules of the app for the names of the lists. */
final class ListNames {

    private static final int MAX_LENGTH = 40;
    private static final Pattern LINE_BREAK_PATTERN = Pattern.compile("\\R");

    /** Keys of the fixed tabs that the app shows next to the lists. */
    private static final Set<String> RESERVED_KEYS = Set.of("favoritos", "watch list", "recentes", "vistos");

    private ListNames() {
    }

    /** Returns a new name as it is stored, without the spaces around it. */
    static String clean(String rawName) {
        if (LINE_BREAK_PATTERN.matcher(rawName).find()) {
            throw new InvalidListNameException("List name must not have line breaks");
        }

        String name = trim(rawName);

        if (name.isEmpty() || name.length() > MAX_LENGTH) {
            throw new InvalidListNameException("List name must have 1 to " + MAX_LENGTH + " characters");
        }

        return name;
    }

    /** Equal for two names that differ only in case or in the spaces around them. */
    static String key(String name) {
        return trim(name).toLowerCase(Locale.ROOT);
    }

    static boolean isReserved(String name) {
        return RESERVED_KEYS.contains(key(name));
    }

    /** Same result as trim() in Kotlin, which also removes the no-break spaces that strip() leaves. */
    private static String trim(String name) {
        int start = 0;
        int end = name.length();

        while (start < end && isSpace(name.charAt(start))) {
            start++;
        }

        while (end > start && isSpace(name.charAt(end - 1))) {
            end--;
        }

        return name.substring(start, end);
    }

    private static boolean isSpace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character);
    }
}
