package com.trellislearn.identity.domain;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * 一次性恢复码生成器：高熵随机值，Base32 编码，按 4 字符分组展示；明文仅在生成时返回一次。
 */
public final class RecoveryCodeGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 16;
    private static final int GROUP = 4;
    private static final int DEFAULT_COUNT = 10;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private RecoveryCodeGenerator() {
    }

    public static List<String> generate() {
        return generate(DEFAULT_COUNT);
    }

    public static List<String> generate(int count) {
        List<String> codes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            codes.add(generateOne());
        }
        return codes;
    }

    private static String generateOne() {
        StringBuilder raw = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            raw.append(ALPHABET.charAt(SECURE_RANDOM.nextInt(ALPHABET.length())));
        }
        StringBuilder formatted = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            if (i > 0 && i % GROUP == 0) {
                formatted.append('-');
            }
            formatted.append(raw.charAt(i));
        }
        return formatted.toString();
    }

    /** 归一化用户输入（去除分隔符与空白、统一大写）。 */
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        return input.replace("-", "").replace(" ", "").trim().toUpperCase();
    }
}
