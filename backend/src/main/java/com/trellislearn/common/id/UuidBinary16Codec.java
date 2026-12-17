package com.trellislearn.common.id;

import java.nio.ByteBuffer;
import java.util.HexFormat;
import java.util.UUID;

/**
 * UUID 与 MySQL BINARY(16) 的唯一编解码入口。
 * 字节序固定为 RFC 9562 网络字节序（大端）：前 8 字节为 mostSignificantBits，后 8 字节为 leastSignificantBits。
 */
public final class UuidBinary16Codec {

    public static final int BINARY_LENGTH = 16;
    private static final HexFormat HEX = HexFormat.of();

    private UuidBinary16Codec() {
    }

    public static byte[] encode(UUID uuid) {
        if (uuid == null) {
            throw new IllegalArgumentException("uuid must not be null");
        }
        ByteBuffer buffer = ByteBuffer.allocate(BINARY_LENGTH);
        buffer.putLong(uuid.getMostSignificantBits());
        buffer.putLong(uuid.getLeastSignificantBits());
        return buffer.array();
    }

    public static UUID decode(byte[] bytes) {
        if (bytes == null || bytes.length != BINARY_LENGTH) {
            throw new IllegalArgumentException("BINARY(16) value must be exactly 16 bytes");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    /** 用于导出、日志与接口展示的规范表示：小写带连字符 UUID 字符串。 */
    public static String toCanonicalString(byte[] bytes) {
        return decode(bytes).toString();
    }

    public static String toCanonicalString(UUID uuid) {
        return uuid.toString();
    }

    public static byte[] fromCanonicalString(String value) {
        if (value == null) {
            throw new IllegalArgumentException("uuid string must not be null");
        }
        return encode(UUID.fromString(value));
    }

    /** 仅用于调试/样例输出：小写无连字符十六进制（BINARY(16) 的十六进制投影）。 */
    public static String toHex(byte[] bytes) {
        if (bytes == null || bytes.length != BINARY_LENGTH) {
            throw new IllegalArgumentException("BINARY(16) value must be exactly 16 bytes");
        }
        return HEX.formatHex(bytes);
    }
}
