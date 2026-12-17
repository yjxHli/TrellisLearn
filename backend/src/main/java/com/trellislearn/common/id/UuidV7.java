package com.trellislearn.common.id;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * RFC 9562 UUID version 7 生成器。
 * 布局：48 位 UTC 毫秒时间戳 | 4 位版本(7) | 12 位 rand_a | 2 位 variant(10) | 62 位 rand_b。
 * 生成结果按时间有序，用于外部稳定 public_id（bytes 固定为大端 16 字节，见 UuidBinary16Codec）。
 */
public final class UuidV7 {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long MAX_TIMESTAMP_MILLIS = (1L << 48) - 1;

    private UuidV7() {
    }

    public static UUID generate() {
        return generate(Instant.now(), SECURE_RANDOM);
    }

    public static UUID generate(Instant timestamp) {
        return generate(timestamp, SECURE_RANDOM);
    }

    static UUID generate(Instant timestamp, SecureRandom random) {
        long millis = timestamp.toEpochMilli();
        if (millis < 0 || millis > MAX_TIMESTAMP_MILLIS) {
            throw new IllegalArgumentException("UUID v7 timestamp out of 48-bit range: " + millis);
        }
        byte[] randomBytes = new byte[10];
        random.nextBytes(randomBytes);

        long msb = (millis << 16)
                | (0x7L << 12)
                | (((long) (randomBytes[0] & 0x0F) << 8) | (randomBytes[1] & 0xFFL));

        long randB = 0L;
        for (int i = 0; i < 8; i++) {
            randB = (randB << 8) | (randomBytes[2 + i] & 0xFFL);
        }
        long lsb = (0x2L << 62) | (randB & 0x3FFFFFFFFFFFFFFFL);

        return new UUID(msb, lsb);
    }
}
