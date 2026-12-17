package com.trellislearn.common.id;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T007 / DDL-01：UUID v7 生成、BINARY(16) 字节序、往返、跨表引用表示与导出表示。
 */
class UuidBinary16CodecTest {

    @Test
    void generatedUuidIsVersion7WithRfc9562Variant() {
        UUID uuid = UuidV7.generate();
        assertEquals(7, uuid.version(), "版本位必须为 7");
        assertEquals(2, uuid.variant(), "variant 必须为 RFC 9562 的 10");
    }

    @Test
    void generatedUuidEncodesTimestampInHigh48Bits() {
        Instant instant = Instant.parse("2026-12-17T08:30:15.123Z");
        UUID uuid = UuidV7.generate(instant);
        long timestampMillis = uuid.getMostSignificantBits() >>> 16;
        assertEquals(instant.toEpochMilli(), timestampMillis);
    }

    @Test
    void generatedUuidsAreTimeOrdered() {
        UUID earlier = UuidV7.generate(Instant.parse("2026-12-17T08:30:15.000Z"));
        UUID later = UuidV7.generate(Instant.parse("2026-12-17T08:30:15.001Z"));
        assertTrue(earlier.toString().compareTo(later.toString()) < 0);
    }

    @Test
    void encodeDecodeRoundTripIsLossless() {
        UUID uuid = UuidV7.generate(Instant.parse("2026-12-17T08:30:15.123Z"));
        byte[] encoded = UuidBinary16Codec.encode(uuid);
        assertEquals(16, encoded.length);
        assertEquals(uuid, UuidBinary16Codec.decode(encoded));
        assertArrayEquals(encoded, UuidBinary16Codec.encode(UuidBinary16Codec.decode(encoded)));
    }

    @Test
    void byteOrderIsBigEndianNetworkOrder() {
        UUID uuid = UUID.fromString("018f3b2a-7c40-7d21-9f3e-0123456789ab");
        byte[] expected = new byte[]{
                0x01, (byte) 0x8f, 0x3b, 0x2a, 0x7c, 0x40, 0x7d, 0x21,
                (byte) 0x9f, 0x3e, 0x01, 0x23, 0x45, 0x67, (byte) 0x89, (byte) 0xab
        };
        assertArrayEquals(expected, UuidBinary16Codec.encode(uuid));
        assertEquals("018f3b2a7c407d219f3e0123456789ab", UuidBinary16Codec.toHex(expected));
    }

    @Test
    void crossTableReferenceAndExportRepresentationAreStable() {
        UUID uuid = UuidV7.generate(Instant.parse("2026-12-17T08:30:15.123Z"));
        byte[] pointPublicId = UuidBinary16Codec.encode(uuid);
        // 跨表引用：同一 public_id 在另一表写入时字节完全一致
        byte[] dependencyPublicId = UuidBinary16Codec.fromCanonicalString(UuidBinary16Codec.toCanonicalString(pointPublicId));
        assertArrayEquals(pointPublicId, dependencyPublicId);
        // 导出表示：规范小写字符串可无损还原
        String exported = UuidBinary16Codec.toCanonicalString(pointPublicId);
        assertEquals(uuid.toString(), exported);
        assertEquals(uuid, UuidBinary16Codec.decode(UuidBinary16Codec.fromCanonicalString(exported)));
    }

    @Test
    void invalidBinaryLengthIsRejectedExplicitly() {
        assertThrows(IllegalArgumentException.class, () -> UuidBinary16Codec.decode(new byte[15]));
        assertThrows(IllegalArgumentException.class, () -> UuidBinary16Codec.decode(null));
    }
}
