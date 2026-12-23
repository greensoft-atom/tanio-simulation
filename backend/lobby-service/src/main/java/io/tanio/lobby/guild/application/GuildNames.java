package io.tanio.lobby.guild.application;

import io.tanio.common.error.ApiException;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/**
 * The rules for a guild name and tag that a player chooses (guild.md §1, D154). Like a nickname: letters A-Z and a-z, Korean
 * syllables, digits and _, at least one letter; a name may also have single spaces inside. The blocked words are checked by
 * player-service with the fee (they live there).
 */
public final class GuildNames {

    public static final int NAME_MIN = 3;
    public static final int NAME_MAX = 16;
    public static final int TAG_MIN = 2;
    public static final int TAG_MAX = 4;

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_\\uAC00-\\uD7A3]+( [A-Za-z0-9_\\uAC00-\\uD7A3]+)*");
    private static final Pattern TAG = Pattern.compile("[A-Za-z0-9_\\uAC00-\\uD7A3]+");
    private static final Pattern LETTER = Pattern.compile("[A-Za-z\\uAC00-\\uD7A3]");

    private GuildNames() {
    }

    /** @throws ApiException GUILD_NAME_INVALID with what is wrong */
    public static void check(String name, String tag) {
        if (name == null || !fits(name, NAME_MIN, NAME_MAX) || !NAME.matcher(name).matches() || !LETTER.matcher(name).find()) {
            throw invalid("A guild name has " + NAME_MIN + " to " + NAME_MAX + " characters: letters A-Z, Korean letters, digits, _"
                    + " and single spaces between words, at least one letter");
        }
        if (tag == null || !fits(tag, TAG_MIN, TAG_MAX) || !TAG.matcher(tag).matches() || !LETTER.matcher(tag).find()) {
            throw invalid("A guild tag has " + TAG_MIN + " to " + TAG_MAX + " characters: letters A-Z, Korean letters, digits and _,"
                    + " at least one letter");
        }
    }

    private static boolean fits(String text, int min, int max) {
        int length = text.codePointCount(0, text.length());
        return length >= min && length <= max;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "GUILD_NAME_INVALID", message);
    }
}
