package com.pikselblok.pikselagent.server;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Finds player counts such as "Online: 123", "123 oyuncu" or "45/100" in text a server put on screen. */
final class PlayerCountParser {
    /**
     * @param maximum null when the text only gave one number
     * @param labelled false for a bare "n/m" with no keyword near it, which may be something else entirely
     */
    record ParsedCount(int online, @Nullable Integer maximum, String matchedText, boolean labelled) {}

    private static final String NUMBER = "\\d{1,3}(?:[.,]\\d{3})+|\\d+";
    private static final String NUMBER_OR_RATIO = "(" + NUMBER + ")(?:\\s*/\\s*(" + NUMBER + "))?";
    private static final String KEYWORD = "(?:oyuncular|oyuncu|players|player|playing|online|cevrimici|aktif|kisi)";

    // "Online: 123", "Oyuncu Sayisi » 12/50", "Players 7"
    private static final Pattern KEYWORD_THEN_NUMBER = Pattern.compile(
            KEYWORD + "(?:\\s+(?:sayisi|count))?\\s*[:=\\-\u00bb>|]*\\s*" + NUMBER_OR_RATIO);
    // "123 oyuncu", "45/100 online", "12 players online"
    private static final Pattern NUMBER_THEN_KEYWORD = Pattern.compile(
            NUMBER_OR_RATIO + "\\s*(?:aktif\\s+|online\\s+|cevrimici\\s+)?" + KEYWORD + "\\b");
    private static final Pattern BARE_RATIO =
            Pattern.compile("(?<![\\d/.,:])(" + NUMBER + ")\\s*/\\s*(" + NUMBER + ")(?![\\d/])");

    private PlayerCountParser() {}

    static List<ParsedCount> parse(String text) {
        String original = PlainText.strip(text);
        String folded = foldTurkishToAscii(original);
        List<ParsedCount> counts = new ArrayList<>();
        Set<Integer> claimedNumberStarts = new HashSet<>();
        collect(KEYWORD_THEN_NUMBER, 1, folded, original, true, claimedNumberStarts, counts);
        collect(NUMBER_THEN_KEYWORD, 1, folded, original, true, claimedNumberStarts, counts);
        collect(BARE_RATIO, 1, folded, original, false, claimedNumberStarts, counts);
        return counts;
    }

    private static void collect(
            Pattern pattern,
            int onlineGroup,
            String folded,
            String original,
            boolean labelled,
            Set<Integer> claimedNumberStarts,
            List<ParsedCount> counts) {
        Matcher matcher = pattern.matcher(folded);
        while (matcher.find()) {
            if (!claimedNumberStarts.add(matcher.start(onlineGroup))) {
                continue;
            }
            Integer online = parseNumber(matcher.group(onlineGroup));
            Integer maximum = matcher.group(onlineGroup + 1) == null ? null : parseNumber(matcher.group(onlineGroup + 1));
            if (online == null || (maximum != null && maximum < online)) {
                continue;
            }
            if (!labelled && maximum == null) {
                continue;
            }
            counts.add(new ParsedCount(online, maximum, original.substring(matcher.start(), matcher.end()), labelled));
        }
    }

    private static @Nullable Integer parseNumber(String digitsWithSeparators) {
        String digits = digitsWithSeparators.replace(".", "").replace(",", "");
        // Nine digits always fit an int and no real player count is larger.
        return digits.length() > 9 ? null : Integer.valueOf(digits);
    }

    // One character in, one character out, so match offsets in the folded text are valid in the original.
    private static String foldTurkishToAscii(String text) {
        StringBuilder folded = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            folded.append(switch (character) {
                case '\u00c7', '\u00e7' -> 'c';
                case '\u011e', '\u011f' -> 'g';
                case '\u0130', '\u0131', 'I' -> 'i';
                case '\u00d6', '\u00f6' -> 'o';
                case '\u015e', '\u015f' -> 's';
                case '\u00dc', '\u00fc' -> 'u';
                default -> Character.toLowerCase(character);
            });
        }
        return folded.toString();
    }
}
