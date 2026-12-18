package com.trellislearn.identity.application;

import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 凭据域（TOTP 密钥）AES-256-GCM 静态加密。密钥来自部署环境安全配置，缺失时显式失败。
 */
@Component
public class CredentialCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKeySpec key;

    public CredentialCipher(SecurityProperties properties) {
        String encoded = properties.credentialKeyBase64();
        if (encoded == null || encoded.isBlank()) {
            this.key = null;
        } else {
            byte[] raw = Base64.getDecoder().decode(encoded.trim());
            if (raw.length != 32) {
                throw new IllegalStateException("TRELLIS_CREDENTIAL_KEY 必须为 32 字节 Base64 密钥");
            }
            this.key = new SecretKeySpec(raw, "AES");
        }
    }

    public boolean configured() {
        return key != null;
    }

    public String encrypt(String plaintext) {
        requireKey();
        try {
            byte[] iv = new byte[IV_BYTES];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("凭据加密失败", ex);
        }
    }

    public String decrypt(String ciphertext) {
        requireKey();
        try {
            byte[] combined = Base64.getDecoder().decode(ciphertext);
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_BYTES);
            byte[] encrypted = new byte[combined.length - IV_BYTES];
            System.arraycopy(combined, IV_BYTES, encrypted, 0, encrypted.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("凭据解密失败", ex);
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new IllegalStateException("未配置凭据加密密钥（TRELLIS_CREDENTIAL_KEY）");
        }
    }
}
