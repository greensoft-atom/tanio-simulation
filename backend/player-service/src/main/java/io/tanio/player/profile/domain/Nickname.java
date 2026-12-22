package io.tanio.player.profile.domain;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * The rules for a nickname that a player chooses (D108): 2-16 characters, letters A-Z and a-z, Korean syllables, digits
 * and _, at least one letter. Without ~ and #, nobody can look like a deleted player or fake a tag.
 */
public final class Nickname {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 16;

    private static final Pattern ALLOWED = Pattern.compile("[A-Za-z0-9_\\uAC00-\\uD7A3]+");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z\\uAC00-\\uD7A3]");

    private Nickname() {
    }

    /** A name for a new player, or after an admin removed a bad one: Tank48213. */
    public static String random() {
        return "Tank" + ThreadLocalRandom.current().nextInt(10_000, 100_000);
    }

    /** @return what is wrong with it, for the player; empty if it's allowed */
    public static Optional<String> problem(String nickname) {
        int length = nickname.codePointCount(0, nickname.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            return Optional.of("A nickname has " + MIN_LENGTH + " to " + MAX_LENGTH + " characters");
        }
        if (!ALLOWED.matcher(nickname).matches()) {
            return Optional.of("Only letters A-Z, Korean letters, digits and _ are possible");
        }
        if (!LETTER.matcher(nickname).find()) {
            return Optional.of("A nickname needs at least one letter");
        }
        return Optional.empty();
    }
}
