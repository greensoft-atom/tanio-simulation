package io.tanio.identity.account.application;

import io.tanio.common.data.Sha256;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The token is "session id.secret". The database keeps only the SHA-256 of the secret. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class RefreshToken {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern FORMAT = Pattern.compile("(\\d{1,18})\\.([A-Za-z0-9_-]{43})");

    private final Long sessionId;
    private final String secret;

    static String newSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String text(Long sessionId, String secret) {
        return sessionId + "." + secret;
    }

    /** Empty if the text can't be a token at all. */
    static Optional<RefreshToken> parse(String text) {
        Matcher matcher = FORMAT.matcher(text);
        return matcher.matches() ? Optional.of(new RefreshToken(Long.valueOf(matcher.group(1)), matcher.group(2))) : Optional.empty();
    }

    static String hash(String secret) {
        return Sha256.of(secret);
    }
}
