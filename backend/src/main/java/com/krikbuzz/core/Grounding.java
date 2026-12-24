package com.krikbuzz.core;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rejects AI text that mentions a number or player that is not in the source facts. */
public final class Grounding {
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern NUMBER_WORD = Pattern.compile(
            "\\b(zero|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|"
            + "fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|"
            + "eighty|ninety|hundred|century)\\b");

    public static boolean isGrounded(String text, String facts, List<String> allPlayers) {
        if (text == null || text.isBlank() || text.length() > 300) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        String factsLower = facts.toLowerCase(Locale.ROOT);

        List<String> allowed = NUMBER.matcher(facts).results().map(m -> m.group()).toList();
        Matcher numbers = NUMBER.matcher(text);
        while (numbers.find()) if (!allowed.contains(numbers.group())) return false;

        // Numbers written as words could dodge the check above.
        Matcher words = NUMBER_WORD.matcher(lower);
        while (words.find()) if (!factsLower.contains(words.group())) return false;

        for (String player : allPlayers) {
            String surname = player.substring(player.lastIndexOf(' ') + 1).toLowerCase(Locale.ROOT);
            boolean mentioned = Pattern.compile("\\b" + Pattern.quote(surname) + "\\b").matcher(lower).find();
            if (mentioned && !factsLower.contains(surname)) return false;
        }
        return true;
    }

    private Grounding() { }
}
