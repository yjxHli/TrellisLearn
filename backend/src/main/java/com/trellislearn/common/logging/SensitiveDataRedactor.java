package com.trellislearn.common.logging;

import java.util.regex.Pattern;

/**
 * 日志脱敏基线：屏蔽密码、Token、API Key、授权头等敏感值。
 * 仅用于日志文本；不得把原始敏感值写入日志、审计或错误响应。
 */
public final class SensitiveDataRedactor {

    private static final Pattern BEARER = Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+");
    private static final Pattern SECRET_KEY_VALUE = Pattern.compile(
            "(?i)\\b(password|passwd|pwd|secret|api[_-]?key|access[_-]?token|refresh[_-]?token|token|"
                    + "authorization|cookie|totp[_-]?secret|session)\\b(\\s*[=:]\\s*)([^\\s,;]+)");
    private static final Pattern SK_KEY = Pattern.compile("\\bsk-[A-Za-z0-9_-]{8,}\\b");
    private static final String MASK = "***";

    private SensitiveDataRedactor() {
    }

    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = BEARER.matcher(text).replaceAll("$1" + MASK);
        result = SECRET_KEY_VALUE.matcher(result).replaceAll("$1$2" + MASK);
        result = SK_KEY.matcher(result).replaceAll("sk-" + MASK);
        return result;
    }
}
