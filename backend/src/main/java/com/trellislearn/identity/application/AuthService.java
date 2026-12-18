package com.trellislearn.identity.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.RateLimitException;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.identity.domain.RecoveryCodeGenerator;
import com.trellislearn.identity.domain.Totp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Owner 认证与会话应用服务（T015 / T017 / spec 4.4～4.7 / plan 5.1）。
 */
@Service
public class AuthService {

    private static final String EVENT_LOGIN = "login";
    private static final String EVENT_INITIALIZE = "initialize";
    private static final String EVENT_LOGOUT = "logout";
    private static final String EVENT_PASSWORD_CHANGE = "password_change";
    private static final String EVENT_RECOVERY = "recovery";
    private static final String RESULT_SUCCEEDED = "succeeded";
    private static final String GENERIC_CREDENTIAL_FAILURE = "用户名或密码错误";
    private static final String GENERIC_RECOVERY_FAILURE = "恢复凭据无效";

    private final IdentityStore store;
    private final PasswordHasher passwordHasher;
    private final CredentialCipher credentialCipher;
    private final AuthProperties properties;
    private final LoginAttemptLimiter limiter;
    private final AuthEventRecorder eventRecorder;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public AuthService(IdentityStore store, PasswordHasher passwordHasher, CredentialCipher credentialCipher,
                       AuthProperties properties, LoginAttemptLimiter limiter, AuthEventRecorder eventRecorder,
                       Clock clock, ObjectMapper objectMapper) {
        this.store = store;
        this.passwordHasher = passwordHasher;
        this.credentialCipher = credentialCipher;
        this.properties = properties;
        this.limiter = limiter;
        this.eventRecorder = eventRecorder;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AuthModels.InitializeResult initialize(AuthModels.InitializeCommand command) {
        if (store.findOwner().isPresent()) {
            throw new ConflictException("Owner 账户已初始化，不能重复创建");
        }
        Instant now = clock.instant();
        String passwordHash = passwordHasher.hash(command.password());
        String totpSecret = null;
        String otpauthUri = null;
        if (command.totpEnabled()) {
            totpSecret = Totp.generateSecret();
            String ciphertext = credentialCipher.encrypt(totpSecret);
            KeyVersionRef keyRef = store.ensureOwnerCredentialKey("config:trellis.security.credential-key-base64", now);
            store.insertOwner(command.username(), passwordHash, true, ciphertext,
                    keyRef.keyGroupId(), keyRef.keyVersionId(), now, now);
            otpauthUri = Totp.otpauthUri("TrellisLearn", command.username(), totpSecret);
        } else {
            store.insertOwner(command.username(), passwordHash, false, null, null, null, null, now);
        }
        store.insertAuthEvent(EVENT_INITIALIZE, RESULT_SUCCEEDED, null, now, null,
                metadata(Map.of("username", command.username())));
        long ownerId = store.findOwnerByUsername(command.username()).map(OwnerAccountRow::id).orElseThrow();
        List<String> recoveryCodes = RecoveryCodeGenerator.generate();
        store.insertRecoveryCodes(ownerId, recoveryCodes.stream().map(this::hashRecoveryCode).toList(), now);
        return new AuthModels.InitializeResult(true, command.username(), command.totpEnabled(),
                totpSecret, otpauthUri, recoveryCodes);
    }

    @Transactional
    public AuthModels.RecoveryResult recover(AuthModels.RecoveryCommand command, String clientAddress) {
        String rateKey = rateKey("recovery", command.username(), clientAddress);
        enforceRateLimit(rateKey);
        Instant now = clock.instant();
        String username = command.username() == null ? "" : command.username().trim();
        Optional<OwnerAccountRow> ownerOpt = store.findOwnerByUsername(username);
        String normalizedCode = RecoveryCodeGenerator.normalize(command.recoveryCode());
        if (ownerOpt.isEmpty() || normalizedCode == null || normalizedCode.isBlank()) {
            recordLoginFailure(rateKey, EVENT_RECOVERY, "invalid_recovery_code", username, now);
            throw new ApiException(ErrorCode.UNAUTHENTICATED, GENERIC_RECOVERY_FAILURE);
        }
        OwnerAccountRow owner = ownerOpt.get();
        RecoveryCodeRow matched = null;
        for (RecoveryCodeRow code : store.findRecoveryCodes(owner.id())) {
            if (code.usedAt() == null && passwordHasher.matches(normalizedCode, code.codeHash())) {
                matched = code;
                break;
            }
        }
        if (matched == null) {
            recordLoginFailure(rateKey, EVENT_RECOVERY, "invalid_recovery_code", username, now);
            throw new ApiException(ErrorCode.UNAUTHENTICATED, GENERIC_RECOVERY_FAILURE);
        }

        limiter.reset(rateKey);
        // 一次性使用：旧批次恢复码（含本次使用与未使用的）全部失效
        store.markAllRecoveryCodesUsed(owner.id(), now);
        store.updateOwnerPassword(owner.id(), passwordHasher.hash(command.newPassword()), now);
        store.disableTotp(owner.id(), now);
        store.revokeAllSessions(now, "recovery");
        List<String> newCodes = RecoveryCodeGenerator.generate();
        store.insertRecoveryCodes(owner.id(), newCodes.stream().map(this::hashRecoveryCode).toList(), now);
        store.insertAuthEvent(EVENT_RECOVERY, RESULT_SUCCEEDED, null, now, null,
                metadata(Map.of("username", owner.username())));
        return new AuthModels.RecoveryResult(true, newCodes);
    }

    @Transactional
    public AuthModels.LoginResult login(AuthModels.LoginCommand command, String clientAddress,
                                        boolean untrustedNetwork, String existingSessionToken) {
        String rateKey = rateKey("login", command.username(), clientAddress);
        enforceRateLimit(rateKey);
        Instant now = clock.instant();

        Optional<OwnerAccountRow> ownerOpt = store.findOwnerByUsername(command.username());
        boolean passwordMatches = ownerOpt.isPresent()
                && passwordHasher.matches(command.password(), ownerOpt.get().passwordHash());
        if (ownerOpt.isEmpty() || !passwordMatches) {
            recordLoginFailure(rateKey, EVENT_LOGIN, "invalid_credentials", command.username(), now);
            throw new ApiException(ErrorCode.UNAUTHENTICATED, GENERIC_CREDENTIAL_FAILURE);
        }
        OwnerAccountRow owner = ownerOpt.get();

        if (untrustedNetwork && !owner.totpEnabled()) {
            eventRecorder.recordFailure(EVENT_LOGIN, "totp_required", now,
                    metadata(Map.of("username", command.username())));
            throw new ApiException(ErrorCode.FORBIDDEN, "公网或不可信网络访问必须启用 TOTP 双因素认证");
        }
        if (owner.totpEnabled()) {
            boolean totpValid = command.totpCode() != null && !command.totpCode().isBlank()
                    && Totp.verify(credentialCipher.decrypt(owner.totpSecretCiphertext()), command.totpCode(), now);
            if (!totpValid) {
                recordLoginFailure(rateKey, EVENT_LOGIN, "totp_invalid", command.username(), now);
                throw new ApiException(ErrorCode.UNAUTHENTICATED, GENERIC_CREDENTIAL_FAILURE);
            }
        }

        // 登录成功后轮换会话标识：撤销请求携带的旧会话（防止会话固定），签发全新会话
        if (existingSessionToken != null && !existingSessionToken.isBlank()) {
            revokeSessionByToken(existingSessionToken, "rotated_on_login", now);
        }
        limiter.reset(rateKey);

        String rawSessionToken = Tokens.randomToken();
        String rawCsrfToken = Tokens.randomToken();
        UUID publicId = UuidV7.generate(now);
        Instant expiresAt = now.plus(properties.session().absoluteTimeout());
        store.insertAuthSession(publicId, Tokens.sha256Hex(rawSessionToken), now, now, expiresAt);
        long sessionId = store.findSessionByTokenHash(Tokens.sha256Hex(rawSessionToken))
                .map(AuthSessionRow::id)
                .orElseThrow();
        store.insertAuthEvent(EVENT_LOGIN, RESULT_SUCCEEDED, null, now, sessionId,
                metadata(Map.of("username", owner.username())));
        return new AuthModels.LoginResult(true, owner.username(), rawSessionToken, rawCsrfToken, expiresAt,
                owner.totpEnabled());
    }

    @Transactional
    public Optional<AuthModels.AuthenticatedSession> authenticate(String rawSessionToken) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<AuthSessionRow> sessionOpt = store.findSessionByTokenHash(Tokens.sha256Hex(rawSessionToken));
        if (sessionOpt.isEmpty()) {
            return Optional.empty();
        }
        AuthSessionRow session = sessionOpt.get();
        if (session.revokedAt() != null) {
            return Optional.empty();
        }
        if (!now.isBefore(session.expiresAt())) {
            return Optional.empty();
        }
        Instant idleDeadline = session.lastSeenAt().plus(properties.session().idleTimeout());
        if (!now.isBefore(idleDeadline)) {
            return Optional.empty();
        }
        store.updateSessionLastSeen(session.id(), now);
        Optional<OwnerAccountRow> ownerOpt = store.findOwner();
        if (ownerOpt.isEmpty()) {
            return Optional.empty();
        }
        OwnerAccountRow owner = ownerOpt.get();
        return Optional.of(new AuthModels.AuthenticatedSession(session.id(), owner.id(), owner.username(),
                owner.totpEnabled()));
    }

