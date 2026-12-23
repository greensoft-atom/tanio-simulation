package io.tanio.player.liveops.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A text in the languages of the game (D49): English always, Korean if there is one. Plain text, never HTML. */
public final class Texts {

    public static final String ENGLISH = "en";
    public static final List<String> LANGUAGES = Collections.unmodifiableList(Arrays.asList(ENGLISH, "ko"));

    private Texts() {
    }

    /**
     * @param what for the message, for example "title"
     * @return the texts, trimmed, without empty ones
     * @throws IllegalArgumentException with the reason for the admin
     */
    public static Map<String, String> check(String what, Map<String, String> texts, int maxLength) {
        Map<String, String> checked = new TreeMap<>();
        if (texts != null) {
            texts.forEach((language, text) -> {
                if (!LANGUAGES.contains(language)) {
                    throw new IllegalArgumentException(what + ": the languages are " + LANGUAGES + ", not " + language);
                }
                String trimmed = text == null ? "" : text.trim();
                if (trimmed.length() > maxLength) {
                    throw new IllegalArgumentException(what + "." + language + ": at most " + maxLength + " characters");
                }
                if (!trimmed.isEmpty()) {
                    checked.put(language, trimmed);
                }
            });
        }
        if (!checked.containsKey(ENGLISH)) {
            throw new IllegalArgumentException(what + ": the English text (en) is needed");
        }
        return checked;
    }

    /** The text in this language, English if there's none. */
    public static String in(Map<String, String> texts, String language) {
        String text = texts.get(language);
        return text != null ? text : texts.get(ENGLISH);
    }
}
