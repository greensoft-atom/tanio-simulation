package io.tanio.game.result;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Life ids: UUID version 7, time first (D67), the same layout as {@code TimeUuid} of tanio-common, which the game-server doesn't
 * use. Rows of life_result are then added at the end of the index.
 */
public final class LifeIds {

    private LifeIds() {
    }

    public static UUID create(Instant now) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long timeAndVersion = now.toEpochMilli() << 16 | 0x7000 | random.nextInt(0x1000);
        long variantAndRandom = random.nextLong() >>> 2 | 0x8000000000000000L;
        return new UUID(timeAndVersion, variantAndRandom);
    }
}
