package com.trellislearn.common.logging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SensitiveDataRedactorTest {

    @Test
    void masksPasswordsTokensAndApiKeys() {
        String raw = "login password=TopSecret123 Authorization: Bearer abc.def.ghi api_key=sk-12345678abcd";
        String redacted = SensitiveDataRedactor.redact(raw);
        assertFalse(redacted.contains("TopSecret123"));
        assertFalse(redacted.contains("abc.def.ghi"));
        assertFalse(redacted.contains("sk-12345678abcd"));
        assertTrue(redacted.contains("***"));
    }
}