    @Transactional
    public void logout(String rawSessionToken) {
        Instant now = clock.instant();
        Optional<AuthSessionRow> session = rawSessionToken == null
                ? Optional.empty()
                : store.findSessionByTokenHash(Tokens.sha256Hex(rawSessionToken));
        session.ifPresent(row -> {
            store.revokeSession(row.id(), now, "logout");
            store.insertAuthEvent(EVENT_LOGOUT, RESULT_SUCCEEDED, null, now, row.id(), null);
        });
    }

    @Transactional
    public void changePassword(AuthModels.AuthenticatedSession session, String currentPassword, String newPassword) {
        Instant now = clock.instant();
        OwnerAccountRow owner = store.findOwner()
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "未认证或会话已失效"));
        if (!passwordHasher.matches(currentPassword, owner.passwordHash())) {
            eventRecorder.recordFailure(EVENT_PASSWORD_CHANGE, "invalid_credentials", now, session.sessionId(),
                    metadata(Map.of("username", owner.username())));
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "当前密码不正确");
        }
        store.updateOwnerPassword(owner.id(), passwordHasher.hash(newPassword), now);
        store.revokeAllSessions(now, "password_changed");
        store.insertAuthEvent(EVENT_PASSWORD_CHANGE, RESULT_SUCCEEDED, null, now, session.sessionId(),
                metadata(Map.of("username", owner.username())));
    }

    private void revokeSessionByToken(String rawToken, String reason, Instant now) {
        store.findSessionByTokenHash(Tokens.sha256Hex(rawToken))
                .filter(row -> row.revokedAt() == null)
                .ifPresent(row -> store.revokeSession(row.id(), now, reason));
    }

    private void recordLoginFailure(String rateKey, String eventType, String failureCategory, String username,
                                    Instant now) {
        limiter.recordFailure(rateKey);
        eventRecorder.recordFailure(eventType, failureCategory, now, metadata(Map.of("username", username)));
    }

    private void enforceRateLimit(String rateKey) {
        if (limiter.isBlocked(rateKey)) {
            throw new RateLimitException(limiter.retryAfterSeconds(rateKey), "尝试次数过多，请稍后重试");
        }
    }

    private String rateKey(String action, String username, String clientAddress) {
        String normalizedUser = username == null ? "" : username.trim().toLowerCase();
        return action + "|" + normalizedUser + "|" + (clientAddress == null ? "" : clientAddress);
    }

    private String hashRecoveryCode(String rawCode) {
        return passwordHasher.hash(RecoveryCodeGenerator.normalize(rawCode));
    }

    private String metadata(Map<String, String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
