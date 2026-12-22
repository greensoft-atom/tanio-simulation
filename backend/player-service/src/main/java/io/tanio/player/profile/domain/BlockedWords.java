package io.tanio.player.profile.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** All blocked words together. It never changes after it was built. */
public class BlockedWords {

    private final List<BlockedWord> words;

    public BlockedWords(List<BlockedWord> rows) {
        words = new ArrayList<>(rows);
        for (BlockedWord row : rows) {
            if (!row.getWord().equals(simple(row.getWord())) || row.getWord().isEmpty()) {
                throw new IllegalStateException("blocked_word: '" + row.getWord() + "' must be in lower case, without _");
            }
        }
    }

    /** @return the first blocked word in the nickname; upper and lower case and _ don't matter */
    public Optional<String> findIn(String nickname) {
        String name = simple(nickname);
        return words.stream()
                .filter(w -> w.getWholeName() ? name.equals(w.getWord()) : name.contains(w.getWord()))
                .map(BlockedWord::getWord)
                .findFirst();
    }

    private static String simple(String text) {
        return text.toLowerCase(Locale.ROOT).replace("_", "");
    }
}
