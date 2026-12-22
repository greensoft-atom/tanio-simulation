package io.tanio.identity.account.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A version of the game client, like 1.0.12. Compared number by number, so 1.0.10 is newer than 1.0.9. Letters after a
 * number are ignored: 1.2.0-beta counts as 1.2.0. A missing number counts as 0: 1.2 is the same as 1.2.0.
 */
public final class ClientVersion implements Comparable<ClientVersion> {

    private static final Pattern NUMBER = Pattern.compile("^(\\d{1,9})");

    private final String text;
    private final List<Integer> numbers = new ArrayList<>();

    private ClientVersion(String text) {
        this.text = text;
        for (String part : text.split("\\.")) {
            Matcher number = NUMBER.matcher(part);
            numbers.add(number.find() ? Integer.parseInt(number.group(1)) : 0);
        }
    }

    public static ClientVersion of(String text) {
        return new ClientVersion(text == null ? "" : text.trim());
    }

    public boolean isOlderThan(ClientVersion other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(ClientVersion other) {
        for (int i = 0; i < Math.max(numbers.size(), other.numbers.size()); i++) {
            int difference = Integer.compare(part(i), other.part(i));
            if (difference != 0) {
                return difference;
            }
        }
        return 0;
    }

    private int part(int index) {
        return index < numbers.size() ? numbers.get(index) : 0;
    }

    @Override
    public String toString() {
        return text;
    }
}
