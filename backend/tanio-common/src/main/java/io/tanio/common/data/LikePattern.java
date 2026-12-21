package io.tanio.common.data;

/** Search text for {@code like :text escape '!'}. */
public final class LikePattern {

    private LikePattern() {
    }

    /** Everything that starts with this text. The signs % and _ are normal characters here. Null = everything. */
    public static String startingWith(String text) {
        return text == null ? "%" : exactly(text.trim()) + "%";
    }

    public static String exactly(String text) {
        return text.replaceAll("([!%_])", "!$1");
    }
}
