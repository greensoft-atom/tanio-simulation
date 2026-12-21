package io.tanio.common.data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.security.crypto.codec.Hex;

/** A fingerprint of a text: always 64 characters, 0-9 and a-f. Nobody can calculate the text back from it. */
public final class Sha256 {

    private Sha256() {
    }

    public static String of(String text) {
        try {
            return new String(Hex.encode(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has SHA-256
        }
    }
}
