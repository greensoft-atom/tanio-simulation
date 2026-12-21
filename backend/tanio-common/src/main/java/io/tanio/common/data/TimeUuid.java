package io.tanio.common.data;

import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ids that are made outside MySQL: UUID version 7. They start with the time, so new rows are always added at the end
 * of the index. That keeps big tables fast. Stored as BINARY(16).
 */
public final class TimeUuid {

    private TimeUuid() {
    }

    public static UUID create(Instant now) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long timeAndVersion = now.toEpochMilli() << 16 | 0x7000 | random.nextInt(0x1000);
        long variantAndRandom = random.nextLong() >>> 2 | 0x8000000000000000L;
        return new UUID(timeAndVersion, variantAndRandom);
    }

    public static byte[] toBytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    public static UUID fromBytes(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
