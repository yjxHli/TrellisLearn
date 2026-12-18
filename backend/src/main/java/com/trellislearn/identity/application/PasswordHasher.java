package com.trellislearn.identity.application;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 专用密码/恢复码哈希：Argon2id（plan.md 5.1）。
 */
@Component
public class PasswordHasher {

    private final Argon2PasswordEncoder encoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    public String hash(String raw) {
        return encoder.encode(raw);
    }

    public boolean matches(String raw, String hash) {
        if (raw == null || hash == null) {
            return false;
        }
        try {
            return encoder.matches(raw, hash);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
