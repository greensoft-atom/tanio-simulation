package io.tanio.player.profile.application;

import io.tanio.common.data.Cached;
import io.tanio.player.profile.domain.BlockedWordRepository;
import io.tanio.player.profile.domain.BlockedWords;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Keeps the blocked words in memory. A new row in the database is seen after at most 60 seconds. */
@Component
class BlockedWordsCache {

    private final Cached<BlockedWords> words;

    BlockedWordsCache(BlockedWordRepository rows, Clock clock) {
        words = new Cached<>("blocked_word", clock, () -> new BlockedWords(rows.findAll()));
    }

    BlockedWords get() {
        return words.get();
    }
}
